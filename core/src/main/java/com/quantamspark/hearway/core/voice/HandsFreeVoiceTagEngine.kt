package com.quantamspark.hearway.core.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class VoiceCommandActionType {
    CONFIRM_NEAREST_HAZARD,
    DISMISS_ACTIVE_ALERT,
    REPORT_SEVERE_POTHOLE,
    REPORT_SPEED_BREAKER,
    REPORT_LANE_DIVERSION,
    REPORT_ROAD_DEBRIS,
    BROADCAST_V2V_RECKLESS,
    BROADCAST_V2V_LEARNER,
    BROADCAST_V2V_SWERVING,
    UNRECOGNIZED
}

data class ParsedDrivingVoiceIntent(
    val action: VoiceCommandActionType,
    val rawTranscript: String,
    val inferredHazardType: String = "SEVERE_POTHOLE",
    val inferredSeverity: String = "CRITICAL",
    val cleanSummaryNote: String = ""
)

class HandsFreeVoiceTagEngine(context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _lastTranscript = MutableStateFlow("")
    val lastTranscript: StateFlow<String> = _lastTranscript.asStateFlow()

    private val _parsedIntentEvents = MutableSharedFlow<ParsedDrivingVoiceIntent>(extraBufferCapacity = 4)
    val parsedIntentEvents: SharedFlow<ParsedDrivingVoiceIntent> = _parsedIntentEvents.asSharedFlow()

    /**
     * Starts Push-to-Talk listening via Android's built-in SpeechRecognizer on the main thread.
     */
    fun startPushToTalkListening() {
        mainHandler.post {
            try {
                if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                    _lastTranscript.value = "Speech service unavailable • Use quick voice chips"
                    _isListening.value = false
                    return@post
                }

                if (speechRecognizer == null) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                        setRecognitionListener(createRecognitionListener())
                    }
                }

                val recognizerIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                }

                _isListening.value = true
                _lastTranscript.value = "Listening for highway command..."
                speechRecognizer?.startListening(recognizerIntent)
            } catch (_: Exception) {
                _isListening.value = false
                _lastTranscript.value = "Mic permission required or busy • Tap quick phrase below"
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
                // Ignore
            } finally {
                _isListening.value = false
            }
        }
    }

    /**
     * Allows testing the exact same NLU intent pipeline in a noisy evaluation room
     * or when testing without speaking out loud.
     */
    fun processTranscriptDirectly(spokenPhrase: String) {
        _lastTranscript.value = "\"$spokenPhrase\""
        val parsed = classifyHighwaySpeechIntent(spokenPhrase)
        _parsedIntentEvents.tryEmit(parsed)
    }

    private fun createRecognitionListener(): RecognitionListener {
        return object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _isListening.value = true
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                _isListening.value = false
            }

            override fun onError(error: Int) {
                _isListening.value = false
            }

            override fun onResults(results: Bundle?) {
                _isListening.value = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val topPhrase = matches?.firstOrNull()?.trim().orEmpty()
                if (topPhrase.isNotEmpty()) {
                    processTranscriptDirectly(topPhrase)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    _lastTranscript.value = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        }
    }

    /**
     * Offline Indian Highway Intent Classifier:
     * Understands English + Hinglish terms for road hazards, verification, and V2V alerts.
     */
    fun classifyHighwaySpeechIntent(spokenText: String): ParsedDrivingVoiceIntent {
        val lower = spokenText.lowercase(Locale.ROOT).trim()

        return when {
            // Confirmations: "confirm", "haan", "yes", "theek hai", "verified", "+1", "sahi hai"
            lower.contains("confirm") || lower.contains("haan") || lower.contains("yes") ||
            lower.contains("theek") || lower.contains("sahi") || lower.contains("verified") ||
            lower.contains("+1") || lower.contains("plus one") -> {
                ParsedDrivingVoiceIntent(
                    action = VoiceCommandActionType.CONFIRM_NEAREST_HAZARD,
                    rawTranscript = spokenText,
                    cleanSummaryNote = "Voice-confirmed by driver (+1)"
                )
            }

            // Dismissals: "dismiss", "cancel", "hatao", "ignore", "clear", "false"
            lower.contains("dismiss") || lower.contains("cancel") || lower.contains("hatao") ||
            lower.contains("ignore") || lower.contains("clear") || lower.contains("false") -> {
                ParsedDrivingVoiceIntent(
                    action = VoiceCommandActionType.DISMISS_ACTIVE_ALERT,
                    rawTranscript = spokenText,
                    cleanSummaryNote = "Dismissed by driver"
                )
            }

            // Severe Pothole: "pothole", "khadda", "gaddha", "crater", "hole", "deep ditch"
            lower.contains("pothole") || lower.contains("khadda") || lower.contains("gaddha") ||
            lower.contains("crater") || lower.contains("hole") || lower.contains("ditch") -> {
                ParsedDrivingVoiceIntent(
                    action = VoiceCommandActionType.REPORT_SEVERE_POTHOLE,
                    rawTranscript = spokenText,
                    inferredHazardType = "SEVERE_POTHOLE",
                    inferredSeverity = "CRITICAL",
                    cleanSummaryNote = "Severe Pothole reported via Voice ($spokenText)"
                )
            }

            // Speed Breaker: "breaker", "speed bump", "hump", "unmarked breaker"
            lower.contains("breaker") || lower.contains("bump") || lower.contains("hump") -> {
                ParsedDrivingVoiceIntent(
                    action = VoiceCommandActionType.REPORT_SPEED_BREAKER,
                    rawTranscript = spokenText,
                    inferredHazardType = "UNMARKED_SPEED_BREAKER",
                    inferredSeverity = "HIGH",
                    cleanSummaryNote = "Unmarked Speed Breaker reported via Voice ($spokenText)"
                )
            }

            // Lane Diversion: "diversion", "construction", "blocked", "barricade", "kaam chalu", "detour"
            lower.contains("diversion") || lower.contains("construction") || lower.contains("blocked") ||
            lower.contains("barricade") || lower.contains("kaam") || lower.contains("detour") -> {
                ParsedDrivingVoiceIntent(
                    action = VoiceCommandActionType.REPORT_LANE_DIVERSION,
                    rawTranscript = spokenText,
                    inferredHazardType = "LANE_DIVERSION",
                    inferredSeverity = "CRITICAL",
                    cleanSummaryNote = "Lane Diversion reported via Voice ($spokenText)"
                )
            }

            // Road Debris: "debris", "object", "stone", "patthar", "kachra", "spill", "tyre", "tire"
            lower.contains("debris") || lower.contains("stone") || lower.contains("patthar") ||
            lower.contains("object") || lower.contains("tyre") || lower.contains("tire") ||
            lower.contains("kachra") -> {
                ParsedDrivingVoiceIntent(
                    action = VoiceCommandActionType.REPORT_ROAD_DEBRIS,
                    rawTranscript = spokenText,
                    inferredHazardType = "ROAD_DEBRIS",
                    inferredSeverity = "HIGH",
                    cleanSummaryNote = "Road Debris reported via Voice ($spokenText)"
                )
            }

            // V2V Reckless: "reckless", "rash", "overspeeding", "dangerous driver", "cut mara"
            lower.contains("reckless") || lower.contains("rash") || lower.contains("speeding") ||
            lower.contains("dangerous") || lower.contains("cut") -> {
                ParsedDrivingVoiceIntent(
                    action = VoiceCommandActionType.BROADCAST_V2V_RECKLESS,
                    rawTranscript = spokenText,
                    cleanSummaryNote = "Reckless Vehicle broadcast via Voice"
                )
            }

            // V2V Learner: "learner", "student", "slow car", "beginner", "l plate"
            lower.contains("learner") || lower.contains("student") || lower.contains("beginner") ||
            lower.contains("slow") || lower.contains("l plate") -> {
                ParsedDrivingVoiceIntent(
                    action = VoiceCommandActionType.BROADCAST_V2V_LEARNER,
                    rawTranscript = spokenText,
                    cleanSummaryNote = "Learner Vehicle advisory broadcast via Voice"
                )
            }

            // V2V Swerving: "swerve", "swerving", "zig zag", "drifting", "brake check"
            lower.contains("swerve") || lower.contains("swerving") || lower.contains("zig") ||
            lower.contains("drift") || lower.contains("brake check") -> {
                ParsedDrivingVoiceIntent(
                    action = VoiceCommandActionType.BROADCAST_V2V_SWERVING,
                    rawTranscript = spokenText,
                    cleanSummaryNote = "Swerving / Ghost-Braking advisory broadcast via Voice"
                )
            }

            else -> {
                ParsedDrivingVoiceIntent(
                    action = VoiceCommandActionType.UNRECOGNIZED,
                    rawTranscript = spokenText,
                    cleanSummaryNote = "Unrecognized voice command: $spokenText"
                )
            }
        }
    }

    fun shutdown() {
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
                speechRecognizer = null
            } catch (_: Exception) {
                // Ignore
            }
        }
    }
}
