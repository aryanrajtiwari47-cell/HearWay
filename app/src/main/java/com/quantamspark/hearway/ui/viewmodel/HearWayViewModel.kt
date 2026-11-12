package com.quantamspark.hearway.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quantamspark.hearway.core.audio.VoiceAlertManager
import com.quantamspark.hearway.core.data.CorridorCacheRepository
import com.quantamspark.hearway.core.data.local.HazardEntity
import com.quantamspark.hearway.core.location.HaversineEngine
import com.quantamspark.hearway.core.location.LocationTelemetryBus
import com.quantamspark.hearway.core.location.SpeedGeofenceEngine
import com.quantamspark.hearway.ui.AnomalyThreatTier
import com.quantamspark.hearway.ui.HearWayMapLayerMode
import com.quantamspark.hearway.ui.ThreatLevelClassifier
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

class HearWayViewModel(
    private val repository: CorridorCacheRepository,
    private val voiceAlertManager: VoiceAlertManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(HearWayUiState())
    val uiState: StateFlow<HearWayUiState> = _uiState.asStateFlow()

    private var rawHazards: List<HazardEntity> = emptyList()
    private var dismissedHazardId: String? = null
    private var lastSpokenHazardId: String? = null
    private var autoDriveJob: Job? = null

    init {
        observeRepositoryHazards()
        observeLiveHardwareGps()
        seedCleanSpacedNh5Corridor()
    }

    private fun isValidCoordinate(lat: Double, lon: Double): Boolean {
        // Hard guard against (0.0, 0.0) Null Island off Africa
        if (abs(lat) < 0.001 && abs(lon) < 0.001) return false
        return lat in -90.0..90.0 && lon in -180.0..180.0
    }

    /**
     * Seeds 4 well-spaced hazards (>1.5 km apart) strictly along the NH-5 highway
     * so pins never stack on top of each other at Chandigarh Airport.
     */
    fun seedCleanSpacedNh5Corridor() {
        viewModelScope.launch {
            repository.clearAllAnomalyPins()
            val cleanNh5Hazards = listOf(
                Triple(
                    30.6785 to 76.7980,
                    "UNMARKED_SPEED_BREAKER" to "CRITICAL",
                    "94% Confidence • 3 IMU Jolts + 5 Drivers (NH-5 Flyover Approach)"
                ),
                Triple(
                    30.6955 to 76.7620,
                    "LANE_DIVERSION" to "HIGH",
                    "86% Confidence • OSM Construction + Ghost-Braking Cluster"
                ),
                Triple(
                    30.7220 to 76.7180,
                    "SEVERE_POTHOLE" to "CRITICAL",
                    "91% Confidence • 4 Vertical Z-Axis Suspension Jolts (>1.9g)"
                ),
                Triple(
                    30.7510 to 76.6680,
                    "ROAD_DEBRIS" to "MODERATE",
                    "78% Confidence • Community Voice Tag: Left Lane Near Gharuan"
                )
            )

            cleanNh5Hazards.forEach { (coords, typeSeverity, desc) ->
                repository.flagRealLifeOrCommunityHazard(
                    latitude = coords.first,
                    longitude = coords.second,
                    hazardType = typeSeverity.first,
                    severity = typeSeverity.second,
                    description = desc,
                    isDeveloperPersonalPreference = true
                )
            }
        }
    }

    private fun observeRepositoryHazards() {
        viewModelScope.launch {
            repository.activeModeHazards.collectLatest { entities ->
                rawHazards = entities.filter { isValidCoordinate(it.latitude, it.longitude) }
                recalculateSpatialThreatRadar()
            }
        }
    }

    private fun observeLiveHardwareGps() {
        viewModelScope.launch {
            LocationTelemetryBus.telemetry.collectLatest { telemetry ->
                // Ignore hardware GPS while indoor Auto-Drive Demo is actively gliding
                if (_uiState.value.isAutoDriveDemoRunning) return@collectLatest

                if (telemetry.isTrustedReading &&
                    isValidCoordinate(telemetry.latitude, telemetry.longitude)
                ) {
                    val dynamicRadius = SpeedGeofenceEngine.calculateDynamicRadiusMeters(telemetry.speedKmh)
                    _uiState.update {
                        it.copy(
                            carLat = telemetry.latitude,
                            carLon = telemetry.longitude,
                            speedKmh = telemetry.speedKmh,
                            bearingDegrees = telemetry.bearingDegrees,
                            isHardwareGpsLocked = telemetry.isLiveHardwareFix,
                            activeGeofenceMeters = dynamicRadius
                        )
                    }
                    recalculateSpatialThreatRadar()
                }
            }
        }
    }

    private fun recalculateSpatialThreatRadar() {
        val state = _uiState.value
        val evaluated = rawHazards.mapNotNull { entity ->
            if (!isValidCoordinate(entity.latitude, entity.longitude)) return@mapNotNull null
            val distance = HaversineEngine.calculateDistanceMeters(
                lat1 = state.carLat,
                lon1 = state.carLon,
                lat2 = entity.latitude,
                lon2 = entity.longitude
            )
            // Never show pins more than 30km away (eliminates multi-thousand km bugs)
            if (distance > 30_000.0) return@mapNotNull null
            ThreatLevelClassifier.classify(entity, distance, state.activeGeofenceMeters)
        }.sortedBy { it.distanceMeters }

        val nearest = evaluated.firstOrNull()
        val criticalAlert = evaluated.firstOrNull {
            it.distanceMeters <= 120.0 &&
                it.tier == AnomalyThreatTier.RED_CRITICAL &&
                it.entity.hazardId != dismissedHazardId
        }

        _uiState.update {
            it.copy(
                evaluatedHazards = evaluated,
                nearestHazard = nearest,
                activeCriticalAlertHazard = criticalAlert
            )
        }

        // Trigger Audio-First TTS if entering critical or caution zone
        if (state.stage == NavigationStage.ACTIVE_DRIVING_COCKPIT && state.audioAlertsEnabled) {
            if (criticalAlert != null && criticalAlert.entity.hazardId != lastSpokenHazardId) {
                lastSpokenHazardId = criticalAlert.entity.hazardId
                voiceAlertManager.speakHazardAlert(
                    hazardId = criticalAlert.entity.hazardId,
                    hazardType = criticalAlert.cleanTitle,
                    distanceMeters = criticalAlert.distanceMeters.roundToInt(),
                    isCritical = true
                )
            }
        }
    }

    fun startNavigationCockpit() {
        _uiState.update {
            it.copy(
                stage = NavigationStage.ACTIVE_DRIVING_COCKPIT,
                recenterTrigger = it.recenterTrigger + 1
            )
        }
        recalculateSpatialThreatRadar()
    }

    fun returnToRoutePreview() {
        stopAutoDriveDemo()
        _uiState.update { it.copy(stage = NavigationStage.ROUTE_PREVIEW_PRECACHE) }
    }

    fun openSettings() {
        _uiState.update { it.copy(stage = NavigationStage.SETTINGS_SCREEN) }
    }

    fun openAndroidAutoPreview() {
        _uiState.update { it.copy(stage = NavigationStage.ANDROID_AUTO_PREVIEW) }
    }

    /**
     * Smooth indoor demo simulation: glides the vehicle along the NH-5 waypoints at 68 km/h
     * so you can demonstrate real-time distance countdowns & TTS alerts inside a classroom.
     */
    fun toggleAutoDriveDemo() {
        if (_uiState.value.isAutoDriveDemoRunning) {
            stopAutoDriveDemo()
            return
        }

        val waypoints = _uiState.value.selectedRoute.waypoints
        if (waypoints.size < 2) return

        autoDriveJob?.cancel()
        autoDriveJob = viewModelScope.launch {
            _uiState.update { it.copy(isAutoDriveDemoRunning = true, speedKmh = 68f) }

            var segmentIndex = 0
            var fraction = 0.0

            while (_uiState.value.isAutoDriveDemoRunning) {
                val start = waypoints[segmentIndex]
                val end = waypoints[(segmentIndex + 1) % waypoints.size]

                val currentLat = start.first + (end.first - start.first) * fraction
                val currentLon = start.second + (end.second - start.second) * fraction
                val speed = 68f
                val radius = SpeedGeofenceEngine.calculateDynamicRadiusMeters(speed)

                _uiState.update {
                    it.copy(
                        carLat = currentLat,
                        carLon = currentLon,
                        speedKmh = speed,
                        bearingDegrees = 295f,
                        activeGeofenceMeters = radius,
                        recenterTrigger = it.recenterTrigger + 1
                    )
                }
                recalculateSpatialThreatRadar()

                delay(700L)
                fraction += 0.08
                if (fraction >= 1.0) {
                    fraction = 0.0
                    segmentIndex = (segmentIndex + 1) % (waypoints.size - 1)
                }
            }
        }
    }

    private fun stopAutoDriveDemo() {
        autoDriveJob?.cancel()
        _uiState.update { it.copy(isAutoDriveDemoRunning = false, speedKmh = 0f) }
    }

    fun toggleLearnerBroadcastMode() {
        val nextState = !_uiState.value.isBroadcastingLearnerMode
        _uiState.update {
            it.copy(
                isBroadcastingLearnerMode = nextState,
                activeV2vAdvisory = if (nextState) V2vBehaviorType.LEARNER_AHEAD else V2vBehaviorType.NONE
            )
        }
    }

    fun triggerV2vAdvisory(type: V2vBehaviorType) {
        _uiState.update { it.copy(activeV2vAdvisory = type) }
        if (type != V2vBehaviorType.NONE && _uiState.value.audioAlertsEnabled) {
            voiceAlertManager.speakHazardAlert(
                hazardId = "V2V_${type.name}",
                hazardType = type.title,
                distanceMeters = 150,
                isCritical = type == V2vBehaviorType.RECKLESS_APPROACHING
            )
        }
    }

    fun cycleDmsSimulationState() {
        val nextDms = when (_uiState.value.dmsStatus) {
            DmsDriverStatus.ATTENTIVE -> DmsDriverStatus.YAWN_FATIGUE
            DmsDriverStatus.YAWN_FATIGUE -> DmsDriverStatus.MICROSLEEP_CRITICAL
            DmsDriverStatus.MICROSLEEP_CRITICAL -> DmsDriverStatus.ATTENTIVE
        }
        _uiState.update { it.copy(dmsStatus = nextDms) }
        if (nextDms == DmsDriverStatus.MICROSLEEP_CRITICAL && _uiState.value.audioAlertsEnabled) {
            voiceAlertManager.speakHazardAlert(
                hazardId = "DMS_MICROSLEEP",
                hazardType = "Driver Drowsiness Detected. Pull over safely",
                distanceMeters = 0,
                isCritical = true
            )
        }
    }

    fun selectMapLayerMode(mode: HearWayMapLayerMode) {
        _uiState.update { it.copy(mapLayerMode = mode, showLayerMenu = false) }
    }

    fun toggleLayerMenu() {
        _uiState.update { it.copy(showLayerMenu = !it.showLayerMenu) }
    }

    fun recenterCamera() {
        _uiState.update { it.copy(recenterTrigger = it.recenterTrigger + 1) }
    }

    fun openReportSheetAt(lat: Double = _uiState.value.carLat, lon: Double = _uiState.value.carLon) {
        if (!isValidCoordinate(lat, lon)) return
        _uiState.update {
            it.copy(
                showReportBottomSheet = true,
                pendingReportLat = lat,
                pendingReportLon = lon
            )
        }
    }

    fun closeReportSheet() {
        _uiState.update { it.copy(showReportBottomSheet = false) }
    }

    fun submitNewHazardReport(tier: AnomalyThreatTier, notes: String) {
        val state = _uiState.value
        viewModelScope.launch {
            val (hazardType, severity, isDevPin) = when (tier) {
                AnomalyThreatTier.BLUE_ADVISORY -> Triple("ROAD_DEBRIS", "MODERATE", false)
                AnomalyThreatTier.YELLOW_CAUTION -> Triple("LANE_DIVERSION", "HIGH", true)
                AnomalyThreatTier.RED_CRITICAL -> Triple("UNMARKED_SPEED_BREAKER", "CRITICAL", true)
            }
            repository.flagRealLifeOrCommunityHazard(
                latitude = state.pendingReportLat,
                longitude = state.pendingReportLon,
                hazardType = hazardType,
                severity = severity,
                description = notes.ifBlank { "Driver Verified Report • IMU + GPS Locked" },
                isDeveloperPersonalPreference = isDevPin
            )
            _uiState.update { it.copy(showReportBottomSheet = false) }
        }
    }

    fun confirmHazardPlusOne(hazardId: String) {
        viewModelScope.launch {
            repository.confirmHazardByUpcomingDriver(hazardId)
            dismissedHazardId = hazardId
            _uiState.update { it.copy(activeCriticalAlertHazard = null) }
        }
    }

    fun dismissCriticalAlert() {
        val currentId = _uiState.value.activeCriticalAlertHazard?.entity?.hazardId
        dismissedHazardId = currentId
        _uiState.update { it.copy(activeCriticalAlertHazard = null) }
    }

    fun clearAllHazardsFromDatabase() {
        viewModelScope.launch {
            repository.clearAllAnomalyPins()
        }
    }

    fun toggleAudioAlerts(enabled: Boolean) {
        _uiState.update { it.copy(audioAlertsEnabled = enabled) }
    }

    fun toggleOfflineMode(enabled: Boolean) {
        _uiState.update { it.copy(forceOfflineSqliteMode = enabled) }
    }
}
