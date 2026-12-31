# Stage 6 — Candidate Model and Cost Feasibility Survey v0.1

**Prepared:** 2026-12-31  
**Status:** Desk survey only. No candidate selected, downloaded, run or benchmarked. No paid API or cloud service used.

## 1. Constraints

- No paid model API, subscription, cloud inference, recurring service or cloud billing.
- Prefer locally runnable weights and documented licenses.
- Do not upload private user data.
- Separate text capability from image/audio/video capability.
- Record exact model revision, tokenizer, quantisation, runtime and file checksums before evaluation.
- Model quality, license, download size, memory demand and Android compatibility are separate questions.

## 2. Preliminary candidates

### Candidate A — Qwen3.5-4B

- Model: Qwen/Qwen3.5-4B
- Model-card task: image-text-to-text.
- Repository metadata identifies Apache-2.0 licensing.
- Official repository: https://huggingface.co/Qwen/Qwen3.5-4B
- Preliminary relevance: small multimodal candidate for text/image tasks.
- Unresolved: immutable revision, official inference/runtime instructions, quantised artifact provenance, GGUF availability and conversion/redistribution terms, RAM/thermal/latency behaviour, audio/video support and language coverage for Indian art-history materials.
- No local execution or device test performed.

### Candidate B — Qwen3.5-9B

- Model: Qwen/Qwen3.5-9B
- Model-card task: image-text-to-text.
- Repository metadata identifies Apache-2.0 licensing.
- Official repository: https://huggingface.co/Qwen/Qwen3.5-9B
- Preliminary relevance: larger comparison candidate for source-grounded text and image reasoning.
- Unresolved: immutable revision, quantised artifact provenance, runtime compatibility, actual memory/thermal/latency demand and suitability for any target device.
- Not assumed viable on a 4 GB RAM handset.

### Candidate C — Ministral 3 (3B)

- Model family: Ministral 3 3B, base/instruct/reasoning variants.
- Mistral documents Apache-2.0 weights and image-understanding capability.
- Official documentation: https://docs.mistral.ai/models/ministral-3-3b-25-12
- Release announcement: https://mistral.ai/news/mistral-3/
- Preliminary relevance: small edge-oriented multimodal candidate.
- Unresolved: exact checkpoint/revision and quantisation, local Android runtime support, effective memory demand, license notices for associated files and performance on art-history/Indian poetics tasks.
- Vendor GPU memory figures are not a direct prediction of CPU-only Android RAM use.

### Candidate D — Ministral 3 (8B)

- Model family: Ministral 3 8B, base/instruct/reasoning variants.
- Official documentation: https://docs.mistral.ai/models/ministral-3-8b-25-12
- Preliminary relevance: higher-memory comparison candidate.
- Not a first-choice candidate for a 4 GB handset. Actual memory and latency must be measured.
- No model run.

## 3. Execution route: llama.cpp

The official llama.cpp Android documentation describes an Android Studio GUI binding, model loading from app-private storage or a content URI, a Kotlin Flow inference interface, a Termux route and Android NDK cross-compilation for arm64-v8a with an example Android API 28 baseline. It warns that context size affects memory and that memory spikes may cause process termination.

Sources:
- https://github.com/ggml-org/llama.cpp/blob/master/docs/android.md
- https://github.com/ggml-org/llama.cpp/blob/master/docs/build.md

This establishes that an Android runtime/build route exists. It does not establish that any particular model will run acceptably on the Redmi 9i or all API28/29 devices. Pin a reviewed runtime commit before adoption; separately review runtime license, native dependencies, model conversion and redistribution terms.

## 4. Candidate tiers

| Tier | Candidate | Intended use | Disposition |
|---|---|---|---|
| Small multimodal | Qwen3.5-4B | Low-resource text/image candidate | Investigate first; not selected |
| Small multimodal | Ministral 3 3B | Cross-family comparison | Investigate first; not selected |
| Larger multimodal | Qwen3.5-9B | Higher-memory comparison | Defer pending resource feasibility |
| Larger multimodal | Ministral 3 8B | Higher-memory comparison | Defer pending resource feasibility |

No claim is made that the small models can perform all five 5D-AIE dimensions. Audio generation, audio perception, video understanding, long-term learner modelling and genuine multisensory experience must be evaluated separately. Text/image input does not imply full audio-visual generation or human sensory experience.

## 5. Device and resource cautions

The candidate acceptance device previously identified is a Redmi 9i / M2006C3LII running Android 10 (API 29). Reverify exact RAM variant, available memory, storage headroom, thermal limits, CPU performance and GPU/NPU support before any local model test.

Measure:
- quantised weight-file size;
- runtime and tokenizer memory;
- KV cache at selected context length;
- image/audio preprocessing buffers;
- native-library overhead;
- peak process RSS/PSS;
- cold-load time;
- tokens per second and first-token latency;
- sustained thermal throttling;
- battery draw;
- failure and recovery behaviour.

Do not download large weights to the handset before verifying artifact size and resource feasibility. First inspect exact artifacts and, if free hardware is available, smoke-test the model/runtime combination elsewhere. No physical device test is authorised by this survey.

## 6. Cost and licensing

The listed weights are described by their repositories/vendors as Apache-2.0. Before use, verify the exact pinned revision's LICENSE, NOTICE, model card, tokenizer and additional assets. A model license does not automatically settle training-data, trademark, privacy, safety or output questions.

Local inference avoids per-token API charges but still consumes storage, battery, device lifetime, bandwidth and engineering time. No paid service is proposed.

## 7. Next research step

Do not select a winner yet. Obtain exact immutable model revisions and license files; exact artifact sizes and hashes; a pinned llama.cpp Android build revision and dependency/license inventory; a minimal reproducible host smoke test on free hardware if available; a resource budget before handset download or physical test; and a small text-only comparison before image tasks.

Candidate selection remains pending. This is not a performance result, compatibility guarantee or endorsement.
