# Stage 5 implementation checkpoint — 2026-12-28

**Repository:** `Pa4MeChi/studio-art-history`  
**Branch:** `construction/stage-5-coordinator-adapter-v0.1`  
**Pull request:** #7, draft, not merged  
**Verified code commit:** `ddef2bbf2dcc432d2450264478519c6185901a61`  
**CI run:** 52224804312 — success  
**Workflow:** Stage 5 Kotlin coordinator contracts  
**Runner:** Ubuntu 24.04, Temurin JDK 17.0.21.1, `javac 17.0.21.1`, Kotlin/JVM 2.5.0

## Evidence

The workflow:
1. Downloaded the official Kotlin 2.5.0 compiler archive.
2. Verified the archive against the pinned SHA-256; log result: `kotlin-compiler-2.5.0.zip: OK`.
3. Compiled and ran Stage 3 and Stage 4 JVM contracts.
4. Compiled Kotlin/JVM 17 coordinator sources against the existing Java contracts.
5. Ran the Stage 5 coordinator contract tests.

Observed test output:
- common-types contract tests: PASS
- chronicle contract tests: PASS
- folio contract tests: PASS
- arbiter contract tests: PASS
- coordinator contract tests: PASS

The workflow runs only JVM contract tests. It does not test Android compatibility, OS process isolation, filesystem race resistance, DNS binding, TLS configuration, firewall enforcement or production storage.

## Development failures and corrections

Two later development runs exposed real defects:
- A deadline API mismatch between the coordinator and external adapter.
- A Kotlin data-class constructor rule violated by the defensive scope-set property.

Both were corrected, and the final recorded run above passed on the resulting source commit. These failures remain part of the engineering history rather than being omitted.

## What the implementation now covers

- Typed, bounded request objects with defensive payload copying.
- Operation registry binds each operation to one adapter, one action, one resource type and an explicit set of allowed scopes.
- Authorization bridge invokes the Stage 4 Arbiter evaluator.
- Replay guard is required through the Arbiter port.
- Approval is separately verified and required for configured operations.
- Adapter selection is fixed by registry, not supplied by request data.
- Pre-execution audit failure denies dispatch; completion-audit failure is reported distinctly to prevent automatic retry.
- Caller-supplied cancellation token is propagated cooperatively.
- Fixed HTTPS route model has no request-controlled host, path, method, proxy, redirect or credentials.
- Request, response and deadline bounds are applied at the contract layer.

## Remaining Stage 5 work

This is not production-ready and Stage 5 is not complete. Still absent:
- a cryptographic approval verifier and trusted approval key/root lifecycle;
- a durable replay guard and durable audit sink;
- a production egress transport enforcing TLS, DNS/address binding, public-address restrictions, redirect rejection, cancellation and byte/time limits;
- a local process adapter, OS sandbox and filesystem enforcement;
- hard cancellation/pre-emption and process termination;
- platform-specific enforcement evidence and independent security review.

The external adapter must remain unavailable until its transport and egress controls are implemented and verified. A contract port and a passing fake-transport test do not prove network security.

## Repository boundary

PR #7 remains a draft against `construction/art-history-foundation-v0.1`. No merge to the default branch is part of this checkpoint. No Android compatibility test was run.

## Follow-on verification — Ed25519 approval binding

A second implementation slice added `SignedApprovalVerifier` and `ApprovalStatementCodec`:
- Ed25519 signatures are verified against an explicitly supplied trusted public-key map.
- The signed canonical statement binds request ID, principal and principal kind, operation, action, resource and type, scope, request validity interval, policy reference, the complete bounded argument map and SHA-256 digest of the request payload.
- The signature covers a domain-separated encoding that includes the key ID, preventing key-ID substitution.
- Payload decoding is bounded, length-prefixed, rejects trailing bytes and checks canonical re-encoding.
- Tests cover valid approval, wrong policy, argument substitution, payload substitution, expiry, signature tampering, unknown key, malformed reference and defensive copying.

**CI run:** 52226741495 — success  
**Job:** `stage5-kotlin-contracts`  
**Compiler:** Kotlin/JVM 2.5.0 on Temurin JDK 17.0.21.1  
**Archive check:** `kotlin-compiler-2.5.0.zip: OK`

Observed output:
- common-types contract tests: PASS
- chronicle contract tests: PASS
- folio contract tests: PASS
- arbiter contract tests: PASS
- signed approval verifier contract tests: PASS
- coordinator contract tests: PASS

The same PR run also passed the uniquely named Stage 3 and Stage 4 regression jobs: `stage3-contracts` and `stage4-security-contracts`.

### Approval verifier limitations

The verifier is a real Ed25519 signature-checking implementation, but it is not yet a complete approval system. The trusted key map is supplied by its caller. Production trust-root provisioning, secure storage, key rotation and revocation, signer authentication, user-consent capture, and an approval issuance workflow remain unimplemented. Do not treat a reference string as approval unless it verifies against the production trust root.

## Follow-on implementation — file-backed replay and audit

Added `DurableLedger.kt`:
- File-backed replay guard implementing the Stage 4 Arbiter replay port.
- Exclusive file locking plus an in-process lock to serialize concurrent writers.
- Length-bounded append-only records with a domain-separated SHA-256 hash chain.
- Forced writes before a replay claim returns success.
- Recovery truncates only an incomplete final frame; malformed complete frames or digest-chain mismatches fail closed.
- Expired replay records are compacted while holding the same lock.
- File-backed audit sink stores only bounded request/operation/adapter/policy references, phase, outcome and timestamp. It rejects unexpected fields and does not persist request payloads or credentials.
- POSIX owner-only permissions are applied where supported; deployment must provide suitable ACLs on other platforms.

Tests cover restart persistence, concurrent claims, expired-ID reuse after expiry, torn-tail recovery, full-frame corruption rejection, and audit-record validation.

**Important limits:** this is initial JVM implementation evidence, not proof of crash/power-loss durability or cross-platform filesystem security. The parent directory must be pre-provisioned and trusted. The hash chain is unkeyed and therefore detects accidental corruption/reordering, not a malicious writer able to rewrite the ledger. The audit file is bounded at 16 MiB and has no archival/rotation workflow; on capacity exhaustion it fails closed. Cross-process stress, permission checks, backup/restore and platform-specific recovery remain to be tested.

## Durable replay and audit verification

**CI run:** 52227287913 — success  
**Verified source commit:** `c14e016cec40b422ae9a853f38d61639e5f8d273`  
**Check names:** `stage3-contracts`, `stage4-security-contracts`, `stage5-kotlin-contracts` — all successful.

The Stage 5 output includes:
- signed approval verifier contract tests: PASS
- durable ledger contract tests: PASS
- coordinator contract tests: PASS

The durable-ledger test suite verified:
1. A request ID remains claimed when a new guard instance opens the same ledger.
2. Twelve concurrent JVM callers using separate guard instances produce exactly one successful claim.
3. An incomplete trailing frame is truncated during recovery and a subsequent claim succeeds.
4. An expired request ID can be reused after expiry, with expired entries compacted.
5. A corrupted complete record is rejected rather than silently repaired.
6. Audit events persist, while malformed identifier fields are rejected.

A preceding CI attempt failed at compilation because the Kotlin `withLock` extension import was missing. That defect was corrected; the final run above passed. The failure is retained in the engineering history.

## Audit lifecycle and pinned HTTPS verification

The coordinator now records typed denial events for invalid requests, unknown operations/adapters, action/scope/resource mismatches, failed authorization and failed approval. It also records cancellation/deadline outcomes after the pre-execution audit event. Audit events contain no free-form request payloads or credentials.

The pinned HTTPS transport was verified by a local TLS fixture. The latest run included successful connection/response, encoded query, redirect rejection, transfer-encoding rejection, hostname-mismatch rejection, reserved/private address rejection, unapproved-query rejection, expired-deadline rejection and pre-cancelled request rejection.

**CI run:** 52228154518 — success  
**Verified source commit:** `ac6d126a4b34feb68ce9daec88d348b278eb2655`  
**Stage 5 job:** `stage5-kotlin-contracts` — PASS  
**Stage 3 regression:** `stage3-contracts` — PASS  
**Stage 4 regression:** `stage4-security-contracts` — PASS

No real public external endpoint was contacted. The production external adapter remains disabled pending operational route review and hard cancellation for blocked socket writes.

## Follow-on hardening — immutable capability inputs and denial audit

Request argument maps, operation scope sets, route query-key/address-pin sets and the external adapter route registry are now defensively copied into unmodifiable collections. This prevents callers from mutating authorization or route constraints after construction.

The coordinator also emits bounded, typed denial audit events for invalid requests, unknown operations/adapters, action/scope/resource mismatches, authorization failures and approval failures. Audit records remain payload-free and credential-free.

Contract tests now assert that request/operation/route collections cannot be mutated through casts to mutable collection interfaces.

**CI run:** 52228415764 — success  
**Verified source commit:** `8f416311d068632f467f37103934d908f00f567f`  
**Stage 5:** `stage5-kotlin-contracts` — PASS  
**Stage 3:** `stage3-contracts` — PASS  
**Stage 4:** `stage4-security-contracts` — PASS

The Stage 5 suite includes signed-approval verification, durable replay/audit, local TLS transport integration and coordinator contracts.

## Explicit external-adapter disablement

The controlled external adapter now has an explicit `enabled = false` default. Dispatch fails before the transport is called unless the composition root deliberately opts in. The contract suite verifies the default-disabled behaviour and confirms that the transport receives no call.

**CI run:** 52228584969 — success  
**Verified source commit:** `c759f362d4ed3f1ff5b451ddfbf3b5968abc2b60`  
**Stage 5:** `stage5-kotlin-contracts` — PASS  
**Stage 4 regression:** `stage4-security-contracts` — PASS

No production route has been configured or enabled.

## Current review checkpoint — Stage 5 contracts and documentation

The latest reviewed PR head includes the expanded Stage 5 completion gate, explicit default-disabled adapter invariant, provenance policy, README identity assets and ruleset recommendation.

**PR head:** `921c35e6790f55824054e17448e6e989fcbbc7aa`  
**CI run:** 52228906359 — success  
**Stage 5:** `stage5-kotlin-contracts` — PASS  
**Stage 3:** `stage3-contracts` — PASS  
**Stage 4:** `stage4-security-contracts` — PASS

The Stage 5 test output confirms Kotlin compiler archive checksum verification and PASS results for common-types, chronicle, folio, arbiter, signed approval verifier, durable ledger, pinned HTTPS transport and coordinator contracts.

Stage 5 remains incomplete. The remaining security-critical work is trusted approval-key provisioning and signer lifecycle, production qualification of replay/audit durability, hard cancellation for blocked I/O, OS-enforced egress restrictions, and platform-specific verification. The external adapter remains disabled by default and no public endpoint has been contacted.

## Latest documentation-head regression run

The latest checkpoint commit `09c701a3fe956fd2721d2a77a946cdb4647b5ed4` passed CI run `52229019183`:
- `stage5-kotlin-contracts`: success
- `stage3-contracts`: success
- `stage4-security-contracts`: success

The Stage 5 log again verified the pinned Kotlin compiler archive and passed all coordinator, approval, durable-ledger and local TLS transport contract tests.

Clarification: “No public external endpoint was contacted” refers to the controlled art-history data adapter. The CI workflow did retrieve the pinned Kotlin compiler release archive from the official JetBrains GitHub release to compile and test the repository.


## Trust-root and signer-registry implementation slice

Implemented in the Stage 5 feature branch after the earlier checkpoint:

- Canonical, bounded, length-prefixed trust-manifest encoding with a domain separator.
- Root Ed25519 signature verification against an explicitly pinned root key identifier and public key.
- Strict manifest decoding, canonical re-encoding checks, signer-ID uniqueness/order, algorithm/purpose allow-lists, validity intervals and bounded signer records.
- Root-signed signer addition and revocation records, with generation and predecessor-digest checks.
- TrustStateStore compare-and-set contract and explicit rollback capability declaration.
- InMemoryTrustStateStore is marked UNQUALIFIED and test-only. The default registry acceptance path rejects it when rollback resistance is required.
- ManifestBackedApprovalVerifier resolves approval keys only from an accepted verified registry.
- Contract tests cover valid signature, invalid root, tampering, canonical/trailing bytes, duplicate signer IDs, generation rollback, predecessor binding, signer rotation/revocation, expiry and fail-closed rollback capability.

Important limits: no production TrustStateStore exists; no rollback-resistant storage is claimed. No production root or approval private key was generated. Root custody, root rotation/recovery, signer identity provisioning, trusted time, human consent capture and a production signing workflow remain open. The JVM tests use ephemeral test keys only.

## LAD platform capability gate

Implemented and wired as a mandatory Coordinator dependency before authorization and adapter dispatch:

- OperationDefinition declares a non-empty set of required capability identifiers.
- LiaisonAssuranceDesk evaluates fresh evidence scoped to platform ID, runtime ID and optional API-level interval.
- Only device/platform test evidence can be marked VERIFIED; official documentation and implementation declarations cannot be used as proof of enforcement.
- Missing, stale, unavailable, rejected, future-dated or mismatched evidence denies dispatch.
- Contract tests distinguish Android API 28 and API 29 profiles, exact runtime matching, stale evidence, unavailable evidence and missing capabilities.
- Coordinator tests confirm a capability denial prevents adapter dispatch.

Important limits: all capability evidence in current tests is synthetic test fixture data. No Android API 28/29 device test, Redmi test, desugaring qualification or Android Keystore capability has been performed. LAD is the assurance/negotiation gate, not the compiler or compatibility implementation. No platform is certified by these tests.

## Kotlin toolchain provenance clarification

The workflow's pinned Kotlin 2.5.0 archive SHA-256 check is a comparison against the release publisher's stated digest. CI previously passed that check and ran the compiler. The earlier provenance note incorrectly said the archive had not been downloaded or checked. It has been corrected to distinguish vendor-digest verification from independent acquisition, archive notice inspection, source-to-binary correspondence and reproducible-build verification, which remain open.

The trust-manifest and LAD code changes require a fresh Stage 3/4/5 CI run on the exact current PR head. Prior green runs do not automatically qualify later commits.


## Latest Stage 5 trust-registry and LAD CI qualification checkpoint

**Reviewed PR head:** `34d289b1293d3c4fd8e29cbd0607855face31599`  
**PR:** #7, still draft/open/unmerged; base remains `construction/art-history-foundation-v0.1`.  
**Stage 5 push run:** #177 (`52337482196`) — success.  
**Stage 5 pull-request run:** #178 (`52337484013`) — success.  
**Stage 3 regression:** #123 (`52337484166`) — success.  
**Stage 4 regression:** #108 (`52337484044`) — success.

Stage 5 job environment:
- Ubuntu 24.04
- Temurin JDK 17.0.21.1
- Kotlin/JVM 2.5.0
- Compiler archive vendor SHA-256 check: `kotlin-compiler-2.5.0.zip: OK`

Observed output:
- common-types contract tests: PASS
- chronicle contract tests: PASS
- folio contract tests: PASS
- arbiter contract tests: PASS
- signed approval verifier contract tests: PASS
- trust manifest and signer registry contract tests: PASS
- LAD platform capability negotiation contract tests: PASS
- durable ledger contract tests: PASS
- pinned HTTPS transport contract tests: PASS
- coordinator contract tests: PASS

The test run is JVM-only. LAD API 28/API 29 fixtures are synthetic and do not certify Android devices. The in-memory trust-state store remains UNQUALIFIED and test-only. No production root/private key was generated. Stage 5 remains incomplete for the production and platform gates listed in the PR body and Stage 5 design.


## Durable ledger hardening — cross-process, recovery and permissions

A new engineering slice has been added:

- Ledger and lock files are created with owner-read/owner-write POSIX attributes at creation time where supported, then permissions are read back and checked.
- Final file components must be regular files; opening uses `NOFOLLOW_LINKS`. Parent path components are checked for symlinks and the parent directory remains a trusted deployment precondition.
- Replay expiry compaction by in-place truncate/rewrite has been removed. Expired entries are ignored but retained. The bounded file fails closed at capacity rather than risking loss of replay history during a crash in destructive compaction.
- The contract suite now launches eight independent JVM processes against the same replay ledger and request ID; exactly one should claim successfully.
- Recovery tests exercise several incomplete final-frame boundaries while requiring the preceding complete record to survive.
- POSIX tests verify owner-only permissions on both ledger and lock files; symlink tests cover final-component and parent-directory symlink rejection where supported.

A separate design document, `RESEARCH/DURABLE_LEDGER_CROSS_PROCESS_RECOVERY_AND_AUDIT_ROTATION_DESIGN_v0.1.md`, records the test scope, current durability limits, and a proposed non-destructive immutable-segment audit rotation protocol. Rotation is not implemented. No retention period, automatic deletion, archive destination or permanent-history policy has been selected.

**Still unqualified:** hardware power-loss durability, directory-entry persistence, filesystem-full/quota behaviour, non-POSIX ACLs, backup/restore, cross-platform file locking, malicious parent-directory replacement, hard-link attacks and production segment recovery. The design explicitly prohibits copy-then-delete or truncate-in-place as a rotation fallback.

The new code and tests require fresh Stage 3/4/5 CI on the exact resulting PR head. No production retention policy or destructive rotation operation has been introduced.


## Cross-process ledger and recovery test result

**Tested PR head:** `14581538ebab17dee52f468723e0daaad711ae4a`  
**Stage 5 push run:** #194 (`52347849109`) — success.  
**Stage 5 pull-request run:** #195 (`52347857226`) — success.  
**Stage 3 regression:** #131 (`52347857172`) — success.  
**Stage 4 regression:** #116 (`52347857148`) — success.

The Stage 5 logs show:
- Kotlin compiler 2.5.0, Temurin JDK 17.0.21.1; pinned vendor SHA-256 check passed.
- common-types: PASS
- chronicle: PASS
- folio: PASS
- arbiter: PASS
- signed approval verifier: PASS
- trust manifest and signer registry: PASS
- LAD: PASS
- durable ledger: PASS
- pinned HTTPS transport: PASS
- coordinator: PASS

The durable-ledger test now includes eight independent JVM contenders on the CI runner's local filesystem, with exactly one accepted replay claim; multiple incomplete-frame truncation boundaries; complete-frame corruption rejection; POSIX owner-only mode checks for data and lock files; and final-component/parent-directory symlink rejection where supported.

This is evidence for cooperating local JVM processes and the tested Ubuntu runner filesystem only. It is not evidence of power-loss durability, directory-entry persistence, Windows ACLs, Android storage semantics, network filesystems or malicious same-UID resistance.

The prior in-place replay compaction was removed. Expired entries are ignored but retained, and the bounded ledger fails closed at capacity. Audit rotation remains unimplemented; its non-destructive immutable-segment protocol is documented separately. No retention/deletion period or archive destination has been selected.


## Non-POSIX ACL fail-closed contract

The ledger now exposes `LedgerPermissionVerifier` for non-POSIX deployments. If the filesystem does not support POSIX permissions, the replay/audit adapter refuses to open the ledger unless the composition root supplies a verifier that confirms owner-only ACLs for the specific file. No Windows ACL verifier is currently implemented or qualified. This avoids silently treating an unverified default ACL as secure.


## Final regression result for the non-POSIX ACL gate

**Tested source head:** `8c093fa63964dcc75ecf5d0e7f644e2f469bb7ef`  
**Stage 5 pull-request run:** #205 (`52348444443`) — success.  
**Stage 4 regression:** #120 (`52348444424`) — success.  
**Stage 3 regression:** #135 (`52348444371`) — success.

The Stage 5 log confirms Kotlin 2.5.0/JDK 17.0.21.1, vendor SHA-256 check success, and PASS for all contract suites including durable ledger. The current head therefore compiles and passes the JVM regression suite with the new non-POSIX ACL fail-closed contract.

This does not qualify a non-POSIX verifier: none is implemented. It means a non-POSIX deployment cannot open the ledger through this adapter unless a separately supplied verifier approves the file ACL. Windows ACL implementation and testing remain open.


## Filesystem durability investigation and immutable audit segments — 2026-12-29

### Source-level findings

- Linux `fsync(2)` explicitly distinguishes file-content/metadata synchronization from persistence of the containing directory entry. The directory must also be synchronized after namespace changes. The Stage 5 candidate now uses a JDK directory `FileChannel.force(true)` adapter and fails closed if the provider cannot perform it.
- Microsoft documents `FlushFileBuffers` for file handles, but a supported, portable ordinary-user directory-handle flush sequence is not established by the reviewed Win32 API contract. No Windows ACL or directory-sync adapter is claimed.
- Android internal app-specific storage is protected from other apps under the normal app sandbox and encrypted on API29+, but this does not protect against same-UID compromise, root, or privileged actors. Auto Backup includes most app data by default unless configured; `noBackupFilesDir` is excluded. A future Android integration must keep replay/trust anti-rollback state outside ordinary backup and quarantine restored state unless independently reconciled.
- A complete earlier snapshot of a valid unkeyed hash chain is indistinguishable from the latest local state. Detecting stale-snapshot restore requires a separate freshness/rollback anchor.
- A process with the same user privileges can rewrite owner-only files and recompute an unkeyed hash chain. Same-principal malicious modification is not resisted by file permissions or the current digest chain; a separate security principal or independent protected anchor is required.

### Implemented candidate

New source: `modules/coordinator/src/main/kotlin/org/studio/coordinator/ImmutableAuditSegments.kt`.

- `DirectorySync` abstraction and JDK `FileChannelDirectorySync` adapter.
- Stable lock file, JVM-local lock plus OS file lock, owner-only POSIX file creation/readback, and non-POSIX fail-closed ACL verifier port.
- One redacted audit event per immutable sealed segment. Each segment binds sequence, unique ID, predecessor digest, bounded payload and a domain-separated SHA-256 digest.
- Publication order: create private temporary sibling, write, force file, atomic rename only, sync parent directory, then acknowledge.
- No copy/delete or non-atomic fallback. No segment overwrite or automatic deletion.
- Complete forced pending segment is validated and promoted on recovery. Incomplete or ambiguous pending state is preserved and fails closed.
- Retry with the same segment ID and identical payload is idempotent; reuse of an ID with different content is rejected.
- The audit adapter derives its idempotency ID from canonical redacted event bytes.

One file per event is deliberately conservative but may have high inode and directory-metadata overhead. Do not select batching or retention until actual device/filesystem growth is measured.

### Deterministic fault-injection tests added

New test source: `modules/coordinator/src/test/kotlin/org/studio/coordinator/ImmutableAuditSegmentContractTest.kt`, invoked by the Stage 5 durable-ledger suite.

Coverage includes:
- normal multi-segment append/read and idempotent retry;
- interruption after temporary-file creation: incomplete pending file is preserved and recovery fails closed;
- interruption after file force: complete pending segment is promoted and directory-synced on recovery;
- interruption after atomic rename: published segment is recovered;
- injected write failure analogous to ENOSPC/EIO: ambiguous temp file is preserved and recovery fails closed;
- injected directory-sync failure: append reports an uncertain result and restart validates visible state;
- segment digest tampering: recovery rejects the altered segment.

These are software fault injections, not actual quota exhaustion, kernel crash, controller-cache loss or physical power removal. The JDK directory-force call has been independently smoke-tested in the current Linux container; that is not a repository CI result or a filesystem qualification.

### Evidence still not established

- No GitHub Actions run has yet been observed for the new head. The prior green Stage 3/4/5 runs apply only to their exact earlier source head.
- No physical hardware power-loss test.
- No ext4/XFS/Btrfs/F2FS/overlayfs/removable/network filesystem matrix.
- No actual filesystem-full or quota-limited-volume test.
- No Windows ACL verifier, Windows directory-sync adapter, NTFS/ReFS test or Windows cross-process lock qualification.
- No Android API28/API29 device test, Redmi test, F2FS/ext4 device identification, Android directory-sync test, backup/restore test or Keystore lifecycle test.
- No independent anti-rollback anchor for stale-snapshot detection.
- No protection against a malicious same-user/same-UID process rewriting the segment set.
- No production audit retention, archive or deletion policy.

Stage 5 remains incomplete. Do not claim that the user-requested hardware and cross-platform proof requirements have been demonstrated. Do not start Stage 6.


### First segment CI failure and test-harness correction

- Stage 3 PR run #150 (`52360240769`) passed on the then-current PR merge tree.
- Stage 4 PR run #135 (`52360240942`) passed on the then-current PR merge tree.
- Stage 5 PR run #235 (`52360240791`) failed in `ImmutableAuditSegmentContractTest.kt:99`. The injected directory-sync failure was configured to fail every directory sync, including the initial stable-lock directory sync performed before the intended post-rename fault boundary. The production fail-closed behaviour was correct; the test injected the fault too early.
- Corrected in commit `0a1917d38d4473be7238a8feca18ecb171327efb`: the test now allows initial directory sync and injects failure specifically on the post-rename directory-sync call. A fresh exact-head Stage 3/4/5 regression run is still required. Do not treat the failed run as a pass.


## Immutable audit segment implementation — exact-head regression result

**PR #7 source head:** `014c206d1f4be88910e3be5894db90cca9fe6cf6`  
**PR state:** open, draft, unmerged; base remains `construction/art-history-foundation-v0.1`.  
**Stage 5 push run:** #266 (`52361383302`) — success.  
**Stage 5 pull-request run:** #267 (`52361391032`) — success.  
**Stage 3 regression:** #166 (`52361391030`) — success.  
**Stage 4 regression:** #151 (`52361390908`) — success.

Stage 5 job used Ubuntu 24.04, Temurin JDK 17.0.21.1 and Kotlin/JVM 2.5.0. The pinned Kotlin compiler archive vendor SHA-256 check passed. Exact output included `immutable audit segment contract tests: PASS`, `durable ledger contract tests: PASS`, and `coordinator contract tests: PASS`; all Stage 3 and Stage 4 regressions passed.

Additional implementation since the previous checkpoint:
- Eight independent JVM processes publish distinct immutable segments into one directory. The test requires contiguous sequence numbers 1 through 8 and validates all eight records afterwards.
- A provisional 16 MiB total store ceiling counts both sealed segments and preserved orphan files. The store fails closed at capacity; this is not a retention/deletion policy.
- Complete pending files are re-forced before recovery publication.
- Demonstrably incomplete unacknowledged temporary files are atomically renamed to preserved `.orphan-*` names and directory-synced. Their bytes are never deleted and count against capacity. A complete but structurally invalid or hash-invalid frame still fails closed.
- Injected write failure leaves an incomplete temp; recovery quarantines it without deletion, and a later append succeeds. This verifies software-level recovery after a simulated space/write failure, not actual ENOSPC or quota behaviour.

A separate local smoke test also compiled the segment implementation with Kotlin/JVM 1.9 and JDK 21 against minimal interface stubs and passed its contract scenarios. This is supplementary; the authoritative repository result is the pinned CI run above.

**Still not demonstrated:** physical hardware power-loss durability; directory-entry persistence across all supported filesystems; actual filesystem-full or quota exhaustion; Windows ACL/directory-sync/locking behaviour; Android API28/API29 and Redmi storage/backup/restore/Keystore behaviour; stale-snapshot detection via an independent rollback anchor; resistance to a malicious same-user process. The Linux CI result qualifies only the Ubuntu runner filesystem and cooperating processes. Stage 5 remains incomplete and Stage 6 remains unstarted.
