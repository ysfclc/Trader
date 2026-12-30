package com.yusufculcu.trader.domain

import java.math.BigDecimal
import java.text.Normalizer
import java.util.Locale

/**
 * Deterministic preflight for a buyer line item against a supplier line item.
 *
 * This is deliberately not a commercial decision: READY_FOR_HUMAN_REVIEW only
 * means the supplied fields are internally compatible and sufficiently evidenced.
 */
data class SourcingMatchInput(
    val buyerOrganizationId: String,
    val supplierOrganizationId: String,
    val buyerRequirementStatus: String,
    val supplierOfferStatus: String,
    val requestedProductName: String,
    val offeredProductName: String,
    val requestedSpecification: String?,
    val offeredSpecification: String?,
    val requestedQuantity: String?,
    val requestedUnit: String?,
    val availableQuantity: String?,
    val availableUnit: String?,
    val minimumOrderQuantity: String?,
    val targetUnitPriceMinorUnits: Long?,
    val offerUnitPriceMinorUnits: Long?,
    val targetCurrency: String?,
    val offerCurrency: String?,
    val buyerEvidenceCount: Int,
    val supplierEvidenceCount: Int
)

enum class SourcingMatchOutcome {
    READY_FOR_HUMAN_REVIEW,
    NEEDS_INFORMATION,
    NOT_COMPATIBLE
}

enum class SourcingMatchReason {
    SAME_ORGANIZATION,
    BUYER_REQUIREMENT_NOT_OPEN,
    SUPPLIER_OFFER_NOT_AVAILABLE,
    PRODUCT_NAME_MISMATCH,
    SPECIFICATION_MISMATCH,
    SPECIFICATION_MISSING,
    QUANTITY_INVALID_OR_MISSING,
    UNIT_MISMATCH,
    INSUFFICIENT_AVAILABLE_QUANTITY,
    MINIMUM_ORDER_EXCEEDS_REQUEST,
    MINIMUM_ORDER_INVALID,
    PRICE_MISSING,
    CURRENCY_MISSING_OR_MISMATCH,
    OFFER_EXCEEDS_TARGET_PRICE,
    BUYER_EVIDENCE_MISSING,
    SUPPLIER_EVIDENCE_MISSING
}

data class SourcingMatchAssessment(
    val outcome: SourcingMatchOutcome,
    val reasons: List<SourcingMatchReason>
)

object SourcingMatchEvaluator {
    fun evaluate(input: SourcingMatchInput): SourcingMatchAssessment {
        val incompatible = linkedSetOf<SourcingMatchReason>()
        val unknown = linkedSetOf<SourcingMatchReason>()

        if (input.buyerOrganizationId.isBlank() ||
            input.supplierOrganizationId.isBlank() ||
            input.buyerOrganizationId == input.supplierOrganizationId
        ) incompatible += SourcingMatchReason.SAME_ORGANIZATION

        if (input.buyerRequirementStatus != "OPEN") {
            incompatible += SourcingMatchReason.BUYER_REQUIREMENT_NOT_OPEN
        }
        if (input.supplierOfferStatus != "AVAILABLE") {
            incompatible += SourcingMatchReason.SUPPLIER_OFFER_NOT_AVAILABLE
        }

        val requestedName = normalize(input.requestedProductName)
        val offeredName = normalize(input.offeredProductName)
        if (requestedName.isEmpty() || offeredName.isEmpty() || requestedName != offeredName) {
            incompatible += SourcingMatchReason.PRODUCT_NAME_MISMATCH
        }

        val requestedSpec = normalize(input.requestedSpecification.orEmpty())
        val offeredSpec = normalize(input.offeredSpecification.orEmpty())
        if (requestedSpec.isEmpty() || offeredSpec.isEmpty()) {
            unknown += SourcingMatchReason.SPECIFICATION_MISSING
        } else if (requestedSpec != offeredSpec) {
            incompatible += SourcingMatchReason.SPECIFICATION_MISMATCH
        }

        val requestedQty = decimal(input.requestedQuantity)
        val availableQty = decimal(input.availableQuantity)
        if (requestedQty == null || availableQty == null) {
            unknown += SourcingMatchReason.QUANTITY_INVALID_OR_MISSING
        } else if (requestedQty.signum() <= 0 || availableQty.signum() < 0) {
            unknown += SourcingMatchReason.QUANTITY_INVALID_OR_MISSING
        } else if (availableQty < requestedQty) {
            incompatible += SourcingMatchReason.INSUFFICIENT_AVAILABLE_QUANTITY
        }

        val requestedUnit = normalize(input.requestedUnit.orEmpty())
        val availableUnit = normalize(input.availableUnit.orEmpty())
        if (requestedUnit.isEmpty() || availableUnit.isEmpty()) {
            unknown += SourcingMatchReason.UNIT_MISMATCH
        } else if (requestedUnit != availableUnit) {
            incompatible += SourcingMatchReason.UNIT_MISMATCH
        }

        input.minimumOrderQuantity?.takeIf { it.isNotBlank() }?.let { raw ->
            val minimum = decimal(raw)
            if (minimum == null || minimum.signum() < 0) {
                unknown += SourcingMatchReason.MINIMUM_ORDER_INVALID
            } else if (requestedQty != null && requestedQty < minimum) {
                incompatible += SourcingMatchReason.MINIMUM_ORDER_EXCEEDS_REQUEST
            }
        }

        if (input.targetUnitPriceMinorUnits != null) {
            val offerPrice = input.offerUnitPriceMinorUnits
            if (offerPrice == null || offerPrice < 0 || input.targetUnitPriceMinorUnits < 0) {
                unknown += SourcingMatchReason.PRICE_MISSING
            } else {
                val targetCurrency = currency(input.targetCurrency)
                val offerCurrency = currency(input.offerCurrency)
                if (targetCurrency == null || offerCurrency == null || targetCurrency != offerCurrency) {
                    unknown += SourcingMatchReason.CURRENCY_MISSING_OR_MISMATCH
                } else if (offerPrice > input.targetUnitPriceMinorUnits) {
                    incompatible += SourcingMatchReason.OFFER_EXCEEDS_TARGET_PRICE
                }
            }
        }

        if (input.buyerEvidenceCount <= 0) unknown += SourcingMatchReason.BUYER_EVIDENCE_MISSING
        if (input.supplierEvidenceCount <= 0) unknown += SourcingMatchReason.SUPPLIER_EVIDENCE_MISSING

        val reasons = (incompatible + unknown).toList()
        val outcome = when {
            incompatible.isNotEmpty() -> SourcingMatchOutcome.NOT_COMPATIBLE
            unknown.isNotEmpty() -> SourcingMatchOutcome.NEEDS_INFORMATION
            else -> SourcingMatchOutcome.READY_FOR_HUMAN_REVIEW
        }
        return SourcingMatchAssessment(outcome, reasons)
    }

    private fun decimal(value: String?): BigDecimal? {
        val text = value?.trim().orEmpty()
        if (!text.matches(Regex("[0-9]+(?:\\.[0-9]+)?"))) return null
        return runCatching { BigDecimal(text) }.getOrNull()
    }

    private fun currency(value: String?): String? =
        value?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.matches(Regex("[A-Z]{3}")) }

    private fun normalize(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC)
            .trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
}
