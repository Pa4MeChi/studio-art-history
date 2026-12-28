# Stage 3 — common-types and chronicle design v0.1

**Status:** first implementation slice; review required. No production storage backend, cryptographic dependency, or external service has been selected.

## Scope
- **common-types:** platform-neutral identity, schema version, provenance, digest, time, typed error, and serialization contracts.
- **chronicle:** append-only event and checkpoint contracts, idempotent append semantics, ordered stream reads, and recovery after a verified checkpoint.

## Initial implementation language
The first slice uses Java 17 and only the JDK. This is a provisional portable JVM contract baseline, not a final cross-platform language decision. It avoids selecting a database, crypto provider, JSON library, or network service before the contracts justify one. Revisit language and multiplatform packaging after review.

## common-types
- Namespaced opaque identifiers; never secrets, credentials, personal data, or user-authored content.
- Explicit schema-version triples. Compatibility is a policy decision, not inferred from a version string.
- Provenance records source identity, optional URI, observation time, and optional content digest.
- Digests are content fingerprints, not signatures, authentication, encryption, or proof of publisher identity.
- All time values use UTC `Instant`; local zones belong in presentation adapters.
- Versioned records have immutable identity and creation time; update time cannot precede creation time.
- Codecs declare media type and schema version. No serialization format is selected by the interface.

## chronicle
1. Append-only stream semantics.
2. Strict contiguous per-stream sequence numbers beginning at 1.
3. Idempotency for exact replay of the same event.
4. Conflict when an event ID or stream-scoped idempotency key is reused with different content.
5. Atomic batch append: every new event commits, or none do.
6. A production implementation may report committed only after its documented durability boundary.
7. Checkpoints identify stream, committed sequence, head-event digest and creation time.
8. Recovery verifies checkpoint stream ownership and compares the stored head digest with the event at the checkpoint sequence before returning later events. This detects a stale or inconsistent checkpoint relative to the current journal; it does not authenticate the checkpoint or journal against an attacker able to rewrite both.

The in-memory implementation is test-only. It validates ordering, exact replay, event-ID and idempotency-key conflicts, multi-stream batch handling, batch atomicity and checkpoint consistency in one process. It does **not** prove crash durability, fsync behaviour, filesystem atomicity, concurrency across processes, or resistance to storage tampering. Checkpoint digest comparison is an internal consistency check, not cryptographic authentication.

## Event digest representation
A deterministic binary encoding is used only as digest input for the current contract tests. Fields are length-prefixed UTF-8 or fixed-width big-endian integers in a documented order. This is not a general interchange format or frozen wire protocol. Its unkeyed digest cannot authenticate an attacker-controlled journal.

## Deferred decisions
- Persistent journal backend and crash-safe write protocol.
- Database and encryption dependencies (Stage 2 candidates remain unadopted).
- Cross-process/device replication.
- Canonical interchange serialization.
- Retention/compaction policy and session-vs-activity history.
- Signed checkpoints or keyed integrity protection.
- Android, desktop, web and other platform adapters.

## Acceptance checks
- JDK 17; no third-party dependencies.
- Compile common-types independently; compile chronicle against common-types only.
- Test identifier validation, digest behaviour and algorithm-name normalization, versioned-record invariants, immutable byte handling, ordering, exact replay, event-ID and idempotency conflicts, duplicate events within a batch, independent streams, atomic batch rejection, result validation, checkpoint consistency and recovery.
- No claim of persistent durability or security certification from in-memory tests.
