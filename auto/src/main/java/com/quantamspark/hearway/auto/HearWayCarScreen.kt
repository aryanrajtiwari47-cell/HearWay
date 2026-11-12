package com.quantamspark.hearway.auto

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.Distance
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.Maneuver
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.navigation.model.RoutingInfo
import androidx.car.app.navigation.model.Step
import androidx.car.app.navigation.model.TravelEstimate
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.quantamspark.hearway.core.data.CorridorCacheRepository
import com.quantamspark.hearway.core.data.local.HazardEntity
import com.quantamspark.hearway.core.data.local.HearWayDatabase
import com.quantamspark.hearway.core.location.GpsTelemetryState
import com.quantamspark.hearway.core.location.HaversineEngine
import com.quantamspark.hearway.core.location.LocationTelemetryBus
import com.quantamspark.hearway.core.location.SpeedGeofenceEngine
import com.quantamspark.hearway.core.network.NetworkMonitor
import com.quantamspark.hearway.core.network.RetrofitClient
import com.quantamspark.hearway.core.security.SecurityAndModeManager
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import kotlin.math.roundToInt

private data class EvaluatedCarHazard(
    val entity: HazardEntity,
    val distanceMeters: Double,
    val cleanTitle: String
)

class HearWayCarScreen(carContext: CarContext) : Screen(carContext), DefaultLifecycleObserver {

    private val database = HearWayDatabase.getInstance(carContext.applicationContext)
    private val networkMonitor = NetworkMonitor(carContext.applicationContext)
    private val securityManager = SecurityAndModeManager(carContext.applicationContext)
    private val repository = CorridorCacheRepository(
        context = carContext.applicationContext,
        hazardDao = database.hazardDao(),
        apiService = RetrofitClient.apiService,
        networkMonitor = networkMonitor,
        securityManager = securityManager
    )

    private var currentTelemetry = GpsTelemetryState()
    private var nearbyHazards: List<EvaluatedCarHazard> = emptyList()
    private var dismissedHazardId: String? = null
    private var activeSurfaceContainer: SurfaceContainer? = null
    private var visibleAreaRect: Rect? = null

    private val surfaceCallback = object : SurfaceCallback {
        override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
            activeSurfaceContainer = surfaceContainer
            drawCarRadarSurface()
        }

        override fun onVisibleAreaChanged(visibleArea: Rect) {
            visibleAreaRect = visibleArea
            drawCarRadarSurface()
        }

        override fun onStableAreaChanged(stableArea: Rect) {
            drawCarRadarSurface()
        }

        override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
            activeSurfaceContainer = null
        }
    }

    init {
        lifecycle.addObserver(this)
    }

    override fun onCreate(owner: LifecycleOwner) {
        super.onCreate(owner)
        try {
            carContext.getCarService(AppManager::class.java).setSurfaceCallback(surfaceCallback)
        } catch (_: Exception) {
            // SurfaceCallback requires ACCESS_SURFACE permission
        }

        lifecycleScope.launch {
            repository.sync500mRouteCorridor(
                currentTelemetry.latitude,
                currentTelemetry.longitude
            )
        }

        lifecycleScope.launch {
            combine(
                LocationTelemetryBus.telemetry,
                repository.activeModeHazards
            ) { telemetry, hazards ->
                Pair(telemetry, hazards)
            }.collect { (telemetry, rawHazards) ->
                currentTelemetry = telemetry
                nearbyHazards = rawHazards.map { entity ->
                    val dist = HaversineEngine.calculateDistanceMeters(
                        lat1 = telemetry.latitude,
                        lon1 = telemetry.longitude,
                        lat2 = entity.latitude,
                        lon2 = entity.longitude
                    )
                    EvaluatedCarHazard(
                        entity = entity,
                        distanceMeters = dist,
                        cleanTitle = formatCarHazardTitle(entity.hazardType)
                    )
                }.sortedBy { it.distanceMeters }

                drawCarRadarSurface()
                invalidate()
            }
        }
    }

    override fun onGetTemplate(): Template {
        val nearest = nearbyHazards.firstOrNull { it.entity.hazardId != dismissedHazardId }
        val radarRadiusMeters = SpeedGeofenceEngine.calculateDynamicRadiusMeters(currentTelemetry.speedKmh)

        // Top-right ActionStrip on Car Head Unit: "+1 Confirm", "Flag Critical", and "Dismiss"
        val actionStripBuilder = ActionStrip.Builder()

        if (nearest != null) {
            actionStripBuilder.addAction(
                Action.Builder()
                    .setTitle("+1 Confirm (${nearest.entity.confirmationsCount})")
                    .setBackgroundColor(CarColor.PRIMARY)
                    .setOnClickListener {
                        lifecycleScope.launch {
                            val newCount = repository.confirmHazardByUpcomingDriver(nearest.entity.hazardId)
                            CarToast.makeText(
                                carContext,
                                "HearWay: +1 Confirmed ($newCount drivers verified)",
                                CarToast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    .build()
            )

            actionStripBuilder.addAction(
                Action.Builder()
                    .setTitle("Dismiss")
                    .setOnClickListener {
                        dismissedHazardId = nearest.entity.hazardId
                        invalidate()
                    }
                    .build()
            )
        } else {
            actionStripBuilder.addAction(
                Action.Builder()
                    .setTitle("Flag Hazard")
                    .setBackgroundColor(CarColor.RED)
                    .setOnClickListener {
                        lifecycleScope.launch {
                            repository.flagRealLifeOrCommunityHazard(
                                latitude = currentTelemetry.latitude,
                                longitude = currentTelemetry.longitude,
                                hazardType = "UNMARKED_SPEED_BREAKER",
                                severity = "CRITICAL",
                                description = "Flagged hands-free from Android Auto head unit",
                                isDeveloperPersonalPreference = true
                            )
                            CarToast.makeText(
                                carContext,
                                "HearWay: Critical Hazard Pinned at Current GPS",
                                CarToast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    .build()
            )
        }

        val navBuilder = NavigationTemplate.Builder()
            .setActionStrip(actionStripBuilder.build())
            .setBackgroundColor(CarColor.SECONDARY)

        if (nearest != null) {
            val isCritical = nearest.distanceMeters <= 90.0 ||
                nearest.entity.severity.equals("CRITICAL", ignoreCase = true)

            val maneuverType = if (isCritical) {
                Maneuver.TYPE_KEEP_LEFT
            } else {
                Maneuver.TYPE_STRAIGHT
            }

            val step = Step.Builder(
                "${nearest.cleanTitle} • ${nearest.entity.highwayCode} (${nearest.entity.confirmationsCount} drivers verified)"
            )
                .setManeuver(Maneuver.Builder(maneuverType).build())
                .setRoad(nearest.entity.highwayCode)
                .build()

            val displayDistMeters = nearest.distanceMeters.coerceAtLeast(1.0)
            val routingInfo = RoutingInfo.Builder()
                .setCurrentStep(
                    step,
                    Distance.create(displayDistMeters, Distance.UNIT_METERS)
                )
                .build()

            navBuilder.setNavigationInfo(routingInfo)

            val etaSeconds = ((displayDistMeters / ((currentTelemetry.speedKmh / 3.6).coerceAtLeast(5.0)))).toLong()
            val travelEstimate = TravelEstimate.Builder(
                Distance.create(displayDistMeters, Distance.UNIT_METERS),
                ZonedDateTime.now().plusSeconds(etaSeconds.coerceAtLeast(5L))
            )
                .setRemainingTimeSeconds(etaSeconds.coerceAtLeast(5L))
                .setRemainingDistanceColor(if (isCritical) CarColor.RED else CarColor.YELLOW)
                .build()

            navBuilder.setDestinationTravelEstimate(travelEstimate)
        } else {
            val clearStep = Step.Builder(
                "HearWay Live Sentinel • ${radarRadiusMeters.roundToInt()}m Radar Clear"
            )
                .setManeuver(Maneuver.Builder(Maneuver.TYPE_STRAIGHT).build())
                .setRoad("NH-5 Highway Corridor")
                .build()

            val clearRouting = RoutingInfo.Builder()
                .setCurrentStep(
                    clearStep,
                    Distance.create(radarRadiusMeters, Distance.UNIT_METERS)
                )
                .build()

            navBuilder.setNavigationInfo(clearRouting)
        }

        return navBuilder.build()
    }

    /**
     * Renders the zero-glare Dark Cockpit Highway Radar Canvas directly onto the Android Auto display.
     */
    private fun drawCarRadarSurface() {
        val container = activeSurfaceContainer ?: return
        val surface = container.surface ?: return
        if (!surface.isValid) return

        val width = container.width
        val height = container.height
        if (width <= 0 || height <= 0) return

        val canvas: Canvas = try {
            surface.lockCanvas(null)
        } catch (_: Exception) {
            return
        }

        try {
            // 1. Pitch-black / Deep-navy zero-glare cockpit background
            canvas.drawColor(Color.rgb(8, 12, 22))

            val centerX = width * 0.58f
            val carY = height * 0.76f
            val radarRadiusMeters = SpeedGeofenceEngine.calculateDynamicRadiusMeters(currentTelemetry.speedKmh)

            // 2. Draw Highway Corridor Perspective Lines
            val corridorGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(65, 37, 99, 235)
                strokeWidth = 34f
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            val corridorCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(59, 130, 246)
                strokeWidth = 10f
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(centerX, height.toFloat(), centerX, height * 0.08f, corridorGlowPaint)
            canvas.drawLine(centerX, height.toFloat(), centerX, height * 0.08f, corridorCorePaint)

            // 3. Draw Speed-Adaptive Radar Rings (150m / 300m)
            val radarFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(28, 37, 99, 235)
                style = Paint.Style.FILL
            }
            val radarStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(120, 56, 189, 248)
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            val outerRingRadiusPx = (height * 0.46f)
            canvas.drawCircle(centerX, carY, outerRingRadiusPx, radarFillPaint)
            canvas.drawCircle(centerX, carY, outerRingRadiusPx, radarStrokePaint)
            canvas.drawCircle(centerX, carY, outerRingRadiusPx * 0.5f, radarStrokePaint)

            // 4. Draw Upcoming Hazard Markers Along the Radar Vector
            nearbyHazards.take(4).forEachIndexed { index, hazard ->
                val clampedRatio = (hazard.distanceMeters / radarRadiusMeters).coerceIn(0.12, 1.15).toFloat()
                val pinY = carY - (clampedRatio * outerRingRadiusPx)
                val pinX = centerX + ((index % 2 * 2 - 1) * 18f)

                val pinColor = when {
                    !hazard.entity.isVerified || hazard.entity.confirmationsCount < 3 -> Color.rgb(59, 130, 246)
                    hazard.entity.severity.equals("CRITICAL", ignoreCase = true) ||
                        hazard.distanceMeters <= 90.0 -> Color.rgb(239, 68, 68)
                    else -> Color.rgb(245, 158, 11)
                }

                val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    style = Paint.Style.FILL
                }
                val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = pinColor
                    style = Paint.Style.FILL
                }
                canvas.drawCircle(pinX, pinY, 22f, haloPaint)
                canvas.drawCircle(pinX, pinY, 19f, circlePaint)

                // White distance pill next to pin
                val pillRect = RectF(pinX + 28f, pinY - 16f, pinX + 128f, pinY + 16f)
                canvas.drawRoundRect(pillRect, 12f, 12f, haloPaint)

                val distTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(15, 23, 42)
                    textSize = 18f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText(
                    "${hazard.distanceMeters.roundToInt()} m",
                    pillRect.centerX(),
                    pinY + 6f,
                    distTextPaint
                )
            }

            // 5. Draw Vehicle Navigation Chevron at Car Anchor
            val arrowPath = Path().apply {
                moveTo(centerX, carY - 26f)
                lineTo(centerX + 20f, carY + 22f)
                lineTo(centerX, carY + 10f)
                lineTo(centerX - 20f, carY + 22f)
                close()
            }
            val carArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(37, 99, 235)
                style = Paint.Style.FILL
            }
            val carStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 3.5f
            }
            canvas.drawPath(arrowPath, carArrowPaint)
            canvas.drawPath(arrowPath, carStrokePaint)

            // 6. Draw Top-Right Speed & Radar Status Badge
            val badgeRect = RectF(width - 250f, 28f, width - 28f, 92f)
            val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(215, 17, 28, 53)
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(badgeRect, 18f, 18f, badgeBgPaint)

            val hudTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 22f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "${currentTelemetry.speedKmh.roundToInt()} km/h • ${radarRadiusMeters.roundToInt()}m",
                badgeRect.centerX(),
                badgeRect.centerY() + 8f,
                hudTextPaint
            )
        } finally {
            surface.unlockCanvasAndPost(canvas)
        }
    }

    private fun formatCarHazardTitle(rawType: String): String {
        return when (rawType.uppercase()) {
            "UNMARKED_SPEED_BREAKER", "SPEED_BREAKER" -> "Unmarked Speed Breaker"
            "SEVERE_POTHOLE", "POTHOLE" -> "Severe Pothole Cluster"
            "LANE_DIVERSION", "CONSTRUCTION" -> "Sudden Lane Diversion"
            "TOLL_PLAZA" -> "Upcoming Toll Plaza"
            "ROAD_DEBRIS", "ISSUE" -> "Road Surface Anomaly"
            else -> rawType.replace("_", " ")
        }
    }
}
