package org.studio.chronicle;

import org.studio.commons.types.CommonTypes.Identifier;
import org.studio.commons.types.CommonTypes.SchemaVersion;
import org.studio.commons.types.CommonTypes.ContentDigest;
import org.studio.chronicle.Chronicle.*;

import java.time.Instant;
import java.util.*;

public final class ChronicleContractTest {
    private static final Identifier STREAM = new Identifier("stream", "session-1");
    private static final Instant TIME = Instant.parse("2026-12-28T00:00:00Z");

    public static void main(String[] args) {
        orderingAndReplay();
        batchAppendIsAtomic();
        idempotencyConflictIsRejected();
        eventIdConflictIsRejected();
        duplicateWithinBatchIsIdempotent();
        batchSupportsIndependentStreams();
        checkpointRecoveryIsVerified();
        checkpointTamperingIsRejected();
        payloadIsDefensivelyCopied();
        batchResultRejectsInvalidFailureDetails();
        System.out.println("chronicle contract tests: PASS");
    }

    private static void orderingAndReplay() {
        InMemoryJournal journal = new InMemoryJournal();
        EventEnvelope first = event("event-1", "idem-1", 1, "session.opened", bytes("one"));
        BatchAppendResult appended = journal.appendAtomically(List.of(first));
        check(appended.committed() && appended.results().get(0).status() == AppendStatus.APPENDED, "new event appended");
        BatchAppendResult replay = journal.appendAtomically(List.of(first));
        check(replay.committed() && replay.results().get(0).status() == AppendStatus.DUPLICATE, "exact replay idempotent");
        check(!journal.appendAtomically(List.of(event("event-3", "idem-3", 3, "session.closed", bytes("three")))).committed(),
                "sequence gap rejected");
        check(journal.readFrom(STREAM, 1).size() == 1, "gap rejection does not mutate state");
    }

    private static void batchAppendIsAtomic() {
        InMemoryJournal journal = new InMemoryJournal();
        EventEnvelope first = event("event-1", "idem-1", 1, "session.opened", bytes("one"));
        EventEnvelope gap = event("event-3", "idem-3", 3, "session.closed", bytes("three"));
        BatchAppendResult rejected = journal.appendAtomically(List.of(first, gap));
        check(!rejected.committed() && rejected.failureIndex().orElseThrow() == 1, "invalid batch rejected at event 2");
        check(journal.readFrom(STREAM, 1).isEmpty(), "batch rejection commits nothing");
    }

    private static void idempotencyConflictIsRejected() {
        InMemoryJournal journal = new InMemoryJournal();
        check(journal.appendAtomically(List.of(event("event-1", "idem-1", 1, "session.opened", bytes("one")))).committed(),
                "initial event committed");
        EventEnvelope conflict = event("event-2", "idem-1", 2, "session.updated", bytes("different"));
        check(!journal.appendAtomically(List.of(conflict)).committed(), "reused idempotency key with changed content rejected");
    }

    private static void eventIdConflictIsRejected() {
        InMemoryJournal journal = new InMemoryJournal();
        check(journal.appendAtomically(List.of(event("event-1", "idem-1", 1, "session.opened", bytes("one")))).committed(),
                "initial event ID committed");
        EventEnvelope conflict = event("event-1", "idem-2", 2, "session.updated", bytes("different"));
        check(!journal.appendAtomically(List.of(conflict)).committed(), "reused event ID with different content rejected");
    }

    private static void duplicateWithinBatchIsIdempotent() {
        InMemoryJournal journal = new InMemoryJournal();
        EventEnvelope first = event("event-1", "idem-1", 1, "session.opened", bytes("one"));
        BatchAppendResult result = journal.appendAtomically(List.of(first, first));
        check(result.committed(), "batch containing exact duplicate is accepted");
        check(result.results().size() == 2, "one result returned per submitted event");
        check(result.results().get(0).status() == AppendStatus.APPENDED, "first event appended");
        check(result.results().get(1).status() == AppendStatus.DUPLICATE, "second event is duplicate");
        check(journal.readFrom(STREAM, 1).size() == 1, "duplicate does not create a second journal entry");
    }

    private static void batchSupportsIndependentStreams() {
        InMemoryJournal journal = new InMemoryJournal();
        Identifier otherStream = new Identifier("stream", "session-2");
        EventEnvelope first = event("event-1", "idem-1", 1, "session.opened", bytes("one"));
        EventEnvelope second = new EventEnvelope(new Identifier("event", "event-2"), otherStream,
                new Identifier("idempotency", "idem-2"), 1, "session.opened",
                new SchemaVersion(1, 0, 0), TIME, TIME, bytes("two"));
        BatchAppendResult result = journal.appendAtomically(List.of(first, second));
        check(result.committed() && result.results().size() == 2, "cross-stream batch commits atomically");
        check(journal.readFrom(STREAM, 1).size() == 1, "first stream receives its event");
        check(journal.readFrom(otherStream, 1).size() == 1, "second stream receives its event");
    }

    private static void checkpointRecoveryIsVerified() {
        InMemoryJournal journal = new InMemoryJournal();
        EventEnvelope first = event("event-1", "idem-1", 1, "session.opened", bytes("one"));
        EventEnvelope second = event("event-2", "idem-2", 2, "session.updated", bytes("two"));
        check(journal.appendAtomically(List.of(first, second)).committed(), "initial batch committed");
        Checkpoint checkpoint = journal.createCheckpoint(STREAM, TIME);
        EventEnvelope third = event("event-3", "idem-3", 3, "session.closed", bytes("three"));
        check(journal.appendAtomically(List.of(third)).committed(), "tail committed");
        List<EventEnvelope> tail = journal.recoverAfter(STREAM, checkpoint);
        check(tail.size() == 1 && tail.get(0).eventId().equals(third.eventId()), "only post-checkpoint event recovered");
        expectInvalid(() -> journal.recoverAfter(new Identifier("stream", "other"), checkpoint));
    }

    private static void checkpointTamperingIsRejected() {
        InMemoryJournal journal = new InMemoryJournal();
        EventEnvelope first = event("event-1", "idem-1", 1, "session.opened", bytes("one"));
        check(journal.appendAtomically(List.of(first)).committed(), "event committed for tamper test");
        Checkpoint genuine = journal.createCheckpoint(STREAM, TIME);
        Checkpoint altered = new Checkpoint(STREAM, genuine.lastSequence(),
                Optional.of(ContentDigest.sha256(bytes("forged"))), genuine.createdAt());
        expectInvalid(() -> journal.recoverAfter(STREAM, altered));
    }

    private static void payloadIsDefensivelyCopied() {
        byte[] original = bytes("payload");
        EventEnvelope event = event("event-1", "idem-1", 1, "session.opened", original);
        original[0] = 0;
        check(new String(event.payload(), java.nio.charset.StandardCharsets.UTF_8).equals("payload"), "constructor copies payload");
        byte[] returned = event.payload(); returned[0] = 0;
        check(new String(event.payload(), java.nio.charset.StandardCharsets.UTF_8).equals("payload"), "accessor returns a copy");
        check(ContentDigest.sha256(event.payload()).equals(event.payloadDigest()), "payload digest is deterministic");
    }

    private static void batchResultRejectsInvalidFailureDetails() {
        expectInvalid(() -> new BatchAppendResult(false, List.of(), Optional.of(-1), Optional.of("invalid")));
        expectInvalid(() -> new BatchAppendResult(false, List.of(), Optional.of(0), Optional.of(" ")));
        expectInvalid(() -> new BatchAppendResult(false, List.of(), Optional.empty(), Optional.empty()));
        check(new BatchAppendResult(true, List.of(), Optional.empty(), Optional.empty()).committed(),
                "empty committed result is valid for a no-op batch");
    }

    private static EventEnvelope event(String id, String idem, long sequence, String type, byte[] payload) {
        return new EventEnvelope(new Identifier("event", id), STREAM, new Identifier("idempotency", idem),
                sequence, type, new SchemaVersion(1, 0, 0), TIME, TIME, payload);
    }
    private static byte[] bytes(String value) { return value.getBytes(java.nio.charset.StandardCharsets.UTF_8); }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
    private static void expectInvalid(Runnable action) {
        try { action.run(); throw new AssertionError("Expected invalid input"); }
        catch (IllegalArgumentException expected) { /* expected */ }
    }

    /** Test-only in-memory adapter; it does not provide process-crash durability. */
    private static final class InMemoryJournal implements Journal {
        private Map<Identifier, NavigableMap<Long, EventEnvelope>> streams = new HashMap<>();
        private Map<Identifier, EventEnvelope> eventIds = new HashMap<>();
        private Map<String, EventEnvelope> idempotency = new HashMap<>();

        @Override public synchronized BatchAppendResult appendAtomically(List<EventEnvelope> batch) {
            Objects.requireNonNull(batch);
            Map<Identifier, NavigableMap<Long, EventEnvelope>> nextStreams = new HashMap<>();
            streams.forEach((id, entries) -> nextStreams.put(id, new TreeMap<>(entries)));
            Map<Identifier, EventEnvelope> nextIds = new HashMap<>(eventIds);
            Map<String, EventEnvelope> nextIdempotency = new HashMap<>(idempotency);
            List<AppendResult> results = new ArrayList<>();
            for (int i = 0; i < batch.size(); i++) {
                EventEnvelope event = Objects.requireNonNull(batch.get(i));
                var priorId = nextIds.get(event.eventId());
                if (priorId != null) {
                    if (priorId.eventDigest().equals(event.eventDigest())) {
                        results.add(new AppendResult(event.eventId(), AppendStatus.DUPLICATE)); continue;
                    }
                    return rejected(i, "event ID reused with different content");
                }
                String key = event.streamId() + "|" + event.idempotencyKey();
                var priorKey = nextIdempotency.get(key);
                if (priorKey != null) {
                    if (priorKey.eventDigest().equals(event.eventDigest())) {
                        results.add(new AppendResult(event.eventId(), AppendStatus.DUPLICATE)); continue;
                    }
                    return rejected(i, "idempotency key reused with different content");
                }
                NavigableMap<Long, EventEnvelope> stream = nextStreams.computeIfAbsent(event.streamId(), ignored -> new TreeMap<>());
                long expected = stream.isEmpty() ? 1 : stream.lastKey() + 1;
                if (event.sequence() != expected) return rejected(i, "expected sequence " + expected);
                stream.put(event.sequence(), event); nextIds.put(event.eventId(), event); nextIdempotency.put(key, event);
                results.add(new AppendResult(event.eventId(), AppendStatus.APPENDED));
            }
            streams = nextStreams; eventIds = nextIds; idempotency = nextIdempotency;
            return new BatchAppendResult(true, results, Optional.empty(), Optional.empty());
        }

        @Override public synchronized List<EventEnvelope> readFrom(Identifier streamId, long sequenceInclusive) {
            if (sequenceInclusive < 1) throw new IllegalArgumentException("sequenceInclusive must be positive");
            var stream = streams.get(streamId);
            return stream == null ? List.of() : List.copyOf(stream.tailMap(sequenceInclusive, true).values());
        }

        @Override public synchronized Checkpoint createCheckpoint(Identifier streamId, Instant createdAt) {
            var stream = streams.get(streamId);
            if (stream == null || stream.isEmpty()) return new Checkpoint(streamId, 0, Optional.empty(), createdAt);
            EventEnvelope head = stream.lastEntry().getValue();
            return new Checkpoint(streamId, head.sequence(), Optional.of(head.eventDigest()), createdAt);
        }

        @Override public synchronized List<EventEnvelope> recoverAfter(Identifier streamId, Checkpoint checkpoint) {
            if (!streamId.equals(checkpoint.streamId())) throw new IllegalArgumentException("Checkpoint belongs to another stream");
            var stream = streams.get(streamId);
            if (checkpoint.lastSequence() == 0) return readFrom(streamId, 1);
            if (stream == null) throw new IllegalArgumentException("Checkpoint stream missing");
            EventEnvelope atCheckpoint = stream.get(checkpoint.lastSequence());
            if (atCheckpoint == null || !checkpoint.headEventDigest().orElseThrow().equals(atCheckpoint.eventDigest()))
                throw new IllegalArgumentException("Checkpoint head does not match journal");
            return List.copyOf(stream.tailMap(checkpoint.lastSequence() + 1, true).values());
        }

        private static BatchAppendResult rejected(int index, String reason) {
            return new BatchAppendResult(false, List.of(), Optional.of(index), Optional.of(reason));
        }
    }
}
