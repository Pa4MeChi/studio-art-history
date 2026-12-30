package org.studio.coordinator

import java.nio.ByteBuffer
import java.security.SecureRandom
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.Collections
import java.util.PriorityQueue
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

private val ADMISSION_ID = Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}")
private val SESSION_ID = Regex("[A-Za-z0-9_-]{40,64}")

private fun boundedTicketCopy(bytes: ByteArray): ByteArray {
    require(bytes.size <= 65_536) { "Ticket exceeds absolute input limit" }
    return bytes.clone()
}

private fun immutableTicketScopes(scopes: Set<String>): Set<String> {
    require(scopes.size in 1..32) { "Ticket scope count exceeds limit" }
    scopes.forEach { require(ADMISSION_ID.matches(it)) }
    return Collections.unmodifiableSet(scopes.toSet())
}

class AdmissionTicket(bytes: ByteArray) {
    private val value = boundedTicketCopy(bytes)
    init { require(value.size <= 65_536) }
    fun bytes(): ByteArray = value.clone()
}

class TicketClaims(
    val ticketId: String,
    val issuerId: String,
    val subjectId: String,
    val runtimeEpoch: String,
    val audience: String,
    val purpose: String,
    scopes: Set<String>,
    val issuedAt: Instant,
    val expiresAt: Instant,
    val sessionExpiresAt: Instant,
    val singleUse: Boolean,
    val principalKind: PrincipalKind = PrincipalKind.HUMAN
) {
    val scopes: Set<String> = immutableTicketScopes(scopes)
    init {
        listOf(ticketId, issuerId, subjectId, audience, purpose).forEach {
            require(ADMISSION_ID.matches(it))
        }
        require(runtimeEpoch.matches(Regex("[A-Za-z0-9_-]{22}"))) {
            "Runtime epoch must be a 128-bit base64url identifier"
        }
        require(this.scopes.isNotEmpty() && this.scopes.size <= 32)
        this.scopes.forEach { require(ADMISSION_ID.matches(it)) }
        require(expiresAt.isAfter(issuedAt))
        require(sessionExpiresAt.isAfter(issuedAt))
    }
}

/** Must verify canonical encoding, signature/MAC, trusted issuer and key status without writing rejected input. */
fun interface TicketVerifier {
    fun verify(ticketBytes: ByteArray, now: Instant): TicketClaims?
}

enum class TicketAdmissionCode {
    ACCEPTED, RATE_LIMITED, MALFORMED, INVALID, NOT_YET_VALID, EXPIRED, WRONG_RUNTIME, WRONG_AUDIENCE,
    WRONG_PURPOSE, INSUFFICIENT_SCOPE
}

class VerifiedAdmission internal constructor(val claims: TicketClaims)

data class TicketAdmissionResult(val code: TicketAdmissionCode, val admission: VerifiedAdmission? = null) {
    init { require((code == TicketAdmissionCode.ACCEPTED) == (admission != null)) }
}

enum class SingleUseClaim { CLAIMED, REPLAY, FULL, EXPIRED }

/**
 * Bounded replay state for successfully authenticated single-use tickets only.
 * Invalid tickets never enter this window. Capacity exhaustion rejects new tickets;
 * it never evicts a still-live claim and reopens a replay.
 */
class SingleUseTicketWindow(
    private val capacity: Int,
    hashKey: ByteArray = ByteArray(32).also(SecureRandom()::nextBytes)
) {
    private data class Expiry(val digest: String, val at: Instant)
    private val secret = SecretKeySpec(hashKey.clone(), "HmacSHA256")
    private val entries = HashMap<String, Instant>()
    private val expiries = PriorityQueue<Expiry>(compareBy<Expiry> { it.at }.thenBy { it.digest })

    init {
        require(capacity in 1..1_000_000)
        require(hashKey.size >= 32)
    }

    @Synchronized
    fun claim(issuer: String, ticketId: String, expiresAt: Instant, now: Instant): SingleUseClaim {
        if (!expiresAt.isAfter(now)) return SingleUseClaim.EXPIRED
        prune(now)
        val digest = digest(issuer, ticketId)
        if (entries.containsKey(digest)) return SingleUseClaim.REPLAY
        if (entries.size >= capacity) return SingleUseClaim.FULL
        entries[digest] = expiresAt
        expiries.add(Expiry(digest, expiresAt))
        return SingleUseClaim.CLAIMED
    }

    @Synchronized
    fun size(now: Instant): Int {
        prune(now)
        return entries.size
    }

    private fun prune(now: Instant) {
        while (true) {
            val first = expiries.peek() ?: return
            if (first.at.isAfter(now)) return
            expiries.remove()
            if (entries[first.digest] == first.at) entries.remove(first.digest)
        }
    }

    private fun digest(issuer: String, ticketId: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(secret)
        mac.update(issuer.toByteArray(Charsets.UTF_8))
        mac.update(0.toByte())
        mac.update(ticketId.toByteArray(Charsets.UTF_8))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal())
    }
}

/**
 * Random, non-secret identifier for one receiving-process lifetime.
 * The trusted ticket issuer must bind each ticket to the current value.
 * Regenerate on every runtime start; never restore it from backup.
 */
class RuntimeEpoch private constructor(val value: String) {
    companion object {
        fun generate(random: SecureRandom = SecureRandom()): RuntimeEpoch {
            val bytes = ByteArray(16)
            random.nextBytes(bytes)
            return RuntimeEpoch(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes))
        }
    }
}

/** Stateless validation: rejected tickets create no session, replay or per-ticket blacklist record. */
class TicketAdmissionDesk(
    private val verifier: TicketVerifier,
    private val expectedRuntimeEpoch: String,
    private val ingressLimiter: BoundedIngressLimiter,
    private val clock: Clock = Clock.systemUTC(),
    private val maxTicketBytes: Int = 4096,
    private val maxLifetime: Duration = Duration.ofMinutes(15),
    private val maxSessionLifetime: Duration = Duration.ofHours(8),
    private val clockSkew: Duration = Duration.ofSeconds(30)
) {
    init {
        require(expectedRuntimeEpoch.matches(Regex("[A-Za-z0-9_-]{22}")))
        require(maxTicketBytes in 1..65_536)
        require(!maxLifetime.isNegative && !maxLifetime.isZero && maxLifetime <= Duration.ofDays(7))
        require(!maxSessionLifetime.isNegative && !maxSessionLifetime.isZero &&
            maxSessionLifetime <= Duration.ofDays(30))
        require(!clockSkew.isNegative && clockSkew <= Duration.ofMinutes(2))
    }

    fun admit(
        ticket: AdmissionTicket,
        audience: String,
        purpose: String,
        requiredScope: String,
        trustedSourceIdentity: String
    ): TicketAdmissionResult {
        if (!ingressLimiter.allow(trustedSourceIdentity)) {
            return TicketAdmissionResult(TicketAdmissionCode.RATE_LIMITED)
        }
        val bytes = ticket.bytes()
        if (bytes.isEmpty() || bytes.size > maxTicketBytes ||
            !ADMISSION_ID.matches(audience) || !ADMISSION_ID.matches(purpose) ||
            !ADMISSION_ID.matches(requiredScope)) {
            return TicketAdmissionResult(TicketAdmissionCode.MALFORMED)
        }
        val now = clock.instant()
        val claims = try { verifier.verify(bytes, now) } catch (_: Exception) { null }
            ?: return TicketAdmissionResult(TicketAdmissionCode.INVALID)
        if (claims.runtimeEpoch != expectedRuntimeEpoch) return TicketAdmissionResult(TicketAdmissionCode.WRONG_RUNTIME)
        if (claims.audience != audience) return TicketAdmissionResult(TicketAdmissionCode.WRONG_AUDIENCE)
        if (claims.purpose != purpose) return TicketAdmissionResult(TicketAdmissionCode.WRONG_PURPOSE)
        if (requiredScope !in claims.scopes) return TicketAdmissionResult(TicketAdmissionCode.INSUFFICIENT_SCOPE)
        if (claims.issuedAt.isAfter(now.plus(clockSkew))) {
            return TicketAdmissionResult(TicketAdmissionCode.NOT_YET_VALID)
        }
        if (!claims.expiresAt.isAfter(now) || !claims.sessionExpiresAt.isAfter(now)) {
            return TicketAdmissionResult(TicketAdmissionCode.EXPIRED)
        }
        val lifetime = Duration.between(claims.issuedAt, claims.expiresAt)
        val sessionLifetime = Duration.between(claims.issuedAt, claims.sessionExpiresAt)
        if (lifetime.isNegative || lifetime.isZero || lifetime > maxLifetime ||
            sessionLifetime.isNegative || sessionLifetime.isZero || sessionLifetime > maxSessionLifetime) {
            return TicketAdmissionResult(TicketAdmissionCode.INVALID)
        }
        // Deliberately stateless: replay/session state belongs to the receiving runtime's session manager.
        return TicketAdmissionResult(TicketAdmissionCode.ACCEPTED, VerifiedAdmission(claims))
    }
}

enum class SessionOpenCode { OPENED, EXPIRED_ADMISSION, CAPACITY_REACHED, REPLAYED_TICKET, REPLAY_CAPACITY, REPLAY_PROTECTION_UNAVAILABLE }

class SessionView internal constructor(
    val sessionId: String,
    val subjectId: String,
    val principalKind: PrincipalKind,
    val issuerId: String,
    val audience: String,
    val purpose: String,
    val scopes: Set<String>,
    val createdAt: Instant,
    val absoluteExpiresAt: Instant
) {
    /** The session ID is a bearer credential and must not leak through ordinary logging. */
    override fun toString(): String =
        "SessionView(subjectId=$subjectId, principalKind=$principalKind, issuerId=$issuerId, audience=$audience, " +
            "purpose=$purpose, scopes=$scopes, createdAt=$createdAt, " +
            "absoluteExpiresAt=$absoluteExpiresAt, sessionCredential=[REDACTED])"
}

data class SessionOpenResult(val code: SessionOpenCode, val session: SessionView? = null) {
    init { require((code == SessionOpenCode.OPENED) == (session != null)) }
}

enum class SequenceClaim { ACCEPTED, INVALID, REPLAY, TOO_OLD, FORWARD_JUMP }

/**
 * Fixed-size sliding anti-replay window. Each accepted request consumes one bit;
 * no per-request identifier or tombstone is retained. The caller must authenticate
 * the session/request before advancing this window.
 */
class SlidingSequenceWindow(
    private val width: Int = 128,
    private val maxForwardJump: Long = 4096L
) {
    private val words: LongArray
    private var initialized = false
    private var highest = 0L

    init {
        require(width in 64..4096 && width % 64 == 0)
        require(maxForwardJump in 1..1_000_000L)
        words = LongArray(width / 64)
    }

    @Synchronized
    fun claim(sequence: Long): SequenceClaim {
        if (sequence <= 0L) return SequenceClaim.INVALID
        if (!initialized) {
            initialized = true
            highest = sequence
            words[0] = 1L
            return SequenceClaim.ACCEPTED
        }
        if (sequence > highest) {
            val advance = sequence - highest
            if (advance > maxForwardJump) return SequenceClaim.FORWARD_JUMP
            shiftWindow(advance)
            highest = sequence
            words[0] = words[0] or 1L
            return SequenceClaim.ACCEPTED
        }
        val distance = highest - sequence
        if (distance >= width.toLong()) return SequenceClaim.TOO_OLD
        val word = (distance / 64L).toInt()
        val mask = 1L shl (distance % 64L).toInt()
        if ((words[word] and mask) != 0L) return SequenceClaim.REPLAY
        words[word] = words[word] or mask
        return SequenceClaim.ACCEPTED
    }

    /** Number of fixed replay bits, independent of the number of requests seen. */
    fun capacityBits(): Int = width

    private fun shiftWindow(advance: Long) {
        if (advance >= width.toLong()) {
            words.fill(0L)
            return
        }
        val shift = advance.toInt()
        val wholeWords = shift / 64
        val remainingBits = shift % 64
        for (destination in words.indices.reversed()) {
            val source = destination - wholeWords
            var moved = 0L
            if (source >= 0) {
                moved = words[source] shl remainingBits
                if (remainingBits > 0 && source > 0) {
                    moved = moved or (words[source - 1] ushr (64 - remainingBits))
                }
            }
            words[destination] = moved
        }
    }
}

enum class SessionRequestCode {
    ACCEPTED, INVALID_SESSION, EXPIRED, WRONG_SUBJECT, WRONG_PRINCIPAL_KIND, WRONG_AUDIENCE, WRONG_PURPOSE,
    INSUFFICIENT_SCOPE, INVALID_SEQUENCE, REPLAY, TOO_OLD, FORWARD_JUMP
}

data class SessionRequestResult(val code: SessionRequestCode, val session: SessionView? = null) {
    init { require((code == SessionRequestCode.ACCEPTED) == (session != null)) }
}

/**
 * Process-local registry of active, authenticated sessions. It has a hard capacity,
 * monotonic idle/absolute expiry, explicit close/revoke operations, and no expired
 * tombstones. When full it refuses new sessions rather than evicting live guests.
 */
class EphemeralSessionRegistry(
    private val maxSessions: Int,
    private val idleTimeout: Duration,
    private val absoluteLifetime: Duration,
    private val clock: Clock = Clock.systemUTC(),
    private val nanoTime: () -> Long = System::nanoTime,
    private val random: SecureRandom = SecureRandom(),
    private val singleUseWindow: SingleUseTicketWindow? = null,
    private val sequenceWindowWidth: Int = 128,
    private val maxSequenceJump: Long = 4096L
) {
    private data class Entry(
        val view: SessionView,
        val createdNanos: Long,
        val lifetimeNanos: Long,
        var lastSeenNanos: Long,
        val sequenceWindow: SlidingSequenceWindow
    )

    private val lock = Any()
    private val active = LinkedHashMap<String, Entry>()
    private val idleNanos = idleTimeout.toNanos()
    private val absoluteNanos = absoluteLifetime.toNanos()

    init {
        require(maxSessions in 1..1_000_000)
        require(!idleTimeout.isNegative && !idleTimeout.isZero && idleTimeout <= Duration.ofDays(365))
        require(!absoluteLifetime.isNegative && !absoluteLifetime.isZero &&
            absoluteLifetime <= Duration.ofDays(365))
        require(sequenceWindowWidth in 64..4096 && sequenceWindowWidth % 64 == 0)
        require(maxSequenceJump in 1..1_000_000L)
    }

    fun open(admission: VerifiedAdmission): SessionOpenResult {
        val wallNow = clock.instant()
        val claims = admission.claims
        if (!claims.expiresAt.isAfter(wallNow) || !claims.sessionExpiresAt.isAfter(wallNow)) {
            return SessionOpenResult(SessionOpenCode.EXPIRED_ADMISSION)
        }
        val now = nanoTime()
        synchronized(lock) {
            reapLocked(now)
            if (active.size >= maxSessions) return SessionOpenResult(SessionOpenCode.CAPACITY_REACHED)
            if (claims.singleUse) {
                val window = singleUseWindow
                    ?: return SessionOpenResult(SessionOpenCode.REPLAY_PROTECTION_UNAVAILABLE)
                when (window.claim(claims.issuerId, claims.ticketId, claims.expiresAt, wallNow)) {
                    SingleUseClaim.CLAIMED -> Unit
                    SingleUseClaim.REPLAY -> return SessionOpenResult(SessionOpenCode.REPLAYED_TICKET)
                    SingleUseClaim.FULL -> return SessionOpenResult(SessionOpenCode.REPLAY_CAPACITY)
                    SingleUseClaim.EXPIRED -> return SessionOpenResult(SessionOpenCode.EXPIRED_ADMISSION)
                }
            }
            val sessionRemaining = Duration.between(wallNow, claims.sessionExpiresAt).toNanos()
            val life = minOf(absoluteNanos, sessionRemaining)
            if (life <= 0L) return SessionOpenResult(SessionOpenCode.EXPIRED_ADMISSION)
            var id: String
            do {
                val bytes = ByteArray(32)
                random.nextBytes(bytes)
                id = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
            } while (active.containsKey(id))
            val view = SessionView(
                id, claims.subjectId, claims.principalKind, claims.issuerId, claims.audience, claims.purpose,
                claims.scopes, wallNow, wallNow.plusNanos(life)
            )
            active[id] = Entry(view, now, life, now, SlidingSequenceWindow(sequenceWindowWidth, maxSequenceJump))
            return SessionOpenResult(SessionOpenCode.OPENED, view)
        }
    }

    fun validate(sessionId: String, audience: String, purpose: String, requiredScope: String): SessionView? {
        if (!SESSION_ID.matches(sessionId)) return null
        val now = nanoTime()
        synchronized(lock) {
            val entry = active[sessionId] ?: return null
            if (expired(entry, now)) {
                active.remove(sessionId)
                return null
            }
            val view = entry.view
            if (view.audience != audience || view.purpose != purpose || requiredScope !in view.scopes) return null
            entry.lastSeenNanos = now
            return view
        }
    }


    /**
     * Validates a session-bound request sequence. Call only after authenticating the
     * session/request envelope. Accepted requests advance a fixed per-session bitmap;
     * duplicates and stale sequences do not refresh the session's idle lifetime.
     */
    fun validateRequest(
        sessionId: String,
        audience: String,
        purpose: String,
        requiredScope: String,
        expectedSubjectId: String,
        expectedPrincipalKind: PrincipalKind,
        sequence: Long
    ): SessionRequestResult {
        if (!SESSION_ID.matches(sessionId)) return SessionRequestResult(SessionRequestCode.INVALID_SESSION)
        val now = nanoTime()
        synchronized(lock) {
            val entry = active[sessionId]
                ?: return SessionRequestResult(SessionRequestCode.INVALID_SESSION)
            if (expired(entry, now)) {
                active.remove(sessionId)
                return SessionRequestResult(SessionRequestCode.EXPIRED)
            }
            val view = entry.view
            if (view.subjectId != expectedSubjectId) return SessionRequestResult(SessionRequestCode.WRONG_SUBJECT)
            if (view.principalKind != expectedPrincipalKind) return SessionRequestResult(SessionRequestCode.WRONG_PRINCIPAL_KIND)
            if (view.audience != audience) return SessionRequestResult(SessionRequestCode.WRONG_AUDIENCE)
            if (view.purpose != purpose) return SessionRequestResult(SessionRequestCode.WRONG_PURPOSE)
            if (requiredScope !in view.scopes) return SessionRequestResult(SessionRequestCode.INSUFFICIENT_SCOPE)
            val claim = entry.sequenceWindow.claim(sequence)
            val code = when (claim) {
                SequenceClaim.ACCEPTED -> {
                    entry.lastSeenNanos = now
                    SessionRequestCode.ACCEPTED
                }
                SequenceClaim.INVALID -> SessionRequestCode.INVALID_SEQUENCE
                SequenceClaim.REPLAY -> SessionRequestCode.REPLAY
                SequenceClaim.TOO_OLD -> SessionRequestCode.TOO_OLD
                SequenceClaim.FORWARD_JUMP -> SessionRequestCode.FORWARD_JUMP
            }
            return SessionRequestResult(code, if (code == SessionRequestCode.ACCEPTED) view else null)
        }
    }

    fun close(sessionId: String): Boolean = synchronized(lock) { active.remove(sessionId) != null }

    fun closeSubject(subjectId: String): Int = synchronized(lock) {
        val ids = active.values.filter { it.view.subjectId == subjectId }.map { it.view.sessionId }
        ids.forEach(active::remove)
        ids.size
    }

    fun reapExpired(): Int = synchronized(lock) { reapLocked(nanoTime()) }

    fun activeCount(): Int = synchronized(lock) {
        reapLocked(nanoTime())
        active.size
    }

    private fun expired(entry: Entry, now: Long): Boolean =
        now - entry.createdNanos >= entry.lifetimeNanos ||
            now - entry.lastSeenNanos >= minOf(idleNanos, entry.lifetimeNanos)

    private fun reapLocked(now: Long): Int {
        val expired = active.values.filter { expired(it, now) }.map { it.view.sessionId }
        expired.forEach(active::remove)
        return expired.size
    }
}

/**
 * Fixed-memory ingress token bucket. A keyed hash maps source identities to a fixed set
 * of shared buckets, so novel source strings cannot allocate state. Collisions share a
 * budget conservatively. Supply only a normalized identity from a trusted ingress layer.
 */
class BoundedIngressLimiter(
    private val globalCapacity: Double,
    private val globalRefillPerSecond: Double,
    private val sourceCapacity: Double,
    private val sourceRefillPerSecond: Double,
    private val bucketCount: Int,
    hashKey: ByteArray = ByteArray(32).also(SecureRandom()::nextBytes)
) {
    private class Bucket(private val capacity: Double, private val rate: Double) {
        var tokens = capacity
        var last = 0L
        var started = false
        fun refill(now: Long) {
            if (!started) { started = true; last = now; tokens = capacity; return }
            val elapsed = now - last
            if (elapsed > 0L) {
                tokens = minOf(capacity, tokens + elapsed.toDouble() / 1_000_000_000.0 * rate)
                last = now
            }
        }
    }

    private val secret = SecretKeySpec(hashKey.clone(), "HmacSHA256")
    private val global = Bucket(globalCapacity, globalRefillPerSecond)
    private val buckets = Array(bucketCount) { Bucket(sourceCapacity, sourceRefillPerSecond) }

    init {
        require(globalCapacity >= 1.0 && globalCapacity.isFinite())
        require(globalRefillPerSecond > 0.0 && globalRefillPerSecond.isFinite())
        require(sourceCapacity >= 1.0 && sourceCapacity.isFinite())
        require(sourceRefillPerSecond > 0.0 && sourceRefillPerSecond.isFinite())
        require(bucketCount in 4..65536 && bucketCount.countOneBits() == 1)
        require(hashKey.size >= 32)
    }

    @Synchronized
    fun allow(trustedSourceIdentity: String, nowNanos: Long = System.nanoTime()): Boolean {
        if (trustedSourceIdentity.isBlank() || trustedSourceIdentity.length > 128) return false
        val source = buckets[slot(trustedSourceIdentity)]
        global.refill(nowNanos)
        source.refill(nowNanos)
        if (global.tokens < 1.0 || source.tokens < 1.0) return false
        global.tokens -= 1.0
        source.tokens -= 1.0
        return true
    }

    fun stateSlotCount(): Int = buckets.size

    private fun slot(identity: String): Int {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(secret)
        val hash = mac.doFinal(identity.toByteArray(Charsets.UTF_8))
        return (ByteBuffer.wrap(hash, 0, 4).int and Int.MAX_VALUE) % buckets.size
    }
}
