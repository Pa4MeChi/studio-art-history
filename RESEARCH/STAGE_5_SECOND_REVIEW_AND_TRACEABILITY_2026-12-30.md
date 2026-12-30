# Stage 5 second review and traceability record

**Review date:** 2026-12-30  
**Scope:** Public Studio Art History repository, Stage 5 coordinator, admission/session boundary, read-only adapter contract and JVM test evidence.  
**Review status:** Corrections implemented and the exact code/test commit passed the Stage 5 push workflow. The duplicate Stage 5 PR-triggered run was cancelled; Stage 5 exit is **not approved** by this record.

## 1. Findings from the first review

The first review of PR #7 identified three implementation defects or unclosed contracts requiring correction before another exit assessment:

1. The authenticated session preserved a subject identifier but not the principal kind. `OperationRequest.principalKind` was supplied separately and could differ from the kind originally authenticated at admission.
2. The coordinator discarded adapter response bytes. A successful read operation therefore had no usable result payload.
3. The v0.1 read-only intent was described in documentation, but the coordinator's operation/adapter contract did not enforce an explicit read-only declaration.

## 2. Corrections implemented

### 2.1 Principal-kind binding

- Admission-ticket canonical format and signature domain are versioned as v2; v2 rejects the previous v1 encoding without fallback.
- Signed ticket claims require an explicit `PrincipalKind` (`HUMAN`, `MODULE` or `SERVICE`), encoded with stable explicit wire codes rather than enum ordinals.
- `EphemeralSessionRegistry` copies the authenticated principal kind into the active `SessionView`.
- `SessionRequestGate` supplies the request's asserted kind to the registry.
- `validateRequest` rejects a mismatch with `WRONG_PRINCIPAL_KIND` before consuming the request sequence or reaching policy evaluation.
- The independent Arbiter principal verifier remains in the authorization path. Session binding does not replace principal verification.
- Regression tests cover a HUMAN session attempting to present as MODULE and SERVICE, and a MODULE session attempting to present as HUMAN. The v2 signed-ticket test verifies that principal kind survives signature verification.

This closes the previously identified session-to-request principal-kind substitution gap at the coordinator boundary, subject to the stated production principal-verifier and issuer limitations below.

### 2.2 Adapter result propagation

- `CoordinatorResult` now carries an optional private copy of successful adapter output.
- `output()` returns a defensive copy; callers cannot mutate the stored result.
- `toString()` reports only output length, not the returned content.
- The coordinator returns output only after output-size, deadline, cancellation and completion-audit checks pass. A completion-audit failure does not return a success payload.

### 2.3 Read-only v0.1 operation boundary

- `OperationDefinition` has an explicit read-only declaration and rejects a side-effecting definition.
- `OperationAdapter` defaults to `readOnly = false`; an adapter must explicitly declare read-only behaviour.
- The fixed HTTPS GET adapter declares itself read-only.
- Coordinator construction requires both the operation and its bound adapter to declare read-only behaviour. The adapter interface defaults to `readOnly = false`, so an unqualified adapter is rejected.
- Tests reject both a side-effecting operation definition and an adapter lacking an explicit read-only declaration.

This is an application contract over trusted registered code, not a sandbox against a malicious or dishonest adapter implementation. No side-effecting adapter is approved for v0.1.

## 3. Requirement-to-component-to-test-to-limitation traceability

| Requirement / Stage 1 principle | Component and evidence | Outcome | Remaining limitation |
|---|---|---|---|
| Structured, bounded request | `OperationRequest`; coordinator contract tests | Implemented and JVM-tested | No external wire-protocol or Android parser qualification |
| Authenticated subject and principal-kind binding | Ticket v2 codec/signer/verifier; `SessionView`; `SessionRequestGate`; admission/session tests | Implemented and JVM-tested | Production ticket issuer and production principal verifier are not wired |
| Exact policy and default-deny | Stage 4 Arbiter and coordinator authorization bridge | Implemented and JVM-tested | Policy/principal trust provisioning remains deployment responsibility |
| Approval separate from execution and bound to exact request | Signed approval statement v2 and trust-manifest verifier tests | Implemented and JVM-tested | Human consent capture and production approval signer custody are absent |
| Bounded ingress and replay state | Fixed-memory ingress buckets, single-use ticket window and sliding sequence bitmap | Implemented and JVM-tested | Process-local state; no multi-process sharing; capacity values not production-benchmarked |
| Read-only external operation boundary | Operation and adapter read-only declarations; fixed GET adapter; coordinator construction checks | Implemented and JVM-tested | Trusted code can misdeclare behaviour; no OS sandbox or enforced egress boundary |
| Bounded adapter output | Adapter result size check and defensive-copy `CoordinatorResult.output()` | Implemented and JVM-tested | No output schema/content classification beyond byte limit |
| Explicit filesystem roots and symlink/TOCTOU defence | No general filesystem or process adapter is registered | Explicitly excluded from v0.1 | Must be designed and platform-qualified before introducing such an adapter |
| Default-deny network | Fixed route, pinned HTTPS GET transport, TLS hostname verification and local TLS fixtures | Implemented at application transport-contract level | No OS egress enforcement; no public endpoint qualification; IPv6 and pin lifecycle limits remain |
| Bounded deadline/cancellation | Coordinator deadline and cooperative cancellation propagation | Implemented but unqualified | A blocked socket write cannot be forcibly pre-empted by the current contract |
| Redacted audit | Transaction start/completion events and immutable segment candidate | Implemented and JVM-tested | Actor/session provenance, retention/export, physical durability and rollback resistance remain open |
| Trust root and signer lifecycle | Canonical signed trust manifest, purpose-separated registry and rotation/revocation contracts | Implemented and JVM-tested as contracts | Production root provisioning/custody, recovery ceremony, rollback-resistant store and trusted epoch delivery absent |
| Platform enforcement | LAD evidence gate | Implemented and JVM-tested | No Android API28/29, Windows or macOS qualification |
| Stage 1 independent security review | Research and implementation records | Unresolved / blocking for Stage 5 exit | Independent review of execution boundary, identity, trust and recovery still required |
| Stage 1–5 residual-risk acceptance | This record | Documented, not accepted | User must explicitly accept or reject the residual-risk profile before Stage 5 exit |

## 4. v0.1 security boundary and excluded claims

The current candidate is a Kotlin/JVM 17 contract prototype tested on Ubuntu 24.04 with Temurin JDK 17 and Kotlin/JVM 2.5.0.

It does **not** claim:

- production admission-ticket issuance or private-key custody;
- production approval-signing or human consent-capture assurance;
- rollback-resistant trust state or independently anchored audit provenance;
- Android API28/29, Windows or macOS compatibility/security qualification;
- physical power-loss durability, flash-cache guarantees, or real ENOSPC/EDQUOT/quota qualification;
- OS-enforced filesystem, process or network isolation;
- hard cancellation of blocked socket writes;
- exactly-once semantics or safe side-effecting operations;
- production audit retention, export, deletion or capacity policy;
- multi-process session sharing.

The v0.1 operation boundary is read-only. The fixed HTTPS GET adapter remains disabled by default. The adapter's read-only declaration is a contract for trusted registered code, not a containment mechanism.

## 5. Residual risks still open

1. **Principal authority:** ticket v2 binds principal kind to the session, but a production issuer must authenticate the subject and assign the correct kind. A production Arbiter principal verifier must independently validate the subject/type pair.
2. **Trust lifecycle:** no production root or signer custody, issuer service, epoch delivery, rollback-resistant trust state or recovery ceremony exists.
3. **Session lifecycle:** sessions and replay windows are process-local and lost on restart. Multi-process sharing is unsupported. Bearer-credential transport, storage, backup exclusion and rotation require deployment-level design.
4. **Audit:** the immutable-segment protocol is a JVM candidate. Physical durability, platform directory-sync behaviour, full-storage handling, retention, export, actor/session correlation and external anchoring remain unqualified.
5. **Network and execution:** pinned HTTPS is application-level only. No OS-enforced egress, filesystem sandbox or process isolation exists. No arbitrary shell/process adapter is included.
6. **Cancellation:** cancellation is cooperative; blocked socket writes are not guaranteed to stop at deadline.
7. **Platforms and cryptography:** JCA Ed25519 is JDK reference code. Android API28/29 provider selection and runtime qualification are unresolved. Windows/macOS are unqualified.
8. **Independent review:** no independent security reviewer has yet examined the complete Stage 1 execution-boundary implementation and recovery assumptions.

## 6. Stage 5 gate recommendation

| Gate | Recommendation |
|---|---|
| Principal-kind binding | Corrected; verify exact-head CI and review |
| Adapter output propagation | Corrected; verify exact-head CI and review |
| Read-only operation enforcement | Corrected at trusted application-contract level; verify exact-head CI and review |
| Production issuer, key custody and runtime epoch delivery | Exclude from v0.1 claims; remain open for production |
| Rollback-resistant trust state | Exclude from v0.1 claims; remain open |
| Android API28/29 crypto provider | Exclude Android support claims; remain open |
| Windows/macOS qualification | Exclude platform support claims; remain open |
| Physical durability and real capacity exhaustion | Exclude physical durability claims; remain open |
| Audit retention/export and provenance | Exclude production audit claims; remain open |
| OS sandbox and network egress enforcement | Exclude those security claims; remain open |
| Hard cancellation | Exclude hard-cancellation claims; remain open |
| Independent Stage 1 review | Blocking for Stage 5 exit |
| User residual-risk acceptance | Blocking for Stage 5 exit |
| Stage 6 entry | Not approved |

## 7. Exact-code CI evidence

The corrected code and tests are at commit `a7e604f8044f599082dc580b64f063119b782552`.

- Stage 5 push workflow run **52648983870**: completed successfully.
- Stage 3 pull-request workflow run **52648986829**: completed successfully.
- Stage 4 pull-request workflow run **52648986779**: completed successfully.
- Stage 5 pull-request workflow run **52648986676**: cancelled. The Stage 5 push run above executed the same code/test commit successfully.

The Stage 5 push log confirms the pinned Kotlin compiler archive checksum, Kotlin/JVM 2.5.0, Temurin JDK 17.0.21.1, Java 17 compilation, and PASS for signed approval, trust manifest, LAD, ticket admission/session, immutable audit segments, durable ledger, pinned HTTPS transport and coordinator contract tests. The added principal-kind, read-only adapter and output-propagation regression tests ran as part of the coordinator suite. Existing deprecation warnings are from retained historical `LegacyFileReplayGuard` tests; they did not fail the run.

## 8. Review conclusion

The first three implementation findings have been addressed in the candidate and covered by targeted regression tests. The exact corrected code/test commit passed the Stage 5 push workflow. The fixes do not turn the prototype into a production-qualified security boundary.

Stage 5 remains **OPEN**. The duplicate Stage 5 PR workflow was cancelled, although the exact-code Stage 5 push workflow passed. Independent Stage 1 security review plus explicit residual-risk acceptance remain unresolved. The requirement traceability and residual-risk record are documented here, but the risks have not been accepted. Stage 6 remains closed.

No merge to the construction base or default branch is authorised by this record.
