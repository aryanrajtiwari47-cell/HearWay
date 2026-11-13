package com.quantamspark.hearway.core.sensors

import kotlin.math.abs

enum class ClassifiedVehicleBehavior {
    NORMAL,
    GHOST_BRAKING_EVENT,
    ABNORMAL_SWERVING,
    RECKLESS_HIGH_SPEED
}

data class BehaviorEvaluationResult(
    val classification: ClassifiedVehicleBehavior,
    val decelerationMps2: Float,
    val yawDeltaDegPerSec: Float,
    val shouldBroadcastV2vBeacon: Boolean,
    val reason: String
)

class DrivingBehaviorAnalyzer {

    private var previousSpeedMps: Float = 0f
    private var previousTimestampMs: Long = 0L
    private var swerveOscillationCount: Int = 0
    private var lastSwerveWindowStartMs: Long = 0L

    companion object {
        // Sudden emergency deceleration threshold (-4.5 m/s^2 ~ -0.46g)
        private const val GHOST_BRAKE_DECEL_MPS2 = -4.5f
        private const val MIN_HIGHWAY_SPEED_KMH = 45.0f
        private const val RECKLESS_SPEED_KMH = 110.0f
        private const val RAPID_YAW_DEG_PER_SEC = 28.0f
    }

    /**
     * Evaluates instantaneous speed delta (dv/dt) and gyroscope yaw rate to detect
     * Ghost-Braking (Pillar 3) and Erratic/Reckless driving (V2V Behavioral Sentinel).
     */
    fun evaluateKinematics(
        currentSpeedKmh: Float,
        yawRateDegPerSec: Float,
        nowMillis: Long = System.currentTimeMillis()
    ): BehaviorEvaluationResult {
        val currentSpeedMps = currentSpeedKmh / 3.6f

        if (previousTimestampMs == 0L || nowMillis <= previousTimestampMs) {
            previousTimestampMs = nowMillis
            previousSpeedMps = currentSpeedMps
            return BehaviorEvaluationResult(
                classification = ClassifiedVehicleBehavior.NORMAL,
                decelerationMps2 = 0f,
                yawDeltaDegPerSec = yawRateDegPerSec,
                shouldBroadcastV2vBeacon = false,
                reason = "Initializing kinematic baseline"
            )
        }

        val priorSpeedMps = previousSpeedMps
        val dtSeconds = ((nowMillis - previousTimestampMs) / 1000.0f).coerceAtLeast(0.1f)
        val accelMps2 = (currentSpeedMps - priorSpeedMps) / dtSeconds

        previousTimestampMs = nowMillis
        previousSpeedMps = currentSpeedMps

        // Track repeated lane zigzags within a 6-second rolling window
        if (abs(yawRateDegPerSec) >= RAPID_YAW_DEG_PER_SEC && currentSpeedKmh >= 35f) {
            if (nowMillis - lastSwerveWindowStartMs > 6000L) {
                lastSwerveWindowStartMs = nowMillis
                swerveOscillationCount = 1
            } else {
                swerveOscillationCount++
            }
        }

        // 1. High-Speed Reckless Driving (> 110 km/h + sharp lane cuts)
        if (currentSpeedKmh >= RECKLESS_SPEED_KMH && abs(yawRateDegPerSec) >= 20f) {
            return BehaviorEvaluationResult(
                classification = ClassifiedVehicleBehavior.RECKLESS_HIGH_SPEED,
                decelerationMps2 = accelMps2,
                yawDeltaDegPerSec = yawRateDegPerSec,
                shouldBroadcastV2vBeacon = true,
                reason = "Speed ${currentSpeedKmh.toInt()} km/h with rapid lane cut"
            )
        }

        // 2. Abnormal / Erratic Lane Oscillation (3+ sharp yaw spikes in 6s)
        if (swerveOscillationCount >= 3) {
            swerveOscillationCount = 0
            return BehaviorEvaluationResult(
                classification = ClassifiedVehicleBehavior.ABNORMAL_SWERVING,
                decelerationMps2 = accelMps2,
                yawDeltaDegPerSec = yawRateDegPerSec,
                shouldBroadcastV2vBeacon = true,
                reason = "Repeated lateral lane oscillation detected"
            )
        }

        // 3. Collective Ghost-Braking (Sudden emergency slowdown from highway speed)
        if (accelMps2 <= GHOST_BRAKE_DECEL_MPS2 &&
            (priorSpeedMps * 3.6f >= MIN_HIGHWAY_SPEED_KMH || currentSpeedKmh >= MIN_HIGHWAY_SPEED_KMH)
        ) {
            return BehaviorEvaluationResult(
                classification = ClassifiedVehicleBehavior.GHOST_BRAKING_EVENT,
                decelerationMps2 = accelMps2,
                yawDeltaDegPerSec = yawRateDegPerSec,
                shouldBroadcastV2vBeacon = false,
                reason = String.format("Sudden deceleration %.1f m/s² on highway", accelMps2)
            )
        }

        return BehaviorEvaluationResult(
            classification = ClassifiedVehicleBehavior.NORMAL,
            decelerationMps2 = accelMps2,
            yawDeltaDegPerSec = yawRateDegPerSec,
            shouldBroadcastV2vBeacon = false,
            reason = "Normal highway flow"
        )
    }
}
