package com.quantamspark.hearway.core.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.google.gson.annotations.SerializedName

@Entity(tableName = "corridor_hazards")
data class HazardEntity(
    @PrimaryKey
    @ColumnInfo(name = "hazardId")
    @SerializedName("hazard_id", alternate = ["id"])
    val hazardId: String,

    @ColumnInfo(name = "highwayCode")
    @SerializedName("highway_code")
    val highwayCode: String = "NH-5",

    @ColumnInfo(name = "latitude")
    @SerializedName("latitude")
    val latitude: Double,

    @ColumnInfo(name = "longitude")
    @SerializedName("longitude")
    val longitude: Double,

    @ColumnInfo(name = "hazardType")
    @SerializedName("hazard_type", alternate = ["type"])
    val hazardType: String,

    @ColumnInfo(name = "severity")
    @SerializedName("severity")
    val severity: String,

    @ColumnInfo(name = "description")
    @SerializedName("description")
    val description: String,

    @ColumnInfo(name = "isVerified")
    @SerializedName("is_verified")
    val isVerified: Boolean = false,

    @ColumnInfo(name = "verifiedBy")
    @SerializedName("verified_by")
    val verifiedBy: String = "PENDING_CONSENSUS",

    @ColumnInfo(name = "confirmationsCount")
    @SerializedName("confirmations_count")
    val confirmationsCount: Int = 1,

    @ColumnInfo(name = "isDemoData")
    @SerializedName("is_demo_data")
    val isDemoData: Boolean = false,

    @ColumnInfo(name = "lastUpdatedEpoch")
    @SerializedName("last_updated_epoch", alternate = ["timestamp"])
    val lastUpdatedEpoch: Long = System.currentTimeMillis()
) {
    // Backward compatibility aliases
    val id: String get() = hazardId
    val type: String get() = hazardType
    val timestamp: Long get() = lastUpdatedEpoch
}
