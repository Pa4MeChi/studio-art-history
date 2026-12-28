# Stage 4 preparation — folio and arbiter v0.1

**Status:** preparation only; implementation has not begun.  
**Repository:** `Pa4MeChi/studio-art-history`  
**Precondition:** Stage 3 contract foundation was merged through PR #2 into `construction/art-history-foundation-v0.1` on 2026-12-28 (squash commit `9494157c5a3cddbc6ed312e0dd7e07967a1ca185`).

## 1. Objective

Stage 4 introduces two independently testable modules:

- **folio** — a content-object and protected-storage boundary. It defines how records and payloads are described, encoded, encrypted, opened, verified, versioned and recovered without assuming a particular database or cryptographic provider.
- **arbiter** — a deterministic permission and authorization boundary. It evaluates explicit requests against explicit policy and returns a bounded decision. It does not execute the requested operation and does not accept authority claims from the requesting module as proof.

These names describe public module responsibilities only. Their interfaces must be designed from concrete requirements, not from names or an assumed implementation.

## 2. Separation of concerns

Keep four concepts distinct:

1. **Identity:** who or what is requesting an operation.
2. **Authorization:** whether that principal may perform a particular action on a particular resource under a particular policy and context.
3. **Cryptographic protection:** whether stored or transferred bytes can be confidentially and integrity-protected, and whether the correct key material is available.
4. **Execution:** the component that actually performs the operation and must enforce the decision at the resource boundary.

Encryption does not grant permission. An authorization decision does not encrypt data. A successful decryption does not prove that the caller is entitled to use the plaintext. A policy result is not itself proof that an operation was safely executed.

## 3. Folio requirements to resolve

### Content envelope

Define a versioned envelope with, at minimum:

- stable object identifier;
- schema and envelope versions;
- content classification and purpose;
- media type and bounded payload length;
- creation/update metadata where needed;
- encryption algorithm identifier and key reference identifier;
- nonce/IV and authentication-tag representation where required by the selected primitive;
- authenticated associated-data fields;
- ciphertext and integrity-verification outcome;
- provenance reference and lifecycle state.

Do not put secret key material, credentials or unnecessary personal information in the envelope. Minimise cleartext metadata because encryption of payload bytes does not conceal the surrounding record structure.

### Encryption boundary

- Define a provider-neutral cryptographic port before selecting a provider.
- Require authenticated encryption for confidential object payloads; reject unauthenticated ciphertext as a successful open.
- Bind canonical object identity, schema/envelope version, purpose and relevant classification into authenticated associated data.
- Treat algorithm identifiers, key IDs and format versions as untrusted lookup hints until validated against local policy.
- Never fall back silently to plaintext when a key, provider or integrity check fails.
- Distinguish missing key, unavailable hardware, authentication failure, malformed envelope, unsupported version, revoked key and corrupted ciphertext.
- Never regenerate a replacement key under an existing key identity when old ciphertext depends on that key.
- Define key rotation, re-encryption, recovery, backup/restore, deletion and crypto-agility before implementation.
- Keep plaintext lifetime and copies bounded; avoid logging plaintext, keys, nonces where inappropriate, or sensitive metadata.

### Key hierarchy questions

Evaluate, without prematurely choosing a platform:

- data-encryption keys (DEKs) versus key-encryption keys (KEKs);
- platform-backed wrapping keys and non-exportability;
- key alias/identifier stability and collision handling;
- versioned keysets and read-old/write-new rotation;
- hardware-backed availability and capability reporting;
- user-authentication-bound key invalidation;
- backup and device-migration limits;
- recovery when a wrapping key is lost or invalidated;
- explicit unrecoverable-data states rather than silent replacement.

SQLCipher and Tink are not interchangeable. A database-encryption layer and an object/primitive-encryption layer solve different problems. Any future selection must be based on the actual storage and threat requirements, exact pinned artifacts, transitive dependencies, licence obligations, source-to-artifact provenance, platform support and independent tests. The earlier candidate research is not adoption approval.

## 4. Arbiter requirements to resolve

### Request model

An authorization request should carry explicit, validated fields:

- principal identifier and principal type;
- action identifier;
- resource identifier and resource type;
- requested scope;
- policy version/reference;
- relevant context attributes with provenance and freshness;
- request identifier and time bounds.

Do not infer permissions from display names, module names, file paths supplied by an untrusted caller, or an unverified self-report.

### Decision model

- Default deny.
- Explicit allow/deny result, policy version, bounded reason code and evidence references.
- Missing, stale, malformed, contradictory or unverifiable policy/context must not become an allow.
- No wildcard authority unless a narrowly justified policy explicitly defines its semantics.
- Scope decisions to the smallest resource/action set needed.
- Separate policy evaluation from execution and from audit recording.
- A decision must not be treated as a reusable, unlimited bearer permission.
- If a later enforcement token/capability is justified, bind it to principal, action, resource, scope, policy version, audience, expiry and unique request/nonce; define replay handling and revalidation at the resource boundary.
- A module cannot grant itself permissions, widen its own scope, rewrite policy, or override a global deny/quarantine state.

### Policy integrity and change

Define how policy is versioned, authenticated, reviewed, activated, rolled back and audited. A policy update must not silently expand existing grants. Cached decisions need explicit freshness and invalidation rules. Policy history must not be confused with the currently active policy.

## 5. Threat model to write before implementation

At minimum, assess:

- malicious or compromised caller module;
- confused-deputy requests;
- forged or replayed authorization requests and capabilities;
- identifier substitution and cross-resource confusion;
- ciphertext, nonce, tag, metadata or envelope tampering;
- rollback to an older envelope, keyset or policy;
- key loss, alias collision, invalidation or accidental replacement;
- partial writes, interrupted rotation and interrupted restore;
- concurrency and time-of-check/time-of-use gaps;
- denial of service through oversized payloads, repeated KDF work, unbounded queues or expensive policy evaluation;
- compromised logs or leakage through diagnostics;
- platform provider unavailable, downgraded or reporting weaker protection than expected.

For each threat, record attacker capability, protected asset, trust boundary, prevention, detection, recovery, residual risk and a test that could falsify the control.

## 6. Failure and recovery contract

Use distinct states rather than collapsing failures into null/default values. Candidate categories include:

- denied by policy;
- malformed or unsupported request;
- stale policy/context;
- missing or revoked key;
- provider unavailable;
- authentication/integrity failure;
- corrupted or incomplete object;
- interrupted write/rotation/restore;
- conflict or replay;
- resource limit exceeded;
- recovery required;
- quarantined pending verification.

Recovery must be explicit, bounded and auditable. Never repair an integrity failure by silently replacing content, keys or policy with defaults.

## 7. Required Stage 4 test plan

Before accepting an implementation, test:

- authenticated encryption round-trip and wrong-key rejection;
- tampered ciphertext, tag, nonce and associated data;
- object-ID/schema/purpose substitution;
- unsupported or downgraded envelope versions;
- key rotation with old-data reads and new-data writes;
- interrupted rotation and restore;
- missing, invalidated and unavailable keys;
- no plaintext fallback;
- allow/deny/default-deny cases;
- forged, expired, replayed and wrong-audience grants;
- resource/action/scope substitution;
- stale and changed policy;
- concurrent policy change between decision and enforcement;
- duplicate requests and idempotency;
- bounded resource use and safe diagnostic redaction.

Tests must identify exactly what is simulated and what is independently verified. Unit tests do not establish hardware-backed key storage, filesystem durability or platform security.

## 8. Dependency and provenance gate

For every candidate library or platform facility, record:

- exact repository, pinned release/tag and commit;
- tag/signature status and source history;
- licence and all bundled/transitive notices;
- dependency graph and native components;
- supported runtimes, APIs and ABIs;
- security advisories and applicability analysis;
- artifact hashes and publication/source correspondence;
- reproducible-build or independent-build evidence where feasible;
- provider fallback behaviour and failure semantics;
- test evidence, limitations and unresolved questions.

No dependency is selected by popularity, convenience or an earlier research mention alone.

## 9. Stage 4 exit criteria

Stage 4 is not complete until:

1. folio and arbiter contracts are independently testable;
2. their authority, encryption and execution boundaries are explicit and non-overlapping;
3. the threat model and data classification are reviewed;
4. key lifecycle and recovery semantics are documented;
5. dependency/licence/provenance decisions have evidence;
6. negative, tampering, replay, concurrency and interruption tests pass;
7. known limitations and unverified platform properties are recorded.

## 10. Immediate preparation sequence

1. Finish Stage 3 review and resolve any review findings before depending on its contracts.
2. Draft data classifications and concrete object use cases for folio.
3. Draft principal/action/resource/scope vocabulary and policy examples for arbiter.
4. Map threats to trust boundaries and test cases.
5. Compare crypto-provider and storage options only after the requirements are stable.
6. Review module dependency direction and public API compatibility.
7. Present the Stage 4 contract proposal before implementation.

**No Stage 4 code, encryption dependency, database, key store, permission engine or platform adapter is introduced by this preparation note.**
