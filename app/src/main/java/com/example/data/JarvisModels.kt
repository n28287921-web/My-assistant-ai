package com.example.data

enum class AssistantLanguage(
    val code: String,
    val displayLabel: String,
    val shortCode: String,
    val speechLocaleTag: String
) {
    ENGLISH("en", "English", "EN", "en-IN"),
    HINDI("hi", "हिन्दी", "हिं", "hi-IN");

    companion object {
        fun fromCode(code: String?): AssistantLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

enum class VoicePhase {
    IDLE,
    STANDBY_WAKE,
    LISTENING_COMMAND,
    THINKING,
    SPEAKING
}

data class ScreenSnapshot(
    val packageName: String,
    val appLabel: String,
    val visibleText: String,
    val clickableLabels: List<String>,
    val isVideoFeedApp: Boolean,
    val capturedAt: Long = System.currentTimeMillis()
)

enum class SensitiveActionType {
    SEND_MESSAGE,
    UPLOAD_MEDIA,
    MAKE_CALL,
    TYPE_TEXT,
    CLEAR_DATA
}

data class PendingSensitiveAction(
    val id: String,
    val type: SensitiveActionType,
    val title: String,
    val description: String,
    val targetApp: String,
    val recipient: String? = null,
    val payloadText: String? = null,
    val mediaUriString: String? = null
)

data class JarvisSettings(
    val language: AssistantLanguage = AssistantLanguage.ENGLISH,
    val darkMode: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val autoScrollIntervalSec: Int = 8,
    val confirmBeforeSend: Boolean = true,
    val confirmBeforeUpload: Boolean = true,
    val confirmBeforeCallOrDelete: Boolean = true,
    val speakResponses: Boolean = true
)

enum class MediaCommand {
    PLAY_PAUSE,
    PLAY,
    PAUSE,
    NEXT,
    PREVIOUS
}

enum class VolumeDirection {
    UP,
    DOWN,
    MUTE_TOGGLE
}
