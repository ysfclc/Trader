package com.yusufculcu.trader.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.yusufculcu.trader.data.OrganizationPersonEntity
import com.yusufculcu.trader.data.OrganizationPersonFactEntity
import com.yusufculcu.trader.data.OrganizationPersonFactExtractionMethod
import com.yusufculcu.trader.data.OrganizationPersonFactState
import com.yusufculcu.trader.data.OrganizationSourceEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OrganizationPersonFactDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun editingFactCanReassignItsSourceAndRefreshTheGroundedExcerpt() {
        val person = OrganizationPersonEntity(
            id = "person-1",
            organizationId = "company-1",
            fullName = "Ada Example",
            role = "Procurement Manager",
            email = null,
            phone = null,
            profileUrl = null,
            notes = null,
            createdAt = 1L,
            updatedAt = 1L
        )
        val originalSource = OrganizationSourceEntity(
            id = "source-original",
            organizationId = "company-1",
            sourceKind = "MANUAL_REFERENCE",
            title = "Original source",
            url = "https://evidence.example/original",
            excerpt = "Original evidence",
            capturedAt = 1L
        )
        val correctedSource = OrganizationSourceEntity(
            id = "source-corrected",
            organizationId = "company-1",
            sourceKind = "MANUAL_REFERENCE",
            title = "Corrected source",
            url = "https://evidence.example/corrected",
            excerpt = "Corrected evidence",
            capturedAt = 2L
        )
        val fact = OrganizationPersonFactEntity(
            id = "fact-1",
            organizationId = "company-1",
            personId = person.id,
            sourceId = originalSource.id,
            field = "Responsibilities",
            statement = "Handles procurement",
            reviewState = OrganizationPersonFactState.SUPPORTED,
            reviewNote = "Reviewed",
            reviewedAt = 3L,
            createdAt = 1L,
            updatedAt = 3L,
            evidenceExcerpt = "Original evidence",
            sourceCapturedAt = 1L,
            extractionMethod = OrganizationPersonFactExtractionMethod.OPERATOR_ENTERED,
            extractorId = OrganizationPersonFactExtractionMethod.OPERATOR_EXTRACTOR_ID,
            extractorVersion = OrganizationPersonFactExtractionMethod.OPERATOR_EXTRACTOR_VERSION,
            extractedAt = 2L
        )
        var savedSourceId: String? = null
        var savedField: String? = null
        var savedStatement: String? = null
        var savedExcerpt: String? = null
        var saved = false

        composeRule.setContent {
            MaterialTheme {
                OrganizationPersonFactDialog(
                    person = person,
                    source = originalSource,
                    sources = listOf(originalSource, correctedSource),
                    initial = fact,
                    onDismiss = {},
                    onSave = { sourceId, field, statement, excerpt ->
                        savedSourceId = sourceId
                        savedField = field
                        savedStatement = statement
                        savedExcerpt = excerpt
                        fact.id
                    },
                    onSaved = { saved = true }
                )
            }
        }

        composeRule.onNodeWithText("Source: Original source").performClick()
        composeRule.onNodeWithText("Corrected source").performClick()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        composeRule.runOnIdle {
            assertTrue(saved)
            assertEquals(correctedSource.id, savedSourceId)
            assertEquals("Responsibilities", savedField)
            assertEquals("Handles procurement", savedStatement)
            assertEquals("Corrected evidence", savedExcerpt)
        }
    }
}
