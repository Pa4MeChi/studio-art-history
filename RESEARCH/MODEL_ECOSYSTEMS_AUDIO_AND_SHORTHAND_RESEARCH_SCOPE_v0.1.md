# Model Ecosystems and Speech/Shorthand Research Scope v0.1

**Date:** 2026-12-27  
**Status:** discovery and research scope only; no model, runtime, dataset or dependency selected.

## 1. Model ecosystem divisions

The evaluation will distinguish model families from model-definition frameworks and inference runtimes. These are not interchangeable categories.

### VISIO-LINGUAL

| Ecosystem | Research focus | Initial reason for inclusion |
|---|---|---|
| Hugging Face Transformers | Model architectures, model definitions, inference, training/fine-tuning, multimodal processing | Broad common framework for comparing architectures and task support across text, vision, audio and multimodal models. |
| Qwen3-VL | Vision-language models | Particularly relevant to visual-art interpretation, image-grounded discussion, spatial/visual reasoning and long-document/image workflows. |

### LINGUAL

| Ecosystem | Research focus | Initial reason for inclusion |
|---|---|---|
| llama.cpp | Local inference, GGUF, quantization and hardware backends | Candidate execution runtime for constrained local hardware; distinguish runtime support from model-family capability. |
| Qwen3 | Open-weight language models | Candidate language-model family for instruction following, reasoning, multilingual use and local model-format compatibility. |
| Google Gemma | Open-weight model family | Alternative architectures and deployment ecosystem; model-specific terms must be checked. |
| Mistral AI | Language and multimodal model ecosystem | Additional family to compare; inspect each current model's weights, licence and supported runtime separately. |

The divisions are an evaluation filing system, not a statement that the families are mutually exclusive. For example, a language family may also have vision/audio variants, and a runtime may execute both language and vision-language weights.

## 2. Audio, speech and language-processing research

Treat the following as separate tasks, not one vague "voice model" category:
- automatic speech recognition (ASR), including streaming and offline transcription;
- speech-to-text translation and text translation;
- text-to-speech (TTS), including voiceover, pronunciation, prosody and streaming;
- speech-to-speech translation;
- voice activity detection (VAD), diarization and speaker attribution;
- forced alignment and word-level timestamps;
- audio enhancement/noise handling;
- dictation correction and domain vocabulary;
- audio description/understanding where relevant.

Initial repositories and candidates to investigate:
- k2-fsa/sherpa-onnx: local ASR, TTS, VAD, diarization, language identification, enhancement, forced alignment and offline machine translation; declares Android and multiple other platforms. Investigate model licensing and per-platform binary/dependency footprint.
- nyosegawa/speech.cpp: compact C++/ggml speech experimentation, including Qwen3-TTS, Qwen3-ASR, ReazonSpeech and Parakeet options. Treat as an active candidate lead, not an established production dependency; audit maturity, release provenance, supported languages and licence.
- huggingface/speech-to-speech: modular local speech pipeline that composes selectable STT/LLM/TTS backends. Useful as an ecosystem/pipeline study, not a single model.
- SYSTRAN/faster-whisper: optimized Whisper inference path; compare CPU/GPU requirements, model sizes, language coverage and timestamp behaviour.
- QwenLM/Qwen3-TTS: open-weight multilingual speech generation family with streaming and voice-design capabilities; verify model-card licence, language support, consent and voice-cloning safeguards.
- Qwen3-ASR and other current ASR models: inspect exact upstream repository, checkpoint terms, language coverage and inference/runtime support before shortlisting.

No voice cloning or synthetic voice identity is required by this research scope. Voice cloning is a distinct high-risk capability requiring explicit consent and misuse review; do not treat it as a default voiceover feature.

## 3. Shorthand, stenography and OCR leads

The requested shorthand direction has several technically distinct branches:

### A. Handwritten shorthand recognition (image -> text)
- a0ax/GreggRecognition: a PyTorch CNN + GRU approach to handwritten Gregg shorthand recognition; research-oriented.
- anonimously/Gregg1916-Recognition: corpus/code for optical recognition of Gregg shorthand, combining CNN feature extraction, character-level recurrent language modelling, augmentation and vocabulary retrieval.
- acfogarty/stenography: handwritten stenography recognition prototype using labelled brief-form images and small neural classifiers.
- Research paper: Handwritten stenography recognition and the LION dataset (2024), useful for dataset/methodology review. Verify access and dataset redistribution terms before using any data.

### B. Shorthand lexicon and dictionary digitisation
- richyliu/greggdict: Gregg shorthand dictionary/search viewer. Its README describes a laborious OCR/data extraction process and points to the extraction format documentation. Useful for studying lexicon structure and OCR provenance, not evidence of general handwritten shorthand OCR.

### C. Speech -> shorthand / dictation -> shorthand
- A 2013 open-access paper, Pattern-Based Shorthand, describes speech recognition followed by mapping text into generated shorthand patterns and a growing word-to-pattern dictionary. This is a promising conceptual lead, but a paper is not proof of a maintained working implementation.
- Historical stenotype/Palantype systems and current stenography software should be studied separately from ordinary speech recognition. A stenotype chord decoder maps key combinations to words; it is not the same task as transcribing microphone audio.
- Search for current open-source stenotype/Plover dictionaries, realtime translation engines and speech-to-steno research. Record whether a project is active, archived, experimental or merely a data collection.

### D. Shorthand -> OCR -> normalized transcript
A possible research pipeline is:
1. scan/photo capture and page-quality assessment;
2. line/region segmentation;
3. writer/system identification where needed;
4. glyph/stroke recognition;
5. candidate sequence decoding with a shorthand-specific lexicon/language model;
6. confidence and ambiguity reporting;
7. human correction and provenance retention;
8. optional expansion into ordinary text or translation.

Do not conflate Gregg, Pitman, Teeline, Melin, machine stenotype and other systems. They have different symbol grammars, stroke conventions, dictionaries and training data. A recognizer trained on one is not a universal shorthand OCR engine.

## 4. Evaluation questions and constraints

For every candidate, record:
- exact repository, commit/tag, release date and maintenance status;
- source, model-weight, tokenizer, dataset and voice asset licences separately;
- model/checkpoint provenance and checksums;
- supported languages/dialects and measured task-specific accuracy;
- streaming/offline behaviour, latency, RAM, storage, CPU/GPU/NPU needs;
- Android API/ABI support and cross-platform status;
- privacy/network behaviour and whether processing can remain local;
- dataset provenance, consent, personal-data and redistribution limits;
- reproducible tests and known failure modes.

For speech, benchmark transcription error, punctuation, timestamps, speaker attribution and translation separately. For shorthand, benchmark by shorthand system, writer, page quality and unseen writers; prevent train/test leakage from the same writer or dictionary page. Keep uncertain readings reviewable rather than silently replacing them with guessed text.

## 5. Relationship to the staged programme

This scope expands the future model-evaluation work associated with Stage 3; it does not reorder the agreed Stage 2 work. Finish Stage 2 dependency/binary provenance and key lifecycle investigations first. Stage 3 module implementation remains blocked until Stage 1 and Stage 2 are reviewed and accepted. Model/runtime selection is later and must be based on actual tasks and measured device constraints.

No weights were downloaded, no code was copied, no dependency was added, no dataset was harvested and no model was integrated for this note.
