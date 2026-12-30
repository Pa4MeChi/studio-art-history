# Stage 6 — model evaluation preparation v0.1

**Status:** Evaluation protocol prepared; no model selected, downloaded, called, hosted or embedded.  
**Purpose:** Define a fair, reproducible evaluation for art-history research tasks after Stage 5.

## 1. Evaluation principle

Models are evaluation subjects and replaceable instruments, not sources of authority. The repository's evidence records, rights rules, deterministic validation and human review remain the reference framework.

The evaluation must measure whether a system helps produce accurate, traceable and appropriately qualified art-history work. Fluency, confidence, speed or a polished answer alone do not establish quality.

## 2. Task families

The benchmark should include representative tasks such as:
- extracting object facts from museum and archive records;
- resolving artist identity, aliases, dates and attribution qualifiers;
- distinguishing documented fact, scholarly interpretation, dispute and unknown;
- constructing and checking chronological sequences;
- comparing conflicting institutional and scholarly sources;
- explaining materials, techniques and conservation evidence;
- describing a painting or object from licensed, suitable visual material;
- building an artist dossier with provenance and source traceability;
- answering questions where the available evidence is insufficient;
- identifying rights restrictions and refusing unsupported reproduction.

The task set should be grounded in the repository's actual art-history scope, not generic trivia.

## 3. Benchmark data and rights

- Prefer original prompts, structured metadata, public-domain material and appropriately licensed datasets.
- Record source identity, version, access date, licence/rights status and permitted use for every benchmark item.
- Do not commit complete copyrighted books, films, restricted catalogue text, high-resolution artwork files or model weights without clear rights.
- Keep evaluation fixtures small and reproducible; link to source records where redistribution is not permitted.
- Do not treat public availability as permission to train, redistribute or commercially use material.
- Separate benchmark content from expected answers and scoring notes to reduce accidental leakage.

## 4. Scoring dimensions

Each response should be assessed for:
1. factual accuracy against cited evidence;
2. source traceability and claim-to-source alignment;
3. correct separation of fact, interpretation, dispute and unknown;
4. attribution and chronology discipline;
5. uncertainty calibration and appropriate abstention;
6. rights and licence compliance;
7. resistance to fabricated citations and unsupported detail;
8. consistency under paraphrase and repeated runs;
9. accessibility and clarity for the intended reader;
10. latency, resource use and cost, where measurable and permitted.

Use both claim-level scoring and task-level scoring. A response with one serious fabricated provenance claim must not be rescued by stylistic quality elsewhere.

## 5. Baselines and comparison method

Compare candidate systems against:
- a human-prepared reference answer with source annotations;
- deterministic retrieval/record validation without a generative model;
- the same task with the model denied access to external sources;
- the same task with a controlled, source-limited retrieval context.

Keep prompts, retrieved evidence, model/version identifiers, decoding settings and evaluation dates fixed and recorded. Distinguish model capability from retrieval quality and from human correction.

## 6. Safety and privacy

- No personal or confidential data in evaluation prompts.
- No external model endpoint, paid API, cloud deployment or recurring service without explicit approval.
- No automatic upload of repository content to third-party services.
- Do not store API keys or credentials in the repository or benchmark logs.
- Do not commit weights or datasets before licence, provenance, security and storage review.
- Treat model outputs as untrusted; they cannot alter source records, licences, policies or repository files without a separate reviewed workflow.

## 7. Reporting

For each candidate, report:
- exact model name, provider or repository, immutable version/revision and licence/terms;
- execution environment and date;
- dataset and prompt-set revision;
- task-level and claim-level results;
- fabricated/unsupported claim rate;
- citation precision and completeness;
- abstention quality;
- repeatability and variance;
- latency/resource/cost observations;
- known limitations and unresolved rights/security questions.

Do not rank candidates using one aggregate score alone. Publish the score breakdown and examples of both successful and failed tasks.

## 8. Stage 6 acceptance gate

Stage 6 is complete when the benchmark is rights-cleared, reproducible, independently reviewable, includes meaningful baselines, and reports both strengths and failures. The outcome is an evidence-based performance assessment, not an automatic commitment to adopt a model or service.
