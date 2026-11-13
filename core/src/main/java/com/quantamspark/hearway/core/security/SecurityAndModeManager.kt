package com.quantamspark.hearway.core.security

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.util.Locale

class SecurityAndModeManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // Locked to false (Real-Life Production GPS & Live Database Mode) by default
    private val _isClassroomDemoMode = MutableStateFlow(
        prefs.getBoolean(KEY_DEMO_MODE, false)
    )
    val isClassroomDemoMode: StateFlow<Boolean> = _isClassroomDemoMode.asStateFlow()

    companion object {
        private const val PREFS_NAME = "hearway_security_prefs"
        private const val KEY_DEMO_MODE = "is_classroom_demo_mode_v2"
        const val MAX_TRUSTED_GPS_ACCURACY_METERS = 25.0f
    }

    /**
     * Retained for backward compatibility; production builds default to false (Real-World GPS).
     */
    fun toggleSecretClassroomMode(): Boolean {
        val nextState = !_isClassroomDemoMode.value
        prefs.edit().putBoolean(KEY_DEMO_MODE, nextState).apply()
        _isClassroomDemoMode.value = nextState
        return nextState
    }

    fun lockProductionRealLifeMode() {
        prefs.edit().putBoolean(KEY_DEMO_MODE, false).apply()
        _isClassroomDemoMode.value = false
    }

    /**
     * Generates a deterministic SHA-256 spatial hash rounded to 4 decimal places (~11.1 meters)
     * so multiple drivers reporting the same pothole or speed breaker merge into one consensus pin.
     */
    fun generateSpatialHazardHash(
        latitude: Double,
        longitude: Double,
        hazardType: String
    ): String {
        val latGrid = String.format(Locale.US, "%.4f", latitude)
        val lonGrid = String.format(Locale.US, "%.4f", longitude)
        val normalizedType = hazardType.trim().uppercase(Locale.US)
        val rawPayload = "$latGrid:$lonGrid:$normalizedType"

        val digestBytes = MessageDigest.getInstance("SHA-256")
            .digest(rawPayload.toByteArray(Charsets.UTF_8))
        val hexString = digestBytes.joinToString("") { "%02X".format(it) }.take(10)
        return "HW-$hexString"
    }

    /**
     * Rejects noisy or spoofed GPS fixes worse than 25.0 meters accuracy.
     */
    fun isGpsLocationTrusted(accuracyMeters: Float): Boolean {
        return accuracyMeters in 0.1f..MAX_TRUSTED_GPS_ACCURACY_METERS
    }

    /**
     * Provides a persistent anonymous device token hashed for anti-spoofing consensus.
     */
    fun getAnonymousDeviceHash(): String {
        val existing = prefs.getString("anon_device_hash", null)
        if (existing != null) return existing
        val newHash = java.util.UUID.randomUUID().toString().replace("-", "").take(16)
        prefs.edit().putString("anon_device_hash", newHash).apply()
        return newHash
    }
}
