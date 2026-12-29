# Replay Ledger Accumulation and Bounded Session Research

**Research snapshot:** 2026-12-29  
**Repository context:** Stage 5 research and candidate implementation; this document is not a production security certification.

## 1. Problem name

The longstanding failure mode in the current Stage 5 implementation is provisionally named **Replay Ledger Accumulation (RLA)**: a per-request replay ledger grows because expired records are ignored logically but retained physically. A related, broader class is **Pre-Authentication State Amplification (PASA)**, where untrusted requests allocate state before authentication. PASA is a useful security-search term, but it is not the exact ordering of the current Stage 5 replay guard.

In RLA, each authenticated request ID is appended to a durable replay ledger and kept after its expiry; expired entries are ignored during validation but not physically removed. In PASA, an unauthenticated or unverified request can cause allocation before trust is established. Both can make retained state grow with request volume instead of with the number of legitimate active sessions, but they have different trust-ordering and threat models.

This is not simply “session management”. It combines:
- untrusted-input admission and validation ordering;
- bounded abuse/rate controls;
- replay prevention for authenticated one-time tickets;
- active-session lifecycle and expiry;
- deliberate retention of only consequential security/audit events.

Related search vocabulary:
- replay ledger accumulation / expired replay-record retention / linear replay lookup;\n- per-session sequence-number anti-replay window / sliding bitmap;
- unbounded attacker-controlled cache key / cache cardinality exhaustion;
- unbounded denylist or revocation-list growth;
- negative-cache poisoning (related, but not an exact synonym);
- invalid-token flood / authentication middleware memory exhaustion;
- bounded replay cache / nonce window / replay-state capacity;
- session-store TTL, max entries, expiry sweep and admission control;\n- per-session replay windows, monotonic request sequence numbers and bitmap anti-replay.

## 2. Historical Stage 5 root cause found

The inspected Stage 5 code contains a direct instance of RLA:

- `modules/coordinator/src/main/kotlin/org/studio/coordinator/DurableLedger.kt`: the former `FileReplayGuard.claimOnce` read and decoded every stored record on each claim, ignored expired records but never compacted them. Each accepted request ID was appended and forced to disk. It is now renamed `LegacyFileReplayGuard`, deprecated and retained only for migration comparison/tests.
- `Arbiter.evaluate` formerly claimed the request ID after policy/principal verification and time checks but before policy-rule evaluation. Arbiter no longer owns replay state; it is a pure policy evaluator. The coordinator's authenticated session gate consumes request sequence numbers before policy evaluation.
- `DurableRecordFile` imposes a 16 MiB file ceiling and fails closed at capacity. That bounds disk use but turns growth into eventual admission failure; it does not provide retention or efficient replay lookup.

Therefore, the current Stage 5 replay ledger is **not** a blacklist of every invalid or unauthenticated ticket. It is a durable per-request replay guard. The important growth driver is authenticated request volume, including policy-denied requests, while expired records remain physically present. Its lookup cost also grows with the historical record count.

This source inspection narrowed the old problem to RLA. The current Stage 5 candidate has moved replay enforcement into the receiving runtime's session manager and removed the replay-guard dependency from Arbiter. The old file adapter remains only as a deprecated comparison artifact; it is not wired into Coordinator.

## 3. Public precedents found

The search did not find one established project that implements the whole proposed combination. It did find close precedents for individual failure modes and mechanisms.

### 2.1 LightRAG: pre-authorisation allocation vulnerability

- Repository: https://github.com/HKUDS/LightRAG
- Advisory: https://github.com/HKUDS/LightRAG/security/advisories/GHSA-3wg5-5w54-3rfm
- Reported affected range: `lightrag-hku >= 1.4.9.11, < 1.5.5`; fixed in 1.5.5.
- The advisory describes an unauthenticated write to an unbounded token-renewal dictionary before the API-key authority check. Attacker-controlled JWT subject values could create new entries even when requests were rejected. The advisory reports 200 requests retaining 6.10 MiB and also identifies log injection.
- Repository snapshot: 41,365 stars, 6,018 forks; MIT; not archived; pushed 2026-12-25.
- Reviewed current repository head: `df498b73c5f8717f5ec8dcc4adbc1c680a918d17`.

**Lesson:** perform authentication/authority checks before any per-identity persistent allocation. Never key long-lived state on an untrusted claim merely because it parses as a token.

### 2.2 Nanobot: unbounded in-memory session cache

- Repository: https://github.com/HKUDS/nanobot
- Issue: https://github.com/HKUDS/nanobot/issues/4786
- Fix PR: https://github.com/HKUDS/nanobot/pull/4957
- Issue #4786 reported that a process-wide strong dictionary retained every loaded session indefinitely. It was closed after PR #4957.
- The fix uses a 128-entry strong LRU plus a weak-value overflow map to preserve object identity while callers still hold sessions. The PR explicitly did not add TTL or persistence changes.
- Repository snapshot: 51,073 stars, 8,866 forks; MIT; not archived; pushed 2026-12-29.
- Reviewed current repository head: `737cdf87b9caf46d9e778e49a10fcb2bfa360c41`.

**Lesson:** bounded caching can be subtle when callers retain references. Eviction must not silently create duplicate live session objects. This is an application object-cache problem, not the same as retaining every rejected ticket.

### 2.3 Memorystore: TTL and LRU for Express sessions

- Repository: https://github.com/roccomuso/memorystore
- Reviewed head: `d0d2ab703b55f36144edadc7d64ac2c43da518ae`.
- Repository snapshot: 122 stars, 21 forks; MIT; not archived; pushed 2026-12-18.
- Uses `lru-cache`, TTL, optional periodic pruning and a configurable maximum. Important caveat: the documented default maximum is `Infinity`, and periodic pruning is disabled unless configured.
- It is Express-specific and process-local.

**Lesson:** TTL alone does not imply a hard memory bound; maximum cardinality and cleanup policy must both be explicit.

### 2.4 SCS: mature server-side session management

- Repository: https://github.com/alexedwards/scs
- Reviewed head: `ed2e92329119fbb55d361bc6f964b61771815534`.
- Repository snapshot: 2,651 stars, 210 forks; MIT; not archived; pushed 2026-11-19.
- README describes the project as stable and actively maintained. It provides pluggable server-side stores, session regeneration, idle and absolute timeouts, and multiple storage backends.

**Lesson:** session lifecycle and store abstraction are well-established. SCS does not itself solve pre-authentication rejection-state amplification or provide the exact stateless-ticket plus bounded-replay plus ephemeral-device-session composition being investigated.

### 2.5 Zerodha SimpleSessions: storage-agnostic session core

- Repository: https://github.com/zerodha/simplesessions
- Reviewed head: `08b2debbbaad1e8d1b83e936209e86e82ad3db04`.
- Repository snapshot: 81 stars, 14 forks; MIT; not archived; pushed 2026-12-12.
- Framework-agnostic Go session core with pluggable memory, PostgreSQL, Redis and secure-cookie stores.

**Lesson:** keep session lifecycle separate from HTTP/framework/storage adapters. Its purpose is general session storage, not a dedicated pre-authentication gate.

### 2.6 egauth: bounded in-memory stateful session store

- Repository: https://github.com/JLugagne/egauth
- Reviewed head: `56c9a3ec09f39164e6aa40df0904347775b50b79`.
- Repository snapshot: 0 stars, 0 forks; MIT; not archived; pushed 2026-12-27. Its README states that the security review to date is AI-driven only and is not an independent third-party human audit. It requires Go 1.26 or newer.
- The in-memory session store is process-local/ephemeral, reaps expired rows, and publishes a bounded-lifetime revocation feed. The wider session-store contracts include explicit expiry and revocation.
- The implementation's in-memory store shown at the reviewed revision does not itself expose a maximum row count in the inspected constructor; do not infer a bounded capacity from its expiry logic.

**Lesson:** ephemeral active sessions and explicit expiry are useful. This repository is a recent, low-adoption research lead, not a production endorsement.

### 2.7 Gorilla Sessions: established cookie and filesystem session infrastructure

- Repository: https://github.com/gorilla/sessions
- Repository snapshot: 3,154 stars, 384 forks; BSD-3-Clause; not archived; last push observed 2024-08-20.
- Provides signed/optionally encrypted cookie sessions, filesystem sessions, key rotation and custom store infrastructure.

**Lesson:** a widely used session library is not automatically an admission-abuse control. The inspected scope is session storage and cookie infrastructure.

### 2.8 guard: fixed-capacity replay window and rate controls

- Repository: https://github.com/djylb/guard
- Reviewed head: `3ab2258e14c78cdab698b8c27176340261e27c16`.
- Repository snapshot: 1 star, 0 forks; Apache-2.0; not archived; pushed 2026-12-26. It requires Go 1.26 or newer.
- Its replay package has a fixed-capacity nonce window, monotonic expiry, keyed hashing and explicit full-capacity policies. The default shrinks the accepted timestamp window by raising a floor; an alternative rejects new claims while full. The README states that state is per-process and must be shared externally for multi-instance guarantees.
- Its rate-limit and fail-ban packages also use bounded in-memory state.

**Lesson:** replay state must only be created after authenticating the message. When capacity is full, silently evicting still-valid replay records can reopen replay; reject or deliberately narrow the acceptance window instead.

## 4. Comparison and gap

**Role boundary inside this repository:** the existing Stage 5 class named `LiaisonAssuranceDesk` currently evaluates platform/runtime capability evidence before coordinator dispatch. The new `TicketAdmissionDesk` is deliberately separate and validates a presented ticket. We have not silently combined those distinct jobs or changed the existing LAD contract. A later architecture review must decide whether the ticket desk is a separate ingress component or whether LAD's name/responsibilities should be revised.

The public ecosystem already contains:
- general-purpose session managers;
- TTL/LRU stores;
- bounded replay windows;
- rate limiters and fail-ban controls;
- examples of pre-authorisation state-allocation vulnerabilities and their fixes.

Therefore the underlying ideas are not novel, and we should not claim to have invented session expiry, token buckets, replay windows or LRU eviction.

The search did **not** identify a single inspected, maintained, cross-platform Kotlin/JVM component that combines all of the following as one explicit contract:
1. stateless ticket validation at the admission boundary;
2. no retained state for invalid, malformed, expired, wrong-audience or insufficient-scope tickets;
3. bounded replay memory only for cryptographically verified one-time tickets;
4. fail-closed capacity when a still-live replay claim cannot safely be discarded;
5. a separate bounded, process-local active-session registry;
6. removal of expired session data rather than permanent blacklist tombstones;
7. no eviction of still-active sessions merely to admit new ones;
8. fixed-memory ingress throttling that does not allocate one record for every novel source string;
9. a clear statement of what restart, multiple processes and immediate revocation do and do not guarantee.

This is a scoped research finding, not proof that no such implementation exists anywhere. The search criteria above should remain part of future review.

## 5. Independently authored candidate

The current prototype is in `modules/coordinator/src/main/kotlin/org/studio/coordinator/AdmissionAndSessionLifecycle.kt`.

Its responsibilities are deliberately separated:

1. **TicketAdmissionDesk:** applies a fixed-memory ingress token bucket before cryptographic verification. A canonical Ed25519 ticket codec/signer/verifier is implemented, and `ManifestBackedAdmissionTicketVerifier` resolves only active `admission-ticket-signing` keys from a verified trust manifest. The desk checks runtime epoch, audience, purpose, scope, ticket-admission expiry and a separately signed `sessionExpiresAt`. Rejected tickets create no per-ticket records.
2. **SingleUseTicketWindow:** owned by the receiving runtime's session manager, it stores only authenticated single-use ticket identifiers, hashed with a per-process HMAC key, until their signed expiry. It has a fixed capacity and rejects new claims when full. The ticket desk itself does not claim or retain replay state.
3. **EphemeralSessionRegistry:** stores only admitted active sessions and owns the one-time replay window. It checks active-session capacity before consuming a ticket, then claims a verified one-time ticket and creates the session. Idle and absolute expiry use a monotonic clock. Expired entries are removed. At capacity it refuses a new session instead of evicting a live one.
4. **SlidingSequenceWindow:** accepts strictly increasing or bounded out-of-order sequence values once per active session using a fixed bitmap. Duplicate, stale and implausibly large forward-jump values are rejected without allocating per-request records. The session ID is a 256-bit random bearer credential; the session gate checks it against the active registry and binds request subject, audience, purpose and scope before consuming the sequence.
5. **BoundedIngressLimiter:** is called by TicketAdmissionDesk before ticket verification. It uses one global token bucket and a fixed array of keyed-hash source buckets. It retains no per-source map; hash collisions share a conservative budget. Source identity must come from a trusted ingress layer, never an untrusted forwarding header.

No upstream code has been copied, transplanted or added as a dependency. The implementation is an original contract prototype informed by public design patterns and inspected behaviour.

## 6. Important limits and unresolved choices

- The canonical Ed25519 ticket format and manifest-backed verifier are implemented, but there is no production issuer service, private-key custody/provisioning or runtime-epoch delivery workflow. `RuntimeEpoch.generate()` creates a fresh 128-bit process-lifetime epoch; the trusted issuer must sign that epoch into each ticket. Without issuer-side binding, restart replay protection is not established. The current JCA Ed25519 implementation is JVM-tested only: Android platform `Signature` lists Ed25519 from API 33, so API28/29 require a separately qualified provider or library. Pinned Tink v1.24.0 source has a pure-Java fallback and is the leading candidate, pending artifact verification and Android runtime tests.
- A stateless ticket cannot be immediately revoked one-by-one without some state, a short expiry bound, or an issuer-wide epoch/watermark strategy.
- The one-time ticket replay window is process-local. The runtime-epoch claim prevents a ticket issued for a previous process epoch from being accepted after restart, but only if the trusted issuer binds and signs the current epoch. Multiple instances do not share claims; each must receive tickets bound to its own epoch or use a separately qualified shared atomic store.
- The active session registry and per-session sequence windows are process-local and intentionally ephemeral. Restart ends all sessions and loses their replay windows; old session credentials then fail because the registry is empty. It is not a durable login/session database.
- Ticket `expiresAt` controls the admission window; signed `sessionExpiresAt` separately bounds the active session. This lets an admitted session continue after the one-time entry ticket expires, while the runtime's idle/absolute limits remain authoritative. The runtime further caps it by configured idle and absolute lifetimes. The session credential is a bearer secret. Protect it in transit and at rest, exclude it from logs/analytics/backups, and review every client-side handling path. `SessionView.toString()` redacts it, but this is not application-wide secret hygiene.
- Approval statement format v2 binds both the request sequence and SHA-256 of the session credential. An approval cannot be moved to another session or reused with a new sequence; replay of the same sequence is rejected by the session bitmap.
- The coordinator requires an active subject-bound session before policy evaluation and before per-request durable denial auditing. Invalid-session probes do not create per-request disk records. Authenticated denials may still be audited; audit retention/capacity remains open.
- A consumed sequence cannot be retried with the same number. This prevents replay of that request but does not provide exactly-once transaction semantics after a lost response. Consequential adapters need bounded idempotency/status reconciliation.
- The v0.1 deployment decision is one process per runtime. Session state is process-local and requests must return to the process that created the session. Multi-process routing is unsupported; if introduced later, it requires sticky routing or a qualified shared store and a new threat/availability review.
- A sliding sequence window is a known anti-replay pattern, not a new cryptographic invention. RFC 4303 describes a fixed-width bitmap anti-replay window; QUIC RFC 9000 explains that retaining every packet number risks excessive state and bounds duplicate tracking by a minimum accepted packet number. The new work is its application-level integration with this runtime's ephemeral session lifecycle, not the invention of the algorithm. See [RFC 4303, Appendix A](https://datatracker.ietf.org/doc/html/rfc4303#appendix-A) for the sliding bitmap window and [RFC 9000, Section 12.3](https://www.rfc-editor.org/rfc/rfc9000.html#section-12.3) for QUIC packet-number duplicate suppression and the warning against retaining every packet number.
- Capacity exhaustion fails closed and may temporarily deny legitimate new admissions. Capacity sizing and operational response need evidence.
- The fixed hashed source buckets bound memory but collisions share a rate budget. Source identity must be normalized at a trusted ingress boundary; untrusted forwarding headers must not be used.
- No physical Android, Windows, macOS or Linux production-runtime qualification is claimed. JVM contract tests are not device qualification.
- No production retention policy or permanent blacklist is introduced.
- The current Stage 5 durable audit work remains separate. Ordinary invalid-token traffic should not become one permanent audit record per attempt; aggregate counters and bounded incident summaries are preferable, while consequential verified events retain provenance.

## 7. Initial search criteria for continued discovery

Search repositories, package registries, CVE/advisory databases, standards and engineering papers for combinations of:
- `pre-authentication state allocation`, `pre-auth state DoS`, `unbounded pre-auth cache`;
- `unbounded attacker-controlled cache key`, `high-cardinality memory exhaustion`;
- `token denylist TTL`, `revocation watermark`, `JWT revocation without per-token blacklist`;
- `bounded replay cache`, `nonce window capacity full policy`, `replay cache eviction safety`;
- `ephemeral session manager`, `active session registry maximum capacity`, `idle and absolute expiry`;
- `invalid token flood rate limiting`, `fixed-memory rate limiter`, `bounded cardinality ingress guard`;
- `authentication middleware unauthenticated memory exhaustion`, `pre-authorization write vulnerability`.

## 8. Current implementation status and decision

There are close precedents for the component mechanisms and real public examples of unbounded pre-authorisation allocation. The current branch now has an integrated JVM contract path: stateless runtime-epoch-bound ticket validation, bounded ingress throttling, bounded one-time-ticket replay, ephemeral active sessions, per-session sequence replay, coordinator session enforcement and no durable audit entry for invalid-session probes. Arbiter no longer owns replay storage. The old file ledger is preserved as a deprecated migration reference, not deleted. No upstream code or dependency was copied.

This is still a candidate, not a production-qualified protocol. The verifier/issuer, epoch provisioning, secure credential delivery, process topology, production limits, platform durability and audit retention remain open. Stage 5 is incomplete and no merge to `main` is authorised.

This remains a Stage 5 candidate. It does not complete Stage 5, qualify any platform, or authorise a merge to `main`.
