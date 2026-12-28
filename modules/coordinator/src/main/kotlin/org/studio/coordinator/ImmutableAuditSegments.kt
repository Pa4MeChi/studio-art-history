package org.studio.coordinator

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

private const val SEGMENT_MAGIC = 0x53414853
private const val SEGMENT_VERSION = 1
private const val SEGMENT_HASH_BYTES = 32
private const val SEGMENT_MAX_PAYLOAD = 64 * 1024
private const val SEGMENT_MAX_FILE = 128 * 1024
private const val SEGMENT_MIN_FILE = 88L
private const val SEGMENT_DOMAIN = "studio.immutable-audit-segment.v1"

/** A directory-sync implementation is platform-specific and must fail closed. */
fun interface DirectorySync {
    fun sync(directory: Path)
}

/**
 * Uses the JDK file-channel provider to force a directory handle. This is
 * expected to work on qualified Linux filesystems; other providers may reject
 * directory handles. Such rejection is a capability failure, not a reason to
 * silently skip the sync.
 */
class FileChannelDirectorySync : DirectorySync {
    override fun sync(directory: Path) {
        FileChannel.open(directory, StandardOpenOption.READ).use { it.force(true) }
    }
}

enum class SegmentFaultPoint {
    AFTER_TEMP_CREATE,
    BEFORE_WRITE,
    AFTER_FILE_FORCE,
    AFTER_ATOMIC_RENAME,
    BEFORE_DIRECTORY_SYNC,
    AFTER_DIRECTORY_SYNC
}

/** Test seam for deterministic interruption at persistence protocol boundaries. */
fun interface SegmentFaultInjector {
    fun hit(point: SegmentFaultPoint)

    companion object {
        val NONE = SegmentFaultInjector { }
    }
}

/**
 * Append-only immutable segment store. Each accepted audit record is published
 * as its own sealed segment. This deliberately favours a simple, recoverable
 * publication protocol over inode efficiency; measure real growth before
 * considering multi-record segment batching.
 *
 * A segment is acknowledged only after: temp-file write, file force, atomic
 * no-fallback rename, and parent-directory sync. A valid forced temp file left
 * by interruption is promoted during recovery. An incomplete/ambiguous temp
 * file is never deleted or silently ignored.
 */
class ImmutableAuditSegmentStore(
    directory: Path,
    private val directorySync: DirectorySync = FileChannelDirectorySync(),
    private val permissionVerifier: LedgerPermissionVerifier? = null,
    private val faultInjector: SegmentFaultInjector = SegmentFaultInjector.NONE,
    private val maxTotalBytes: Long = 16L * 1024L * 1024L
) {
    private val root = directory.toAbsolutePath().normalize()
    private val lockPath = root.resolve(".segments.lock")
    private val localLock = locks.computeIfAbsent(root) { ReentrantLock() }

    init {
        require(maxTotalBytes in 1..(1024L * 1024L * 1024L)) { "Segment-store byte limit is invalid" }
        require(Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
            "Segment directory must already exist and must not be a symbolic link"
        }
        generateSequence(root) { it.parent }.forEach {
            require(!Files.isSymbolicLink(it)) { "Segment path contains a symbolic-link directory" }
        }
    }

    fun append(segmentId: String, payload: ByteArray): Long = exclusive {
        require(segmentId.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,159}"))) {
            "Segment identifier is invalid"
        }
        require(payload.size in 1..SEGMENT_MAX_PAYLOAD) { "Segment payload size is invalid" }
        val entries = recover()
        val existing = entries.firstOrNull { it.id == segmentId }
        if (existing != null) {
            require(MessageDigest.isEqual(existing.payload, payload)) {
                "A segment identifier cannot be reused with different content"
            }
            return@exclusive existing.sequence
        }

        val sequence = (entries.lastOrNull()?.sequence ?: 0L) + 1L
        val previousHash = entries.lastOrNull()?.hash ?: ByteArray(SEGMENT_HASH_BYTES)
        val encoded = encode(sequence, segmentId, previousHash, payload)
        val currentBytes = Files.list(root).use { stream ->
            stream.filter {
                val name = it.fileName.toString()
                name.matches(Regex("segment-[0-9]{20}-[0-9a-f]{64}\\.seg")) || name.startsWith(".orphan-")
            }.mapToLong { Files.size(it) }.sum()
        }
        require(currentBytes + encoded.size <= maxTotalBytes) {
            "Immutable audit segment store reached its configured byte limit"
        }
        val temp = root.resolve(tempName(sequence))
        val final = root.resolve(finalName(sequence, encoded.copyOfRange(encoded.size - SEGMENT_HASH_BYTES, encoded.size)))
        require(!Files.exists(temp, LinkOption.NOFOLLOW_LINKS)) { "An unresolved segment temp file already exists" }
        require(!Files.exists(final, LinkOption.NOFOLLOW_LINKS)) { "Segment sequence already exists" }

        createPrivateFile(temp)
        faultInjector.hit(SegmentFaultPoint.AFTER_TEMP_CREATE)
        FileChannel.open(
            temp, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING, LinkOption.NOFOLLOW_LINKS
        ).use { channel ->
            faultInjector.hit(SegmentFaultPoint.BEFORE_WRITE)
            writeFully(channel, ByteBuffer.wrap(encoded))
            channel.force(true)
        }
        faultInjector.hit(SegmentFaultPoint.AFTER_FILE_FORCE)
        try {
            Files.move(temp, final, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: AtomicMoveNotSupportedException) {
            throw IllegalStateException("Atomic segment publication is unavailable; refusing a non-atomic fallback", e)
        }
        faultInjector.hit(SegmentFaultPoint.AFTER_ATOMIC_RENAME)
        faultInjector.hit(SegmentFaultPoint.BEFORE_DIRECTORY_SYNC)
        directorySync.sync(root)
        faultInjector.hit(SegmentFaultPoint.AFTER_DIRECTORY_SYNC)
        sequence
    }

    fun readAll(): List<Pair<String, ByteArray>> = exclusive {
        recover().map { it.id to it.payload.clone() }
    }

    private fun <T> exclusive(block: () -> T): T = localLock.withLock {
        ensureLockFile()
        try {
            FileChannel.open(
                lockPath, StandardOpenOption.READ, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS
            ).use { lockChannel ->
                lockChannel.lock().use { block() }
            }
        } catch (e: Exception) {
            if (e is IllegalStateException) throw e
            throw IllegalStateException("Immutable audit segment operation failed closed", e)
        }
    }

    private fun ensureLockFile() {
        if (!Files.exists(lockPath, LinkOption.NOFOLLOW_LINKS)) {
            try {
                createPrivateFile(lockPath)
            } catch (_: java.nio.file.FileAlreadyExistsException) {
                // A cooperating process created the stable lock file first.
            } catch (e: IllegalStateException) {
                // createPrivateFile wraps a create race; validate the winner below.
                if (!Files.exists(lockPath, LinkOption.NOFOLLOW_LINKS)) throw e
            }
        }
        verifyPrivateFile(lockPath)
        // Probe/perform directory sync even when the lock entry pre-existed:
        // another process may have created it but not yet completed its sync.
        directorySync.sync(root)
    }

    private fun createPrivateFile(path: Path) {
        val posix = Files.getFileStore(root).supportsFileAttributeView("posix")
        if (posix) {
            val ownerOnly = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
            try {
                Files.createFile(path, PosixFilePermissions.asFileAttribute(ownerOnly))
            } catch (_: java.nio.file.FileAlreadyExistsException) {
                throw IllegalStateException("Refusing to reuse an existing temporary segment path")
            }
        } else {
            try {
                Files.createFile(path)
            } catch (_: java.nio.file.FileAlreadyExistsException) {
                throw IllegalStateException("Refusing to reuse an existing temporary segment path")
            }
            require(permissionVerifier?.verifyOwnerOnly(path) == true) {
                "No verified non-POSIX ACL policy; refusing to create a segment"
            }
        }
        verifyPrivateFile(path)
    }

    private fun verifyPrivateFile(path: Path) {
        require(Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            "Segment and lock paths must be regular files"
        }
        val posix = Files.getFileStore(root).supportsFileAttributeView("posix")
        if (posix) {
            val ownerOnly = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
            require(Files.getPosixFilePermissions(path, LinkOption.NOFOLLOW_LINKS) == ownerOnly) {
                "Segment file permissions are not owner-only"
            }
        } else {
            require(permissionVerifier?.verifyOwnerOnly(path) == true) {
                "Non-POSIX ACL verification failed"
            }
        }
    }

    private data class Entry(
        val sequence: Long,
        val id: String,
        val payload: ByteArray,
        val hash: ByteArray
    )

    private fun recover(): List<Entry> {
        val tempFiles = Files.list(root).use { stream ->
            stream.filter { it.fileName.toString().matches(Regex("\\.pending-[0-9]{20}\\.tmp")) }
                .toList()
        }
        require(tempFiles.size <= 1) { "Multiple unresolved segment temp files require manual recovery" }

        val files = Files.list(root).use { stream ->
            stream.filter { it.fileName.toString().matches(Regex("segment-[0-9]{20}-[0-9a-f]{64}\\.seg")) }
                .sorted()
                .toList()
        }
        val orphanBytes = Files.list(root).use { stream ->
            stream.filter { it.fileName.toString().startsWith(".orphan-") }
                .mapToLong { Files.size(it) }.sum()
        }
        val totalBytes = files.sumOf { Files.size(it) } + orphanBytes
        require(totalBytes <= maxTotalBytes) { "Immutable audit segment store exceeds its configured byte limit" }
        val entries = ArrayList<Entry>()
        var expectedSequence = 1L
        var previousHash = ByteArray(SEGMENT_HASH_BYTES)
        files.forEach { file ->
            verifyPrivateFile(file)
            val entry = decode(Files.readAllBytes(file))
            require(entry.sequence == expectedSequence) { "Segment sequence gap or rollback detected" }
            require(MessageDigest.isEqual(entry.previousHash, previousHash)) {
                "Segment predecessor digest mismatch"
            }
            require(file.fileName.toString() == finalName(entry.sequence, entry.hash)) {
                "Segment filename does not match its authenticated frame digest"
            }
            require(entries.none { it.id == entry.id }) { "Duplicate immutable segment identifier" }
            entries.add(Entry(entry.sequence, entry.id, entry.payload, entry.hash))
            previousHash = entry.hash
            expectedSequence++
        }

        if (tempFiles.isNotEmpty()) {
            val temp = tempFiles.single()
            verifyPrivateFile(temp)
            val pending = if (Files.size(temp) < SEGMENT_MIN_FILE) {
                quarantineIncompleteTemp(temp)
                null
            } else {
                try {
                    decode(Files.readAllBytes(temp))
                } catch (_: java.io.EOFException) {
                    quarantineIncompleteTemp(temp)
                    null
                }
            }
            if (pending != null) {
            require(temp.fileName.toString() == tempName(pending.sequence)) {
                "Pending segment filename does not match its sequence"
            }
            require(totalBytes + Files.size(temp) <= maxTotalBytes) {
                "Pending segment exceeds the configured byte limit"
            }
            require(pending.sequence == expectedSequence) { "Pending segment sequence is not the next expected sequence" }
            require(MessageDigest.isEqual(pending.previousHash, previousHash)) {
                "Pending segment predecessor digest mismatch"
            }
            require(entries.none { it.id == pending.id }) { "Pending segment reuses an existing identifier" }
            val final = root.resolve(finalName(pending.sequence, pending.hash))
            require(!Files.exists(final, LinkOption.NOFOLLOW_LINKS)) { "Pending segment collides with a published segment" }
            // Re-force before promotion: after an unclean shutdown, readable
            // cached bytes are not evidence that the temp file reached storage.
            FileChannel.open(temp, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS).use { it.force(true) }
            Files.move(temp, final, StandardCopyOption.ATOMIC_MOVE)
            directorySync.sync(root)
            entries.add(Entry(pending.sequence, pending.id, pending.payload, pending.hash))
            }
        }
        return entries
    }

    private fun quarantineIncompleteTemp(temp: Path) {
        // This temp was never acknowledged as a segment. Preserve its bytes
        // under a distinct orphan name rather than deleting history or blocking
        // recovery forever after an interrupted/space-exhausted write.
        val orphan = root.resolve(".orphan-${temp.fileName}-${java.util.UUID.randomUUID()}")
        Files.move(temp, orphan, StandardCopyOption.ATOMIC_MOVE)
        directorySync.sync(root)
    }

    private data class Decoded(
        val sequence: Long,
        val id: String,
        val previousHash: ByteArray,
        val payload: ByteArray,
        val hash: ByteArray
    )

    private fun decode(bytes: ByteArray): Decoded {
        require(bytes.size in 1..SEGMENT_MAX_FILE) { "Segment file size is invalid" }
        val input = DataInputStream(ByteArrayInputStream(bytes))
        val magic = input.readInt()
        val version = input.readInt()
        val sequence = input.readLong()
        val id = input.readUTF()
        val payloadLength = input.readInt()
        require(magic == SEGMENT_MAGIC && version == SEGMENT_VERSION && sequence > 0)
        require(id.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,159}")))
        require(payloadLength in 1..SEGMENT_MAX_PAYLOAD)
        val previous = ByteArray(SEGMENT_HASH_BYTES).also(input::readFully)
        val payload = ByteArray(payloadLength).also(input::readFully)
        val storedHash = ByteArray(SEGMENT_HASH_BYTES).also(input::readFully)
        require(input.available() == 0) { "Segment contains trailing bytes" }
        val expected = digest(sequence, id, previous, payload)
        require(MessageDigest.isEqual(storedHash, expected)) { "Segment digest mismatch" }
        return Decoded(sequence, id, previous, payload, storedHash)
    }

    private fun encode(sequence: Long, id: String, previous: ByteArray, payload: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        DataOutputStream(output).use { out ->
            out.writeInt(SEGMENT_MAGIC)
            out.writeInt(SEGMENT_VERSION)
            out.writeLong(sequence)
            out.writeUTF(id)
            out.writeInt(payload.size)
            out.write(previous)
            out.write(payload)
            out.write(digest(sequence, id, previous, payload))
        }
        return output.toByteArray()
    }

    private fun digest(sequence: Long, id: String, previous: ByteArray, payload: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        DataOutputStream(output).use { out ->
            val domain = SEGMENT_DOMAIN.toByteArray(Charsets.UTF_8)
            out.writeInt(domain.size)
            out.write(domain)
            out.writeInt(SEGMENT_VERSION)
            out.writeLong(sequence)
            out.writeUTF(id)
            out.write(previous)
            out.writeInt(payload.size)
            out.write(payload)
        }
        return MessageDigest.getInstance("SHA-256").digest(output.toByteArray())
    }

    private fun finalName(sequence: Long, hash: ByteArray) =
        "segment-%020d-%s.seg".format(sequence, hash.joinToString("") { "%02x".format(it) })

    private fun tempName(sequence: Long) = ".pending-%020d.tmp".format(sequence)

    private fun writeFully(channel: FileChannel, buffer: ByteBuffer) {
        while (buffer.hasRemaining()) {
            if (channel.write(buffer) < 0) throw IOException("Unexpected end while writing segment")
        }
    }

    companion object {
        private val locks = ConcurrentHashMap<Path, ReentrantLock>()
    }
}

/** Redacted AuditSink backed by immutable, individually sealed audit segments. */
class ImmutableSegmentAuditSink(
    directory: Path,
    directorySync: DirectorySync = FileChannelDirectorySync(),
    permissionVerifier: LedgerPermissionVerifier? = null
) : AuditSink {
    private val store = ImmutableAuditSegmentStore(directory, directorySync, permissionVerifier)

    override fun append(event: AuditEvent): Boolean = try {
        require(event.requestId.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,119}")))
        require(event.operationId.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,119}")))
        require(event.adapterId.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,119}")))
        require(event.policyReference.matches(Regex("[A-Za-z0-9._:-]{1,160}")))
        require(event.phase in setOf("STARTED", "FINISHED", "DENIED"))
        require(event.outcome in setOf(
            "AUTHORIZED", "COMPLETED", "CANCELLED", "ADAPTER_FAILED",
            "DEADLINE_EXCEEDED", "OUTPUT_LIMIT_EXCEEDED",
            "DENIED_INVALID_REQUEST", "DENIED_UNKNOWN_OPERATION", "DENIED_UNKNOWN_ADAPTER",
            "DENIED_ACTION", "DENIED_SCOPE", "DENIED_RESOURCE_TYPE",
            "DENIED_AUTHORIZATION", "DENIED_APPROVAL", "DENIED_CAPABILITY"
        ))
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeUTF("studio.audit-event.v1")
            out.writeUTF(event.requestId)
            out.writeUTF(event.operationId)
            out.writeUTF(event.adapterId)
            out.writeUTF(event.policyReference)
            out.writeUTF(event.phase)
            out.writeUTF(event.outcome)
            out.writeLong(event.occurredAt.epochSecond)
            out.writeInt(event.occurredAt.nano)
        }
        val id = MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray())
            .joinToString("") { "%02x".format(it) }
        store.append(id, bytes.toByteArray())
        true
    } catch (_: Exception) {
        false
    }
}
