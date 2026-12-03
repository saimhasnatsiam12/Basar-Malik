package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.BuildingProfileEntity
import com.example.data.local.UserEntity
import com.example.data.model.UserRole
import com.example.i18n.AppLanguage
import com.example.i18n.AppStrings
import com.example.ui.theme.MonoFontFamily

@Composable
fun SettingsDialog(
    currentUser: UserEntity,
    buildingProfile: BuildingProfileEntity?,
    language: AppLanguage,
    backendUrl: String,
    isCloudSynced: Boolean,
    backendTestStatus: String?,
    hasNotificationPermission: Boolean,
    strings: AppStrings,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSaveBackendUrl: (String) -> Unit,
    onSyncNow: () -> Unit,
    onLinkBuildingToServer: (password: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    onOpenPaymentAccounts: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRunReminderCheck: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    var urlInput by remember(backendUrl) { mutableStateOf(backendUrl) }
    var showLinkDialog by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.settingsTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column {
                    Text(currentUser.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "${currentUser.phone} • ${if (currentUser.role == UserRole.ADMIN) strings.roleAdmin else strings.roleTenant}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!buildingProfile?.inviteCode.isNullOrBlank()) {
                        Text(
                            text = "${buildingProfile?.buildingName ?: strings.appName} • Code: ${buildingProfile?.inviteCode}",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (currentUser.role == UserRole.ADMIN) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenPaymentAccounts()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.paymentNumbersTitle)
                    }
                }

                HorizontalDivider()

                Text(strings.languageLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = language == AppLanguage.ENGLISH,
                        onClick = { onSelectLanguage(AppLanguage.ENGLISH) },
                        label = { Text(strings.english) }
                    )
                    FilterChip(
                        selected = language == AppLanguage.BENGALI,
                        onClick = { onSelectLanguage(AppLanguage.BENGALI) },
                        label = { Text(strings.bengali) }
                    )
                }

                HorizontalDivider()

                Text(strings.notificationsTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                if (!hasNotificationPermission) {
                    OutlinedButton(
                        onClick = onRequestNotificationPermission,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null)
                        Spacer(Modifier.height(4.dp))
                        Text(strings.enableNotifications)
                    }
                } else {
                    Text(
                        strings.notificationsEnabled,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (currentUser.role == UserRole.ADMIN) {
                    OutlinedButton(
                        onClick = onRunReminderCheck,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.runReminderCheck)
                    }
                }

                HorizontalDivider()

                Text(strings.serverConnectionTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text(strings.serverUrlLabel) },
                    placeholder = { Text(strings.serverUrlHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    strings.onDeviceModeHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!backendTestStatus.isNullOrBlank()) {
                    Text(
                        text = backendTestStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (backendTestStatus.startsWith("Connected")) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.secondary
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onSaveBackendUrl(urlInput) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (urlInput.isBlank()) strings.save else "${strings.save} & Test")
                    }
                    if (backendUrl.isNotBlank() && isCloudSynced) {
                        OutlinedButton(
                            onClick = onSyncNow,
                            modifier = Modifier.weight(0.8f)
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.syncNowBtn)
                        }
                    }
                }
                if (currentUser.role == UserRole.ADMIN && backendUrl.isNotBlank() && !isCloudSynced) {
                    Button(
                        onClick = { showLinkDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.linkServerNowBtn)
                    }
                }

                HorizontalDivider()

                Button(
                    onClick = {
                        onDismiss()
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                    Text("  ${strings.signOut}")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )

    if (showLinkDialog) {
        var adminPass by remember { mutableStateOf("") }
        var linkError by remember { mutableStateOf<String?>(null) }
        var linking by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!linking) showLinkDialog = false },
            title = { Text(strings.linkBuildingDialogTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.linkBuildingDialogSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = adminPass,
                        onValueChange = {
                            adminPass = it
                            linkError = null
                        },
                        label = { Text(strings.password) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!linkError.isNullOrBlank()) {
                        Text(
                            text = linkError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !linking,
                    onClick = {
                        linking = true
                        onLinkBuildingToServer(adminPass) { ok, err ->
                            linking = false
                            if (ok) {
                                showLinkDialog = false
                            } else {
                                linkError = err
                            }
                        }
                    }
                ) {
                    Text(strings.linkServerNowBtn)
                }
            },
            dismissButton = {
                TextButton(enabled = !linking, onClick = { showLinkDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}
