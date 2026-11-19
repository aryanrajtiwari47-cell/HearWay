package com.quantamspark.hearway.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class AudioPriorityTier(val rank: Int, val label: String) {
    P1_IMMEDIATE_OVERRIDE(1, "P1 • Immediate Safety Override"),
    P2_CRITICAL_HAZARD(2, "P2 • Critical Road Hazard"),
    P3_V2V_AND_ADVISORY(3, "P3 • V2V / Weather Advisory"),
    P4_ZERO_TOUCH_PROMPT(4, "P4 • Zero-Touch Bump Prompt")
}

data class VoiceSpeechState(
    val isSpeaking: Boolean = false,
    val priorityTier: AudioPriorityTier = AudioPriorityTier.P3_V2V_AND_ADVISORY,
    val spokenText: String = ""
)

class VoiceAlertManager(context: Context) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = null
    @Volatile private var isReady = false

    private val lastSpokenTimestampMap = ConcurrentHashMap<String, Long>()
    private var activeFocusRequest: AudioFocusRequest? = null
    private var currentSpeakingPriority: AudioPriorityTier? = null

    private val _speechState = MutableStateFlow(VoiceSpeechState())
    val speechState: StateFlow<VoiceSpeechState> = _speechState.asStateFlow()

    init {
        tts = TextToSpeech(appContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            val inLocale = Locale("en", "IN")
            val result = engine.setLanguage(inLocale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }

            engine.setPitch(1.0f)
            engine.setSpeechRate(1.04f)

            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _speechState.value = _speechState.value.copy(isSpeaking = true)
                }

                override fun onDone(utteranceId: String?) {
                    abandonAudioFocus()
                    currentSpeakingPriority = null
                    _speechState.value = VoiceSpeechState(isSpeaking = false)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    abandonAudioFocus()
                    currentSpeakingPriority = null
                    _speechState.value = VoiceSpeechState(isSpeaking = false)
                }
            })

            isReady = true
        } else {
            Log.e("VoiceAlertManager", "TTS Initialization failed with status: $status")
        }
    }

    /**
     * Phase 3: 4-Tier Priority Audio Arbitration Matrix:
     * - P1 (IMMEDIATE_OVERRIDE): Preempts lower-priority speech immediately, exclusive audio ducking, urgent dual chime.
     * - P2 (CRITICAL_HAZARD): Unmarked speed breakers and severe potholes <= 125m, transient ducking, warning chime.
     * - P3 (V2V_AND_ADVISORY): V2V learner/swerving advisories, non-critical queueing, soft acoustic ping.
     * - P4 (ZERO_TOUCH_PROMPT): Passive IMU suspension bump prompts when channel is clear.
     */
    fun arbitrateAndSpeak(
        utteranceKey: String,
        spokenText: String,
        priority: AudioPriorityTier,
        cooldownMs: Long = 18_000L
    ) {
        val now = System.currentTimeMillis()
        val lastSpoken = lastSpokenTimestampMap[utteranceKey] ?: 0L
        if (priority != AudioPriorityTier.P1_IMMEDIATE_OVERRIDE && (now - lastSpoken) < cooldownMs) {
            return
        }

        val currentRank = currentSpeakingPriority?.rank ?: 99
        if (_speechState.value.isSpeaking && priority.rank > currentRank) {
            // Drop lower-priority announcements if a higher-priority alert is speaking
            return
        }

        lastSpokenTimestampMap[utteranceKey] = now
        currentSpeakingPriority = priority

        val safeText = if (spokenText.length > 280) spokenText.take(277) + "..." else spokenText

        _speechState.value = VoiceSpeechState(
            isSpeaking = true,
            priorityTier = priority,
            spokenText = safeText
        )

        val isExclusive = (priority == AudioPriorityTier.P1_IMMEDIATE_OVERRIDE)
        requestAudioFocus(exclusive = isExclusive)
        playPriorityChime(priority)
        triggerPriorityHaptic(priority)

        val queueMode = if (priority.rank <= AudioPriorityTier.P2_CRITICAL_HAZARD.rank) {
            TextToSpeech.QUEUE_FLUSH
        } else {
            TextToSpeech.QUEUE_ADD
        }

        if (isReady && tts != null) {
            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
            }
            tts?.speak(safeText, queueMode, params, utteranceKey)
        }
    }

    /**
     * Backward-compatible helper for legacy hazard calls.
     */
    fun speakHazardAlert(
        hazardId: String,
        hazardType: String,
        distanceMeters: Int,
        speedKmh: Int = 0,
        forceImmediate: Boolean = false,
        isCritical: Boolean = false
    ) {
        val priority = if (isCritical || distanceMeters <= 95) {
            AudioPriorityTier.P1_IMMEDIATE_OVERRIDE
        } else {
            AudioPriorityTier.P2_CRITICAL_HAZARD
        }

        val cleanType = hazardType.replace("_", " ").lowercase(Locale.getDefault())
        val message = if (isCritical || distanceMeters <= 95) {
            "Critical warning! $cleanType $distanceMeters meters ahead. Brake now."
        } else {
            "Caution. $cleanType $distanceMeters meters ahead."
        }

        arbitrateAndSpeak(
            utteranceKey = hazardId,
            spokenText = message,
            priority = priority,
            cooldownMs = if (forceImmediate) 0L else 22_000L
        )
    }

    fun speakRawText(message: String, flush: Boolean = true) {
        arbitrateAndSpeak(
            utteranceKey = "RAW_${System.currentTimeMillis()}",
            spokenText = message,
            priority = if (flush) AudioPriorityTier.P1_IMMEDIATE_OVERRIDE else AudioPriorityTier.P3_V2V_AND_ADVISORY,
            cooldownMs = 0L
        )
    }

    private fun triggerPriorityHaptic(priority: AudioPriorityTier) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        try {
            val timings: LongArray
            val amplitudes: IntArray
            when (priority) {
                AudioPriorityTier.P1_IMMEDIATE_OVERRIDE -> {
                    timings = longArrayOf(0L, 420L, 90L, 420L)
                    amplitudes = intArrayOf(0, 255, 0, 255)
                }
                AudioPriorityTier.P2_CRITICAL_HAZARD -> {
                    timings = longArrayOf(0L, 220L, 100L, 220L)
                    amplitudes = intArrayOf(0, 220, 0, 220)
                }
                AudioPriorityTier.P3_V2V_AND_ADVISORY -> {
                    timings = longArrayOf(0L, 140L)
                    amplitudes = intArrayOf(0, 160)
                }
                AudioPriorityTier.P4_ZERO_TOUCH_PROMPT -> {
                    timings = longArrayOf(0L, 80L)
                    amplitudes = intArrayOf(0, 110)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(timings, -1)
            }
        } catch (_: Exception) {
            // Ignore if vibration service is unavailable
        }
    }

    private fun playPriorityChime(priority: AudioPriorityTier) {
        try {
            // Route chimes on STREAM_MUSIC so they play through Bluetooth helmet intercoms alongside TTS
            val toneGen = ToneGenerator(AudioManager.STREAM_MUSIC, 88)
            when (priority) {
                AudioPriorityTier.P1_IMMEDIATE_OVERRIDE -> {
                    toneGen.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 260)
                }
                AudioPriorityTier.P2_CRITICAL_HAZARD -> {
                    toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 190)
                }
                AudioPriorityTier.P3_V2V_AND_ADVISORY -> {
                    toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 130)
                }
                AudioPriorityTier.P4_ZERO_TOUCH_PROMPT -> {
                    toneGen.startTone(ToneGenerator.TONE_PROP_ACK, 110)
                }
            }
            mainHandler.postDelayed({
                try {
                    toneGen.release()
                } catch (_: Exception) {}
            }, 320L)
        } catch (_: Exception) {
            // Hardware busy fallback
        }
    }

    private fun requestAudioFocus(exclusive: Boolean) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val focusGain = if (exclusive) {
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                } else {
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                }
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(focusGain)
                    .setAudioAttributes(attrs)
                    .setWillPauseWhenDucked(false)
                    .build()
                activeFocusRequest = req
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                val focusGain = if (exclusive) {
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                } else {
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                }
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, focusGain)
            }
        } catch (_: Exception) {
        }
    }

    private fun abandonAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activeFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }
    }

    fun stopSpeakingImmediately() {
        tts?.stop()
        abandonAudioFocus()
        currentSpeakingPriority = null
        _speechState.value = VoiceSpeechState(isSpeaking = false)
    }

    fun shutdown() {
        stopSpeakingImmediately()
        runCatching {
            tts?.shutdown()
        }
    }
}
