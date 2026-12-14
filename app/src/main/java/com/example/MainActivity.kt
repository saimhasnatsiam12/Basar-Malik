package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.UserRole
import com.example.i18n.AppLanguage
import com.example.ui.components.DeveloperAboutDialog
import com.example.ui.components.LanguageTogglePill
import com.example.ui.screens.AuthHeroScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.NoticesScreen
import com.example.ui.screens.PaymentAccountsSetupDialog
import com.example.ui.screens.RentScreen
import com.example.ui.screens.SettingsDialog
import com.example.ui.screens.TenantsScreen
import com.example.ui.theme.BasarMalikTheme
import com.example.ui.viewmodel.AuthUiState
import com.example.ui.viewmodel.BasarMalikViewModel
import kotlinx.coroutines.launch

enum class AppTab {
    HOME,
    TENANTS,
    RENT,
    CHAT,
    NOTICES
}

private data class NavTabItem(
    val tab: AppTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int = 0
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BasarMalikTheme {
                BasarMalikApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BasarMalikApp(vm: BasarMalikViewModel = viewModel()) {
    val authState by vm.authState.collectAsStateWithLifecycle()
    val language by vm.language.collectAsStateWithLifecycle()
    val strings by vm.strings.collectAsStateWithLifecycle()
    val authError by vm.authError.collectAsStateWithLifecycle()
    val isAuthBusy by vm.isAuthBusy.collectAsStateWithLifecycle()
    val backendUrl by vm.backendUrl.collectAsStateWithLifecycle()
    val isCloudSynced by vm.isCloudSynced.collectAsStateWithLifecycle()
    val backendTestStatus by vm.backendTestStatus.collectAsStateWithLifecycle()
    val isSyncing by vm.isSyncing.collectAsStateWithLifecycle()
    val buildingProfile by vm.buildingProfile.collectAsStateWithLifecycle()
    val selectedMonth by vm.selectedMonth.collectAsStateWithLifecycle()
    val summary by vm.buildingSummary.collectAsStateWithLifecycle()
    val tenants by vm.tenants.collectAsStateWithLifecycle()
    val searchQuery by vm.tenantSearchQuery.collectAsStateWithLifecycle()
    val showMovedOut by vm.showMovedOutTenants.collectAsStateWithLifecycle()
    val invoices by vm.invoices.collectAsStateWithLifecycle()
    val groupMessages by vm.groupMessages.collectAsStateWithLifecycle()
    val adminInbox by vm.adminPrivateInbox.collectAsStateWithLifecycle()
    val privateMessages by vm.privateMessages.collectAsStateWithLifecycle()
    val selectedPrivateTenantId by vm.selectedPrivateTenantId.collectAsStateWithLifecycle()
    val notices by vm.notices.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()
    var hasNotifPermission by remember { mutableStateOf(vm.notificationHelper.hasNotificationPermission()) }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    LaunchedEffect(Unit) {
        vm.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    when (val auth = authState) {
        AuthUiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        AuthUiState.NeedsAdminSetup, AuthUiState.LoggedOut -> {
            AuthHeroScreen(
                isSetupMode = auth == AuthUiState.NeedsAdminSetup,
                language = language,
                strings = strings,
                backendUrl = backendUrl,
                backendTestStatus = backendTestStatus,
                isBusy = isAuthBusy,
                authError = authError,
                onToggleLanguage = vm::toggleLanguage,
                onSaveBackendUrl = vm::setBackendUrl,
                onApplyQrServerUrl = vm::applyQrServerUrl,
                onSetupAdmin = { name, phone, pass, bName ->
                    vm.setupAdmin(name, phone, pass, bName)
                },
                onJoinMember = vm::joinAsMember,
                onLogin = { p, pass, serverOverride -> vm.login(p, pass, serverOverride) },
                onClearError = vm::clearAuthError
            )
        }

        is AuthUiState.Authenticated -> {
            val currentUser = auth.user
            val isAdmin = currentUser.role == UserRole.ADMIN
            val isBengali = language == AppLanguage.BENGALI
            var currentTab by remember(currentUser.id) { mutableStateOf(AppTab.HOME) }
            var showSettings by remember { mutableStateOf(false) }
            var showDeveloperInfo by remember { mutableStateOf(false) }
            var showPaymentAccountsSetup by remember { mutableStateOf(false) }
            var openPostNoticeDialog by remember { mutableStateOf(false) }

            LaunchedEffect(currentUser.id) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            if (currentTab != AppTab.HOME) {
                BackHandler { currentTab = AppTab.HOME }
            }

            val unreadChat = if (isAdmin) summary?.unreadPrivateCount ?: 0 else 0
            val pendingPayments = if (isAdmin) summary?.pendingPaymentsCount ?: 0 else 0
            val navItems = buildList {
                add(NavTabItem(AppTab.HOME, strings.tabHome, Icons.Filled.Home, Icons.Outlined.Home))
                if (isAdmin) {
                    add(NavTabItem(AppTab.TENANTS, strings.tabTenants, Icons.Filled.Groups, Icons.Outlined.Groups))
                }
                add(NavTabItem(AppTab.RENT, strings.tabRent, Icons.AutoMirrored.Filled.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong, pendingPayments))
                add(NavTabItem(AppTab.CHAT, strings.tabChat, Icons.Filled.Forum, Icons.Outlined.Forum, unreadChat))
                add(NavTabItem(AppTab.NOTICES, strings.tabNotices, Icons.Filled.Campaign, Icons.Outlined.Campaign))
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            navigationIcon = {
                                IconButton(
                                    onClick = { showDeveloperInfo = true },
                                    modifier = Modifier.testTag("left_developer_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = strings.developerMenuDesc
                                    )
                                }
                            },
                            title = {
                                Text(
                                    text = strings.appName,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            actions = {
                                if (backendUrl.isNotBlank()) {
                                    IconButton(
                                        onClick = vm::syncNow,
                                        enabled = !isSyncing,
                                        modifier = Modifier.testTag("sync_now_button")
                                    ) {
                                        if (isSyncing) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(Icons.Default.Sync, contentDescription = strings.syncNowBtn)
                                        }
                                    }
                                }
                                LanguageTogglePill(
                                    language = language,
                                    onToggle = vm::toggleLanguage
                                )
                                Spacer(Modifier.width(4.dp))
                                IconButton(
                                    onClick = { showSettings = true },
                                    modifier = Modifier.testTag("settings_button")
                                ) {
                                    Icon(Icons.Default.Settings, contentDescription = strings.settingsTitle)
                                }
                            }
                        )
                    },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar(modifier = Modifier.navigationBarsPadding()) {
                                navItems.forEach { item ->
                                    val selected = currentTab == item.tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = item.tab },
                                        modifier = Modifier.testTag("nav_${item.tab.name.lowercase()}"),
                                        icon = {
                                            BadgedBox(
                                                badge = {
                                                    if (item.badgeCount > 0) {
                                                        Badge { Text("${item.badgeCount}") }
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = item.label
                                                )
                                            }
                                        },
                                        label = { Text(item.label, maxLines = 1) }
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail) {
                            NavigationRail {
                                navItems.forEach { item ->
                                    val selected = currentTab == item.tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentTab = item.tab },
                                        icon = {
                                            BadgedBox(
                                                badge = {
                                                    if (item.badgeCount > 0) {
                                                        Badge { Text("${item.badgeCount}") }
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                    contentDescription = item.label
                                                )
                                            }
                                        },
                                        label = { Text(item.label, maxLines = 1) }
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            when (currentTab) {
                                AppTab.HOME -> HomeDashboardScreen(
                                    currentUser = currentUser,
                                    buildingProfile = buildingProfile,
                                    selectedMonth = selectedMonth,
                                    isBengali = isBengali,
                                    strings = strings,
                                    summary = summary,
                                    tenantInvoices = invoices,
                                    notices = notices,
                                    onGenerateInvoices = vm::generateInvoicesForSelectedMonth,
                                    onSendReminder = vm::triggerOverdueReminderCheck,
                                    onOpenPostNotice = {
                                        openPostNoticeDialog = true
                                        currentTab = AppTab.NOTICES
                                    },
                                    onNavigateToTenants = { currentTab = AppTab.TENANTS },
                                    onNavigateToRent = { currentTab = AppTab.RENT },
                                    onNavigateToNotices = { currentTab = AppTab.NOTICES }
                                )

                                AppTab.TENANTS -> {
                                    if (isAdmin) {
                                        TenantsScreen(
                                            tenants = tenants,
                                            buildingProfile = buildingProfile,
                                            backendUrl = backendUrl,
                                            isCloudSynced = isCloudSynced,
                                            activeFlatsCount = summary?.activeTenantsCount ?: 0,
                                            totalResidents = summary?.totalResidentsCount ?: 0,
                                            searchQuery = searchQuery,
                                            showMovedOut = showMovedOut,
                                            strings = strings,
                                            onSearchChange = vm::setTenantSearchQuery,
                                            onToggleShowMovedOut = vm::setShowMovedOutTenants,
                                            onCreateTenant = vm::createTenant,
                                            onUpdateTenancy = vm::updateTenancy,
                                            onResetPassword = vm::resetTenantPassword,
                                            onEndTenancy = vm::endTenancy,
                                            onOpenServerSettings = { showSettings = true },
                                            onLinkBuildingToServer = vm::linkLocalBuildingToServer,
                                            onShowMessage = { msg ->
                                                uiScope.launch { snackbarHostState.showSnackbar(msg) }
                                            }
                                        )
                                    }
                                }

                                AppTab.RENT -> RentScreen(
                                    currentUser = currentUser,
                                    buildingProfile = buildingProfile,
                                    selectedMonth = selectedMonth,
                                    isBengali = isBengali,
                                    invoices = invoices,
                                    strings = strings,
                                    onShiftMonth = vm::shiftMonth,
                                    onGenerateMonthInvoices = vm::generateInvoicesForSelectedMonth,
                                    onSavePaymentAccounts = vm::updatePaymentAccounts,
                                    onRecordPayment = vm::recordPayment,
                                    onSubmitSelfPayment = vm::submitMemberPaymentForSelectedMonth,
                                    onApprovePayment = vm::approvePayment,
                                    onRejectPayment = vm::rejectPayment,
                                    onReversePayment = vm::reversePayment,
                                    onAddUtilityCharge = vm::addUtilityCharge,
                                    onUpdateAmountDue = vm::updateInvoiceAmountDue,
                                    onShowMessage = { msg ->
                                        uiScope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                )

                                AppTab.CHAT -> ChatScreen(
                                    currentUser = currentUser,
                                    groupMessages = groupMessages,
                                    adminInbox = adminInbox,
                                    privateMessages = privateMessages,
                                    selectedPrivateTenantId = selectedPrivateTenantId,
                                    strings = strings,
                                    onSelectPrivateTenant = vm::selectPrivateThread,
                                    onSendGroupMessage = vm::sendGroupMessage,
                                    onSendPrivateMessage = vm::sendPrivateMessage,
                                    onTogglePinGroupMessage = vm::togglePinGroupMessage
                                )

                                AppTab.NOTICES -> NoticesScreen(
                                    currentUser = currentUser,
                                    notices = notices,
                                    strings = strings,
                                    showPostDialogInitially = openPostNoticeDialog,
                                    onDismissInitialDialog = { openPostNoticeDialog = false },
                                    onPostNotice = vm::postNotice,
                                    onDeleteNotice = vm::deleteNotice
                                )
                            }
                        }
                    }
                }
            }

            if (showSettings) {
                SettingsDialog(
                    currentUser = currentUser,
                    buildingProfile = buildingProfile,
                    language = language,
                    backendUrl = backendUrl,
                    isCloudSynced = isCloudSynced,
                    backendTestStatus = backendTestStatus,
                    hasNotificationPermission = hasNotifPermission,
                    strings = strings,
                    onSelectLanguage = vm::setLanguage,
                    onSaveBackendUrl = { url -> vm.setBackendUrl(url, null) },
                    onSyncNow = vm::syncNow,
                    onLinkBuildingToServer = vm::linkLocalBuildingToServer,
                    onOpenPaymentAccounts = { showPaymentAccountsSetup = true },
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onRunReminderCheck = vm::triggerOverdueReminderCheck,
                    onSignOut = vm::logout,
                    onDismiss = { showSettings = false }
                )
            }

            if (showPaymentAccountsSetup && isAdmin) {
                PaymentAccountsSetupDialog(
                    initial = buildingProfile,
                    strings = strings,
                    onDismiss = { showPaymentAccountsSetup = false },
                    onSave = { name, bkash, bkashType, nagad, nagadType, rocket, rocketType, bank ->
                        vm.updatePaymentAccounts(
                            name, bkash, bkashType, nagad, nagadType, rocket, rocketType, bank
                        ) {
                            showPaymentAccountsSetup = false
                        }
                    }
                )
            }

            if (showDeveloperInfo) {
                DeveloperAboutDialog(
                    strings = strings,
                    onDismiss = { showDeveloperInfo = false }
                )
            }
        }
    }
}
