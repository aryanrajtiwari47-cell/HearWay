package com.quantamspark.hearway.core.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "corridor_hazards")
data class HazardEntity(
    @PrimaryKey
    @ColumnInfo(name = "hazard_id")
    val hazardId: String,

    @ColumnInfo(name = "latitude")
    val latitude: Double,

    @ColumnInfo(name = "longitude")
    val longitude: Double,

    @ColumnInfo(name = "highway_code")
    val highwayCode: String,

    @ColumnInfo(name = "hazard_type")
    val hazardType: String,

    @ColumnInfo(name = "severity")
    val severity: String,

    @ColumnInfo(name = "description")
    val description: String,

    @ColumnInfo(name = "confirmations_count")
    val confirmationsCount: Int = 1,

    @ColumnInfo(name = "imu_jolt_count", defaultValue = "1")
    val imuJoltCount: Int = 1,

    @ColumnInfo(name = "ghost_brake_count", defaultValue = "0")
    val ghostBrakeCount: Int = 0,

    @ColumnInfo(name = "is_verified")
    val isVerified: Boolean = false,

    @ColumnInfo(name = "is_developer_preference")
    val isDeveloperPersonalPreference: Boolean = false,

    @ColumnInfo(name = "is_synced_to_cloud")
    val isSyncedToCloud: Boolean = true,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)
