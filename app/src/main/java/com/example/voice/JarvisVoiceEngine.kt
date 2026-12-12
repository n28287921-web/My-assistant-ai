package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.AssistantLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class JarvisVoiceEngine(
    private val context: Context,
    private val onCommandRecognized: (String) -> Unit,
    private val onWakeWordDetected: () -> Unit,
    private val onEngineError: (String) -> Unit
) {
    companion object {
        private const val TAG = "JarvisVoiceEngine"
        private val WAKE_PREFIXES = listOf(
            "hey jarvis",
            "ok jarvis",
            "hi jarvis",
            "jarvis",
            "हे जार्विस",
            "जार्विस"
        )
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null

    private var wakeStandbyEnabled = false
    private var awaitingPostWakeCommand = false
    private var isPausedForTts = false
    private var activeLanguage = AssistantLanguage.ENGLISH

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isWakeStandbyActive = MutableStateFlow(false)
    val isWakeStandbyActive: StateFlow<Boolean> = _isWakeStandbyActive.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _voiceRmsDb = MutableStateFlow(0f)
    val voiceRmsDb: StateFlow<Float> = _voiceRmsDb.asStateFlow()

    fun isRecognitionAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun setLanguage(language: AssistantLanguage) {
        activeLanguage = language
    }

    fun setPausedForTts(paused: Boolean) {
        isPausedForTts = paused
        mainHandler.post {
            if (paused) {
                stopRecognizerInternal()
            } else if (wakeStandbyEnabled && !_isListening.value) {
                scheduleRestart(300L)
            }
        }
    }

    fun setWakeStandby(enabled: Boolean) {
        wakeStandbyEnabled = enabled
        _isWakeStandbyActive.value = enabled
        mainHandler.post {
            if (enabled) {
                if (!hasRecordAudioPermission()) {
                    wakeStandbyEnabled = false
                    _isWakeStandbyActive.value = false
                    onEngineError("Microphone permission is required for Hey JARVIS voice control.")
                    return@post
                }
                if (!isPausedForTts) {
                    startListeningInternal()
                }
            } else {
                awaitingPostWakeCommand = false
                mainHandler.removeCallbacksAndMessages(null)
                stopRecognizerInternal()
            }
        }
    }

    fun startManualCommandListening() {
        mainHandler.post {
            if (!hasRecordAudioPermission()) {
                onEngineError("Please grant Microphone permission to speak with Jarvis.")
                return@post
            }
            if (!isRecognitionAvailable()) {
                onEngineError("Speech recognition service is unavailable on this device.")
                return@post
            }
            awaitingPostWakeCommand = true
            _partialTranscript.value = ""
            startListeningInternal()
        }
    }

    fun stopAll() {
        wakeStandbyEnabled = false
        awaitingPostWakeCommand = false
        _isWakeStandbyActive.value = false
        mainHandler.post {
            mainHandler.removeCallbacksAndMessages(null)
            stopRecognizerInternal()
            _partialTranscript.value = ""
            _voiceRmsDb.value = 0f
        }
    }

    fun release() {
        stopAll()
        mainHandler.post {
            speechRecognizer?.destroy()
            speechRecognizer = null
        }
    }

    private fun startListeningInternal() {
        if (!hasRecordAudioPermission() || !isRecognitionAvailable()) {
            _isListening.value = false
            return
        }
        try {
            if (speechRecognizer == null) {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                    setRecognitionListener(listener)
                }
            } else {
                speechRecognizer?.cancel()
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeLanguage.speechLocaleTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, activeLanguage.speechLocaleTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            speechRecognizer?.startListening(intent)
            _isListening.value = true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start SpeechRecognizer", e)
            _isListening.value = false
            onEngineError("Voice engine failed to start: ${e.localizedMessage}")
        }
    }

    private fun stopRecognizerInternal() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        } catch (_: Exception) {
        }
        _isListening.value = false
        _voiceRmsDb.value = 0f
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (wakeStandbyEnabled && !isPausedForTts) {
                startListeningInternal()
            }
        }, delayMs)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _isListening.value = true
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            _voiceRmsDb.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            _isListening.value = false
            _voiceRmsDb.value = 0f
        }

        override fun onError(error: Int) {
            _isListening.value = false
            _voiceRmsDb.value = 0f
            val shouldRestart = wakeStandbyEnabled && !isPausedForTts && (
                error == SpeechRecognizer.ERROR_NO_MATCH ||
                    error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                    error == SpeechRecognizer.ERROR_CLIENT
                )
            if (shouldRestart) {
                scheduleRestart(380L)
            } else if (!wakeStandbyEnabled && awaitingPostWakeCommand) {
                awaitingPostWakeCommand = false
                if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    onEngineError(describeSpeechError(error))
                }
            }
        }

        override fun onResults(results: Bundle?) {
            _isListening.value = false
            _voiceRmsDb.value = 0f
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val transcript = matches.firstOrNull()?.trim().orEmpty()
            _partialTranscript.value = ""

            if (transcript.isNotEmpty()) {
                handleTranscript(transcript)
            } else if (wakeStandbyEnabled && !isPausedForTts) {
                scheduleRestart(300L)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty()) {
                _partialTranscript.value = partial
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun handleTranscript(transcript: String) {
        val lower = transcript.lowercase()
        val matchedPrefix = WAKE_PREFIXES.firstOrNull { lower.contains(it) }

        if (awaitingPostWakeCommand) {
            awaitingPostWakeCommand = false
            val stripped = stripWakePrefix(transcript)
            if (stripped.isNotEmpty()) {
                onCommandRecognized(stripped)
            }
            if (wakeStandbyEnabled && !isPausedForTts) {
                scheduleRestart(450L)
            }
            return
        }

        if (matchedPrefix != null) {
            val commandAfterWake = stripWakePrefix(transcript)
            if (commandAfterWake.isNotEmpty()) {
                onWakeWordDetected()
                onCommandRecognized(commandAfterWake)
                if (wakeStandbyEnabled && !isPausedForTts) {
                    scheduleRestart(500L)
                }
            } else {
                // User only said "Hey JARVIS", stay active for the actual command
                awaitingPostWakeCommand = true
                onWakeWordDetected()
                scheduleRestart(180L)
            }
        } else if (wakeStandbyEnabled && !isPausedForTts) {
            scheduleRestart(320L)
        }
    }

    private fun stripWakePrefix(input: String): String {
        var result = input.trim()
        val lower = result.lowercase()
        for (prefix in WAKE_PREFIXES) {
            val idx = lower.indexOf(prefix)
            if (idx >= 0) {
                result = result.removeRange(idx, idx + prefix.length)
                    .trimStart(',', '.', ' ', ':', '-')
                    .trim()
                break
            }
        }
        return result
    }

    private fun describeSpeechError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice recognition network timeout"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
        else -> "Could not recognize speech (code $code)"
    }
}
