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


## Stage 2 community evidence and provisional closeout — 2026-12-28

### CVE-2026-146431 discussion and reported AAR hash

The existing Zetetic Community topic is directly on point:
- Discussion: https://discuss.zetetic.net/t/sqlcipher-android-4-22-0-community-edition-cve-2026-146431-applicability/7398
- Original author: Anup_Mehta, 2026-12-23.
- Reported artifact coordinate: `net.zetetic:sqlcipher-android:4.22.0`.
- Reported AAR SHA-256: `a3e7a7b853436fb00114b27e3e61724b1fe8dc67a03cdc24f62047d235839615`.
- Reported LibTomCrypt submodule commit: `476a9579ae94f32b9ea9e2747bfb04b302370259`.
- Zetetic maintainer response: the LibTomCrypt ECDSA signing implementation is not called by SQLCipher; the SQLCipher provider use is AES-CBC, HMAC, PBKDF2 and random-number generation.

Evidence classification:
1. The hash is a community participant's attributed report. Its 64-hex-character form is consistent with SHA-256 syntax, but this is not cryptographic verification of the file.
2. The maintainer's response is primary vendor evidence about intended/source-level provider use and applicability. It is not an artifact-specific VEX statement or binary-linkage proof.
3. No independent second-party recomputation of this exact AAR hash was found in the searches performed on 2026-12-28.
4. No reason was found to characterize the original participant or supplied hash as suspicious. It remains unverified secondary evidence and is treated accordingly.
5. The existing topic already asks the maintainers the material questions. A duplicate public issue was not opened; avoid multiplying public identity exposure and fragmented answers. Revisit the existing thread for later independent confirmations.

### Release-signature clarification

A separate Zetetic Community discussion asked which key signed the 4.22.0 release tag and whether checksums were published:
https://discuss.zetetic.net/t/verifying-the-4-22-0-release-signature-which-key-should-we-trust/7366

The maintainer stated that the tag was signed with the release-signing key and that GitHub's verification display had been updated. The current GitHub v4.22.0 release page reports the tag as signed with a verified signature and identifies key ID `0CB99EE267FD0322`. This strengthens the tag-reference provenance. It does not authenticate the Maven AAR bytes or establish AAR-to-source reproducibility.

### Additional public repositories and community engineering evidence

The following projects were located and classified for learning, not adoption:

- Official Android implementation: https://github.com/sqlcipher/sqlcipher-android — canonical Android binding, build instructions, Room 2/Room 3 integration examples, ABI/API declarations and source-build/submodule process. Its README documents both Maven Central and local AAR consumption.
- SQLCipher core: https://github.com/sqlcipher/sqlcipher — core database encryption implementation and release history. The 4.22.0 changelog records the SQLite 3.55.0 baseline, export registration and rekey error-handling improvements.
- SQLCipher Android tests: https://github.com/sqlcipher/sqlcipher-android-tests — upstream test project; useful as a source of test patterns, subject to revision and licence review before relying on any particular test.
- Connection-pooling test harness: https://github.com/sqlcipher/sqlcipher-android-connection-pooling-test — a small upstream-associated reproducer for concurrent reader/writer behaviour. It is useful evidence that concurrency behaviour deserves explicit testing, not a general benchmark or security certification.
- Legacy Android binding: https://github.com/sqlcipher/android-database-sqlcipher — older API line, useful for migration history only; do not confuse it with the newer `sqlcipher-android` artifact.
- Signal fork: https://github.com/signalapp/sqlcipher-android — a light fork with its own history and modifications. Its visible README references an older 4.6.0-S1 generation; it is not evidence that Signal independently rebuilt or verified the 4.22.0 Maven artifact.
- Swift integration: https://github.com/skiptools/swift-sqlcipher — a separate platform integration. SQLCipher's provider discussion records a maintainer/developer describing use of LibTomCrypt in a SwiftPM-managed source build. This is a useful cross-platform source-build study, not evidence about the Android AAR.
- Example application: https://github.com/AzharRivaldi/sqlcipher-example — a small educational Android example. It is useful for observing basic integration only; its age, version and security design do not establish production suitability.

A further upstream issue provides a practical lesson: https://github.com/sqlcipher/sqlcipher-android/issues/102 discusses Room 3 transaction/connection-pooling behaviour against SQLCipher 4.21.0 and related versions. A maintainer acknowledged the report and indicated a future change. Treat this as a version-specific concurrency issue and a reason to design explicit concurrent reader/writer tests, not as evidence that 4.22.0 has the same defect.

### Human verification procedure adopted for this research

For any externally supplied checksum, binary, SBOM, VEX statement or vulnerability claim:
1. Record the source, author/organisation, date, exact artifact coordinate and exact version.
2. Preserve the claim as attributed evidence, not as a verified fact.
3. Prefer publisher-controlled signatures and independently obtained verification keys; verify tag signatures separately from package signatures.
4. Obtain the artifact from the canonical publisher repository over an authenticated channel.
5. Recompute the digest locally and compare exact bytes, not filenames or version labels.
6. Seek independent corroboration from a second source, preferably a separate download/rebuild or an independently maintained verification record.
7. Ask maintainers in an existing relevant discussion before opening a duplicate thread; retain the response with its scope and date.
8. Record disagreements and uncertainty rather than selecting the most reassuring answer.

### Provisional Stage 2 closeout — 2026-12-28

At the user's explicit direction, Stage 2 is provisionally accepted and closed at the research/design level so the approved sequence can advance to Stage 3.

Completed to the provisional review level:
- SQLCipher Android 4.22.0 and Tink Android 1.24.0 source, release, licence and design studies.
- Source-tree and submodule provenance review.
- Tink key hierarchy, Android Keystore alias, fallback and rotation hazards.
- SQLCipher key lifecycle, rekey, integrity and recovery requirements.
- LAD reference-data, module self-report, independent verification, health-state and efficient-check design.
- Complementary-tool responsibility boundaries.
- Community evidence collection and a procedural method for handling externally supplied hashes and security claims.

Explicitly deferred verification gates (not represented as completed):
- Independent download and SHA-256 verification of the SQLCipher 4.22.0 AAR, including comparison with the community-reported digest above.
- Download and inspection of the Tink 1.24.0 published artifact and exact dependency metadata.
- AAR/JAR contents, native ELF ABI/symbol/dependency/build-ID inspection, 16-KiB alignment checks and source-to-binary correspondence.
- Reproducible source builds and artifact comparison.
- Device-level tests for key rotation, recovery, corruption, backup/restore, interruption and concurrency.

These deferred checks are mandatory before any production dependency adoption or release. They are assigned to the later build-and-validation campaign, as authorised by the user; this provisional closeout is not a claim that binary inspection or independent artifact verification has occurred.

No third-party code was copied, no dependency was adopted, no private architecture was disclosed, and no public repository default branch or merge was changed. Stage 3 may now begin under its separately defined scope and review gates.
