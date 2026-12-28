# coordinator

Kotlin/JVM 2.5.0 local request coordinator and controlled external-adapter contracts.

## Implemented in this slice

- Bounded, typed operation request object with defensive payload handling.
- Exact operation/adapter registry; no caller-selected adapter class, executable path, shell text or URL.
- Authorization bridge to the Stage 4 `Arbiter` evaluator.
- Separate mandatory approval-verifier port for operations requiring human approval.
- Ed25519 signed approval-reference verifier with canonical request binding: request/principal, operation/action, resource/type, scope, policy reference, validity interval, complete bounded arguments and SHA-256 digest of the request payload.
- Pre-execution and completion audit-event ports with no payload or credential fields.
- Fixed HTTPS route model and a controlled GET adapter that accepts only configured routes and approved query keys.
- Bounded request arguments, payload, output and deadlines.
- Kotlin/JVM contract tests.

## Security limits

This is not a production executor or network client.

- The Ed25519 verifier is implemented, but trusted-key provisioning, protected trust-root storage, key rotation/revocation and the human approval-signing workflow are not implemented.
- The replay guard is supplied through the Stage 4 Arbiter port; production durability is not established.
- Audit persistence is a port; no durable sink is included.
- The external transport is a port only. There is no production HTTP transport, DNS/address pinning, TLS configuration, firewall policy or credential integration.
- Adapter deadlines are cooperative. This slice does not forcibly pre-empt a blocked adapter or kill a process.
- No shell or process-launch adapter is implemented.
- No OS sandbox or filesystem enforcement adapter is implemented.
- No platform compatibility claim is made.

Keep the external adapter unavailable until a separately reviewed transport enforces the full egress contract in `STAGE_5_COORDINATOR_ADAPTER_DESIGN_v0.1.md`.

Run `sh scripts/test-stage5.sh` from the repository root. This compiles the existing Java 17 contracts and the Kotlin/JVM 17 coordinator tests.
