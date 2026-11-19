package com.quantamspark.hearway.auto

import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.Session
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
import com.quantamspark.hearway.core.data.local.HazardEntity
import com.quantamspark.hearway.core.data.local.HearWayDatabase
import com.quantamspark.hearway.core.location.HaversineEngine
import com.quantamspark.hearway.core.location.LocationTelemetryBus
import com.quantamspark.hearway.core.sensors.ZeroTouchAnomalyAndV2vEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import kotlin.math.roundToInt

class HearWayCarSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen {
        return HearWayCarHeadUnitScreen(carContext)
    }
}

class HearWayCarHeadUnitScreen(carContext: CarContext) : Screen(carContext), DefaultLifecycleObserver {

    private val screenScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val hazardDao = HearWayDatabase.getInstance(carContext.applicationContext).hazardDao()

    private var carLat: Double = 30.6731
    private var carLon: Double = 76.8124
    private var speedKmh: Int = 68
    private var nearestHazard: HazardEntity? = null
    private var nearestDistanceMeters: Int = 85
    private var nearestTrustPercent: Int = 94

    init {
        lifecycle.addObserver(this)
    }

    override fun onStart(owner: LifecycleOwner) {
        screenScope.launch {
            LocationTelemetryBus.telemetry.collectLatest { telemetry ->
                if (telemetry.isTrustedReading) {
                    carLat = telemetry.latitude
                    carLon = telemetry.longitude
                    speedKmh = telemetry.speedKmh.roundToInt()
                    refreshNearestCorridorHazard()
                }
            }
        }

        screenScope.launch(Dispatchers.IO) {
            hazardDao.observeAllActiveHazards().collectLatest { list ->
                evaluateNearestFromList(list)
            }
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        // Cancel active collectors without killing the parent SupervisorJob so returning to the screen resumes updates
        screenScope.coroutineContext.cancelChildren()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        screenScope.cancel()
    }

    private fun refreshNearestCorridorHazard() {
        screenScope.launch(Dispatchers.IO) {
            val all = hazardDao.getAllActiveHazardsSnapshot()
            evaluateNearestFromList(all)
        }
    }

    private fun evaluateNearestFromList(list: List<HazardEntity>) {
        val best = list.minByOrNull { h ->
            HaversineEngine.calculateDistanceMeters(carLat, carLon, h.latitude, h.longitude)
        }
        if (best != null) {
            val dist = HaversineEngine.calculateDistanceMeters(
                carLat,
                carLon,
                best.latitude,
                best.longitude
            ).roundToInt()
            val trust = ZeroTouchAnomalyAndV2vEngine.computeFourPillarConfidence(
                confirmationsCount = best.confirmationsCount,
                isDevOrOsmVerified = best.isVerified
            ).totalConfidencePercent

            nearestHazard = best
            nearestDistanceMeters = dist
            nearestTrustPercent = trust
            mainHandler.post { invalidate() }
        }
    }

    private fun confirmNearestHazardFromSteeringWheel() {
        val target = nearestHazard ?: return
        screenScope.launch(Dispatchers.IO) {
            hazardDao.incrementConfirmationCount(
                hazardId = target.hazardId,
                updatedAt = System.currentTimeMillis()
            )
            mainHandler.post {
                CarToast.makeText(
                    carContext,
                    "+1 Confirmed on NH-5! Trust Score: ${nearestTrustPercent}%",
                    CarToast.LENGTH_SHORT
                ).show()
                invalidate()
            }
        }
    }

    override fun onGetTemplate(): Template {
        val hazard = nearestHazard
        val cueHeadline = if (hazard != null && nearestDistanceMeters <= 350) {
            "⚠️ ${hazard.hazardType.replace("_", " ")} (${nearestTrustPercent}% Trust)"
        } else {
            "NH-5 Corridor Clear • Keep Straight"
        }

        val stepDistanceKm = (nearestDistanceMeters.coerceAtLeast(20)) / 1000.0
        val currentStep = Step.Builder(cueHeadline)
            .setRoad("NH-5 • Chandigarh - Ludhiana Highway ($speedKmh km/h)")
            .setManeuver(Maneuver.Builder(Maneuver.TYPE_KEEP_LEFT).build())
            .build()

        val routingInfo = RoutingInfo.Builder()
            .setCurrentStep(
                currentStep,
                Distance.create(stepDistanceKm.coerceAtLeast(0.05), Distance.UNIT_KILOMETERS)
            )
            .build()

        val destinationEstimate = TravelEstimate.Builder(
            Distance.create(14.2, Distance.UNIT_KILOMETERS),
            ZonedDateTime.now().plusMinutes(18)
        )
            .setRemainingTimeSeconds(18 * 60L)
            .build()

        // Strict Android Auto Driver Distraction Compliance: Max 2 High-Contrast Actions
        val actionStrip = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setTitle("👍 +1 Confirm")
                    .setBackgroundColor(CarColor.RED)
                    .setOnClickListener { confirmNearestHazardFromSteeringWheel() }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle("🎙️ Voice Tag")
                    .setBackgroundColor(CarColor.BLUE)
                    .setOnClickListener {
                        CarToast.makeText(
                            carContext,
                            "Hands-Free Voice Tagging Active on Phone",
                            CarToast.LENGTH_SHORT
                        ).show()
                    }
                    .build()
            )
            .build()

        return NavigationTemplate.Builder()
            .setNavigationInfo(routingInfo)
            .setDestinationTravelEstimate(destinationEstimate)
            .setBackgroundColor(CarColor.SECONDARY)
            .setActionStrip(actionStrip)
            .build()
    }
}
