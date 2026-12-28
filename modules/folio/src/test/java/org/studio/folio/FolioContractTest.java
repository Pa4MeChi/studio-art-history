package org.studio.folio;

import org.studio.commons.types.CommonTypes.Identifier;
import org.studio.commons.types.CommonTypes.SchemaVersion;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.studio.folio.Folio.*;

public final class FolioContractTest {
    private static final Identifier OBJECT = new Identifier("object", "painting.001");
    private static final Instant TIME = Instant.parse("2026-12-28T00:00:00Z");
    private static final SchemaVersion SCHEMA = new SchemaVersion(1, 0, 0);
    private static final Identifier KEY_ONE = new Identifier("key", "folio.1");
    private static final Identifier KEY_TWO = new Identifier("key", "folio.2");

    public static void main(String[] args) throws Exception {
        authenticatedRoundTrip();
        ciphertextTamperingRejected();
        associatedDataSubstitutionRejected();
        wrongAndMissingKeysRejected();
        missingKeyCannotSealConfidentialContent();
        rotationKeepsOldReadKey();
        publicContentIsNotEncryptedAndIsFingerprinted();
        confidentialPlaintextEnvelopeRejected();
        unsupportedVersionRejected();
        System.out.println("folio contract tests: PASS");
    }

    private static void authenticatedRoundTrip() throws Exception {
        TestKeys keys = new TestKeys();
        byte[] source = bytes("private studio notes");
        Envelope envelope = seal(OBJECT, Classification.CONFIDENTIAL, "field-notes", source, keys);
        check(envelope.protection() == Protection.AES_256_GCM, "confidential data encrypted");
        check(!java.util.Arrays.equals(source, envelope.payload()), "ciphertext differs from plaintext");
        check(java.util.Arrays.equals(source, open(envelope, keys, new JcaAesGcm())), "authenticated round trip");
    }

    private static void ciphertextTamperingRejected() throws Exception {
        TestKeys keys = new TestKeys();
        Envelope original = seal(OBJECT, Classification.RESTRICTED, "source-record", bytes("protected"), keys);
        byte[] altered = original.payload(); altered[0] ^= 0x01;
        Envelope tampered = copy(original, original.purpose(), original.nonce(), altered, original.envelopeVersion());
        expectFailure(Failure.AUTHENTICATION_FAILED, () -> open(tampered, keys, new JcaAesGcm()));
        byte[] nonce = original.nonce(); nonce[0] ^= 0x01;
        Envelope nonceTampered = copy(original, original.purpose(), nonce, original.payload(), original.envelopeVersion());
        expectFailure(Failure.AUTHENTICATION_FAILED, () -> open(nonceTampered, keys, new JcaAesGcm()));
    }

    private static void associatedDataSubstitutionRejected() throws Exception {
        TestKeys keys = new TestKeys();
        Envelope original = seal(OBJECT, Classification.CONFIDENTIAL, "artist-dossier", bytes("evidence"), keys);
        Envelope changedPurpose = copy(original, "different-purpose", original.nonce(), original.payload(), original.envelopeVersion());
        expectFailure(Failure.AUTHENTICATION_FAILED, () -> open(changedPurpose, keys, new JcaAesGcm()));
        Envelope changedObject = new Envelope(new Identifier("object", "painting.002"), original.schemaVersion(),
                original.envelopeVersion(), original.classification(), original.purpose(), original.mediaType(),
                original.createdAt(), original.plaintextLength(), original.protection(), original.keyReference(),
                original.nonce(), original.payload(), original.publicContentDigest());
        expectFailure(Failure.AUTHENTICATION_FAILED, () -> open(changedObject, keys, new JcaAesGcm()));
        Envelope changedTimestamp = new Envelope(original.objectId(), original.schemaVersion(),
                original.envelopeVersion(), original.classification(), original.purpose(), original.mediaType(),
                original.createdAt().plusSeconds(1), original.plaintextLength(), original.protection(),
                original.keyReference(), original.nonce(), original.payload(), original.publicContentDigest());
        expectFailure(Failure.AUTHENTICATION_FAILED, () -> open(changedTimestamp, keys, new JcaAesGcm()));
    }

    private static void wrongAndMissingKeysRejected() throws Exception {
        TestKeys keys = new TestKeys();
        Envelope envelope = seal(OBJECT, Classification.CONFIDENTIAL, "catalogue", bytes("record"), keys);
        TestKeys wrong = new TestKeys();
        expectFailure(Failure.AUTHENTICATION_FAILED, () -> open(envelope, wrong, new JcaAesGcm()));
        TestKeys missing = new TestKeys(false);
        expectFailure(Failure.KEY_UNAVAILABLE, () -> open(envelope, missing, new JcaAesGcm()));
    }

    private static void missingKeyCannotSealConfidentialContent() throws Exception {
        TestKeys missing = new TestKeys(false);
        expectFailure(Failure.KEY_UNAVAILABLE, () -> seal(OBJECT, Classification.CONFIDENTIAL,
                "must-not-fallback", bytes("private"), missing));
    }

    private static void rotationKeepsOldReadKey() throws Exception {
        TestKeys keys = new TestKeys();
        Envelope old = seal(OBJECT, Classification.CONFIDENTIAL, "rotation", bytes("before"), keys);
        keys.rotate();
        Envelope fresh = seal(new Identifier("object", "painting.002"), Classification.CONFIDENTIAL,
                "rotation", bytes("after"), keys);
        check(java.util.Arrays.equals(bytes("before"), open(old, keys, new JcaAesGcm())), "old key remains readable");
        check(java.util.Arrays.equals(bytes("after"), open(fresh, keys, new JcaAesGcm())), "new writes use current key");
        check(!old.keyReference().equals(fresh.keyReference()), "rotation creates a new key reference");
    }

    private static void publicContentIsNotEncryptedAndIsFingerprinted() throws Exception {
        byte[] publicBytes = bytes("public artwork metadata");
        Envelope envelope = seal(OBJECT, Classification.PUBLIC, "public-catalogue", publicBytes, null);
        check(envelope.protection() == Protection.PLAINTEXT_PUBLIC, "public content need not be encrypted");
        check(java.util.Arrays.equals(publicBytes, open(envelope, null, null)), "public content round trip");
        byte[] changed = envelope.payload(); changed[0] ^= 1;
        Envelope tampered = copy(envelope, envelope.purpose(), envelope.nonce(), changed, envelope.envelopeVersion());
        expectFailure(Failure.CORRUPT_PUBLIC_CONTENT, () -> open(tampered, null, null));
    }

    private static void confidentialPlaintextEnvelopeRejected() {
        expectInvalid(() -> new Envelope(OBJECT, SCHEMA, 1, Classification.CONFIDENTIAL,
                "private", "text/plain", TIME, 3, Protection.PLAINTEXT_PUBLIC,
                Optional.empty(), new byte[0], bytes("abc"), Optional.empty()));
    }

    private static void unsupportedVersionRejected() throws Exception {
        TestKeys keys = new TestKeys();
        Envelope valid = seal(OBJECT, Classification.CONFIDENTIAL, "version", bytes("v1"), keys);
        Envelope future = copy(valid, valid.purpose(), valid.nonce(), valid.payload(), 2);
        expectFailure(Failure.UNSUPPORTED_VERSION, () -> open(future, keys, new JcaAesGcm()));
    }

    private static Envelope seal(Identifier id, Classification classification, String purpose,
                                 byte[] payload, TestKeys keys) throws FolioException {
        return Folio.seal(id, SCHEMA, classification, purpose, "application/octet-stream",
                TIME, payload, keys, new JcaAesGcm(), new SecureRandom());
    }

    private static Envelope copy(Envelope source, String purpose, byte[] nonce, byte[] payload, int version) {
        return new Envelope(source.objectId(), source.schemaVersion(), version, source.classification(),
                purpose, source.mediaType(), source.createdAt(), source.plaintextLength(), source.protection(),
                source.keyReference(), nonce, payload, source.publicContentDigest());
    }

    private static final class TestKeys implements KeySource {
        private final Map<KeyReference, SecretKey> keys = new HashMap<>();
        private KeyReference current;
        TestKeys() throws GeneralSecurityException { this(true); }
        TestKeys(boolean generate) throws GeneralSecurityException {
            if (generate) { current = new KeyReference(KEY_ONE, 1); keys.put(current, newKey()); }
        }
        @Override public KeyReference currentKey() throws GeneralSecurityException {
            if (current == null) throw new GeneralSecurityException("No active key");
            return current;
        }
        @Override public SecretKey resolve(KeyReference reference) throws GeneralSecurityException {
            SecretKey key = keys.get(reference);
            if (key == null) throw new GeneralSecurityException("Unknown key reference");
            return key;
        }
        void rotate() throws GeneralSecurityException {
            current = new KeyReference(KEY_TWO, 2);
            keys.put(current, newKey());
        }
        private static SecretKey newKey() throws GeneralSecurityException {
            KeyGenerator generator = KeyGenerator.getInstance("AES");
            generator.init(256);
            return generator.generateKey();
        }
    }

    private static byte[] bytes(String value) { return value.getBytes(java.nio.charset.StandardCharsets.UTF_8); }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
    private static void expectInvalid(Runnable action) {
        try { action.run(); throw new AssertionError("Expected invalid envelope"); }
        catch (IllegalArgumentException expected) { }
    }
    private static void expectFailure(Failure failure, Checked action) throws Exception {
        try { action.run(); throw new AssertionError("Expected " + failure); }
        catch (FolioException exception) {
            if (exception.failure() != failure) throw new AssertionError("Expected " + failure + " but got " + exception.failure());
        }
    }
    @FunctionalInterface private interface Checked { void run() throws Exception; }
}
