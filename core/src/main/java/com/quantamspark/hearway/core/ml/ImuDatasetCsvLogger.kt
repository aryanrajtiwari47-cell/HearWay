package com.quantamspark.hearway.core.ml

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ImuDatasetCsvLogger(context: Context) {

    private val logDir = File(context.applicationContext.getExternalFilesDir(null), "ml_imu_logs").apply {
        if (!exists()) mkdirs()
    }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var writer: BufferedWriter? = null
    private var activeFile: File? = null

    private val _isLogging = MutableStateFlow(false)
    val isLogging: StateFlow<Boolean> = _isLogging.asStateFlow()

    private val _loggedRowCount = MutableStateFlow(0)
    val loggedRowCount: StateFlow<Int> = _loggedRowCount.asStateFlow()

    @Volatile
    private var pendingLabelOverride: String = "NORMAL"

    @Volatile
    private var labelExpiryTimestampMs: Long = 0L

    fun toggleLoggingSession(): String {
        return if (_isLogging.value) {
            stopLoggingSession()
        } else {
            startLoggingSession()
        }
    }

    private fun startLoggingSession(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(logDir, "hearway_drive_$stamp.csv")
        activeFile = file
        _loggedRowCount.value = 0

        ioScope.launch {
            try {
                writer = BufferedWriter(FileWriter(file, true)).apply {
                    write("timestamp_ms,vertical_accel_mps2,lateral_accel_mps2,yaw_rate_deg_s,speed_kmh,lat,lon,label\n")
                    flush()
                }
                _isLogging.value = true
            } catch (_: Exception) {
                _isLogging.value = false
            }
        }
        return file.name
    }

    /**
     * Tags the next 1.5 seconds of 50Hz IMU rows with a ground-truth label
     * ("POTHOLE", "SPEED_BREAKER", "HARD_BRAKE") for training the 1D-CNN.
     */
    fun tagImmediateRoadEvent(label: String) {
        pendingLabelOverride = label.uppercase(Locale.ROOT)
        labelExpiryTimestampMs = System.currentTimeMillis() + 1_500L
    }

    fun appendSample(
        timestampMs: Long,
        verticalAccelMps2: Float,
        lateralAccelMps2: Float,
        yawRateDegPerSec: Float,
        speedKmh: Float,
        latitude: Double,
        longitude: Double
    ) {
        if (!_isLogging.value) return
        val activeLabel = if (timestampMs <= labelExpiryTimestampMs) {
            pendingLabelOverride
        } else {
            "NORMAL"
        }

        ioScope.launch {
            try {
                writer?.apply {
                    write(
                        String.format(
                            Locale.US,
                            "%d,%.3f,%.3f,%.3f,%.2f,%.6f,%.6f,%s\n",
                            timestampMs,
                            verticalAccelMps2,
                            lateralAccelMps2,
                            yawRateDegPerSec,
                            speedKmh,
                            latitude,
                            longitude,
                            activeLabel
                        )
                    )
                    _loggedRowCount.value += 1
                    if (_loggedRowCount.value % 50 == 0) flush()
                }
            } catch (_: Exception) {
                // Ignore disk write hiccup
            }
        }
    }

    fun stopLoggingSession(): String {
        val savedName = activeFile?.absolutePath ?: "None"
        ioScope.launch {
            try {
                writer?.flush()
                writer?.close()
            } catch (_: Exception) {
                // Ignore
            }
            writer = null
            _isLogging.value = false
        }
        return savedName
    }
}
