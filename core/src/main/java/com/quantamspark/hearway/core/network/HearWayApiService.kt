package com.quantamspark.hearway.core.network

import com.google.gson.annotations.SerializedName
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

data class RemoteHazardDto(
    @SerializedName("hazardId") val hazardId: String,
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("highwayCode") val highwayCode: String,
    @SerializedName("hazardType") val hazardType: String,
    @SerializedName("severity") val severity: String,
    @SerializedName("description") val description: String,
    @SerializedName("confirmationsCount") val confirmationsCount: Int,
    @SerializedName("imuJoltCount") val imuJoltCount: Int = 1,
    @SerializedName("isVerified") val isVerified: Boolean,
    @SerializedName("updatedAt") val updatedAt: Long
)

data class CorridorSyncResponse(
    @SerializedName("count") val count: Int,
    @SerializedName("hazards") val hazards: List<RemoteHazardDto>
)

data class ReportHazardRequest(
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("highway_code") val highwayCode: String,
    @SerializedName("hazard_type") val hazardType: String,
    @SerializedName("severity") val severity: String,
    @SerializedName("description") val description: String,
    @SerializedName("voter_hash") val voterHash: String
)

data class ConfirmHazardRequest(
    @SerializedName("hazard_id") val hazardId: String,
    @SerializedName("voter_hash") val voterHash: String
)

data class MutationAckResponse(
    @SerializedName("status") val status: String,
    @SerializedName("hazardId") val hazardId: String?,
    @SerializedName("confirmationsCount") val confirmationsCount: Int?,
    @SerializedName("isVerified") val isVerified: Boolean?
)

data class V2vBeaconRequestDto(
    @SerializedName("vehicle_hash") val vehicleHash: String,
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("bearing_degrees") val bearingDegrees: Double,
    @SerializedName("speed_kmh") val speedKmh: Double,
    @SerializedName("behavior_type") val behaviorType: String,
    @SerializedName("is_visible") val isVisible: Boolean = true
)

data class V2vBeaconDto(
    @SerializedName("beacon_id") val beaconId: String,
    @SerializedName("vehicle_hash") val vehicleHash: String,
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("bearing_degrees") val bearingDegrees: Double,
    @SerializedName("speed_kmh") val speedKmh: Double,
    @SerializedName("behavior_type") val behaviorType: String,
    @SerializedName("distance_meters") val distanceMeters: Double,
    @SerializedName("relative_position") val relativePosition: String = "AHEAD"
)

data class NearbyV2vResponseDto(
    @SerializedName("count") val count: Int,
    @SerializedName("beacons") val beacons: List<V2vBeaconDto>
)

data class SilentImuPingRequestDto(
    @SerializedName("device_hash") val deviceHash: String,
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("peak_g_force") val peakGForce: Float,
    @SerializedName("speed_kmh") val speedKmh: Float,
    @SerializedName("inferred_type") val inferredType: String,
    @SerializedName("highway_code") val highwayCode: String = "NH-5"
)

interface HearWayApiService {

    @GET("api/v1/corridor/sync")
    suspend fun syncRouteCorridor(
        @Query("lat") latitude: Double,
        @Query("lon") longitude: Double,
        @Query("radius_meters") radiusMeters: Double = 15000.0
    ): CorridorSyncResponse

    @POST("api/v1/report-hazard")
    suspend fun reportRoadHazard(
        @Body payload: ReportHazardRequest
    ): MutationAckResponse

    @POST("api/v1/confirm-hazard")
    suspend fun confirmExistingHazard(
        @Body payload: ConfirmHazardRequest,
        @Header("X-Device-Hash") deviceHash: String
    ): MutationAckResponse

    @POST("api/v1/v2v/beacon")
    suspend fun publishV2vBeacon(
        @Body payload: V2vBeaconRequestDto
    ): Map<String, Any>

    @DELETE("api/v1/v2v/beacon/{vehicle_hash}")
    suspend fun deleteV2vBeacon(
        @Path("vehicle_hash") vehicleHash: String
    ): Map<String, Any>

    @GET("api/v1/v2v/nearby")
    suspend fun getNearbyV2vBeacons(
        @Query("lat") latitude: Double,
        @Query("lon") longitude: Double,
        @Query("bearing") bearingDegrees: Double,
        @Query("radius_meters") radiusMeters: Double = 500.0,
        @Query("exclude_vehicle_hash") excludeVehicleHash: String? = null
    ): NearbyV2vResponseDto

    @POST("api/v1/telemetry/imu-ping")
    suspend fun ingestSilentImuPing(
        @Body payload: SilentImuPingRequestDto
    ): Map<String, Any>
}
