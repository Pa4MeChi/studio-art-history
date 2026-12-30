# coordinator

Kotlin/JVM 2.5.0 local request coordinator and controlled external-adapter contracts.

## Implemented in this slice

- Bounded, typed operation request object with defensive payload handling.
- Exact operation/adapter registry; no caller-selected adapter class, executable path, shell text or URL.
- Authorization bridge to the Stage 4 `Arbiter` evaluator. Arbiter is a pure policy evaluator; session replay is handled before it by the receiving runtime.
- Separate mandatory approval-verifier port for operations requiring human approval.
- Ed25519 signed approval-reference verifier v2 binds request/principal, operation/action, resource/type, scope, policy reference, validity interval, complete bounded arguments, payload digest, session-credential digest and request sequence.
- Canonical root-signed trust manifests, signer records, generation/predecessor checks, a verified signer registry and a manifest-backed approval-verifier adapter. The included in-memory trust-state store is explicitly test-only and unqualified for rollback resistance.
- LAD (Liaison & Assurance Desk) capability negotiation, now a mandatory coordinator gate. It checks fresh, exact-platform/runtime evidence for each operation's required capabilities and fails closed for missing, stale, unavailable or rejected evidence.
- Pre-execution and completion audit-event ports with no payload or credential fields.
- Deprecated `LegacyFileReplayGuard` retained only for migration comparison and file-ledger contract tests; it is not used by the coordinator.
- File-backed redacted audit sink with forced writes, bounded records and a SHA-256 hash chain.\n- Candidate immutable audit segment store: one sealed segment per event, domain-separated hash chain, stable cross-process lock, forced temp file, atomic rename only, parent-directory sync, idempotent event IDs, and fail-closed pending-segment recovery.
- Fixed HTTPS route model and a controlled GET adapter that accepts only configured routes and approved query keys.
- Bounded request arguments, payload, output and deadlines.
- Versioned canonical Ed25519 ticket v2 codec/signer/verifier and manifest-backed `admission-ticket-signing` key resolution. The signed ticket binds the principal kind (`HUMAN`, `MODULE` or `SERVICE`) as well as the subject; the active session preserves both, and the coordinator rejects any request that presents a different principal kind. Production issuer/private-key custody and runtime-epoch delivery remain unimplemented.
- Fixed-memory ingress token buckets before both ticket verification and coordinator session lookup, bounded single-use ticket replay window and fixed-size per-session sliding sequence bitmap. Coordinator requires an active subject- and principal-kind-bound session before policy evaluation. Pre-authentication, rate-limited and policy-denied requests do not create per-request durable audit entries; persisted audit records describe transaction start and completion/failure.
- Operation registration rejects side-effecting definitions; adapters default to not-read-only and Coordinator requires explicit read-only declarations from both the operation and its bound adapter. The fixed HTTPS GET adapter declares read-only behaviour. Successful bounded adapter output is returned as a defensive copy and is excluded from ordinary result stringification.
- Kotlin/JVM contract tests, including signed principal-kind round-trip, HUMAN/MODULE mismatch rejection, 10,000 unique invalid tickets across source identities, rate-limit-before-verifier behaviour, runtime-epoch rejection, subject-bound sessions, redacted session logging, sequence replay/out-of-order/stale handling, 10,000 sequential requests in a fixed bitmap, and no durable audit for invalid sessions.

## Security limits

This is not a production executor or network client. The current coordinator contract is deliberately read-only; side-effecting operations are rejected at operation-definition construction until bounded idempotency and ambiguous-outcome reconciliation are designed and tested.

- Root-signed trust-manifest and signer-registry contracts are implemented and JVM-tested. Production root provisioning/custody, root rotation/recovery, a rollback-resistant production TrustStateStore, signer identity provisioning and the human approval-signing/consent workflow are not implemented.
- The deprecated legacy file-backed replay adapter and current audit sink have JVM contract tests, including independent-process contention for the legacy adapter, truncated-tail recovery, complete-frame corruption rejection, POSIX owner-only permissions and symlink rejection. Immutable-segment tests exercise forced-temp recovery, post-rename recovery, injected write/directory-sync failures and tamper rejection. These tests do not qualify physical crash/power-loss behaviour or filesystem semantics across supported platforms.
- `ImmutableSegmentAuditSink` and `ImmutableAuditSegmentStore` implement a candidate non-destructive immutable-segment publication protocol. Each accepted audit event becomes one sealed segment; the store forces the temp file, requires atomic rename, and requires parent-directory sync before acknowledging. Recovery re-forces and promotes a complete pending segment; demonstrably incomplete unacknowledged temp files are atomically quarantined under preserved orphan names, while structurally complete corruption fails closed. A provisional 16 MiB total-size ceiling fails closed at capacity. This is a JVM candidate, not a production-qualified cross-platform backend. One-file-per-event may have high inode overhead; measure growth before considering batching or retention.
- The HTTPS transport is implemented and tested against local TLS fixtures, but no real external endpoint has been contacted. Route IP pins require manual provenance and lifecycle management; production IPv6 is not supported. There is no OS firewall policy or credential integration.
- Adapter deadlines are cooperative. TLS connect/handshake and response reads have bounded timeouts, but a blocked socket write cannot be forcibly pre-empted by this JVM transport.
- No shell or process-launch adapter is implemented.
- No OS sandbox or filesystem enforcement adapter is implemented.
- The file-ledger and segment parent directories must be pre-provisioned and trusted. POSIX owner-only permissions are applied and read back. Non-POSIX filesystems fail closed unless the caller supplies a `LedgerPermissionVerifier`; no Windows ACL verifier is implemented or qualified. The segment store requires a `DirectorySync` implementation and has a JDK directory-force adapter; it is not Windows- or Android-qualified. Deterministic fault injection does not prove physical power-loss durability. Backup/restore anti-rollback and real ENOSPC/quota behaviour remain unqualified.
- No Android API 28/29 runtime compatibility claim is made. The LAD contract can distinguish API-level profiles, but no actual Redmi/device evidence has yet been recorded.

Keep the external adapter unavailable until a separately reviewed transport enforces the full egress contract in `STAGE_5_COORDINATOR_ADAPTER_DESIGN_v0.1.md`.

Run `sh scripts/test-stage5.sh` from the repository root. This compiles the existing Java 17 contracts and the Kotlin/JVM 17 coordinator tests.
