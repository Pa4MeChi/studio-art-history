# Execution Boundary and Module Health Contract — Research Baseline v0.2

**Status:** Stage 1 research baseline, ready for architectural review; not implemented or runtime-validated.  
**Scope:** minimum portable contract for typed local operations and controlled service calls in a modular hybrid system. Platform enforcement remains backend-specific.

## 1. Design objective

Every work request passes a protected reception and assurance process before a module or executor is allocated. Each participating module must also be able to assess its own integrity, health, readiness and ability to complete the requested work safely.

The system is local-first and modular. Modules are independently identifiable, independently testable, replaceable where their contracts permit, and able to negotiate the capabilities and conditions required for a specific performance. A request may be refused, paused or terminated when required integrity or health conditions are not met.

This is architectural self-protection, not a claim of sentience. It must be implemented through explicit invariants, evidence, state machines, capabilities, resource limits and deterministic stop conditions.

## 2. Liaison & Assurance Desk (LAD)

LAD is the reception and verification coordinator. It is not a superuser, policy authority or executor.

It must:
1. Receive a structured call envelope.
2. Authenticate or verify the caller principal to the assurance level required by the operation.
3. Require a purpose identifier and plain-language purpose statement.
4. Inspect the exact typed operation, canonical arguments/payload and requested resource scope.
5. Check that the purpose permits that exact operation and scope.
6. Verify required provenance, evidence, policy provisions, prerequisites and sequence.
7. Check least privilege and platform enforcement support.
8. Obtain fresh human approval when required.
9. Request a narrowly scoped capability from the deterministic policy authority.
10. Route an authorized work order to the intended executor.
11. Expose a meaningful status and reason to the guest.
12. Record a privacy-minimized decision trail.

LAD cannot approve itself, change policy to make a request pass, broaden authority, or treat a caller's purpose statement as proof. A purpose is a declared claim and verification baseline, not authorization.

## 3. Minimum portable call envelope

| Field | Meaning |
|---|---|
| call_id | Unique request identity |
| principal_ref | Authenticated principal or verifiable identity reference |
| principal_provenance | Issuer, authentication method and evidence reference |
| purpose_id | Stable purpose identifier |
| purpose_statement | Human-readable explanation |
| operation_kind | Typed allow-listed operation |
| canonical_call_value | Canonical structured arguments or immutable payload reference |
| call_digest | Digest over canonical operation, arguments and relevant context |
| resource_scope | Exact resources and destinations requested |
| capability_request | Read/write/process/network/domain capabilities requested |
| sequence_context | Workflow stage, prerequisites and approval references |
| policy_version | Version/snapshot of policy used for evaluation |
| context_ref | Runtime, device or session context relevant to the decision |
| issued_at / deadline | Request time and expiry |
| nonce / idempotency_key | Replay and duplicate handling |
| evidence_refs | Evidence for identity, purpose, provenance and prerequisites |

The canonicalization algorithm and version must be explicit. If the call cannot be canonicalized unambiguously, it cannot be authorized. The guest can inspect its own principal reference, purpose, operation, call-value summary, resource scope and status.

## 4. Mandatory assurance sequence

All mandatory gates are conjunctive. A score or confidence estimate cannot compensate for a failed gate.

1. Envelope schema, size and canonicalization.
2. Principal authentication and provenance.
3. Purpose validity and specificity.
4. Purpose-to-operation and purpose-to-scope match.
5. Required evidence validity and freshness.
6. Deterministic policy evaluation; deny rules dominate.
7. Workflow prerequisites and sequence.
8. Least-privilege scope reduction.
9. Backend capability declaration and enforcement availability.
10. Fresh human approval, where required.
11. Narrow capability issuance.
12. Executor-side revalidation immediately before side effects.

A mismatch, missing provision, ambiguous value, stale context or unsupported enforcement capability results in HOLD or DENY. There is no silent downgrade to a weaker security mode.

## 5. Holding area and token custody

Suggested lifecycle:

RECEIVED → IDENTITY_PENDING → PURPOSE_PENDING → EVIDENCE_PENDING → POLICY_REVIEW → HUMAN_REVIEW → READY_FOR_CAPABILITY → AUTHORIZED → EXECUTING → COMPLETED

Terminal or exceptional states: DENIED, EXPIRED, REVOKED, QUARANTINED, CANCELLED, FAILED_SAFE.

A pending token is not an execution capability and is never delivered to an executor. It cannot be used to probe resources or cause side effects. Held requests must be resolved or expire. A denied, expired or revoked request cannot be revived. Any change to principal, purpose, call value, scope, context or policy version requires re-evaluation and new authorization.

## 6. Capability binding

An opaque, unforgeable capability must be bound to:
- principal identity and provenance;
- purpose identifier;
- operation kind and canonical call digest;
- exact resource scope and allowed capability set;
- policy version and decision reference;
- runtime/context identity;
- issue/expiry times and use count;
- revocation epoch or reference.

Sensitive operations should use one-shot capabilities. An authorization for one call cannot authorize a changed argument, different object, sibling path, destination or later policy context. A random-looking string, caller-supplied approved field or hidden constructor is not by itself a security boundary.

## 7. Module self-integrity and health contract

Each module publishes a versioned **Module Assurance Manifest** containing:
- stable module identity and version;
- artifact/build provenance and trusted signer reference;
- contract and protocol versions;
- required and offered capabilities;
- data classifications and permitted data flows;
- cryptographic profile identifiers and accepted suites;
- resource ceilings and operational deadlines;
- health invariants and readiness criteria;
- supported platform/backend enforcement levels;
- recovery, shutdown and compatibility behaviour.

Before each performance, participating modules complete a readiness negotiation:
1. Verify module/artifact identity and manifest provenance.
2. Verify contract compatibility and policy version.
3. Confirm required capabilities are available.
4. Confirm data-flow and resource constraints.
5. Confirm each module reports READY with evidence appropriate to its role.
6. Allocate only the minimum capability set for the agreed work order.

During execution, modules monitor explicit local invariants, such as:
- state-machine validity and transaction consistency;
- storage integrity and authenticated-read results;
- dependency and protocol compatibility;
- resource, memory, time and queue limits;
- cryptographic key availability and policy validity;
- provenance and authorization continuity;
- corruption, tampering, replay or unexpected data-flow signals.

A module may immediately refuse or terminate its own operation when a mandatory invariant fails. It must emit a bounded, privacy-minimized health event and enter a defined safe state. A coordinator or independent supervisor may suspend, cancel or quarantine a module when peer evidence indicates risk. No module may use a self-reported READY state as sole proof of integrity, grant itself new authority, suppress an audit event or veto a system-wide safety stop.

Stop behaviour must be designed per operation: stop accepting new work, cancel in-flight work where safe, complete or roll back transactions, preserve recovery-critical state, release resources, revoke temporary capabilities and report the terminal state. Where rollback is unsafe or impossible, quarantine and deterministic recovery take precedence over pretending the operation completed.

Health states should distinguish at least HEALTHY, DEGRADED, NOT_READY, STOPPING, QUARANTINED, RECOVERING and FAILED. State transitions and evidence requirements are explicit and testable. A heartbeat alone is not proof of health.

## 8. Cryptographic identity and agility

Do not hard-code one immutable cryptographic signature algorithm as every module's permanent identity.

Separate these purposes:
- **Artifact provenance:** trusted release/build signature over a module artifact or signed manifest.
- **Installed module identity:** device/install-scoped key identity, preferably protected by the platform keystore where supported.
- **Peer/session authentication:** mutually authenticated, nonce-bound session establishment and replay protection.
- **Message integrity/confidentiality:** AEAD or MAC as appropriate.
- **Public verifiability:** asymmetric signatures when verifiers must not possess signing authority.

A module manifest references a versioned cryptographic policy profile. The profile specifies a preferred suite, accepted alternatives, minimum security floor, key purpose, key status, context binding and migration/deprecation rules. Negotiation must be downgrade-resistant: both peers authenticate the selected profile and reject unknown, prohibited or weaker fallbacks. An algorithm identifier or key ID prefix is metadata, not proof of authenticity.

Use independent, purpose-scoped keys rather than one universal secret shared by every module. Separate signing, wrapping, database, object-encryption and session keys. Never embed a private signing key in public source or a distributable module binary. Package signing, runtime module identity and user/device identity are distinct trust layers.

Cryptographic agility means controlled, versioned replacement and overlap of old/new accepted keys, not accepting arbitrary algorithms supplied by a caller. Rotation, revocation and recovery must preserve the ability to verify existing records while preventing retired keys from authorizing new work.

## 9. Authority separation

- **LAD:** intake, identity/purpose/call matching, evidence and sequence coordination.
- **Policy authority:** deterministic allow/deny/hold decisions and capability issuance.
- **Human reviewer:** explicit approval where required, bound to the exact request.
- **Module health monitor:** local invariant checks and self-stop decisions.
- **Supervisor/coordinator:** scheduling, cross-module negotiation, cancellation and quarantine.
- **Executor:** performs the authorized operation only.
- **Platform backend:** enforces OS-specific filesystem, network, process and storage restrictions.
- **Audit journal:** records state and decision metadata but does not authorize work.

No single actor should supply its own evidence, approve itself, issue its own broad capability and execute the operation.

## 10. Platform capability contract

Portable contracts describe semantics, not implementation. Each backend publishes a machine-readable capability declaration covering filesystem isolation, network control, process isolation, resource limits, key storage, attestation and recovery.

- Linux may use namespaces, seccomp, Bubblewrap, Landlock and mount restrictions, subject to actual kernel/configuration availability.
- macOS may use Seatbelt/native sandbox facilities and process controls.
- Windows may use MXC or supported restricted-token/sandbox/session facilities; the backend must disclose which policy shapes it can enforce.
- Android uses app UID, SELinux, package-scoped storage, Keystore and available platform APIs; it must not claim per-command desktop sandbox guarantees.
- Web uses browser origin, worker/iframe and browser permission boundaries.

Unsupported requirements must be reported and refused. A common policy model must not conceal materially different enforcement strength.

## 11. Audit and privacy

Record references, decision reason codes, policy version, capability lifecycle, backend identity/enforcement declaration, state transitions, timestamps and bounded outcome metadata. Do not record raw credentials, private keys, unrestricted payloads or complete conversations by default. Users should be able to inspect their own request status and understand a hold or denial without exposing sensitive internal policy details.

## 12. Conformance test baseline

### Reception and policy
- Missing or unsupported purpose never authorizes a call.
- Valid identity with invalid purpose is held/denied.
- Purpose/call mismatch and purpose/scope mismatch are rejected.
- Canonicalization ambiguity or argument mutation invalidates authorization.
- Every command/resource segment is evaluated; the most restrictive applicable result wins.
- Deny rules survive normalization, aliasing, path resolution and backend translation.
- A lower-trust policy layer cannot weaken requirements-owned restrictions.
- Approval is fresh, exact-call-bound and cannot be replayed for another operation.
- Policy reload, expiry, revocation or context change triggers revalidation.

### Capability and execution
- Pending, denied, expired, revoked and replayed tokens never reach an executor as usable capabilities.
- Wrong principal, operation, payload digest, resource or context is rejected.
- Unsupported backend capability prevents execution.
- Environment, output, time, process tree, storage and network limits are enforced.
- Cancellation and timeout terminate child work and drain/close resources within bounded deadlines.
- Fatal process/runtime failures are not converted into ordinary policy denials.

### Module health
- Manifest tampering, unknown signer, version downgrade and contract mismatch prevent readiness.
- A module cannot self-assert capabilities absent from its signed/approved manifest.
- A failed local invariant triggers self-stop before further side effects.
- A peer's quarantine signal is authenticated, scoped and independently assessed.
- One unhealthy required module prevents allocation of dependent work.
- Degraded-but-permitted work runs only under an explicit degraded-mode policy.
- Health-report flooding is rate/size bounded and cannot exhaust the journal.
- Crash, cancellation and power loss leave recoverable or quarantined state, not false success.
- A module cannot suppress, rewrite or erase its own critical stop evidence.

### Cryptography
- Unknown/weak suite negotiation is rejected; downgrade attempts fail.
- Key-purpose confusion and cross-module key reuse are rejected.
- Revoked/expired keys cannot authorize new operations.
- Rotation preserves old-data verification while preventing new writes under retired keys.
- Signature verification is not based solely on an untrusted key ID or output prefix.
- AAD/context mismatch, ciphertext corruption, truncation and replay are detected.

These are required tests, not tests already run.

## 13. Codex's role and limitations in this research

Codex is a coding/execution agent with a security boundary for spawned work. Its public implementation demonstrates useful patterns for structured command handling, policy parsing, approvals, sandbox translation and OS-specific execution. It is not a complete blueprint for our module architecture, cryptographic storage or art-learning runtime.

The current Codex product documentation describes two cooperating controls: sandbox mode constrains what commands can technically do; approval policy determines when additional permission is required. Default local network access is off, and OS-level mechanisms differ by platform. Safety monitoring can pause unsafe tasks but is asynchronous and does not replace sandboxing, permission checks or result review.

Our public system may reuse the semantics of intent/policy/approval/execution separation, resource-scoped capabilities, fail-closed backend declarations, bounded work and conformance tests. It should not import Codex's shell-specific machinery unless an independently justified use case exists. LAD and module-health contracts are our own design requirements, not Codex features.

## 14. Stage 1 disposition

Stage 1 research is complete at the specification level: policy parsing, command-segment evaluation, transformation tests, platform enforcement differences, portable patterns, the minimum portable contract, module health negotiation and cryptographic agility have been recorded.

This is not an implementation or independent penetration-test claim. The specification is the research baseline for review. Stage 2 SQLCipher/Tink investigation now begins. No common-types or chronicle implementation may begin until Stage 2 is also reviewed and accepted.
