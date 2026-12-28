# Stage 4 — folio and arbiter implementation record v0.1

**Status:** Stage 4 contract implementation merged into the construction branch on 2026-12-28; production integration remains deferred. This is not a production security certification.  
**Repository:** `Pa4MeChi/studio-art-history`  
**Baseline:** Stage 3 construction branch commit `9494157c5a3cddbc6ed312e0dd7e07967a1ca185`.

## 1. What Stage 4 implements

### folio
- Versioned immutable content envelope with stable object ID, schema version, classification, purpose, media type, creation time and bounded payload size.
- Public records may remain plaintext and carry an unkeyed SHA-256 corruption-detection digest.
- Non-public records are required to use AES-256-GCM in this contract.
- AAD binds object ID, schema/envelope versions, classification, purpose, media type, creation time, protection mode, plaintext length and key reference/generation.
- Nonce is 96 bits; GCM tag is 128 bits.
- Provider-neutral `Aead` and `KeySource` ports.
- JCA AES/GCM adapter using the runtime cryptographic provider.
- Distinct unsupported-version, authentication-failure, missing-key/provider and public-content-corruption outcomes.
- Tests cover round-trip, wrong key, ciphertext and nonce alteration, metadata substitution, old-key reads after rotation, public plaintext digest checking and version rejection.

### arbiter
- Explicit principal, action, resource, resource type and exact scope matching.
- Default deny; explicit deny overrides allow.
- No wildcard scope or implicit inheritance.
- Bounded request lifetime and policy validity interval.
- Mandatory policy-verifier, principal-verifier and atomic request-replay-guard ports. Any verifier/store failure or exception denies.
- Stable unkeyed policy fingerprint for change detection.
- Tests cover allow, default deny, deny precedence, resource/scope substitution, expiry, future timestamps, policy validity, duplicate rules, fingerprint changes, failed trust verification and duplicate request replay.

## 2. Encryption decision: what is and is not selected

**Selected for the envelope contract:** AES-256-GCM authenticated encryption, implemented through the Java Cryptography Architecture (JCA) adapter. The format parameters are fixed for this v0.1 contract: 256-bit AES key, 96-bit nonce and 128-bit authentication tag.

**Not selected:** a third-party cryptographic library, database, durable key store, key backup service, or production key hierarchy.

Reason:
- This repository currently has no persistent private-object database or production storage adapter.
- SQLCipher solves database-at-rest encryption, not arbitrary per-object authorization or policy enforcement. Selecting it before a database exists would add an unnecessary storage commitment.
- Tink supplies useful cryptographic primitives and keyset facilities, but would add an external dependency before the exact platform/key-custody requirements are settled. It remains a candidate for later evidence-based comparison, not a rejected project.
- JCA supplies the required AES/GCM primitive in the Java runtime without adding a dependency. The `Aead` port keeps the implementation replaceable if a later platform requires another provider.
- The key source is deliberately external. No key bytes, aliases, passwords or recovery secrets are stored by this module.

### Encryption applicability

Encryption is not automatically required for every object:
- Public art-history records, public bibliographic metadata and intentionally public images do not need application-level encryption. Encryption would obstruct public reading and would not meaningfully protect already-public information.
- Confidential/restricted records, private field notes, non-public user material and secrets stored as object payloads require authenticated encryption at the storage boundary.
- Internal metadata needs a classification decision; minimise it and encrypt where disclosure would create meaningful harm.
- Transport encryption (HTTPS/TLS), repository access control, storage-provider encryption at rest, application-level encryption and authorization are separate controls. None substitutes for all the others.

### What encryption does not solve

AES-GCM detects unauthorized modification of ciphertext and authenticated metadata when the key remains secret. It does not by itself prevent:
- deletion or denial of service;
- replay or rollback to an older valid ciphertext;
- leakage of cleartext envelope metadata, sizes or access patterns;
- unauthorized use by a process that legitimately obtains plaintext or the key;
- a compromised device, account, key source or cryptographic provider;
- unauthorized repository edits, forceful administrative changes or malicious dependency updates.

Those require authorization, version/rollback controls, signed provenance, protected branches, review, backups and endpoint/account security.

### Key lifecycle remains a platform integration responsibility

`KeySource` is a contract, not a key vault. It must be implemented by a platform adapter that:
- provisions AES-256 keys using an approved platform mechanism;
- reports actual key capability and hardware backing where available;
- never overwrites an existing key identity;
- retains old key references for decrypting retained data during rotation;
- supports explicit revoke/retire states;
- documents device migration, backup/restore and unrecoverable-key behaviour;
- never silently substitutes a new key after key loss.

The test key source is in-memory and test-only. It is not secure storage.

Random 96-bit GCM nonces are generated with `SecureRandom`. This first contract does not persist a per-key invocation counter or coordinate nonce uniqueness across processes/devices. A production adapter must enforce a conservative per-key usage limit and a nonce strategy appropriate to its concurrency and restore model before production use. Do not treat the present byte-array API as a production storage service.

## 3. Trust boundaries and threat response

| Threat | Control in this slice | Remaining limitation |
|---|---|---|
| Ciphertext/nonce/AAD alteration | AES-GCM authentication | Depends on secret key and provider |
| Wrong or unavailable key | Explicit failure, no plaintext fallback | No production key custody |
| Object/purpose substitution | Canonical AAD binding | Caller must still authorize the object |
| Public payload accidental change | SHA-256 content digest | Unkeyed; attacker can recompute |
| Unauthorized principal claim | Mandatory principal-verifier port | Trust adapter not implemented |
| Forged/altered policy | Mandatory policy-verifier port and fingerprint | Signature/trust-root adapter not implemented |
| Scope/resource substitution | Exact field matching, default deny | Execution boundary must recheck |
| Replayed request | Required atomic request-ID claim port; duplicate ID denied | Durable replay registry belongs to trusted integration; test fixture is in-memory |
| Policy rollback | Version and validity are explicit | Trusted monotonic policy activation store not implemented |
| Storage rollback/deletion | Not addressed by AEAD alone | Requires trusted monotonic state and backup controls |

## 4. Authority and enforcement rule

Arbiter returns a decision, not an execution token. It requires an atomic request-ID replay guard; production integrations must persist claims through the request expiry. The caller must not interpret a previous allow as permanent permission. A real integration must authenticate the principal, verify the policy, evaluate at the time of use and enforce the result at the actual resource boundary. A module must not supply its own verifier implementation or policy trust root as proof of its authority.

## 5. Test and verification boundary

The Stage 4 workflow compiles each module independently against `common-types` using JDK 17 and runs the contract tests.

### Recorded CI evidence

Final Stage 4 PR verification:
- GitHub Actions workflow run: [52217639105](https://github.com/Pa4MeChi/studio-art-history/actions/runs/52217639105)
- The job checked out PR #6's final merge test tree `351e68d6ddc805d9792972e905a513ac87cc4ade`, containing the final documentation and code branch head `07cbcb21a4e6f57b410af154dc4ea1e18ec046f7`.
- Compiler: `javac 17.0.21.1`.
- Exact output: `common-types contract tests: PASS`, `chronicle contract tests: PASS`, `folio contract tests: PASS`, `arbiter contract tests: PASS`.
- This final test tree includes the request replay guard, duplicate-request rejection and replay-store-failure denial tests.

Earlier run [52217258662](https://github.com/Pa4MeChi/studio-art-history/actions/runs/52217258662) passed the earlier Stage 4 slice before the replay-guard extension. An initial run exposed an invalid exact-scope regex in Arbiter; it failed the test suite. The regex was corrected and subsequent PR runs passed. The failed run is retained as evidence of the defect and its correction, not hidden.

The passing run verifies the code/test tree represented by the final PR merge test commit. The Stage 4 squash merge is `906ac6bb6ed45e3f6291db2ce81d3b8ac5739241` on `construction/art-history-foundation-v0.1`. It does not verify future changes made after that run.
It does not test:
- Android Keystore, StrongBox or hardware-backed key properties;
- a real key store, key recovery or backup/restore;
- database or filesystem durability;
- process-crash or power-loss recovery;
- distributed nonce uniqueness or replay registries;
- signed policy loading or principal authentication adapters;
- repository administration, account compromise or external attacker resistance.

A passing JVM test is evidence for the tested code path, not a security certification.

## 6. Repository integrity and third-party alteration

The active `Protect main` ruleset was inspected on 2026-12-28. It applies to the default branch and requires pull requests, linear history, resolved review conversations, and prevents deletion and non-fast-forward updates. It has no bypass actors and reports the current user cannot bypass it.

Important gaps observed:
- required approving review count is zero;
- no required status check is configured in the ruleset;
- the ruleset applies to the default branch, not every construction/research branch;
- this integration exposes read access to rulesets, not ruleset mutation, so these settings were not changed here.

A `.github/CODEOWNERS` file and `SECURITY.md` are added as repository guidance. CODEOWNERS does not enforce review unless the ruleset is configured to require code-owner approval. Recommended manual GitHub settings are recorded in `RESEARCH/REPOSITORY_SECURITY_HARDENING_2026-12-28.md`.

No control can promise protection against a compromised owner account or a GitHub platform compromise. Use strong unique account authentication, passkeys/security keys, recovery-code protection, minimal third-party OAuth/app grants, verified commits/releases, protected backups and periodic access review.

## 7. Stage 4 completion statement

The portable contract and JVM test layer for folio and arbiter is implemented in this branch. Production key custody, durable protected storage, signed policy loading, principal authentication, resource-bound enforcement and anti-rollback state remain deliberately unimplemented because their platform and threat requirements are not yet established. Stage 4 is **contract implementation complete, production integration deferred**. The implementation and design record were merged by PR #6 into `construction/art-history-foundation-v0.1`; no change was made to the default branch.
