# Stage 2 Artifact Provenance Checkpoint — 2026-12-27

**Status:** research checkpoint only. The actual binary packages have not been downloaded or inspected in this environment. No dependency has been adopted.

## SQLCipher Android 4.22.0

### New security-advisory context
A Zetetic Community discussion dated 2026-12-23 asks whether the Community artifact is affected by CVE-2026-146431, described there as a LibTomCrypt ECDSA timing side channel. The post supplies an AAR SHA-256 value of:

a3e7a7b853436fb00114b27e3e61724b1fe8dc67a03cdc24f62047d235839615

This is a hash reported by the discussion author. It has not yet been independently recomputed from a downloaded artifact, and should not be treated as an independently authenticated publisher checksum.

A Zetetic maintainer replies that SQLCipher libraries using the LibTomCrypt provider are not affected because the vulnerability concerns LibTomCrypt's ECDSA signing implementation, while SQLCipher uses the provider for AES-CBC, HMAC, PBKDF2 and random-number generation and does not call ECDSA. This is useful maintainer applicability evidence, not a substitute for inspecting the actual packaged native libraries, linked objects, exported/reachable symbols, or a formal VEX/SBOM statement tied to the artifact.

Contextual disposition:
- Do not reject SQLCipher solely because its LibTomCrypt source tree includes ECDSA-related code.
- Do not infer binary reachability from the provider's source list.
- Verify the exact AAR hash independently; inspect all ABI shared objects, ELF symbols, dependencies, build IDs, 16-KiB alignment and symbol stripping.
- Trace the release's exact LibTomCrypt submodule commit and object inclusion into the final shared libraries.
- Record the vendor's statement as a scoped claim and preserve the residual binary-verification question.

### Maven metadata
Current Zetetic Android Community documentation lists:
- net.zetetic:sqlcipher-android:4.22.0
- androidx.sqlite:sqlite:2.7.0

The 4.22.0 package page and current vendor documentation corroborate the coordinate and integration dependency. The exact 4.22.0 POM, Gradle module metadata, artifact checksums/signatures and complete resolved dependency graph still need to be acquired from an authoritative artifact endpoint and checked locally. A search result for the older 4.21.0 POM is not evidence for 4.22.0 metadata.

A network attempt to retrieve the AAR from Maven Central was blocked by DNS/network unavailability in this research environment. No claim of AAR inspection, binary analysis or checksum verification is made.

## Tink Android 1.24.0

Maven Central's package record identifies com.google.crypto.tink:tink-android:1.24.0 and exposes its POM. The exact package file, source correspondence, artifact hash/signature, module metadata and complete transitive graph remain to be acquired and compared against the pinned source tree. The previously recorded direct dependencies remain provisional until exact metadata and dependency resolution are independently verified.

## Next artifact-provenance work

1. Obtain the exact SQLCipher 4.22.0 AAR, POM, Gradle module metadata and checksum/signature material from a verifiable source.
2. Independently compute SHA-256; compare with the discussion-reported AAR hash.
3. Extract AAR contents and inspect each ABI .so: ELF class/machine, build ID, needed libraries, exported/dynamic symbols, relocations, symbol stripping, page alignment and packaged notices.
4. Determine which LibTomCrypt objects/symbols are actually linked and reachable; reconcile with the vendor's narrow-use statement and CVE applicability.
5. Reconstruct the source-build inputs, including submodules, generated SQLite amalgamation, compiler/linker flags, NDK and toolchain versions; compare reproducibility where possible.
6. Obtain exact Tink 1.24.0 artifact and metadata; inspect packaged classes, dependency graph, notices and source correspondence.
7. Only after these checks, continue the key hierarchy, alias lifecycle, rotation, recovery, corruption and backup/restore investigation.

No source code has been copied, no artifact executed, no dependency added, no model weights downloaded and no implementation begun.


## Community verification update — 2026-12-28

The exact SHA-256 string above was searched independently across indexed public sources. The matching occurrence located was the original Zetetic Community discussion author’s post. No independent second-party recomputation or publisher-issued checksum record matching this digest was located in the searches performed.

The string is syntactically a 64-character hexadecimal SHA-256 digest. Syntax is not verification. It remains an attributed community-supplied value, not an authenticated publisher checksum and not an independently confirmed digest.

The maintainer's reply in the same discussion states that SQLCipher's LibTomCrypt provider use does not call the vulnerable ECDSA signing implementation. This is primary vendor applicability evidence, but does not prove the final AAR's native linkage or replace binary inspection.

A separate release-signature discussion records the maintainer's confirmation that the 4.22.0 tag was signed with the vendor's release-signing key. The current GitHub release page reports the tag as verified (key ID `0CB99EE267FD0322`). Tag-signature verification authenticates the tagged source reference, not the Maven AAR bytes.

Additional learning sources located:
- Official Android implementation: https://github.com/sqlcipher/sqlcipher-android
- SQLCipher core: https://github.com/sqlcipher/sqlcipher
- Upstream Android tests: https://github.com/sqlcipher/sqlcipher-android-tests
- Upstream-associated connection-pooling reproducer: https://github.com/sqlcipher/sqlcipher-android-connection-pooling-test
- Legacy Android binding: https://github.com/sqlcipher/android-database-sqlcipher
- Signal's light fork (older visible README version): https://github.com/signalapp/sqlcipher-android
- Swift source integration: https://github.com/skiptools/swift-sqlcipher
- Upstream Room transaction/connection-pooling issue #102: https://github.com/sqlcipher/sqlcipher-android/issues/102

These repositories and discussions are learning/reference evidence only. None establishes independent verification of the 4.22.0 Maven AAR hash.

The existing vendor forum topic already asks the maintainers the relevant CVE applicability and artifact questions. No duplicate public issue was opened. The thread should be revisited for later independent confirmations.

## Provisional disposition — 2026-12-28

At the user's explicit direction, Stage 2 is provisionally closed at the research/design level. The artifact retrieval and binary inspection gates remain open and are deferred to the authorised build-and-validation campaign. This is not a claim that the AAR or Tink JAR has been downloaded, inspected, hashed or reproduced.

Before production adoption/release, independently obtain and hash the exact publisher artifacts; inspect the AAR's native libraries and ABI contents; verify ELF metadata, symbols, dependencies, build IDs and 16-KiB alignment; reconcile source/build inputs; and inspect the Tink artifact and dependency metadata. Keep the reported community digest as secondary attributed evidence until independently matched.
