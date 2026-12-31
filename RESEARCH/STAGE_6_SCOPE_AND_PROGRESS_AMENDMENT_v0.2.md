# Stage 6 — Scope and Progress Amendment v0.2

**Prepared:** 2026-12-31  
**Branch:** research/stage-6-benchmark-v0.2-candidate  
**Status:** Research progression record. This amendment supplements the Stage 6 protocol v0.1; it does not silently rewrite that historical protocol or certify completion of any security stage.

## 1. Authority and boundaries

Stage 6 remains authorised as non-production research/evaluation. Independent Stage 1 and Stage 5 security reviews remain outstanding. Stage 5 is provisionally closed for research sequencing only; neither Stage 1 nor Stage 5 has a formal independent security exit.

No production deployment, real-user personal data, side-effecting operations, multi-process operation, unsupported platform claim, paid API, subscription, cloud billing, commercial reviewer or recurring expense is authorised. No physical device test is authorised by this amendment. Model evaluation does not certify Stages 1–5 security.

## 2. Scope clarification

The original Stage 6 art-history pilot remains a nine-item, text-only pilot. The corrected v0.2 candidate is not frozen. It has not been used to evaluate any model.

The user has separately proposed a broader five-dimensional teaching-intelligence architecture, 5D-AIE:
- D1 Epistemic Integrity;
- D2 Perceptual Intelligence;
- D3 Interpretive Intelligence;
- D4 Generative Intelligence;
- D5 Developmental Intelligence.

This is a proposed evaluation architecture for the future teaching system. It does not silently expand the nine-item art-history pilot. New task families and calibration materials must be separately versioned.

## 3. Current work-package status

| Work package | Current status | Evidence / limitation |
|---|---|---|
| S6-01 Taxonomy and evaluation questions | Initial taxonomy drafted; 5D-AIE extension proposed | Original protocol plus 5D-AIE architecture proposal |
| S6-02 Source policy and register | Pilot source register v0.2 candidate prepared; additional Rasa/Bhāva/Guna sources registered | Register remains candidate, not frozen |
| S6-03A Evidence validation | First-pass claim-by-claim audits AH01–AH09 complete | Follow-up corrections, evidence snapshots and independent review remain distinct tasks |
| S6-03B Benchmark correction | Nine-item v0.2 review candidate prepared | Not frozen; no model evaluation |
| S6-04 Scoring rubric | Legacy eight-indicator rubric v0.1 draft preserved; 5D-AIE operational rubric v0.1 draft prepared; human-authored calibration cases prepared | No independent reader calibration; no model outputs scored |
| S6-05 Candidate/cost feasibility | Preliminary no-cost model/runtime survey prepared | No candidate selected, downloaded or run; exact revisions, artifact hashes, licence files and resource feasibility remain open |
| S6-06 Reproducible harness | Offline harness design v0.1 prepared | No code or runner implementation; blocked pending candidate/runtime and benchmark selection |
| S6-07 Baseline evaluation | Not started | Requires reviewed/frozen task package, pinned candidate and reproducible execution route |
| S6-08 Error analysis/report | Not started | Requires model outputs and independent scoring |
| S6-09 Exit review | Not started | Requires completed evidence, limitations and review records |

## 4. New 5D-AIE research artifacts

- `RESEARCH/5D_AIE_ARTISTIC_INTELLIGENCE_ARCHITECTURE_PROPOSAL_v0.1.md`
- `RESEARCH/5D_AIE_OPERATIONAL_EVALUATION_RUBRIC_v0.1_DRAFT.md`
- `RESEARCH/5D_AIE_HUMAN_AUTHORED_CALIBRATION_CASES_v0.1.md`
- `RESEARCH/RASA_BHAVA_GUNA_THREE_CONCENTRATION_RESEARCH_NOTE_v0.1.md`

Teaching principles have been extended with:
- Rasa/Bhāva/Guna as a project research lens;
- the user's proposed diluted/moderated/concentrated expressive model;
- art's reciprocal relationship with audience formation and social acceptance;
- novelty as a central artistic responsibility;
- imagination, stepwise predictive imagination, contextual choice and continuity through transformation;
- NE as Not Established, Unclassified Achievement and remarks-not-verdicts.

The project-specific three-concentration mapping is preserved as proposed and must not be erased or misattributed. Preliminary sources support the spectator's role in Rasa and the relevance of Guṇa frameworks to affect, but do not establish the exact project mapping as a verbatim classical Nāṭyaśāstra taxonomy. Further textual and commentarial research is required.

## 5. Candidate and runtime survey

Preliminary candidates:
- Qwen3.5-4B;
- Qwen3.5-9B;
- Ministral 3 3B;
- Ministral 3 8B.

The survey is a shortlist for investigation only. No candidate is selected. llama.cpp documents an Android NDK/API28 route and Android binding, but this is not a device compatibility or performance guarantee. The Redmi 9i remains a possible later acceptance device only after resource feasibility and explicit device-test approval.

## 6. Immediate sequence

1. Review the 5D-AIE architecture, operational rubric and calibration cases for internal consistency.
2. Continue primary-text and commentarial research on Rasa, Bhāva and Guṇa, preserving the project proposal and all disagreements.
3. Obtain independent human scoring of the calibration cases when readers are available; do not claim calibration before it happens.
4. Pin exact candidate revisions, licenses, artifacts and hashes; inspect resource requirements before downloading large weights.
5. Implement the offline harness only after the candidate, runtime and benchmark version are selected.
6. Freeze no benchmark until independent review, evidence snapshots and calibration conditions are satisfied.
7. Run a baseline only after those prerequisites; preserve raw outputs and independent scoring records.

## 7. Explicit non-claims

This amendment does not claim:
- benchmark v0.2 frozen;
- independent art-history, conservation or educator review obtained;
- two-reader calibration completed;
- candidate model selected or tested;
- harness implemented;
- Android compatibility or performance established;
- Stage 1 or Stage 5 security review completed;
- production readiness or security certification.


## Separate research proposal — model-independent inference environment

A separate, application-agnostic research proposal has been added at `RESEARCH/MODEL_INDEPENDENT_INFERENCE_ENVIRONMENT_PROPOSAL_v0.1.md`. It investigates a reusable model-independent inference environment built around replaceable runtime adapters, a model/artifact catalogue, capability and resource assessment, deterministic routing and a deterministic Master Orchestrator.

This proposal is not an extension of the nine-item art-history benchmark, does not select or evaluate a model, and does not integrate an application. It has its own proposed work packages and remains at architecture-research stage. The Stage 6 art-history benchmark, scoring and evaluation status above remain unchanged.
