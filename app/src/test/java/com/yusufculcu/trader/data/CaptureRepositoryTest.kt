package com.yusufculcu.trader.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CaptureRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun captureDiscriminatorRegistryHasNoCatchAllType() {
        assertFalse(CaptureType.ALL.contains("OTHER"))
        assertEquals(
            setOf(
                CaptureType.RESEARCH,
                CaptureType.PROBLEM_OR_GOAL,
                CaptureType.ORGANIZATION,
                CaptureType.PERSON,
                CaptureType.BUYER_REQUIREMENT,
                CaptureType.SUPPLIER_CAPABILITY,
                CaptureType.SUPPLIER_OFFER,
                CaptureType.PRODUCT,
                CaptureType.JOB_OR_ROLE,
                CaptureType.SERVICE_NEED,
                CaptureType.COMMUNICATION,
                CaptureType.TASK_OR_FOLLOW_UP
            ),
            CaptureType.ALL
        )
    }

    @Test
    fun captureStartsUnclassifiedAndDoesNotCreateCommercialRecords() = runBlocking {
        val database = newDatabase()
        try {
            val originalText = "  A catalogue page mentions aluminium housings.  \n"
            val capture = CaptureRepository(database).capture(
                CaptureDraft(
                    captureMethod = CaptureMethod.SHARED_TEXT,
                    title = "  Catalogue page  ",
                    content = originalText,
                    sourceUri = "https://supplier.example/catalogue?session=private#section",
                    sourceLabel = "Android share",
                    capturedAt = 100
                )
            )

            assertEquals("Catalogue page", capture.title)
            assertEquals(originalText, capture.content)
            assertEquals("https://supplier.example/catalogue", capture.sourceUri)
            assertEquals(CaptureTriageStatus.UNREVIEWED, capture.triageStatus)
            assertEquals(CaptureClassificationState.UNCLASSIFIED, capture.classificationState)
            assertNull(capture.suggestedType)
            assertNull(capture.suggestionReason)
            assertNull(capture.suggestionConfidence)
            assertNull(capture.confirmedType)
            assertNull(capture.promotedEntityType)
            assertNull(capture.promotedEntityId)
            assertEquals(0, database.supplierOfferDao().getAll().size)
            assertEquals(0, database.buyerRequirementDao().getAll().size)
            assertEquals(0, database.organizationDao().getAll().size)
            assertEquals(1, database.captureDao().getAll().size)
        } finally {
            database.close()
        }
    }

    @Test
    fun identicalSourceCaptureIsIdempotentAcrossEntryMethods() = runBlocking {
        val database = newDatabase()
        try {
            val repository = CaptureRepository(database)
            val first = repository.capture(
                CaptureDraft(
                    CaptureMethod.PUBLIC_DISCOVERY,
                    "Buyer request",
                    "A company is requesting precision-machined components.",
                    "https://buyer.example/request",
                    "Public search",
                    100
                )
            )
            val duplicate = repository.capture(
                CaptureDraft(
                    CaptureMethod.BROWSER_PAGE,
                    "Buyer request",
                    "A company is requesting precision-machined components.",
                    "https://buyer.example/request",
                    "Trader browser",
                    200
                )
            )

            assertEquals(first.id, duplicate.id)
            assertEquals(1, database.captureDao().getAll().size)
            assertEquals(CaptureMethod.PUBLIC_DISCOVERY, duplicate.captureMethod)
        } finally {
            database.close()
        }
    }

    @Test
    fun sharedUrlNeverPersistsCredentialBearingQueryOrFragmentText() = runBlocking {
        val database = newDatabase()
        try {
            val capture = CaptureRepository(database).capture(
                CaptureDraft(
                    captureMethod = CaptureMethod.SHARED_URL,
                    title = "Supplier catalogue",
                    content = "https://supplier.example/catalogue?access_token=secret#session=private",
                    sourceUri = "https://supplier.example/catalogue?access_token=secret#session=private",
                    capturedAt = 100
                )
            )
            assertEquals("https://supplier.example/catalogue", capture.sourceUri)
            assertEquals("https://supplier.example/catalogue", capture.content)
            assertFalse(capture.content.contains("secret"))
            assertFalse(capture.content.contains("session"))
        } finally {
            database.close()
        }
    }

    @Test
    fun capturesWithoutSourceRemainDistinctByCaptureMethod() = runBlocking {
        val database = newDatabase()
        try {
            val repository = CaptureRepository(database)
            val note = repository.capture(
                CaptureDraft(CaptureMethod.MANUAL_NOTE, "Thought", "Find manufacturers for this component.", capturedAt = 100)
            )
            val shared = repository.capture(
                CaptureDraft(CaptureMethod.SHARED_TEXT, "Thought", "Find manufacturers for this component.", capturedAt = 101)
            )

            assertNotEquals(note.id, shared.id)
            assertEquals(2, database.captureDao().getAll().size)
        } finally {
            database.close()
        }
    }

    @Test
    fun rejectsUnsupportedMethodsAndCredentialBearingSourceUrls() = runBlocking {
        val database = newDatabase()
        try {
            val repository = CaptureRepository(database)
            var methodRejected = false
            try {
                repository.capture(CaptureDraft("AUTO_OFFER", "Title", "Content"))
            } catch (_: IllegalArgumentException) {
                methodRejected = true
            }
            assertTrue(methodRejected)

            var sourceRejected = false
            try {
                repository.capture(
                    CaptureDraft(
                        CaptureMethod.SHARED_URL,
                        "Private URL",
                        "Page content",
                        "https://user:password@example.com/private?token=secret"
                    )
                )
            } catch (_: IllegalArgumentException) {
                sourceRejected = true
            }
            assertTrue(sourceRejected)
            assertTrue(database.captureDao().getAll().isEmpty())
        } finally {
            database.close()
        }
    }

    private fun newDatabase(): TraderDatabase =
        Room.inMemoryDatabaseBuilder(context, TraderDatabase::class.java)
            .allowMainThreadQueries()
            .build()
}
