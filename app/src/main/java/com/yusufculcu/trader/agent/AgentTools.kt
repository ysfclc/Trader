package com.yusufculcu.trader.agent

import org.json.JSONObject

/**
 * Execution plane contract. Each runtime (Android apps, Trader browser,
 * search, SUZEK graph, frontier browser) sits behind this one supervisor
 * interface with truthful readiness. A missing capability fails closed;
 * it never silently falls back to a less safe runtime.
 */
interface AgentToolAdapter {
    val spec: AgentToolSpec

    /** Runtime that owns this tool: search, browser, android, suzek, frontier, kernel. */
    val runtimeId: String

    /** Live readiness. Null means ready; otherwise the blocker and its owner. */
    suspend fun readiness(): String? = null

    suspend fun invoke(action: AgentAction, context: ToolContext): AgentToolResult
}

data class ToolContext(
    val run: AgentRunState,
    val observation: AgentObservation?,
    val cards: List<AgentCard>,
    val nowMillis: Long
)

/**
 * The full tool catalogue. The kernel exposes at most six at a time, chosen
 * deterministically by current surface, so a small model never faces the
 * whole catalogue. Skills and method notes are not permission grants; only
 * this registry plus policy decide what may run.
 */
object AgentToolCatalogue {
    val WEB_SEARCH = AgentToolSpec(
        "web.search", "Search the public web. Returns evidence cards with source URLs.",
        mapOf("query" to "str"), AgentEffectClass.READ_ONLY, maxArgChars = 300
    )
    val BROWSER_OPEN = AgentToolSpec(
        "browser.open", "Open a public https URL in the visible Trader browser.",
        mapOf("url" to "str"), AgentEffectClass.DEVICE_ACTION, maxArgChars = 500
    )
    val BROWSER_OBSERVE = AgentToolSpec(
        "browser.observe", "Observe the current browser page as distilled elements with refs.",
        emptyMap(), AgentEffectClass.READ_ONLY
    )
    val BROWSER_CLICK = AgentToolSpec(
        "browser.click", "Tap a browser element by ref from the latest observation.",
        mapOf("ref" to "str"), AgentEffectClass.DEVICE_ACTION, maxArgChars = 64
    )
    val BROWSER_FILL = AgentToolSpec(
        "browser.fill", "Type text into a browser field by ref. Does not submit.",
        mapOf("ref" to "str", "text" to "str"), AgentEffectClass.DEVICE_ACTION, maxArgChars = 4_000
    )
    val BROWSER_CAPTURE = AgentToolSpec(
        "browser.capture", "Capture current page as an evidence card with source URL.",
        emptyMap(), AgentEffectClass.LOCAL_WRITE
    )
    val APP_OPEN = AgentToolSpec(
        "app.open", "Open an Android app by package name, visibly.",
        mapOf("package" to "str"), AgentEffectClass.DEVICE_ACTION, maxArgChars = 200
    )
    val APP_OBSERVE = AgentToolSpec(
        "app.observe", "Observe the foreground app as distilled elements with refs.",
        emptyMap(), AgentEffectClass.READ_ONLY
    )
    val APP_CLICK = AgentToolSpec(
        "app.click", "Tap an app element by ref from the latest observation.",
        mapOf("ref" to "str"), AgentEffectClass.DEVICE_ACTION, maxArgChars = 64
    )
    val APP_SET_TEXT = AgentToolSpec(
        "app.set_text", "Type text into an app field by ref. Does not send.",
        mapOf("ref" to "str", "text" to "str"), AgentEffectClass.DEVICE_ACTION, maxArgChars = 4_000
    )
    val APP_SCROLL = AgentToolSpec(
        "app.scroll", "Scroll the foreground app. direction: down or up.",
        mapOf("direction" to "str"), AgentEffectClass.DEVICE_ACTION, maxArgChars = 16
    )
    val APP_BACK = AgentToolSpec(
        "app.back", "Press Android back in the foreground app.",
        emptyMap(), AgentEffectClass.DEVICE_ACTION
    )
    val SUZEK_SEARCH = AgentToolSpec(
        "suzek.search", "Search SUZEK entities, needs, capabilities and observations.",
        mapOf("query" to "str"), AgentEffectClass.READ_ONLY, maxArgChars = 300
    )
    val SUZEK_READ = AgentToolSpec(
        "suzek.read", "Read one SUZEK record by card id from suzek.search.",
        mapOf("id" to "str"), AgentEffectClass.READ_ONLY, maxArgChars = 200
    )
    val SUZEK_PROPOSE = AgentToolSpec(
        "suzek.propose",
        "Create a typed proposal (EVIDENCE, NEED_CANDIDATE, CAPABILITY_CANDIDATE, MATCH_NOTE) citing card ids. Proposals are hypotheses, never facts, scores or outreach.",
        mapOf("kind" to "str", "title" to "str", "summary" to "str", "cardIds" to "str?"),
        AgentEffectClass.LOCAL_WRITE, maxArgChars = 2_000
    )
    val FRONTIER_PREPARE = AgentToolSpec(
        "frontier.prepare",
        "Escalate a bigger question to a frontier chat. Yusuf previews and approves the exact packet and provider first.",
        mapOf("question" to "str", "provider" to "str?"), AgentEffectClass.READ_ONLY, maxArgChars = 1_000
    )
    val ASK_YUSUF = AgentToolSpec(
        "ask.yusuf", "Stop and ask Yusuf one question.",
        mapOf("question" to "str"), AgentEffectClass.READ_ONLY, maxArgChars = 500
    )
    val FINISH = AgentToolSpec(
        "finish", "Finish with a summary citing evidence card ids.",
        mapOf("summary" to "str", "cardIds" to "str?"), AgentEffectClass.READ_ONLY, maxArgChars = 2_000
    )

    val all: List<AgentToolSpec> = listOf(
        WEB_SEARCH, BROWSER_OPEN, BROWSER_OBSERVE, BROWSER_CLICK, BROWSER_FILL, BROWSER_CAPTURE,
        APP_OPEN, APP_OBSERVE, APP_CLICK, APP_SET_TEXT, APP_SCROLL, APP_BACK,
        SUZEK_SEARCH, SUZEK_READ, SUZEK_PROPOSE, FRONTIER_PREPARE, ASK_YUSUF, FINISH
    )

    fun byId(id: String): AgentToolSpec? = all.firstOrNull { it.id == id }

    /**
     * Deterministic surface-based selection, at most six tools. Read-only
     * responsibilities never see device or commit-capable tools.
     */
    fun allowedFor(surface: AgentSurface, readOnly: Boolean = false): List<AgentToolSpec> {
        val tools = when (surface) {
            AgentSurface.NONE -> listOf(WEB_SEARCH, SUZEK_SEARCH, BROWSER_OPEN, APP_OBSERVE, FRONTIER_PREPARE, FINISH)
            AgentSurface.BROWSER -> listOf(BROWSER_OBSERVE, BROWSER_CLICK, BROWSER_FILL, BROWSER_CAPTURE, WEB_SEARCH, FINISH)
            AgentSurface.APP -> listOf(APP_OBSERVE, APP_CLICK, APP_SET_TEXT, APP_SCROLL, APP_BACK, FINISH)
            AgentSurface.SUZEK -> listOf(SUZEK_SEARCH, SUZEK_READ, SUZEK_PROPOSE, WEB_SEARCH, FRONTIER_PREPARE, FINISH)
            AgentSurface.FRONTIER -> listOf(BROWSER_OBSERVE, BROWSER_CAPTURE, SUZEK_PROPOSE, ASK_YUSUF, FINISH)
        }
        val filtered = if (readOnly) {
            tools.filter { it.effectClass == AgentEffectClass.READ_ONLY || it == BROWSER_CAPTURE }
        } else tools
        return filtered.take(6)
    }
}

/**
 * Strict structured-output parser. Malformed JSON, unknown tools, unknown
 * args, oversized values and policy-shaped violations are rejected before
 * anything can execute. The kernel allows one bounded repair attempt.
 */
object AgentActionParser {
    const val MAX_OUTPUT_CHARS = 4_000
    const val MAX_WHY_CHARS = 240

    sealed interface Result {
        data class Valid(val action: AgentAction) : Result
        data class Invalid(val reason: String) : Result
    }

    fun parse(raw: String, allowedTools: List<AgentToolSpec>): Result {
        val text = raw.trim()
        if (text.isEmpty()) return Result.Invalid("empty model output")
        if (text.length > MAX_OUTPUT_CHARS) return Result.Invalid("model output exceeds $MAX_OUTPUT_CHARS chars")
        val jsonText = extractJsonObject(text)
            ?: return Result.Invalid("no single JSON object found")
        val json = runCatching { JSONObject(jsonText) }.getOrNull()
            ?: return Result.Invalid("malformed JSON")
        val keys = json.keys().asSequence().toSet()
        val unexpected = keys - setOf("tool", "args", "why")
        if (unexpected.isNotEmpty()) return Result.Invalid("unexpected keys: ${unexpected.joinToString()}")
        val toolId = json.optString("tool").trim()
        val spec = allowedTools.firstOrNull { it.id == toolId }
            ?: return Result.Invalid("tool '$toolId' is not currently allowed")
        val argsJson = json.optJSONObject("args") ?: JSONObject()
        val args = mutableMapOf<String, String>()
        for (key in argsJson.keys()) {
            val type = spec.args[key] ?: return Result.Invalid("unknown arg '$key' for ${spec.id}")
            val value = argsJson.opt(key)
            val asText = when (value) {
                is String -> value
                is Number, is Boolean -> value.toString()
                else -> return Result.Invalid("arg '$key' must be a scalar")
            }
            if (asText.length > spec.maxArgChars) {
                return Result.Invalid("arg '$key' exceeds ${spec.maxArgChars} chars")
            }
            if (type == "int" && asText.toIntOrNull() == null) return Result.Invalid("arg '$key' must be int")
            if (type == "bool" && asText.lowercase() !in setOf("true", "false")) {
                return Result.Invalid("arg '$key' must be bool")
            }
            args[key] = asText
        }
        for ((name, type) in spec.args) {
            if (!type.endsWith("?") && args[name].isNullOrBlank()) {
                return Result.Invalid("missing required arg '$name' for ${spec.id}")
            }
        }
        val why = json.optString("why").trim().take(MAX_WHY_CHARS)
        return Result.Valid(AgentAction(toolId = toolId, args = args, why = why))
    }

    /** Accept a bare object or one fenced block; reject prose around actions. */
    private fun extractJsonObject(text: String): String? {
        val stripped = text.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        if (!stripped.startsWith("{") || !stripped.endsWith("}")) return null
        return stripped
    }

    fun argsToJson(args: Map<String, String>): String =
        JSONObject().apply { args.forEach { (k, v) -> put(k, v) } }.toString()

    fun argsFromJson(json: String): Map<String, String> {
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return emptyMap()
        return obj.keys().asSequence().associateWith { obj.optString(it) }
    }
}
