package org.studio.coordinator

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.time.Instant
import java.util.Collections
import java.util.TreeMap

private const val TRUST_MANIFEST_DOMAIN = "studio.trust.manifest.v1"
private const val TRUST_SIGNATURE_DOMAIN = "studio.trust.manifest.signature.v1"
private const val TRUST_ALGORITHM_ED25519 = "Ed25519"
private const val MAX_TRUST_MANIFEST_BYTES = 65_536
private const val MAX_TRUST_BODY_BYTES = 60_000
private const val MAX_TRUST_SIGNERS = 128
private const val MAX_TRUST_STRING_BYTES = 256
private const val MAX_TRUST_PUBLIC_KEY_BYTES = 256
private const val MAX_TRUST_REASON_BYTES = 128
private val TRUST_ID_PATTERN = Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,63}")

enum class TrustSignerStatus { ACTIVE, REVOKED }
enum class TrustRollbackCapability { ROLLBACK_RESISTANT, ROLLBACK_DETECTING_ONLY, UNQUALIFIED }

/** A public purpose-scoped signer record. No private key material is accepted or stored. */
class TrustSignerRecord(
    val keyId: String,
    val algorithm: String,
    publicKeyEncoded: ByteArray,
    val purpose: String,
    val status: TrustSignerStatus,
    val validFrom: Instant,
    val validUntil: Instant,
    val revocationEffectiveAt: Instant? = null,
    val revocationReason: String? = null
) {
    private val encodedKey = publicKeyEncoded.clone()
    val publicKeyEncoded: ByteArray get() = encodedKey.clone()

    init {
        require(TRUST_ID_PATTERN.matches(keyId))
        require(algorithm == TRUST_ALGORITHM_ED25519) { "Unsupported signer algorithm" }
        require(purpose in setOf("approval-signing", "admission-ticket-signing")) {
            "Unsupported signer purpose"
        }
        require(encodedKey.isNotEmpty() && encodedKey.size <= MAX_TRUST_PUBLIC_KEY_BYTES)
        require(validUntil.isAfter(validFrom))
        require((status == TrustSignerStatus.REVOKED) == (revocationEffectiveAt != null))
        require(revocationReason == null || revocationReason.toByteArray(StandardCharsets.UTF_8).size <= MAX_TRUST_REASON_BYTES)
        require(status != TrustSignerStatus.ACTIVE || revocationReason == null)
    }

    override fun equals(other: Any?): Boolean =
        other is TrustSignerRecord &&
            keyId == other.keyId && algorithm == other.algorithm &&
            MessageDigest.isEqual(encodedKey, other.encodedKey) &&
            purpose == other.purpose && status == other.status &&
            validFrom == other.validFrom && validUntil == other.validUntil &&
            revocationEffectiveAt == other.revocationEffectiveAt &&
            revocationReason == other.revocationReason

    override fun hashCode(): Int = 31 * keyId.hashCode() + encodedKey.contentHashCode()
}

/** Immutable signed trust manifest. Its binary representation is canonical and bounded. */
class TrustManifest private constructor(
    val trustDomainId: String,
    val generation: Long,
    val issuedAt: Instant,
    val notBefore: Instant,
    val expiresAt: Instant,
    val rootKeyId: String,
    previousManifestSha256: ByteArray?,
    signers: List<TrustSignerRecord>,
    signatureBytes: ByteArray
) {
    private val previousDigest = previousManifestSha256?.clone()
    val previousManifestSha256: ByteArray? get() = previousDigest?.clone()
    val signers: List<TrustSignerRecord> = Collections.unmodifiableList(signers.toList())
    private val signature = signatureBytes.clone()
    val signatureBytes: ByteArray get() = signature.clone()

    init {
        require(TRUST_ID_PATTERN.matches(trustDomainId))
        require(generation > 0)
        require(!notBefore.isBefore(issuedAt.minusSeconds(300)))
        require(expiresAt.isAfter(notBefore) && expiresAt.isAfter(issuedAt))
        require(TRUST_ID_PATTERN.matches(rootKeyId))
        require(previousDigest == null || previousDigest.size == 32)
        require((generation == 1L) == (previousDigest == null))
        require(this.signers.size in 1..MAX_TRUST_SIGNERS)
        require(this.signers.map { it.keyId }.distinct().size == this.signers.size)
        require(this.signers.map { it.keyId } == this.signers.map { it.keyId }.sorted())
        require(signature.size == 64)
    }

    fun encode(): ByteArray {
        val body = encodeBody()
        val output = ByteArrayOutputStream()
        DataOutputStream(output).use { out ->
            out.writeInt(body.size)
            out.write(body)
            out.writeInt(signature.size)
            out.write(signature)
        }
        return output.toByteArray().also {
            require(it.size <= MAX_TRUST_MANIFEST_BYTES) { "Trust manifest exceeds size limit" }
        }
    }

    fun digestSha256Hex(): String =
        MessageDigest.getInstance("SHA-256").digest(encode()).joinToString("") { "%02x".format(it) }

    fun verifyRootSignature(rootPublicKey: PublicKey): Boolean = try {
        if (!rootPublicKey.algorithm.equals("Ed25519", ignoreCase = true) &&
            !rootPublicKey.algorithm.equals("EdDSA", ignoreCase = true)) return false
        val verifier = Signature.getInstance(TRUST_ALGORITHM_ED25519)
        verifier.initVerify(rootPublicKey)
        verifier.update(signatureInput(encodeBody()))
        verifier.verify(signature)
    } catch (_: Exception) {
        false
    }

    private fun encodeBody(): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            writeString(out, TRUST_MANIFEST_DOMAIN, MAX_TRUST_STRING_BYTES)
            writeString(out, trustDomainId, MAX_TRUST_STRING_BYTES)
            out.writeLong(generation)
            writeInstant(out, issuedAt)
            writeInstant(out, notBefore)
            writeInstant(out, expiresAt)
            writeString(out, rootKeyId, MAX_TRUST_STRING_BYTES)
            val previous = previousDigest
            out.writeBoolean(previous != null)
            if (previous != null) out.write(previous)
            out.writeInt(signers.size)
            signers.forEach { signer ->
                writeString(out, signer.keyId, MAX_TRUST_STRING_BYTES)
                writeString(out, signer.algorithm, MAX_TRUST_STRING_BYTES)
                val publicKey = signer.publicKeyEncoded
                out.writeInt(publicKey.size)
                out.write(publicKey)
                writeString(out, signer.purpose, MAX_TRUST_STRING_BYTES)
                writeString(out, signer.status.name, MAX_TRUST_STRING_BYTES)
                writeInstant(out, signer.validFrom)
                writeInstant(out, signer.validUntil)
                writeNullableInstant(out, signer.revocationEffectiveAt)
                writeNullableString(out, signer.revocationReason, MAX_TRUST_REASON_BYTES)
            }
        }
        return bytes.toByteArray().also {
            require(it.size <= MAX_TRUST_BODY_BYTES) { "Trust manifest body exceeds size limit" }
        }
    }

    companion object {
        fun sign(
            trustDomainId: String,
            generation: Long,
            issuedAt: Instant,
            notBefore: Instant,
            expiresAt: Instant,
            rootKeyId: String,
            previousManifestSha256: ByteArray?,
            signers: List<TrustSignerRecord>,
            rootPrivateKey: PrivateKey
        ): TrustManifest {
            val ordered = signers.sortedBy { it.keyId }
            val unsigned = TrustManifest(
                trustDomainId, generation, issuedAt, notBefore, expiresAt,
                rootKeyId, previousManifestSha256, ordered, ByteArray(64)
            )
            val signer = Signature.getInstance(TRUST_ALGORITHM_ED25519)
            signer.initSign(rootPrivateKey)
            signer.update(signatureInput(unsigned.encodeBody()))
            return TrustManifest(
                trustDomainId, generation, issuedAt, notBefore, expiresAt,
                rootKeyId, previousManifestSha256, ordered, signer.sign()
            )
        }

        fun decode(encoded: ByteArray): TrustManifest {
            require(encoded.size in 1..MAX_TRUST_MANIFEST_BYTES) { "Invalid trust manifest size" }
            val input = DataInputStream(ByteArrayInputStream(encoded))
            val bodyLength = input.readInt()
            require(bodyLength in 1..MAX_TRUST_BODY_BYTES)
            val body = ByteArray(bodyLength)
            input.readFully(body)
            val signatureLength = input.readInt()
            require(signatureLength == 64)
            val signature = ByteArray(signatureLength)
            input.readFully(signature)
            require(input.available() == 0) { "Trailing trust manifest bytes" }

            val bodyInput = DataInputStream(ByteArrayInputStream(body))
            require(readString(bodyInput, MAX_TRUST_STRING_BYTES) == TRUST_MANIFEST_DOMAIN) {
                "Unknown trust manifest domain"
            }
            val trustDomain = readString(bodyInput, MAX_TRUST_STRING_BYTES)
            val generation = bodyInput.readLong()
            val issuedAt = readInstant(bodyInput)
            val notBefore = readInstant(bodyInput)
            val expiresAt = readInstant(bodyInput)
            val rootKeyId = readString(bodyInput, MAX_TRUST_STRING_BYTES)
            val previous = if (bodyInput.readBoolean()) ByteArray(32).also { bodyInput.readFully(it) } else null
            val count = bodyInput.readInt()
            require(count in 1..MAX_TRUST_SIGNERS)
            val records = ArrayList<TrustSignerRecord>(count)
            repeat(count) {
                val keyId = readString(bodyInput, MAX_TRUST_STRING_BYTES)
                val algorithm = readString(bodyInput, MAX_TRUST_STRING_BYTES)
                val keyLength = bodyInput.readInt()
                require(keyLength in 1..MAX_TRUST_PUBLIC_KEY_BYTES)
                val publicKey = ByteArray(keyLength)
                bodyInput.readFully(publicKey)
                val purpose = readString(bodyInput, MAX_TRUST_STRING_BYTES)
                val status = TrustSignerStatus.valueOf(readString(bodyInput, MAX_TRUST_STRING_BYTES))
                val validFrom = readInstant(bodyInput)
                val validUntil = readInstant(bodyInput)
                val revokedAt = readNullableInstant(bodyInput)
                val reason = readNullableString(bodyInput, MAX_TRUST_REASON_BYTES)
                records += TrustSignerRecord(
                    keyId, algorithm, publicKey, purpose, status,
                    validFrom, validUntil, revokedAt, reason
                )
            }
            require(bodyInput.available() == 0) { "Trailing trust manifest body bytes" }
            val result = TrustManifest(
                trustDomain, generation, issuedAt, notBefore, expiresAt,
                rootKeyId, previous, records, signature
            )
            require(MessageDigest.isEqual(encoded, result.encode())) { "Non-canonical trust manifest" }
            return result
        }
    }
}

private fun signatureInput(body: ByteArray): ByteArray {
    val output = ByteArrayOutputStream()
    DataOutputStream(output).use { out ->
        writeString(out, TRUST_SIGNATURE_DOMAIN, MAX_TRUST_STRING_BYTES)
        out.writeInt(body.size)
        out.write(body)
    }
    return output.toByteArray()
}

private fun writeString(out: DataOutputStream, value: String, maxBytes: Int) {
    val bytes = value.toByteArray(StandardCharsets.UTF_8)
    require(bytes.size <= maxBytes)
    out.writeInt(bytes.size)
    out.write(bytes)
}

private fun readString(input: DataInputStream, maxBytes: Int): String {
    val length = input.readInt()
    require(length in 0..maxBytes)
    val bytes = ByteArray(length)
    input.readFully(bytes)
    return StandardCharsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes)).toString()
}

private fun writeInstant(out: DataOutputStream, value: Instant) {
    out.writeLong(value.epochSecond)
    out.writeInt(value.nano)
}

private fun readInstant(input: DataInputStream): Instant =
    Instant.ofEpochSecond(input.readLong(), input.readInt().toLong())

private fun writeNullableInstant(out: DataOutputStream, value: Instant?) {
    out.writeBoolean(value != null)
    if (value != null) writeInstant(out, value)
}

private fun readNullableInstant(input: DataInputStream): Instant? =
    if (input.readBoolean()) readInstant(input) else null

private fun writeNullableString(out: DataOutputStream, value: String?, maxBytes: Int) {
    out.writeBoolean(value != null)
    if (value != null) writeString(out, value, maxBytes)
}

private fun readNullableString(input: DataInputStream, maxBytes: Int): String? =
    if (input.readBoolean()) readString(input, maxBytes) else null

data class TrustState(
    val trustDomainId: String,
    val generation: Long,
    val manifestSha256Hex: String
) {
    init {
        require(TRUST_ID_PATTERN.matches(trustDomainId))
        require(generation > 0)
        require(manifestSha256Hex.matches(Regex("[0-9a-f]{64}")))
    }
}

/** A normal file or database must not claim rollback resistance without platform evidence. */
interface TrustStateStore {
    val rollbackCapability: TrustRollbackCapability
    fun current(): TrustState?
    /** Atomic compare-and-set. expected=null means this is the first accepted manifest. */
    fun compareAndSet(expected: TrustState?, next: TrustState): Boolean
}

/** Test fixture only. It is deliberately UNQUALIFIED and must never be used in production composition. */
class InMemoryTrustStateStore : TrustStateStore {
    private var state: TrustState? = null
    override val rollbackCapability = TrustRollbackCapability.UNQUALIFIED

    @Synchronized
    override fun current(): TrustState? = state

    @Synchronized
    override fun compareAndSet(expected: TrustState?, next: TrustState): Boolean {
        if (state != expected) return false
        if (expected == null) {
            if (next.generation != 1L) return false
        } else {
            if (next.trustDomainId != expected.trustDomainId) return false
            if (next.generation != expected.generation + 1L) return false
        }
        state = next
        return true
    }
}

/** Registry returned only after root signature, manifest semantics and state transition succeed. */
class VerifiedSignerRegistry private constructor(
    val trustDomainId: String,
    val manifestGeneration: Long,
    val manifestExpiresAt: Instant,
    private val approvalKeys: Map<String, PublicKey>,
    private val signerRecords: Map<String, TrustSignerRecord>
) {
    fun signingKey(keyId: String, requiredPurpose: String): PublicKey? {
        val record = signerRecords[keyId] ?: return null
        if (record.status != TrustSignerStatus.ACTIVE || record.purpose != requiredPurpose) return null
        return approvalKeys[keyId]
    }
    fun approvalKey(keyId: String): PublicKey? = signingKey(keyId, "approval-signing")
    fun signerRecord(keyId: String): TrustSignerRecord? = signerRecords[keyId]
    fun approvalKeys(): Map<String, PublicKey> =
        approvalKeys.filterKeys { signerRecords[it]?.purpose == "approval-signing" }

    companion object {
        fun accept(
            encodedManifest: ByteArray,
            pinnedRootKeyId: String,
            pinnedRootPublicKey: PublicKey,
            stateStore: TrustStateStore,
            now: Instant,
            requireRollbackResistance: Boolean = true
        ): VerifiedSignerRegistry {
            require(TRUST_ID_PATTERN.matches(pinnedRootKeyId))
            if (requireRollbackResistance &&
                stateStore.rollbackCapability != TrustRollbackCapability.ROLLBACK_RESISTANT) {
                throw IllegalStateException("Trust state store is not rollback-resistant")
            }
            val manifest = TrustManifest.decode(encodedManifest)
            require(manifest.rootKeyId == pinnedRootKeyId) { "Unexpected trust root identifier" }
            require(manifest.verifyRootSignature(pinnedRootPublicKey)) { "Invalid trust manifest signature" }
            require(!now.isBefore(manifest.notBefore) && now.isBefore(manifest.expiresAt)) {
                "Trust manifest is outside its validity interval"
            }
            require(!manifest.issuedAt.isAfter(now.plusSeconds(30))) { "Trust manifest is future-dated" }

            val previous = stateStore.current()
            if (previous == null) {
                require(manifest.generation == 1L && manifest.previousManifestSha256 == null) {
                    "Initial trust manifest must be generation one without a predecessor"
                }
            } else {
                require(manifest.trustDomainId == previous.trustDomainId)
                require(manifest.generation == previous.generation + 1L) {
                    "Trust manifest generation is not the next generation"
                }
                val expectedPrevious = previous.manifestSha256Hex
                val actualPrevious = manifest.previousManifestSha256
                    ?.joinToString("") { "%02x".format(it) }
                require(actualPrevious == expectedPrevious) { "Trust manifest predecessor mismatch" }
            }

            val active = TreeMap<String, PublicKey>()
            val activeRecords = TreeMap<String, TrustSignerRecord>()
            manifest.signers.forEach { record ->
                if (record.status == TrustSignerStatus.ACTIVE &&
                    !now.isBefore(record.validFrom) && now.isBefore(record.validUntil)) {
                    val key = KeyFactory.getInstance(TRUST_ALGORITHM_ED25519)
                        .generatePublic(X509EncodedKeySpec(record.publicKeyEncoded))
                    require(key.algorithm.equals("Ed25519", ignoreCase = true) ||
                        key.algorithm.equals("EdDSA", ignoreCase = true))
                    require(active.put(record.keyId, key) == null)
                    require(activeRecords.put(record.keyId, record) == null)
                }
            }
            val digest = manifest.digestSha256Hex()
            val next = TrustState(manifest.trustDomainId, manifest.generation, digest)
            check(stateStore.compareAndSet(previous, next)) { "Trust state changed concurrently or could not be committed" }

            return VerifiedSignerRegistry(
                manifest.trustDomainId, manifest.generation, manifest.expiresAt,
                Collections.unmodifiableMap(active), Collections.unmodifiableMap(activeRecords)
            )
        }
    }
}

/** Production-facing verifier resolves approval keys only from an accepted manifest registry. */
class ManifestBackedApprovalVerifier(
    private val registryProvider: () -> VerifiedSignerRegistry?
) : ApprovalVerifier {
    override fun verify(
        reference: String,
        request: OperationRequest,
        policyReference: String,
        now: Instant
    ): Boolean {
        val registry = registryProvider() ?: return false
        if (reference.length !in 1..8192) return false
        val keyId = reference.substringBefore('.', missingDelimiterValue = "")
        val key = registry.approvalKey(keyId) ?: return false
        val record = registry.signerRecord(keyId) ?: return false
        if (!now.isBefore(registry.manifestExpiresAt)) return false
        if (now.isBefore(record.validFrom) || !now.isBefore(record.validUntil)) return false
        return try {
            val parts = reference.split('.')
            if (parts.size != 3) return false
            val payload = java.util.Base64.getUrlDecoder().decode(parts[1])
            val statement = ApprovalStatementCodec.decode(payload)
            if (statement.issuedAt.isBefore(record.validFrom) ||
                !statement.issuedAt.isBefore(record.validUntil)) return false
            SignedApprovalVerifier(mapOf(keyId to key))
                .verify(reference, request, policyReference, now)
        } catch (_: Exception) {
            false
        }
    }
}
