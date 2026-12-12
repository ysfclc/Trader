package com.yusufculcu.trader.ai

enum class TraderModelRole { FAST, ANALYST, DEEP }

/** Jobs a model can fill in Trader. One model may fill several jobs. */
enum class ModelJob(val label: String, val description: String) {
    ROUTER("Router / function caller", "Picks the next tool and emits one structured action."),
    EXTRACTOR("Fast extractor", "Pulls fields, names and facts out of short text."),
    ANALYST("Analyst", "Summarizes evidence, compares options, drafts analysis."),
    DEEP("Deep reasoning", "Slow, deliberate multi-step reasoning for hard questions."),
    EMBEDDING("Embedding / retrieval", "Vector search over local evidence. Needs an embedding adapter."),
    VISION("Vision", "Reads images. Needs a vision adapter."),
    SPEECH("Speech", "Audio input or output. Needs a speech adapter."),
}

enum class ModelAvailability { RUNNABLE, CANDIDATE, RESEARCH }

data class TraderModelSpec(
    val id: String,
    val name: String,
    val role: TraderModelRole,
    val publisher: String,
    val repository: String,
    val modelPageUrl: String,
    val sourceRevision: String,
    val fileName: String,
    val pinnedUrl: String,
    val sha256: String,
    val sizeBytes: Long,
    val minimumFreeRamBytes: Long,
    val maxOutputTokens: Int,
    val format: String,
    val quantization: String,
    val licenseStatus: String,
    val description: String,
    val strengths: List<String>,
    val limitations: List<String>,
    val deviceGuidance: String,
    val updatePolicy: String = "Pinned snapshot. Updates are reviewed and repinned by Trader; no unverified model file is installed automatically.",
    val jobs: Set<ModelJob> = emptySet(),
    val availability: ModelAvailability = ModelAvailability.RUNNABLE,
    /** Verified context/KV tokens for this artifact, null when not verified from primary metadata. */
    val contextTokens: Int? = null,
    /** Verified languages only. Empty means not verified in this catalogue; the on-device self test measures TR/PL/EN. */
    val languages: List<String> = emptyList(),
    val modalities: List<String> = listOf("text"),
    val toolProfile: String = "Structured JSON action output is validated by Trader; reliability is measured by the on-device self test, not claimed here.",
    val backendSupport: String = "CPU via LiteRT-LM. GPU/NPU not wired in Trader.",
    val gated: Boolean = false,
    val candidateReason: String = "",
) {
    fun isValidCatalogEntry(): Boolean =
        id.isNotBlank() && name.isNotBlank() && publisher.isNotBlank() &&
            repository.isNotBlank() && modelPageUrl.startsWith("https://") &&
            sourceRevision.isNotBlank() && fileName.isNotBlank() &&
            pinnedUrl.startsWith("https://") &&
            sha256.length == 64 && sha256.all { it in '0'..'9' || it in 'a'..'f' } &&
            sizeBytes > 0 && minimumFreeRamBytes >= 0 && maxOutputTokens > 0 &&
            format.isNotBlank() && quantization.isNotBlank() &&
            licenseStatus.isNotBlank() && description.isNotBlank() &&
            strengths.isNotEmpty() && limitations.isNotEmpty() && deviceGuidance.isNotBlank()
}

/** A model Trader knows about but cannot run yet. Never downloadable or activatable. */
data class CandidateModel(
    val id: String,
    val name: String,
    val jobs: Set<ModelJob>,
    val availability: ModelAvailability,
    val gated: Boolean,
    val repository: String,
    /** Upstream reported size, not a pinned artifact. Shown as approximate only. */
    val approxSizeBytes: Long,
    val reason: String,
)

/** Curated immutable releases: source revision, artifact size and digest are pinned together. */
object TraderModelCatalog {
    const val CATALOG_VERSION = 3
    const val UPDATE_CHANNEL = "reviewed-pinned"
    val entries = listOf(
        TraderModelSpec(
            id = "qwen3-0.6b", name = "Qwen3 0.6B", role = TraderModelRole.FAST,
            publisher = "LiteRT Community · upstream model family: Qwen",
            repository = "litert-community/Qwen3-0.6B",
            modelPageUrl = "https://huggingface.co/litert-community/Qwen3-0.6B",
            sourceRevision = "e668717",
            fileName = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
            pinnedUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/e668717/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm?download=true",
            sha256 = "03e7da1eb1108b50dffaa9bb52cc7bcbad2eb0c66ca990267f480c1e545d2856",
            sizeBytes = 344_671_744L, minimumFreeRamBytes = 0L, maxOutputTokens = 700,
            format = "LiteRT-LM (.litertlm)", quantization = "WI4B32 / AFP32 (artifact naming)",
            licenseStatus = "Review the upstream model card and license before commercial redistribution or deployment.",
            description = "Small, fast model intended for lightweight local assistance and orchestration. It is the sensible first model to benchmark on memory-constrained phones, not a guarantee of high-quality complex reasoning.",
            strengths = listOf("Lowest download footprint in this curated set", "Candidate for short extraction and classification prompts", "Designed as a local on-device artifact"),
            limitations = listOf("Limited capacity for multi-step analysis and nuanced qualification", "Structured output must be validated by Trader"),
            deviceGuidance = "Recommended starting point for mid-range Android devices. Actual speed and memory use must be measured on the target device.",
            jobs = setOf(ModelJob.ROUTER, ModelJob.EXTRACTOR),
        ),
        TraderModelSpec(
            id = "qwen3-1.7b", name = "Qwen3 1.7B", role = TraderModelRole.ANALYST,
            publisher = "LiteRT Community · upstream model family: Qwen",
            repository = "litert-community/Qwen3-1.7B",
            modelPageUrl = "https://huggingface.co/litert-community/Qwen3-1.7B",
            sourceRevision = "87603f0",
            fileName = "Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
            pinnedUrl = "https://huggingface.co/litert-community/Qwen3-1.7B/resolve/87603f0/Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm?download=true",
            sha256 = "2a72330b504a6596d53a2c00923c57173b10f1b83e6a541213ffec08d1fc5de8",
            sizeBytes = 977_184_032L, minimumFreeRamBytes = 2_400_000_000L, maxOutputTokens = 1200,
            format = "LiteRT-LM (.litertlm)", quantization = "WI4B32 / AFP32 (artifact naming)",
            licenseStatus = "Review the upstream model card and license before commercial redistribution or deployment.",
            description = "A larger local model for tasks that need more context handling and analysis than the smallest profile. Its extra capacity comes with higher memory pressure and latency.",
            strengths = listOf("More capacity than the 0.6B profile", "Candidate for evidence summarization and draft analysis"),
            limitations = listOf("Higher RAM use and slower generation are expected", "RAM threshold is only a preflight guard, not a runtime guarantee"),
            deviceGuidance = "Try only after the 0.6B profile is stable. Benchmark sustained generation before making it the default.",
            jobs = setOf(ModelJob.ROUTER, ModelJob.EXTRACTOR, ModelJob.ANALYST),
        ),
        TraderModelSpec(
            id = "qwen3-4b-thinking", name = "Qwen3 4B Thinking", role = TraderModelRole.DEEP,
            publisher = "LiteRT Community · upstream model family: Qwen",
            repository = "litert-community/Qwen3-4B-Thinking-2507",
            modelPageUrl = "https://huggingface.co/litert-community/Qwen3-4B-Thinking-2507",
            sourceRevision = "f8ce479",
            fileName = "model.litertlm",
            pinnedUrl = "https://huggingface.co/litert-community/Qwen3-4B-Thinking-2507/resolve/f8ce479/model.litertlm?download=true",
            sha256 = "8a8a6a419a5570b3f4814d358fb795c0dcb6931206c7dae29480f47564c3f04d",
            sizeBytes = 2_477_192_112L, minimumFreeRamBytes = 4_300_000_000L, maxOutputTokens = 2048,
            format = "LiteRT-LM (.litertlm)", quantization = "Upstream artifact variant; verify model card for exact details",
            licenseStatus = "Review the upstream model card and license before commercial redistribution or deployment.",
            description = "A larger reasoning-oriented option for deliberate, multi-step tasks. It is an optional experiment, not the default model for everyday phone use.",
            strengths = listOf("Reasoning-oriented model profile", "Largest output budget in this curated set"),
            limitations = listOf("Largest download and highest memory pressure here", "May be impractical on phones with limited available RAM", "Long reasoning can increase latency and battery use"),
            deviceGuidance = "Do not install by default on an 8 GB device. Validate real peak memory, thermal behaviour and latency.",
            jobs = setOf(ModelJob.ANALYST, ModelJob.DEEP),
        ),
        TraderModelSpec(
            id = "gemma4-e2b-it", name = "Gemma 4 E2B IT", role = TraderModelRole.ANALYST,
            publisher = "Google · LiteRT Community artifact",
            repository = "litert-community/gemma-4-E2B-it-litert-lm",
            modelPageUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm",
            sourceRevision = "b3ca0d2f076785a8f4b2219ddbd2bdb99954eae1",
            fileName = "gemma-4-E2B-it.litertlm",
            pinnedUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/b3ca0d2f076785a8f4b2219ddbd2bdb99954eae1/gemma-4-E2B-it.litertlm?download=true",
            sha256 = "181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c",
            sizeBytes = 2_588_147_712L, minimumFreeRamBytes = 3_000_000_000L, maxOutputTokens = 1500,
            format = "LiteRT-LM (.litertlm)", quantization = "Mixed 2/4/8-bit (upstream model card)",
            licenseStatus = "Apache License 2.0 per upstream model card metadata; Gemma Prohibited Use Policy also applies.",
            description = "Google Gemma 4 instruction model in LiteRT-LM form. Listed by the official Google AI Edge LiteRT-LM overview. Upstream card reports context up to 32k and benchmarked 2048. Trader uses it text-only.",
            strengths = listOf("Official LiteRT-LM supported model", "Apache 2.0, not gated", "Upstream tool-use oriented family; Trader still validates every action"),
            limitations = listOf("2.6 GB download", "Vision and audio parts of the artifact are not wired in Trader", "Upstream benchmark numbers are not this phone performance"),
            deviceGuidance = "Analyst and router upgrade for phones with storage and RAM headroom. Run the self test after install before assigning jobs.",
            jobs = setOf(ModelJob.ROUTER, ModelJob.EXTRACTOR, ModelJob.ANALYST),
            contextTokens = 32768,
            modalities = listOf("text (Trader)", "vision/audio in artifact, not wired"),
        ),
        TraderModelSpec(
            id = "gemma4-e4b-it", name = "Gemma 4 E4B IT", role = TraderModelRole.DEEP,
            publisher = "Google · LiteRT Community artifact",
            repository = "litert-community/gemma-4-E4B-it-litert-lm",
            modelPageUrl = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm",
            sourceRevision = "2eee7ac325f20eb8c9ac1d0e972f7c84663062da",
            fileName = "gemma-4-E4B-it.litertlm",
            pinnedUrl = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/2eee7ac325f20eb8c9ac1d0e972f7c84663062da/gemma-4-E4B-it.litertlm?download=true",
            sha256 = "0b2a8980ce155fd97673d8e820b4d29d9c7d99b8fa6806f425d969b145bd52e0",
            sizeBytes = 3_659_530_240L, minimumFreeRamBytes = 4_500_000_000L, maxOutputTokens = 2048,
            format = "LiteRT-LM (.litertlm)", quantization = "Mixed precision (upstream model card)",
            licenseStatus = "Apache License 2.0 per Gemma 4 family model cards; Gemma Prohibited Use Policy also applies.",
            description = "Larger Gemma 4 instruction model in LiteRT-LM form, listed by the official Google AI Edge LiteRT-LM overview. Trader uses it text-only for deep analysis.",
            strengths = listOf("Official LiteRT-LM supported model", "Strongest local analyst candidate in this catalogue"),
            limitations = listOf("3.7 GB download and high memory pressure", "Vision and audio parts are not wired in Trader", "May be impractical on 8 GB phones"),
            deviceGuidance = "Only for phones with large free storage and RAM headroom. Self test before assigning the deep job.",
            jobs = setOf(ModelJob.ANALYST, ModelJob.DEEP),
            modalities = listOf("text (Trader)", "vision/audio in artifact, not wired"),
        )
    )

    /**
     * Candidate and research models. These are never downloadable or activatable from Trader.
     * Each states exactly what blocks it: gating, fine-tuning, missing adapter, or unverified artifact.
     */
    val candidates = listOf(
        CandidateModel(
            id = "gemma3-1b-it", name = "Gemma 3 1B IT", jobs = setOf(ModelJob.ROUTER, ModelJob.EXTRACTOR),
            availability = ModelAvailability.CANDIDATE, gated = true,
            repository = "litert-community/Gemma3-1B-IT", approxSizeBytes = 584_417_280L,
            reason = "Gated on Hugging Face: Yusuf must accept the Gemma license while signed in before any download route exists. Artifact values seen in mirrors are not yet verified from primary metadata.",
        ),
        CandidateModel(
            id = "functiongemma-270m", name = "FunctionGemma 270M", jobs = setOf(ModelJob.ROUTER),
            availability = ModelAvailability.CANDIDATE, gated = true,
            repository = "litert-community/functiongemma-270m-ft-mobile-actions", approxSizeBytes = 289_000_000L,
            reason = "Base model that needs fine-tuning for Trader tools; the published fine-tune targets Google mobile-actions tools, is gated by the Gemma license, and has 1024 token context. Not runnable for Trader routing until fine-tuned and self-tested.",
        ),
        CandidateModel(
            id = "gemma-3n-e2b", name = "Gemma 3n E2B", jobs = setOf(ModelJob.ANALYST, ModelJob.VISION, ModelJob.SPEECH),
            availability = ModelAvailability.RESEARCH, gated = false,
            repository = "litert-community (Gemma 3n family)", approxSizeBytes = 2_965_000_000L,
            reason = "Listed in the official LiteRT-LM overview, but exact artifact revision, byte size, SHA-256 and license status are not verified yet. Multimodal parts need adapters Trader does not have.",
        ),
        CandidateModel(
            id = "gemma-3n-e4b", name = "Gemma 3n E4B", jobs = setOf(ModelJob.ANALYST, ModelJob.DEEP, ModelJob.VISION, ModelJob.SPEECH),
            availability = ModelAvailability.RESEARCH, gated = false,
            repository = "litert-community (Gemma 3n family)", approxSizeBytes = 4_235_000_000L,
            reason = "Listed in the official LiteRT-LM overview, but exact artifact revision, byte size, SHA-256 and license status are not verified yet. Large download, multimodal adapters missing.",
        ),
        CandidateModel(
            id = "phi-4-mini", name = "Phi-4-mini", jobs = setOf(ModelJob.ANALYST, ModelJob.DEEP),
            availability = ModelAvailability.RESEARCH, gated = false,
            repository = "litert-community (Phi-4-mini)", approxSizeBytes = 3_906_000_000L,
            reason = "Listed in the official LiteRT-LM overview, but exact artifact revision, byte size, SHA-256, license and context are not verified yet.",
        ),
        CandidateModel(
            id = "qwen2.5-1.5b-instruct", name = "Qwen2.5 1.5B Instruct", jobs = setOf(ModelJob.EXTRACTOR, ModelJob.ANALYST),
            availability = ModelAvailability.RESEARCH, gated = false,
            repository = "litert-community/Qwen2.5-1.5B-Instruct", approxSizeBytes = 1_598_000_000L,
            reason = "Apache 2.0 and ungated, but the exact LiteRT-LM artifact file, revision, byte size and SHA-256 are not verified from primary metadata yet. Qwen3 entries already cover this size class.",
        ),
        CandidateModel(
            id = "embeddinggemma-2", name = "EmbeddingGemma 2", jobs = setOf(ModelJob.EMBEDDING),
            availability = ModelAvailability.RESEARCH, gated = false,
            repository = "litert-community (EmbeddingGemma 2)", approxSizeBytes = 485_000_000L,
            reason = "Embedding-only model. Trader has no embedding adapter or vector index yet, so it cannot run. Revisit when local retrieval is built.",
        ),
    )
    fun find(id: String): TraderModelSpec? = entries.firstOrNull { it.id == id }
    fun defaultModel(): TraderModelSpec = entries.first { it.role == TraderModelRole.FAST }
    fun isCatalogValid(): Boolean =
        entries.size == entries.map { it.id }.distinct().size &&
            entries.all { it.isValidCatalogEntry() && it.availability == ModelAvailability.RUNNABLE && !it.gated && it.jobs.isNotEmpty() } &&
            candidates.none { candidate -> entries.any { it.id == candidate.id } } &&
            candidates.all { it.availability != ModelAvailability.RUNNABLE && it.reason.isNotBlank() && it.jobs.isNotEmpty() }
}
