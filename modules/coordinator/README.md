# coordinator

Kotlin/JVM 2.5.0 local request coordinator and controlled external-adapter contracts.

## Implemented in this slice

- Bounded, typed operation request object with defensive payload handling.
- Exact operation/adapter registry; no caller-selected adapter class, executable path, shell text or URL.
- Authorization bridge to the Stage 4 `Arbiter` evaluator.
- Separate mandatory approval-verifier port for operations requiring human approval.
- Ed25519 signed approval-reference verifier with canonical request binding: request/principal, operation/action, resource/type, scope, policy reference, validity interval, complete bounded arguments and SHA-256 digest of the request payload.
- Canonical root-signed trust manifests, signer records, generation/predecessor checks, a verified signer registry and a manifest-backed approval-verifier adapter. The included in-memory trust-state store is explicitly test-only and unqualified for rollback resistance.
- LAD (Liaison & Assurance Desk) capability negotiation, now a mandatory coordinator gate. It checks fresh, exact-platform/runtime evidence for each operation's required capabilities and fails closed for missing, stale, unavailable or rejected evidence.
- Pre-execution and completion audit-event ports with no payload or credential fields.
- File-backed replay guard with JVM-local plus OS file locking, owner-only POSIX file creation, forced writes, bounded records and a SHA-256 hash chain. Expired entries are ignored but retained; destructive in-place compaction has been removed.
- File-backed redacted audit sink with forced writes, bounded records and a SHA-256 hash chain.
- Fixed HTTPS route model and a controlled GET adapter that accepts only configured routes and approved query keys.
- Bounded request arguments, payload, output and deadlines.
- Kotlin/JVM contract tests.

## Security limits

This is not a production executor or network client.

- Root-signed trust-manifest and signer-registry contracts are implemented and JVM-tested. Production root provisioning/custody, root rotation/recovery, a rollback-resistant production TrustStateStore, signer identity provisioning and the human approval-signing/consent workflow are not implemented.
- The file-backed replay guard and audit sink have JVM contract tests, including independent-process contention, truncated-tail recovery, complete-frame corruption rejection, POSIX owner-only permissions and symlink rejection. These tests do not qualify crash/power-loss behaviour or filesystem semantics across supported platforms.
- The audit sink is file-backed, but the append-only log has a fixed size ceiling and no archival/rotation workflow. A non-destructive immutable-segment rotation protocol is documented in `RESEARCH/DURABLE_LEDGER_CROSS_PROCESS_RECOVERY_AND_AUDIT_ROTATION_DESIGN_v0.1.md`; it is not yet implemented. Its unkeyed hash chain detects accidental alteration but does not authenticate records against a malicious writer.
- The HTTPS transport is implemented and tested against local TLS fixtures, but no real external endpoint has been contacted. Route IP pins require manual provenance and lifecycle management; production IPv6 is not supported. There is no OS firewall policy or credential integration.
- Adapter deadlines are cooperative. TLS connect/handshake and response reads have bounded timeouts, but a blocked socket write cannot be forcibly pre-empted by this JVM transport.
- No shell or process-launch adapter is implemented.
- No OS sandbox or filesystem enforcement adapter is implemented.
- The file-ledger parent directory must be pre-provisioned and trusted. POSIX owner-only permissions are applied and read back. Non-POSIX filesystems fail closed unless the caller supplies a `LedgerPermissionVerifier` that verifies owner-only ACLs; no Windows ACL verifier is implemented or qualified. Directory-entry sync, backup/restore and power-loss recovery remain unverified.
- No Android API 28/29 runtime compatibility claim is made. The LAD contract can distinguish API-level profiles, but no actual Redmi/device evidence has yet been recorded.

Keep the external adapter unavailable until a separately reviewed transport enforces the full egress contract in `STAGE_5_COORDINATOR_ADAPTER_DESIGN_v0.1.md`.

Run `sh scripts/test-stage5.sh` from the repository root. This compiles the existing Java 17 contracts and the Kotlin/JVM 17 coordinator tests.
