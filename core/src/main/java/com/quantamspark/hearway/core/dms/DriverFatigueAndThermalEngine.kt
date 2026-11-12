package com.quantamspark.hearway.core.dms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class DriverFatigueLevel(
    val badgeTitle: String,
    val isWarning: Boolean,
    val isCriticalOverride: Boolean
) {
    ATTENTIVE(
        badgeTitle = "DMS: Attentive",
        isWarning = false,
        isCriticalOverride = false
    ),
    YAWN_FATIGUE(
        badgeTitle = "DMS: Yawn / Fatigue",
        isWarning = true,
        isCriticalOverride = false
    ),
    MICROSLEEP_CRITICAL(
        badgeTitle = "DMS: Micro-Sleep! Pull Over",
        isWarning = true,
        isCriticalOverride = true
    ),
    THERMAL_GYRO_FALLBACK(
        badgeTitle = "DMS: Thermal Gyro Mode",
        isWarning = false,
        isCriticalOverride = false
    )
}

data class DmsTelemetrySnapshot(
    val fatigueLevel: DriverFatigueLevel = DriverFatigueLevel.ATTENTIVE,
    val eyeAspectRatio: Float = 0.31f,
    val mouthAspectRatio: Float = 0.14f,
    val headPitchDegrees: Float = -2.0f,
    val batteryTempCelsius: Float = 34.5f,
    val isThermalThrottled: Boolean = false,
    val activeFps: Int = 15
) {
    val formattedHudBadge: String
        get() = when {
            isThermalThrottled ->
                "🌡️ ${batteryTempCelsius}C • Gyro DMS Fallback"
            fatigueLevel == DriverFatigueLevel.MICROSLEEP_CRITICAL ->
                "🚨 Micro-Sleep (EAR ${String.format("%.2f", eyeAspectRatio)})"
            fatigueLevel == DriverFatigueLevel.YAWN_FATIGUE ->
                "⚠️ Fatigue Yawn (MAR ${String.format("%.2f", mouthAspectRatio)})"
            else ->
                "👁️ EAR ${String.format("%.2f", eyeAspectRatio)} • ${batteryTempCelsius}C"
        }
}

data class DmsEmergencyAlertEvent(
    val level: DriverFatigueLevel,
    val spokenWarning: String,
    val shouldBroadcastAbnormalV2v: Boolean,
    val timestampMillis: Long = System.currentTimeMillis()
)

class DriverFatigueAndThermalEngine(context: Context) {

    private val appContext = context.applicationContext
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitoringJob: Job? = null

    private val _dmsTelemetry = MutableStateFlow(DmsTelemetrySnapshot())
    val dmsTelemetry: StateFlow<DmsTelemetrySnapshot> = _dmsTelemetry.asStateFlow()

    private val _emergencyAlerts = MutableSharedFlow<DmsEmergencyAlertEvent>(extraBufferCapacity = 4)
    val emergencyAlerts: SharedFlow<DmsEmergencyAlertEvent> = _emergencyAlerts.asSharedFlow()

    private var currentBatteryTempC: Float = 34.5f
    private var isReceiverRegistered = false
    private var eyeClosureStartMs: Long = 0L
    private var yawnStartMs: Long = 0L
    private var lastAlertSpokenMs: Long = 0L

    companion object {
        const val EAR_MICROSLEEP_THRESHOLD = 0.20f
        const val MAR_YAWN_THRESHOLD = 0.60f
        const val MICROSLEEP_DURATION_MS = 1_500L
        const val YAWN_DURATION_MS = 2_500L
        const val THERMAL_CUTOFF_CELSIUS = 42.0f
        const val THERMAL_RECOVERY_CELSIUS = 39.5f

        /**
         * Standard 6-point Eye Aspect Ratio (EAR) equation used on MediaPipe Face Mesh landmarks:
         * EAR = (||p2 - p6|| + ||p3 - p5||) / (2 * ||p1 - p4||)
         */
        fun calculateEyeAspectRatio(
            p1x: Float, p1y: Float,
            p2x: Float, p2y: Float,
            p3x: Float, p3y: Float,
            p4x: Float, p4y: Float,
            p5x: Float, p5y: Float,
            p6x: Float, p6y: Float
        ): Float {
            val verticalA = hypot((p2x - p6x).toDouble(), (p2y - p6y).toDouble())
            val verticalB = hypot((p3x - p5x).toDouble(), (p3y - p5y).toDouble())
            val horizontal = hypot((p1x - p4x).toDouble(), (p1y - p4y).toDouble()).coerceAtLeast(0.0001)
            return ((verticalA + verticalB) / (2.0 * horizontal)).toFloat()
        }

        /**
         * Mouth Aspect Ratio (MAR) vertical-to-horizontal lip opening ratio for yawn detection.
         */
        fun calculateMouthAspectRatio(
            leftCornerX: Float, leftCornerY: Float,
            rightCornerX: Float, rightCornerY: Float,
            upperLipX: Float, upperLipY: Float,
            lowerLipX: Float, lowerLipY: Float
        ): Float {
            val verticalOpening = hypot((upperLipX - lowerLipX).toDouble(), (upperLipY - lowerLipY).toDouble())
            val mouthWidth = hypot((leftCornerX - rightCornerX).toDouble(), (leftCornerY - rightCornerY).toDouble())
                .coerceAtLeast(0.0001)
            return (verticalOpening / mouthWidth).toFloat()
        }
    }

    private val batteryThermalReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val tenthsCelsius = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 345) ?: 345
            currentBatteryTempC = ((tenthsCelsius / 10.0f) * 10f).roundToInt() / 10f
        }
    }

    fun startBackgroundMonitoring() {
        if (!isReceiverRegistered) {
            try {
                appContext.registerReceiver(
                    batteryThermalReceiver,
                    IntentFilter(Intent.ACTION_BATTERY_CHANGED)
                )
                isReceiverRegistered = true
            } catch (_: Exception) {
                isReceiverRegistered = false
            }
        }

        if (monitoringJob?.isActive == true) return
        monitoringJob = engineScope.launch {
            while (isActive) {
                val snap = _dmsTelemetry.value
                val shouldThrottle = when {
                    currentBatteryTempC >= THERMAL_CUTOFF_CELSIUS -> true
                    snap.isThermalThrottled && currentBatteryTempC > THERMAL_RECOVERY_CELSIUS -> true
                    else -> false
                }

                if (shouldThrottle && !snap.isThermalThrottled) {
                    _dmsTelemetry.value = snap.copy(
                        fatigueLevel = DriverFatigueLevel.THERMAL_GYRO_FALLBACK,
                        batteryTempCelsius = currentBatteryTempC,
                        isThermalThrottled = true,
                        activeFps = 0
                    )
                } else if (!shouldThrottle && snap.isThermalThrottled) {
                    _dmsTelemetry.value = snap.copy(
                        fatigueLevel = DriverFatigueLevel.ATTENTIVE,
                        batteryTempCelsius = currentBatteryTempC,
                        isThermalThrottled = false,
                        activeFps = 15
                    )
                } else if (snap.batteryTempCelsius != currentBatteryTempC) {
                    _dmsTelemetry.value = snap.copy(batteryTempCelsius = currentBatteryTempC)
                }

                delay(2_000L)
            }
        }
    }

    /**
     * Evaluates a live MediaPipe landmark frame (15 FPS budget) when not thermally throttled.
     */
    fun processFaceLandmarkRatios(
        ear: Float,
        mar: Float,
        headPitchDeg: Float,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (_dmsTelemetry.value.isThermalThrottled) return

        // 1. Check Micro-Sleep (EAR < 0.20 sustained for >= 1.5s)
        if (ear < EAR_MICROSLEEP_THRESHOLD) {
            if (eyeClosureStartMs == 0L) eyeClosureStartMs = nowMillis
            if ((nowMillis - eyeClosureStartMs) >= MICROSLEEP_DURATION_MS) {
                emitFatigueState(
                    level = DriverFatigueLevel.MICROSLEEP_CRITICAL,
                    ear = ear,
                    mar = mar,
                    pitch = headPitchDeg,
                    nowMillis = nowMillis
                )
                return
            }
        } else {
            eyeClosureStartMs = 0L
        }

        // 2. Check Severe Yawning (MAR > 0.60 sustained for >= 2.5s)
        if (mar > MAR_YAWN_THRESHOLD) {
            if (yawnStartMs == 0L) yawnStartMs = nowMillis
            if ((nowMillis - yawnStartMs) >= YAWN_DURATION_MS) {
                emitFatigueState(
                    level = DriverFatigueLevel.YAWN_FATIGUE,
                    ear = ear,
                    mar = mar,
                    pitch = headPitchDeg,
                    nowMillis = nowMillis
                )
                return
            }
        } else {
            yawnStartMs = 0L
        }

        _dmsTelemetry.value = _dmsTelemetry.value.copy(
            fatigueLevel = DriverFatigueLevel.ATTENTIVE,
            eyeAspectRatio = ear,
            mouthAspectRatio = mar,
            headPitchDegrees = headPitchDeg
        )
    }

    /**
     * Cycles realistic EAR/MAR/Thermal states for classroom DTI and Android Auto demonstrations.
     */
    fun cycleSimulatedDmsScenario() {
        val current = _dmsTelemetry.value
        val now = System.currentTimeMillis()

        when {
            current.isThermalThrottled -> {
                currentBatteryTempC = 34.8f
                _dmsTelemetry.value = DmsTelemetrySnapshot(
                    fatigueLevel = DriverFatigueLevel.ATTENTIVE,
                    eyeAspectRatio = 0.31f,
                    mouthAspectRatio = 0.14f,
                    headPitchDegrees = -2.0f,
                    batteryTempCelsius = 34.8f,
                    isThermalThrottled = false,
                    activeFps = 15
                )
            }

            current.fatigueLevel == DriverFatigueLevel.ATTENTIVE -> {
                emitFatigueState(
                    level = DriverFatigueLevel.YAWN_FATIGUE,
                    ear = 0.25f,
                    mar = 0.68f,
                    pitch = -6.5f,
                    nowMillis = now
                )
            }

            current.fatigueLevel == DriverFatigueLevel.YAWN_FATIGUE -> {
                emitFatigueState(
                    level = DriverFatigueLevel.MICROSLEEP_CRITICAL,
                    ear = 0.13f,
                    mar = 0.18f,
                    pitch = -19.0f,
                    nowMillis = now
                )
            }

            else -> {
                // Demonstrate 42°C+ Thermal Protection Fallback
                currentBatteryTempC = 43.2f
                _dmsTelemetry.value = DmsTelemetrySnapshot(
                    fatigueLevel = DriverFatigueLevel.THERMAL_GYRO_FALLBACK,
                    eyeAspectRatio = 0.30f,
                    mouthAspectRatio = 0.15f,
                    headPitchDegrees = 0.0f,
                    batteryTempCelsius = 43.2f,
                    isThermalThrottled = true,
                    activeFps = 0
                )
                _emergencyAlerts.tryEmit(
                    DmsEmergencyAlertEvent(
                        level = DriverFatigueLevel.THERMAL_GYRO_FALLBACK,
                        spokenWarning = "Battery temperature above 42 degrees. Camera paused. Switching to gyroscope lane monitoring.",
                        shouldBroadcastAbnormalV2v = false
                    )
                )
            }
        }
    }

    private fun emitFatigueState(
        level: DriverFatigueLevel,
        ear: Float,
        mar: Float,
        pitch: Float,
        nowMillis: Long
    ) {
        _dmsTelemetry.value = _dmsTelemetry.value.copy(
            fatigueLevel = level,
            eyeAspectRatio = ear,
            mouthAspectRatio = mar,
            headPitchDegrees = pitch,
            isThermalThrottled = false,
            activeFps = 15
        )

        if ((nowMillis - lastAlertSpokenMs) >= 6_000L) {
            lastAlertSpokenMs = nowMillis
            val speech = when (level) {
                DriverFatigueLevel.MICROSLEEP_CRITICAL ->
                    "Emergency alert. Driver micro sleep detected. Eye aspect ratio critical. Pull over immediately."
                DriverFatigueLevel.YAWN_FATIGUE ->
                    "Advisory. Driver fatigue and yawning detected. Consider taking a rest break on N H 5."
                else -> ""
            }
            if (speech.isNotBlank()) {
                _emergencyAlerts.tryEmit(
                    DmsEmergencyAlertEvent(
                        level = level,
                        spokenWarning = speech,
                        shouldBroadcastAbnormalV2v = level == DriverFatigueLevel.MICROSLEEP_CRITICAL
                    )
                )
            }
        }
    }

    fun stopBackgroundMonitoring() {
        monitoringJob?.cancel()
        if (isReceiverRegistered) {
            try {
                appContext.unregisterReceiver(batteryThermalReceiver)
            } catch (_: Exception) {
                // Ignore
            }
            isReceiverRegistered = false
        }
    }
}
