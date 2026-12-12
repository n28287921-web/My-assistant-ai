package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.JarvisSettings
import com.example.data.MediaCommand
import com.example.data.ScreenSnapshot
import com.example.data.VolumeDirection
import com.example.ui.theme.LocalJarvisHudPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutomationScreen(
    settings: JarvisSettings,
    isAccessibilityConnected: Boolean,
    isAutoScrollRunning: Boolean,
    volumePercent: Int,
    screenSnapshot: ScreenSnapshot?,
    onOpenAccessibilitySettings: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onChangeAutoScrollInterval: (Int) -> Unit,
    onScrollUp: () -> Unit,
    onScrollDown: () -> Unit,
    onPrevVideo: () -> Unit,
    onNextVideo: () -> Unit,
    onMediaCommand: (MediaCommand) -> Unit,
    onVolumeChange: (VolumeDirection) -> Unit,
    onLaunchApp: (String) -> Unit,
    onSearchWeb: (String) -> Unit,
    onOpenSettingsTarget: (String) -> Unit,
    onAnalyzeScreen: () -> Unit,
    onRequestMediaUpload: (Uri, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val hud = LocalJarvisHudPalette.current
    var webQuery by remember { mutableStateOf("") }

    val mediaUploadPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                onRequestMediaUpload(uri, "External App")
            }
        }
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Accessibility Status Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (isAccessibilityConnected) hud.success else hud.warning
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccessibilityNew,
                            contentDescription = "Accessibility Service Status",
                            tint = if (isAccessibilityConnected) hud.success else hud.warning,
                            modifier = Modifier.size(30.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isAccessibilityConnected) {
                                    "Touch & Screen Automation: CONNECTED"
                                } else {
                                    "Touch & Screen Automation: DISABLED"
                                },
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (isAccessibilityConnected) {
                                    "Gesture scrolling, button clicking, and live screen reading are active."
                                } else {
                                    "Enable 'Jarvis AI Touch & Screen Control' in Android Accessibility Settings."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenAccessibilitySettings,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("automation_accessibility_button")
                        ) {
                            Text(if (isAccessibilityConnected) "Manage" else "Enable")
                        }
                    }
                }
            }

            // Automatic Video Control (YouTube Shorts & Instagram Reels)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, hud.hudBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Automatic Video Control",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Hands-free YouTube Shorts & Instagram Reels",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = onToggleAutoScroll,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isAutoScrollRunning) hud.danger else MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("toggle_autoscroll_button")
                            ) {
                                Icon(
                                    imageVector = if (isAutoScrollRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = "Toggle Auto-Scroll"
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(if (isAutoScrollRunning) "Stop" else "Auto-Scroll")
                            }
                        }

                        // Interval selector
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "INTERVAL:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            listOf(5, 8, 12, 15).forEach { sec ->
                                FilterChip(
                                    selected = settings.autoScrollIntervalSec == sec,
                                    onClick = { onChangeAutoScrollInterval(sec) },
                                    label = { Text("${sec}s") },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("interval_${sec}s_chip")
                                )
                            }
                        }

                        // Manual Gesture & Media Deck
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onScrollUp,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("gesture_scroll_up")
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Scroll Up")
                            }
                            OutlinedButton(
                                onClick = onScrollDown,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("gesture_scroll_down")
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Scroll Down")
                            }
                            OutlinedButton(
                                onClick = onPrevVideo,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("gesture_prev_video")
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Prev Video")
                            }
                            OutlinedButton(
                                onClick = onNextVideo,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("gesture_next_video")
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Next Video")
                            }
                            OutlinedButton(
                                onClick = { onMediaCommand(MediaCommand.PLAY_PAUSE) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("media_play_pause")
                            ) {
                                Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Play / Pause")
                            }
                        }

                        // Volume Control Row
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "MEDIA VOLUME: $volumePercent%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onVolumeChange(VolumeDirection.DOWN) },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("volume_down_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.VolumeDown, contentDescription = "Volume Down")
                                        Text("- Vol")
                                    }
                                    OutlinedButton(
                                        onClick = { onVolumeChange(VolumeDirection.UP) },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("volume_up_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Volume Up")
                                        Text("+ Vol")
                                    }
                                }
                            }
                            LinearProgressIndicator(
                                progress = { (volumePercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // App Launcher & Web Search
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, hud.hudBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Phone App & Web Automation",
                            style = MaterialTheme.typography.titleMedium
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onLaunchApp("YouTube") },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("launch_youtube_button")
                            ) {
                                Icon(Icons.Rounded.SlowMotionVideo, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("YouTube")
                            }
                            OutlinedButton(
                                onClick = { onLaunchApp("WhatsApp") },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("launch_whatsapp_button")
                            ) {
                                Icon(Icons.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("WhatsApp")
                            }
                            OutlinedButton(
                                onClick = { onLaunchApp("Instagram") },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("launch_instagram_button")
                            ) {
                                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Instagram")
                            }
                            OutlinedButton(
                                onClick = { onLaunchApp("Chrome") },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("launch_chrome_button")
                            ) {
                                Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Chrome")
                            }
                            OutlinedButton(
                                onClick = { onOpenSettingsTarget("wifi") },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("launch_settings_button")
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Wi-Fi Settings")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = webQuery,
                                onValueChange = { webQuery = it },
                                placeholder = { Text("Search the internet...") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("web_search_input")
                            )
                            Button(
                                onClick = {
                                    if (webQuery.isNotBlank()) {
                                        onSearchWeb(webQuery)
                                        webQuery = ""
                                    }
                                },
                                modifier = Modifier.heightIn(min = 52.dp).testTag("web_search_button")
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = "Search web")
                            }
                        }
                    }
                }
            }

            // Screen Understanding (OCR) & Authorized Media Upload
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, hud.hudBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Screen Understanding & Authorized Upload",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = screenSnapshot?.visibleText?.take(240)?.ifBlank { null }
                                ?: "Enable Accessibility Service to capture live screen text from YouTube, Reels, Chrome, or WhatsApp.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onAnalyzeScreen,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("analyze_screen_button")
                            ) {
                                Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Analyze Screen")
                            }

                            OutlinedButton(
                                onClick = {
                                    mediaUploadPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("upload_media_button")
                            ) {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text("Upload Media")
                            }
                        }
                    }
                }
            }
        }
    }
}
