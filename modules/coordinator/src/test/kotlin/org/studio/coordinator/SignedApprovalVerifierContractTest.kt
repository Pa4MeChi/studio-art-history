package org.studio.coordinator

import java.security.KeyPairGenerator
import java.security.Signature
import java.time.Instant
import java.util.Base64

fun runSignedApprovalVerifierContractTests() {
    val now = Instant.parse("2026-12-28T05:00:00Z")
    val request = OperationRequest(
        "approval-req-01", "researcher", PrincipalKind.HUMAN,
        "lookup-record", "lookup", "catalogue", "catalogue", "read",
        "A".repeat(43), 1L, now, now.plusSeconds(90),
        mapOf("record" to "A-1", "language" to "en"),
        "bound payload".toByteArray()
    )
    val policyReference = "test-policy:1.0.0"
    val keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    val keyId = "approval-key-2026-01"
    val statement = ApprovalStatement.fromRequest(request, policyReference)
    val payload = ApprovalStatementCodec.encode(statement)
    val signer = Signature.getInstance("Ed25519")
    signer.initSign(keyPair.private)
    signer.update(ApprovalStatementCodec.signingInput(keyId, payload))
    val signature = signer.sign()
    val encoder = Base64.getUrlEncoder().withoutPadding()
    val token = "$keyId.${encoder.encodeToString(payload)}.${encoder.encodeToString(signature)}"
    val verifier = SignedApprovalVerifier(mapOf(keyId to keyPair.public))

    check(verifier.verify(token, request, policyReference, now))
    check(!verifier.verify(token, request, "different-policy:1.0.0", now))

    val changedArguments = OperationRequest(
        request.requestId, request.principalId, request.principalKind,
        request.operationId, request.actionId, request.resourceId, request.resourceType,
        request.scope, request.sessionCredential(), request.sequence, request.issuedAt, request.expiresAt,
        mapOf("record" to "A-2", "language" to "en"), request.payload()
    )
    check(!verifier.verify(token, changedArguments, policyReference, now))

    val changedPayload = OperationRequest(
        request.requestId, request.principalId, request.principalKind,
        request.operationId, request.actionId, request.resourceId, request.resourceType,
        request.scope, request.sessionCredential(), request.sequence,
        request.issuedAt, request.expiresAt, request.arguments, "different payload".toByteArray()
    )
    check(!verifier.verify(token, changedPayload, policyReference, now))

    val changedSequence = OperationRequest(
        request.requestId, request.principalId, request.principalKind,
        request.operationId, request.actionId, request.resourceId, request.resourceType,
        request.scope, request.sessionCredential(), request.sequence + 1L,
        request.issuedAt, request.expiresAt, request.arguments, request.payload()
    )
    check(!verifier.verify(token, changedSequence, policyReference, now))

    val changedSession = OperationRequest(
        request.requestId, request.principalId, request.principalKind,
        request.operationId, request.actionId, request.resourceId, request.resourceType,
        request.scope, "B".repeat(43), request.sequence,
        request.issuedAt, request.expiresAt, request.arguments, request.payload()
    )
    check(!verifier.verify(token, changedSession, policyReference, now))
    check(!verifier.verify(token, request, policyReference, request.expiresAt))

    val tamperedSignature = signature.clone().also { it[0] = (it[0].toInt() xor 1).toByte() }
    val tamperedToken = "$keyId.${encoder.encodeToString(payload)}.${encoder.encodeToString(tamperedSignature)}"
    check(!verifier.verify(tamperedToken, request, policyReference, now))
    check(!SignedApprovalVerifier(mapOf("another-key" to keyPair.public))
        .verify(token, request, policyReference, now))
    check(!verifier.verify("malformed", request, policyReference, now))

    val mutableDigest = ByteArray(32)
    val statementWithMutableDigest = ApprovalStatement(
        "r", "p", PrincipalKind.HUMAN, "o", "a", "res", "type", "read",
        1L, ByteArray(32), now, now.plusSeconds(5), "policy", emptyMap(), mutableDigest
    )
    mutableDigest[0] = 99
    val returnedDigest = statementWithMutableDigest.payloadSha256
    returnedDigest[1] = 99
    check(statementWithMutableDigest.payloadSha256.all { it == 0.toByte() })

    println("signed approval verifier contract tests: PASS")
}
