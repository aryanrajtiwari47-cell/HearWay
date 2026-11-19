package com.quantamspark.hearway.core.data

import android.content.Context
import com.quantamspark.hearway.core.data.local.HazardDao
import com.quantamspark.hearway.core.data.local.HazardEntity
import com.quantamspark.hearway.core.network.ConfirmHazardRequest
import com.quantamspark.hearway.core.network.HearWayApiService
import com.quantamspark.hearway.core.network.NetworkMonitor
import com.quantamspark.hearway.core.network.ReportHazardRequest
import com.quantamspark.hearway.core.network.SilentImuPingRequestDto
import com.quantamspark.hearway.core.network.V2vBeaconDto
import com.quantamspark.hearway.core.network.V2vBeaconRequestDto
import com.quantamspark.hearway.core.security.HearWayOperationalMode
import com.quantamspark.hearway.core.security.SecurityAndModeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.withContext

class CorridorCacheRepository(
    context: Context,
    private val hazardDao: HazardDao,
    private val apiService: HearWayApiService,
    private val networkMonitor: NetworkMonitor,
    private val securityManager: SecurityAndModeManager
) {
    private val voteLedgerPrefs = context.applicationContext.getSharedPreferences(
        "hearway_device_vote_ledger",
        Context.MODE_PRIVATE
    )

    val isV2vVisibilityEnabled: StateFlow<Boolean> get() = securityManager.v2vVisibilityEnabled

    fun setV2vVisibilityEnabled(enabled: Boolean) {
        securityManager.setV2vVehicleVisibility(enabled)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeModeHazards: Flow<List<HazardEntity>> =
        securityManager.operationalMode.flatMapLatest { mode ->
            when (mode) {
                HearWayOperationalMode.USER_PRODUCTION_VERIFIED_ONLY ->
                    hazardDao.observeVerifiedHazardsOnly()
                HearWayOperationalMode.DEVELOPER_PERSONAL_PREFERENCE ->
                    hazardDao.observeAllActiveHazards()
            }
        }

    suspend fun sync500mRouteCorridor(centerLat: Double, centerLon: Double) =
        withContext(Dispatchers.IO) {
            if (!networkMonitor.isCurrentlyConnected()) return@withContext
            try {
                val response = apiService.syncRouteCorridor(
                    latitude = centerLat,
                    longitude = centerLon,
                    radiusMeters = 15000.0
                )
                val mapped = response.hazards.map { dto ->
                    HazardEntity(
                        hazardId = dto.hazardId,
                        latitude = dto.latitude,
                        longitude = dto.longitude,
                        highwayCode = dto.highwayCode,
                        hazardType = dto.hazardType,
                        severity = dto.severity,
                        description = dto.description,
                        confirmationsCount = dto.confirmationsCount,
                        imuJoltCount = dto.imuJoltCount.coerceAtLeast(1),
                        ghostBrakeCount = 0,
                        isVerified = dto.isVerified,
                        isDeveloperPersonalPreference = false,
                        isSyncedToCloud = true,
                        updatedAt = dto.updatedAt
                    )
                }
                val cutoff = System.currentTimeMillis() - (7 * 24 * 60 * 60 * 1000L)
                hazardDao.deleteStaleUnverifiedHazards(cutoff)
                if (mapped.isNotEmpty()) {
                    hazardDao.upsertHazards(mapped)
                }
            } catch (_: Exception) {
                // Offline SQLite cache continues seamlessly
            }
        }

    suspend fun flagRealLifeOrCommunityHazard(
        latitude: Double,
        longitude: Double,
        hazardType: String,
        severity: String,
        description: String,
        isDeveloperPersonalPreference: Boolean = false,
        initialImuJolts: Int = 1,
        initialGhostBrakes: Int = 0,
        initialConfirmations: Int = 1
    ) = withContext(Dispatchers.IO) {
        val hazardId = SecurityAndModeManager.generateSpatialHazardHash(latitude, longitude)
        val now = System.currentTimeMillis()
        val existing = hazardDao.getHazardById(hazardId)

        val mergedConfirmations = (existing?.confirmationsCount ?: 0) + initialConfirmations
        val mergedImuJolts = (existing?.imuJoltCount ?: 0) + initialImuJolts
        val mergedGhostBrakes = (existing?.ghostBrakeCount ?: 0) + initialGhostBrakes
        val verifiedByConsensus = mergedConfirmations >= 3 || mergedImuJolts >= 3 || isDeveloperPersonalPreference

        val entity = HazardEntity(
            hazardId = hazardId,
            latitude = latitude,
            longitude = longitude,
            highwayCode = "NH-5",
            hazardType = hazardType,
            severity = severity,
            description = description,
            confirmationsCount = mergedConfirmations,
            imuJoltCount = mergedImuJolts,
            ghostBrakeCount = mergedGhostBrakes,
            isVerified = verifiedByConsensus,
            isDeveloperPersonalPreference = isDeveloperPersonalPreference,
            isSyncedToCloud = false,
            updatedAt = now
        )
        hazardDao.upsertSingleHazard(entity)

        if (networkMonitor.isCurrentlyConnected()) {
            try {
                apiService.reportRoadHazard(
                    ReportHazardRequest(
                        latitude = latitude,
                        longitude = longitude,
                        highwayCode = "NH-5",
                        hazardType = hazardType,
                        severity = severity,
                        description = description,
                        voterHash = securityManager.anonymousDeviceHash
                    )
                )
                hazardDao.markHazardSyncedToCloud(hazardId)
            } catch (_: Exception) {
                // Remains isSyncedToCloud = false so OfflineOutboxSyncWorker retries it
            }
        }
    }

    /**
     * Records a passive >1.8g IMU jolt both in local SQLite (incrementing imu_jolt_count)
     * and via the backend POST /api/v1/telemetry/imu-ping endpoint.
     */
    suspend fun recordPassiveImuSuspensionJolt(
        latitude: Double,
        longitude: Double,
        peakGForce: Float,
        speedKmh: Float,
        inferredHazardType: String
    ) = withContext(Dispatchers.IO) {
        val hazardId = SecurityAndModeManager.generateSpatialHazardHash(latitude, longitude)
        val now = System.currentTimeMillis()
        val existing = hazardDao.getHazardById(hazardId)

        if (existing != null) {
            hazardDao.incrementImuJoltCount(hazardId, now)
        } else {
            val newEntity = HazardEntity(
                hazardId = hazardId,
                latitude = latitude,
                longitude = longitude,
                highwayCode = "NH-5",
                hazardType = inferredHazardType,
                severity = if (peakGForce >= 2.1f) "CRITICAL" else "HIGH",
                description = String.format(
                    "Passive Gravity-Projected IMU %.2fg Jolt at %d km/h",
                    peakGForce,
                    speedKmh.toInt()
                ),
                confirmationsCount = 1,
                imuJoltCount = 1,
                ghostBrakeCount = 0,
                isVerified = false,
                isDeveloperPersonalPreference = false,
                isSyncedToCloud = false,
                updatedAt = now
            )
            hazardDao.upsertSingleHazard(newEntity)
        }

        if (networkMonitor.isCurrentlyConnected()) {
            try {
                apiService.ingestSilentImuPing(
                    SilentImuPingRequestDto(
                        deviceHash = securityManager.anonymousDeviceHash,
                        latitude = latitude,
                        longitude = longitude,
                        peakGForce = peakGForce,
                        speedKmh = speedKmh,
                        inferredType = inferredHazardType
                    )
                )
                hazardDao.markHazardSyncedToCloud(hazardId)
            } catch (_: Exception) {
                // Remains isSyncedToCloud = false so OfflineOutboxSyncWorker retries it
            }
        }
    }

    /**
     * Records a collective ghost-braking event in SQLite so Pillar 3 of the Trust Score updates live.
     */
    suspend fun recordGhostBrakingCluster(
        latitude: Double,
        longitude: Double,
        decelMps2: Float
    ) = withContext(Dispatchers.IO) {
        val hazardId = SecurityAndModeManager.generateSpatialHazardHash(latitude, longitude)
        val now = System.currentTimeMillis()
        val existing = hazardDao.getHazardById(hazardId)
        if (existing != null) {
            hazardDao.incrementGhostBrakeCount(hazardId, now)
        }
    }

    /**
     * Enforces 1-vote-per-device both locally and on the backend so one user cannot tap +1
     * three times to fake community consensus.
     */
    suspend fun confirmHazardByUpcomingDriver(hazardId: String): Boolean =
        withContext(Dispatchers.IO) {
            val voterKey = "${hazardId}_${securityManager.anonymousDeviceHash}"
            val alreadyVotedLocally = voteLedgerPrefs.getBoolean(voterKey, false)
            if (alreadyVotedLocally) {
                return@withContext false
            }

            voteLedgerPrefs.edit().putBoolean(voterKey, true).apply()
            hazardDao.incrementConfirmationCount(hazardId, System.currentTimeMillis())

            if (networkMonitor.isCurrentlyConnected()) {
                try {
                    apiService.confirmExistingHazard(
                        payload = ConfirmHazardRequest(
                            hazardId = hazardId,
                            voterHash = securityManager.anonymousDeviceHash
                        ),
                        deviceHash = securityManager.anonymousDeviceHash
                    )
                } catch (_: Exception) {
                    // Saved locally
                }
            }
            return@withContext true
        }

    /**
     * Publishes a 60-second ephemeral V2V moving-vehicle beacon to the FastAPI broker.
     */
    suspend fun broadcastV2vBeaconToMesh(
        latitude: Double,
        longitude: Double,
        bearingDegrees: Float,
        speedKmh: Float,
        behaviorType: String,
        forceVisibleOverride: Boolean? = null
    ) = withContext(Dispatchers.IO) {
        if (!networkMonitor.isCurrentlyConnected()) return@withContext
        val isVisible = forceVisibleOverride ?: securityManager.v2vVisibilityEnabled.value
        val ephemeralId = securityManager.getRotatingEphemeralV2vId()
        try {
            apiService.publishV2vBeacon(
                V2vBeaconRequestDto(
                    vehicleHash = ephemeralId,
                    latitude = latitude,
                    longitude = longitude,
                    bearingDegrees = bearingDegrees.toDouble(),
                    speedKmh = speedKmh.toDouble(),
                    behaviorType = behaviorType,
                    isVisible = isVisible
                )
            )
        } catch (_: Exception) {
            // Silent fallback when offline
        }
    }

    /**
     * Explicitly removes this vehicle from the live V2V mesh broker.
     */
    suspend fun removeV2vBeaconFromMesh() = withContext(Dispatchers.IO) {
        if (!networkMonitor.isCurrentlyConnected()) return@withContext
        try {
            apiService.deleteV2vBeacon(securityManager.getRotatingEphemeralV2vId())
        } catch (_: Exception) {
            // Silent fallback when offline
        }
    }

    /**
     * Polls active 60s V2V moving-vehicle beacons within 500m along the same highway heading.
     */
    suspend fun pollNearbyV2vBeacons(
        latitude: Double,
        longitude: Double,
        bearingDegrees: Float
    ): List<V2vBeaconDto> = withContext(Dispatchers.IO) {
        if (!networkMonitor.isCurrentlyConnected()) return@withContext emptyList()
        return@withContext try {
            val res = apiService.getNearbyV2vBeacons(
                latitude = latitude,
                longitude = longitude,
                bearingDegrees = bearingDegrees.toDouble(),
                radiusMeters = 500.0,
                excludeVehicleHash = securityManager.getRotatingEphemeralV2vId()
            )
            res.beacons
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun clearAllAnomalyPins() = withContext(Dispatchers.IO) {
        voteLedgerPrefs.edit().clear().apply()
        hazardDao.clearAllHazards()
    }
}
