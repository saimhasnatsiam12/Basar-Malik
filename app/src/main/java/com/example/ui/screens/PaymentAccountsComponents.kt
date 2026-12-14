package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BuildingProfileEntity
import com.example.i18n.AppStrings
import com.example.ui.theme.MonoFontFamily

val BkashColor = Color(0xFFE2136E)
val NagadColor = Color(0xFFEA580C)
val RocketColor = Color(0xFF7C3AED)
val BankColor = Color(0xFF09544F)

@Composable
fun PaymentAccountsCard(
    profile: BuildingProfileEntity?,
    isAdmin: Boolean,
    strings: AppStrings,
    onEditAccounts: () -> Unit,
    onCopied: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val hasBkash = !profile?.bkashNumber.isNullOrBlank()
    val hasNagad = !profile?.nagadNumber.isNullOrBlank()
    val hasRocket = !profile?.rocketNumber.isNullOrBlank()
    val hasBank = !profile?.bankDetails.isNullOrBlank()
    val hasAny = hasBkash || hasNagad || hasRocket || hasBank
    var showAccountsDetailDialog by remember { mutableStateOf(false) }

    val configuredNames = remember(profile, strings) {
        buildList {
            if (!profile?.bkashNumber.isNullOrBlank()) add(strings.methodBkash)
            if (!profile?.nagadNumber.isNullOrBlank()) add(strings.methodNagad)
            if (!profile?.rocketNumber.isNullOrBlank()) add(strings.methodRocket)
            if (!profile?.bankDetails.isNullOrBlank()) add(strings.methodBank)
        }.joinToString(" • ")
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { showAccountsDetailDialog = true }
            .testTag("payment_accounts_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.AccountBalanceWallet,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = strings.paymentNumbersTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (hasAny) {
                            "$configuredNames • ${strings.tapForDetailsHint}"
                        } else {
                            if (isAdmin) strings.noPaymentNumbersAdminHint else strings.noPaymentNumbersTenantHint
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasAny) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isAdmin) {
                    OutlinedButton(
                        onClick = onEditAccounts,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("edit_payment_accounts_btn")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (hasAny) strings.edit else strings.setupPaymentNumbersBtn,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = strings.tapForDetailsHint,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (showAccountsDetailDialog) {
        AlertDialog(
            onDismissRequest = { showAccountsDetailDialog = false },
            modifier = Modifier.testTag("payment_accounts_dialog"),
            title = {
                Text(
                    text = strings.paymentNumbersTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!hasAny) {
                        Text(
                            text = if (isAdmin) strings.noPaymentNumbersAdminHint else strings.noPaymentNumbersTenantHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        if (hasBkash) {
                            WalletAccountRow(
                                label = strings.methodBkash,
                                accountType = profile?.bkashType ?: "Personal",
                                number = profile?.bkashNumber.orEmpty(),
                                accent = BkashColor,
                                onCopy = {
                                    clipboard.setText(AnnotatedString(profile?.bkashNumber.orEmpty()))
                                    onCopied("${strings.methodBkash} ${strings.copiedLabel}")
                                }
                            )
                        }
                        if (hasNagad) {
                            WalletAccountRow(
                                label = strings.methodNagad,
                                accountType = profile?.nagadType ?: "Personal",
                                number = profile?.nagadNumber.orEmpty(),
                                accent = NagadColor,
                                onCopy = {
                                    clipboard.setText(AnnotatedString(profile?.nagadNumber.orEmpty()))
                                    onCopied("${strings.methodNagad} ${strings.copiedLabel}")
                                }
                            )
                        }
                        if (hasRocket) {
                            WalletAccountRow(
                                label = strings.methodRocket,
                                accountType = profile?.rocketType ?: "Personal",
                                number = profile?.rocketNumber.orEmpty(),
                                accent = RocketColor,
                                onCopy = {
                                    clipboard.setText(AnnotatedString(profile?.rocketNumber.orEmpty()))
                                    onCopied("${strings.methodRocket} ${strings.copiedLabel}")
                                }
                            )
                        }
                        if (hasBank) {
                            WalletAccountRow(
                                label = strings.methodBank,
                                accountType = "",
                                number = profile?.bankDetails.orEmpty(),
                                accent = BankColor,
                                onCopy = {
                                    clipboard.setText(AnnotatedString(profile?.bankDetails.orEmpty()))
                                    onCopied("${strings.methodBank} ${strings.copiedLabel}")
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showAccountsDetailDialog = false },
                    modifier = Modifier.testTag("close_payment_accounts_dialog_btn")
                ) {
                    Text(strings.close)
                }
            },
            dismissButton = if (isAdmin) {
                {
                    TextButton(
                        onClick = {
                            showAccountsDetailDialog = false
                            onEditAccounts()
                        }
                    ) {
                        Text(if (hasAny) strings.edit else strings.setupPaymentNumbersBtn)
                    }
                }
            } else {
                null
            }
        )
    }
}

@Composable
private fun WalletAccountRow(
    label: String,
    accountType: String,
    number: String,
    accent: Color,
    onCopy: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.08f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent
                ) {
                    Text(
                        text = label,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = number,
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                    if (accountType.isNotBlank()) {
                        Text(
                            text = accountType,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            IconButton(onClick = onCopy) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copy $label",
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaymentAccountsSetupDialog(
    initial: BuildingProfileEntity?,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onSave: (
        buildingName: String,
        bkashNumber: String,
        bkashType: String,
        nagadNumber: String,
        nagadType: String,
        rocketNumber: String,
        rocketType: String,
        bankDetails: String
    ) -> Unit
) {
    var buildingName by remember { mutableStateOf(initial?.buildingName ?: "Basar Malik") }
    var bkashNumber by remember { mutableStateOf(initial?.bkashNumber ?: "") }
    var bkashType by remember { mutableStateOf(initial?.bkashType ?: "Personal") }
    var nagadNumber by remember { mutableStateOf(initial?.nagadNumber ?: "") }
    var nagadType by remember { mutableStateOf(initial?.nagadType ?: "Personal") }
    var rocketNumber by remember { mutableStateOf(initial?.rocketNumber ?: "") }
    var rocketType by remember { mutableStateOf(initial?.rocketType ?: "Personal") }
    var bankDetails by remember { mutableStateOf(initial?.bankDetails ?: "") }

    val accountTypes = listOf("Personal", "Merchant", "Agent")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.paymentNumbersTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = buildingName,
                    onValueChange = { buildingName = it },
                    label = { Text(strings.buildingNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                HorizontalDivider()

                WalletInputSection(
                    title = strings.methodBkash,
                    accent = BkashColor,
                    number = bkashNumber,
                    onNumberChange = { bkashNumber = it },
                    type = bkashType,
                    onTypeChange = { bkashType = it },
                    accountTypes = accountTypes,
                    hint = "+88017XXXXXXXX",
                    testTagPrefix = "bkash"
                )

                WalletInputSection(
                    title = strings.methodNagad,
                    accent = NagadColor,
                    number = nagadNumber,
                    onNumberChange = { nagadNumber = it },
                    type = nagadType,
                    onTypeChange = { nagadType = it },
                    accountTypes = accountTypes,
                    hint = "+88018XXXXXXXX",
                    testTagPrefix = "nagad"
                )

                WalletInputSection(
                    title = strings.methodRocket,
                    accent = RocketColor,
                    number = rocketNumber,
                    onNumberChange = { rocketNumber = it },
                    type = rocketType,
                    onTypeChange = { rocketType = it },
                    accountTypes = accountTypes,
                    hint = "+88019XXXXXXXX",
                    testTagPrefix = "rocket"
                )

                OutlinedTextField(
                    value = bankDetails,
                    onValueChange = { bankDetails = it },
                    label = { Text(strings.bankDetailsOptionalLabel) },
                    placeholder = { Text("Dutch-Bangla / City Bank A/C...") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        buildingName,
                        bkashNumber,
                        bkashType,
                        nagadNumber,
                        nagadType,
                        rocketNumber,
                        rocketType,
                        bankDetails
                    )
                },
                modifier = Modifier.testTag("save_payment_accounts_btn")
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WalletInputSection(
    title: String,
    accent: Color,
    number: String,
    onNumberChange: (String) -> Unit,
    type: String,
    onTypeChange: (String) -> Unit,
    accountTypes: List<String>,
    hint: String,
    testTagPrefix: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            OutlinedTextField(
                value = number,
                onValueChange = onNumberChange,
                placeholder = { Text(hint) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_number_input")
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                accountTypes.forEach { t ->
                    FilterChip(
                        selected = type == t,
                        onClick = { onTypeChange(t) },
                        label = { Text(t, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }
    }
}
