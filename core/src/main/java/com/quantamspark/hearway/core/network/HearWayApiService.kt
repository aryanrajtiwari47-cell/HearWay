package com.quantamspark.hearway.core.network

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

data class HazardNetworkDto(
    @SerializedName("hazard_id") val hazardId: String,
    @SerializedName("highway_code") val highwayCode: String,
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("hazard_type") val hazardType: String,
    @SerializedName("severity") val severity: String,
    @SerializedName("description") val description: String,
    @SerializedName("is_verified") val isVerified: Boolean,
    @SerializedName("verified_by") val verifiedBy: String,
    @SerializedName("confirmations_count") val confirmationsCount: Int = 3,
    @SerializedName("last_updated_epoch") val lastUpdatedEpoch: Long
)

data class AnomalyReportRequest(
    @SerializedName("hazard_id") val hazardId: String? = null,
    @SerializedName("highway_code") val highwayCode: String = "NH-5",
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("hazard_type") val hazardType: String,
    @SerializedName("severity") val severity: String,
    @SerializedName("description") val description: String,
    @SerializedName("is_developer_flag") val isDeveloperFlag: Boolean = false
)

data class ConfirmHazardResponseDto(
    @SerializedName("status") val status: String,
    @SerializedName("hazard_id") val hazardId: String,
    @SerializedName("confirmations_count") val confirmationsCount: Int,
    @SerializedName("is_verified") val isVerified: Boolean,
    @SerializedName("verified_by") val verifiedBy: String
)

interface HearWayApiService {

    @GET("api/v1/corridor-hazards")
    suspend fun getCorridorHazards(
        @Query("min_lat") minLat: Double? = null,
        @Query("max_lat") maxLat: Double? = null,
        @Query("min_lon") minLon: Double? = null,
        @Query("max_lon") maxLon: Double? = null
    ): Response<List<HazardNetworkDto>>

    @POST("api/v1/report-anomaly")
    suspend fun reportRoadAnomaly(
        @Body request: AnomalyReportRequest
    ): Response<HazardNetworkDto>

    @POST("api/v1/confirm-hazard/{hazard_id}")
    suspend fun confirmExistingHazard(
        @Path("hazard_id") hazardId: String
    ): Response<ConfirmHazardResponseDto>
}
