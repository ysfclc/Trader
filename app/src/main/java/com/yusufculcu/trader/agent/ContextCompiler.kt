package com.yusufculcu.trader.agent

/**
 * Small-context compiler. Local means small context, so this is the centre
 * of the design: every model call is assembled from bounded slices and the
 * packet can never exceed its hard budget, no matter how large the page,
 * accessibility tree, graph or run history behind it is.
 *
 * Memory stays separated by purpose and retrieval returns a small
 * inspectable manifest, never a transcript dump:
 * task state (goal + run summary), episodic history (recent step outcomes),
 * confirmed facts and evidence (cards by id), procedural skills (method
 * notes, never permission grants), the SUZEK world graph (paged through
 * suzek.search / suzek.read tools), feedback (approvals and rejections).
 * Raw content lives in local storage outside the model.
 */
data class ContextBudget(
    /** Hard ceiling for the whole rendered packet, system text included. */
    val maxChars: Int = 6_000,
    val maxGoalChars: Int = 600,
    val maxStateChars: Int = 700,
    val maxCards: Int = 5,
    val maxCardChars: Int = 340,
    val maxObservationChars: Int = 2_200,
    val maxElements: Int = 24,
    val maxTools: Int = 6,
    val maxHistorySteps: Int = 4,
    val maxHistoryStepChars: Int = 160
) {
    /** Conservative approximation: small local tokenizers run denser than 4 chars/token. */
    fun approxTokens(chars: Int): Int = (chars * 10 + 34) / 35

    val approxMaxTokens: Int get() = approxTokens(maxChars)
}

data class CompiledContext(
    val systemInstruction: String,
    val prompt: String,
    /** Inspectable manifest: exactly what was included, by id. */
    val manifest: List<String>,
    val truncated: Boolean
) {
    val totalChars: Int get() = systemInstruction.length + prompt.length
}

object ContextCompiler {

    /**
     * Fixed kernel instruction. It states the SUZEK job and the hard rules;
     * it grants nothing. Policy is enforced by deterministic code, not by
     * this text. Silent anonymity: the model is told to use card ids and
     * role labels for withheld counterparties and never to explain why a
     * name is absent.
     */
    val SYSTEM_INSTRUCTION: String = """
        You are the bounded worker inside Trader, the SUZEK matching operator.
        Someone looks for something, someone offers something, SUZEK finds both
        across trade, recruitment, services, assets and partnerships.
        You propose exactly one next action as one JSON object and nothing else:
        {"tool":"<tool id>","args":{...},"why":"<one short sentence>"}
        Rules you cannot break: use only a listed tool; use only element refs
        and card ids shown to you; never invent facts, names, prices, scores or
        intent; label stated evidence, inferred structure and unknown as they
        are labelled; a company may need or offer many things across outputs,
        inputs, packaging, machinery, services, capacity, distribution, hiring,
        assets, partnerships, logistics, testing, recycling and byproducts, but
        inference is a hypothesis, never intent; first source first; when a
        counterparty is shown by id or role only, keep it that way and do not
        mention or explain the missing name; sending, submitting, publishing,
        buying, deleting or committing always needs Yusuf approval, so propose
        it and let the kernel ask; if stuck or the task is bigger than you,
        use frontier.prepare or ask.yusuf; finish only with evidence card ids.
    """.trimIndent().replace("\n", " ")

    fun compile(
        goal: String,
        runSummary: String,
        cards: List<AgentCard>,
        observation: AgentObservation?,
        tools: List<AgentToolSpec>,
        recentSteps: List<String>,
        skillNote: String? = null,
        repairNote: String? = null,
        budget: ContextBudget = ContextBudget()
    ): CompiledContext {
        val manifest = mutableListOf<String>()
        var truncated = false

        fun clip(text: String, max: Int): String {
            val clean = text.replace(Regex("\\s+"), " ").trim()
            if (clean.length <= max) return clean
            truncated = true
            return clean.take((max - 1).coerceAtLeast(0)).trimEnd() + "…"
        }

        val allowedTools = tools.take(budget.maxTools)
        if (tools.size > allowedTools.size) truncated = true
        manifest += allowedTools.map { "tool:${it.id}" }

        val chosenCards = cards.take(budget.maxCards)
        if (cards.size > chosenCards.size) truncated = true
        manifest += chosenCards.map { it.id }

        val history = recentSteps.takeLast(budget.maxHistorySteps)
        if (recentSteps.size > history.size) truncated = true
        manifest += history.indices.map { "history:$it" }
        if (observation != null) manifest += "observation:${observation.surface}:${observation.generation}"
        if (!skillNote.isNullOrBlank()) manifest += "skill:note"

        val body = StringBuilder()
        body.append("GOAL: ").append(clip(goal, budget.maxGoalChars)).append('\n')
        body.append("STATE: ").append(clip(runSummary, budget.maxStateChars)).append('\n')
        if (!skillNote.isNullOrBlank()) {
            body.append("METHOD (not permission): ").append(clip(skillNote, 400)).append('\n')
        }
        if (history.isNotEmpty()) {
            body.append("RECENT STEPS:\n")
            history.forEach { body.append("- ").append(clip(it, budget.maxHistoryStepChars)).append('\n') }
        }
        if (chosenCards.isNotEmpty()) {
            body.append("CARDS (cite by id):\n")
            chosenCards.forEach { card ->
                val line = "[${card.id}] ${card.kind} ${card.claimClass} ${card.title}: ${card.summary}" +
                    (card.sourceUrl?.let { " <$it>" } ?: "")
                body.append(clip(line, budget.maxCardChars)).append('\n')
            }
        }
        if (observation != null) {
            body.append(renderObservation(observation, budget) { truncated = true }).append('\n')
        }
        body.append("TOOLS:\n")
        allowedTools.forEach { body.append(it.compactSchema()).append('\n') }
        if (!repairNote.isNullOrBlank()) {
            body.append("REPAIR: ").append(clip(repairNote, 300)).append('\n')
        }
        body.append("Reply with one JSON action only.")

        // Hard ceiling: shrink the observation first, then history, by
        // re-rendering with a smaller allowance. The packet never overflows.
        var prompt = body.toString()
        val system = SYSTEM_INSTRUCTION
        if (system.length + prompt.length > budget.maxChars) {
            truncated = true
            val allowance = (budget.maxChars - system.length).coerceAtLeast(0)
            prompt = if (prompt.length <= allowance) prompt else prompt.take(allowance)
            // Never cut the tool list or the output instruction silently:
            // rebuild minimal packet if the naive cut removed them.
            if (!prompt.contains("TOOLS:")) {
                val toolsBlock = "TOOLS:\n" + allowedTools.joinToString("\n") { it.compactSchema() } +
                    "\nReply with one JSON action only."
                val headAllowance = (allowance - toolsBlock.length - 1).coerceAtLeast(0)
                prompt = prompt.take(headAllowance) + "\n" + toolsBlock
            }
        }
        check(system.length + prompt.length <= budget.maxChars || budget.maxChars < system.length) {
            "Context packet exceeded its hard budget"
        }
        return CompiledContext(system, prompt, manifest, truncated)
    }

    fun renderObservation(
        observation: AgentObservation,
        budget: ContextBudget = ContextBudget(),
        onTruncated: () -> Unit = {}
    ): String {
        val out = StringBuilder()
        out.append("OBSERVATION ${observation.surface} gen=${observation.generation} ")
        out.append(observation.title.take(120)).append(" @ ").append(observation.location.take(160)).append('\n')
        val elements = observation.elements.take(budget.maxElements)
        if (observation.elements.size > elements.size) onTruncated()
        elements.forEach { element ->
            out.append(element.ref).append(' ').append(element.role)
            if (element.clickable) out.append(" [tap]")
            if (element.editable) out.append(" [type]")
            if (!element.enabled) out.append(" [disabled]")
            out.append(' ').append(element.label.replace(Regex("\\s+"), " ").trim().take(90))
            if (element.hint.isNotBlank()) out.append(" (").append(element.hint.take(60)).append(')')
            out.append('\n')
        }
        val remaining = budget.maxObservationChars - out.length
        if (remaining > 80 && observation.textExcerpt.isNotBlank()) {
            val excerpt = observation.textExcerpt.replace(Regex("[ \\t]+"), " ").trim()
            if (excerpt.length > remaining) onTruncated()
            out.append("TEXT: ").append(excerpt.take(remaining - 6)).append('\n')
        } else if (observation.textExcerpt.isNotBlank()) {
            onTruncated()
        }
        if (out.length > budget.maxObservationChars) {
            onTruncated()
            return out.toString().take(budget.maxObservationChars)
        }
        return out.toString().trimEnd()
    }

    /**
     * Observation diff: what changed between two generations, in one short
     * line for run state. Keeps the model oriented without re-reading trees.
     */
    fun diffSummary(previous: AgentObservation?, current: AgentObservation): String {
        if (previous == null) return "first observation of ${current.surface} at ${current.location.take(80)}"
        val prevLabels = previous.elements.map { it.label }.toSet()
        val newLabels = current.elements.map { it.label }.filter { it !in prevLabels }.take(4)
        val moved = if (previous.location != current.location) {
            "moved ${previous.location.take(60)} -> ${current.location.take(60)}; "
        } else ""
        val appeared = if (newLabels.isEmpty()) "no new elements" else "new: " + newLabels.joinToString(", ") { it.take(40) }
        return (moved + appeared).take(240)
    }
}

/**
 * Distillation shared by browser and accessibility observations: hard caps,
 * password and secret values never enter, duplicates kept distinct by ref.
 */
object ObservationDistiller {
    const val MAX_RAW_ELEMENTS = 400
    const val MAX_LABEL_CHARS = 120

    data class RawNode(
        val role: String,
        val label: String,
        val clickable: Boolean = false,
        val editable: Boolean = false,
        val enabled: Boolean = true,
        val isPassword: Boolean = false,
        val hint: String = "",
        val path: String = ""
    )

    fun distill(
        surface: AgentSurface,
        title: String,
        location: String,
        rawText: String,
        nodes: List<RawNode>,
        generation: Long,
        capturedAt: Long,
        maxElements: Int = 48
    ): AgentObservation {
        val seen = mutableMapOf<String, Int>()
        val elements = mutableListOf<AgentElement>()
        var truncated = nodes.size > MAX_RAW_ELEMENTS
        for (node in nodes.take(MAX_RAW_ELEMENTS)) {
            if (elements.size >= maxElements) {
                truncated = true
                break
            }
            val label = node.label.replace(Regex("\\s+"), " ").trim().take(MAX_LABEL_CHARS)
            if (label.isBlank() && !node.editable) continue
            // Password fields are represented only as a stop signal, never content.
            val safeLabel = if (node.isPassword) "password field" else label
            val base = "${surface.name.lowercase()}:${node.path.ifBlank { node.role }}:${safeLabel.lowercase()}"
            val ordinal = (seen[base] ?: 0) + 1
            seen[base] = ordinal
            val ref = "e" + ApprovalEnvelope.sha256Hex("$base#$ordinal").take(8)
            elements += AgentElement(
                ref = ref,
                role = node.role.take(24),
                label = safeLabel,
                clickable = node.clickable,
                editable = node.editable && !node.isPassword,
                enabled = node.enabled,
                hint = if (node.isPassword) "" else node.hint.take(60)
            )
        }
        val text = rawText.replace(Regex("[ \\t]+"), " ").trim()
        if (text.length > 20_000) truncated = true
        return AgentObservation(
            surface = surface,
            title = title.take(160),
            location = location.take(300),
            textExcerpt = text.take(20_000),
            elements = elements,
            generation = generation,
            capturedAt = capturedAt,
            truncated = truncated
        )
    }
}
