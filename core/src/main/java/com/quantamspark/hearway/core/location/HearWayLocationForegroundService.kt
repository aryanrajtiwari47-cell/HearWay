package com.quantamspark.hearway.core.location

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.quantamspark.hearway.core.audio.VoiceAlertManager
import com.quantamspark.hearway.core.data.CorridorCacheRepository
import com.quantamspark.hearway.core.data.local.HearWayDatabase
import com.quantamspark.hearway.core.network.NetworkMonitor
import com.quantamspark.hearway.core.network.RetrofitClient
import com.quantamspark.hearway.core.security.SecurityAndModeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class HearWayLocationForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var locationStreamJob: Job? = null

    private lateinit var locationEngine: HearWayLocationEngine
    private lateinit var repository: CorridorCacheRepository
    private lateinit var voiceAlertManager: VoiceAlertManager
    private lateinit var securityManager: SecurityAndModeManager

    private var lastSyncedLat: Double = 0.0
    private var lastSyncedLon: Double = 0.0

    companion object {
        const val ACTION_START_LOCATION_SERVICE = "com.quantamspark.hearway.action.START_LOCATION_SERVICE"
        const val ACTION_STOP_LOCATION_SERVICE = "com.quantamspark.hearway.action.STOP_LOCATION_SERVICE"

        private const val NOTIFICATION_CHANNEL_ID = "hearway_highway_sentinel_channel"
        private const val NOTIFICATION_ID = 5001

        fun startService(context: Context) {
            val intent = Intent(context, HearWayLocationForegroundService::class.java).apply {
                action = ACTION_START_LOCATION_SERVICE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, HearWayLocationForegroundService::class.java).apply {
                action = ACTION_STOP_LOCATION_SERVICE
            }
            context.startService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        locationEngine = HearWayLocationEngine(applicationContext)
        voiceAlertManager = VoiceAlertManager(applicationContext)
        securityManager = SecurityAndModeManager(applicationContext)
        val database = HearWayDatabase.getInstance(applicationContext)
        val networkMonitor = NetworkMonitor(applicationContext)

        repository = CorridorCacheRepository(
            context = applicationContext,
            hazardDao = database.hazardDao(),
            apiService = RetrofitClient.apiService,
            networkMonitor = networkMonitor,
            securityManager = securityManager
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_LOCATION_SERVICE -> {
                LocationTelemetryBus.setServiceRunning(false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                promoteToAndroid15Foreground()
                startHardwareGpsStreaming()
            }
        }
        return START_STICKY
    }

    private fun promoteToAndroid15Foreground() {
        val notification = buildSentinelNotification(
            statusText = "Highway Sentinel Active (300m speed-adaptive radar)"
        )
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                fgsType
            )
            LocationTelemetryBus.setServiceRunning(true)
        }.onFailure {
            LocationTelemetryBus.setServiceRunning(false)
        }
    }

    private fun startHardwareGpsStreaming() {
        if (locationStreamJob?.isActive == true) return

        locationStreamJob = serviceScope.launch {
            val allowMock = securityManager.isClassroomDemoMode.value || com.quantamspark.hearway.core.BuildConfig.DEBUG
            locationEngine.streamHighAccuracyLocation(allowMockInDemo = allowMock)
                .collectLatest { telemetry ->
                    if (!telemetry.isTrustedReading) return@collectLatest

                    // 1. Re-sync 500m corridor cache if vehicle moved > 120m from last sync anchor
                    val movedFromLastSync = HaversineEngine.calculateDistanceMeters(
                        lat1 = lastSyncedLat,
                        lon1 = lastSyncedLon,
                        lat2 = telemetry.latitude,
                        lon2 = telemetry.longitude
                    )
                    if (lastSyncedLat == 0.0 || movedFromLastSync >= 120.0) {
                        lastSyncedLat = telemetry.latitude
                        lastSyncedLon = telemetry.longitude
                        repository.sync500mRouteCorridor(telemetry.latitude, telemetry.longitude)
                    }

                    // 2. Evaluate only the single closest hazard in radius and respect user audio mute setting
                    if (!securityManager.audioAlertsEnabled.value) return@collectLatest
                    val dynamicRadarRadius = SpeedGeofenceEngine.calculateDynamicRadiusMeters(telemetry.speedKmh)
                    val hazards = repository.activeModeHazards.first()

                    val closestInRadius = hazards
                        .map { hazard ->
                            hazard to HaversineEngine.calculateDistanceMeters(
                                lat1 = telemetry.latitude,
                                lon1 = telemetry.longitude,
                                lat2 = hazard.latitude,
                                lon2 = hazard.longitude
                            )
                        }
                        .filter { (_, dist) -> dist <= dynamicRadarRadius }
                        .minByOrNull { (_, dist) -> dist }

                    closestInRadius?.let { (hazard, dist) ->
                        voiceAlertManager.speakHazardAlert(
                            hazardId = hazard.hazardId,
                            hazardType = hazard.hazardType.replace("_", " "),
                            distanceMeters = dist.roundToInt(),
                            speedKmh = telemetry.speedKmh.roundToInt(),
                            forceImmediate = false
                        )
                    }
                }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "HearWay Highway Radar Sentinel",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active audio-first highway hazard monitoring"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildSentinelNotification(statusText: String): Notification {
        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("HearWay • Live Highway Sentinel")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_dialog_map)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .build()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        super.onTimeout(startId, fgsType)
        LocationTelemetryBus.setServiceRunning(false)
        stopSelf()
    }

    override fun onDestroy() {
        LocationTelemetryBus.setServiceRunning(false)
        locationStreamJob?.cancel()
        serviceScope.cancel()
        if (::voiceAlertManager.isInitialized) {
            voiceAlertManager.shutdown()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
