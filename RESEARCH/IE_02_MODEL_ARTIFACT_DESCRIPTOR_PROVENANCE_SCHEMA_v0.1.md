# IE-02 — Model and Artifact Descriptor / Provenance Schema v0.1

**Prepared:** 2026-12-31  
**Status:** Research specification. No catalogue or loader implementation is implied.

## 1. Purpose and boundary

IE-02 defines how the inference environment identifies, describes, verifies and records the provenance of models and their associated artifacts. It is independent of the nine-item Art History benchmark and does not select a model, runtime or provider.

The descriptor is intended to prevent a model-family name, repository URL or file name from being mistaken for proof of an exact artifact's identity, licence, integrity or compatibility.

The schema is logical and implementation-neutral. A later implementation may use JSON, CBOR, SQLite records or another format, provided the identity and validation semantics are preserved.

## 2. Identity model

Use separate identities for separate things:

1. **Model family** — human-facing family or product grouping. Not sufficient to identify executable weights.
2. **Model revision** — publisher's immutable revision, commit, release or checkpoint identity.
3. **Artifact** — one concrete file or immutable object, such as weights, tokenizer data, configuration, vocabulary, adapter, quantisation metadata or auxiliary asset.
4. **Runtime** — the execution engine and its exact revision/build.
5. **Provider adapter** — the bridge implementing the common provider contract for a runtime.
6. **Bundle** — an explicitly declared set of artifacts expected to work together.

A bundle must not collapse its members into one unverifiable identity. Each member retains its own hash, source and licence references.

## 3. Descriptor requirements

### 3.1 Model descriptor

Required fields:
- `schema_version`: descriptor schema identifier and version;
- `model_id`: stable local identifier, independent of display name;
- `publisher`: publisher or maintainer identity as stated by the source;
- `display_name`: human-readable name;
- `revision`: immutable upstream revision or release identifier;
- `architecture`: declared architecture/family, not a compatibility guarantee;
- `task_capabilities`: controlled capability identifiers with evidence status;
- `artifact_refs`: references to required and optional artifact descriptors;
- `source_refs`: provenance references;
- `licence_refs`: exact licence records;
- `limitations`: known caveats and unresolved claims.

A model descriptor may describe an upstream claim, but it must label that claim as publisher-declared until independently verified.

### 3.2 Artifact descriptor

Required fields:
- `artifact_id`: stable local identifier;
- `artifact_role`: weights, tokenizer, config, adapter, quantisation metadata, vocabulary, auxiliary data, runtime binary, or other explicitly named role;
- `media_type`: declared media type where known;
- `size_bytes`: exact byte count once materialised;
- `digest`: algorithm and digest value, preferably SHA-256 or stronger;
- `source_ref`: exact source location and immutable revision;
- `licence_refs`: applicable licence records;
- `verification_state`: not-present, pending, verified, mismatch, revoked or unavailable;
- `created_or_published_at`: source-provided date, nullable;
- `notes`: bounded human-readable caveats.

A digest proves byte identity relative to the recorded digest. It does not prove publisher authenticity, safety, quality or licence rights.

### 3.3 Source and provenance descriptor

A source record should include:
- source identifier and source type (publisher repository, release page, model card, licence file, signed manifest, mirror, research report);
- canonical URL or repository identity;
- immutable revision, release tag or content identifier where available;
- retrieval timestamp;
- retrieved-by/tooling identifier;
- content digest for locally preserved source evidence;
- whether the source is first-party, third-party or user-supplied;
- claims supported by this source;
- trust and review status.

Mutable URLs must be recorded as locators, not immutable identities. Where a source changes, preserve a new observation rather than silently overwriting the earlier evidence record.

### 3.4 Licence descriptor

Record each applicable licence independently:
- component to which it applies;
- exact licence name and version;
- SPDX identifier only when a correct match is established;
- URL and/or preserved licence-text digest;
- attribution and notice requirements;
- modification and redistribution conditions;
- use restrictions, if any;
- review status and reviewer/date;
- unresolved interpretation notes.

Do not infer that model weights, tokenizer, runtime, conversion tools, adapter and application share one licence. “No licence found” is a recorded state, not permission.

## 4. Evidence states

Use explicit states rather than a single boolean:

- **declared** — stated by publisher or source, not independently checked;
- **observed** — directly inspected or measured, with evidence reference;
- **verified** — checked against a defined verification procedure;
- **disputed** — credible evidence conflicts;
- **unknown** — evidence is insufficient;
- **not_applicable** — field does not apply, with a reason.

Compatibility, task capability, provenance, integrity and licence eligibility are separate assessments. A verified hash must not promote an unverified licence or compatibility claim.

## 5. Compatibility and capability claims

Each capability or compatibility claim should carry:
- claim identifier;
- subject identity (model revision, artifact, runtime or provider);
- predicate and value;
- evidence state;
- source/evidence references;
- environment constraints;
- verification method;
- observation date;
- reviewer or tool identity;
- limitations.

Examples include supported architecture, context limit, quantisation format, Android API floor, CPU instruction requirements and accelerator support. Publisher claims and measured results must remain distinguishable.

## 6. Provenance events

Record append-only events for:
- discovery;
- retrieval;
- digest calculation;
- signature verification, if available;
- licence review;
- compatibility inspection;
- installation;
- update;
- revocation or quarantine;
- removal.

Each event should include event ID, subject IDs, timestamp, actor/tool, action, outcome, evidence references and prior-event reference where useful. Corrections should append a superseding event; they should not erase the historical record.

## 7. Validation rules

A catalogue implementation must reject or quarantine:
1. missing stable identity or revision;
2. duplicate artifact identity with conflicting digest;
3. malformed or unsupported digest;
4. materialised bytes that do not match the declared digest;
5. missing required bundle members;
6. ambiguous model-to-artifact references;
7. invalid licence references or silently inherited licence assumptions;
8. claims whose evidence state is stronger than their evidence;
9. mutable source references presented as immutable revisions;
10. revoked or disputed artifacts presented as eligible without an explicit policy decision.

Unknown fields may be retained for forward compatibility, but must not influence execution policy unless understood and validated.

## 8. Illustrative descriptor fragment

The following is illustrative, not a selected model or a frozen wire format:

```json
{
  "schema_version": "ie.model-descriptor/0.1",
  "model_id": "local.example.model-family",
  "publisher": "Example publisher",
  "display_name": "Example model",
  "revision": {
    "kind": "immutable-repository-commit",
    "value": "REPLACE_WITH_VERIFIED_REVISION",
    "evidence_state": "declared"
  },
  "architecture": {
    "value": "publisher-declared-architecture",
    "evidence_state": "declared"
  },
  "task_capabilities": [],
  "artifact_refs": [],
  "source_refs": [],
  "licence_refs": [],
  "limitations": ["Illustrative placeholder; not an executable catalogue entry."]
}
```

The placeholder revision is deliberately invalid for execution. A production catalogue entry would require concrete artifact references, hashes, source evidence and licence review.

## 9. Privacy and security

Descriptors must not contain prompts, responses, personal user content, authentication secrets, private access tokens or unrestricted local file paths. Source credentials are never embedded. Retrieval credentials, if ever required, belong in a separate secret-management boundary.

Catalogue data is untrusted input. Parse with size and depth limits, validate URLs and identifiers, avoid executing descriptor content, and treat downloaded artifacts as untrusted until integrity and policy checks pass.

## 10. Open decisions

The following remain open for later evidence-based selection:
- canonical serialisation and schema-validation technology;
- digest and signature policy;
- whether source evidence is embedded or referenced by content-addressed storage;
- revocation distribution and offline freshness policy;
- exact controlled vocabularies for task capabilities and artifact roles;
- migration and backward-compatibility rules.

## 11. Exit criteria for IE-02

IE-02 can be considered specification-complete only after:
- model, artifact, bundle, runtime and adapter identities are unambiguous;
- provenance and licence records are independently addressable;
- evidence states prevent declared claims from being mistaken for verified facts;
- validation and quarantine rules are testable;
- IE-03 can reference these identities without inventing a second identity system.

No implementation, runtime selection, model download or execution is authorised by this specification.
