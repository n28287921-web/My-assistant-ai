package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language_code")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val AUTO_SCROLL_INTERVAL = intPreferencesKey("auto_scroll_interval_sec")
        val CONFIRM_SEND = booleanPreferencesKey("confirm_before_send")
        val CONFIRM_UPLOAD = booleanPreferencesKey("confirm_before_upload")
        val CONFIRM_CALL_DELETE = booleanPreferencesKey("confirm_before_call_or_delete")
        val SPEAK_RESPONSES = booleanPreferencesKey("speak_responses")
    }

    val settingsFlow: Flow<JarvisSettings> = context.jarvisDataStore.data.map { prefs ->
        JarvisSettings(
            language = AssistantLanguage.fromCode(prefs[Keys.LANGUAGE]),
            darkMode = prefs[Keys.DARK_MODE] ?: true,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            autoScrollIntervalSec = prefs[Keys.AUTO_SCROLL_INTERVAL] ?: 8,
            confirmBeforeSend = prefs[Keys.CONFIRM_SEND] ?: true,
            confirmBeforeUpload = prefs[Keys.CONFIRM_UPLOAD] ?: true,
            confirmBeforeCallOrDelete = prefs[Keys.CONFIRM_CALL_DELETE] ?: true,
            speakResponses = prefs[Keys.SPEAK_RESPONSES] ?: true
        )
    }

    suspend fun setLanguage(language: AssistantLanguage) {
        context.jarvisDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setAutoScrollInterval(seconds: Int) {
        context.jarvisDataStore.edit { it[Keys.AUTO_SCROLL_INTERVAL] = seconds.coerceIn(3, 30) }
    }

    suspend fun setConfirmBeforeSend(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.CONFIRM_SEND] = enabled }
    }

    suspend fun setConfirmBeforeUpload(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.CONFIRM_UPLOAD] = enabled }
    }

    suspend fun setConfirmBeforeCallOrDelete(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.CONFIRM_CALL_DELETE] = enabled }
    }

    suspend fun setSpeakResponses(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.SPEAK_RESPONSES] = enabled }
    }
}
