package org.studio.chronicle;

import org.studio.commons.types.CommonTypes.ContentDigest;
import org.studio.commons.types.CommonTypes.Identifier;
import org.studio.commons.types.CommonTypes.SchemaVersion;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Append-only journal API and immutable event/checkpoint contracts. */
public final class Chronicle {
    private Chronicle() {}

    public static final class EventEnvelope {
        private final Identifier eventId, streamId, idempotencyKey;
        private final long sequence;
        private final String eventType;
        private final SchemaVersion schemaVersion;
        private final Instant occurredAt, recordedAt;
        private final byte[] payload;

        public EventEnvelope(Identifier eventId, Identifier streamId, Identifier idempotencyKey,
                             long sequence, String eventType, SchemaVersion schemaVersion,
                             Instant occurredAt, Instant recordedAt, byte[] payload) {
            this.eventId = Objects.requireNonNull(eventId, "eventId");
            this.streamId = Objects.requireNonNull(streamId, "streamId");
            this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey");
            this.eventType = Objects.requireNonNull(eventType, "eventType");
            this.schemaVersion = Objects.requireNonNull(schemaVersion, "schemaVersion");
            this.occurredAt = Objects.requireNonNull(occurredAt, "occurredAt");
            this.recordedAt = Objects.requireNonNull(recordedAt, "recordedAt");
            this.payload = Objects.requireNonNull(payload, "payload").clone();
            if (sequence < 1) throw new IllegalArgumentException("Sequence must start at 1");
            if (eventType.length() > 128 || !eventType.matches("[a-z][a-z0-9]*(\\.[a-z][a-z0-9_-]{0,31}){0,7}"))
                throw new IllegalArgumentException("Invalid bounded dotted event type");
            this.sequence = sequence;
        }
        public Identifier eventId() { return eventId; }
        public Identifier streamId() { return streamId; }
        public Identifier idempotencyKey() { return idempotencyKey; }
        public long sequence() { return sequence; }
        public String eventType() { return eventType; }
        public SchemaVersion schemaVersion() { return schemaVersion; }
        public Instant occurredAt() { return occurredAt; }
        public Instant recordedAt() { return recordedAt; }
        public byte[] payload() { return payload.clone(); }
        public ContentDigest payloadDigest() { return ContentDigest.sha256(payload); }
        public ContentDigest eventDigest() { return ContentDigest.sha256(digestInputV1()); }

        /** Digest input v1: length-prefixed UTF-8 and fixed-width big-endian numbers. Not a wire format. */
        public byte[] digestInputV1() {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                DataOutputStream out = new DataOutputStream(bytes);
                writeString(out, "studio.event-envelope.digest.v1");
                writeId(out, eventId); writeId(out, streamId); writeId(out, idempotencyKey);
                out.writeLong(sequence); writeString(out, eventType);
                out.writeInt(schemaVersion.major()); out.writeInt(schemaVersion.minor()); out.writeInt(schemaVersion.patch());
                writeInstant(out, occurredAt); writeInstant(out, recordedAt);
                out.writeInt(payload.length); out.write(payload); out.flush();
                return bytes.toByteArray();
            } catch (IOException impossible) {
                throw new IllegalStateException("Unexpected in-memory encoding failure", impossible);
            }
        }
        private static void writeId(DataOutputStream out, Identifier id) throws IOException {
            writeString(out, id.namespace()); writeString(out, id.value());
        }
        private static void writeString(DataOutputStream out, String value) throws IOException {
            byte[] bytes = value.getBytes(StandardCharsets.UTF_8); out.writeInt(bytes.length); out.write(bytes);
        }
        private static void writeInstant(DataOutputStream out, Instant value) throws IOException {
            out.writeLong(value.getEpochSecond()); out.writeInt(value.getNano());
        }
    }

    public enum AppendStatus { APPENDED, DUPLICATE }
    public record AppendResult(Identifier eventId, AppendStatus status) {
        public AppendResult { Objects.requireNonNull(eventId); Objects.requireNonNull(status); }
    }

    public record BatchAppendResult(boolean committed, List<AppendResult> results,
                                    Optional<Integer> failureIndex, Optional<String> failureReason) {
        public BatchAppendResult {
            results = List.copyOf(Objects.requireNonNull(results));
            Objects.requireNonNull(failureIndex); Objects.requireNonNull(failureReason);
            if (committed && (failureIndex.isPresent() || failureReason.isPresent()))
                throw new IllegalArgumentException("Committed result cannot contain failure details");
            if (failureIndex.isPresent() && failureIndex.orElseThrow() < 0)
                throw new IllegalArgumentException("Failure index cannot be negative");
            if (failureReason.isPresent() && (failureReason.orElseThrow().isBlank() || failureReason.orElseThrow().length() > 256))
                throw new IllegalArgumentException("Failure reason must contain 1 to 256 characters");
            if (!committed && (failureIndex.isEmpty() || failureReason.isEmpty() || !results.isEmpty()))
                throw new IllegalArgumentException("Rejected result must identify failure and contain no committed results");
        }
    }

    public record Checkpoint(Identifier streamId, long lastSequence,
                             Optional<ContentDigest> headEventDigest, Instant createdAt) {
        public Checkpoint {
            Objects.requireNonNull(streamId); Objects.requireNonNull(headEventDigest); Objects.requireNonNull(createdAt);
            if (lastSequence < 0) throw new IllegalArgumentException("Negative checkpoint sequence");
            if ((lastSequence == 0) != headEventDigest.isEmpty())
                throw new IllegalArgumentException("Empty stream has no digest; non-empty stream requires one");
        }
    }

    /**
     * A production adapter may report committed only after its documented durability boundary.
     * The interface does not prescribe a database, file format, or cryptographic provider.
     */
    public interface Journal {
        BatchAppendResult appendAtomically(List<EventEnvelope> events);
        List<EventEnvelope> readFrom(Identifier streamId, long sequenceInclusive);
        Checkpoint createCheckpoint(Identifier streamId, Instant createdAt);
        List<EventEnvelope> recoverAfter(Identifier streamId, Checkpoint checkpoint);
    }
}
