package com.yusufculcu.trader.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithTag
import com.yusufculcu.trader.data.OrganizationClaimEntity
import com.yusufculcu.trader.data.OrganizationClaimExtractionMethod
import com.yusufculcu.trader.data.OrganizationClaimState
import com.yusufculcu.trader.data.OrganizationSourceEntity
import com.yusufculcu.trader.domain.SourceClaimCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OrganizationClaimDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun extractedCandidatePrefillsExactTextAndKeepsFieldOperatorAssigned() {
        val source = OrganizationSourceEntity("source-candidate", "company-1", "MANUAL_REFERENCE",
            "Saved source", "https://evidence.example/source",
            "The company manufactures precision aluminium parts.", 10L)
        val candidate = SourceClaimCandidate(source.id, 0,
            "The company manufactures precision aluminium parts.",
            "The company manufactures precision aluminium parts.")
        var savedStatement: String? = null
        var savedExcerpt: String? = null
        var savedField: String? = null
        composeRule.setContent {
            MaterialTheme {
                OrganizationClaimDialog(
                    source = source, sources = listOf(source), candidate = candidate,
                    onDismiss = {},
                    onSave = { _, field, statement, excerpt ->
                        savedField = field; savedStatement = statement; savedExcerpt = excerpt
                        "claim-candidate"
                    },
                    onSaved = {}
                )
            }
        }
        composeRule.onNodeWithTag("company-claim-statement").assertExists().assertTextContains(candidate.statement)
        composeRule.onNodeWithTag("company-claim-excerpt").assertExists().assertTextContains(candidate.evidenceExcerpt)
        composeRule.onNodeWithTag("company-claim-field").performTextInput("Capability")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertEquals(candidate.statement, savedStatement)
            assertEquals(candidate.evidenceExcerpt, savedExcerpt)
            assertEquals("Capability", savedField)
        }
    }

    @Test
    fun editingClaimCanReassignItsEvidenceSourceBeforeSaving() {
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
        val claim = OrganizationClaimEntity(
            id = "claim-1",
            organizationId = "company-1",
            sourceId = originalSource.id,
            field = "Material",
            statement = "Uses aluminium",
            reviewState = OrganizationClaimState.SUPPORTED,
            reviewNote = "Verified",
            reviewedAt = 3L,
            createdAt = 1L,
            updatedAt = 3L,
            evidenceExcerpt = "Original evidence",
            sourceCapturedAt = 1L,
            extractionMethod = OrganizationClaimExtractionMethod.OPERATOR_ENTERED,
            extractorId = OrganizationClaimExtractionMethod.OPERATOR_EXTRACTOR_ID,
            extractorVersion = OrganizationClaimExtractionMethod.OPERATOR_EXTRACTOR_VERSION,
            extractedAt = 2L
        )
        var savedSourceId: String? = null
        var savedField: String? = null
        var savedStatement: String? = null
        var savedExcerpt: String? = null
        var saved = false

        composeRule.setContent {
            MaterialTheme {
                OrganizationClaimDialog(
                    source = originalSource,
                    sources = listOf(originalSource, correctedSource),
                    initial = claim,
                    onDismiss = {},
                    onSave = { sourceId, field, statement, evidenceExcerpt ->
                        savedSourceId = sourceId
                        savedField = field
                        savedStatement = statement
                        savedExcerpt = evidenceExcerpt
                        claim.id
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
            assertEquals("Material", savedField)
            assertEquals("Uses aluminium", savedStatement)
            assertEquals("Corrected evidence", savedExcerpt)
        }
    }
}
