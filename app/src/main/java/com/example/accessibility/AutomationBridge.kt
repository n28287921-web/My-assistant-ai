package com.example.accessibility

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.TextUtils
import com.example.data.ScreenSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

object AutomationBridge {
    private var serviceRef: WeakReference<JarvisAccessibilityService>? = null

    private val _isServiceConnected = MutableStateFlow(false)
    val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

    private val _isAutoScrollRunning = MutableStateFlow(false)
    val isAutoScrollRunning: StateFlow<Boolean> = _isAutoScrollRunning.asStateFlow()

    private val _autoScrollIntervalSec = MutableStateFlow(8)
    val autoScrollIntervalSec: StateFlow<Int> = _autoScrollIntervalSec.asStateFlow()

    private val _lastScreenSnapshot = MutableStateFlow<ScreenSnapshot?>(null)
    val lastScreenSnapshot: StateFlow<ScreenSnapshot?> = _lastScreenSnapshot.asStateFlow()

    private val _lastActionFeedback = MutableStateFlow<String?>(null)
    val lastActionFeedback: StateFlow<String?> = _lastActionFeedback.asStateFlow()

    private val _emergencyStopListener = MutableStateFlow(0L)
    val emergencyStopEvents: StateFlow<Long> = _emergencyStopListener.asStateFlow()

    internal fun attachService(service: JarvisAccessibilityService) {
        serviceRef = WeakReference(service)
        _isServiceConnected.value = true
        _lastActionFeedback.value = "Accessibility control connected"
    }

    internal fun detachService() {
        serviceRef = null
        _isServiceConnected.value = false
        _isAutoScrollRunning.value = false
    }

    internal fun updateScreenSnapshot(snapshot: ScreenSnapshot) {
        _lastScreenSnapshot.value = snapshot
    }

    internal fun updateAutoScrollState(running: Boolean, intervalSec: Int? = null) {
        _isAutoScrollRunning.value = running
        if (intervalSec != null) {
            _autoScrollIntervalSec.value = intervalSec
        }
    }

    internal fun postFeedback(message: String) {
        _lastActionFeedback.value = message
    }

    fun hasActiveService(): Boolean = serviceRef?.get() != null

    fun scrollDown(): Boolean {
        val svc = serviceRef?.get() ?: return false
        return svc.performScroll(scrollDown = true, fastVideoSwipe = false)
    }

    fun scrollUp(): Boolean {
        val svc = serviceRef?.get() ?: return false
        return svc.performScroll(scrollDown = false, fastVideoSwipe = false)
    }

    fun nextVideo(): Boolean {
        val svc = serviceRef?.get() ?: return false
        return svc.performScroll(scrollDown = true, fastVideoSwipe = true)
    }

    fun previousVideo(): Boolean {
        val svc = serviceRef?.get() ?: return false
        return svc.performScroll(scrollDown = false, fastVideoSwipe = true)
    }

    fun clickByText(query: String): Boolean {
        val svc = serviceRef?.get() ?: return false
        return svc.clickNodeByText(query)
    }

    fun typeText(text: String): Boolean {
        val svc = serviceRef?.get() ?: return false
        return svc.typeTextIntoFocusedField(text)
    }

    fun startAutoScroll(intervalSec: Int): Boolean {
        val svc = serviceRef?.get() ?: return false
        svc.startAutoScroll(intervalSec)
        return true
    }

    fun stopAutoScroll() {
        serviceRef?.get()?.stopAutoScroll()
        _isAutoScrollRunning.value = false
    }

    fun refreshScreenSnapshot(): ScreenSnapshot? {
        val svc = serviceRef?.get() ?: return _lastScreenSnapshot.value
        val snap = svc.captureCurrentScreenSnapshot()
        if (snap != null) {
            _lastScreenSnapshot.value = snap
        }
        return snap
    }

    fun performGlobalBack(): Boolean = serviceRef?.get()?.performBackAction() ?: false

    fun performGlobalHome(): Boolean = serviceRef?.get()?.performHomeAction() ?: false

    fun triggerEmergencyStop() {
        stopAutoScroll()
        _lastActionFeedback.value = "EMERGENCY STOP executed"
        _emergencyStopListener.value = System.currentTimeMillis()
    }

    fun isAccessibilityServiceEnabledInSettings(context: Context): Boolean {
        val expectedComponent = ComponentName(context, JarvisAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val componentName = ComponentName.unflattenFromString(splitter.next())
            if (componentName == expectedComponent) {
                return true
            }
        }
        return false
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
