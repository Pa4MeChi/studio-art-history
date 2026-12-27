# Stage 2 — SQLCipher and Tink Comparative Research Log — 2026-12-27

Stage 1 research baseline has been recorded in RESEARCH/EXECUTION_BOUNDARY_SPECIFICATION_v0.2.md. It includes the minimum portable operation boundary, Liaison & Assurance Desk, module self-integrity/health contract, cryptographic agility and conformance test baseline. Stage 1 is complete at the specification-research level; no implementation or independent penetration test is claimed.

Stage 2 has now begun. Initial candidate studies:
- RESEARCH/SQLCIPHER_ANDROID_4.22.0_CANDIDATE_STUDY_2026-12-27.md
- RESEARCH/TINK_JAVA_ANDROID_1.24.0_CANDIDATE_STUDY_2026-12-27.md

Initial findings:
- SQLCipher Android 4.22.0 Community Edition is a plausible encrypted SQLite candidate. It declares API 23+, four Android ABIs, SQLite 3.55.0 baseline, AndroidX SQLite 2.7.0, Kotlin stdlib 2.2.10, and LibTomCrypt 1.18.2 as its Android Community crypto provider.
- Tink Java/Android 1.24.0 is a candidate for selected AEAD, Streaming AEAD, MAC and digital-signature use cases. Its Android full-support floor is API 24.
- SQLCipher and Tink have different scopes. SQLCipher encrypts SQLite pages; Tink provides cryptographic primitives for selected application data, files, messages and signatures.
- Critical Tink 1.24.0 finding: its AndroidKeysetManager source says it is not recommended and documents a fallback path that can leave keysets in cleartext if Keystore is disabled/unavailable. Its AndroidKeystore class is a different direct API with non-thread-safe operations, bounded parallelism and alias overwrite hazards.
- SQLCipher 5.0.0-rc.1 is not for production and is not backward-compatible by default with v4; it remains an evaluation target only.
- SQLCipher Community licensing requires accessible BSD-style notices; Tink is Apache-2.0. Full transitive/native dependency and notice audits remain open.

No dependency is adopted, no module implemented, and no tests executed. The implementation gate remains closed until Stage 2 research and cross-checking are reviewed and accepted.


## Tink alias and fallback contextual review — 2026-12-27

The pinned Tink v1.24.0 source was inspected directly for AndroidKeysetManager, AndroidKeystore and AndroidKeystoreKmsClient. The candidate study now records the exact call paths and source blob hashes.

Key distinction:
- AndroidKeystore.generateNewAes256GcmKey(alias) is a low-level destructive replacement operation if that alias already exists.
- AndroidKeysetManager's first-use flow does not blindly overwrite an existing alias. Its KMS client checks hasKey(alias) and generates only when absent.
- If a newly generated key cannot be used, AndroidKeysetManager can disable Keystore and persist the Tink keyset in cleartext. If an existing alias is present but unusable, it throws rather than replacing the key.
- Existing-keyset reads include a legacy cleartext parse fallback; this is separate from alias creation and must be evaluated independently.
- Android's KeyGenParameterSpec.Builder requires a non-null, non-empty alias. The alias is an identifier for a Keystore entry, not a data slot or empty key. The named entry in the Tink helper is a 256-bit AES-GCM key.

Contextual disposition:
- Do not reject the primitive library because one low-level method supports overwrite.
- Do not accept silent plaintext fallback where confidentiality is an invariant.
- Preserve performance with prevalidated typed records, separate accepted/held queues, bounded validation and retries, rate limits, and independent continuation of unrelated safe work.
- Do not turn suspicious inputs into silent null/default values. Quarantine with minimal redacted evidence and controlled recheck to avoid both injection and destructive false positives.
- Never allow untrusted input to choose or overwrite trusted aliases.
- Treat key replacement as a versioned migration/rotation transaction with verification before promotion and retirement.

No implementation, dependency adoption, device testing, or selection decision has occurred. Stage 2 remains open.
