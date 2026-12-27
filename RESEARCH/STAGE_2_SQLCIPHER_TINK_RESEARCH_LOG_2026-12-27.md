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


## SQLCipher v4.22.0 release-tree and provider audit — 2026-12-27

The exact Android release tree was enumerated and both submodule gitlinks were checked against their repositories:
- Android signed annotated tag `v4.22.0` targets commit `3645fc3dd799365fffa611a16132887f479a0631`; tag object `602be79960007865aaae2ffba5c167f14e1d14b0` verifies valid.
- SQLCipher core signed annotated tag `v4.22.0` targets commit `9c847bda1c2a24f1fdec634399529253163766fc`; tag object `54a50980874f60f7dc135f0769d99ff1ffd2db9d` verifies valid.
- The Android release tree pins the exact SQLCipher core and LibTomCrypt gitlinks. The LibTomCrypt fork commit is `476a9579ae94f32b9ea9e2747bfb04b302370259`, which GitHub reports unsigned. This is a provenance distinction to investigate, not an automatic rejection.
- The Android release commit itself is also reported unsigned, while its annotated tag verifies. A valid signed tag authenticates the tag-to-commit reference; it does not mean the target commit object is independently signed.

The pinned SQLCipher core LibTomCrypt adapter registers and calls AES, SHA-512/SHA-256/SHA-1, Fortuna, HMAC, PBKDF2 and AES-CBC. The Android LibTomCrypt static-library build source list is substantially broader, including public-key and ECC-related sources. The final linked shared-object contents and exported/reachable symbols cannot be inferred from that source list; AAR/native binary inspection is still required.

The pinned LibTomCrypt fork LICENSE offers public-domain and WTFPL v2 terms. SQLCipher core has a separate SQLite public-domain notice and BSD-style build-script licensing. The Android root LICENSE (2008-2023), SQLCipher core LICENSE (2025) and Zetetic current Community guidance (2008-2026 notice) are distinct observed texts. Full package notices remain unresolved until the actual component inventory and current vendor requirements are reconciled.

The source-build environment is also more involved than the consumer dependency: AGP 9.3.0, KSP 2.3.10, Gradle 9.5.0 wrapper, daemon JVM 25, Java toolchain 17, NDK 25.2.9519653, generated SQLCipher amalgamation and 16-KiB linker page-size flags. No source build or AAR inspection was performed.

Detailed evidence is recorded in `RESEARCH/SQLCIPHER_ANDROID_4.22.0_CANDIDATE_STUDY_2026-12-27.md` sections 11–14. Stage 2 remains open; no adoption or implementation decision has been made.


## Tink v1.24.0 tag provenance correction — 2026-12-27

Direct inspection of `refs/tags/v1.24.0` shows annotated tag object `284b678cb7bd017236a93f996309e5a80205b91d` points to commit `e0367100a393d8d08bdd9a24a3c33d9d3fa1001b`. Commit `2454497f60ef85f65888d5ff90a8316c4ce19337`, previously described as the tag commit, is the immediate parent/version-tagging commit. The actual tag target is a follow-up "Update encrypted Maven Central Token" commit.

GitHub reports the annotated tag and target commit unsigned/unverified. This is a provenance evidence limitation, not proof of maliciousness. The exact tag/tree/blob hashes remain useful for reproducibility, but Maven artifact-to-source correspondence and publication provenance require independent verification.

The Tink candidate study metadata has been corrected and now records both SHAs and the tag verification status. No adoption decision is implied.
