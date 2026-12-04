package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.i18n.AppLanguage
import com.example.i18n.AppStrings
import com.example.qr.QrConnectMode
import com.example.qr.QrInviteHelper
import com.example.ui.components.DeveloperAboutDialog
import com.example.ui.components.LanguageTogglePill
import com.example.ui.components.QrScannerDialog

private enum class AuthModeTab {
    SIGN_IN,
    CREATE_ADMIN,
    JOIN_MEMBER
}

@Composable
fun AuthHeroScreen(
    isSetupMode: Boolean,
    language: AppLanguage,
    strings: AppStrings,
    backendUrl: String,
    backendTestStatus: String?,
    isBusy: Boolean,
    authError: String?,
    onToggleLanguage: () -> Unit,
    onSaveBackendUrl: (String, ((Boolean) -> Unit)?) -> Unit,
    onApplyQrServerUrl: (String) -> Unit,
    onSetupAdmin: (fullName: String, phone: String, password: String, buildingName: String) -> Unit,
    onJoinMember: (
        inviteCode: String,
        fullName: String,
        phone: String,
        password: String,
        flatNumber: String,
        membersCount: Int
    ) -> Unit,
    onLogin: (phone: String, password: String, serverUrlOverride: String?) -> Unit,
    onClearError: () -> Unit
) {
    var mode by remember(isSetupMode) {
        mutableStateOf(if (isSetupMode) AuthModeTab.CREATE_ADMIN else AuthModeTab.SIGN_IN)
    }
    var buildingName by remember { mutableStateOf("") }
    var inviteCode by remember { mutableStateOf("") }
    var flatNumber by remember { mutableStateOf("") }
    var membersCount by remember { mutableStateOf("2") }
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showServerDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var showDeveloperInfo by remember { mutableStateOf(false) }
    var qrBannerMessage by remember { mutableStateOf<String?>(null) }

    val isServerConfigured = backendUrl.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_building_hero),
                contentDescription = strings.appName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x99062C29), Color(0xCC062C29))
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { showDeveloperInfo = true },
                    modifier = Modifier.testTag("left_developer_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = strings.developerMenuDesc,
                        tint = Color.White
                    )
                }
                LanguageTogglePill(
                    language = language,
                    onToggle = onToggleLanguage
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondary
                    ) {
                        Icon(
                            imageVector = Icons.Default.Apartment,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(22.dp)
                        )
                    }
                    Spacer(Modifier.size(12.dp))
                    Column {
                        Text(
                            text = strings.appName,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = strings.appSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        Card(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                // Server Connection Bar (accessible BEFORE login for multi-phone sync)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isServerConfigured) Color(0xFFDCFCE7) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(
                        1.dp,
                        if (isServerConfigured) Color(0xFF16A34A).copy(alpha = 0.4f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showServerDialog = true }
                        .testTag("auth_server_connect_bar")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (isServerConfigured) Icons.Default.Cloud else Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = if (isServerConfigured) Color(0xFF15803D) else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (isServerConfigured) strings.serverConnectedLabel else strings.connectServerPrompt,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isServerConfigured) Color(0xFF166534) else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isServerConfigured) backendUrl else strings.connectServerMultiPhoneSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = if (isServerConfigured) strings.edit else strings.connectBtn,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                OutlinedButton(
                    onClick = {
                        onClearError()
                        qrBannerMessage = null
                        showQrScanner = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_scan_qr_button")
                ) {
                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.scanQrBtn, fontWeight = FontWeight.SemiBold)
                }

                if (!qrBannerMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFDCFCE7),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = qrBannerMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF166534),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // 3-way mode selector: Sign In | Admin | Join Member
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = mode == AuthModeTab.SIGN_IN,
                        onClick = {
                            mode = AuthModeTab.SIGN_IN
                            onClearError()
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 3),
                        modifier = Modifier.testTag("auth_tab_signin")
                    ) {
                        Text(strings.signIn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    SegmentedButton(
                        selected = mode == AuthModeTab.CREATE_ADMIN,
                        onClick = {
                            mode = AuthModeTab.CREATE_ADMIN
                            onClearError()
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 3),
                        modifier = Modifier.testTag("auth_tab_admin")
                    ) {
                        Text(strings.adminTabLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    SegmentedButton(
                        selected = mode == AuthModeTab.JOIN_MEMBER,
                        onClick = {
                            mode = AuthModeTab.JOIN_MEMBER
                            onClearError()
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 2, count = 3),
                        modifier = Modifier.testTag("auth_tab_join")
                    ) {
                        Text(strings.joinMemberTabLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Spacer(Modifier.height(16.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when (mode) {
                            AuthModeTab.CREATE_ADMIN -> Icons.Default.AdminPanelSettings
                            AuthModeTab.JOIN_MEMBER -> Icons.Default.GroupAdd
                            AuthModeTab.SIGN_IN -> Icons.AutoMirrored.Filled.Login
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text(
                        text = when (mode) {
                            AuthModeTab.CREATE_ADMIN -> strings.setupAdminTitle
                            AuthModeTab.JOIN_MEMBER -> strings.joinMemberTitle
                            AuthModeTab.SIGN_IN -> strings.loginTitle
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when (mode) {
                        AuthModeTab.CREATE_ADMIN -> strings.setupAdminSubtitle
                        AuthModeTab.JOIN_MEMBER -> strings.joinMemberSubtitle
                        AuthModeTab.SIGN_IN -> strings.loginSubtitle
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(16.dp))

                if (mode == AuthModeTab.CREATE_ADMIN && !isServerConfigured) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFEF3C7),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.adminOfflineModeNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF92400E),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                if (mode == AuthModeTab.CREATE_ADMIN) {
                    OutlinedTextField(
                        value = buildingName,
                        onValueChange = {
                            buildingName = it
                            onClearError()
                        },
                        label = { Text(strings.buildingNameOptionalLabel) },
                        placeholder = { Text("e.g. Swapno Villa / Basar Malik") },
                        leadingIcon = { Icon(Icons.Default.HomeWork, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                }

                if (mode == AuthModeTab.JOIN_MEMBER) {
                    if (!isServerConfigured) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFEF3C7),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.connectServerForJoinError,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF92400E),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    OutlinedTextField(
                        value = inviteCode,
                        onValueChange = {
                            inviteCode = it.uppercase()
                            onClearError()
                        },
                        label = { Text(strings.buildingInviteCodeLabel) },
                        placeholder = { Text("BM-1234") },
                        leadingIcon = { Icon(Icons.Default.QrCode2, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("invite_code_input")
                    )
                    Spacer(Modifier.height(10.dp))
                }

                if (mode != AuthModeTab.SIGN_IN) {
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = {
                            fullName = it
                            onClearError()
                        },
                        label = { Text(strings.fullName) },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_name_input")
                    )
                    Spacer(Modifier.height(10.dp))
                }

                if (mode == AuthModeTab.JOIN_MEMBER) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = flatNumber,
                            onValueChange = {
                                flatNumber = it
                                onClearError()
                            },
                            label = { Text(strings.flatNumber) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.4f)
                                .testTag("join_flat_input")
                        )
                        OutlinedTextField(
                            value = membersCount,
                            onValueChange = { membersCount = it.filter(Char::isDigit) },
                            label = { Text(strings.membersCount) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                OutlinedTextField(
                    value = phone,
                    onValueChange = {
                        phone = it
                        onClearError()
                    },
                    label = { Text(strings.phoneNumber) },
                    placeholder = { Text(strings.phoneHint) },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("phone_input")
                )

                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        onClearError()
                    },
                    label = { Text(strings.password) },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("password_input")
                )

                if (!authError.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = authError,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                Button(
                    enabled = !isBusy,
                    onClick = {
                        when (mode) {
                            AuthModeTab.CREATE_ADMIN -> onSetupAdmin(fullName, phone, password, buildingName)
                            AuthModeTab.JOIN_MEMBER -> onJoinMember(
                                inviteCode,
                                fullName,
                                phone,
                                password,
                                flatNumber,
                                membersCount.toIntOrNull() ?: 1
                            )
                            AuthModeTab.SIGN_IN -> onLogin(phone, password, null)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .testTag("auth_submit_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text(
                            text = when (mode) {
                                AuthModeTab.CREATE_ADMIN -> strings.createAdminAccount
                                AuthModeTab.JOIN_MEMBER -> strings.joinBuildingBtn
                                AuthModeTab.SIGN_IN -> strings.signIn
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = strings.onlyAdminCanCreateNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showServerDialog) {
        ServerConnectDialog(
            initialUrl = backendUrl,
            testStatus = backendTestStatus,
            strings = strings,
            onPasteInviteParsed = { parsedUrl, parsedCode ->
                if (parsedCode.isNotBlank()) {
                    inviteCode = parsedCode
                    mode = AuthModeTab.JOIN_MEMBER
                }
                if (parsedUrl.isNotBlank()) {
                    onSaveBackendUrl(parsedUrl, null)
                }
            },
            onSave = { url ->
                onSaveBackendUrl(url) { ok ->
                    if (ok) showServerDialog = false
                }
            },
            onDismiss = { showServerDialog = false }
        )
    }

    if (showQrScanner) {
        QrScannerDialog(
            strings = strings,
            onQrDetected = { rawQr ->
                showQrScanner = false
                val parsed = QrInviteHelper.parsePayload(rawQr)
                if (parsed == null) {
                    qrBannerMessage = null
                    onClearError()
                } else {
                    if (parsed.inviteCode.isNotBlank()) {
                        inviteCode = parsed.inviteCode
                    }
                    if (parsed.phone.isNotBlank()) {
                        phone = parsed.phone
                    }
                    if (parsed.password.isNotBlank()) {
                        password = parsed.password
                    }
                    if (parsed.mode == QrConnectMode.LOGIN && parsed.phone.isNotBlank()) {
                        mode = AuthModeTab.SIGN_IN
                        qrBannerMessage = strings.qrScannedSuccessMsg
                        if (parsed.password.isNotBlank() && parsed.serverUrl.isNotBlank()) {
                            onLogin(parsed.phone, parsed.password, parsed.serverUrl)
                        } else if (parsed.serverUrl.isNotBlank()) {
                            onApplyQrServerUrl(parsed.serverUrl)
                        }
                    } else {
                        if (parsed.serverUrl.isNotBlank()) {
                            onApplyQrServerUrl(parsed.serverUrl)
                        }
                        mode = AuthModeTab.JOIN_MEMBER
                        qrBannerMessage = strings.qrScannedSuccessMsg
                    }
                }
            },
            onDismiss = { showQrScanner = false }
        )
    }

    if (showDeveloperInfo) {
        DeveloperAboutDialog(
            strings = strings,
            onDismiss = { showDeveloperInfo = false }
        )
    }
}

@Composable
private fun ServerConnectDialog(
    initialUrl: String,
    testStatus: String?,
    strings: AppStrings,
    onPasteInviteParsed: (url: String, code: String) -> Unit,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var urlInput by remember(initialUrl) { mutableStateOf(initialUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.serverConnectionTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.serverConnectGuide,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text(strings.serverUrlLabel) },
                    placeholder = { Text("https://basar-malik.onrender.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        val text = clipboard.getText()?.text.orEmpty()
                        val foundUrl = Regex("https?://[^\\s]+").find(text)?.value.orEmpty()
                        val foundCode = Regex("BM-\\d{4,6}", RegexOption.IGNORE_CASE).find(text)?.value?.uppercase().orEmpty()
                        if (foundUrl.isNotBlank()) urlInput = foundUrl
                        if (foundUrl.isNotBlank() || foundCode.isNotBlank()) {
                            onPasteInviteParsed(foundUrl, foundCode)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.pasteInviteTextBtn)
                }
                if (!testStatus.isNullOrBlank()) {
                    Text(
                        text = testStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            testStatus.startsWith("Connected") -> Color(0xFF15803D)
                            testStatus.startsWith("Saved") || testStatus.startsWith("URL saved") -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.error
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(urlInput) }) {
                Text(if (urlInput.isBlank()) strings.save else "${strings.save} & Test")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
