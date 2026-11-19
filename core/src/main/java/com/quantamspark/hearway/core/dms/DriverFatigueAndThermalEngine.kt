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
    CAMERA_DISABLED("DMS: Off (Enable in Settings)", false, false),
    NO_FACE_DETECTED("DMS: No Face in Frame", false, false),
    ATTENTIVE("DMS: Attentive", false, false),
    YAWN_FATIGUE("DMS: Yawn / Fatigue", true, false),
    MICROSLEEP_CRITICAL("DMS: Micro-Sleep! Pull Over", true, true),
    THERMAL_GYRO_FALLBACK("DMS: Thermal Gyro Mode", false, false),
    RIDER_MODE_DMS_SUSPENDED("DMS: Rider Mode (Off)", false, false)
}

data class DmsTelemetrySnapshot(
    val fatigueLevel: DriverFatigueLevel = DriverFatigueLevel.CAMERA_DISABLED,
    val eyeAspectRatio: Float = 0.0f,
    val mouthAspectRatio: Float = 0.0f,
    val headPitchDegrees: Float = 0.0f,
    val batteryTempCelsius: Float = 34.5f,
    val isThermalThrottled: Boolean = false,
    val activeFps: Int = 0
) {
    val formattedHudBadge: String
        get() = when (fatigueLevel) {
            DriverFatigueLevel.CAMERA_DISABLED ->
                "DMS Off • ${batteryTempCelsius.toInt()}°C"
            DriverFatigueLevel.NO_FACE_DETECTED ->
                "DMS: Face Not Visible"
            DriverFatigueLevel.THERMAL_GYRO_FALLBACK ->
                "${batteryTempCelsius.toInt()}°C • Gyro Mode"
            DriverFatigueLevel.MICROSLEEP_CRITICAL ->
                "Micro-Sleep (EAR ${String.format(java.util.Locale.US, "%.2f", eyeAspectRatio)})"
            DriverFatigueLevel.YAWN_FATIGUE ->
                "Fatigue Yawn (MAR ${String.format(java.util.Locale.US, "%.2f", mouthAspectRatio)})"
            DriverFatigueLevel.ATTENTIVE ->
                "EAR ${String.format(java.util.Locale.US, "%.2f", eyeAspectRatio)} • ${batteryTempCelsius.toInt()}°C"
            DriverFatigueLevel.RIDER_MODE_DMS_SUSPENDED ->
                "2W Rider Mode • DMS Off"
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
    private var lastFaceSeenMs: Long = 0L

    companion object {
        const val EAR_MICROSLEEP_THRESHOLD = 0.20f
        const val MAR_YAWN_THRESHOLD = 0.60f
        const val MICROSLEEP_DURATION_MS = 1_500L
        const val YAWN_DURATION_MS = 2_500L
        const val FACE_LOST_TIMEOUT_MS = 2_000L
        const val THERMAL_CUTOFF_CELSIUS = 42.0f
        const val THERMAL_RECOVERY_CELSIUS = 39.5f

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

    @Volatile private var isRiderModeActive: Boolean = false

    fun setRiderMode(isRider: Boolean, cameraDmsSettingEnabled: Boolean) {
        isRiderModeActive = isRider
        if (isRider) {
            eyeClosureStartMs = 0L
            yawnStartMs = 0L
            _dmsTelemetry.value = _dmsTelemetry.value.copy(
                fatigueLevel = DriverFatigueLevel.RIDER_MODE_DMS_SUSPENDED,
                eyeAspectRatio = 0f,
                mouthAspectRatio = 0f,
                activeFps = 0
            )
        } else {
            if (_dmsTelemetry.value.fatigueLevel == DriverFatigueLevel.RIDER_MODE_DMS_SUSPENDED) {
                _dmsTelemetry.value = _dmsTelemetry.value.copy(
                    fatigueLevel = DriverFatigueLevel.CAMERA_DISABLED
                )
            }
            setCameraDmsActiveState(cameraDmsSettingEnabled)
        }
    }

    fun setCameraDmsActiveState(enabled: Boolean) {
        if (isRiderModeActive) {
            _dmsTelemetry.value = _dmsTelemetry.value.copy(
                fatigueLevel = DriverFatigueLevel.RIDER_MODE_DMS_SUSPENDED,
                eyeAspectRatio = 0f,
                mouthAspectRatio = 0f,
                activeFps = 0
            )
            return
        }
        if (!enabled) {
            eyeClosureStartMs = 0L
            yawnStartMs = 0L
            _dmsTelemetry.value = _dmsTelemetry.value.copy(
                fatigueLevel = DriverFatigueLevel.CAMERA_DISABLED,
                eyeAspectRatio = 0f,
                mouthAspectRatio = 0f,
                activeFps = 0
            )
        } else if (_dmsTelemetry.value.fatigueLevel == DriverFatigueLevel.CAMERA_DISABLED) {
            _dmsTelemetry.value = _dmsTelemetry.value.copy(
                fatigueLevel = DriverFatigueLevel.NO_FACE_DETECTED,
                activeFps = 8
            )
        }
    }

    fun onNoFaceDetected(nowMillis: Long = System.currentTimeMillis()) {
        val snap = _dmsTelemetry.value
        if (isRiderModeActive || snap.isThermalThrottled || snap.fatigueLevel == DriverFatigueLevel.CAMERA_DISABLED) return

        if (lastFaceSeenMs == 0L || (nowMillis - lastFaceSeenMs) >= FACE_LOST_TIMEOUT_MS) {
            eyeClosureStartMs = 0L
            yawnStartMs = 0L
            _dmsTelemetry.value = snap.copy(
                fatigueLevel = DriverFatigueLevel.NO_FACE_DETECTED,
                eyeAspectRatio = 0f,
                mouthAspectRatio = 0f
            )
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
                        fatigueLevel = DriverFatigueLevel.NO_FACE_DETECTED,
                        batteryTempCelsius = currentBatteryTempC,
                        isThermalThrottled = false,
                        activeFps = 8
                    )
                } else if (snap.batteryTempCelsius != currentBatteryTempC) {
                    _dmsTelemetry.value = snap.copy(batteryTempCelsius = currentBatteryTempC)
                }

                delay(2_000L)
            }
        }
    }

    fun processFaceLandmarkRatios(
        ear: Float,
        mar: Float,
        headPitchDeg: Float,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (isRiderModeActive || _dmsTelemetry.value.isThermalThrottled) return
        lastFaceSeenMs = nowMillis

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
            headPitchDegrees = headPitchDeg,
            activeFps = 8
        )
    }

    fun cycleSimulatedDmsScenario() {
        val current = _dmsTelemetry.value
        val now = System.currentTimeMillis()
        lastFaceSeenMs = now

        when (current.fatigueLevel) {
            DriverFatigueLevel.CAMERA_DISABLED,
            DriverFatigueLevel.NO_FACE_DETECTED,
            DriverFatigueLevel.THERMAL_GYRO_FALLBACK,
            DriverFatigueLevel.RIDER_MODE_DMS_SUSPENDED -> {
                currentBatteryTempC = 34.8f
                _dmsTelemetry.value = DmsTelemetrySnapshot(
                    fatigueLevel = DriverFatigueLevel.ATTENTIVE,
                    eyeAspectRatio = 0.31f,
                    mouthAspectRatio = 0.14f,
                    headPitchDegrees = -2.0f,
                    batteryTempCelsius = 34.8f,
                    isThermalThrottled = false,
                    activeFps = 8
                )
            }
            DriverFatigueLevel.ATTENTIVE -> {
                emitFatigueState(DriverFatigueLevel.YAWN_FATIGUE, 0.25f, 0.68f, -6.5f, now)
            }
            DriverFatigueLevel.YAWN_FATIGUE -> {
                emitFatigueState(DriverFatigueLevel.MICROSLEEP_CRITICAL, 0.13f, 0.18f, -19.0f, now)
            }
            DriverFatigueLevel.MICROSLEEP_CRITICAL -> {
                currentBatteryTempC = 43.2f
                _dmsTelemetry.value = DmsTelemetrySnapshot(
                    fatigueLevel = DriverFatigueLevel.THERMAL_GYRO_FALLBACK,
                    eyeAspectRatio = 0.0f,
                    mouthAspectRatio = 0.0f,
                    headPitchDegrees = 0.0f,
                    batteryTempCelsius = 43.2f,
                    isThermalThrottled = true,
                    activeFps = 0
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
            activeFps = 8
        )

        if ((nowMillis - lastAlertSpokenMs) >= 6_000L) {
            lastAlertSpokenMs = nowMillis
            val speech = when (level) {
                DriverFatigueLevel.MICROSLEEP_CRITICAL ->
                    "Emergency alert. Driver micro sleep detected. Pull over safely."
                DriverFatigueLevel.YAWN_FATIGUE ->
                    "Advisory. Driver fatigue detected. Consider taking a rest break."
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
