package com.quantamspark.hearway.core.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Build
import android.os.Looper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.abs

data class GpsTelemetryState(
    val latitude: Double = 30.6731,
    val longitude: Double = 76.8124,
    val speedKmh: Float = 0f,
    val bearingDegrees: Float = 0f,
    val accuracyMeters: Float = 5.0f,
    val isTrustedReading: Boolean = true,
    val isLiveHardwareFix: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis()
)

/**
 * Process-wide reactive telemetry bus so both :app (Compose UI) and :auto (Android Auto CarScreen)
 * observe live GPS coordinates and highway speed simultaneously without duplicate hardware polling.
 */
object LocationTelemetryBus {
    private val _telemetry = MutableStateFlow(GpsTelemetryState())
    val telemetry: StateFlow<GpsTelemetryState> = _telemetry.asStateFlow()

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    fun updateTelemetry(newState: GpsTelemetryState) {
        // Hard guard against Null Island (0.0, 0.0) ever entering the global telemetry stream
        if (abs(newState.latitude) < 0.001 && abs(newState.longitude) < 0.001) {
            return
        }
        _telemetry.value = newState
    }

    fun setServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
    }
}

class HearWayLocationEngine(context: Context) {

    private val appContext = context.applicationContext
    private val fusedClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(appContext)

    companion object {
        const val MAX_TRUSTED_ACCURACY_METERS = 35.0f
        const val GPS_UPDATE_INTERVAL_MS = 1000L
        const val GPS_MIN_UPDATE_INTERVAL_MS = 500L
    }

    /**
     * Validates that the GPS fix is non-zero (not 0.0, 0.0 off Africa), within valid earth bounds,
     * and meets accuracy requirements.
     */
    fun isLocationTrusted(location: Location, allowMockInDemo: Boolean = true): Boolean {
        // 1. Reject Null Island (0.0, 0.0) uninitialized GPS coordinates
        if (abs(location.latitude) < 0.001 && abs(location.longitude) < 0.001) {
            return false
        }
        // 2. Reject invalid geographic bounds
        if (location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0) {
            return false
        }
        // 3. Reject ultra-noisy readings if accuracy metadata is present
        if (location.hasAccuracy() && location.accuracy > MAX_TRUSTED_ACCURACY_METERS) {
            return false
        }
        val isMocked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            location.isMock
        } else {
            @Suppress("DEPRECATION")
            location.isFromMockProvider
        }
        return if (allowMockInDemo) true else !isMocked
    }

    /**
     * Streams high-accuracy hardware GPS fixes at 1Hz for highway hazard detection.
     */
    @SuppressLint("MissingPermission")
    fun streamHighAccuracyLocation(allowMockInDemo: Boolean = true): Flow<GpsTelemetryState> = callbackFlow {
        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            GPS_UPDATE_INTERVAL_MS
        )
            .setMinUpdateIntervalMillis(GPS_MIN_UPDATE_INTERVAL_MS)
            .setWaitForAccurateLocation(false)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                val trusted = isLocationTrusted(location, allowMockInDemo)
                if (!trusted) return

                val rawSpeedKmh = if (location.hasSpeed()) {
                    (location.speed * 3.6f).coerceAtLeast(0f)
                } else {
                    0f
                }

                val state = GpsTelemetryState(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    speedKmh = rawSpeedKmh,
                    bearingDegrees = if (location.hasBearing()) location.bearing else 0f,
                    accuracyMeters = if (location.hasAccuracy()) location.accuracy else 10f,
                    isTrustedReading = true,
                    isLiveHardwareFix = true,
                    timestampMillis = System.currentTimeMillis()
                )

                LocationTelemetryBus.updateTelemetry(state)
                trySend(state)
            }
        }

        // Seed with last known hardware location immediately if valid and not (0.0, 0.0)
        fusedClient.lastLocation.addOnSuccessListener { lastLoc ->
            if (lastLoc != null && isLocationTrusted(lastLoc, allowMockInDemo)) {
                val initialSpeedKmh = if (lastLoc.hasSpeed()) (lastLoc.speed * 3.6f) else 0f
                val initialState = GpsTelemetryState(
                    latitude = lastLoc.latitude,
                    longitude = lastLoc.longitude,
                    speedKmh = initialSpeedKmh,
                    bearingDegrees = lastLoc.bearing,
                    accuracyMeters = if (lastLoc.hasAccuracy()) lastLoc.accuracy else 10f,
                    isTrustedReading = true,
                    isLiveHardwareFix = true,
                    timestampMillis = System.currentTimeMillis()
                )
                LocationTelemetryBus.updateTelemetry(initialState)
                trySend(initialState)
            }
        }

        fusedClient.requestLocationUpdates(
            request,
            callback,
            Looper.getMainLooper()
        )

        awaitClose {
            fusedClient.removeLocationUpdates(callback)
        }
    }
}
