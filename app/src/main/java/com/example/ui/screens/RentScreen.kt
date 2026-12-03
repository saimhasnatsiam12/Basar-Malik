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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Undo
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.RentPaymentEntity
import com.example.data.local.UserEntity
import com.example.data.model.InvoiceWithDetails
import com.example.data.model.PaymentMethod
import com.example.data.model.UserRole
import com.example.data.security.DateUtils
import com.example.i18n.AppStrings
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InvoiceStatusBadge
import com.example.ui.components.MonthPickerBar
import com.example.ui.theme.MonoFontFamily

@Composable
fun RentScreen(
    currentUser: UserEntity,
    selectedMonth: String,
    isBengali: Boolean,
    invoices: List<InvoiceWithDetails>,
    strings: AppStrings,
    onShiftMonth: (Int) -> Unit,
    onGenerateMonthInvoices: () -> Unit,
    onRecordPayment: (invoiceId: Long, amount: Long, method: PaymentMethod, txRef: String, onDone: () -> Unit) -> Unit,
    onReversePayment: (paymentId: Long, reason: String, onDone: () -> Unit) -> Unit,
    onAddUtilityCharge: (invoiceId: Long, label: String, amount: Long, onDone: () -> Unit) -> Unit,
    onUpdateAmountDue: (invoiceId: Long, newAmountDue: Long, newDueDate: String, onDone: () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val isAdmin = currentUser.role == UserRole.ADMIN
    var paymentTarget by remember { mutableStateOf<InvoiceWithDetails?>(null) }
    var utilityTarget by remember { mutableStateOf<InvoiceWithDetails?>(null) }
    var editAmountTarget by remember { mutableStateOf<InvoiceWithDetails?>(null) }
    var reversalTarget by remember { mutableStateOf<RentPaymentEntity?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        MonthPickerBar(
            selectedMonth = selectedMonth,
            isBengali = isBengali,
            onPrevMonth = { onShiftMonth(-1) },
            onNextMonth = { onShiftMonth(1) }
        )
        Spacer(Modifier.height(12.dp))

        if (isAdmin && invoices.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onGenerateMonthInvoices,
                    modifier = Modifier.testTag("sync_month_invoices_btn")
                ) {
                    Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.generateMonthInvoices)
                }
            }
        }

        if (invoices.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Default.ReceiptLong,
                title = strings.noInvoicesTitle,
                subtitle = strings.noInvoicesHint,
                action = if (isAdmin) {
                    {
                        Button(
                            onClick = onGenerateMonthInvoices,
                            modifier = Modifier.testTag("generate_invoices_empty_btn")
                        ) {
                            Text(strings.generateMonthInvoices)
                        }
                    }
                } else null
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(invoices, key = { it.invoice.id }) { details ->
                    InvoiceCard(
                        details = details,
                        isAdmin = isAdmin,
                        strings = strings,
                        onRecordPayment = { paymentTarget = details },
                        onAddUtility = { utilityTarget = details },
                        onEditAmountDue = { editAmountTarget = details },
                        onReversePayment = { payment -> reversalTarget = payment }
                    )
                }
            }
        }
    }

    paymentTarget?.let { target ->
        RecordPaymentDialog(
            details = target,
            strings = strings,
            onDismiss = { paymentTarget = null },
            onConfirm = { amount, method, ref ->
                onRecordPayment(target.invoice.id, amount, method, ref) {
                    paymentTarget = null
                }
            }
        )
    }

    utilityTarget?.let { target ->
        AddUtilityDialog(
            details = target,
            strings = strings,
            onDismiss = { utilityTarget = null },
            onConfirm = { label, amount ->
                onAddUtilityCharge(target.invoice.id, label, amount) {
                    utilityTarget = null
                }
            }
        )
    }

    editAmountTarget?.let { target ->
        EditAmountDueDialog(
            details = target,
            strings = strings,
            onDismiss = { editAmountTarget = null },
            onConfirm = { newAmount, newDueDate ->
                onUpdateAmountDue(target.invoice.id, newAmount, newDueDate) {
                    editAmountTarget = null
                }
            }
        )
    }

    reversalTarget?.let { payment ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reversalTarget = null },
            title = { Text(strings.reversePayment, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${DateUtils.formatBdt(payment.amount)} (${payment.method.name} • ${payment.transactionRef})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = MonoFontFamily
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(strings.reversalReason) },
                        placeholder = { Text(strings.reversalReasonHint) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = reason.isNotBlank(),
                    onClick = {
                        onReversePayment(payment.id, reason) { reversalTarget = null }
                    }
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { reversalTarget = null }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun InvoiceCard(
    details: InvoiceWithDetails,
    isAdmin: Boolean,
    strings: AppStrings,
    onRecordPayment: () -> Unit,
    onAddUtility: () -> Unit,
    onEditAmountDue: () -> Unit,
    onReversePayment: (RentPaymentEntity) -> Unit
) {
    var expanded by remember { mutableStateOf(!isAdmin) }
    val reversedIds = remember(details.payments) {
        details.payments.mapNotNull { it.reversedPaymentId }.toSet()
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("invoice_card_${details.tenancy.flatNumber}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = details.tenancy.flatNumber,
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = details.tenant.fullName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${strings.dueDateLabel}: ${details.invoice.dueDate}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InvoiceStatusBadge(status = details.computedStatus, strings = strings)
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Toggle details"
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AmountColumn(label = strings.amountDue, amount = details.invoice.amountDue)
                AmountColumn(label = strings.totalPaid, amount = details.totalPaid, color = Color(0xFF15803D))
                AmountColumn(
                    label = strings.remaining,
                    amount = details.balanceRemaining,
                    color = if (details.balanceRemaining > 0) MaterialTheme.colorScheme.error else Color(0xFF15803D)
                )
            }

            if (isAdmin) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onRecordPayment,
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("record_payment_btn_${details.tenancy.flatNumber}"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.recordPayment)
                    }
                    OutlinedButton(
                        onClick = onAddUtility,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.addUtilityCharge, maxLines = 1)
                    }
                    IconButton(
                        onClick = onEditAmountDue,
                        modifier = Modifier.testTag("edit_amount_due_btn_${details.tenancy.flatNumber}")
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = strings.editAmountDue,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (expanded) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                Spacer(Modifier.height(10.dp))

                if (details.lineItems.isNotEmpty()) {
                    Text(
                        text = strings.lineItemsTitle,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    details.lineItems.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(item.label, style = MaterialTheme.typography.bodySmall)
                            Text(
                                DateUtils.formatBdt(item.amount),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = MonoFontFamily
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = strings.paymentHistory,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(6.dp))

                if (details.payments.isEmpty()) {
                    Text(
                        text = strings.noHistoryYet,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        details.payments.forEach { payment ->
                            val isReversal = payment.amount < 0L || payment.reversedPaymentId != null
                            val alreadyReversed = reversedIds.contains(payment.id)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = DateUtils.formatBdt(payment.amount),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isReversal) MaterialTheme.colorScheme.error else Color(0xFF15803D)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = methodLabel(payment.method, strings),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (isReversal) {
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = "(${strings.reversalEntryTag})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            } else if (alreadyReversed) {
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = "(${strings.reversedTag})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Ref: ${payment.transactionRef} • ${DateUtils.formatDateTime(payment.createdAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (!payment.reversalReason.isNullOrBlank()) {
                                            Text(
                                                text = "${strings.reversalReason}: ${payment.reversalReason}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                    if (isAdmin && !isReversal && !alreadyReversed) {
                                        TextButton(onClick = { onReversePayment(payment) }) {
                                            Icon(
                                                Icons.Default.Undo,
                                                contentDescription = strings.reversePayment,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(strings.reversePayment, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AmountColumn(label: String, amount: Long, color: Color = MaterialTheme.colorScheme.onSurface) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = DateUtils.formatBdt(amount),
            style = MaterialTheme.typography.titleSmall,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

private fun methodLabel(method: PaymentMethod, strings: AppStrings): String = when (method) {
    PaymentMethod.CASH -> strings.methodCash
    PaymentMethod.BKASH -> strings.methodBkash
    PaymentMethod.NAGAD -> strings.methodNagad
    PaymentMethod.BANK -> strings.methodBank
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecordPaymentDialog(
    details: InvoiceWithDetails,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onConfirm: (amount: Long, method: PaymentMethod, txRef: String) -> Unit
) {
    var amountText by remember {
        mutableStateOf(
            (if (details.balanceRemaining > 0L) details.balanceRemaining else details.invoice.amountDue).toString()
        )
    }
    var method by remember { mutableStateOf(PaymentMethod.BKASH) }
    var txRef by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.recordPayment} (${details.tenancy.flatNumber})", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = details.tenant.fullName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter(Char::isDigit) },
                    label = { Text(strings.amountBdt) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(strings.paymentMethod, style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PaymentMethod.entries.forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(methodLabel(m, strings)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = txRef,
                    onValueChange = { txRef = it },
                    label = { Text(strings.transactionRef) },
                    placeholder = { Text(strings.transactionRefHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toLongOrNull() ?: 0L
                    onConfirm(amt, method, txRef)
                }
            ) { Text(strings.save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
private fun AddUtilityDialog(
    details: InvoiceWithDetails,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onConfirm: (label: String, amount: Long) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.addUtilityCharge} (${details.tenancy.flatNumber})", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(strings.utilityLabel) },
                    placeholder = { Text(strings.utilityLabelHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter(Char::isDigit) },
                    label = { Text(strings.amountBdt) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = label.isNotBlank() && (amountText.toLongOrNull() ?: 0L) > 0L,
                onClick = { onConfirm(label, amountText.toLongOrNull() ?: 0L) }
            ) { Text(strings.save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
private fun EditAmountDueDialog(
    details: InvoiceWithDetails,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onConfirm: (newAmountDue: Long, newDueDate: String) -> Unit
) {
    var amountText by remember { mutableStateOf(details.invoice.amountDue.toString()) }
    var dueDateText by remember { mutableStateOf(details.invoice.dueDate) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.editAmountDue} (${details.tenancy.flatNumber})", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = details.tenant.fullName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter(Char::isDigit) },
                    label = { Text(strings.newAmountDueBdt) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_amount_due_input")
                )
                OutlinedTextField(
                    value = dueDateText,
                    onValueChange = { dueDateText = it },
                    label = { Text(strings.dueDateLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val parsedAmount = amountText.toLongOrNull()
            Button(
                enabled = parsedAmount != null && parsedAmount >= 0L,
                onClick = { onConfirm(parsedAmount ?: 0L, dueDateText) },
                modifier = Modifier.testTag("save_amount_due_btn")
            ) { Text(strings.save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
