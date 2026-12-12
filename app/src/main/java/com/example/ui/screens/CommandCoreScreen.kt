package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AssistantLanguage
import com.example.data.JarvisSettings
import com.example.data.ScreenSnapshot
import com.example.data.VoicePhase
import com.example.data.local.ChatMessageEntity
import com.example.ui.AiUiState
import com.example.ui.components.JarvisVoiceOrb
import com.example.ui.theme.LocalJarvisHudPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommandCoreScreen(
    settings: JarvisSettings,
    voicePhase: VoicePhase,
    voiceRmsDb: Float,
    partialTranscript: String,
    aiUiState: AiUiState,
    latestModelMessage: ChatMessageEntity?,
    isAccessibilityConnected: Boolean,
    isAutoScrollRunning: Boolean,
    screenSnapshot: ScreenSnapshot?,
    onMicOrbClick: () -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onStartAutomation: () -> Unit,
    onStopAutomation: () -> Unit,
    onSubmitCommand: (String) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenChatTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hud = LocalJarvisHudPalette.current
    var quickCommandText by remember { mutableStateOf("") }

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
            // Futuristic JARVIS Core Hero Banner + Voice Orb
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, hud.hudBorder),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(id = R.drawable.jarvis_core_banner_1797073693677),
                            contentDescription = "Jarvis AI neural holographic backdrop",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .matchParentSize()
                                .alpha(if (hud.isDark) 0.42f else 0.16f)
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(
                                        text = when (voicePhase) {
                                            VoicePhase.IDLE -> "CORE STANDBY"
                                            VoicePhase.STANDBY_WAKE -> "WAKE: HEY JARVIS"
                                            VoicePhase.LISTENING_COMMAND -> "LISTENING..."
                                            VoicePhase.THINKING -> "GEMINI THINKING"
                                            VoicePhase.SPEAKING -> "SPEAKING"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }

                                Surface(
                                    color = if (isAccessibilityConnected) {
                                        hud.success.copy(alpha = 0.18f)
                                    } else {
                                        hud.warning.copy(alpha = 0.18f)
                                    },
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(
                                        text = if (isAccessibilityConnected) "TOUCH: READY" else "TOUCH: SETUP",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isAccessibilityConnected) hud.success else hud.warning,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            JarvisVoiceOrb(
                                phase = voicePhase,
                                rmsNormalized = voiceRmsDb,
                                onClick = onMicOrbClick
                            )

                            Text(
                                text = if (settings.language == AssistantLanguage.HINDI) {
                                    "बोलने के लिए टैप करें या कहें \"Hey JARVIS\""
                                } else {
                                    "Tap core to speak or arm \"Hey JARVIS\""
                                },
                                style = MaterialTheme.typography.titleMedium
                            )

                            AnimatedVisibility(visible = partialTranscript.isNotBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "“$partialTranscript”",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            // Always-Ready Wake Word Switch
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Hearing,
                                            contentDescription = "Always ready Hey Jarvis wake mode",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column {
                                            Text(
                                                text = "Always-Ready \"Hey JARVIS\"",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = if (settings.wakeWordEnabled) {
                                                    "Hands-free wake listener active"
                                                } else {
                                                    "Tap to arm background wake mic"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = settings.wakeWordEnabled,
                                        onCheckedChange = onToggleWakeWord,
                                        modifier = Modifier.testTag("wake_word_switch")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Start & Stop Automation Action Pair
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onStartAutomation,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isAutoScrollRunning) hud.success else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("start_automation_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Start Automation",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = if (isAutoScrollRunning) "Auto-Scroll ON" else "Start Automation",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onStopAutomation,
                        border = BorderStroke(1.dp, hud.danger),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = hud.danger),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("stop_automation_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Stop Automation",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = "Stop Automation",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Accessibility Quick Setup Banner if disabled
            if (!isAccessibilityConnected) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        border = BorderStroke(1.dp, hud.warning.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccessibilityNew,
                                contentDescription = "Accessibility Permission",
                                tint = hud.warning,
                                modifier = Modifier.size(28.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Enable Touch & Screen Control",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Grant Accessibility permission for auto-scrolling Reels/Shorts, screen reading, and voice taps.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = onOpenAccessibilitySettings,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("enable_accessibility_button")
                            ) {
                                Text("Enable")
                            }
                        }
                    }
                }
            }

            // Quick Command Input Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = quickCommandText,
                        onValueChange = { quickCommandText = it },
                        placeholder = {
                            Text(
                                text = if (settings.language == AssistantLanguage.HINDI) {
                                    "कमांड लिखें या कुछ भी पूछें..."
                                } else {
                                    "Type a command or ask Gemini anything..."
                                }
                            )
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hud_command_input")
                    )
                    IconButton(
                        onClick = {
                            if (quickCommandText.isNotBlank()) {
                                val text = quickCommandText
                                quickCommandText = ""
                                onSubmitCommand(text)
                            }
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.primary)
                            .testTag("hud_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send command",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }

            // Live Gemini Answer / Stream Card
            item {
                val activeText = when (aiUiState) {
                    is AiUiState.Loading -> "Jarvis is thinking..."
                    is AiUiState.Streaming -> aiUiState.text
                    is AiUiState.Error -> "Error: ${aiUiState.message}"
                    AiUiState.Idle -> latestModelMessage?.text
                }
                if (!activeText.isNullOrBlank()) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (aiUiState is AiUiState.Error) hud.danger else hud.hudBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = "Gemini Response",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "JARVIS RESPONSE",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                AssistChip(
                                    onClick = onOpenChatTab,
                                    label = { Text("Full Chat") },
                                    modifier = Modifier.testTag("open_full_chat_chip")
                                )
                            }
                            Text(
                                text = activeText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (aiUiState is AiUiState.Error) hud.danger else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Bilingual Quick Command Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (settings.language == AssistantLanguage.HINDI) {
                            "त्वरित वॉइस और ऑटोमेशन कमांड"
                        } else {
                            "QUICK VOICE & AUTOMATION COMMANDS"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val chips = if (settings.language == AssistantLanguage.HINDI) {
                        listOf(
                            "यूट्यूब खोलो",
                            "ऑटो स्क्रॉल शुरू करो",
                            "नीचे स्क्रॉल करो",
                            "स्क्रीन पढ़ो",
                            "आवाज़ बढ़ाओ",
                            "आज की मुख्य टेक न्यूज़ हिंदी में बताओ"
                        )
                    } else {
                        listOf(
                            "Open YouTube",
                            "Start auto scroll",
                            "Scroll down",
                            "Read screen",
                            "Volume up",
                            "Summarize AI trends today"
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        chips.forEachIndexed { index, label ->
                            AssistChip(
                                onClick = { onSubmitCommand(label) },
                                label = { Text(label) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (index == chips.lastIndex) Icons.Rounded.Translate else Icons.Rounded.VolumeUp,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("quick_chip_$index")
                            )
                        }
                    }
                }
            }

            // Live Screen Telemetry Card
            if (screenSnapshot != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "ACTIVE SCREEN: ${screenSnapshot.appLabel.uppercase()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = screenSnapshot.visibleText.ifBlank { "No text elements captured yet." },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
