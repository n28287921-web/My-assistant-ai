package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.PendingSensitiveAction
import com.example.ui.theme.LocalJarvisHudPalette

@Composable
fun SecurityConfirmationDialog(
    action: PendingSensitiveAction,
    onAuthorize: () -> Unit,
    onCancel: () -> Unit
) {
    val hud = LocalJarvisHudPalette.current

    AlertDialog(
        onDismissRequest = onCancel,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = "Security Confirmation",
                tint = hud.warning,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = action.title,
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = action.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "TARGET: ${action.targetApp}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (!action.recipient.isNullOrBlank()) {
                            Text(
                                text = "RECIPIENT: ${action.recipient}",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        if (!action.payloadText.isNullOrBlank()) {
                            Text(
                                text = "\"${action.payloadText}\"",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (!action.mediaUriString.isNullOrBlank()) {
                            Text(
                                text = "Selected photo/video ready to share via system sheet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onAuthorize,
                colors = ButtonDefaults.buttonColors(
                    containerColor = hud.success,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("confirm_sensitive_action_button")
            ) {
                Text("Authorize")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.testTag("cancel_sensitive_action_button")
            ) {
                Text("Cancel")
            }
        }
    )
}
