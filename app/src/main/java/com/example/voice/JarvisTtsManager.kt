package com.example.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.AssistantLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

class JarvisTtsManager(context: Context) : TextToSpeech.OnInitListener {

    companion object {
        private const val TAG = "JarvisTtsManager"
        private val DEVANAGARI_REGEX = Regex("[\\u0900-\\u097F]")
    }

    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var isReady = false
    private var activeLanguage: AssistantLanguage = AssistantLanguage.ENGLISH

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isReady = true
            tts?.setPitch(0.98f)
            tts?.setSpeechRate(1.03f)
            applyLocale(activeLanguage)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    _isSpeaking.value = false
                }
            })
        } else {
            Log.w(TAG, "TextToSpeech init failed with status=$status")
        }
    }

    fun setLanguage(language: AssistantLanguage) {
        activeLanguage = language
        if (isReady) {
            applyLocale(language)
        }
    }

    fun speak(text: String, preferredLanguage: AssistantLanguage = activeLanguage) {
        if (!isReady || text.isBlank()) return
        val cleanText = text
            .replace("**", "")
            .replace("`", "")
            .replace("#", "")
            .trim()
        if (cleanText.isEmpty()) return

        val detectedHindi = DEVANAGARI_REGEX.containsMatchIn(cleanText)
        val localeToUse = if (detectedHindi || preferredLanguage == AssistantLanguage.HINDI) {
            AssistantLanguage.HINDI
        } else {
            AssistantLanguage.ENGLISH
        }
        applyLocale(localeToUse)

        val utteranceId = UUID.randomUUID().toString()
        val params = Bundle()
        _isSpeaking.value = true
        tts?.speak(cleanText.take(1200), TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    fun stop() {
        tts?.stop()
        _isSpeaking.value = false
    }

    fun release() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        isReady = false
        _isSpeaking.value = false
    }

    private fun applyLocale(language: AssistantLanguage) {
        val targetLocale = when (language) {
            AssistantLanguage.HINDI -> Locale("hi", "IN")
            AssistantLanguage.ENGLISH -> Locale("en", "IN")
        }
        val res = tts?.setLanguage(targetLocale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(if (language == AssistantLanguage.HINDI) Locale("hi") else Locale.US)
        }
    }
}
