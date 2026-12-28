# folio

Platform-neutral content-envelope and authenticated-encryption contracts.

## Boundary

- Public content may be stored as plaintext with an unkeyed corruption-detection digest.
- Non-public content must use the v0.1 AES-256-GCM envelope.
- Associated data binds object identity, schema/envelope version, classification, purpose, media type, creation time, protection mode, plaintext length and key reference/generation.
- `Aead` is the cryptographic-provider port.
- `KeySource` is the external key-custody and rotation port.
- `JcaAesGcm` is a JCA adapter; it does not store or generate persistent keys.

## Not provided

No database, file persistence, key vault, platform keystore adapter, backup/restore, key recovery, anti-rollback state or distributed nonce registry is included. The test key source is in-memory only.

Random 96-bit GCM nonces are used by this first slice. Production use must add a documented per-key invocation limit and a nonce uniqueness strategy coordinated across concurrent writers, processes and restore operations. Hardware-backed key size cannot be independently inferred when a non-exportable key returns no encoded bytes; the trusted `KeySource` must attest to its provisioning parameters.

Run all Stage 4 contracts with `sh scripts/test-stage4.sh` from the repository root.
