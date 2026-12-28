package org.studio.commons.types;

import java.net.URI;
import java.time.Instant;
import java.util.Optional;

import static org.studio.commons.types.CommonTypes.*;

public final class CommonTypesContractTest {
    public static void main(String[] args) {
        Identifier id = new Identifier("record", "Kalighat.001");
        check("record:Kalighat.001".equals(id.toString()), "identifier rendering");
        expectInvalid(() -> new Identifier("Bad Namespace", "x"));
        expectInvalid(() -> new Identifier("record", "contains space"));

        byte[] content = "studio".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        ContentDigest digest = ContentDigest.sha256(content);
        check(digest.matches(content), "digest matches exact bytes");
        check(!digest.matches("other".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "digest rejects different bytes");
        check(ContentDigest.calculate("sha-256", content).equals(digest), "digest algorithm names normalize case");
        expectInvalid(() -> new ContentDigest("MD5", "00"));

        Instant created = Instant.parse("2026-12-28T00:00:00Z");
        Provenance provenance = new Provenance("unit-test", Optional.of(URI.create("https://example.org/source")),
                created, Optional.empty());
        VersionedRecord<String> record = new VersionedRecord<>(new Identifier("record", "one"),
                new SchemaVersion(1, 0, 0), created, created, provenance, "payload");
        check("payload".equals(record.payload()), "record payload");
        expectInvalid(() -> new VersionedRecord<>(new Identifier("record", "bad"),
                new SchemaVersion(1, 0, 0), created, created.minusSeconds(1), provenance, "payload"));
        System.out.println("common-types contract tests: PASS");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    private static void expectInvalid(Runnable action) {
        try { action.run(); throw new AssertionError("Expected invalid input to be rejected"); }
        catch (IllegalArgumentException expected) { /* expected */ }
    }
}
