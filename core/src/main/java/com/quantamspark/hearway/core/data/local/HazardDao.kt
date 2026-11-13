package com.quantamspark.hearway.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.quantamspark.hearway.core.model.HazardConfirmationEntity
import com.quantamspark.hearway.core.model.HazardEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HazardDao {

    @Query(
        """
        SELECT * FROM corridor_hazards
        WHERE isDemoData = :isDemoMode
        ORDER BY confirmationsCount DESC, lastUpdatedEpoch DESC
        """
    )
    fun observeAllHazardsByMode(isDemoMode: Boolean): Flow<List<HazardEntity>>

    @Query(
        """
        SELECT * FROM corridor_hazards
        WHERE isDemoData = :isDemoMode
          AND latitude BETWEEN :minLat AND :maxLat
          AND longitude BETWEEN :minLon AND :maxLon
        ORDER BY confirmationsCount DESC, lastUpdatedEpoch DESC
        """
    )
    suspend fun getHazardsInBoundingBox(
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
        isDemoMode: Boolean
    ): List<HazardEntity>

    @Query("SELECT * FROM corridor_hazards WHERE hazardId = :hazardId LIMIT 1")
    suspend fun getHazardById(hazardId: String): HazardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHazards(hazards: List<HazardEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHazard(hazard: HazardEntity)

    @Query(
        """
        UPDATE corridor_hazards
        SET confirmationsCount = confirmationsCount + 1,
            isVerified = CASE WHEN (confirmationsCount + 1) >= 3 THEN 1 ELSE isVerified END,
            verifiedBy = CASE
                WHEN verifiedBy = 'DEV_FLAG' THEN 'DEV_FLAG'
                WHEN (confirmationsCount + 1) >= 3 THEN 'COMMUNITY_CONSENSUS'
                ELSE verifiedBy
            END,
            lastUpdatedEpoch = :updatedAt
        WHERE hazardId = :hazardId
        """
    )
    suspend fun incrementHazardConfirmation(hazardId: String, updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT * FROM corridor_hazards ORDER BY confirmationsCount DESC, lastUpdatedEpoch DESC")
    fun observeAllActiveHazards(): Flow<List<HazardEntity>>

    @Query("SELECT * FROM corridor_hazards ORDER BY confirmationsCount DESC, lastUpdatedEpoch DESC")
    suspend fun getAllActiveHazardsSnapshot(): List<HazardEntity>

    @Query(
        """
        UPDATE corridor_hazards
        SET confirmationsCount = confirmationsCount + 1,
            isVerified = CASE WHEN (confirmationsCount + 1) >= 3 THEN 1 ELSE isVerified END,
            lastUpdatedEpoch = :updatedAt
        WHERE hazardId = :hazardId
        """
    )
    suspend fun incrementConfirmationCount(hazardId: String, updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT COUNT(*) FROM corridor_hazards WHERE isDemoData = :isDemoMode")
    suspend fun countHazardsForMode(isDemoMode: Boolean): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertConfirmation(confirmation: HazardConfirmationEntity): Long

    @Query("SELECT COUNT(*) FROM hazard_confirmations WHERE hazardId = :hazardId AND deviceHash = :deviceHash")
    suspend fun hasDeviceConfirmed(hazardId: String, deviceHash: String): Int

    @Query("SELECT COUNT(*) FROM hazard_confirmations WHERE hazardId = :hazardId")
    suspend fun getConfirmationCount(hazardId: String): Int

    @Transaction
    suspend fun confirmHazardAntiSpoof(
        hazardId: String,
        deviceHash: String,
        updatedAt: Long = System.currentTimeMillis()
    ): Boolean {
        val inserted = insertConfirmation(
            HazardConfirmationEntity(
                hazardId = hazardId,
                deviceHash = deviceHash,
                confirmedAtEpoch = updatedAt
            )
        )
        return if (inserted > 0) {
            incrementConfirmationCount(hazardId, updatedAt)
            true
        } else {
            false
        }
    }

    @Query("DELETE FROM corridor_hazards")
    suspend fun clearAllHazards()
}
