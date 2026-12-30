# Durable Ledger: Cross-Process Verification, Recovery and Non-Destructive Audit Rotation

**Status:** Stage 5 engineering design and JVM verification plan. The file-backed audit sink and immutable audit-segment store are not production-qualified. The former per-request replay ledger is now a deprecated migration/reference adapter and is no longer used by the coordinator; active replay protection belongs to the process-local session manager. This document records observed implementation properties, recovery/rotation protocol and unresolved platform evidence. It does not establish power-loss durability or select a retention period.

## 1. Scope and safety boundary

This investigation covers the legacy file-backed replay adapter, the redacted audit sink and immutable audit segments in `modules/coordinator`:

- cross-process serialization on one local filesystem;
- append and torn-tail recovery behaviour;
- file creation, permissions and symlink handling;
- non-destructive audit rotation without selecting retention/deletion rules;
- evidence needed before claiming crash or power-loss durability.

It does not claim distributed locking, safe operation on arbitrary network filesystems, protection against a malicious process running as the same user, authenticated audit provenance, or Android/Windows/macOS/Linux qualification.

## 2. Current file protocol

Each record is a bounded frame:

- magic, format version and payload length;
- 32-byte previous-record digest;
- bounded payload;
- 32-byte SHA-256 digest over a domain-separated encoding of version, predecessor and payload.

The file is capped at 16 MiB. The lock is a separate stable sibling file. The implementation combines a JVM-local lock (to avoid overlapping Java file locks within one process) with an OS file lock (to serialize cooperating processes). A successful replay claim is returned only after the appended frame is written and `FileChannel.force(true)` returns.

The hash chain detects accidental modification, corruption and reordering within the retained file. It is unkeyed: it does not authenticate the writer and cannot detect a malicious actor who can rewrite or truncate the entire file and recompute the chain.

## 3. Cross-process verification

The Stage 5 contract suite now launches eight independent JVM processes against one replay-ledger path and one request ID. Each process opens its own FileReplayGuard instance and contends through the stable lock file. Acceptance criterion: exactly one process reports `CLAIMED`; the other seven report `REJECTED`.

This is stronger than the existing twelve-thread test, which exercises separate instances but remains inside one JVM. It demonstrates cooperating local processes on the CI runner's filesystem only. It does not establish behaviour on NFS, SMB, FUSE, removable media, Android app storage or other platform filesystems.

The lock file must not be unlinked while clients may be using it. Removing it can allow different processes to lock different inodes under the same pathname, splitting the lock domain.

## 4. Append recovery matrix

The test suite constructs a valid two-record file and exercises several truncation points inside the second frame: partial header, complete header with incomplete predecessor/payload, and incomplete digest. Recovery may truncate only an incomplete final frame. The first complete record must remain present, and a subsequent append must succeed.

A complete malformed frame, invalid length, predecessor mismatch or digest mismatch must fail closed. The suite also retains a complete-frame corruption test.

These tests simulate byte truncation, not real power interruption, controller-cache loss, filesystem journal replay or sudden device removal. Those require platform-specific fault-injection or hardware testing.

## 5. File creation and permissions

On POSIX filesystems, new ledger and lock files are created with owner-read/owner-write attributes at creation time, then the resulting permissions are read back and checked. This avoids the earlier create-broadly-then-chmod window. The final path component must be a regular file and is opened with `NOFOLLOW_LINKS`. The parent path is checked for symlink components and must already exist.

Tests verify owner-only permissions for both the data file and lock file, reject a symlink at the final file component, and reject a symlinked parent directory where the filesystem permits symlink creation.

Limitations:
- Parent-directory trust remains a deployment precondition. A hostile actor able to replace directory components concurrently can exploit filesystem race conditions not solved by pathname checks alone.
- POSIX mode checks do not qualify Windows ACLs or platform-specific access-control semantics.
- The current check is not a complete defense against hard links, mount-point substitution, same-UID attackers or privileged administrators.
- Non-POSIX deployments must provide a `LedgerPermissionVerifier`; the adapter fails closed if one is absent or reports an unqualified ACL. No Windows ACL verifier or non-POSIX platform qualification has yet been implemented.

## 6. Recovery and durability semantics

The current append order is: acquire lock, validate/recover existing frames, append a complete frame, call `force(true)`, then report success. On startup, a short/incomplete trailing frame is truncated to the last verified boundary and forced. A complete malformed or hash-invalid frame is rejected.

This is a useful local crash-recovery strategy, but it is not a universal power-loss guarantee. Actual guarantees depend on the filesystem, mount options, storage device, OS, directory-entry persistence and hardware write-cache behaviour. The implementation does not yet fsync the containing directory after initial file creation. Nor has it qualified backup/restore, cross-process termination at each write boundary, filesystem-full behaviour, or storage-device failure.

A future platform adapter should expose an explicit durability capability, not a generic boolean:
- `FILE_FORCE_ONLY`: file force available; directory-entry persistence unqualified.
- `FILE_AND_DIRECTORY_SYNC`: file and parent-directory sync verified on the target platform/filesystem.
- `PLATFORM_QUALIFIED`: repeatable crash/power-loss tests and documented filesystem assumptions passed.
- `UNQUALIFIED`: required operations unavailable or evidence missing.

Operations requiring a stronger level must fail closed rather than silently downgrade.

## 7. Replay expiry and compaction decision

The previous replay implementation compacted expired entries by truncating and rewriting the active file in place. That is unsafe: a crash during rewrite could destroy the previous replay history and permit an old request to be accepted again.

The current implementation therefore no longer rewrites the replay file in place. Expired entries are ignored for replay decisions but retained on disk. The file remains bounded; when the cap is reached, new claims fail closed. This intentionally trades availability for replay safety until a separately qualified atomic segment/compaction protocol exists.

No expiry-driven deletion or retention period is selected here.

## 8. Original non-destructive rotation design (superseded by implemented v0.1 in §11.6)

Rotation is a future additive segment protocol. It must never overwrite the only verified copy of an audit record.

### 8.1 Segment format

Each immutable segment should contain:
- format version and segment sequence;
- unique segment identifier;
- predecessor segment's terminal digest;
- first and last audit sequence numbers;
- bounded redacted audit frames with their own record hash chain;
- a seal record containing record count, terminal digest and segment digest.

The active segment is distinct from sealed immutable segment files. Segment names are deterministic from a monotonic sequence plus a collision-resistant identifier; no existing segment may be replaced.

### 8.2 Rotation sequence

Under the stable audit lock:

1. Verify the active segment from its header through its latest record.
2. Append a seal record and force the active file.
3. Atomically rename the sealed active file to a new immutable segment name, without replacement.
4. Sync the parent directory where the platform supports and qualifies it.
5. Create a new active segment in a temporary sibling using the next sequence and predecessor terminal digest.
6. Force the new file, atomically publish it as active without replacement, then sync the parent directory.
7. Release the lock only after the active segment is reopened and verified.

If atomic rename or required directory sync is unavailable, rotation must fail closed. Do not fall back to copy-then-delete or truncate-in-place.

### 8.3 Crash recovery

Startup scans and verifies all segment names and their chain. It then inspects the active and temporary states:

- Sealed active file with no published segment: complete the rename after validation.
- Published sealed segment with no active file: create the next active segment from the verified terminal digest.
- Temporary new-active file: validate its header and predecessor; publish only if the state is unambiguous. Otherwise preserve it for diagnosis and fail closed.
- Duplicate sequence, forked predecessor, missing segment, digest mismatch or ambiguous state: fail closed; never silently discard a segment.

Every recovery action should itself be idempotent and produce a redacted recovery audit record once the audit system is safely writable.

### 8.4 Non-destructive retention

Rotation and retention are separate policies. Rotation changes the active write target; it does not delete history.

Initial implementation should:
- retain all sealed segments;
- never auto-delete or overwrite segments;
- preserve a machine-readable segment inventory and terminal digests;
- provide read-only export/verification;
- stop accepting audit writes when configured storage limits are reached unless a separately approved archive destination is available.

No number of days, size-based deletion rule, archival destination or permanent-history policy is chosen in this document. Those require an explicit later decision based on measured volume, storage limits, legal/privacy needs and recovery objectives.

### 8.5 Integrity limitation

A hash-linked segment chain detects accidental damage and internal inconsistency. It does not authenticate the origin against an attacker who can rewrite every segment. Stronger evidentiary integrity would require independently protected checkpoints (for example, a protected signing key or an external append-only anchor). That trust domain is deliberately not selected here and must not be conflated with the approval-signing root.

## 9. Evidence required before production qualification

1. Independent-JVM contention test on each claimed local platform/filesystem.
2. Permission/ACL inspection for data, lock, temporary and segment files.
3. Symlink, hard-link and directory-substitution review under the actual threat model.
4. Fault injection after every write, force, rename and directory-sync boundary.
5. Filesystem-full, quota, permission-revocation and process-kill tests.
6. Backup/restore and stale-snapshot replay/rollback analysis.
7. Directory-sync capability probe and documented result per platform/filesystem.
8. Segment-chain verification and crash recovery tests before enabling rotation.
9. Storage-volume measurement before any retention policy is proposed.
10. Independent review of the file-lock assumptions for each supported filesystem.

## 10. Current conclusion

The JVM suite can provide useful evidence for cooperating processes on the CI runner's local filesystem, recovery from deliberately truncated final frames, rejection of complete corruption, POSIX owner-only file permissions and final-component symlink rejection. It cannot prove hardware power-loss durability or cross-platform filesystem security.

The safest immediate decision for the legacy adapter is to retain its old records rather than rewrite them destructively, but not to use it for new coordinator requests. The active coordinator uses ephemeral session replay state. Audit rotation is implemented as a candidate immutable-segment protocol but remains unqualified; all audit retention/deletion choices remain open.

## 11.0 Replay-ledger supersession

The former `FileReplayGuard` was renamed `LegacyFileReplayGuard` and marked deprecated. It remains only to preserve migration evidence and test historical cross-process/file-recovery properties. The current `Coordinator` does not use it. The `Arbiter` API no longer accepts a replay-guard dependency. The current flow validates the bearer session and consumes a bounded per-session sequence before invoking Arbiter. Invalid or unauthenticated requests are not written one-by-one to the durable audit sink. See `PREAUTHENTICATION_STATE_AMPLIFICATION_AND_EPHEMERAL_SESSION_RESEARCH_2026-12-29.md` for the current design and limits.

## 11. Filesystem durability research and implementation update (2026-12-29)

### 11.1 Directory-entry durability

The POSIX/Linux contract is explicit: synchronizing a file does not necessarily persist the directory entry naming it; the containing directory must also be synchronized. See the Linux `fsync(2)` manual: https://man7.org/linux/man-pages/man2/fsync.2.html.

The implementation now introduces a `DirectorySync` capability and a JDK `FileChannelDirectorySync` adapter. The adapter opens the directory and calls `force(true)`; failure is propagated and no weaker fallback is used. The immutable segment store performs a directory-sync probe when opening its stable lock domain, and after publishing a segment by atomic rename. It also forces the segment file before rename. CI can test this on its actual Ubuntu runner filesystem, but that result does not generalize to ext4, XFS, Btrfs, F2FS, overlayfs, removable storage, NFS, SMB, or other mounts.

Linux kernel documentation notes that filesystem and mount semantics differ; overlayfs in particular documents cases where explicit directory synchronization is required: https://www.kernel.org/doc/html/latest/filesystems/overlayfs.html.

### 11.2 Windows boundary

Microsoft documents `FlushFileBuffers` for flushing a file handle, but the Win32 documentation does not by itself establish a portable user-mode parent-directory-entry persistence sequence for ordinary applications: https://learn.microsoft.com/en-us/windows/win32/api/fileapi/nf-fileapi-flushfilebuffers.

The NTFS protocol-level flush semantics and the ordinary Win32 application API contract must not be conflated. Current research does not establish a supported, portable directory-sync implementation for this module. Therefore the JDK directory-sync adapter is not Windows-qualified; if the provider rejects opening/forcing a directory, the segment store fails closed. No Windows ACL verifier is implemented. Windows support remains blocked on an independently reviewed native adapter and real NTFS/ReFS qualification.

Windows file and directory ACLs are security descriptors inherited from parent directories unless explicitly supplied. The default inheritance model is documented here: https://learn.microsoft.com/en-us/windows/win32/FileIO/file-security-and-access-rights. A production verifier must inspect the effective DACL, owner, inheritance and unexpected principals, not merely test that a file can be opened.

### 11.3 Android storage and backup boundary

Android recommends app-specific internal storage for private app data; on Android 10/API29 and higher these locations are encrypted and other apps are prevented from accessing them under the normal app sandbox: https://developer.android.com/training/data-storage/use-cases.

This is not protection against code executing with the same application UID, a compromised app process, a privileged device owner or a rooted device. Android internal-storage encryption and app sandboxing are useful boundaries between apps, not a same-UID tamper-proof ledger.

Android Auto Backup includes most app data by default unless explicitly configured. Files in `getNoBackupFilesDir()` are excluded from Auto Backup: https://developer.android.com/identity/data/autobackup. A future Android composition must keep replay/trust anti-rollback state out of ordinary backup, define restore detection/quarantine, and never accept a restored replay ledger as proof of current replay history. Excluding a file from backup does not itself provide tamper resistance, and loss of local anti-replay state must not silently reset trust.

No Android device test has been performed. In particular, no claim is made about `FileChannel.open(directory).force(true)` on Android API28/API29, F2FS/ext4 behaviour on the user's Redmi, flash-controller cache semantics, Android backup restore, or Keystore binding. These require a device-specific adapter and test.

### 11.4 Backup/restore and stale snapshots

A complete earlier snapshot can contain a perfectly valid, internally consistent hash chain. Sequence numbers and unkeyed hashes alone cannot distinguish that snapshot from the latest state. The store therefore detects gaps, forks and corruption, but it does **not** detect restoration of an older complete valid snapshot.

A production replay/trust design needs an independent freshness anchor outside the snapshot being restored, such as a separately protected monotonic trust-state service or an authenticated checkpoint held in a distinct trust domain. If no independent anchor is available after restore, the safe response is quarantine and re-provision/reconciliation, not to treat the restored ledger as current. Android's `noBackupFilesDir` is a useful backup-exclusion location, but it is not an anti-rollback primitive.

### 11.5 Same-user malicious modification

POSIX owner-only mode bits and Windows ACLs constrain other principals. They do not protect a file from a malicious process running as the same owner/principal with equivalent write access. The SHA-256 chain is unkeyed and can be recomputed by such a process after rewriting or truncating the entire segment set.

Accordingly, this implementation detects accidental corruption and partial/inconsistent edits, not malicious same-UID rewriting. Meaningful resistance requires a stronger isolation boundary (separate OS identity/service with narrowly scoped IPC, mandatory access control, or a hardware/remote trust anchor whose authority is not available to the writer). A same-UID process must not be described as unable to modify its own files.

### 11.6 Immutable segment publication v0.1

Implemented in `ImmutableAuditSegments.kt`:

1. Acquire a stable lock file with a JVM-local lock plus OS file lock.
2. Verify the complete ordered segment chain and any pending publication.
3. Encode one bounded, redacted audit record as a segment with sequence, unique ID, predecessor digest and domain-separated SHA-256 digest.
4. Create a temporary sibling with owner-only POSIX permissions (or require a non-POSIX ACL verifier).
5. Write the complete segment and call `FileChannel.force(true)`.
6. Publish with `ATOMIC_MOVE` only. There is no copy/delete or non-atomic fallback.
7. Synchronize the containing directory before acknowledging success.
8. On recovery, validate and promote a complete forced pending segment; preserve and fail closed on an incomplete/ambiguous temporary file. Validate contiguous sequence, predecessor chain, filename/digest agreement and payload bounds.

Each audit event is currently one immutable segment. This is deliberately simple and history-preserving, but may create significant inode and directory-metadata overhead. No segment batching or size threshold has been selected. Measure actual growth and filesystem behaviour before considering batching, archival or retention. No segment is automatically deleted or overwritten.

The segment ID makes retry after an uncertain result idempotent when the same ID and payload are supplied. Reusing an ID with different bytes is rejected. The audit adapter derives the ID from the canonical redacted event bytes.

### 11.7 Fault-injection evidence and limits

The JVM contract suite now exercises:
- ordinary multi-segment append/read and idempotent retry;
- interruption after temporary-file creation (ambiguous incomplete file remains and recovery fails closed);
- interruption after file force (complete pending segment is validated, atomically published and directory-synced on recovery);
- interruption after atomic rename (visible segment is validated on restart);
- injected write failure analogous to ENOSPC/EIO (the ambiguous temporary file is preserved and the store fails closed);
- injected directory-sync failure (append reports an uncertain result; restart validates visible state);
- segment payload tampering (digest validation fails closed).

These are deterministic process-level fault injections. They are not block-device write reordering, controller-cache loss, kernel crash, sudden power removal, real quota exhaustion or physical hardware power-loss tests. The GitHub Actions runner can only provide a result for its current Ubuntu filesystem. A passing run must not be promoted into a universal durability claim.

### 11.8 Required external qualification matrix

| Requirement | Current evidence | Remaining proof |
|---|---|---|
| Hardware power-loss durability | None; deterministic software fault injection only | Controlled power interruption on each target device/storage stack, repeated across every persistence boundary |
| Parent-directory entry persistence | Linux JDK directory-force call exercised in CI when tests pass | Filesystem/mount matrix and real device crash/reboot tests; Windows native contract; Android API/device tests |
| Filesystem-full/quota recovery | Injected write failure; no actual ENOSPC/EDQUOT | Dedicated quota-limited filesystems and full-volume tests; verify no false success and safe recovery |
| Windows ACL behaviour | Fail-closed verifier port only | Native DACL verifier, inheritance/owner tests, NTFS and ReFS tests, cross-process locks |
| Android storage behaviour | Official storage/backup documentation reviewed | API28/API29 device test, app-internal storage, F2FS/ext4 identification, directory force, backup/restore, reinstall and Keystore lifecycle |
| Backup/restore and stale snapshots | Threat analysis; old complete snapshots are not detectable by local hash chain alone | Independent anti-rollback anchor and restore quarantine/reconciliation tests |
| Same-user malicious modification | Explicitly not resisted by file ACLs or unkeyed hash chain | Separate security principal/process or independent protected anchor; adversarial test against the actual isolation boundary |

### 11.9 Updated conclusion

The immutable segment publication protocol and deterministic recovery tests are implemented as a JVM candidate. It is not yet a production-qualified audit backend. The implementation intentionally fails closed where atomic rename, directory sync, ACL verification or recovery state is ambiguous.

The following requirements cannot honestly be marked demonstrated by this repository's current CI: physical hardware power-loss durability, cross-filesystem parent-directory persistence, real filesystem-full/quota recovery, Windows ACL behaviour, Android storage/backup semantics, stale-snapshot anti-rollback, and resistance to a malicious same-user process. Those are platform/device/security-boundary qualification gates, not documentation chores.


### Cross-process segment-writer verification and bounded capacity

The immutable segment contract suite now launches eight independent JVMs, each appending a distinct segment ID to the same directory. The expected sequences are exactly 1 through 8 with no duplicate or fork, after which a fresh reader validates all eight segments. This tests the segment store's stable OS lock on the Ubuntu CI filesystem; it does not qualify other filesystem implementations.

The store also enforces a provisional 16 MiB aggregate segment-file ceiling. It refuses a new segment before creating a temp file when the ceiling would be exceeded, and rejects a recovered segment set that already exceeds the configured limit. This is a fail-closed capacity bound, not a retention period or deletion rule. The contract test uses a deliberately tiny configured limit to verify no prior segment is rewritten.

A local container smoke test using Kotlin/JVM 1.9 and JDK 21 compiled the new segment source against minimal interface stubs and passed the segment contract scenarios, including eight independent JVM writers. This is supplementary local evidence only; the repository's pinned Kotlin 2.5.0/JDK17 CI result for the exact PR head is still required.


The orphan-recovery rule is deliberately narrow: only a temp file demonstrably too short or ending in an incomplete encoded frame is quarantined. A complete frame with an invalid header, digest, sequence, filename or predecessor is not quarantined and still blocks recovery. Orphan files are never auto-deleted and their bytes count toward the 16 MiB provisional capacity ceiling.
