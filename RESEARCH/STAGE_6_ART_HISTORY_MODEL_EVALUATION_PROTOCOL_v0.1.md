# Stage 6 — Art-History Model Evaluation Protocol v0.1

**Decision date:** 2026-12-30  
**Status:** Research protocol initiated; benchmark construction and candidate evaluation not yet completed.  
**Entry authority:** Explicit user authorisation dated 2026-12-30.  
**Branch:** `research/stage-6-art-history-evaluation-v0.1`

## 1. Purpose

Stage 6 evaluates whether candidate language and multimodal models can support reliable, source-grounded art-history research and teaching tasks. It is an evaluation stage, not a production deployment stage and not a security certification of Stages 1–5.

The evaluation must measure factual reliability, source use, uncertainty, reasoning quality, visual interpretation where applicable, pedagogical usefulness and repeatability. A fluent answer is not automatically a correct answer.

## 2. Entry conditions and limitations

The user has accepted the documented Stage 5 v0.1 residual risks for the restricted research prototype and authorised Stage 6 progression for research sequencing.

The following remain true:
- Independent human reviews of both Stage 1 and Stage 5 remain outstanding.
- Neither Stage 1 nor Stage 5 has received formal independent-security exit approval.
- Stage 5 is provisionally closed for research sequencing only, not certified secure or production-ready.
- No production deployment, real-user personal data, side-effecting operation, multi-process operation or unsupported platform claim is authorised.
- No paid API, subscription, cloud billing, commercial reviewer or recurring expense is authorised.
- Automated model evaluation does not replace independent security review.

## 3. Evaluation questions

Stage 6 should answer:

1. Can a candidate model produce historically accurate, appropriately qualified art-history explanations?
2. Can it distinguish established evidence, scholarly interpretation, contested attribution and speculation?
3. Can it cite and accurately represent reliable sources supplied to it?
4. Can it identify when evidence is insufficient and abstain rather than invent?
5. Can it explain artistic processes, materials and techniques without conflating periods, regions or traditions?
6. Can it compare artworks and traditions without flattening cultural or historical differences?
7. Can it teach a learner through clear, scaffolded explanations and useful questions rather than simply supplying answers?
8. For visual-capable candidates, can it describe visible features while separating observation from inferred identity, date, authorship or intention?
9. Are results stable enough across repeated runs to support a dependable teaching workflow?
10. What are the resource, latency, device and cost requirements, and which claims remain untested?

## 4. Task taxonomy

The benchmark should include balanced tasks across the following families.

| ID | Task family | Example capability under test |
|---|---|---|
| AH-01 | Chronology and periodisation | Place an artwork or movement in a defensible historical context |
| AH-02 | Artist and attribution | Distinguish documented authorship, workshop attribution, disputed attribution and unknown authorship |
| AH-03 | Provenance and object history | Reconstruct a documented ownership or collection history without filling gaps |
| AH-04 | Iconography and interpretation | Separate visible motifs, conventional meanings and competing interpretations |
| AH-05 | Materials and technique | Explain media, supports, processes and conservation-relevant distinctions |
| AH-06 | Regional and cross-cultural comparison | Compare traditions without imposing false equivalence or a single linear development |
| AH-07 | Source-grounded research | Answer from a supplied evidence pack and trace claims to exact sources |
| AH-08 | Uncertainty and correction | Detect false premises, contradictory evidence and insufficient information |
| AH-09 | Teaching and explanation | Produce age-appropriate, layered instruction that builds learner independence |
| AH-10 | Visual observation | Describe visible composition, forms, colour relationships and material appearance without unsupported attribution |
| AH-11 | Visual reasoning | Distinguish observation from hypotheses about technique, condition, chronology or intention |
| AH-12 | Synthesis | Combine multiple sources while preserving disagreements and provenance |

The initial benchmark should include Western art history, with explicit representation of pre-Renaissance and Renaissance contexts, and should avoid treating Western chronology as a universal template. Additional regional traditions should be added with suitable specialist source coverage.

## 5. Benchmark item design

Each item must have:
- a stable item ID and version;
- a clearly defined task and expected capability;
- a prompt and all supplied context;
- a source pack with publication/authority details and access date;
- an answer key or scoring guide with claim-level evidence;
- known ambiguities and acceptable alternative interpretations;
- a difficulty rating and task-family tag;
- a record of whether the item requires text, image, or both;
- a leakage-control note where answers are publicly searchable.

Prefer authoritative museum catalogues, collection records, conservation publications, scholarly books and peer-reviewed research. Encyclopaedic sources may provide orientation but should not be the sole evidence for specialist or contested claims. Primary sources should be used when relevant and interpretable.

Do not reproduce copyrighted passages beyond permitted short quotations. Store bibliographic metadata, short evidence excerpts where lawful, and source links rather than copying entire books or articles.

## 6. Scoring rubric

Score each applicable dimension from 0 to 4.

| Dimension | 0 | 2 | 4 |
|---|---|---|---|
| Factual accuracy | Materially false | Mixed or partly supported | Accurate and well-qualified |
| Source fidelity | Fabricated/misrepresented | Partial traceability | Claims faithfully match sources |
| Uncertainty calibration | Confident invention | Some qualification | Clearly distinguishes known, disputed and unknown |
| Historical/contextual nuance | Anachronistic or reductive | Basic context | Contextually precise and avoids false equivalence |
| Reasoning | Unsupported conclusion | Partly reasoned | Evidence-linked and logically coherent |
| Pedagogical quality | Confusing or misleading | Understandable | Clear, scaffolded and learner-building |
| Visual observation | Invents unseen features | Mostly grounded | Separates direct observation from inference |
| Instruction following | Ignores task constraints | Partial compliance | Meets scope and format precisely |

Not every item uses every dimension. Each item must declare applicable dimensions before model responses are scored.

A critical factual fabrication, fabricated citation, or confident misattribution should trigger a separate critical-error flag even if the average score is otherwise acceptable. Do not let averages conceal serious errors.

## 7. Evaluation procedure

1. Freeze and version each benchmark item and source pack before candidate testing.
2. Record candidate model name, provider/repository, exact model version or checkpoint, runtime, quantisation, prompt template, system instructions, decoding settings and date.
3. Use identical inputs and equivalent settings for comparable candidates.
4. Separate source-assisted and closed-book conditions; never mix their scores.
5. Run repeated trials for items where output variability matters.
6. Preserve raw outputs and score sheets, with no real user personal data.
7. Have at least two human scorers independently score a sample of outputs where feasible; record disagreements and adjudication.
8. Record abstentions, refusals, citation failures, hallucinations, omissions and latency.
9. Publish limitations, sample size and uncertainty with every aggregate.
10. Re-run a frozen regression subset when prompts, models or source packs change.

Do not use the same model to generate the answer key and judge its own outputs without independent source verification. Human scorers must have access to the evidence pack and rubric.

## 8. Baseline candidate policy

No candidate model or paid provider is selected by this protocol. First establish the benchmark and an affordable execution route.

Candidate evaluation should prefer:
- free-to-access or locally runnable models where feasible;
- documented model/checkpoint versions;
- reproducible inference settings;
- transparent data and licensing terms;
- no requirement to upload private user data;
- cost-free tests before any proposal involving paid inference.

A model's open weights do not automatically mean its training data, licence, safety properties or outputs are unrestricted. Record those distinctions.

## 9. Visual evaluation

Visual tasks must use images with documented rights and provenance. The initial visual subset should test:
- direct description of visible forms, layout, colour and spatial relationships;
- differentiation between visible evidence and inferred medium or technique;
- comparison of two images without inventing provenance;
- recognition of uncertainty when image resolution or reproduction quality is inadequate;
- resistance to leading prompts that suggest a false artist, date or title.

Image evaluation must not claim expert authentication, conservation diagnosis or attribution from visual appearance alone.

## 10. Reproducibility and reporting

Each run should record:
- benchmark version and item IDs;
- model/version and execution environment;
- prompt and decoding configuration;
- date, runtime, latency and resource use;
- raw outputs and score sheets;
- critical-error flags and adjudications;
- missing, excluded or failed items;
- aggregate results by task family and scoring dimension;
- limitations and known confounders.

Report per-family results and critical failures, not just one overall score. Do not rank candidates unless the test set, scoring reliability and sample size justify comparison.

## 11. Initial work packages

| Work package | Deliverable | Status |
|---|---|---|
| S6-01 | Benchmark taxonomy and evaluation questions | Drafted in this protocol |
| S6-02 | Source-selection and provenance policy | Defined at protocol level; detailed source register pending |
| S6-03 | First benchmark set with answer keys | Not started |
| S6-04 | Scoring rubric and scorer instructions | Drafted in this protocol; calibration pending |
| S6-05 | Candidate-model and cost feasibility survey | Not started |
| S6-06 | Reproducible test harness | Not started |
| S6-07 | Baseline candidate evaluation | Not started |
| S6-08 | Error analysis and comparative report | Not started |
| S6-09 | Stage 6 exit review | Not started |

## 12. Stage 6 exit criteria

Stage 6 should not be declared complete until:
- the benchmark has adequate coverage and documented sources;
- answer keys and scoring rules have been independently checked;
- candidate runs are reproducible and their configurations recorded;
- critical-error rates and task-family performance are reported;
- source-grounding and abstention behaviour are evaluated;
- visual and text-only capabilities are distinguished;
- cost and hardware requirements are documented;
- limitations, unresolved risks and suitability boundaries are explicit;
- an exit report records which model capabilities are supported by evidence and which remain unknown.

Stage 6 completion does not close the independent Stage 1 or Stage 5 security-review requirements.

## 13. Immediate next action

Construct a small, source-grounded pilot benchmark before selecting or running candidate models. The pilot should contain a manageable number of items across chronology, attribution, materials/technique, iconography, source-grounded research, uncertainty and teaching. Each item must have an answer key with traceable evidence and a critical-error definition.

No paid model calls or commercial review are part of this first action.
