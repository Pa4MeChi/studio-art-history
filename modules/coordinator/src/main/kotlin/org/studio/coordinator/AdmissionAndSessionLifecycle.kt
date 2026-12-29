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
    val audience: String,
    val purpose: String,
    scopes: Set<String>,
    val issuedAt: Instant,
    val expiresAt: Instant,
    val singleUse: Boolean
) {
    val scopes: Set<String> = immutableTicketScopes(scopes)
    init {
        listOf(ticketId, issuerId, subjectId, audience, purpose).forEach {
            require(ADMISSION_ID.matches(it))
        }
        require(this.scopes.isNotEmpty() && this.scopes.size <= 32)
        this.scopes.forEach { require(ADMISSION_ID.matches(it)) }
        require(expiresAt.isAfter(issuedAt))
    }
}

/** Must verify canonical encoding, signature/MAC, trusted issuer and key status without writing rejected input. */
fun interface TicketVerifier {
    fun verify(ticketBytes: ByteArray, now: Instant): TicketClaims?
}

enum class TicketAdmissionCode {
    ACCEPTED, MALFORMED, INVALID, NOT_YET_VALID, EXPIRED, WRONG_AUDIENCE,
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

/** Stateless validation: rejected tickets create no session, replay or per-ticket blacklist record. */
class TicketAdmissionDesk(
    private val verifier: TicketVerifier,
    private val clock: Clock = Clock.systemUTC(),
    private val maxTicketBytes: Int = 4096,
    private val maxLifetime: Duration = Duration.ofMinutes(15),
    private val clockSkew: Duration = Duration.ofSeconds(30)
) {
    init {
        require(maxTicketBytes in 1..65_536)
        require(!maxLifetime.isNegative && !maxLifetime.isZero && maxLifetime <= Duration.ofDays(7))
        require(!clockSkew.isNegative && clockSkew <= Duration.ofMinutes(2))
    }

    fun admit(
        ticket: AdmissionTicket,
        audience: String,
        purpose: String,
        requiredScope: String
    ): TicketAdmissionResult {
        val bytes = ticket.bytes()
        if (bytes.isEmpty() || bytes.size > maxTicketBytes ||
            !ADMISSION_ID.matches(audience) || !ADMISSION_ID.matches(purpose) ||
            !ADMISSION_ID.matches(requiredScope)) {
            return TicketAdmissionResult(TicketAdmissionCode.MALFORMED)
        }
        val now = clock.instant()
        val claims = try { verifier.verify(bytes, now) } catch (_: Exception) { null }
            ?: return TicketAdmissionResult(TicketAdmissionCode.INVALID)
        if (claims.audience != audience) return TicketAdmissionResult(TicketAdmissionCode.WRONG_AUDIENCE)
        if (claims.purpose != purpose) return TicketAdmissionResult(TicketAdmissionCode.WRONG_PURPOSE)
        if (requiredScope !in claims.scopes) return TicketAdmissionResult(TicketAdmissionCode.INSUFFICIENT_SCOPE)
        if (claims.issuedAt.isAfter(now.plus(clockSkew))) {
            return TicketAdmissionResult(TicketAdmissionCode.NOT_YET_VALID)
        }
        if (!claims.expiresAt.isAfter(now)) return TicketAdmissionResult(TicketAdmissionCode.EXPIRED)
        val lifetime = Duration.between(claims.issuedAt, claims.expiresAt)
        if (lifetime.isNegative || lifetime.isZero || lifetime > maxLifetime) {
            return TicketAdmissionResult(TicketAdmissionCode.INVALID)
        }
        // Deliberately stateless: replay/session state belongs to the receiving runtime's session manager.
        return TicketAdmissionResult(TicketAdmissionCode.ACCEPTED, VerifiedAdmission(claims))
    }
}

enum class SessionOpenCode { OPENED, EXPIRED_ADMISSION, CAPACITY_REACHED, REPLAYED_TICKET, REPLAY_CAPACITY, REPLAY_PROTECTION_UNAVAILABLE }

data class SessionView(
    val sessionId: String,
    val subjectId: String,
    val issuerId: String,
    val audience: String,
    val purpose: String,
    val scopes: Set<String>,
    val createdAt: Instant,
    val absoluteExpiresAt: Instant
)

data class SessionOpenResult(val code: SessionOpenCode, val session: SessionView? = null) {
    init { require((code == SessionOpenCode.OPENED) == (session != null)) }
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
    private val singleUseWindow: SingleUseTicketWindow? = null
) {
    private data class Entry(
        val view: SessionView,
        val createdNanos: Long,
        val lifetimeNanos: Long,
        var lastSeenNanos: Long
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
    }

    fun open(admission: VerifiedAdmission): SessionOpenResult {
        val wallNow = clock.instant()
        val claims = admission.claims
        if (!claims.expiresAt.isAfter(wallNow)) return SessionOpenResult(SessionOpenCode.EXPIRED_ADMISSION)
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
            val ticketRemaining = Duration.between(wallNow, claims.expiresAt).toNanos()
            val life = minOf(absoluteNanos, ticketRemaining)
            if (life <= 0L) return SessionOpenResult(SessionOpenCode.EXPIRED_ADMISSION)
            var id: String
            do {
                val bytes = ByteArray(32)
                random.nextBytes(bytes)
                id = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
            } while (active.containsKey(id))
            val view = SessionView(
                id, claims.subjectId, claims.issuerId, claims.audience, claims.purpose,
                claims.scopes, wallNow, wallNow.plusNanos(life)
            )
            active[id] = Entry(view, now, life, now)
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
