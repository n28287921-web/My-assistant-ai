package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.JarvisSettings
import com.example.data.local.AutomationLogEntity
import com.example.ui.theme.LocalJarvisHudPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SecurityScreen(
    settings: JarvisSettings,
    userDisplayName: String,
    userEmail: String?,
    cloudSyncError: String?,
    auditLogs: List<AutomationLogEntity>,
    onToggleConfirmSend: (Boolean) -> Unit,
    onToggleConfirmUpload: (Boolean) -> Unit,
    onToggleConfirmCallDelete: (Boolean) -> Unit,
    onToggleSpeakResponses: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hud = LocalJarvisHudPalette.current
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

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
            // Google Account & Cloud Firestore Sync Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (cloudSyncError == null) hud.success.copy(alpha = 0.6f) else hud.danger
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccountCircle,
                                    contentDescription = "Signed in Google Account",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Column {
                                    Text(
                                        text = userDisplayName,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = userEmail ?: "Google Authenticated",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onSignOut,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = "Sign out",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Sign Out")
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = "Cloud Firestore Sync",
                                tint = if (cloudSyncError == null) hud.success else hud.danger,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = cloudSyncError
                                    ?: "Cloud Firestore & App Check active — chat memory, language, and audit trail sync privately to your account.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (cloudSyncError == null) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    hud.danger
                                }
                            )
                        }
                    }
                }
            }

            // Security Guardrails Card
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = "Security Guardrails",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Zero-Silent-Action Security",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }

                        SecurityToggleRow(
                            title = "Confirm before sending messages",
                            subtitle = "Requires approval before WhatsApp/SMS draft or typing",
                            checked = settings.confirmBeforeSend,
                            onCheckedChange = onToggleConfirmSend,
                            testTag = "toggle_confirm_send"
                        )
                        SecurityToggleRow(
                            title = "Confirm before uploading photos/videos",
                            subtitle = "Requires approval before sharing selected media",
                            checked = settings.confirmBeforeUpload,
                            onCheckedChange = onToggleConfirmUpload,
                            testTag = "toggle_confirm_upload"
                        )
                        SecurityToggleRow(
                            title = "Confirm before calls or clearing data",
                            subtitle = "Protects dialing and conversation memory deletion",
                            checked = settings.confirmBeforeCallOrDelete,
                            onCheckedChange = onToggleConfirmCallDelete,
                            testTag = "toggle_confirm_call_delete"
                        )
                        SecurityToggleRow(
                            title = "Speak AI responses aloud (TTS)",
                            subtitle = "Natural English & Hindi voice feedback",
                            checked = settings.speakResponses,
                            onCheckedChange = onToggleSpeakResponses,
                            testTag = "toggle_speak_responses"
                        )
                    }
                }
            }

            // Release APK Build Instructions Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, hud.hudBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Build,
                                contentDescription = "Release Build Instructions",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = "Signed Release APK Instructions",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Text(
                            text = "1. Export project or run in Android Studio (AGP 9 / Java 11+).\n" +
                                "2. Generate keystore: keytool -genkey -v -keystore my-upload-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload\n" +
                                "3. Set KEYSTORE_PATH, STORE_PASSWORD, KEY_PASSWORD env vars.\n" +
                                "4. Run ./gradlew :app:assembleRelease (APK) or :app:bundleRelease (AAB).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Audit Log Header
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "CLOUD ACTION AUDIT LOG",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (auditLogs.isEmpty()) {
                item {
                    Text(
                        text = "No actions logged yet. Voice commands, gestures, and confirmations sync here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(auditLogs, key = { it.id }) { log ->
                    val statusColor = when (log.status) {
                        "EXECUTED", "CONFIRMED" -> hud.success
                        "STOPPED" -> hud.danger
                        else -> hud.warning
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, hud.hudBorder),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "${log.category} • ${timeFormatter.format(Date(log.timestamp))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = log.summary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Surface(
                                color = statusColor.copy(alpha = 0.16f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = log.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SecurityToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
