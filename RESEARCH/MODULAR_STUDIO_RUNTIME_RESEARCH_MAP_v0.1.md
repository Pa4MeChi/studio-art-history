# Modular Studio Runtime Research Map v0.1

**Status:** Research and architecture map only. No dependency has been adopted and no production code is claimed.

This document maps public engineering work that may inform a modular, locally capable art-history learning environment. The module names below are project-local pseudonyms. They deliberately describe reusable responsibilities rather than mirror another project's private naming or internal topology.

## 1. Design boundary

The repository's primary purpose remains source-backed art-history knowledge. Runtime experiments must remain separable from the research corpus so that:
- knowledge records can be consumed by more than one application;
- runtime modules can be tested and reused independently;
- model providers can be replaced without changing the knowledge schema;
- network access is optional and policy-controlled;
- private user data and local notes remain local by default;
- no private third-party architecture, unpublished design or non-public material is copied into this public repository.

The first implementation target is a small, auditable local foundation, not a general-purpose autonomous agent.

## 2. Proposed pseudonymous module map

| Public module alias | Responsibility | Stable boundary |
|---|---|---|
| common-types | IDs, versioned records, errors, clocks, provenance and serialization contracts | Platform-neutral data contracts |
| chronicle | Operational event journal, session checkpoints, idempotency and recovery metadata | Append-only journal port plus durable adapter |
| folio | Curated knowledge records, encrypted archive objects, content digests and provenance | Archive API with explicit read/write capabilities |
| arbiter | Deterministic policy evaluation, consent checks, decision records and capability issuance | Pure policy core; no direct storage or network access |
| atelier-runtime | Local event routing, task coordination, lifecycle and recovery orchestration | Depends on contracts; invokes policy and storage ports |
| relay | Optional external model/provider and network adapters | Explicit allow-list, timeouts, quotas and auditable requests |
| vision-workbench | Image metadata, geometry, colour, vector/raster adapters and visual-analysis interfaces | Independent visual ports; no authority over archive or policy |
| model-bridge | Model discovery, tokenizer/runtime metadata, inference adapters and evaluation harness | Provider-neutral request/response contract |

These are conceptual boundaries. Their package layout and dependency direction must be confirmed by dependency-graph tests before implementation.

## 3. Public repositories worth studying

### Shell, tool execution and sandbox boundaries

- [openai/codex](https://github.com/openai/codex) — a substantial Rust implementation worth studying for shell discovery, command construction, process execution, execution policy, filesystem sandboxing, network policy and approval boundaries. Useful starting files include codex-rs/core/src/shell.rs, codex-rs/core/src/exec.rs, codex-rs/core/src/exec_policy.rs, codex-rs/exec-server/src/process_sandbox.rs and codex-rs/exec-server/src/fs_sandbox.rs.
- [openai/openai-agents-python](https://github.com/openai/openai-agents-python) — inspect ShellTool, ApplyPatchTool, approval flow, hosted-container execution and sandbox clients. Its documentation is especially useful because it distinguishes the tool-call protocol from the executor and isolation environment. Local shell approval is not itself a sandbox; the executor must enforce isolation. The documented Unix-local Linux backend adds no OS-level confinement.
- [openai/openai-agents-js](https://github.com/openai/openai-agents-js) — candidate for comparing provider-neutral orchestration and tool interfaces with the Python SDK. Inspect current API and licence before use.
- [modelcontextprotocol/servers](https://github.com/modelcontextprotocol/servers) — examples of tool servers and protocol boundaries; treat each server's permissions, maintenance and security independently.

**Adaptation principle:** implement a narrow command-execution port, not a shell that accepts arbitrary model-generated strings with ambient application privileges. Separate command intent, policy decision, executor, OS sandbox, output limits, cancellation, audit record and human approval. Default to no network and no host-wide filesystem access. A working directory is not a security boundary.

### Encryption and durable storage

- [sqlcipher/sqlcipher-android](https://github.com/sqlcipher/sqlcipher-android) — current Android SQLCipher implementation, intended as the long-term replacement for the older android-database-sqlcipher library. Its current README documents Android API 23+ and ARM/x86 ABIs. Current Community Maven coordinates shown in the README are net.zetetic:sqlcipher-android:4.22.0@aar plus androidx.sqlite:sqlite:2.7.0. This is a candidate, not an adopted dependency.
- [sqlcipher/sqlcipher](https://github.com/sqlcipher/sqlcipher) — underlying encrypted SQLite implementation and security model.
- [tink-crypto/tink-java](https://github.com/tink-crypto/tink-java) — Java cryptographic APIs. The Android Keystore integration exposes AEAD operations and documents API 23+ support. The latest release observed during this research is 1.24.0; pin and review the exact release before any use.
- [google/tink](https://github.com/google/tink) — broader Tink source and design history; prefer the maintained Java repository for Android integration research.

**Layering principle:** SQLCipher can encrypt the database as a whole. Tink may add envelope encryption to selected exported objects, attachments or independently portable records, using authenticated associated data and a key-encryption key protected by Android Keystore. Do not blindly encrypt every database page twice. Define key rotation, backup/restore, key loss, migration and recovery before selecting the combination. Tink is a cryptographic library, not a complete key-management service or database.

### Model definitions, weights and inference

- [huggingface/transformers](https://github.com/huggingface/transformers) — model-definition framework covering text, vision, audio, video and multimodal models, and supporting both inference and training/fine-tuning.
- [ggml-org/llama.cpp](https://github.com/ggml-org/llama.cpp) — local inference runtime, GGUF model format, conversion and quantization tooling. Useful for studying CPU/edge execution and memory trade-offs.
- [QwenLM/Qwen3](https://github.com/QwenLM/Qwen3) and [QwenLM/Qwen3-VL](https://github.com/QwenLM/Qwen3-VL) — language and vision-language model families. Individual Hugging Face checkpoints expose their own model cards and licence metadata; for example, the Qwen3-VL 2B and 8B Instruct cards observed here state Apache-2.0. Verify the exact checkpoint, files and terms rather than assuming the entire family shares one licence.
- [mistralai](https://github.com/mistralai) — inspect current model repositories individually. Mistral checkpoints may use Apache-2.0 or a model-specific open-weight licence; these are not interchangeable.
- [Google Gemma models](https://huggingface.co/google) — open-weight model family with Google usage terms; access and use are subject to the model-specific terms, not a blanket assumption of Apache licensing.
- [llama.cpp model documentation](https://github.com/ggml-org/llama.cpp/blob/master/docs/models.md) — model-format and local-runtime compatibility guidance.

**Important distinction:** model weights are learned numerical parameters, not a retrievable memory store. A tokenizer maps text to token IDs; the model architecture defines computation; weights encode learned statistical parameters; an inference runtime executes the model; a curated knowledge base supplies inspectable, updateable and citable facts. These layers must not be conflated.

A model can be used as a language-generation or visual-language component through a provider adapter. It does not become a dependable art-history teacher merely because its weights are available. Teaching quality needs source-grounded knowledge, deterministic rules, evaluation examples, uncertainty handling and a pedagogy layer.

## 4. Art-history knowledge and training-data path

Build the knowledge base first as structured, source-linked records:
- people, works, places, periods, movements, materials, pigments, techniques and institutions;
- separate verified fact, scholarly interpretation, contested attribution and unknown;
- source URL, author/institution, publication date, access date, licence/rights statement, source excerpt location and confidence;
- links between a record and its evidence, not unsupported generated summaries.

For visual material, prioritize institutional open-access/public-domain collections and explicitly licensed image datasets. Keep image rights and metadata attached to each asset. For books, catalogues and documentary material, use public-domain, openly licensed or specifically permitted material. Public availability does not automatically grant permission to reproduce, scrape, train on or redistribute a work. Do not ingest full copyrighted books or restricted media by default.

A future model-data pipeline should separate:
1. source discovery and rights screening;
2. metadata and provenance capture;
3. OCR/transcription where lawful;
4. normalization and deduplication;
5. annotation by trained reviewers;
6. training/validation/test separation;
7. benchmark creation and evaluation;
8. model or adapter training only after dataset rights and quality gates pass.

Retrieval over a curated corpus is likely to be the first useful capability. Fine-tuning or training a vision-language model is a later, separate research programme with substantial compute, rights, evaluation and maintenance costs.

## 5. Initial build order

1. common-types: provenance-aware record types, IDs, versioning and errors.
2. chronicle: a minimal durable journal interface and test implementation; define crash-safe transaction semantics before choosing storage.
3. folio: source-backed knowledge record format and encrypted-object interface.
4. arbiter: deterministic policy and capability contracts.
5. atelier-runtime: local coordination using only the contracts above.
6. relay: a disabled-by-default external adapter boundary.
7. model-bridge: provider-independent inference contracts and a model evaluation harness.
8. vision-workbench: independently testable visual-data and drawing interfaces.

Do not begin by integrating a remote model or enabling external routing. First make local data flow, authority, provenance, interruption recovery and test seams explicit.

## 6. Acceptance gates before adopting any borrowed code

For each candidate repository or release, record:
- exact repository URL, commit/tag and retrieval date;
- maintainer activity, release cadence, security advisories and open critical issues;
- licence of the repository, individual files, dependencies and model weights;
- provenance and whether the source is upstream or a fork;
- API/ABI, Android minimum SDK, Kotlin/JVM, Gradle and native ABI compatibility;
- transitive dependencies, checksums/signatures and supply-chain evidence;
- privacy, network, filesystem and credential behaviour;
- tests actually run and the exact environment/evidence;
- reason to adopt, independently reimplement, defer or reject.

No code is copied solely because a repository is popular. No candidate is approved by this map.

## 7. Current state

- Research branch only; no dependency added.
- No model weights downloaded.
- No dataset harvested.
- No external provider configured.
- No production module implemented or tested.
- Next useful work: inspect the selected repositories at pinned commits and extract small, independently testable patterns into this repository under its own licence and provenance records.


## 8. Execution-boundary research update — 2026-12-27

The Codex investigation has been extended beyond the initial source inspection. See:
- `RESEARCH/CODEX_POLICY_AND_PLATFORM_ENFORCEMENT_DEEP_DIVE_2026-12-27.md`
- `RESEARCH/EXECUTION_BOUNDARY_SPECIFICATION_DRAFT_v0.1.md`

The draft introduces a **Liaison & Assurance Desk** as a reception/verification coordinator. It checks caller identity, declared purpose, exact operation/call value, evidence, policy provisions, sequence and backend enforcement before requesting a narrowly scoped capability. A purpose statement is not authorization. Unresolved requests remain quarantined; no token reaches an executor until all mandatory gates pass. The desk cannot grant itself authority or replace deterministic policy and OS enforcement.

Stage 1 remains open. Stage 2 follows after the execution-boundary specification and remaining platform review are reconciled. No `common-types` or `chronicle` implementation has started.


## 9. Stage 1 closeout and Stage 2 opening — 2026-12-27

Stage 1 is complete at the specification-research level. The consolidated research baseline is:
- `RESEARCH/EXECUTION_BOUNDARY_SPECIFICATION_v0.2.md`

It settles the minimum portable call envelope, LAD reception/assurance sequence, quarantined token lifecycle, scoped capabilities, executor revalidation, platform capability declarations, module self-integrity/health negotiation, self-stop/quarantine behaviour, cryptographic agility and conformance-test baseline. It is a research specification, not implemented code or independent penetration-test evidence.

The specification also distinguishes Codex's purpose: Codex is a coding/execution agent whose sandbox constrains spawned work and whose approval policy determines when extra permission is needed. Its mechanisms are useful references but not a complete architecture for our modular hybrid system.

Stage 2 has begun with:
- `RESEARCH/SQLCIPHER_ANDROID_4.22.0_CANDIDATE_STUDY_2026-12-27.md`
- `RESEARCH/TINK_JAVA_ANDROID_1.24.0_CANDIDATE_STUDY_2026-12-27.md`
- `RESEARCH/STAGE_2_SQLCIPHER_TINK_RESEARCH_LOG_2026-12-27.md`

Initial candidate versions are SQLCipher Android Community 4.22.0 and Tink Java/Android 1.24.0. Neither is adopted. The full dependency/native SBOM, licence notices, artifact provenance, key lifecycle and runtime compatibility remain under investigation. SQLCipher 5.0.0-rc.1 is research-only and not a production candidate.

Implementation of `common-types` and `chronicle` remains blocked until Stage 2 is complete and reviewed.


## 10. Stage 2 provisional acceptance and Stage 3 authorization — 2026-12-28

Stage 2 has been provisionally accepted and closed at the research/design level at the user's explicit direction. The closeout and limitations are recorded in:
- `RESEARCH/STAGE_2_SQLCIPHER_TINK_RESEARCH_LOG_2026-12-27.md`
- `RESEARCH/STAGE_2_ARTIFACT_PROVENANCE_CHECKPOINT_2026-12-27.md`

The outstanding artifact gates are deliberately deferred to the build-and-validation campaign: independent retrieval and hashing of the exact SQLCipher AAR and Tink JAR, package inspection, native ELF analysis, 16-KiB alignment checks, source-to-binary correspondence and reproducibility work. No production dependency adoption is permitted until those gates and the relevant acceptance tests pass.

The user's approval authorizes Stage 3 to begin. Stage 3 scope is limited to independently testable `common-types` and `chronicle` foundations. Work must:
- begin with contract and dependency-boundary design, then implement only the minimum justified surface;
- keep platform-neutral types free of Android imports;
- define stable IDs, versioning, provenance, typed errors, clock/time semantics and serialization rules;
- define journal event identity, ordering, idempotency, append semantics, checkpointing, interruption recovery and retention boundaries;
- include deterministic unit/property tests and failure-injection tests for duplicate events, interrupted writes, malformed records, ordering and recovery;
- record exact dependency versions, licences and provenance before adding dependencies;
- avoid choosing SQLCipher or Tink as runtime dependencies merely because Stage 2 studied them;
- avoid implementing folio, arbiter, runtime coordination, relay, model or vision modules in this stage;
- avoid private repository identifiers, non-public architecture details or confidential project material in this public repository.

Stage 3 is authorized to start, but its code is not yet claimed to exist or pass tests. No default-branch merge, public release, credential/permission change or external service deployment is authorized by this stage transition.


## 11. Stage 3 first implementation slice — 2026-12-28

Stage 3 has begun in a separate construction branch:
- Branch: `construction/stage-3-common-types-chronicle-v0.1`
- Draft PR #2: https://github.com/Pa4MeChi/studio-art-history/pull/2
- Base: `construction/art-history-foundation-v0.1`
- The existing foundation PR #1 remains open and unmerged.

Initial source surface:
- `modules/common-types`: namespaced identifiers, schema versions, provenance, content digests, UTC clock port, typed errors and serialization codec interface.
- `modules/chronicle`: immutable event envelopes, deterministic digest-input encoding (not a frozen wire format), append/idempotency/atomic-batch contracts, ordered reads and verified-checkpoint recovery contract.
- Contract tests cover validation, exact-byte digest matching, record invariants, defensive payload copying, ordering, exact replay, idempotency conflict, all-or-none batch rejection and checkpoint recovery.
- A JDK 17 shell test script and JVM-only GitHub Actions workflow were added. No Android compatibility test is run by that workflow.

Initial language choice: Java 17/JDK-only is provisional for this first portable JVM slice. It is not a final cross-platform language or packaging decision. No external dependency, database, crypto provider, serialization format, network service or persistent journal backend has been selected.

Verification status: the test script has not yet been independently executed in the current environment. A workflow run was not returned when queried for the latest push. Therefore the code is committed for review but is not represented as a passing build. The in-memory journal is a test fixture only and does not establish crash durability, fsync semantics, or filesystem atomicity.

No merge, default-branch change, release, or private-architecture disclosure occurred. Stage 3 remains open; next work is source review, actual test execution, contract edge-case expansion and a decision on whether the initial Java/JVM surface should remain or be replaced before additional modules depend on it.


### Stage 3 contract test evidence — 2026-12-28

The JVM-only GitHub Actions run completed successfully:
- Workflow: `Stage 3 JVM contracts`
- Run ID: `52180976236`
- Tested commit: `74f0481cfb3f676f0d7a81bea5147757197e68d3`
- Compiler: `javac 17.0.21.1`
- Output: `common-types contract tests: PASS`; `chronicle contract tests: PASS`
- Run record: https://github.com/Pa4MeChi/studio-art-history/actions/runs/52180976236

The workflow is JVM contract testing only. It does not test Android compatibility, persistent storage, crash durability, cryptographic security, or platform adapters. PR #2 remains draft and unmerged. Review is still required before expanding the module surface or making the initial language choice permanent.

A second workflow run triggered by the pull-request event also completed successfully:
- Run ID: `52180985286`
- Tested head commit: `74f0481cfb3f676f0d7a81bea5147757197e68d3`
- Job `contract-tests`: completed, conclusion `success`
- Run record: https://github.com/Pa4MeChi/studio-art-history/actions/runs/52180985286
