package com.yusufculcu.trader.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

object CaptureReviewState {
    const val UNCLASSIFIED = "UNCLASSIFIED"
    const val IN_REVIEW = "IN_REVIEW"
    const val RESOLVED = "RESOLVED"
    const val DISMISSED = "DISMISSED"
    val ALL = setOf(UNCLASSIFIED, IN_REVIEW, RESOLVED, DISMISSED)
}

object CaptureSourceKind {
    const val MANUAL = "MANUAL"
    const val ANDROID_SHARE_TEXT = "ANDROID_SHARE_TEXT"
    const val ANDROID_SHARE_URL = "ANDROID_SHARE_URL"
    const val TRADER_BROWSER = "TRADER_BROWSER"
    const val MEMO_BROWSER = "MEMO_BROWSER"
    const val DISCOVERY = "DISCOVERY"
    const val FILE_IMPORT = "FILE_IMPORT"
    const val OTHER_KNOWN = "OTHER_KNOWN"
    val ALL = setOf(MANUAL, ANDROID_SHARE_TEXT, ANDROID_SHARE_URL, TRADER_BROWSER, MEMO_BROWSER, DISCOVERY, FILE_IMPORT, OTHER_KNOWN)
}

object CaptureDestinationType {
    const val PROBLEM_CASE = "PROBLEM_CASE"
    const val EVIDENCE = "EVIDENCE"
    val ALL = setOf(PROBLEM_CASE, EVIDENCE)
}

/**
 * Immutable source payload plus an explicit, reviewable disposition.
 * Destination fields are intentionally polymorphic and validated by the repository/backup boundary.
 */
@Entity(
    tableName = "captures",
    indices = [
        Index(value = ["capturedAt"]),
        Index(value = ["reviewState"]),
        Index(value = ["payloadHash"])
    ]
)
data class CaptureEntity(
    @PrimaryKey val id: String,
    val schemaVersion: Int,
    val sourceKind: String,
    val sourceUri: String?,
    val sourceLabel: String?,
    val titleAtCapture: String?,
    val rawText: String,
    val payloadHash: String,
    val capturedAt: Long,
    val reviewState: String,
    val destinationType: String?,
    val destinationId: String?,
    val reviewedTitle: String?,
    val reviewedText: String?,
    val reviewedAt: Long?,
    val dismissedAt: Long?,
    val dispositionNote: String?
)

@Dao
interface CaptureDao {
    @Query("SELECT * FROM captures WHERE reviewState IN ('UNCLASSIFIED', 'IN_REVIEW') ORDER BY capturedAt DESC, id ASC")
    fun observePending(): Flow<List<CaptureEntity>>

    @Query("SELECT * FROM captures ORDER BY capturedAt DESC, id ASC")
    suspend fun getAll(): List<CaptureEntity>

    @Query("SELECT * FROM captures WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CaptureEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(capture: CaptureEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(captures: List<CaptureEntity>)

    @Update
    suspend fun update(capture: CaptureEntity)

    @Query("DELETE FROM captures")
    suspend fun deleteAll()
}
