package com.yusufculcu.trader.data

import androidx.room.withTransaction
import com.yusufculcu.trader.domain.DiscoveryStrategy
import com.yusufculcu.trader.domain.DiscoveryStrategyRules
import com.yusufculcu.trader.domain.ProofAsset
import com.yusufculcu.trader.domain.ProofClaimStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Validates provenance and persists editable proof assets and discovery intent atomically. */
class DiscoveryStrategyRepository(private val database: TraderDatabase) {
    fun observeProofAssets(): Flow<List<ProofAssetEntity>> = database.proofAssetDao().observeAll()

    /** Decodes saved, user-owned proof assets for dossier matching without changing their provenance. */
    fun observeProofAssetModels(): Flow<List<ProofAsset>> =
        database.proofAssetDao().observeAll().map { rows ->
            rows.map { row ->
                val asset = DiscoveryStrategyCodec.decodeAsset(row.payloadJson)
                require(asset.id == row.id && asset.schemaVersion == row.schemaVersion &&
                    asset.kind.name == row.kind && asset.createdAt == row.createdAt &&
                    asset.updatedAt == row.updatedAt) {
                    "Proof asset metadata does not match its saved payload."
                }
                asset
            }
        }

    fun observeStrategies(): Flow<List<DiscoveryStrategyEntity>> = database.discoveryStrategyDao().observeAll()

    suspend fun getProofAsset(id: String): ProofAsset? =
        database.proofAssetDao().getById(id)?.let { DiscoveryStrategyCodec.decodeAsset(it.payloadJson) }

    suspend fun getStrategy(id: String): DiscoveryStrategy? =
        database.discoveryStrategyDao().getById(id)?.let { DiscoveryStrategyCodec.decodeStrategy(it.payloadJson) }

    suspend fun saveProofAsset(asset: ProofAsset): List<String> = database.withTransaction {
        val errors = DiscoveryStrategyRules.validate(asset).toMutableList()
        val existingRow = database.proofAssetDao().getById(asset.id)
        val previous = existingRow?.let { DiscoveryStrategyCodec.decodeAsset(it.payloadJson) }
        val oldClaims = previous?.claims.orEmpty().associateBy { it.id }
        val newClaims = asset.claims.associateBy { it.id }
        if (previous == null && asset.claims.any { it.status != ProofClaimStatus.UNVERIFIED }) errors += "New proof claims must start UNVERIFIED."
        if (previous != null) {
            val priorHistory = previous.reviewHistory
            if (asset.reviewHistory.size < priorHistory.size || asset.reviewHistory.take(priorHistory.size) != priorHistory) {
                errors += "Proof claim review history is append-only and cannot be changed or removed."
            } else {
                val appended = asset.reviewHistory.drop(priorHistory.size)
                val changed = oldClaims.values.mapNotNull { old -> newClaims[old.id]?.let { current -> if (current.status != old.status) old to current else null } }
                if (oldClaims.keys.any { it !in newClaims }) errors += "Existing proof claims cannot be deleted."
                oldClaims.values.forEach { old ->
                    val current = newClaims[old.id] ?: return@forEach
                    if (previous.reviewHistory.any { it.claimId == old.id } && (old.statement != current.statement || old.evidenceIds != current.evidenceIds)) {
                        errors += "A reviewed proof claim cannot change its statement or evidence; create a new claim instead."
                    }
                }
                if (appended.size != changed.size) errors += "Every proof claim status change requires exactly one appended review event."
                changed.forEach { (old, current) ->
                    val matching = appended.filter { it.claimId == old.id }
                    if (matching.size != 1) errors += "Every proof claim status change requires one matching review event."
                    else {
                        val event = matching.single()
                        if (event.fromStatus != old.status || event.toStatus != current.status || event.statementSnapshot != current.statement || event.evidenceIds != current.evidenceIds) {
                            errors += "Proof claim review event does not match the saved claim transition."
                        }
                    }
                }
                if (appended.any { event -> changed.none { it.first.id == event.claimId } }) errors += "Review history cannot contain events without a corresponding claim status change."
            }
        } else if (asset.reviewHistory.isNotEmpty()) errors += "A new proof asset cannot contain pre-existing review history."
        if (asset.reviewHistory.map { it.id }.any(String::isBlank) || asset.reviewHistory.map { it.id }.distinct().size != asset.reviewHistory.size ||
            asset.reviewHistory.any { it.claimId.isBlank() || it.statementSnapshot.isBlank() || it.statementSnapshot.length > 4_000 ||
                it.evidenceIds.size > 50 || it.evidenceIds.any(String::isBlank) || it.reviewedAt < asset.createdAt || it.reviewedAt > asset.updatedAt || it.fromStatus == it.toStatus }) {
            errors += "Proof claim review history contains an invalid event."
        }
        if (asset.claims.any { it.id !in oldClaims && it.status != ProofClaimStatus.UNVERIFIED }) errors += "New proof claims must start UNVERIFIED."
        val evidenceById = database.evidenceDao().getAll().associateBy { it.id }
        val missingEvidence = asset.claims.flatMap { it.evidenceIds }.filterNot(evidenceById::containsKey).distinct()
        if (missingEvidence.isNotEmpty()) errors += "Proof claims reference evidence records that do not exist."
        val unverifiedSupportedEvidence = asset.claims
            .filter { it.status == com.yusufculcu.trader.domain.ProofClaimStatus.SUPPORTED }
            .flatMap { it.evidenceIds }
            .filter { evidenceId ->
                evidenceById[evidenceId]?.verificationState?.equals("VERIFIED", ignoreCase = true) != true
            }
            .distinct()
        if (unverifiedSupportedEvidence.isNotEmpty()) {
            errors += "Supported proof claims may reference only evidence records explicitly marked VERIFIED."
        }
        if (errors.isNotEmpty()) return@withTransaction errors

        val row = ProofAssetEntity(
            id = asset.id,
            schemaVersion = asset.schemaVersion,
            kind = asset.kind.name,
            payloadJson = DiscoveryStrategyCodec.encode(asset),
            createdAt = asset.createdAt,
            updatedAt = asset.updatedAt
        )
        if (existingRow == null) database.proofAssetDao().insert(row)
        else database.proofAssetDao().update(row)
        emptyList()
    }

    suspend fun saveStrategy(strategy: DiscoveryStrategy): List<String> = database.withTransaction {
        val assets = database.proofAssetDao().getAll().map { DiscoveryStrategyCodec.decodeAsset(it.payloadJson) }
        val errors = DiscoveryStrategyRules.validate(strategy, assets)
        if (errors.isNotEmpty()) return@withTransaction errors

        val row = DiscoveryStrategyEntity(
            id = strategy.id,
            proofAssetId = strategy.proofAssetId,
            schemaVersion = strategy.schemaVersion,
            payloadJson = DiscoveryStrategyCodec.encode(strategy),
            createdAt = strategy.createdAt,
            updatedAt = strategy.updatedAt
        )
        if (database.discoveryStrategyDao().getById(strategy.id) == null) database.discoveryStrategyDao().insert(row)
        else database.discoveryStrategyDao().update(row)
        emptyList()
    }
}
