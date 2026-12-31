# Stage 6 — Reproducible Evaluation Harness Design v0.1

**Prepared:** 2026-12-31  
**Status:** Design only. No harness code, model adapter, benchmark execution or model evaluation has been performed.  
**Constraints:** No paid API, cloud billing, private user data, production deployment or device test.

## 1. Purpose

Specify a small, inspectable harness that can execute a frozen benchmark against a pinned local model/runtime and preserve enough evidence to reproduce and audit every run. It must not become a general-purpose agent or execute arbitrary tools.

## 2. Execution boundary

The first harness should:
- run offline against a locally available model/runtime where feasible;
- read only a declared benchmark package and model artifact path;
- write outputs only to a declared run-output directory;
- make no network requests during inference;
- execute no shell commands supplied by a model;
- expose no filesystem, browser, app, credential or device-control tools to the model;
- enforce item, token, wall-clock and output-size limits;
- record failures and abstentions rather than silently retrying until a preferred answer appears.

Any network activity required to obtain model weights or sources occurs separately, before the run, and is recorded. The benchmark runner itself should operate with network disabled.

## 3. Versioned run manifest

Each run manifest should include:
- run ID generated before execution;
- timestamp and timezone;
- benchmark package version and content hashes;
- item IDs and exact prompt hashes;
- source-pack version, source IDs and evidence snapshot hashes;
- model repository, exact immutable revision and license reference;
- model artifact filenames, sizes and SHA-256 hashes;
- tokenizer revision and hash;
- quantisation and conversion provenance;
- runtime name, version, commit and build configuration;
- host OS, architecture, CPU/GPU/NPU, RAM and relevant accelerator details;
- inference parameters, context length, seed where supported, sampling configuration and system prompt hash;
- network-disabled confirmation;
- output schema version;
- operator and scorer IDs where consent permits.

Do not store credentials, personal data or irrelevant device identifiers.

## 4. Item execution protocol

1. Verify the benchmark manifest and all referenced content hashes.
2. Verify model and tokenizer artifact hashes.
3. Verify the runtime version and configuration.
4. Confirm network is disabled and output path is inside the declared run directory.
5. Load the model and record cold-load duration and peak memory where measurable.
6. Execute each item under its declared condition. Closed-book and source-assisted runs remain separate.
7. Capture the exact prompt, raw output, token counts, latency, memory samples, exit status and any error.
8. Do not modify prompts mid-run. Any change creates a new run configuration.
9. Preserve failed, timed-out, refused and truncated outputs as results with explicit status.
10. Generate a machine-readable manifest and human-readable summary.

Repeated trials must use a new run ID and preserve their own outputs. If a runtime cannot guarantee deterministic generation, record that limitation and use the benchmark's prescribed repeated-trial procedure.

## 5. Output record schema

Each item result should contain:
- run ID;
- item ID and item version;
- condition;
- prompt hash;
- raw output file reference and SHA-256;
- model/runtime identifiers;
- start/end timestamps;
- time to first token and total latency where available;
- input/output token counts where available;
- peak memory measurement and measurement method;
- completion status: completed, refused, timed out, runtime error, resource exhausted, invalid output or interrupted;
- retry relationship, if a separately authorised repeat exists;
- operator notes.

The harness must not assign scholarly scores. Human scoring is a separate process using a frozen rubric and independent score sheets.

## 6. Separation of benchmark and scoring

- Benchmark prompts and answer keys are immutable during a run.
- Model outputs are stored before scoring begins.
- Scorers receive the exact prompt, source pack, rubric and raw output.
- A model must not generate its own answer key or judge its own output as authoritative.
- Preserve independent score sheets, critical-error flags, disagreement and adjudication records.
- Do not compute a single blended score by default.

For 5D-AIE, teacher-performance evidence and learner-capability records are separate datasets linked only by a non-identifying task/session key. Do not infer learner capability from teacher fluency or teacher quality from learner outcome alone.

## 7. Data layout proposal

A run package may contain:
- manifest.json
- benchmark_snapshot/
- prompts/
- source_pack_manifest.json
- outputs/<item-id>/<condition>/<trial-id>.txt
- telemetry/<trial-id>.json
- checksums.sha256
- scoring/ (created separately by human scorers)
- report.md

Do not embed copyrighted source texts beyond lawful evidence notes. Store source URLs, bibliographic metadata, short permitted excerpts and hashes where appropriate.

## 8. Security and reproducibility controls

- Use a fresh, dedicated working directory.
- Validate all paths; reject path traversal and symlinks escaping the run root.
- Apply strict size and time limits.
- Avoid model-controlled filenames or paths.
- Treat model outputs as untrusted text.
- No arbitrary code execution, shell, network, browser or tool calls.
- Keep model weights read-only during the run.
- Record runtime errors without exposing secrets.
- Hash all inputs and outputs.
- Keep the runner itself small enough for manual inspection.

The harness is a research utility, not a sandbox or security certification of the model/runtime. Stage 1 and Stage 5 independent security reviews remain outstanding.

## 9. Open decisions before implementation

- Candidate model and exact immutable revision.
- Runtime and pinned commit.
- Host execution environment and availability of free hardware.
- Supported model artifact format and conversion route.
- Tokenization/counting method.
- Memory and timing instrumentation available without paid tools.
- Whether the first run is text-only and which benchmark version is sufficiently reviewed.
- How to preserve lawful source evidence snapshots.

## 10. Current status

The harness design is prepared. Implementation is deferred until the candidate model, runtime, benchmark version and host environment are selected and their artifacts can be pinned. No model evaluation has occurred.
