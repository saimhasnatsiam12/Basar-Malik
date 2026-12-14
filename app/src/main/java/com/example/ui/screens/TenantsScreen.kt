package com.example.ui.screens

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BuildingProfileEntity
import com.example.data.model.TenantWithTenancy
import com.example.data.security.DateUtils
import com.example.data.security.PhoneUtils
import com.example.i18n.AppStrings
import com.example.qr.QrInviteHelper
import com.example.ui.components.BuildingQrInviteDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.QrCodeImageBox
import com.example.ui.theme.MonoFontFamily

private data class CreatedMemberCredentials(
    val fullName: String,
    val flatNumber: String,
    val phone: String,
    val password: String
)

private data class FlatGroupUi(
    val flatKey: String,
    val members: List<TenantWithTenancy>
)

@Composable
fun TenantsScreen(
    tenants: List<TenantWithTenancy>,
    buildingProfile: BuildingProfileEntity?,
    backendUrl: String,
    isCloudSynced: Boolean,
    activeFlatsCount: Int,
    totalResidents: Int,
    searchQuery: String,
    showMovedOut: Boolean,
    strings: AppStrings,
    onSearchChange: (String) -> Unit,
    onToggleShowMovedOut: (Boolean) -> Unit,
    onCreateTenant: (
        fullName: String,
        phone: String,
        password: String,
        flatNumber: String,
        membersCount: Int,
        moveInDate: String,
        monthlyRent: Long,
        onDone: () -> Unit
    ) -> Unit,
    onUpdateTenancy: (
        tenancyId: Long,
        fullName: String,
        phone: String,
        flatNumber: String,
        membersCount: Int,
        moveInDate: String,
        monthlyRent: Long,
        onDone: () -> Unit
    ) -> Unit,
    onResetPassword: (userId: Long, newPassword: String, onDone: () -> Unit) -> Unit,
    onEndTenancy: (tenancyId: Long) -> Unit,
    onOpenServerSettings: () -> Unit,
    onLinkBuildingToServer: (password: String, onDone: (Boolean, String?) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var showAddDialog by remember { mutableStateOf(false) }
    var showBuildingQrDialog by remember { mutableStateOf(false) }
    var showLinkCloudDialog by remember { mutableStateOf(false) }
    var createdCredentials by remember { mutableStateOf<CreatedMemberCredentials?>(null) }
    var selectedMemberForDetails by remember { mutableStateOf<TenantWithTenancy?>(null) }
    var editingTenant by remember { mutableStateOf<TenantWithTenancy?>(null) }
    var resettingPasswordFor by remember { mutableStateOf<TenantWithTenancy?>(null) }
    var endingTenancyTarget by remember { mutableStateOf<TenantWithTenancy?>(null) }

    val flatGroups = remember(tenants) {
        tenants
            .groupBy { it.tenancy.flatNumber.trim().uppercase().ifBlank { "-" } }
            .toSortedMap()
            .entries
            .map { (flatKey, members) ->
                FlatGroupUi(
                    flatKey = flatKey,
                    members = members.sortedWith(
                        compareByDescending<TenantWithTenancy> { it.tenancy.isActive && it.user.isActive }
                            .thenBy { it.user.fullName.lowercase() }
                    )
                )
            }
    }

    val inviteCode = buildingProfile?.inviteCode?.ifBlank { "BM-0001" } ?: "BM-0001"
    val buildingName = buildingProfile?.buildingName?.ifBlank { strings.appName } ?: strings.appName

    fun buildInviteMessage(creds: CreatedMemberCredentials? = null): String = buildString {
        appendLine("${strings.appName} — $buildingName")
        if (backendUrl.isNotBlank()) {
            appendLine("Server URL: $backendUrl")
        }
        appendLine("Building Code: $inviteCode")
        if (creds != null) {
            appendLine("Name: ${creds.fullName} (Flat ${creds.flatNumber})")
            appendLine("Phone: ${PhoneUtils.normalizeBdPhone(creds.phone)}")
            appendLine("Password: ${creds.password}")
        } else {
            appendLine(strings.shareInviteInstructions)
        }
    }.trim()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_tenant_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = strings.addTenant)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(10.dp))

            // Connect Members Card (Invite Code + Server Status + Share)
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("building_connect_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                Icons.Default.QrCode2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = strings.connectMembersTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        isCloudSynced -> strings.multiPhoneSyncActive
                                        backendUrl.isNotBlank() -> strings.cloudBuildingNotLinkedNote
                                        else -> strings.multiPhoneNeedsServerNote
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isCloudSynced) Color(0xFF15803D) else Color(0xFFB45309)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = inviteCode,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    if (!isCloudSynced) {
                        Button(
                            onClick = {
                                if (backendUrl.isBlank()) {
                                    onOpenServerSettings()
                                } else {
                                    showLinkCloudDialog = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(strings.linkServerNowBtn)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showBuildingQrDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("show_building_qr_btn"),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.showQrBtn, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                val text = buildInviteMessage(null)
                                clipboard.setText(AnnotatedString(text))
                                onShowMessage(strings.inviteCopiedMsg)
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.copyInviteBtn, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, buildInviteMessage(null))
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(shareIntent, strings.shareInviteBtn))
                                }
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.shareInviteBtn, maxLines = 1)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Total Residents Pill + Past Tenancies Filter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "$activeFlatsCount ${strings.flatsUnit} • $totalResidents ${strings.residentsUnit}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                FilterChip(
                    selected = showMovedOut,
                    onClick = { onToggleShowMovedOut(!showMovedOut) },
                    label = { Text(strings.showPastTenants, style = MaterialTheme.typography.labelSmall) }
                )
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text(strings.searchTenantsHint) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_tenants_input")
            )

            Spacer(Modifier.height(12.dp))

            if (flatGroups.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Default.Groups,
                    title = strings.noTenantsTitle,
                    subtitle = strings.noTenantsHint
                )
            } else {
                LazyColumn(
                    modifier = Modifier.testTag("tenants_lazy_list"),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(flatGroups, key = { it.flatKey }) { group ->
                        FlatGroupCard(
                            group = group,
                            strings = strings,
                            onSelectMember = { item -> selectedMemberForDetails = item }
                        )
                    }
                }
            }
        }
    }

    selectedMemberForDetails?.let { selected ->
        val freshItem = tenants.firstOrNull { it.tenancy.id == selected.tenancy.id } ?: selected
        MemberDetailsDialog(
            item = freshItem,
            strings = strings,
            onDismiss = { selectedMemberForDetails = null },
            onWhatsApp = {
                val url = PhoneUtils.toWhatsAppUrl(freshItem.user.phone)
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                }
            },
            onCall = {
                val tel = PhoneUtils.toTelUri(freshItem.user.phone)
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_DIAL, tel.toUri()))
                }
            },
            onEdit = {
                selectedMemberForDetails = null
                editingTenant = freshItem
            },
            onResetPassword = {
                selectedMemberForDetails = null
                resettingPasswordFor = freshItem
            },
            onEndTenancy = {
                selectedMemberForDetails = null
                endingTenancyTarget = freshItem
            }
        )
    }

    if (showAddDialog) {
        TenantFormDialog(
            title = strings.addTenant,
            initial = null,
            strings = strings,
            onDismiss = { showAddDialog = false },
            onSave = { name, phone, pass, flat, members, moveIn, rent ->
                onCreateTenant(name, phone, pass, flat, members, moveIn, rent) {
                    showAddDialog = false
                    createdCredentials = CreatedMemberCredentials(name, flat.uppercase(), phone, pass)
                }
            }
        )
    }

    createdCredentials?.let { creds ->
        val fullMsg = buildInviteMessage(creds)
        val memberQrPayload = QrInviteHelper.buildMemberLoginPayload(
            serverUrl = backendUrl,
            inviteCode = inviteCode,
            phone = PhoneUtils.normalizeBdPhone(creds.phone),
            password = creds.password,
            buildingName = buildingName
        )
        AlertDialog(
            onDismissRequest = { createdCredentials = null },
            title = { Text(strings.memberAddedShareTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = strings.memberAddedShareBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    QrCodeImageBox(
                        payload = memberQrPayload,
                        contentDescription = "Member login QR",
                        size = 180.dp,
                        modifier = Modifier.testTag("member_credentials_qr")
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = fullMsg,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = MonoFontFamily,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, fullMsg)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(shareIntent, strings.shareInviteBtn))
                    }
                    createdCredentials = null
                }) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.shareInviteBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(fullMsg))
                    onShowMessage(strings.inviteCopiedMsg)
                    createdCredentials = null
                }) {
                    Text(strings.copyInviteBtn)
                }
            }
        )
    }

    if (showBuildingQrDialog) {
        BuildingQrInviteDialog(
            buildingName = buildingName,
            inviteCode = inviteCode,
            backendUrl = backendUrl,
            isCloudSynced = isCloudSynced,
            strings = strings,
            onCopyInvite = {
                clipboard.setText(AnnotatedString(buildInviteMessage(null)))
                onShowMessage(strings.inviteCopiedMsg)
            },
            onShareInvite = {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, buildInviteMessage(null))
                }
                runCatching {
                    context.startActivity(Intent.createChooser(shareIntent, strings.shareInviteBtn))
                }
            },
            onOpenServerSync = {
                if (backendUrl.isBlank()) {
                    onOpenServerSettings()
                } else {
                    showLinkCloudDialog = true
                }
            },
            onDismiss = { showBuildingQrDialog = false }
        )
    }

    if (showLinkCloudDialog) {
        var adminPass by remember { mutableStateOf("") }
        var linkError by remember { mutableStateOf<String?>(null) }
        var linking by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!linking) showLinkCloudDialog = false },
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
                                showLinkCloudDialog = false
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
                TextButton(enabled = !linking, onClick = { showLinkCloudDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    editingTenant?.let { target ->
        TenantFormDialog(
            title = strings.editTenant,
            initial = target,
            strings = strings,
            onDismiss = { editingTenant = null },
            onSave = { name, phone, _, flat, members, moveIn, rent ->
                onUpdateTenancy(target.tenancy.id, name, phone, flat, members, moveIn, rent) {
                    editingTenant = null
                }
            }
        )
    }

    resettingPasswordFor?.let { target ->
        var newPass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { resettingPasswordFor = null },
            title = { Text("${strings.resetPassword} - ${target.user.fullName}") },
            text = {
                OutlinedTextField(
                    value = newPass,
                    onValueChange = { newPass = it },
                    label = { Text(strings.newPassword) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onResetPassword(target.user.id, newPass) { resettingPasswordFor = null }
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { resettingPasswordFor = null }) { Text(strings.cancel) }
            }
        )
    }

    endingTenancyTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { endingTenancyTarget = null },
            title = { Text(strings.endTenancyConfirmTitle) },
            text = { Text(strings.endTenancyConfirmBody) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onEndTenancy(target.tenancy.id)
                        endingTenancyTarget = null
                    }
                ) { Text(strings.endTenancy) }
            },
            dismissButton = {
                TextButton(onClick = { endingTenancyTarget = null }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun FlatGroupCard(
    group: FlatGroupUi,
    strings: AppStrings,
    onSelectMember: (TenantWithTenancy) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tenant_card_${group.flatKey}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
    ) {
        Column {
            // Flat group header: members sharing the same flat number stay together inside 1 flat card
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
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Text(
                            text = "${group.members.size} ${strings.membersLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            group.members.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f),
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
                CompactMemberRow(
                    item = item,
                    strings = strings,
                    onClick = { onSelectMember(item) }
                )
            }
        }
    }
}

@Composable
private fun CompactMemberRow(
    item: TenantWithTenancy,
    strings: AppStrings,
    onClick: () -> Unit
) {
    val active = item.tenancy.isActive && item.user.isActive
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("tenant_row_${item.user.id}"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = item.user.fullName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!active) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = strings.movedOutBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.user.phone,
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
                contentDescription = strings.memberDetailsTitle,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun MemberDetailsDialog(
    item: TenantWithTenancy,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onWhatsApp: () -> Unit,
    onCall: () -> Unit,
    onEdit: () -> Unit,
    onResetPassword: () -> Unit,
    onEndTenancy: () -> Unit
) {
    val active = item.tenancy.isActive && item.user.isActive
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("member_details_dialog"),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.user.fullName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = item.user.phone,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = MonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (active) Color(0xFFDCFCE7) else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = if (active) strings.activeBadge else strings.movedOutBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (active) Color(0xFF166534) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DetailInfoRow(label = strings.flatLabel, value = item.tenancy.flatNumber, isMono = true)
                        DetailInfoRow(
                            label = strings.monthlyRentLabel,
                            value = DateUtils.formatBdt(item.tenancy.monthlyRent),
                            isMono = true
                        )
                        DetailInfoRow(
                            label = strings.membersCount,
                            value = "${item.tenancy.membersCount} ${strings.residentsUnit}"
                        )
                        DetailInfoRow(
                            label = strings.moveInDate,
                            value = item.tenancy.moveInDate + (item.tenancy.moveOutDate?.let { " → $it" } ?: ""),
                            isMono = true
                        )
                    }
                }

                // Contact buttons: 2 equal-width buttons so WhatsApp always stays cleanly on 1 line
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onWhatsApp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("member_whatsapp_btn"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Chat,
                            contentDescription = strings.whatsapp,
                            tint = Color(0xFF15803D),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.whatsapp,
                            color = Color(0xFF15803D),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onCall,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("member_call_btn"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            Icons.Default.Call,
                            contentDescription = strings.call,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.call,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (active) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onEdit,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.edit, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                            FilledTonalButton(
                                onClick = onResetPassword,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.password, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        OutlinedButton(
                            onClick = onEndTenancy,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.PersonOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.endTenancy, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_member_details_btn")
            ) {
                Text(strings.close)
            }
        }
    )
}

@Composable
private fun DetailInfoRow(label: String, value: String, isMono: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = if (isMono) MonoFontFamily else MaterialTheme.typography.bodyMedium.fontFamily,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun TenantFormDialog(
    title: String,
    initial: TenantWithTenancy?,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onSave: (
        fullName: String,
        phone: String,
        password: String,
        flatNumber: String,
        membersCount: Int,
        moveInDate: String,
        monthlyRent: Long
    ) -> Unit
) {
    var fullName by remember { mutableStateOf(initial?.user?.fullName ?: "") }
    var phone by remember { mutableStateOf(initial?.user?.phone ?: "+880") }
    var password by remember { mutableStateOf("") }
    var flatNumber by remember { mutableStateOf(initial?.tenancy?.flatNumber ?: "") }
    var membersCount by remember { mutableStateOf((initial?.tenancy?.membersCount ?: 1).toString()) }
    var moveInDate by remember { mutableStateOf(initial?.tenancy?.moveInDate ?: DateUtils.todayIso()) }
    var monthlyRent by remember { mutableStateOf((initial?.tenancy?.monthlyRent ?: 15000L).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text(strings.fullName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = flatNumber,
                    onValueChange = { flatNumber = it },
                    label = { Text(strings.flatNumber) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(strings.phoneNumber) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (initial == null) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(strings.initialPassword) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = membersCount,
                        onValueChange = { membersCount = it.filter(Char::isDigit) },
                        label = { Text(strings.membersCount) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = monthlyRent,
                        onValueChange = { monthlyRent = it.filter(Char::isDigit) },
                        label = { Text(strings.monthlyRentBdt) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                }
                OutlinedTextField(
                    value = moveInDate,
                    onValueChange = { moveInDate = it },
                    label = { Text(strings.moveInDate) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        fullName,
                        phone,
                        password,
                        flatNumber,
                        membersCount.toIntOrNull() ?: 1,
                        moveInDate,
                        monthlyRent.toLongOrNull() ?: 0L
                    )
                }
            ) { Text(strings.save) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
