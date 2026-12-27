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
