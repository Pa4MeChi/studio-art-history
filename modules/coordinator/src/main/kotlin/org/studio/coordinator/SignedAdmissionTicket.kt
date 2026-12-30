package org.studio.coordinator

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.time.Instant
import java.util.Base64
import java.util.LinkedHashSet

private const val ADMISSION_TICKET_DOMAIN = "studio.admission.ticket.v2"
private const val ADMISSION_TICKET_SIGNATURE_DOMAIN = "studio.admission.ticket.signature.v2"
private const val MAX_ADMISSION_TICKET_PAYLOAD = 2048
private const val MAX_ADMISSION_TICKET_REFERENCE = 4096
private const val MAX_ADMISSION_TICKET_FIELD = 256
private const val MAX_ADMISSION_TICKET_SCOPES = 32

private fun principalKindCode(kind: PrincipalKind): Int = when (kind) {
    PrincipalKind.HUMAN -> 1
    PrincipalKind.MODULE -> 2
    PrincipalKind.SERVICE -> 3
}

private fun principalKindFromCode(code: Int): PrincipalKind = when (code) {
    1 -> PrincipalKind.HUMAN
    2 -> PrincipalKind.MODULE
    3 -> PrincipalKind.SERVICE
    else -> throw IllegalArgumentException("Unknown admission principal kind")
}

/** Canonical, bounded binary encoding for signed admission claims. */
object AdmissionTicketCodec {
    fun encode(claims: TicketClaims): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            writeString(out, ADMISSION_TICKET_DOMAIN)
            writeString(out, claims.ticketId)
            writeString(out, claims.issuerId)
            writeString(out, claims.subjectId)
            writeString(out, claims.runtimeEpoch)
            writeString(out, claims.audience)
            writeString(out, claims.purpose)
            val scopes = claims.scopes.sorted()
            require(scopes.size in 1..MAX_ADMISSION_TICKET_SCOPES)
            out.writeInt(scopes.size)
            scopes.forEach { writeString(out, it) }
            writeInstant(out, claims.issuedAt)
            writeInstant(out, claims.expiresAt)
            writeInstant(out, claims.sessionExpiresAt)
            out.writeBoolean(claims.singleUse)
            out.writeByte(principalKindCode(claims.principalKind))
        }
        return bytes.toByteArray().also {
            require(it.size in 1..MAX_ADMISSION_TICKET_PAYLOAD) {
                "Admission ticket payload exceeds size limit"
            }
        }
    }

    fun decode(bytes: ByteArray): TicketClaims {
        require(bytes.size in 1..MAX_ADMISSION_TICKET_PAYLOAD) {
            "Invalid admission ticket payload size"
        }
        val input = DataInputStream(ByteArrayInputStream(bytes))
        require(readString(input) == ADMISSION_TICKET_DOMAIN) {
            "Unknown admission ticket format"
        }
        val ticketId = readString(input)
        val issuerId = readString(input)
        val subjectId = readString(input)
        val runtimeEpoch = readString(input)
        val audience = readString(input)
        val purpose = readString(input)
        val count = input.readInt()
        require(count in 1..MAX_ADMISSION_TICKET_SCOPES) { "Invalid admission scope count" }
        val scopes = LinkedHashSet<String>()
        repeat(count) {
            require(scopes.add(readString(input))) { "Duplicate admission scope" }
        }
        val issuedAt = readInstant(input)
        val expiresAt = readInstant(input)
        val sessionExpiresAt = readInstant(input)
        val singleUse = input.readBoolean()
        val principalKind = principalKindFromCode(input.readUnsignedByte())
        require(input.available() == 0) { "Trailing admission ticket bytes" }
        val claims = TicketClaims(
            ticketId, issuerId, subjectId, runtimeEpoch, audience, purpose,
            scopes, issuedAt, expiresAt, sessionExpiresAt, singleUse, principalKind
        )
        require(bytes.contentEquals(encode(claims))) { "Non-canonical admission ticket" }
        return claims
    }

    internal fun signingInput(keyId: String, payload: ByteArray): ByteArray {
        require(keyId.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,63}")))
        require(payload.size in 1..MAX_ADMISSION_TICKET_PAYLOAD)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            writeString(out, ADMISSION_TICKET_SIGNATURE_DOMAIN)
            writeString(out, keyId)
            out.writeInt(payload.size)
            out.write(payload)
        }
        return bytes.toByteArray()
    }

    internal fun keyIdFromReference(referenceBytes: ByteArray): String? {
        if (referenceBytes.size !in 1..MAX_ADMISSION_TICKET_REFERENCE) return null
        if (referenceBytes.any { it.toInt() !in 0x21..0x7e }) return null
        val reference = String(referenceBytes, StandardCharsets.US_ASCII)
        val separator = reference.indexOf('.')
        if (separator !in 1..64) return null
        val keyId = reference.substring(0, separator)
        return keyId.takeIf { it.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,63}")) }
    }

    private fun writeString(out: DataOutputStream, value: String) {
        val encoded = value.toByteArray(StandardCharsets.UTF_8)
        require(encoded.size <= MAX_ADMISSION_TICKET_FIELD) { "Admission ticket field too large" }
        out.writeInt(encoded.size)
        out.write(encoded)
    }

    private fun readString(input: DataInputStream): String {
        val length = input.readInt()
        require(length in 0..MAX_ADMISSION_TICKET_FIELD) { "Invalid admission ticket field length" }
        val encoded = ByteArray(length)
        input.readFully(encoded)
        return StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(encoded)).toString()
    }

    private fun writeInstant(out: DataOutputStream, instant: Instant) {
        out.writeLong(instant.epochSecond)
        out.writeInt(instant.nano)
    }

    private fun readInstant(input: DataInputStream): Instant =
        Instant.ofEpochSecond(input.readLong(), input.readInt().toLong())
}

/** Creates a signed ticket; private-key custody remains with the trusted issuer. */
object SignedAdmissionTicketSigner {
    fun issue(claims: TicketClaims, keyId: String, privateKey: PrivateKey): AdmissionTicket {
        require(claims.issuerId == keyId) { "Ticket issuer ID must match signing key ID" }
        val payload = AdmissionTicketCodec.encode(claims)
        val signer = Signature.getInstance("Ed25519")
        signer.initSign(privateKey)
        signer.update(AdmissionTicketCodec.signingInput(keyId, payload))
        val signature = signer.sign()
        require(signature.size == 64)
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val reference = "$keyId.${encoder.encodeToString(payload)}.${encoder.encodeToString(signature)}"
        require(reference.toByteArray(StandardCharsets.US_ASCII).size <= MAX_ADMISSION_TICKET_REFERENCE)
        return AdmissionTicket(reference.toByteArray(StandardCharsets.US_ASCII))
    }
}

/** Ed25519 verifier for admission tickets against an explicitly supplied trusted key map. */
class SignedAdmissionTicketVerifier(trustedKeys: Map<String, PublicKey>) : TicketVerifier {
    private val keys = trustedKeys.toMap()

    init {
        require(keys.isNotEmpty()) { "At least one trusted admission issuer key is required" }
        keys.forEach { (id, key) ->
            require(id.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,63}")))
            require(key.algorithm.equals("Ed25519", ignoreCase = true) ||
                key.algorithm.equals("EdDSA", ignoreCase = true)) {
                "Admission ticket issuer key must be Ed25519"
            }
        }
    }

    @Suppress("UNUSED_PARAMETER")
    override fun verify(ticketBytes: ByteArray, now: Instant): TicketClaims? {
        val keyId = AdmissionTicketCodec.keyIdFromReference(ticketBytes) ?: return null
        val key = keys[keyId] ?: return null
        return try {
            val reference = String(ticketBytes, StandardCharsets.US_ASCII)
            val parts = reference.split('.')
            if (parts.size != 3) return null
            val decoder = Base64.getUrlDecoder()
            val payload = decoder.decode(parts[1])
            val signatureBytes = decoder.decode(parts[2])
            val encoder = Base64.getUrlEncoder().withoutPadding()
            if (encoder.encodeToString(payload) != parts[1] ||
                encoder.encodeToString(signatureBytes) != parts[2] ||
                signatureBytes.size != 64) return null
            val claims = AdmissionTicketCodec.decode(payload)
            if (claims.issuerId != keyId) return null
            val verifier = Signature.getInstance("Ed25519")
            verifier.initVerify(key)
            verifier.update(AdmissionTicketCodec.signingInput(keyId, payload))
            if (verifier.verify(signatureBytes)) claims else null
        } catch (_: Exception) {
            null
        }
    }
}

/** Resolves admission-ticket keys only from an accepted, unexpired trust manifest. */
class ManifestBackedAdmissionTicketVerifier(
    private val registryProvider: () -> VerifiedSignerRegistry?
) : TicketVerifier {
    override fun verify(ticketBytes: ByteArray, now: Instant): TicketClaims? {
        val keyId = AdmissionTicketCodec.keyIdFromReference(ticketBytes) ?: return null
        val registry = registryProvider() ?: return null
        if (!now.isBefore(registry.manifestExpiresAt)) return null
        val record = registry.signerRecord(keyId) ?: return null
        if (record.purpose != "admission-ticket-signing" ||
            record.status != TrustSignerStatus.ACTIVE ||
            now.isBefore(record.validFrom) || !now.isBefore(record.validUntil)) return null
        val key = registry.signingKey(keyId, "admission-ticket-signing") ?: return null
        val claims = SignedAdmissionTicketVerifier(mapOf(keyId to key)).verify(ticketBytes, now) ?: return null
        if (claims.issuerId != keyId || claims.issuedAt.isBefore(record.validFrom) ||
            !claims.issuedAt.isBefore(record.validUntil)) return null
        return claims
    }
}
