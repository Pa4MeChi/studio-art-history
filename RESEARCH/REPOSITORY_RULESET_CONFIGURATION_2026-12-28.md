# Repository ruleset configuration recommendation

**Repository:** `Pa4MeChi/studio-art-history`  
**Review date:** 2026-12-28  
**Scope:** This review covers this public repository only. It is not a security audit of any other repository.

## 1. Observed active ruleset

The GitHub API read of ruleset `Protect main` (ID `30563919`) reported:

- Enforcement: active.
- Target: default branch only (`~DEFAULT_BRANCH`, currently `main`).
- Pull request required.
- Linear history required.
- Pull-request conversation resolution required.
- Branch deletion prevented.
- Non-fast-forward updates prevented.
- Bypass actor list empty; API reports the connected user cannot bypass.
- Required approving reviews: 0.
- Stale approvals dismissed: no.
- Code-owner approval required: no.
- Approval of latest reviewable push required: no.
- Required status checks: none.
- Merge methods listed: merge, squash and rebase.
- Extra approval for unattributed Copilot changes: enabled.

The current branch listing showed the integration branch `construction/art-history-foundation-v0.1` and the active Stage 5 working branch. The active ruleset does not target the integration branch.

## 2. Recommended target branches

Keep the default-branch target and add one explicit target:

- `~DEFAULT_BRANCH`
- `construction/art-history-foundation-v0.1`

Do **not** apply a pull-request-only ruleset indiscriminately to every `construction/**` branch while the project workflow still requires direct commits to temporary Stage branches. Protect the stable integration branch, not the active work branch. If the development workflow later changes to PR-only feature branches, revisit this target design.

The Stage 3, Stage 4 and Stage 5 workflows now run for pull requests targeting either the construction integration branch or `main`.

## 3. Required status checks

Enable **Require status checks to pass before merging**, select GitHub Actions as the expected source, and add these exact job contexts:

1. `stage3-contracts`
2. `stage4-security-contracts`
3. `stage5-kotlin-contracts`

Require branches to be up to date before merging. The workflow job names were made unique deliberately; GitHub warns that duplicate job names across workflows can make required checks ambiguous.

These checks run JVM-only tests. They are not Android compatibility, OS sandbox, filesystem-race, TLS/DNS or production-security certification.

## 4. Pull-request review settings

Keep pull requests mandatory, conversation resolution mandatory and bypass actors empty.

For independent review:
- Preferred once a trusted independent maintainer/reviewer is available: require at least **one approving review**, dismiss stale approvals when new commits are pushed, and require approval of the most recent reviewable push.
- The current `.github/CODEOWNERS` assigns all paths to `@Pa4MeChi`. The author cannot approve their own pull request. Do not enable required code-owner approval until a separate trusted code owner with write access is appointed; otherwise the repository can become unmergeable.
- Until an independent reviewer exists, leave the approval count at zero rather than pretending a self-review is independent. The absence of independent review must remain an explicit governance limitation.

The personal-repository ruleset does not offer organization-team required-reviewer configuration. A trusted individual collaborator would need suitable repository permissions if independent approvals are to be enforced.

## 5. Merge and history settings

Keep linear history and prevent non-fast-forward updates. Remove the **merge-commit** method from the allowed methods; retain **squash** and **rebase** to align the UI choices with the linear-history rule.

Keep branch deletion prevention.

## 6. Bypass and administration

Keep the bypass list empty. Do not add broad administrator or automation bypasses merely to make a workflow convenient. A repository owner or administrator can still change repository settings; rulesets are not a defence against compromise of the owner account or a privileged credential.

Protect the GitHub account itself with strong authentication and recovery controls, and periodically review collaborator write/admin access and connected GitHub Apps/OAuth grants. Those are account/repository access controls, not branch-ruleset settings.

## 7. Changes not recommended yet

- Do not require signed commits until the actual commit/signing path is established and verified for every contributor and automation.
- Do not require code-owner review while the only declared code owner is the PR author.
- Do not add bypass actors.
- Do not treat the extra Copilot-attribution approval setting as a substitute for human review or source provenance.

## 8. How to apply manually

Open the repository on GitHub, then:

1. **Settings → Rules → Rulesets → Protect main → Edit**.
2. Under target branches, add `construction/art-history-foundation-v0.1` while retaining the default branch.
3. Add the three required status checks listed above and require branches to be up to date.
4. Keep required pull requests, linear history, conversation resolution, deletion prevention and non-fast-forward prevention.
5. Set review requirements according to Section 4 and the availability of an independent reviewer.
6. Remove merge commits from allowed merge methods; keep squash and rebase.
7. Confirm bypass actors remain empty, then save and re-read the ruleset to verify the effective configuration.

GitHub's current documentation describes fnmatch branch targeting, required status checks and pull-request review controls. See the official [ruleset creation guide](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/creating-rulesets-for-a-repository) and [available rules](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/available-rules-for-rulesets).

## 9. Change status

This document is a recommendation only. The connected GitHub interface available for this work exposes ruleset reads, not ruleset writes. No ruleset setting has been changed by this implementation session.
