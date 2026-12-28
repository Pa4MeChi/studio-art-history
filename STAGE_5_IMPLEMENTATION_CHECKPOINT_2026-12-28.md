# Stage 5 implementation checkpoint — 2026-12-28

**Repository:** `Pa4MeChi/studio-art-history`  
**Branch:** `construction/stage-5-coordinator-adapter-v0.1`  
**Pull request:** #7, draft, not merged  
**Verified code commit:** `ddef2bbf2dcc432d2450264478519c6185901a61`  
**CI run:** 52224804312 — success  
**Workflow:** Stage 5 Kotlin coordinator contracts  
**Runner:** Ubuntu 24.04, Temurin JDK 17.0.21.1, `javac 17.0.21.1`, Kotlin/JVM 2.5.0

## Evidence

The workflow:
1. Downloaded the official Kotlin 2.5.0 compiler archive.
2. Verified the archive against the pinned SHA-256; log result: `kotlin-compiler-2.5.0.zip: OK`.
3. Compiled and ran Stage 3 and Stage 4 JVM contracts.
4. Compiled Kotlin/JVM 17 coordinator sources against the existing Java contracts.
5. Ran the Stage 5 coordinator contract tests.

Observed test output:
- common-types contract tests: PASS
- chronicle contract tests: PASS
- folio contract tests: PASS
- arbiter contract tests: PASS
- coordinator contract tests: PASS

The workflow runs only JVM contract tests. It does not test Android compatibility, OS process isolation, filesystem race resistance, DNS binding, TLS configuration, firewall enforcement or production storage.

## Development failures and corrections

Two later development runs exposed real defects:
- A deadline API mismatch between the coordinator and external adapter.
- A Kotlin data-class constructor rule violated by the defensive scope-set property.

Both were corrected, and the final recorded run above passed on the resulting source commit. These failures remain part of the engineering history rather than being omitted.

## What the implementation now covers

- Typed, bounded request objects with defensive payload copying.
- Operation registry binds each operation to one adapter, one action, one resource type and an explicit set of allowed scopes.
- Authorization bridge invokes the Stage 4 Arbiter evaluator.
- Replay guard is required through the Arbiter port.
- Approval is separately verified and required for configured operations.
- Adapter selection is fixed by registry, not supplied by request data.
- Pre-execution audit failure denies dispatch; completion-audit failure is reported distinctly to prevent automatic retry.
- Caller-supplied cancellation token is propagated cooperatively.
- Fixed HTTPS route model has no request-controlled host, path, method, proxy, redirect or credentials.
- Request, response and deadline bounds are applied at the contract layer.

## Remaining Stage 5 work

This is not production-ready and Stage 5 is not complete. Still absent:
- a cryptographic approval verifier and trusted approval key/root lifecycle;
- a durable replay guard and durable audit sink;
- a production egress transport enforcing TLS, DNS/address binding, public-address restrictions, redirect rejection, cancellation and byte/time limits;
- a local process adapter, OS sandbox and filesystem enforcement;
- hard cancellation/pre-emption and process termination;
- platform-specific enforcement evidence and independent security review.

The external adapter must remain unavailable until its transport and egress controls are implemented and verified. A contract port and a passing fake-transport test do not prove network security.

## Repository boundary

PR #7 remains a draft against `construction/art-history-foundation-v0.1`. No merge to the default branch is part of this checkpoint. No Android compatibility test was run.

## Follow-on verification — Ed25519 approval binding

A second implementation slice added `SignedApprovalVerifier` and `ApprovalStatementCodec`:
- Ed25519 signatures are verified against an explicitly supplied trusted public-key map.
- The signed canonical statement binds request ID, principal and principal kind, operation, action, resource and type, scope, request validity interval, policy reference, the complete bounded argument map and SHA-256 digest of the request payload.
- The signature covers a domain-separated encoding that includes the key ID, preventing key-ID substitution.
- Payload decoding is bounded, length-prefixed, rejects trailing bytes and checks canonical re-encoding.
- Tests cover valid approval, wrong policy, argument substitution, payload substitution, expiry, signature tampering, unknown key, malformed reference and defensive copying.

**CI run:** 52226741495 — success  
**Job:** `stage5-kotlin-contracts`  
**Compiler:** Kotlin/JVM 2.5.0 on Temurin JDK 17.0.21.1  
**Archive check:** `kotlin-compiler-2.5.0.zip: OK`

Observed output:
- common-types contract tests: PASS
- chronicle contract tests: PASS
- folio contract tests: PASS
- arbiter contract tests: PASS
- signed approval verifier contract tests: PASS
- coordinator contract tests: PASS

The same PR run also passed the uniquely named Stage 3 and Stage 4 regression jobs: `stage3-contracts` and `stage4-security-contracts`.

### Approval verifier limitations

The verifier is a real Ed25519 signature-checking implementation, but it is not yet a complete approval system. The trusted key map is supplied by its caller. Production trust-root provisioning, secure storage, key rotation and revocation, signer authentication, user-consent capture, and an approval issuance workflow remain unimplemented. Do not treat a reference string as approval unless it verifies against the production trust root.
