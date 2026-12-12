package com.example.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.ScreenSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class JarvisAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "JarvisA11yService"
        private val VIDEO_PACKAGES = setOf(
            "com.google.android.youtube",
            "com.instagram.android",
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill"
        )
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var autoScrollJob: Job? = null
    private var lastSnapshotTimestamp = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        AutomationBridge.attachService(this)
        captureCurrentScreenSnapshot()?.let { AutomationBridge.updateScreenSnapshot(it) }
        Log.d(TAG, "JarvisAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val now = System.currentTimeMillis()
        if (now - lastSnapshotTimestamp > 900L || event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            lastSnapshotTimestamp = now
            captureCurrentScreenSnapshot()?.let { snapshot ->
                AutomationBridge.updateScreenSnapshot(snapshot)
            }
        }
    }

    override fun onInterrupt() {
        stopAutoScroll()
    }

    override fun onDestroy() {
        stopAutoScroll()
        AutomationBridge.detachService()
        serviceScope.cancel()
        super.onDestroy()
    }

    fun performScroll(scrollDown: Boolean, fastVideoSwipe: Boolean): Boolean {
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels.toFloat().coerceAtLeast(720f)
        val height = metrics.heightPixels.toFloat().coerceAtLeast(1280f)

        val centerX = width * 0.5f
        val startY: Float
        val endY: Float
        if (scrollDown) {
            startY = if (fastVideoSwipe) height * 0.78f else height * 0.72f
            endY = if (fastVideoSwipe) height * 0.22f else height * 0.30f
        } else {
            startY = if (fastVideoSwipe) height * 0.25f else height * 0.30f
            endY = if (fastVideoSwipe) height * 0.78f else height * 0.72f
        }

        val path = Path().apply {
            moveTo(centerX, startY)
            lineTo(centerX, endY)
        }
        val durationMs = if (fastVideoSwipe) 240L else 380L
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                val label = when {
                    fastVideoSwipe && scrollDown -> "Swiped to next video"
                    fastVideoSwipe && !scrollDown -> "Swiped to previous video"
                    scrollDown -> "Scrolled down"
                    else -> "Scrolled up"
                }
                AutomationBridge.postFeedback(label)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                AutomationBridge.postFeedback("Gesture cancelled by system")
            }
        }, null)
        return dispatched
    }

    fun clickNodeByText(query: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return false

        val matched = findNodeMatching(root, normalized) ?: return false
        var current: AccessibilityNodeInfo? = matched
        while (current != null) {
            if (current.isClickable) {
                val clicked = current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                if (clicked) {
                    AutomationBridge.postFeedback("Clicked \"$query\"")
                    return true
                }
            }
            current = current.parent
        }

        // Fallback: dispatch tap gesture at node center bounds
        val rect = Rect()
        matched.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            val tapPath = Path().apply {
                moveTo(rect.exactCenterX(), rect.exactCenterY())
            }
            val tap = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(tapPath, 0L, 60L))
                .build()
            return dispatchGesture(tap, null, null).also {
                if (it) AutomationBridge.postFeedback("Tapped \"$query\"")
            }
        }
        return false
    }

    fun typeTextIntoFocusedField(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val targetNode = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findFirstEditableNode(root)
            ?: return false

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val result = targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (result) {
            AutomationBridge.postFeedback("Typed authorized text")
        }
        return result
    }

    fun startAutoScroll(intervalSec: Int) {
        autoScrollJob?.cancel()
        val safeInterval = intervalSec.coerceIn(3, 30)
        AutomationBridge.updateAutoScrollState(running = true, intervalSec = safeInterval)
        AutomationBridge.postFeedback("Auto-scroll started every ${safeInterval}s")

        autoScrollJob = serviceScope.launch {
            while (isActive) {
                delay(safeInterval * 1000L)
                if (!isActive) break
                val snap = captureCurrentScreenSnapshot()
                if (snap != null) {
                    AutomationBridge.updateScreenSnapshot(snap)
                }
                performScroll(scrollDown = true, fastVideoSwipe = true)
            }
        }
    }

    fun stopAutoScroll() {
        autoScrollJob?.cancel()
        autoScrollJob = null
        AutomationBridge.updateAutoScrollState(running = false)
        AutomationBridge.postFeedback("Auto-scroll stopped")
    }

    fun performBackAction(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun performHomeAction(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun captureCurrentScreenSnapshot(): ScreenSnapshot? {
        val root = rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString().orEmpty()
        val appLabel = resolveFriendlyAppName(pkg)
        val textParts = LinkedHashSet<String>()
        val clickable = LinkedHashSet<String>()

        collectNodeText(root, textParts, clickable, depth = 0)

        val visibleText = textParts.take(40).joinToString(" • ")
        return ScreenSnapshot(
            packageName = pkg,
            appLabel = appLabel,
            visibleText = visibleText,
            clickableLabels = clickable.take(20),
            isVideoFeedApp = pkg in VIDEO_PACKAGES
        )
    }

    private fun resolveFriendlyAppName(packageName: String): String = when (packageName) {
        "com.google.android.youtube" -> "YouTube"
        "com.instagram.android" -> "Instagram"
        "com.whatsapp" -> "WhatsApp"
        "com.android.chrome" -> "Chrome"
        "com.aistudio.jarvisai.xkmqpw" -> "Jarvis AI"
        "" -> "Unknown App"
        else -> packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }

    private fun collectNodeText(
        node: AccessibilityNodeInfo?,
        texts: MutableSet<String>,
        clickables: MutableSet<String>,
        depth: Int
    ) {
        if (node == null || depth > 14 || texts.size >= 45) return

        val nodeText = node.text?.toString()?.trim().orEmpty()
        val descText = node.contentDescription?.toString()?.trim().orEmpty()

        if (nodeText.isNotEmpty() && nodeText.length <= 160) {
            texts.add(nodeText)
            if (node.isClickable) clickables.add(nodeText)
        }
        if (descText.isNotEmpty() && descText.length <= 120) {
            if (nodeText.isEmpty()) texts.add(descText)
            if (node.isClickable) clickables.add(descText)
        }

        for (i in 0 until node.childCount) {
            collectNodeText(node.getChild(i), texts, clickables, depth + 1)
        }
    }

    private fun findNodeMatching(node: AccessibilityNodeInfo?, queryLower: String): AccessibilityNodeInfo? {
        if (node == null) return null
        val text = node.text?.toString()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        if (text.contains(queryLower) || desc.contains(queryLower)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findNodeMatching(node.getChild(i), queryLower)
            if (found != null) return found
        }
        return null
    }

    private fun findFirstEditableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }
}
