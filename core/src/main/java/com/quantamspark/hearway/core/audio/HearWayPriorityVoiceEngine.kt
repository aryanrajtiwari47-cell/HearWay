package com.quantamspark.hearway.core.audio

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class AudioPriorityTier(val rank: Int, val label: String) {
    P1_CRITICAL_OVERRIDE(1, "P1 • Immediate Safety Override"),
    P2_ROAD_HAZARD(2, "P2 • Critical Road Hazard"),
    P3_V2V_ADVISORY(3, "P3 • V2V / Weather Advisory"),
    P4_ZERO_TOUCH_PROMPT(4, "P4 • Passive IMU Prompt")
}

enum class VoicePttState {
    IDLE,
    LISTENING_FOR_COMMAND,
    PROCESSING_INTENT,
    SPEAKING_ALERT
}

data class ParsedVoiceIntent(
    val rawTranscript: String,
    val detectedAction: VoiceCommandAction,
    val hazardType: String = "SEVERE_POTHOLE",
    val severity: String = "CRITICAL",
    val cleanSummary: String = ""
)

enum class VoiceCommandAction {
    CONFIRM_NEAREST_HAZARD,
    DISMISS_ALERT,
    REPORT_ROAD_HAZARD,
    BROADCAST_LEARNER_V2V,
    BROADCAST_RECKLESS_V2V,
    UNKNOWN
}

class HearWayPriorityVoiceEngine(
    private val context: Context,
    private val fallbackVoiceAlertManager: VoiceAlertManager
) : TextToSpeech.OnInitListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var currentActivePriority: AudioPriorityTier? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private val spokenDeduplicationMap = mutableMapOf<String, Long>()

    private val _pttState = MutableStateFlow(VoicePttState.IDLE)
    val pttState: StateFlow<VoicePttState> = _pttState.asStateFlow()

    private val _lastVoiceTranscript = MutableStateFlow<String?>(null)
    val lastVoiceTranscript: StateFlow<String?> = _lastVoiceTranscript.asStateFlow()

    private var onVoiceIntentCallback: ((ParsedVoiceIntent) -> Unit)? = null

    init {
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val indianLocale = Locale("en", "IN")
            val result = tts?.setLanguage(indianLocale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.language = Locale.US
            }
            tts?.setSpeechRate(1.03f)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _pttState.value = VoicePttState.SPEAKING_ALERT
                }

                override fun onDone(utteranceId: String?) {
                    releaseAudioDucking()
                    currentActivePriority = null
                    if (_pttState.value == VoicePttState.SPEAKING_ALERT) {
                        _pttState.value = VoicePttState.IDLE
                    }
                }

                override fun onError(utteranceId: String?) {
                    releaseAudioDucking()
                    currentActivePriority = null
                    _pttState.value = VoicePttState.IDLE
                }
            })
            isTtsReady = true
        }
    }

    /**
     * Arbitrates audio alerts using the 4-Tier Priority Matrix.
     * Higher priority alerts (P1) immediately interrupt lower priority announcements (P3/P4).
     */
    fun enqueueArbitratedSpeech(
        eventKey: String,
        spokenText: String,
        priority: AudioPriorityTier,
        cooldownMs: Long = 18_000L
    ) {
        val now = System.currentTimeMillis()
        val lastSpokenAt = spokenDeduplicationMap[eventKey] ?: 0L
        if (priority != AudioPriorityTier.P1_CRITICAL_OVERRIDE && (now - lastSpokenAt) < cooldownMs) {
            return
        }

        val currentRank = currentActivePriority?.rank ?: 99
        if (priority.rank > currentRank) {
            // A more critical alert is already speaking; drop lower-priority chatter
            return
        }

        spokenDeduplicationMap[eventKey] = now
        currentActivePriority = priority

        requestAudioDucking()
        playAcousticChimeForPriority(priority)

        // Keep spoken phrase concise (< 320 chars) for highway safety
        val safeText = if (spokenText.length > 280) spokenText.take(277) + "..." else spokenText

        if (isTtsReady && tts != null) {
            val queueMode = if (priority.rank <= AudioPriorityTier.P2_ROAD_HAZARD.rank) {
                TextToSpeech.QUEUE_FLUSH
            } else {
                TextToSpeech.QUEUE_ADD
            }
            tts?.speak(safeText, queueMode, null, eventKey)
        } else {
            fallbackVoiceAlertManager.speakHazardAlert(
                hazardId = eventKey,
                hazardType = safeText,
                distanceMeters = 80,
                isCritical = priority == AudioPriorityTier.P1_CRITICAL_OVERRIDE
            )
        }
    }

    /**
     * Starts hands-free Push-to-Talk (PTT) voice recognition on the main thread.
     */
    fun startPushToTalkListening(onResult: (ParsedVoiceIntent) -> Unit) {
        onVoiceIntentCallback = onResult
        mainHandler.post {
            try {
                tts?.stop()
                if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                    // Simulated fallback for emulators or devices without Google Speech services
                    val simulated = parseDriverTranscriptToIntent(
                        "Report severe pothole in left lane on NH-5"
                    )
                    _lastVoiceTranscript.value = simulated.rawTranscript
                    onResult(simulated)
                    return@post
                }

                if (speechRecognizer == null) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
                }

                speechRecognizer?.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _pttState.value = VoicePttState.LISTENING_FOR_COMMAND
                    }

                    override fun onBeginningOfSpeech() {
                        _pttState.value = VoicePttState.LISTENING_FOR_COMMAND
                    }

                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _pttState.value = VoicePttState.PROCESSING_INTENT
                    }

                    override fun onError(error: Int) {
                        _pttState.value = VoicePttState.IDLE
                        releaseAudioDucking()
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val topTranscript = matches?.firstOrNull().orEmpty()
                        _lastVoiceTranscript.value = topTranscript
                        _pttState.value = VoicePttState.IDLE
                        releaseAudioDucking()

                        if (topTranscript.isNotBlank()) {
                            val parsed = parseDriverTranscriptToIntent(topTranscript)
                            onVoiceIntentCallback?.invoke(parsed)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 2)
                }

                requestAudioDucking()
                playAcousticChimeForPriority(AudioPriorityTier.P3_V2V_ADVISORY)
                speechRecognizer?.startListening(recognizerIntent)
            } catch (_: Exception) {
                _pttState.value = VoicePttState.IDLE
            }
        }
    }

    fun stopPushToTalkListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
            }
            _pttState.value = VoicePttState.IDLE
            releaseAudioDucking()
        }
    }

    /**
     * Ultra-lightweight, 0-MB local intent classifier supporting English & Hinglish road terms.
     */
    fun parseDriverTranscriptToIntent(rawText: String): ParsedVoiceIntent {
        val lower = rawText.lowercase(Locale.ROOT).trim()

        return when {
            lower.contains("confirm") || lower.contains("yes") ||
                lower.contains("still there") || lower.contains("haan") -> {
                ParsedVoiceIntent(
                    rawTranscript = rawText,
                    detectedAction = VoiceCommandAction.CONFIRM_NEAREST_HAZARD,
                    cleanSummary = "Voice +1 Confirmed nearest hazard"
                )
            }

            lower.contains("dismiss") || lower.contains("clear") ||
                lower.contains("not there") || lower.contains("hataye") -> {
                ParsedVoiceIntent(
                    rawTranscript = rawText,
                    detectedAction = VoiceCommandAction.DISMISS_ALERT,
                    cleanSummary = "Voice dismissed active alert"
                )
            }

            lower.contains("reckless") || lower.contains("rash") ||
                lower.contains("overspeed") || lower.contains("zigzag") -> {
                ParsedVoiceIntent(
                    rawTranscript = rawText,
                    detectedAction = VoiceCommandAction.BROADCAST_RECKLESS_V2V,
                    cleanSummary = "Broadcasted V2V Reckless Vehicle Beacon"
                )
            }

            lower.contains("learner") || lower.contains("learning") -> {
                ParsedVoiceIntent(
                    rawTranscript = rawText,
                    detectedAction = VoiceCommandAction.BROADCAST_LEARNER_V2V,
                    cleanSummary = "Toggled Learner (L) V2V Mode"
                )
            }

            lower.contains("breaker") || lower.contains("bump") -> {
                ParsedVoiceIntent(
                    rawTranscript = rawText,
                    detectedAction = VoiceCommandAction.REPORT_ROAD_HAZARD,
                    hazardType = "UNMARKED_SPEED_BREAKER",
                    severity = "CRITICAL",
                    cleanSummary = "Voice-Tagged: Unmarked Speed Breaker ($rawText)"
                )
            }

            lower.contains("diversion") || lower.contains("construction") ||
                lower.contains("water") || lower.contains("fog") || lower.contains("paani") -> {
                ParsedVoiceIntent(
                    rawTranscript = rawText,
                    detectedAction = VoiceCommandAction.REPORT_ROAD_HAZARD,
                    hazardType = "LANE_DIVERSION",
                    severity = "HIGH",
                    cleanSummary = "Voice-Tagged: Caution Zone ($rawText)"
                )
            }

            else -> {
                // Default road anomaly voice tag (pothole / khadda / debris)
                val isPothole = lower.contains("pothole") || lower.contains("khadda") ||
                    lower.contains("crater") || lower.isNotEmpty()
                ParsedVoiceIntent(
                    rawTranscript = rawText,
                    detectedAction = VoiceCommandAction.REPORT_ROAD_HAZARD,
                    hazardType = if (isPothole) "SEVERE_POTHOLE" else "ROAD_DEBRIS",
                    severity = "CRITICAL",
                    cleanSummary = "Voice-Tagged: Severe Pothole ($rawText)"
                )
            }
        }
    }

    private fun playAcousticChimeForPriority(priority: AudioPriorityTier) {
        try {
            val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
            when (priority) {
                AudioPriorityTier.P1_CRITICAL_OVERRIDE -> {
                    toneGen.startTone(ToneGenerator.TONE_CDMA_HIGH_L, 260)
                }
                AudioPriorityTier.P2_ROAD_HAZARD -> {
                    toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 200)
                }
                else -> {
                    toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 130)
                }
            }
            mainHandler.postDelayed({ toneGen.release() }, 350L)
        } catch (_: Exception) {
        }
    }

    private fun requestAudioDucking() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .build()
                audioFocusRequest = req
                audioManager.requestAudioFocus(req)
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseAudioDucking() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            }
        } catch (_: Exception) {
        }
    }

    fun shutdown() {
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
                tts?.stop()
                tts?.shutdown()
            } catch (_: Exception) {
            }
        }
    }
}
