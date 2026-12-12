package com.example.automation

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import com.example.data.MediaCommand
import com.example.data.VolumeDirection
import java.net.URLEncoder

data class AutomationResult(
    val success: Boolean,
    val message: String
)

class PhoneAutomationController(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun openKnownApp(appQuery: String): AutomationResult {
        val normalized = appQuery.trim().lowercase()
        val (pkg, label, webFallback) = when {
            normalized.contains("youtube") || normalized.contains("यूट्यूब") ->
                Triple("com.google.android.youtube", "YouTube", "https://m.youtube.com")
            normalized.contains("whatsapp") || normalized.contains("व्हाट्सएप") || normalized.contains("वाट्सएप") ->
                Triple("com.whatsapp", "WhatsApp", "https://web.whatsapp.com")
            normalized.contains("instagram") || normalized.contains("इंस्टाग्राम") || normalized.contains("insta") ->
                Triple("com.instagram.android", "Instagram", "https://www.instagram.com")
            normalized.contains("chrome") || normalized.contains("क्रोम") || normalized.contains("browser") ->
                Triple("com.android.chrome", "Chrome", "https://www.google.com")
            else -> Triple("", appQuery.trim(), "")
        }

        if (pkg.isNotEmpty()) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launchIntent != null) {
                return try {
                    context.startActivity(launchIntent)
                    AutomationResult(true, "Opened $label")
                } catch (e: Exception) {
                    AutomationResult(false, "Unable to open $label: ${e.localizedMessage}")
                }
            }
            if (webFallback.isNotEmpty()) {
                return openUrl(webFallback, "$label (Web)")
            }
        }

        return openUrl(
            "https://www.google.com/search?q=${encodeQuery(appQuery)}",
            "Search for $label"
        )
    }

    fun searchWeb(query: String): AutomationResult {
        val clean = query.trim()
        if (clean.isEmpty()) return AutomationResult(false, "Search query is empty")
        val url = "https://www.google.com/search?q=${encodeQuery(clean)}"
        return openUrl(url, "Web search: $clean")
    }

    fun openUrl(url: String, label: String = url): AutomationResult {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            AutomationResult(true, "Opened $label")
        } catch (e: Exception) {
            AutomationResult(false, "No browser available to open $label")
        }
    }

    fun openSystemSettings(target: String): AutomationResult {
        val normalized = target.lowercase()
        val action = when {
            normalized.contains("wifi") || normalized.contains("wi-fi") || normalized.contains("वाई-फाई") ->
                Settings.ACTION_WIFI_SETTINGS
            normalized.contains("bluetooth") || normalized.contains("ब्लूटूथ") ->
                Settings.ACTION_BLUETOOTH_SETTINGS
            normalized.contains("sound") || normalized.contains("volume") || normalized.contains("साउंड") ->
                Settings.ACTION_SOUND_SETTINGS
            normalized.contains("display") || normalized.contains("brightness") || normalized.contains("डिस्प्ले") ->
                Settings.ACTION_DISPLAY_SETTINGS
            normalized.contains("accessibility") || normalized.contains("एक्सेसिबिलिटी") ->
                Settings.ACTION_ACCESSIBILITY_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }

        return try {
            val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
            AutomationResult(true, "Opened ${target.replaceFirstChar { it.uppercase() }} settings")
        } catch (e: Exception) {
            val fallback = Intent(Settings.ACTION_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(fallback)
            AutomationResult(true, "Opened Android Settings")
        }
    }

    fun controlMedia(command: MediaCommand): AutomationResult {
        val keyCode = when (command) {
            MediaCommand.PLAY_PAUSE -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            MediaCommand.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
            MediaCommand.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
            MediaCommand.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaCommand.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }

        val eventTime = SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(
            KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0)
        )
        audioManager.dispatchMediaKeyEvent(
            KeyEvent(eventTime, eventTime + 25L, KeyEvent.ACTION_UP, keyCode, 0)
        )
        val label = when (command) {
            MediaCommand.PLAY_PAUSE -> "Toggled media play/pause"
            MediaCommand.PLAY -> "Sent media PLAY command"
            MediaCommand.PAUSE -> "Sent media PAUSE command"
            MediaCommand.NEXT -> "Skipped to next track/media"
            MediaCommand.PREVIOUS -> "Returned to previous track/media"
        }
        return AutomationResult(true, label)
    }

    fun adjustVolume(direction: VolumeDirection): AutomationResult {
        val adjust = when (direction) {
            VolumeDirection.UP -> AudioManager.ADJUST_RAISE
            VolumeDirection.DOWN -> AudioManager.ADJUST_LOWER
            VolumeDirection.MUTE_TOGGLE -> AudioManager.ADJUST_TOGGLE_MUTE
        }
        audioManager.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            adjust,
            AudioManager.FLAG_SHOW_UI
        )
        val pct = getVolumePercent()
        val label = when (direction) {
            VolumeDirection.UP -> "Media volume increased to $pct%"
            VolumeDirection.DOWN -> "Media volume decreased to $pct%"
            VolumeDirection.MUTE_TOGGLE -> "Toggled media mute ($pct%)"
        }
        return AutomationResult(true, label)
    }

    fun getVolumePercent(): Int {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return ((current.toFloat() / max.toFloat()) * 100f).toInt().coerceIn(0, 100)
    }

    fun executeConfirmedMessageSend(targetApp: String, message: String): AutomationResult {
        return try {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
                if (targetApp.lowercase().contains("whatsapp")) {
                    setPackage("com.whatsapp")
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val resolved = sendIntent.resolveActivity(context.packageManager)
            if (resolved != null) {
                context.startActivity(sendIntent)
                AutomationResult(true, "Opened $targetApp with authorized message draft")
            } else {
                val chooser = Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, message)
                    },
                    "Send authorized message"
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(chooser)
                AutomationResult(true, "Opened message chooser with authorized text")
            }
        } catch (e: Exception) {
            AutomationResult(false, "Could not send message: ${e.localizedMessage}")
        }
    }

    fun executeConfirmedMediaShare(uri: Uri, targetApp: String?): AutomationResult {
        return try {
            val mimeType = context.contentResolver.getType(uri) ?: "image/*"
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (!targetApp.isNullOrBlank()) {
                    when {
                        targetApp.lowercase().contains("whatsapp") -> setPackage("com.whatsapp")
                        targetApp.lowercase().contains("instagram") -> setPackage("com.instagram.android")
                        targetApp.lowercase().contains("youtube") -> setPackage("com.google.android.youtube")
                    }
                }
            }
            val chooser = Intent.createChooser(shareIntent, "Upload / Share Media").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            AutomationResult(true, "Launched authorized media upload share sheet")
        } catch (e: Exception) {
            AutomationResult(false, "Media share failed: ${e.localizedMessage}")
        }
    }

    fun executeConfirmedDial(phoneOrQuery: String): AutomationResult {
        return try {
            val digits = phoneOrQuery.filter { it.isDigit() || it == '+' }
            val uri = Uri.parse("tel:$digits")
            val dialIntent = Intent(Intent.ACTION_DIAL, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(dialIntent)
            AutomationResult(true, "Opened phone dialer for $digits")
        } catch (e: Exception) {
            AutomationResult(false, "Dialer launch failed: ${e.localizedMessage}")
        }
    }

    private fun encodeQuery(q: String): String = URLEncoder.encode(q, "UTF-8")
}
