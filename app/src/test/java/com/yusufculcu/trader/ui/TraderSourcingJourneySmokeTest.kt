package com.yusufculcu.trader.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.yusufculcu.trader.MainActivity
import com.yusufculcu.trader.R
import com.yusufculcu.trader.TraderApplication
import com.yusufculcu.trader.data.OrganizationDraft
import com.yusufculcu.trader.data.SourcingReviewStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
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
        val (buyerId, supplierId) = runBlocking(Dispatchers.IO) {
            app.database.clearAllTables()
            val buyer = app.organizationRepository.createOrganization(
                OrganizationDraft(
                    canonicalName = "Buyer Co",
                    country = "Poland",
                    industry = "Industrial buyer"
                )
            )
            val supplier = app.organizationRepository.createOrganization(
                OrganizationDraft(
                    canonicalName = "Supplier Co",
                    country = "Türkiye",
                    industry = "Manufacturer"
                )
            )
            buyer.id to supplier.id
        }

        val persistedOrganizations = runBlocking(Dispatchers.IO) {
            app.database.organizationDao().getAll()
        }
        assertEquals(setOf(buyerId, supplierId), persistedOrganizations.map { it.id }.toSet())
        assertEquals(setOf("Buyer Co", "Supplier Co"), persistedOrganizations.map { it.canonicalName }.toSet())
        val observedOrganizations = runBlocking(Dispatchers.IO) {
            app.organizationRepository.observeOrganizations().first()
        }
        assertEquals(setOf(buyerId, supplierId), observedOrganizations.map { it.id }.toSet())

        // Recreate after seeding so the real screen subscribes from persisted state,
        // rather than depending on a background invalidation racing the first composition.
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav-pipeline").performClick()
        composeRule.onNodeWithTag("pipeline-companies").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("companies-create").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        val buyerCardTag = "company-card-$buyerId"
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag(buyerCardTag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(buyerCardTag, useUnmergedTree = true).performScrollTo().performClick()

        composeRule.onNodeWithTag("buyer-add-requirement").performScrollTo().performClick()
        composeRule.onNodeWithTag("buyer-requirement-title").performTextInput("Carbide milling cutters")
        composeRule.onNodeWithTag("buyer-requirement-save").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Carbide milling cutters").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("buyer-add-line-item").performScrollTo().performClick()
        composeRule.onNodeWithTag("buyer-line-item-name").performTextInput("Carbide milling cutter")
        composeRule.onNodeWithTag("buyer-line-item-quantity").performTextInput("100")
        composeRule.onNodeWithTag("buyer-line-item-unit").performTextInput("pcs")
        composeRule.onNodeWithTag("buyer-line-item-save").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Carbide milling cutter").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("nav-sourcing").performClick()
        composeRule.onNodeWithTag("sourcing-add-offer").performScrollTo().performClick()
        composeRule.onNodeWithTag("sourcing-select-supplier").performClick()
        composeRule.onNodeWithTag("sourcing-supplier-option-$supplierId").performClick()
        composeRule.onNodeWithTag("sourcing-offer-title").performScrollTo().performTextInput("Supplier carbide offer")
        composeRule.onNodeWithTag("sourcing-offer-product").performScrollTo().performTextInput("Carbide milling cutter")
        composeRule.onNodeWithTag("sourcing-offer-save").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Supplier carbide offer").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("sourcing-review-decision").performScrollTo().performClick()
        composeRule.onNodeWithTag("sourcing-review-shortlisted").performClick()
        composeRule.onNodeWithTag("sourcing-review-save").performClick()
        val reviewLabel = composeRule.activity.getString(
            R.string.sourcing_review_state,
            composeRule.activity.getString(R.string.sourcing_shortlisted_state)
        )
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(reviewLabel).fetchSemanticsNodes().isNotEmpty()
        }

        val requirement = runBlocking { app.database.buyerRequirementDao().getAll().single() }
        val buyerItems = runBlocking { app.database.buyerRequirementLineItemDao().getAll() }
        val offer = runBlocking { app.database.supplierOfferDao().getAll().single() }
        val reviews = runBlocking { app.database.sourcingReviewDao().getAll() }

        assertEquals(buyerId, requirement.organizationId)
        assertEquals("Carbide milling cutters", requirement.title)
        assertEquals(1, buyerItems.size)
        assertEquals(requirement.id, buyerItems.single().requirementId)
        assertEquals(supplierId, offer.organizationId)
        assertEquals("Supplier carbide offer", offer.title)
        assertEquals(1, reviews.size)
        assertEquals(requirement.id, reviews.single().buyerRequirementId)
        assertEquals(offer.id, reviews.single().supplierOfferId)
        assertEquals(SourcingReviewStatus.SHORTLISTED, reviews.single().status)
    }
}
