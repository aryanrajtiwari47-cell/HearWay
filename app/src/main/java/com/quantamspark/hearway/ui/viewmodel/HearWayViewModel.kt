package com.quantamspark.hearway.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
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
import com.quantamspark.hearway.core.navigation.HighwayCorridorAdvisoryEngine
import com.quantamspark.hearway.core.navigation.PlaceSearchResult
import com.quantamspark.hearway.core.navigation.RouteCongestionLevel
import com.quantamspark.hearway.core.navigation.TrafficJamAheadAlert
import com.quantamspark.hearway.core.navigation.UpcomingTollAlert
import com.quantamspark.hearway.core.network.OfflineOutboxSyncWorker
import com.quantamspark.hearway.core.security.SecurityAndModeManager
import com.quantamspark.hearway.core.security.VehicleProfile
import com.quantamspark.hearway.core.sensors.KinematicAnomalyType
import com.quantamspark.hearway.core.sensors.WeatherCorridorRisk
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
    context: Context,
    private val repository: CorridorCacheRepository,
    private val securityManager: SecurityAndModeManager,
    private val voiceAlertManager: VoiceAlertManager,
    private val voiceTagEngine: HandsFreeVoiceTagEngine,
    private val routingEngine: HearWayRoutingAndSearchEngine,
    private val zeroTouchEngine: ZeroTouchAnomalyAndV2vEngine,
    private val dmsEngine: DriverFatigueAndThermalEngine
) : ViewModel() {

    private val appContext = context.applicationContext

    private val _uiState = MutableStateFlow(
        HearWayUiState(
            stage = if (securityManager.hasCompletedOnboarding.value) {
                NavigationStage.ROUTE_PREVIEW_PRECACHE
            } else {
                NavigationStage.ONBOARDING_WALKTHROUGH
            },
            hasCompletedOnboarding = securityManager.hasCompletedOnboarding.value,
            v2vVehicleVisibilityEnabled = securityManager.v2vVisibilityEnabled.value,
            isVehicleVisibilityOn = securityManager.v2vVisibilityEnabled.value,
            cameraDmsEnabled = securityManager.cameraDmsEnabled.value,
            vehicleProfile = securityManager.vehicleProfile.value,
            audioAlertsEnabled = securityManager.audioAlertsEnabled.value,
            nightModeOledEnabled = securityManager.nightModeOledEnabled.value,
            mapLayerMode = if (securityManager.nightModeOledEnabled.value) {
                HearWayMapLayerMode.DARK_NIGHT
            } else {
                HearWayMapLayerMode.STANDARD_VECTOR
            },
            showPrivacyConsentModal = !securityManager.hasAcceptedPrivacyConsent.value
        )
    )
    val uiState: StateFlow<HearWayUiState> = _uiState.asStateFlow()

    private var rawHazards: List<HazardEntity> = emptyList()
    private var dismissedHazardId: String? = null
    private var lastSpokenHazardId: String? = null
    private val announcedTollIds = mutableSetOf<String>()
    private val announcedTrafficJamIds = mutableSetOf<String>()
    private var lastAnnouncedWeatherSummary: String? = null
    private val announcedPeerVehicleHashes = mutableSetOf<String>()
    private var autoDriveJob: Job? = null
    private var searchDebounceJob: Job? = null
    private var v2vConnectorJob: Job? = null

    init {
        zeroTouchEngine.startPassiveMonitoring()
        zeroTouchEngine.setVehicleProfile(securityManager.vehicleProfile.value)
        dmsEngine.startBackgroundMonitoring()
        dmsEngine.setCameraDmsActiveState(securityManager.cameraDmsEnabled.value)
        dmsEngine.setRiderMode(
            isRider = securityManager.vehicleProfile.value == VehicleProfile.TWO_WHEELER,
            cameraDmsSettingEnabled = securityManager.cameraDmsEnabled.value
        )
        observeRepositoryHazards()
        observeLiveHardwareGps()
        observePassiveImuJoltsAndKinematics()
        observePhase3VoiceAndArbitration()
        observePhase4DmsAndThermalEngine()
        observeCsvLoggerTelemetry()
        startLiveV2vMeshConnectorLoop()
        loadInitialRouteAndWeather()
    }

    private fun isValidCoordinate(lat: Double, lon: Double): Boolean {
        if (abs(lat) < 0.001 && abs(lon) < 0.001) return false
        return lat in -90.0..90.0 && lon in -180.0..180.0
    }

    fun acceptPrivacyConsent() {
        securityManager.acceptPrivacyAndTelemetryConsent()
        _uiState.update { it.copy(showPrivacyConsentModal = false) }
    }

    private fun observeCsvLoggerTelemetry() {
        viewModelScope.launch {
            zeroTouchEngine.csvDataLogger.isLogging.collectLatest { logging ->
                _uiState.update { it.copy(isCsvDatasetLogging = logging) }
            }
        }
        viewModelScope.launch {
            zeroTouchEngine.csvDataLogger.loggedRowCount.collectLatest { count ->
                _uiState.update { it.copy(csvLoggedSamplesCount = count) }
            }
        }
    }

    fun toggleCsvDriveRecording(): String {
        val info = zeroTouchEngine.csvDataLogger.toggleLoggingSession()
        _uiState.update { it.copy(lastCsvStatusToast = info) }
        return info
    }

    fun tagGroundTruthMlEvent(label: String) {
        if (_uiState.value.speedKmh > 5f) {
            _uiState.update {
                it.copy(lastAutoDetectedJoltBanner = "Tagging locked while moving (>5 km/h) for driver safety")
            }
            viewModelScope.launch {
                delay(2500L)
                _uiState.update { it.copy(lastAutoDetectedJoltBanner = null) }
            }
            return
        }
        zeroTouchEngine.csvDataLogger.tagRecentRoadEvent(label)
        viewModelScope.launch {
            _uiState.update {
                it.copy(lastAutoDetectedJoltBanner = "ML CSV Tagged: $label (past 1.5s)")
            }
            delay(2500L)
            _uiState.update { it.copy(lastAutoDetectedJoltBanner = null) }
        }
    }

    private fun startLiveV2vMeshConnectorLoop() {
        v2vConnectorJob?.cancel()
        v2vConnectorJob = viewModelScope.launch {
            while (isActive) {
                val state = _uiState.value
                if (state.v2vVehicleVisibilityEnabled && state.isHardwareGpsLocked && !state.forceOfflineSqliteMode && isValidCoordinate(state.carLat, state.carLon)) {
                    val myBehavior = when {
                        state.activeV2vAdvisory == V2vBehaviorType.HARD_BRAKE_AHEAD -> "HARD_BRAKE"
                        state.activeV2vAdvisory == V2vBehaviorType.RECKLESS_APPROACHING -> "RECKLESS"
                        state.activeV2vAdvisory == V2vBehaviorType.ABNORMAL_SWERVING -> "ABNORMAL_SWERVING"
                        state.isBroadcastingLearnerMode -> "LEARNER"
                        else -> "VISIBLE_VEHICLE"
                    }
                    repository.broadcastV2vBeaconToMesh(
                        latitude = state.carLat,
                        longitude = state.carLon,
                        bearingDegrees = state.bearingDegrees,
                        speedKmh = state.speedKmh,
                        behaviorType = myBehavior,
                        forceVisibleOverride = true
                    )

                    val remotePeers = repository.pollNearbyV2vBeacons(
                        latitude = state.carLat,
                        longitude = state.carLon,
                        bearingDegrees = state.bearingDegrees
                    )

                    val mappedPeers = remotePeers.map { dto ->
                        NearbyPeerVehicleUiModel(
                            vehicleHash = dto.vehicleHash,
                            latitude = dto.latitude,
                            longitude = dto.longitude,
                            bearingDegrees = dto.bearingDegrees.toFloat(),
                            speedKmh = dto.speedKmh.roundToInt(),
                            distanceMeters = dto.distanceMeters.roundToInt(),
                            behaviorType = dto.behaviorType,
                            relativePosition = dto.relativePosition
                        )
                    }

                    val closestPeer = mappedPeers.firstOrNull()
                    if (closestPeer != null) {
                        val inferredAdvisory = when (closestPeer.behaviorType.uppercase()) {
                            "HARD_BRAKE" -> V2vBehaviorType.HARD_BRAKE_AHEAD
                            "RECKLESS" -> V2vBehaviorType.RECKLESS_APPROACHING
                            "ABNORMAL_SWERVING" -> V2vBehaviorType.ABNORMAL_SWERVING
                            "LEARNER" -> V2vBehaviorType.LEARNER_AHEAD
                            else -> V2vBehaviorType.NORMAL_PEER_VISIBLE
                        }

                        _uiState.update {
                            it.copy(
                                nearbyPeerVehicles = mappedPeers,
                                activeV2vAdvisory = inferredAdvisory
                            )
                        }

                        // Key by peer + behavior so escalation (e.g. VISIBLE_VEHICLE -> HARD_BRAKE) re-alerts immediately
                        val alertKey = "${closestPeer.vehicleHash}_${inferredAdvisory.name}"
                        if (announcedPeerVehicleHashes.add(alertKey) &&
                            state.audioAlertsEnabled
                        ) {
                            val priority = if (inferredAdvisory == V2vBehaviorType.HARD_BRAKE_AHEAD ||
                                inferredAdvisory == V2vBehaviorType.RECKLESS_APPROACHING
                            ) {
                                AudioPriorityTier.P1_IMMEDIATE_OVERRIDE
                            } else {
                                AudioPriorityTier.P3_V2V_AND_ADVISORY
                            }
                            val baseTitle = when (inferredAdvisory) {
                                V2vBehaviorType.HARD_BRAKE_AHEAD -> "Emergency hard braking"
                                V2vBehaviorType.RECKLESS_APPROACHING -> "High-speed reckless vehicle"
                                V2vBehaviorType.ABNORMAL_SWERVING -> "Erratic lane behavior"
                                V2vBehaviorType.LEARNER_AHEAD -> "Learner vehicle"
                                V2vBehaviorType.NORMAL_PEER_VISIBLE -> "Connected vehicle"
                                V2vBehaviorType.NONE -> ""
                            }
                            val dirPhrase = if (closestPeer.relativePosition == "BEHIND") {
                                "approaching from behind"
                            } else {
                                "ahead"
                            }
                            val spokenText = if (baseTitle.isNotEmpty()) {
                                "$baseTitle $dirPhrase, ${closestPeer.distanceMeters} meters."
                            } else {
                                "${closestPeer.distanceMeters} meters."
                            }
                            voiceAlertManager.arbitrateAndSpeak(
                                utteranceKey = "PEER_$alertKey",
                                spokenText = spokenText,
                                priority = priority
                            )
                        }
                    } else {
                        // Bug fix: clear stale peer banner when peers move out of 500m range
                        announcedPeerVehicleHashes.clear()
                        _uiState.update {
                            it.copy(
                                nearbyPeerVehicles = emptyList(),
                                activeV2vAdvisory = if (it.isBroadcastingLearnerMode) {
                                    V2vBehaviorType.LEARNER_AHEAD
                                } else {
                                    V2vBehaviorType.NONE
                                }
                            )
                        }
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            nearbyPeerVehicles = emptyList(),
                            activeV2vAdvisory = V2vBehaviorType.NONE
                        )
                    }
                }
                delay(1_200L)
            }
        }
    }

    fun toggleV2vVehicleVisibility(enabled: Boolean) {
        securityManager.setV2vVehicleVisibility(enabled)
        _uiState.update {
            it.copy(
                v2vVehicleVisibilityEnabled = enabled,
                isVehicleVisibilityOn = enabled,
                isBroadcastingLearnerMode = if (!enabled) false else it.isBroadcastingLearnerMode
            )
        }
        viewModelScope.launch {
            val s = _uiState.value
            repository.broadcastV2vBeaconToMesh(
                latitude = s.carLat,
                longitude = s.carLon,
                bearingDegrees = s.bearingDegrees,
                speedKmh = s.speedKmh,
                behaviorType = if (enabled) "VISIBLE_VEHICLE" else "HIDDEN",
                forceVisibleOverride = enabled
            )
        }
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
                    "91% Trust • 4 Vertical Gravity-Normalized IMU Jolts + Voice Tag: Left Lane"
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

                repository.recordPassiveImuSuspensionJolt(
                    latitude = jolt.latitude,
                    longitude = jolt.longitude,
                    peakGForce = jolt.peakGForce,
                    speedKmh = jolt.speedKmhAtImpact,
                    inferredHazardType = jolt.inferredHazardType
                )
                OfflineOutboxSyncWorker.enqueueWhenNetworkAvailable(appContext)

                if (_uiState.value.audioAlertsEnabled) {
                    voiceAlertManager.arbitrateAndSpeak(
                        utteranceKey = "IMU_${jolt.timestampMillis}",
                        spokenText = "Heavy suspension bump logged permanently to highway corridor.",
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
                        repository.recordGhostBrakingCluster(
                            latitude = event.latitude,
                            longitude = event.longitude,
                            decelMps2 = event.decelMps2
                        )
                        // Immediately relay HARD_BRAKE V2V beacon to trailing vehicles within 500m
                        triggerV2vAdvisory(V2vBehaviorType.HARD_BRAKE_AHEAD)
                        _uiState.update {
                            it.copy(
                                lastAutoDetectedJoltBanner = "Hard Braking V2V Broadcasted (${event.decelMps2.roundToInt()} m/s²)"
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
                        OfflineOutboxSyncWorker.enqueueWhenNetworkAvailable(appContext)
                    }
                }

                _uiState.update {
                    it.copy(
                        lastVoiceTagResultBanner = "Voice Tag: \"${cmd.rawTranscript}\" : ${cmd.hazardType}"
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
                    triggerV2vAdvisory(V2vBehaviorType.ABNORMAL_SWERVING)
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
            val routeTolls = HighwayCorridorAdvisoryEngine.filterTollPlazasForRoute(computedRoute)
            repository.sync500mRouteCorridor(startLat, startLon)

            val firstStep = computedRoute.steps.firstOrNull()
            _uiState.update {
                it.copy(
                    activeRoute = computedRoute,
                    isComputingRoute = false,
                    isCorridorPreCached = true,
                    preCacheProgress = 1.0f,
                    weatherRisk = weather,
                    routeTollPlazas = routeTolls,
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
        // 30-degree ahead-of-vehicle bearing filter when moving (> 12 km/h) so opposite/behind hazards don't false-alert
        val criticalAlert = evaluated.firstOrNull { candidate ->
            val withinCriticalRange = candidate.distanceMeters <= 125.0 &&
                candidate.tier == AnomalyThreatTier.RED_CRITICAL &&
                candidate.entity.hazardId != dismissedHazardId
            if (!withinCriticalRange) return@firstOrNull false
            if (state.speedKmh < 12f || candidate.distanceMeters < 15.0) return@firstOrNull true
            val bearingToHazard = routingEngine.computeBearingDegrees(
                state.carLat,
                state.carLon,
                candidate.entity.latitude,
                candidate.entity.longitude
            )
            val angleDiff = abs(((state.bearingDegrees - bearingToHazard + 540f) % 360f) - 180f)
            angleDiff <= 30f
        }

        val upcomingToll = HighwayCorridorAdvisoryEngine.detectUpcomingTollPlaza(
            carLat = state.carLat,
            carLon = state.carLon,
            routeTolls = state.routeTollPlazas.ifEmpty { HighwayCorridorAdvisoryEngine.OFFLINE_INDIAN_TOLL_PLAZAS },
            isTwoWheeler = state.vehicleProfile == VehicleProfile.TWO_WHEELER
        )
        val trafficJamAhead = HighwayCorridorAdvisoryEngine.detectTrafficJamAhead(
            carLat = state.carLat,
            carLon = state.carLon,
            route = state.activeRoute
        )

        _uiState.update {
            it.copy(
                evaluatedHazards = evaluated,
                nearestHazard = nearest,
                activeCriticalAlertHazard = criticalAlert,
                upcomingTollAlert = upcomingToll,
                trafficJamAheadAlert = trafficJamAhead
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
            } else if (trafficJamAhead != null && announcedTrafficJamIds.add(trafficJamAhead.jamId)) {
                voiceAlertManager.arbitrateAndSpeak(
                    utteranceKey = trafficJamAhead.jamId,
                    spokenText = trafficJamAhead.spokenAlert,
                    priority = AudioPriorityTier.P3_V2V_AND_ADVISORY
                )
            } else if (upcomingToll != null && announcedTollIds.add(upcomingToll.toll.tollId)) {
                voiceAlertManager.arbitrateAndSpeak(
                    utteranceKey = upcomingToll.toll.tollId,
                    spokenText = upcomingToll.spokenAlert,
                    priority = AudioPriorityTier.P3_V2V_AND_ADVISORY
                )
            } else {
                val weatherSpeech = state.weatherRisk.spokenAdvisory
                if (weatherSpeech != null && lastAnnouncedWeatherSummary != state.weatherRisk.conditionSummary) {
                    lastAnnouncedWeatherSummary = state.weatherRisk.conditionSummary
                    voiceAlertManager.arbitrateAndSpeak(
                        utteranceKey = "WEATHER_${state.weatherRisk.conditionSummary}",
                        spokenText = weatherSpeech,
                        priority = if (state.weatherRisk.isSevereVisibility) {
                            AudioPriorityTier.P2_CRITICAL_HAZARD
                        } else {
                            AudioPriorityTier.P3_V2V_AND_ADVISORY
                        }
                    )
                }
            }
        }
    }

    fun startNavigationCockpit() {
        val routeStart = _uiState.value.activeRoute.polylineCoordinates.firstOrNull()
        _uiState.update {
            it.copy(
                stage = NavigationStage.ACTIVE_DRIVING_COCKPIT,
                isFreeRideMode = false,
                carLat = routeStart?.first ?: it.carLat,
                carLon = routeStart?.second ?: it.carLon,
                recenterTrigger = it.recenterTrigger + 1
            )
        }
        recalculateSpatialThreatRadar()
    }

    fun startFreeRideNavigation() {
        _uiState.update {
            it.copy(
                stage = NavigationStage.ACTIVE_DRIVING_COCKPIT,
                isFreeRideMode = true,
                nextTurnInstruction = "Free Cruise • Live Spatial Hazard Radar Active",
                recenterTrigger = it.recenterTrigger + 1
            )
        }
        recalculateSpatialThreatRadar()
    }

    fun toggleFreeRideMode(enabled: Boolean) {
        _uiState.update {
            it.copy(
                isFreeRideMode = enabled,
                nextTurnInstruction = if (enabled) {
                    "Free Cruise • Live Spatial Hazard Radar Active"
                } else {
                    "Continue straight on ${it.activeRoute.primaryHighwayCode} towards ${it.activeRoute.destinationName}"
                }
            )
        }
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

    fun openDemoSimulationLab() {
        _uiState.update { it.copy(stage = NavigationStage.DEMO_MODE_LAB) }
    }

    fun openSettings() {
        _uiState.update { it.copy(stage = NavigationStage.SETTINGS_SCREEN) }
    }

    fun completeOnboarding() {
        securityManager.setOnboardingCompleted(true)
        _uiState.update {
            it.copy(
                hasCompletedOnboarding = true,
                stage = NavigationStage.ROUTE_PREVIEW_PRECACHE
            )
        }
    }

    fun openOnboardingWalkthrough() {
        _uiState.update {
            it.copy(stage = NavigationStage.ONBOARDING_WALKTHROUGH)
        }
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

    fun simulateDtiHardBrakeV2v() {
        val state = _uiState.value
        val simPeer = NearbyPeerVehicleUiModel(
            vehicleHash = "DTI_SIM_LEAD_CAR",
            latitude = state.carLat + 0.0004,
            longitude = state.carLon - 0.0002,
            bearingDegrees = state.bearingDegrees,
            speedKmh = 58,
            distanceMeters = 45,
            behaviorType = "HARD_BRAKE",
            relativePosition = "AHEAD"
        )
        _uiState.update {
            it.copy(
                nearbyPeerVehicles = listOf(simPeer),
                activeV2vAdvisory = V2vBehaviorType.HARD_BRAKE_AHEAD
            )
        }
        if (state.audioAlertsEnabled) {
            voiceAlertManager.arbitrateAndSpeak(
                utteranceKey = "DTI_HARD_BRAKE_${System.currentTimeMillis()}",
                spokenText = "Emergency hard braking ahead, 45 meters. Prepare to stop.",
                priority = AudioPriorityTier.P1_IMMEDIATE_OVERRIDE
            )
        }
    }

    fun simulateDtiUpcomingToll() {
        val state = _uiState.value
        val toll = HighwayCorridorAdvisoryEngine.OFFLINE_INDIAN_TOLL_PLAZAS.first()
        val isTwoWheeler = state.vehicleProfile == VehicleProfile.TWO_WHEELER
        val feeText = if (isTwoWheeler) {
            "2-Wheeler Exempt • Use side lane"
        } else {
            "Est. ₹${toll.estimatedCarFeeInr} • Keep FASTag ready"
        }
        val spoken = if (isTwoWheeler) {
            "Toll plaza ahead in 800 meters. ${toll.name}. Keep to the two wheeler lane."
        } else {
            "Toll plaza ahead in 800 meters. ${toll.name}, estimated ${toll.estimatedCarFeeInr} rupees. Keep FASTag ready."
        }
        val alert = UpcomingTollAlert(
            toll = toll,
            distanceMeters = 800.0,
            bannerTitle = "TOLL PLAZA • 800 m",
            bannerSubtitle = "${toll.name} • $feeText",
            spokenAlert = spoken
        )
        _uiState.update { it.copy(upcomingTollAlert = alert) }
        if (state.audioAlertsEnabled) {
            voiceAlertManager.arbitrateAndSpeak(
                utteranceKey = "DTI_TOLL_${System.currentTimeMillis()}",
                spokenText = spoken,
                priority = AudioPriorityTier.P3_V2V_AND_ADVISORY
            )
        }
    }

    fun simulateDtiTrafficJam() {
        val state = _uiState.value
        val spoken = "Heavy traffic jam 1.2 kilometers ahead. Expect 8 minutes delay, prepare to slow down."
        val jam = TrafficJamAheadAlert(
            jamId = "DTI_SIM_JAM",
            distanceMeters = 1200.0,
            congestionLevel = RouteCongestionLevel.HEAVY_CONGESTION,
            estimatedDelayMinutes = 8,
            bannerTitle = "HEAVY TRAFFIC JAM • 1.2 km AHEAD",
            bannerSubtitle = "${state.activeRoute.primaryHighwayCode} • +8 min delay expected",
            spokenAlert = spoken
        )
        _uiState.update { it.copy(trafficJamAheadAlert = jam) }
        if (state.audioAlertsEnabled) {
            voiceAlertManager.arbitrateAndSpeak(
                utteranceKey = "DTI_JAM_${System.currentTimeMillis()}",
                spokenText = spoken,
                priority = AudioPriorityTier.P3_V2V_AND_ADVISORY
            )
        }
    }

    fun simulateDtiDenseFog() {
        val state = _uiState.value
        val isCurrentlyFoggy = state.weatherRisk.isSevereVisibility
        val nextWeather = if (isCurrentlyFoggy) {
            WeatherCorridorRisk()
        } else {
            ZeroTouchAnomalyAndV2vEngine.evaluateWeatherAdvisory(
                precipMm = 0.0,
                weatherCode = 45,
                visibilityMeters = 280,
                windSpeedKmh = 18f
            )
        }
        val baseRadius = SpeedGeofenceEngine.calculateDynamicRadiusMeters(state.speedKmh.coerceAtLeast(60f))
        _uiState.update {
            it.copy(
                weatherRisk = nextWeather,
                activeGeofenceMeters = baseRadius * nextWeather.radarMultiplier
            )
        }
        if (state.audioAlertsEnabled && nextWeather.spokenAdvisory != null) {
            voiceAlertManager.arbitrateAndSpeak(
                utteranceKey = "DTI_FOG_${System.currentTimeMillis()}",
                spokenText = nextWeather.spokenAdvisory!!,
                priority = AudioPriorityTier.P2_CRITICAL_HAZARD
            )
        }
    }

    fun clearDtiDemoScenarios() {
        val state = _uiState.value
        val baseRadius = SpeedGeofenceEngine.calculateDynamicRadiusMeters(state.speedKmh)
        _uiState.update {
            it.copy(
                nearbyPeerVehicles = emptyList(),
                activeV2vAdvisory = V2vBehaviorType.NONE,
                upcomingTollAlert = null,
                trafficJamAheadAlert = null,
                weatherRisk = WeatherCorridorRisk(),
                activeGeofenceMeters = baseRadius
            )
        }
    }

    fun toggleLearnerBroadcastMode() {
        val nextState = !_uiState.value.isBroadcastingLearnerMode
        if (nextState && !_uiState.value.v2vVehicleVisibilityEnabled) {
            toggleV2vVehicleVisibility(true)
        }
        _uiState.update {
            it.copy(
                isBroadcastingLearnerMode = nextState,
                activeV2vAdvisory = if (nextState) V2vBehaviorType.LEARNER_AHEAD else V2vBehaviorType.NONE
            )
        }
        viewModelScope.launch {
            val s = _uiState.value
            repository.broadcastV2vBeaconToMesh(
                latitude = s.carLat,
                longitude = s.carLon,
                bearingDegrees = s.bearingDegrees,
                speedKmh = s.speedKmh,
                behaviorType = if (nextState) "LEARNER" else "VISIBLE_VEHICLE"
            )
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
        val state = _uiState.value
        if (type != V2vBehaviorType.NONE) {
            viewModelScope.launch {
                val code = when (type) {
                    V2vBehaviorType.HARD_BRAKE_AHEAD -> "HARD_BRAKE"
                    V2vBehaviorType.RECKLESS_APPROACHING -> "RECKLESS"
                    V2vBehaviorType.ABNORMAL_SWERVING -> "ABNORMAL_SWERVING"
                    V2vBehaviorType.LEARNER_AHEAD -> "LEARNER"
                    else -> "VISIBLE_VEHICLE"
                }
                repository.broadcastV2vBeaconToMesh(
                    latitude = state.carLat,
                    longitude = state.carLon,
                    bearingDegrees = state.bearingDegrees,
                    speedKmh = state.speedKmh,
                    behaviorType = code
                )
            }
            if (state.audioAlertsEnabled) {
                val priority = if (type == V2vBehaviorType.RECKLESS_APPROACHING ||
                    type == V2vBehaviorType.HARD_BRAKE_AHEAD
                ) {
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
            OfflineOutboxSyncWorker.enqueueWhenNetworkAvailable(appContext)
            _uiState.update { it.copy(showReportBottomSheet = false) }
        }
    }

    fun confirmHazardPlusOne(hazardId: String) {
        viewModelScope.launch {
            repository.confirmHazardByUpcomingDriver(hazardId)
            OfflineOutboxSyncWorker.enqueueWhenNetworkAvailable(appContext)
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
        securityManager.setAudioAlertsEnabled(enabled)
        _uiState.update { it.copy(audioAlertsEnabled = enabled) }
    }

    fun toggleNightModeOled(enabled: Boolean) {
        securityManager.setNightModeOledEnabled(enabled)
        _uiState.update {
            it.copy(
                nightModeOledEnabled = enabled,
                mapLayerMode = if (enabled) HearWayMapLayerMode.DARK_NIGHT else HearWayMapLayerMode.STANDARD_VECTOR
            )
        }
    }

    fun toggleOfflineMode(enabled: Boolean) {
        _uiState.update { it.copy(forceOfflineSqliteMode = enabled) }
    }

    fun toggleCameraDms(enabled: Boolean) {
        securityManager.setCameraDmsEnabled(enabled)
        dmsEngine.setCameraDmsActiveState(enabled)
        _uiState.update { it.copy(cameraDmsEnabled = enabled) }
    }

    fun setVehicleProfile(profile: VehicleProfile) {
        securityManager.setVehicleProfile(profile)
        zeroTouchEngine.setVehicleProfile(profile)
        val isRider = profile == VehicleProfile.TWO_WHEELER
        dmsEngine.setRiderMode(isRider, securityManager.cameraDmsEnabled.value)
        _uiState.update { it.copy(vehicleProfile = profile) }
    }

    fun handleHardwareConfirmOrReportTrigger() {
        val state = _uiState.value
        val activeCritical = state.activeCriticalAlertHazard
        if (activeCritical != null) {
            confirmHazardPlusOne(activeCritical.entity.hazardId)
            if (state.audioAlertsEnabled) {
                voiceAlertManager.speakRawText("Confirmed hazard.", flush = false)
            }
        } else if (state.stage == NavigationStage.ACTIVE_DRIVING_COCKPIT) {
            openReportSheetAt(state.carLat, state.carLon)
        }
    }

    override fun onCleared() {
        super.onCleared()
        v2vConnectorJob?.cancel()
        zeroTouchEngine.stopPassiveMonitoring()
        dmsEngine.stopBackgroundMonitoring()
        voiceTagEngine.shutdown()
    }

    companion object {
        fun provideFactory(
            context: Context,
            repository: CorridorCacheRepository,
            securityManager: SecurityAndModeManager,
            voiceAlertManager: VoiceAlertManager,
            voiceTagEngine: HandsFreeVoiceTagEngine,
            routingEngine: HearWayRoutingAndSearchEngine,
            zeroTouchEngine: ZeroTouchAnomalyAndV2vEngine,
            dmsEngine: DriverFatigueAndThermalEngine
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return HearWayViewModel(
                    context = context.applicationContext,
                    repository = repository,
                    securityManager = securityManager,
                    voiceAlertManager = voiceAlertManager,
                    voiceTagEngine = voiceTagEngine,
                    routingEngine = routingEngine,
                    zeroTouchEngine = zeroTouchEngine,
                    dmsEngine = dmsEngine
                ) as T
            }
        }
    }
}
