package com.quantamspark.hearway.core.dms

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PointF
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class LiveCameraDmsAnalyzer(
    context: Context,
    private val dmsEngine: DriverFatigueAndThermalEngine
) : ImageAnalysis.Analyzer {

    private val appContext = context.applicationContext
    private val cameraExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val thermalWatchScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var cameraProvider: ProcessCameraProvider? = null
    private var imageAnalysisUseCase: ImageAnalysis? = null
    private var boundLifecycleOwner: LifecycleOwner? = null
    private var thermalWatchJob: Job? = null

    @Volatile
    private var lastAnalyzedFrameTimestampMs: Long = 0L

    private val _isCameraDmsActive = MutableStateFlow(false)
    val isCameraDmsActive: StateFlow<Boolean> = _isCameraDmsActive.asStateFlow()

    // On-device fast contour + classification detector (0 cloud uploads, 100% volatile RAM)
    private val faceDetector: FaceDetector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.20f)
            .build()
        FaceDetection.getClient(options)
    }

    companion object {
        // 8 FPS target (125ms interval) to minimize thermal buildup on dashboard mounts
        private const val FRAME_INTERVAL_MS = 125L
    }

    private fun shouldCameraBeBound(telemetry: DmsTelemetrySnapshot): Boolean {
        return !telemetry.isThermalThrottled &&
            telemetry.fatigueLevel != DriverFatigueLevel.CAMERA_DISABLED &&
            telemetry.fatigueLevel != DriverFatigueLevel.RIDER_MODE_DMS_SUSPENDED
    }

    /**
     * Binds front-camera ImageAnalysis to the given LifecycleOwner only when DMS is enabled,
     * not in 2-Wheeler Rider Mode, and below the 42°C thermal watchdog threshold.
     */
    fun startFrontCameraDms(lifecycleOwner: LifecycleOwner) {
        boundLifecycleOwner = lifecycleOwner
        if (shouldCameraBeBound(dmsEngine.dmsTelemetry.value)) {
            bindCameraUseCaseIfCool(lifecycleOwner)
        } else {
            unbindCameraHardware()
        }

        thermalWatchJob?.cancel()
        thermalWatchJob = thermalWatchScope.launch {
            dmsEngine.dmsTelemetry.collectLatest { telemetry ->
                val shouldBind = shouldCameraBeBound(telemetry)
                if (!shouldBind && _isCameraDmsActive.value) {
                    // DMS disabled, Rider Mode active, or phone exceeded 42.0°C -> unbind camera immediately
                    unbindCameraHardware()
                } else if (shouldBind && !_isCameraDmsActive.value) {
                    boundLifecycleOwner?.let { bindCameraUseCaseIfCool(it) }
                }
            }
        }
    }

    private fun bindCameraUseCaseIfCool(lifecycleOwner: LifecycleOwner) {
        if (!shouldCameraBeBound(dmsEngine.dmsTelemetry.value)) return

        val providerFuture = ProcessCameraProvider.getInstance(appContext)
        providerFuture.addListener({
            try {
                if (!shouldCameraBeBound(dmsEngine.dmsTelemetry.value)) {
                    _isCameraDmsActive.value = false
                    return@addListener
                }
                val provider = providerFuture.get()
                cameraProvider = provider

                val analysis = ImageAnalysis.Builder()
                    .setTargetResolution(Size(480, 360))
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { it.setAnalyzer(cameraExecutor, this) }

                imageAnalysisUseCase = analysis
                provider.unbindAll()
                provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    analysis
                )
                _isCameraDmsActive.value = true
            } catch (_: Exception) {
                _isCameraDmsActive.value = false
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    @SuppressLint("UnsafeOptInUsageError")
    override fun analyze(imageProxy: ImageProxy) {
        val now = System.currentTimeMillis()
        // Enforce strict 8 FPS rate limit and respect DMS-off / Rider Mode / 42°C thermal cutoff
        if ((now - lastAnalyzedFrameTimestampMs) < FRAME_INTERVAL_MS ||
            !shouldCameraBeBound(dmsEngine.dmsTelemetry.value)
        ) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        lastAnalyzedFrameTimestampMs = now
        val inputImage = InputImage.fromMediaImage(
            mediaImage,
            imageProxy.imageInfo.rotationDegrees
        )

        faceDetector.process(inputImage)
            .addOnSuccessListener { faces ->
                val primaryFace = faces.maxByOrNull {
                    it.boundingBox.width() * it.boundingBox.height()
                }
                if (primaryFace != null) {
                    val ear = extractSixPointEarFromFace(primaryFace)
                    val mar = extractFourPointMarFromFace(primaryFace)
                    val headPitch = primaryFace.headEulerAngleX

                    dmsEngine.processFaceLandmarkRatios(
                        ear = ear,
                        mar = mar,
                        headPitchDeg = headPitch,
                        nowMillis = now
                    )
                } else {
                    dmsEngine.onNoFaceDetected(now)
                }
            }
            .addOnCompleteListener {
                // Always release volatile frame buffer immediately
                imageProxy.close()
            }
    }

    /**
     * Extracts 6 key contour points around each eye (16-point ML Kit eye contour) and invokes
     * DriverFatigueAndThermalEngine.calculateEyeAspectRatio(), with eye-open probability fallback.
     */
    private fun extractSixPointEarFromFace(face: Face): Float {
        val leftPts = face.getContour(FaceContour.LEFT_EYE)?.points
        val rightPts = face.getContour(FaceContour.RIGHT_EYE)?.points

        val leftEar = if (leftPts != null && leftPts.size >= 16) {
            computeContourEyeAspectRatio(leftPts)
        } else {
            null
        }
        val rightEar = if (rightPts != null && rightPts.size >= 16) {
            computeContourEyeAspectRatio(rightPts)
        } else {
            null
        }

        if (leftEar != null && rightEar != null) {
            return ((leftEar + rightEar) / 2.0f).coerceIn(0.08f, 0.45f)
        }

        // Fallback to ML Kit eye-open probability mapped onto standard EAR scale [0.12 .. 0.34]
        val leftOpenProb = face.leftEyeOpenProbability ?: 0.85f
        val rightOpenProb = face.rightEyeOpenProbability ?: 0.85f
        val avgOpenProb = ((leftOpenProb + rightOpenProb) / 2.0f).coerceIn(0.0f, 1.0f)
        return 0.12f + (avgOpenProb * 0.22f)
    }

    private fun computeContourEyeAspectRatio(pts: List<PointF>): Float {
        // ML Kit 16-point eye contour indices:
        // 0 = left corner (p1), 4 = upper-left (p2), 5 = upper-right (p3),
        // 8 = right corner (p4), 11 = lower-right (p5), 12 = lower-left (p6)
        return DriverFatigueAndThermalEngine.calculateEyeAspectRatio(
            p1x = pts[0].x, p1y = pts[0].y,
            p2x = pts[4].x, p2y = pts[4].y,
            p3x = pts[5].x, p3y = pts[5].y,
            p4x = pts[8].x, p4y = pts[8].y,
            p5x = pts[11].x, p5y = pts[11].y,
            p6x = pts[12].x, p6y = pts[12].y
        )
    }

    /**
     * Extracts inner lip contour points (upper lip vs lower lip vertical opening over mouth width)
     * and invokes DriverFatigueAndThermalEngine.calculateMouthAspectRatio().
     */
    private fun extractFourPointMarFromFace(face: Face): Float {
        val upperBottom = face.getContour(FaceContour.UPPER_LIP_BOTTOM)?.points
        val lowerTop = face.getContour(FaceContour.LOWER_LIP_TOP)?.points

        if (!upperBottom.isNullOrEmpty() && !lowerTop.isNullOrEmpty()) {
            val leftCorner = upperBottom.first()
            val rightCorner = upperBottom.last()
            val centerUpper = upperBottom[upperBottom.size / 2]
            val centerLower = lowerTop[lowerTop.size / 2]

            return DriverFatigueAndThermalEngine.calculateMouthAspectRatio(
                leftCornerX = leftCorner.x, leftCornerY = leftCorner.y,
                rightCornerX = rightCorner.x, rightCornerY = rightCorner.y,
                upperLipX = centerUpper.x, upperLipY = centerUpper.y,
                lowerLipX = centerLower.x, lowerLipY = centerLower.y
            ).coerceIn(0.05f, 1.10f)
        }
        return 0.14f
    }

    private fun unbindCameraHardware() {
        ContextCompat.getMainExecutor(appContext).execute {
            try {
                cameraProvider?.unbindAll()
            } catch (_: Exception) {
                // Ignore
            }
            _isCameraDmsActive.value = false
        }
    }

    fun stopFrontCameraDms() {
        thermalWatchJob?.cancel()
        boundLifecycleOwner = null
        unbindCameraHardware()
    }

    fun shutdown() {
        stopFrontCameraDms()
        try {
            faceDetector.close()
            cameraExecutor.shutdown()
        } catch (_: Exception) {
            // Ignore
        }
    }
}
