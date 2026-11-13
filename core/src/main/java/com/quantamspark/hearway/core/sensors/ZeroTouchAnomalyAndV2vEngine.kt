package com.quantamspark.hearway.core.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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
    val decelMps2: Float = 0f,
    val yawDeltaDeg: Float = 0f
)

class ZeroTouchAnomalyAndV2vEngine(context: Context) : SensorEventListener {

    private val sensorManager =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val linearAccelSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val gravitySensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)

    private val drivingBehaviorAnalyzer = DrivingBehaviorAnalyzer()

    private val _joltEvents = MutableSharedFlow<ImuSuspensionJoltEvent>(extraBufferCapacity = 4)
    val joltEvents: SharedFlow<ImuSuspensionJoltEvent> = _joltEvents.asSharedFlow()

    private val _kinematicEvents = MutableSharedFlow<KinematicAnomalyEvent>(extraBufferCapacity = 4)
    val kinematicEvents: SharedFlow<KinematicAnomalyEvent> = _kinematicEvents.asSharedFlow()

    private val _liveVerticalGForce = MutableStateFlow(1.0f)
    val liveVerticalGForce: StateFlow<Float> = _liveVerticalGForce.asStateFlow()

    private var currentLat: Double = 30.6731
    private var currentLon: Double = 76.8124
    private var currentSpeedKmh: Float = 0f
    private var lastJoltTimestampMs: Long = 0L
    private var recentYawRateDegPerSec: Float = 0f

    // Live 3D Gravity Vector for Cradle Orientation-Independent Dot Product (a . g_hat and w . g_hat)
    private var gravX = 0f
    private var gravY = 0f
    private var gravZ = SensorManager.GRAVITY_EARTH

    companion object {
        const val JOLT_THRESHOLD_G = 1.80f
        const val MIN_HIGHWAY_SPEED_KMH = 22.0f
        const val JOLT_COOLDOWN_MS = 4500L

        /**
         * Projects 3D linear acceleration onto the live gravity unit vector via dot product (a . g_hat)
         * to compute true vertical road impact G-force independent of phone cradle tilt/orientation.
         */
        fun computeOrientationIndependentVerticalG(
            ax: Float,
            ay: Float,
            az: Float,
            gx: Float = 0f,
            gy: Float = 0f,
            gz: Float = SensorManager.GRAVITY_EARTH
        ): Float {
            val gNorm = sqrt(gx * gx + gy * gy + gz * gz)
            if (gNorm < 0.001f) {
                return 1.0f + (abs(az) / SensorManager.GRAVITY_EARTH)
            }
            val uGx = gx / gNorm
            val uGy = gy / gNorm
            val uGz = gz / gNorm
            val dotProduct = ax * uGx + ay * uGy + az * uGz
            return 1.0f + (abs(dotProduct) / SensorManager.GRAVITY_EARTH)
        }

        /**
         * Projects 3D gyroscope angular velocity onto the live gravity unit vector via dot product (w . g_hat)
         * to compute true vehicle horizontal yaw rate (deg/s) independent of phone mounting angle.
         */
        fun computeOrientationIndependentYawRate(
            wx: Float,
            wy: Float,
            wz: Float,
            gx: Float = 0f,
            gy: Float = 0f,
            gz: Float = SensorManager.GRAVITY_EARTH
        ): Float {
            val gNorm = sqrt(gx * gx + gy * gy + gz * gz)
            if (gNorm < 0.001f) {
                return Math.toDegrees(wz.toDouble()).toFloat()
            }
            val uGx = gx / gNorm
            val uGy = gy / gNorm
            val uGz = gz / gNorm
            val dotProduct = wx * uGx + wy * uGy + wz * uGz
            return Math.toDegrees(dotProduct.toDouble()).toFloat()
        }

        /**
         * Computes the 4-Pillar Trust Score (0-100%) replacing static NHAI datasets.
         */
        fun computeFourPillarConfidence(
            confirmationsCount: Int,
            isDevOrOsmVerified: Boolean,
            imuJoltPings: Int = 2,
            ghostBrakingPings: Int = 1
        ): FourPillarTrustBreakdown {
            val osmBase = if (isDevOrOsmVerified) 30 else 15
            val imuScore = (imuJoltPings * 25).coerceAtMost(50)
            val brakeScore = (ghostBrakingPings * 20).coerceAtMost(20)
            val crowdScore = (confirmationsCount * 15).coerceAtMost(45)

            val total = (osmBase + imuScore + brakeScore + crowdScore).coerceIn(25, 99)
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
        linearAccelSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        gyroSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        gravitySensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stopPassiveMonitoring() {
        sensorManager.unregisterListener(this)
    }

    fun updateVehicleContext(lat: Double, lon: Double, speedKmh: Float) {
        if (abs(lat) > 0.001 || abs(lon) > 0.001) {
            currentLat = lat
            currentLon = lon
        }
        currentSpeedKmh = speedKmh

        val behavior = drivingBehaviorAnalyzer.evaluateKinematics(
            currentSpeedKmh = speedKmh,
            yawRateDegPerSec = recentYawRateDegPerSec
        )

        when (behavior.classification) {
            ClassifiedVehicleBehavior.GHOST_BRAKING_EVENT -> {
                _kinematicEvents.tryEmit(
                    KinematicAnomalyEvent(
                        type = KinematicAnomalyType.GHOST_BRAKING_CLUSTER,
                        decelMps2 = behavior.decelerationMps2,
                        yawDeltaDeg = behavior.yawDeltaDegPerSec
                    )
                )
            }
            ClassifiedVehicleBehavior.ABNORMAL_SWERVING -> {
                _kinematicEvents.tryEmit(
                    KinematicAnomalyEvent(
                        type = KinematicAnomalyType.ABNORMAL_SWERVING,
                        decelMps2 = behavior.decelerationMps2,
                        yawDeltaDeg = behavior.yawDeltaDegPerSec
                    )
                )
            }
            ClassifiedVehicleBehavior.RECKLESS_HIGH_SPEED -> {
                _kinematicEvents.tryEmit(
                    KinematicAnomalyEvent(
                        type = KinematicAnomalyType.RECKLESS_HIGH_SPEED,
                        decelMps2 = behavior.decelerationMps2,
                        yawDeltaDeg = behavior.yawDeltaDegPerSec
                    )
                )
            }
            ClassifiedVehicleBehavior.NORMAL -> Unit
        }
    }

    /**
     * Allows indoor classroom testing of a >1.8g suspension jolt at the vehicle's current coordinate.
     */
    fun simulateHardwareSuspensionJolt() {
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
        when (event.sensor.type) {
            Sensor.TYPE_GRAVITY -> {
                gravX = event.values[0]
                gravY = event.values[1]
                gravZ = event.values[2]
            }

            Sensor.TYPE_GYROSCOPE -> {
                recentYawRateDegPerSec = computeOrientationIndependentYawRate(
                    wx = event.values[0],
                    wy = event.values[1],
                    wz = event.values[2],
                    gx = gravX,
                    gy = gravY,
                    gz = gravZ
                )
            }

            Sensor.TYPE_LINEAR_ACCELERATION, Sensor.TYPE_ACCELEROMETER -> {
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]

                if (event.sensor.type == Sensor.TYPE_ACCELEROMETER && gravitySensor == null) {
                    val alpha = 0.85f
                    gravX = alpha * gravX + (1 - alpha) * ax
                    gravY = alpha * gravY + (1 - alpha) * ay
                    gravZ = alpha * gravZ + (1 - alpha) * az
                }

                val gForce = computeOrientationIndependentVerticalG(
                    ax = ax,
                    ay = ay,
                    az = az,
                    gx = gravX,
                    gy = gravY,
                    gz = gravZ
                )

                _liveVerticalGForce.value = (gForce * 100f).roundToInt() / 100f

                val now = System.currentTimeMillis()
                if (gForce >= JOLT_THRESHOLD_G &&
                    currentSpeedKmh >= MIN_HIGHWAY_SPEED_KMH &&
                    (now - lastJoltTimestampMs) > JOLT_COOLDOWN_MS &&
                    abs(recentYawRateDegPerSec) < 45f
                ) {
                    lastJoltTimestampMs = now
                    val inferredType = if (gForce >= 2.2f) {
                        "UNMARKED_SPEED_BREAKER"
                    } else {
                        "SEVERE_POTHOLE"
                    }
                    _joltEvents.tryEmit(
                        ImuSuspensionJoltEvent(
                            peakGForce = gForce,
                            speedKmhAtImpact = currentSpeedKmh,
                            latitude = currentLat,
                            longitude = currentLon,
                            inferredHazardType = inferredType,
                            timestampMillis = now
                        )
                    )
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    /**
     * Queries Open-Meteo API (free, no key) to check rain/fog along the highway corridor
     * and expand the braking radar automatically if the road is wet.
     */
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
