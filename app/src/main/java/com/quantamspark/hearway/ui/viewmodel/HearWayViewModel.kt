package com.quantamspark.hearway.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quantamspark.hearway.core.audio.AudioPriorityTier
import com.quantamspark.hearway.core.audio.HandsFreeVoiceTagEngine
import com.quantamspark.hearway.core.audio.VoiceAlertManager
import com.quantamspark.hearway.core.audio.VoiceCommandActionType
import com.quantamspark.hearway.core.data.CorridorCacheRepository
import com.quantamspark.hearway.core.data.local.HazardEntity
import com.quantamspark.hearway.core.dms.DriverFatigueAndThermalEngine
import com.quantamspark.hearway.core.dms.DriverFatigueLevel
import com.quantamspark.hearway.core.location.HaversineEngine
import com.quantamspark.hearway.core.location.LocationTelemetryBus
import com.quantamspark.hearway.core.location.SpeedGeofenceEngine
import com.quantamspark.hearway.core.navigation.HearWayRoutingAndSearchEngine
import com.quantamspark.hearway.core.navigation.PlaceSearchResult
import com.quantamspark.hearway.core.sensors.KinematicAnomalyType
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

class HearWayViewModel(
    private val repository: CorridorCacheRepository,
    private val voiceAlertManager: VoiceAlertManager,
    private val voiceTagEngine: HandsFreeVoiceTagEngine,
    private val routingEngine: HearWayRoutingAndSearchEngine,
    private val zeroTouchEngine: ZeroTouchAnomalyAndV2vEngine,
    private val dmsEngine: DriverFatigueAndThermalEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(HearWayUiState())
    val uiState: StateFlow<HearWayUiState> = _uiState.asStateFlow()

    private var rawHazards: List<HazardEntity> = emptyList()
    private var dismissedHazardId: String? = null
    private var lastSpokenHazardId: String? = null
    private var autoDriveJob: Job? = null
    private var searchDebounceJob: Job? = null
    private var v2vMeshJob: Job? = null
    private val announcedV2vPeerHashes = mutableSetOf<String>()

    init {
        _uiState.update { it.copy(isVehicleVisibilityOn = repository.isV2vVisibilityEnabled.value) }
        zeroTouchEngine.startPassiveMonitoring()
        dmsEngine.startBackgroundMonitoring()
        observeRepositoryHazards()
        observeLiveHardwareGps()
        observePassiveImuJoltsAndKinematics()
        observePhase3VoiceAndArbitration()
        observePhase4DmsAndThermalEngine()
        seedCleanSpacedNh5Corridor()
        loadInitialRouteAndWeather()
        startV2vMeshConnector()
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

    private fun observePassiveImuJoltsAndKinematics() {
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
                    voiceAlertManager.arbitrateAndSpeak(
                        utteranceKey = "IMU_${jolt.timestampMillis}",
                        spokenText = "Heavy suspension bump logged automatically for drivers behind you.",
                        priority = AudioPriorityTier.P4_ZERO_TOUCH_PROMPT
                    )
                }

                delay(4500L)
                _uiState.update { it.copy(lastAutoDetectedJoltBanner = null) }
            }
        }

        viewModelScope.launch {
            zeroTouchEngine.kinematicEvents.collectLatest { event ->
                when (event.type) {
                    KinematicAnomalyType.GHOST_BRAKING_CLUSTER -> {
                        _uiState.update {
                            it.copy(
                                lastAutoDetectedJoltBanner = "Pillar 3 Ghost-Braking Logged (${event.decelMps2.roundToInt()} m/s²)"
                            )
                        }
                        delay(4000L)
                        _uiState.update { it.copy(lastAutoDetectedJoltBanner = null) }
                    }
                    KinematicAnomalyType.ABNORMAL_SWERVING -> {
                        triggerV2vAdvisory(V2vBehaviorType.ABNORMAL_SWERVING)
                    }
                    KinematicAnomalyType.RECKLESS_HIGH_SPEED -> {
                        triggerV2vAdvisory(V2vBehaviorType.RECKLESS_APPROACHING)
                    }
                    KinematicAnomalyType.NONE -> Unit
                }
            }
        }
    }

    private fun observePhase3VoiceAndArbitration() {
        viewModelScope.launch {
            voiceAlertManager.speechState.collectLatest { speech ->
                _uiState.update {
                    it.copy(
                        isVoiceSpeaking = speech.isSpeaking,
                        activeAudioPriorityTier = speech.priorityTier,
                        activeSpokenAlertText = speech.spokenText
                    )
                }
            }
        }

        viewModelScope.launch {
            voiceTagEngine.listenStatus.collectLatest { status ->
                _uiState.update { it.copy(voiceListenStatus = status) }
            }
        }

        viewModelScope.launch {
            voiceTagEngine.livePartialTranscript.collectLatest { transcript ->
                _uiState.update { it.copy(liveVoiceTranscript = transcript) }
            }
        }

        viewModelScope.launch {
            voiceTagEngine.parsedCommands.collectLatest { cmd ->
                val state = _uiState.value
                when (cmd.actionType) {
                    VoiceCommandActionType.CONFIRM_EXISTING_HAZARD -> {
                        val targetId = state.activeCriticalAlertHazard?.entity?.hazardId
                            ?: state.nearestHazard?.entity?.hazardId
                        if (targetId != null) {
                            confirmHazardPlusOne(targetId)
                        }
                    }

                    VoiceCommandActionType.DISMISS_ALERT -> {
                        dismissCriticalAlert()
                    }

                    VoiceCommandActionType.BROADCAST_V2V_BEACON -> {
                        val v2vType = when (cmd.v2vCategory) {
                            "RECKLESS" -> V2vBehaviorType.RECKLESS_APPROACHING
                            "ABNORMAL" -> V2vBehaviorType.ABNORMAL_SWERVING
                            else -> V2vBehaviorType.LEARNER_AHEAD
                        }
                        triggerV2vAdvisory(v2vType)
                    }

                    VoiceCommandActionType.PIN_NEW_SURFACE_HAZARD -> {
                        repository.flagRealLifeOrCommunityHazard(
                            latitude = state.carLat,
                            longitude = state.carLon,
                            hazardType = cmd.hazardType,
                            severity = cmd.severity,
                            description = "90% Trust • Hands-Free Voice Tag (${cmd.lanePosition}): \"${cmd.rawTranscript}\"",
                            isDeveloperPersonalPreference = true
                        )
                    }
                }

                _uiState.update {
                    it.copy(
                        lastVoiceTagResultBanner = "🎙️ Voice Intent: \"${cmd.rawTranscript}\" → ${cmd.hazardType}"
                    )
                }

                if (_uiState.value.audioAlertsEnabled) {
                    voiceAlertManager.arbitrateAndSpeak(
                        utteranceKey = "VOICE_TAG_${System.currentTimeMillis()}",
                        spokenText = cmd.humanConfirmationSpeech,
                        priority = AudioPriorityTier.P3_V2V_AND_ADVISORY
                    )
                }

                delay(4500L)
                _uiState.update { it.copy(lastVoiceTagResultBanner = null) }
            }
        }
    }

    /**
     * Phase 4: Observes Background DMS EAR/MAR + Thermal protection events.
     */
    private fun observePhase4DmsAndThermalEngine() {
        viewModelScope.launch {
            dmsEngine.dmsTelemetry.collectLatest { snap ->
                val legacyStatus = when (snap.fatigueLevel) {
                    DriverFatigueLevel.MICROSLEEP_CRITICAL -> DmsDriverStatus.MICROSLEEP_CRITICAL
                    DriverFatigueLevel.YAWN_FATIGUE -> DmsDriverStatus.YAWN_FATIGUE
                    else -> DmsDriverStatus.ATTENTIVE
                }
                _uiState.update {
                    it.copy(
                        dmsTelemetry = snap,
                        dmsStatus = legacyStatus
                    )
                }
            }
        }

        viewModelScope.launch {
            dmsEngine.emergencyAlerts.collectLatest { alert ->
                if (_uiState.value.audioAlertsEnabled) {
                    val priority = if (alert.level.isCriticalOverride) {
                        AudioPriorityTier.P1_IMMEDIATE_OVERRIDE
                    } else {
                        AudioPriorityTier.P3_V2V_AND_ADVISORY
                    }
                    voiceAlertManager.arbitrateAndSpeak(
                        utteranceKey = "DMS_${alert.level.name}_${alert.timestampMillis / 6000}",
                        spokenText = alert.spokenWarning,
                        priority = priority
                    )
                }

                if (alert.shouldBroadcastAbnormalV2v) {
                    _uiState.update {
                        it.copy(activeV2vAdvisory = V2vBehaviorType.ABNORMAL_SWERVING)
                    }
                    viewModelScope.launch {
                        repository.broadcastV2vBeaconToMesh(
                            latitude = _uiState.value.carLat,
                            longitude = _uiState.value.carLon,
                            bearingDegrees = _uiState.value.bearingDegrees,
                            speedKmh = _uiState.value.speedKmh,
                            behaviorType = "SWERVING"
                        )
                    }
                }
            }
        }
    }

    private fun startV2vMeshConnector() {
        if (v2vMeshJob?.isActive == true) return
        v2vMeshJob = viewModelScope.launch {
            while (isActive) {
                delay(4000L) // Poll & broadcast every 4 seconds
                val currentState = _uiState.value
                if (!currentState.isVehicleVisibilityOn || currentState.forceOfflineSqliteMode) {
                    if (currentState.nearbyV2vVehicles.isNotEmpty()) {
                        _uiState.update { it.copy(nearbyV2vVehicles = emptyList()) }
                    }
                    continue
                }

                val lat = currentState.carLat
                val lon = currentState.carLon
                val bearing = currentState.bearingDegrees
                val speed = currentState.speedKmh

                if (!isValidCoordinate(lat, lon)) continue

                val behaviorType = when {
                    currentState.isBroadcastingLearnerMode -> "LEARNER"
                    currentState.activeV2vAdvisory == V2vBehaviorType.RECKLESS_APPROACHING -> "RECKLESS"
                    currentState.activeV2vAdvisory == V2vBehaviorType.ABNORMAL_SWERVING -> "SWERVING"
                    else -> "CONNECTED_CRUISER"
                }

                // 1. Broadcast this vehicle's presence to the highway V2V mesh
                repository.broadcastV2vBeaconToMesh(
                    latitude = lat,
                    longitude = lon,
                    bearingDegrees = bearing,
                    speedKmh = speed,
                    behaviorType = behaviorType
                )

                // 2. Poll for other visible vehicles in the 500m forward highway sector
                val peers = repository.pollNearbyV2vBeacons(
                    latitude = lat,
                    longitude = lon,
                    bearingDegrees = bearing
                )

                _uiState.update { it.copy(nearbyV2vVehicles = peers) }

                // 3. Audio & Visual Notification Mode when vehicles appear
                if (currentState.audioAlertsEnabled) {
                    peers.firstOrNull()?.let { peer ->
                        val peerKey = "${peer.vehicleHash}_${peer.behaviorType}"
                        if (!announcedV2vPeerHashes.contains(peerKey)) {
                            announcedV2vPeerHashes.add(peerKey)
                            if (announcedV2vPeerHashes.size > 20) {
                                announcedV2vPeerHashes.clear()
                                announcedV2vPeerHashes.add(peerKey)
                            }
                            when {
                                peer.behaviorType.contains("RECKLESS", ignoreCase = true) -> {
                                    voiceAlertManager.arbitrateAndSpeak(
                                        utteranceKey = "V2V_ALERT_$peerKey",
                                        spokenText = "Warning: Reckless vehicle detected ${peer.distanceMeters.roundToInt()} meters ahead on your highway corridor.",
                                        priority = AudioPriorityTier.P1_IMMEDIATE_OVERRIDE
                                    )
                                }
                                peer.behaviorType.contains("LEARNER", ignoreCase = true) -> {
                                    voiceAlertManager.arbitrateAndSpeak(
                                        utteranceKey = "V2V_ALERT_$peerKey",
                                        spokenText = "Advisory: Learner driver vehicle ${peer.distanceMeters.roundToInt()} meters ahead.",
                                        priority = AudioPriorityTier.P3_V2V_AND_ADVISORY
                                    )
                                }
                                else -> {
                                    voiceAlertManager.arbitrateAndSpeak(
                                        utteranceKey = "V2V_ALERT_$peerKey",
                                        spokenText = "Connected vehicle ${peer.distanceMeters.roundToInt()} meters ahead moving at ${peer.speedKmh.roundToInt()} kilometers per hour.",
                                        priority = AudioPriorityTier.P3_V2V_AND_ADVISORY
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun startHandsFreeVoiceTagging(forConfirmationOnly: Boolean = false) {
        voiceAlertManager.stopSpeakingImmediately()
        voiceTagEngine.startHandsFreeListening(forConfirmationOnly)
    }

    fun triggerSimulatedVoiceTag(forConfirmationOnly: Boolean = false) {
        voiceAlertManager.stopSpeakingImmediately()
        voiceTagEngine.simulateNextVoiceCommand(forConfirmationOnly)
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

        if ((state.stage == NavigationStage.ACTIVE_DRIVING_COCKPIT ||
                state.stage == NavigationStage.ANDROID_AUTO_PREVIEW) &&
            state.audioAlertsEnabled
        ) {
            if (criticalAlert != null && criticalAlert.entity.hazardId != lastSpokenHazardId) {
                lastSpokenHazardId = criticalAlert.entity.hazardId
                val distRounded = criticalAlert.distanceMeters.roundToInt()
                voiceAlertManager.arbitrateAndSpeak(
                    utteranceKey = criticalAlert.entity.hazardId,
                    spokenText = "Caution. ${criticalAlert.cleanTitle} $distRounded meters ahead. Say Confirm to verify.",
                    priority = AudioPriorityTier.P2_CRITICAL_HAZARD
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

    fun openAndroidAutoHeadUnitPreview() {
        _uiState.update {
            it.copy(
                stage = NavigationStage.ANDROID_AUTO_PREVIEW,
                mapLayerMode = HearWayMapLayerMode.DARK_NIGHT,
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
        if (nextState) {
            viewModelScope.launch {
                repository.broadcastV2vBeaconToMesh(
                    latitude = _uiState.value.carLat,
                    longitude = _uiState.value.carLon,
                    bearingDegrees = _uiState.value.bearingDegrees,
                    speedKmh = _uiState.value.speedKmh,
                    behaviorType = "LEARNER"
                )
            }
        }
        if (nextState && _uiState.value.audioAlertsEnabled) {
            voiceAlertManager.arbitrateAndSpeak(
                utteranceKey = "V2V_LEARNER_MODE",
                spokenText = V2vBehaviorType.LEARNER_AHEAD.voiceAnnouncement,
                priority = AudioPriorityTier.P3_V2V_AND_ADVISORY
            )
        }
    }

    fun triggerV2vAdvisory(type: V2vBehaviorType) {
        _uiState.update { it.copy(activeV2vAdvisory = type) }
        viewModelScope.launch {
            repository.broadcastV2vBeaconToMesh(
                latitude = _uiState.value.carLat,
                longitude = _uiState.value.carLon,
                bearingDegrees = _uiState.value.bearingDegrees,
                speedKmh = _uiState.value.speedKmh,
                behaviorType = type.name
            )
        }
        if (type != V2vBehaviorType.NONE && _uiState.value.audioAlertsEnabled) {
            val priority = if (type == V2vBehaviorType.RECKLESS_APPROACHING) {
                AudioPriorityTier.P1_IMMEDIATE_OVERRIDE
            } else {
                AudioPriorityTier.P3_V2V_AND_ADVISORY
            }
            voiceAlertManager.arbitrateAndSpeak(
                utteranceKey = "V2V_${type.name}",
                spokenText = type.voiceAnnouncement,
                priority = priority
            )
        }
    }

    fun toggleVehicleVisibility(enabled: Boolean) {
        repository.setV2vVisibilityEnabled(enabled)
        _uiState.update { it.copy(isVehicleVisibilityOn = enabled) }
        if (!enabled) {
            _uiState.update { it.copy(nearbyV2vVehicles = emptyList()) }
            viewModelScope.launch {
                repository.removeV2vBeaconFromMesh()
            }
        }
    }

    fun cycleDmsSimulationState() {
        dmsEngine.cycleSimulatedDmsScenario()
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
        v2vMeshJob?.cancel()
        zeroTouchEngine.stopPassiveMonitoring()
        dmsEngine.stopBackgroundMonitoring()
        voiceTagEngine.shutdown()
    }
}
