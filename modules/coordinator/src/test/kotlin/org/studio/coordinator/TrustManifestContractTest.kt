package org.studio.coordinator

import java.security.KeyPairGenerator
import java.security.Signature
import java.time.Instant
import java.util.Base64

fun runTrustManifestContractTests() {
    val now = Instant.parse("2026-12-28T12:00:00Z")
    val root = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    val approvalOld = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    val approvalNew = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    val ticketIssuer = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    val ticketKeyId = "admission-2026-a"
    val rootId = "studio-root-v1"
    val domain = "studio-art-history-public"
    val store = InMemoryTrustStateStore()

    val oldSigner = TrustSignerRecord(
        "approval-2026-a", "Ed25519", approvalOld.public.encoded,
        "approval-signing", TrustSignerStatus.ACTIVE,
        now.minusSeconds(60), now.plusSeconds(3600)
    )
    val ticketSigner = TrustSignerRecord(
        ticketKeyId, "Ed25519", ticketIssuer.public.encoded,
        "admission-ticket-signing", TrustSignerStatus.ACTIVE,
        now.minusSeconds(60), now.plusSeconds(3600)
    )
    val first = TrustManifest.sign(
        domain, 1, now.minusSeconds(5), now.minusSeconds(10), now.plusSeconds(600),
        rootId, null, listOf(oldSigner, ticketSigner), root.private
    )
    val firstBytes = first.encode()
    val decodedFirst = TrustManifest.decode(firstBytes)
    check(decodedFirst.digestSha256Hex() == first.digestSha256Hex())
    check(decodedFirst.verifyRootSignature(root.public))

    check(runCatching {
        VerifiedSignerRegistry.accept(firstBytes, rootId, root.public, store, now)
    }.isFailure) // The in-memory fixture cannot claim rollback resistance.

    val firstRegistry = VerifiedSignerRegistry.accept(
        firstBytes, rootId, root.public, store, now, requireRollbackResistance = false
    )
    check(firstRegistry.approvalKey("approval-2026-a") != null)
    check(firstRegistry.approvalKey("missing") == null)
    check(firstRegistry.approvalKey(ticketKeyId) == null) // Signer purpose separation.
    check(store.current()?.generation == 1L)

    val runtimeEpoch = RuntimeEpoch.generate().value
    val ticketClaims = TicketClaims(
        "admission-ticket-01", ticketKeyId, "researcher", runtimeEpoch,
        "studio-runtime", "session-open", setOf("lesson.read"),
        now.minusSeconds(1), now.plusSeconds(120), now.plusSeconds(3600), true, PrincipalKind.HUMAN
    )
    val signedTicket = SignedAdmissionTicketSigner.issue(ticketClaims, ticketKeyId, ticketIssuer.private)
    val ticketVerifier = ManifestBackedAdmissionTicketVerifier { firstRegistry }
    check(ticketVerifier.verify(signedTicket.bytes(), now)?.ticketId == "admission-ticket-01")
    val moduleClaims = TicketClaims(
        "module-admission-ticket", ticketKeyId, "module-1", runtimeEpoch,
        "studio-runtime", "session-open", setOf("lesson.read"),
        now.minusSeconds(1), now.plusSeconds(120), now.plusSeconds(3600), true, PrincipalKind.MODULE
    )
    val signedModuleTicket = SignedAdmissionTicketSigner.issue(
        moduleClaims, ticketKeyId, ticketIssuer.private
    )
    check(ticketVerifier.verify(signedModuleTicket.bytes(), now)?.principalKind == PrincipalKind.MODULE)
    val admissionDesk = TicketAdmissionDesk(
        ticketVerifier, runtimeEpoch,
        BoundedIngressLimiter(10.0, 1.0, 10.0, 1.0, 8),
        java.time.Clock.fixed(now, java.time.ZoneOffset.UTC)
    )
    check(admissionDesk.admit(signedTicket, "studio-runtime", "session-open",
        "lesson.read", "trusted-test-ingress").code == TicketAdmissionCode.ACCEPTED)
    val wrongPurposeClaims = TicketClaims(
        "approval-key-as-ticket", "approval-2026-a", "researcher", runtimeEpoch,
        "studio-runtime", "session-open", setOf("lesson.read"),
        now.minusSeconds(1), now.plusSeconds(120), now.plusSeconds(3600), true, PrincipalKind.HUMAN
    )
    val wrongPurposeTicket = SignedAdmissionTicketSigner.issue(
        wrongPurposeClaims, "approval-2026-a", approvalOld.private
    )
    check(ticketVerifier.verify(wrongPurposeTicket.bytes(), now) == null)
    val tamperedTicket = signedTicket.bytes().clone().also {
        it[it.lastIndex] = (it.last().toInt() xor 1).toByte()
    }
    check(ticketVerifier.verify(tamperedTicket, now) == null)

    val request = OperationRequest(
        "trust-bound-request", "researcher", PrincipalKind.HUMAN,
        "lookup-record", "lookup", "catalogue", "catalogue", "read",
        "A".repeat(43), 1L, now, now.plusSeconds(90), mapOf("record" to "A-1"),
        "payload".toByteArray()
    )
    val policy = "policy:1"
    val statement = ApprovalStatement.fromRequest(request, policy)
    val payload = ApprovalStatementCodec.encode(statement)
    val keyId = "approval-2026-a"
    val signer = Signature.getInstance("Ed25519")
    signer.initSign(approvalOld.private)
    signer.update(ApprovalStatementCodec.signingInput(keyId, payload))
    val encoder = Base64.getUrlEncoder().withoutPadding()
    val token = "$keyId.${encoder.encodeToString(payload)}.${encoder.encodeToString(signer.sign())}"
    check(ManifestBackedApprovalVerifier { firstRegistry }.verify(token, request, policy, now))

    val backdatedRequest = OperationRequest(
        "backdated-request", "researcher", PrincipalKind.HUMAN,
        "lookup-record", "lookup", "catalogue", "catalogue", "read",
        "A".repeat(43), 2L, now.minusSeconds(120), now.plusSeconds(90), mapOf("record" to "A-1"),
        "payload".toByteArray()
    )
    val backdatedPayload = ApprovalStatementCodec.encode(
        ApprovalStatement.fromRequest(backdatedRequest, policy)
    )
    val backdatedSigner = Signature.getInstance("Ed25519")
    backdatedSigner.initSign(approvalOld.private)
    backdatedSigner.update(ApprovalStatementCodec.signingInput(keyId, backdatedPayload))
    val backdatedToken = "$keyId.${encoder.encodeToString(backdatedPayload)}.${encoder.encodeToString(backdatedSigner.sign())}"
    check(!ManifestBackedApprovalVerifier { firstRegistry }
        .verify(backdatedToken, backdatedRequest, policy, now))

    val newSigner = TrustSignerRecord(
        "approval-2026-b", "Ed25519", approvalNew.public.encoded,
        "approval-signing", TrustSignerStatus.ACTIVE,
        now.minusSeconds(1), now.plusSeconds(7200)
    )
    val revokedOldSigner = TrustSignerRecord(
        "approval-2026-a", "Ed25519", approvalOld.public.encoded,
        "approval-signing", TrustSignerStatus.REVOKED,
        now.minusSeconds(60), now.plusSeconds(3600),
        now.minusSeconds(1), "key-rotation"
    )
    val second = TrustManifest.sign(
        domain, 2, now, now.minusSeconds(1), now.plusSeconds(600),
        rootId, java.security.MessageDigest.getInstance("SHA-256").digest(firstBytes),
        listOf(revokedOldSigner, newSigner, ticketSigner), root.private
    )
    val secondRegistry = VerifiedSignerRegistry.accept(
        second.encode(), rootId, root.public, store, now, requireRollbackResistance = false
    )
    check(secondRegistry.manifestGeneration == 2L)
    check(secondRegistry.approvalKey("approval-2026-a") == null)
    check(secondRegistry.approvalKey("approval-2026-b") != null)
    check(secondRegistry.approvalKey(ticketKeyId) == null)
    check(ManifestBackedAdmissionTicketVerifier { secondRegistry }
        .verify(signedTicket.bytes(), now)?.ticketId == "admission-ticket-01")
    check(!ManifestBackedApprovalVerifier { secondRegistry }.verify(token, request, policy, now))

    check(runCatching {
        VerifiedSignerRegistry.accept(firstBytes, rootId, root.public, store, now, false)
    }.isFailure) // Old, correctly signed generation is rejected after generation two.

    val wrongRoot = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    check(runCatching {
        VerifiedSignerRegistry.accept(
            TrustManifest.sign(
                "other-domain", 1, now, now, now.plusSeconds(600),
                rootId, null, listOf(newSigner), root.private
            ).encode(),
            rootId, wrongRoot.public, InMemoryTrustStateStore(), now, false
        )
    }.isFailure)

    val tampered = second.encode().clone().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
    check(runCatching { TrustManifest.decode(tampered) }.isSuccess)
    check(runCatching {
        VerifiedSignerRegistry.accept(tampered, rootId, root.public, InMemoryTrustStateStore(), now, false)
    }.isFailure)

    check(runCatching { TrustManifest.decode(firstBytes + byteArrayOf(0)) }.isFailure)
    check(runCatching {
        TrustSignerRecord(
            "duplicate", "Ed25519", approvalNew.public.encoded,
            "approval-signing", TrustSignerStatus.ACTIVE,
            now, now.plusSeconds(10)
        ).let { duplicate ->
            TrustManifest.sign(
                domain, 1, now, now, now.plusSeconds(600),
                rootId, null, listOf(duplicate, duplicate), root.private
            )
        }
    }.isFailure)

    val expired = TrustManifest.sign(
        "expired-domain", 1, now.minusSeconds(900), now.minusSeconds(900),
        now.minusSeconds(1), rootId, null, listOf(newSigner), root.private
    )
    check(runCatching {
        VerifiedSignerRegistry.accept(
            expired.encode(), rootId, root.public, InMemoryTrustStateStore(), now, false
        )
    }.isFailure)

    check(store.rollbackCapability == TrustRollbackCapability.UNQUALIFIED)
    println("trust manifest and signer registry contract tests: PASS")
}
