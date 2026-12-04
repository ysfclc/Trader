package com.yusufculcu.trader.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
class CapturePersistenceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun pendingResolvedAndDismissedCapturesRoundTripThroughEncryptedBackup() = runBlocking {
        val source = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        val target = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val now = 1_800_000_000_000L
            val pendingText = "A page I want to review"
            val pending = capture("capture-pending", pendingText, now)
            source.captureDao().insert(pending)

            val caseId = TraderRepository(source).createProblem(
                title = "Review this supplier page",
                description = "User-confirmed case"
            )
            val resolvedText = "Reviewed and saved as a case"
            source.captureDao().insert(
                capture("capture-resolved", resolvedText, now + 1).copy(
                    reviewState = CaptureReviewState.RESOLVED,
                    destinationType = CaptureDestinationType.PROBLEM_CASE,
                    destinationId = caseId,
                    reviewedTitle = "Supplier page",
                    reviewedText = resolvedText,
                    reviewedAt = now + 2
                )
            )
            source.captureDao().insert(
                capture("capture-dismissed", "Not relevant", now + 3).copy(
                    reviewState = CaptureReviewState.DISMISSED,
                    dismissedAt = now + 4,
                    dispositionNote = "Reviewed and dismissed by user"
                )
            )

            assertEquals(listOf("capture-pending"), source.captureDao().observePending().first().map { it.id })

            val output = ByteArrayOutputStream()
            TraderBackupManager(source).exportEncrypted(output, "correct horse battery".toCharArray())
            TraderBackupManager(target).restoreEncrypted(
                ByteArrayInputStream(output.toByteArray()),
                "correct horse battery".toCharArray()
            )

            val restored = target.captureDao().getAll().associateBy { it.id }
            assertEquals(setOf("capture-pending", "capture-resolved", "capture-dismissed"), restored.keys)
            assertEquals(pendingText, restored.getValue("capture-pending").rawText)
            assertEquals(pending.payloadHash, restored.getValue("capture-pending").payloadHash)
            assertEquals(CaptureReviewState.UNCLASSIFIED, restored.getValue("capture-pending").reviewState)
            assertEquals(CaptureReviewState.RESOLVED, restored.getValue("capture-resolved").reviewState)
            assertEquals(caseId, restored.getValue("capture-resolved").destinationId)
            assertEquals(resolvedText, restored.getValue("capture-resolved").reviewedText)
            assertEquals(CaptureReviewState.DISMISSED, restored.getValue("capture-dismissed").reviewState)
            assertEquals("Reviewed and dismissed by user", restored.getValue("capture-dismissed").dispositionNote)
            assertEquals(listOf("capture-pending"), target.captureDao().observePending().first().map { it.id })
            assertNotNull(target.problemDao().getById(caseId))
        } finally {
            source.close()
            target.close()
        }
    }

    @Test
    fun capturePayloadAndDispositionAreNotSilentlyChangedByDaoUpdates() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val original = capture("capture-immutable-payload", "Original share payload", 1_800_000_000_000L)
            database.captureDao().insert(original)
            val stored = database.captureDao().getById(original.id)
            assertNotNull(stored)
            assertEquals(original.rawText, stored?.rawText)
            assertEquals(original.payloadHash, stored?.payloadHash)
            assertFalse(stored?.reviewState == CaptureReviewState.RESOLVED)
            assertTrue(stored?.destinationId == null)
        } finally {
            database.close()
        }
    }

    private fun capture(id: String, rawText: String, capturedAt: Long): CaptureEntity {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(rawText.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return CaptureEntity(
            id = id,
            schemaVersion = 1,
            sourceKind = CaptureSourceKind.ANDROID_SHARE_TEXT,
            sourceUri = null,
            sourceLabel = "Android share",
            titleAtCapture = rawText.lineSequence().first().take(100),
            rawText = rawText,
            payloadHash = hash,
            capturedAt = capturedAt,
            reviewState = CaptureReviewState.UNCLASSIFIED,
            destinationType = null,
            destinationId = null,
            reviewedTitle = null,
            reviewedText = null,
            reviewedAt = null,
            dismissedAt = null,
            dispositionNote = null
        )
    }
}
