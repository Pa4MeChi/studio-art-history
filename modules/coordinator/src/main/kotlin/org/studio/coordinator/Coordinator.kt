package org.studio.coordinator

import org.studio.arbiter.Arbiter
import org.studio.commons.types.CommonTypes.Identifier
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean

private const val MAX_REQUEST_LIFETIME_SECONDS = 300L
private const val MAX_ARGUMENTS = 32
private const val MAX_ARGUMENT_KEY_LENGTH = 64
private const val MAX_ARGUMENT_VALUE_LENGTH = 2048
private const val MAX_INPUT_BYTES = 1_048_576

enum class PrincipalKind { HUMAN, MODULE, SERVICE }

class OperationRequest(
    val requestId: String,
    val principalId: String,
    val principalKind: PrincipalKind,
    val operationId: String,
    val actionId: String,
    val resourceId: String,
    val resourceType: String,
    val scope: String,
    val issuedAt: Instant,
    val expiresAt: Instant,
    arguments: Map<String, String>,
    payload: ByteArray,
    val approvalReference: String? = null
) {
    val arguments: Map<String, String> = arguments.toMap()
    private val payloadBytes: ByteArray = payload.clone()
    fun payload(): ByteArray = payloadBytes.clone()

    init {
        requireToken(requestId, "requestId")
        requireToken(principalId, "principalId")
        requireToken(operationId, "operationId")
        requireToken(actionId, "actionId")
        requireToken(resourceId, "resourceId")
        requireToken(resourceType, "resourceType")
        require(scope.isNotBlank() && scope.length <= 256) { "Invalid scope" }
        require(!expiresAt.isBefore(issuedAt) && expiresAt.isAfter(issuedAt)) { "Invalid request interval" }
        require(Duration.between(issuedAt, expiresAt).seconds <= MAX_REQUEST_LIFETIME_SECONDS) {
            "Request lifetime exceeds five-minute limit"
        }
        require(arguments.size <= MAX_ARGUMENTS) { "Too many arguments" }
        arguments.forEach { (key, value) ->
            require(key.isNotBlank() && key.length <= MAX_ARGUMENT_KEY_LENGTH) { "Invalid argument key" }
            require(value.length <= MAX_ARGUMENT_VALUE_LENGTH) { "Argument value exceeds limit" }
        }
        require(payload.size <= MAX_INPUT_BYTES) { "Input payload exceeds limit" }
        approvalReference?.let { requireToken(it, "approvalReference") }
    }
}

private fun requireToken(value: String, label: String) {
    require(value.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,119}"))) { "Invalid $label" }
}

data class OperationDefinition(
    val id: String,
    val adapterId: String,
    val resourceType: String,
    val approvalRequired: Boolean,
    val timeout: Duration,
    val maxOutputBytes: Int
) {
    init {
        requireToken(id, "operation id")
        requireToken(adapterId, "adapter id")
        requireToken(resourceType, "resource type")
        require(!timeout.isNegative && !timeout.isZero && timeout <= Duration.ofMinutes(5))
        require(maxOutputBytes in 1..MAX_INPUT_BYTES)
    }
}

class AdapterResult(bytes: ByteArray) {
    private val content = bytes.clone()
    fun bytes(): ByteArray = content.clone()
}

data class AuthorizationOutcome(val allowed: Boolean, val policyReference: String, val reason: String)

fun interface AuthorizationGate {
    fun evaluate(request: OperationRequest, now: Instant): AuthorizationOutcome
}

class ArbiterAuthorizationGate(
    private val policy: Arbiter.Policy,
    private val policyVerifier: Arbiter.PolicyVerifier,
    private val principalVerifier: Arbiter.PrincipalVerifier,
    private val replayGuard: Arbiter.RequestReplayGuard,
    private val clock: Clock = Clock.systemUTC()
) : AuthorizationGate {
    override fun evaluate(request: OperationRequest, now: Instant): AuthorizationOutcome {
        val principalType = when (request.principalKind) {
            PrincipalKind.HUMAN -> Arbiter.PrincipalType.HUMAN
            PrincipalKind.MODULE -> Arbiter.PrincipalType.MODULE
            PrincipalKind.SERVICE -> Arbiter.PrincipalType.SERVICE
        }
        val arbiterRequest = Arbiter.AuthorizationRequest(
            Identifier("request", request.requestId),
            Identifier("principal", request.principalId),
            principalType,
            Identifier("action", request.actionId),
            Identifier("resource", request.resourceId),
            Identifier("resource-type", request.resourceType),
            request.scope,
            request.issuedAt,
            request.expiresAt
        )
        val decision = Arbiter.evaluate(
            arbiterRequest, policy, now, policyVerifier, principalVerifier, replayGuard
        )
        return AuthorizationOutcome(
            decision.allowed(),
            "${decision.policyId()}:${decision.policyVersion()}",
            decision.reason().name
        )
    }
}

fun interface ApprovalVerifier {
    /** Must authenticate approval provenance and bind it to this exact request and policy reference. */
    fun verify(reference: String, request: OperationRequest, policyReference: String, now: Instant): Boolean
}

data class AdapterContext(val deadline: Instant, private val cancelled: AtomicBoolean, private val clock: Clock) {
    fun isCancelled(): Boolean = cancelled.get()
    fun cancel() = cancelled.set(true)
    fun isExpired(): Boolean = !clock.instant().isBefore(deadline)
}

interface OperationAdapter {
    val adapterId: String
    fun execute(operation: OperationDefinition, request: OperationRequest, context: AdapterContext): AdapterResult
}

data class AuditEvent(
    val requestId: String,
    val operationId: String,
    val adapterId: String,
    val policyReference: String,
    val phase: String,
    val outcome: String,
    val occurredAt: Instant
)

fun interface AuditSink {
    /** Must persist a redacted event according to the deployment's declared durability boundary. */
    fun append(event: AuditEvent): Boolean
}

enum class ResultCode {
    COMPLETED, DENIED_INVALID_REQUEST, DENIED_UNKNOWN_OPERATION, DENIED_UNKNOWN_ADAPTER,
    DENIED_RESOURCE_TYPE, DENIED_AUTHORIZATION, DENIED_APPROVAL, DENIED_AUDIT_UNAVAILABLE,
    ADAPTER_FAILED, OUTPUT_LIMIT_EXCEEDED, DEADLINE_EXCEEDED, COMPLETED_AUDIT_INCOMPLETE
}

data class CoordinatorResult(
    val code: ResultCode,
    val requestId: String?,
    val detail: String
)

class Coordinator(
    operations: List<OperationDefinition>,
    adapters: List<OperationAdapter>,
    private val authorization: AuthorizationGate,
    private val approvalVerifier: ApprovalVerifier,
    private val audit: AuditSink,
    private val clock: Clock = Clock.systemUTC()
) {
    private val operationById = operations.associateBy { it.id }
    private val adapterById = adapters.associateBy { it.adapterId }

    init {
        require(operationById.size == operations.size) { "Duplicate operation ID" }
        require(adapterById.size == adapters.size) { "Duplicate adapter ID" }
        operations.forEach { require(adapterById.containsKey(it.adapterId)) { "Operation references unknown adapter" } }
    }

    fun execute(request: OperationRequest): CoordinatorResult {
        val now = clock.instant()
        if (request.expiresAt <= now || request.issuedAt > now.plusSeconds(30)) {
            return result(ResultCode.DENIED_INVALID_REQUEST, request, "Request is expired or from the future")
        }
        val operation = operationById[request.operationId]
            ?: return result(ResultCode.DENIED_UNKNOWN_OPERATION, request, "Operation is not registered")
        if (request.resourceType != operation.resourceType) {
            return result(ResultCode.DENIED_RESOURCE_TYPE, request, "Resource type does not match operation")
        }
        val adapter = adapterById[operation.adapterId]
            ?: return result(ResultCode.DENIED_UNKNOWN_ADAPTER, request, "Adapter is not registered")

        val decision = try {
            authorization.evaluate(request, now)
        } catch (_: Exception) {
            return result(ResultCode.DENIED_AUTHORIZATION, request, "Authorization verification failed")
        }
        if (!decision.allowed) {
            return result(ResultCode.DENIED_AUTHORIZATION, request, decision.reason)
        }
        if (operation.approvalRequired) {
            val reference = request.approvalReference
                ?: return result(ResultCode.DENIED_APPROVAL, request, "Required approval is missing")
            val approved = try {
                approvalVerifier.verify(reference, request, decision.policyReference, now)
            } catch (_: Exception) {
                false
            }
            if (!approved) return result(ResultCode.DENIED_APPROVAL, request, "Approval is invalid or unbound")
        } else if (request.approvalReference != null) {
            return result(ResultCode.DENIED_APPROVAL, request, "Unexpected approval reference")
        }

        val started = AuditEvent(request.requestId, operation.id, adapter.adapterId,
            decision.policyReference, "STARTED", "AUTHORIZED", now)
        if (!safeAudit(started)) {
            return result(ResultCode.DENIED_AUDIT_UNAVAILABLE, request, "Pre-execution audit could not be recorded")
        }

        val deadline = minOf(request.expiresAt, now.plus(operation.timeout))
        val context = AdapterContext(deadline, AtomicBoolean(false), clock)
        val output = try {
            if (context.isExpired()) {
                return result(ResultCode.DEADLINE_EXCEEDED, request, "Deadline elapsed before adapter dispatch")
            }
            adapter.execute(operation, request, context)
        } catch (_: Exception) {
            safeAudit(AuditEvent(request.requestId, operation.id, adapter.adapterId,
                decision.policyReference, "FINISHED", "ADAPTER_FAILED", clock.instant()))
            return result(ResultCode.ADAPTER_FAILED, request, "Adapter failed")
        }
        if (context.isExpired(clock.instant())) {
            safeAudit(AuditEvent(request.requestId, operation.id, adapter.adapterId,
                decision.policyReference, "FINISHED", "DEADLINE_EXCEEDED", clock.instant()))
            return result(ResultCode.DEADLINE_EXCEEDED, request, "Adapter returned after deadline")
        }
        if (output.bytes().size > operation.maxOutputBytes) {
            safeAudit(AuditEvent(request.requestId, operation.id, adapter.adapterId,
                decision.policyReference, "FINISHED", "OUTPUT_LIMIT_EXCEEDED", clock.instant()))
            return result(ResultCode.OUTPUT_LIMIT_EXCEEDED, request, "Adapter output exceeded the configured limit")
        }
        val finished = AuditEvent(request.requestId, operation.id, adapter.adapterId,
            decision.policyReference, "FINISHED", "COMPLETED", clock.instant())
        if (!safeAudit(finished)) {
            return result(ResultCode.COMPLETED_AUDIT_INCOMPLETE, request,
                "Operation returned; completion audit could not be recorded. Do not retry automatically.")
        }
        return result(ResultCode.COMPLETED, request, "Operation completed")
    }

    private fun safeAudit(event: AuditEvent): Boolean = try { audit.append(event) } catch (_: Exception) { false }

    private fun result(code: ResultCode, request: OperationRequest, detail: String) =
        CoordinatorResult(code, request.requestId, detail)
}
