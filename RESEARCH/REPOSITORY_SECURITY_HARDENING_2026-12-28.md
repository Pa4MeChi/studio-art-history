# Repository security hardening record — 2026-12-28

**Repository:** `Pa4MeChi/studio-art-history`  
**Scope:** this public repository only. This record is not a statement about any other repository.

## Observed GitHub state

- Repository visibility: public.
- Default branch: `main`.
- Active ruleset: `Protect main`, ID `30563919`.
- Ruleset has no bypass actors; current user reports `current_user_can_bypass: never`.
- Rules: pull request required, linear history required, review conversations resolved, branch deletion prevented, non-fast-forward updates prevented.
- Required approving review count: **0**.
- Required status checks: **none configured in this ruleset**.
- Ruleset condition targets the default branch only.
- Repository owner account has admin permission.

The active ruleset is a meaningful baseline, but it is not sufficient to guarantee that a malicious or compromised administrator cannot alter the repository.

## Changes made in this branch

- Added `.github/CODEOWNERS` assigning repository review ownership to the owner.
- Added this `SECURITY.md` disclosure route.
- Added Stage 4 JVM tests and a workflow with read-only repository permission.
- No credentials, secrets, tokens or private content were added.

CODEOWNERS only becomes an enforced gate when the GitHub ruleset requires code-owner review.

## Recommended GitHub settings to apply in repository settings

1. Require at least one approving review for changes to `main`; require approval of the most recent push by someone other than the pusher where feasible.
2. Require code-owner review for source, workflows, security policy and dependency/provenance records.
3. Require the Stage 3 and Stage 4 contract workflows as status checks once their names and target branch behaviour are confirmed.
4. Apply equivalent pull-request, linear-history, no-force-push and no-deletion protections to construction branches used for accepted work. Keep short-lived personal experiment branches out of the protected namespace.
5. Enable secret scanning and push protection where available; enable dependency graph and Dependabot alerts/security updates where available and compatible with the repository's deliberate dependency policy.
6. Review collaborators, outside collaborators, deploy keys, GitHub Apps, OAuth grants and fine-grained tokens. Remove anything not needed; use least privilege and expiration.
7. Require strong account authentication with passkeys or security keys; protect recovery codes and review active sessions.
8. Verify signed commits and signed release tags for important accepted milestones. Store independent read-only backups and periodically test restoration.
9. Review repository settings, rulesets, access and audit events periodically, especially after ownership or collaborator changes.

## Limits

This GitHub connector can inspect repository metadata and rulesets but does not expose ruleset mutation or collaborator enumeration in this session. Therefore the additional enforcement settings above have **not** been applied here. No claim is made that secret scanning, push protection, Dependabot, signed-commit enforcement or collaborator review is enabled.
