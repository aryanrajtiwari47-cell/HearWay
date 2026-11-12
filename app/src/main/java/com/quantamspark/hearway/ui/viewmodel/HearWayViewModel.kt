package com.quantamspark.hearway.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quantamspark.hearway.core.audio.VoiceAlertManager
import com.quantamspark.hearway.core.data.CorridorCacheRepository
import com.quantamspark.hearway.core.data.local.HazardEntity
import com.quantamspark.hearway.core.location.HaversineEngine
import com.quantamspark.hearway.core.location.LocationTelemetryBus
import com.quantamspark.hearway.core.location.SpeedGeofenceEngine
import com.quantamspark.hearway.core.navigation.HearWayRoutingAndSearchEngine
import com.quantamspark.hearway.core.navigation.PlaceSearchResult
import com.quantamspark.hearway.core.sensors.ZeroTouchAnomalyAndV2vEngine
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
    private val voiceAlertManager: VoiceAlertManager,
    private val routingEngine: HearWayRoutingAndSearchEngine,
    private val zeroTouchEngine: ZeroTouchAnomalyAndV2vEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(HearWayUiState())
    val uiState: StateFlow<HearWayUiState> = _uiState.asStateFlow()

    private var rawHazards: List<HazardEntity> = emptyList()
    private var dismissedHazardId: String? = null
    private var lastSpokenHazardId: String? = null
    private var autoDriveJob: Job? = null
    private var searchDebounceJob: Job? = null

    init {
        zeroTouchEngine.startPassiveMonitoring()
        observeRepositoryHazards()
        observeLiveHardwareGps()
        observePassiveImuJolts()
        seedCleanSpacedNh5Corridor()
        loadInitialRouteAndWeather()
    }

    private fun isValidCoordinate(lat: Double, lon: Double): Boolean {
        if (abs(lat) < 0.001 && abs(lon) < 0.001) return false
        return lat in -90.0..90.0 && lon in -180.0..180.0
    }

    private fun loadInitialRouteAndWeather() {
        viewModelScope.launch {
            val defaultDest = HearWayRoutingAndSearchEngine.INDIAN_HIGHWAY_PRESETS.first()
            selectDestinationAndPreCache(defaultDest)
        }
    }

    /**
     * Seeds 4 well-spaced hazards (>1.5 km apart) along the route with 4-Pillar Trust metadata.
     */
    fun seedCleanSpacedNh5Corridor() {
        viewModelScope.launch {
            repository.clearAllAnomalyPins()
            val cleanNh5Hazards = listOf(
                Triple(
                    30.6785 to 76.7980,
                    "UNMARKED_SPEED_BREAKER" to "CRITICAL",
                    "94% Trust • 3 IMU Jolts (>2.1g) + 5 Driver Votes (NH-5 Flyover)"
                ),
                Triple(
                    30.6955 to 76.7620,
                    "LANE_DIVERSION" to "HIGH",
                    "86% Trust • OSM Overpass Construction + Ghost-Braking Cluster"
                ),
                Triple(
                    30.7220 to 76.7180,
                    "SEVERE_POTHOLE" to "CRITICAL",
                    "91% Trust • 4 Vertical Z-Axis Suspension Jolts + Voice Tag: Left Lane"
                ),
                Triple(
                    30.7510 to 76.6680,
                    "ROAD_DEBRIS" to "MODERATE",
                    "78% Trust • Community Voice Tag Near Gharuan Bus Stand"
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
                if (_uiState.value.isAutoDriveDemoRunning) return@collectLatest

                if (telemetry.isTrustedReading &&
                    isValidCoordinate(telemetry.latitude, telemetry.longitude)
                ) {
                    val state = _uiState.value
                    val snapped = routingEngine.snapLocationToRoute(
                        rawLat = telemetry.latitude,
                        rawLon = telemetry.longitude,
                        rawBearing = telemetry.bearingDegrees,
                        route = state.activeRoute
                    )

                    val baseRadius = SpeedGeofenceEngine.calculateDynamicRadiusMeters(telemetry.speedKmh)
                    val weatherAdjustedRadius = baseRadius * state.weatherRisk.radarMultiplier

                    zeroTouchEngine.updateVehicleContext(
                        lat = snapped.snappedLat,
                        lon = snapped.snappedLon,
                        speedKmh = telemetry.speedKmh
                    )

                    _uiState.update {
                        it.copy(
                            carLat = snapped.snappedLat,
                            carLon = snapped.snappedLon,
                            speedKmh = telemetry.speedKmh,
                            bearingDegrees = snapped.snappedBearing,
                            isHardwareGpsLocked = telemetry.isLiveHardwareFix,
                            activeGeofenceMeters = weatherAdjustedRadius,
                            nextTurnInstruction = snapped.currentStep?.instructionText
                                ?: "Continue along ${it.activeRoute.primaryHighwayCode}",
                            distanceToNextTurnMeters = snapped.distanceToNextTurnMeters.roundToInt(),
                            remainingDistanceKm = String.format(
                                "%.1f km",
                                snapped.remainingRouteDistanceMeters / 1000.0
                            ),
                            remainingEtaMinutes = snapped.remainingEtaMinutes,
                            isOffRouteRerouting = snapped.isOffRoute
                        )
                    }
                    recalculateSpatialThreatRadar()
                }
            }
        }
    }

    /**
     * Observes Phase 2 Zero-Touch IMU suspension jolts (>1.8g) and automatically logs them.
     */
    private fun observePassiveImuJolts() {
        viewModelScope.launch {
            zeroTouchEngine.liveVerticalGForce.collectLatest { gForce ->
                _uiState.update { it.copy(liveVerticalGForce = gForce) }
            }
        }
        viewModelScope.launch {
            zeroTouchEngine.joltEvents.collectLatest { jolt ->
                val bannerMsg = String.format(
                    "Zero-Touch IMU: %.2fg Impact Logged (%s)",
                    jolt.peakGForce,
                    jolt.inferredHazardType.replace("_", " ")
                )
                _uiState.update { it.copy(lastAutoDetectedJoltBanner = bannerMsg) }

                repository.flagRealLifeOrCommunityHazard(
                    latitude = jolt.latitude,
                    longitude = jolt.longitude,
                    hazardType = jolt.inferredHazardType,
                    severity = if (jolt.peakGForce >= 2.1f) "CRITICAL" else "HIGH",
                    description = String.format(
                        "88%% Trust • Passive IMU %.2fg Z-Axis Jolt at %d km/h",
                        jolt.peakGForce,
                        jolt.speedKmhAtImpact.roundToInt()
                    ),
                    isDeveloperPersonalPreference = true
                )

                if (_uiState.value.audioAlertsEnabled) {
                    voiceAlertManager.speakHazardAlert(
                        hazardId = "IMU_${jolt.timestampMillis}",
                        hazardType = "Heavy suspension bump logged automatically for fellow drivers",
                        distanceMeters = 0,
                        isCritical = false
                    )
                }

                delay(4500L)
                _uiState.update { it.copy(lastAutoDetectedJoltBanner = null) }
            }
        }
    }

    fun toggleSearchSheet(expanded: Boolean) {
        _uiState.update { it.copy(isSearchSheetExpanded = expanded) }
    }

    fun onSearchQueryChanged(newQuery: String) {
        _uiState.update { it.copy(searchQuery = newQuery) }
        searchDebounceJob?.cancel()
        searchDebounceJob = viewModelScope.launch {
            delay(220L)
            val results = routingEngine.searchDestinations(
                query = newQuery,
                biasLat = _uiState.value.carLat,
                biasLon = _uiState.value.carLon
            )
            _uiState.update { it.copy(searchSuggestions = results) }
        }
    }

    /**
     * Computes road-snapped OSRM route to the chosen destination and pre-caches the 500m corridor.
     */
    fun selectDestinationAndPreCache(dest: PlaceSearchResult) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSearchSheetExpanded = false,
                    isComputingRoute = true,
                    isCorridorPreCached = false,
                    preCacheProgress = 0.25f
                )
            }

            val startLat = _uiState.value.carLat
            val startLon = _uiState.value.carLon

            val computedRoute = routingEngine.computeRoadSnappedRoute(
                startLat = startLat,
                startLon = startLon,
                dest = dest
            )
            _uiState.update { it.copy(preCacheProgress = 0.65f) }

            val weather = zeroTouchEngine.fetchCorridorWeatherRisk(dest.latitude, dest.longitude)
            repository.sync500mRouteCorridor(startLat, startLon)

            val firstStep = computedRoute.steps.firstOrNull()
            _uiState.update {
                it.copy(
                    activeRoute = computedRoute,
                    isComputingRoute = false,
                    isCorridorPreCached = true,
                    preCacheProgress = 1.0f,
                    weatherRisk = weather,
                    nextTurnInstruction = firstStep?.instructionText
                        ?: "Continue along ${computedRoute.primaryHighwayCode}",
                    distanceToNextTurnMeters = firstStep?.distanceMeters?.roundToInt() ?: 450,
                    remainingDistanceKm = computedRoute.formattedDistanceKm,
                    remainingEtaMinutes = computedRoute.formattedEtaMinutes,
                    recenterTrigger = it.recenterTrigger + 1
                )
            }
            recalculateSpatialThreatRadar()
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
            if (distance > 35_000.0) return@mapNotNull null
            ThreatLevelClassifier.classify(entity, distance, state.activeGeofenceMeters)
        }.sortedBy { it.distanceMeters }

        val nearest = evaluated.firstOrNull()
        val criticalAlert = evaluated.firstOrNull {
            it.distanceMeters <= 125.0 &&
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
        val routeStart = _uiState.value.activeRoute.polylineCoordinates.firstOrNull()
        _uiState.update {
            it.copy(
                stage = NavigationStage.ACTIVE_DRIVING_COCKPIT,
                carLat = routeStart?.first ?: it.carLat,
                carLon = routeStart?.second ?: it.carLon,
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

    /**
     * High-frequency smooth interpolation along the OSRM road polyline so the vehicle
     * glides like original Google Maps without 1-second teleporting jumps.
     */
    fun toggleAutoDriveDemo() {
        if (_uiState.value.isAutoDriveDemoRunning) {
            stopAutoDriveDemo()
            return
        }

        val waypoints = _uiState.value.activeRoute.polylineCoordinates
        if (waypoints.size < 2) return

        autoDriveJob?.cancel()
        autoDriveJob = viewModelScope.launch {
            _uiState.update { it.copy(isAutoDriveDemoRunning = true, speedKmh = 72f) }

            var segmentIndex = 0
            var fraction = 0.0

            while (_uiState.value.isAutoDriveDemoRunning) {
                val start = waypoints[segmentIndex]
                val end = waypoints[(segmentIndex + 1) % waypoints.size]

                val currentLat = start.first + (end.first - start.first) * fraction
                val currentLon = start.second + (end.second - start.second) * fraction
                val bearing = routingEngine.computeBearingDegrees(
                    start.first,
                    start.second,
                    end.first,
                    end.second
                )

                val speed = 72f
                val baseRadius = SpeedGeofenceEngine.calculateDynamicRadiusMeters(speed)
                val adjustedRadius = baseRadius * _uiState.value.weatherRisk.radarMultiplier

                val snapped = routingEngine.snapLocationToRoute(
                    rawLat = currentLat,
                    rawLon = currentLon,
                    rawBearing = bearing,
                    route = _uiState.value.activeRoute
                )

                zeroTouchEngine.updateVehicleContext(currentLat, currentLon, speed)

                _uiState.update {
                    it.copy(
                        carLat = currentLat,
                        carLon = currentLon,
                        speedKmh = speed,
                        bearingDegrees = bearing,
                        activeGeofenceMeters = adjustedRadius,
                        nextTurnInstruction = snapped.currentStep?.instructionText
                            ?: "Continue on ${it.activeRoute.primaryHighwayCode}",
                        distanceToNextTurnMeters = snapped.distanceToNextTurnMeters.roundToInt(),
                        remainingDistanceKm = String.format(
                            "%.1f km",
                            snapped.remainingRouteDistanceMeters / 1000.0
                        ),
                        remainingEtaMinutes = snapped.remainingEtaMinutes,
                        recenterTrigger = it.recenterTrigger + 1
                    )
                }
                recalculateSpatialThreatRadar()

                delay(180L)
                fraction += 0.045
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

    fun triggerSimulatedImuJolt() {
        zeroTouchEngine.simulateHardwareSuspensionJolt()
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
                description = notes.ifBlank { "90% Trust • Driver Verified Report + IMU Locked" },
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

    override fun onCleared() {
        super.onCleared()
        zeroTouchEngine.stopPassiveMonitoring()
    }
}
