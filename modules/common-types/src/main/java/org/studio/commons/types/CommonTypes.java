package org.studio.commons.types;

import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/** Small, platform-neutral contracts shared by independently testable modules. */
public final class CommonTypes {
    private CommonTypes() {}

    /** Opaque namespaced identifier. Never place secrets or personal data in identifiers. */
    public record Identifier(String namespace, String value) {
        private static final Pattern NAMESPACE = Pattern.compile("[a-z][a-z0-9.-]{0,31}");
        private static final Pattern VALUE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}");
        public Identifier {
            Objects.requireNonNull(namespace, "namespace");
            Objects.requireNonNull(value, "value");
            if (!NAMESPACE.matcher(namespace).matches()) throw new IllegalArgumentException("Invalid identifier namespace");
            if (!VALUE.matcher(value).matches()) throw new IllegalArgumentException("Invalid identifier value");
        }
        @Override public String toString() { return namespace + ":" + value; }
    }

    /** Explicit schema version; compatibility is decided by the consuming contract. */
    public record SchemaVersion(int major, int minor, int patch) {
        public SchemaVersion {
            if (major < 0 || minor < 0 || patch < 0) throw new IllegalArgumentException("Version components must be non-negative");
        }
        @Override public String toString() { return major + "." + minor + "." + patch; }
    }

    /** Unkeyed content fingerprint. Not a signature, authentication, or encryption. */
    public record ContentDigest(String algorithm, String hexValue) {
        public ContentDigest {
            Objects.requireNonNull(algorithm, "algorithm");
            Objects.requireNonNull(hexValue, "hexValue");
            algorithm = algorithm.toUpperCase(Locale.ROOT);
            int length = switch (algorithm) {
                case "SHA-256" -> 64;
                case "SHA-512" -> 128;
                default -> throw new IllegalArgumentException("Unsupported digest algorithm");
            };
            if (hexValue.length() != length || !hexValue.matches("[0-9a-fA-F]+")) {
                throw new IllegalArgumentException("Invalid digest hexadecimal value");
            }
            hexValue = hexValue.toLowerCase(Locale.ROOT);
        }
        public static ContentDigest sha256(byte[] bytes) { return calculate("SHA-256", bytes); }
        public static ContentDigest sha512(byte[] bytes) { return calculate("SHA-512", bytes); }
        public static ContentDigest calculate(String algorithm, byte[] bytes) {
            Objects.requireNonNull(algorithm, "algorithm");
            Objects.requireNonNull(bytes, "bytes");
            String normalized = algorithm.toUpperCase(Locale.ROOT);
            try {
                return new ContentDigest(normalized, HexFormat.of().formatHex(MessageDigest.getInstance(normalized).digest(bytes)));
            } catch (NoSuchAlgorithmException exception) {
                throw new IllegalStateException("JDK digest algorithm unavailable", exception);
            }
        }
        public boolean matches(byte[] bytes) {
            return MessageDigest.isEqual(HexFormat.of().parseHex(hexValue),
                    HexFormat.of().parseHex(calculate(algorithm, bytes).hexValue));
        }
    }

    /** Attribution metadata. Provenance records a claim; it does not establish trust by itself. */
    public record Provenance(String origin, Optional<URI> sourceUri, Instant observedAt,
                             Optional<ContentDigest> contentDigest) {
        public Provenance {
            Objects.requireNonNull(origin, "origin");
            Objects.requireNonNull(sourceUri, "sourceUri");
            Objects.requireNonNull(observedAt, "observedAt");
            Objects.requireNonNull(contentDigest, "contentDigest");
            if (origin.isBlank() || origin.length() > 256) throw new IllegalArgumentException("Origin must contain 1 to 256 characters");
            sourceUri.ifPresent(uri -> { if (!uri.isAbsolute()) throw new IllegalArgumentException("Source URI must be absolute"); });
        }
    }

    public record VersionedRecord<T>(Identifier id, SchemaVersion schemaVersion, Instant createdAt,
                                    Instant updatedAt, Provenance provenance, T payload) {
        public VersionedRecord {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(schemaVersion, "schemaVersion");
            Objects.requireNonNull(createdAt, "createdAt");
            Objects.requireNonNull(updatedAt, "updatedAt");
            Objects.requireNonNull(provenance, "provenance");
            Objects.requireNonNull(payload, "payload");
            if (updatedAt.isBefore(createdAt)) throw new IllegalArgumentException("updatedAt precedes createdAt");
        }
    }

    @FunctionalInterface
    public interface ClockSource {
        Instant now();
        static ClockSource systemUtc() { return Instant::now; }
    }

    public enum ErrorCode { VALIDATION, CONFLICT, NOT_FOUND, INTEGRITY, STORAGE, UNSUPPORTED_VERSION, CANCELLED, INTERNAL }

    public record StudioError(ErrorCode code, String message, boolean retryable) {
        public StudioError {
            Objects.requireNonNull(code, "code");
            Objects.requireNonNull(message, "message");
            if (message.isBlank() || message.length() > 512) throw new IllegalArgumentException("Error message must contain 1 to 512 characters");
        }
    }

    /** Serialization port; each implementation declares its media type and schema version. */
    public interface RecordCodec<T> {
        String mediaType();
        SchemaVersion schemaVersion();
        byte[] encode(T value) throws CodecException;
        T decode(byte[] encoded) throws CodecException;
    }

    public static final class CodecException extends Exception {
        private final ErrorCode code;
        public CodecException(ErrorCode code, String message) { super(message); this.code = Objects.requireNonNull(code); }
        public CodecException(ErrorCode code, String message, Throwable cause) {
            super(message, cause); this.code = Objects.requireNonNull(code);
        }
        public ErrorCode code() { return code; }
    }
}
