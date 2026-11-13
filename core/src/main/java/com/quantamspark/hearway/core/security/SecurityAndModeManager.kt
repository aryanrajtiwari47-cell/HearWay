package com.quantamspark.hearway.core.security

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

enum class HearWayOperationalMode {
    USER_PRODUCTION_VERIFIED_ONLY,
    DEVELOPER_PERSONAL_PREFERENCE
}

class SecurityAndModeManager(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        "hearway_security_prefs",
        Context.MODE_PRIVATE
    )

    // Default to USER_PRODUCTION_VERIFIED_ONLY so unverified noise is hidden by default
    private val _operationalMode = MutableStateFlow(loadSavedMode())
    val operationalMode: StateFlow<HearWayOperationalMode> = _operationalMode.asStateFlow()

    val isClassroomDemoMode: StateFlow<Boolean> = MutableStateFlow(false)

    // V2V Visibility defaults to OFF for privacy
    private val _v2vVisibilityEnabled = MutableStateFlow(
        prefs.getBoolean("v2v_vehicle_visibility_enabled", false)
    )
    val v2vVisibilityEnabled: StateFlow<Boolean> = _v2vVisibilityEnabled.asStateFlow()

    // Camera DMS defaults to OFF and can be toggled anytime in Settings
    private val _cameraDmsEnabled = MutableStateFlow(
        prefs.getBoolean("camera_dms_enabled", false)
    )
    val cameraDmsEnabled: StateFlow<Boolean> = _cameraDmsEnabled.asStateFlow()

    private val _hasAcceptedPrivacyConsent = MutableStateFlow(
        prefs.getBoolean("has_accepted_privacy_consent", false)
    )
    val hasAcceptedPrivacyConsent: StateFlow<Boolean> = _hasAcceptedPrivacyConsent.asStateFlow()

    val persistentVoterToken: String by lazy { getOrCreateVoterToken() }
    val anonymousDeviceHash: String get() = persistentVoterToken

    @Volatile
    private var cachedEphemeralV2vId: String = ""

    @Volatile
    private var ephemeralRotationTimestampMs: Long = 0L

    private fun loadSavedMode(): HearWayOperationalMode {
        val raw = prefs.getString(
            "operational_mode",
            HearWayOperationalMode.USER_PRODUCTION_VERIFIED_ONLY.name
        )
        return try {
            HearWayOperationalMode.valueOf(
                raw ?: HearWayOperationalMode.USER_PRODUCTION_VERIFIED_ONLY.name
            )
        } catch (_: Exception) {
            HearWayOperationalMode.USER_PRODUCTION_VERIFIED_ONLY
        }
    }

    fun setOperationalMode(mode: HearWayOperationalMode) {
        prefs.edit().putString("operational_mode", mode.name).apply()
        _operationalMode.value = mode
    }

    fun setV2vVehicleVisibility(enabled: Boolean) {
        prefs.edit().putBoolean("v2v_vehicle_visibility_enabled", enabled).apply()
        _v2vVisibilityEnabled.value = enabled
        if (enabled) {
            rotateEphemeralV2vIdNow()
        }
    }

    fun setCameraDmsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("camera_dms_enabled", enabled).apply()
        _cameraDmsEnabled.value = enabled
    }

    fun acceptPrivacyAndTelemetryConsent() {
        prefs.edit().putBoolean("has_accepted_privacy_consent", true).apply()
        _hasAcceptedPrivacyConsent.value = true
    }

    /**
     * Returns a 15-minute rotating session ID for V2V beacons that is cryptographically
     * separate from persistentVoterToken, preventing cross-tracking.
     */
    fun getRotatingEphemeralV2vId(nowMillis: Long = System.currentTimeMillis()): String {
        if (cachedEphemeralV2vId.isBlank() || (nowMillis - ephemeralRotationTimestampMs) > 15 * 60 * 1000L) {
            rotateEphemeralV2vIdNow(nowMillis)
        }
        return cachedEphemeralV2vId
    }

    private fun rotateEphemeralV2vIdNow(nowMillis: Long = System.currentTimeMillis()) {
        ephemeralRotationTimestampMs = nowMillis
        cachedEphemeralV2vId = "V2V-" + UUID.randomUUID().toString().replace("-", "").take(10).uppercase(Locale.ROOT)
    }

    private fun getOrCreateVoterToken(): String {
        val existing = prefs.getString("anon_voter_token", null)
            ?: prefs.getString("anon_voter_hash", null)
        if (!existing.isNullOrBlank()) return existing

        val generated = "TOK-" + UUID.randomUUID().toString().replace("-", "").take(16).uppercase(Locale.ROOT)
        prefs.edit().putString("anon_voter_token", generated).apply()
        return generated
    }

    companion object {
        fun generateSpatialHazardHash(latitude: Double, longitude: Double): String {
            val roundedLat = String.format(Locale.US, "%.4f", latitude)
            val roundedLon = String.format(Locale.US, "%.4f", longitude)
            val rawKey = "$roundedLat:$roundedLon"
            val digest = MessageDigest.getInstance("SHA-256").digest(rawKey.toByteArray())
            val hex = digest.joinToString("") { "%02x".format(it) }.take(10).uppercase(Locale.ROOT)
            return "HW-$hex"
        }
    }
}
