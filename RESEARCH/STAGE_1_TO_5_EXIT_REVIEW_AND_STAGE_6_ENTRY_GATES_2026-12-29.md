# Stage 1–5 Exit Review and Stage 6 Entry Gates

**Snapshot:** 2026-12-29. Stage 1 specification research is complete; Stage 2 is provisionally complete with binary-artifact verification deferred; Stages 3 and 4 have JVM contract implementations; Stage 5 remains open and is not production-qualified.

## Executive decision

Do not start Stage 6 yet. The new session/replay work closes an architectural gap in the Stage 5 JVM prototype, but production trust provisioning, platform enforcement and qualification evidence remain missing.

Current work is on `construction/stage-5-coordinator-adapter-v0.1`, PR [#7](https://github.com/Pa4MeChi/studio-art-history/pull/7). It remains draft/open/unmerged. No merge to `main` is authorised.

## Stage 1 — Execution-boundary research

**Completed at specification/research level.**

Evidence:
- Codex reference revision: `1febf8ac6c58811497013493c99c1983bc0ab2e7`.
- `EXECUTION_BOUNDARY_SPECIFICATION_v0.2.md`: `8c27a866b7d5bdfcf07e7e3e82675e941c96c675`.
- Codex architecture deep dive: `68d9df9c7d12c7734426c148dfaef0db4524212e`.

Principles include structured intent, deterministic policy, approval separate from execution, argv rather than shell strings, explicit filesystem roots, symlink/TOCTOU defence, fail-closed enforcement, default-deny network, bounded execution, redacted audit and explicit platform-enforcement declarations.

**Recommended v0.1 runtime profile: one process per runtime; 15-minute admission-ticket window; 30-minute idle timeout and 4-hour absolute session cap; require fresh approval/re-authentication for privileged or irreversible actions. These are proposed defaults, not yet wired into a production composition root. They are consistent with common low-risk session guidance; final values should be checked against lesson duration and user experience.

Before Stage 6:** create a requirement-to-implementation-to-test traceability matrix and independently review that Stage 5's coordinator/adapter actually satisfies the specification. Researching Seatbelt, Bubblewrap/seccomp or Windows mechanisms is not implementing an OS sandbox.

**Not established:** OS process isolation, arbitrary filesystem confinement, shell/process execution control or OS-level network egress enforcement.

## Stage 2 — SQLCipher and Tink

**Provisionally complete by explicit scope decision. No dependency adopted.**

Candidate studies:
- `RESEARCH/SQLCIPHER_ANDROID_4.22.0_CANDIDATE_STUDY_2026-12-27.md`
- `RESEARCH/TINK_JAVA_ANDROID_1.24.0_CANDIDATE_STUDY_2026-12-27.md`

Reviewed candidate tags, provenance, licences, dependencies, cryptographic roles and Android constraints. Deferred: Maven POM/AAR/ELF binary inspection, artifact checksums, source-to-binary correspondence and 16 KiB page-alignment inspection.

**Stage 6 decision:** this deferred work is not a blocker to model-evaluation research while neither library is adopted. It becomes mandatory before either library is added, shipped or relied upon for a security claim. Reopen Stage 2 if that decision changes.

## Stage 3 — Common types and Chronicle

**Implemented and JVM contract-tested.**

Evidence includes JDK-only Java 17 contracts and the previously recorded tested head `74f0481cfb3f676f0d7a81bea5147757197e68d3`.

**Before Stage 6:** independently review canonical encodings, digest domain separation, schema evolution and cross-language compatibility. Confirm no caller mistakes an unkeyed digest for authentication. The in-memory journal remains test-only, not durable storage.

**Not established:** durable persistence, migrations, recovery or anti-rollback.

## Stage 4 — Folio and Arbiter

**Implemented and JVM contract-tested.**

Folio provides public plaintext with unkeyed SHA-256 corruption detection and non-public AES-256-GCM through key/AEAD ports. Arbiter provides exact-match policy evaluation, default deny and explicit-deny precedence. Stage 4 PR #6 merged into the construction branch, not `main`, at `906ac6bb6ed45e3f6291db2ce81d3b8ac5739241`.

**Architecture correction:** Arbiter no longer owns a replay-guard dependency. It is a pure policy evaluator. The receiving runtime authenticates its session and consumes a request sequence before invoking Arbiter.

**Before Stage 6:** independent crypto review of Folio's AES-GCM composition/AAD; production key custody and nonce uniqueness; rotation/recovery; anti-rollback; durable object-store semantics if persistence is introduced; independent policy provenance and resource-bound enforcement review.

**Not established:** production Keystore integration, hardware-backed keys, key recovery, durable encrypted storage or rollback protection.

## Stage 5 — Coordinator, admission, session, audit and adapter

**JVM prototype advanced; production exit gates remain open.**

### Implemented in the current candidate

1. Canonical Ed25519 admission-ticket codec, signer and verifier, plus manifest-backed purpose-scoped key resolution. The ticket binds issuer, subject, runtime epoch, audience, purpose, scopes, admission expiry and a separate signed session expiry.
2. A fresh 128-bit process-lifetime runtime epoch. The trusted issuer must sign tickets containing the current epoch; old-epoch tickets are rejected after restart only if the issuer actually binds the epoch. Production issuer/private-key custody and epoch delivery are still absent.
3. Fixed-memory ingress token buckets run before both ticket verification and coordinator session lookup. Source identity must come from a trusted ingress layer.
4. A bounded HMAC-indexed in-memory replay window for verified single-use tickets, owned by the receiving session manager.
5. A bounded process-local active-session registry with monotonic idle/absolute expiry, explicit close/revoke, no expired tombstones and no eviction of live sessions to admit new ones.
6. A fixed-size per-session sliding sequence bitmap. Duplicate, stale and excessive forward-jump values are rejected without one durable record per request.
7. Coordinator requires a bearer session credential and sequence for every operation request. The session gate checks subject, audience, purpose and scope before policy evaluation. Signed approval statement v2 binds the sequence and a digest of the session credential.
8. Invalid-session, rate-limited and policy-denied failures do not create one durable audit entry per probe.
9. Arbiter is a pure policy evaluator. The former file replay adapter is retained as deprecated `LegacyFileReplayGuard` for migration comparison only, not wired into Coordinator.
10. Redacted audit sink and candidate immutable audit segments with forced temporary writes, atomic rename, directory sync and fail-closed recovery.
11. Fixed HTTPS routes, pinned IPs, TLS hostname verification, fixed GET, bounded input/output and no redirects/proxies/arbitrary URLs. The external adapter remains disabled by default.
12. LAD remains the platform/runtime capability-evidence gate. It is not the ticket issuer or session manager.

### Semantics that must remain explicit

- A session ID is a 256-bit random **bearer credential**. Protect it in transit and at rest; never log, export or include it in analytics.
- Session/replay state is process-local. Restart ends sessions. A new runtime epoch invalidates old tickets only if the trusted issuer binds that epoch.
- Multiple processes do not share sessions. Route requests to the owning process or build and qualify a shared store; local RAM is not a cluster session service.
- A request sequence is consumed once. Retrying the same sequence is rejected. This prevents replay of that same request but does not provide exactly-once transaction semantics after a lost response. Side-effecting operations need a bounded idempotency/status-reconciliation contract.
- Pre-authentication, rate-limited and policy-denied requests are not durably logged one request at a time. Persisted audit records describe transaction start and completion/failure after policy and approval. Bounded aggregate security counters, retention and storage-full policy remain open.
- The sliding bitmap is an established anti-replay pattern. The Studio's work is its composition with runtime-bound tickets, ephemeral sessions and the coordinator boundary, not invention of the bitmap algorithm.

### Stage 5 exit gates

| Gate | Required knowledge/action | Current status |
|---|---|---|
| Ticket issuer/verifier | Canonical signed format, issuer trust, algorithm allow-list, key rotation/revocation, ticket expiry, session expiry and runtime-epoch claim. | Ed25519 codec/signer/verifier and manifest purpose check implemented; production issuer/private-key custody and epoch delivery absent. |
| Runtime epoch | Generate at start, provision to trusted issuer, prove old epoch cannot be reused. | Generator and JVM mismatch test; no issuer workflow. |
| Session credential | Secure delivery/storage, rotation, logout/revoke-all, process ownership and leakage review. | 256-bit bearer ID; no production client/transport custody. |
| Sequence protocol | Sender counter, concurrency, out-of-order tolerance, retry/overflow rules. | Fixed bitmap and JVM tests; no interoperable wire protocol or load qualification. |
| Transaction idempotency | Reconcile outcome after response loss without repeating side effects. | Not implemented. |
| Process topology | Single process/sticky routing or qualified shared session state. | Decision: one process per runtime for v0.1; multi-process is unsupported and fails closed. |
| Capacity/rate sizing | Benchmark active sessions, replay window, ticket window, ingress rate and memory. | Test values only. |
| Audit policy | Consequential events, aggregate counters, retention, export and full-storage response. | Redacted sink/immutable segments; 16 MiB fail-closed ceiling; no retention policy. |
| Trust root/signer custody | Root provisioning, secure approval signer, rotation/revocation and rollback-resistant TrustStateStore. | Design/contracts; in-memory store test-only and unqualified. |
| OS sandbox/egress | Implement and independently verify OS-enforced process/filesystem/network boundaries. | Not implemented. |
| Filesystem durability | Real power-loss, ENOSPC/quota, directory sync, permissions, restore and rollback per filesystem. | JVM fault injection and Ubuntu CI only. |
| Platform crypto/platform matrix | Qualify Linux, Windows, macOS and Android targets separately, including API28/29 where required; select a supported Ed25519 provider. | JDK17 CI only. Android platform `Signature` lists Ed25519 from API33; API28/29 need a separately qualified provider. No physical device or Windows ACL qualification. |
| Independent review | Threat model, source, crypto, trust boundaries and recovery review. | Not completed. |

### Legacy-file decision

Do not delete the old replay research or tests. Keep `LegacyFileReplayGuard` deprecated and clearly labelled as historical/migration evidence. It demonstrates why the old per-request durable design was unsuitable, but must never be reintroduced into Coordinator. Keep the durable-ledger research document with a supersession note. No destructive archive or branch operation is needed.

## RFC and LAD roles

- [RFC 4303 Appendix A](https://datatracker.ietf.org/doc/html/rfc4303#appendix-A) describes a fixed-width sliding anti-replay bitmap: each accepted sequence inside the window maps to a bit; advancing the highest sequence shifts the window; old values outside it are rejected.
- [RFC 9000 Section 12.3](https://www.rfc-editor.org/rfc/rfc9000.html#section-12.3) is a related transport example for duplicate packet-number handling and bounded tracking.
- These are packet/security-association precedents, not a ready-made application session protocol. The Studio still defines authenticated ticket claims, runtime epoch, bearer session, subject/audience/scope checks and transaction semantics.
- **LAD** checks whether the receiving platform/runtime has fresh evidence for required capabilities. It does not issue tickets or own session state.
- **TicketAdmissionDesk** validates admission credentials statelessly.
- **EphemeralSessionRegistry** owns active sessions and their bounded replay windows.
- **Arbiter** decides policy after session admission.
- **Coordinator** orders the checks and controls dispatch.

## Stage 6 entry decision

Stage 6 is a model-evaluation research stage. Do not use it to disguise unfinished Stage 5 security controls as complete.

Before Stage 6:
1. Complete the Stage 1 traceability and independent review.
2. Confirm Stage 2 remains “no dependency adopted”; reopen binary inspection if that changes.
3. Complete Stage 3 and Stage 4 independent contract/crypto reviews and record scoped research-only exceptions.
4. Close or explicitly narrow every Stage 5 gate above with evidence and a documented threat-model decision.
5. Run exact-head Stage 3/4/5 CI, review diffs and logs, and record the tested SHA.
6. Keep PR #7 draft until review is complete. Do not merge it or modify `main` without separate approval.
7. Obtain explicit approval before physical-device qualification or any operation changing credentials, permissions, visibility, billing or external service state.

Until then: **Stage 5 in progress; Stage 6 not started.**
