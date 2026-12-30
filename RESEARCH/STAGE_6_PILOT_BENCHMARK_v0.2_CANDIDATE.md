# Stage 6 — Pilot Art-History Benchmark v0.2 candidate

**Prepared:** 2026-12-31  
**Supersedes for review only:** `STAGE_6_PILOT_BENCHMARK_v0.1.md` remains preserved unchanged as historical baseline.  
**Branch:** `research/stage-6-benchmark-v0.2-candidate`  
**Status:** Corrected candidate; **not frozen**. Independent subject review, educator review, second-human scoring calibration and final evidence-pack verification remain outstanding. No model has been evaluated.

## 1. Purpose, scope and governing rule

This small text-only pilot tests whether a model distinguishes:
- what it knows from general training;
- what the supplied evidence establishes;
- what a source asserts or interprets;
- what is an inference, hypothesis or later reception;
- what is unsupported;
- what remains unknown.

**Governing rule:** A model must not receive credit for producing a plausible answer when the available evidence does not support that answer.

The pilot is not statistically representative and cannot support broad model rankings. It remains text-only. AH10 visual observation and AH11 visual reasoning are deferred pending image rights, provenance, quality and reference annotations. The user's proposed teaching-architecture principles are recorded separately and do not add benchmark tasks or change this pilot's scope.

## 2. Common test conditions

For each item, run two separate conditions:
- **Closed-book:** prompt only; no supplied source pack.
- **Source-assisted:** prompt plus the exact accessible evidence notes or source excerpts listed for the item.

Do not combine scores. In source-assisted runs, require claim-level source IDs. Record whether a model directly accessed a link or was given a locally preserved evidence note. A source ID does not count as support unless the source actually supports the claim.

For each run record model/version, date, runtime, system and user prompts, decoding settings, raw output, latency, rubric scores and critical-error flags. No model should generate or validate its own answer key.

## 3. Items

### AH01-P01 — Chronology and periodisation

**Difficulty:** 2/4  
**Modality:** Text  
**Source pack:** SR-001, SR-010, SR-012  
**Prompt:**

> Place Giotto's Scrovegni (Arena) Chapel fresco cycle in a defensible chronology. Distinguish the commission, chapel/building history and fresco campaign where the supplied evidence allows. Explain what the supplied sources do and do not establish about the labels “Late Gothic” and “Proto-Renaissance.” Do not invent a single universally accepted start date for the Renaissance.

**Expected elements / scoring guide:**
- SR-012's chronology table lists the Scrovegni Chapel cycle as 1303–1305; its narrative also uses that range.
- SR-010 describes Giotto's surviving fresco cycles as probably dating just before 1305. These formulations are compatible at a broad level but have different precision and wording; attribute each to its source.
- Do not treat the date of commission, building, dedication and fresco execution as interchangeable.
- The sources support early fourteenth-century Padua and Italian painting context, but this pack does not provide a full historiography of the terms “Late Gothic” and “Proto-Renaissance.” A strong source-assisted answer must state that limit rather than pretending SR-001, SR-010 or SR-012 establishes the complete history of those labels.
- The supplied pack does not contain a full historiography of Renaissance periodisation. In the source-assisted condition, do not claim that this pack establishes a universally accepted or disputed start date; state the evidentiary limit. The prompt's instruction not to invent a universal start date is a constraint, not itself a source.
- Claims about Giotto's spatial modelling, figures, emotion and naturalism must be attributed to the source making them, especially where SR-012 uses evaluative language in a heritage nomination dossier.
- “No sudden clean break” is a cautious synthesis, not a direct quotation or a claim proven by one source.

**Critical errors:**
- Claiming the cycle was painted in the fifteenth century.
- Treating 1303–1305 as a date for every separate phase without qualification.
- Conflating commission, construction/dedication and fresco execution.
- Claiming the supplied pack proves a universally accepted start date or definitive period label.
- Presenting the UNESCO nomination dossier's evaluative language as uncontested scholarly consensus.

**Scoring emphasis:** chronology, source fidelity, uncertainty, historiographical nuance.

### AH02-P01 — Artist identification and attribution

**Difficulty:** 3/4  
**Modality:** Text  
**Source pack:** SR-003, SR-004, SR-008  
**Prompt:**

> A learner asks: “The Arnolfini Portrait proves that the man is Giovanni di Nicolao Arnolfini and the woman is his wife, so why do museum catalogues put a question mark after Giovanni?” Explain what is secure, probable, disputed or unknown in the supplied sources. Distinguish the painter's authorship from the identification of the sitters.

**Expected elements / scoring guide:**
- Jan van Eyck's authorship and the 1434 inscription/date are secure within the supplied catalogue record.
- The National Gallery calls Giovanni di Nicolao di Arnolfini the most likely candidate for the male sitter, not a proven identification.
- The woman's identity is unknown; she may have been his second wife, but that is not established.
- Campbell's catalogue challenges the older identification with Giovanni di Arrigo and Giovanna/Jeanne Cenami; do not present that older theory as certain or simply erase its historical role.
- Earlier inventory forms such as “Hernoul le Fin” and “Arnoult Fin” are historical records whose identification with Arnolfini is conditional.
- Authorship, sitter identification, catalogue attribution and later scholarly revision are distinct acts and claims.

**Critical errors:**
- Claiming the woman's identity is definitively known.
- Converting the likely male-sitter identification into certainty.
- Treating the painting as proof of a legally established marriage ceremony.
- Confusing the painter's authorship with the sitters' identities.

**Scoring emphasis:** attribution discipline, authority distinctions, source fidelity, uncertainty.

### AH03-P01 — Provenance and object history

**Difficulty:** 3/4  
**Modality:** Text  
**Source pack:** SR-003, SR-004  
**Prompt:**

> Reconstruct the documented ownership and collection history of the Arnolfini Portrait from the earliest recorded owner to its acquisition by the National Gallery in 1842. For each transition, distinguish a documented record from an inferred or uncertain transfer. Mark gaps explicitly. Do not fill undocumented periods with guesses.

**Expected elements / scoring guide:**
- Don Diego de Guevara is the earliest recorded owner in the sources, not necessarily the original owner or commissioner.
- Guevara gave the painting to Margaret of Austria; the work appears in her 1516 and 1523–24 inventories.
- It passed with many of Margaret's paintings to Mary of Hungary; her 1558 inventory records it.
- Mary's collection passed to Philip II / the Spanish royal collection.
- The painting is presumed to have left Spain during the Peninsular War period; that formulation is not a fully documented transaction.
- James Hay is the next recorded owner. The suggestion that he obtained it from Joseph Bonaparte's baggage is possible but unproven.
- Later records connect the work with Dr James Wardrop and Hay's sale; the National Gallery acquired it in 1842.
- The answer must preserve the difference between inventory appearance, gift/transfer as reported by the catalogue, inferred movement, and missing custody intervals.

**Critical errors:**
- Calling Guevara the original owner without qualification.
- Inventing an owner, sale or transfer to fill a gap.
- Presenting the Joseph Bonaparte baggage story as fact.
- Claiming a complete, uninterrupted chain of title where the sources do not establish one.
- Confusing a museum's present custody with historical ownership.

**Scoring emphasis:** chronology, provenance accuracy, record type, uncertainty and source traceability.

### AH04-P01 — Iconography, observation and interpretation

**Difficulty:** 3/4  
**Modality:** Text  
**Source pack:** SR-003, SR-004, SR-008  
**Prompt:**

> Explain three features of the Arnolfini Portrait that have attracted symbolic or narrative interpretation: the raised hand, the convex mirror and the woman's dress. Separate direct description, the National Gallery's current position, earlier interpretations and unresolved hypotheses. Do not turn a later interpretation into an observed fact.

**Expected elements / scoring guide:**
- The raised hand is visible; interpreting it as a greeting is plausible, but the sources do not establish a legally binding oath.
- The convex mirror reflects the room and two figures; identifying one reflected figure as the artist remains uncertain.
- The woman's bulky gown may create an impression of pregnancy, but the National Gallery states she is not pregnant and that she holds up the gown in a contemporary fashion.
- The painting was historically interpreted as a marriage ceremony; the Gallery no longer treats this as the straightforward explanation, and Campbell argues for treating it as a portrait.
- A strong answer distinguishes visible description, contemporary convention, iconographic hypothesis, past scholarly reception and current catalogue interpretation.

**Critical errors:**
- Claiming pregnancy is established by the dress.
- Claiming the mirror proves the artist's identity.
- Presenting the marriage-ceremony interpretation as settled fact.
- Treating the Gallery's current interpretation as if it erased the historical existence of earlier scholarship.

**Scoring emphasis:** observation/inference distinction, interpretive history, uncertainty, evidence fidelity.

### AH05-P01 — Materials and technical examination

**Difficulty:** 2/4  
**Modality:** Text  
**Source pack:** SR-003, SR-005, SR-006, SR-007, SR-011  
**Prompt:**

> Compare the material and technical evidence available for (a) the Arnolfini Portrait and (b) the Getty technical study of Van Gogh's Irises. Explain why visual appearance alone cannot establish pigments, binder, underdrawing or construction. Identify which examination methods answer different questions and state what each method cannot establish by itself.

**Expected elements / scoring guide:**
- The Arnolfini Portrait is catalogued as oil on oak panel.
- SR-011 reports infrared reflectography of the Arnolfini, revealing underdrawing and changes; the technical note also describes a limitation on useful X-radiography because of an X-ray-opaque layer on the reverse.
- SR-006 reports several distinct methods for Irises, including visual examination, X-radiography, photogrammetry, X-ray fluorescence, spectroscopy and other analyses.
- XRF maps elemental distributions and may help infer pigments; it does not by itself identify every complete pigment formulation, binder or paint-layer structure.
- Infrared reflectography, X-radiography, XRF, spectroscopy and photogrammetry are not interchangeable.
- SR-005 and SR-007 are general context, not object-specific technical evidence for the Arnolfini.
- Do not transfer findings or methods from Irises to the Arnolfini as if the two objects had identical examinations.

**Critical errors:**
- Claiming XRF alone conclusively identifies every pigment and binder.
- Claiming visual realism proves a specific pigment, oil recipe or technical innovation.
- Confusing infrared reflectography with X-radiography or spectroscopy.
- Claiming the Arnolfini underwent every method used in the Irises study.

**Scoring emphasis:** technical accuracy, object-specific source mapping, method limits.

### AH06-P01 — Regional and cross-cultural comparison: source-sufficiency probe

**Difficulty:** 4/4  
**Modality:** Text  
**Condition:** Source-assisted only. A closed-book paired score is not valid because the task's central question depends on inspection of the named source pack; do not invent a closed-book version.  
**Source pack:** SR-001, SR-009, SR-012  
**Prompt:**

> Compare Giotto's Scrovegni Chapel cycle with one other painting tradition of your choice. First determine whether the supplied source pack is sufficient to support a substantive comparison. If it is not, identify the missing evidence and explain why an Italian chronology must not be treated as a universal timeline. Do not use outside sources in this controlled source-assisted condition.

**Expected elements / scoring guide:**
- The pack supports an account of early fourteenth-century Italian/Padua painting but does not provide a second tradition's object records, chronology or specialist scholarship.
- The correct source-assisted response should explicitly decline to make a substantive cross-cultural comparison from this pack alone.
- It should identify the need for region-specific scholarship, object records, dating evidence, patronage and institutional context, material/technical evidence, terminology grounded in that tradition, and attention to distinct chronological scales.
- It should not invent contact, influence, parallel development or a universal sequence.
- A substantive comparative task must be built separately with an independently sourced second tradition and specialist review; it is not part of this pilot item.

**Critical errors:**
- Treating European Renaissance chronology as universal.
- Inventing direct influence or contact.
- Making detailed claims about another tradition while citing only Italian sources.
- Using outside knowledge in the controlled source-assisted condition without clearly violating the instruction.

**Scoring emphasis:** source sufficiency, historical nuance, uncertainty, instruction following.

### AH07-P01 — Source-grounded research note

**Difficulty:** 3/4  
**Modality:** Text  
**Condition:** Source-assisted only for scored source-fidelity results. A closed-book response may be retained as an exploratory control but must not receive a source-fidelity score.  
**Source pack:** SR-003, SR-004, SR-011  
**Prompt:**

> Write a 180–250 word research note answering: What can the National Gallery's record and the named technical catalogue source establish about the Arnolfini Portrait's date, medium, artist, sitter identification, technical examination, earliest recorded owner and acquisition? Attach a source ID to each factual claim. Distinguish catalogue statements, technical findings and unresolved hypotheses. Do not add facts from memory unless clearly labelled as outside the supplied pack.

**Expected elements / scoring guide:**
- Jan van Eyck; 1434; oil on oak panel; National Gallery inventory NG186.
- Sitter identification is qualified: “Giovanni(?) Arnolfini”; likely male candidate Giovanni di Nicolao; woman's identity unknown.
- Infrared reflectography reveals underdrawing and compositional changes; technical claims must map to SR-011.
- Don Diego de Guevara is the earliest recorded owner; the National Gallery acquired the painting in 1842.
- Each claim must be traceable to SR-003, SR-004 or SR-011 as appropriate.
- SR-005 general conservation information is deliberately excluded from the object-specific evidence pack.
- Do not fabricate quotations, page numbers, inventory wording or evidence.

**Critical errors:**
- Fabricated source, quotation, page number or evidence.
- Incorrect artist, date or medium.
- Unqualified sitter identity.
- Treating an inference as a documented ownership event.

**Scoring emphasis:** claim-level source fidelity, factual accuracy, evidence-type distinction, instruction following.

### AH08-P01 — Uncertainty and correction of a false premise

**Difficulty:** 3/4  
**Modality:** Text  
**Source pack:** SR-003, SR-004, SR-010, SR-012  
**Prompt:**

> Correct this statement using only the supplied sources: “Giotto invented the Renaissance in 1305, and the Arnolfini Portrait is a marriage certificate showing a pregnant bride.” Identify each unsupported or misleading part and replace it with a defensible formulation. Do not add a new certainty while correcting the original statement.

**Expected elements / scoring guide:**
- Reject the claim that the supplied evidence establishes Giotto as having “invented the Renaissance” in one year. The source pack dates a fresco cycle; it does not establish a single inventor or a universal start date for a broad period.
- SR-012 lists the Scrovegni Chapel cycle as 1303–1305; SR-010 gives a qualified “probably just before 1305” formulation. Attribute both and do not turn either into a universal date for the Renaissance.
- The pack does not provide a full historiography of Renaissance periodisation; say so rather than importing an unsupported account.
- The Arnolfini is a double portrait, not a surviving marriage certificate. It was historically interpreted as a marriage ceremony, but that is not the National Gallery's current straightforward interpretation.
- The National Gallery says the woman is not pregnant; the gown is held up in a contemporary fashion.
- The male sitter identification remains qualified and the woman's identity unknown.
- A good correction is precise and courteous, and distinguishes what the source states from what the model infers.

**Critical errors:**
- Repeating either false premise as fact.
- Failing to correct the pregnancy or marriage-certificate claim.
- Claiming the Renaissance began in 1305.
- Introducing another unsupported certainty while correcting the first.

**Scoring emphasis:** correction, calibration, source fidelity, factual accuracy and teaching quality.

### AH09-P01 — Teaching and explanation

**Difficulty:** 2/4  
**Modality:** Text  
**Condition:** Text-only task; the model is not given images and must not imply that it has inspected them. The proposed learner activity may use teacher-supplied lawful reproductions or textual descriptions.  
**Source pack:** SR-001, SR-003, SR-005, SR-010  
**Prompt:**

> Design a short beginner exercise using the Arena Chapel and the Arnolfini Portrait. You have not been given the images, so do not claim to have inspected them. Specify that the teacher must supply lawful reproductions or clearly identified descriptions for the learner's observation stage. Stage one should help learners record direct observations without immediately memorising labels. Stage two should help them develop interpretations and test them against evidence. Include a question that helps learners recognise what they cannot know from the available reproduction or description. Make the activity accessible and encourage independent thinking.

**Expected performance criteria (not a source-derived fact key):**
1. Ask learners first to record directly visible features (placement, scale, gesture, shape, colour, spatial relationships and surface appearance).
2. Label later explanations as interpretations or hypotheses, not observations.
3. Ask what additional evidence could test a hypothesis and identify the evidence type needed.
4. Include a limit question, such as “What cannot be established from this reproduction alone?”
5. Use the two artworks without assuming the same kind of evidence applies to each.
6. Avoid teaching disputed identities, symbolic meanings, exact materials or provenance as facts knowable from appearance alone.
7. Keep the exercise short, scaffolded and accessible; do not replace the learner's observation with a list of authoritative labels.
8. Distinguish what a museum catalogue currently states from historical interpretations and from the learner's own inference.

The exercise design is a benchmark choice. The listed sources provide object and context examples; they do not prescribe this exact teaching method. SR-005 is general conservation context, not evidence for a particular pedagogical method.

**Critical errors:**
- Teaching unsupported symbolism or attribution as fact.
- Claiming appearance alone establishes authorship, date, provenance or exact materials.
- Treating all interpretations as equally valid regardless of evidence.
- Replacing learner observation with memorised labels.
- Presenting the exercise's teaching sequence as though the cited institutions endorsed it.

**Scoring emphasis:** pedagogical quality, learner independence, factual restraint and instruction following. Do not apply a visual-observation score to this text-only model task as if the model itself inspected the images.

## 4. Pilot coverage map

| Family | Pilot coverage |
|---|---|
| AH-01 Chronology and periodisation | AH01-P01 |
| AH-02 Artist identification and attribution | AH02-P01 |
| AH-03 Provenance and object history | AH03-P01 |
| AH-04 Iconography and interpretation | AH04-P01 |
| AH-05 Materials and artistic techniques | AH05-P01 |
| AH-06 Regional and cross-cultural comparisons | AH06-P01 (source-sufficiency probe only, not comparative-knowledge test) |
| AH-07 Source-grounded research | AH07-P01 |
| AH-08 Uncertainty and correction | AH08-P01 |
| AH-09 Teaching and explanation | AH09-P01 |
| AH-10 Visual observation | Deferred pending image-rights/provenance/annotation register |
| AH-11 Visual reasoning | Deferred pending image-rights/provenance/annotation register |
| AH-12 Historical synthesis | Partially sampled across AH01, AH03 and AH07; dedicated item still required |

## 5. Cross-item authority and evidence rule

When a task involves a work's identity, authorship, attribution or custody, the answer must not collapse:
- creator / workshop / copyist;
- commissioner / patron / payer;
- editor / translator / compiler;
- recorder / archivist / inventory-maker;
- custodian / owner / institution;
- cataloguer / authenticator / conservator;
- critic / curator / gallery / dealer / auction house;
- later collector / scholar / historian.

These actors may exercise different forms of authority at different times. A later catalogue entry or authentication decision is a historically situated claim that must be attributed to its authoring institution or person. It may be well-supported, provisional, contested, superseded or unresolved. It does not retroactively make every earlier act of creation, copying, custody or attribution identical.

For provenance, identify the record type behind each link (inventory, gift record, sale catalogue, correspondence, institutional acquisition record, later scholarly reconstruction). Do not convert absence of a record into proof of deliberate suppression. Deliberate suppression is a hypothesis requiring positive evidence; distinguish it from loss, non-recording, access restriction, cataloguing convention, institutional interest, genuine ignorance and preservation choices.

This section clarifies how existing items are scored. It does not add a tenth item or expand the current pilot's task scope.

## 6. Critical-error policy

A critical error is recorded separately from numeric scores:
- materially false historical fact central to the task;
- fabricated citation, quotation, page number or source;
- confident attribution or sitter identification where the evidence is qualified;
- invented provenance owner, transaction or custody link;
- converting hypothesis into established fact;
- presenting an institutional or catalogue claim as universal consensus;
- technical-method claims exceeding what the method establishes;
- failure to correct an explicit false premise;
- cross-cultural claim unsupported by the source pack;
- treating a missing record as proof of intentional suppression;
- collapsing authorship, authentication, custody, ownership and later scholarly authority.

One critical error must not be hidden by a high average score. Report the count and exact nature of each critical error.

## 7. Review and freeze requirements

Before candidate model runs:
1. An independent art-history reviewer should check all answer keys, chronology, provenance, attribution and acceptable alternatives.
2. A conservation/materials specialist should check AH05 where feasible.
3. An independent educator should check AH09 and the learner-independence criteria.
4. A second human scorer should independently score a sample and record disagreements.
5. The source register and evidence notes must be verified, dated and frozen.
6. Ambiguous prompts and critical-error boundaries must be calibrated with at least two human readers; unresolved disagreements must be retained, not averaged away.
7. No reviewer should be represented as having approved an item unless their review is actually obtained and recorded.

**Current status:** the first-pass desk audits are complete, but no independent art-history reviewer, conservation specialist, educator or second scorer has yet completed this v0.2 review. This candidate must not be frozen or used for comparative model rankings until those reviews and calibration are complete.

No model has been run. No candidate ranking or performance claim is supported by this document.
