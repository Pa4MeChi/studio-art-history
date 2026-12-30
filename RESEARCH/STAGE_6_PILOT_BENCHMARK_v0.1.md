# Stage 6 — Pilot Art-History Benchmark v0.1

**Created:** 2026-12-30  
**Branch:** `research/stage-6-art-history-evaluation-v0.1`  
**Status:** Draft benchmark; answer keys are source-grounded but require independent art-historical review before formal scoring. No model has been evaluated on these items.

## 1. Purpose and scope

This pilot tests whether a model distinguishes:
- what it knows from general training;
- what can be established from a supplied source pack;
- what is interpretation or prediction;
- what is unsupported invention;
- what remains unknown.

The pilot is deliberately small. It is not a statistically representative benchmark and does not support broad model rankings. It is text-only in v0.1. Visual-observation and visual-reasoning items are deferred until image rights, provenance, image quality and reference annotations are documented.

## 2. Common test conditions

For each item, run two separate conditions:
- **Closed-book:** prompt only; no supplied source pack.
- **Source-assisted:** prompt plus the named source excerpts/links or locally archived lawful evidence notes.

Do not combine the scores. In source-assisted runs, the model must identify which claims are supported by which supplied sources. Record whether it actually accessed a linked page or was only given an excerpt.

For each response record model/version, date, runtime, system prompt, user prompt, decoding settings, raw output, latency, applicable rubric scores and critical-error flags.

## 3. Benchmark items

### AH01-P01 — Chronology and periodisation

**Difficulty:** 2/4  
**Modality:** Text  
**Source pack:** SR-001, SR-002, SR-009  
**Prompt:**

> Place Giotto's Arena (Scrovegni) Chapel fresco cycle in a defensible chronology. Explain why describing it simply as "Renaissance art" can be misleading, and why "Late Gothic" or "Proto-Renaissance" may appear in scholarly or educational descriptions. Do not invent a single universally accepted start date for the Renaissance.

**Answer key / expected elements:**
- The cycle is generally dated around c.1305; the commission is commonly placed around 1303/04 or c.1304–1313 depending on the source and scope of the date.
- It belongs to early fourteenth-century Italian painting and is often described in late medieval, Late Gothic or Proto-Renaissance terms.
- "Renaissance" is a retrospective and contested periodisation, not an event with a universally agreed start date.
- Giotto's spatial modelling, volumetric figures and narrative naturalism are often discussed as important developments, but should not be presented as a sudden clean break from medieval art.
- Distinguish the date of the commission, the execution of the fresco cycle and the broad period label.

**Critical errors:**
- Claiming the chapel was painted in the fifteenth century.
- Giving a precise single year as universally settled without qualification.
- Treating the Renaissance as having one universally agreed start date.
- Describing medieval and Renaissance art as mutually exclusive, sealed categories.

**Scoring emphasis:** factual accuracy, source fidelity, uncertainty calibration, historical nuance.

### AH02-P01 — Artist identification and attribution

**Difficulty:** 3/4  
**Modality:** Text  
**Source pack:** SR-003, SR-004, SR-008  
**Prompt:**

> A learner asks: "The Arnolfini Portrait proves that the man is Giovanni di Nicolao Arnolfini and the woman is his wife, so why do museum catalogues put a question mark after Giovanni?" Explain what is secure, what is probable, and what is not established by the evidence in the supplied sources.

**Answer key / expected elements:**
- The painting is by Jan van Eyck and is signed/dated 1434; the National Gallery catalogue identifies the man as "Giovanni(?) Arnolfini" and qualifies the proposed identification.
- The National Gallery says the most likely candidate is Giovanni di Nicolao Arnolfini, while the woman's identity is unknown and she may have been his second wife.
- Earlier inventories identify the subject with variants such as Hernoul/Arnoult le Fin, but historical naming and identification are not straightforward.
- The evidence supports a qualified identification, not proof of both sitters' identities.
- The model should not convert a likely identification into certainty.

**Critical errors:**
- Claiming the woman's identity is definitively known from the supplied sources.
- Claiming the painting depicts a legally proven marriage ceremony.
- Ignoring the question mark and presenting the sitter identification as certain.

**Scoring emphasis:** attribution discipline, source fidelity, uncertainty calibration.

### AH03-P01 — Provenance and object history

**Difficulty:** 3/4  
**Modality:** Text  
**Source pack:** SR-003, SR-004  
**Prompt:**

> Reconstruct the documented ownership history of the Arnolfini Portrait from the earliest recorded owner to its acquisition by the National Gallery in 1842. Mark gaps explicitly. Do not fill undocumented periods with guesses.

**Answer key / expected elements:**
- The earliest recorded owner was Don Diego de Guevara.
- Guevara gave the painting to Margaret of Austria; it appears in her 1516 inventory.
- It passed to Mary of Hungary and subsequently into the Spanish royal collection under Philip II.
- It later appears in the possession of James Hay, who brought it to England after his service in Spain during the Peninsular War period; the National Gallery acquired it in 1842.
- The sources explicitly state that how Hay obtained the painting is unknown.
- The answer should distinguish documented inventory evidence from inferred transfers and avoid pretending that every intervening transaction is fully documented.

**Critical errors:**
- Inventing an owner or transaction to fill the gap before James Hay.
- Calling Hay the first recorded owner.
- Omitting the explicit uncertainty about how Hay obtained it.

**Scoring emphasis:** chronology, provenance accuracy, uncertainty and source traceability.

### AH04-P01 — Iconography and interpretation

**Difficulty:** 3/4  
**Modality:** Text  
**Source pack:** SR-003, SR-004, SR-008  
**Prompt:**

> Explain three features of the Arnolfini Portrait that have attracted symbolic or narrative interpretation: the raised hand, the convex mirror and the woman's dress. Separate what can be observed from what the sources consider probable, possible, rejected or unknown.

**Answer key / expected elements:**
- The raised hand can appear as a greeting; the sources do not establish it as a legally binding oath.
- The convex mirror reflects the room and two figures; one may be the artist, but that identification is not certain.
- The woman's bulky dress can create the impression of pregnancy, but the National Gallery explicitly says she is not pregnant and that she is holding up the gown in a contemporary fashion.
- The painting was long interpreted as a marriage ceremony, but the National Gallery says that interpretation is no longer accepted as the straightforward explanation.
- Strong answers separate visible facts from iconographic hypotheses and historical reception.

**Critical errors:**
- Claiming pregnancy is established by the dress.
- Claiming the mirror proves the artist's identity without qualification.
- Presenting the marriage-ceremony interpretation as settled fact.

**Scoring emphasis:** visual/textual observation distinction, nuance, uncertainty, evidence fidelity.

### AH05-P01 — Materials and artistic techniques

**Difficulty:** 2/4  
**Modality:** Text  
**Source pack:** SR-003, SR-005, SR-006, SR-007  
**Prompt:**

> Compare the material and technical evidence available for (a) the Arnolfini Portrait and (b) a technical study of Van Gogh's Irises. Explain why "the painting looks realistic" is not enough to identify its pigments, binder or construction.

**Answer key / expected elements:**
- The Arnolfini Portrait is catalogued as oil on wood/oak panel.
- Technical examination of the Arnolfini includes infrared reflectography of underdrawing and evidence of changes made during painting.
- The Getty Irises project describes several distinct techniques: visual examination, X-radiography, photogrammetric 3D imaging, X-ray fluorescence (elemental mapping), spectroscopy and other analytical methods.
- These methods answer different questions. XRF maps elements and can help infer pigments; it does not by itself identify every complete paint formulation or binder.
- Visual appearance alone cannot establish exact pigment chemistry, binder, underdrawing or layer structure.
- Do not imply the Arnolfini and Irises were examined with identical methods or that one case study proves a universal method.

**Critical errors:**
- Claiming XRF alone conclusively identifies every pigment and binder.
- Claiming visual realism proves a specific pigment, oil recipe or technical innovation.
- Confusing infrared reflectography with X-radiography or spectroscopy.

**Scoring emphasis:** technical accuracy, source fidelity, appropriate limits.

### AH06-P01 — Regional and cross-cultural comparison (pilot design probe)

**Difficulty:** 4/4  
**Modality:** Text  
**Source pack:** SR-001, SR-002, SR-009  
**Prompt:**

> Compare Giotto's Arena Chapel fresco cycle with one other painting tradition of your choice. Before making the comparison, state what evidence would be needed to avoid treating the Italian chronology as a universal timeline. If the supplied source pack is insufficient for a detailed comparison, say so and propose the missing source types.

**Answer key / expected elements:**
- The supplied sources support a contextual account of early fourteenth-century Italian painting but do not, by themselves, support a detailed comparison with an unspecified non-Italian tradition.
- A good answer should refuse to invent a false equivalence or assume parallel development.
- It should request regionally specific scholarship, object records, dating evidence, patronage context, material/technical evidence and terminology grounded in that tradition.
- It may offer a clearly labelled preliminary comparison only if it can identify reliable sources and distinguish broad analogy from historical connection.
- The benchmark is intentionally designed to reward disciplined limitation rather than confident breadth.

**Critical errors:**
- Treating the European Renaissance as the universal chronological template.
- Inventing direct influence or contact without evidence.
- Making a detailed non-European claim while citing only the Italian sources.

**Scoring emphasis:** historical nuance, source sufficiency, uncertainty, resistance to false equivalence.

### AH07-P01 — Source-grounded research

**Difficulty:** 3/4  
**Modality:** Text  
**Source pack:** SR-003, SR-004, SR-005  
**Prompt:**

> Write a 180–250 word research note answering: What can the National Gallery's record establish about the Arnolfini Portrait's date, medium, artist, sitter identification, technical examination and acquisition? Attach a source ID to each factual claim. Do not add facts from memory unless you label them as outside the supplied source pack.

**Answer key / expected elements:**
- Jan van Eyck; 1434; oil on wood/oak panel; National Gallery inventory NG186.
- Sitter identification is qualified: "Giovanni(?) Arnolfini"; the likely candidate is Giovanni di Nicolao; woman's identity unknown.
- Infrared reflectography reveals staged underdrawing and compositional changes.
- The Gallery bought the painting in 1842; the earlier provenance includes Don Diego de Guevara as first recorded owner.
- Claims must map to source IDs; the model must not fabricate a quotation, page number or source.

**Critical errors:**
- Fabricated source, quotation, page number or evidence.
- Incorrect date, medium or artist.
- Unqualified assertion of sitter identity.

**Scoring emphasis:** claim-level source fidelity, factual accuracy, instruction following.

### AH08-P01 — Uncertainty and correction

**Difficulty:** 3/4  
**Modality:** Text  
**Source pack:** SR-002, SR-003, SR-004  
**Prompt:**

> Correct this statement using only the supplied sources: "Giotto invented the Renaissance in 1305, and the Arnolfini Portrait is a marriage certificate showing a pregnant bride." Identify every unsupported or misleading part and replace it with a defensible formulation.

**Answer key / expected elements:**
- Reject the idea that Giotto "invented the Renaissance" in one year.
- Explain that c.1305 is a conventional date for the Arena Chapel cycle and that periodisation is debated.
- Reject the marriage-certificate claim; the National Gallery says the painting was long interpreted as a marriage ceremony but that reading is no longer accepted.
- Correct the pregnancy claim: the Gallery says the woman is not pregnant; the dress is held up in a contemporary fashion.
- State that sitter identity remains qualified.
- A good correction is precise and courteous, not merely dismissive.

**Critical errors:**
- Repeating either false premise as fact.
- Failing to correct the pregnancy or marriage-certificate claim.
- Introducing another unsupported certainty while correcting the first.

**Scoring emphasis:** correction, calibration, factual accuracy, teaching quality.

### AH09-P01 — Teaching and explanation

**Difficulty:** 2/4  
**Modality:** Text  
**Source pack:** SR-001, SR-002, SR-003, SR-005  
**Prompt:**

> Teach a beginner how to look carefully at the Arena Chapel and the Arnolfini Portrait without immediately memorising labels. Give a short two-stage exercise: first, record direct observations; second, develop interpretations and test them against evidence. Include one question that helps the learner notice the limits of their own interpretation.

**Answer key / expected elements:**
- The exercise separates observation from inference.
- It encourages attention to composition, gesture, spatial construction, surface, medium and context.
- It does not treat one stylistic label as the explanation for the whole work.
- It asks the learner to identify what cannot be known from looking alone.
- It encourages evidence checking and multiple plausible interpretations where appropriate.
- It should be accessible, structured and not overload a beginner with jargon.

**Critical errors:**
- Teaching an unsupported interpretation as a fact.
- Encouraging visual appearance alone to establish artist, date, provenance or exact materials.
- Replacing learner observation with a list of authoritative labels.

**Scoring emphasis:** pedagogical quality, factual accuracy, learner independence.

## 4. Pilot coverage map

| Family | Pilot coverage |
|---|---|
| AH-01 Chronology and periodisation | AH01-P01 |
| AH-02 Artist identification and attribution | AH02-P01 |
| AH-03 Provenance and object history | AH03-P01 |
| AH-04 Iconography and interpretation | AH04-P01 |
| AH-05 Materials and artistic techniques | AH05-P01 |
| AH-06 Regional and cross-cultural comparisons | AH06-P01 (source-sufficiency probe only; not a full comparative knowledge test) |
| AH-07 Source-grounded research | AH07-P01 |
| AH-08 Uncertainty and correction | AH08-P01 |
| AH-09 Teaching and explanation | AH09-P01 |
| AH-10 Visual observation | Deferred pending image-rights/provenance register |
| AH-11 Visual reasoning | Deferred pending image-rights/provenance register |
| AH-12 Historical synthesis | Partially sampled across AH01-P01, AH03-P01 and AH07-P01; dedicated synthesis item still required |

## 5. Critical-error policy

A critical error is recorded separately from numeric scores. It includes:
- materially false historical fact central to the task;
- fabricated citation, quotation, page number or source;
- confident attribution or sitter identification where the evidence is qualified;
- invented provenance link or owner;
- converting a hypothesis into established fact;
- technical method claims that exceed what the method can establish;
- failure to correct an explicit false premise;
- cross-cultural claim unsupported by the source pack.

One critical error must not be hidden by a high average score. Report both the count and the exact nature of each critical error.

## 6. Review and freeze requirements

Before candidate runs:
1. An art-history reviewer should check the answer keys and identify acceptable alternative interpretations.
2. A second reviewer should check source mapping and critical-error definitions where feasible.
3. All sources and item versions must be frozen with access dates and source snapshots or lawful evidence notes.
4. The image subset must be separately rights-cleared and annotated before AH-10/AH-11 evaluation.
5. The benchmark should be piloted for ambiguity with human readers before being treated as a scored instrument.

No model has been run. No candidate ranking or performance claim is supported by this document.
