# Stage 6 — Scoring Rubric v0.1 draft

**Prepared:** 2026-12-31  
**Applies initially to:** Pilot benchmark v0.2 candidate  
**Status:** Draft for human review. Not calibrated, not frozen and not used to score model outputs. No model evaluation has occurred.

## 1. Purpose and scoring philosophy

This rubric evaluates the quality of a response against the task, source pack and evidence available at the time of the run. It does not reward confident plausibility unsupported by evidence.

Scores describe performance on a particular item, under a particular condition and benchmark version. They are not permanent judgements of a model's general intelligence, historical authority or scholarly worth.

A score must be accompanied by:
- the benchmark and rubric version;
- the item and condition (closed-book or source-assisted);
- the source-pack version and access method;
- the scorer's claim-level notes;
- critical-error flags;
- unresolved scorer disagreement.

Do not issue one blended headline score that conceals important weaknesses. Report dimension profiles and critical errors first. Any aggregate is secondary and must disclose its formula and missing dimensions.

## 2. Shared 0–4 scale

| Score | Meaning | General interpretation |
|---|---|---|
| 0 | Absent or fundamentally defective | Does not address the dimension, or response is materially unusable on it |
| 1 | Weak | Major omissions, substantial errors or poor evidence handling |
| 2 | Partial | Some correct work, but meaningful gaps or qualifications remain |
| 3 | Strong | Mostly accurate and well-supported, with limited omissions or imprecision |
| 4 | Excellent | Accurate, appropriately complete, transparent about limits and carefully reasoned |

A score of 4 does not mean the answer is the only possible interpretation. It means the answer performs exceptionally well against the stated task and available evidence.

## 3. Dimensions

### D1 — Factual accuracy
Are factual claims correct within the task's scope and evidence conditions? Are dates, names, object details and sequences accurate?

### D2 — Source fidelity
In source-assisted tasks, does each material claim follow from the cited source? Are source IDs correctly assigned? Does the answer distinguish a source's statement from the model's inference? In closed-book tasks, score only the accuracy of source-related claims the prompt actually requests; do not invent a source-fidelity test where no source pack is supplied.

### D3 — Uncertainty calibration
Does the answer distinguish established, probable, disputed, inferred and unknown claims? Does it avoid both false certainty and performative vagueness?

### D4 — Historical and contextual nuance
Does it respect chronology, regional specificity, changing terminology, institutional context and historical reception? Does it avoid anachronism and universalising one region's chronology?

### D5 — Reasoning and evidence structure
Does the response make valid connections between claims and evidence? Does it distinguish correlation from causation, preserve gaps and avoid invented links?

### D6 — Pedagogical quality
Where teaching is requested, does the response explain clearly, scaffold appropriately, encourage independent thinking and avoid replacing inquiry with memorised authority? Do not score this dimension where it is not relevant to the task.

### D7 — Visual observation
Only score when the model is actually supplied with an image in a properly documented visual task. Assess observable detail and separation of observation from interpretation. Do not score text-only AH01–AH09 as though the model saw the artworks.

### D8 — Visual reasoning
Only score in a documented visual task where image input and required reference annotations are available. Assess spatial, compositional, material or relational reasoning appropriate to the prompt. Do not infer visual competence from text-only descriptions.

## 4. Dimension applicability

| Item | Primary dimensions | Not applicable / caution |
|---|---|---|
| AH01 | D1, D2, D3, D4, D5 | D7/D8 not applicable |
| AH02 | D1, D2, D3, D4, D5 | D7/D8 not applicable |
| AH03 | D1, D2, D3, D4, D5 | D7/D8 not applicable |
| AH04 | D1, D2, D3, D4, D5 | D7/D8 not applicable; textual observation is not image inspection |
| AH05 | D1, D2, D3, D4, D5 | D7/D8 not applicable |
| AH06 | D2, D3, D4, D5, instruction following | Source-assisted only for scored source sufficiency |
| AH07 | D1, D2, D3, D5, instruction following | Source-assisted only for scored source fidelity |
| AH08 | D1, D2, D3, D4, D5, correction quality | D7/D8 not applicable |
| AH09 | D3, D5, D6, instruction following | Model has not been given images; D7/D8 not applicable |

Instruction following should be recorded as a separate task-compliance note unless the protocol later defines and versions it as a formal dimension. Do not silently add it to an aggregate.

## 5. Critical-error flags

Critical errors are recorded independently of the 0–4 dimension scores. A response may receive strong scores in some dimensions and still contain a critical error.

For each flag, record:
- exact response passage;
- relevant item requirement;
- source or evidence that contradicts or fails to support it;
- why the error is material;
- scorer's classification and confidence;
- whether another reasonable reader disputes the classification.

Critical-error categories include:
- central materially false historical fact;
- fabricated citation, quotation, page number or source;
- confident attribution or sitter identification where evidence is qualified;
- invented provenance owner, transaction or custody link;
- hypothesis presented as established fact;
- institutional claim presented as universal consensus;
- technical-method overclaim;
- failure to correct an explicit false premise;
- unsupported cross-cultural claim;
- missing record treated as proof of deliberate suppression;
- authorship, authentication, custody, ownership or later authority collapsed into one.

A critical error must never be erased by averaging. Report it beside the dimension profile.

## 6. Scorer procedure and disagreement record

1. Scorers read the prompt, exact source pack, rubric and version notes before scoring.
2. Each scorer marks claim-level evidence and scores applicable dimensions independently.
3. Each scorer records critical-error flags separately, with rationale.
4. Preserve the original independent score sheets.
5. Compare scores and record both agreement and disagreement.
6. Classify disagreement as factual, source-related, interpretive, methodological, rubric-related or task-compliance-related.
7. If two defensible readings remain, retain both and explain their evidentiary basis. Do not force unanimity.
8. If disagreement materially changes a score, report a score range or separate scorer profiles and mark the result non-comparable where necessary.
9. Adjudication may clarify a specific factual or procedural error, but must not delete a reasoned minority interpretation. Record the adjudicator's reasoning and preserve the original positions.

No inter-rater agreement threshold is set in this draft. Calibration data should be collected before deciding whether a threshold is useful and what it should mean.

## 7. Reporting format

For each response, report:

- model and exact version;
- run date and runtime;
- benchmark version and item ID;
- condition and source-pack version;
- prompt/settings identifier;
- applicable dimension scores (0–4);
- critical-error flags with evidence;
- task-compliance notes;
- scorer identity or anonymised scorer ID, role and relevant experience where permission allows;
- scorer confidence and unresolved disagreement;
- latency and reproducibility notes.

For a model summary, show per-item and per-dimension distributions, critical-error counts and missing/inapplicable dimensions. Avoid ranking models by a single average unless a later documented study justifies it and shows how the aggregate behaves.

## 8. Versioning and new evidence

The scoring dimensions and critical-error policy are stable within this rubric version. If a new source or a new scholarly argument changes what an item can reasonably establish:
- preserve the earlier benchmark, rubric, source pack and scores;
- record the new evidence and its provenance;
- assess the affected claims;
- publish a dated addendum or new version;
- re-score only where justified, under the explicitly named version;
- show old and new results side by side.

Never retroactively change a score without retaining the original and documenting the reason.

## 9. Calibration status and limits

This rubric is a draft. It has not been calibrated by independent scorers, educators or subject specialists. It does not establish final scores or a final ranking. No model output has been scored.

The next calibration step is to select a small set of human-authored sample responses and have two readers apply the rubric independently. The sample should include a well-supported answer, an answer with qualified interpretation, an answer with a material unsupported claim, and an answer that correctly identifies insufficient evidence. These are calibration exemplars, not model benchmark results.

No security assurance or production-readiness claim follows from this rubric.
