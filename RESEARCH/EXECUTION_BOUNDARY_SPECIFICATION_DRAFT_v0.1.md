# Execution Boundary Specification — Draft v0.1

**Status:** design draft for research and review; not an implementation claim.  
**Scope:** a small, cross-platform operation boundary for local tools and controlled service calls. It is not a general-purpose autonomous shell or a privileged agent.

## 1. Purpose

Every operation must pass a reception and assurance process before allocation to an executor. The process checks that the caller is identifiable, the declared purpose is meaningful, the requested call matches that purpose, the operation is supported, required provisions are satisfied, and the request is in the correct sequence.

A declared purpose is a verification baseline, not evidence of authorization. A caller cannot obtain permission merely by describing a respectable purpose. Identity, purpose, requested operation, arguments, resource scope, policy and platform capability must agree.

The user-facing metaphor is a highly protected office:
- guests arrive at reception and identify themselves;
- each guest states the purpose of the visit and the exact service/call requested;
- a liaison officer checks the appointment against the applicable provisions and sequence;
- unresolved or mismatched requests remain in a holding area;
- only an approved, narrowly scoped work order is passed to the responsible office;
- the receiving office independently verifies the authorization before acting.

The metaphor must map to enforceable controls, not just a friendly UI.

## 2. The Liaison & Assurance Desk

The proposed component name is **Liaison & Assurance Desk (LAD)**. It may also be described as the Intake Office. It is a reception and verification coordinator, not a superuser and not the executor.

Responsibilities:
1. Receive a structured call envelope.
2. Authenticate the calling principal or record the precise reason identity is unverified.
3. Require an explicit purpose identifier and a human-readable purpose description.
4. Inspect the exact typed operation and canonical call value (arguments/payload), not merely the caller's label.
5. Match the operation against the purpose's permitted operation set.
6. Check applicable policy provisions, required evidence, dependencies, sequence and current context.
7. Obtain an explicit human decision where required.
8. Request a scoped capability from the deterministic policy authority only after all mandatory checks pass.
9. Route the authorized work order to the designated executor.
10. Record a redacted audit trail and expose the decision status to the guest.

The desk cannot:
- change policy to make its own request pass;
- convert a purpose statement into permission;
- approve its own requests;
- grant broader permissions than the policy authority allows;
- treat an identity display name, model label or caller-supplied token string as proof;
- bypass a missing or unsupported enforcement backend;
- retain a pending token indefinitely or silently promote it later.

The deterministic policy authority and the execution backend remain separate components. LAD coordinates the checks; it does not replace policy or OS enforcement.

## 3. Call envelope

Every call must provide, at minimum:

| Field | Meaning |
|---|---|
| `call_id` | Unique request identifier; duplicate/replay handling is explicit |
| `principal_ref` | Authenticated identity or a verifiable principal reference |
| `principal_provenance` | Issuer, authentication method and evidence reference |
| `purpose_id` | Stable purpose/category identifier |
| `purpose_statement` | Plain-language explanation of why the operation is requested |
| `operation_kind` | Typed, allow-listed operation identifier |
| `call_value` | Canonical structured arguments or payload reference |
| `resource_scope` | Exact files, records, destinations or other resources requested |
| `requested_capabilities` | Explicit read/write/network/process or domain-specific capability request |
| `sequence_context` | Prior required approvals, prerequisite results and workflow stage |
| `policy_version` | Policy snapshot against which the request is evaluated |
| `deadline` | Expiry of the request itself |
| `nonce` / `idempotency_key` | Replay and duplicate-operation controls |
| `evidence_refs` | References supporting identity, purpose, provenance or prerequisites |

A free-form payload is not sufficient for an operation requiring structured scope. Where payload content cannot be safely canonicalized, the call must be held or rejected rather than hashed ambiguously.

The guest should be able to inspect the identity/principal reference, declared purpose, operation kind, call value summary, requested scope and current status. Sensitive policy internals and other users' data remain private.

## 4. Verification and allocation sequence

The desk applies mandatory gates in order. A weighted score must never compensate for failure of a mandatory gate.

1. **Envelope integrity:** required fields present, schema valid, size limits respected, canonicalization successful.
2. **Identity:** principal authenticated; provenance and issuer acceptable for this operation.
3. **Purpose:** purpose belongs to the supported purpose catalogue and is sufficiently specific.
4. **Purpose-to-call match:** operation kind and call value are permitted for that purpose. A purpose label cannot authorize an unrelated call.
5. **Evidence/provenance:** required evidence exists, is authentic enough for the operation and is current.
6. **Policy:** deterministic policy permits the exact operation and requested scope; deny rules dominate.
7. **Sequence:** prerequisites and approvals are satisfied; no skipped stage or unresolved dependency.
8. **Least privilege:** requested scope is minimized; unnecessary capabilities are removed or cause rejection.
9. **Platform enforcement:** the selected backend can actually enforce every mandatory restriction.
10. **Human approval:** obtain a fresh, informed decision if policy requires it.
11. **Capability issuance:** issue a narrow authorization bound to this call.
12. **Execution-time check:** the receiving executor revalidates the capability, policy version, expiry, resource scope and backend status immediately before acting.

All mandatory gates are conjunctive. Any mismatch, ambiguity, missing evidence, stale context or unsupported restriction results in HOLD or DENY. The system must not downgrade to a weaker security mode without a separately defined and approved policy path.

## 5. Holding area and token custody

A pending token or request remains in a quarantine state. It is not delivered to an executor and cannot be used to probe resources.

Suggested states:

- `RECEIVED`
- `IDENTITY_PENDING`
- `PURPOSE_PENDING`
- `EVIDENCE_PENDING`
- `POLICY_REVIEW`
- `HUMAN_REVIEW`
- `READY_FOR_CAPABILITY`
- `AUTHORIZED`
- `EXECUTING`
- `COMPLETED`
- `DENIED`
- `EXPIRED`
- `REVOKED`

Only explicitly defined transitions are allowed. A held request must expire or be resolved; it cannot remain pending forever. A denied, expired or revoked token cannot be revived. A changed call value, purpose, principal, resource scope or policy version requires a new evaluation and a new authorization.

The holding area stores only the metadata and evidence references necessary for review. It does not run the requested operation or perform speculative side effects.

## 6. Scoped capability

Authorization should be represented as an opaque, unforgeable capability, not a caller-controlled string saying `approved=true`.

At minimum, bind it to:
- principal identity;
- purpose identifier;
- operation kind;
- canonical call-value digest;
- exact resource scope;
- allowed capability set;
- policy version and decision reference;
- context/environment identity;
- issue and expiry times;
- use count or one-shot semantics;
- revocation epoch/reference.

The executor validates the capability immediately before use. A capability for one call cannot authorize a different call, sibling path, different destination, changed payload or later policy context. Prefer one-shot authorization for sensitive operations. If a reusable grant is genuinely needed, it must be separately designed, explicitly consented to, tightly scoped and expiring.

In-process implementations may use opaque object capabilities with restricted construction. Cross-process capabilities require authenticated integrity protection and replay controls. Merely hiding a constructor or using a random-looking string is not a security boundary.

## 7. Policy and authority separation

- **LAD:** intake, identity/provenance checks, purpose-to-call matching, sequencing and routing.
- **Policy authority:** deterministic allow/deny/hold evaluation and capability issuance under a versioned policy.
- **Human reviewer:** explicit approval for cases requiring human judgement; approval is bound to the exact request.
- **Executor:** performs the operation only after execution-time verification.
- **Platform backend:** enforces filesystem, network, process and storage restrictions.
- **Audit journal:** records decision metadata and state transitions without becoming an authorization authority.

No single caller-controlled component can provide all the evidence, approve itself, issue its own capability and execute the operation.

## 8. Fail-closed rules

Reject or hold when:
- principal identity cannot be authenticated to the required assurance level;
- purpose is absent, vague, unsupported or inconsistent with the call;
- call value is malformed, ambiguous or cannot be canonicalized;
- evidence is missing, stale or unverifiable;
- policy versions conflict or the policy cannot be loaded;
- the request skips a prerequisite or sequence stage;
- capability is expired, replayed, revoked or bound to different arguments;
- the backend cannot enforce a required restriction;
- the audit or recovery mechanism needed for safe execution is unavailable.

No warning-only downgrade to unrestricted execution is permitted.

## 9. Audit, privacy and transparency

Record:
- call and principal references;
- declared purpose and operation kind;
- call-value digest and resource-scope summary;
- policy version, decision and reason code;
- approval reference, if any;
- capability reference and lifecycle;
- backend identity and declared enforcement level;
- start/end, outcome and resource-limit result.

Do not record raw credentials, access tokens, private keys or unrestricted payloads by default. Store content only where a separate purpose, lawful basis, consent and retention policy justify it. Guests should be able to see their own request status and a meaningful explanation of a hold/denial without exposing sensitive internal policy details.

## 10. Conformance tests required before implementation acceptance

- missing purpose never reaches the policy authority as an implicit allow;
- purpose/call mismatch is held or denied;
- a valid identity with an unsupported purpose is not authorized;
- a valid purpose with an unrelated call value is not authorized;
- changing one argument after approval invalidates the capability;
- one denied segment/resource dominates an allowed segment/resource;
- no mandatory gate can be bypassed by changing the order of checks;
- missing/stale evidence cannot be compensated by a high confidence score;
- a held token cannot be presented to an executor;
- expired, replayed, revoked and wrong-principal capabilities are rejected;
- capability use is limited to the bound resources and operation;
- backend unsupported status prevents execution;
- human approval is fresh and bound to the exact call;
- policy reload between approval and execution triggers revalidation;
- duplicate call IDs follow deterministic idempotency rules;
- audit output contains no secrets or unintended raw user content;
- interrupted state transitions recover without promoting an unverified request.

These are specification tests, not tests already run.

## 11. Platform mapping

The call envelope, gate sequence, policy semantics, capability fields, audit schema and conformance suite are portable contracts.

Actual enforcement is platform-specific:
- Linux: namespaces, seccomp, filesystem mount isolation and network namespace/proxy controls where available.
- macOS: Seatbelt/native sandbox policy and process controls.
- Windows: restricted-token or stronger supported sandbox/session facilities, with explicit capability-shape limits.
- Android: app UID/SELinux/package storage/Keystore and only those additional controls actually available to an ordinary app.
- Web: browser-origin, worker/iframe and browser permission boundaries.

A backend must publish a capability declaration and pass platform-specific conformance tests. If it cannot enforce a requested guarantee, it must report unsupported and refuse the operation.

## 12. Current status and sequencing

This is a provisional specification derived from source study and project requirements. It is not yet accepted as final, and no implementation has started.

Stage 1 must finish its remaining source and platform review and incorporate this specification. Stage 2 then studies SQLCipher and Tink at exact pinned releases, including dependency trees, licence obligations, Android compatibility, cryptographic boundaries and key-management behaviour. Only after both research gates are reviewed may implementation of `common-types` and `chronicle` begin.
