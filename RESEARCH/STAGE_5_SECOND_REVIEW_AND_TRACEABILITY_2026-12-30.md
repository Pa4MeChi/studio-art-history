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
| Stage 1–5 residual-risk acceptance | This record and explicit user decision dated 2026-12-30 | Accepted strictly within the stated v0.1 limitations | Acceptance does not close Stage 5 or waive either independent review |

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
| Independent Stage 1 and Stage 5 human reviews | Blocking for Stage 5 exit |
| User residual-risk acceptance | Accepted on 2026-12-30 within the stated limitations; does not close Stage 5 |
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

Stage 5 remains **OPEN**. The duplicate Stage 5 PR workflow was cancelled, although the exact-code Stage 5 push workflow passed. The user accepted the documented residual risks on 2026-12-30, strictly within the stated v0.1 limitations. Independent Stage 1 and Stage 5 human security reviews remain outstanding. The requirement traceability and residual-risk record are documented here, but the risks have not been accepted. Stage 6 remains closed.

No merge to the construction base or default branch is authorised by this record.


## 9. Automated independent assessment evidence — 2026-12-30

These are independent automated assessments, not a human security audit. They provide useful partial evidence but do not satisfy the outstanding independent Stage 1 execution-boundary review.

### 9.1 OpenSSF Scorecard

The final repository-level Scorecard CLI assessment used OpenSSF Scorecard **v5.7.0**, run **52664584677**, against the public repository's default branch at commit `d66493eaf20ac6ef034b70b8e9616025004c61de`. The workflow used a read-only GitHub token, did not publish results to the Scorecard API, and preserved the JSON report as a short-lived Actions artifact.

- Aggregate score: **2.7 / 10**.
- Strong check: Vulnerabilities **10/10**, with zero existing vulnerabilities detected by this Scorecard check.
- Branch Protection: **4/10**.
- Code Review: **0/10**.
- License: **0/10**; no license file was detected on the scanned default branch.
- Security Policy: **0/10**; no security policy file was detected on the scanned default branch.
- Dependency Update Tool: **0/10**.
- SAST: **0/10**.
- Fuzzing: **0/10**.
- CII Best Practices and Contributors: **0/10**.
- Maintained: **0/10** because the repository was created within the previous 90 days.
- Packaging, CI-Tests, Dangerous-Workflow, Pinned-Dependencies, Signed-Releases and Token-Permissions were reported as not scored/not applicable for the scanned default-branch state; these are not zero scores.

Important scope distinction: the default branch was still the earlier foundation baseline and did not contain the Stage 5 candidate workflows or its security-policy file. Therefore this 2.7 score is a repository/default-branch hygiene baseline, not a score of the Stage 5 coordinator implementation. It highlights work needed on the default branch before making broad open-source maturity claims.

A separate experimental Scorecard Action run on the Stage 5 pull-request checkout (run **52663565923**) produced **6.3 / 10**, with 10/10 for token permissions, dangerous workflow patterns, pinned dependencies, binary artifacts and the vulnerability check; 4/10 for security policy; and zero for license, dependency update tooling, SAST and fuzzing. That run reported the local checkout as `file://.` with commit `unknown`, and used the experimental pull-request trigger. It is retained only as a provisional candidate-branch snapshot, not as the canonical repository score. An earlier push-trigger attempt was rejected because the Scorecard Action itself only supports the default branch; the final repository-level assessment therefore used the version-pinned Scorecard CLI.

### 9.2 GitHub CodeQL

The first full manual CodeQL attempt used CodeQL Action **v4.39.3** / CodeQL CLI **2.27.7** and the repository's Kotlin/JVM **2.5.0** compiler. Extraction stopped with an explicit compatibility diagnostic: Kotlin 2.5.0 is too recent for that CodeQL bundle, which currently supports Kotlin versions below 2.4.30. This was a scanner compatibility limitation, not a detected source vulnerability. The failed attempt produced no valid full-language analysis and must not be counted as a pass.

The workflow was then narrowed transparently to Java-only source paths, excluding the Kotlin coordinator rather than downgrading the project's compiler or pretending the Kotlin code had been scanned.

- Exact candidate commit: `022e991e8b3ccceebc24885f0cc7965f8bd05c78`.
- CodeQL push run **52664584702**: completed successfully.
- CodeQL pull-request run **52664590551**: completed successfully.
- Query suite: `security-extended`.
- Build mode: `none`, restricted to the main Java source paths in `common-types`, `chronicle`, `folio` and `arbiter`.
- SARIF confirms four Java source files were extracted and **zero CodeQL findings** were returned for that scoped analysis.
- The SARIF report was uploaded to GitHub code scanning and preserved as Actions artifact **18205083029** (five-day retention). The archived SARIF was independently inspected: four Java files were extracted and the results array contained zero findings.

The CodeQL diagnostics explicitly state that no usable Gradle/Maven build tool was found. As a result, the Java analysis used the system JDK and inferred external dependencies from Java package names instead of obtaining precise dependency information from a build. This is a source-level, buildless analysis of the four listed Java files, not a fully built dependency-aware analysis.

**Not scanned by this successful CodeQL result:** the Kotlin Stage 5 coordinator and its Kotlin source files. Kotlin 2.5.0 remains outside the supported version range of the pinned CodeQL bundle used in this run. No Android API28/29 runtime analysis was performed.

### 9.3 What the automated results establish

- Scorecard supplies an external automated assessment of repository security practices. It is not a review of the coordinator's correctness, trust model, replay design or execution boundary.
- CodeQL found no results in the four Java source files included in the successful analysis. This does not establish that the Kotlin coordinator is free of vulnerabilities.
- The Scorecard default-branch result and experimental candidate-branch snapshot have different scopes and must not be compared as if they were the same scan.
- Neither tool establishes production key custody, rollback resistance, physical durability, platform isolation, hard cancellation, Android compatibility or safe side-effecting behaviour.
- These results qualify as **partial independent automated review evidence only**. They do not replace a competent human review of Stage 1 execution-boundary assumptions, identity, trust provisioning, recovery and threat-model completeness.

## 10. Explicit residual-risk disposition

The user explicitly accepted the documented residual risks on **2026-12-30**, only for the non-deployed v0.1 research and contract-testing prototype, while keeping Stage 5 open. This is not approval for production deployment, real user-data processing, production-security claims, Android/Windows/macOS support claims, side-effecting operations or multi-process operation.

The following remain explicitly excluded from v0.1 claims:

1. Production ticket issuance, private-key custody, approval-signing custody and runtime-epoch provisioning.
2. Rollback-resistant trust state, independently anchored audit provenance and production recovery ceremonies.
3. Kotlin coordinator CodeQL coverage while Kotlin 2.5.0 remains unsupported by the selected CodeQL bundle.
4. Precise Java dependency/build analysis until a supported build-tool model is available.
5. Android API28/29, Windows and macOS runtime/security qualification.
6. Physical power-loss durability, storage exhaustion and filesystem/locking qualification.
7. OS-enforced process/filesystem isolation and network egress control.
8. Hard cancellation of blocked socket writes.
9. Production audit retention, export, deletion, privacy-preserving actor/session correlation and independent provenance.
10. Exactly-once semantics or any side-effecting operation.
11. Multi-process session sharing.

The independent Stage 1 human review remains unresolved and blocking for Stage 5 exit. Automated Scorecard and CodeQL results do not close that gate.

**User acceptance status: ACCEPTED on 2026-12-30.** The user approved the following exact statement:

> I accept the documented residual risks of the Studio Art History Stage 5 v0.1 research prototype, strictly within its stated limitations. This acceptance does not authorise production deployment, processing real user data, production-security claims, unsupported platform claims, side-effecting operations, multi-process operation or abandonment of independent security review. Stage 5 remains open until the independent Stage 1 review requirement is resolved.

The user additionally confirmed that **both Stage 1 and Stage 5 independent human reviews must eventually be performed**. The accepted risk disposition is limited to the v0.1 research prototype. It does not substitute for either independent review, authorise production use, or close Stage 5. Stage 6 remains closed pending the independent-review gate and a formal Stage 5 exit assessment.


## 11. User decision amendment: provisional research progression and Stage 6 entry — 2026-12-30

This section records the user's subsequent decision and supersedes earlier statements in this report that Stage 6 must remain closed pending independent review. It does not erase the historical gate findings or represent either independent review as completed.

### 11.1 Amended declaration

The user confirms the following disposition:

> I accept the documented residual risks of the “Studio Art History” Stage 5 v0.1 research prototype, strictly within its stated limitations. This acceptance does not authorise production deployment, processing real user data, production-security claims, unsupported platform claims, side-effecting operations or multi-process operation. It does not waive or abandon the requirement for independent security review.
>
> Stage 1 and Stage 5 remain partially open with respect to their outstanding independent human reviews and any resulting findings. For the limited purpose of maintaining the integrity, continuity and health of the research investigation, the user provisionally closes the Stage 5 research-prototype workstream for sequencing purposes and authorises commencement of Stage 6. This is a provisional administrative progression decision, not a formal Stage 1 or Stage 5 security exit approval, and it does not certify the prototype as secure or production-ready.
>
> Independent reviews of both Stage 1 and Stage 5 remain required and must eventually be performed. Findings from those reviews may require reopening earlier work, correcting implementation or documentation, and revising the Stage 6 evaluation conclusions.

### 11.2 Gate status after amendment

| Area | Status |
|---|---|
| Stage 5 v0.1 residual-risk disposition | Accepted within documented limitations |
| Stage 5 implementation contract tests | Exact-code CI evidence recorded; not a security certification |
| Stage 1 independent human review | Outstanding |
| Stage 5 independent human review | Outstanding |
| Formal Stage 1 security exit | Not granted |
| Formal Stage 5 security exit | Not granted |
| Stage 5 research sequencing disposition | Provisionally closed for progression only |
| Stage 6 research entry | Authorised by user on 2026-12-30 |
| Production deployment / real user data | Not authorised |
| Side-effecting operations / multi-process operation | Not authorised |

### 11.3 Stage 6 scope and guardrails

Stage 6 may now begin as a non-production research and evaluation stage. Its purpose is to evaluate candidate model behaviour against defined real-world art-history tasks, with explicit evidence, reproducible prompts and inputs, scoring criteria, failure analysis and human review.

Stage 6 must not:
- treat model outputs as authoritative historical facts without source verification;
- use real user personal data;
- introduce production deployment or unsupported platform claims;
- expand Stage 5's read-only operation boundary or enable side-effecting operations;
- imply that independent Stage 1 or Stage 5 review has occurred;
- silently treat model evaluation success as proof of execution-boundary security.

Stage 6 should establish a benchmark set, task taxonomy, source-grounding rules, evaluation protocol, scoring rubric, reproducibility record and error taxonomy before making comparative model claims. Candidate model or service selection must account for cost; no paid API, subscription, cloud billing or external reviewer expenditure is authorised by this Stage 6 entry decision.

### 11.4 Independent review cost and reviewer-development idea

The user has not authorised expenditure on a commercial audit. A quoted price such as ₹30,000 is not a universal or independently validated rate, and no commercial review is commissioned by this decision. The project should first pursue qualified volunteer/community peer review and transparent review requests, without assuming a response. The future idea of an Open Review Laboratory on the user's GitHub profile is retained as a separate prospective project; no repository or public request is created by this record.

The user also authorises research into the practical skills, tools, methods and equipment required to conduct rigorous independent GitHub reviews. This research must distinguish automated analysis, peer review and specialist security audits, and must not claim that the project contributors can independently certify work they helped author.

**Decision date:** 2026-12-30.  
**Decision authority:** Explicit user instruction in the project conversation.  
**Effect:** Stage 6 research may commence under the constraints above. Both independent human reviews remain outstanding.
