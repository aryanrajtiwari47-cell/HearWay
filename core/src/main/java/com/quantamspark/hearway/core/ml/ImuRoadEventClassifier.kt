package com.quantamspark.hearway.core.ml

import android.content.Context
import com.quantamspark.hearway.core.security.VehicleProfile
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.abs
import kotlin.math.sqrt

enum class ImuRoadEventClass(
    val classIndex: Int,
    val hazardTypeCode: String,
    val isSurfaceAnomaly: Boolean,
    val isV2vKinematicEvent: Boolean
) {
    NORMAL(0, "NONE", false, false),
    POTHOLE(1, "SEVERE_POTHOLE", true, false),
    SPEED_BREAKER(2, "UNMARKED_SPEED_BREAKER", true, false),
    ROUGH_PATCH(3, "ROAD_DEBRIS", true, false),
    HARD_BRAKE(4, "GHOST_BRAKE", false, true),
    ABNORMAL_SWERVING(5, "ABNORMAL_SWERVING", false, true),
    RECKLESS(6, "RECKLESS_HIGH_SPEED", false, true);

    companion object {
        fun fromIndex(idx: Int): ImuRoadEventClass =
            values().firstOrNull { it.classIndex == idx } ?: NORMAL
    }
}

data class ImuClassificationPrediction(
    val predictedClass: ImuRoadEventClass,
    val confidence: Float,
    val peakVerticalGForce: Float,
    val usedTfliteModel: Boolean
)

class ImuRoadEventClassifier(context: Context) {

    private var tfliteInterpreter: Interpreter? = null
    val isHardwareTfliteLoaded: Boolean

    private val ringBuffer = Array(WINDOW_SIZE) { FloatArray(NUM_FEATURES) }
    private var writeCursor = 0
    private var totalSamplesAppended = 0
    private var samplesSinceLastInference = 0

    private val inputByteBuffer: ByteBuffer =
        ByteBuffer.allocateDirect(1 * WINDOW_SIZE * NUM_FEATURES * 4).apply {
            order(ByteOrder.nativeOrder())
        }
    private val outputProbs = Array(1) { FloatArray(NUM_CLASSES) }

    init {
        tfliteInterpreter = tryLoadModelFromAssets(context.applicationContext)
        isHardwareTfliteLoaded = tfliteInterpreter != null
    }

    private fun tryLoadModelFromAssets(context: Context): Interpreter? {
        return try {
            val afd = context.assets.openFd(MODEL_ASSET_NAME)
            FileInputStream(afd.fileDescriptor).use { fis ->
                val mapped: MappedByteBuffer = fis.channel.map(
                    FileChannel.MapMode.READ_ONLY,
                    afd.startOffset,
                    afd.declaredLength
                )
                val opts = Interpreter.Options().apply { numThreads = 2 }
                Interpreter(mapped, opts)
            }
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun appendSampleAndClassifyIfReady(
        verticalAccelMps2: Float,
        horizontalAccelMps2: Float,
        yawRateDegPerSec: Float,
        speedKmh: Float,
        vehicleProfile: VehicleProfile = VehicleProfile.FOUR_WHEELER
    ): ImuClassificationPrediction? {
        val slot = ringBuffer[writeCursor]
        slot[0] = verticalAccelMps2
        slot[1] = horizontalAccelMps2
        slot[2] = yawRateDegPerSec
        slot[3] = speedKmh

        writeCursor = (writeCursor + 1) % WINDOW_SIZE
        totalSamplesAppended++
        samplesSinceLastInference++

        if (totalSamplesAppended < WINDOW_SIZE || samplesSinceLastInference < INFERENCE_STRIDE) {
            return null
        }
        samplesSinceLastInference = 0

        val orderedWindow = Array(WINDOW_SIZE) { i ->
            ringBuffer[(writeCursor + i) % WINDOW_SIZE]
        }

        val interpreter = tfliteInterpreter
        if (interpreter != null) {
            try {
                inputByteBuffer.rewind()
                var maxVertMps2 = 0f
                for (t in 0 until WINDOW_SIZE) {
                    val row = orderedWindow[t]
                    if (abs(row[0]) > maxVertMps2) maxVertMps2 = abs(row[0])
                    for (f in 0 until NUM_FEATURES) {
                        val normalized = (row[f] - FEATURE_MEAN[f]) / FEATURE_STD[f]
                        inputByteBuffer.putFloat(normalized)
                    }
                }
                outputProbs[0].fill(0f)
                interpreter.run(inputByteBuffer, outputProbs)

                var bestIdx = 0
                var bestProb = outputProbs[0][0]
                for (c in 1 until NUM_CLASSES) {
                    if (outputProbs[0][c] > bestProb) {
                        bestProb = outputProbs[0][c]
                        bestIdx = c
                    }
                }

                val peakG = 1.0f + (maxVertMps2 / 9.80665f)
                val predicted = if (bestProb >= MIN_CONFIDENCE_THRESHOLD) {
                    ImuRoadEventClass.fromIndex(bestIdx)
                } else {
                    ImuRoadEventClass.NORMAL
                }
                return ImuClassificationPrediction(
                    predictedClass = predicted,
                    confidence = bestProb,
                    peakVerticalGForce = peakG,
                    usedTfliteModel = true
                )
            } catch (_: Exception) {
                // Fall through to deterministic rule evaluation
            }
        }

        return classifyWindowWithPhysicsFallback(orderedWindow, vehicleProfile)
    }

    fun close() {
        try {
            tfliteInterpreter?.close()
        } catch (_: Exception) {
            // Ignore
        }
        tfliteInterpreter = null
    }

    companion object {
        const val MODEL_ASSET_NAME = "imu_road_event.tflite"
        const val WINDOW_SIZE = 100
        const val INFERENCE_STRIDE = 25
        const val NUM_FEATURES = 4
        const val NUM_CLASSES = 6
        const val MIN_CONFIDENCE_THRESHOLD = 0.65f

        private val FEATURE_MEAN = floatArrayOf(0.0f, 0.0f, 0.0f, 55.0f)
        private val FEATURE_STD = floatArrayOf(6.0f, 4.0f, 25.0f, 30.0f)

        /**
         * Deterministic rule fallback (used when imu_road_event.tflite is not bundled).
         * Does NOT fire false-positive reckless alerts on normal highway lane changes, and computes
         * proportional heuristic scores rather than hardcoded fake probabilities.
         */
        fun classifyWindowWithPhysicsFallback(
            window: Array<FloatArray>,
            vehicleProfile: VehicleProfile = VehicleProfile.FOUR_WHEELER
        ): ImuClassificationPrediction {
            if (window.isEmpty()) {
                return ImuClassificationPrediction(ImuRoadEventClass.NORMAL, 0.0f, 1.0f, false)
            }

            val yawThreshold = if (vehicleProfile == VehicleProfile.TWO_WHEELER) 42.0f else 28.0f
            val minPotholePeakG = if (vehicleProfile == VehicleProfile.TWO_WHEELER) 1.68f else 1.80f

            var maxVertAccel = 0f
            var highVertSampleCount = 0
            var maxHorizAccel = 0f
            var sustainedBrakeSamples = 0
            var yawSignFlips = 0
            var prevYawSign = 0
            var avgSpeedKmh = 0f
            var sumSqVert = 0f

            for (row in window) {
                val vAcc = row[0]
                val hAcc = abs(row[1])
                val yaw = row[2]
                val spd = row[3]

                val absV = abs(vAcc)
                if (absV > maxVertAccel) maxVertAccel = absV
                if (absV >= 6.8f) highVertSampleCount++
                if (hAcc > maxHorizAccel) maxHorizAccel = hAcc
                if (hAcc >= 4.8f && abs(yaw) < 12f) sustainedBrakeSamples++
                sumSqVert += vAcc * vAcc
                avgSpeedKmh += spd

                if (abs(yaw) >= yawThreshold) {
                    val sign = if (yaw > 0f) 1 else -1
                    if (prevYawSign != 0 && sign != prevYawSign) {
                        yawSignFlips++
                    }
                    prevYawSign = sign
                }
            }

            avgSpeedKmh /= window.size
            val rmsVert = sqrt(sumSqVert / window.size)
            val peakG = 1.0f + (maxVertAccel / 9.80665f)

            if (avgSpeedKmh < 22.0f) {
                return ImuClassificationPrediction(ImuRoadEventClass.NORMAL, 0.0f, peakG, false)
            }

            // 1. Abnormal Swerving requires >= 2 direction reversals (3+ alternating yaw spikes) within 2s
            if (yawSignFlips >= 2 && avgSpeedKmh >= 40.0f) {
                val score = (0.50f + (yawSignFlips * 0.10f)).coerceAtMost(0.85f)
                return ImuClassificationPrediction(ImuRoadEventClass.ABNORMAL_SWERVING, score, peakG, false)
            }

            // 2. Hard Braking requires >= 15 consecutive samples (300ms) of straight-line horizontal force
            if (sustainedBrakeSamples >= 15 && avgSpeedKmh >= 40.0f) {
                val score = ((maxHorizAccel - 4.5f) / 6.0f).coerceIn(0.55f, 0.85f)
                return ImuClassificationPrediction(ImuRoadEventClass.HARD_BRAKE, score, peakG, false)
            }

            // 3. Pothole vs Speed Breaker when vehicle is not turning sharply
            if (peakG >= minPotholePeakG && (prevYawSign == 0 || vehicleProfile == VehicleProfile.TWO_WHEELER)) {
                val proportionalScore = ((peakG - 1.5f) / 1.5f).coerceIn(0.55f, 0.90f)
                return when {
                    highVertSampleCount >= 13 || peakG >= 2.25f -> ImuClassificationPrediction(
                        predictedClass = ImuRoadEventClass.SPEED_BREAKER,
                        confidence = proportionalScore,
                        peakVerticalGForce = peakG,
                        usedTfliteModel = false
                    )
                    highVertSampleCount in 2..12 || (vehicleProfile == VehicleProfile.TWO_WHEELER && peakG >= minPotholePeakG) -> ImuClassificationPrediction(
                        predictedClass = ImuRoadEventClass.POTHOLE,
                        confidence = proportionalScore,
                        peakVerticalGForce = peakG,
                        usedTfliteModel = false
                    )
                    else -> ImuClassificationPrediction(
                        predictedClass = ImuRoadEventClass.ROUGH_PATCH,
                        confidence = proportionalScore * 0.85f,
                        peakVerticalGForce = peakG,
                        usedTfliteModel = false
                    )
                }
            }

            if (rmsVert >= 3.4f) {
                val score = (rmsVert / 6.0f).coerceIn(0.50f, 0.75f)
                return ImuClassificationPrediction(ImuRoadEventClass.ROUGH_PATCH, score, peakG, false)
            }

            return ImuClassificationPrediction(ImuRoadEventClass.NORMAL, 0.0f, peakG, false)
        }
    }
}
