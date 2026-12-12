package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.accessibility.AutomationBridge
import com.example.ai.JarvisAiRepository
import com.example.ai.JarvisIntentType
import com.example.ai.ParsedCommandIntent
import com.example.ai.StreamDelta
import com.example.automation.PhoneAutomationController
import com.example.data.AssistantLanguage
import com.example.data.JarvisSettings
import com.example.data.MediaCommand
import com.example.data.PendingSensitiveAction
import com.example.data.ScreenSnapshot
import com.example.data.SensitiveActionType
import com.example.data.SettingsRepository
import com.example.data.VolumeDirection
import com.example.data.cloud.CloudAuditLog
import com.example.data.cloud.CloudChatMessage
import com.example.data.cloud.JarvisCloudRepository
import com.example.data.local.AutomationLogEntity
import com.example.data.local.ChatMessageEntity
import com.example.voice.JarvisTtsManager
import com.example.voice.JarvisVoiceEngine
import com.example.voice.JarvisVoiceService
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Streaming(val text: String) : AiUiState
    data class Error(val message: String) : AiUiState
}

class JarvisViewModel(
    private val appContext: Context,
    private val cloudRepository: JarvisCloudRepository,
    val currentUserId: String,
    val userDisplayName: String,
    val userEmail: String?
) : ViewModel() {

    companion object {
        private const val TAG = "JarvisViewModel"
    }

    private val settingsRepository = SettingsRepository(appContext)
    private val aiRepository = JarvisAiRepository()
    private val automationController = PhoneAutomationController(appContext)
    private val ttsManager = JarvisTtsManager(appContext)

    private var activeAiJob: Job? = null

    val settings: StateFlow<JarvisSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, JarvisSettings())

    private val _cloudSyncError = MutableStateFlow<String?>(null)
    val cloudSyncError: StateFlow<String?> = _cloudSyncError.asStateFlow()

    val messages: StateFlow<List<ChatMessageEntity>> = cloudRepository.observeMessages(currentUserId)
        .map { cloudList -> cloudList.mapIndexed { idx, item -> item.toUiEntity(idx) } }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing cloud messages", rootError)
            _cloudSyncError.value = rootError.message ?: "Failed to sync messages"
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val auditLogs: StateFlow<List<AutomationLogEntity>> = cloudRepository.observeLogs(currentUserId)
        .map { cloudList -> cloudList.mapIndexed { idx, item -> item.toUiEntity(idx) } }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing cloud audit logs", rootError)
            _cloudSyncError.value = rootError.message ?: "Failed to sync audit logs"
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    val isAccessibilityConnected: StateFlow<Boolean> = AutomationBridge.isServiceConnected
    val isAutoScrollRunning: StateFlow<Boolean> = AutomationBridge.isAutoScrollRunning
    val screenSnapshot: StateFlow<ScreenSnapshot?> = AutomationBridge.lastScreenSnapshot
    val automationFeedback: StateFlow<String?> = AutomationBridge.lastActionFeedback

    private val _aiUiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiUiState: StateFlow<AiUiState> = _aiUiState.asStateFlow()

    private val _pendingSensitiveAction = MutableStateFlow<PendingSensitiveAction?>(null)
    val pendingSensitiveAction: StateFlow<PendingSensitiveAction?> = _pendingSensitiveAction.asStateFlow()

    private val _selectedImageUri = MutableStateFlow<Uri?>(null)
    val selectedImageUri: StateFlow<Uri?> = _selectedImageUri.asStateFlow()

    private val _volumePercent = MutableStateFlow(automationController.getVolumePercent())
    val volumePercent: StateFlow<Int> = _volumePercent.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val voiceEngine = JarvisVoiceEngine(
        context = appContext,
        onCommandRecognized = { spokenText ->
            submitCommandOrChat(spokenText, fromVoice = true)
        },
        onWakeWordDetected = {
            _statusBanner.value = "Hey JARVIS detected — listening..."
            logEvent("VOICE", "Wake word 'Hey JARVIS' triggered", "EXECUTED")
        },
        onEngineError = { err ->
            _statusBanner.value = err
        }
    )

    val isListening: StateFlow<Boolean> = voiceEngine.isListening
    val isWakeStandbyActive: StateFlow<Boolean> = voiceEngine.isWakeStandbyActive
    val partialTranscript: StateFlow<String> = voiceEngine.partialTranscript
    val voiceRmsDb: StateFlow<Float> = voiceEngine.voiceRmsDb
    val isSpeaking: StateFlow<Boolean> = ttsManager.isSpeaking

    val voicePhase: StateFlow<com.example.data.VoicePhase> = combine(
        isListening,
        isWakeStandbyActive,
        _aiUiState,
        isSpeaking
    ) { listening, wakeStandby, aiState, speaking ->
        when {
            speaking -> com.example.data.VoicePhase.SPEAKING
            aiState is AiUiState.Loading || aiState is AiUiState.Streaming -> com.example.data.VoicePhase.THINKING
            listening -> com.example.data.VoicePhase.LISTENING_COMMAND
            wakeStandby -> com.example.data.VoicePhase.STANDBY_WAKE
            else -> com.example.data.VoicePhase.IDLE
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), com.example.data.VoicePhase.IDLE)

    init {
        viewModelScope.launch {
            cloudRepository.ensureUserProfile(userDisplayName, settings.value.language)
                .onFailure { err ->
                    _statusBanner.value = "Cloud profile sync error: ${err.localizedMessage}"
                }
        }
        viewModelScope.launch {
            cloudRepository.observeProfile(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Profile sync warning", firestoreError ?: error)
                }
                .collect { profile ->
                    if (profile != null) {
                        val cloudLang = AssistantLanguage.fromCode(profile.preferredLanguage)
                        if (cloudLang != settings.value.language) {
                            settingsRepository.setLanguage(cloudLang)
                        }
                    }
                }
        }
        viewModelScope.launch {
            settings.collect { current ->
                voiceEngine.setLanguage(current.language)
                ttsManager.setLanguage(current.language)
            }
        }
        viewModelScope.launch {
            ttsManager.isSpeaking.collect { speaking ->
                voiceEngine.setPausedForTts(speaking)
            }
        }
        viewModelScope.launch {
            AutomationBridge.emergencyStopEvents.collect { ts ->
                if (ts > 0L) {
                    executeEmergencyStop(triggeredExternally = true)
                }
            }
        }
    }

    fun prepareForSignOut() {
        activeAiJob?.cancel()
        AutomationBridge.stopAutoScroll()
        ttsManager.stop()
        voiceEngine.stopAll()
        JarvisVoiceService.stop(appContext)
    }

    fun toggleLanguage() {
        val next = if (settings.value.language == AssistantLanguage.ENGLISH) {
            AssistantLanguage.HINDI
        } else {
            AssistantLanguage.ENGLISH
        }
        setLanguage(next)
    }

    fun setLanguage(language: AssistantLanguage) {
        viewModelScope.launch {
            settingsRepository.setLanguage(language)
            cloudRepository.updatePreferredLanguage(language)
            _statusBanner.value = "Language set to ${language.displayLabel}"
            logEvent("VOICE", "Language switched to ${language.displayLabel}", "EXECUTED")
        }
    }

    fun toggleDarkMode() {
        viewModelScope.launch {
            settingsRepository.setDarkMode(!settings.value.darkMode)
        }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setWakeWordEnabled(enabled)
        }
        voiceEngine.setWakeStandby(enabled)
        if (enabled) {
            JarvisVoiceService.start(appContext)
            _statusBanner.value = "Hey JARVIS standby armed"
            logEvent("VOICE", "Always-ready 'Hey JARVIS' mode enabled", "EXECUTED")
        } else {
            JarvisVoiceService.stop(appContext)
            _statusBanner.value = "Hey JARVIS standby turned off"
            logEvent("VOICE", "Always-ready 'Hey JARVIS' mode disabled", "STOPPED")
        }
    }

    fun startSingleVoiceCommand() {
        ttsManager.stop()
        voiceEngine.startManualCommandListening()
    }

    fun speakMessage(text: String) {
        ttsManager.speak(text, settings.value.language)
    }

    fun setAutoScrollInterval(seconds: Int) {
        viewModelScope.launch {
            settingsRepository.setAutoScrollInterval(seconds)
            if (isAutoScrollRunning.value) {
                AutomationBridge.startAutoScroll(seconds)
            }
        }
    }

    fun setConfirmBeforeSend(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setConfirmBeforeSend(enabled) }
    }

    fun setConfirmBeforeUpload(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setConfirmBeforeUpload(enabled) }
    }

    fun setConfirmBeforeCallOrDelete(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setConfirmBeforeCallOrDelete(enabled) }
    }

    fun setSpeakResponses(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setSpeakResponses(enabled) }
    }

    fun attachImage(uri: Uri?) {
        _selectedImageUri.value = uri
    }

    fun requestMediaUploadToExternalApp(uri: Uri, targetApp: String) {
        val action = PendingSensitiveAction(
            id = UUID.randomUUID().toString(),
            type = SensitiveActionType.UPLOAD_MEDIA,
            title = "Authorize Media Upload / Share",
            description = "Jarvis is ready to share your selected photo/video to $targetApp. Nothing is uploaded without your tap.",
            targetApp = targetApp,
            mediaUriString = uri.toString()
        )
        if (settings.value.confirmBeforeUpload) {
            _pendingSensitiveAction.value = action
            logEvent("SECURITY", "Awaiting confirmation to upload media to $targetApp", "BLOCKED")
        } else {
            executeSensitiveAction(action)
        }
    }

    fun requestClearChatHistory() {
        val action = PendingSensitiveAction(
            id = UUID.randomUUID().toString(),
            type = SensitiveActionType.CLEAR_DATA,
            title = "Clear Cloud Conversation Memory?",
            description = "This permanently deletes your synced chat history from Cloud Firestore.",
            targetApp = "Jarvis Cloud Memory"
        )
        if (settings.value.confirmBeforeCallOrDelete) {
            _pendingSensitiveAction.value = action
        } else {
            executeSensitiveAction(action)
        }
    }

    fun confirmPendingSensitiveAction() {
        val action = _pendingSensitiveAction.value ?: return
        _pendingSensitiveAction.value = null
        executeSensitiveAction(action)
    }

    fun dismissPendingSensitiveAction() {
        val action = _pendingSensitiveAction.value ?: return
        _pendingSensitiveAction.value = null
        logEvent("SECURITY", "Cancelled sensitive action: ${action.title}", "BLOCKED")
        _statusBanner.value = "Action cancelled by user"
    }

    private fun executeSensitiveAction(action: PendingSensitiveAction) {
        when (action.type) {
            SensitiveActionType.SEND_MESSAGE -> {
                val res = automationController.executeConfirmedMessageSend(
                    targetApp = action.targetApp,
                    message = action.payloadText.orEmpty()
                )
                _statusBanner.value = res.message
                logEvent("SECURITY", "Authorized send via ${action.targetApp}", "CONFIRMED")
            }

            SensitiveActionType.UPLOAD_MEDIA -> {
                val uri = action.mediaUriString?.let { Uri.parse(it) }
                if (uri != null) {
                    val res = automationController.executeConfirmedMediaShare(uri, action.targetApp)
                    _statusBanner.value = res.message
                    logEvent("SECURITY", "Authorized media share to ${action.targetApp}", "CONFIRMED")
                }
            }

            SensitiveActionType.MAKE_CALL -> {
                val res = automationController.executeConfirmedDial(action.recipient.orEmpty())
                _statusBanner.value = res.message
                logEvent("SECURITY", "Authorized dialer launch for ${action.recipient}", "CONFIRMED")
            }

            SensitiveActionType.TYPE_TEXT -> {
                val typed = AutomationBridge.typeText(action.payloadText.orEmpty())
                _statusBanner.value = if (typed) {
                    "Typed authorized text into active field"
                } else {
                    "Enable Jarvis Accessibility Service and focus an input field first."
                }
                logEvent("SECURITY", "Authorized text input", if (typed) "CONFIRMED" else "BLOCKED")
            }

            SensitiveActionType.CLEAR_DATA -> {
                viewModelScope.launch {
                    cloudRepository.clearMessages()
                        .onSuccess {
                            _aiUiState.value = AiUiState.Idle
                            _statusBanner.value = "Cloud conversation memory cleared"
                            logEvent("SECURITY", "Cleared cloud conversation memory", "CONFIRMED")
                        }
                        .onFailure { err ->
                            _statusBanner.value = "Failed to clear messages: ${err.localizedMessage}"
                        }
                }
            }
        }
    }

    fun submitCommandOrChat(rawInput: String, fromVoice: Boolean = false) {
        val prompt = rawInput.trim()
        val imageUri = _selectedImageUri.value
        if (prompt.isEmpty() && imageUri == null) return

        val effectivePrompt = if (prompt.isEmpty()) {
            if (settings.value.language == AssistantLanguage.HINDI) {
                "इस इमेज को पढ़ें और मुख्य जानकारी समझाएं।"
            } else {
                "Read all visible text (OCR) and describe what is in this image."
            }
        } else {
            prompt
        }

        _selectedImageUri.value = null
        activeAiJob?.cancel()
        activeAiJob = viewModelScope.launch {
            try {
                if (imageUri != null) {
                    runGeminiChatTurn(effectivePrompt, attachedUri = imageUri)
                    return@launch
                }

                val parsed = aiRepository.resolveCommandIntent(effectivePrompt, settings.value.language)
                if (parsed.intentType != JarvisIntentType.CHAT) {
                    handleDeviceIntent(effectivePrompt, parsed, fromVoice)
                } else {
                    runGeminiChatTurn(effectivePrompt, attachedUri = null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Command dispatch error", e)
                _aiUiState.value = AiUiState.Error(e.localizedMessage ?: "Assistant error")
            }
        }
    }

    private suspend fun handleDeviceIntent(
        originalText: String,
        parsed: ParsedCommandIntent,
        fromVoice: Boolean
    ) {
        cloudRepository.addMessage(
            role = "user",
            text = originalText,
            languageCode = settings.value.language.code
        )

        var replyText: String
        var logCategory = "APP"
        var logStatus = "EXECUTED"

        when (parsed.intentType) {
            JarvisIntentType.EMERGENCY_STOP -> {
                executeEmergencyStop(triggeredExternally = false)
                replyText = if (settings.value.language == AssistantLanguage.HINDI) {
                    "सभी ऑटोमेशन और वॉइस टास्क तुरंत रोक दिए गए हैं।"
                } else {
                    "Emergency STOP executed. All automation, scrolling, and speech halted."
                }
                logCategory = "STOP"
                logStatus = "STOPPED"
            }

            JarvisIntentType.SWITCH_LANGUAGE_HINDI -> {
                setLanguage(AssistantLanguage.HINDI)
                replyText = "हिन्दी भाषा सक्रिय हो गई है। अब आप हिन्दी में बात कर सकते हैं।"
            }

            JarvisIntentType.SWITCH_LANGUAGE_ENGLISH -> {
                setLanguage(AssistantLanguage.ENGLISH)
                replyText = "English mode activated. Ready for your commands."
            }

            JarvisIntentType.OPEN_APP -> {
                replyText = automationController.openKnownApp(parsed.target.ifBlank { originalText }).message
            }

            JarvisIntentType.WEB_SEARCH -> {
                replyText = automationController.searchWeb(parsed.payload.ifBlank { originalText }).message
            }

            JarvisIntentType.OPEN_SETTINGS -> {
                replyText = automationController.openSystemSettings(parsed.target.ifBlank { "settings" }).message
            }

            JarvisIntentType.SCROLL_DOWN -> {
                logCategory = "GESTURE"
                val ok = AutomationBridge.scrollDown()
                replyText = if (ok) "Scrolled down." else accessibilityRequiredHint()
                if (!ok) logStatus = "BLOCKED"
            }

            JarvisIntentType.SCROLL_UP -> {
                logCategory = "GESTURE"
                val ok = AutomationBridge.scrollUp()
                replyText = if (ok) "Scrolled up." else accessibilityRequiredHint()
                if (!ok) logStatus = "BLOCKED"
            }

            JarvisIntentType.NEXT_VIDEO -> {
                logCategory = "GESTURE"
                val ok = AutomationBridge.nextVideo()
                replyText = if (ok) "Swiped to next video." else accessibilityRequiredHint()
                if (!ok) logStatus = "BLOCKED"
            }

            JarvisIntentType.PREVIOUS_VIDEO -> {
                logCategory = "GESTURE"
                val ok = AutomationBridge.previousVideo()
                replyText = if (ok) "Swiped to previous video." else accessibilityRequiredHint()
                if (!ok) logStatus = "BLOCKED"
            }

            JarvisIntentType.START_AUTO_SCROLL -> {
                logCategory = "GESTURE"
                val interval = settings.value.autoScrollIntervalSec
                val ok = AutomationBridge.startAutoScroll(interval)
                replyText = if (ok) {
                    "Auto-scrolling Shorts/Reels every ${interval}s. Tap STOP or say 'Stop' anytime."
                } else {
                    accessibilityRequiredHint()
                }
                if (!ok) logStatus = "BLOCKED"
            }

            JarvisIntentType.STOP_AUTO_SCROLL -> {
                logCategory = "GESTURE"
                AutomationBridge.stopAutoScroll()
                replyText = "Stopped automatic scrolling."
                logStatus = "STOPPED"
            }

            JarvisIntentType.MEDIA_PLAY_PAUSE -> {
                replyText = automationController.controlMedia(MediaCommand.PLAY_PAUSE).message
            }

            JarvisIntentType.MEDIA_NEXT -> {
                replyText = automationController.controlMedia(MediaCommand.NEXT).message
            }

            JarvisIntentType.MEDIA_PREVIOUS -> {
                replyText = automationController.controlMedia(MediaCommand.PREVIOUS).message
            }

            JarvisIntentType.VOLUME_UP -> {
                replyText = automationController.adjustVolume(VolumeDirection.UP).message
                _volumePercent.value = automationController.getVolumePercent()
            }

            JarvisIntentType.VOLUME_DOWN -> {
                replyText = automationController.adjustVolume(VolumeDirection.DOWN).message
                _volumePercent.value = automationController.getVolumePercent()
            }

            JarvisIntentType.VOLUME_MUTE -> {
                replyText = automationController.adjustVolume(VolumeDirection.MUTE_TOGGLE).message
                _volumePercent.value = automationController.getVolumePercent()
            }

            JarvisIntentType.CLICK_BUTTON -> {
                logCategory = "GESTURE"
                val target = parsed.target.ifBlank { originalText }
                val ok = AutomationBridge.clickByText(target)
                replyText = if (ok) "Clicked \"$target\"." else {
                    if (AutomationBridge.hasActiveService()) {
                        "Could not find \"$target\" on the active screen."
                    } else {
                        accessibilityRequiredHint()
                    }
                }
                if (!ok) logStatus = "BLOCKED"
            }

            JarvisIntentType.READ_SCREEN -> {
                logCategory = "AI"
                val snap = AutomationBridge.refreshScreenSnapshot()
                if (snap == null || snap.visibleText.isBlank()) {
                    replyText = if (AutomationBridge.hasActiveService()) {
                        "Screen captured (${snap?.appLabel ?: "Active window"}), no readable text nodes detected."
                    } else {
                        accessibilityRequiredHint()
                    }
                } else {
                    runGeminiChatTurn(
                        prompt = "Understand and summarize what is currently visible on my ${snap.appLabel} screen. Be concise.",
                        attachedUri = null,
                        alreadyInsertedUserTurn = true
                    )
                    logEvent("AI", "Analyzed ${snap.appLabel} screen content with Gemini", "EXECUTED")
                    return
                }
            }

            JarvisIntentType.TYPE_TEXT -> {
                logCategory = "SECURITY"
                val payload = parsed.payload.ifBlank { originalText }
                val action = PendingSensitiveAction(
                    id = UUID.randomUUID().toString(),
                    type = SensitiveActionType.TYPE_TEXT,
                    title = "Confirm Typing Text",
                    description = "Jarvis wants to type the text below into your currently focused input field.",
                    targetApp = screenSnapshot.value?.appLabel ?: "Active App",
                    payloadText = payload
                )
                _pendingSensitiveAction.value = action
                replyText = "Waiting for your confirmation to type: \"$payload\""
                logStatus = "BLOCKED"
            }

            JarvisIntentType.SEND_MESSAGE -> {
                logCategory = "SECURITY"
                val targetApp = parsed.target.ifBlank { "WhatsApp" }
                val messageBody = parsed.payload.ifBlank { originalText }
                val action = PendingSensitiveAction(
                    id = UUID.randomUUID().toString(),
                    type = SensitiveActionType.SEND_MESSAGE,
                    title = "Authorize Message Send",
                    description = "Confirm before opening $targetApp with this drafted message.",
                    targetApp = targetApp,
                    payloadText = messageBody
                )
                if (settings.value.confirmBeforeSend) {
                    _pendingSensitiveAction.value = action
                    replyText = "Confirmation required before sending message via $targetApp."
                    logStatus = "BLOCKED"
                } else {
                    replyText = automationController.executeConfirmedMessageSend(targetApp, messageBody).message
                }
            }

            JarvisIntentType.MAKE_CALL -> {
                logCategory = "SECURITY"
                val recipient = parsed.target.ifBlank { parsed.payload }
                val action = PendingSensitiveAction(
                    id = UUID.randomUUID().toString(),
                    type = SensitiveActionType.MAKE_CALL,
                    title = "Authorize Phone Call",
                    description = "Confirm before opening the phone dialer for $recipient.",
                    targetApp = "Phone Dialer",
                    recipient = recipient
                )
                if (settings.value.confirmBeforeCallOrDelete) {
                    _pendingSensitiveAction.value = action
                    replyText = "Confirmation required before calling $recipient."
                    logStatus = "BLOCKED"
                } else {
                    replyText = automationController.executeConfirmedDial(recipient).message
                }
            }

            JarvisIntentType.CHAT -> {
                runGeminiChatTurn(originalText, attachedUri = null, alreadyInsertedUserTurn = true)
                return
            }
        }

        cloudRepository.addMessage(
            role = "model",
            text = replyText,
            languageCode = settings.value.language.code
        )
        _statusBanner.value = replyText
        logEvent(logCategory, "$originalText -> $replyText", logStatus)

        if (settings.value.speakResponses && (fromVoice || parsed.intentType != JarvisIntentType.EMERGENCY_STOP)) {
            ttsManager.speak(replyText, settings.value.language)
        }
    }

    private suspend fun runGeminiChatTurn(
        prompt: String,
        attachedUri: Uri?,
        alreadyInsertedUserTurn: Boolean = false
    ) {
        _aiUiState.value = AiUiState.Loading

        if (!alreadyInsertedUserTurn) {
            cloudRepository.addMessage(
                role = "user",
                text = prompt,
                languageCode = settings.value.language.code,
                attachmentLabel = if (attachedUri != null) "Attached Image (OCR/Vision)" else null
            )
        }

        val bitmap: Bitmap? = attachedUri?.let { loadScaledBitmap(it) }
        val recentHistory = messages.value.takeLast(18)
        val activeSnapshot = AutomationBridge.refreshScreenSnapshot()

        try {
            var completedReply = ""
            aiRepository.streamChatResponse(
                userPrompt = prompt,
                historyEntities = recentHistory,
                language = settings.value.language,
                screenSnapshot = activeSnapshot,
                attachedImage = bitmap
            ).collect { delta ->
                when (delta) {
                    is StreamDelta.Chunk -> {
                        _aiUiState.value = AiUiState.Streaming(delta.accumulatedText)
                    }
                    is StreamDelta.Completed -> {
                        completedReply = delta.fullText
                    }
                }
            }

            if (completedReply.isBlank()) {
                _aiUiState.value = AiUiState.Error("Gemini returned an empty response.")
                return
            }

            cloudRepository.addMessage(
                role = "model",
                text = completedReply,
                languageCode = settings.value.language.code
            ).onFailure { err ->
                _statusBanner.value = "Saved reply locally; cloud sync error: ${err.localizedMessage}"
            }

            _aiUiState.value = AiUiState.Idle
            logEvent("AI", "Gemini responded (${completedReply.length} chars)", "EXECUTED")

            if (settings.value.speakResponses) {
                ttsManager.speak(completedReply, settings.value.language)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini request timed out", e)
            _aiUiState.value = AiUiState.Error("Request timed out after failover. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini generation failed", e)
            _aiUiState.value = AiUiState.Error(e.localizedMessage ?: "Failed to reach Gemini AI.")
        }
    }

    fun triggerScrollDown() = performQuickGesture("Scroll Down") { AutomationBridge.scrollDown() }
    fun triggerScrollUp() = performQuickGesture("Scroll Up") { AutomationBridge.scrollUp() }
    fun triggerNextVideo() = performQuickGesture("Next Video") { AutomationBridge.nextVideo() }
    fun triggerPrevVideo() = performQuickGesture("Previous Video") { AutomationBridge.previousVideo() }

    fun toggleAutoScroll() {
        if (isAutoScrollRunning.value) {
            AutomationBridge.stopAutoScroll()
            logEvent("GESTURE", "Stopped video auto-scroll", "STOPPED")
            _statusBanner.value = "Auto-scroll stopped"
        } else {
            val interval = settings.value.autoScrollIntervalSec
            val ok = AutomationBridge.startAutoScroll(interval)
            if (ok) {
                logEvent("GESTURE", "Started video auto-scroll (${interval}s)", "EXECUTED")
                _statusBanner.value = "Auto-scroll active every ${interval}s"
            } else {
                _statusBanner.value = accessibilityRequiredHint()
                logEvent("GESTURE", "Auto-scroll blocked (Accessibility disabled)", "BLOCKED")
            }
        }
    }

    fun launchAppShortcut(appName: String) {
        val res = automationController.openKnownApp(appName)
        _statusBanner.value = res.message
        logEvent("APP", res.message, if (res.success) "EXECUTED" else "BLOCKED")
    }

    fun searchInternetShortcut(query: String) {
        val res = automationController.searchWeb(query)
        _statusBanner.value = res.message
        logEvent("APP", res.message, if (res.success) "EXECUTED" else "BLOCKED")
    }

    fun openSettingsShortcut(target: String) {
        val res = automationController.openSystemSettings(target)
        _statusBanner.value = res.message
        logEvent("APP", res.message, if (res.success) "EXECUTED" else "BLOCKED")
    }

    fun sendMediaCommand(command: MediaCommand) {
        val res = automationController.controlMedia(command)
        _statusBanner.value = res.message
        logEvent("APP", res.message, "EXECUTED")
    }

    fun changeVolume(direction: VolumeDirection) {
        val res = automationController.adjustVolume(direction)
        _volumePercent.value = automationController.getVolumePercent()
        _statusBanner.value = res.message
        logEvent("APP", res.message, "EXECUTED")
    }

    fun analyzeActiveScreenWithGemini() {
        submitCommandOrChat("Read screen", fromVoice = false)
    }

    fun openAccessibilitySettings() {
        AutomationBridge.openAccessibilitySettings(appContext)
    }

    fun executeEmergencyStop(triggeredExternally: Boolean = false) {
        activeAiJob?.cancel()
        AutomationBridge.stopAutoScroll()
        ttsManager.stop()
        voiceEngine.stopAll()
        JarvisVoiceService.stop(appContext)
        viewModelScope.launch {
            settingsRepository.setWakeWordEnabled(false)
        }
        _pendingSensitiveAction.value = null
        _aiUiState.value = AiUiState.Idle
        _statusBanner.value = "EMERGENCY STOP: Voice, AI & Automation halted"
        if (!triggeredExternally) {
            AutomationBridge.triggerEmergencyStop()
        }
        logEvent("STOP", "Emergency STOP halted all voice, speech, and touch automation", "STOPPED")
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    private fun performQuickGesture(label: String, action: () -> Boolean) {
        val ok = action()
        _statusBanner.value = if (ok) "$label dispatched" else accessibilityRequiredHint()
        logEvent("GESTURE", label, if (ok) "EXECUTED" else "BLOCKED")
    }

    private fun accessibilityRequiredHint(): String =
        "Enable 'Jarvis AI Touch & Screen Control' in Android Accessibility Settings first."

    private fun logEvent(category: String, summary: String, status: String) {
        viewModelScope.launch {
            cloudRepository.addAuditLog(category = category, summary = summary, status = status)
        }
    }

    private suspend fun loadScaledBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(appContext.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val maxDim = maxOf(info.size.width, info.size.height)
                    if (maxDim > 1280) {
                        val scale = 1280f / maxDim.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1)
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(appContext.contentResolver, uri)
            }
            val maxSide = maxOf(raw.width, raw.height)
            if (maxSide > 1280) {
                val scale = 1280f / maxSide.toFloat()
                Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                raw
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode attached image", e)
            null
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
        ttsManager.release()
    }
}

private fun CloudChatMessage.toUiEntity(fallbackIndex: Int): ChatMessageEntity =
    ChatMessageEntity(
        id = (id.hashCode().toLong() shl 32) or (fallbackIndex.toLong() and 0xFFFFFFFFL),
        role = role,
        text = text,
        languageCode = languageCode,
        attachmentLabel = attachmentLabel,
        timestamp = (updatedAt ?: createdAt)?.toDate()?.time ?: System.currentTimeMillis()
    )

private fun CloudAuditLog.toUiEntity(fallbackIndex: Int): AutomationLogEntity =
    AutomationLogEntity(
        id = (id.hashCode().toLong() shl 32) or (fallbackIndex.toLong() and 0xFFFFFFFFL),
        category = category,
        summary = summary,
        status = status,
        timestamp = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
