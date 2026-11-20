package com.quantamspark.hearway.ui.viewmodel

import androidx.compose.ui.graphics.Color
import com.quantamspark.hearway.core.audio.AudioPriorityTier
import com.quantamspark.hearway.core.audio.VoiceListenStatus
import com.quantamspark.hearway.core.dms.DmsTelemetrySnapshot
import com.quantamspark.hearway.core.navigation.ComputedHighwayRoute
import com.quantamspark.hearway.core.navigation.HearWayRoutingAndSearchEngine
import com.quantamspark.hearway.core.navigation.PlaceSearchResult
import com.quantamspark.hearway.core.navigation.RouteCongestionLevel
import com.quantamspark.hearway.core.navigation.TollPlazaInfo
import com.quantamspark.hearway.core.navigation.TrafficJamAheadAlert
import com.quantamspark.hearway.core.navigation.TrafficRouteSegment
import com.quantamspark.hearway.core.navigation.UpcomingTollAlert
import com.quantamspark.hearway.core.network.V2vBeaconDto
import com.quantamspark.hearway.core.security.VehicleProfile
import com.quantamspark.hearway.core.sensors.WeatherCorridorRisk
import com.quantamspark.hearway.ui.EvaluatedHazardUiModel
import com.quantamspark.hearway.ui.HearWayMapLayerMode

enum class NavigationStage {
    ROUTE_PREVIEW_PRECACHE,
    ACTIVE_DRIVING_COCKPIT,
    SETTINGS_SCREEN,
    ANDROID_AUTO_PREVIEW,
    DEMO_MODE_LAB,
    ONBOARDING_WALKTHROUGH
}

enum class V2vBehaviorType(
    val title: String,
    val subtitle: String,
    val badgeColor: Color,
    val voiceAnnouncement: String
) {
    NONE(
        title = "",
        subtitle = "",
        badgeColor = Color(0xFF2563EB),
        voiceAnnouncement = ""
    ),
    LEARNER_AHEAD(
        title = "Learner Vehicle 140m Ahead",
        subtitle = "Broadcasting L-Beacon • Signal clearly before overtaking right",
        badgeColor = Color(0xFF7C3AED),
        voiceAnnouncement = "Advisory. Learner vehicle 140 meters ahead on N H 5. Maintain safe overtaking distance."
    ),
    ABNORMAL_SWERVING(
        title = "Erratic Lane Behavior 190m Ahead",
        subtitle = "Detected via Gyroscope + Crowd Flag • Proceed with caution",
        badgeColor = Color(0xFFF59E0B),
        voiceAnnouncement = "Caution. Vehicle with erratic lane behavior reported 190 meters ahead."
    ),
    RECKLESS_APPROACHING(
        title = "High-Speed Reckless Vehicle",
        subtitle = "Speed > 110 km/h + Rapid Lane Cuts • Hold left lane",
        badgeColor = Color(0xFFEF4444),
        voiceAnnouncement = "Critical alert. High speed reckless vehicle nearby. Hold left lane."
    ),
    HARD_BRAKE_AHEAD(
        title = "Emergency Hard Braking Ahead",
        subtitle = "Leading vehicle decelerating rapidly • Prepare to brake",
        badgeColor = Color(0xFFDC2626),
        voiceAnnouncement = "Emergency alert. Vehicle ahead braking hard. Slow down now."
    ),
    NORMAL_PEER_VISIBLE(
        title = "Connected Vehicle Ahead",
        subtitle = "Broadcasting safe highway speed & heading vector",
        badgeColor = Color(0xFF0284C7),
        voiceAnnouncement = "Connected vehicle on your corridor ahead."
    )
}

data class NearbyPeerVehicleUiModel(
    val vehicleHash: String,
    val latitude: Double,
    val longitude: Double,
    val bearingDegrees: Float,
    val speedKmh: Int,
    val distanceMeters: Int,
    val behaviorType: String,
    val relativePosition: String = "AHEAD"
)

enum class DmsDriverStatus(val label: String, val isWarning: Boolean) {
    ATTENTIVE("DMS: Eyes on Road (EAR 0.31)", false),
    YAWN_FATIGUE("DMS: Fatigue / Yawn Detected", true),
    MICROSLEEP_CRITICAL("DMS: Micro-Sleep! Pull Over", true)
}

data class HearWayUiState(
    val stage: NavigationStage = NavigationStage.ROUTE_PREVIEW_PRECACHE,
    val hasCompletedOnboarding: Boolean = false,

    // Road-Snapped Vehicle Telemetry (Guarded against 0.0, 0.0)
    val carLat: Double = 30.6731,
    val carLon: Double = 76.8124,
    val speedKmh: Float = 0f,
    val bearingDegrees: Float = 295f,
    val isHardwareGpsLocked: Boolean = false,
    val isAutoDriveDemoRunning: Boolean = false,
    val activeGeofenceMeters: Double = 150.0,

    // Phase 1: Interactive Search & Turn-by-Turn Routing
    val isFreeRideMode: Boolean = false,
    val isSearchSheetExpanded: Boolean = false,
    val searchQuery: String = "",
    val searchSuggestions: List<PlaceSearchResult> = HearWayRoutingAndSearchEngine.INDIAN_HIGHWAY_PRESETS,
    val isComputingRoute: Boolean = false,
    val activeRoute: ComputedHighwayRoute = DEFAULT_INITIAL_ROUTE,
    val nextTurnInstruction: String = "Continue straight on NH-5 towards Kharar & Gharuan",
    val distanceToNextTurnMeters: Int = 420,
    val remainingDistanceKm: String = "14.2 km",
    val remainingEtaMinutes: Int = 18,
    val isOffRouteRerouting: Boolean = false,

    // Corridor Pre-Cache & Phase 2 Weather / IMU Telemetry
    val isCorridorPreCached: Boolean = true,
    val preCacheProgress: Float = 1.0f,
    val weatherRisk: WeatherCorridorRisk = WeatherCorridorRisk(),
    val routeTollPlazas: List<TollPlazaInfo> = emptyList(),
    val upcomingTollAlert: UpcomingTollAlert? = null,
    val trafficJamAheadAlert: TrafficJamAheadAlert? = null,
    val liveVerticalGForce: Float = 1.0f,
    val lastAutoDetectedJoltBanner: String? = null,

    // Phase 3: Priority Audio Arbitration & Hands-Free Voice-to-Tag State
    val isVoiceSpeaking: Boolean = false,
    val activeAudioPriorityTier: AudioPriorityTier = AudioPriorityTier.P3_V2V_AND_ADVISORY,
    val activeSpokenAlertText: String = "",
    val voiceListenStatus: VoiceListenStatus = VoiceListenStatus.IDLE,
    val liveVoiceTranscript: String = "",
    val lastVoiceTagResultBanner: String? = null,

    // Phase 4: Background DMS (EAR/MAR + 42°C Thermal Watchdog)
    val dmsTelemetry: DmsTelemetrySnapshot = DmsTelemetrySnapshot(),
    val dmsStatus: DmsDriverStatus = DmsDriverStatus.ATTENTIVE,

    // Map & Camera Controls
    val mapLayerMode: HearWayMapLayerMode = HearWayMapLayerMode.STANDARD_VECTOR,
    val showLayerMenu: Boolean = false,
    val recenterTrigger: Int = 0,

    // Hazards & 4-Pillar Crowd Consensus
    val evaluatedHazards: List<EvaluatedHazardUiModel> = emptyList(),
    val nearestHazard: EvaluatedHazardUiModel? = null,
    val activeCriticalAlertHazard: EvaluatedHazardUiModel? = null,
    val showReportBottomSheet: Boolean = false,
    val pendingReportLat: Double = 30.6731,
    val pendingReportLon: Double = 76.8124,

    // V2V Behavioral Sentinel & Peer Mesh
    val isBroadcastingLearnerMode: Boolean = false,
    val activeV2vAdvisory: V2vBehaviorType = V2vBehaviorType.NONE,

    // Privacy Consent & ML 50Hz CSV Data Collection State
    val showPrivacyConsentModal: Boolean = true,
    val isCsvDatasetLogging: Boolean = false,
    val csvLoggedSamplesCount: Int = 0,
    val lastCsvStatusToast: String? = null,

    val v2vVehicleVisibilityEnabled: Boolean = false,
    val isVehicleVisibilityOn: Boolean = false,
    val cameraDmsEnabled: Boolean = false,
    val vehicleProfile: VehicleProfile = VehicleProfile.FOUR_WHEELER,
    val nearbyPeerVehicles: List<NearbyPeerVehicleUiModel> = emptyList(),
    val nearbyV2vVehicles: List<V2vBeaconDto> = emptyList(),

    // Settings
    val audioAlertsEnabled: Boolean = true,
    val forceOfflineSqliteMode: Boolean = false,
    val nightModeOledEnabled: Boolean = true
) {
    companion object {
        private val INITIAL_POINTS = listOf(
            Pair(30.6731, 76.8124),
            Pair(30.6785, 76.7980),
            Pair(30.6860, 76.7810),
            Pair(30.6955, 76.7620),
            Pair(30.7080, 76.7410),
            Pair(30.7220, 76.7180),
            Pair(30.7365, 76.6920),
            Pair(30.7510, 76.6680),
            Pair(30.7680, 76.6450)
        )

        val DEFAULT_INITIAL_ROUTE = ComputedHighwayRoute(
            originName = "Chandigarh (NH-5 Corridor)",
            destinationName = "Ludhiana via Kharar & Gharuan",
            primaryHighwayCode = "NH-5",
            totalDistanceMeters = 14200.0,
            totalDurationSeconds = 1080.0,
            polylineCoordinates = INITIAL_POINTS,
            trafficSegments = listOf(
                TrafficRouteSegment(INITIAL_POINTS.subList(0, 4), RouteCongestionLevel.CLEAR_FLOW),
                TrafficRouteSegment(INITIAL_POINTS.subList(3, 6), RouteCongestionLevel.MODERATE_TRAFFIC),
                TrafficRouteSegment(INITIAL_POINTS.subList(5, 7), RouteCongestionLevel.HEAVY_CONGESTION),
                TrafficRouteSegment(INITIAL_POINTS.subList(6, 9), RouteCongestionLevel.CLEAR_FLOW)
            ),
            steps = emptyList(),
            congestionLevel = RouteCongestionLevel.MODERATE_TRAFFIC
        )
    }
}
