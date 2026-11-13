package com.quantamspark.hearway.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HazardDao {

    @Query("SELECT * FROM corridor_hazards ORDER BY updated_at DESC")
    fun observeAllActiveHazards(): Flow<List<HazardEntity>>

    @Query("SELECT * FROM corridor_hazards WHERE is_verified = 1 ORDER BY updated_at DESC")
    fun observeVerifiedHazardsOnly(): Flow<List<HazardEntity>>

    @Query("SELECT * FROM corridor_hazards")
    suspend fun getAllActiveHazardsSnapshot(): List<HazardEntity>

    @Query("SELECT * FROM corridor_hazards WHERE is_synced_to_cloud = 0")
    suspend fun getUnsyncedHazardsSnapshot(): List<HazardEntity>

    @Query("UPDATE corridor_hazards SET is_synced_to_cloud = 1 WHERE hazard_id = :hazardId")
    suspend fun markHazardSyncedToCloud(hazardId: String)

    @Query("SELECT * FROM corridor_hazards WHERE hazard_id = :hazardId LIMIT 1")
    suspend fun getHazardById(hazardId: String): HazardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHazards(hazards: List<HazardEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSingleHazard(hazard: HazardEntity)

    @Query(
        """
        UPDATE corridor_hazards 
        SET confirmations_count = confirmations_count + 1,
            is_verified = CASE WHEN (confirmations_count + 1) >= 3 THEN 1 ELSE is_verified END,
            is_synced_to_cloud = 0,
            updated_at = :updatedAt
        WHERE hazard_id = :hazardId
        """
    )
    suspend fun incrementConfirmationCount(hazardId: String, updatedAt: Long)

    @Query(
        """
        UPDATE corridor_hazards 
        SET imu_jolt_count = imu_jolt_count + 1,
            is_verified = CASE WHEN (imu_jolt_count + 1) >= 3 THEN 1 ELSE is_verified END,
            is_synced_to_cloud = 0,
            updated_at = :updatedAt
        WHERE hazard_id = :hazardId
        """
    )
    suspend fun incrementImuJoltCount(hazardId: String, updatedAt: Long)

    @Query(
        """
        UPDATE corridor_hazards 
        SET ghost_brake_count = ghost_brake_count + 1,
            is_synced_to_cloud = 0,
            updated_at = :updatedAt
        WHERE hazard_id = :hazardId
        """
    )
    suspend fun incrementGhostBrakeCount(hazardId: String, updatedAt: Long)

    @Query("DELETE FROM corridor_hazards WHERE is_verified = 0 AND is_synced_to_cloud = 1 AND updated_at < :cutoffMillis")
    suspend fun deleteStaleUnverifiedHazards(cutoffMillis: Long)

    @Query("DELETE FROM corridor_hazards")
    suspend fun clearAllHazards()
}
