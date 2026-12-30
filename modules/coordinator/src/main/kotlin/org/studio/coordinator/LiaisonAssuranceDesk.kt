package org.studio.coordinator

import java.time.Instant
import java.util.Collections

private val CAPABILITY_ID_PATTERN = Regex("[a-z0-9][a-z0-9._:-]{0,95}")

enum class CapabilityEvidenceStatus { VERIFIED, UNAVAILABLE, UNKNOWN, STALE, REJECTED }
enum class CapabilityEvidenceKind { DEVICE_OR_PLATFORM_TEST, OFFICIAL_DOCUMENTATION, IMPLEMENTATION_DECLARATION }

/** Evidence is scoped to an exact platform/runtime and optional API-level interval. */
data class CapabilityEvidence(
    val capabilityId: String,
    val platformId: String,
    val runtimeId: String?,
    val minApiLevel: Int?,
    val maxApiLevel: Int?,
    val status: CapabilityEvidenceStatus,
    val kind: CapabilityEvidenceKind,
    val evidenceReference: String,
    val observedAt: Instant,
    val validUntil: Instant
) {
    init {
        require(CAPABILITY_ID_PATTERN.matches(capabilityId))
        require(platformId.matches(Regex("[a-z0-9][a-z0-9._:-]{0,63}")))
        require(runtimeId == null || runtimeId.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:+-]{0,95}")))
        require(minApiLevel == null || minApiLevel >= 1)
        require(maxApiLevel == null || maxApiLevel >= 1)
        require(minApiLevel == null || maxApiLevel == null || maxApiLevel >= minApiLevel)
        require(evidenceReference.isNotBlank() && evidenceReference.length <= 512)
        require(validUntil.isAfter(observedAt))
        require(status != CapabilityEvidenceStatus.VERIFIED ||
            kind == CapabilityEvidenceKind.DEVICE_OR_PLATFORM_TEST) {
            "A documented or declared capability is not a verified enforcement result"
        }
    }

    fun appliesTo(profile: PlatformCapabilityProfile): Boolean =
        platformId == profile.platformId &&
            (runtimeId == null || runtimeId == profile.runtimeId) &&
            (profile.apiLevel == null ||
                ((minApiLevel == null || profile.apiLevel >= minApiLevel) &&
                    (maxApiLevel == null || profile.apiLevel <= maxApiLevel))) &&
            (profile.apiLevel != null || (minApiLevel == null && maxApiLevel == null))
}

class PlatformCapabilityProfile(
    val profileId: String,
    val platformId: String,
    val apiLevel: Int?,
    val runtimeId: String,
    evidence: List<CapabilityEvidence>
) {
    val evidence: List<CapabilityEvidence> = Collections.unmodifiableList(evidence.toList())

    init {
        require(profileId.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,95}")))
        require(platformId.matches(Regex("[a-z0-9][a-z0-9._:-]{0,63}")))
        require(apiLevel == null || apiLevel >= 1)
        require(runtimeId.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:+-]{0,95}")))
        require(this.evidence.size <= 512)
    }
}

data class CapabilityRequirement(val capabilityId: String) {
    init { require(CAPABILITY_ID_PATTERN.matches(capabilityId)) }
}

data class CapabilityFinding(
    val capabilityId: String,
    val status: CapabilityEvidenceStatus,
    val evidenceReference: String?
)

data class CapabilityDecision(
    val allowed: Boolean,
    val profileId: String,
    val findings: List<CapabilityFinding>,
    val reason: String
)

/** Mandatory coordinator port. Missing or failed capability assessment must deny execution. */
fun interface ExecutionCapabilityGate {
    fun evaluate(
        operationId: String,
        requiredCapabilities: Set<String>,
        now: Instant
    ): CapabilityDecision
}

/**
 * LAD: Liaison & Assurance Desk.
 *
 * It does not implement a compiler, runtime or operating-system sandbox. It verifies
 * that the receiving platform has fresh, platform-scoped evidence for every required
 * enforcement capability before the coordinator permits dispatch.
 */
class LiaisonAssuranceDesk(
    private val profile: PlatformCapabilityProfile
) : ExecutionCapabilityGate {
    override fun evaluate(
        operationId: String,
        requiredCapabilities: Set<String>,
        now: Instant
    ): CapabilityDecision {
        if (operationId.isBlank() || operationId.length > 120 ||
            requiredCapabilities.isEmpty() || requiredCapabilities.size > 64) {
            return CapabilityDecision(
                false, profile.profileId, emptyList(), "Invalid capability assessment request"
            )
        }
        val findings = requiredCapabilities.sorted().map { capability ->
            if (!CAPABILITY_ID_PATTERN.matches(capability)) {
                return CapabilityDecision(
                    false, profile.profileId, emptyList(), "Malformed capability identifier"
                )
            }
            val evidence = profile.evidence
                .asSequence()
                .filter { it.capabilityId == capability && it.appliesTo(profile) }
                .maxByOrNull { it.observedAt }
            when {
                evidence == null -> CapabilityFinding(
                    capability, CapabilityEvidenceStatus.UNKNOWN, null
                )
                evidence.observedAt.isAfter(now.plusSeconds(30)) -> CapabilityFinding(
                    capability, CapabilityEvidenceStatus.REJECTED, evidence.evidenceReference
                )
                !now.isBefore(evidence.validUntil) -> CapabilityFinding(
                    capability, CapabilityEvidenceStatus.STALE, evidence.evidenceReference
                )
                else -> CapabilityFinding(
                    capability, evidence.status, evidence.evidenceReference
                )
            }
        }
        val allowed = findings.all { it.status == CapabilityEvidenceStatus.VERIFIED }
        return CapabilityDecision(
            allowed,
            profile.profileId,
            Collections.unmodifiableList(findings),
            if (allowed) "All required platform capabilities are verified" else
                "One or more required platform capabilities are not verified"
        )
    }
}
