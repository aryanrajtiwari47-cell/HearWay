package com.quantamspark.hearway.ui.viewmodel

import androidx.compose.ui.graphics.Color
import com.quantamspark.hearway.ui.EvaluatedHazardUiModel
import com.quantamspark.hearway.ui.HearWayMapLayerMode

enum class NavigationStage {
    ROUTE_PREVIEW_PRECACHE,
    ACTIVE_DRIVING_COCKPIT,
    SETTINGS_SCREEN,
    ANDROID_AUTO_PREVIEW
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
        title = "High-Speed Reckless Vehicle (220m)",
        subtitle = "Speed > 110 km/h + Rapid Lane Cuts • Hold left lane",
        badgeColor = Color(0xFFEF4444),
        voiceAnnouncement = "Critical alert. High speed reckless vehicle approaching. Hold left lane."
    )
}

enum class DmsDriverStatus(val label: String, val isWarning: Boolean) {
    ATTENTIVE("DMS: Eyes on Road", false),
    YAWN_FATIGUE("DMS: Fatigue / Yawn Detected", true),
    MICROSLEEP_CRITICAL("DMS: Micro-Sleep Alert! Pull Over", true)
}

data class CorridorRoutePreset(
    val id: String,
    val originName: String,
    val destinationName: String,
    val highwayCode: String,
    val nextTownBanner: String,
    val distanceKm: String,
    val etaMinutes: Int,
    val waypoints: List<Pair<Double, Double>>
)

data class HearWayUiState(
    val stage: NavigationStage = NavigationStage.ROUTE_PREVIEW_PRECACHE,

    // Vehicle Telemetry (Strictly guarded against 0.0, 0.0 Null Island)
    val carLat: Double = 30.6731,
    val carLon: Double = 76.8124,
    val speedKmh: Float = 0f,
    val bearingDegrees: Float = 285f,
    val isHardwareGpsLocked: Boolean = false,
    val isAutoDriveDemoRunning: Boolean = false,
    val activeGeofenceMeters: Double = 150.0,

    // Selected Route & Pre-Cache State
    val selectedRoute: CorridorRoutePreset = DEFAULT_NH5_ROUTE,
    val isCorridorPreCached: Boolean = true,
    val preCacheProgress: Float = 1.0f,
    val weatherConditionLabel: String = "Clear • Dry Tarmac",

    // Map & Camera Controls
    val mapLayerMode: HearWayMapLayerMode = HearWayMapLayerMode.STANDARD_VECTOR,
    val showLayerMenu: Boolean = false,
    val recenterTrigger: Int = 0,

    // Hazards & Crowd Consensus
    val evaluatedHazards: List<EvaluatedHazardUiModel> = emptyList(),
    val nearestHazard: EvaluatedHazardUiModel? = null,
    val activeCriticalAlertHazard: EvaluatedHazardUiModel? = null,
    val selectedDetailHazard: EvaluatedHazardUiModel? = null,
    val showReportBottomSheet: Boolean = false,
    val pendingReportLat: Double = 30.6731,
    val pendingReportLon: Double = 76.8124,

    // V2V & Driver Monitoring (DMS)
    val isBroadcastingLearnerMode: Boolean = false,
    val activeV2vAdvisory: V2vBehaviorType = V2vBehaviorType.NONE,
    val dmsStatus: DmsDriverStatus = DmsDriverStatus.ATTENTIVE,

    // Settings
    val audioAlertsEnabled: Boolean = true,
    val forceOfflineSqliteMode: Boolean = false
) {
    companion object {
        // Real road-aligned waypoints along NH-5 (Mohali/Chandigarh -> Kharar -> Gharuan)
        val DEFAULT_NH5_ROUTE = CorridorRoutePreset(
            id = "NH5_CHD_LDH",
            originName = "Chandigarh (NH-5 Corridor)",
            destinationName = "Ludhiana via Kharar & Gharuan",
            highwayCode = "NH-5",
            nextTownBanner = "Towards Kharar / Gharuan • 4.2 km",
            distanceKm = "14.2 km",
            etaMinutes = 18,
            waypoints = listOf(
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
        )
    }
}
