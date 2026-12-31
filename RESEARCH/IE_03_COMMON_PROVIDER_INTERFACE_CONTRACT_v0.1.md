# IE-03 — Common Provider Interface Contract v0.1

**Prepared:** 2026-12-31  
**Status:** Architecture contract draft. No runtime adapter or executable provider is implemented by this document.

## 1. Purpose

IE-03 defines the minimum language-neutral contract between the model-independent inference environment and an execution provider. A provider may wrap an established local runtime. The interface must keep orchestration, policy, catalogue identity and application logic independent of runtime-specific APIs.

This contract follows IE-02: every executable model, artifact bundle, runtime and adapter must be identified by the descriptors and provenance records defined there.

## 2. Authority boundary

The provider executes only a request already authorised by the deterministic Master Orchestrator and router.

The provider:
- cannot grant permissions;
- cannot change network policy;
- cannot choose a different model, runtime or endpoint silently;
- cannot exceed the resource budget supplied with the request;
- cannot convert a local failure into a remote request;
- cannot treat model-generated text as an instruction to alter platform policy.

The provider is an execution component, not the policy authority.

## 3. Contract principles

1. Typed requests and responses; no unbounded free-form control channel.
2. Explicit model, artifact, runtime and adapter identities.
3. Bounded input, output, time, memory and concurrency.
4. Cancellation is a first-class operation.
5. Streaming is optional and has defined terminal semantics.
6. Errors are typed, bounded and non-sensitive.
7. Health and resource reporting must not expose prompt or response content.
8. No implicit network access, telemetry, model download or provider substitution.
9. Lifecycle operations are idempotent where practical.
10. Provider-specific extensions must not weaken the common contract.

## 4. Provider lifecycle

A provider implementation should expose these logical operations:

### 4.1 inspect

Return provider identity, runtime identity and revision, supported model/artifact formats, supported capabilities, platform constraints, feature flags and declared network behaviour.

Inspection must not load model weights or execute user content.

### 4.2 validate

Validate that the requested model and artifact bundle are known to the catalogue, their integrity state is acceptable, required files are present, and the provider claims support for the required format and capability.

Validation does not itself authorise execution. Policy checks remain with the orchestrator/router.

### 4.3 load

Load one explicitly identified model bundle under a supplied resource budget and cancellation/deadline policy.

Return a provider-owned loaded-model handle and actual resource observations. A load request must not resolve a family name to an arbitrary latest revision.

### 4.4 unload

Release the loaded model and provider-owned resources. Unload should be safe to retry and should report resources that could not be released.

### 4.5 execute

Accept a typed request containing:
- request ID and bounded task class;
- exact model and bundle identity;
- loaded-model handle;
- input payload or content reference;
- structured generation/execution parameters;
- maximum input and output sizes;
- deadline and cancellation token;
- resource budget;
- permitted execution mode and network policy;
- output schema or response constraints, where applicable.

Return a typed result with request ID, exact provider/model/runtime identities, status, structured output, usage/resource metrics and evidence metadata. Provider must not silently rewrite the requested model or parameters.

### 4.6 stream (optional)

If supported, emit ordered events:
- started;
- output-chunk;
- progress/usage update, where safe;
- completed;
- cancelled;
- failed.

Exactly one terminal event must be emitted. Chunks already emitted cannot be retracted; cancellation must prevent further output after the terminal cancellation event. Streaming must be explicitly requested and advertised by provider inspection.

### 4.7 cancel

Cancel a specific active request by request ID. Cancellation should be idempotent. The provider reports whether cancellation was accepted, whether execution had already terminated, and when resources are released. A provider that cannot guarantee immediate interruption must report bounded cancellation behaviour rather than pretending cancellation is instantaneous.

### 4.8 health and resource report

Report readiness, loaded handles, active request count, provider/runtime health, memory and other available resource metrics. Do not include prompt text, generated text, user identifiers or secrets.

## 5. Typed data model

The common contract should define these logical types:

- **ProviderDescriptor**: provider ID, adapter revision, runtime identity, supported formats/capabilities, platform requirements, feature flags and network declaration.
- **ModelRef**: exact IE-02 model ID and immutable revision.
- **BundleRef**: exact bundle ID/revision and artifact membership.
- **ArtifactRef**: IE-02 artifact ID, digest and verification state.
- **LoadRequest**: ModelRef, BundleRef, resource budget and policy context.
- **LoadedHandle**: opaque provider-scoped handle, exact loaded identities and lifecycle state.
- **ExecutionRequest**: request ID, handle, bounded input, parameters, deadline, cancellation reference and output constraints.
- **ExecutionResult**: terminal status, output, identities, usage and non-sensitive diagnostics.
- **StreamEvent**: typed event, sequence number, request ID and terminal marker.
- **ResourceBudget**: maximum memory, input/output size, execution duration, concurrency and any applicable accelerator allowance.
- **CapabilityClaim**: capability identifier, evidence state, constraints and evidence references.
- **ProviderError**: stable error code, retryability, safe message and bounded structured details.

Exact language-specific types and serialisation are implementation choices. They must preserve the semantics above.

## 6. Error taxonomy

At minimum, distinguish:
- invalid_request;
- unknown_model_or_artifact;
- integrity_failure;
- licence_or_policy_denied;
- unsupported_format;
- unsupported_capability;
- incompatible_platform;
- resource_budget_exceeded;
- load_failed;
- provider_unavailable;
- execution_timeout;
- cancelled;
- output_limit_exceeded;
- runtime_failure;
- internal_contract_violation.

Errors must not include secrets, unrestricted filesystem paths, prompt/response content or raw stack traces in ordinary caller-visible messages. Diagnostic detail may be retained separately with redaction and access controls.

Retryability is contextual. For example, a resource-budget rejection is not fixed by blind retry, and a provider crash must not trigger a remote fallback.

## 7. Determinism and substitution rules

- The caller specifies exact model and bundle identities.
- The router specifies the selected provider/runtime and records the reason.
- Provider validation must reject an identity mismatch.
- A provider cannot substitute another quantisation, tokenizer or revision without a new, explicit routing decision.
- Any retry records the same or newly authorised route and its reason.
- If no permitted provider can satisfy the request, return a typed no-provider/unsupported result.
- Remote execution is never an automatic recovery path.

Determinism means the same policy inputs and registry state yield the same route decision. It does not promise identical model outputs across hardware or runtime implementations.

## 8. Concurrency, isolation and lifecycle safety

The initial implementation should prefer a single-process, bounded-concurrency design. Providers must declare whether they support multiple loaded models and concurrent requests. Unsupported concurrency is rejected rather than guessed.

A loaded handle is scoped to its provider instance and cannot be reused after unload, provider restart or identity change. Requests must not share mutable prompt buffers or cancellation state accidentally. Provider crashes invalidate affected handles and produce explicit failure records.

Multi-process execution, remote providers and cross-device execution remain out of scope until separately specified and authorised.

## 9. Network and privacy contract

A local provider must declare whether it can access the network and must operate under an enforceable no-network policy for local-only mode. Runtime update checks, telemetry, crash uploads and model downloads must not occur implicitly.

The interface must not require content-bearing logs. Default diagnostic records contain identities, request class, timing, resource observations, status and error codes only. Content-bearing evaluation capture is a separate controlled research action, not ordinary provider logging.

## 10. Contract conformance tests

A future provider must pass tests for:
1. exact identity reporting and mismatch rejection;
2. validation before load;
3. bounded load and execution;
4. rejection of over-budget requests;
5. correct unload and resource accounting;
6. cancellation and terminal stream semantics;
7. typed errors and safe diagnostics;
8. provider crash and stale-handle behaviour;
9. no silent substitution or remote fallback;
10. no-network local mode and no implicit telemetry;
11. concurrency limits and request isolation;
12. reproducible reporting of runtime and adapter revisions.

These are proposed tests, not completed test results.

## 11. Open decisions

- concrete language and ABI for the first adapter;
- synchronous versus asynchronous call boundary;
- payload transport and memory ownership;
- streaming back-pressure mechanism;
- cancellation guarantees available from each candidate runtime;
- resource metric portability and measurement accuracy;
- sandboxing and process isolation for untrusted runtime components;
- version negotiation and compatibility policy.

Resolve these after IE-04 runtime and licence comparison, not by prematurely binding the contract to one runtime.

## 12. Exit criteria for IE-03

IE-03 can be considered specification-complete when:
- all lifecycle operations and terminal states are unambiguous;
- identity references align with IE-02;
- error and cancellation semantics are testable;
- resource, network and privacy boundaries are explicit;
- runtime-specific limitations can be represented without weakening the common contract;
- a minimal conformance suite can be implemented without choosing a model family.

No runtime integration, model download, application integration or deployment is authorised by this contract.
