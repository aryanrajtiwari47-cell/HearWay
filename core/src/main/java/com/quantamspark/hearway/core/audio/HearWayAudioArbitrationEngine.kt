package com.quantamspark.hearway.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

enum class AudioPriorityTier(
    val level: Int,
    val badgeLabel: String,
    val ducksMediaExclusively: Boolean
) {
    NONE(0, "Audio Idle", false),
    P4_ZERO_TOUCH_IMU_PROMPT(1, "P4 • Zero-Touch Bump Prompt", false),
    P3_V2V_ADVISORY(2, "P3 • V2V / Weather Advisory", false),
    P2_CRITICAL_ROAD_HAZARD(3, "P2 • Critical Road Hazard", false),
    P1_IMMEDIATE_SAFETY_OVERRIDE(4, "P1 • Immediate Safety Override", true)
}

data class AudioArbitrationState(
    val isSpeaking: Boolean = false,
    val activeTier: AudioPriorityTier = AudioPriorityTier.NONE,
    val activeBannerText: String = "",
    val isMediaDucked: Boolean = false,
    val expectsHandsFreeConfirm: Boolean = false,
    val targetHazardIdForConfirm: String? = null
)

class HearWayAudioArbitrationEngine(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var activeFocusRequest: AudioFocusRequest? = null

    private val _arbitrationState = MutableStateFlow(AudioArbitrationState())
    val arbitrationState: StateFlow<AudioArbitrationState> = _arbitrationState.asStateFlow()

    private val _openVoiceConfirmationWindow = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val openVoiceConfirmationWindow: SharedFlow<String> = _openVoiceConfirmationWindow.asSharedFlow()

    private val spokenCooldownMap = mutableMapOf<String, Long>()

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val indianLocale = Locale("en", "IN")
                val result = tts?.setLanguage(indianLocale)
                if (result == TextToSpeech.LANG_MISSING_DATA ||
                    result == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    tts?.setLanguage(Locale.US)
                }
                tts?.setSpeechRate(1.04f)
                tts?.setPitch(1.0f)
                isTtsReady = true
                attachUtteranceListener()
            }
        }
    }

    private fun attachUtteranceListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                scope.launch {
                    val currentState = _arbitrationState.value
                    val confirmHazardId = currentState.targetHazardIdForConfirm
                    val shouldAskConfirm = currentState.expectsHandsFreeConfirm

                    releaseAudioFocusAndUnduck()
                    _arbitrationState.value = AudioArbitrationState()

                    if (shouldAskConfirm && confirmHazardId != null) {
                        _openVoiceConfirmationWindow.tryEmit(confirmHazardId)
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                scope.launch {
                    releaseAudioFocusAndUnduck()
                    _arbitrationState.value = AudioArbitrationState()
                }
            }
        })
    }

    /**
     * Enforces the "Hear 1st" Priority Matrix:
     * - Higher priority tiers (e.g. P1 Micro-Sleep / Reckless V2V) immediately preempt lower tiers.
     * - Lower priority tiers are suppressed if a higher priority alert is currently speaking.
     * - Enforces max 320-character driving safety constraint.
     */
    fun enqueueArbitratedSpeech(
        eventKey: String,
        tier: AudioPriorityTier,
        spokenText: String,
        cooldownMillis: Long = 18_000L,
        askForHandsFreeConfirm: Boolean = false,
        hazardIdForConfirm: String? = null
    ) {
        val now = System.currentTimeMillis()
        val lastSpoken = spokenCooldownMap[eventKey] ?: 0L
        if (tier != AudioPriorityTier.P1_IMMEDIATE_SAFETY_OVERRIDE &&
            (now - lastSpoken) < cooldownMillis
        ) {
            return
        }

        val current = _arbitrationState.value
        if (current.isSpeaking && tier.level < current.activeTier.level) {
            // Suppress lower-priority speech while a higher-priority alert is active
            return
        }

        spokenCooldownMap[eventKey] = now
        val safeDrivingText = spokenText.take(320)

        scope.launch {
            val ducked = requestDrivingAudioFocus(tier.ducksMediaExclusively)
            _arbitrationState.value = AudioArbitrationState(
                isSpeaking = true,
                activeTier = tier,
                activeBannerText = safeDrivingText,
                isMediaDucked = ducked,
                expectsHandsFreeConfirm = askForHandsFreeConfirm,
                targetHazardIdForConfirm = hazardIdForConfirm
            )

            playPriorityAcousticChime(tier)
            delay(220L)

            if (isTtsReady) {
                val queueMode = if (tier.level >= current.activeTier.level) {
                    TextToSpeech.QUEUE_FLUSH
                } else {
                    TextToSpeech.QUEUE_ADD
                }
                tts?.speak(safeDrivingText, queueMode, null, eventKey)
            } else {
                delay(2000L)
                releaseAudioFocusAndUnduck()
                _arbitrationState.value = AudioArbitrationState()
            }
        }
    }

    private fun playPriorityAcousticChime(tier: AudioPriorityTier) {
        try {
            val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
            when (tier) {
                AudioPriorityTier.P1_IMMEDIATE_SAFETY_OVERRIDE -> {
                    toneGen.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 280)
                }
                AudioPriorityTier.P2_CRITICAL_ROAD_HAZARD -> {
                    toneGen.startTone(ToneGenerator.TONE_PROP_ACK, 200)
                }
                AudioPriorityTier.P3_V2V_ADVISORY -> {
                    toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
                }
                AudioPriorityTier.P4_ZERO_TOUCH_IMU_PROMPT -> {
                    toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 140)
                }
                AudioPriorityTier.NONE -> Unit
            }
        } catch (_: Exception) {
            // Safe fallback if audio hardware is busy
        }
    }

    private fun requestDrivingAudioFocus(exclusive: Boolean): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val focusGain = if (exclusive) {
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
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
                audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun releaseAudioFocusAndUnduck() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activeFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            }
        } catch (_: Exception) {
            // Ignore cleanup errors
        }
    }

    fun stopAllSpeechImmediately() {
        tts?.stop()
        releaseAudioFocusAndUnduck()
        _arbitrationState.value = AudioArbitrationState()
    }

    fun shutdown() {
        stopAllSpeechImmediately()
        tts?.shutdown()
    }
}
