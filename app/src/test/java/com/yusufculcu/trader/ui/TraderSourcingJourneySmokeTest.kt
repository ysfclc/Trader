package com.yusufculcu.trader.ui

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import com.yusufculcu.trader.MainActivity
import com.yusufculcu.trader.R
import com.yusufculcu.trader.TraderApplication
import com.yusufculcu.trader.data.SourcingReviewStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TraderSourcingJourneySmokeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun bottomNavigationCompletesBuyerToSupplierShortlistJourney() {
        val app = composeRule.activity.application as TraderApplication
        runBlocking(Dispatchers.IO) { app.database.clearAllTables() }

        composeRule.onNodeWithTag("nav-pipeline").performClick()
        composeRule.onNodeWithTag("pipeline-companies").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("companies-create").fetchSemanticsNodes().isNotEmpty()
        }

        // Create both organizations through the same form and repository path used by an operator.
        createCompany("Supplier Co", "Türkiye", "Manufacturer")
        composeRule.onNodeWithTag("company-add-source").performScrollTo().performClick()
        composeRule.onNodeWithTag("company-source-title").performTextInput("Supplier specification sheet")
        composeRule.onNodeWithTag("company-source-url").performTextInput("https://supplier.example/specification")
        composeRule.onNodeWithTag("company-source-excerpt").performTextInput("Published supplier product specification.")
        composeRule.onNodeWithTag("company-source-save").performClick()
        // The source editor closes only after the repository write has completed.
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("company-source-save").fetchSemanticsNodes().isEmpty()
        }
        val supplierSource = runBlocking(Dispatchers.IO) { app.database.organizationSourceDao().getAll().single() }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("company-source-${supplierSource.id}").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("company-back-to-list").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("companies-create").fetchSemanticsNodes().isNotEmpty()
        }
        createCompany("Buyer Co", "Poland", "Industrial buyer")

        val organizations = runBlocking(Dispatchers.IO) { app.database.organizationDao().getAll() }
        assertEquals(setOf("Buyer Co", "Supplier Co"), organizations.map { it.canonicalName }.toSet())
        val buyerId = organizations.single { it.canonicalName == "Buyer Co" }.id
        val supplierId = organizations.single { it.canonicalName == "Supplier Co" }.id

        // Reopen the buyer from the persisted Companies list, rather than relying on
        // the create dialog's immediate selected-dossier transition.
        composeRule.onNodeWithTag("company-back-to-list").performClick()
        val buyerCardTag = "company-card-$buyerId"
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag(buyerCardTag).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(buyerCardTag).performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("company-dossier-title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("company-dossier-title").assertTextEquals("Buyer Co")

        composeRule.onNodeWithTag("buyer-add-requirement").performScrollTo().performClick()
        composeRule.onNodeWithTag("buyer-requirement-title").performTextInput("Carbide milling cutters")
        composeRule.onNodeWithTag("buyer-requirement-save").performClick()
        // Wait for the persisted requirement card, not the editor's still-visible text field.
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("buyer-add-line-item").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("buyer-add-line-item").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("buyer-line-item-name").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("buyer-line-item-name").performTextInput("Carbide milling cutter")
        composeRule.onNodeWithTag("buyer-line-item-quantity").performTextInput("100")
        composeRule.onNodeWithTag("buyer-line-item-unit").performTextInput("pcs")
        composeRule.onNodeWithTag("buyer-line-item-save").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("buyer-line-item-name").fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Carbide milling cutter", substring = true).fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("nav-sourcing").performClick()
        // Sourcing collects requirements asynchronously. Wait for the persisted buyer request
        // before scrolling; otherwise the empty-state list has fewer than seven items.
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Carbide milling cutters", substring = false)
                .fetchSemanticsNodes().isNotEmpty()
        }
        // The offer action is a later LazyColumn item; scroll it into composition before locating it.
        composeRule.onNodeWithTag("sourcing-screen-list").performScrollToIndex(6)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("sourcing-add-offer").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("sourcing-add-offer").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("sourcing-select-supplier").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("sourcing-select-supplier").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("sourcing-supplier-option-$supplierId").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("sourcing-supplier-option-$supplierId").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("sourcing-offer-title").fetchSemanticsNodes().isNotEmpty()
        }
        val supplierEvidenceTag = "sourcing-offer-source-${supplierSource.id}"
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag(supplierEvidenceTag).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(supplierEvidenceTag).performScrollTo().performClick()
        composeRule.onNodeWithTag("sourcing-offer-title").performScrollTo().performTextInput("Supplier carbide offer")
        composeRule.onNodeWithTag("sourcing-offer-product").performScrollTo().performTextInput("Carbide milling cutter")
        composeRule.onNodeWithTag("sourcing-offer-save").performClick()
        // The review action exists only after the saved offer has reached the list.
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("sourcing-review-decision").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("sourcing-review-decision").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("sourcing-review-shortlisted").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("sourcing-review-shortlisted").performClick()
        composeRule.onNodeWithTag("sourcing-review-save").performClick()
        val reviewLabel = composeRule.activity.getString(
            R.string.sourcing_review_state,
            composeRule.activity.getString(R.string.sourcing_shortlisted_state)
        )
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(reviewLabel).fetchSemanticsNodes().isNotEmpty()
        }

        val requirement = runBlocking(Dispatchers.IO) { app.database.buyerRequirementDao().getAll().single() }
        val buyerItems = runBlocking(Dispatchers.IO) { app.database.buyerRequirementLineItemDao().getAll() }
        val offer = runBlocking(Dispatchers.IO) { app.database.supplierOfferDao().getAll().single() }
        val reviews = runBlocking(Dispatchers.IO) { app.database.sourcingReviewDao().getAll() }
        val evidence = runBlocking(Dispatchers.IO) { app.database.supplierOfferEvidenceDao().getAll().single() }
        val savedSource = runBlocking(Dispatchers.IO) { app.database.organizationSourceDao().getById(evidence.sourceId) }

        assertEquals(buyerId, requirement.organizationId)
        assertEquals("Carbide milling cutters", requirement.title)
        assertEquals(1, buyerItems.size)
        assertEquals(requirement.id, buyerItems.single().requirementId)
        assertEquals(supplierId, offer.organizationId)
        assertEquals("Supplier specification sheet", savedSource?.title)
        assertEquals("https://supplier.example/specification", savedSource?.url)
        assertEquals("Published supplier product specification.", savedSource?.excerpt)
        assertEquals(supplierId, savedSource?.organizationId)
        assertEquals(offer.id, evidence.offerId)
        assertEquals(supplierSource.id, evidence.sourceId)
        assertEquals("Supplier carbide offer", offer.title)
        assertEquals(1, reviews.size)
        assertEquals(requirement.id, reviews.single().buyerRequirementId)
        assertEquals(offer.id, reviews.single().supplierOfferId)
        assertEquals(SourcingReviewStatus.SHORTLISTED, reviews.single().status)

        // A shortlist decision is an editable human judgement, not a one-way terminal state.
        composeRule.onNodeWithTag("sourcing-review-decision").performScrollTo().performClick()
        composeRule.onNodeWithTag("sourcing-review-not_suitable").performClick()
        composeRule.onNodeWithTag("sourcing-review-save").performClick()
        val notSuitableLabel = composeRule.activity.getString(
            R.string.sourcing_review_state,
            composeRule.activity.getString(R.string.sourcing_not_suitable_state)
        )
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(notSuitableLabel).fetchSemanticsNodes().isNotEmpty()
        }
        val revisedReviews = runBlocking(Dispatchers.IO) { app.database.sourcingReviewDao().getAll() }
        assertEquals(1, revisedReviews.size)
        assertEquals(SourcingReviewStatus.NOT_SUITABLE, revisedReviews.single().status)
    }

    private fun createCompany(name: String, country: String, industry: String) {
        composeRule.onNodeWithTag("companies-create").performClick()
        composeRule.onNodeWithTag("company-create-name").performTextInput(name)
        composeRule.onNodeWithTag("company-create-country").performTextInput(country)
        composeRule.onNodeWithTag("company-create-industry").performTextInput(industry)
        composeRule.onNodeWithTag("company-create-save").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("company-dossier-title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("company-dossier-title").assertTextEquals(name)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("company-back-to-list").fetchSemanticsNodes().isNotEmpty()
        }
    }
}
