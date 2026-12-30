package org.studio.coordinator

import org.studio.arbiter.Arbiter
import org.studio.commons.types.CommonTypes.Identifier
import org.studio.commons.types.CommonTypes.SchemaVersion
import java.net.URI
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicInteger

fun main(args: Array<String>) {
    if (args.firstOrNull() == "--segment-child") {
        require(args.size == 3)
        val directory = java.nio.file.Path.of(args[1])
        val segmentId = args[2]
        val sequence = ImmutableAuditSegmentStore(directory).append(
            segmentId, segmentId.toByteArray(Charsets.UTF_8)
        )
        println(sequence)
        return
    }

    if (args.firstOrNull() == "--replay-child") {
        require(args.size == 5)
        val path = java.nio.file.Path.of(args[1])
        val requestId = args[2]
        val now = Instant.parse(args[3])
        val expiry = Instant.parse(args[4])
        val claimed = LegacyFileReplayGuard(path, Clock.fixed(now, ZoneOffset.UTC))
            .claimOnce(Identifier("request", requestId), expiry)
        println(if (claimed) "CLAIMED" else "REJECTED")
        return
    }

    val now = Instant.parse("2026-12-28T00:00:00Z")
    val clock = Clock.fixed(now, ZoneOffset.UTC)
    val policy = Arbiter.Policy(
        Identifier("policy", "test-policy"), SchemaVersion(1, 0, 0),
        now.minusSeconds(60), now.plusSeconds(3600),
        listOf(Arbiter.Rule(
            Identifier("principal", "researcher"), Arbiter.PrincipalType.HUMAN,
            Identifier("action", "lookup"), Identifier("resource", "catalogue"),
            Identifier("resource-type", "catalogue"), "read", Arbiter.Effect.ALLOW
        ))
    )
    val gate = ArbiterAuthorizationGate(
        policy,
        Arbiter.PolicyVerifier { true },
        Arbiter.PrincipalVerifier { _, _ -> true }
    )
    val runtimeEpoch = "AAAAAAAAAAAAAAAAAAAAAA"
    val claims = TicketClaims("coordinator-session-ticket", "test-issuer", "researcher",
        runtimeEpoch, "studio-runtime", "operation-request", setOf("read", "write"),
        now.minusSeconds(1), now.plusSeconds(600), now.plusSeconds(4 * 3600), false, PrincipalKind.HUMAN)
    val coordinatorIngress = BoundedIngressLimiter(100.0, 10.0, 100.0, 10.0, 16)
    val desk = TicketAdmissionDesk(TicketVerifier { _, _ -> claims }, runtimeEpoch, coordinatorIngress, clock)
    val admitted = desk.admit(AdmissionTicket(byteArrayOf(1)),
        "studio-runtime", "operation-request", "read", "coordinator-test")
    check(admitted.code == TicketAdmissionCode.ACCEPTED)
    val sessions = EphemeralSessionRegistry(8, Duration.ofMinutes(2), Duration.ofMinutes(10), clock)
    val session = sessions.open(admitted.admission!!).session!!
    val sessionGate = EphemeralSessionRequestGate(sessions, "studio-runtime", "operation-request")
    val operationIngressLimiter = BoundedIngressLimiter(50_000.0, 1000.0, 50_000.0, 1000.0, 16)
    val requestSequence = java.util.concurrent.atomic.AtomicLong(0L)
    val calls = AtomicInteger()
    val capabilityGate = ExecutionCapabilityGate { operationId, required, _ ->
        CapabilityDecision(true, "jvm17-test-fixture",
            required.sorted().map { CapabilityFinding(it, CapabilityEvidenceStatus.VERIFIED, "test-only-fixture") },
            "test fixture only")
    }
    val route = FixedHttpsRoute(
        "museum-catalogue",
        URI("https://museum.example/api/record"),
        setOf("record"),
        1024
    )
    val external = ControlledExternalAdapter(mapOf("lookup-record" to route), enabled = true) { r, query, _, cancelled ->
        check(r.endpoint.host == "museum.example")
        check(query.keys == setOf("record"))
        check(!cancelled())
        calls.incrementAndGet()
        "record metadata".toByteArray()
    }
    val events = mutableListOf<AuditEvent>()
    val audit = AuditSink { events.add(it); true }
    check(runCatching {
        OperationDefinition(
            "write-record", external.adapterId, "write", "catalogue", setOf("write"),
            true, Duration.ofSeconds(30), 1024, readOnly = false
        )
    }.isFailure)
    val operation = OperationDefinition(
        "lookup-record", external.adapterId, "lookup", "catalogue", setOf("read"),
        true, Duration.ofSeconds(30), 1024
    )
    val approval = ApprovalVerifier { ref, request, policyRef, _ ->
        ref == "approved-once" && request.operationId == "lookup-record" && policyRef.isNotBlank()
    }
    val undeclaredEffectAdapter = object : OperationAdapter {
        override val adapterId: String = "unqualified-adapter"
        override fun execute(
            operation: OperationDefinition,
            request: OperationRequest,
            context: AdapterContext
        ) = AdapterResult(byteArrayOf())
    }
    val unqualifiedOperation = OperationDefinition(
        "unqualified-read", undeclaredEffectAdapter.adapterId, "lookup", "catalogue", setOf("read"),
        true, Duration.ofSeconds(30), 1024
    )
    check(runCatching {
        Coordinator(
            listOf(unqualifiedOperation), listOf(undeclaredEffectAdapter), gate, sessionGate,
            operationIngressLimiter, approval, audit, capabilityGate, clock
        )
    }.isFailure)
    val coordinator = Coordinator(listOf(operation), listOf(external), gate, sessionGate, operationIngressLimiter, approval, audit, capabilityGate, clock)

    fun request(
        id: String,
        approvalRef: String? = "approved-once",
        args: Map<String, String> = mapOf("record" to "A-1"),
        action: String = "lookup",
        scope: String = "read",
        sequence: Long = requestSequence.incrementAndGet(),
        sessionCredential: String = session.sessionId
    ) = OperationRequest(
        id, "researcher", PrincipalKind.HUMAN, "lookup-record", action,
        "catalogue", "catalogue", scope, sessionCredential, sequence, now, now.plusSeconds(120),
        args, ByteArray(0), approvalRef
    )

    val immutableRequest = request("immutable-request")
    check(runCatching { (immutableRequest.arguments as MutableMap<String, String>)["record"] = "changed" }.isFailure)
    check(runCatching { (operation.allowedScopes as MutableSet<String>).add("admin") }.isFailure)
    check(runCatching { (route.allowedQueryKeys as MutableSet<String>).add("admin") }.isFailure)
    check(runCatching { (route.approvedAddresses as MutableSet<String>).add("127.0.0.1") }.isFailure)

    val firstOperationRequest = request("req-001")
    val completed = coordinator.execute(firstOperationRequest)
    check(completed.code == ResultCode.COMPLETED)
    check(completed.output()?.decodeToString() == "record metadata")
    check(!completed.toString().contains("record metadata"))
    val returnedOutput = completed.output()!!
    returnedOutput[0] = 0
    check(completed.output()?.decodeToString() == "record metadata")
    check(calls.get() == 1)
    check(events.size == 2)

    // Replaying the same authenticated session sequence is rejected before policy or execution.
    check(coordinator.execute(firstOperationRequest).code == ResultCode.DENIED_SESSION)
    check(calls.get() == 1)
    check(coordinator.execute(request("req-002", null)).code == ResultCode.DENIED_APPROVAL)
    check(calls.get() == 1)

    check(coordinator.execute(request("req-003", args = mapOf("host" to "attacker.example"))).code ==
        ResultCode.ADAPTER_FAILED)
    check(calls.get() == 1)

    check(coordinator.execute(request("req-004", action = "delete")).code == ResultCode.DENIED_ACTION)
    check(coordinator.execute(request("req-005", scope = "write")).code == ResultCode.DENIED_SCOPE)
    check(calls.get() == 1)
    val transactionAuditCount = events.size

    val denyCoordinator = Coordinator(
        listOf(operation), listOf(external),
        AuthorizationGate { _, _ -> AuthorizationOutcome(false, "p", "EXPLICIT_DENY") },
        sessionGate, operationIngressLimiter, approval, audit, capabilityGate, clock
    )
    check(denyCoordinator.execute(request("req-006")).code == ResultCode.DENIED_AUTHORIZATION)
    check(events.size == transactionAuditCount) // Policy denials do not create per-request durable audit entries.
    repeat(10_000) { i ->
        check(denyCoordinator.execute(request("policy-denied-$i")).code == ResultCode.DENIED_AUTHORIZATION)
    }
    check(events.size == transactionAuditCount)
    check(calls.get() == 1)

    val capabilityDenied = Coordinator(
        listOf(operation), listOf(external), gate, sessionGate, operationIngressLimiter, approval, audit,
        ExecutionCapabilityGate { _, _, _ ->
            CapabilityDecision(false, "unqualified-test-profile",
                listOf(CapabilityFinding("coordinator.request-boundary",
                    CapabilityEvidenceStatus.UNKNOWN, null)), "missing evidence")
        }, clock
    )
    check(capabilityDenied.execute(request("req-capability-denied")).code == ResultCode.DENIED_CAPABILITY)
    check(calls.get() == 1)

    // Invalid sessions must not create one durable audit record per probe.
    val unauthenticatedEvents = mutableListOf<AuditEvent>()
    val invalidSessionCoordinator = Coordinator(
        listOf(operation), listOf(external), gate,
        SessionRequestGate { SessionRequestCode.INVALID_SESSION }, operationIngressLimiter, approval,
        AuditSink { unauthenticatedEvents.add(it); true }, capabilityGate, clock
    )
    check(invalidSessionCoordinator.execute(request("req-invalid-session", sequence = 1L)).code == ResultCode.DENIED_SESSION)
    repeat(10_000) { i ->
        check(invalidSessionCoordinator.execute(request("invalid-session-$i", sequence = 1L)).code == ResultCode.DENIED_SESSION)
    }
    check(unauthenticatedEvents.isEmpty())

    // The operation ingress limiter runs before the session lookup and has fixed memory.
    val sessionLookupCalls = AtomicInteger()
    val singleAdmissionLimiter = BoundedIngressLimiter(1.0, 1.0, 1.0, 1.0, 4)
    val ingressLimitedCoordinator = Coordinator(
        listOf(operation), listOf(external),
        AuthorizationGate { _, _ -> AuthorizationOutcome(false, "p", "EXPLICIT_DENY") },
        SessionRequestGate { sessionLookupCalls.incrementAndGet(); SessionRequestCode.ACCEPTED },
        singleAdmissionLimiter, approval, audit, capabilityGate, clock
    )
    check(ingressLimitedCoordinator.execute(request("ingress-first"), trustedSourceIdentity = "source-a").code ==
        ResultCode.DENIED_AUTHORIZATION)
    check(ingressLimitedCoordinator.execute(request("ingress-second"), trustedSourceIdentity = "source-b").code ==
        ResultCode.DENIED_INGRESS)
    check(sessionLookupCalls.get() == 1)

    val failedAuditCoordinator = Coordinator(
        listOf(operation), listOf(external), gate, sessionGate, operationIngressLimiter, approval,
        AuditSink { false }, capabilityGate, clock
    )
    check(failedAuditCoordinator.execute(request("req-007")).code == ResultCode.DENIED_AUDIT_UNAVAILABLE)
    check(calls.get() == 1)

    val wrongResource = request("req-008")
    val mismatch = OperationRequest(
        wrongResource.requestId, wrongResource.principalId, wrongResource.principalKind,
        wrongResource.operationId, wrongResource.actionId, wrongResource.resourceId,
        "other-type", wrongResource.scope, wrongResource.sessionCredential(),
        wrongResource.sequence, wrongResource.issuedAt, wrongResource.expiresAt,
        wrongResource.arguments, wrongResource.payload(), wrongResource.approvalReference
    )
    check(coordinator.execute(mismatch).code == ResultCode.DENIED_RESOURCE_TYPE)
    check(calls.get() == 1)

    val oversizeRoute = FixedHttpsRoute(
        "museum-catalogue-large", URI("https://museum.example/api/record"), setOf("record"), 4096
    )
    val outputTooLarge = ControlledExternalAdapter(mapOf("lookup-record" to oversizeRoute), enabled = true) { _, _, _, _ ->
        ByteArray(2048)
    }
    val boundedCoordinator = Coordinator(
        listOf(operation), listOf(outputTooLarge), gate, sessionGate, operationIngressLimiter, approval, audit, capabilityGate, clock
    )
    check(boundedCoordinator.execute(request("req-009")).code == ResultCode.OUTPUT_LIMIT_EXCEEDED)

    val cancellation = CancellationSource()
    check(cancellation.cancel())
    check(coordinator.execute(request("req-010"), cancellation.token).code == ResultCode.CANCELLED)
    check(calls.get() == 1)

    val disabledTransportCalls = AtomicInteger()
    val disabledExternal = ControlledExternalAdapter(mapOf("lookup-record" to route)) { _, _, _, _ ->
        disabledTransportCalls.incrementAndGet()
        ByteArray(0)
    }
    val disabledCoordinator = Coordinator(
        listOf(operation), listOf(disabledExternal), gate, sessionGate, operationIngressLimiter, approval, audit, capabilityGate, clock
    )
    check(disabledCoordinator.execute(request("req-011")).code == ResultCode.ADAPTER_FAILED)
    check(disabledTransportCalls.get() == 0)

    val noRedirectRoute = runCatching {
        FixedHttpsRoute("bad", URI("https://museum.example/api/record?redirect=https://evil.example"),
            emptySet(), 1024)
    }
    check(noRedirectRoute.isFailure)

    runSignedApprovalVerifierContractTests()
    runTrustManifestContractTests()
    runLiaisonAssuranceDeskContractTests()
    runAdmissionAndSessionContractTests()
    runDurableLedgerContractTests()
    runPinnedHttpsTransportContractTests()
    println("coordinator contract tests: PASS")
}
