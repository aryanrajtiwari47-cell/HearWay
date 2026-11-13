package com.quantamspark.hearway.core.ml

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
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

data class ImuCsvSampleRow(
    val timestampMs: Long,
    val verticalAccelMps2: Float,
    val horizontalAccelMps2: Float,
    val yawRateDegPerSec: Float,
    val speedKmh: Float,
    val latitude: Double,
    val longitude: Double,
    var label: String = "NORMAL"
)

class ImuDatasetCsvLogger(context: Context) {

    private val logDir = File(context.applicationContext.getExternalFilesDir(null), "ml_imu_logs").apply {
        if (!exists()) mkdirs()
    }
    private val writerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    private var writerJob: Job? = null
    private var rowChannel = Channel<ImuCsvSampleRow>(capacity = 512)
    private var activeFile: File? = null

    // 75-sample (1.5s @ 50Hz) staging ring buffer so retroactive labels apply to the PAST 1.5s
    private val stagingBuffer = ArrayDeque<ImuCsvSampleRow>(80)
    private val bufferLock = Any()

    private val _isLogging = MutableStateFlow(false)
    val isLogging: StateFlow<Boolean> = _isLogging.asStateFlow()

    private val _loggedRowCount = MutableStateFlow(0)
    val loggedRowCount: StateFlow<Int> = _loggedRowCount.asStateFlow()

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
        synchronized(bufferLock) { stagingBuffer.clear() }

        rowChannel = Channel(capacity = 512)
        _isLogging.value = true

        writerJob = writerScope.launch {
            try {
                BufferedWriter(FileWriter(file, true)).use { writer ->
                    writer.write(
                        "timestamp_ms,vertical_accel_mps2,lateral_accel_mps2,yaw_rate_deg_s,speed_kmh,lat,lon,label\n"
                    )
                    writer.flush()

                    for (row in rowChannel) {
                        writer.write(
                            String.format(
                                Locale.US,
                                "%d,%.3f,%.3f,%.3f,%.2f,%.6f,%.6f,%s\n",
                                row.timestampMs,
                                row.verticalAccelMps2,
                                row.horizontalAccelMps2,
                                row.yawRateDegPerSec,
                                row.speedKmh,
                                row.latitude,
                                row.longitude,
                                row.label
                            )
                        )
                        _loggedRowCount.value += 1
                        if (_loggedRowCount.value % 50 == 0) {
                            writer.flush()
                        }
                    }
                    writer.flush()
                }
            } catch (_: Exception) {
                _isLogging.value = false
            }
        }
        return file.name
    }

    /**
     * Retroactively labels the PREVIOUS 1.5 seconds (up to 75 buffered samples) that just occurred.
     */
    fun tagRecentRoadEvent(label: String) {
        val clean = label.uppercase(Locale.ROOT)
        val now = System.currentTimeMillis()
        synchronized(bufferLock) {
            for (sample in stagingBuffer) {
                if ((now - sample.timestampMs) <= 1_500L) {
                    sample.label = clean
                }
            }
        }
    }

    fun tagImmediateRoadEvent(label: String) = tagRecentRoadEvent(label)

    fun appendSample(
        timestampMs: Long,
        verticalAccelMps2: Float,
        horizontalAccelMps2: Float,
        yawRateDegPerSec: Float,
        speedKmh: Float,
        latitude: Double,
        longitude: Double
    ) {
        if (!_isLogging.value) return

        var readyToFlush: ImuCsvSampleRow? = null
        synchronized(bufferLock) {
            stagingBuffer.addLast(
                ImuCsvSampleRow(
                    timestampMs = timestampMs,
                    verticalAccelMps2 = verticalAccelMps2,
                    horizontalAccelMps2 = horizontalAccelMps2,
                    yawRateDegPerSec = yawRateDegPerSec,
                    speedKmh = speedKmh,
                    latitude = latitude,
                    longitude = longitude,
                    label = "NORMAL"
                )
            )
            // Hold 1.5s (75 samples @ 50Hz) in memory so retroactive voice/sensor tags can mark past rows
            if (stagingBuffer.size > 75) {
                readyToFlush = stagingBuffer.removeFirst()
            }
        }

        readyToFlush?.let { rowChannel.trySend(it) }
    }

    fun stopLoggingSession(): String {
        if (!_isLogging.value) return "Not logging"
        _isLogging.value = false

        synchronized(bufferLock) {
            while (stagingBuffer.isNotEmpty()) {
                rowChannel.trySend(stagingBuffer.removeFirst())
            }
        }
        rowChannel.close()
        return activeFile?.absolutePath ?: "Saved"
    }
}
