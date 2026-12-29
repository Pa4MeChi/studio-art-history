# arbiter

Deterministic exact-match authorization evaluator.

## Boundary

- Default deny.
- Explicit principal, action, resource, resource type and exact scope matching.
- Explicit deny takes precedence over allow.
- Wildcards and implicit inheritance are not supported.
- Requests are bounded to five minutes; policies have explicit validity intervals.
- The evaluator requires trusted `PolicyVerifier` and `PrincipalVerifier` adapters. It does not retain replay state; the receiving runtime must authenticate the session and consume a request sequence before invoking Arbiter.
- A decision is an evaluation result only. No bearer capability or execution token is issued.

## Not provided

No principal authentication mechanism, policy signature/key infrastructure, trusted policy distribution, anti-rollback policy store, audit persistence or resource-bound enforcement adapter is included. Session replay protection is deliberately outside Arbiter and must be enforced by the coordinator ingress. The in-memory replay guard in tests is not production storage. The caller must re-evaluate and enforce at the resource boundary at time of use. The policy fingerprint is unkeyed and detects changes only; it does not authenticate policy origin.

Run all Stage 4 contracts with `sh scripts/test-stage4.sh` from the repository root.
