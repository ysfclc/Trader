package com.yusufculcu.trader.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SourcingMatchEvaluatorTest {
    private fun completeInput() = SourcingMatchInput(
        buyerOrganizationId = "buyer-1",
        supplierOrganizationId = "supplier-1",
        buyerRequirementStatus = "OPEN",
        supplierOfferStatus = "AVAILABLE",
        requestedProductName = "Steel fastener",
        offeredProductName = " steel   fastener ",
        requestedSpecification = "M8 x 40, A2",
        offeredSpecification = "M8 x 40, A2",
        requestedQuantity = "500",
        requestedUnit = "pcs",
        availableQuantity = "750",
        availableUnit = "PCS",
        minimumOrderQuantity = "100",
        targetUnitPriceMinorUnits = 125,
        offerUnitPriceMinorUnits = 120,
        targetCurrency = "EUR",
        offerCurrency = "eur",
        buyerEvidenceCount = 1,
        supplierEvidenceCount = 1
    )

    @Test
    fun completeCompatibleEvidenceIsOnlyReadyForHumanReview() {
        val result = SourcingMatchEvaluator.evaluate(completeInput())
        assertEquals(SourcingMatchOutcome.READY_FOR_HUMAN_REVIEW, result.outcome)
        assertTrue(result.reasons.isEmpty())
    }

    @Test
    fun productOrSpecificationMismatchBlocksCompatibility() {
        val result = SourcingMatchEvaluator.evaluate(
            completeInput().copy(offeredProductName = "Steel washer", offeredSpecification = "M10")
        )
        assertEquals(SourcingMatchOutcome.NOT_COMPATIBLE, result.outcome)
        assertTrue(SourcingMatchReason.PRODUCT_NAME_MISMATCH in result.reasons)
        assertTrue(SourcingMatchReason.SPECIFICATION_MISMATCH in result.reasons)
    }

    @Test
    fun insufficientQuantityAndExcessiveMinimumOrderBlockCompatibility() {
        val result = SourcingMatchEvaluator.evaluate(
            completeInput().copy(availableQuantity = "300", minimumOrderQuantity = "600")
        )
        assertEquals(SourcingMatchOutcome.NOT_COMPATIBLE, result.outcome)
        assertTrue(SourcingMatchReason.INSUFFICIENT_AVAILABLE_QUANTITY in result.reasons)
        assertTrue(SourcingMatchReason.MINIMUM_ORDER_EXCEEDS_REQUEST in result.reasons)
    }

    @Test
    fun missingSpecificationOrEvidenceRequiresInformation() {
        val result = SourcingMatchEvaluator.evaluate(
            completeInput().copy(
                requestedSpecification = "",
                buyerEvidenceCount = 0,
                supplierEvidenceCount = 0
            )
        )
        assertEquals(SourcingMatchOutcome.NEEDS_INFORMATION, result.outcome)
        assertTrue(SourcingMatchReason.SPECIFICATION_MISSING in result.reasons)
        assertTrue(SourcingMatchReason.BUYER_EVIDENCE_MISSING in result.reasons)
        assertTrue(SourcingMatchReason.SUPPLIER_EVIDENCE_MISSING in result.reasons)
    }

    @Test
    fun priceComparisonRequiresMatchingCurrenciesAndRespectsTarget() {
        val currencyUnknown = SourcingMatchEvaluator.evaluate(
            completeInput().copy(offerCurrency = "USD")
        )
        assertEquals(SourcingMatchOutcome.NEEDS_INFORMATION, currencyUnknown.outcome)
        assertTrue(SourcingMatchReason.CURRENCY_MISSING_OR_MISMATCH in currencyUnknown.reasons)

        val tooExpensive = SourcingMatchEvaluator.evaluate(
            completeInput().copy(offerUnitPriceMinorUnits = 126)
        )
        assertEquals(SourcingMatchOutcome.NOT_COMPATIBLE, tooExpensive.outcome)
        assertTrue(SourcingMatchReason.OFFER_EXCEEDS_TARGET_PRICE in tooExpensive.reasons)
    }

    @Test
    fun inactiveRecordsAndSameOrganizationCannotBeMatched() {
        val result = SourcingMatchEvaluator.evaluate(
            completeInput().copy(
                supplierOrganizationId = "buyer-1",
                buyerRequirementStatus = "PAUSED",
                supplierOfferStatus = "ON_HOLD"
            )
        )
        assertEquals(SourcingMatchOutcome.NOT_COMPATIBLE, result.outcome)
        assertTrue(SourcingMatchReason.SAME_ORGANIZATION in result.reasons)
        assertTrue(SourcingMatchReason.BUYER_REQUIREMENT_NOT_OPEN in result.reasons)
        assertTrue(SourcingMatchReason.SUPPLIER_OFFER_NOT_AVAILABLE in result.reasons)
    }

    @Test
    fun invalidQuantityRequiresInformation() {
        val result = SourcingMatchEvaluator.evaluate(
            completeInput().copy(requestedQuantity = "five hundred")
        )
        assertEquals(SourcingMatchOutcome.NEEDS_INFORMATION, result.outcome)
        assertTrue(SourcingMatchReason.QUANTITY_INVALID_OR_MISSING in result.reasons)
    }

    @Test
    fun knownUnitMismatchIsNotCompatible() {
        val result = SourcingMatchEvaluator.evaluate(
            completeInput().copy(requestedUnit = "kg")
        )
        assertEquals(SourcingMatchOutcome.NOT_COMPATIBLE, result.outcome)
        assertTrue(SourcingMatchReason.UNIT_MISMATCH in result.reasons)
    }
}
