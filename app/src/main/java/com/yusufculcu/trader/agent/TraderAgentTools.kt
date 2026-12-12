package com.yusufculcu.trader.agent

import android.content.Context
import com.yusufculcu.trader.data.SuzekObservationDraft
import com.yusufculcu.trader.data.SuzekRepository
import com.yusufculcu.trader.data.TraderDatabase
import com.yusufculcu.trader.discovery.DuckDuckGoHtmlSearch
import com.yusufculcu.trader.discovery.PublicSearchRequest
import java.util.UUID

/**
 * Real adapters behind the Runtime Supervisor contract. Each declares its
 * runtime and truthful readiness; missing capability fails closed with a
 * named owner. No adapter invents facts, scores, commission, identity
 * reveals or outreach.
 */
class TraderAgentTools(
    private val context: Context,
    private val database: TraderDatabase,
    private val suzekRepository: SuzekRepository,
    private val search: DuckDuckGoHtmlSearch = DuckDuckGoHtmlSearch(),
    private val withheldNames: suspend (AgentRunState) -> Map<String, String> = { emptyMap() },
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGen: () -> String = { UUID.randomUUID().toString() }
) {
    fun adapters(): Map<String, AgentToolAdapter> = listOf(
        webSearch(), browserOpen(), browserObserve(), browserClick(), browserFill(), browserCapture(),
        appOpen(), appObserve(), appClick(), appSetText(), appScroll(), appBack(),
        suzekSearch(), suzekRead(), suzekPropose(), frontierPrepare()
    ).associateBy { it.spec.id }

    private fun adapter(
        spec: AgentToolSpec,
        runtimeId: String,
        readiness: suspend () -> String? = { null },
        invoke: suspend (AgentAction, ToolContext) -> AgentToolResult
    ): AgentToolAdapter = object : AgentToolAdapter {
        override val spec = spec
        override val runtimeId = runtimeId
        override suspend fun readiness(): String? = readiness()
        override suspend fun invoke(action: AgentAction, context: ToolContext) = invoke(action, context)
    }

    private fun webSearch() = adapter(AgentToolCatalogue.WEB_SEARCH, "search") { action, _ ->
        val query = action.arg("query")
        val response = search.search(PublicSearchRequest(query = query, limit = 6))
        val cards = response.results.map { result ->
            AgentCard(
                id = "card:" + ApprovalEnvelope.sha256Hex(result.url).take(12),
                kind = "SEARCH_RESULT",
                title = result.title.take(140),
                summary = result.snippet.take(320),
                sourceUrl = result.url,
                provenance = "DuckDuckGo public search, retrieved ${result.retrievedAt}",
                claimClass = AgentCard.CLAIM_STATED,
                createdAt = clock()
            )
        }
        AgentToolResult(
            ok = true,
            summary = "Search '$query' returned ${cards.size} evidence cards. Snippets are source claims, not verified facts.",
            cards = cards,
            verifiedBy = "Search adapter response with ${cards.size} sourced results"
        )
    }

    private fun browserOpen() = adapter(
        AgentToolCatalogue.BROWSER_OPEN, "browser",
        readiness = { BrowserController.readiness() }
    ) { action, _ -> BrowserController.open(action.arg("url")) }

    private fun browserObserve() = adapter(
        AgentToolCatalogue.BROWSER_OBSERVE, "browser",
        readiness = { BrowserController.readiness() }
    ) { _, _ ->
        val observation = BrowserController.observe()
            ?: return@adapter AgentToolResult.failure("Browser page could not be observed.")
        AgentToolResult(
            ok = true,
            summary = "Observed ${observation.title} at ${observation.location.take(120)} " +
                "(${observation.elements.size} elements, gen ${observation.generation})",
            observation = observation,
            surface = AgentSurface.BROWSER,
            verifiedBy = "Distilled DOM observation gen=${observation.generation}"
        )
    }

    private fun browserClick() = adapter(
        AgentToolCatalogue.BROWSER_CLICK, "browser",
        readiness = { BrowserController.readiness() }
    ) { action, _ -> BrowserController.click(action.arg("ref")) }

    private fun browserFill() = adapter(
        AgentToolCatalogue.BROWSER_FILL, "browser",
        readiness = { BrowserController.readiness() }
    ) { action, _ -> BrowserController.fill(action.arg("ref"), action.arg("text")) }

    private fun browserCapture() = adapter(
        AgentToolCatalogue.BROWSER_CAPTURE, "browser",
        readiness = { BrowserController.readiness() }
    ) { _, _ -> BrowserController.capture() }

    private fun appOpen() = adapter(AgentToolCatalogue.APP_OPEN, "android") { action, _ ->
        AccessibilityBridge.openApp(context, action.arg("package"))
    }

    private fun appObserve() = adapter(
        AgentToolCatalogue.APP_OBSERVE, "android",
        readiness = { AccessibilityBridge.readiness(context) }
    ) { _, _ ->
        val observation = AccessibilityBridge.observe(context)
            ?: return@adapter AgentToolResult.failure("Foreground app could not be observed.")
        if (!AgentPolicy.packageAllowed(observation.location, context.packageName)) {
            return@adapter AgentToolResult.blocked(
                "Foreground package ${observation.location} is not allowed for agent control.",
                "Trust plane package policy"
            )
        }
        AgentToolResult(
            ok = true,
            summary = "Observed ${observation.title} (${observation.location}), " +
                "${observation.elements.size} elements, gen ${observation.generation}",
            observation = observation,
            surface = AgentSurface.APP,
            verifiedBy = "Distilled accessibility observation gen=${observation.generation}"
        )
    }

    private fun appClick() = adapter(
        AgentToolCatalogue.APP_CLICK, "android",
        readiness = { AccessibilityBridge.readiness(context) }
    ) { action, _ -> AccessibilityBridge.click(context, action.arg("ref")) }

    private fun appSetText() = adapter(
        AgentToolCatalogue.APP_SET_TEXT, "android",
        readiness = { AccessibilityBridge.readiness(context) }
    ) { action, _ -> AccessibilityBridge.setText(context, action.arg("ref"), action.arg("text")) }

    private fun appScroll() = adapter(
        AgentToolCatalogue.APP_SCROLL, "android",
        readiness = { AccessibilityBridge.readiness(context) }
    ) { action, _ -> AccessibilityBridge.scroll(context, action.arg("direction")) }

    private fun appBack() = adapter(
        AgentToolCatalogue.APP_BACK, "android",
        readiness = { AccessibilityBridge.readiness(context) }
    ) { _, _ -> AccessibilityBridge.back(context) }

    private fun suzekSearch() = adapter(AgentToolCatalogue.SUZEK_SEARCH, "suzek") { action, _ ->
        val result = suzekRepository.search(action.arg("query"))
        val cards = buildList {
            result.entities.take(4).forEach { entity ->
                add(
                    AgentCard(
                        id = "suzek:entity:${entity.id}", kind = "SUZEK_ENTITY",
                        title = entity.displayName,
                        summary = "${entity.entityType} ${entity.sourcePosition} " +
                            "score ${entity.qualificationScore.toInt()} ${entity.category.orEmpty()} ${entity.geographyLabel.orEmpty()}",
                        provenance = "SUZEK graph entity",
                        claimClass = AgentCard.CLAIM_STATED, createdAt = clock()
                    )
                )
            }
            result.needs.take(3).forEach { need ->
                add(
                    AgentCard(
                        id = "suzek:need:${need.id}", kind = "SUZEK_NEED",
                        title = need.title,
                        summary = "${need.domain} looking for: ${need.desiredOutcome.ifBlank { need.originalWording }}",
                        provenance = "SUZEK graph need, owner ${need.ownerEntityId}",
                        claimClass = AgentCard.CLAIM_STATED, createdAt = clock()
                    )
                )
            }
            result.capabilities.take(3).forEach { capability ->
                add(
                    AgentCard(
                        id = "suzek:capability:${capability.id}", kind = "SUZEK_CAPABILITY",
                        title = capability.title,
                        summary = "${capability.domain} offering: ${capability.originalWording} ${capability.capacityText.orEmpty()}",
                        provenance = "SUZEK graph capability, provider ${capability.providerEntityId}",
                        claimClass = AgentCard.CLAIM_STATED, createdAt = clock()
                    )
                )
            }
            result.observations.take(2).forEach { observation ->
                add(
                    AgentCard(
                        id = "suzek:observation:${observation.id}", kind = "SUZEK_OBSERVATION",
                        title = observation.title,
                        summary = observation.excerpt.take(320),
                        sourceUrl = observation.url,
                        provenance = "SUZEK observation from ${observation.sourceInstanceId}",
                        claimClass = AgentCard.CLAIM_STATED, createdAt = clock()
                    )
                )
            }
        }
        AgentToolResult(
            ok = true,
            summary = "SUZEK search found ${cards.size} records. First source first; unknown stays unknown.",
            cards = cards,
            surface = AgentSurface.SUZEK,
            verifiedBy = "SUZEK repository search read-back"
        )
    }

    private fun suzekRead() = adapter(AgentToolCatalogue.SUZEK_READ, "suzek") { action, _ ->
        val id = action.arg("id")
        val card = when {
            id.startsWith("suzek:entity:") -> database.suzekEntityDao()
                .getById(id.removePrefix("suzek:entity:"))?.let { entity ->
                    AgentCard(
                        id = id, kind = "SUZEK_ENTITY", title = entity.displayName,
                        summary = "${entity.entityType}, position ${entity.sourcePosition} " +
                            "(${entity.sourcePositionReason.orEmpty()}), category ${entity.category.orEmpty()}, " +
                            "geography ${entity.geographyLabel.orEmpty()}, next ${entity.nextAction.orEmpty()}",
                        provenance = "SUZEK graph entity inspector",
                        claimClass = AgentCard.CLAIM_STATED, createdAt = clock()
                    )
                }
            id.startsWith("suzek:need:") -> database.suzekNeedDao()
                .getById(id.removePrefix("suzek:need:"))?.let { need ->
                    AgentCard(
                        id = id, kind = "SUZEK_NEED", title = need.title,
                        summary = "${need.domain} status ${need.status}; outcome ${need.desiredOutcome}; " +
                            "constraints ${need.constraintsJson.take(200)}; urgency ${need.urgency.orEmpty()}",
                        provenance = "SUZEK graph need",
                        claimClass = AgentCard.CLAIM_STATED, createdAt = clock()
                    )
                }
            id.startsWith("suzek:capability:") -> database.suzekCapabilityDao()
                .getById(id.removePrefix("suzek:capability:"))?.let { capability ->
                    AgentCard(
                        id = id, kind = "SUZEK_CAPABILITY", title = capability.title,
                        summary = "${capability.domain} status ${capability.status}; capacity " +
                            "${capability.capacityText.orEmpty()}; availability ${capability.availabilityText.orEmpty()}",
                        provenance = "SUZEK graph capability",
                        claimClass = AgentCard.CLAIM_STATED, createdAt = clock()
                    )
                }
            id.startsWith("suzek:observation:") -> database.suzekObservationDao()
                .getById(id.removePrefix("suzek:observation:"))?.let { observation ->
                    AgentCard(
                        id = id, kind = "SUZEK_OBSERVATION", title = observation.title,
                        summary = observation.excerpt.take(340),
                        sourceUrl = observation.url,
                        provenance = "SUZEK observation ${observation.sourceInstanceId}",
                        claimClass = AgentCard.CLAIM_STATED, createdAt = clock()
                    )
                }
            else -> null
        }
        if (card == null) {
            AgentToolResult.failure("SUZEK record $id not found. Search first; do not invent ids.")
        } else {
            AgentToolResult(
                ok = true, summary = "Read ${card.id}: ${card.title}",
                cards = listOf(card), surface = AgentSurface.SUZEK,
                verifiedBy = "SUZEK DAO read-back for $id"
            )
        }
    }

    private fun suzekPropose() = adapter(AgentToolCatalogue.SUZEK_PROPOSE, "suzek") { action, toolContext ->
        val kind = action.arg("kind").uppercase()
        if (kind !in setOf("EVIDENCE", "NEED_CANDIDATE", "CAPABILITY_CANDIDATE", "MATCH_NOTE")) {
            return@adapter AgentToolResult.failure("Unknown proposal kind '$kind'.")
        }
        val cited = action.arg("cardIds").split(",").map { it.trim() }.filter { it.isNotBlank() }
        val known = toolContext.cards.map { it.id }.toSet()
        val unknown = cited.filter { it !in known && !it.startsWith("suzek:") }
        if (unknown.isNotEmpty()) {
            return@adapter AgentToolResult.failure("Proposal cites unknown cards: ${unknown.joinToString()}")
        }
        val title = AgentPolicy.redactSecrets(action.arg("title")).take(200)
        val summary = AgentPolicy.redactSecrets(action.arg("summary")).take(2_000)
        val observation = suzekRepository.recordObservation(
            SuzekObservationDraft(
                sourceInstanceId = "agent-proposal",
                externalItemId = "run:${toolContext.run.id}:${idGen()}",
                title = "[$kind] $title",
                rawContent = summary + "\nCited cards: " + cited.joinToString(", "),
                excerpt = summary.take(500),
                parserVersion = "local-agent-1",
                captureRunId = toolContext.run.id,
                accessBasis = "Local agent proposal from cited evidence cards; hypothesis until Yusuf reviews.",
                actorKind = "AGENT",
                actorId = "trader-local-agent"
            )
        )
        val readBack = database.suzekObservationDao().getById(observation.id)
        AgentToolResult(
            ok = readBack != null,
            summary = "Proposal recorded as SUZEK observation ${observation.id} ($kind). " +
                "It is a hypothesis, not a fact, score, commission or outreach.",
            cards = listOf(
                AgentCard(
                    id = "suzek:observation:${observation.id}", kind = "SUZEK_PROPOSAL",
                    title = title, summary = summary.take(320),
                    provenance = "Local agent proposal, run ${toolContext.run.id.take(8)}",
                    claimClass = AgentCard.CLAIM_INFERRED, createdAt = clock()
                )
            ),
            surface = AgentSurface.SUZEK,
            verifiedBy = if (readBack != null) "SUZEK observation read-back ${observation.id}" else null
        )
    }

    /**
     * Frontier escalation execution, after exact packet approval: open the
     * provider in the Trader browser, paste the approved packet, verify exact
     * composer equality. Sending is Yusuf's own action in the browser; the
     * reply is captured later as untrusted evidence. Never auto-resends.
     */
    private fun frontierPrepare() = adapter(
        AgentToolCatalogue.FRONTIER_PREPARE, "frontier",
        readiness = { BrowserController.readiness() }
    ) { action, toolContext ->
        val packet = FrontierPacketBuilder.build(
            goal = toolContext.run.goal,
            question = action.arg("question"),
            providerId = action.arg("provider"),
            cards = toolContext.cards,
            withheld = withheldNames(toolContext.run)
        )
        val provider = FrontierProviders.byId(packet.providerId)!!
        val currentHost = runCatching { java.net.URI(BrowserController.currentUrl()).host }.getOrNull()
        if (currentHost != provider.host) {
            val opened = BrowserController.open(provider.url)
            if (!opened.ok) return@adapter opened
        }
        val filled = BrowserController.fillComposer(packet.render())
        if (!filled.ok) return@adapter filled
        AgentToolResult(
            ok = true,
            summary = "Frontier packet pasted into ${provider.label} and composer equality verified. " +
                "Login and sending are Yusuf actions; nothing was submitted.",
            observation = filled.observation,
            surface = AgentSurface.FRONTIER,
            verifiedBy = filled.verifiedBy
        )
    }
}
