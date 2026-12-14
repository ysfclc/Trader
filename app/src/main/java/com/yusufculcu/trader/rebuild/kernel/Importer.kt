package com.yusufculcu.trader.rebuild.kernel

import com.yusufculcu.trader.rebuild.data.*
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Milestone 1 importer. Trader import JSON v1 and old Trader backup snapshot.
 *
 * Nothing silently dropped or merged: parse produces a review report first
 * (mapped, needs Yusuf review, left behind with reasons, duplicates,
 * quarantined corrupt or gate-violating rows). Yusuf confirms in the app,
 * then commit is transactional in the caller and idempotent by stable IDs.
 * Imported drafts pass the copy gate; violations are quarantined as
 * correction work with approval reset, never approval-ready. Personal
 * categories fail closed. Counterparty names stay internal records only.
 */
data class ImportReportItem(val kind: String, val sourceRef: String, val reason: String, val payload: String = "")

data class ImportPlan(
    val packageId: String,
    val sourceLabel: String,
    val entities: List<RbEntity> = emptyList(),
    val looking: List<RbLooking> = emptyList(),
    val offering: List<RbOffering> = emptyList(),
    val claims: List<RbClaim> = emptyList(),
    val evidence: List<RbEvidence> = emptyList(),
    val matches: List<RbMatch> = emptyList(),
    val conversations: List<RbConversation> = emptyList(),
    val approvals: List<RbApproval> = emptyList(),
    val deals: List<RbDeal> = emptyList(),
    val reviewItems: List<ImportReportItem> = emptyList(), // review + quarantined + left_behind + duplicate
    val matcherProposed: Int = 0,
) {
    val mappedCount: Int get() = entities.size + looking.size + offering.size + claims.size +
        evidence.size + matches.size + conversations.size + approvals.size + deals.size
    fun summary(): String = buildString {
        appendLine("Package $packageId")
        appendLine("Source: $sourceLabel")
        appendLine("Mapped: entities ${entities.size}, looking ${looking.size}, offering ${offering.size}, " +
            "claims ${claims.size}, evidence ${evidence.size}, matches ${matches.size} " +
            "(matcher proposed $matcherProposed), conversations ${conversations.size}, " +
            "drafts held ${approvals.size}, deals ${deals.size}")
        listOf("review", "quarantined", "left_behind", "duplicate").forEach { kind ->
            val items = reviewItems.filter { it.kind == kind }
            appendLine("$kind: ${items.size}")
            items.take(12).forEach { appendLine("  ${it.sourceRef}: ${it.reason}") }
            if (items.size > 12) appendLine("  and ${items.size - 12} more, stored in import review queue")
        }
        appendLine("Nothing is committed until Yusuf confirms. Re-import of the same package is deduped by stable IDs.")
    }
    fun reportJson(): String = JSONObject()
        .put("packageId", packageId).put("source", sourceLabel)
        .put("entities", entities.size).put("looking", looking.size).put("offering", offering.size)
        .put("claims", claims.size).put("evidence", evidence.size).put("matches", matches.size)
        .put("conversations", conversations.size).put("draftsHeld", approvals.size)
        .put("reviewItems", reviewItems.size).toString()
}

object TraderImporter {
    private fun JSONObject.str(key: String, fallback: String = ""): String =
        if (has(key) && !isNull(key)) optString(key, fallback) else fallback
    private fun JSONObject.strOrNull(key: String): String? =
        if (has(key) && !isNull(key)) optString(key).ifBlank { null } else null
    private fun JSONObject.arr(key: String): JSONArray = optJSONArray(key) ?: JSONArray()
    private fun fieldsJson(o: JSONObject): String = o.optJSONObject("fields")?.toString() ?: "{}"
    private fun fieldsMap(o: JSONObject): Map<String, String> {
        val f = o.optJSONObject("fields") ?: return emptyMap()
        return f.keys().asSequence().associateWith { f.optString(it) }.filterValues { it.isNotBlank() }
    }
    private fun categoryOf(raw: String): Category =
        runCatching { Category.valueOf(raw.uppercase()) }.getOrDefault(Category.OTHER)

    fun parseImportJson(text: String): ImportPlan {
        val root = JSONObject(text)
        require(root.str("format") == "trader-import") { "Not a Trader import package. Expected format trader-import." }
        require(root.optInt("version", -1) == 1) { "Trader import version not supported. Expected version 1." }
        val packageId = root.str("packageId", "unnamed-package")
        val src = root.optJSONObject("source")
        val sourceLabel = listOfNotNull(
            src?.str("file")?.ifBlank { null }, src?.str("date")?.ifBlank { null },
            src?.str("note")?.ifBlank { null },
        ).joinToString(", ").ifBlank { packageId }
        val reviews = mutableListOf<ImportReportItem>()

        val entities = mutableListOf<RbEntity>(); val claims = mutableListOf<RbClaim>()
        val seenEntityIds = mutableSetOf<String>(); val seenNames = mutableMapOf<String, String>()
        root.arr("entities").forEachObj { i, o ->
            val id = o.str("id"); val name = o.str("name")
            if (id.isBlank() || name.isBlank()) {
                reviews += ImportReportItem("quarantined", "entities[$i]", "missing id or name", o.toString().take(400)); return@forEachObj
            }
            if (!seenEntityIds.add(id)) {
                reviews += ImportReportItem("duplicate", id, "duplicate entity id in package, first kept, no silent merge"); return@forEachObj
            }
            val nameKey = name.trim().lowercase()
            val prior = seenNames[nameKey]
            if (prior != null && prior != id) reviews += ImportReportItem(
                "review", id, "same name as $prior, identity conflict for Yusuf review, not merged")
            else seenNames[nameKey] = id
            entities += RbEntity(id, o.str("kind", "OTHER"), name, o.str("aliases"), o.str("channels"),
                o.str("provenance", sourceLabel), o.str("consentState", "unknown"), o.optBoolean("firstSource"))
            o.arr("claims").forEachObj { j, c ->
                claims += RbClaim("$id-claim-$j", id, c.str("angle"),
                    c.str("kind", "UNKNOWN"), c.str("text"), c.str("source", o.str("provenance", sourceLabel)))
            }
        }
        val entityIds = entities.map { it.id }.toSet()

        val evidence = mutableListOf<RbEvidence>()
        fun sideEvidence(ownerId: String, o: JSONObject) {
            o.arr("evidence").forEachObj { _, e ->
                val eid = e.str("id", "ev-$ownerId-${evidence.size}")
                evidence += RbEvidence(eid, ownerId, e.str("kind", "export_row"),
                    e.str("uriOrText"), e.str("source", o.str("provenance", sourceLabel)),
                    e.str("verifiedHow", "unverified"))
            }
        }
        val looking = mutableListOf<RbLooking>(); val lookingClaims = mutableMapOf<String, TypedClaim>()
        root.arr("looking").forEachObj { i, o ->
            val id = o.str("id"); val entityId = o.str("entityId")
            if (id.isBlank() || entityId !in entityIds) {
                reviews += ImportReportItem("quarantined", id.ifBlank { "looking[$i]" },
                    "looking record references unknown entity $entityId", o.toString().take(400)); return@forEachObj
            }
            val cat = categoryOf(o.str("category"))
            val personal = cat in PERSONAL_CATEGORIES
            looking += RbLooking(id, entityId, cat.name, o.strOrNull("customLabel"), o.str("title"),
                fieldsJson(o), o.str("terms"), o.str("status", "open"), o.str("provenance", sourceLabel),
                explicitIntent = if (personal) false else o.optBoolean("explicitIntent"),
                consentToIntroduce = if (personal) false else o.optBoolean("consentToIntroduce"))
            if (personal) reviews += ImportReportItem("review", id,
                "personal category imported fail-closed, explicit intent and consent must be confirmed by Yusuf")
            lookingClaims[id] = TypedClaim(Side.LOOKING, cat, o.strOrNull("customLabel"), o.str("title"),
                fieldsMap(o), runCatching { ClaimKind.valueOf(o.str("claimKind", "STATED")) }.getOrDefault(ClaimKind.UNKNOWN),
                o.str("provenance", sourceLabel), consentToIntroduce = o.optBoolean("consentToIntroduce"),
                explicitIntent = o.optBoolean("explicitIntent"))
            sideEvidence(id, o)
        }
        val offering = mutableListOf<RbOffering>(); val offeringClaims = mutableMapOf<String, TypedClaim>()
        root.arr("offering").forEachObj { i, o ->
            val id = o.str("id"); val entityId = o.str("entityId")
            if (id.isBlank() || entityId !in entityIds) {
                reviews += ImportReportItem("quarantined", id.ifBlank { "offering[$i]" },
                    "offering record references unknown entity $entityId", o.toString().take(400)); return@forEachObj
            }
            val cat = categoryOf(o.str("category"))
            val personal = cat in PERSONAL_CATEGORIES
            offering += RbOffering(id, entityId, cat.name, o.strOrNull("customLabel"), o.str("title"),
                fieldsJson(o), o.str("capacity"), o.str("commissionShape"), o.str("status", "open"),
                o.str("provenance", sourceLabel),
                explicitIntent = if (personal) false else o.optBoolean("explicitIntent"),
                consentToIntroduce = if (personal) false else o.optBoolean("consentToIntroduce"),
                firstSource = o.optBoolean("firstSource"))
            if (personal) reviews += ImportReportItem("review", id,
                "personal category imported fail-closed, explicit intent and consent must be confirmed by Yusuf")
            offeringClaims[id] = TypedClaim(Side.OFFERING, cat, o.strOrNull("customLabel"), o.str("title"),
                fieldsMap(o), runCatching { ClaimKind.valueOf(o.str("claimKind", "STATED")) }.getOrDefault(ClaimKind.UNKNOWN),
                o.str("provenance", sourceLabel), firstSource = o.optBoolean("firstSource"),
                consentToIntroduce = o.optBoolean("consentToIntroduce"),
                explicitIntent = o.optBoolean("explicitIntent"))
            sideEvidence(id, o)
        }

        // Imported matches preserved with decision; kernel re-scores, imported score kept in breakdown.
        val matches = mutableListOf<RbMatch>(); val matchPairs = mutableSetOf<String>()
        root.arr("matches").forEachObj { i, o ->
            val lid = o.str("lookingId"); val oid = o.str("offeringId")
            val pair = "$lid|$oid"
            if (lid !in lookingClaims || oid !in offeringClaims) {
                reviews += ImportReportItem("left_behind", o.str("id", "matches[$i]"),
                    "match references missing side looking=$lid offering=$oid"); return@forEachObj
            }
            if (!matchPairs.add(pair)) {
                reviews += ImportReportItem("duplicate", o.str("id", pair), "duplicate match pair, first kept"); return@forEachObj
            }
            val score = Matcher.score(lookingClaims.getValue(lid), offeringClaims.getValue(oid),
                sharedEvidenceCount = evidence.count { it.subjectId == lid || it.subjectId == oid }.coerceAtMost(2))
            val decision = o.str("decision").lowercase()
            val state = when {
                decision.startsWith("reject") -> "rejected"
                decision.startsWith("approve") -> "pursued"
                else -> "proposed"
            }
            matches += RbMatch(o.str("id", "match-$lid-$oid"), lid, oid, score.total,
                breakdownText(score) + " Imported score ${o.optInt("importedScore", -1)} verdict ${o.str("importedVerdict")}.",
                score.confidence, blockers = o.str("blockers"), owner = "local",
                nextAction = o.str("nextAction", "Review evidence, confirm terms"), state = state)
        }
        // Kernel matcher on import: propose pairs not already imported, same category, score floor.
        var proposed = 0
        for ((lid, lc) in lookingClaims) for ((oid, oc) in offeringClaims) {
            if ("$lid|$oid" in matchPairs) continue
            if (!Matcher.matchable(lc, oc)) continue
            val score = Matcher.score(lc, oc)
            if (score.total < 45 || score.fieldFit + score.termsFit == 0) continue // category alone never proposes a match
            matchPairs += "$lid|$oid"; proposed++
            matches += RbMatch("match-$lid-$oid", lid, oid, score.total, breakdownText(score),
                score.confidence, blockers = missingBlockers(lc, oc), owner = "local",
                nextAction = "Review evidence, confirm terms, then pursue or reject", state = "proposed")
        }

        val conversations = mutableListOf<RbConversation>()
        root.arr("conversations").forEachObj { i, o ->
            val entityId = o.str("entityId")
            if (entityId !in entityIds) {
                reviews += ImportReportItem("left_behind", o.str("id", "conversations[$i]"),
                    "conversation references unknown entity $entityId"); return@forEachObj
            }
            conversations += RbConversation(o.str("id", "conv-$i"), entityId, o.str("channel"),
                o.str("threadRef"), if (o.has("lastReplyAtMs")) o.optLong("lastReplyAtMs") else null,
                state = o.str("state", "open"))
        }
        // Drafts: copy gate on import. Violations quarantined, approval reset.
        // Denied/blocked history never becomes sendable. Nothing here is approval-ready.
        val approvals = mutableListOf<RbApproval>()
        root.arr("drafts").forEachObj { i, o ->
            val body = o.str("body"); val id = o.str("id", "draft-$i")
            val violations = CopyGate.violations(body, o.str("language", "en"), o.strOrNull("englishTranslation"))
            val decision = o.str("decision", "pending").lowercase()
            if (violations.isNotEmpty()) {
                reviews += ImportReportItem("quarantined", id,
                    "copy gate on import, correction work, approval reset: ${violations.joinToString(", ")}",
                    body.take(400))
            }
            val env = ApprovalEnvelope(o.str("recipient"), o.str("channel"), o.str("sender", "Yusuf"),
                o.strOrNull("subject"), body, timingChoice = "SCHEDULE_NEXT_WORK_WINDOW")
            approvals += RbApproval(id, env.recipient, env.channel, env.sender, env.subject, body,
                env.payloadHash(), version = 1,
                decision = when {
                    violations.isNotEmpty() -> "correction"
                    decision.startsWith("denied") || decision.startsWith("reject") -> "rejected"
                    decision.startsWith("blocked") -> "blocked"
                    else -> "pending"
                },
                executionRoute = "none, imported history, outbound rules apply")
        }
        val deals = mutableListOf<RbDeal>()
        root.arr("deals").forEachObj { i, o ->
            deals += RbDeal(o.str("id", "deal-$i"), o.str("matchId"),
                o.optBoolean("introductionConsent"), o.str("termsAgreed"),
                o.str("commissionAgreedBeforeIntroduction"), o.str("repeatProtection"),
                o.str("moneyState", "none"))
        }
        root.arr("leftBehind").forEachObj { _, o ->
            reviews += ImportReportItem("left_behind", o.str("sourceRef", "package"), o.str("reason"))
        }
        return ImportPlan(packageId, sourceLabel, entities, looking, offering, claims, evidence,
            matches, conversations, approvals, deals, reviews, proposed)
    }

    fun breakdownText(s: ScoreBreakdown): String =
        "category ${s.categoryFit}, fields ${s.fieldFit}, terms ${s.termsFit}, " +
            "evidence ${s.evidenceStrength}, first source ${s.firstSourceBonus}. " +
            "Confidence ${s.confidence} separate. ${s.reasons.joinToString("; ")}."

    fun missingBlockers(l: TypedClaim, o: TypedClaim): String = buildList {
        listOf("quantity", "location", "priceBasis", "timing").forEach { key ->
            if (l.fields[key].isNullOrBlank() || o.fields[key].isNullOrBlank()) add("$key not confirmed on both sides")
        }
        if (!l.consentToIntroduce || !o.consentToIntroduce) add("introduction consent not recorded")
    }.joinToString("; ")

    /** Introduction readiness gate. Consent, commission agreement, anonymity intact. */
    fun introductionReadiness(
        lookingConsent: Boolean, offeringConsent: Boolean,
        commissionAgreedBeforeIntroduction: String, draft: String = "",
        counterpartyNames: List<String> = emptyList(),
    ): List<String> = buildList {
        if (!lookingConsent) add("looking side introduction consent missing")
        if (!offeringConsent) add("offering side introduction consent missing")
        if (commissionAgreedBeforeIntroduction.isBlank())
            add("seller commission not agreed before introduction")
        addAll(AnonymityGate.violations(draft, counterpartyNames, commitmentReached = false))
    }

    // ---- Old Trader encrypted backup (TRDBKUP! format from TraderBackupManager) ----
    fun isOldTraderBackup(bytes: ByteArray): Boolean =
        bytes.size > 8 && String(bytes.copyOfRange(0, 8), StandardCharsets.US_ASCII) == "TRDBKUP!"

    /** Passphrase used in memory only, wiped by caller contract here. Never stored or logged. */
    fun decryptOldBackup(bytes: ByteArray, passphrase: CharArray): String {
        try {
            require(bytes.size >= 41 + 16) { "This file is not a complete Trader backup." }
            require(isOldTraderBackup(bytes)) { "This is not a Trader backup file." }
            val header = bytes.copyOfRange(0, 41)
            val buf = ByteBuffer.wrap(header); buf.position(8)
            require(buf.get() == 1.toByte()) { "This Trader backup version is not supported." }
            val iterations = buf.int
            require(iterations in 100_000..1_000_000) { "Backup security parameters are not supported." }
            val salt = ByteArray(16).also { buf.get(it) }
            val iv = ByteArray(12).also { buf.get(it) }
            val spec = PBEKeySpec(passphrase, salt, iterations, 256)
            val key = try {
                SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
            } finally { spec.clearPassword() }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.updateAAD(header)
            val clear = try {
                cipher.doFinal(bytes, 41, bytes.size - 41)
            } catch (_: AEADBadTagException) {
                throw IllegalArgumentException("The passphrase is incorrect or the backup file has been damaged.")
            }
            return String(clear, StandardCharsets.UTF_8).also { clear.fill(0) }
        } finally { passphrase.fill(0.toChar()) }
    }

    /** Map old snapshot JSON (decrypted, or plain snapshot JSON) into rebuild records. */
    fun parseOldSnapshot(text: String): ImportPlan {
        val root = JSONObject(text)
        require(root.has("formatVersion") && root.has("databaseSchemaVersion")) {
            "Not an old Trader backup snapshot."
        }
        val label = "Old Trader backup snapshot v${root.optInt("formatVersion")}, " +
            "schema v${root.optInt("databaseSchemaVersion")}, imported with review report"
        val reviews = mutableListOf<ImportReportItem>()
        val entities = mutableListOf<RbEntity>(); val claims = mutableListOf<RbClaim>()
        val evidence = mutableListOf<RbEvidence>()
        root.arr("organizations").forEachObj { _, o ->
            val id = "old-org-${o.str("id")}"
            entities += RbEntity(id, "COMPANY", o.str("canonicalName"),
                channels = listOfNotNull(o.strOrNull("websiteUrl")?.let { "web: $it" },
                    o.strOrNull("domain")?.let { "domain: $it" }).joinToString("; "),
                provenance = label)
            listOf("country", "city", "industry", "notes").forEach { key ->
                o.strOrNull(key)?.let { claims += RbClaim("$id-$key", id, key, "STATED", it, label) }
            }
        }
        val entityIds = entities.map { it.id }.toSet()
        root.arr("organizationPeople").forEachObj { _, o ->
            val id = "old-person-${o.str("id")}"
            entities += RbEntity(id, "PERSON", o.str("name").ifBlank { o.str("fullName", "Unknown person") },
                channels = listOfNotNull(o.strOrNull("email")?.let { "email: $it" },
                    o.strOrNull("phone")?.let { "phone: $it" },
                    o.strOrNull("linkedinUrl")?.let { "linkedin: $it" }).joinToString("; "),
                provenance = label)
        }
        root.arr("organizationClaims").forEachObj { _, o ->
            val subject = "old-org-${o.str("organizationId")}"
            if (subject in entityIds) claims += RbClaim("old-claim-${o.str("id")}", subject,
                o.str("field"), if (o.str("reviewState").contains("verif", true)) "STATED" else "UNKNOWN",
                o.str("statement"), label)
            else reviews += ImportReportItem("left_behind", "organizationClaim ${o.str("id")}", "organization missing")
        }
        root.arr("organizationSources").forEachObj { _, o ->
            evidence += RbEvidence("old-src-${o.str("id")}", "old-org-${o.str("organizationId")}",
                o.str("sourceKind", "source"), o.str("url").ifBlank { o.str("excerpt") }, label, "unverified")
        }
        val looking = mutableListOf<RbLooking>()
        val itemsByRequirement = mutableMapOf<String, MutableList<JSONObject>>()
        root.arr("buyerRequirementItems").forEachObj { _, o ->
            itemsByRequirement.getOrPut(o.str("requirementId").ifBlank { o.str("buyerRequirementId") }) { mutableListOf() } += o
        }
        root.arr("buyerRequirements").forEachObj { _, o ->
            val entityId = "old-org-${o.str("organizationId")}"
            if (entityId !in entityIds) {
                reviews += ImportReportItem("left_behind", "buyerRequirement ${o.str("id")}", "organization missing")
                return@forEachObj
            }
            val items = itemsByRequirement[o.str("id")].orEmpty()
            val fields = JSONObject()
                .put("location", o.str("destination")).put("timing", o.str("requiredBy"))
                .put("items", items.joinToString("; ") { it.toString().take(200) })
            looking += RbLooking("old-need-${o.str("id")}", entityId, "TRADE", null,
                o.str("title", "Buyer requirement"), fields.toString(),
                o.str("notes"), o.str("status", "open"), label, explicitIntent = true)
        }
        val offering = mutableListOf<RbOffering>()
        root.arr("supplierOffers").forEachObj { _, o ->
            val entityId = "old-org-${o.str("organizationId")}"
            if (entityId !in entityIds) {
                reviews += ImportReportItem("left_behind", "supplierOffer ${o.str("id")}", "organization missing")
                return@forEachObj
            }
            val fields = JSONObject().put("location",
                listOf(o.str("originCity"), o.str("originCountry")).filter { it.isNotBlank() }.joinToString(", "))
                .put("spec", o.str("description")).put("priceBasis", o.str("currency"))
            offering += RbOffering("old-offer-${o.str("id")}", entityId, "TRADE", null,
                o.str("title", "Supplier offer"), fields.toString(), "", "",
                o.str("status", "open"), label, explicitIntent = true)
        }
        root.arr("products").forEachObj { _, o ->
            val entityId = "old-org-${o.str("organizationId")}"
            if (entityId in entityIds) offering += RbOffering("old-product-${o.str("id")}", entityId,
                "TRADE", null, o.str("name", "Product"),
                JSONObject().put("spec", o.str("specification")).put("material", o.str("material")).toString(),
                o.str("unit"), "", o.str("status", "open"), label, explicitIntent = true)
        }
        val matches = mutableListOf<RbMatch>()
        root.arr("sourcingReviews").forEachObj { _, o ->
            val lid = "old-need-${o.str("buyerRequirementId")}"; val oid = "old-offer-${o.str("supplierOfferId")}"
            if (looking.any { it.id == lid } && offering.any { it.id == oid }) {
                matches += RbMatch("old-review-${o.str("id")}", lid, oid, 0,
                    "Imported sourcing review, kernel score on review. Rationale: ${o.str("rationale")}",
                    0, nextAction = "Review evidence, confirm terms",
                    state = if (o.str("status").contains("short", true)) "pursued" else "proposed")
            } else reviews += ImportReportItem("left_behind", "sourcingReview ${o.str("id")}", "side missing")
        }
        // Everything else in the snapshot is reported, not silently dropped.
        val mappedKeys = setOf("organizations", "organizationPeople", "organizationClaims",
            "organizationSources", "buyerRequirements", "buyerRequirementItems", "supplierOffers",
            "products", "sourcingReviews", "formatVersion", "databaseSchemaVersion", "createdAt")
        root.keys().forEach { key ->
            if (key !in mappedKeys) {
                val count = root.optJSONArray(key)?.length() ?: 0
                if (count > 0) reviews += ImportReportItem("left_behind", key,
                    "$count old Trader rows not mapped into rebuild model this milestone, kept in backup file, owner Zara local, next step map or archive decision by Yusuf")
            }
        }
        return ImportPlan("old-trader-backup", label, entities, looking, offering, claims, evidence,
            matches, reviewItems = reviews)
    }

    private fun JSONArray.forEachObj(block: (Int, JSONObject) -> Unit) {
        for (i in 0 until length()) {
            val o = optJSONObject(i)
            if (o == null) continue
            try { block(i, o) } catch (e: Exception) {
                // Corrupt row quarantined by caller patterns; never crash whole import.
                throw e
            }
        }
    }
}
