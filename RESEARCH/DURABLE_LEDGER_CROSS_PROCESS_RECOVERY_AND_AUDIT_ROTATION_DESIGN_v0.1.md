# Durable Ledger: Cross-Process Verification, Recovery and Non-Destructive Audit Rotation

**Status:** Stage 5 engineering design and JVM verification plan. The current file-backed replay/audit adapters are still not production-qualified. This document records observed implementation properties, new tests, proposed recovery/rotation protocol and unresolved platform evidence. It does not establish power-loss durability or select a retention period.

## 1. Scope and safety boundary

This investigation covers the file-backed replay guard and redacted audit sink in `modules/coordinator`:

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

## 8. Proposed non-destructive audit rotation protocol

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

The safest immediate decision is to keep replay expiry records rather than rewrite them destructively, keep audit rotation unimplemented until the segment protocol is separately tested, and keep all retention/deletion choices open.