package org.studio.coordinator

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.time.Instant
import java.util.Base64
import java.util.Collections
import java.util.TreeMap

private const val APPROVAL_DOMAIN = "studio.approval.statement.v2"
private const val MAX_APPROVAL_REFERENCE_CHARS = 8192
private const val MAX_APPROVAL_PAYLOAD_BYTES = 4096
private const val MAX_APPROVAL_SIGNATURE_BYTES = 128
private const val MAX_APPROVAL_STRING_BYTES = 512
private const val MAX_APPROVAL_ARGUMENTS = 32

/**
 * Canonical, request-bound approval statement. The statement binds the complete
 * bounded argument map and SHA-256 digest of the request payload as well as the
 * principal, operation, action, resource, scope, request ID, policy reference
 * and request validity interval.
 */
class ApprovalStatement(
    val requestId: String,
    val principalId: String,
    val principalKind: PrincipalKind,
    val operationId: String,
    val actionId: String,
    val resourceId: String,
    val resourceType: String,
    val scope: String,
    val sessionSequence: Long,
    sessionBindingSha256: ByteArray,
    val issuedAt: Instant,
    val expiresAt: Instant,
    val policyReference: String,
    arguments: Map<String, String>,
    payloadSha256: ByteArray
) {
    val arguments: Map<String, String> = Collections.unmodifiableMap(TreeMap(arguments))
    private val sessionBindingDigest = sessionBindingSha256.clone()
    val sessionBindingSha256: ByteArray get() = sessionBindingDigest.clone()
    private val payloadDigest = payloadSha256.clone()
    val payloadSha256: ByteArray get() = payloadDigest.clone()

    init {
        require(requestId.isNotBlank() && principalId.isNotBlank())
        require(operationId.isNotBlank() && actionId.isNotBlank())
        require(resourceId.isNotBlank() && resourceType.isNotBlank())
        require(scope.isNotBlank() && policyReference.isNotBlank())
        require(sessionSequence > 0L)
        require(sessionBindingDigest.size == 32)
        require(expiresAt.isAfter(issuedAt))
        require(arguments.size <= MAX_APPROVAL_ARGUMENTS)
        require(arguments.keys.all { it.isNotBlank() && it.length <= 64 })
        require(arguments.values.all { it.length <= 2048 })
        require(payloadDigest.size == 32)
    }

    override fun equals(other: Any?): Boolean =
        other is ApprovalStatement &&
            requestId == other.requestId &&
            principalId == other.principalId &&
            principalKind == other.principalKind &&
            operationId == other.operationId &&
            actionId == other.actionId &&
            resourceId == other.resourceId &&
            resourceType == other.resourceType &&
            scope == other.scope &&
            sessionSequence == other.sessionSequence &&
            MessageDigest.isEqual(sessionBindingDigest, other.sessionBindingDigest) &&
            issuedAt == other.issuedAt &&
            expiresAt == other.expiresAt &&
            policyReference == other.policyReference &&
            arguments == other.arguments &&
            MessageDigest.isEqual(payloadDigest, other.payloadDigest)

    override fun hashCode(): Int = 31 * (31 * requestId.hashCode() + sessionSequence.hashCode()) +
        31 * sessionBindingDigest.contentHashCode() + payloadDigest.contentHashCode()

    companion object {
        fun fromRequest(
            request: OperationRequest,
            policyReference: String
        ): ApprovalStatement {
            val payloadDigest = MessageDigest.getInstance("SHA-256").digest(request.payload())
            val sessionBinding = MessageDigest.getInstance("SHA-256")
                .digest(request.sessionCredential().toByteArray(StandardCharsets.US_ASCII))
            return ApprovalStatement(
                request.requestId, request.principalId, request.principalKind,
                request.operationId, request.actionId, request.resourceId,
                request.resourceType, request.scope, request.sequence, sessionBinding,
                request.issuedAt, request.expiresAt, policyReference,
                request.arguments.toSortedMap(), payloadDigest
            )
        }
    }
}

/** Stable length-prefixed binary encoding; never uses locale-dependent text formatting. */
object ApprovalStatementCodec {
    fun encode(statement: ApprovalStatement): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            writeString(out, APPROVAL_DOMAIN)
            writeString(out, statement.requestId)
            writeString(out, statement.principalId)
            writeString(out, statement.principalKind.name)
            writeString(out, statement.operationId)
            writeString(out, statement.actionId)
            writeString(out, statement.resourceId)
            writeString(out, statement.resourceType)
            writeString(out, statement.scope)
            out.writeLong(statement.sessionSequence)
            out.writeInt(statement.sessionBindingSha256.size)
            out.write(statement.sessionBindingSha256)
            writeInstant(out, statement.issuedAt)
            writeInstant(out, statement.expiresAt)
            writeString(out, statement.policyReference)
            val sorted = statement.arguments.toSortedMap()
            out.writeInt(sorted.size)
            sorted.forEach { (key, value) -> writeString(out, key); writeString(out, value) }
            out.writeInt(statement.payloadSha256.size)
            out.write(statement.payloadSha256)
        }
        return bytes.toByteArray().also {
            require(it.size <= MAX_APPROVAL_PAYLOAD_BYTES) { "Approval statement exceeds size limit" }
        }
    }

    fun decode(bytes: ByteArray): ApprovalStatement {
        require(bytes.size in 1..MAX_APPROVAL_PAYLOAD_BYTES) { "Invalid approval payload size" }
        val input = DataInputStream(ByteArrayInputStream(bytes))
        val domain = readString(input)
        require(domain == APPROVAL_DOMAIN) { "Unknown approval statement domain" }
        val requestId = readString(input)
        val principalId = readString(input)
        val principalKind = PrincipalKind.valueOf(readString(input))
        val operationId = readString(input)
        val actionId = readString(input)
        val resourceId = readString(input)
        val resourceType = readString(input)
        val scope = readString(input)
        val sessionSequence = input.readLong()
        val sessionBindingLength = input.readInt()
        require(sessionBindingLength == 32) { "Invalid session binding digest length" }
        val sessionBinding = ByteArray(sessionBindingLength)
        input.readFully(sessionBinding)
        val issuedAt = readInstant(input)
        val expiresAt = readInstant(input)
        val policyReference = readString(input)
        val count = input.readInt()
        require(count in 0..MAX_APPROVAL_ARGUMENTS) { "Invalid argument count" }
        val arguments = LinkedHashMap<String, String>()
        repeat(count) {
            val key = readString(input)
            val value = readString(input)
            require(arguments.put(key, value) == null) { "Duplicate argument key" }
        }
        val digestLength = input.readInt()
        require(digestLength == 32) { "Invalid payload digest length" }
        val digest = ByteArray(digestLength)
        input.readFully(digest)
        require(input.available() == 0) { "Trailing approval payload data" }
        val statement = ApprovalStatement(
            requestId, principalId, principalKind, operationId, actionId,
            resourceId, resourceType, scope, sessionSequence, sessionBinding,
            issuedAt, expiresAt, policyReference, arguments, digest
        )
        require(MessageDigest.isEqual(bytes, encode(statement))) { "Non-canonical approval statement" }
        return statement
    }

    internal fun signingInput(keyId: String, payload: ByteArray): ByteArray {
        require(keyId.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,63}")))
        require(payload.size in 1..MAX_APPROVAL_PAYLOAD_BYTES)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            writeString(out, "studio.approval.signature.v2")
            writeString(out, keyId)
            out.writeInt(payload.size)
            out.write(payload)
        }
        return bytes.toByteArray()
    }

    private fun writeString(out: DataOutputStream, value: String) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        require(bytes.size <= MAX_APPROVAL_STRING_BYTES) { "Approval field exceeds size limit" }
        out.writeInt(bytes.size)
        out.write(bytes)
    }

    private fun readString(input: DataInputStream): String {
        val length = input.readInt()
        require(length in 0..MAX_APPROVAL_STRING_BYTES) { "Invalid approval string length" }
        val bytes = ByteArray(length)
        input.readFully(bytes)
        return StandardCharsets.UTF_8.newDecoder()
            .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
    }

    private fun writeInstant(out: DataOutputStream, value: Instant) {
        out.writeLong(value.epochSecond)
        out.writeInt(value.nano)
    }

    private fun readInstant(input: DataInputStream): Instant =
        Instant.ofEpochSecond(input.readLong(), input.readInt().toLong())
}

/**
 * Verifies Ed25519 approval references against a preloaded, trusted key map.
 * Key provisioning, revocation, rotation and trust-root authentication belong
 * to the composition root and are intentionally not inferred here.
 *
 * Reference syntax: keyId.base64url(payload).base64url(signature)
 */
class SignedApprovalVerifier(trustedKeys: Map<String, PublicKey>) : ApprovalVerifier {
    private val keys = trustedKeys.toMap()

    init {
        require(keys.isNotEmpty()) { "At least one trusted approval key is required" }
        keys.forEach { (id, key) ->
            require(id.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,63}")))
            require(key.algorithm.equals("Ed25519", ignoreCase = true) ||
                key.algorithm.equals("EdDSA", ignoreCase = true)) {
                "Approval key must be Ed25519"
            }
        }
    }

    override fun verify(
        reference: String,
        request: OperationRequest,
        policyReference: String,
        now: Instant
    ): Boolean {
        if (reference.length !in 1..MAX_APPROVAL_REFERENCE_CHARS) return false
        val parts = reference.split('.')
        if (parts.size != 3) return false
        val keyId = parts[0]
        val key = keys[keyId] ?: return false
        return try {
            val decoder = Base64.getUrlDecoder()
            val payload = decoder.decode(parts[1])
            val signatureBytes = decoder.decode(parts[2])
            if (payload.size !in 1..MAX_APPROVAL_PAYLOAD_BYTES) return false
            if (signatureBytes.size != 64) return false
            val statement = ApprovalStatementCodec.decode(payload)
            if (statement.issuedAt.isAfter(now.plusSeconds(30))) return false
            if (!now.isBefore(statement.expiresAt)) return false
            if (statement.expiresAt.isAfter(request.expiresAt)) return false
            if (statement != ApprovalStatement.fromRequest(request, policyReference)) return false
            val verifier = Signature.getInstance("Ed25519")
            verifier.initVerify(key)
            verifier.update(ApprovalStatementCodec.signingInput(keyId, payload))
            verifier.verify(signatureBytes)
        } catch (_: Exception) {
            false
        }
    }
}
