# Stage 3 thread handoff and decision record

**Prepared:** 2026-12-28  
**Repository:** `Pa4MeChi/studio-art-history`  
**Scope:** This is a repository-specific continuity record, not a verbatim transcript of a chat conversation. It preserves the decisions and technical progress relevant to this public repository only.

## Working boundary

- Public discussion and public records must stay limited to this repository when it is the repository directly under discussion.
- Do not include unrelated private repositories, their contents, connections, or future plans in this repository.
- Treat privacy, security, provenance and safety as engineering requirements, not presentation claims.
- Do not claim a check passed unless its evidence identifies the tested revision and method.
- No merge, release, or change to the default branch is recorded by this handoff.

## Stage 3 objective

Build independently testable `common-types` and `chronicle` modules as a small, platform-neutral contract foundation.

## Decisions retained

1. Java 17 and JDK-only APIs are a provisional portable JVM baseline for this first slice, not a final cross-platform language decision.
2. No database, persistence backend, cryptographic provider, JSON/serialization framework, network service, or third-party dependency has been selected or added.
3. `common-types` provides opaque identifiers, schema versions, content digests, provenance metadata, versioned records, a clock boundary, typed errors and a codec interface.
4. `chronicle` defines immutable event envelopes, append/idempotency contracts, atomic batches, ordered reads and checkpoint-based recovery.
5. Event SHA-256 is an unkeyed content fingerprint. It is not authentication, a signature, encryption, or proof of publisher identity.
6. The deterministic event digest input is versioned for the current contract tests only. It is not a frozen wire/interchange format.
7. The in-memory journal is a test fixture only. It is not production storage and does not demonstrate crash durability, fsync behaviour, filesystem atomicity, cross-process concurrency, or resistance to storage tampering.
8. Checkpoint stream/head-digest comparison detects inconsistency relative to the journal being examined. It does not authenticate a checkpoint or protect against an attacker who can rewrite both the journal and checkpoint.
9. Production adapters may report a write as committed only after their documented durability boundary.
10. Keep Android compatibility testing out of GitHub Actions. The current workflow is JVM-only contract testing.

## Work completed

- Added `modules/common-types` and `modules/chronicle`.
- Added independent JDK 17 compilation and contract-test script: `scripts/test-stage3.sh`.
- Added JVM-only GitHub Actions workflow: `.github/workflows/stage3-contracts.yml`.
- Pinned `actions/checkout` to commit `11bd71901bbe5b1630ceea73d27597364c9af683` (v4.2.2).
- Corrected digest algorithm-name normalization so case-normalized names are used consistently for JDK lookup.
- Expanded Chronicle tests to cover event-ID conflicts, exact duplicate events within one batch, independent streams in a batch, checkpoint tampering/inconsistency, and invalid batch-result failure details.
- Added validation for non-negative failure indexes and non-blank, bounded failure reasons in rejected batch results.
- Clarified the checkpoint trust boundary in the design note.

## Evidence

Earlier baseline on commit `74f0481cfb3f676f0d7a81bea5147757197e68d3` passed both push and pull-request JVM workflows:
- Push run: `52180976236`
- Pull-request run: `52180985286`
- Compiler reported: `javac 17.0.21.1`
- Both module contract test programs reported PASS.

After the additional code/test changes through revision `83b1006f3a62414f9f8ad8b29f5f7f8c0c8e9650`, push workflow run `52211728651` completed all job steps successfully. The downloaded job log independently confirms checkout of that exact revision, JDK 17.0.21.1, and the exact output lines `common-types contract tests: PASS` and `chronicle contract tests: PASS`.

A further Chronicle validation guard and corresponding tests were added in code/test revision `4af0ea0c981cedb4f341cf998299d5fe2519b34a`. No workflow result for that later code/test revision was returned during this handoff. Therefore those additional tests are present but are not yet claimed as CI-passed. The latest branch head at handoff is `c0663f671b4f4eb246ca8be5e33ed2e15aa528c6`; changes after `4af0...` are documentation-only.

The documentation-only clarification commit followed that test run. It does not change executable code, but the latest branch head should still be checked for a corresponding workflow result before Stage 3 is declared closed.

## Pull request and branch status at handoff

- Construction branch: `construction/stage-3-common-types-chronicle-v0.1`
- Draft PR: [#2 — Stage 3: common-types and chronicle contract foundation](https://github.com/Pa4MeChi/studio-art-history/pull/2)
- PR base: `construction/art-history-foundation-v0.1`
- PR remains draft and unmerged.
- Default branch is not the target of this work.
- Latest known branch head at handoff: `c0663f671b4f4eb246ca8be5e33ed2e15aa528c6`.

## Remaining Stage 3 review gates

1. Obtain a CI run or equivalent reproducible execution for code/test revision `4af0ea0c981cedb4f341cf998299d5fe2519b34a`; do not treat the earlier `83b1006...` run as testing later code.
2. Review contract edge cases and public API shape, including validation, cross-stream batches, duplicate semantics and checkpoint limitations.
3. Confirm the Java 17/JDK-only choice remains appropriate before downstream modules depend on it.
4. Decide whether nested contract types remain adequate or whether real consumers justify top-level types.
5. Define production journal crash/durability semantics before selecting any storage backend.
6. Keep the PR draft until review is complete. Do not merge without the required explicit approval.

## Stage 4 preparation boundary

Stage 4 is planned to introduce `folio` and `arbiter`, with explicit encryption and permission boundaries. A preparation-only design note is now on the separate branch `research/stage-4-folio-arbiter-prep-v0.1`; it is not part of this Stage 3 PR. The note defines requirements and questions only. No Stage 4 implementation has begun. Do not select or add an encryption dependency merely because it was investigated earlier. Do not begin Stage 4 implementation until Stage 3 review is complete and its boundary is recorded.

---
This handoff records the evidence and limits known at preparation time. It is not a security certification or a claim that the modules are production-ready.
