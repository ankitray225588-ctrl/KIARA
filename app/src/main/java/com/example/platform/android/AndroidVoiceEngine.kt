package com.example.platform.android

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.core.contracts.VoiceSpeechPort
import com.example.core.model.LanguageMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import kotlin.math.sin

private const val TAG = "AndroidVoiceEngine"

class AndroidVoiceEngine(context: Context) : VoiceSpeechPort {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _isListening = MutableStateFlow(false)
    override val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    override val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    override val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    override val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _ttsReady = MutableStateFlow(false)
    override val ttsReady: StateFlow<Boolean> = _ttsReady.asStateFlow()

    override val speechRecognitionAvailable: Boolean =
        SpeechRecognizer.isRecognitionAvailable(appContext)

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var speakingWaveJob: Job? = null
    private var pendingOnDone: (() -> Unit)? = null

    init {
        initTts()
    }

    private fun initTts() {
        try {
            textToSpeech = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    _ttsReady.value = true
                    configureTtsListener()
                } else {
                    Log.w(TAG, "TextToSpeech init failed with status=$status")
                    _ttsReady.value = false
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "TextToSpeech init exception", e)
        }
    }

    private fun configureTtsListener() {
        textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post {
                    _isSpeaking.value = true
                    startSpeakingWaveform()
                }
            }

            override fun onDone(utteranceId: String?) {
                mainHandler.post {
                    stopSpeakingWaveform()
                    _isSpeaking.value = false
                    pendingOnDone?.invoke()
                    pendingOnDone = null
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    stopSpeakingWaveform()
                    _isSpeaking.value = false
                    pendingOnDone?.invoke()
                    pendingOnDone = null
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post {
                    stopSpeakingWaveform()
                    _isSpeaking.value = false
                    pendingOnDone?.invoke()
                    pendingOnDone = null
                }
            }
        })
    }

    private fun selectFemaleVoiceForLocale(tts: TextToSpeech, targetLocale: Locale) {
        try {
            tts.language = targetLocale
            val voices = tts.voices ?: return
            val femaleKeywords = listOf("female", "sfg", "iod", "iom", "hie", "network", "neural", "natural")
            val matchingLocaleVoices = voices.filter {
                it.locale.language.equals(targetLocale.language, ignoreCase = true)
            }
            val preferred = matchingLocaleVoices.firstOrNull { voice ->
                val lower = voice.name.lowercase()
                femaleKeywords.any { lower.contains(it) } && !lower.contains("male")
            } ?: matchingLocaleVoices.firstOrNull()

            if (preferred != null) {
                tts.voice = preferred
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to select custom female voice; using default locale", e)
        }
    }

    override fun startListening(
        languageMode: LanguageMode,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        mainHandler.post {
            if (!speechRecognitionAvailable) {
                onError("Speech recognition service is not available on this device.")
                return@post
            }

            stopSpeaking()
            _partialTranscript.value = ""
            _audioLevel.value = 0.1f

            try {
                speechRecognizer?.destroy()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
                speechRecognizer = recognizer

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                    }

                    override fun onBeginningOfSpeech() {
                        _isListening.value = true
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        // Normalize typical speech RMS (-2..10 dB) smoothly into 0..1
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                        _audioLevel.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _isListening.value = false
                        _audioLevel.value = 0f
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        _audioLevel.value = 0f
                        val message = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Please try speaking again."
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap the mic to try again."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                "Speech recognition network unavailable."
                            else -> "Voice recognition interrupted (code $error)."
                        }
                        onError(message)
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        _audioLevel.value = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val best = matches?.firstOrNull()?.trim().orEmpty()
                        _partialTranscript.value = ""
                        if (best.isNotEmpty()) {
                            onResult(best)
                        } else {
                            onError("Didn't hear anything clear. Please try again.")
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        if (partial.isNotBlank()) {
                            _partialTranscript.value = partial
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageMode.speechLocaleTag)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                }

                _isListening.value = true
                recognizer.startListening(intent)
            } catch (e: Exception) {
                _isListening.value = false
                _audioLevel.value = 0f
                Log.e(TAG, "Failed to start SpeechRecognizer", e)
                onError(e.localizedMessage ?: "Failed to start voice input.")
            }
        }
    }

    override fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
            }
            _isListening.value = false
            _audioLevel.value = 0f
        }
    }

    override fun speak(
        text: String,
        languageTag: String,
        pitch: Float,
        rate: Float,
        onDone: () -> Unit
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            onDone()
            return
        }

        mainHandler.post {
            val tts = textToSpeech
            if (tts == null || !_ttsReady.value) {
                onDone()
                return@post
            }

            pendingOnDone = onDone
            val hasDevanagari = clean.any { it in '\u0900'..'\u097F' }
            val locale = if (languageTag == "hi" || hasDevanagari) {
                Locale("hi", "IN")
            } else {
                Locale("en", "IN")
            }
            selectFemaleVoiceForLocale(tts, locale)
            tts.setPitch(pitch.coerceIn(0.7f, 1.4f))
            tts.setSpeechRate(rate.coerceIn(0.6f, 1.5f))

            val utteranceId = UUID.randomUUID().toString()
            tts.speak(clean, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }
    }

    override fun stopSpeaking() {
        mainHandler.post {
            stopSpeakingWaveform()
            try {
                textToSpeech?.stop()
            } catch (_: Exception) {
            }
            _isSpeaking.value = false
            pendingOnDone = null
        }
    }

    private fun startSpeakingWaveform() {
        speakingWaveJob?.cancel()
        speakingWaveJob = scope.launch {
            var phase = 0f
            while (isActive) {
                val level = (0.45f + 0.35f * sin(phase) + 0.15f * sin(phase * 2.3f))
                    .coerceIn(0.15f, 0.95f)
                _audioLevel.value = level
                phase += 0.38f
                delay(45L)
            }
        }
    }

    private fun stopSpeakingWaveform() {
        speakingWaveJob?.cancel()
        speakingWaveJob = null
        if (!_isListening.value) {
            _audioLevel.value = 0f
        }
    }

    override fun release() {
        mainHandler.post {
            stopSpeakingWaveform()
            try {
                speechRecognizer?.destroy()
                speechRecognizer = null
            } catch (_: Exception) {
            }
            try {
                textToSpeech?.stop()
                textToSpeech?.shutdown()
                textToSpeech = null
            } catch (_: Exception) {
            }
            scope.cancel()
        }
    }
}
