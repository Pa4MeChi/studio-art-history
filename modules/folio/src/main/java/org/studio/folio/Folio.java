package org.studio.folio;

import org.studio.commons.types.CommonTypes.ContentDigest;
import org.studio.commons.types.CommonTypes.Identifier;
import org.studio.commons.types.CommonTypes.SchemaVersion;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Content envelope and authenticated-encryption boundary.
 *
 * This module does not persist keys or objects. A platform adapter must supply key
 * references and keep old keys resolvable for as long as retained ciphertext exists.
 */
public final class Folio {
    private Folio() {}

    public static final int ENVELOPE_VERSION = 1;
    public static final int NONCE_BYTES = 12;
    public static final int TAG_BITS = 128;
    public static final int MAX_PAYLOAD_BYTES = 16 * 1024 * 1024;

    public enum Classification { PUBLIC, INTERNAL, CONFIDENTIAL, RESTRICTED }
    public enum Protection { PLAINTEXT_PUBLIC, AES_256_GCM }

    public enum Failure {
        INVALID_ENVELOPE, UNSUPPORTED_VERSION, CLASSIFICATION_REQUIRES_ENCRYPTION,
        KEY_UNAVAILABLE, PROVIDER_UNAVAILABLE, AUTHENTICATION_FAILED, CORRUPT_PUBLIC_CONTENT
    }

    public static final class FolioException extends Exception {
        private final Failure failure;
        public FolioException(Failure failure, String message) { super(message); this.failure = failure; }
        public FolioException(Failure failure, String message, Throwable cause) { super(message, cause); this.failure = failure; }
        public Failure failure() { return failure; }
    }

    /** Key references are identifiers only; never place key bytes in an envelope. */
    public record KeyReference(Identifier id, int generation) {
        public KeyReference {
            Objects.requireNonNull(id, "id");
            if (generation < 1) throw new IllegalArgumentException("Key generation must be positive");
        }
    }

    /** A key source owns generation, storage, rotation, revocation and platform backing. */
    public interface KeySource {
        KeyReference currentKey() throws GeneralSecurityException;
        SecretKey resolve(KeyReference reference) throws GeneralSecurityException;
    }

    /** Provider-neutral AEAD port. Implementations must authenticate associated data. */
    public interface Aead {
        byte[] encrypt(SecretKey key, byte[] nonce, byte[] associatedData, byte[] plaintext)
                throws GeneralSecurityException;
        byte[] decrypt(SecretKey key, byte[] nonce, byte[] associatedData, byte[] ciphertext)
                throws GeneralSecurityException;
    }

    public static final class Envelope {
        private final Identifier objectId;
        private final SchemaVersion schemaVersion;
        private final int envelopeVersion;
        private final Classification classification;
        private final String purpose;
        private final String mediaType;
        private final Instant createdAt;
        private final int plaintextLength;
        private final Protection protection;
        private final Optional<KeyReference> keyReference;
        private final byte[] nonce;
        private final byte[] payload;
        private final Optional<ContentDigest> publicContentDigest;

        public Envelope(Identifier objectId, SchemaVersion schemaVersion, int envelopeVersion,
                        Classification classification, String purpose, String mediaType,
                        Instant createdAt, int plaintextLength, Protection protection,
                        Optional<KeyReference> keyReference, byte[] nonce, byte[] payload,
                        Optional<ContentDigest> publicContentDigest) {
            this.objectId = Objects.requireNonNull(objectId);
            this.schemaVersion = Objects.requireNonNull(schemaVersion);
            this.classification = Objects.requireNonNull(classification);
            this.purpose = bounded(purpose, "purpose", 128);
            this.mediaType = bounded(mediaType, "mediaType", 128);
            this.createdAt = Objects.requireNonNull(createdAt);
            this.protection = Objects.requireNonNull(protection);
            this.keyReference = Objects.requireNonNull(keyReference);
            this.nonce = Objects.requireNonNull(nonce).clone();
            this.payload = Objects.requireNonNull(payload).clone();
            this.publicContentDigest = Objects.requireNonNull(publicContentDigest);
            this.envelopeVersion = envelopeVersion;
            this.plaintextLength = plaintextLength;
            if (envelopeVersion < 1) throw new IllegalArgumentException("Invalid envelope version");
            if (plaintextLength < 0 || plaintextLength > MAX_PAYLOAD_BYTES) throw new IllegalArgumentException("Payload length outside limit");
            if (this.payload.length > MAX_PAYLOAD_BYTES + 32) throw new IllegalArgumentException("Encoded payload exceeds limit");
            if (protection == Protection.PLAINTEXT_PUBLIC) {
                if (classification != Classification.PUBLIC || keyReference.isPresent() || this.nonce.length != 0
                        || publicContentDigest.isEmpty() || this.payload.length != plaintextLength)
                    throw new IllegalArgumentException("Plaintext is allowed only for public content with a digest and no key metadata");
            } else {
                if (keyReference.isEmpty() || this.nonce.length != NONCE_BYTES || publicContentDigest.isPresent()
                        || this.payload.length != plaintextLength + 16)
                    throw new IllegalArgumentException("AES-256-GCM envelope metadata is inconsistent");
            }
        }

        public Identifier objectId() { return objectId; }
        public SchemaVersion schemaVersion() { return schemaVersion; }
        public int envelopeVersion() { return envelopeVersion; }
        public Classification classification() { return classification; }
        public String purpose() { return purpose; }
        public String mediaType() { return mediaType; }
        public Instant createdAt() { return createdAt; }
        public int plaintextLength() { return plaintextLength; }
        public Protection protection() { return protection; }
        public Optional<KeyReference> keyReference() { return keyReference; }
        public byte[] nonce() { return nonce.clone(); }
        public byte[] payload() { return payload.clone(); }
        public Optional<ContentDigest> publicContentDigest() { return publicContentDigest; }
    }

    public static Envelope seal(Identifier objectId, SchemaVersion schemaVersion,
                                Classification classification, String purpose, String mediaType,
                                Instant createdAt, byte[] plaintext, KeySource keys, Aead aead,
                                SecureRandom random) throws FolioException {
        Objects.requireNonNull(plaintext, "plaintext");
        if (plaintext.length > MAX_PAYLOAD_BYTES) throw new FolioException(Failure.INVALID_ENVELOPE, "Payload exceeds configured limit");
        Objects.requireNonNull(classification, "classification");
        if (classification == Classification.PUBLIC) {
            return new Envelope(objectId, schemaVersion, ENVELOPE_VERSION, classification, purpose,
                    mediaType, createdAt, plaintext.length, Protection.PLAINTEXT_PUBLIC,
                    Optional.empty(), new byte[0], plaintext, Optional.of(ContentDigest.sha256(plaintext)));
        }
        Objects.requireNonNull(keys, "keys");
        Objects.requireNonNull(aead, "aead");
        Objects.requireNonNull(random, "random");
        final KeyReference reference;
        final SecretKey key;
        try {
            reference = Objects.requireNonNull(keys.currentKey(), "current key reference");
            key = keys.resolve(reference);
            if (key == null || !"AES".equalsIgnoreCase(key.getAlgorithm()))
                throw new GeneralSecurityException("Key source did not return an AES key");
        } catch (GeneralSecurityException | RuntimeException exception) {
            throw new FolioException(Failure.KEY_UNAVAILABLE, "No usable encryption key is available", exception);
        }
        byte[] nonce = new byte[NONCE_BYTES];
        random.nextBytes(nonce);
        Envelope metadata = new Envelope(objectId, schemaVersion, ENVELOPE_VERSION, classification,
                purpose, mediaType, createdAt, plaintext.length, Protection.AES_256_GCM,
                Optional.of(reference), nonce, new byte[plaintext.length + 16], Optional.empty());
        try {
            byte[] ciphertext = aead.encrypt(key, nonce, associatedData(metadata), plaintext);
            return new Envelope(objectId, schemaVersion, ENVELOPE_VERSION, classification, purpose,
                    mediaType, createdAt, plaintext.length, Protection.AES_256_GCM,
                    Optional.of(reference), nonce, ciphertext, Optional.empty());
        } catch (GeneralSecurityException | RuntimeException exception) {
            throw new FolioException(Failure.PROVIDER_UNAVAILABLE, "Authenticated encryption could not be completed", exception);
        }
    }

    public static byte[] open(Envelope envelope, KeySource keys, Aead aead) throws FolioException {
        Objects.requireNonNull(envelope, "envelope");
        if (envelope.envelopeVersion() != ENVELOPE_VERSION)
            throw new FolioException(Failure.UNSUPPORTED_VERSION, "Unsupported envelope version");
        if (envelope.protection() == Protection.PLAINTEXT_PUBLIC) {
            byte[] content = envelope.payload();
            if (!envelope.publicContentDigest().orElseThrow().matches(content))
                throw new FolioException(Failure.CORRUPT_PUBLIC_CONTENT, "Public content digest mismatch");
            return content;
        }
        final SecretKey key;
        try {
            KeyReference reference = envelope.keyReference().orElseThrow();
            key = keys.resolve(reference);
            if (key == null) throw new GeneralSecurityException("Key reference unavailable");
        } catch (GeneralSecurityException | RuntimeException exception) {
            throw new FolioException(Failure.KEY_UNAVAILABLE, "Required decryption key is unavailable", exception);
        }
        try {
            byte[] plaintext = aead.decrypt(key, envelope.nonce(), associatedData(envelope), envelope.payload());
            if (plaintext.length != envelope.plaintextLength())
                throw new FolioException(Failure.AUTHENTICATION_FAILED, "Authenticated payload length does not match envelope metadata");
            return plaintext;
        } catch (AEADBadTagException exception) {
            throw new FolioException(Failure.AUTHENTICATION_FAILED, "Ciphertext authentication failed", exception);
        } catch (GeneralSecurityException | RuntimeException exception) {
            throw new FolioException(Failure.PROVIDER_UNAVAILABLE, "Authenticated decryption provider is unavailable", exception);
        }
    }

    /** Canonical AAD binds identity, schema, classification, purpose, media type and length. */
    public static byte[] associatedData(Envelope envelope) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            writeString(out, "studio.folio.aad.v1");
            writeString(out, envelope.objectId().namespace());
            writeString(out, envelope.objectId().value());
            out.writeInt(envelope.envelopeVersion());
            out.writeInt(envelope.schemaVersion().major());
            out.writeInt(envelope.schemaVersion().minor());
            out.writeInt(envelope.schemaVersion().patch());
            writeString(out, envelope.classification().name());
            writeString(out, envelope.purpose());
            writeString(out, envelope.mediaType());
            writeString(out, envelope.createdAt().toString());
            writeString(out, envelope.protection().name());
            out.writeInt(envelope.plaintextLength());
            out.writeBoolean(envelope.keyReference().isPresent());
            if (envelope.keyReference().isPresent()) {
                KeyReference reference = envelope.keyReference().orElseThrow();
                writeString(out, reference.id().namespace());
                writeString(out, reference.id().value());
                out.writeInt(reference.generation());
            }
            out.flush();
            return bytes.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("In-memory AAD encoding failed", impossible);
        }
    }

    private static String bounded(String value, String field, int max) {
        Objects.requireNonNull(value, field);
        if (value.isBlank() || value.length() > max) throw new IllegalArgumentException(field + " outside allowed length");
        return value;
    }
    private static void writeString(DataOutputStream out, String value) throws IOException {
        byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
        out.writeInt(encoded.length); out.write(encoded);
    }

    /** JCA adapter using the platform AES/GCM implementation; key custody remains external. */
    public static final class JcaAesGcm implements Aead {
        @Override public byte[] encrypt(SecretKey key, byte[] nonce, byte[] aad, byte[] plaintext)
                throws GeneralSecurityException {
            validateKey(key); validateNonce(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(aad);
            return cipher.doFinal(plaintext);
        }
        @Override public byte[] decrypt(SecretKey key, byte[] nonce, byte[] aad, byte[] ciphertext)
                throws GeneralSecurityException {
            validateKey(key); validateNonce(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
            cipher.updateAAD(aad);
            return cipher.doFinal(ciphertext);
        }
        private static void validateKey(SecretKey key) throws GeneralSecurityException {
            if (key == null || !"AES".equalsIgnoreCase(key.getAlgorithm()))
                throw new GeneralSecurityException("AES key required");
            byte[] encoded = key.getEncoded();
            if (encoded != null && encoded.length != 32) throw new GeneralSecurityException("AES-256 key required");
            // A non-exportable key may return null here. Its KeySource must attest that
            // the referenced platform key was provisioned as AES-256.
        }
        private static void validateNonce(byte[] nonce) throws GeneralSecurityException {
            if (nonce == null || nonce.length != NONCE_BYTES) throw new GeneralSecurityException("96-bit GCM nonce required");
        }
    }

}
