# Codex Policy and Platform Enforcement Deep Dive — 2026-12-27

**Reference:** `openai/codex`  
**Pinned revision:** `1febf8ac6c58811497013493c99c1983bc0ab2e7`  
**Disposition:** source study only. No code copied, no dependency added, no binary executed, and no project module implemented or tested.

## 1. Policy-file parsing

The pinned implementation separates the policy language parser from policy evaluation and from execution.

- `codex-rs/execpolicy/src/parser.rs` evaluates a constrained Starlark dialect with a deliberately small set of policy built-ins.
- `prefix_rule` accepts a token pattern, decision, positive and negative examples, optional justification and optional canonical matching.
- Pattern entries must be strings or non-empty alternatives of strings. Empty patterns and malformed alternatives are rejected.
- Rule examples are shell-tokenized with `shlex`; empty or malformed examples are rejected.
- The parser records pending example validations and validates both positive and negative examples against the policy built so far.
- `host_executable` requires a bare executable name and absolute paths whose basename matches that name. Paths are normalized and duplicate paths are discarded.
- `network_rule` parses a constrained protocol and decision, normalizes the host, and rejects empty justifications.
- The parser tags errors with the policy identifier and source location. A policy parse failure is not a successful authorization.

The policy loader in `codex-rs/core/src/exec_policy.rs` gathers sorted `.rules` files from configuration layers and applies a requirements-owned overlay. The pinned tests also examine malformed policy handling and preservation of requirements-owned restrictions. This distinction matters: user/project policy may be configurable, while higher-level requirements must not be weakened by a lower-trust layer.

## 2. Command-segment parsing and evaluation

Codex does not treat every shell string as safely decomposable.

### POSIX shell

`codex-rs/shell-command/src/bash.rs` uses a Bash grammar parser. Its plain-command extractor accepts only a restricted syntax tree: simple word-only commands joined by `&&`, `||`, `;` or `|`. It rejects parse errors and constructs outside its explicit allow-list, including substitutions, redirections, control flow and grouping constructs.

The parser returns ordered command argument vectors. It is an analysis aid for policy evaluation, not a shell interpreter and not proof that arbitrary shell syntax is safe. A separate literal-command extractor can inspect statically visible words in more complex scripts to identify dangerous commands; its own documentation explicitly says that it must not be used to prove a command safe.

### PowerShell

The core policy path has a separate Windows PowerShell extraction/parser route. It attempts to identify plain command segments and records whether the commands are independent literal invocations. If extraction is not confidently available, the original command is treated as one opaque command vector rather than optimistically split.

### Aggregation and precedence

The policy engine checks every extracted segment and aggregates all matching rules. The aggregate decision is the maximum under an ordered decision type: Allow < Prompt < PromptUser < Forbidden. Thus a restrictive segment is not cancelled by a permissive neighbour. Exact executable rules are checked before optional host-executable resolution; heuristic fallback is used only when no explicit policy rule matched.

The core layer then distinguishes:
- a policy-forbidden operation;
- a prompt/approval requirement;
- a fresh human decision;
- an allowed operation.

A particularly important detail: bypassing the sandbox is permitted only when every parsed command segment is explicitly allowed by execution policy. A general approval to run a command is not automatically an approval to expand filesystem or network permissions. Proposed reusable policy amendments are separately constrained and may be suppressed where an explicit policy prompt exists.

**Adaptation:** our first public contract should accept typed operations and structured arguments, not shell strings. If a shell adapter is ever justified, it must be optional, parser-specific, and unable to convert an uncertain parse into an allow decision.

## 3. Sandbox transformation tests: what they are actually testing

The pinned tests are not merely happy-path checks. They test policy normalization, materialization, intersections, backend transformation and platform-specific enforcement.

### Policy normalization and intersection

The `policy_transforms_tests.rs` suite covers, among other cases:

- rejecting unsupported read-glob grants while preserving deny-read globs;
- preserving symlinked write-path intent for later backend validation;
- dropping empty nested permission profiles;
- retaining explicit empty-read restrictions rather than accidentally widening them;
- dropping ungranted path requests;
- preserving parent-relative project-root restrictions;
- rejecting symbolic path forms that cannot be safely materialized;
- preserving deny rules across case variants, unresolved temporary directories and path aliases;
- rejecting concrete grants matched by deny globs;
- materializing relative paths and cwd-dependent entries before reuse;
- deduplicating materialized grants;
- preserving bounded and unbounded glob scan-depth constraints.

The tests show that normalization is not allowed to erase authority constraints simply because a path is inconvenient to resolve. Unsupported shapes are rejected rather than silently broadened.

### Backend transformation and integration

The manager and process-sandbox tests cover platform selection, unsupported policy shapes, foreign working directories, symlinked workspaces, managed network preparation, environment transport, helper materialization, and preservation of restrictions across wrapper boundaries.

### macOS Seatbelt tests

The Seatbelt suite includes explicit tests for:
- protected metadata such as `.git` and `.codex`;
- denied paths and glob matching;
- symlinked writable roots and root replacement;
- directory renames and ancestor rebinding;
- protected metadata reached through symlink targets;
- network proxy ports and local binding;
- DNS restrictions;
- Unix-domain-socket allow-lists;
- read-only preferences and platform defaults.

This is a useful reminder that a path check at request time is not enough. The backend must also defend against path replacement and aliasing during execution.

## 4. Linux, macOS and Windows enforcement differences

Codex's shared permission vocabulary does not mean the operating systems enforce it in the same way.

### Linux

The pinned Linux sandbox documentation describes a composition:
- seccomp and `PR_SET_NO_NEW_PRIVS` applied in-process;
- Bubblewrap constructing a restricted filesystem view and namespaces before execution;
- explicit read-only roots, writable-root overlays and denied-subtree masks;
- network namespace isolation when required.

The implementation has additional handling for file descriptors, `/proc`, PID namespaces, WSL aliases, mount planning and Bubblewrap availability/version. WSL1 is rejected for the Bubblewrap path because the required user namespaces are unavailable. The backend may use a bundled helper when system Bubblewrap is missing, but namespace creation failure is surfaced as a warning/error rather than proof that isolation succeeded.

**Portability limit:** Linux namespace and Bubblewrap requirements cannot be assumed available to an ordinary Android application process. Android's app UID and SELinux confinement are valuable baseline controls, but they do not automatically create a per-operation Bubblewrap sandbox.

### macOS

The pinned backend constructs a Seatbelt profile and launches through the fixed system path `/usr/bin/sandbox-exec`. Filesystem roots, denied paths, protected metadata and network policy are translated into Seatbelt rules. Managed proxy ports and explicitly permitted Unix sockets are handled separately. Tests exercise path replacement, symlink and metadata edge cases.

**Portability limit:** Seatbelt policy syntax and macOS services are native platform mechanisms. The policy meaning can be shared; the enforcement implementation cannot.

### Windows

The inspected code has distinct restricted-token and newer Windows sandbox/MXC paths. The wrapper transports a structured permission profile and environment to a sandbox session. The elevated backend can express exact read roots, write roots and read-only carve-outs; the unelevated restricted-token backend supports a narrower legacy-compatible subset. The Codex core README explicitly states that unsupported split-filesystem shapes fail closed rather than being approximated with weaker enforcement. Managed networking has additional backend-level requirements and may require the elevated sandbox.

**Portability limit:** Windows tokens, capability SIDs, private desktops, ACLs and sandbox setup are Windows-specific. A portable permission model must not pretend that all Windows backend modes enforce the same policy shapes.

## 5. Portable patterns versus non-portable mechanisms

### Genuinely portable at the contract/policy level

1. Typed operation intent and canonical arguments.
2. Separate identity, authentication, authorization, approval and execution.
3. Deterministic policy evaluation with explicit version and reason codes.
4. Least-privilege resource scopes and independent filesystem/network capabilities.
5. All-segment restrictive aggregation: one denied component cannot be hidden by an allowed component.
6. Explicit unsupported-capability results and fail-closed behavior.
7. Short-lived, narrowly scoped, replay-resistant authorization.
8. Execution-time revalidation of policy, capability, resource scope and platform support.
9. Bounded deadlines, cancellation, output, storage and audit volume.
10. Redacted audit records and stable provenance references.
11. Testable ports with fake backends and conformance suites.

### Platform-specific and not portable as implementation

- Linux: namespaces, seccomp, Bubblewrap, mount namespaces, Landlock, procfs/fd handling.
- macOS: Seatbelt/Sandbox profiles, sandbox-exec, Mach services and Unix-socket rules.
- Windows: restricted tokens, capability SIDs, ACLs, private desktops and Windows sandbox sessions.
- Android: application UID, SELinux, Keystore, package-scoped storage and Android-specific process/service constraints.
- Web: browser origin sandbox, permission prompts, worker/iframe isolation and browser-managed storage.

The portable layer should express required semantics and minimum enforcement strength. Each backend must declare which semantics it can enforce. If the request requires more than the backend can guarantee, it must return unsupported/denied and not silently continue.

## 6. Research disposition

This deep dive materially advances Stage 1, but does not complete it. Remaining Stage 1 work is to consolidate the platform-neutral execution-boundary specification, review any remaining platform/backend edge cases against the pinned source and ensure the specification's acceptance tests cover the discovered failure modes. Stage 2 (SQLCipher and Tink) follows only after that Stage 1 gate. No `common-types` or `chronicle` implementation begins before both investigations are complete.


## Current Codex product documentation cross-check

A separate check of current Codex product documentation confirms the conceptual split:
- sandbox mode determines what spawned commands can technically access or change;
- approval policy determines when the agent must request permission;
- local network access is off by default;
- platform backends vary, including macOS Seatbelt, Linux Bubblewrap/seccomp, Windows MXC with elevated/unelevated fallbacks, and Linux sandbox use through WSL2;
- safety monitoring may pause unsafe tasks, but is asynchronous and does not replace sandboxing, permissions or result review.

This current product documentation is a distinct source from the pinned repository revision. The pinned source study remains tied to its recorded commit; current product behaviour must not be retroactively attributed to that commit.

Our design borrows the separation of technical enforcement and approval. It does not adopt Codex's whole coding-agent execution model.
