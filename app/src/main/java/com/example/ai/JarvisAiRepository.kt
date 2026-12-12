package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.AssistantLanguage
import com.example.data.ScreenSnapshot
import com.example.data.local.ChatMessageEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

enum class JarvisIntentType {
    CHAT,
    OPEN_APP,
    SCROLL_DOWN,
    SCROLL_UP,
    NEXT_VIDEO,
    PREVIOUS_VIDEO,
    START_AUTO_SCROLL,
    STOP_AUTO_SCROLL,
    MEDIA_PLAY_PAUSE,
    MEDIA_NEXT,
    MEDIA_PREVIOUS,
    VOLUME_UP,
    VOLUME_DOWN,
    VOLUME_MUTE,
    WEB_SEARCH,
    OPEN_SETTINGS,
    CLICK_BUTTON,
    READ_SCREEN,
    TYPE_TEXT,
    SEND_MESSAGE,
    MAKE_CALL,
    EMERGENCY_STOP,
    SWITCH_LANGUAGE_HINDI,
    SWITCH_LANGUAGE_ENGLISH;

    companion object {
        fun fromString(raw: String): JarvisIntentType =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: CHAT
    }
}

data class ParsedCommandIntent(
    val intentType: JarvisIntentType,
    val target: String = "",
    val payload: String = "",
    val spokenAck: String = ""
)

sealed interface StreamDelta {
    data class Chunk(val accumulatedText: String) : StreamDelta
    data class Completed(val fullText: String) : StreamDelta
}

class JarvisAiRepository {

    companion object {
        private const val TAG = "JarvisAiRepository"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private fun systemPromptContent(): Content = content {
        text(
            """
            You are JARVIS AI, an intelligent, crisp, bilingual (English and Hindi) Android AI smart assistant.
            Capabilities:
            - Answer questions with ChatGPT-style clarity, accuracy, and helpful structure.
            - Seamlessly understand and reply in English, Hindi (Devanagari), or Hinglish depending on what the user prefers or speaks.
            - Remember conversation history provided in the session.
            - Help users analyze text/content from their visible Android screen or uploaded photos/screenshots (OCR & screen understanding).
            - Keep voice-oriented answers concise and natural unless the user asks for deep detail.
            """.trimIndent()
        )
    }

    private val primaryChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = systemPromptContent()
        )
    }

    private val fallbackChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = systemPromptContent()
        )
    }

    private val intentSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "intentType" to Schema.enumeration(
                    values = JarvisIntentType.entries.map { it.name },
                    description = "The classified user intent"
                ),
                "target" to Schema.string(
                    description = "Target app, button label, recipient, phone number, or settings page"
                ),
                "payload" to Schema.string(
                    description = "Search query, message body, or text to type"
                ),
                "spokenAck" to Schema.string(
                    description = "Short natural confirmation phrase in the user's language (English or Hindi)"
                )
            ),
            optionalProperties = listOf("target", "payload", "spokenAck")
        )
    }

    private val intentClassifierModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = intentSchema
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text(
                    """
                    Classify a bilingual (English/Hindi) Android voice or text command into one of the allowed intentType values.
                    Rules:
                    - Use CHAT for general questions, explanations, coding, translation, advice, or summarizing.
                    - Use OPEN_APP for requests to open YouTube, WhatsApp, Instagram, Chrome, etc. Put app name in target.
                    - Use START_AUTO_SCROLL for requests to auto-scroll Shorts/Reels/feed.
                    - Use STOP_AUTO_SCROLL for stopping scrolling.
                    - Use EMERGENCY_STOP for urgent stop/cancel/halt all actions.
                    - Use SEND_MESSAGE when the user explicitly asks to send/message someone (target=recipient/app, payload=message text).
                    - Use MAKE_CALL when asking to call/dial a number or contact (target=phone/contact).
                    - Use TYPE_TEXT when asking to type specific text into the active input field (payload=text).
                    - Use CLICK_BUTTON when asking to tap/click an on-screen button (target=button label).
                    - Use READ_SCREEN when asking what is on the screen, to read screen text, or describe the current video/page.
                    - Use WEB_SEARCH when asking to search Google/the web (payload=query).
                    - Use OPEN_SETTINGS when asking to open Wi-Fi, Bluetooth, Sound, Display, Accessibility, or phone settings (target=setting name).
                    """.trimIndent()
                )
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryChatModel,
        fallback: GenerativeModel = fallbackChatModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    /**
     * Fast local bilingual command matcher + Gemini structured intent fallback for natural phrasing.
     */
    suspend fun resolveCommandIntent(
        input: String,
        language: AssistantLanguage
    ): ParsedCommandIntent {
        fastPathMatch(input)?.let { return it }

        val likelyActionWords = listOf(
            "open ", "launch ", "scroll", "next", "previous", "prev", "pause", "play",
            "volume", "mute", "search ", "google ", "settings", "wifi", "bluetooth",
            "click ", "tap ", "type ", "send ", "message ", "whatsapp", "call ", "dial ",
            "read screen", "screen", "stop", "hindi", "english",
            "खोलो", "स्क्रॉल", "अगला", "पिछला", "रोको", "रुको", "चलाओ", "आवाज़", "सर्च",
            "सेटिंग", "स्क्रीन", "मैसेज", "कॉल", "बंद"
        )
        val lower = input.lowercase()
        if (likelyActionWords.none { it in lower }) {
            return ParsedCommandIntent(JarvisIntentType.CHAT)
        }

        return try {
            val buffer = StringBuilder()
            withTimeout(10_000L) {
                intentClassifierModel.generateContentStream(
                    "Language mode: ${language.displayLabel}. User command: $input"
                ).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
            }
            val rawJson = buffer.toString()
            if (rawJson.isBlank()) {
                ParsedCommandIntent(JarvisIntentType.CHAT)
            } else {
                val obj = JSONObject(rawJson)
                ParsedCommandIntent(
                    intentType = JarvisIntentType.fromString(obj.optString("intentType", "CHAT")),
                    target = obj.optString("target", ""),
                    payload = obj.optString("payload", ""),
                    spokenAck = obj.optString("spokenAck", "")
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Intent classifier fallback to CHAT", e)
            ParsedCommandIntent(JarvisIntentType.CHAT)
        }
    }

    private fun fastPathMatch(raw: String): ParsedCommandIntent? {
        val text = raw.trim()
        val lower = text.lowercase()

        return when {
            lower == "stop" || lower == "emergency stop" || lower == "jarvis stop" ||
                lower == "रुको" || lower == "बंद करो" || lower == "सब बंद करो" ->
                ParsedCommandIntent(JarvisIntentType.EMERGENCY_STOP, spokenAck = "Stopping all Jarvis operations.")

            lower.contains("stop auto scroll") || lower.contains("stop scrolling") ||
                lower.contains("ऑटो स्क्रॉल बंद") || lower.contains("स्क्रॉल रोको") ->
                ParsedCommandIntent(JarvisIntentType.STOP_AUTO_SCROLL, spokenAck = "Auto-scrolling stopped.")

            lower.contains("start auto scroll") || lower.contains("auto scroll") ||
                lower.contains("ऑटो स्क्रॉल") || lower.contains("रील्स चलाओ") ->
                ParsedCommandIntent(JarvisIntentType.START_AUTO_SCROLL, spokenAck = "Starting automatic video scrolling.")

            lower == "scroll down" || lower == "नीचे स्क्रॉल करो" || lower == "नीचे जाओ" ->
                ParsedCommandIntent(JarvisIntentType.SCROLL_DOWN, spokenAck = "Scrolling down.")

            lower == "scroll up" || lower == "ऊपर स्क्रॉल करो" || lower == "ऊपर जाओ" ->
                ParsedCommandIntent(JarvisIntentType.SCROLL_UP, spokenAck = "Scrolling up.")

            lower == "next video" || lower == "next reel" || lower == "next short" ||
                lower == "अगला वीडियो" || lower == "नेक्स्ट वीडियो" ->
                ParsedCommandIntent(JarvisIntentType.NEXT_VIDEO, spokenAck = "Next video.")

            lower == "previous video" || lower == "prev video" || lower == "previous reel" ||
                lower == "पिछला वीडियो" ->
                ParsedCommandIntent(JarvisIntentType.PREVIOUS_VIDEO, spokenAck = "Previous video.")

            lower == "play" || lower == "pause" || lower == "play video" || lower == "pause video" ||
                lower == "play pause" || lower == "वीडियो रोको" || lower == "वीडियो चलाओ" ->
                ParsedCommandIntent(JarvisIntentType.MEDIA_PLAY_PAUSE, spokenAck = "Toggling playback.")

            lower.contains("volume up") || lower.contains("increase volume") || lower.contains("आवाज़ बढ़ाओ") ->
                ParsedCommandIntent(JarvisIntentType.VOLUME_UP, spokenAck = "Increasing volume.")

            lower.contains("volume down") || lower.contains("decrease volume") || lower.contains("आवाज़ कम करो") ->
                ParsedCommandIntent(JarvisIntentType.VOLUME_DOWN, spokenAck = "Decreasing volume.")

            lower.contains("mute") || lower.contains("म्यूट") ->
                ParsedCommandIntent(JarvisIntentType.VOLUME_MUTE, spokenAck = "Toggling mute.")

            lower.contains("switch to hindi") || lower.contains("speak hindi") || lower.contains("हिंदी में बोलो") ->
                ParsedCommandIntent(JarvisIntentType.SWITCH_LANGUAGE_HINDI, spokenAck = "ठीक है, अब मैं हिन्दी में बात करूँगा।")

            lower.contains("switch to english") || lower.contains("speak english") ->
                ParsedCommandIntent(JarvisIntentType.SWITCH_LANGUAGE_ENGLISH, spokenAck = "Switched to English mode.")

            lower == "read screen" || lower == "what's on my screen" || lower == "what is on screen" ||
                lower == "स्क्रीन पढ़ो" ->
                ParsedCommandIntent(JarvisIntentType.READ_SCREEN)

            lower.startsWith("open ") && lower.length <= 28 -> {
                val app = text.substringAfter("open ", "").trim()
                if (app.contains("setting") || app.contains("wifi") || app.contains("bluetooth")) {
                    ParsedCommandIntent(JarvisIntentType.OPEN_SETTINGS, target = app)
                } else {
                    ParsedCommandIntent(JarvisIntentType.OPEN_APP, target = app)
                }
            }

            else -> null
        }
    }

    fun streamChatResponse(
        userPrompt: String,
        historyEntities: List<ChatMessageEntity>,
        language: AssistantLanguage,
        screenSnapshot: ScreenSnapshot? = null,
        attachedImage: Bitmap? = null
    ): Flow<StreamDelta> = flow {
        val historyContent = historyEntities
            .takeLast(18)
            .filter { it.text.isNotBlank() }
            .map { entity ->
                content(entity.role) { text(entity.text) }
            }

        val contextualPrompt = buildString {
            append("[Preferred Response Language: ${language.displayLabel}. ")
            append("If user asks in Hindi or Hinglish, respond naturally in Hindi/Hinglish; otherwise in ${language.displayLabel}.]\n")
            if (screenSnapshot != null && screenSnapshot.visibleText.isNotBlank()) {
                append("[Active Android Screen Context (${screenSnapshot.appLabel}): ${screenSnapshot.visibleText.take(650)}]\n")
            }
            append(userPrompt)
        }

        val fullText = runWithFallback { model ->
            val accumulated = StringBuilder()
            if (attachedImage != null) {
                val multimodalPrompt = content {
                    image(attachedImage)
                    text(contextualPrompt)
                }
                model.generateContentStream(multimodalPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(StreamDelta.Chunk(accumulated.toString()))
                    }
                }
            } else {
                val chat = model.startChat(history = historyContent)
                chat.sendMessageStream(contextualPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(StreamDelta.Chunk(accumulated.toString()))
                    }
                }
            }
            accumulated.toString()
        }

        emit(StreamDelta.Completed(fullText))
    }
}
