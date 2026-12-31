# Model-Independent Inference Environment — Research Proposal v0.1

**Prepared:** 2026-12-31  
**Status:** Architecture research proposal. No runtime, model, provider or deployment selected. No implementation or model execution performed.

## 1. Purpose

Investigate the design of a small, resource-aware, model-independent inference environment that can access multiple compatible model formats and execution runtimes through stable provider interfaces.

The objective is to own the orchestration, model catalogue, capability descriptions, provider contracts, resource policy and evidence trail, while initially relying on established inference runtimes for the underlying numerical execution. Components may later be replaced, extended or implemented directly where measured requirements justify the cost and complexity.

This is not a proposal to write a complete neural-network inference engine from scratch as the first step.

## 2. Design principles

1. **Model independence:** application logic must not depend directly on one model family, publisher or runtime.
2. **Runtime independence:** execution engines are replaceable behind explicit adapters.
3. **Deterministic authority:** routing, permissions, resource limits and execution policy are enforced by deterministic code, not delegated to a model.
4. **Evidence before claims:** model capability, compatibility, licence status and performance are established separately.
5. **Small operating footprint:** load only the capabilities needed for a task; release resources when work completes.
6. **Offline-first option:** local execution must not acquire network access merely because a runtime supports it.
7. **Explicit external access:** any future hosted-provider adapter is a separate, visible and policy-controlled route, never a silent fallback.
8. **Reproducibility:** exact model revisions, runtime revisions, configuration, artifacts and test conditions are recorded.
9. **Replaceability:** failure or removal of one provider must not corrupt the registry or make unrelated providers unavailable.
10. **No compulsory telemetry:** model use, prompts, outputs, diagnostic traces and performance data are not uploaded by default.

## 3. Proposed architecture

### 3.1 Model and artifact catalogue

A local catalogue records:
- model identifier and publisher;
- immutable repository revision or release identity;
- architecture and declared task capabilities;
- tokenizer and supporting asset identities;
- model, code, tokenizer and asset licences/notices;
- artifact sizes and cryptographic hashes;
- provenance and source locations;
- known limitations and compatibility claims;
- installation, update and removal state.

Weights, tokenizer, runtime, adapter and auxiliary assets are separate catalogue objects. A model family name is not sufficient evidence of the licence or identity of a particular artifact.

### 3.2 Capability and resource assessor

A deterministic assessor compares a task requirement with:
- processor architecture and supported instruction sets;
- operating-system/API constraints;
- available memory and storage;
- runtime features;
- context and working-memory requirements;
- accelerator availability, where relevant;
- measured performance history;
- licence and integrity state.

Compatibility is a conservative, evidence-backed result. It is not inferred from parameter count or a model-card marketing claim.

### 3.3 Runtime adapters

A common provider interface separates the environment from execution engines. Initial research candidates:

- llama.cpp;
- LiteRT-LM;
- ExecuTorch.

Other runtimes may be considered only when a concrete model or capability requires them.

The first implementation should not embed several runtimes without a demonstrated need. A small proof-of-concept comparison should establish the minimum useful runtime set.

### 3.4 Common provider contract

A provider should expose the following operations:

- inspect runtime, model identity, revision and capabilities;
- validate artifact integrity and declared compatibility;
- load and unload with bounded resource accounting;
- execute a typed, bounded request;
- optionally stream incremental output;
- cancel execution and release transient resources;
- report health without exposing user content;
- report resource use and execution timing;
- return typed, bounded errors.

The exact interface and data types remain open. This list defines required behaviour, not an existing API.

### 3.5 Deterministic router

The router selects a provider using:
- requested task capability;
- exact model and runtime compatibility;
- artifact integrity and provenance;
- licence eligibility;
- available resource budget;
- user-authorised execution mode;
- privacy and network policy;
- provider health and measured performance.

The router must:
- reject unknown or unverified providers;
- refuse incompatible or over-budget execution;
- avoid silent model/provider substitution;
- avoid silent remote fallback;
- preserve the reason for each routing decision;
- permit an explicit no-execution outcome.

A model may propose a tool or route, but cannot grant itself permission or alter routing policy.

### 3.6 Deterministic Master Orchestrator

The Master is a policy-governed decision engine, not a language model. It coordinates requests, selects permitted services, compares outputs, handles uncertainty, enforces resource budgets and decides whether to proceed, retry, request clarification or stop.

A small language model may be one subordinate provider. It is not the authority for permissions, routing or execution.

### 3.7 Evidence and observability

Record non-sensitive execution metadata:
- provider and model revision;
- runtime revision and configuration;
- request class and bounded task identifier;
- selected route and decision reason;
- execution duration and resource metrics;
- completion, cancellation or failure status;
- artifact integrity and policy-check outcome.

Do not record prompt or response content in ordinary diagnostic logs. Any content-bearing evaluation record must be deliberately created within a controlled research dataset with appropriate rights and privacy review.

## 4. Local and external provider boundary

Local execution is the initial proof-of-concept target.

A future external-provider adapter may be considered, but it must be isolated from the local route and governed by explicit endpoint identity, authentication, data disclosure, user authorisation, exact payload scope, retention/terms review, timeouts and failure behaviour.

The router must never interpret local failure as permission to send the request elsewhere.

No paid API, subscription, cloud inference, hosted account, recurring expense or cloud billing is authorised by this proposal.

## 5. Licensing, provenance and telemetry review

Every runtime, model, tokenizer, converter, quantised artifact and supporting component requires separate review.

The review must identify:
- exact licence text and version;
- attribution and notice obligations;
- redistribution and modification conditions;
- restrictions specific to model weights or acceptable use;
- third-party components and inherited obligations;
- telemetry, update checks and network behaviour in the runtime/application;
- data retention and training terms for any hosted service;
- source-to-binary or source-to-checkpoint correspondence where evidence exists.

A permissive licence does not prove absence of telemetry. A model licence does not automatically cover its runtime, tokenizer, conversion tool or companion application.

## 6. Candidate runtime research

### llama.cpp
Investigate its model-format coverage, CPU execution, quantisation, Android/NDK support, memory management, cancellation, licence and native dependency inventory.

### LiteRT-LM
Investigate mobile execution, supported model formats, accelerator delegates, packaging, API compatibility, memory use, licence and supported model architectures.

### ExecuTorch
Investigate export and runtime workflow, Android packaging, supported language-model APIs, operator coverage, build complexity, licensing and memory/performance.

No winner is selected. The comparison must use the same pinned task, model where compatible, device class, context, quantisation and measurement method where possible.

## 7. Small resident language model and vocabulary

A compact pretrained language model may be used as one provider. A project-specific vocabulary, ontology, retrieval corpus and structured schemas can supply domain concepts without requiring an entirely new tokenizer or language model.

Changing a pretrained model's tokenizer or vocabulary is not a harmless dictionary update: token IDs, embedding matrices and learned representations are coupled. Any tokenizer modification requires a compatible training or adaptation plan and separate evaluation.

The preferred initial research path is:
1. retain the pretrained tokenizer;
2. define a versioned domain vocabulary and concept graph;
3. keep sourced knowledge in a separate retrieval store;
4. provide bounded context and structured output contracts;
5. evaluate whether a small model can use those resources reliably;
6. investigate adaptation or training only when measured gaps justify it.

## 8. Evaluation plan

Evaluate the environment independently from model quality.

**Platform tests**
- registry integrity and duplicate identity handling;
- provider discovery and capability matching;
- deterministic route selection;
- incompatible and untrusted artifact rejection;
- resource-budget enforcement;
- cancellation and cleanup;
- provider crash and restart recovery;
- no-network enforcement for local-only configuration;
- no silent fallback or substitution;
- redaction and diagnostic privacy.

**Runtime measurements**
- artifact size;
- cold-load time;
- peak process memory;
- first-result latency;
- throughput;
- sustained resource use;
- cancellation latency;
- error and recovery behaviour.

**Model evaluation**
- factual and task accuracy;
- calibration and uncertainty;
- source fidelity where relevant;
- repeatability;
- known limitations.

Platform correctness and model quality must not be collapsed into one score.

## 9. Proposed work sequence

| Work package | Purpose | Status |
|---|---|---|
| IE-01 | Requirements and threat boundaries | Proposed |
| IE-02 | Model/artifact descriptor and provenance schema | Not started |
| IE-03 | Provider interface contract | Not started |
| IE-04 | Runtime comparison and licence inventory | Not started |
| IE-05 | Deterministic router and resource policy design | Not started |
| IE-06 | Offline proof-of-concept harness | Not started |
| IE-07 | One runtime/provider integration | Not started |
| IE-08 | Failure, cancellation and privacy tests | Not started |
| IE-09 | Reproducibility and independent review | Not started |

## 10. Boundaries and non-claims

This proposal does not:
- select or endorse a model or runtime;
- claim that any model can be loaded by one universal runtime;
- promise compatibility across all devices or architectures;
- define a particular end-user application or user interface;
- authorise a hosted provider, paid service or cloud billing;
- authorise deployment or processing of real user data;
- claim that a deterministic router makes model outputs factually correct;
- claim that model quality, platform security or privacy has been independently certified.

The next research step is to specify the model/artifact descriptor and provider contract, then compare the minimum runtime candidates against a reproducible, no-cost test plan.
