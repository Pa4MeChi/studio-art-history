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
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.PosixFilePermission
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

private class DurableRecordFile(private val path: Path) {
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
            FileChannel.open(
                lockPath,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS
            ).use { lockChannel ->
                restrictPermissionsIfSupported(lockPath)
                lockChannel.lock().use {
                    FileChannel.open(
                        dataPath,
                        StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE,
                        LinkOption.NOFOLLOW_LINKS
                    ).use { dataChannel ->
                        restrictPermissionsIfSupported(dataPath)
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

    private fun restrictPermissionsIfSupported(file: Path) {
        try {
            if (Files.getFileStore(file).supportsFileAttributeView("posix")) {
                Files.setPosixFilePermissions(
                    file, setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
                )
            }
        } catch (e: UnsupportedOperationException) {
            // Platform does not expose POSIX permissions. The deployment must provision ACLs.
        }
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

        fun rewrite(payloads: List<ByteArray>) {
            channel.truncate(0)
            channel.position(0)
            records.clear()
            lastHash = ByteArray(LEDGER_HASH_BYTES)
            payloads.forEach { payload ->
                require(payload.size in 1..LEDGER_MAX_RECORD_BYTES)
                val frame = frame(payload, lastHash)
                if (channel.size() + frame.size > LEDGER_MAX_FILE_BYTES) {
                    throw IllegalStateException("Compacted ledger exceeds its configured size limit")
                }
                channel.position(channel.size())
                writeFully(channel, ByteBuffer.wrap(frame))
                records.add(payload.clone())
                lastHash = frame.copyOfRange(frame.size - LEDGER_HASH_BYTES, frame.size)
            }
            channel.force(true)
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
 * File-backed replay guard. Each accepted request ID is forced to the storage
 * device before true is returned. Expired records are compacted under the same
 * inter-process lock. The parent directory must be provisioned and trusted.
 */
class FileReplayGuard(
    path: Path,
    private val clock: Clock = Clock.systemUTC()
) : Arbiter.RequestReplayGuard {
    private val ledger = DurableRecordFile(path)

    override fun claimOnce(requestId: Identifier, expiresAt: Instant): Boolean =
        ledger.exclusive { tx ->
            val now = clock.instant()
            val active = ArrayList<ByteArray>()
            var alreadyClaimed = false
            tx.records().forEach { bytes ->
                val entry = decodeReplayEntry(bytes)
                if (entry.expiresAt.isAfter(now)) {
                    active.add(bytes)
                    if (entry.requestId == requestId.value()) alreadyClaimed = true
                }
            }
            if (active.size != tx.records().size) tx.rewrite(active)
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
class FileAuditSink(path: Path) : AuditSink {
    private val ledger = DurableRecordFile(path)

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
