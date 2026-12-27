# Execution Boundary Study: OpenAI Codex — v0.1

**Study date:** 2026-12-27  
**Reference repository:** https://github.com/openai/codex  
**Pinned source revision:** 1febf8ac6c58811497013493c99c1983bc0ab2e7  
**Repository licence metadata:** Apache-2.0  
**Commit verification reported by GitHub API:** unsigned / not verified  
**Disposition:** study only; no source code copied, no dependency adopted.

## 1. Scope and method

This is a source-level architecture study of the Codex command execution and sandbox boundaries. The source was inspected at the exact commit above, rather than relying on a moving main-branch URL. Relevant files include:

- codex-rs/core/src/shell.rs
- codex-rs/core/src/exec.rs
- codex-rs/core/src/exec_policy.rs
- codex-rs/exec-server/src/process_sandbox.rs
- codex-rs/exec-server/src/fs_sandbox.rs
- codex-rs/exec-server/README.md
- codex-rs/sandboxing/src/manager.rs
- codex-rs/sandboxing/src/bwrap.rs
- codex-rs/sandboxing/src/linux_policy.rs
- codex-rs/core/README.md
- LICENSE and NOTICE

The root repository metadata reports Apache License 2.0. Its NOTICE names Ratatui-derived code under MIT. The project has a dependency tree, so the root licence is not a substitute for checking each dependency, vendored component, generated asset, file-level notice or model/data licence. The inspected latest commit's GitHub verification object reports unsigned; this is not proof of maliciousness, but it means the commit signature was not verified by GitHub. Release asset digests and provenance need separate validation before any binary use.

## 2. Observed architecture

Codex separates several responsibilities rather than treating shell invocation as a single function:

1. A shell descriptor identifies a shell type and executable path.
2. A command-execution layer prepares process arguments, environment, working directory, stdio and lifecycle policy.
3. An execution-policy layer evaluates parsed command segments and policy rules, then returns distinct outcomes such as forbidden, approval required or permitted.
4. A sandbox manager transforms the requested command into a platform-specific restricted launch.
5. An executor/server layer owns process sessions, process lifecycle, output streaming and filesystem operations.
6. Network routing/policy is handled separately from filesystem permissions and can be audited.

The shell helper builds platform-specific arguments. POSIX shell execution uses -c or -lc; PowerShell and cmd use their own invocation forms. This is a compatibility mechanism, not a security boundary. The public design proposed here should not expose arbitrary shell-string execution as its default interface.

## 3. Smallest reusable security patterns

These are design patterns to learn and independently implement, not source snippets to copy.

### P1. Separate intent, policy, approval and execution

A tool request is not permission. Represent a request as structured intent; evaluate deterministic policy; return a typed decision; require a human approval when policy says so; and only then hand an authorized request to an executor.

Suggested outcomes:
- DENY
- REQUIRE_APPROVAL
- ALLOW_WITH_SCOPED_CAPABILITY
- UNSUPPORTED_PLATFORM

An approval must not silently expand filesystem, network or process permissions. Approval to run one operation should not become a reusable broad grant unless a separate policy explicitly issues a narrow, expiring capability.

### P2. Prefer argument vectors over command strings

The Codex shell adapter constructs a command string for an identified shell. For a small cross-platform foundation, the safer initial contract is executable identity plus an argument vector, working directory and explicit environment. Do not concatenate model-provided text into shell syntax.

If a shell is ever added, make it an explicitly selected adapter with parser-aware policy, platform-specific quoting tests and a separately enforced sandbox. String escaping alone is not a sandbox.

### P3. Make filesystem scope explicit

Codex passes structured filesystem permissions and workspace roots into a shared sandbox transformation path. The design lesson is to represent readable roots, writable roots and denied paths as structured policy, not as a trusted working-directory convention.

The Codex filesystem helper also contains special handling for writable binds, denied subtrees and symlinks. A path that appears inside a workspace may resolve through a symlink to an outside target. Our implementation must canonicalize and revalidate paths at the point of use, defend against time-of-check/time-of-use races, and test symlink and mount edge cases.

### P4. Fail closed when enforcement is unavailable

The inspected code maps unavailable sandbox runtimes and invalid policies to execution errors. The core README describes platform-specific enforcement: macOS Seatbelt, Linux Bubblewrap/network namespaces and Windows sandbox backends. It documents cases where unsupported policies are rejected rather than silently weakened.

Our contract should refuse execution when the selected platform cannot enforce the requested permission profile. A warning followed by unrestricted execution is not an acceptable fallback.

### P5. Treat network as a separate capability

Codex's process preparation path has a distinct managed-network preparation step, network policy decision and audit observer. Filesystem permission does not imply network permission.

Our first implementation should default to no network. Later, network access should be a separate scoped capability with destination allow-lists, DNS/address validation, redirect handling, timeouts, byte quotas, credential isolation and an audit record. A provider adapter must not gain unrestricted network access merely because it can generate a request.

### P6. Bound process lifetime and resource use

The inspected execution layer includes:
- timeout and cancellation outcomes;
- process-group termination, including child processes;
- a grace period before forced termination;
- bounded retained output for ordinary shell-tool calls;
- a cap on output-delta events;
- a deadline for draining stdout/stderr pipes;
- cleanup when descendants keep pipes open after the leader exits.

This is a particularly valuable set of small reusable controls. A process runner that only calls waitFor() can hang or exhaust memory. We should specify wall-clock deadline, cancellation, process-tree cleanup, stdout/stderr byte caps, event caps and drain deadline as first-class request policy.

### P7. Minimize inherited environment

The filesystem helper uses an explicit environment allow-list. This reduces accidental exposure of credentials, proxy settings and host configuration. Our process adapter should construct an environment from an allow-list rather than inherit the host process environment wholesale.

### P8. Preserve auditability without recording secrets

Codex has network-policy audit hooks and structured process lifecycle events. Our journal should record actor/request identifiers, policy version, decision, capability reference, executable identity, working-directory reference, start/end times, exit status, resource-limit outcome and redacted error category. It should not record secrets, raw credentials or unrestricted command output by default.

## 4. Platform implications for an eventual all-platform design

Codex's sandbox implementations are platform-specific. The Linux Bubblewrap and namespace approach cannot simply be assumed to work inside an ordinary Android application. Android applications already run under an application UID and SELinux policy, but that does not automatically provide per-command isolation, arbitrary namespace creation or Bubblewrap-compatible privileges.

Therefore:
- define a platform-neutral execution contract;
- implement only platform backends that can demonstrate the required enforcement;
- treat Android as a constrained backend, not a Linux desktop with a different screen;
- do not run model-generated arbitrary shell commands inside the user-facing Android application;
- use structured, predeclared operations for application tasks;
- return UNSUPPORTED_PLATFORM or DENY when an isolation requirement cannot be met;
- evaluate desktop sandbox backends independently for macOS, Linux and Windows.

It may turn out that a general shell executor belongs only in a developer/test tool, not in the art-learning application runtime. That product-scope question must remain open until a concrete use case justifies the risk.

## 5. Independent design candidate for this project

Proposed small contracts, not yet implemented:

- ExecutionIntent: operation ID, typed operation kind, structured arguments, requested resource scope, deadline and idempotency key.
- PolicyDecision: decision, policy version, reason code and optional scoped capability reference.
- ExecutionCapability: subject, allowed operation set, filesystem roots, network destinations, expiry, use count and revocation reference.
- ExecutionBackend: platform-specific adapter that declares enforceable capability levels.
- ExecutionResult: outcome, bounded stdout/stderr references, exit status, timing and resource-limit indicators.
- ExecutionAuditRecord: redacted event metadata, decision reference and result digest.

Initial implementation should not accept arbitrary shell commands. Start with a fake/test backend and a tiny fixed set of non-destructive operations. The policy engine should be pure and deterministic. The executor must revalidate capability expiry and resource scope immediately before execution.

## 6. Test cases derived from the study

At minimum:
- denied operation never reaches the backend;
- missing or expired capability is rejected;
- a capability for one path cannot access a sibling or parent path;
- symlink escape is rejected;
- policy denial cannot be overridden by user-facing model output;
- approval for one operation does not authorize a different operation;
- unsupported platform does not silently run without isolation;
- environment variables outside the allow-list are absent;
- timeout kills the process tree;
- cancellation performs graceful termination then forced cleanup;
- stdout and stderr are independently bounded;
- descendant-held pipes cannot hang output collection indefinitely;
- network is denied by default and independently policy-gated;
- audit records redact credentials and never store raw secrets;
- duplicate request IDs and replayed requests follow explicit idempotency rules.

These are proposed tests for our implementation. They were not executed against Codex and do not imply that this project has implemented or passed them.

## 7. Licence and reuse notes

The repository root reports Apache-2.0. Core obligations to assess for any future use include preserving the licence, retaining applicable copyright/patent/trademark/attribution notices, marking modified files, and including any applicable NOTICE attributions. Apache-2.0 also includes an express patent grant and a patent-litigation termination provision. It does not grant trademark rights.

The NOTICE at this revision records Ratatui-derived material under MIT. Codex's transitive dependencies and separately distributed assets require their own licence and notice review. We should not infer that every file or dependency is governed solely by the root licence.

No Codex source is copied into this repository. We are recording independently expressed engineering observations and requirements. If a later implementation is inspired by a public pattern, preserve a research citation in the design record; if actual code is ever reused, perform a separate legal/provenance review and comply with all applicable notices and terms.

## 8. Open questions before implementation

1. Which concrete Studio Art History use case actually needs process execution?
2. Can all required tasks be represented as structured operations instead of shell commands?
3. What is the minimum platform capability contract for Android, desktop and web?
4. Which platform backends can enforce filesystem, process and network restrictions without privileged or paid infrastructure?
5. What should the user see when a requested operation is unsupported or denied?
6. What audit metadata is necessary while keeping user content and secrets out of the journal?

## 9. Current disposition

- Codex revision pinned for this study: 1febf8ac6c58811497013493c99c1983bc0ab2e7.
- Root repository licence metadata: Apache-2.0; NOTICE includes Ratatui MIT attribution.
- GitHub commit verification: unsigned / not verified.
- Architecture inspection completed at source-reading level.
- No source copied, no binary executed, no dependency added.
- No project module implemented or tested.
- Stage 1 remains in progress pending deeper review of policy parsing, sandbox transformation tests, platform backends and the exact minimal contract.


## 10. Follow-up deep dive

The investigation was extended at the same pinned revision. The follow-up records:
- constrained Starlark policy parsing and validation of rule examples;
- POSIX shell command-segment parsing and its explicit rejection of unsupported syntax;
- separate PowerShell parsing and conservative opaque-command fallback;
- aggregation of every parsed segment, with the most restrictive decision prevailing;
- sandbox policy normalization/intersection tests, including deny preservation, symlinks, globs and cwd materialization;
- Linux Bubblewrap/seccomp/namespaces, macOS Seatbelt and Windows sandbox/token backend differences.

See `RESEARCH/CODEX_POLICY_AND_PLATFORM_ENFORCEMENT_DEEP_DIVE_2026-12-27.md` for the detailed source study and `RESEARCH/EXECUTION_BOUNDARY_SPECIFICATION_DRAFT_v0.1.md` for our independently expressed draft.

**Updated disposition:** Stage 1 is materially advanced but remains in progress. The execution-boundary specification is a draft, not an accepted final contract. Stage 2 SQLCipher/Tink research follows after the remaining Stage 1 review is reconciled. No module implementation has begun.
