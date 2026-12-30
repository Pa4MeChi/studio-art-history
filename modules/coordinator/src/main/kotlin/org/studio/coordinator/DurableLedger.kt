package org.studio.coordinator

import org.studio.arbiter.Arbiter
import org.studio.commons.types.CommonTypes.Identifier
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.FileAlreadyExistsException
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import java.time.Clock
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

private const val LEDGER_MAGIC = 0x5341484C
private const val LEDGER_VERSION = 1
private const val LEDGER_HEADER_BYTES = 12
private const val LEDGER_HASH_BYTES = 32
private const val LEDGER_MAX_RECORD_BYTES = 64 * 1024
private const val LEDGER_MAX_FILE_BYTES = 16L * 1024L * 1024L
private const val LEDGER_DOMAIN = "studio.append-only-ledger.v1"

/** Non-POSIX deployments must supply an ACL verifier; absence means fail closed. */
fun interface LedgerPermissionVerifier {
    fun verifyOwnerOnly(path: Path): Boolean
}

private class DurableRecordFile(
    private val path: Path,
    private val nonPosixPermissionVerifier: LedgerPermissionVerifier?
) {
    private val dataPath = path.toAbsolutePath().normalize()
    private val lockPath = dataPath.resolveSibling(dataPath.fileName.toString() + ".lock")
    private val localLock = locks.computeIfAbsent(dataPath) { ReentrantLock() }

    init {
        val parent = dataPath.parent ?: error("Ledger path must have a parent directory")
        require(Files.isDirectory(parent, LinkOption.NOFOLLOW_LINKS)) {
            "Ledger parent must be an existing directory"
        }
        generateSequence(parent) { it.parent }.forEach { component ->
            require(!Files.isSymbolicLink(component)) { "Ledger path contains a symbolic-link directory" }
        }
        require(dataPath.fileName.toString().isNotBlank())
    }

    fun <T> exclusive(block: (Transaction) -> T): T = localLock.withLock {
        try {
            openPrivateFile(lockPath).use { lockChannel ->
                lockChannel.lock().use {
                    openPrivateFile(dataPath).use { dataChannel ->
                        val transaction = Transaction(dataChannel)
                        block(transaction)
                    }
                }
            }
        } catch (e: Exception) {
            if (e is IllegalStateException) throw e
            throw IllegalStateException("Durable ledger operation failed closed", e)
        }
    }

    private fun openPrivateFile(file: Path): FileChannel {
        val parent = file.parent ?: error("Ledger file must have a parent directory")
        val ownerOnly = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
        val posixSupported = Files.getFileStore(parent).supportsFileAttributeView("posix")
        if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            try {
                if (posixSupported) {
                    Files.createFile(file, PosixFilePermissions.asFileAttribute(ownerOnly))
                } else {
                    Files.createFile(file)
                }
            } catch (_: FileAlreadyExistsException) {
                // Another process won the create race. Validate the resulting path below.
            }
        }
        require(Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            "Ledger files must be regular files, not symbolic links or special files"
        }
        if (posixSupported && Files.getFileStore(file).supportsFileAttributeView("posix")) {
            Files.setPosixFilePermissions(file, ownerOnly)
            require(Files.getPosixFilePermissions(file, LinkOption.NOFOLLOW_LINKS) == ownerOnly) {
                "Ledger file permissions are not owner-only"
            }
        } else {
            require(nonPosixPermissionVerifier?.verifyOwnerOnly(file) == true) {
                "No verified non-POSIX ledger ACL policy; refusing to open the ledger"
            }
        }
        return FileChannel.open(
            file, StandardOpenOption.READ, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS
        )
    }

    inner class Transaction(private val channel: FileChannel) {
        private val records = ArrayList<ByteArray>()
        private var lastHash = ByteArray(LEDGER_HASH_BYTES)

        init { recover() }

        fun records(): List<ByteArray> = records.map { it.clone() }

        fun append(payload: ByteArray) {
            require(payload.size in 1..LEDGER_MAX_RECORD_BYTES) { "Ledger record size is invalid" }
            val frame = frame(payload, lastHash)
            if (channel.size() + frame.size > LEDGER_MAX_FILE_BYTES) {
                throw IllegalStateException("Ledger reached its configured size limit")
            }
            channel.position(channel.size())
            writeFully(channel, ByteBuffer.wrap(frame))
            channel.force(true)
            records.add(payload.clone())
            lastHash = frame.copyOfRange(frame.size - LEDGER_HASH_BYTES, frame.size)
        }

        private fun recover() {
            val size = channel.size()
            if (size > LEDGER_MAX_FILE_BYTES) throw IllegalStateException("Ledger exceeds its configured size limit")
            var offset = 0L
            while (offset < size) {
                val remaining = size - offset
                if (remaining < LEDGER_HEADER_BYTES) {
                    channel.truncate(offset)
                    channel.force(true)
                    break
                }
                val header = ByteBuffer.allocate(LEDGER_HEADER_BYTES)
                readFully(channel, header, offset)
                header.flip()
                val magic = header.int
                val version = header.int
                val length = header.int
                if (magic != LEDGER_MAGIC || version != LEDGER_VERSION ||
                    length !in 1..LEDGER_MAX_RECORD_BYTES) {
                    throw IllegalStateException("Ledger frame header is corrupt")
                }
                val frameSize = LEDGER_HEADER_BYTES.toLong() + LEDGER_HASH_BYTES + length + LEDGER_HASH_BYTES
                if (remaining < frameSize) {
                    channel.truncate(offset)
                    channel.force(true)
                    break
                }
                val previousHash = ByteArray(LEDGER_HASH_BYTES)
                val payload = ByteArray(length)
                val storedHash = ByteArray(LEDGER_HASH_BYTES)
                readFully(channel, ByteBuffer.wrap(previousHash), offset + LEDGER_HEADER_BYTES)
                readFully(channel, ByteBuffer.wrap(payload), offset + LEDGER_HEADER_BYTES + LEDGER_HASH_BYTES)
                readFully(channel, ByteBuffer.wrap(storedHash),
                    offset + LEDGER_HEADER_BYTES + LEDGER_HASH_BYTES + length)
                if (!MessageDigest.isEqual(previousHash, lastHash)) {
                    throw IllegalStateException("Ledger hash-chain predecessor mismatch")
                }
                val expected = digest(previousHash, payload)
                if (!MessageDigest.isEqual(storedHash, expected)) {
                    throw IllegalStateException("Ledger record digest mismatch")
                }
                records.add(payload)
                lastHash = storedHash
                offset += frameSize
            }
            channel.position(channel.size())
        }
    }

    private fun frame(payload: ByteArray, previousHash: ByteArray): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(LEDGER_MAGIC)
            out.writeInt(LEDGER_VERSION)
            out.writeInt(payload.size)
            out.write(previousHash)
            out.write(payload)
            out.write(digest(previousHash, payload))
        }
        return bytes.toByteArray()
    }

    private fun digest(previousHash: ByteArray, payload: ByteArray): ByteArray {
        val domain = LEDGER_DOMAIN.toByteArray(Charsets.UTF_8)
        val input = ByteArrayOutputStream()
        DataOutputStream(input).use { out ->
            out.writeInt(domain.size)
            out.write(domain)
            out.writeInt(LEDGER_VERSION)
            out.write(previousHash)
            out.writeInt(payload.size)
            out.write(payload)
        }
        return MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
    }

    private fun writeFully(channel: FileChannel, buffer: ByteBuffer) {
        while (buffer.hasRemaining()) channel.write(buffer)
    }

    private fun readFully(channel: FileChannel, buffer: ByteBuffer, position: Long) {
        var offset = position
        while (buffer.hasRemaining()) {
            val read = channel.read(buffer, offset)
            if (read < 0) throw IOException("Unexpected end of ledger")
            if (read == 0) continue
            offset += read
        }
    }

    companion object {
        private val locks = ConcurrentHashMap<Path, ReentrantLock>()
    }
}

/**
 * Legacy file-backed per-request replay ledger retained for migration comparison only.
 * The Stage 5 coordinator no longer uses it: authenticated session sequence windows
 * provide bounded replay state that expires with the active session. Do not wire this
 * adapter into new execution paths. Expired records remain physically retained.
 */
@Deprecated("Legacy migration/reference adapter; use EphemeralSessionRegistry per-session sequence windows")
class LegacyFileReplayGuard(
    path: Path,
    private val clock: Clock = Clock.systemUTC(),
    permissionVerifier: LedgerPermissionVerifier? = null
) {
    private val ledger = DurableRecordFile(path, permissionVerifier)

    fun claimOnce(requestId: Identifier, expiresAt: Instant): Boolean =
        ledger.exclusive { tx ->
            val now = clock.instant()
            var alreadyClaimed = false
            tx.records().forEach { bytes ->
                val entry = decodeReplayEntry(bytes)
                if (entry.expiresAt.isAfter(now) && entry.requestId == requestId.value()) {
                    alreadyClaimed = true
                }
            }
            // Expired entries are ignored but never compacted in place. Destructive
            // rewrite could lose replay history after a crash; capacity exhaustion
            // therefore fails closed until a separately qualified segment protocol exists.
            if (alreadyClaimed) return@exclusive false
            if (!expiresAt.isAfter(now)) return@exclusive false
            tx.append(encodeReplayEntry(requestId.value(), expiresAt))
            true
        }

    private data class ReplayEntry(val requestId: String, val expiresAt: Instant)

    private fun encodeReplayEntry(id: String, expiry: Instant): ByteArray {
        require(id.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,119}")))
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeUTF("studio.replay-entry.v1")
            out.writeUTF(id)
            out.writeLong(expiry.epochSecond)
            out.writeInt(expiry.nano)
        }
        return bytes.toByteArray()
    }

    private fun decodeReplayEntry(bytes: ByteArray): ReplayEntry {
        val input = DataInputStream(ByteArrayInputStream(bytes))
        require(input.readUTF() == "studio.replay-entry.v1")
        val id = input.readUTF()
        require(id.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,119}")))
        val expiry = Instant.ofEpochSecond(input.readLong(), input.readInt().toLong())
        require(input.available() == 0)
        return ReplayEntry(id, expiry)
    }
}

/**
 * Durable, redacted audit sink. The sink accepts only bounded identifiers and
 * fixed outcome vocabulary; it never stores request payloads, arguments,
 * credentials, headers or remote response content.
 */
class FileAuditSink(
    path: Path,
    permissionVerifier: LedgerPermissionVerifier? = null
) : AuditSink {
    private val ledger = DurableRecordFile(path, permissionVerifier)

    override fun append(event: AuditEvent): Boolean = try {
        requireToken(event.requestId)
        requireToken(event.operationId)
        requireToken(event.adapterId)
        require(event.policyReference.length in 1..160 &&
            event.policyReference.matches(Regex("[A-Za-z0-9._:-]+")))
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
        ledger.exclusive { it.append(bytes.toByteArray()) }
        true
    } catch (_: Exception) {
        false
    }

    private fun requireToken(value: String) {
        require(value.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,119}")))
    }
}
