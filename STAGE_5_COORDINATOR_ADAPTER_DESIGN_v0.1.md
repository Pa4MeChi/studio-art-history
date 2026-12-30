# Stage 5 — local coordinator and controlled adapter design v0.1

**Status (current as of 2026-12-29):** Kotlin/JVM coordinator, request-bound Ed25519 approval verification, root-signed trust-manifest/signer-registry contracts, mandatory LAD capability gate, bounded ticket/session admission, per-session sliding replay windows, transaction-only redacted audit, immutable audit segments and pinned HTTPS transport are implemented as JVM contracts. Stage 5 remains in progress: production ticket issuer/private-key custody, rollback-resistant trust state and Android crypto-provider qualification, rollback-resistant state, transaction idempotency, production audit retention/durability, hard cancellation for blocked writes, OS-level egress enforcement, and platform-specific qualification remain unresolved. The external adapter is disabled by default.  
**Repository:** `Pa4MeChi/studio-art-history`  
**Parent baseline:** `construction/art-history-foundation-v0.1`  
**Implementation branch:** `construction/stage-5-coordinator-adapter-v0.1`

## Current architecture amendment — 2026-12-29

This amendment supersedes conflicting replay and denial-audit statements in the original v0.1 design text below. The earlier sections are retained as design history.

- The old per-request `RequestReplayGuard` path is no longer used. `Arbiter` is a pure policy evaluator; it does not store request IDs or own session replay state.
- The old `FileReplayGuard` is now deprecated as `LegacyFileReplayGuard` and retained only for migration comparison and historical file-ledger tests. It must not be wired into Coordinator.
- A stateless `TicketAdmissionDesk` verifies canonical Ed25519 admission tickets through `ManifestBackedAdmissionTicketVerifier`, checks a process-lifetime runtime epoch, audience, purpose, scope, admission expiry and signed session expiry, and applies fixed-memory ingress throttling before verification. It creates no rejected-ticket records. The admission ticket's `expiresAt` is the admission deadline; `sessionExpiresAt` separately bounds the active session.
- A fresh 128-bit runtime epoch is generated per receiving-process lifetime. A trusted ticket issuer must sign tickets bound to the current epoch. Without that issuer binding, the restart-replay guarantee does not exist.
- `EphemeralSessionRegistry` owns active sessions, bounded one-time-ticket claims and fixed-size per-session sequence windows. Sessions are process-local, expire by monotonic idle/absolute time and are not persisted. Restart ends them. Multi-process routing requires sticky routing or a separately qualified shared store.
- Operation requests carry a 256-bit random bearer session credential and a positive sequence. Coordinator applies a fixed-memory ingress limiter before session lookup, checks subject/audience/purpose/scope, consumes the sequence, and only then invokes policy evaluation. Duplicate/stale sequence values fail closed. Approval statement v2 binds the sequence and SHA-256 of the session credential. Approval statement v2 binds the sequence and SHA-256 of the session credential.
- Admission-ticket format v2 includes the principal kind inside the signed canonical claims. The v2 domain separator deliberately rejects the earlier v1 ticket encoding; there is no silent legacy decoding path. `EphemeralSessionRegistry` preserves that authenticated kind, and `SessionRequestGate` compares it with the request's asserted kind before policy evaluation. A HUMAN session cannot be re-labelled MODULE or SERVICE (or vice versa) by changing the request field. Arbiter's independent principal verifier remains mandatory; session binding does not replace principal verification.
- The v0.1 operation registry rejects definitions marked as side-effecting. The coordinator returns successful bounded adapter bytes in a defensive-copy result field; result stringification reports only output length, not content. Side-effecting operations remain unavailable until idempotency and ambiguous-outcome reconciliation are implemented.
- Ticket `expiresAt` is the admission deadline; signed `sessionExpiresAt` is the maximum active-session deadline. The session manager additionally applies idle and absolute limits. The bearer credential must be protected in transit and at rest, excluded from logs and backups, and rotated/revoked by the runtime. The current API redacts it from `SessionView.toString()`; that is not a substitute for complete secret-handling controls.
- Pre-authentication, rate-limited and policy-denied requests do not create per-request durable audit entries. The current audit records describe transaction start and completion/failure after policy and approval. Bounded aggregate security counters, retention and storage-full response remain open.
- Reusing a consumed sequence is rejected. This is replay prevention, not exactly-once transaction processing. Side-effecting operations require bounded idempotency/status reconciliation for lost responses.
- LAD remains the platform/runtime capability-evidence gate. It is not the ticket issuer, ticket validator or session manager.

The current JCA Ed25519 implementation is JVM-tested only. Android platform `Signature` lists Ed25519 from API 33; API28/29 need a separately qualified provider/library before deployment. The JCA Ed25519 verifier is a JDK reference only. Android API28/29 need a separately qualified provider; pinned Tink v1.24.0 source shows a pure-Java fallback and is the leading candidate, pending artifact verification and runtime testing. The RFC 4303 sliding anti-replay bitmap is the algorithmic precedent for fixed-width per-session sequence tracking. It is not a ready-made application session protocol; The Studio supplies the ticket claims, runtime epoch, bearer session, scope checks and transaction boundary.

## 1. Purpose

Stage 5 connects the Stage 3 record contracts and Stage 4 authorization/content-protection contracts to a small local coordinator and a replaceable, tightly controlled external adapter.

The coordinator is responsible for validating and routing a structured request. It is not an unrestricted agent, shell, policy author, credential broker, or source of authority. An adapter is an instrument: it receives only the operation and bounded inputs explicitly granted to it, and cannot expand its own permissions.

## 2. Language and compatibility direction

New Stage 5 and Stage 6 implementation code is intended to be written in **Kotlin/JVM**, targeting JVM bytecode 17 for the initial portable contract baseline.

The existing Stage 3 and Stage 4 modules are Java 17 and remain unchanged in this stage. Kotlin/JVM can consume their public JVM contracts. Rewriting those modules is not implied; any migration would require a separate compatibility, API, test and provenance review.

**Initial toolchain pin:** Kotlin/JVM compiler 2.5.0, run on JDK 17 or later, producing JVM 17 bytecode. The official standalone compiler archive is `kotlin-compiler-2.5.0.zip`; the JetBrains GitHub release metadata publishes SHA-256 `eed3e0c994d7588d27f74e80c5623a97118006d78ed2c5bb756af97903815a27`. This is a vendor-published checksum, not an independently reproduced build or independently sourced checksum. The implementation workflow must download only the official release asset, verify this digest before extraction, and record the actual verification result. Kotlin 2.5.0 is the stable release at this review date; the 2.5.20 beta is not selected. The compiler requires JDK 17 or later. No unpinned compiler download or floating build plugin is acceptable. See `RESEARCH/KOTLIN_2.5.0_TOOLCHAIN_PROVENANCE.md`. GitHub Actions may run JVM-only contract tests; it must not be used to claim Android compatibility.

## 3. Trust boundaries

### 3.1 Structured request

A request must be typed and bounded. It must identify:
- a unique request ID;
- an authenticated principal reference;
- a named operation from a finite registry;
- a resource identifier and explicitly granted resource scope;
- bounded, typed arguments;
- issue time and expiry;
- the policy version/fingerprint used for evaluation;
- an approval reference when the operation requires human approval.

Requests must reject unknown fields, unsupported operation names, excessive nesting, oversized strings/collections/payloads, invalid timestamps and expired requests. Free-form text is data, never executable syntax.

### 3.2 Authorization and approval

Authorization and human approval are separate checks:
1. Validate the request and its provenance.
2. Verify the principal and trusted policy.
3. Evaluate the exact-match Stage 4 authorization rules.
4. Determine whether the operation requires explicit approval.
5. Verify an Ed25519 approval signature over a canonical statement bound to this exact request ID, principal, operation, action, resource, scope, policy reference, validity interval, complete bounded arguments and request-payload digest.
6. The receiving session manager validates and consumes the authenticated request sequence before policy evaluation.
7. Revalidate immediately before the resource boundary performs the operation.

An approval is not a general-purpose bearer capability. It cannot be transferred to a different request or reused after expiry. Missing, stale, mismatched or unverifiable approval denies execution.

### 3.3 Coordinator

The coordinator:
- validates and canonicalizes requests;
- invokes the authorization and approval ports;
- selects only a pre-registered adapter;
- applies bounded deadlines, cancellation and output limits;
- emits redacted audit events;
- returns typed results and failures.

It must not accept arbitrary executable paths, shell fragments, environment variables, filesystem roots, URLs or adapter class names from a request. It must not convert untrusted adapter output into a second operation without a new request and fresh authorization.

### 3.4 Adapter

An adapter:
- has a fixed identity and declared operation set;
- receives the minimum structured input needed for its operation;
- has no authority to alter policy, approve requests, issue credentials or select another adapter;
- must declare its filesystem and network requirements;
- returns bounded, typed output;
- treats all remote content as untrusted input.

Unknown adapters and undeclared capabilities are denied.

## 4. Process and filesystem boundary

If a later adapter must launch a local process:
- use a fixed executable allow-list and argument-vector invocation; never construct a shell command string;
- use a fixed, minimal environment allow-list;
- set an explicit working directory and explicit filesystem roots;
- reject path traversal and validate canonical resource identity;
- defend against symlink substitution and time-of-check/time-of-use races at the actual open/use boundary;
- impose wall-clock, CPU/process, memory where supported, stdout/stderr and file-size limits;
- support cancellation and terminate child processes on cancellation or deadline;
- fail closed when the declared OS isolation mechanism is unavailable or cannot be verified.

Path normalization alone is not a symlink/TOCTOU defence. A JVM permission check alone is not an OS sandbox. Platform enforcement must be declared per operating system and evidenced by tests on that platform before any security claim is made.

No general-purpose shell adapter is in scope.

## 5. Controlled external adapter

The first external adapter is disabled by default in code and has no credentials or unrestricted network access. Enabling it requires an explicit constructor opt-in and a reviewed fixed route.

Stage 5 now implements a pinned HTTPS transport for fixed GET routes. It performs no DNS lookup: each route must contain manually reviewed numeric IPv4 address pins. The transport connects directly to a pinned address, uses the route hostname for SNI and HTTPS certificate hostname verification, permits TLS 1.2/1.3, bounds concurrency, requires bounded Content-Length, and rejects redirects, transfer-encoding and compressed response bodies. It has been tested against local TLS fixtures, including successful hostname verification, hostname mismatch, redirect rejection and chunked-response rejection. No public external endpoint has been contacted.

Before enabling any remote operation, its contract must specify:
- exact HTTPS host and port allow-list;
- exact methods and path templates;
- explicit, manually reviewed numeric IPv4 address pins (the current transport performs no DNS lookup; automatic DNS refresh is intentionally unsupported);
- redirect policy (default: reject redirects);
- TLS certificate-chain and hostname validation (implemented using the JDK default trust configuration);
- request and response byte limits;
- connection and total timeouts;
- cooperative cancellation and the known limitation that a blocked socket write is not forcibly pre-empted;
- retry policy that cannot duplicate non-idempotent operations;
- credential source and minimum scope, if credentials are ever approved;
- redaction rules for headers, payloads and errors.

No request may choose its own host, proxy, redirect destination, credential, or arbitrary URL. A remote response is untrusted data and cannot authorize another operation. If any required network control cannot be enforced, the adapter remains disabled.

## 6. Audit and observability

Audit events should record request ID, operation ID, adapter ID, policy reference, decision, timestamps, bounded result classification and failure category.

Do not record secrets, authorization headers, raw credentials, private payloads, full user content or unrestricted process output. Redaction must occur before persistence. Audit write failure for a security-significant operation must follow an explicit fail-closed policy; it must not be silently ignored.

The Stage 3 `chronicle` interface remains a contract, not a durable audit store. The former per-request file replay ledger is deprecated and retained only as a migration reference. Current request replay is handled by process-local per-session sequence windows. Stage 5 includes a redacted transaction audit sink and candidate immutable audit segments with inter-process locking, forced writes, tail-truncation recovery and an unkeyed SHA-256 hash chain. These are initial JVM adapters, not yet production-qualified: power-loss behaviour, filesystem/ACL differences, backup/restore, cross-process stress and platform-specific recovery remain unverified. The hash chain detects accidental corruption or reordering but does not authenticate against a malicious writer.

## 7. Required failure behaviour

The default outcome is denial. The coordinator must deny on:
- malformed, unknown or oversized request;
- unknown adapter or operation;
- missing, invalid, expired or mismatched approval;
- unverifiable principal or policy;
- invalid session, duplicate/stale sequence or unavailable session gate;
- authorization or replay-store failure;
- unsupported platform enforcement;
- undeclared filesystem or network access;
- timeout, cancellation or output-limit violation;
- audit failure where the operation requires durable audit.

No failure may trigger plaintext fallback, policy bypass, unrestricted retry, automatic adapter substitution or implicit approval.

## 8. Stage 5 contract-test plan

Tests must cover at least:
- strict request parsing, canonicalization and size/depth limits;
- unknown operation and adapter rejection;
- exact resource/scope substitution;
- default-deny and explicit-deny precedence;
- approval binding, expiry, mismatch and replay;
- runtime-epoch mismatch/restart behaviour, one-time ticket replay, session expiry/revocation, sequence-window replay/out-of-order/stale/forward-jump behaviour, and fixed-memory ingress under high-cardinality input;
- redacted file-audit persistence and audit-record validation;
- policy/principal/replay verifier exceptions;
- adapter capability declaration and allow-list enforcement;
- cancellation and deadline propagation;
- bounded output and redaction;
- process argv separation from shell interpretation;
- fixed environment and working-directory rules;
- path traversal, symlink substitution and TOCTOU handling at the platform adapter;
- pinned IP allow-list, TLS hostname binding, redirects, forbidden transfer encodings and response limits;
- fail-closed behaviour when enforcement or audit is unavailable.

Pure JVM tests can validate contracts and local TLS transport behaviour. They cannot establish firewall enforcement, protection from unrelated application network calls, real endpoint ownership, long-term pin maintenance, kernel sandboxing or platform-specific network isolation. The current public-address filter is IPv4-only; IPv6 remains disabled. Those claims require platform-specific test evidence.

## 9. Explicit non-goals

This stage does not:
- build a general autonomous agent;
- enable arbitrary shell or arbitrary URL access;
- store or distribute credentials;
- qualify a production durability boundary for the file-backed replay/audit adapters, including crash/power-loss, backup/restore, permissions, retention and rotation;
- claim cross-platform sandbox equivalence;
- add a hosted service, account system, analytics or telemetry;
- download or embed model weights;
- make any private-repository integration statement.

## 10. Platform capability negotiation and LAD

The coordinator now requires an ExecutionCapabilityGate before authorization and adapter dispatch. The current implementation is the Liaison & Assurance Desk (LAD). Each operation declares required capability identifiers; LAD evaluates them against evidence scoped to the exact receiving platform, runtime and (where applicable) Android API-level interval.

Only fresh evidence marked DEVICE_OR_PLATFORM_TEST may be represented as VERIFIED. Official documentation and implementation declarations may inform research, but they cannot by themselves establish that a receiving platform enforces a restriction. Missing, stale, unavailable, rejected, future-dated or mismatched evidence denies dispatch. Test fixtures are explicitly test-only; no API 28 or API 29 device capability is presently certified.

LAD is a capability assurance and negotiation authority, not a JDK, compiler, desugaring engine, Android runtime or OS sandbox. It decides whether a receiving environment has adequate evidence for the requested operation. Platform adapters and compatibility mechanisms must still provide the capability being assessed.

## 11. Acceptance gate

Stage 5 is complete only when:
1. the Kotlin toolchain is pinned and its provenance recorded;
2. the coordinator and adapter contracts are independently implemented and reviewed;
3. approval signatures are bound to the exact request; root-signed trust manifests, signer records, canonical encoding, registry acceptance and rollback-state contracts are implemented and tested; production trust-root provisioning/custody, root recovery/rotation, signer identity lifecycle and a qualified rollback-resistant state store are verified;
4. LAD is mandatory before coordinator dispatch and its platform capability evidence is current, scoped and independently qualified for every claimed target platform;
5. session replay semantics, restart/process topology and transaction idempotency are documented; redacted audit persistence has an accepted durability/recovery boundary; cross-process tests, permissions and torn-tail recovery pass; immutable segment publication is reviewed; retention and deletion remain separate explicit policy decisions;
6. the external adapter is deny-by-default, uses reviewed fixed routes and cannot escape its enforced network boundary;
7. cancellation/deadline behaviour is bounded, including blocked I/O and resource exhaustion;
8. contract and integration tests pass on the reviewed commit;
9. the implementation is reviewed against every applicable Stage 1 execution-boundary principle;
10. unsupported platform controls and residual risks are plainly documented.

A local process adapter is not required unless a Stage 5 operation genuinely needs to launch a process. If introduced later, argv separation, fixed environment, explicit filesystem roots, symlink/TOCTOU defence and OS sandboxing become mandatory acceptance requirements.

A passing JVM test suite is evidence for the tested JVM contracts only, not proof of production security.
