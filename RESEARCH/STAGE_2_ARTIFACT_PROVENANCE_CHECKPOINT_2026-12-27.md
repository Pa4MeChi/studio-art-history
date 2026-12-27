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
