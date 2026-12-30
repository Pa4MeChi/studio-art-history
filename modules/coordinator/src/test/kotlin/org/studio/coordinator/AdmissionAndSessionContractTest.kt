package org.studio.coordinator

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicLong

private class TestNanoClock {
    private val nanos = AtomicLong(1_000_000_000L)
    fun now(): Long = nanos.get()
    fun advance(d: Duration) { nanos.addAndGet(d.toNanos()) }
}

fun runAdmissionAndSessionContractTests() {
    val now = Instant.parse("2026-12-29T12:00:00Z")
    val clock = Clock.fixed(now, ZoneOffset.UTC)
    val generatedEpochA = RuntimeEpoch.generate()
    val generatedEpochB = RuntimeEpoch.generate()
    check(generatedEpochA.value.matches(Regex("[A-Za-z0-9_-]{22}")))
    check(generatedEpochA.value != generatedEpochB.value)
    val runtimeEpoch = "AAAAAAAAAAAAAAAAAAAAAA"
    val claims = HashMap<String, TicketClaims>()
    val verifier = TicketVerifier { bytes, _ -> claims[bytes.decodeToString()] }
    val ingressLimiter = BoundedIngressLimiter(20_000.0, 1.0, 20_000.0, 1.0, 16)
    val desk = TicketAdmissionDesk(verifier, runtimeEpoch, ingressLimiter, clock)

    fun addTicket(id: String, singleUse: Boolean = true, audience: String = "studio-runtime",
                  purpose: String = "lesson-entry", scopes: Set<String> = setOf("lesson.read"),
                  issued: Instant = now, expiry: Instant = now.plusSeconds(300)) {
        claims[id] = TicketClaims(id, "issuer-1", "artist-1", runtimeEpoch, audience, purpose,
            scopes, issued, expiry, issued.plusSeconds(3600), singleUse, PrincipalKind.HUMAN)
    }
    fun admit(id: String) =
        desk.admit(AdmissionTicket(id.toByteArray()), "studio-runtime", "lesson-entry", "lesson.read", "trusted-test-ingress")

    val moduleClaims = TicketClaims(
        "module-ticket", "issuer-1", "module-1", runtimeEpoch, "studio-runtime", "lesson-entry",
        setOf("lesson.read"), now.minusSeconds(1), now.plusSeconds(300), now.plusSeconds(3600),
        false, PrincipalKind.MODULE
    )
    check(AdmissionTicketCodec.decode(AdmissionTicketCodec.encode(moduleClaims)).principalKind == PrincipalKind.MODULE)
    val unknownKindTicket = AdmissionTicketCodec.encode(moduleClaims).clone().also { it[it.lastIndex] = 0x7f }
    check(runCatching { AdmissionTicketCodec.decode(unknownKindTicket) }.isFailure)
    val moduleAdmission = VerifiedAdmission(moduleClaims)
    val moduleRegistry = EphemeralSessionRegistry(2, Duration.ofMinutes(1), Duration.ofMinutes(2), clock)
    val moduleSession = moduleRegistry.open(moduleAdmission).session!!
    check(moduleSession.principalKind == PrincipalKind.MODULE)
    check(moduleRegistry.validateRequest(
        moduleSession.sessionId, "studio-runtime", "lesson-entry", "lesson.read",
        "module-1", PrincipalKind.HUMAN, 1L
    ).code == SessionRequestCode.WRONG_PRINCIPAL_KIND)
    check(moduleRegistry.validateRequest(
        moduleSession.sessionId, "studio-runtime", "lesson-entry", "lesson.read",
        "module-1", PrincipalKind.MODULE, 1L
    ).code == SessionRequestCode.ACCEPTED)

    addTicket("one")
    check(admit("one").code == TicketAdmissionCode.ACCEPTED)
    check(admit("one").code == TicketAdmissionCode.ACCEPTED) // Ticket desk itself is stateless.

    claims["wrong-runtime"] = TicketClaims("wrong-runtime", "issuer-1", "artist-1",
        "BBBBBBBBBBBBBBBBBBBBBB", "studio-runtime", "lesson-entry", setOf("lesson.read"),
        now, now.plusSeconds(300), now.plusSeconds(3600), true, PrincipalKind.HUMAN)
    check(admit("wrong-runtime").code == TicketAdmissionCode.WRONG_RUNTIME)

    addTicket("wrong-audience", audience = "other-runtime")
    check(admit("wrong-audience").code == TicketAdmissionCode.WRONG_AUDIENCE)
    addTicket("wrong-purpose", purpose = "other-purpose")
    check(admit("wrong-purpose").code == TicketAdmissionCode.WRONG_PURPOSE)
    addTicket("wrong-scope", scopes = setOf("lesson.draw"))
    check(admit("wrong-scope").code == TicketAdmissionCode.INSUFFICIENT_SCOPE)

    val noWindowAdmission = admit("one")
    val noWindowRegistry = EphemeralSessionRegistry(
        2, Duration.ofMinutes(1), Duration.ofMinutes(2), clock
    )
    check(noWindowRegistry.open(noWindowAdmission.admission!!).code ==
        SessionOpenCode.REPLAY_PROTECTION_UNAVAILABLE)

    val future = TicketAdmissionDesk(
        TicketVerifier { _, _ -> TicketClaims("future", "issuer-1", "artist-1",
            runtimeEpoch, "studio-runtime", "lesson-entry", setOf("lesson.read"), now.plusSeconds(60),
            now.plusSeconds(120), now.plusSeconds(3600), false, PrincipalKind.HUMAN) }, runtimeEpoch,
        BoundedIngressLimiter(10.0, 1.0, 10.0, 1.0, 8), clock
    )
    check(future.admit(AdmissionTicket(byteArrayOf(1)), "studio-runtime", "lesson-entry",
        "lesson.read", "trusted-test-source").code == TicketAdmissionCode.NOT_YET_VALID)

    // A flood of unique invalid tickets creates no per-ticket rejection, replay or session state.
    val floodWindow = SingleUseTicketWindow(8, ByteArray(32) { 7 })
    var checks = 0
    val invalidDesk = TicketAdmissionDesk(TicketVerifier { _, _ -> checks++; null }, runtimeEpoch,
        BoundedIngressLimiter(20_000.0, 1.0, 20_000.0, 1.0, 16), clock)
    val nano = TestNanoClock()
    val floodRegistry = EphemeralSessionRegistry(
        4, Duration.ofSeconds(30), Duration.ofMinutes(2), clock, nano::now,
        singleUseWindow = floodWindow
    )
    repeat(10_000) { i ->
        val rejected = invalidDesk.admit(AdmissionTicket("invalid-$i".toByteArray()),
            "studio-runtime", "lesson-entry", "lesson.read", "untrusted-source-$i")
        check(rejected.code == TicketAdmissionCode.INVALID)
    }
    check(checks == 10_000)
    check(floodWindow.size(now) == 0)
    check(floodRegistry.activeCount() == 0)

    // The receiving session manager claims authenticated single-use tickets.
    addTicket("one-session")
    val oneSessionAdmission = admit("one-session").admission!!
    val oneSessionWindow = SingleUseTicketWindow(2, ByteArray(32) { 4 })
    val oneSessionRegistry = EphemeralSessionRegistry(
        2, Duration.ofMinutes(1), Duration.ofMinutes(2), clock, nano::now,
        singleUseWindow = oneSessionWindow
    )
    check(oneSessionRegistry.open(oneSessionAdmission).code == SessionOpenCode.OPENED)
    check(oneSessionRegistry.open(oneSessionAdmission).code == SessionOpenCode.REPLAYED_TICKET)
    check(oneSessionWindow.size(now) == 1)
    check(oneSessionRegistry.open(admit("one-session").admission!!).code ==
        SessionOpenCode.REPLAYED_TICKET)

    // Replay capacity fails closed; a still-live accepted nonce is never evicted.
    addTicket("cap-a")
    addTicket("cap-b")
    val capacityWindow = SingleUseTicketWindow(1, ByteArray(32) { 5 })
    val capacityRegistry = EphemeralSessionRegistry(
        3, Duration.ofMinutes(1), Duration.ofMinutes(2), clock, nano::now,
        singleUseWindow = capacityWindow
    )
    check(capacityRegistry.open(admit("cap-a").admission!!).code == SessionOpenCode.OPENED)
    check(capacityRegistry.open(admit("cap-b").admission!!).code == SessionOpenCode.REPLAY_CAPACITY)
    check(capacityWindow.size(now) == 1)

    // Session capacity is checked before a one-time ticket is consumed.
    addTicket("fill-session", singleUse = false)
    addTicket("deferred-session")
    val deferWindow = SingleUseTicketWindow(2, ByteArray(32) { 6 })
    val deferRegistry = EphemeralSessionRegistry(
        1, Duration.ofMinutes(1), Duration.ofMinutes(2), clock, nano::now,
        singleUseWindow = deferWindow
    )
    val fill = deferRegistry.open(admit("fill-session").admission!!).session!!
    val deferred = admit("deferred-session").admission!!
    check(deferRegistry.open(deferred).code == SessionOpenCode.CAPACITY_REACHED)
    check(deferWindow.size(now) == 0)
    check(deferRegistry.close(fill.sessionId))
    check(deferRegistry.open(deferred).code == SessionOpenCode.OPENED)

    // Active sessions expire and are removed, not retained as blacklist tombstones.
    // The admission ticket expires quickly, but its signed session expiry and runtime policy
    // allow the admitted session to continue after the ticket itself is no longer usable.
    addTicket("short-admission-ticket", singleUse = false, expiry = now.plusSeconds(5))
    val shortAdmission = admit("short-admission-ticket")
    check(shortAdmission.code == TicketAdmissionCode.ACCEPTED)
    val shortSessionRegistry = EphemeralSessionRegistry(
        1, Duration.ofMinutes(10), Duration.ofMinutes(30), clock, nano::now
    )
    val shortSession = shortSessionRegistry.open(shortAdmission.admission!!).session!!
    check(shortSession.absoluteExpiresAt.isAfter(claims["short-admission-ticket"]!!.expiresAt))

    addTicket("session-a", singleUse = false)
    val registry = EphemeralSessionRegistry(
        1, Duration.ofSeconds(5), Duration.ofMinutes(2), clock, nano::now
    )
    val a = admit("session-a")
    check(a.code == TicketAdmissionCode.ACCEPTED)
    val opened = registry.open(a.admission!!)
    check(opened.code == SessionOpenCode.OPENED)
    val session = opened.session!!
    check(registry.activeCount() == 1)
    check(!session.toString().contains(session.sessionId)) // Bearer credential must not leak via toString/logging.
    check(registry.validate(session.sessionId, "studio-runtime", "lesson-entry", "lesson.read") != null)
    check(registry.validate(session.sessionId, "other-runtime", "lesson-entry", "lesson.read") == null)
    check(registry.validate(session.sessionId, "studio-runtime", "lesson-entry", "lesson.admin") == null)

    check(registry.validateRequest(session.sessionId, "studio-runtime", "lesson-entry", "lesson.read", "artist-1", PrincipalKind.MODULE, 1L).code ==
        SessionRequestCode.WRONG_PRINCIPAL_KIND)
    check(registry.validateRequest(session.sessionId, "studio-runtime", "lesson-entry", "lesson.read", "artist-1", PrincipalKind.SERVICE, 1L).code ==
        SessionRequestCode.WRONG_PRINCIPAL_KIND)
    check(registry.validateRequest(session.sessionId, "studio-runtime", "lesson-entry", "lesson.read", "artist-1", PrincipalKind.HUMAN, 1L).code ==
        SessionRequestCode.ACCEPTED)
    check(registry.validateRequest(session.sessionId, "studio-runtime", "lesson-entry", "lesson.read", "intruder", PrincipalKind.HUMAN, 2L).code ==
        SessionRequestCode.WRONG_SUBJECT)
    check(registry.validateRequest(session.sessionId, "studio-runtime", "lesson-entry", "lesson.read", "artist-1", PrincipalKind.HUMAN, 2L).code ==
        SessionRequestCode.ACCEPTED)
    check(registry.validateRequest(session.sessionId, "studio-runtime", "lesson-entry", "lesson.read", "artist-1", PrincipalKind.HUMAN, 1L).code ==
        SessionRequestCode.REPLAY)
    check(registry.validateRequest(session.sessionId, "studio-runtime", "lesson-entry", "lesson.admin", "artist-1", PrincipalKind.HUMAN, 2L).code ==
        SessionRequestCode.INSUFFICIENT_SCOPE)
    check(registry.validateRequest(session.sessionId, "studio-runtime", "lesson-entry", "lesson.read", "artist-1", PrincipalKind.HUMAN, 2L).code ==
        SessionRequestCode.REPLAY)
    check(registry.validateRequest(session.sessionId, "studio-runtime", "lesson-entry", "lesson.read", "artist-1", PrincipalKind.HUMAN, 4L).code ==
        SessionRequestCode.ACCEPTED)
    check(registry.validateRequest(session.sessionId, "studio-runtime", "lesson-entry", "lesson.read", "artist-1", PrincipalKind.HUMAN, 3L).code ==
        SessionRequestCode.ACCEPTED) // Out-of-order delivery inside the window.
    check(registry.validateRequest(session.sessionId, "studio-runtime", "lesson-entry", "lesson.read", "artist-1", PrincipalKind.HUMAN, 3L).code ==
        SessionRequestCode.REPLAY)
    (5L..10_000L).forEach { sequence ->
        check(registry.validateRequest(session.sessionId, "studio-runtime", "lesson-entry",
            "lesson.read", "artist-1", PrincipalKind.HUMAN, sequence).code == SessionRequestCode.ACCEPTED)
    }
    check(registry.validateRequest(session.sessionId, "studio-runtime", "lesson-entry", "lesson.read", "artist-1", PrincipalKind.HUMAN, 10_000L).code ==
        SessionRequestCode.REPLAY)
    check(registry.validateRequest(session.sessionId, "studio-runtime", "lesson-entry", "lesson.read", "artist-1", PrincipalKind.HUMAN, 1L).code ==
        SessionRequestCode.TOO_OLD)

    addTicket("session-b", singleUse = false)
    val b = admit("session-b")
    check(registry.open(b.admission!!).code == SessionOpenCode.CAPACITY_REACHED)
    check(registry.activeCount() == 1)

    nano.advance(Duration.ofSeconds(6))
    check(registry.validate(session.sessionId, "studio-runtime", "lesson-entry", "lesson.read") == null)
    check(registry.activeCount() == 0)
    check(registry.closeSubject("artist-1") == 0)

    val closeRegistry = EphemeralSessionRegistry(2, Duration.ofMinutes(1), Duration.ofMinutes(2),
        clock, nano::now)
    val reopened = closeRegistry.open(a.admission).session!!
    check(closeRegistry.closeSubject("artist-1") == 1)
    check(closeRegistry.validate(reopened.sessionId, "studio-runtime", "lesson-entry", "lesson.read") == null)

    val limiter = BoundedIngressLimiter(20_000.0, 1.0, 2.0, 0.1, 16,
        ByteArray(32) { (it + 3).toByte() })
    repeat(10_000) { i -> limiter.allow("trusted-ingress-$i", 100L) }
    check(limiter.stateSlotCount() == 16)
    check(!limiter.allow("", 100L))
    check(!limiter.allow("x".repeat(129), 100L))

    val boundedSequence = SlidingSequenceWindow(width = 64, maxForwardJump = 10)
    check(boundedSequence.claim(1L) == SequenceClaim.ACCEPTED)
    check(boundedSequence.claim(100L) == SequenceClaim.FORWARD_JUMP)
    check(boundedSequence.claim(2L) == SequenceClaim.ACCEPTED)
    check(boundedSequence.claim(1L) == SequenceClaim.REPLAY)
    check(boundedSequence.claim(3L) == SequenceClaim.ACCEPTED)
    check(boundedSequence.claim(2L) == SequenceClaim.REPLAY)
    check(boundedSequence.claim(0L) == SequenceClaim.INVALID)
    check(boundedSequence.capacityBits() == 64)
    val staleSequence = SlidingSequenceWindow(width = 64, maxForwardJump = 100L)
    check(staleSequence.claim(1L) == SequenceClaim.ACCEPTED)
    check(staleSequence.claim(65L) == SequenceClaim.ACCEPTED)
    check(staleSequence.claim(1L) == SequenceClaim.TOO_OLD)

    val shiftWindow = SlidingSequenceWindow(width = 128, maxForwardJump = 1000L)
    check(shiftWindow.claim(1L) == SequenceClaim.ACCEPTED)
    check(shiftWindow.claim(64L) == SequenceClaim.ACCEPTED)
    check(shiftWindow.claim(65L) == SequenceClaim.ACCEPTED)
    check(shiftWindow.claim(2L) == SequenceClaim.ACCEPTED)
    check(shiftWindow.claim(1L) == SequenceClaim.REPLAY)

    val expiryWindow = SingleUseTicketWindow(1, ByteArray(32) { 9 })
    check(expiryWindow.claim("issuer-1", "short", now.plusSeconds(5), now) == SingleUseClaim.CLAIMED)
    check(expiryWindow.size(now.plusSeconds(5)) == 0)
    check(expiryWindow.claim("issuer-1", "short", now.plusSeconds(5), now.plusSeconds(5)) ==
        SingleUseClaim.EXPIRED)

    var verifiedCount = 0
    val tightDesk = TicketAdmissionDesk(
        TicketVerifier { _, _ ->
            verifiedCount++
            TicketClaims("limited", "issuer-1", "artist-1", runtimeEpoch, "studio-runtime",
                "lesson-entry", setOf("lesson.read"), now, now.plusSeconds(60), now.plusSeconds(3600), false, PrincipalKind.HUMAN)
        },
        runtimeEpoch, BoundedIngressLimiter(1.0, 1.0, 1.0, 1.0, 4), clock
    )
    check(tightDesk.admit(AdmissionTicket(byteArrayOf(1)), "studio-runtime", "lesson-entry",
        "lesson.read", "trusted-source").code == TicketAdmissionCode.ACCEPTED)
    check(tightDesk.admit(AdmissionTicket(byteArrayOf(2)), "studio-runtime", "lesson-entry",
        "lesson.read", "different-source").code == TicketAdmissionCode.RATE_LIMITED)
    check(verifiedCount == 1)

    println("ticket admission, bounded ingress and ephemeral session contracts: PASS")
}
