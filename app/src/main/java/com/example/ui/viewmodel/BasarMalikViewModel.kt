package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.BasarMalikDatabase
import com.example.data.local.BuildingProfileEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.NoticeEntity
import com.example.data.local.UserEntity
import com.example.data.model.BuildingSummary
import com.example.data.model.InvoiceWithDetails
import com.example.data.model.NoticeCategory
import com.example.data.model.PaymentMethod
import com.example.data.model.PrivateChatThreadSummary
import com.example.data.model.TenantWithTenancy
import com.example.data.model.UserRole
import com.example.data.prefs.SessionPreferences
import com.example.data.remote.BackendApiService
import com.example.data.repository.AuthResult
import com.example.data.repository.BasarMalikRepository
import com.example.data.security.DateUtils
import com.example.i18n.AppLanguage
import com.example.i18n.AppStrings
import com.example.i18n.Translations
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

sealed class AuthUiState {
    data object Loading : AuthUiState()
    data object NeedsAdminSetup : AuthUiState()
    data object LoggedOut : AuthUiState()
    data class Authenticated(val user: UserEntity) : AuthUiState()
}

@OptIn(ExperimentalCoroutinesApi::class)
class BasarMalikViewModel(application: Application) : AndroidViewModel(application) {
    private val db = BasarMalikDatabase.getInstance(application)
    private val prefs = SessionPreferences(application)
    val notificationHelper = NotificationHelper(application)
    private val repository = BasarMalikRepository(db, prefs, notificationHelper)

    private var activeWebSocket: WebSocket? = null

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError

    private val _isAuthBusy = MutableStateFlow(false)
    val isAuthBusy: StateFlow<Boolean> = _isAuthBusy

    private val _backendTestStatus = MutableStateFlow<String?>(null)
    val backendTestStatus: StateFlow<String?> = _backendTestStatus

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing

    val language: StateFlow<AppLanguage> = prefs.language.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AppLanguage.ENGLISH
    )

    val strings: StateFlow<AppStrings> = language
        .map { Translations.forLanguage(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Translations.english)

    val backendUrl: StateFlow<String> = prefs.backendUrl.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ""
    )

    val isCloudSynced: StateFlow<Boolean> = combine(prefs.backendUrl, prefs.accessToken) { url, token ->
        url.isNotBlank() && !token.isNullOrBlank()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val adminExists: StateFlow<Boolean> = repository.observeAdminExists().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        false
    )

    val buildingProfile: StateFlow<BuildingProfileEntity?> = repository.observeBuildingProfile().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        null
    )

    private val currentUserFlow = prefs.loggedInUserId.flatMapLatest { userId ->
        repository.observeCurrentUser(userId)
    }

    val authState: StateFlow<AuthUiState> = combine(
        repository.observeAdminExists(),
        currentUserFlow
    ) { hasAdmin, user ->
        when {
            user != null && user.isActive -> AuthUiState.Authenticated(user)
            !hasAdmin -> AuthUiState.NeedsAdminSetup
            else -> AuthUiState.LoggedOut
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AuthUiState.Loading)

    // --- Filters & Navigation State ---
    private val _selectedMonth = MutableStateFlow(DateUtils.currentMonth())
    val selectedMonth: StateFlow<String> = _selectedMonth

    private val _tenantSearchQuery = MutableStateFlow("")
    val tenantSearchQuery: StateFlow<String> = _tenantSearchQuery

    private val _showMovedOutTenants = MutableStateFlow(false)
    val showMovedOutTenants: StateFlow<Boolean> = _showMovedOutTenants

    private val _selectedPrivateTenantId = MutableStateFlow<Long?>(null)
    val selectedPrivateTenantId: StateFlow<Long?> = _selectedPrivateTenantId

    // --- Domain Streams ---
    val buildingSummary: StateFlow<BuildingSummary?> = _selectedMonth
        .flatMapLatest { month -> repository.observeBuildingSummary(month) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val tenants: StateFlow<List<TenantWithTenancy>> = combine(
        repository.observeTenantsWithTenancy(),
        _tenantSearchQuery,
        _showMovedOutTenants
    ) { list, query, showPast ->
        val q = query.trim().lowercase()
        list.filter { item ->
            (showPast || item.tenancy.isActive) &&
                (q.isEmpty() ||
                    item.user.fullName.lowercase().contains(q) ||
                    item.tenancy.flatNumber.lowercase().contains(q) ||
                    item.user.phone.contains(q))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val invoices: StateFlow<List<InvoiceWithDetails>> = combine(
        authState,
        _selectedMonth
    ) { auth, month -> auth to month }
        .flatMapLatest { (auth, month) ->
            if (auth is AuthUiState.Authenticated) {
                repository.observeInvoicesForMonth(auth.user, month)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val groupMessages: StateFlow<List<ChatMessageEntity>> = repository.observeGroupMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val adminPrivateInbox: StateFlow<List<PrivateChatThreadSummary>> = authState
        .flatMapLatest { auth ->
            if (auth is AuthUiState.Authenticated && auth.user.role == UserRole.ADMIN) {
                repository.observeAdminPrivateInbox()
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val privateMessages: StateFlow<List<ChatMessageEntity>> = combine(
        authState,
        _selectedPrivateTenantId
    ) { auth, tenantId -> auth to tenantId }
        .flatMapLatest { (auth, tenantId) ->
            if (auth is AuthUiState.Authenticated) {
                repository.observePrivateMessages(auth.user, tenantId)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notices: StateFlow<List<NoticeEntity>> = repository.observeNotices()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            val initialUrl = prefs.backendUrl.first().trim()
            if (initialUrl.isNotBlank()) {
                withContext(Dispatchers.IO) {
                    runCatching { BackendApiService.create(initialUrl).health() }
                }
            }
            repository.runScheduledChecks(forceReminderCheck = false)
            repository.syncFromServer()
        }
        observeRealtimeSyncSocket()
    }

    private fun observeRealtimeSyncSocket() {
        viewModelScope.launch {
            combine(prefs.backendUrl, prefs.accessToken, authState) { url, token, auth ->
                Triple(url.trim(), token, auth is AuthUiState.Authenticated)
            }.collectLatest { (url, token, isAuthed) ->
                activeWebSocket?.close(1000, "Refresh")
                activeWebSocket = null
                if (isAuthed && url.isNotBlank() && !token.isNullOrBlank()) {
                    while (isActive) {
                        val disconnected = CompletableDeferred<Unit>()
                        activeWebSocket = runCatching {
                            BackendApiService.connectChatWebSocket(
                                baseUrl = url,
                                accessToken = token,
                                listener = object : WebSocketListener() {
                                    override fun onOpen(webSocket: WebSocket, response: Response) {
                                        viewModelScope.launch { repository.syncFromServer() }
                                    }

                                    override fun onMessage(webSocket: WebSocket, text: String) {
                                        viewModelScope.launch { repository.syncFromServer() }
                                    }

                                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                                        disconnected.complete(Unit)
                                    }

                                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                                        disconnected.complete(Unit)
                                    }
                                }
                            )
                        }.getOrNull()
                        if (activeWebSocket == null) break
                        disconnected.await()
                        activeWebSocket = null
                        delay(8000L)
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        activeWebSocket?.close(1000, "Cleared")
    }

    // --- Actions ---

    fun toggleLanguage() {
        viewModelScope.launch {
            val next = if (language.value == AppLanguage.ENGLISH) {
                AppLanguage.BENGALI
            } else {
                AppLanguage.ENGLISH
            }
            prefs.setLanguage(next)
        }
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch { prefs.setLanguage(lang) }
    }

    fun setBackendUrl(url: String, onDone: ((Boolean) -> Unit)? = null) {
        val normalized = BackendApiService.normalizeUrl(url)
        viewModelScope.launch {
            prefs.setBackendUrl(normalized)
            if (normalized.isBlank()) {
                _backendTestStatus.value = "On-Device SQLite mode active"
                _snackbarEvents.tryEmit("Switched to On-Device SQLite mode")
                onDone?.invoke(true)
                return@launch
            }
            _backendTestStatus.value = "Saved! Connecting to server..."
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val res = BackendApiService.create(normalized).health()
                    "Connected: ${res.app} (${res.status})"
                }
            }
            result.onSuccess { msg ->
                _backendTestStatus.value = msg
                _snackbarEvents.tryEmit(msg)
                if (!prefs.accessToken.first().isNullOrBlank()) {
                    repository.syncFromServer()
                }
                onDone?.invoke(true)
            }.onFailure { err ->
                val msg = "URL saved (server waking up or unreachable): ${BackendApiService.extractErrorDetail(err)}"
                _backendTestStatus.value = msg
                _snackbarEvents.tryEmit(msg)
                onDone?.invoke(false)
            }
        }
    }

    fun applyQrServerUrl(url: String) {
        val normalized = BackendApiService.normalizeUrl(url)
        if (normalized.isBlank()) return
        viewModelScope.launch {
            prefs.setBackendUrl(normalized)
            _backendTestStatus.value = "Connecting to server..."
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val res = BackendApiService.create(normalized).health()
                    "Connected: ${res.app} (${res.status})"
                }
            }
            result.onSuccess { msg ->
                _backendTestStatus.value = msg
            }.onFailure { err ->
                _backendTestStatus.value = "Server saved (waking up): ${BackendApiService.extractErrorDetail(err)}"
            }
        }
    }

    fun linkLocalBuildingToServer(adminPassword: String, onDone: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _isAuthBusy.value = true
            when (val res = repository.linkLocalBuildingToServer(adminPassword)) {
                is AuthResult.Success -> {
                    _isAuthBusy.value = false
                    _snackbarEvents.tryEmit(strings.value.cloudBuildingLinkedMsg)
                    onDone(true, null)
                }
                is AuthResult.Error -> {
                    _isAuthBusy.value = false
                    onDone(false, mapAuthError(res.messageKey, strings.value))
                }
            }
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            if (backendUrl.value.isBlank()) {
                _snackbarEvents.tryEmit(strings.value.connectServerHint)
                return@launch
            }
            _isSyncing.value = true
            repository.syncFromServer()
                .onSuccess { _snackbarEvents.tryEmit(strings.value.syncSuccess) }
                .onFailure { _snackbarEvents.tryEmit(BackendApiService.extractErrorDetail(it)) }
            _isSyncing.value = false
        }
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun setupAdmin(
        fullName: String,
        phone: String,
        password: String,
        buildingName: String = "Basar Malik"
    ) {
        viewModelScope.launch {
            val s = strings.value
            if (fullName.isBlank()) {
                _authError.value = s.fullName
                return@launch
            }
            _isAuthBusy.value = true
            when (val res = repository.createInitialAdmin(fullName, phone, password, buildingName)) {
                is AuthResult.Success -> _authError.value = null
                is AuthResult.Error -> _authError.value = mapAuthError(res.messageKey, s)
            }
            _isAuthBusy.value = false
        }
    }

    fun joinAsMember(
        inviteCode: String,
        fullName: String,
        phone: String,
        password: String,
        flatNumber: String,
        membersCount: Int
    ) {
        viewModelScope.launch {
            val s = strings.value
            _isAuthBusy.value = true
            when (
                val res = repository.joinBuildingAsMember(
                    inviteCode = inviteCode,
                    fullName = fullName,
                    rawPhone = phone,
                    password = password,
                    flatNumber = flatNumber,
                    membersCount = membersCount
                )
            ) {
                is AuthResult.Success -> _authError.value = null
                is AuthResult.Error -> _authError.value = mapAuthError(res.messageKey, s)
            }
            _isAuthBusy.value = false
        }
    }

    fun login(phone: String, password: String, serverUrlOverride: String? = null) {
        viewModelScope.launch {
            val s = strings.value
            _isAuthBusy.value = true
            when (val res = repository.login(phone, password, serverUrlOverride)) {
                is AuthResult.Success -> {
                    _authError.value = null
                    _selectedPrivateTenantId.value = null
                    repository.runScheduledChecks(forceReminderCheck = false)
                }
                is AuthResult.Error -> _authError.value = mapAuthError(res.messageKey, s)
            }
            _isAuthBusy.value = false
        }
    }

    fun logout() {
        viewModelScope.launch {
            _selectedPrivateTenantId.value = null
            repository.logout()
        }
    }

    private fun mapAuthError(key: String, s: AppStrings): String = when (key) {
        "INVALID_PHONE" -> s.invalidPhoneError
        "SHORT_PASSWORD" -> s.emptyPasswordError
        "DEACTIVATED" -> s.deactivatedAccountError
        "INVALID_CREDENTIALS" -> s.invalidCredentialsError
        "INVALID_INVITE_CODE" -> s.invalidInviteCodeError
        "CONNECT_SERVER_FOR_MULTI_PHONE" -> s.connectServerForJoinError
        "ADMIN_EXISTS_LOCAL" -> s.adminAlreadyExistsLocalError
        "FIELDS_REQUIRED" -> s.fieldsRequiredError
        "PHONE_ALREADY_REGISTERED" -> s.phoneAlreadyRegisteredSignInError
        "BACKEND_OUTDATED" -> s.backendOutdatedError
        else -> key
    }

    fun updatePaymentAccounts(
        buildingName: String,
        bkashNumber: String,
        bkashType: String,
        nagadNumber: String,
        nagadType: String,
        rocketNumber: String,
        rocketType: String,
        bankDetails: String,
        onSuccess: () -> Unit
    ) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        viewModelScope.launch {
            repository.updatePaymentAccounts(
                actorId = actor.id,
                buildingName = buildingName,
                bkashNumber = bkashNumber,
                bkashType = bkashType,
                nagadNumber = nagadNumber,
                nagadType = nagadType,
                rocketNumber = rocketNumber,
                rocketType = rocketType,
                bankDetails = bankDetails
            ).onSuccess {
                _snackbarEvents.tryEmit(strings.value.paymentAccountsSaved)
                onSuccess()
            }.onFailure { err ->
                _snackbarEvents.tryEmit(BackendApiService.extractErrorDetail(err))
            }
        }
    }

    fun shiftMonth(delta: Int) {
        _selectedMonth.value = DateUtils.shiftMonth(_selectedMonth.value, delta)
    }

    fun setTenantSearchQuery(query: String) {
        _tenantSearchQuery.value = query
    }

    fun setShowMovedOutTenants(show: Boolean) {
        _showMovedOutTenants.value = show
    }

    fun selectPrivateThread(tenantUserId: Long?) {
        _selectedPrivateTenantId.value = tenantUserId
        val auth = authState.value as? AuthUiState.Authenticated ?: return
        val targetId = tenantUserId ?: if (auth.user.role == UserRole.TENANT) auth.user.id else return
        viewModelScope.launch {
            repository.markPrivateThreadRead(auth.user, targetId)
        }
    }

    fun createTenant(
        fullName: String,
        phone: String,
        password: String,
        flatNumber: String,
        membersCount: Int,
        moveInDate: String,
        monthlyRent: Long,
        onSuccess: () -> Unit
    ) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        viewModelScope.launch {
            val result = repository.createTenantAccount(
                actorId = actor.id,
                fullName = fullName,
                rawPhone = phone,
                password = password,
                flatNumber = flatNumber,
                membersCount = membersCount,
                moveInDate = moveInDate,
                monthlyRent = monthlyRent
            )
            result.onSuccess {
                _snackbarEvents.tryEmit("${it.user.fullName} (${it.tenancy.flatNumber}) added")
                onSuccess()
            }.onFailure { err ->
                val detail = BackendApiService.extractErrorDetail(err)
                _snackbarEvents.tryEmit(mapAuthError(detail, strings.value))
            }
        }
    }

    fun updateTenancy(
        tenancyId: Long,
        fullName: String,
        phone: String,
        flatNumber: String,
        membersCount: Int,
        moveInDate: String,
        monthlyRent: Long,
        onSuccess: () -> Unit
    ) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        viewModelScope.launch {
            val result = repository.updateTenancy(
                actorId = actor.id,
                tenancyId = tenancyId,
                fullName = fullName,
                rawPhone = phone,
                flatNumber = flatNumber,
                membersCount = membersCount,
                moveInDate = moveInDate,
                monthlyRent = monthlyRent
            )
            result.onSuccess {
                _snackbarEvents.tryEmit("Updated flat $flatNumber")
                onSuccess()
            }.onFailure { err ->
                val detail = BackendApiService.extractErrorDetail(err)
                _snackbarEvents.tryEmit(mapAuthError(detail, strings.value))
            }
        }
    }

    fun resetTenantPassword(tenantUserId: Long, newPassword: String, onSuccess: () -> Unit) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        viewModelScope.launch {
            repository.resetTenantPassword(actor.id, tenantUserId, newPassword)
                .onSuccess {
                    _snackbarEvents.tryEmit("Password updated")
                    onSuccess()
                }
                .onFailure { err ->
                    val detail = BackendApiService.extractErrorDetail(err)
                    _snackbarEvents.tryEmit(mapAuthError(detail, strings.value))
                }
        }
    }

    fun endTenancy(tenancyId: Long) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        viewModelScope.launch {
            repository.endTenancy(actor.id, tenancyId)
                .onSuccess { _snackbarEvents.tryEmit("Tenancy ended; history preserved") }
                .onFailure { _snackbarEvents.tryEmit(BackendApiService.extractErrorDetail(it)) }
        }
    }

    fun generateInvoicesForSelectedMonth() {
        viewModelScope.launch {
            val count = repository.generateInvoicesForMonth(_selectedMonth.value, notify = true)
            _snackbarEvents.tryEmit(
                if (count > 0) "Generated $count invoice(s) for ${_selectedMonth.value}"
                else "All active flats already have invoices for ${_selectedMonth.value}"
            )
        }
    }

    fun triggerOverdueReminderCheck() {
        viewModelScope.launch {
            val count = repository.runScheduledChecks(forceReminderCheck = true)
            _snackbarEvents.tryEmit(
                if (count > 0) "Sent rent reminder for $count unpaid flat(s)"
                else "All flats are paid for this month!"
            )
        }
    }

    fun addUtilityCharge(invoiceId: Long, label: String, amount: Long, onSuccess: () -> Unit) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        viewModelScope.launch {
            repository.addInvoiceLineItem(actor.id, invoiceId, label, amount)
                .onSuccess {
                    _snackbarEvents.tryEmit("Added $label")
                    onSuccess()
                }
                .onFailure { _snackbarEvents.tryEmit(BackendApiService.extractErrorDetail(it)) }
        }
    }

    fun updateInvoiceAmountDue(
        invoiceId: Long,
        newAmountDue: Long,
        newDueDate: String,
        onSuccess: () -> Unit
    ) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        viewModelScope.launch {
            repository.updateInvoiceAmountDue(actor.id, invoiceId, newAmountDue, newDueDate)
                .onSuccess {
                    _snackbarEvents.tryEmit("Updated amount due to ${DateUtils.formatBdt(newAmountDue)}")
                    onSuccess()
                }
                .onFailure { _snackbarEvents.tryEmit(BackendApiService.extractErrorDetail(it)) }
        }
    }

    private val _isSubmittingPayment = MutableStateFlow(false)
    val isSubmittingPayment: StateFlow<Boolean> = _isSubmittingPayment

    private fun mapPaymentError(err: Throwable, s: AppStrings): String {
        val raw = err.message?.takeIf { it.isNotBlank() } ?: BackendApiService.extractErrorDetail(err)
        return when (raw.trim().uppercase()) {
            "TRX_REQUIRED" -> s.trxRequiredError
            "TRX_ALREADY_USED" -> s.trxAlreadyUsedError
            "BACKEND_OUTDATED" -> s.backendOutdatedError
            else -> BackendApiService.extractErrorDetail(err).takeIf { it != "Network error" } ?: raw
        }
    }

    fun recordPayment(
        invoiceId: Long,
        amount: Long,
        method: PaymentMethod,
        transactionRef: String,
        senderPhone: String = "",
        clientRequestId: String? = null,
        onResult: (Boolean, String?) -> Unit
    ) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        if (_isSubmittingPayment.value) return
        viewModelScope.launch {
            _isSubmittingPayment.value = true
            try {
                repository.recordPayment(
                    actorId = actor.id,
                    invoiceId = invoiceId,
                    amount = amount,
                    method = method,
                    transactionRef = transactionRef,
                    senderPhone = senderPhone,
                    clientRequestId = clientRequestId
                ).onSuccess {
                    val msg = if (actor.role == UserRole.ADMIN) {
                        "Recorded payment of ${DateUtils.formatBdt(amount)}"
                    } else {
                        strings.value.paymentSubmittedForApproval
                    }
                    _snackbarEvents.tryEmit(msg)
                    onResult(true, null)
                }.onFailure { err ->
                    val mapped = mapPaymentError(err, strings.value)
                    _snackbarEvents.tryEmit(mapped)
                    onResult(false, mapped)
                }
            } finally {
                _isSubmittingPayment.value = false
            }
        }
    }

    fun submitMemberPaymentForSelectedMonth(
        amount: Long,
        method: PaymentMethod,
        transactionRef: String,
        senderPhone: String = "",
        clientRequestId: String? = null,
        onResult: (Boolean, String?) -> Unit
    ) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        if (_isSubmittingPayment.value) return
        viewModelScope.launch {
            _isSubmittingPayment.value = true
            try {
                repository.submitMemberPaymentForMonth(
                    actorId = actor.id,
                    month = _selectedMonth.value,
                    amount = amount,
                    method = method,
                    transactionRef = transactionRef,
                    senderPhone = senderPhone,
                    clientRequestId = clientRequestId
                ).onSuccess {
                    _snackbarEvents.tryEmit(strings.value.paymentSubmittedForApproval)
                    onResult(true, null)
                }.onFailure { err ->
                    val mapped = mapPaymentError(err, strings.value)
                    _snackbarEvents.tryEmit(mapped)
                    onResult(false, mapped)
                }
            } finally {
                _isSubmittingPayment.value = false
            }
        }
    }

    fun approvePayment(paymentId: Long) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        viewModelScope.launch {
            repository.approvePayment(actor.id, paymentId)
                .onSuccess { _snackbarEvents.tryEmit(strings.value.paymentApprovedMsg) }
                .onFailure { _snackbarEvents.tryEmit(BackendApiService.extractErrorDetail(it)) }
        }
    }

    fun rejectPayment(paymentId: Long, reason: String, onSuccess: () -> Unit) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        viewModelScope.launch {
            repository.rejectPayment(actor.id, paymentId, reason)
                .onSuccess {
                    _snackbarEvents.tryEmit(strings.value.paymentRejectedMsg)
                    onSuccess()
                }
                .onFailure { _snackbarEvents.tryEmit(BackendApiService.extractErrorDetail(it)) }
        }
    }

    fun reversePayment(paymentId: Long, reason: String, onSuccess: () -> Unit) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        viewModelScope.launch {
            repository.reversePayment(actor.id, paymentId, reason)
                .onSuccess {
                    _snackbarEvents.tryEmit("Reversal entry recorded")
                    onSuccess()
                }
                .onFailure { _snackbarEvents.tryEmit(BackendApiService.extractErrorDetail(it)) }
        }
    }

    fun sendGroupMessage(content: String) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        viewModelScope.launch {
            repository.sendGroupMessage(actor.id, content)
                .onFailure { _snackbarEvents.tryEmit(BackendApiService.extractErrorDetail(it)) }
        }
    }

    fun sendPrivateMessage(content: String) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        val targetTenantId = if (actor.role == UserRole.ADMIN) {
            _selectedPrivateTenantId.value ?: return
        } else {
            actor.id
        }
        viewModelScope.launch {
            repository.sendPrivateMessage(actor.id, targetTenantId, content)
                .onFailure { _snackbarEvents.tryEmit(BackendApiService.extractErrorDetail(it)) }
        }
    }

    fun togglePinGroupMessage(messageId: Long, pin: Boolean) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        viewModelScope.launch {
            repository.togglePinGroupMessage(actor.id, messageId, pin)
                .onFailure { _snackbarEvents.tryEmit(BackendApiService.extractErrorDetail(it)) }
        }
    }

    fun postNotice(
        title: String,
        body: String,
        category: NoticeCategory,
        isPinned: Boolean,
        onSuccess: () -> Unit
    ) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        viewModelScope.launch {
            repository.postNotice(actor.id, title, body, category, isPinned)
                .onSuccess {
                    _snackbarEvents.tryEmit("Notice published")
                    onSuccess()
                }
                .onFailure { _snackbarEvents.tryEmit(BackendApiService.extractErrorDetail(it)) }
        }
    }

    fun deleteNotice(noticeId: Long) {
        val actor = (authState.value as? AuthUiState.Authenticated)?.user ?: return
        viewModelScope.launch {
            repository.deleteNotice(actor.id, noticeId)
        }
    }
}
