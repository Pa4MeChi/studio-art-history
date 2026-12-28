# coordinator

Kotlin/JVM 2.5.0 local request coordinator and controlled external-adapter contracts.

## Implemented in this slice

- Bounded, typed operation request object with defensive payload handling.
- Exact operation/adapter registry; no caller-selected adapter class, executable path, shell text or URL.
- Authorization bridge to the Stage 4 `Arbiter` evaluator.
- Separate mandatory approval-verifier port for operations requiring human approval.
- Ed25519 signed approval-reference verifier with canonical request binding: request/principal, operation/action, resource/type, scope, policy reference, validity interval, complete bounded arguments and SHA-256 digest of the request payload.
- Pre-execution and completion audit-event ports with no payload or credential fields.
- File-backed replay guard with inter-process file locking, forced writes, expiry compaction, bounded records and a SHA-256 hash chain.
- File-backed redacted audit sink with forced writes, bounded records and a SHA-256 hash chain.
- Fixed HTTPS route model and a controlled GET adapter that accepts only configured routes and approved query keys.
- Bounded request arguments, payload, output and deadlines.
- Kotlin/JVM contract tests.

## Security limits

This is not a production executor or network client.

- The Ed25519 verifier is implemented, but trusted-key provisioning, protected trust-root storage, key rotation/revocation and the human approval-signing workflow are not implemented.
- The file-backed replay guard and audit sink are implemented as portable JVM adapters, but their crash/power-loss behaviour, filesystem semantics and permissions have not been independently tested across supported platforms.
- The audit sink is file-backed, but the append-only log has a fixed size ceiling and no archival/rotation workflow. Its unkeyed hash chain detects accidental alteration but does not authenticate records against a malicious writer.
- The HTTPS transport is implemented and tested against local TLS fixtures, but no real external endpoint has been contacted. Route IP pins require manual provenance and lifecycle management; production IPv6 is not supported. There is no OS firewall policy or credential integration.
- Adapter deadlines are cooperative. TLS connect/handshake and response reads have bounded timeouts, but a blocked socket write cannot be forcibly pre-empted by this JVM transport.
- No shell or process-launch adapter is implemented.
- No OS sandbox or filesystem enforcement adapter is implemented.
- The file-ledger parent directory must be pre-provisioned and trusted; cross-platform directory ACLs, backup/restore and power-loss recovery remain unverified.
- No platform compatibility claim is made.

Keep the external adapter unavailable until a separately reviewed transport enforces the full egress contract in `STAGE_5_COORDINATOR_ADAPTER_DESIGN_v0.1.md`.

Run `sh scripts/test-stage5.sh` from the repository root. This compiles the existing Java 17 contracts and the Kotlin/JVM 17 coordinator tests.
