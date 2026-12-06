package com.yusufculcu.trader.ui

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.junit4.createComposeRule
import com.yusufculcu.trader.TraderApplication
import com.yusufculcu.trader.data.OrganizationDraft
import com.yusufculcu.trader.data.OrganizationSourceDraft
import com.yusufculcu.trader.data.OrganizationSourceKind
import com.yusufculcu.trader.data.BuyerRequirementState
import com.yusufculcu.trader.data.SourcingReviewStatus
import com.yusufculcu.trader.ui.theme.TraderTheme
import com.yusufculcu.trader.viewmodel.TraderViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowTrace
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TraderApplication::class)
class SourcingVerticalSliceUiSmokeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun scrollUntilVisible(containerTag: String, targetTag: String, towardEnd: Boolean = true, maxSwipes: Int = 10) {
        for (attempt in 0 until maxSwipes) {
            if (runCatching { composeRule.onNodeWithTag(targetTag).assertIsDisplayed() }.isSuccess) return
            composeRule.onNodeWithTag(containerTag).performTouchInput { if (towardEnd) swipeUp() else swipeDown() }
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithTag(targetTag).assertIsDisplayed()
    }

    private fun awaitTag(tag: String) {
        val found = runCatching {
            composeRule.waitUntil(10_000) {
                runCatching {
                    composeRule.onNodeWithTag(tag).fetchSemanticsNode()
                    true
                }.getOrDefault(false)
            }
        }.isSuccess
        val tree = if (found) "" else runCatching { composeRule.onRoot().printToString() }.getOrDefault("Semantics tree unavailable")
        assertTrue("Expected Compose test tag '$tag' to become available. Current semantics tree:\n$tree", found)
    }

    private fun awaitClickableText(text: String) {
        val found = runCatching {
            composeRule.waitUntil(10_000) {
                runCatching {
                    composeRule.onNode(hasClickAction() and hasText(text, substring = true)).fetchSemanticsNode()
                    true
                }.getOrDefault(false)
            }
        }.isSuccess
        val tree = if (found) "" else runCatching { composeRule.onRoot().printToString() }.getOrDefault("Semantics tree unavailable")
        assertTrue("Expected clickable Compose text '$text' to become available. Current semantics tree:\n$tree", found)
    }

    private fun awaitText(text: String) {
        val found = runCatching {
            composeRule.waitUntil(10_000) {
                runCatching {
                    composeRule.onNodeWithText(text).fetchSemanticsNode()
                    true
                }.getOrDefault(false)
            }
        }.isSuccess
        val tree = if (found) "" else runCatching { composeRule.onRoot().printToString() }.getOrDefault("Semantics tree unavailable")
        assertTrue("Expected Compose text '$text' to become available. Current semantics tree:\n$tree", found)
    }

    @After
    fun clearSharedTestDatabase() {
        val application = RuntimeEnvironment.getApplication() as TraderApplication
        runBlocking(Dispatchers.IO) { application.database.clearAllTables() }
    }

    @Test
    fun operatorCanCreateRequirementOfferAndReachShortlistThroughRealAppNavigation() {
        // Robolectric retains every ended Trace section in an unbounded history queue.
        // Compose emits frequent trace sections during this long UI flow; disable app tracing
        // for this test so its behavior is tested without exhausting the test JVM heap.
        ShadowTrace::class.java
            .getDeclaredMethod("setAppTracingAllowed", Boolean::class.javaPrimitiveType!!)
            .apply { isAccessible = true }
            .invoke(null, false)
        val application = RuntimeEnvironment.getApplication() as TraderApplication
        val seeded = runBlocking(Dispatchers.IO) {
            application.database.clearAllTables()
            val organizations = application.organizationRepository
            val supplier = organizations.createOrganization(
                OrganizationDraft(
                    canonicalName = "Supplier Co",
                    websiteUrl = "https://supplier.example",
                    country = "Poland",
                    industry = "Industrial machining"
                )
            )
            val source = organizations.addSource(
                supplier.id,
                OrganizationSourceDraft(
                    sourceKind = OrganizationSourceKind.MANUAL_REFERENCE,
                    title = "Supplier specification sheet",
                    url = "https://supplier.example/specification",
                    excerpt = "Published supplier product specification."
                )
            )
            val buyer = organizations.createOrganization(
                OrganizationDraft(
                    canonicalName = "Buyer Co",
                    websiteUrl = "https://buyer.example",
                    country = "Germany",
                    industry = "Industrial equipment"
                )
            )
            buyer to (supplier to source)
        }
        val buyer = seeded.first
        val supplier = seeded.second.first
        val supplierSource = seeded.second.second
        val viewModel = TraderViewModel(application.repository, application.captureRepository)

        composeRule.setContent {
            TraderTheme {
                TraderApp(viewModel = viewModel)
            }
        }

        // Real bottom navigation -> Companies workspace -> buyer dossier.
        composeRule.onNodeWithTag("tab-pipeline").performClick()
        composeRule.onNodeWithTag("pipeline-companies").performClick()
        awaitClickableText("Buyer Co")
        // Scroll the owning LazyColumn, then resolve the row again after recomposition.
        // Scrolling the row itself can invalidate its semantics node during the action.
        composeRule.onNodeWithTag("companies-list")
            .performScrollToNode(hasText("Buyer Co", substring = true))
        composeRule.onNode(hasClickAction() and hasText("Buyer Co", substring = true))
            .performClick()
        awaitTag("buyer-add-requirement")

        // Create a buyer requirement and a structured requirement line item.
        scrollUntilVisible("buyer-dossier-scroll", "buyer-add-requirement")
        composeRule.onNodeWithTag("buyer-add-requirement").performClick()
        composeRule.onNodeWithText("Requirement title").performTextInput("Milling tooling request")
        composeRule.onNodeWithText("Description / context").performTextInput("Need a source-backed supplier option.")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()
        awaitTag("buyer-add-line-item")

        scrollUntilVisible("buyer-dossier-scroll", "buyer-add-line-item")
        composeRule.onNodeWithTag("buyer-add-line-item").performClick()
        composeRule.onNodeWithText("Product or service").performTextInput("Steel plate")
        composeRule.onNodeWithText("Specification / tolerance").performTextInput("S355, 10 mm")
        composeRule.onNodeWithText("Quantity (decimal)").performTextInput("100")
        composeRule.onNodeWithText("Unit (pcs, kg, etc.)").performTextInput("pcs")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        // Return to the shared workspace and create an offer for the seeded supplier.
        scrollUntilVisible("buyer-dossier-scroll", "buyer-back-to-companies", towardEnd = false)
        composeRule.onNodeWithText("All companies").performClick()
        composeRule.onNodeWithTag("tab-sourcing").performClick()
        awaitTag("sourcing-add-offer")
        composeRule.onNodeWithTag("sourcing-workspace-scroll").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sourcing-add-offer").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        awaitTag("supplier-offer-company-picker")
        composeRule.onNodeWithTag("supplier-offer-company-picker").performClick()
        composeRule.onNodeWithText("Supplier Co").performClick()
        awaitTag("offer-evidence-${supplierSource.id}")
        composeRule.onNodeWithText("Offer title").performTextInput("Steel plate supply")
        composeRule.onNodeWithText("Product or service").performTextInput("Steel plate")
        scrollUntilVisible("supplier-offer-dialog-scroll", "offer-evidence-${supplierSource.id}")
        composeRule.onNodeWithTag("offer-evidence-${supplierSource.id}").performClick()
        composeRule.onNodeWithText("Save supplier offer").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        awaitTag("sourcing-review-decision")

        // Record an explicit human shortlist decision; do not infer qualification.
        // The review action sits near the bottom of the nested scrolling workspace.
        // Scroll the actual viewport as a user would; performScrollTo is not reliable here.
        val reviewButton = composeRule.onNodeWithTag("sourcing-review-decision")
        for (attempt in 0 until 4) {
            if (runCatching { reviewButton.assertIsDisplayed() }.isSuccess) break
            composeRule.onNodeWithTag("sourcing-workspace-scroll").performTouchInput { swipeUp() }
            composeRule.waitForIdle()
        }
        reviewButton.assertIsDisplayed().performClick()
        awaitTag("sourcing-review-${SourcingReviewStatus.SHORTLISTED}")
        composeRule.onNodeWithTag("sourcing-review-${SourcingReviewStatus.SHORTLISTED}").performClick()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()
        awaitText("Share shortlist")

        val persisted = runBlocking(Dispatchers.IO) {
            val requirement = application.buyerRequirementRepository.observeAll().first().single()
            val buyerItems = application.buyerRequirementRepository.observeItems(requirement.id).first()
            val offer = application.supplierOfferRepository.observeOffers().first().single()
            val offerItems = application.supplierOfferRepository.observeItems(offer.id).first()
            val offerEvidence = application.supplierOfferRepository.observeEvidence(offer.id).first()
            val review = application.supplierOfferRepository.observeReviews(requirement.id).first().single()
            listOf(requirement, buyerItems.single(), offer, offerItems.single(), offerEvidence.single(), review)
        }

        val requirement = persisted[0] as com.yusufculcu.trader.data.BuyerRequirementEntity
        val buyerItem = persisted[1] as com.yusufculcu.trader.data.BuyerRequirementLineItemEntity
        val offer = persisted[2] as com.yusufculcu.trader.data.SupplierOfferEntity
        val offerItem = persisted[3] as com.yusufculcu.trader.data.SupplierOfferLineItemEntity
        val evidence = persisted[4] as com.yusufculcu.trader.data.SupplierOfferEvidenceEntity
        val review = persisted[5] as com.yusufculcu.trader.data.SourcingReviewEntity

        assertEquals(buyer.id, requirement.organizationId)
        assertEquals("Milling tooling request", requirement.title)
        assertEquals(BuyerRequirementState.OPEN, requirement.status)
        assertEquals("Steel plate", buyerItem.productName)
        assertEquals("S355, 10 mm", buyerItem.specification)
        assertEquals(supplier.id, offer.organizationId)
        assertEquals("Steel plate supply", offer.title)
        assertEquals("Steel plate", offerItem.productName)
        assertEquals(supplierSource.id, evidence.sourceId)
        assertEquals(SourcingReviewStatus.SHORTLISTED, review.status)
        assertTrue(review.rationale.isNullOrBlank())
    }
}
