package com.quantamspark.hearway.core.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.quantamspark.hearway.core.ml.ImuDatasetCsvLogger
import com.quantamspark.hearway.core.ml.ImuRoadEventClass
import com.quantamspark.hearway.core.ml.ImuRoadEventClassifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ImuSuspensionJoltEvent(
    val peakGForce: Float,
    val speedKmhAtImpact: Float,
    val latitude: Double,
    val longitude: Double,
    val inferredHazardType: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class WeatherCorridorRisk(
    val conditionSummary: String = "Clear • Dry Tarmac",
    val isWetOrFoggy: Boolean = false,
    val radarMultiplier: Double = 1.0
)

data class FourPillarTrustBreakdown(
    val totalConfidencePercent: Int,
    val osmWeatherScore: Int,
    val imuJoltCount: Int,
    val ghostBrakeCount: Int,
    val crowdConfirmCount: Int,
    val isVerified: Boolean
) {
    val summaryLabel: String
        get() = "$totalConfidencePercent% Trust ($imuJoltCount IMU Jolts • $crowdConfirmCount Driver Votes)"
}

enum class KinematicAnomalyType {
    NONE,
    GHOST_BRAKING_CLUSTER,
    ABNORMAL_SWERVING,
    RECKLESS_HIGH_SPEED
}

data class KinematicAnomalyEvent(
    val type: KinematicAnomalyType,
    val speedKmh: Float,
    val decelMps2: Float,
    val yawDegPerSec: Float,
    val latitude: Double,
    val longitude: Double
)

class ZeroTouchAnomalyAndV2vEngine(context: Context) : SensorEventListener {

    private val appContext = context.applicationContext
    private val sensorManager =
        appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gravitySensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val linearAccelSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val rawAccelSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    val mlRoadClassifier = ImuRoadEventClassifier(appContext)
    val csvDataLogger = ImuDatasetCsvLogger(appContext)

    private val _joltEvents = MutableSharedFlow<ImuSuspensionJoltEvent>(extraBufferCapacity = 4)
    val joltEvents: SharedFlow<ImuSuspensionJoltEvent> = _joltEvents.asSharedFlow()

    private val _kinematicEvents = MutableSharedFlow<KinematicAnomalyEvent>(extraBufferCapacity = 4)
    val kinematicEvents: SharedFlow<KinematicAnomalyEvent> = _kinematicEvents.asSharedFlow()

    private val _liveVerticalGForce = MutableStateFlow(1.0f)
    val liveVerticalGForce: StateFlow<Float> = _liveVerticalGForce.asStateFlow()

    private val gravityVector = FloatArray(3) { idx ->
        if (idx == 2) SensorManager.GRAVITY_EARTH else 0f
    }

    private var currentLat: Double = 30.6731
    private var currentLon: Double = 76.8124
    private var currentSpeedKmh: Float = 0f
    private var lastJoltTimestampMs: Long = 0L
    private var lastKinematicEmitMs: Long = 0L
    private var recentTrueYawDegPerSec: Float = 0f

    companion object {
        private const val JOLT_COOLDOWN_MS = 4500L
        private const val LOW_PASS_ALPHA = 0.82f

        fun projectOntoGravityAxis(
            vx: Float,
            vy: Float,
            vz: Float,
            gx: Float,
            gy: Float,
            gz: Float
        ): Float {
            val gMag = sqrt(gx * gx + gy * gy + gz * gz)
            if (gMag < 1e-3f) return vz
            return (vx * (gx / gMag)) + (vy * (gy / gMag)) + (vz * (gz / gMag))
        }

        fun computeFourPillarConfidence(
            confirmationsCount: Int,
            isDevOrOsmVerified: Boolean,
            imuJoltPings: Int = 1,
            ghostBrakingPings: Int = 0
        ): FourPillarTrustBreakdown {
            val osmBase = if (isDevOrOsmVerified) 30 else 15
            val imuScore = (imuJoltPings.coerceAtLeast(0) * 20).coerceAtMost(45)
            val brakeScore = (ghostBrakingPings.coerceAtLeast(0) * 15).coerceAtMost(20)
            val crowdScore = (confirmationsCount.coerceAtLeast(0) * 15).coerceAtMost(45)

            val total = (osmBase + imuScore + brakeScore + crowdScore).coerceIn(20, 99)
            return FourPillarTrustBreakdown(
                totalConfidencePercent = total,
                osmWeatherScore = osmBase,
                imuJoltCount = imuJoltPings,
                ghostBrakeCount = ghostBrakingPings,
                crowdConfirmCount = confirmationsCount,
                isVerified = total >= 70
            )
        }
    }

    fun startPassiveMonitoring() {
        gravitySensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        (linearAccelSensor ?: rawAccelSensor)?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        gyroSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stopPassiveMonitoring() {
        sensorManager.unregisterListener(this)
        csvDataLogger.stopLoggingSession()
        mlRoadClassifier.close()
    }

    fun updateVehicleContext(lat: Double, lon: Double, speedKmh: Float) {
        if (abs(lat) > 0.001 || abs(lon) > 0.001) {
            currentLat = lat
            currentLon = lon
        }
        currentSpeedKmh = speedKmh
    }

    fun simulateHardwareSuspensionJolt() {
        csvDataLogger.tagImmediateRoadEvent("POTHOLE")
        val event = ImuSuspensionJoltEvent(
            peakGForce = 2.15f,
            speedKmhAtImpact = currentSpeedKmh.coerceAtLeast(58f),
            latitude = currentLat,
            longitude = currentLon,
            inferredHazardType = "SEVERE_POTHOLE"
        )
        _liveVerticalGForce.value = 2.15f
        _joltEvents.tryEmit(event)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        val now = System.currentTimeMillis()

        when (event.sensor.type) {
            Sensor.TYPE_GRAVITY -> {
                gravityVector[0] = event.values[0]
                gravityVector[1] = event.values[1]
                gravityVector[2] = event.values[2]
            }

            Sensor.TYPE_GYROSCOPE -> {
                val trueYawRadPerSec = projectOntoGravityAxis(
                    vx = event.values[0],
                    vy = event.values[1],
                    vz = event.values[2],
                    gx = gravityVector[0],
                    gy = gravityVector[1],
                    gz = gravityVector[2]
                )
                recentTrueYawDegPerSec = Math.toDegrees(trueYawRadPerSec.toDouble()).toFloat()
            }

            Sensor.TYPE_LINEAR_ACCELERATION, Sensor.TYPE_ACCELEROMETER -> {
                val linX: Float
                val linY: Float
                val linZ: Float

                if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    if (gravitySensor == null) {
                        gravityVector[0] = LOW_PASS_ALPHA * gravityVector[0] + (1 - LOW_PASS_ALPHA) * event.values[0]
                        gravityVector[1] = LOW_PASS_ALPHA * gravityVector[1] + (1 - LOW_PASS_ALPHA) * event.values[1]
                        gravityVector[2] = LOW_PASS_ALPHA * gravityVector[2] + (1 - LOW_PASS_ALPHA) * event.values[2]
                    }
                    linX = event.values[0] - gravityVector[0]
                    linY = event.values[1] - gravityVector[1]
                    linZ = event.values[2] - gravityVector[2]
                } else {
                    linX = event.values[0]
                    linY = event.values[1]
                    linZ = event.values[2]
                }

                // 1. Project onto gravity axis for orientation-independent vertical acceleration
                val verticalAccelMps2 = projectOntoGravityAxis(
                    vx = linX,
                    vy = linY,
                    vz = linZ,
                    gx = gravityVector[0],
                    gy = gravityVector[1],
                    gz = gravityVector[2]
                )

                // 2. Compute horizontal plane magnitude (for braking / lateral force)
                val totalLinSq = linX * linX + linY * linY + linZ * linZ
                val horizMag = sqrt((totalLinSq - verticalAccelMps2 * verticalAccelMps2).coerceAtLeast(0f))
                val signedHorizMps2 = if (linY < 0f) -horizMag else horizMag

                val gForce = 1.0f + (abs(verticalAccelMps2) / SensorManager.GRAVITY_EARTH)
                _liveVerticalGForce.value = (gForce * 100f).roundToInt() / 100f

                // 3. Log to 50Hz CSV if drive recording is active
                csvDataLogger.appendSample(
                    timestampMs = now,
                    verticalAccelMps2 = verticalAccelMps2,
                    lateralAccelMps2 = signedHorizMps2,
                    yawRateDegPerSec = recentTrueYawDegPerSec,
                    speedKmh = currentSpeedKmh,
                    latitude = currentLat,
                    longitude = currentLon
                )

                // 4. Run Model 1 & Model 2 (1D-CNN TFLite with Physics Window Fallback) every 0.5s
                val prediction = mlRoadClassifier.appendSampleAndClassifyIfReady(
                    verticalAccelMps2 = verticalAccelMps2,
                    lateralAccelMps2 = signedHorizMps2,
                    yawRateDegPerSec = recentTrueYawDegPerSec,
                    speedKmh = currentSpeedKmh
                ) ?: return

                if (prediction.predictedClass.isSurfaceAnomaly &&
                    (now - lastJoltTimestampMs) > JOLT_COOLDOWN_MS
                ) {
                    lastJoltTimestampMs = now
                    _joltEvents.tryEmit(
                        ImuSuspensionJoltEvent(
                            peakGForce = prediction.peakVerticalGForce,
                            speedKmhAtImpact = currentSpeedKmh,
                            latitude = currentLat,
                            longitude = currentLon,
                            inferredHazardType = prediction.predictedClass.hazardTypeCode,
                            timestampMillis = now
                        )
                    )
                } else if (prediction.predictedClass.isV2vKinematicEvent &&
                    (now - lastKinematicEmitMs) > 6_000L
                ) {
                    lastKinematicEmitMs = now
                    val kType = when (prediction.predictedClass) {
                        ImuRoadEventClass.HARD_BRAKE -> KinematicAnomalyType.GHOST_BRAKING_CLUSTER
                        ImuRoadEventClass.ABNORMAL_SWERVING -> KinematicAnomalyType.ABNORMAL_SWERVING
                        ImuRoadEventClass.RECKLESS -> KinematicAnomalyType.RECKLESS_HIGH_SPEED
                        else -> KinematicAnomalyType.NONE
                    }
                    if (kType != KinematicAnomalyType.NONE) {
                        _kinematicEvents.tryEmit(
                            KinematicAnomalyEvent(
                                type = kType,
                                speedKmh = currentSpeedKmh,
                                decelMps2 = signedHorizMps2,
                                yawDegPerSec = recentTrueYawDegPerSec,
                                latitude = currentLat,
                                longitude = currentLon
                            )
                        )
                    }
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    suspend fun fetchCorridorWeatherRisk(lat: Double, lon: Double): WeatherCorridorRisk =
        withContext(Dispatchers.IO) {
            try {
                val url = "https://api.open-meteo.com/v1/forecast?" +
                    "latitude=$lat&longitude=$lon&current=precipitation,weather_code,wind_speed_10m"
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 3000
                    readTimeout = 3000
                }
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val current = JSONObject(body).optJSONObject("current")
                    val precipMm = current?.optDouble("precipitation", 0.0) ?: 0.0
                    val code = current?.optInt("weather_code", 0) ?: 0

                    return@withContext when {
                        precipMm > 0.5 || code in 51..99 -> WeatherCorridorRisk(
                            conditionSummary = "Wet Highway (${precipMm}mm) • +50% Radar Buffer",
                            isWetOrFoggy = true,
                            radarMultiplier = 1.5
                        )
                        code in 45..48 -> WeatherCorridorRisk(
                            conditionSummary = "Low-Visibility Fog • +50% Radar Buffer",
                            isWetOrFoggy = true,
                            radarMultiplier = 1.5
                        )
                        else -> WeatherCorridorRisk(
                            conditionSummary = "Clear Sky • Dry Highway Tarmac",
                            isWetOrFoggy = false,
                            radarMultiplier = 1.0
                        )
                    }
                }
            } catch (_: Exception) {
                // Offline fallback
            }
            return@withContext WeatherCorridorRisk()
        }
}
