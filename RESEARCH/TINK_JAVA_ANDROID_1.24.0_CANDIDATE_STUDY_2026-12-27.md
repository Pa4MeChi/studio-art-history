# Google Tink Java/Android — Candidate Study 01

**Research date:** 2026-12-27  
**Candidate:** Tink Java / Android 1.24.0  
**Pinned source tag:** v1.24.0  
**Annotated tag target commit:** e0367100a393d8d08bdd9a24a3c33d9d3fa1001b  
**Immediate parent / version-tagging commit:** 2454497f60ef85f65888d5ff90a8316c4ce19337  
**Disposition:** candidate under investigation; not adopted, built, or integrated.

## 1. Purpose and correct scope

Tink is a cryptographic API library that exposes reviewed primitives for authenticated encryption, signatures, MACs, hybrid encryption, deterministic AEAD, streaming AEAD and related operations. It helps applications use cryptographic constructions through safer, higher-level interfaces.

Tink is not a database engine, database page format, general policy/permission manager, OS sandbox, key escrow service or automatic disaster-recovery system. It does not decide which module should be trusted or which operation is authorized. Those are application architecture responsibilities.

SQLCipher and Tink therefore behave differently because their jobs differ:
- SQLCipher integrates encryption and page authentication into SQLite's database pager/storage path.
- Tink supplies cryptographic primitives and keyset abstractions that an application applies to selected data, messages, objects, identities or signatures.

They can complement one another, but neither substitutes for the other.

## 2. Pinned source and licensing

- Repository: tink-crypto/tink-java
- Tag: v1.24.0
- Tag commit: 2454497f60ef85f65888d5ff90a8316c4ce19337
- Release shown by GitHub: 2026-10-16.
- Source LICENSE: Apache License 2.0.
- Maven Android artifact: com.google.crypto.tink:tink-android:1.24.0.
- Java core artifact: com.google.crypto.tink:tink:1.24.0.

Apache-2.0 permits source/binary redistribution and modification subject to the licence, copyright, NOTICE (if present), modified-file notices and patent terms. Preserve the actual tag's LICENSE and NOTICE materials and audit bundled/transitive dependencies independently.

## 3. Android compatibility

Google's current setup guide identifies Tink 1.24.0 as current Java/Android release:
- Tink Android fully supported from API 24;
- most components expected to work from API 23;
- JWT uses java.util.Optional and requires API 24 unless desugaring is used;
- some Streaming AEAD seekable channel APIs require API 24;
- Google says Android tests run on internal infrastructure.

The user's API 28 baseline and Redmi API 29 exceed the stated full-support minimum. This is a compatibility match, not physical-device runtime proof. The current project JDK 17 exceeds Tink Java's JDK 11 baseline.

## 4. Android artifact dependency observations

The published tink-android:1.24.0 POM identifies Apache-2.0 and these declared dependencies:
- androidx.annotation:annotation-jvm:1.8.2
- com.google.code.findbugs:jsr305:3.0.2
- com.google.code.gson:gson:2.13.2
- com.google.errorprone:error_prone_annotations:2.41.0

These are the artifact's direct POM dependencies. The fully resolved transitive dependency graph, Android packaging and duplicate-class/size impact must still be resolved and checked against the target build. Do not assume the POM's direct list is the complete dependency tree.

The tink JVM artifact is not automatically interchangeable with tink-android; use the Android artifact for Android integration and verify its source, metadata and API support.

## 5. Primitives and contextual suitability

| Need | Tink primitive | Potential role in our system |
|---|---|---|
| Encrypt and authenticate small structured objects | AEAD | Metadata records, scoped tokens or small sensitive payloads |
| Encrypt large external files/streams | Streaming AEAD | Archive objects or media stored outside the database |
| Sign manifests or release metadata | Digital Signature | Artifact provenance and update manifest verification |
| Authenticate messages between peers sharing a secret | MAC | Internal session/message authentication |
| Encrypt to a recipient's public key | Hybrid Encryption | Controlled exchange where sender should not hold recipient's private key |
| Deterministic authenticated encryption | Deterministic AEAD | Narrow cases requiring deterministic ciphertext; leaks equality/repetition |
| Derive pseudorandom scoped identifiers | PRF | Stable but non-reversible identifiers where justified |

The primitive should be selected by the actual data flow and threat model, not because one library offers many choices.

Associated data is authenticated but not encrypted. It can bind ciphertext to object ID, module ID, record type, version and tenant/context. Do not place secrets in AAD. AAD must be canonical, versioned and reconstructed exactly during decryption.

Streaming AEAD is relevant for large external objects. It encrypts in segments bound to stream position; segments cannot be freely reordered or transplanted. Modifying an object requires re-encrypting the stream. This is a poor fit for random in-place edits, but a plausible fit for immutable archive objects. Its AAD is not confidential.

## 6. Keysets, rotation and important wire-format caution

Tink keysets contain multiple keys for one primitive, each with an ID and status, and one primary key used for new operations. Older enabled keys remain available for decrypt/verify during rotation. A safe staged rotation generally distributes the new key to all readers before making it primary for writers.

A key ID/output prefix is a lookup hint, not authenticated proof of which key produced a ciphertext or signature. The prefix can be rewritten. Verification must rely on the actual cryptographic operation and trusted keyset/provenance, not the prefix alone.

Tink's keyset model helps with rotation but does not make key loss recoverable. The application still needs a durable, protected keyset-storage and recovery plan. Keysets must not be stored in cleartext by accident.

## 7. Android Keystore integration: critical finding

The pinned Tink 1.24.0 source contains AndroidKeysetManager, but its own class documentation says it is not recommended and directs users to AndroidKeystore instead.

The warning is consequential:
- AndroidKeysetManager persists keysets in private SharedPreferences.
- Its documented opportunistic Android Keystore integration can disable Keystore on self-test/provider failure.
- In that case, it can store the keyset in cleartext.
- If an existing master key is present but unusable, it throws rather than safely recreating it, because doing so would strand existing encrypted data.
- This is not an acceptable silent fallback for our encrypted-storage baseline.

The newer AndroidKeystore class exposes a direct Android Keystore-backed AEAD interface. Its source documentation notes:
- Android API 23+;
- its methods are not thread-safe;
- Android Keystore has limited parallel request capacity;
- too many concurrent operations may fail;
- the low-level generateNewAes256GcmKey(alias) method overwrites an existing key under the same alias;
- missing or unusable aliases fail rather than recovering old ciphertext.

An important distinction is required: the overwrite warning belongs to the low-level AndroidKeystore key-generation method. AndroidKeysetManager's own first-use path calls AndroidKeysetManagerKmsClient.generateKeyIfNotExist(), which checks hasKey(alias) and generates only when absent. It does not deliberately overwrite an existing alias in that path. The manager's other documented fallback and cleartext behaviours remain separate concerns.

Consequences:
1. Never infer that every Tink Android API overwrites aliases; trace the exact call path.
2. Never blindly call the low-level key-generation method on an existing alias.
3. Use explicit alias/version state and serialize or tightly bound concurrent Keystore operations.
4. Treat missing, invalidated or unusable keys as a lock/quarantine/recovery event.
5. Never silently fall back to plaintext keyset storage.
6. Test on actual supported device classes; a library self-test or API level alone does not prove hardware backing or reliability.
7. Consider direct Android Keystore use for a wrapping key, with Tink keysets stored only as authenticated ciphertext in app-private storage, but validate the exact API and serialization flow before selecting it.

This finding is a reason to study Tink carefully, not a reason to reject its primitives wholesale.

## 7A. Alias semantics and the contextual meaning of the overwrite warning

The pinned v1.24.0 source was inspected directly at the tag for:
- AndroidKeysetManager.java (blob SHA 09ce7521bd25bc63abfaf215cd1f44d4fc5a79d4)
- AndroidKeystore.java (blob SHA 280db39a61e550991d25e766e59b4545cb1952fe)
- AndroidKeystoreKmsClient.java (blob SHA dc8a2ee88b1e8d64d090084d9b23cbc5d21c9a93)

An Android Keystore alias is a non-empty identifier naming an entry in the Android Keystore. It is not the key bytes, not a payload slot, and not a general-purpose empty placeholder. Android's KeyGenParameterSpec.Builder explicitly requires the alias to be non-null and non-empty. For this Tink helper, the named entry is a 256-bit AES-GCM key configured for encryption and decryption. The key material is held by Android Keystore and is not exposed as ordinary application data.

The overwrite warning describes a destructive replacement of the key entry identified by that alias. It is not a harmless assignment of a null/empty value. If the old key wrapped a Tink keyset, replacing it makes that previously encrypted keyset undecryptable unless an independently designed recovery/rotation path exists. It may be useful for a deliberately disposable test identity or a planned key replacement after all dependent data has been migrated and verified; it is not a safe shortcut for a live wrapping key.

The exact v1.24.0 AndroidKeysetManager flow is contextual:
- On first use, if the SharedPreferences keyset is absent, it attempts to obtain/create the master key and then creates a new Tink keyset.
- The KMS client's generateKeyIfNotExist() checks whether the alias exists and only generates when absent.
- If the alias is newly generated but Keystore self-test/use fails, AndroidKeysetManager can disable Keystore and write the Tink keyset in cleartext. Its isUsingKeystore() method reports whether masterAead is non-null; an application would have to check this explicitly, and a secure design should reject the resulting state rather than proceed as though protection succeeded.
- If the alias already exists but is unusable, the manager throws rather than replacing it, because old encrypted keysets may depend on it.
- When reading an existing keyset, the manager attempts Keystore decryption and contains a legacy cleartext parse fallback for compatibility scenarios. That fallback is a distinct risk from alias generation and must be considered independently.
- The direct AndroidKeystore API is not thread-safe. The KMS client adds its own static lock around some operations, but callers of AndroidKeystore directly must supply their own serialization. The manager's synchronized builder/global lock does not make every direct AndroidKeystore call thread-safe.

The empty-alias hypothesis is resolved for the public Android API: an empty alias is invalid. An alias can be absent from the Keystore, but that is a missing entry, not an empty key. These states must never be conflated.

### Contextual disposition

Do not reject Tink or its direct Keystore adapter solely because the low-level API permits overwrite. Also do not adopt AndroidKeysetManager's fallback merely because it preserves forward progress. Its performance/convenience objective does not satisfy our required confidentiality invariant if keyset material is silently written in cleartext.

The candidate strategy is to preserve fast paths without weakening the invariant:
- Predefine typed records for expected operations, module identity, key aliases, key purpose, key profile/version and health evidence.
- Distinguish accepted/active values from held, unknown, malformed, duplicate, stale and rejected values. A missing or invalid value is not silently converted to a valid-looking null/default.
- Keep separate bounded queues/ledgers for accepted work and quarantined/held observations. The operational path can continue for independent safe work while a suspect item is isolated.
- Use a cheap deterministic validation gate before expensive cryptographic or storage operations; then authenticate and revalidate at the enforcement boundary.
- Rate-limit and bound parsing, retries, queue depth and expensive verification to reduce brute-force/resource-exhaustion exposure.
- Treat false positives as recoverable review states, not silent data deletion. Preserve minimal redacted evidence and provide a controlled recheck/release path.
- Do not allow an untrusted input to choose or overwrite a trusted alias. Alias allocation must be deterministic from trusted installation/module/key-purpose state or use a collision-resistant generated identifier with a durable registry and explicit lifecycle.
- Key replacement is a rotation/migration transaction: create a new versioned alias, validate it, rewrap dependent keysets/data, verify all required reads, atomically promote the new version, retain the old key for the defined recovery window, and only then retire it.

This is a provisional contextual assessment, not a selection decision. Exact alias lifecycle, AndroidKeysetManager compatibility fallback, key metadata inspection, concurrency and device-specific failure modes remain in the Stage 2 investigation.

## 8. Key storage, backup, loss and recovery

Android Keystore is designed to keep key material non-exportable and can bind keys to TEE/StrongBox where supported. Hardware security level must be queried; it must not be inferred from Android API level or device brand. StrongBox is optional, slower and supports a narrower algorithm set.

Android Keystore key-use authorizations are fixed at key creation/import. Authentication requirements, biometric invalidation, device-unlock conditions and StrongBox requirements therefore need deliberate policy before key generation.

Potential failure cases:
- Keystore key unavailable, invalidated, deleted or overwritten;
- biometric enrollment or lock-screen change under authentication-bound policies;
- hardware provider/StrongBox unsupported or unavailable;
- device replacement or restored application data without a usable key;
- concurrent Keystore operations rejected;
- encrypted keyset corruption or mismatched master key;
- rotation interrupted between adding, distributing and promoting a key;
- old ciphertext retained after key retirement.

A key that becomes unavailable must not be regenerated under the same identity and treated as if old ciphertext remains recoverable. A separate user-controlled recovery/export process may be required for cross-device migration. Backup policy must explicitly account for the fact that encrypted application data and device-bound Keystore keys have different lifecycles.

## 9. Signatures, module identity and cryptographic agility

The module architecture needs several distinct trust layers:
- release/build signing of artifacts and manifests;
- installed module identity;
- peer/session authentication;
- message integrity/confidentiality;
- user/device identity and any optional attestation.

Do not embed a private module-signing key in public source or a distributed APK. Android app signing authenticates the app package lineage; it does not automatically give every internal module an independent runtime identity. Runtime module identities may require installation-scoped keys protected by Android Keystore, subject to actual device assurance.

Tink's Java support matrix lists ECDSA, Ed25519, RSA signatures and newer post-quantum signature types (including ML-DSA and SLH-DSA) for Java, but algorithm availability in a library is not equivalent to Android Keystore hardware support. Algorithm/provider, API level, hardware backing, cross-platform interoperability and long-term migration must be tested separately.

A versioned cryptographic profile should declare preferred and accepted suites, minimum security level, key purpose, key ID, provenance, validity and migration/deprecation policy. Negotiation must be authenticated and downgrade-resistant. Do not make one algorithm a permanent hard-coded default, and do not accept arbitrary algorithms from peers.

## 10. SQLCipher and Tink together

Potential division of work:
- SQLCipher: encrypted relational database pages, journal/WAL pages and structured transactional state.
- Tink AEAD: small independent encrypted records where field/object-level separation is justified.
- Tink Streaming AEAD: large immutable external archive objects/media.
- Tink Digital Signature: signed manifests, provenance records or update packages.
- Tink MAC: authenticated messages within an established shared-secret session.

Avoid unnecessary double encryption. Avoid storing raw object keys inside SQLCipher rows unless separately wrapped and access-controlled. A database row that references an encrypted object should bind the object's immutable identity, version, digest and encryption profile. The database transaction and object-write transaction need a recoverable staged-write protocol.

## 11. Required next investigations

- Resolve exact Gradle dependency graphs, POM metadata and packaged classes/native libraries.
- Inspect all source and third-party licences/NOTICE files at pinned tags.
- Verify release signatures, Maven checksums and artifact-to-source correspondence.
- Evaluate Tink primitives actually needed by the public module set and compare Java/Android support.
- Inspect direct AndroidKeystore APIs, key alias semantics, key invalidation, thread limits and hardware-backed assurance.
- Define key hierarchy, wrapping format, AAD schema, rotation, revocation, backup, restore and user-controlled recovery.
- Compare SQLCipher v4 stable and v5 RC without production adoption of the RC.
- Test API 28/29 runtime behaviour and device-specific native/Keystore properties only after design review and explicit test approval.

**Current result:** Tink 1.24.0 is a promising candidate for selected cryptographic primitives and cryptographic agility. AndroidKeysetManager's fallback behaviour is not suitable as an assumed secure default. Tink is not yet selected or adopted.


## 12. Exact tag and source provenance cross-check

A direct Git reference inspection identified an important precision correction to the initial record.

- Tag ref: `refs/tags/v1.24.0`
- Annotated tag object: `284b678cb7bd017236a93f996309e5a80205b91d`
- Tag object points to commit: `e0367100a393d8d08bdd9a24a3c33d9d3fa1001b`
- Immediate parent / version-tagging commit: `2454497f60ef85f65888d5ff90a8316c4ce19337`
- Tag object's GitHub verification: unsigned / unverified.
- Target commit's GitHub verification: unsigned / unverified.
- The target commit message is "Update encrypted Maven Central Token"; it is a child of the version-tagging commit. The release tag therefore includes this follow-up commit, not merely the parent version-tagging commit.

The earlier study metadata identified `2454497...` as the tag commit. That was imprecise. The exact annotated tag target is now corrected to `e036710...`; `2454497...` is retained as its immediate parent and the commit that updated the version metadata. Files fetched using the `v1.24.0` tag ref were read from the actual tag target.

This does not establish that the release is malicious or unusable. It means the tag does not provide a verified cryptographic signature through GitHub's verification result. The exact source tree remains content-addressed by its commit/tree/blob SHAs, but artifact-to-source correspondence and Maven publication provenance require separate verification. Do not equate a Git SHA with a publisher signature or assume that the Maven artifact was built from this exact tree without evidence.

The repository root at the pinned tag includes Apache-2.0 LICENSE material. No separate root NOTICE file appeared in the inspected root tree. The full licence/notice inventory still needs to cover source-level embedded notices and transitive/packaged dependencies.


## Targeted follow-up: Ed25519 on Android API 28/29 (2026-12-29)

### Problem found in the Stage 5 reference implementation

The new JVM reference ticket/approval verifiers use `Signature.getInstance("Ed25519")`. Android's official `java.security.Signature` algorithm table lists Ed25519 as supported from API level 33, so this direct JCA implementation is not a valid API 28/29 deployment provider. It remains a JDK 17 contract-test implementation only. See the [Android Signature API reference](https://developer.android.com/reference/java/security/Signature).

### Pinned Tink v1.24.0 source inspection

Source tag: `v1.24.0`, target commit `e0367100a393d8d08bdd9a24a3c33d9d3fa1001b`.

Relevant source files inspected at that tag:

- `src/main/java/com/google/crypto/tink/subtle/Ed25519Verify.java`
- `src/main/java/com/google/crypto/tink/subtle/Ed25519Sign.java`
- `src/main/java/com/google/crypto/tink/signature/internal/Ed25519VerifyJce.java`
- `src/main/java/com/google/crypto/tink/signature/internal/Ed25519SignJce.java`
- `src/main/java/com/google/crypto/tink/signature/SignatureConfig2026.java`

Observed implementation path:

1. Tink's Ed25519 verification attempts its JCE implementation when Conscrypt is available.
2. If that provider path throws a `GeneralSecurityException`, `Ed25519Verify.create` falls back to Tink's pure-Java `Ed25519.verify` implementation.
3. Signing follows the corresponding JCE-then-pure-Java fallback.
4. `SignatureConfig2026` registers Ed25519 signer/verifier primitives and key serialization/parsing through Tink's configuration/keyset APIs. Application code should use the supported high-level keyset/primitive interfaces rather than directly depending on `com.google.crypto.tink.subtle` internals.
5. The source marks Ed25519 as not FIPS-compatible. The Studio must not make a FIPS compliance claim on this basis.

Google's current Tink Java setup documentation says `tink-android` is fully supported from API 24 (most parts are expected to work from API 23). Tink v1.24.0 is therefore a strong candidate for the Studio's API 28/29 signature provider. See [Tink Java setup](https://developers.google.com/tink/setup/java).

### Dependency and adoption decision

**Decision: keep Tink as the leading candidate, but do not add it yet.** The source path is promising and avoids relying on Android's API-33-only JCA Ed25519 provider. Before adoption we still require:

- exact Maven artifact/JAR and POM checksum capture;
- source-JAR and published-binary correspondence inspection;
- dependency/licence/SBOM reconciliation for the exact published artifact;
- a small adapter using Tink's supported keyset/primitive API, not its internal subtle classes;
- API 28 and API 29 runtime tests on representative Android runtimes, with no silent fallback to an unreviewed provider.

No Tink dependency has been added to the public repository. The existing JCA Ed25519 implementation remains a JVM reference only. This follow-up reopens only the Android Ed25519 provider question; it does not reverse the Stage 2 decision to defer artifact inspection until a concrete dependency adoption is proposed.
