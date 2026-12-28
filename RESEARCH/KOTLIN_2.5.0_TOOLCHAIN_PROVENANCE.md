# Kotlin/JVM 2.5.0 toolchain provenance

**Review date:** 2026-12-28  
**Selected compiler:** Kotlin/JVM 2.5.0 stable  
**Runtime requirement:** JDK 17 or later  
**Bytecode target:** JVM 17  
**Status:** Version and vendor-published SHA-256 are pinned. CI has downloaded the official archive and verified its bytes against that published digest. This is vendor-digest verification, not an independent rebuild, source-to-binary correspondence proof or reproducible-build result.

## Why this version

The official Kotlin release documentation lists 2.5.0, released 2026-12-02, as the latest stable release on this review date. Kotlin 2.5.20-Beta1 is a preview and is not selected for the construction baseline.

Kotlin/JVM is a stable compiler target and produces Java-compatible JVM bytecode. This permits new Kotlin modules to consume the existing Java 17 Stage 3 and Stage 4 contracts without rewriting them.

## Artifact identity

- Project: JetBrains Kotlin
- Release: `v2.5.0`
- Official release page: https://github.com/JetBrains/kotlin/releases/tag/v2.5.0
- Standalone compiler archive: `kotlin-compiler-2.5.0.zip`
- Official asset SHA-256 published in GitHub release metadata: `eed3e0c994d7588d27f74e80c5623a97118006d78ed2c5bb756af97903815a27`
- Compiler project licence: Apache License 2.0, with separately identified third-party components and notices in the upstream licence directory.

The digest above is the release publisher's stated digest. CI's sha256sum --check confirms that the downloaded bytes match that vendor-published digest and fails closed on mismatch. This does not independently reproduce the digest, establish a reproducible build, or prove that the compiler binary was built from the exact reviewed source commit.

## Compatibility constraints

- Run the compiler on JDK 17 or later. Kotlin 2.5.0 raises the minimum compiler runtime JDK to 17.
- Compile new code with an explicit JVM 17 target and restrict the JDK API surface to Java 17 where supported by the compiler invocation.
- Keep the existing Java 17 modules unchanged during Stage 5.
- Do not infer Android API compatibility from JVM 17 compilation.
- Do not use Kotlin 2.5.20-EAP/Beta artifacts in the reviewed baseline.

## Licence and third-party notices

The Kotlin project states that Kotlin is distributed under Apache-2.0. Its licence directory separately identifies third-party components and their licences. If the compiler distribution is only used as a CI build tool and is not redistributed with the repository's runtime product, that use does not make the compiler's entire third-party component set a runtime dependency of this project. If any compiler/runtime files are redistributed, inspect the exact archive contents and preserve all required notices.

No Kotlin compiler source code has been copied into this repository. Selecting the compiler as a build tool is not code adoption.

## Verification record

Pending:
1. Download the exact official release asset.
2. Verify SHA-256 against the pinned vendor digest.
3. Inspect archive contents and bundled notices.
4. Run `kotlinc -version` and a minimal JVM 17 compile on JDK 17.
5. Record CI run, compiler output, actual downloaded archive digest and reviewed commit.

## Sources

- Kotlin release history: https://kotlinlang.org/docs/releases.html
- Kotlin 2.5.0 release and asset metadata: https://github.com/JetBrains/kotlin/releases/tag/v2.5.0
- Kotlin command-line compiler: https://kotlinlang.org/docs/command-line.html
- Kotlin/JVM bytecode and compiler options: https://kotlinlang.org/docs/compiler-reference.html
- Kotlin 2.5.x compatibility guide (JDK 17 minimum compiler runtime): https://kotlinlang.org/docs/compatibility-guide-25.html
- Kotlin project licence and third-party notices: https://github.com/JetBrains/kotlin/tree/master/license
