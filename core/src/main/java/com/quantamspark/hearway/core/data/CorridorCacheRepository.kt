package com.quantamspark.hearway.core.data

import android.content.Context
import com.quantamspark.hearway.core.data.local.HazardDao
import com.quantamspark.hearway.core.data.local.HazardEntity
import com.quantamspark.hearway.core.network.AnomalyReportRequest
import com.quantamspark.hearway.core.network.HearWayApiService
import com.quantamspark.hearway.core.network.NetworkMonitor
import com.quantamspark.hearway.core.security.SecurityAndModeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.withContext
import kotlin.math.abs

enum class CorridorDataSourceTier {
    LIVE_FASTAPI_SERVER,
    LOCAL_SQLITE_CACHE
}

class CorridorCacheRepository(
    private val context: Context,
    private val hazardDao: HazardDao,
    private val apiService: HearWayApiService,
    private val networkMonitor: NetworkMonitor,
    private val securityManager: SecurityAndModeManager
) {

    private val _activeDataSourceTier = MutableStateFlow(CorridorDataSourceTier.LOCAL_SQLITE_CACHE)
    val activeDataSourceTier: StateFlow<CorridorDataSourceTier> = _activeDataSourceTier.asStateFlow()

    companion object {
        private const val CORRIDOR_BUFFER_DEGREES = 0.0045
        private const val PREFETCH_WINDOW_DEGREES = 0.0225
    }

    init {
        securityManager.lockProductionRealLifeMode()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeModeHazards: Flow<List<HazardEntity>> =
        securityManager.isClassroomDemoMode.flatMapLatest { isDemo ->
            hazardDao.observeAllHazardsByMode(isDemoMode = isDemo)
        }

    /**
     * Wipes all anomaly pins from the local SQLite database so the map is 100% clean.
     */
    suspend fun clearAllAnomalyPins() = withContext(Dispatchers.IO) {
        hazardDao.clearAllHazards()
    }

    /**
     * Synchronizes hazards within the active highway corridor from the FastAPI server,
     * falling back to local Room SQLite without injecting fake seed pins.
     */
    suspend fun sync500mRouteCorridor(
        currentLat: Double,
        currentLon: Double
    ): List<HazardEntity> = withContext(Dispatchers.IO) {
        if (abs(currentLat) < 0.001 && abs(currentLon) < 0.001) {
            return@withContext emptyList()
        }

        val minLat = currentLat - PREFETCH_WINDOW_DEGREES
        val maxLat = currentLat + PREFETCH_WINDOW_DEGREES
        val minLon = currentLon - PREFETCH_WINDOW_DEGREES
        val maxLon = currentLon + PREFETCH_WINDOW_DEGREES

        if (networkMonitor.isOnline.value) {
            try {
                val response = apiService.getCorridorHazards(
                    minLat = minLat,
                    maxLat = maxLat,
                    minLon = minLon,
                    maxLon = maxLon
                )
                if (response.isSuccessful) {
                    val remoteDtos = response.body().orEmpty()
                    if (remoteDtos.isNotEmpty()) {
                        val entities = remoteDtos.map { dto ->
                            HazardEntity(
                                hazardId = dto.hazardId,
                                highwayCode = dto.highwayCode,
                                latitude = dto.latitude,
                                longitude = dto.longitude,
                                hazardType = dto.hazardType,
                                severity = dto.severity,
                                description = dto.description,
                                isVerified = dto.isVerified || dto.confirmationsCount >= 3,
                                verifiedBy = dto.verifiedBy,
                                confirmationsCount = dto.confirmationsCount,
                                isDemoData = false,
                                lastUpdatedEpoch = dto.lastUpdatedEpoch
                            )
                        }
                        hazardDao.insertHazards(entities)
                        _activeDataSourceTier.value = CorridorDataSourceTier.LIVE_FASTAPI_SERVER
                        return@withContext entities
                    }
                }
            } catch (_: Exception) {
                // Offline fallback
            }
        }

        _activeDataSourceTier.value = CorridorDataSourceTier.LOCAL_SQLITE_CACHE
        return@withContext hazardDao.getHazardsInBoundingBox(
            minLat = currentLat - CORRIDOR_BUFFER_DEGREES,
            maxLat = currentLat + CORRIDOR_BUFFER_DEGREES,
            minLon = currentLon - CORRIDOR_BUFFER_DEGREES,
            maxLon = currentLon + CORRIDOR_BUFFER_DEGREES,
            isDemoMode = false
        )
    }

    suspend fun flagRealLifeOrCommunityHazard(
        latitude: Double,
        longitude: Double,
        hazardType: String,
        severity: String,
        description: String,
        isDeveloperPersonalPreference: Boolean = false
    ): HazardEntity = withContext(Dispatchers.IO) {
        val spatialHashId = securityManager.generateSpatialHazardHash(
            latitude = latitude,
            longitude = longitude,
            hazardType = hazardType
        )
        val existingLocal = hazardDao.getHazardById(spatialHashId)
        val now = System.currentTimeMillis()

        val localEntity = if (existingLocal != null) {
            val updatedCount = existingLocal.confirmationsCount + 1
            val isNowVerified = updatedCount >= 3 || isDeveloperPersonalPreference || existingLocal.isVerified
            existingLocal.copy(
                confirmationsCount = updatedCount,
                isVerified = isNowVerified,
                verifiedBy = if (isDeveloperPersonalPreference) {
                    "DEV_FLAG"
                } else if (isNowVerified) {
                    "COMMUNITY_CONSENSUS"
                } else {
                    "PENDING_CONSENSUS"
                },
                lastUpdatedEpoch = now
            )
        } else {
            val initialCount = if (isDeveloperPersonalPreference) 4 else 1
            HazardEntity(
                hazardId = spatialHashId,
                highwayCode = "NH-5",
                latitude = latitude,
                longitude = longitude,
                hazardType = hazardType.uppercase(),
                severity = severity.uppercase(),
                description = description,
                isVerified = isDeveloperPersonalPreference,
                verifiedBy = if (isDeveloperPersonalPreference) "DEV_FLAG" else "PENDING_CONSENSUS",
                confirmationsCount = initialCount,
                isDemoData = false,
                lastUpdatedEpoch = now
            )
        }

        hazardDao.insertHazard(localEntity)

        if (networkMonitor.isOnline.value) {
            try {
                val response = apiService.reportRoadAnomaly(
                    AnomalyReportRequest(
                        hazardId = spatialHashId,
                        highwayCode = "NH-5",
                        latitude = latitude,
                        longitude = longitude,
                        hazardType = hazardType.uppercase(),
                        severity = severity.uppercase(),
                        description = description,
                        isDeveloperFlag = isDeveloperPersonalPreference
                    )
                )
                if (response.isSuccessful) {
                    response.body()?.let { serverDto ->
                        val syncedEntity = localEntity.copy(
                            confirmationsCount = serverDto.confirmationsCount,
                            isVerified = serverDto.isVerified,
                            verifiedBy = serverDto.verifiedBy,
                            lastUpdatedEpoch = serverDto.lastUpdatedEpoch
                        )
                        hazardDao.insertHazard(syncedEntity)
                        return@withContext syncedEntity
                    }
                }
            } catch (_: Exception) {
                // Local SQLite write succeeded
            }
        }

        return@withContext localEntity
    }

    suspend fun confirmHazardByUpcomingDriver(
        hazardId: String,
        deviceHash: String? = null
    ): Int = withContext(Dispatchers.IO) {
        val hash = deviceHash ?: securityManager.getAnonymousDeviceHash()
        val isFirstTime = hazardDao.confirmHazardAntiSpoof(
            hazardId = hazardId,
            deviceHash = hash,
            updatedAt = System.currentTimeMillis()
        )
        var finalCount = hazardDao.getHazardById(hazardId)?.confirmationsCount ?: 1

        if (isFirstTime && networkMonitor.isOnline.value) {
            try {
                val response = apiService.confirmExistingHazard(hazardId)
                if (response.isSuccessful) {
                    response.body()?.let { dto ->
                        finalCount = dto.confirmationsCount
                        val existing = hazardDao.getHazardById(hazardId)
                        if (existing != null) {
                            hazardDao.insertHazard(
                                existing.copy(
                                    confirmationsCount = dto.confirmationsCount,
                                    isVerified = dto.isVerified,
                                    verifiedBy = dto.verifiedBy,
                                    lastUpdatedEpoch = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                // Local confirmation saved
            }
        }

        return@withContext finalCount
    }
}
