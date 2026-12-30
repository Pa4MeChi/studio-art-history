package org.studio.coordinator

import org.studio.arbiter.Arbiter
import org.studio.commons.types.CommonTypes.Identifier
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Collections
import java.util.LinkedHashMap
import java.util.LinkedHashSet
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
    sessionCredential: String,
    val sequence: Long,
    val issuedAt: Instant,
    val expiresAt: Instant,
    arguments: Map<String, String>,
    payload: ByteArray,
    val approvalReference: String? = null
) {
    val arguments: Map<String, String>
    private val payloadBytes: ByteArray
    private val sessionCredentialValue: String

    internal fun sessionCredential(): String = sessionCredentialValue
    fun payload(): ByteArray = payloadBytes.clone()

    init {
        requireToken(requestId, "requestId")
        requireToken(principalId, "principalId")
        requireToken(operationId, "operationId")
        requireToken(actionId, "actionId")
        requireToken(resourceId, "resourceId")
        requireToken(resourceType, "resourceType")
        require(scope.isNotBlank() && scope.length <= 256) { "Invalid scope" }
        require(sessionCredential.matches(Regex("[A-Za-z0-9_-]{43}"))) { "Invalid session credential" }
        require(sequence > 0L) { "Invalid session sequence" }
        require(expiresAt.isAfter(issuedAt)) { "Invalid request interval" }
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
        this.arguments = Collections.unmodifiableMap(LinkedHashMap(arguments))
        this.payloadBytes = payload.clone()
        this.sessionCredentialValue = sessionCredential
    }
}

private fun requireToken(value: String, label: String) {
    require(value.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,119}"))) { "Invalid $label" }
}

class OperationDefinition(
    val id: String,
    val adapterId: String,
    val actionId: String,
    val resourceType: String,
    allowedScopes: Set<String>,
    val approvalRequired: Boolean,
    val timeout: Duration,
    val maxOutputBytes: Int,
    requiredCapabilities: Set<String> = setOf("coordinator.request-boundary"),
    val readOnly: Boolean = true
) {
    val allowedScopes: Set<String> = Collections.unmodifiableSet(LinkedHashSet(allowedScopes))
    val requiredCapabilities: Set<String> = Collections.unmodifiableSet(LinkedHashSet(requiredCapabilities))

    init {
        requireToken(id, "operation id")
        requireToken(adapterId, "adapter id")
        requireToken(actionId, "action id")
        requireToken(resourceType, "resource type")
        require(this.allowedScopes.isNotEmpty() && this.allowedScopes.size <= 32)
        this.allowedScopes.forEach { require(it.isNotBlank() && it.length <= 256) }
        require(this.requiredCapabilities.isNotEmpty() && this.requiredCapabilities.size <= 64)
        this.requiredCapabilities.forEach { require(it.matches(Regex("[a-z0-9][a-z0-9._:-]{0,95}"))) }
        require(!timeout.isNegative && !timeout.isZero && timeout <= Duration.ofMinutes(5))
        require(maxOutputBytes in 1..MAX_INPUT_BYTES)
        require(readOnly) { "Stage 5 v0.1 coordinator permits read-only operations only" }
    }
}

class AdapterResult(bytes: ByteArray) {
    private val content: ByteArray
    init {
        require(bytes.size <= MAX_INPUT_BYTES) { "Adapter result exceeds global output limit" }
        content = bytes.clone()
    }
    fun bytes(): ByteArray = content.clone()
}

data class AuthorizationOutcome(val allowed: Boolean, val policyReference: String, val reason: String)

fun interface AuthorizationGate {
    fun evaluate(request: OperationRequest, now: Instant): AuthorizationOutcome
}

/** Validates a bearer session and consumes its sequence before policy evaluation. */
fun interface SessionRequestGate {
    fun validate(request: OperationRequest): SessionRequestCode
}

class EphemeralSessionRequestGate(
    private val sessions: EphemeralSessionRegistry,
    private val audience: String,
    private val purpose: String
) : SessionRequestGate {
    override fun validate(request: OperationRequest): SessionRequestCode =
        sessions.validateRequest(
            request.sessionCredential(), audience, purpose, request.scope,
            request.principalId, request.principalKind, request.sequence
        ).code
}

class ArbiterAuthorizationGate(
    private val policy: Arbiter.Policy,
    private val policyVerifier: Arbiter.PolicyVerifier,
    private val principalVerifier: Arbiter.PrincipalVerifier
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
            arbiterRequest, policy, now, policyVerifier, principalVerifier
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

fun interface CancellationToken {
    fun isCancelled(): Boolean
}

class CancellationSource {
    private val flag = AtomicBoolean(false)
    val token: CancellationToken = CancellationToken { flag.get() }
    fun cancel(): Boolean = flag.compareAndSet(false, true)
}

data class AdapterContext(val deadline: Instant, private val cancellation: CancellationToken, private val clock: Clock) {
    fun isCancelled(): Boolean = cancellation.isCancelled()
    fun isExpired(): Boolean = !clock.instant().isBefore(deadline)
}

interface OperationAdapter {
    val adapterId: String
    /** Adapters must explicitly declare read-only behaviour; the default is not trusted. */
    val readOnly: Boolean get() = false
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
    COMPLETED, CANCELLED, DENIED_INVALID_REQUEST, DENIED_UNKNOWN_OPERATION, DENIED_UNKNOWN_ADAPTER,
    DENIED_ACTION, DENIED_SCOPE, DENIED_RESOURCE_TYPE, DENIED_AUTHORIZATION, DENIED_APPROVAL,
    DENIED_AUDIT_UNAVAILABLE, DENIED_CAPABILITY, DENIED_SESSION, DENIED_INGRESS, ADAPTER_FAILED, OUTPUT_LIMIT_EXCEEDED, DEADLINE_EXCEEDED,
    COMPLETED_AUDIT_INCOMPLETE
}

class CoordinatorResult(
    val code: ResultCode,
    val requestId: String?,
    val detail: String,
    output: ByteArray? = null
) {
    private val outputBytes: ByteArray? = output?.clone()
    fun output(): ByteArray? = outputBytes?.clone()

    override fun toString(): String =
        "CoordinatorResult(code=$code, requestId=$requestId, detail=$detail, output=[${outputBytes?.size ?: 0} bytes])"
}

class Coordinator(
    operations: List<OperationDefinition>,
    adapters: List<OperationAdapter>,
    private val authorization: AuthorizationGate,
    private val sessionGate: SessionRequestGate,
    private val ingressLimiter: BoundedIngressLimiter,
    private val approvalVerifier: ApprovalVerifier,
    private val audit: AuditSink,
    private val capabilityGate: ExecutionCapabilityGate,
    private val clock: Clock = Clock.systemUTC()
) {
    private val operationById = operations.associateBy { it.id }
    private val adapterById = adapters.associateBy { it.adapterId }

    init {
        require(operationById.size == operations.size) { "Duplicate operation ID" }
        require(adapterById.size == adapters.size) { "Duplicate adapter ID" }
        operations.forEach {
            val adapter = adapterById[it.adapterId]
                ?: throw IllegalArgumentException("Operation references unknown adapter")
            require(it.readOnly && adapter.readOnly) {
                "Stage 5 v0.1 permits only operations bound to explicitly read-only adapters"
            }
        }
    }

    fun execute(
        request: OperationRequest,
        cancellation: CancellationToken = CancellationToken { false },
        trustedSourceIdentity: String = "local-runtime"
    ): CoordinatorResult {
        if (!ingressLimiter.allow(trustedSourceIdentity)) {
            return result(ResultCode.DENIED_INGRESS, request, "Ingress rate limit exceeded")
        }
        val now = clock.instant()
        fun deny(code: ResultCode, detail: String): CoordinatorResult {
            // A denied request is not a completed transaction. Do not create one durable
            // audit record per denied request; the ingress/session layer is already bounded.
            // Security telemetry, if required, must use bounded aggregate counters.
            return result(code, request, detail)
        }

        if (request.expiresAt <= now || request.issuedAt > now.plusSeconds(30)) {
            return result(ResultCode.DENIED_INVALID_REQUEST, request,
                "Request is expired or from the future; unauthenticated denials are not durably logged")
        }
        val sessionCode = try { sessionGate.validate(request) } catch (_: Exception) {
            SessionRequestCode.INVALID_SESSION
        }
        if (sessionCode != SessionRequestCode.ACCEPTED) {
            // Do not append one durable audit record for every unauthenticated or invalid-session probe.
            return result(ResultCode.DENIED_SESSION, request, "Session admission rejected: $sessionCode")
        }
        if (cancellation.isCancelled()) {
            return deny(ResultCode.CANCELLED, "Cancelled before authorization")
        }
        val operation = operationById[request.operationId]
            ?: return deny(ResultCode.DENIED_UNKNOWN_OPERATION, "Operation is not registered")
        if (request.actionId != operation.actionId) {
            return deny(ResultCode.DENIED_ACTION, "Action is not bound to this operation")
        }
        if (request.scope !in operation.allowedScopes) {
            return deny(ResultCode.DENIED_SCOPE, "Scope is not allowed for this operation")
        }
        if (request.resourceType != operation.resourceType) {
            return deny(ResultCode.DENIED_RESOURCE_TYPE, "Resource type does not match operation")
        }
        val adapter = adapterById[operation.adapterId]
            ?: return deny(ResultCode.DENIED_UNKNOWN_ADAPTER, "Adapter is not registered")

        val capabilityDecision = try {
            capabilityGate.evaluate(operation.id, operation.requiredCapabilities, now)
        } catch (_: Exception) {
            return deny(ResultCode.DENIED_CAPABILITY, "Receiving-platform capability verification failed")
        }
        if (!capabilityDecision.allowed) {
            return deny(ResultCode.DENIED_CAPABILITY, "Receiving platform has not verified every required capability")
        }

        val decision = try {
            authorization.evaluate(request, now)
        } catch (_: Exception) {
            return deny(ResultCode.DENIED_AUTHORIZATION, "Authorization verification failed")
        }
        if (!decision.allowed) {
            return deny(ResultCode.DENIED_AUTHORIZATION, decision.reason)
        }
        if (operation.approvalRequired) {
            val reference = request.approvalReference
                ?: return deny(ResultCode.DENIED_APPROVAL, "Required approval is missing")
            val approved = try {
                approvalVerifier.verify(reference, request, decision.policyReference, now)
            } catch (_: Exception) {
                false
            }
            if (!approved) {
                return deny(ResultCode.DENIED_APPROVAL, "Approval is invalid or unbound")
            }
        } else if (request.approvalReference != null) {
            return deny(ResultCode.DENIED_APPROVAL, "Unexpected approval reference")
        }
        if (cancellation.isCancelled()) {
            return deny(ResultCode.CANCELLED, "Cancelled before adapter dispatch")
        }

        val started = AuditEvent(request.requestId, operation.id, adapter.adapterId,
            decision.policyReference, "STARTED", "AUTHORIZED", now)
        if (!safeAudit(started)) {
            return result(ResultCode.DENIED_AUDIT_UNAVAILABLE, request,
                "Pre-execution audit could not be recorded")
        }

        val deadline = minOf(request.expiresAt, now.plus(operation.timeout))
        val context = AdapterContext(deadline, cancellation, clock)
        if (context.isCancelled()) {
            safeAudit(AuditEvent(request.requestId, operation.id, adapter.adapterId,
                decision.policyReference, "FINISHED", "CANCELLED", clock.instant()))
            return result(ResultCode.CANCELLED, request, "Cancelled before adapter dispatch")
        }
        if (context.isExpired()) {
            safeAudit(AuditEvent(request.requestId, operation.id, adapter.adapterId,
                decision.policyReference, "FINISHED", "DEADLINE_EXCEEDED", clock.instant()))
            return result(ResultCode.DEADLINE_EXCEEDED, request, "Deadline elapsed before adapter dispatch")
        }

        val output = try {
            adapter.execute(operation, request, context)
        } catch (_: Exception) {
            val recorded = safeAudit(AuditEvent(request.requestId, operation.id, adapter.adapterId,
                decision.policyReference, "FINISHED", "ADAPTER_FAILED", clock.instant()))
            return result(ResultCode.ADAPTER_FAILED, request,
                if (recorded) "Adapter failed" else "Adapter failed; completion audit could not be recorded")
        }
        if (context.isCancelled()) {
            safeAudit(AuditEvent(request.requestId, operation.id, adapter.adapterId,
                decision.policyReference, "FINISHED", "CANCELLED", clock.instant()))
            return result(ResultCode.CANCELLED, request, "Adapter observed cancellation")
        }
        if (context.isExpired()) {
            safeAudit(AuditEvent(request.requestId, operation.id, adapter.adapterId,
                decision.policyReference, "FINISHED", "DEADLINE_EXCEEDED", clock.instant()))
            return result(ResultCode.DEADLINE_EXCEEDED, request, "Adapter returned after deadline")
        }
        if (output.bytes().size > operation.maxOutputBytes) {
            safeAudit(AuditEvent(request.requestId, operation.id, adapter.adapterId,
                decision.policyReference, "FINISHED", "OUTPUT_LIMIT_EXCEEDED", clock.instant()))
            return result(ResultCode.OUTPUT_LIMIT_EXCEEDED, request,
                "Adapter output exceeded the configured limit")
        }
        val finished = AuditEvent(request.requestId, operation.id, adapter.adapterId,
            decision.policyReference, "FINISHED", "COMPLETED", clock.instant())
        if (!safeAudit(finished)) {
            return result(ResultCode.COMPLETED_AUDIT_INCOMPLETE, request,
                "Operation returned; completion audit could not be recorded. Do not retry automatically.")
        }
        return result(ResultCode.COMPLETED, request, "Operation completed", output.bytes())
    }

    private fun safeAudit(event: AuditEvent): Boolean = try { audit.append(event) } catch (_: Exception) { false }

    private fun result(code: ResultCode, request: OperationRequest, detail: String, output: ByteArray? = null) =
        CoordinatorResult(code, request.requestId, detail, output)
}
