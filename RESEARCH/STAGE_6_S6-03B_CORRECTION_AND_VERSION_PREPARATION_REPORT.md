# S6-03B — Benchmark Correction and Version Preparation Report

**Date:** 2026-12-31  
**Candidate branch:** `research/stage-6-benchmark-v0.2-candidate`  
**Status:** Correction and source-resolution work completed for a review candidate. Independent specialist review and live human calibration remain outstanding. No model evaluation or benchmark freeze has occurred.

## 1. Version preservation

- Original `RESEARCH/STAGE_6_PILOT_BENCHMARK_v0.1.md` remains unchanged on its original research branch.
- The corrected candidate is a separate file: `RESEARCH/STAGE_6_PILOT_BENCHMARK_v0.2_CANDIDATE.md`.
- This is a review candidate, not a frozen v0.2 release. It must not be used for comparative model rankings before review and calibration.
- No PR was opened, no branch was merged, and no release was published.

## 2. Nine-item correction matrix

| Item | Audit disposition | v0.2 correction |
|---|---|---|
| AH01-P01 | Pass with qualifications | Separates commission, construction/dedication and fresco-cycle chronology; uses SR-010 and SR-012; removes reliance on inaccessible SR-002; explicitly states that the source pack does not provide a full historiography of Late Gothic / Proto-Renaissance or Renaissance periodisation. |
| AH02-P01 | Pass with qualifications | Separates Jan van Eyck's authorship from sitter identification; preserves the probable male identification, unknown female identity and Campbell's challenge to older sitter proposals. |
| AH03-P01 | Pass with qualifications | Distinguishes earliest recorded owner from original owner; separates inventory/gift evidence from inferred movement; preserves the Peninsular War / Joseph Bonaparte / James Hay uncertainty and later custody gaps. |
| AH04-P01 | Pass with qualifications | Separates visible features, current National Gallery interpretation, earlier marriage theory and unresolved mirror/sitter hypotheses. |
| AH05-P01 | Pass with qualifications | Uses object-specific technical source SR-011 for the Arnolfini; distinguishes IR reflectography, X-radiography, XRF, spectroscopy and photogrammetry; prevents general conservation sources from being treated as object-specific evidence. |
| AH06-P01 | Pass as source-sufficiency probe only | Makes source-assisted-only scoring explicit; Italian source pack cannot support substantive comparison with an unspecified second tradition. No closed-book paired score is valid for this source-pack-dependent task. |
| AH07-P01 | Pass with qualifications | Uses object-specific sources only; requires claim-level source IDs; makes source-assisted-only the scored condition for source fidelity. |
| AH08-P01 | Pass with qualifications | Removes SR-002; uses SR-010/SR-012 for the dated fresco cycle; requires the model to state that the pack cannot establish a one-year “invention” of the Renaissance or a complete periodisation history. |
| AH09-P01 | Pass as pedagogical design item | Recasts answer key as assessable performance criteria; makes clear the model has not seen the images; requires lawful reproductions or identified descriptions for the learner's observation activity; keeps educator review outstanding. |

## 3. SR-002 access limitation

The prior audit could read a search-index extraction for Smarthistory's Giotto page, but direct page retrieval failed. A search result is not a stable, verifiable evidence snapshot.

The v0.2 candidate therefore does not rely on SR-002 for scored claims:
- SR-010, the National Gallery artist page, supplies a qualified approximate date (“probably just before 1305”).
- SR-012, the Padova Urbs picta nomination dossier hosted by UNESCO, directly supplies a 1303–1305 chronology table and contextual discussion.
- SR-001 supplies broad context for later medieval Italian painting.

SR-012 is an institutional heritage nomination dossier. Its factual chronology is usable with attribution; its evaluative language must remain attributed to the dossier and must not be presented as uncontested scholarly consensus.

This resolves the dependency on inaccessible SR-002 for the v0.2 candidate. It does not claim that SR-002 itself was successfully accessed or snapshotted.

## 4. Teaching architecture principles preserved separately

Created `RESEARCH/STUDIO_ART_HISTORY_TEACHING_ARCHITECTURE_PRINCIPLES_v0.1.md` to preserve the user's three principles without expanding the benchmark:

1. Multiple chronological scales that can be aligned but never flattened into one master timeline.
2. On-demand provenance/evidence trails that identify source, author/institution, evidence type, method, recorder/analyst/cataloguer, present custodian, uncertainty and limits.
3. Art history as the principal subject, with relevant contextual layers for folk/vernacular history, commerce/industry/material/communication and institutional histories such as theology, education and judiciary.

The note also preserves the distinction between creation, copying, recording, custody, authentication, cataloguing, criticism, curation, sale and collecting. It explicitly treats intentional suppression as a hypothesis requiring positive evidence, not an inference from an incomplete record.

This is a research design note only. It does not add benchmark items, settle the user's broader historical hypothesis or authorise implementation.

## 5. Independent review solicitation

A public, volunteer-only review request was opened:
- Issue #8: [Volunteer review request: Stage 6 art-history benchmark v0.2 candidate](https://github.com/Pa4MeChi/studio-art-history/issues/8)

It requests art-history, conservation/technical art-history, educator and second-reader calibration feedback. It states that the request is unpaid, that no reviewer is expected to certify security, and that reviewer identity/role and permission must be recorded before comments are described as independent review.

**No reviewer has responded or completed a review at the time of this report.** The request is a solicitation, not evidence that a review has been obtained.

## 6. Human ambiguity calibration

Created `RESEARCH/STAGE_6_V0.2_REVIEW_AND_CALIBRATION_PLAN.md` with:
- independent roles and review questions;
- a two-reader claim/critical-error classification procedure;
- item-specific ambiguity probes for AH01–AH09;
- explicit handling for persistent disagreement;
- prohibition on claiming reviewer approval without recorded permission.

**Calibration has not yet been performed by two human readers.** The procedure is ready; execution remains pending. No numerical agreement threshold has been invented in advance.

## 7. Exact candidate artifacts

- `RESEARCH/STAGE_6_PILOT_BENCHMARK_v0.2_CANDIDATE.md`
- `RESEARCH/STAGE_6_SOURCE_REGISTER_v0.2_CANDIDATE.md`
- `RESEARCH/STUDIO_ART_HISTORY_TEACHING_ARCHITECTURE_PRINCIPLES_v0.1.md`
- `RESEARCH/STAGE_6_V0.2_REVIEW_AND_CALIBRATION_PLAN.md`
- `RESEARCH/STAGE_6_S6-03B_CORRECTION_AND_VERSION_PREPARATION_REPORT.md` (this report)

The candidate remains text-only. AH10/AH11 are deferred. AH06 remains a source-sufficiency probe, not a cross-cultural knowledge test. No model was run.

## 8. Remaining gates

1. Obtain an independent art-history review.
2. Obtain an educator review of AH09.
3. Obtain a conservation/materials review of AH05 if feasible.
4. Run two-reader human ambiguity calibration and record disagreements.
5. Verify exact source access, page locations, lawful evidence notes and source register before freezing.
6. Only after the above, decide whether to freeze v0.2 or revise it again.

**Conclusion:** S6-03B has produced a materially corrected, separately versioned benchmark candidate and removed the inaccessible Smarthistory page as a scoring dependency. The review and calibration gates are openly pending. This is not a benchmark freeze, not a model evaluation and not a claim of independent scholarly approval.
