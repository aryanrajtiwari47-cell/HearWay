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
    val speedKmh: Float,
    val decelMps2: Float,
    val yawDegPerSec: Float,
    val latitude: Double,
    val longitude: Double
)

class ZeroTouchAnomalyAndV2vEngine(context: Context) : SensorEventListener {

    private val sensorManager =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gravitySensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val linearAccelSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val rawAccelSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private val _joltEvents = MutableSharedFlow<ImuSuspensionJoltEvent>(extraBufferCapacity = 4)
    val joltEvents: SharedFlow<ImuSuspensionJoltEvent> = _joltEvents.asSharedFlow()

    private val _kinematicEvents = MutableSharedFlow<KinematicAnomalyEvent>(extraBufferCapacity = 4)
    val kinematicEvents: SharedFlow<KinematicAnomalyEvent> = _kinematicEvents.asSharedFlow()

    private val _liveVerticalGForce = MutableStateFlow(1.0f)
    val liveVerticalGForce: StateFlow<Float> = _liveVerticalGForce.asStateFlow()

    // Live 3D Gravity Vector (gx, gy, gz) in m/s^2 for orientation-independent projection
    private val gravityVector = FloatArray(3) { index ->
        if (index == 2) SensorManager.GRAVITY_EARTH else 0f
    }

    private var currentLat: Double = 30.6731
    private var currentLon: Double = 76.8124
    private var currentSpeedKmh: Float = 0f

    // Multi-sample rolling speed buffer (3 samples) to smooth 1Hz GPS noise
    private val speedWindowMps = ArrayDeque<Pair<Long, Float>>(4)
    private var lastGhostBrakeEmitMs: Long = 0L
    private var lastJoltTimestampMs: Long = 0L
    private var recentTrueYawDegPerSec: Float = 0f
    private var swerveSpikeCount: Int = 0
    private var swerveWindowStartMs: Long = 0L

    companion object {
        private const val JOLT_THRESHOLD_G = 1.80f
        private const val MIN_HIGHWAY_SPEED_KMH = 22.0f
        private const val JOLT_COOLDOWN_MS = 4500L
        private const val GHOST_BRAKE_DECEL_MPS2 = -4.5f
        private const val LOW_PASS_ALPHA = 0.82f

        /**
         * Pure function: projects a 3D sensor vector (ax, ay, az) onto the current gravity
         * vector (gx, gy, gz) via dot product so vertical road bumps and yaw rate are measured
         * accurately regardless of whether the phone is flat, upright in a dash cradle, or tilted.
         */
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
            val unitGx = gx / gMag
            val unitGy = gy / gMag
            val unitGz = gz / gMag
            return (vx * unitGx) + (vy * unitGy) + (vz * unitGz)
        }

        /**
         * Computes the 4-Pillar Confidence Score from live persisted database counts.
         */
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
        val primaryAccel = linearAccelSensor ?: rawAccelSensor
        primaryAccel?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
        gyroSensor?.let {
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

        val now = System.currentTimeMillis()
        val speedMps = speedKmh / 3.6f

        if (speedWindowMps.size >= 3) {
            speedWindowMps.removeFirst()
        }
        speedWindowMps.addLast(now to speedMps)

        // Multi-sample smoothed deceleration check over >= 1.2s window to reject 1Hz GPS noise
        if (speedWindowMps.size >= 2) {
            val oldest = speedWindowMps.first()
            val dtSec = (now - oldest.first) / 1000.0f
            if (dtSec in 0.8f..4.0f) {
                val smoothedDecelMps2 = (speedMps - oldest.second) / dtSec
                if (smoothedDecelMps2 <= GHOST_BRAKE_DECEL_MPS2 &&
                    currentSpeedKmh >= 42f &&
                    (now - lastGhostBrakeEmitMs) > 8_000L
                ) {
                    lastGhostBrakeEmitMs = now
                    _kinematicEvents.tryEmit(
                        KinematicAnomalyEvent(
                            type = KinematicAnomalyType.GHOST_BRAKING_CLUSTER,
                            speedKmh = speedKmh,
                            decelMps2 = smoothedDecelMps2,
                            yawDegPerSec = recentTrueYawDegPerSec,
                            latitude = currentLat,
                            longitude = currentLon
                        )
                    )
                }
            }
        }
        currentSpeedKmh = speedKmh
    }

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
        val now = System.currentTimeMillis()

        when (event.sensor.type) {
            Sensor.TYPE_GRAVITY -> {
                gravityVector[0] = event.values[0]
                gravityVector[1] = event.values[1]
                gravityVector[2] = event.values[2]
            }

            Sensor.TYPE_GYROSCOPE -> {
                // Project 3D angular velocity onto the gravity unit vector for true road-plane yaw
                val trueYawRadPerSec = projectOntoGravityAxis(
                    vx = event.values[0],
                    vy = event.values[1],
                    vz = event.values[2],
                    gx = gravityVector[0],
                    gy = gravityVector[1],
                    gz = gravityVector[2]
                )
                recentTrueYawDegPerSec = Math.toDegrees(trueYawRadPerSec.toDouble()).toFloat()

                if (abs(recentTrueYawDegPerSec) >= 28f && currentSpeedKmh >= 35f) {
                    if (now - swerveWindowStartMs > 6000L) {
                        swerveWindowStartMs = now
                        swerveSpikeCount = 1
                    } else {
                        swerveSpikeCount++
                        if (swerveSpikeCount >= 3) {
                            swerveSpikeCount = 0
                            _kinematicEvents.tryEmit(
                                KinematicAnomalyEvent(
                                    type = if (currentSpeedKmh >= 105f) {
                                        KinematicAnomalyType.RECKLESS_HIGH_SPEED
                                    } else {
                                        KinematicAnomalyType.ABNORMAL_SWERVING
                                    },
                                    speedKmh = currentSpeedKmh,
                                    decelMps2 = 0f,
                                    yawDegPerSec = recentTrueYawDegPerSec,
                                    latitude = currentLat,
                                    longitude = currentLon
                                )
                            )
                        }
                    }
                }
            }

            Sensor.TYPE_LINEAR_ACCELERATION, Sensor.TYPE_ACCELEROMETER -> {
                val linX: Float
                val linY: Float
                val linZ: Float

                if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    // Isolate gravity via low-pass filter when hardware TYPE_GRAVITY is absent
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

                // Project linear acceleration onto true vertical gravity axis (a . g_hat)
                val verticalLinearAccelMps2 = abs(
                    projectOntoGravityAxis(
                        vx = linX,
                        vy = linY,
                        vz = linZ,
                        gx = gravityVector[0],
                        gy = gravityVector[1],
                        gz = gravityVector[2]
                    )
                )

                val gForce = 1.0f + (verticalLinearAccelMps2 / SensorManager.GRAVITY_EARTH)
                _liveVerticalGForce.value = (gForce * 100f).roundToInt() / 100f

                if (gForce >= JOLT_THRESHOLD_G &&
                    currentSpeedKmh >= MIN_HIGHWAY_SPEED_KMH &&
                    (now - lastJoltTimestampMs) > JOLT_COOLDOWN_MS &&
                    abs(recentTrueYawDegPerSec) < 45f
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
