package com.quantamspark.hearway.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

class VoiceAlertManager(context: Context) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var tts: TextToSpeech? = null
    @Volatile private var isReady = false

    // Holds alerts requested before the TTS engine finishes binding
    private val pendingSpeechQueue = ConcurrentLinkedQueue<String>()
    private val lastSpokenTimestampMap = ConcurrentHashMap<String, Long>()

    private val focusRequest: AudioFocusRequest? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAcceptsDelayedFocusGain(true)
            .setOnAudioFocusChangeListener { }
            .build()
    } else null

    init {
        tts = TextToSpeech(appContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )

            val inLocale = Locale("en", "IN")
            val result = engine.setLanguage(inLocale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }

            engine.setPitch(1.0f)
            engine.setSpeechRate(1.02f)

            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    abandonAudioFocus()
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    abandonAudioFocus()
                }
            })

            isReady = true
            // Flush any speech alerts triggered while TTS was still initializing
            while (pendingSpeechQueue.isNotEmpty()) {
                val nextText = pendingSpeechQueue.poll() ?: break
                executeSpeakInternal(nextText, flush = false)
            }
        } else {
            Log.e("VoiceAlertManager", "TTS Initialization failed with status: $status")
        }
    }

    /**
     * Speaks a road hazard alert. Set forceImmediate = true when the user taps a "Speak" or "Test" UI button
     * so the 25-second cooldown is bypassed for manual testing.
     */
    fun speakHazardAlert(
        hazardId: String,
        hazardType: String,
        distanceMeters: Int,
        speedKmh: Int = 0,
        forceImmediate: Boolean = false,
        isCritical: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        val lastSpoken = lastSpokenTimestampMap[hazardId] ?: 0L
        if (!forceImmediate && !isCritical && (now - lastSpoken) < COOLDOWN_MILLIS) {
            return
        }
        lastSpokenTimestampMap[hazardId] = now

        val cleanType = hazardType.replace("_", " ").lowercase(Locale.getDefault())
        val message = if (isCritical || distanceMeters <= 95) {
            "Critical warning! $cleanType $distanceMeters meters ahead. Brake now."
        } else {
            "Caution. $cleanType $distanceMeters meters ahead. Current speed $speedKmh kilometers per hour."
        }

        speakRawText(message, flush = forceImmediate || isCritical)
    }

    fun speakRawText(message: String, flush: Boolean = true) {
        if (!isReady) {
            pendingSpeechQueue.offer(message)
            return
        }
        executeSpeakInternal(message, flush)
    }

    private fun executeSpeakInternal(message: String, flush: Boolean) {
        requestAudioFocus()
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        val queueMode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        tts?.speak(message, queueMode, params, "HW_UTT_${System.currentTimeMillis()}")
    }

    private fun requestAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
            audioManager.requestAudioFocus(focusRequest)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                null,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            )
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
            audioManager.abandonAudioFocusRequest(focusRequest)
        }
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
    }

    companion object {
        private const val COOLDOWN_MILLIS = 25_000L
    }
}
