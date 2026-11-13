package com.quantamspark.hearway.core.ml

import android.content.Context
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

    // Ring buffer holding 100 steps x 4 features (2.0 seconds @ 50Hz)
    private val ringBuffer = Array(WINDOW_SIZE) { FloatArray(NUM_FEATURES) }
    private var writeCursor = 0
    private var totalSamplesAppended = 0
    private var samplesSinceLastInference = 0

    // Pre-allocated Direct ByteBuffer for zero-GC TFLite inference: [1, 100, 4] x 4 bytes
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
            // Model asset not generated yet -> seamlessly use physics window fallback
            null
        }
    }

    /**
     * Appends a single 50Hz gravity-normalized sample. Returns a prediction every 25 samples (0.5s)
     * once the 100-sample (2.0s) window is full.
     */
    @Synchronized
    fun appendSampleAndClassifyIfReady(
        verticalAccelMps2: Float,
        lateralAccelMps2: Float,
        yawRateDegPerSec: Float,
        speedKmh: Float
    ): ImuClassificationPrediction? {
        val slot = ringBuffer[writeCursor]
        slot[0] = verticalAccelMps2
        slot[1] = lateralAccelMps2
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
                // Fall back to deterministic window classifier below
            }
        }

        return classifyWindowWithPhysicsFallback(orderedWindow)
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
        const val NUM_CLASSES = 7
        const val MIN_CONFIDENCE_THRESHOLD = 0.65f

        private val FEATURE_MEAN = floatArrayOf(0.0f, 0.0f, 0.0f, 55.0f)
        private val FEATURE_STD = floatArrayOf(6.0f, 4.0f, 25.0f, 30.0f)

        /**
         * Pure function fallback that classifies a [100, 4] sensor window by analyzing impulse
         * duration (potholes are sharp <250ms spikes; speed breakers are wider >300ms double crests),
         * longitudinal braking deceleration, and yaw oscillation.
         */
        fun classifyWindowWithPhysicsFallback(
            window: Array<FloatArray>
        ): ImuClassificationPrediction {
            if (window.isEmpty()) {
                return ImuClassificationPrediction(ImuRoadEventClass.NORMAL, 1.0f, 1.0f, false)
            }

            var maxVertAccel = 0f
            var highVertSampleCount = 0
            var minLatAccel = 0f
            var yawSignFlips = 0
            var prevYawSign = 0
            var avgSpeedKmh = 0f
            var sumSqVert = 0f

            for (row in window) {
                val vAcc = row[0]
                val lAcc = row[1]
                val yaw = row[2]
                val spd = row[3]

                val absV = abs(vAcc)
                if (absV > maxVertAccel) maxVertAccel = absV
                if (absV >= 7.8f) highVertSampleCount++
                if (lAcc < minLatAccel) minLatAccel = lAcc
                sumSqVert += vAcc * vAcc
                avgSpeedKmh += spd

                if (abs(yaw) >= 24.0f) {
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

            if (avgSpeedKmh < 20.0f) {
                return ImuClassificationPrediction(ImuRoadEventClass.NORMAL, 0.95f, peakG, false)
            }

            // 1. Reckless High-Speed Lane Cut
            if (avgSpeedKmh >= 108.0f && prevYawSign != 0) {
                return ImuClassificationPrediction(ImuRoadEventClass.RECKLESS, 0.91f, peakG, false)
            }

            // 2. Abnormal Swerving (Multiple high-yaw sign flips in 2s window)
            if (yawSignFlips >= 2 && avgSpeedKmh >= 35.0f) {
                return ImuClassificationPrediction(ImuRoadEventClass.ABNORMAL_SWERVING, 0.88f, peakG, false)
            }

            // 3. Hard Braking / Collective Ghost-Braking
            if (minLatAccel <= -4.6f && avgSpeedKmh >= 40.0f) {
                return ImuClassificationPrediction(ImuRoadEventClass.HARD_BRAKE, 0.86f, peakG, false)
            }

            // 4. Pothole vs Speed Breaker vs Rough Patch (when cornering yaw is calm)
            if (peakG >= 1.80f && prevYawSign == 0) {
                return when {
                    // Wide impulse (>= 13 samples @ 50Hz ~ 260ms+) -> Speed Breaker crest
                    highVertSampleCount >= 13 || peakG >= 2.25f -> ImuClassificationPrediction(
                        predictedClass = ImuRoadEventClass.SPEED_BREAKER,
                        confidence = 0.89f,
                        peakVerticalGForce = peakG,
                        usedTfliteModel = false
                    )
                    // Sharp impulse (2..12 samples @ 50Hz) -> Pothole crater impact
                    highVertSampleCount in 2..12 -> ImuClassificationPrediction(
                        predictedClass = ImuRoadEventClass.POTHOLE,
                        confidence = 0.87f,
                        peakVerticalGForce = peakG,
                        usedTfliteModel = false
                    )
                    else -> ImuClassificationPrediction(
                        predictedClass = ImuRoadEventClass.ROUGH_PATCH,
                        confidence = 0.78f,
                        peakVerticalGForce = peakG,
                        usedTfliteModel = false
                    )
                }
            }

            if (rmsVert >= 3.2f) {
                return ImuClassificationPrediction(ImuRoadEventClass.ROUGH_PATCH, 0.76f, peakG, false)
            }

            return ImuClassificationPrediction(ImuRoadEventClass.NORMAL, 0.94f, peakG, false)
        }
    }
}
