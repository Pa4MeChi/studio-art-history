# chronicle

Append-only journal contracts depending only on `common-types`.

The production storage implementation is intentionally not selected. The in-memory adapter under `src/test/java` is a test fixture only and must never be presented as durable storage.
