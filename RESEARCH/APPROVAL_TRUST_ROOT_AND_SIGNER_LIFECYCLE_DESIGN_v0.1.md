# Approval trust-root and signer lifecycle design v0.1

**Status:** Design baseline now partially implemented as bounded JVM contracts and contract tests in the Stage 5 feature branch. This does not establish production key custody, rollback resistance, Android Keystore support or security qualification.  
**Scope:** Public Studio Art History repository only.  
**Date:** 2026-12-28

## 1. Purpose and security boundary

The existing `SignedApprovalVerifier` verifies Ed25519 signatures against a caller-supplied in-memory map of public keys. That proves only that a signature matches one of the keys supplied by the current caller. It does not establish who authorised those keys, whether a key has been revoked, whether the registry has been rolled back, or whether the signer is entitled to issue approvals.

This design adds an authenticated trust chain without placing private signing material in source control, GitHub Actions secrets, repository files, or ordinary application configuration.

A valid approval requires all of the following:
1. A valid request-bound approval signature.
2. A signer public key present in an authenticated, currently valid trust manifest.
3. A manifest signed by an explicitly pinned trust anchor.
4. A manifest generation accepted by a state store with a declared rollback-resistance capability.
5. A signer whose usage, validity interval and revocation state permit the approval at its signed issuance time and current verification time.
6. A separate application-level record that the required human consent/approval interaction actually occurred.

Cryptographic verification is not proof that a human saw or understood an approval prompt. The UI/consent-capture mechanism is a separate requirement.

## 2. Key roles: never conflate them

| Role | Purpose | Private-key custody |
|---|---|---|
| Offline root authority | Signs trust manifests and signer lifecycle changes | Offline, user-controlled, separately backed up |
| Approval signer | Signs short-lived, request-bound approval statements | Dedicated signing device or platform-protected key; never the root key |
| Application verifier | Verifies manifests and approval statements | Contains only the pinned root public key and accepted public registry |
| Repository/CI identity | Authenticates source-control operations and build workflows | Separate GitHub/CI identity; not an approval signer |
| Release provenance identity | Attests build outputs and provenance | Separate build-attestation trust domain |

The root private key must never be generated in CI, committed, stored in repository secrets, or used for routine approval signatures. The application must not silently generate a replacement key if a key is missing, invalidated or inaccessible.

## 3. Trust manifest

Define a deterministic, versioned, length-prefixed encoding with a domain separator. Do not sign ordinary JSON whose canonicalization rules are implicit.

The v1 manifest contains:
- format and schema version;
- stable trust-domain identifier;
- monotonically increasing manifest generation;
- issued-at, not-before and expiry timestamps;
- root key identifier;
- digest of the immediately preceding accepted manifest (except initial generation);
- a sorted list of signer records;
- signature algorithm identifier and root signature.

Each signer record contains:
- immutable signer key ID;
- algorithm identifier;
- canonical public-key encoding;
- permitted purpose (initially approval-signing only);
- status (active or revoked);
- validity start and end;
- optional revocation effective time and reason code;
- signer record version.

Reject duplicate key IDs, unknown algorithms, unsupported manifest versions, non-canonical encodings, duplicate fields, trailing bytes, invalid time intervals, oversized manifests, unknown purposes and invalid status transitions. Unknown critical fields must fail closed.

The root signature covers the domain separator, trust-domain identifier, manifest generation, previous-manifest digest, all validity fields and the complete canonical signer list.

## 4. Root trust and rotation

The initial root public key is an explicit trust anchor provisioned into the application or a separately authenticated platform configuration. Its fingerprint must be recorded in a human-verifiable provisioning record. The private root key is never distributed with the application.

Routine signer addition, expiry and revocation are expressed in a new root-signed manifest. Root rotation is a separate ceremony:
1. Create the new root key in a controlled offline environment.
2. Produce a transition statement binding old and new root identifiers and public-key fingerprints.
3. Require signatures from the currently trusted root and the new root.
4. Verify the transition through an authenticated application update or equivalent out-of-band process.
5. Retain a documented recovery path if the old root is compromised or unavailable.

A root compromise cannot be repaired merely by accepting a new key from the same compromised source. Recovery requires an independent trust channel and explicit user-controlled re-provisioning.

Threshold/multi-person root control is a future option, not a v1 claim. The initial design assumes one user-controlled root authority and must document that concentration of trust.

## 5. Signer rotation and revocation

- Use a distinct key ID for every signer key generation.
- Add a new signer in a root-signed manifest before issuing approvals with it.
- Retain prior public keys for historical verification where policy permits, but mark them expired or revoked for new approvals.
- Revocation has an explicit effective time. A compromised key may require rejecting all approvals from that key, including those claiming earlier timestamps, unless a separately trusted timestamp or audit record establishes prior validity.
- Do not infer signing time solely from an untrusted device clock.
- Never overwrite a key alias or silently regenerate a missing key.
- A failed hardware-key operation is a denial, not permission to fall back to a software private key.

Approval tokens remain short-lived and request-bound. The current verifier's 30-second future-issued allowance must be reviewed against a defined trusted-clock policy. Expiry and revocation checks must be deterministic and tested at boundary values.

## 6. Rollback resistance: an explicit platform capability

A signed manifest can be authentic and still be old. A previous valid manifest may be replayed after a device restore or by an attacker who can replace local files.

The verifier therefore needs a `TrustStateStore` contract that atomically stores:
- highest accepted manifest generation;
- digest of the manifest accepted at that generation;
- trust-domain identifier;
- state version.

Acceptance must reject lower generations, same-generation/different-digest substitutions, broken predecessor links and trust-domain changes.

**Important limitation:** a normal file, database row, encrypted preference or hash chain is not inherently rollback-resistant. An attacker who can restore an older complete backup may restore the old counter and data together. The implementation must expose a capability declaration such as `ROLLBACK_RESISTANT`, `ROLLBACK_DETECTING_ONLY` or `UNQUALIFIED`. Approval must fail closed for policies that require rollback resistance when the platform cannot provide it.

Do not claim that Android Keystore, StrongBox, TPM, Secure Enclave or a file lock automatically provides a monotonic counter. Each platform adapter needs evidence for the exact property it claims. A server transparency service may help detect rollback when online, but it is not a substitute for the offline requirement and must not become mandatory for reading local content.

## 7. Android and cross-platform constraints

The public Stage 5 coordinator is currently JVM-tested only. JDK 17 documents Ed25519 JCA support, but that does not establish equivalent support from Android's providers or Android Keystore on older API levels.

The user's available Redmi test device is Android 10/API 29. Do not assume AndroidKeyStore Ed25519 key generation is available there. If it is unavailable, the implementation must not silently move the private key into ordinary app storage. A separately justified algorithm/provider strategy or a platform-specific signing device is required.

The trust-manifest verification algorithm and approval-signing algorithm should be represented explicitly in the manifest format so platform support can be evaluated before a signer is provisioned. Algorithm agility must not permit downgrade: only explicitly allow-listed algorithms and versions are accepted.

A platform matrix must record, for each target, provider availability, hardware backing, user-authentication binding, key invalidation behaviour, backup/restore semantics, rollback capability and test evidence. No platform is declared qualified solely because JVM contract tests pass.

## 8. Implemented code boundaries and remaining production work

Implemented as independently testable contracts and implementations:
- `TrustManifest`: immutable bounded model and canonical codec.
- `TrustManifestVerifier`: verifies root signature and semantic validity against a pinned public trust anchor.
- `TrustStateStore`: atomic load/compare-and-accept contract with explicit rollback capability.
- `SignerRegistry`: resolves an active signer only after manifest and state acceptance.
- `ApprovalVerifier`: consumes the verified registry rather than an arbitrary caller-supplied map.
- `RootProvisioningRecord`: public fingerprint, trust-domain ID, provisioning date and recovery instructions; contains no private key material.

Tests must include valid/invalid root signatures, tampered fields, duplicate signer IDs, unknown algorithms, malformed and non-canonical encodings, expired/future manifests, generation rollback, same-generation substitution, broken predecessor links, signer addition/rotation/revocation, revoked signer use, expiry boundaries, unavailable state store and rollback capability downgrade.

The in-memory state store is test-only and reports UNQUALIFIED. The default registry acceptance path refuses it when rollback resistance is required. No production TrustStateStore, root-provisioning ceremony, root rotation/recovery, secure signer custody or human-consent capture has been implemented. Production composition must not instantiate the in-memory store.

## 9. Separate build provenance from approval authority

GitHub artifact attestations can establish claims about which repository, workflow, commit and build process produced an artifact. They do not prove that the artifact is secure, and they do not replace the application's human approval authority. Build provenance and user approval remain separate trust domains.

CI may verify public test keys and ephemeral test manifests. It must not receive the production root private key or production approval-signing key.

## 10. Decisions deliberately deferred

No production root key, signer key, algorithm migration, key custody vendor, hosted trust service, remote approval service or paid service is selected here.

The exact platform mechanism for rollback-resistant state remains open until Android, Linux, Windows, macOS and web capabilities are researched and tested. Where a platform cannot provide the required guarantee, the system must state that limitation and disable the affected high-trust operation rather than pretending the guarantee exists.

## 11. Research references

- Oracle Java SE 17 security algorithm names: https://docs.oracle.com/en/java/javase/17/docs/specs/security/standard-names.html
- Oracle Java SE 17 KeyPairGenerator API: https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/security/KeyPairGenerator.html
- Android Open Source Project Keystore implementation/test references for Ed25519: https://android.googlesource.com/platform/cts/+/master/tests/tests/keystore/src/android/keystore/cts/Curve25519Test.java
- GitHub artifact attestations overview and limitations: https://docs.github.com/en/actions/concepts/security/artifact-attestations
- GitHub artifact attestation offline verification: https://docs.github.com/en/actions/how-tos/secure-your-work/use-artifact-attestations/verify-attestations-offline

These references support research direction only. They do not establish the behaviour of the user's device or any production key-custody implementation.
