package com.yusufculcu.trader.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * SUZEK universal graph schema, Room v18. Additive tables beside the existing
 * Trader records. Legacy records stay original; graph rows projected from them
 * carry legacyRefType and legacyRefId. See docs/SUZEK_AUDIT.md and D-028.
 * Someone is looking for something. Someone is offering something. SUZEK finds both.
 */

@Entity(tableName = "suzek_entities", indices = [Index(value = ["entityType"]), Index(value = ["sourcePosition"]), Index(value = ["normalizedName"]), Index(value = ["legacyRefType", "legacyRefId"], unique = true), Index(value = ["updatedAt"])])
data class SuzekEntityEntity(
    @PrimaryKey val id: String,
    val entityType: String,
    val displayName: String,
    val normalizedName: String,
    val aliasesJson: String,
    val identityKeysJson: String,
    val locale: String?,
    val privacyScope: String,
    val lifecycleStatus: String,
    val contactRoute: String?,
    val contactPermission: String,
    val category: String?,
    val geographyLabel: String?,
    val country: String?,
    val language: String?,
    val ownerLabel: String?,
    val nextAction: String?,
    val sourcePosition: String,
    val sourcePositionReason: String?,
    val qualificationScore: Double,
    val qualificationJson: String,
    val legacyRefType: String?,
    val legacyRefId: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface SuzekEntityDao {
    @Query("SELECT * FROM suzek_entities")
    suspend fun getAll(): List<SuzekEntityEntity>
    @Query("SELECT * FROM suzek_entities ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekEntityEntity>>
    @Query("SELECT * FROM suzek_entities WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekEntityEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekEntityEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekEntityEntity>)
    @Update
    suspend fun update(row: SuzekEntityEntity)
    @Query("DELETE FROM suzek_entities")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_entity_roles", foreignKeys = [ForeignKey(entity = SuzekEntityEntity::class, parentColumns = ["id"], childColumns = ["entityId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekEntityEntity::class, parentColumns = ["id"], childColumns = ["contextEntityId"], onDelete = ForeignKey.SET_NULL)], indices = [Index(value = ["entityId"]), Index(value = ["contextEntityId"]), Index(value = ["role"])])
data class SuzekEntityRoleEntity(
    @PrimaryKey val id: String,
    val entityId: String,
    val role: String,
    val contextEntityId: String?,
    val contextLabel: String?,
    val validFrom: Long?,
    val validTo: Long?,
    val confidence: Double,
    val verificationState: String,
    val evidenceRefsJson: String,
    val createdAt: Long
)

@Dao
interface SuzekEntityRoleDao {
    @Query("SELECT * FROM suzek_entity_roles")
    suspend fun getAll(): List<SuzekEntityRoleEntity>
    @Query("SELECT * FROM suzek_entity_roles ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekEntityRoleEntity>>
    @Query("SELECT * FROM suzek_entity_roles WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekEntityRoleEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekEntityRoleEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekEntityRoleEntity>)
    @Query("DELETE FROM suzek_entity_roles")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_observations", foreignKeys = [ForeignKey(entity = SuzekObservationEntity::class, parentColumns = ["id"], childColumns = ["supersedesObservationId"], onDelete = ForeignKey.SET_NULL)], indices = [Index(value = ["sourceInstanceId", "externalItemId", "contentHash"], unique = true), Index(value = ["contentHash"]), Index(value = ["capturedAt"]), Index(value = ["legacyRefType", "legacyRefId"], unique = true), Index(value = ["supersedesObservationId"])])
data class SuzekObservationEntity(
    @PrimaryKey val id: String,
    val sourceInstanceId: String,
    val externalItemId: String,
    val url: String?,
    val title: String,
    val rawContent: String,
    val excerpt: String,
    val authorLabel: String?,
    val publishedAt: Long?,
    val capturedAt: Long,
    val contentHash: String,
    val language: String?,
    val parserVersion: String,
    val captureRunId: String?,
    val accessBasis: String,
    val retentionNote: String?,
    val supersedesObservationId: String?,
    val legacyRefType: String?,
    val legacyRefId: String?,
    val createdAt: Long
)

@Dao
interface SuzekObservationDao {
    @Query("SELECT * FROM suzek_observations")
    suspend fun getAll(): List<SuzekObservationEntity>
    @Query("SELECT * FROM suzek_observations ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekObservationEntity>>
    @Query("SELECT * FROM suzek_observations WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekObservationEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekObservationEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekObservationEntity>)
    @Query("DELETE FROM suzek_observations")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_claims", foreignKeys = [ForeignKey(entity = SuzekEntityEntity::class, parentColumns = ["id"], childColumns = ["subjectEntityId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekObservationEntity::class, parentColumns = ["id"], childColumns = ["observationId"], onDelete = ForeignKey.SET_NULL), ForeignKey(entity = SuzekClaimEntity::class, parentColumns = ["id"], childColumns = ["supersedesClaimId"], onDelete = ForeignKey.SET_NULL)], indices = [Index(value = ["subjectEntityId"]), Index(value = ["observationId"]), Index(value = ["supersedesClaimId"]), Index(value = ["claimClass"]), Index(value = ["legacyRefType", "legacyRefId"], unique = true)])
data class SuzekClaimEntity(
    @PrimaryKey val id: String,
    val subjectEntityId: String,
    val predicate: String,
    val rawValue: String,
    val normalizedValue: String?,
    val dataType: String,
    val unit: String?,
    val currency: String?,
    val validFrom: Long?,
    val validTo: Long?,
    val observationId: String?,
    val extractorId: String,
    val extractorVersion: String,
    val confidence: Double,
    val claimClass: String,
    val verificationStatus: String,
    val reviewerDecision: String?,
    val supersedesClaimId: String?,
    val legacyRefType: String?,
    val legacyRefId: String?,
    val createdAt: Long
)

@Dao
interface SuzekClaimDao {
    @Query("SELECT * FROM suzek_claims")
    suspend fun getAll(): List<SuzekClaimEntity>
    @Query("SELECT * FROM suzek_claims ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekClaimEntity>>
    @Query("SELECT * FROM suzek_claims WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekClaimEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekClaimEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekClaimEntity>)
    @Query("DELETE FROM suzek_claims")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_relationships", foreignKeys = [ForeignKey(entity = SuzekEntityEntity::class, parentColumns = ["id"], childColumns = ["fromEntityId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekEntityEntity::class, parentColumns = ["id"], childColumns = ["toEntityId"], onDelete = ForeignKey.CASCADE)], indices = [Index(value = ["fromEntityId"]), Index(value = ["toEntityId"]), Index(value = ["relationshipType"])])
data class SuzekRelationshipEntity(
    @PrimaryKey val id: String,
    val fromEntityId: String,
    val relationshipType: String,
    val toEntityId: String,
    val contextLabel: String?,
    val validFrom: Long?,
    val validTo: Long?,
    val provenanceKind: String,
    val confidence: Double,
    val resolutionState: String,
    val evidenceRefsJson: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface SuzekRelationshipDao {
    @Query("SELECT * FROM suzek_relationships")
    suspend fun getAll(): List<SuzekRelationshipEntity>
    @Query("SELECT * FROM suzek_relationships ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekRelationshipEntity>>
    @Query("SELECT * FROM suzek_relationships WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekRelationshipEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekRelationshipEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekRelationshipEntity>)
    @Update
    suspend fun update(row: SuzekRelationshipEntity)
    @Query("DELETE FROM suzek_relationships")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_needs", foreignKeys = [ForeignKey(entity = SuzekEntityEntity::class, parentColumns = ["id"], childColumns = ["ownerEntityId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekObservationEntity::class, parentColumns = ["id"], childColumns = ["sourceObservationId"], onDelete = ForeignKey.SET_NULL)], indices = [Index(value = ["ownerEntityId"]), Index(value = ["domain"]), Index(value = ["status"]), Index(value = ["sourceObservationId"]), Index(value = ["legacyRefType", "legacyRefId"], unique = true)])
data class SuzekNeedEntity(
    @PrimaryKey val id: String,
    val ownerEntityId: String,
    val domain: String,
    val title: String,
    val originalWording: String,
    val desiredOutcome: String,
    val constraintsJson: String,
    val attributesJson: String,
    val urgency: String?,
    val locationLabel: String?,
    val country: String?,
    val quantityText: String?,
    val budgetMinorUnits: Long?,
    val currency: String?,
    val estimatedValueLowMinorUnits: Long?,
    val estimatedValueHighMinorUnits: Long?,
    val estimateBasis: String?,
    val valueScore: Double,
    val category: String?,
    val language: String?,
    val ownerLabel: String?,
    val nextAction: String?,
    val deadlineAt: Long?,
    val status: String,
    val authorityState: String,
    val consentState: String,
    val sourceObservationId: String?,
    val legacyRefType: String?,
    val legacyRefId: String?,
    val expiresAt: Long?,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface SuzekNeedDao {
    @Query("SELECT * FROM suzek_needs")
    suspend fun getAll(): List<SuzekNeedEntity>
    @Query("SELECT * FROM suzek_needs ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekNeedEntity>>
    @Query("SELECT * FROM suzek_needs WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekNeedEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekNeedEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekNeedEntity>)
    @Update
    suspend fun update(row: SuzekNeedEntity)
    @Query("DELETE FROM suzek_needs")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_capabilities", foreignKeys = [ForeignKey(entity = SuzekEntityEntity::class, parentColumns = ["id"], childColumns = ["providerEntityId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekObservationEntity::class, parentColumns = ["id"], childColumns = ["sourceObservationId"], onDelete = ForeignKey.SET_NULL)], indices = [Index(value = ["providerEntityId"]), Index(value = ["domain"]), Index(value = ["status"]), Index(value = ["sourceObservationId"]), Index(value = ["legacyRefType", "legacyRefId"], unique = true)])
data class SuzekCapabilityEntity(
    @PrimaryKey val id: String,
    val providerEntityId: String,
    val domain: String,
    val title: String,
    val originalWording: String,
    val attributesJson: String,
    val capacityText: String?,
    val availabilityText: String?,
    val geographyLabel: String?,
    val country: String?,
    val proofRefsJson: String,
    val constraintsJson: String,
    val category: String?,
    val language: String?,
    val estimatedValueLowMinorUnits: Long?,
    val estimatedValueHighMinorUnits: Long?,
    val estimateBasis: String?,
    val valueScore: Double,
    val ownerLabel: String?,
    val nextAction: String?,
    val status: String,
    val verificationState: String,
    val consentState: String,
    val sourceObservationId: String?,
    val legacyRefType: String?,
    val legacyRefId: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface SuzekCapabilityDao {
    @Query("SELECT * FROM suzek_capabilities")
    suspend fun getAll(): List<SuzekCapabilityEntity>
    @Query("SELECT * FROM suzek_capabilities ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekCapabilityEntity>>
    @Query("SELECT * FROM suzek_capabilities WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekCapabilityEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekCapabilityEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekCapabilityEntity>)
    @Update
    suspend fun update(row: SuzekCapabilityEntity)
    @Query("DELETE FROM suzek_capabilities")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_offers", foreignKeys = [ForeignKey(entity = SuzekEntityEntity::class, parentColumns = ["id"], childColumns = ["providerEntityId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekCapabilityEntity::class, parentColumns = ["id"], childColumns = ["capabilityId"], onDelete = ForeignKey.SET_NULL), ForeignKey(entity = SuzekNeedEntity::class, parentColumns = ["id"], childColumns = ["needId"], onDelete = ForeignKey.SET_NULL)], indices = [Index(value = ["providerEntityId"]), Index(value = ["capabilityId"]), Index(value = ["needId"]), Index(value = ["legacyRefType", "legacyRefId"], unique = true)])
data class SuzekOfferEntity(
    @PrimaryKey val id: String,
    val providerEntityId: String,
    val capabilityId: String?,
    val needId: String?,
    val domain: String,
    val title: String,
    val scopeText: String,
    val lineItemsJson: String,
    val termsText: String?,
    val priceMinorUnits: Long?,
    val currency: String?,
    val validUntil: Long?,
    val availabilityText: String?,
    val exclusionsText: String?,
    val status: String,
    val evidenceRefsJson: String,
    val valueScore: Double,
    val legacyRefType: String?,
    val legacyRefId: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface SuzekOfferDao {
    @Query("SELECT * FROM suzek_offers")
    suspend fun getAll(): List<SuzekOfferEntity>
    @Query("SELECT * FROM suzek_offers ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekOfferEntity>>
    @Query("SELECT * FROM suzek_offers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekOfferEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekOfferEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekOfferEntity>)
    @Update
    suspend fun update(row: SuzekOfferEntity)
    @Query("DELETE FROM suzek_offers")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_matches", foreignKeys = [ForeignKey(entity = SuzekNeedEntity::class, parentColumns = ["id"], childColumns = ["needId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekCapabilityEntity::class, parentColumns = ["id"], childColumns = ["capabilityId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekOfferEntity::class, parentColumns = ["id"], childColumns = ["offerId"], onDelete = ForeignKey.SET_NULL)], indices = [Index(value = ["needId"]), Index(value = ["capabilityId"]), Index(value = ["offerId"]), Index(value = ["state"]), Index(value = ["domain"])])
data class SuzekMatchEntity(
    @PrimaryKey val id: String,
    val needId: String,
    val capabilityId: String?,
    val offerId: String?,
    val domain: String,
    val ruleSetVersion: String,
    val criteriaJson: String,
    val scoreComponentsJson: String,
    val totalScore: Double,
    val valueScore: Double,
    val state: String,
    val evidenceRefsJson: String,
    val freshnessAt: Long,
    val reviewerDecision: String?,
    val reviewerNote: String?,
    val reviewedAt: Long?,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface SuzekMatchDao {
    @Query("SELECT * FROM suzek_matches")
    suspend fun getAll(): List<SuzekMatchEntity>
    @Query("SELECT * FROM suzek_matches ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekMatchEntity>>
    @Query("SELECT * FROM suzek_matches WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekMatchEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekMatchEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekMatchEntity>)
    @Update
    suspend fun update(row: SuzekMatchEntity)
    @Query("DELETE FROM suzek_matches")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_match_decisions", foreignKeys = [ForeignKey(entity = SuzekMatchEntity::class, parentColumns = ["id"], childColumns = ["matchId"], onDelete = ForeignKey.CASCADE)], indices = [Index(value = ["matchId"])])
data class SuzekMatchDecisionEntity(
    @PrimaryKey val id: String,
    val matchId: String,
    val decision: String,
    val rationale: String,
    val reviewerLabel: String?,
    val decidedAt: Long
)

@Dao
interface SuzekMatchDecisionDao {
    @Query("SELECT * FROM suzek_match_decisions")
    suspend fun getAll(): List<SuzekMatchDecisionEntity>
    @Query("SELECT * FROM suzek_match_decisions ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekMatchDecisionEntity>>
    @Query("SELECT * FROM suzek_match_decisions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekMatchDecisionEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekMatchDecisionEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekMatchDecisionEntity>)
    @Query("DELETE FROM suzek_match_decisions")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_opportunities", foreignKeys = [ForeignKey(entity = SuzekMatchEntity::class, parentColumns = ["id"], childColumns = ["matchId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekEntityEntity::class, parentColumns = ["id"], childColumns = ["demandEntityId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekEntityEntity::class, parentColumns = ["id"], childColumns = ["supplyEntityId"], onDelete = ForeignKey.CASCADE)], indices = [Index(value = ["matchId"], unique = true), Index(value = ["demandEntityId"]), Index(value = ["supplyEntityId"]), Index(value = ["status"]), Index(value = ["domain"])])
data class SuzekOpportunityEntity(
    @PrimaryKey val id: String,
    val matchId: String,
    val domain: String,
    val title: String,
    val demandEntityId: String,
    val supplyEntityId: String,
    val intermediationRole: String,
    val qualificationState: String,
    val nextAction: String,
    val estimatedValueLowMinorUnits: Long?,
    val estimatedValueHighMinorUnits: Long?,
    val currency: String?,
    val estimateBasis: String?,
    val expectedCommissionMinorUnits: Long?,
    val expectedCommissionBasis: String?,
    val valueScore: Double,
    val qualificationScore: Double,
    val qualificationJson: String,
    val stage: String,
    val stageReason: String?,
    val ownerLabel: String?,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface SuzekOpportunityDao {
    @Query("SELECT * FROM suzek_opportunities")
    suspend fun getAll(): List<SuzekOpportunityEntity>
    @Query("SELECT * FROM suzek_opportunities ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekOpportunityEntity>>
    @Query("SELECT * FROM suzek_opportunities WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekOpportunityEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekOpportunityEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekOpportunityEntity>)
    @Update
    suspend fun update(row: SuzekOpportunityEntity)
    @Query("DELETE FROM suzek_opportunities")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_introductions", foreignKeys = [ForeignKey(entity = SuzekOpportunityEntity::class, parentColumns = ["id"], childColumns = ["opportunityId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekEntityEntity::class, parentColumns = ["id"], childColumns = ["demandEntityId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekEntityEntity::class, parentColumns = ["id"], childColumns = ["supplyEntityId"], onDelete = ForeignKey.CASCADE)], indices = [Index(value = ["opportunityId"]), Index(value = ["demandEntityId"]), Index(value = ["supplyEntityId"]), Index(value = ["attributionKey"], unique = true), Index(value = ["status"])])
data class SuzekIntroductionEntity(
    @PrimaryKey val id: String,
    val opportunityId: String,
    val demandEntityId: String,
    val supplyEntityId: String,
    val initiatorLabel: String,
    val channel: String,
    val consentBasis: String,
    val approvedScope: String,
    val draftText: String,
    val draftEvidenceRefsJson: String,
    val approvalPayloadHash: String?,
    val approvedBy: String?,
    val approvedAt: Long?,
    val approvalExpiresAt: Long?,
    val status: String,
    val receiptEvidence: String?,
    val attributionKey: String,
    val outcome: String?,
    val followUpAt: Long?,
    val sentAt: Long?,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface SuzekIntroductionDao {
    @Query("SELECT * FROM suzek_introductions")
    suspend fun getAll(): List<SuzekIntroductionEntity>
    @Query("SELECT * FROM suzek_introductions ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekIntroductionEntity>>
    @Query("SELECT * FROM suzek_introductions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekIntroductionEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekIntroductionEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekIntroductionEntity>)
    @Update
    suspend fun update(row: SuzekIntroductionEntity)
    @Query("DELETE FROM suzek_introductions")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_deals", foreignKeys = [ForeignKey(entity = SuzekOpportunityEntity::class, parentColumns = ["id"], childColumns = ["opportunityId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekIntroductionEntity::class, parentColumns = ["id"], childColumns = ["introductionId"], onDelete = ForeignKey.SET_NULL), ForeignKey(entity = SuzekEntityEntity::class, parentColumns = ["id"], childColumns = ["demandEntityId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekEntityEntity::class, parentColumns = ["id"], childColumns = ["supplyEntityId"], onDelete = ForeignKey.CASCADE)], indices = [Index(value = ["opportunityId"]), Index(value = ["introductionId"]), Index(value = ["demandEntityId"]), Index(value = ["supplyEntityId"]), Index(value = ["stage"])])
data class SuzekDealEntity(
    @PrimaryKey val id: String,
    val opportunityId: String,
    val introductionId: String?,
    val domain: String,
    val title: String,
    val demandEntityId: String,
    val supplyEntityId: String,
    val currency: String?,
    val valueMinorUnits: Long?,
    val valueBasis: String?,
    val stage: String,
    val keyDatesJson: String,
    val milestoneText: String?,
    val outcome: String?,
    val closeReason: String?,
    val evidenceRefsJson: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface SuzekDealDao {
    @Query("SELECT * FROM suzek_deals")
    suspend fun getAll(): List<SuzekDealEntity>
    @Query("SELECT * FROM suzek_deals ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekDealEntity>>
    @Query("SELECT * FROM suzek_deals WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekDealEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekDealEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekDealEntity>)
    @Update
    suspend fun update(row: SuzekDealEntity)
    @Query("DELETE FROM suzek_deals")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_fee_agreements", foreignKeys = [ForeignKey(entity = SuzekOpportunityEntity::class, parentColumns = ["id"], childColumns = ["opportunityId"], onDelete = ForeignKey.SET_NULL), ForeignKey(entity = SuzekDealEntity::class, parentColumns = ["id"], childColumns = ["dealId"], onDelete = ForeignKey.SET_NULL), ForeignKey(entity = SuzekEntityEntity::class, parentColumns = ["id"], childColumns = ["payerEntityId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekEntityEntity::class, parentColumns = ["id"], childColumns = ["payeeEntityId"], onDelete = ForeignKey.SET_NULL), ForeignKey(entity = SuzekFeeAgreementEntity::class, parentColumns = ["id"], childColumns = ["supersedesAgreementId"], onDelete = ForeignKey.SET_NULL)], indices = [Index(value = ["opportunityId"]), Index(value = ["dealId"]), Index(value = ["payerEntityId"]), Index(value = ["payeeEntityId"]), Index(value = ["supersedesAgreementId"]), Index(value = ["status"])])
data class SuzekFeeAgreementEntity(
    @PrimaryKey val id: String,
    val opportunityId: String?,
    val dealId: String?,
    val payerEntityId: String,
    val payeeLabel: String,
    val payeeEntityId: String?,
    val basis: String,
    val amountMinorUnits: Long?,
    val percentageBasisPoints: Int?,
    val currency: String,
    val calculationBase: String,
    val triggerType: String,
    val capMinorUnits: Long?,
    val floorMinorUnits: Long?,
    val protectionUntil: Long?,
    val recurringScope: String?,
    val territory: String?,
    val exclusions: String?,
    val dueTerms: String?,
    val acceptanceState: String,
    val acceptanceEvidence: String?,
    val agreementDate: Long?,
    val status: String,
    val supersedesAgreementId: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface SuzekFeeAgreementDao {
    @Query("SELECT * FROM suzek_fee_agreements")
    suspend fun getAll(): List<SuzekFeeAgreementEntity>
    @Query("SELECT * FROM suzek_fee_agreements ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekFeeAgreementEntity>>
    @Query("SELECT * FROM suzek_fee_agreements WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekFeeAgreementEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekFeeAgreementEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekFeeAgreementEntity>)
    @Update
    suspend fun update(row: SuzekFeeAgreementEntity)
    @Query("DELETE FROM suzek_fee_agreements")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_commission_events", foreignKeys = [ForeignKey(entity = SuzekFeeAgreementEntity::class, parentColumns = ["id"], childColumns = ["feeAgreementId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekDealEntity::class, parentColumns = ["id"], childColumns = ["dealId"], onDelete = ForeignKey.CASCADE), ForeignKey(entity = SuzekCommissionEventEntity::class, parentColumns = ["id"], childColumns = ["correctionOfEventId"], onDelete = ForeignKey.SET_NULL)], indices = [Index(value = ["feeAgreementId"]), Index(value = ["dealId"]), Index(value = ["correctionOfEventId"]), Index(value = ["idempotencyKey"], unique = true), Index(value = ["state"])])
data class SuzekCommissionEventEntity(
    @PrimaryKey val id: String,
    val feeAgreementId: String,
    val dealId: String,
    val triggerType: String,
    val triggerEvidence: String,
    val calculationInputsJson: String,
    val amountMinorUnits: Long,
    val currency: String,
    val state: String,
    val invoiceRef: String?,
    val paymentRef: String?,
    val occurredAt: Long,
    val correctionOfEventId: String?,
    val idempotencyKey: String,
    val createdAt: Long
)

@Dao
interface SuzekCommissionEventDao {
    @Query("SELECT * FROM suzek_commission_events")
    suspend fun getAll(): List<SuzekCommissionEventEntity>
    @Query("SELECT * FROM suzek_commission_events ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekCommissionEventEntity>>
    @Query("SELECT * FROM suzek_commission_events WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekCommissionEventEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekCommissionEventEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekCommissionEventEntity>)
    @Query("DELETE FROM suzek_commission_events")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_agent_messages", indices = [Index(value = ["idempotencyKey"], unique = true), Index(value = ["operationId"]), Index(value = ["taskId"]), Index(value = ["runId"]), Index(value = ["status"]), Index(value = ["direction"])])
data class SuzekAgentMessageEntity(
    @PrimaryKey val id: String,
    val direction: String,
    val messageType: String,
    val operationId: String,
    val taskId: String,
    val runId: String,
    val schemaVersion: Int,
    val actorId: String,
    val scope: String,
    val idempotencyKey: String,
    val payloadJson: String,
    val payloadHash: String,
    val evidenceRefsJson: String,
    val status: String,
    val approvalRecipient: String?,
    val approvalChannel: String?,
    val approvalExpiresAt: Long?,
    val errorText: String?,
    val createdAt: Long,
    val processedAt: Long?
)

@Dao
interface SuzekAgentMessageDao {
    @Query("SELECT * FROM suzek_agent_messages")
    suspend fun getAll(): List<SuzekAgentMessageEntity>
    @Query("SELECT * FROM suzek_agent_messages ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekAgentMessageEntity>>
    @Query("SELECT * FROM suzek_agent_messages WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekAgentMessageEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekAgentMessageEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekAgentMessageEntity>)
    @Update
    suspend fun update(row: SuzekAgentMessageEntity)
    @Query("DELETE FROM suzek_agent_messages")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_graph_events", indices = [Index(value = ["subjectType", "subjectId"]), Index(value = ["eventType"]), Index(value = ["occurredAt"]), Index(value = ["idempotencyKey"], unique = true)])
data class SuzekGraphEventEntity(
    @PrimaryKey val id: String,
    val eventType: String,
    val subjectType: String,
    val subjectId: String,
    val actorKind: String,
    val actorId: String,
    val operationId: String?,
    val runId: String?,
    val beforeState: String?,
    val afterState: String?,
    val summary: String,
    val evidenceRefsJson: String,
    val idempotencyKey: String?,
    val result: String,
    val occurredAt: Long,
    val recordedAt: Long
)

@Dao
interface SuzekGraphEventDao {
    @Query("SELECT * FROM suzek_graph_events")
    suspend fun getAll(): List<SuzekGraphEventEntity>
    @Query("SELECT * FROM suzek_graph_events ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekGraphEventEntity>>
    @Query("SELECT * FROM suzek_graph_events WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekGraphEventEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekGraphEventEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekGraphEventEntity>)
    @Query("DELETE FROM suzek_graph_events")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_source_instances", indices = [Index(value = ["sourceKey"], unique = true), Index(value = ["status"]), Index(value = ["family"])])
data class SuzekSourceInstanceEntity(
    @PrimaryKey val id: String,
    val sourceKey: String,
    val displayName: String,
    val family: String,
    val adapterId: String?,
    val status: String,
    val accessBasis: String,
    val capabilityJson: String,
    val lastRunAt: Long?,
    val lastError: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface SuzekSourceInstanceDao {
    @Query("SELECT * FROM suzek_source_instances")
    suspend fun getAll(): List<SuzekSourceInstanceEntity>
    @Query("SELECT * FROM suzek_source_instances ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekSourceInstanceEntity>>
    @Query("SELECT * FROM suzek_source_instances WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekSourceInstanceEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekSourceInstanceEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekSourceInstanceEntity>)
    @Update
    suspend fun update(row: SuzekSourceInstanceEntity)
    @Query("DELETE FROM suzek_source_instances")
    suspend fun deleteAll()
}

@Entity(tableName = "suzek_missing_side_tasks", foreignKeys = [ForeignKey(entity = SuzekNeedEntity::class, parentColumns = ["id"], childColumns = ["needId"], onDelete = ForeignKey.SET_NULL), ForeignKey(entity = SuzekCapabilityEntity::class, parentColumns = ["id"], childColumns = ["capabilityId"], onDelete = ForeignKey.SET_NULL)], indices = [Index(value = ["needId"]), Index(value = ["capabilityId"]), Index(value = ["status"]), Index(value = ["direction"])])
data class SuzekMissingSideTaskEntity(
    @PrimaryKey val id: String,
    val direction: String,
    val domain: String,
    val needId: String?,
    val capabilityId: String?,
    val objective: String,
    val strategyRef: String?,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface SuzekMissingSideTaskDao {
    @Query("SELECT * FROM suzek_missing_side_tasks")
    suspend fun getAll(): List<SuzekMissingSideTaskEntity>
    @Query("SELECT * FROM suzek_missing_side_tasks ORDER BY id ASC")
    fun observeAll(): Flow<List<SuzekMissingSideTaskEntity>>
    @Query("SELECT * FROM suzek_missing_side_tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SuzekMissingSideTaskEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(row: SuzekMissingSideTaskEntity)
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<SuzekMissingSideTaskEntity>)
    @Update
    suspend fun update(row: SuzekMissingSideTaskEntity)
    @Query("DELETE FROM suzek_missing_side_tasks")
    suspend fun deleteAll()
}

/** Adds the SUZEK universal graph tables without rewriting existing records. */
val MIGRATION_17_18 = object : Migration(17, 18) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_entities` (`id` TEXT NOT NULL, `entityType` TEXT NOT NULL, `displayName` TEXT NOT NULL, `normalizedName` TEXT NOT NULL, `aliasesJson` TEXT NOT NULL, `identityKeysJson` TEXT NOT NULL, `locale` TEXT, `privacyScope` TEXT NOT NULL, `lifecycleStatus` TEXT NOT NULL, `contactRoute` TEXT, `contactPermission` TEXT NOT NULL, `category` TEXT, `geographyLabel` TEXT, `country` TEXT, `language` TEXT, `ownerLabel` TEXT, `nextAction` TEXT, `sourcePosition` TEXT NOT NULL, `sourcePositionReason` TEXT, `qualificationScore` REAL NOT NULL, `qualificationJson` TEXT NOT NULL, `legacyRefType` TEXT, `legacyRefId` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_entities_entityType` ON `suzek_entities` (`entityType`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_entities_sourcePosition` ON `suzek_entities` (`sourcePosition`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_entities_normalizedName` ON `suzek_entities` (`normalizedName`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_suzek_entities_legacyRefType_legacyRefId` ON `suzek_entities` (`legacyRefType`, `legacyRefId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_entities_updatedAt` ON `suzek_entities` (`updatedAt`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_entity_roles` (`id` TEXT NOT NULL, `entityId` TEXT NOT NULL, `role` TEXT NOT NULL, `contextEntityId` TEXT, `contextLabel` TEXT, `validFrom` INTEGER, `validTo` INTEGER, `confidence` REAL NOT NULL, `verificationState` TEXT NOT NULL, `evidenceRefsJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`entityId`) REFERENCES `suzek_entities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`contextEntityId`) REFERENCES `suzek_entities`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_entity_roles_entityId` ON `suzek_entity_roles` (`entityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_entity_roles_contextEntityId` ON `suzek_entity_roles` (`contextEntityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_entity_roles_role` ON `suzek_entity_roles` (`role`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_observations` (`id` TEXT NOT NULL, `sourceInstanceId` TEXT NOT NULL, `externalItemId` TEXT NOT NULL, `url` TEXT, `title` TEXT NOT NULL, `rawContent` TEXT NOT NULL, `excerpt` TEXT NOT NULL, `authorLabel` TEXT, `publishedAt` INTEGER, `capturedAt` INTEGER NOT NULL, `contentHash` TEXT NOT NULL, `language` TEXT, `parserVersion` TEXT NOT NULL, `captureRunId` TEXT, `accessBasis` TEXT NOT NULL, `retentionNote` TEXT, `supersedesObservationId` TEXT, `legacyRefType` TEXT, `legacyRefId` TEXT, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`supersedesObservationId`) REFERENCES `suzek_observations`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_suzek_observations_sourceInstanceId_externalItemId_contentHash` ON `suzek_observations` (`sourceInstanceId`, `externalItemId`, `contentHash`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_observations_contentHash` ON `suzek_observations` (`contentHash`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_observations_capturedAt` ON `suzek_observations` (`capturedAt`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_suzek_observations_legacyRefType_legacyRefId` ON `suzek_observations` (`legacyRefType`, `legacyRefId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_observations_supersedesObservationId` ON `suzek_observations` (`supersedesObservationId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_claims` (`id` TEXT NOT NULL, `subjectEntityId` TEXT NOT NULL, `predicate` TEXT NOT NULL, `rawValue` TEXT NOT NULL, `normalizedValue` TEXT, `dataType` TEXT NOT NULL, `unit` TEXT, `currency` TEXT, `validFrom` INTEGER, `validTo` INTEGER, `observationId` TEXT, `extractorId` TEXT NOT NULL, `extractorVersion` TEXT NOT NULL, `confidence` REAL NOT NULL, `claimClass` TEXT NOT NULL, `verificationStatus` TEXT NOT NULL, `reviewerDecision` TEXT, `supersedesClaimId` TEXT, `legacyRefType` TEXT, `legacyRefId` TEXT, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`subjectEntityId`) REFERENCES `suzek_entities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`observationId`) REFERENCES `suzek_observations`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL, FOREIGN KEY(`supersedesClaimId`) REFERENCES `suzek_claims`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_claims_subjectEntityId` ON `suzek_claims` (`subjectEntityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_claims_observationId` ON `suzek_claims` (`observationId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_claims_supersedesClaimId` ON `suzek_claims` (`supersedesClaimId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_claims_claimClass` ON `suzek_claims` (`claimClass`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_suzek_claims_legacyRefType_legacyRefId` ON `suzek_claims` (`legacyRefType`, `legacyRefId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_relationships` (`id` TEXT NOT NULL, `fromEntityId` TEXT NOT NULL, `relationshipType` TEXT NOT NULL, `toEntityId` TEXT NOT NULL, `contextLabel` TEXT, `validFrom` INTEGER, `validTo` INTEGER, `provenanceKind` TEXT NOT NULL, `confidence` REAL NOT NULL, `resolutionState` TEXT NOT NULL, `evidenceRefsJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`fromEntityId`) REFERENCES `suzek_entities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`toEntityId`) REFERENCES `suzek_entities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_relationships_fromEntityId` ON `suzek_relationships` (`fromEntityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_relationships_toEntityId` ON `suzek_relationships` (`toEntityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_relationships_relationshipType` ON `suzek_relationships` (`relationshipType`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_needs` (`id` TEXT NOT NULL, `ownerEntityId` TEXT NOT NULL, `domain` TEXT NOT NULL, `title` TEXT NOT NULL, `originalWording` TEXT NOT NULL, `desiredOutcome` TEXT NOT NULL, `constraintsJson` TEXT NOT NULL, `attributesJson` TEXT NOT NULL, `urgency` TEXT, `locationLabel` TEXT, `country` TEXT, `quantityText` TEXT, `budgetMinorUnits` INTEGER, `currency` TEXT, `estimatedValueLowMinorUnits` INTEGER, `estimatedValueHighMinorUnits` INTEGER, `estimateBasis` TEXT, `valueScore` REAL NOT NULL, `category` TEXT, `language` TEXT, `ownerLabel` TEXT, `nextAction` TEXT, `deadlineAt` INTEGER, `status` TEXT NOT NULL, `authorityState` TEXT NOT NULL, `consentState` TEXT NOT NULL, `sourceObservationId` TEXT, `legacyRefType` TEXT, `legacyRefId` TEXT, `expiresAt` INTEGER, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`ownerEntityId`) REFERENCES `suzek_entities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`sourceObservationId`) REFERENCES `suzek_observations`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_needs_ownerEntityId` ON `suzek_needs` (`ownerEntityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_needs_domain` ON `suzek_needs` (`domain`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_needs_status` ON `suzek_needs` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_needs_sourceObservationId` ON `suzek_needs` (`sourceObservationId`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_suzek_needs_legacyRefType_legacyRefId` ON `suzek_needs` (`legacyRefType`, `legacyRefId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_capabilities` (`id` TEXT NOT NULL, `providerEntityId` TEXT NOT NULL, `domain` TEXT NOT NULL, `title` TEXT NOT NULL, `originalWording` TEXT NOT NULL, `attributesJson` TEXT NOT NULL, `capacityText` TEXT, `availabilityText` TEXT, `geographyLabel` TEXT, `country` TEXT, `proofRefsJson` TEXT NOT NULL, `constraintsJson` TEXT NOT NULL, `category` TEXT, `language` TEXT, `estimatedValueLowMinorUnits` INTEGER, `estimatedValueHighMinorUnits` INTEGER, `estimateBasis` TEXT, `valueScore` REAL NOT NULL, `ownerLabel` TEXT, `nextAction` TEXT, `status` TEXT NOT NULL, `verificationState` TEXT NOT NULL, `consentState` TEXT NOT NULL, `sourceObservationId` TEXT, `legacyRefType` TEXT, `legacyRefId` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`providerEntityId`) REFERENCES `suzek_entities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`sourceObservationId`) REFERENCES `suzek_observations`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_capabilities_providerEntityId` ON `suzek_capabilities` (`providerEntityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_capabilities_domain` ON `suzek_capabilities` (`domain`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_capabilities_status` ON `suzek_capabilities` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_capabilities_sourceObservationId` ON `suzek_capabilities` (`sourceObservationId`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_suzek_capabilities_legacyRefType_legacyRefId` ON `suzek_capabilities` (`legacyRefType`, `legacyRefId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_offers` (`id` TEXT NOT NULL, `providerEntityId` TEXT NOT NULL, `capabilityId` TEXT, `needId` TEXT, `domain` TEXT NOT NULL, `title` TEXT NOT NULL, `scopeText` TEXT NOT NULL, `lineItemsJson` TEXT NOT NULL, `termsText` TEXT, `priceMinorUnits` INTEGER, `currency` TEXT, `validUntil` INTEGER, `availabilityText` TEXT, `exclusionsText` TEXT, `status` TEXT NOT NULL, `evidenceRefsJson` TEXT NOT NULL, `valueScore` REAL NOT NULL, `legacyRefType` TEXT, `legacyRefId` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`providerEntityId`) REFERENCES `suzek_entities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`capabilityId`) REFERENCES `suzek_capabilities`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL, FOREIGN KEY(`needId`) REFERENCES `suzek_needs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_offers_providerEntityId` ON `suzek_offers` (`providerEntityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_offers_capabilityId` ON `suzek_offers` (`capabilityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_offers_needId` ON `suzek_offers` (`needId`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_suzek_offers_legacyRefType_legacyRefId` ON `suzek_offers` (`legacyRefType`, `legacyRefId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_matches` (`id` TEXT NOT NULL, `needId` TEXT NOT NULL, `capabilityId` TEXT, `offerId` TEXT, `domain` TEXT NOT NULL, `ruleSetVersion` TEXT NOT NULL, `criteriaJson` TEXT NOT NULL, `scoreComponentsJson` TEXT NOT NULL, `totalScore` REAL NOT NULL, `valueScore` REAL NOT NULL, `state` TEXT NOT NULL, `evidenceRefsJson` TEXT NOT NULL, `freshnessAt` INTEGER NOT NULL, `reviewerDecision` TEXT, `reviewerNote` TEXT, `reviewedAt` INTEGER, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`needId`) REFERENCES `suzek_needs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`capabilityId`) REFERENCES `suzek_capabilities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`offerId`) REFERENCES `suzek_offers`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_matches_needId` ON `suzek_matches` (`needId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_matches_capabilityId` ON `suzek_matches` (`capabilityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_matches_offerId` ON `suzek_matches` (`offerId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_matches_state` ON `suzek_matches` (`state`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_matches_domain` ON `suzek_matches` (`domain`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_match_decisions` (`id` TEXT NOT NULL, `matchId` TEXT NOT NULL, `decision` TEXT NOT NULL, `rationale` TEXT NOT NULL, `reviewerLabel` TEXT, `decidedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`matchId`) REFERENCES `suzek_matches`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_match_decisions_matchId` ON `suzek_match_decisions` (`matchId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_opportunities` (`id` TEXT NOT NULL, `matchId` TEXT NOT NULL, `domain` TEXT NOT NULL, `title` TEXT NOT NULL, `demandEntityId` TEXT NOT NULL, `supplyEntityId` TEXT NOT NULL, `intermediationRole` TEXT NOT NULL, `qualificationState` TEXT NOT NULL, `nextAction` TEXT NOT NULL, `estimatedValueLowMinorUnits` INTEGER, `estimatedValueHighMinorUnits` INTEGER, `currency` TEXT, `estimateBasis` TEXT, `expectedCommissionMinorUnits` INTEGER, `expectedCommissionBasis` TEXT, `valueScore` REAL NOT NULL, `qualificationScore` REAL NOT NULL, `qualificationJson` TEXT NOT NULL, `stage` TEXT NOT NULL, `stageReason` TEXT, `ownerLabel` TEXT, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`matchId`) REFERENCES `suzek_matches`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`demandEntityId`) REFERENCES `suzek_entities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`supplyEntityId`) REFERENCES `suzek_entities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_suzek_opportunities_matchId` ON `suzek_opportunities` (`matchId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_opportunities_demandEntityId` ON `suzek_opportunities` (`demandEntityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_opportunities_supplyEntityId` ON `suzek_opportunities` (`supplyEntityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_opportunities_status` ON `suzek_opportunities` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_opportunities_domain` ON `suzek_opportunities` (`domain`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_introductions` (`id` TEXT NOT NULL, `opportunityId` TEXT NOT NULL, `demandEntityId` TEXT NOT NULL, `supplyEntityId` TEXT NOT NULL, `initiatorLabel` TEXT NOT NULL, `channel` TEXT NOT NULL, `consentBasis` TEXT NOT NULL, `approvedScope` TEXT NOT NULL, `draftText` TEXT NOT NULL, `draftEvidenceRefsJson` TEXT NOT NULL, `approvalPayloadHash` TEXT, `approvedBy` TEXT, `approvedAt` INTEGER, `approvalExpiresAt` INTEGER, `status` TEXT NOT NULL, `receiptEvidence` TEXT, `attributionKey` TEXT NOT NULL, `outcome` TEXT, `followUpAt` INTEGER, `sentAt` INTEGER, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`opportunityId`) REFERENCES `suzek_opportunities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`demandEntityId`) REFERENCES `suzek_entities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`supplyEntityId`) REFERENCES `suzek_entities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_introductions_opportunityId` ON `suzek_introductions` (`opportunityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_introductions_demandEntityId` ON `suzek_introductions` (`demandEntityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_introductions_supplyEntityId` ON `suzek_introductions` (`supplyEntityId`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_suzek_introductions_attributionKey` ON `suzek_introductions` (`attributionKey`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_introductions_status` ON `suzek_introductions` (`status`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_deals` (`id` TEXT NOT NULL, `opportunityId` TEXT NOT NULL, `introductionId` TEXT, `domain` TEXT NOT NULL, `title` TEXT NOT NULL, `demandEntityId` TEXT NOT NULL, `supplyEntityId` TEXT NOT NULL, `currency` TEXT, `valueMinorUnits` INTEGER, `valueBasis` TEXT, `stage` TEXT NOT NULL, `keyDatesJson` TEXT NOT NULL, `milestoneText` TEXT, `outcome` TEXT, `closeReason` TEXT, `evidenceRefsJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`opportunityId`) REFERENCES `suzek_opportunities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`introductionId`) REFERENCES `suzek_introductions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL, FOREIGN KEY(`demandEntityId`) REFERENCES `suzek_entities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`supplyEntityId`) REFERENCES `suzek_entities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_deals_opportunityId` ON `suzek_deals` (`opportunityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_deals_introductionId` ON `suzek_deals` (`introductionId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_deals_demandEntityId` ON `suzek_deals` (`demandEntityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_deals_supplyEntityId` ON `suzek_deals` (`supplyEntityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_deals_stage` ON `suzek_deals` (`stage`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_fee_agreements` (`id` TEXT NOT NULL, `opportunityId` TEXT, `dealId` TEXT, `payerEntityId` TEXT NOT NULL, `payeeLabel` TEXT NOT NULL, `payeeEntityId` TEXT, `basis` TEXT NOT NULL, `amountMinorUnits` INTEGER, `percentageBasisPoints` INTEGER, `currency` TEXT NOT NULL, `calculationBase` TEXT NOT NULL, `triggerType` TEXT NOT NULL, `capMinorUnits` INTEGER, `floorMinorUnits` INTEGER, `protectionUntil` INTEGER, `recurringScope` TEXT, `territory` TEXT, `exclusions` TEXT, `dueTerms` TEXT, `acceptanceState` TEXT NOT NULL, `acceptanceEvidence` TEXT, `agreementDate` INTEGER, `status` TEXT NOT NULL, `supersedesAgreementId` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`opportunityId`) REFERENCES `suzek_opportunities`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL, FOREIGN KEY(`dealId`) REFERENCES `suzek_deals`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL, FOREIGN KEY(`payerEntityId`) REFERENCES `suzek_entities`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`payeeEntityId`) REFERENCES `suzek_entities`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL, FOREIGN KEY(`supersedesAgreementId`) REFERENCES `suzek_fee_agreements`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_fee_agreements_opportunityId` ON `suzek_fee_agreements` (`opportunityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_fee_agreements_dealId` ON `suzek_fee_agreements` (`dealId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_fee_agreements_payerEntityId` ON `suzek_fee_agreements` (`payerEntityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_fee_agreements_payeeEntityId` ON `suzek_fee_agreements` (`payeeEntityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_fee_agreements_supersedesAgreementId` ON `suzek_fee_agreements` (`supersedesAgreementId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_fee_agreements_status` ON `suzek_fee_agreements` (`status`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_commission_events` (`id` TEXT NOT NULL, `feeAgreementId` TEXT NOT NULL, `dealId` TEXT NOT NULL, `triggerType` TEXT NOT NULL, `triggerEvidence` TEXT NOT NULL, `calculationInputsJson` TEXT NOT NULL, `amountMinorUnits` INTEGER NOT NULL, `currency` TEXT NOT NULL, `state` TEXT NOT NULL, `invoiceRef` TEXT, `paymentRef` TEXT, `occurredAt` INTEGER NOT NULL, `correctionOfEventId` TEXT, `idempotencyKey` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`feeAgreementId`) REFERENCES `suzek_fee_agreements`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`dealId`) REFERENCES `suzek_deals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`correctionOfEventId`) REFERENCES `suzek_commission_events`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_commission_events_feeAgreementId` ON `suzek_commission_events` (`feeAgreementId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_commission_events_dealId` ON `suzek_commission_events` (`dealId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_commission_events_correctionOfEventId` ON `suzek_commission_events` (`correctionOfEventId`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_suzek_commission_events_idempotencyKey` ON `suzek_commission_events` (`idempotencyKey`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_commission_events_state` ON `suzek_commission_events` (`state`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_agent_messages` (`id` TEXT NOT NULL, `direction` TEXT NOT NULL, `messageType` TEXT NOT NULL, `operationId` TEXT NOT NULL, `taskId` TEXT NOT NULL, `runId` TEXT NOT NULL, `schemaVersion` INTEGER NOT NULL, `actorId` TEXT NOT NULL, `scope` TEXT NOT NULL, `idempotencyKey` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, `payloadHash` TEXT NOT NULL, `evidenceRefsJson` TEXT NOT NULL, `status` TEXT NOT NULL, `approvalRecipient` TEXT, `approvalChannel` TEXT, `approvalExpiresAt` INTEGER, `errorText` TEXT, `createdAt` INTEGER NOT NULL, `processedAt` INTEGER, PRIMARY KEY(`id`))")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_suzek_agent_messages_idempotencyKey` ON `suzek_agent_messages` (`idempotencyKey`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_agent_messages_operationId` ON `suzek_agent_messages` (`operationId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_agent_messages_taskId` ON `suzek_agent_messages` (`taskId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_agent_messages_runId` ON `suzek_agent_messages` (`runId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_agent_messages_status` ON `suzek_agent_messages` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_agent_messages_direction` ON `suzek_agent_messages` (`direction`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_graph_events` (`id` TEXT NOT NULL, `eventType` TEXT NOT NULL, `subjectType` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `actorKind` TEXT NOT NULL, `actorId` TEXT NOT NULL, `operationId` TEXT, `runId` TEXT, `beforeState` TEXT, `afterState` TEXT, `summary` TEXT NOT NULL, `evidenceRefsJson` TEXT NOT NULL, `idempotencyKey` TEXT, `result` TEXT NOT NULL, `occurredAt` INTEGER NOT NULL, `recordedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_graph_events_subjectType_subjectId` ON `suzek_graph_events` (`subjectType`, `subjectId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_graph_events_eventType` ON `suzek_graph_events` (`eventType`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_graph_events_occurredAt` ON `suzek_graph_events` (`occurredAt`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_suzek_graph_events_idempotencyKey` ON `suzek_graph_events` (`idempotencyKey`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_source_instances` (`id` TEXT NOT NULL, `sourceKey` TEXT NOT NULL, `displayName` TEXT NOT NULL, `family` TEXT NOT NULL, `adapterId` TEXT, `status` TEXT NOT NULL, `accessBasis` TEXT NOT NULL, `capabilityJson` TEXT NOT NULL, `lastRunAt` INTEGER, `lastError` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_suzek_source_instances_sourceKey` ON `suzek_source_instances` (`sourceKey`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_source_instances_status` ON `suzek_source_instances` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_source_instances_family` ON `suzek_source_instances` (`family`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `suzek_missing_side_tasks` (`id` TEXT NOT NULL, `direction` TEXT NOT NULL, `domain` TEXT NOT NULL, `needId` TEXT, `capabilityId` TEXT, `objective` TEXT NOT NULL, `strategyRef` TEXT, `status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`needId`) REFERENCES `suzek_needs`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL, FOREIGN KEY(`capabilityId`) REFERENCES `suzek_capabilities`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_missing_side_tasks_needId` ON `suzek_missing_side_tasks` (`needId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_missing_side_tasks_capabilityId` ON `suzek_missing_side_tasks` (`capabilityId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_missing_side_tasks_status` ON `suzek_missing_side_tasks` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suzek_missing_side_tasks_direction` ON `suzek_missing_side_tasks` (`direction`)")
    }
}
