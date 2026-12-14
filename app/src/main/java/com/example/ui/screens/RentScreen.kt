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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.example.data.local.RentPaymentEntity
import com.example.data.local.UserEntity
import com.example.data.model.InvoiceWithDetails
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.UserRole
import com.example.data.security.DateUtils
import com.example.i18n.AppStrings
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.InvoiceStatusBadge
import com.example.ui.components.MonthPickerBar
import com.example.ui.theme.MonoFontFamily
import java.util.UUID

private data class RentFlatGroupUi(
    val flatKey: String,
    val invoices: List<InvoiceWithDetails>
)

@Composable
fun RentScreen(
    currentUser: UserEntity,
    buildingProfile: BuildingProfileEntity?,
    selectedMonth: String,
    isBengali: Boolean,
    invoices: List<InvoiceWithDetails>,
    strings: AppStrings,
    onShiftMonth: (Int) -> Unit,
    onGenerateMonthInvoices: () -> Unit,
    onSavePaymentAccounts: (
        buildingName: String,
        bkashNumber: String,
        bkashType: String,
        nagadNumber: String,
        nagadType: String,
        rocketNumber: String,
        rocketType: String,
        bankDetails: String,
        onDone: () -> Unit
    ) -> Unit,
    onRecordPayment: (
        invoiceId: Long,
        amount: Long,
        method: PaymentMethod,
        txRef: String,
        senderPhone: String,
        clientRequestId: String,
        onResult: (Boolean, String?) -> Unit
    ) -> Unit,
    onSubmitSelfPayment: (
        amount: Long,
        method: PaymentMethod,
        txRef: String,
        senderPhone: String,
        clientRequestId: String,
        onResult: (Boolean, String?) -> Unit
    ) -> Unit,
    onApprovePayment: (paymentId: Long) -> Unit,
    onRejectPayment: (paymentId: Long, reason: String, onDone: () -> Unit) -> Unit,
    onReversePayment: (paymentId: Long, reason: String, onDone: () -> Unit) -> Unit,
    onAddUtilityCharge: (invoiceId: Long, label: String, amount: Long, onDone: () -> Unit) -> Unit,
    onUpdateAmountDue: (invoiceId: Long, newAmountDue: Long, newDueDate: String, onDone: () -> Unit) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isAdmin = currentUser.role == UserRole.ADMIN
    var showAccountsDialog by remember { mutableStateOf(false) }
    var selectedInvoiceId by remember { mutableStateOf<Long?>(null) }
    var paymentTarget by remember { mutableStateOf<InvoiceWithDetails?>(null) }
    var showSelfPayDialog by remember { mutableStateOf(false) }
    var utilityTarget by remember { mutableStateOf<InvoiceWithDetails?>(null) }
    var editAmountTarget by remember { mutableStateOf<InvoiceWithDetails?>(null) }
    var reversalTarget by remember { mutableStateOf<RentPaymentEntity?>(null) }
    var rejectTarget by remember { mutableStateOf<RentPaymentEntity?>(null) }

    val flatGroups = remember(invoices) {
        invoices
            .groupBy { it.tenancy.flatNumber.trim().uppercase().ifBlank { "-" } }
            .toSortedMap()
            .entries
            .map { (flatKey, list) ->
                RentFlatGroupUi(
                    flatKey = flatKey,
                    invoices = list.sortedBy { it.tenant.fullName.lowercase() }
                )
            }
    }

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

        LazyColumn(
            modifier = Modifier.testTag("rent_lazy_list"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            item {
                PaymentAccountsCard(
                    profile = buildingProfile,
                    isAdmin = isAdmin,
                    strings = strings,
                    onEditAccounts = { showAccountsDialog = true },
                    onCopied = onShowMessage
                )
            }

            if (isAdmin && invoices.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onGenerateMonthInvoices,
                            modifier = Modifier.testTag("sync_month_invoices_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.generateMonthInvoices)
                        }
                    }
                }
            }

            if (invoices.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        title = strings.noInvoicesTitle,
                        subtitle = strings.noInvoicesHint,
                        action = {
                            if (isAdmin) {
                                Button(
                                    onClick = onGenerateMonthInvoices,
                                    modifier = Modifier.testTag("generate_invoices_empty_btn")
                                ) {
                                    Text(strings.generateMonthInvoices)
                                }
                            } else {
                                Button(
                                    onClick = { showSelfPayDialog = true },
                                    modifier = Modifier.testTag("member_self_pay_empty_btn")
                                ) {
                                    Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(strings.submitMonthlyPaymentBtn)
                                }
                            }
                        }
                    )
                }
            } else {
                items(flatGroups, key = { it.flatKey }) { group ->
                    FlatRentGroupCard(
                        group = group,
                        strings = strings,
                        onSelectInvoice = { details -> selectedInvoiceId = details.invoice.id }
                    )
                }
            }
        }
    }

    val selectedInvoice = selectedInvoiceId?.let { id -> invoices.firstOrNull { it.invoice.id == id } }
    selectedInvoice?.let { details ->
        RentDetailsDialog(
            details = details,
            isAdmin = isAdmin,
            strings = strings,
            onDismiss = { selectedInvoiceId = null },
            onRecordOrSubmitPayment = { paymentTarget = details },
            onAddUtility = { utilityTarget = details },
            onEditAmountDue = { editAmountTarget = details },
            onApprovePayment = onApprovePayment,
            onRejectPayment = { p -> rejectTarget = p },
            onReversePayment = { p -> reversalTarget = p }
        )
    }

    if (showAccountsDialog && isAdmin) {
        PaymentAccountsSetupDialog(
            initial = buildingProfile,
            strings = strings,
            onDismiss = { showAccountsDialog = false },
            onSave = { name, bkash, bkashType, nagad, nagadType, rocket, rocketType, bank ->
                onSavePaymentAccounts(name, bkash, bkashType, nagad, nagadType, rocket, rocketType, bank) {
                    showAccountsDialog = false
                }
            }
        )
    }

    paymentTarget?.let { target ->
        RecordPaymentDialog(
            details = target,
            currentUser = currentUser,
            selectedMonth = selectedMonth,
            isBengali = isBengali,
            profile = buildingProfile,
            isAdmin = isAdmin,
            strings = strings,
            onCopied = onShowMessage,
            onDismiss = { paymentTarget = null },
            onConfirm = { amount, method, ref, senderPhone, clientReqId, onResult ->
                onRecordPayment(target.invoice.id, amount, method, ref, senderPhone, clientReqId) { ok, err ->
                    onResult(ok, err)
                    if (ok) paymentTarget = null
                }
            }
        )
    }

    if (showSelfPayDialog && !isAdmin) {
        RecordPaymentDialog(
            details = null,
            currentUser = currentUser,
            selectedMonth = selectedMonth,
            isBengali = isBengali,
            profile = buildingProfile,
            isAdmin = false,
            strings = strings,
            onCopied = onShowMessage,
            onDismiss = { showSelfPayDialog = false },
            onConfirm = { amount, method, ref, senderPhone, clientReqId, onResult ->
                onSubmitSelfPayment(amount, method, ref, senderPhone, clientReqId) { ok, err ->
                    onResult(ok, err)
                    if (ok) showSelfPayDialog = false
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

    rejectTarget?.let { payment ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectTarget = null },
            title = { Text(strings.rejectPaymentTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${DateUtils.formatBdt(payment.amount)} (${methodLabel(payment.method, strings)} • ${payment.transactionRef})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = MonoFontFamily
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(strings.rejectReasonLabel) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = { onRejectPayment(payment.id, reason) { rejectTarget = null } }
                ) { Text(strings.rejectBtn) }
            },
            dismissButton = {
                TextButton(onClick = { rejectTarget = null }) { Text(strings.cancel) }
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
private fun FlatRentGroupCard(
    group: RentFlatGroupUi,
    strings: AppStrings,
    onSelectInvoice: (InvoiceWithDetails) -> Unit
) {
    val pendingInFlat = group.invoices.sumOf { inv ->
        inv.payments.count { it.status == PaymentStatus.PENDING }
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("invoice_card_${group.flatKey}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (pendingInFlat > 0) Color(0xFFD97706) else MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
        )
    ) {
        Column {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Apartment,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = group.flatKey,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "${strings.flatLabel} ${group.flatKey}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (pendingInFlat > 0) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xFFFEF3C7)
                            ) {
                                Text(
                                    text = "$pendingInFlat ${strings.statusPending}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF92400E),
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                text = "${group.invoices.size} ${strings.membersLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            group.invoices.forEachIndexed { index, details ->
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f),
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
                CompactRentMemberRow(
                    details = details,
                    strings = strings,
                    onClick = { onSelectInvoice(details) }
                )
            }
        }
    }
}

@Composable
private fun CompactRentMemberRow(
    details: InvoiceWithDetails,
    strings: AppStrings,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("rent_row_${details.invoice.id}"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = details.tenant.fullName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = details.tenant.phone,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = MonoFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = strings.tapForDetailsHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
            Spacer(Modifier.width(2.dp))
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = strings.tapForDetailsHint,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun RentDetailsDialog(
    details: InvoiceWithDetails,
    isAdmin: Boolean,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onRecordOrSubmitPayment: () -> Unit,
    onAddUtility: () -> Unit,
    onEditAmountDue: () -> Unit,
    onApprovePayment: (Long) -> Unit,
    onRejectPayment: (RentPaymentEntity) -> Unit,
    onReversePayment: (RentPaymentEntity) -> Unit
) {
    val pendingPayments = details.payments.filter { it.status == PaymentStatus.PENDING }
    val reversedIds = remember(details.payments) {
        details.payments.mapNotNull { it.reversedPaymentId }.toSet()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("rent_details_dialog"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = details.tenant.fullName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = details.tenant.phone,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = MonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                InvoiceStatusBadge(status = details.computedStatus, strings = strings)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (pendingPayments.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFEF3C7),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${pendingPayments.size} ${strings.pendingVerificationBadge}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF92400E),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${strings.flatLabel}: ${details.tenancy.flatNumber}",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${strings.dueDateLabel}: ${details.invoice.dueDate}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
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
                    }
                }

                if (isAdmin) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onRecordOrSubmitPayment,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("record_payment_btn_${details.tenancy.flatNumber}")
                        ) {
                            Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.recordPayment, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onAddUtility,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.addUtilityCharge, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onEditAmountDue,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("edit_amount_due_btn_${details.tenancy.flatNumber}"),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.edit, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                } else if (details.balanceRemaining > 0L || details.invoice.amountDue == 0L) {
                    Button(
                        onClick = onRecordOrSubmitPayment,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("submit_payment_btn_${details.tenancy.flatNumber}")
                    ) {
                        Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.submitPaymentProofBtn, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    OutlinedButton(
                        onClick = onRecordOrSubmitPayment,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("submit_payment_btn_${details.tenancy.flatNumber}")
                    ) {
                        Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.submitPaymentProofBtn, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (details.lineItems.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    Text(
                        text = strings.lineItemsTitle,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        details.lineItems.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(item.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    DateUtils.formatBdt(item.amount),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = MonoFontFamily
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = strings.paymentHistory,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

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
                            val isPending = payment.status == PaymentStatus.PENDING
                            val isRejected = payment.status == PaymentStatus.REJECTED

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = when {
                                    isPending -> Color(0xFFFEF3C7).copy(alpha = 0.65f)
                                    isRejected -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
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
                                                    color = when {
                                                        isReversal || isRejected -> MaterialTheme.colorScheme.error
                                                        isPending -> Color(0xFFB45309)
                                                        else -> Color(0xFF15803D)
                                                    }
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = methodLabel(payment.method, strings),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (isPending) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = "(${strings.statusPending})",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFFB45309)
                                                    )
                                                } else if (isRejected) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = "(${strings.statusRejected})",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                } else if (isReversal) {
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
                                            val senderText = if (payment.senderPhone.isNotBlank()) "From: ${payment.senderPhone} • " else ""
                                            Text(
                                                text = "${senderText}Trx: ${payment.transactionRef} • ${DateUtils.formatDateTime(payment.createdAt)}",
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
                                        if (isAdmin && !isPending && !isRejected && !isReversal && !alreadyReversed) {
                                            TextButton(onClick = { onReversePayment(payment) }) {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.Undo,
                                                    contentDescription = strings.reversePayment,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(strings.reversePayment, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }

                                    if (isAdmin && isPending) {
                                        Spacer(Modifier.height(8.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { onApprovePayment(payment.id) },
                                                modifier = Modifier.weight(1f),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D)),
                                                contentPadding = PaddingValues(vertical = 6.dp)
                                            ) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(strings.approveBtn, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                                            }
                                            OutlinedButton(
                                                onClick = { onRejectPayment(payment) },
                                                modifier = Modifier.weight(1f),
                                                contentPadding = PaddingValues(vertical = 6.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(strings.rejectBtn, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_rent_details_btn")
            ) {
                Text(strings.close)
            }
        }
    )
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

fun methodLabel(method: PaymentMethod, strings: AppStrings): String = when (method) {
    PaymentMethod.CASH -> strings.methodCash
    PaymentMethod.BKASH -> strings.methodBkash
    PaymentMethod.NAGAD -> strings.methodNagad
    PaymentMethod.ROCKET -> strings.methodRocket
    PaymentMethod.BANK -> strings.methodBank
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecordPaymentDialog(
    details: InvoiceWithDetails?,
    currentUser: UserEntity,
    selectedMonth: String,
    isBengali: Boolean,
    profile: BuildingProfileEntity?,
    isAdmin: Boolean,
    strings: AppStrings,
    onCopied: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (
        amount: Long,
        method: PaymentMethod,
        txRef: String,
        senderPhone: String,
        clientRequestId: String,
        onResult: (Boolean, String?) -> Unit
    ) -> Unit
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var amountText by remember {
        mutableStateOf(
            if (details != null) {
                val defaultAmt = if (details.balanceRemaining > 0L) details.balanceRemaining else details.invoice.amountDue
                if (defaultAmt > 0L) defaultAmt.toString() else ""
            } else {
                ""
            }
        )
    }
    var method by remember { mutableStateOf(PaymentMethod.BKASH) }
    var senderPhone by remember { mutableStateOf(if (isAdmin) "" else (details?.tenant?.phone ?: currentUser.phone)) }
    var txRef by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }
    var clientRequestId by remember { mutableStateOf(UUID.randomUUID().toString()) }

    val parsedAmount = amountText.toLongOrNull() ?: 0L
    val cleanTrx = txRef.trim().uppercase()
    val genericSet = remember { setOf("CASH", "BKASH", "NAGAD", "ROCKET", "BANK") }
    val trxValid = if (!isAdmin && method != PaymentMethod.CASH) {
        cleanTrx.length >= 4 && cleanTrx !in genericSet
    } else {
        true
    }
    val canSubmit = !isSubmitting && parsedAmount > 0L && trxValid

    val activeAccountInfo = when (method) {
        PaymentMethod.BKASH -> profile?.bkashNumber?.takeIf { it.isNotBlank() }?.let { "$it (${profile.bkashType})" }
        PaymentMethod.NAGAD -> profile?.nagadNumber?.takeIf { it.isNotBlank() }?.let { "$it (${profile.nagadType})" }
        PaymentMethod.ROCKET -> profile?.rocketNumber?.takeIf { it.isNotBlank() }?.let { "$it (${profile.rocketType})" }
        PaymentMethod.BANK -> profile?.bankDetails?.takeIf { it.isNotBlank() }
        PaymentMethod.CASH -> null
    }

    val titleSuffix = details?.tenancy?.flatNumber ?: DateUtils.formatMonthDisplay(selectedMonth, isBengali)

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Text(
                text = if (isAdmin) "${strings.recordPayment} ($titleSuffix)"
                else "${strings.submitPaymentProofBtn} ($titleSuffix)",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = details?.tenant?.fullName ?: currentUser.fullName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it.filter(Char::isDigit)
                        submitError = null
                        clientRequestId = UUID.randomUUID().toString()
                    },
                    label = { Text(strings.amountBdt) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("payment_amount_input")
                )
                Text(strings.paymentMethod, style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PaymentMethod.entries.forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = {
                                method = m
                                submitError = null
                                clientRequestId = UUID.randomUUID().toString()
                            },
                            label = { Text(methodLabel(m, strings)) }
                        )
                    }
                }

                if (activeAccountInfo != null) {
                    val accent = when (method) {
                        PaymentMethod.BKASH -> BkashColor
                        PaymentMethod.NAGAD -> NagadColor
                        PaymentMethod.ROCKET -> RocketColor
                        else -> BankColor
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accent.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${strings.sendMoneyToLabel} ${methodLabel(method, strings)}:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = activeAccountInfo,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = MonoFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            IconButton(onClick = {
                                val rawNum = activeAccountInfo.substringBefore(" (").trim()
                                clipboard.setText(AnnotatedString(rawNum))
                                onCopied("${methodLabel(method, strings)} ${strings.copiedLabel}")
                            }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = accent, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                if (method == PaymentMethod.BKASH || method == PaymentMethod.NAGAD || method == PaymentMethod.ROCKET) {
                    OutlinedTextField(
                        value = senderPhone,
                        onValueChange = { senderPhone = it },
                        label = { Text(strings.senderNumberLabel) },
                        placeholder = { Text("01XXXXXXXXX") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = txRef,
                    onValueChange = {
                        txRef = it
                        submitError = null
                        clientRequestId = UUID.randomUUID().toString()
                    },
                    label = { Text(strings.transactionRef) },
                    placeholder = { Text(strings.transactionRefHint) },
                    supportingText = { Text(strings.trxSingleUseHint) },
                    isError = !trxValid && txRef.isNotEmpty(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("payment_trx_input")
                )

                if (!submitError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = submitError.orEmpty(),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("payment_error_banner")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSubmit,
                modifier = Modifier.testTag("confirm_payment_submit_btn"),
                onClick = {
                    if (isSubmitting) return@Button
                    isSubmitting = true
                    submitError = null
                    onConfirm(parsedAmount, method, txRef, senderPhone, clientRequestId) { ok, err ->
                        isSubmitting = false
                        if (!ok) {
                            submitError = err
                        }
                    }
                }
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (isAdmin) strings.save else strings.send)
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isSubmitting,
                onClick = onDismiss
            ) { Text(strings.cancel) }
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
