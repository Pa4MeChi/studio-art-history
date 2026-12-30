package org.studio.coordinator

import java.time.Instant

fun runLiaisonAssuranceDeskContractTests() {
    val now = Instant.parse("2026-12-28T13:00:00Z")
    val api28Evidence = CapabilityEvidence(
        "coordinator.request-boundary", "android", "art-runtime",
        28, 28, CapabilityEvidenceStatus.VERIFIED,
        CapabilityEvidenceKind.DEVICE_OR_PLATFORM_TEST,
        "fixture:api28-device-test", now.minusSeconds(60), now.plusSeconds(600)
    )
    val api28 = PlatformCapabilityProfile(
        "android-api28-fixture", "android", 28, "art-runtime", listOf(api28Evidence)
    )
    val api29 = PlatformCapabilityProfile(
        "android-api29-fixture", "android", 29, "art-runtime", listOf(api28Evidence)
    )
    val requirement = setOf("coordinator.request-boundary")

    val api28Decision = LiaisonAssuranceDesk(api28).evaluate("lookup-record", requirement, now)
    check(api28Decision.allowed)
    check(api28Decision.findings.single().status == CapabilityEvidenceStatus.VERIFIED)

    val api29Decision = LiaisonAssuranceDesk(api29).evaluate("lookup-record", requirement, now)
    check(!api29Decision.allowed)
    check(api29Decision.findings.single().status == CapabilityEvidenceStatus.UNKNOWN)

    val stale = api28Evidence.copy(validUntil = now.minusSeconds(1))
    val staleDecision = LiaisonAssuranceDesk(
        PlatformCapabilityProfile("stale-fixture", "android", 28, "art-runtime", listOf(stale))
    ).evaluate("lookup-record", requirement, now)
    check(!staleDecision.allowed)
    check(staleDecision.findings.single().status == CapabilityEvidenceStatus.STALE)

    val unavailable = api28Evidence.copy(status = CapabilityEvidenceStatus.UNAVAILABLE)
    val unavailableDecision = LiaisonAssuranceDesk(
        PlatformCapabilityProfile("unavailable-fixture", "android", 28, "art-runtime", listOf(unavailable))
    ).evaluate("lookup-record", requirement, now)
    check(!unavailableDecision.allowed)
    check(unavailableDecision.findings.single().status == CapabilityEvidenceStatus.UNAVAILABLE)

    check(runCatching {
        api28Evidence.copy(kind = CapabilityEvidenceKind.OFFICIAL_DOCUMENTATION)
    }.isFailure) // Documentation alone cannot be represented as verified enforcement.

    val wrongRuntime = LiaisonAssuranceDesk(
        PlatformCapabilityProfile("other-runtime", "android", 28, "other-runtime", listOf(api28Evidence))
    ).evaluate("lookup-record", requirement, now)
    check(!wrongRuntime.allowed)
    check(wrongRuntime.findings.single().status == CapabilityEvidenceStatus.UNKNOWN)

    val missing = LiaisonAssuranceDesk(api28).evaluate(
        "lookup-record", setOf("android.keystore.ed25519"), now
    )
    check(!missing.allowed)
    check(missing.findings.single().status == CapabilityEvidenceStatus.UNKNOWN)

    println("LAD platform capability negotiation contract tests: PASS")
}
