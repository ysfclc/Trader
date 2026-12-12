# Local Model Catalogue & Management

Trader's Model Library is a curated catalogue of on-device model artifacts, not an unrestricted model downloader. Only releases with a reviewed source, immutable revision, exact artifact URL, expected byte size and SHA-256 digest can become runnable.

Each catalogue entry records a stable Trader ID, intended role, publisher, upstream model page, pinned source revision, artifact filename/format, quantization label, size, digest, RAM preflight threshold, output budget, plain-language description, strengths, limitations, device guidance and license-review status.

## Current curated releases

| Model | Role | Artifact size | Source revision |
|---|---|---:|---|
| Qwen3 0.6B | Fast | 344.7 MB | `litert-community/Qwen3-0.6B` @ `e668717` |
| Qwen3 1.7B | Analyst | 977.2 MB | `litert-community/Qwen3-1.7B` @ `87603f0` |
| Qwen3 4B Thinking | Deep | 2,477.2 MB | `litert-community/Qwen3-4B-Thinking-2507` @ `f8ce479` |
| Gemma 4 E2B IT | Router, extractor, analyst | 2,588.1 MB | `litert-community/gemma-4-E2B-it-litert-lm` @ `b3ca0d2f076785a8f4b2219ddbd2bdb99954eae1` |
| Gemma 4 E4B IT | Analyst, deep | 3,659.5 MB | `litert-community/gemma-4-E4B-it-litert-lm` @ `2eee7ac325f20eb8c9ac1d0e972f7c84663062da` |

Catalogue version 3 (2026-12-12) is organized around jobs, not model names: router/function caller, fast extractor, analyst, deep reasoning, embedding/retrieval, vision and speech. One model may fill several jobs. Yusuf can assign installed models per job or accept the recommended setup for his phone. Agent steps record the model that filled the job. Gemma 4 entries are Apache License 2.0 per upstream model card metadata, with the Gemma Prohibited Use Policy also applying; Trader uses them text only, vision and audio parts of the artifacts are not wired. Qwen3 license status still requires upstream model card review.

Device fit uses measured total and available RAM, free storage, Android version and CPU architecture. The recommendation explains download size, storage after install and memory risk. Artifact size is never presented as RAM use and upstream benchmarks are never presented as this phone performance.

The on-device self test measures load and first answer time, total latency, structured JSON action validity, tool choice, extraction and Turkish, Polish and English sample handling, with available RAM before and after. Results are stored locally with device model, Android SDK and runtime version, shown as catalogue badges and detail history, and no score exists before a test runs.

Delete confirms the exact model and freed space. The active model cannot be deleted without choosing a replacement installed model or disabling local AI. Inference is serialized in the agent worker; Trader does not load several large models at once and never falls back silently to cloud. Frontier chat remains explicit escalation.

Importing a user supplied .litertlm file is blocked in this version. Trader only runs catalogue models with pinned revision, size and SHA-256. A safe import needs hash display, size, source unknown warning, compatibility test and explicit activation, which is not built yet.

## Candidates and research, not runnable

These are shown in Model Hub separated from runnable models. None can be downloaded or activated.

| Model | Jobs | Why blocked |
|---|---|---|
| Gemma 3 1B IT | Router, extractor | Gated on Hugging Face; Yusuf must accept the Gemma license signed in. Artifact values not verified from primary metadata. |
| FunctionGemma 270M | Router | Base model needing fine-tuning for Trader tools; published fine-tune targets Google mobile-actions, is license gated, 1024 token context. |
| Gemma 3n E2B / E4B | Analyst, vision, speech | Listed in official LiteRT-LM overview; exact artifact revision, size, SHA-256 and license not verified; multimodal adapters missing. |
| Phi-4-mini | Analyst, deep | Listed in official LiteRT-LM overview; exact artifact not verified. |
| Qwen2.5 1.5B Instruct | Extractor, analyst | Apache 2.0 ungated, exact LiteRT-LM artifact not verified from primary metadata; Qwen3 covers this class. |
| EmbeddingGemma 2 | Embedding | Embedding only; Trader has no embedding adapter or vector index yet. |


Artifact size is not RAM requirement or performance. The license status for each current entry deliberately requires upstream model-card review; Trader has not completed a license audit. Do not infer context length, language coverage, benchmarks or commercial permissions without source-backed verification.

## Settings and safety

- Active model selection is persisted locally.
- Per-model maximum output-token budget is persisted and clamped between 128 and the catalogue's reviewed maximum.
- CPU is the only inference backend currently wired.
- Cloud fallback is disabled.
- Models live in Trader's private app storage.
- Downloads are resumable where supported and must pass exact-size and SHA-256 checks before becoming runnable.
- RAM and storage checks are preflight guidance, not runtime guarantees.

## Source updates

Current update channel: `reviewed-pinned`. Trader records upstream repository and pinned revision for every artifact. It does not follow moving branch URLs, overwrite installed models or silently install upstream changes.

A catalogue update requires upstream model-card/license review, immutable revision pinning, independent artifact size/hash verification, LiteRT-LM compatibility checks, quality and structured-output tests, device memory/latency/thermal testing, and an explicit user install/update action. Keep a previously verified release available until the candidate passes acceptance.

Automatic upstream polling, update-available notifications, rollback slots, model import/scan and accelerator selection remain future work. Benchmark history and per-job assignment shipped in catalogue version 3. The UI must not imply the remaining capabilities already exist.

## Device acceptance

Record device/chipset/RAM, Android version, runtime version, model revision/hash, load time, peak memory where measurable, first-token latency, tokens/second, thermal state, battery impact and failures. A single-device result must not be generalized to all Android devices.


## Upstream metadata checks

The Model Hub can perform a user-triggered metadata check against the Hugging Face model revision API for each curated repository. The check compares the default-branch commit with the pinned source revision and confirms whether the catalogued artifact filename still appears in the repository file list. Results and timestamps are cached in app-private preferences.

The checker first resolves the repository's current default-branch commit, then requests the recursive file tree at that immutable 40-character revision with expanded metadata. It locates the exact catalogued filename and reads its byte size and Git LFS SHA-256 OID.

Statuses: `CURRENT` means the source revision and artifact metadata match the pinned catalogue, or a newer source revision still points to exactly the same bytes; `CANDIDATE_REVIEW_REQUIRED` means the artifact's source-declared size or digest differs and requires human review; `ARTIFACT_MISSING` means the immutable tree does not contain the expected file; `ARTIFACT_UNVERIFIED` means the expected path exists but is not a regular file or its required metadata is missing or malformed; `CHECK_FAILED` means the request or response validation failed.

The SHA-256 shown for a candidate is initially the digest declared by the upstream Git LFS metadata. The Model Hub now offers a separate, user-started **Verify candidate bytes** action. After an explicit confirmation showing the full candidate size, Trader downloads the artifact from its exact 40-character immutable revision into app-private temporary storage, enforces the expected byte count while streaming, hashes the actual bytes with SHA-256, and compares the result with the source-declared digest. The temporary file is deleted after success, failure or cancellation. The operation requires enough free storage for the complete candidate plus a 150 MB reserve and can be cancelled; cancellation disconnects the active request. Redirects must remain on HTTPS, and the artifact request disables content encoding so byte counts apply to the actual model bytes.

A successful result means only that the downloaded bytes match the immutable source metadata. It does not approve the model for use, prove its license, runtime compatibility, quality or device performance, and does not install, activate or repin it. The currently installed model remains untouched. A candidate must still pass model-card/license review, LiteRT-LM compatibility checks, structured-output/quality tests and device memory/latency/thermal testing before a reviewed catalogue change can make it installable.


## Metadata response bounds

The source checker rejects an advertised response larger than 1 MB and also enforces the same limit while streaming bytes. The streaming limit applies even if the server omits or misreports `Content-Length`, preventing an unbounded metadata-body allocation before JSON parsing.


The source metadata request uses a bounded 1 MB streaming reader for both revision and expanded-tree responses. The reader enforces the limit even when the server omits or misreports `Content-Length`.
