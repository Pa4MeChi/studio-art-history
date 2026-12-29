# SQLCipher for Android — Candidate Study 01

**Research date:** 2026-12-27  
**Candidate:** SQLCipher for Android Community Edition 4.22.0  
**Pinned Android repository tag:** v4.22.0  
**Android repository release commit:** 2149740eb6a50dde9ab2387d63b6232a3ee54e75 updates the SQLCipher core submodule to the signed core tag commit 9c847bda1c2a24f1fdec634399529253163766fc.  
**Disposition:** candidate under investigation; not adopted, built, or integrated.

## 1. Purpose and correct scope

SQLCipher is an encrypted SQLite database implementation. Its Android binding replaces the Android SQLite driver/API path for databases opened through SQLCipher. It transparently encrypts/decrypts database pages and protects page integrity. It is therefore a candidate for structured local records such as operational journals, indexes, transaction state and metadata.

It is not a general-purpose object/file encryption library, module identity system, signature framework, permission manager or key-management architecture. It does not permanently store the database key; the integrating application owns key lifecycle and recovery.

## 2. Pinned source and release provenance

- Android repository: sqlcipher/sqlcipher-android
- Release tag: v4.22.0
- Android repository commit updating core: 2149740eb6a50dde9ab2387d63b6232a3ee54e75
- SQLCipher core signed tag commit: 9c847bda1c2a24f1fdec634399529253163766fc
- Core release tag: v4.22.0
- Release announcement date: 2026-12-15
- Release includes SQLite 3.55.0 baseline, sqlcipher_export() registration at connection initialization, and improved rekey error handling.
- Zetetic's release page identifies the Android Community non-FIPS provider as LibTomCrypt 1.18.2.
- The Android README identifies NDK 25.2.9519653 and native ABIs: armeabi-v7a, arm64-v8a, x86, x86_64.

The Android repository also uses a LibTomCrypt submodule. A prior repository change points it at sqlcipher/libtomcrypt commit 476a9579ae94f32b9ea9e2747bfb04b302370259. This commit must be checked against the exact release tree/submodule pointer before any build is pinned; do not infer it from the current branch alone.

The SQLCipher core tag is shown by GitHub as signed/verified. This is useful provenance evidence for the core tag, not a substitute for verifying the Android AAR hash, Android tag/submodule tree, build inputs or release artifact signature.

## 3. Android compatibility and integration surface

The v4.22.0 Android repository declares:
- minSdk 23;
- compileSdk 36;
- targetSdk 36 for its own build;
- NDK 25.2.9519653;
- four published ABIs listed above;
- native library load requirement: System.loadLibrary("sqlcipher");
- Community artifact: net.zetetic:sqlcipher-android:4.22.0;
- AndroidX SQLite API dependency: androidx.sqlite:sqlite:2.7.0.

The user's existing project baseline of API 28+ and Redmi API 29 are above the declared minimum. This is a metadata compatibility match only. It does not prove runtime compatibility on the Redmi; native loading, ABI, device implementation, WAL, Room/SQLite API and performance still require tests.

The repository README describes direct SQLCipher classes, SQLiteOpenHelper, Room 2 and Room 3 integration. We should compare the direct SQLite API and Room adapter against the intended local persistence and journal requirements before choosing an abstraction.

## 4. Dependency observations

The Android repository build config declares AndroidX SQLite 2.7.0 for the library API. The published Maven POM for 4.22.0 reports:
- compile dependency: org.jetbrains.kotlin:kotlin-stdlib:2.2.10;
- runtime dependency: androidx.sqlite:sqlite:2.7.0.

The user's existing Gradle/Kotlin environment was Kotlin 2.0.21 / Gradle 8.11.1 / AGP 8.9.3. The SQLCipher Android 4.22.0 source build itself now declares AGP 9.3.0 and uses KSP 2.3.10; this is the vendor's build environment, not automatically a requirement for consuming the published AAR. The Kotlin stdlib 2.2.10 transitive dependency is a version-alignment issue to inspect in the consuming app; do not force an older stdlib without evidence.

The repository has a SQLCipher core submodule and a LibTomCrypt submodule. The full recursive source/build dependency inventory, native SBOM, actual resolved Gradle graph and AAR contents still need independent extraction and verification. Do not call the two declared Maven dependencies the complete native dependency tree.

## 5. Licensing

SQLCipher Community Edition is described by Zetetic as BSD-style and permits use in open- and closed-source software, subject to reproduction of the full copyright notice, license conditions and disclaimer in a user-accessible application/documentation location. Zetetic currently specifies the copyright notice Copyright (c) 2008-2026, ZETETIC, LLC.

The license page also lists relevant integrated/dependent components and notices. The exact Android 4.22.0 tag contains a LICENSE file with a BSD-style three-condition grant and disclaimer. The release's precise component notice set must be reconciled with the Android repository's bundled LibTomCrypt fork, SQLite public-domain material, Android bindings and provider-specific build.

The Community Edition is not the same grant as Zetetic Commercial or Enterprise/FIPS packages. No commercial/FIPS features or certification should be inferred from the Community AAR. The SQLCipher trademark must not be used as the primary name of a modified fork/distribution.

## 6. Cryptographic boundary in stable 4.22.0

Zetetic's design description for SQLCipher 4 identifies:
- AES-256-CBC page encryption;
- per-page random IVs;
- HMAC-SHA512 over page ciphertext and IV;
- PBKDF2-HMAC-SHA512 for passphrase-derived key material with a per-database salt;
- a separate derived key for page authentication;
- encrypted main database pages and encrypted rollback/WAL page content when correctly configured.

For Android Community non-FIPS 4.22.0, Zetetic identifies LibTomCrypt 1.18.2 as the crypto provider. The vendor source README says LibTomCrypt is the default Android provider; OpenSSL is an alternative build configuration, not the default published Community configuration.

The v5.0.0-rc.1 line introduces AES-256-GCM AEAD, a different default page size and API/ABI/behavioural changes. Zetetic explicitly says the RC is for testing, not production, and v5 defaults are not backwards-compatible with v4 by default. It is a separate forward-looking evaluation, not a stable implementation choice.

A Community forum thread asked whether a LibTomCrypt ECDSA timing issue affected Android 4.22.0; a Zetetic maintainer replied that SQLCipher's use of LibTomCrypt is limited to AES-CBC, HMAC, PBKDF2 and RNG and does not call the ECDSA signing implementation. Treat this as a scoped maintainer clarification, not a general security audit or a substitute for checking official advisories and exact linked symbols.

## 7. Key-management boundary

SQLCipher does not permanently store the database key. The integrating application must supply it when opening the database.

Candidate design for investigation, not yet selected:
- generate a random 256-bit database key using a cryptographically secure source;
- protect/wrap that key using Android Keystore under a separately managed wrapping key;
- supply the raw key to SQLCipher at open;
- keep key material out of logs, crash reports, ordinary preferences, backups and source control;
- avoid converting a short PIN/password directly into the database key;
- separate database key from object-encryption, signing, module-identity and session keys.

Zetetic documents both user passphrase and random raw key protected by a hardware-backed keystore as possible approaches. The right choice depends on offline access, recovery, user experience and device threat model.

Important failure cases:
- missing or unusable Keystore key;
- key invalidation after lock-screen or biometric changes when configured to require authentication;
- device replacement or restore to a new device;
- app data restored without a corresponding usable Keystore key;
- key corruption, alias collision or accidental overwrite;
- partial key rotation/rekey and interrupted database migration;
- key exposure through logging, heap copies, crash reports or backup.

Never silently generate a new key when an existing database key is unavailable. That would create an apparently healthy but permanently unreadable database. Enter a locked/quarantined state, preserve files for controlled recovery, and do not overwrite the old alias. A recovery/export mechanism must be designed and tested before persistent user data is entrusted to this arrangement.

## 8. Database versus object encryption

SQLCipher protects database pages and database journals. It does not encrypt arbitrary external archive files or blobs stored outside the database. Large object files therefore need a separate, context-bound authenticated-encryption design if they are stored separately.

Avoid double-encrypting all database fields by default. Use a separate object-encryption layer only where the threat model and storage boundary justify it. If encrypted objects are referenced by database metadata, bind ciphertext to immutable object identity, version, module/tenant scope and format using authenticated associated data, while keeping those AAD values non-secret.

## 9. Required next investigations

- Verify exact Android tag tree and both submodule pointers.
- Verify tag signatures and release artifact/AAR checksums.
- Extract full source and binary SBOM, native libraries and all licences/notices.
- Resolve dependency graph under the actual target Gradle/AGP/Kotlin versions without changing the project.
- Inspect native ABI contents and API-level runtime assumptions.
- Inspect SQLCipher page format, PRAGMA defaults, temp-store configuration, WAL/journal behaviour and logging.
- Verify wrong-key, corruption, tamper, rollback, rekey and interrupted migration behaviour.
- Design Keystore wrapper lifecycle, alias/versioning, backup exclusions, device migration and user-controlled recovery.
- Evaluate 4.22.0 stable versus v5.0.0-rc.1 compatibility and migration without adopting the RC.
- Test on API 28/29 and physical Redmi only after research, design and explicit test approval.

**Current result:** SQLCipher Android 4.22.0 is a plausible candidate for encrypted structured persistence. It is not yet selected or adopted.


## 10. Notice discrepancy to resolve

The Android tag's checked-in LICENSE text carries the copyright range 2008-2023, while Zetetic's current Community Edition guidance specifies the user-facing notice as Copyright (c) 2008-2026, ZETETIC, LLC. Before distribution, reconcile the precise notice and complete license text required for the 4.22.0 package with Zetetic's current official licensing page and the complete dependency/provider notices. Do not silently choose one year range or omit the current vendor requirement.


## 11. Exact release tree, submodules and provenance cross-check

The Android tag tree was independently enumerated at commit `3645fc3dd799365fffa611a16132887f479a0631`. It is not sufficient to record only the repository release commit; the nested native sources are fixed by Git submodule gitlinks.

The signed Android release tag:
- Tag object: `602be79960007865aaae2ffba5c167f14e1d14b0`
- Tag: `v4.22.0`
- Target commit: `3645fc3dd799365fffa611a16132887f479a0631`
- GitHub tag verification: valid.
- The Android release commit itself is reported unsigned by the GitHub commit-verification endpoint. This is not contradictory: the annotated tag signature authenticates the tag-to-commit reference; the commit object does not itself carry a commit signature.

Exact native submodule gitlinks in that release tree:
- SQLCipher core: `9c847bda1c2a24f1fdec634399529253163766fc`
- SQLCipher LibTomCrypt fork: `476a9579ae94f32b9ea9e2747bfb04b302370259`

The SQLCipher core release tag is also a valid signed annotated tag:
- Tag object: `54a50980874f60f7dc135f0769d99ff1ffd2db9d`
- Target commit: `9c847bda1c2a24f1fdec634399529253163766fc`
- GitHub tag verification: valid.
- The target commit object is reported unsigned. Again, tag signature and commit signature are separate evidence.

The LibTomCrypt fork commit is unsigned according to GitHub's verification endpoint. Its commit metadata identifies an original author dated 2019-10-03 and a Zetetic committer dated 2026-03-11. This is a fixed, reviewable source pin, but it does not have the same signed-tag evidence as the two SQLCipher release tags. Record that difference; do not turn it into an automatic rejection without evaluating the exact source, change history and build artefact correspondence.

The Android release tree is not truncated. Its `.gitmodules` file names only the SQLCipher core and LibTomCrypt submodules. The two exact gitlink SHAs above match the submodule commits fetched independently.

## 12. Native provider scope versus source/build breadth

The pinned SQLCipher core's `src/crypto_libtomcrypt.c` was inspected. Its SQLCipher provider adapter registers and calls:
- AES cipher descriptor;
- SHA-512, SHA-256 and SHA-1 hash descriptors;
- Fortuna PRNG;
- HMAC;
- PBKDF2 (PKCS #5 algorithm 2);
- AES-CBC encrypt/decrypt.

The adapter's reported cipher is AES-256-CBC. The adapter does not call LibTomCrypt's ECC signing functions. This supports the maintainer's statement about the narrow algorithm operations SQLCipher itself invokes through this adapter.

However, the Android `libtomcrypt/Android.mk` source list is much broader than those operations. It lists numerous cipher, hash, MAC, public-key, RSA/ECC, stream-cipher and test-related source files, including `ltc_ecc_mulmod_timing.c`. The file is built as a static library. The final set of object code retained in the published shared library depends on the archive/linker behaviour and build flags; the source list alone does not prove that every listed algorithm is present in the final AAR's `libsqlcipher.so`.

Therefore keep three separate inventories:
1. source files compiled into the LibTomCrypt static archive;
2. object members actually pulled into the final shared library;
3. exported/reachable native symbols and operations available to the application.

The final AAR/native binary inventory is still required before drawing conclusions about binary attack surface, code size or whether unused algorithms are stripped. Do not infer either that every listed algorithm is callable by the app or that all unused code is removed.

The pinned LibTomCrypt fork's LICENSE offers dual terms: public-domain dedication and WTFPL v2. The actual notice/attribution treatment and any upstream/vendor-specific obligations must be included in the full component notice audit. SQLCipher core also carries a separate SQLite public-domain notice and an autosetup BSD-style build-script licence. These must not be collapsed into one generic "SQLCipher BSD" label.

## 13. Build-system provenance and reproducibility observations

The exact Android v4.22.0 source tree declares:
- Android Gradle Plugin 9.3.0;
- KSP 2.3.10;
- Gradle wrapper 9.5.0, with a pinned distribution SHA-256 in its wrapper properties;
- Gradle daemon JVM toolchain version 25;
- Java compile toolchain 17;
- Android NDK 25.2.9519653;
- minSdk 23 and compile/target SDK 36;
- AndroidX SQLite 2.7.0.

The vendor source-build environment is not automatically the consumer's minimum toolchain. In particular, consuming a published AAR does not require reproducing every plugin used to build the vendor's source project. Nevertheless, a source rebuild intended to reproduce the release must account for its wrapper, daemon JDK, AGP, KSP, JDK toolchain, NDK, submodules, generated amalgamation and environment.

The SQLCipher Android Gradle task can generate SQLite/SQLCipher amalgamation files from the pinned core submodule when generated files are absent. Its generation task runs the core configure script with `--with-tempstore=yes --disable-tcl`, then make targets to generate `sqlite3.c` and `sqlite3.h`. This is a material build input, not just a convenience script. A reproducible source build must pin and verify the generated outputs and the exact configure/build environment.

The Android native build sets 16-KiB maximum and common page-size linker flags and enables flexible page sizes. This is relevant to modern Android packaging and should be preserved in any independently reproduced build unless a deliberate, tested change is made.

No vendor source build was executed during this inspection. No AAR was downloaded, unpacked or inspected. The source and dependency investigation remains open.

## 14. Licensing notice reconciliation — refined

The checked Android tag's root LICENSE carries `Copyright (c) 2008-2023, ZETETIC LLC`. The pinned SQLCipher core tree's LICENSE carries `Copyright (c) 2025, ZETETIC LLC`. Zetetic's current Community Edition licensing page specifies the user-facing notice `Copyright (c) 2008-2026, ZETETIC, LLC` and explicitly requires the complete license text plus additional notices for integrated/dependent components.

These are three distinct observed texts from three distinct locations. The exact required distribution notice must be confirmed against the current official Community Edition instructions and package composition. Do not assume the Android root LICENSE alone is the complete notice set, and do not silently rewrite upstream licence files. Keep verbatim upstream texts in the research evidence and prepare the product's consolidated user-accessible notices only after the full dependency inventory is complete.
