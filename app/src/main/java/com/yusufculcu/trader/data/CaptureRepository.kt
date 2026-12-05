package com.yusufculcu.trader.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

object CaptureMethod {
    const val MANUAL_NOTE = "MANUAL_NOTE"
    const val SHARED_TEXT = "SHARED_TEXT"
    const val SHARED_URL = "SHARED_URL"
    const val BROWSER_PAGE = "BROWSER_PAGE"
    const val MEMO_BROWSER_SHARE = "MEMO_BROWSER_SHARE"
    const val PUBLIC_DISCOVERY = "PUBLIC_DISCOVERY"
    val ALL = setOf(MANUAL_NOTE, SHARED_TEXT, SHARED_URL, BROWSER_PAGE, MEMO_BROWSER_SHARE, PUBLIC_DISCOVERY)
}

object CaptureClassificationState {
    const val UNCLASSIFIED = "UNCLASSIFIED"
    const val SUGGESTED = "SUGGESTED"
    const val CONFIRMED = "CONFIRMED"
    const val PROMOTED = "PROMOTED"
    val ALL = setOf(UNCLASSIFIED, SUGGESTED, CONFIRMED, PROMOTED)
}

object CaptureTriageStatus {
    const val UNREVIEWED = "UNREVIEWED"
    const val REVIEWED = "REVIEWED"
    const val DISMISSED = "DISMISSED"
    val ALL = setOf(UNREVIEWED, REVIEWED, DISMISSED)
}

object CaptureType {
    const val RESEARCH = "RESEARCH"
    const val PROBLEM_OR_GOAL = "PROBLEM_OR_GOAL"
    const val ORGANIZATION = "ORGANIZATION"
    const val PERSON = "PERSON"
    const val BUYER_REQUIREMENT = "BUYER_REQUIREMENT"
    const val SUPPLIER_CAPABILITY = "SUPPLIER_CAPABILITY"
    const val SUPPLIER_OFFER = "SUPPLIER_OFFER"
    const val PRODUCT = "PRODUCT"
    const val JOB_OR_ROLE = "JOB_OR_ROLE"
    const val SERVICE_NEED = "SERVICE_NEED"
    const val COMMUNICATION = "COMMUNICATION"
    const val TASK_OR_FOLLOW_UP = "TASK_OR_FOLLOW_UP"

    val ALL = setOf(
        RESEARCH, PROBLEM_OR_GOAL, ORGANIZATION, PERSON, BUYER_REQUIREMENT,
        SUPPLIER_CAPABILITY, SUPPLIER_OFFER, PRODUCT, JOB_OR_ROLE, SERVICE_NEED,
        COMMUNICATION, TASK_OR_FOLLOW_UP
    )
}

data class CaptureDraft(
    val captureMethod: String,
    val title: String,
    val content: String,
    val sourceUri: String? = null,
    val sourceLabel: String? = null,
    val capturedAt: Long = System.currentTimeMillis(),
    val sourceTimestamp: Long? = null
)

object CaptureRules {
    const val MAX_TITLE_CHARS = 180
    const val MAX_CONTENT_CHARS = 20_000
    const val MAX_SOURCE_URI_CHARS = 2_048
    const val MAX_SOURCE_LABEL_CHARS = 120

    /**
     * Removes query and fragment data because shared URLs can contain session
     * tokens or one-time credentials. The original page content remains intact.
     */
    fun normalizeSourceUri(value: String?): String? {
        if (value.isNullOrBlank()) return null
        require(value.length <= MAX_SOURCE_URI_CHARS) { "Capture source URL is too long." }
        val uri = runCatching { URI(value.trim()) }
            .getOrElse { throw IllegalArgumentException("Capture source URL is invalid.") }
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        require(scheme == "http" || scheme == "https") { "Capture source must use HTTP or HTTPS." }
        require(!uri.host.isNullOrBlank() && uri.rawUserInfo == null) { "Capture source URL must have a public host and no embedded credentials." }
        val safe = uri.toASCIIString().substringBefore('?').substringBefore('#')
        require(safe.isNotBlank() && safe.length <= MAX_SOURCE_URI_CHARS) { "Capture source URL is invalid." }
        return safe
    }

    fun isSafeSourceUri(value: String?): Boolean =
        runCatching { normalizeSourceUri(value) == value }.getOrDefault(false)

    internal fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
}

/**
 * Neutral capture storage. Creating a capture never creates or classifies a
 * Problem, Organization, BuyerRequirement, SupplierOffer or Product.
 */
class CaptureRepository(private val database: TraderDatabase) {
    fun observeInbox(): Flow<List<CaptureEntity>> = database.captureDao().observeInbox()
    fun observeAll(): Flow<List<CaptureEntity>> = database.captureDao().observeAll()
    suspend fun getById(id: String): CaptureEntity? = database.captureDao().getById(id)

    /**
     * Confirms one operator-selected type. This changes classification only;
     * it never creates a company, product, requirement or supplier offer.
     */
    suspend fun confirmClassification(captureId: String, type: String): CaptureEntity = database.withTransaction {
        require(type in CaptureType.ALL) { "Choose one supported capture type." }
        val existing = database.captureDao().getById(captureId)
            ?: throw IllegalArgumentException("This capture no longer exists.")
        require(existing.triageStatus != CaptureTriageStatus.DISMISSED) {
            "Reopen this capture before classifying it."
        }
        require(existing.classificationState != CaptureClassificationState.PROMOTED) {
            "A promoted capture cannot be reclassified."
        }
        require(existing.classificationState != CaptureClassificationState.CONFIRMED) {
            "Reopen this capture before changing its confirmed type."
        }
        val now = maxOf(System.currentTimeMillis(), existing.updatedAt + 1L)
        val updated = existing.copy(
            triageStatus = CaptureTriageStatus.REVIEWED,
            classificationState = CaptureClassificationState.CONFIRMED,
            suggestedType = null,
            suggestionReason = null,
            suggestionConfidence = null,
            confirmedType = type,
            reviewedAt = now,
            updatedAt = now
        )
        database.captureDao().update(updated)
        updated
    }

    suspend fun dismiss(captureId: String): Boolean = database.withTransaction {
        val existing = database.captureDao().getById(captureId) ?: return@withTransaction false
        if (existing.classificationState == CaptureClassificationState.PROMOTED) {
            throw IllegalArgumentException("A promoted capture cannot be dismissed.")
        }
        val now = maxOf(System.currentTimeMillis(), existing.updatedAt + 1L)
        database.captureDao().update(
            existing.copy(
                triageStatus = CaptureTriageStatus.DISMISSED,
                classificationState = CaptureClassificationState.UNCLASSIFIED,
                suggestedType = null,
                suggestionReason = null,
                suggestionConfidence = null,
                confirmedType = null,
                promotedEntityType = null,
                promotedEntityId = null,
                reviewedAt = now,
                updatedAt = now
            )
        )
        true
    }

    suspend fun reopen(captureId: String): Boolean = database.withTransaction {
        val existing = database.captureDao().getById(captureId) ?: return@withTransaction false
        if (existing.classificationState == CaptureClassificationState.PROMOTED) {
            throw IllegalArgumentException("A promoted capture cannot be reopened.")
        }
        val now = maxOf(System.currentTimeMillis(), existing.updatedAt + 1L)
        database.captureDao().update(
            existing.copy(
                triageStatus = CaptureTriageStatus.UNREVIEWED,
                classificationState = CaptureClassificationState.UNCLASSIFIED,
                suggestedType = null,
                suggestionReason = null,
                suggestionConfidence = null,
                confirmedType = null,
                promotedEntityType = null,
                promotedEntityId = null,
                reviewedAt = null,
                updatedAt = now
            )
        )
        true
    }

    suspend fun capture(draft: CaptureDraft): CaptureEntity = database.withTransaction {
        val method = draft.captureMethod.trim().uppercase(Locale.ROOT)
        require(method in CaptureMethod.ALL) { "Unsupported capture method." }
        val title = draft.title.trim().replace(Regex("\\s+"), " ")
        require(title.isNotBlank() && title.length <= CaptureRules.MAX_TITLE_CHARS) {
            "Capture title must contain 1–${CaptureRules.MAX_TITLE_CHARS} characters."
        }
        val sourceUri = CaptureRules.normalizeSourceUri(draft.sourceUri)
        val content = if (method == CaptureMethod.SHARED_URL) {
            require(sourceUri != null) { "A shared URL must include a valid source URL." }
            sourceUri
        } else draft.content
        require(content.isNotBlank() && content.length <= CaptureRules.MAX_CONTENT_CHARS) {
            "Capture content must contain 1–${CaptureRules.MAX_CONTENT_CHARS} characters."
        }
        val sourceLabel = draft.sourceLabel?.trim()?.also {
            require(it.length <= CaptureRules.MAX_SOURCE_LABEL_CHARS) { "Capture source label is too long." }
        }?.ifBlank { null }
        require(draft.capturedAt >= 0) { "Capture timestamp is invalid." }
        require(draft.sourceTimestamp == null || draft.sourceTimestamp >= 0) { "Source timestamp is invalid." }

        val contentHash = CaptureRules.sha256(content)
        val dedupeScope = sourceUri?.let { "source:$it" } ?: "method:$method"
        val dedupeKey = CaptureRules.sha256("$dedupeScope\n$title\n$content")
        database.captureDao().findByDedupeKey(dedupeKey)?.let { return@withTransaction it }

        val row = CaptureEntity(
            id = UUID.randomUUID().toString(),
            captureMethod = method,
            title = title,
            content = content,
            sourceUri = sourceUri,
            sourceLabel = sourceLabel,
            capturedAt = draft.capturedAt,
            sourceTimestamp = draft.sourceTimestamp,
            contentHash = contentHash,
            dedupeKey = dedupeKey,
            triageStatus = CaptureTriageStatus.UNREVIEWED,
            classificationState = CaptureClassificationState.UNCLASSIFIED,
            suggestedType = null,
            suggestionReason = null,
            suggestionConfidence = null,
            confirmedType = null,
            promotedEntityType = null,
            promotedEntityId = null,
            reviewedAt = null,
            updatedAt = draft.capturedAt
        )
        database.captureDao().insert(row)
        row
    }
}
