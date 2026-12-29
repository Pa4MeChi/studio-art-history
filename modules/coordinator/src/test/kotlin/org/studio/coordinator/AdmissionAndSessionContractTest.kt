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
    val claims = HashMap<String, TicketClaims>()
    val verifier = TicketVerifier { bytes, _ -> claims[bytes.decodeToString()] }
    val replay = SingleUseTicketWindow(2, ByteArray(32) { (it + 1).toByte() })
    val desk = TicketAdmissionDesk(verifier, replay, clock)

    fun addTicket(id: String, singleUse: Boolean = true, audience: String = "studio-runtime",
                  purpose: String = "lesson-entry", scopes: Set<String> = setOf("lesson.read"),
                  issued: Instant = now, expiry: Instant = now.plusSeconds(300)) {
        claims[id] = TicketClaims(id, "issuer-1", "artist-1", audience, purpose,
            scopes, issued, expiry, singleUse)
    }
    fun admit(id: String, target: TicketAdmissionDesk = desk) =
        target.admit(AdmissionTicket(id.toByteArray()), "studio-runtime", "lesson-entry", "lesson.read")

    addTicket("one")
    check(admit("one").code == TicketAdmissionCode.ACCEPTED)
    check(admit("one").code == TicketAdmissionCode.REPLAY)
    check(replay.size(now) == 1)

    addTicket("wrong-audience", audience = "other-runtime")
    check(admit("wrong-audience").code == TicketAdmissionCode.WRONG_AUDIENCE)
    addTicket("wrong-purpose", purpose = "other-purpose")
    check(admit("wrong-purpose").code == TicketAdmissionCode.WRONG_PURPOSE)
    addTicket("wrong-scope", scopes = setOf("lesson.draw"))
    check(admit("wrong-scope").code == TicketAdmissionCode.INSUFFICIENT_SCOPE)
    check(replay.size(now) == 1) // Rejected tickets did not consume replay state.

    addTicket("two")
    check(admit("two").code == TicketAdmissionCode.ACCEPTED)
    addTicket("three")
    check(admit("three").code == TicketAdmissionCode.REPLAY_CAPACITY)
    check(replay.size(now) == 2)

    val noWindow = TicketAdmissionDesk(
        TicketVerifier { _, _ -> TicketClaims("no-window", "issuer-1", "artist-1",
            "studio-runtime", "lesson-entry", setOf("lesson.read"), now, now.plusSeconds(60), true) },
        null, clock
    )
    check(noWindow.admit(AdmissionTicket(byteArrayOf(1)), "studio-runtime", "lesson-entry",
        "lesson.read").code == TicketAdmissionCode.REPLAY_PROTECTION_UNAVAILABLE)

    val future = TicketAdmissionDesk(
        TicketVerifier { _, _ -> TicketClaims("future", "issuer-1", "artist-1",
            "studio-runtime", "lesson-entry", setOf("lesson.read"), now.plusSeconds(60),
            now.plusSeconds(120), false) }, null, clock
    )
    check(future.admit(AdmissionTicket(byteArrayOf(1)), "studio-runtime", "lesson-entry",
        "lesson.read").code == TicketAdmissionCode.NOT_YET_VALID)

    // A flood of unique invalid tickets creates no per-ticket rejection or session state.
    val floodWindow = SingleUseTicketWindow(8, ByteArray(32) { 7 })
    var checks = 0
    val invalidDesk = TicketAdmissionDesk(TicketVerifier { _, _ -> checks++; null }, floodWindow, clock)
    repeat(10_000) { i ->
        check(invalidDesk.admit(AdmissionTicket("invalid-$i".toByteArray()),
            "studio-runtime", "lesson-entry", "lesson.read").code == TicketAdmissionCode.INVALID)
    }
    check(checks == 10_000)
    check(floodWindow.size(now) == 0)

    val nano = TestNanoClock()
    val registry = EphemeralSessionRegistry(1, Duration.ofSeconds(5), Duration.ofMinutes(2),
        clock, nano::now)
    addTicket("session-a", singleUse = false)
    val reusableDesk = TicketAdmissionDesk(verifier, null, clock)
    val a = reusableDesk.admit(AdmissionTicket("session-a".toByteArray()),
        "studio-runtime", "lesson-entry", "lesson.read")
    check(a.code == TicketAdmissionCode.ACCEPTED)
    val opened = registry.open(a.admission!!)
    check(opened.code == SessionOpenCode.OPENED)
    val session = opened.session!!
    check(registry.activeCount() == 1)
    check(registry.validate(session.sessionId, "studio-runtime", "lesson-entry", "lesson.read") != null)
    check(registry.validate(session.sessionId, "other-runtime", "lesson-entry", "lesson.read") == null)
    check(registry.validate(session.sessionId, "studio-runtime", "lesson-entry", "lesson.admin") == null)

    addTicket("session-b", singleUse = false)
    val b = reusableDesk.admit(AdmissionTicket("session-b".toByteArray()),
        "studio-runtime", "lesson-entry", "lesson.read")
    check(registry.open(b.admission!!).code == SessionOpenCode.CAPACITY_REACHED)
    check(registry.activeCount() == 1) // A live session is not evicted to admit another.

    nano.advance(Duration.ofSeconds(6))
    check(registry.validate(session.sessionId, "studio-runtime", "lesson-entry", "lesson.read") == null)
    check(registry.activeCount() == 0) // Expiry removes the entry; no tombstone remains.
    check(registry.closeSubject("artist-1") == 0)

    val closeRegistry = EphemeralSessionRegistry(2, Duration.ofMinutes(1), Duration.ofMinutes(2),
        clock, nano::now)
    val reopened = closeRegistry.open(a.admission!!).session!!
    check(closeRegistry.closeSubject("artist-1") == 1)
    check(closeRegistry.validate(reopened.sessionId, "studio-runtime", "lesson-entry", "lesson.read") == null)

    val limiter = BoundedIngressLimiter(20_000.0, 1.0, 2.0, 0.1, 16,
        ByteArray(32) { (it + 3).toByte() })
    repeat(10_000) { i -> limiter.allow("trusted-ingress-$i", 100L) }
    check(limiter.stateSlotCount() == 16)
    check(!limiter.allow("", 100L))
    check(!limiter.allow("x".repeat(129), 100L))

    val expiryWindow = SingleUseTicketWindow(1, ByteArray(32) { 9 })
    check(expiryWindow.claim("issuer-1", "short", now.plusSeconds(5), now) == SingleUseClaim.CLAIMED)
    check(expiryWindow.size(now.plusSeconds(5)) == 0)
    check(expiryWindow.claim("issuer-1", "short", now.plusSeconds(5), now.plusSeconds(5)) ==
        SingleUseClaim.EXPIRED)

    println("ticket admission, bounded ingress and ephemeral session contracts: PASS")
}
