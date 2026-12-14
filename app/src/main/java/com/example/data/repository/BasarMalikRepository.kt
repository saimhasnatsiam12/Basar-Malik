package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.BasarMalikDatabase
import com.example.data.local.BuildingProfileEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.NoticeEntity
import com.example.data.local.RentInvoiceEntity
import com.example.data.local.RentInvoiceLineItemEntity
import com.example.data.local.RentPaymentEntity
import com.example.data.local.TenancyEntity
import com.example.data.local.UserEntity
import com.example.data.model.BuildingSummary
import com.example.data.model.ChatChannel
import com.example.data.model.InvoiceStatus
import com.example.data.model.InvoiceWithDetails
import com.example.data.model.NoticeCategory
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.PrivateChatThreadSummary
import com.example.data.model.TenantWithTenancy
import com.example.data.model.UserRole
import com.example.data.prefs.SessionPreferences
import com.example.data.remote.AddLineItemRequest
import com.example.data.remote.BackendApiService
import com.example.data.remote.CreateMessageRequest
import com.example.data.remote.CreateNoticeRequest
import com.example.data.remote.CreatePaymentRequest
import com.example.data.remote.CreateTenantRequest
import com.example.data.remote.GenerateInvoicesRequest
import com.example.data.remote.JoinBuildingRequest
import com.example.data.remote.LoginRequest
import com.example.data.remote.PaymentAccountsRequest
import com.example.data.remote.PinMessageRequest
import com.example.data.remote.ReasonRequest
import com.example.data.remote.ResetPasswordRequest
import com.example.data.remote.SelfPayRequest
import com.example.data.remote.SetupAdminRequest
import com.example.data.remote.SyncStateResponse
import com.example.data.remote.UpdateInvoiceRequest
import com.example.data.remote.UpdateTenantRequest
import com.example.data.security.DateUtils
import com.example.data.security.PasswordHasher
import com.example.data.security.PhoneUtils
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import kotlin.random.Random

sealed class AuthResult {
    data class Success(val user: UserEntity) : AuthResult()
    data class Error(val messageKey: String) : AuthResult()
}

class BasarMalikRepository(
    private val db: BasarMalikDatabase,
    private val prefs: SessionPreferences,
    private val notifications: NotificationHelper
) {
    private val buildingDao = db.buildingProfileDao()
    private val userDao = db.userDao()
    private val tenancyDao = db.tenancyDao()
    private val rentDao = db.rentDao()
    private val chatDao = db.chatDao()
    private val noticeDao = db.noticeDao()

    private val paymentMutex = Mutex()
    private val processedPaymentReqIds = mutableSetOf<String>()
    private val genericTrxPlaceholders = setOf("CASH", "BKASH", "NAGAD", "ROCKET", "BANK")

    fun observeAdminExists(): Flow<Boolean> = userDao.observeAdmin().combine(flowOf(Unit)) { admin, _ ->
        admin != null
    }

    fun observeCurrentUser(userId: Long?): Flow<UserEntity?> {
        return if (userId == null) flowOf(null) else userDao.observeById(userId)
    }

    fun observeBuildingProfile(): Flow<BuildingProfileEntity?> = buildingDao.observeProfile()

    private suspend fun getRemoteContext(): Pair<BackendApiService, String>? {
        val url = prefs.backendUrl.first().trim()
        val token = prefs.accessToken.first()?.trim()
        if (url.isBlank() || token.isNullOrBlank()) return null
        return BackendApiService.create(url) to "Bearer $token"
    }

    private suspend fun getRemoteApiOnly(): BackendApiService? {
        val url = prefs.backendUrl.first().trim()
        if (url.isBlank()) return null
        return BackendApiService.create(url)
    }

    suspend fun syncFromServer(): Result<Unit> {
        val (api, bearer) = getRemoteContext() ?: return Result.success(Unit)
        return withContext(Dispatchers.IO) {
            runCatching {
                val snapshot = api.getSyncState(bearer)
                applySnapshotToRoom(snapshot)
            }
        }
    }

    private suspend fun applySnapshotToRoom(snapshot: SyncStateResponse) {
        val b = snapshot.building
        val profile = BuildingProfileEntity(
            id = 1L,
            buildingName = b.name.ifBlank { "Basar Malik" },
            inviteCode = b.invite_code,
            adminName = b.admin_name,
            adminPhone = b.admin_phone,
            bkashNumber = b.bkash_number,
            bkashType = b.bkash_type.ifBlank { "Personal" },
            nagadNumber = b.nagad_number,
            nagadType = b.nagad_type.ifBlank { "Personal" },
            rocketNumber = b.rocket_number,
            rocketType = b.rocket_type.ifBlank { "Personal" },
            bankDetails = b.bank_details,
            updatedAt = System.currentTimeMillis()
        )
        val users = snapshot.users.map { dto ->
            UserEntity(
                id = dto.id,
                fullName = dto.full_name,
                phone = dto.phone,
                passwordHash = "",
                role = runCatching { UserRole.valueOf(dto.role) }.getOrDefault(UserRole.TENANT),
                isActive = dto.is_active,
                createdAt = dto.created_at
            )
        }
        val tenancies = snapshot.tenancies.map { dto ->
            TenancyEntity(
                id = dto.id,
                userId = dto.user_id,
                flatNumber = dto.flat_number,
                membersCount = dto.members_count,
                moveInDate = dto.move_in_date,
                moveOutDate = dto.move_out_date,
                monthlyRent = dto.monthly_rent,
                isActive = dto.is_active,
                createdAt = dto.created_at
            )
        }
        val invoices = snapshot.invoices.map { dto ->
            RentInvoiceEntity(
                id = dto.id,
                tenancyId = dto.tenancy_id,
                month = dto.month,
                amountDue = dto.amount_due,
                dueDate = dto.due_date,
                createdAt = dto.created_at
            )
        }
        val lineItems = snapshot.line_items.map { dto ->
            RentInvoiceLineItemEntity(
                id = dto.id,
                invoiceId = dto.invoice_id,
                label = dto.label,
                amount = dto.amount
            )
        }
        val payments = snapshot.payments.map { dto ->
            RentPaymentEntity(
                id = dto.id,
                invoiceId = dto.invoice_id,
                amount = dto.amount,
                method = runCatching { PaymentMethod.valueOf(dto.method) }.getOrDefault(PaymentMethod.CASH),
                status = runCatching { PaymentStatus.valueOf(dto.status) }.getOrDefault(PaymentStatus.VERIFIED),
                senderPhone = dto.sender_phone,
                transactionRef = dto.transaction_ref,
                recordedByUserId = dto.recorded_by_user_id,
                reversedPaymentId = dto.reversed_payment_id,
                reversalReason = dto.reversal_reason,
                createdAt = dto.created_at
            )
        }
        val messages = snapshot.messages.map { dto ->
            ChatMessageEntity(
                id = dto.id,
                channelType = runCatching { ChatChannel.valueOf(dto.channel_type) }.getOrDefault(ChatChannel.GROUP),
                tenantUserId = dto.tenant_user_id,
                senderUserId = dto.sender_user_id,
                senderName = dto.sender_name,
                senderFlat = dto.sender_flat,
                senderRole = runCatching { UserRole.valueOf(dto.sender_role) }.getOrDefault(UserRole.TENANT),
                content = dto.content,
                isPinned = dto.is_pinned,
                isReadByAdmin = dto.is_read_by_admin,
                isReadByTenant = dto.is_read_by_tenant,
                createdAt = dto.created_at
            )
        }
        val notices = snapshot.notices.map { dto ->
            NoticeEntity(
                id = dto.id,
                title = dto.title,
                body = dto.body,
                category = runCatching { NoticeCategory.valueOf(dto.category) }.getOrDefault(NoticeCategory.GENERAL),
                createdByUserId = dto.created_by_user_id,
                isPinned = dto.is_pinned,
                createdAt = dto.created_at
            )
        }

        db.withTransaction {
            rentDao.clearAllPayments()
            rentDao.clearAllLineItems()
            rentDao.clearAllInvoices()
            tenancyDao.clearAll()
            chatDao.clearAll()
            noticeDao.clearAll()
            userDao.clearAll()
            buildingDao.clearAll()

            buildingDao.upsert(profile)
            userDao.insertAll(users)
            tenancyDao.insertAll(tenancies)
            rentDao.insertInvoices(invoices)
            rentDao.insertLineItems(lineItems)
            rentDao.insertPayments(payments)
            chatDao.insertAll(messages)
            noticeDao.insertAll(notices)
        }
    }

    // --- Auth & Building Connection ---

    suspend fun createInitialAdmin(
        fullName: String,
        rawPhone: String,
        password: String,
        buildingName: String = "Basar Malik"
    ): AuthResult {
        val phone = PhoneUtils.normalizeBdPhone(rawPhone)
        if (!PhoneUtils.isValidBdPhone(phone)) return AuthResult.Error("INVALID_PHONE")
        if (password.length < 4) return AuthResult.Error("SHORT_PASSWORD")

        val remoteApi = getRemoteApiOnly()
        if (remoteApi != null) {
            return withContext(Dispatchers.IO) {
                try {
                    val res = remoteApi.setupAdmin(
                        SetupAdminRequest(
                            building_name = buildingName.trim().ifBlank { "Basar Malik" },
                            full_name = fullName.trim(),
                            phone = phone,
                            password = password
                        )
                    )
                    prefs.setSession(res.user.id, res.access_token)
                    val snapshot = remoteApi.getSyncState("Bearer ${res.access_token}")
                    applySnapshotToRoom(snapshot)
                    val created = userDao.getById(res.user.id) ?: UserEntity(
                        id = res.user.id,
                        fullName = res.user.fullNameSafe(),
                        phone = res.user.phone,
                        passwordHash = "",
                        role = UserRole.ADMIN,
                        isActive = true
                    )
                    AuthResult.Success(created)
                } catch (err: Exception) {
                    AuthResult.Error(BackendApiService.extractErrorDetail(err))
                }
            }
        }

        // Local-only mode
        if (userDao.getAdmin() != null) {
            return AuthResult.Error("ADMIN_EXISTS_LOCAL")
        }
        val admin = UserEntity(
            fullName = fullName.trim(),
            phone = phone,
            passwordHash = PasswordHasher.hash(password),
            role = UserRole.ADMIN,
            isActive = true
        )
        val id = userDao.insert(admin)
        val created = admin.copy(id = id)
        val existingProfile = buildingDao.getProfile()
        val inviteCode = existingProfile?.inviteCode?.takeIf { it.isNotBlank() }
            ?: "BM-${Random.nextInt(1000, 9999)}"
        buildingDao.upsert(
            BuildingProfileEntity(
                id = 1L,
                buildingName = buildingName.trim().ifBlank { "Basar Malik" },
                inviteCode = inviteCode,
                adminName = created.fullName,
                adminPhone = created.phone,
                bkashNumber = existingProfile?.bkashNumber ?: "",
                bkashType = existingProfile?.bkashType ?: "Personal",
                nagadNumber = existingProfile?.nagadNumber ?: "",
                nagadType = existingProfile?.nagadType ?: "Personal",
                rocketNumber = existingProfile?.rocketNumber ?: "",
                rocketType = existingProfile?.rocketType ?: "Personal",
                bankDetails = existingProfile?.bankDetails ?: ""
            )
        )
        prefs.setSession(id, null)
        return AuthResult.Success(created)
    }

    suspend fun joinBuildingAsMember(
        inviteCode: String,
        fullName: String,
        rawPhone: String,
        password: String,
        flatNumber: String,
        membersCount: Int
    ): AuthResult {
        val code = inviteCode.trim().uppercase()
        if (code.isBlank()) return AuthResult.Error("INVALID_INVITE_CODE")
        val phone = PhoneUtils.normalizeBdPhone(rawPhone)
        if (!PhoneUtils.isValidBdPhone(phone)) return AuthResult.Error("INVALID_PHONE")
        if (password.length < 4) return AuthResult.Error("SHORT_PASSWORD")
        if (fullName.isBlank() || flatNumber.isBlank()) return AuthResult.Error("FIELDS_REQUIRED")

        val remoteApi = getRemoteApiOnly()
        if (remoteApi != null) {
            return withContext(Dispatchers.IO) {
                try {
                    val res = remoteApi.joinBuilding(
                        JoinBuildingRequest(
                            invite_code = code,
                            full_name = fullName.trim(),
                            phone = phone,
                            password = password,
                            flat_number = flatNumber.trim().uppercase(),
                            members_count = membersCount.coerceAtLeast(1)
                        )
                    )
                    prefs.setSession(res.user.id, res.access_token)
                    val snapshot = remoteApi.getSyncState("Bearer ${res.access_token}")
                    applySnapshotToRoom(snapshot)
                    val member = userDao.getById(res.user.id) ?: UserEntity(
                        id = res.user.id,
                        fullName = res.user.full_name,
                        phone = res.user.phone,
                        passwordHash = "",
                        role = UserRole.TENANT,
                        isActive = true
                    )
                    AuthResult.Success(member)
                } catch (err: Exception) {
                    AuthResult.Error(BackendApiService.extractErrorDetail(err))
                }
            }
        }

        // Local-only mode: match building invite code on this device
        val profile = buildingDao.getProfile()
        if (profile == null || profile.inviteCode.uppercase() != code) {
            return AuthResult.Error("CONNECT_SERVER_FOR_MULTI_PHONE")
        }
        if (userDao.getByPhone(phone) != null) {
            return AuthResult.Error("Phone number already registered")
        }
        val member = UserEntity(
            fullName = fullName.trim(),
            phone = phone,
            passwordHash = PasswordHasher.hash(password),
            role = UserRole.TENANT,
            isActive = true
        )
        val userId = userDao.insert(member)
        val tenancy = TenancyEntity(
            userId = userId,
            flatNumber = flatNumber.trim().uppercase(),
            membersCount = membersCount.coerceAtLeast(1),
            moveInDate = DateUtils.todayIso(),
            monthlyRent = 0L,
            isActive = true
        )
        tenancyDao.insert(tenancy)
        prefs.setSession(userId, null)
        return AuthResult.Success(member.copy(id = userId))
    }

    suspend fun login(
        rawPhone: String,
        password: String,
        serverUrlOverride: String? = null
    ): AuthResult {
        val overrideUrl = serverUrlOverride
            ?.let { BackendApiService.normalizeUrl(it) }
            ?.takeIf { it.isNotBlank() }
        if (overrideUrl != null) {
            prefs.setBackendUrl(overrideUrl)
        }
        val phone = PhoneUtils.normalizeBdPhone(rawPhone)
        if (!PhoneUtils.isValidBdPhone(phone)) {
            return AuthResult.Error("INVALID_PHONE")
        }

        val remoteApi = getRemoteApiOnly()
        if (remoteApi != null) {
            return withContext(Dispatchers.IO) {
                try {
                    val res = remoteApi.login(LoginRequest(phone = phone, password = password))
                    prefs.setSession(res.user.id, res.access_token)
                    val snapshot = remoteApi.getSyncState("Bearer ${res.access_token}")
                    applySnapshotToRoom(snapshot)
                    val loggedIn = userDao.getById(res.user.id) ?: UserEntity(
                        id = res.user.id,
                        fullName = res.user.full_name,
                        phone = res.user.phone,
                        passwordHash = "",
                        role = runCatching { UserRole.valueOf(res.user.role) }.getOrDefault(UserRole.TENANT),
                        isActive = res.user.is_active
                    )
                    AuthResult.Success(loggedIn)
                } catch (err: Exception) {
                    AuthResult.Error(BackendApiService.extractErrorDetail(err))
                }
            }
        }

        val user = userDao.getByPhone(phone) ?: return AuthResult.Error("INVALID_CREDENTIALS")
        if (!user.isActive) {
            return AuthResult.Error("DEACTIVATED")
        }
        if (!PasswordHasher.verify(password, user.passwordHash)) {
            return AuthResult.Error("INVALID_CREDENTIALS")
        }
        prefs.setSession(user.id, null)
        return AuthResult.Success(user)
    }

    suspend fun logout() {
        prefs.setLoggedInUserId(null)
    }

    suspend fun linkLocalBuildingToServer(adminPassword: String): AuthResult {
        val remoteApi = getRemoteApiOnly()
            ?: return AuthResult.Error("CONNECT_SERVER_FOR_MULTI_PHONE")
        val admin = userDao.getAdmin()
            ?: return AuthResult.Error("INVALID_CREDENTIALS")
        if (adminPassword.length < 4) {
            return AuthResult.Error("SHORT_PASSWORD")
        }
        val localProfile = buildingDao.getProfile()

        return withContext(Dispatchers.IO) {
            try {
                val authRes = try {
                    remoteApi.setupAdmin(
                        SetupAdminRequest(
                            building_name = localProfile?.buildingName?.ifBlank { "Basar Malik" } ?: "Basar Malik",
                            full_name = admin.fullName,
                            phone = admin.phone,
                            password = adminPassword
                        )
                    )
                } catch (setupErr: Exception) {
                    val detail = BackendApiService.extractErrorDetail(setupErr)
                    if (detail.contains("already registered", ignoreCase = true)) {
                        remoteApi.login(LoginRequest(phone = admin.phone, password = adminPassword))
                    } else {
                        throw setupErr
                    }
                }

                prefs.setSession(authRes.user.id, authRes.access_token)
                val bearer = "Bearer ${authRes.access_token}"

                // Push locally configured payment numbers if present and server doesn't have them yet
                if (localProfile != null) {
                    val hasLocalPayments = localProfile.bkashNumber.isNotBlank() ||
                        localProfile.nagadNumber.isNotBlank() ||
                        localProfile.rocketNumber.isNotBlank() ||
                        localProfile.bankDetails.isNotBlank()
                    val serverEmpty = authRes.building.bkash_number.isBlank() &&
                        authRes.building.nagad_number.isBlank() &&
                        authRes.building.rocket_number.isBlank() &&
                        authRes.building.bank_details.isBlank()
                    if (hasLocalPayments && serverEmpty) {
                        runCatching {
                            remoteApi.updatePaymentAccounts(
                                bearer,
                                PaymentAccountsRequest(
                                    building_name = localProfile.buildingName.ifBlank { null },
                                    bkash_number = localProfile.bkashNumber,
                                    bkash_type = localProfile.bkashType.ifBlank { "Personal" },
                                    nagad_number = localProfile.nagadNumber,
                                    nagad_type = localProfile.nagadType.ifBlank { "Personal" },
                                    rocket_number = localProfile.rocketNumber,
                                    rocket_type = localProfile.rocketType.ifBlank { "Personal" },
                                    bank_details = localProfile.bankDetails
                                )
                            )
                        }
                    }
                }

                val snapshot = remoteApi.getSyncState(bearer)
                applySnapshotToRoom(snapshot)
                val syncedAdmin = userDao.getById(authRes.user.id) ?: admin.copy(id = authRes.user.id)
                AuthResult.Success(syncedAdmin)
            } catch (err: Exception) {
                AuthResult.Error(BackendApiService.extractErrorDetail(err))
            }
        }
    }

    // --- Payment Accounts (bKash, Nagad, Rocket, Bank) ---

    suspend fun updatePaymentAccounts(
        actorId: Long,
        buildingName: String,
        bkashNumber: String,
        bkashType: String,
        nagadNumber: String,
        nagadType: String,
        rocketNumber: String,
        rocketType: String,
        bankDetails: String
    ): Result<Unit> {
        val actor = userDao.getById(actorId)
            ?: return Result.failure(IllegalStateException("Unauthorized"))
        if (actor.role != UserRole.ADMIN || !actor.isActive) {
            return Result.failure(IllegalStateException("Only Admin can configure payment numbers"))
        }

        val cleanBkash = normalizeOptionalWallet(bkashNumber)
        val cleanNagad = normalizeOptionalWallet(nagadNumber)
        val cleanRocket = normalizeOptionalWallet(rocketNumber)

        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return withContext(Dispatchers.IO) {
                runCatching {
                    api.updatePaymentAccounts(
                        bearer,
                        PaymentAccountsRequest(
                            building_name = buildingName.trim().ifBlank { null },
                            bkash_number = cleanBkash,
                            bkash_type = bkashType.trim().ifBlank { "Personal" },
                            nagad_number = cleanNagad,
                            nagad_type = nagadType.trim().ifBlank { "Personal" },
                            rocket_number = cleanRocket,
                            rocket_type = rocketType.trim().ifBlank { "Personal" },
                            bank_details = bankDetails.trim()
                        )
                    )
                    val snapshot = api.getSyncState(bearer)
                    applySnapshotToRoom(snapshot)
                }
            }
        }

        val existing = buildingDao.getProfile()
        buildingDao.upsert(
            BuildingProfileEntity(
                id = 1L,
                buildingName = buildingName.trim().ifBlank { existing?.buildingName ?: "Basar Malik" },
                inviteCode = existing?.inviteCode?.ifBlank { "BM-${Random.nextInt(1000, 9999)}" }
                    ?: "BM-${Random.nextInt(1000, 9999)}",
                adminName = existing?.adminName?.ifBlank { actor.fullName } ?: actor.fullName,
                adminPhone = existing?.adminPhone?.ifBlank { actor.phone } ?: actor.phone,
                bkashNumber = cleanBkash,
                bkashType = bkashType.trim().ifBlank { "Personal" },
                nagadNumber = cleanNagad,
                nagadType = nagadType.trim().ifBlank { "Personal" },
                rocketNumber = cleanRocket,
                rocketType = rocketType.trim().ifBlank { "Personal" },
                bankDetails = bankDetails.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
        return Result.success(Unit)
    }

    private fun normalizeOptionalWallet(raw: String): String {
        val t = raw.trim()
        if (t.isBlank()) return ""
        val normalized = PhoneUtils.normalizeBdPhone(t)
        return if (PhoneUtils.isValidBdPhone(normalized)) normalized else t
    }

    // --- Tenants / Members Management (ADMIN only) ---

    fun observeTenantsWithTenancy(): Flow<List<TenantWithTenancy>> {
        return combine(
            userDao.observeAllTenants(),
            tenancyDao.observeAllTenancies()
        ) { users, tenancies ->
            val userMap = users.associateBy { it.id }
            tenancies.mapNotNull { tenancy ->
                val user = userMap[tenancy.userId] ?: return@mapNotNull null
                TenantWithTenancy(user = user, tenancy = tenancy)
            }
        }
    }

    suspend fun createTenantAccount(
        actorId: Long,
        fullName: String,
        rawPhone: String,
        password: String,
        flatNumber: String,
        membersCount: Int,
        moveInDate: String,
        monthlyRent: Long
    ): Result<TenantWithTenancy> {
        val actor = userDao.getById(actorId)
            ?: return Result.failure(IllegalStateException("Unauthorized"))
        if (actor.role != UserRole.ADMIN || !actor.isActive) {
            return Result.failure(IllegalStateException("Only active Admin can create member accounts"))
        }
        val phone = PhoneUtils.normalizeBdPhone(rawPhone)
        if (!PhoneUtils.isValidBdPhone(phone)) {
            return Result.failure(IllegalArgumentException("INVALID_PHONE"))
        }
        if (password.length < 4) {
            return Result.failure(IllegalArgumentException("SHORT_PASSWORD"))
        }

        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return withContext(Dispatchers.IO) {
                runCatching {
                    api.createTenant(
                        bearer,
                        CreateTenantRequest(
                            full_name = fullName.trim(),
                            phone = phone,
                            password = password,
                            flat_number = flatNumber.trim().uppercase(),
                            members_count = membersCount.coerceAtLeast(1),
                            move_in_date = moveInDate.ifBlank { DateUtils.todayIso() },
                            monthly_rent = monthlyRent.coerceAtLeast(0L)
                        )
                    )
                    val snapshot = api.getSyncState(bearer)
                    applySnapshotToRoom(snapshot)
                    val u = userDao.getByPhone(phone)!!
                    val t = tenancyDao.getLatestTenancyForUser(u.id)!!
                    TenantWithTenancy(u, t)
                }
            }
        }

        if (userDao.getByPhone(phone) != null) {
            return Result.failure(IllegalArgumentException("Phone number already registered"))
        }

        val user = UserEntity(
            fullName = fullName.trim(),
            phone = phone,
            passwordHash = PasswordHasher.hash(password),
            role = UserRole.TENANT,
            isActive = true
        )
        val userId = userDao.insert(user)
        val tenancy = TenancyEntity(
            userId = userId,
            flatNumber = flatNumber.trim().uppercase(),
            membersCount = membersCount.coerceAtLeast(1),
            moveInDate = moveInDate.ifBlank { DateUtils.todayIso() },
            monthlyRent = monthlyRent.coerceAtLeast(0L),
            isActive = true
        )
        val tenancyId = tenancyDao.insert(tenancy)
        ensureInvoiceForTenancy(tenancy.copy(id = tenancyId), DateUtils.currentMonth())
        return Result.success(TenantWithTenancy(user.copy(id = userId), tenancy.copy(id = tenancyId)))
    }

    suspend fun updateTenancy(
        actorId: Long,
        tenancyId: Long,
        fullName: String,
        rawPhone: String,
        flatNumber: String,
        membersCount: Int,
        moveInDate: String,
        monthlyRent: Long
    ): Result<Unit> {
        val actor = userDao.getById(actorId)
        if (actor?.role != UserRole.ADMIN || !actor.isActive) {
            return Result.failure(IllegalStateException("Admin permission required"))
        }
        val phone = PhoneUtils.normalizeBdPhone(rawPhone)
        if (!PhoneUtils.isValidBdPhone(phone)) {
            return Result.failure(IllegalArgumentException("INVALID_PHONE"))
        }

        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return withContext(Dispatchers.IO) {
                runCatching {
                    api.updateTenant(
                        bearer,
                        tenancyId,
                        UpdateTenantRequest(
                            full_name = fullName.trim(),
                            phone = phone,
                            flat_number = flatNumber.trim().uppercase(),
                            members_count = membersCount.coerceAtLeast(1),
                            move_in_date = moveInDate.trim(),
                            monthly_rent = monthlyRent.coerceAtLeast(0L)
                        )
                    )
                    applySnapshotToRoom(api.getSyncState(bearer))
                }
            }
        }

        val tenancy = tenancyDao.getById(tenancyId)
            ?: return Result.failure(IllegalArgumentException("Tenancy not found"))
        val user = userDao.getById(tenancy.userId)
            ?: return Result.failure(IllegalArgumentException("User not found"))
        val existingByPhone = userDao.getByPhone(phone)
        if (existingByPhone != null && existingByPhone.id != user.id) {
            return Result.failure(IllegalArgumentException("Phone already belongs to another user"))
        }

        userDao.update(user.copy(fullName = fullName.trim(), phone = phone))
        tenancyDao.update(
            tenancy.copy(
                flatNumber = flatNumber.trim().uppercase(),
                membersCount = membersCount.coerceAtLeast(1),
                moveInDate = moveInDate.ifBlank { tenancy.moveInDate },
                monthlyRent = monthlyRent.coerceAtLeast(0L)
            )
        )
        return Result.success(Unit)
    }

    suspend fun resetTenantPassword(actorId: Long, tenantUserId: Long, newPassword: String): Result<Unit> {
        val actor = userDao.getById(actorId)
        if (actor?.role != UserRole.ADMIN || !actor.isActive) {
            return Result.failure(IllegalStateException("Admin permission required"))
        }
        if (newPassword.length < 4) {
            return Result.failure(IllegalArgumentException("SHORT_PASSWORD"))
        }

        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return withContext(Dispatchers.IO) {
                runCatching {
                    api.resetTenantPassword(bearer, tenantUserId, ResetPasswordRequest(newPassword))
                    Unit
                }
            }
        }

        val target = userDao.getById(tenantUserId)
            ?: return Result.failure(IllegalArgumentException("Tenant not found"))
        userDao.update(target.copy(passwordHash = PasswordHasher.hash(newPassword)))
        return Result.success(Unit)
    }

    suspend fun endTenancy(actorId: Long, tenancyId: Long): Result<Unit> {
        val actor = userDao.getById(actorId)
        if (actor?.role != UserRole.ADMIN || !actor.isActive) {
            return Result.failure(IllegalStateException("Admin permission required"))
        }

        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return withContext(Dispatchers.IO) {
                runCatching {
                    api.endTenancy(bearer, tenancyId)
                    applySnapshotToRoom(api.getSyncState(bearer))
                }
            }
        }

        val tenancy = tenancyDao.getById(tenancyId)
            ?: return Result.failure(IllegalArgumentException("Tenancy not found"))
        val user = userDao.getById(tenancy.userId)
            ?: return Result.failure(IllegalArgumentException("User not found"))
        tenancyDao.update(tenancy.copy(isActive = false, moveOutDate = DateUtils.todayIso()))
        userDao.update(user.copy(isActive = false))
        return Result.success(Unit)
    }

    // --- Rent Invoices & Payments ---

    fun observeInvoicesForMonth(viewer: UserEntity, month: String): Flow<List<InvoiceWithDetails>> {
        val invoicesFlow = if (viewer.role == UserRole.ADMIN) {
            rentDao.observeInvoicesForMonth(month)
        } else {
            rentDao.observeInvoicesForTenantUser(viewer.id)
        }

        val paymentsFlow = if (viewer.role == UserRole.ADMIN) {
            rentDao.observeAllPayments()
        } else {
            rentDao.observePaymentsForTenantUser(viewer.id)
        }

        return combine(
            invoicesFlow,
            tenancyDao.observeAllTenancies(),
            userDao.observeAllTenants(),
            rentDao.observeAllLineItems(),
            paymentsFlow
        ) { invoices, tenancies, tenants, allLineItems, allPayments ->
            val tenancyMap = tenancies.associateBy { it.id }
            val tenantMap = tenants.associateBy { it.id }
            val lineItemsByInvoice = allLineItems.groupBy { it.invoiceId }
            val paymentsByInvoice = allPayments.groupBy { it.invoiceId }
            val today = DateUtils.todayIso()

            invoices
                .filter { viewer.role == UserRole.ADMIN || it.month == month }
                .mapNotNull { invoice ->
                    val tenancy = tenancyMap[invoice.tenancyId] ?: return@mapNotNull null
                    val tenant = tenantMap[tenancy.userId] ?: return@mapNotNull null
                    if (viewer.role != UserRole.ADMIN && tenant.id != viewer.id) {
                        return@mapNotNull null
                    }
                    val invoicePayments = paymentsByInvoice[invoice.id].orEmpty()
                    val lineItems = lineItemsByInvoice[invoice.id].orEmpty()
                    val totalPaid = invoicePayments
                        .filter { it.status == PaymentStatus.VERIFIED }
                        .sumOf { it.amount }
                    val remaining = (invoice.amountDue - totalPaid).coerceAtLeast(0L)
                    val status = computeInvoiceStatus(invoice.amountDue, totalPaid, invoice.dueDate, today)
                    InvoiceWithDetails(
                        invoice = invoice,
                        tenancy = tenancy,
                        tenant = tenant,
                        lineItems = lineItems,
                        payments = invoicePayments,
                        totalPaid = totalPaid,
                        balanceRemaining = remaining,
                        computedStatus = status
                    )
                }
                .sortedBy { it.tenancy.flatNumber }
        }
    }

    fun computeInvoiceStatus(
        amountDue: Long,
        totalPaid: Long,
        dueDateIso: String,
        todayIso: String = DateUtils.todayIso()
    ): InvoiceStatus {
        return when {
            totalPaid >= amountDue && amountDue >= 0 -> InvoiceStatus.PAID
            totalPaid > 0L -> InvoiceStatus.PARTIAL
            DateUtils.isPastDue(dueDateIso, todayIso) -> InvoiceStatus.OVERDUE
            else -> InvoiceStatus.DUE
        }
    }

    suspend fun generateInvoicesForMonth(month: String, notify: Boolean = true): Int {
        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return withContext(Dispatchers.IO) {
                runCatching {
                    val res = api.generateInvoices(bearer, GenerateInvoicesRequest(month))
                    applySnapshotToRoom(api.getSyncState(bearer))
                    res.created_count
                }.getOrDefault(0)
            }
        }

        val activeTenancies = tenancyDao.getActiveTenancies()
        var createdCount = 0
        for (tenancy in activeTenancies) {
            if (ensureInvoiceForTenancy(tenancy, month)) {
                createdCount++
            }
        }
        if (createdCount > 0 && notify) {
            notifications.notifyRentEvent(
                title = "Monthly Rent Invoices Ready",
                body = "Generated $createdCount invoice(s) for $month. Due on the 5th.",
                notificationId = month.hashCode()
            )
        }
        return createdCount
    }

    private suspend fun ensureInvoiceForTenancy(tenancy: TenancyEntity, month: String): Boolean {
        val existing = rentDao.getInvoiceByTenancyAndMonth(tenancy.id, month)
        if (existing != null) return false
        val invoice = RentInvoiceEntity(
            tenancyId = tenancy.id,
            month = month,
            amountDue = tenancy.monthlyRent,
            dueDate = DateUtils.defaultDueDateForMonth(month)
        )
        val invoiceId = rentDao.insertInvoice(invoice)
        if (invoiceId > 0L) {
            rentDao.insertLineItem(
                RentInvoiceLineItemEntity(
                    invoiceId = invoiceId,
                    label = "Base Monthly Rent (Flat ${tenancy.flatNumber})",
                    amount = tenancy.monthlyRent
                )
            )
            return true
        }
        return false
    }

    suspend fun addInvoiceLineItem(
        actorId: Long,
        invoiceId: Long,
        label: String,
        amount: Long
    ): Result<Unit> {
        val actor = userDao.getById(actorId)
        if (actor?.role != UserRole.ADMIN || !actor.isActive) {
            return Result.failure(IllegalStateException("Only Admin can add utility charges"))
        }
        if (label.isBlank() || amount <= 0L) {
            return Result.failure(IllegalArgumentException("Enter a valid charge label and amount"))
        }

        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return withContext(Dispatchers.IO) {
                runCatching {
                    api.addLineItem(bearer, invoiceId, AddLineItemRequest(label.trim(), amount))
                    applySnapshotToRoom(api.getSyncState(bearer))
                }
            }
        }

        val invoice = rentDao.getInvoiceById(invoiceId)
            ?: return Result.failure(IllegalArgumentException("Invoice not found"))
        rentDao.insertLineItem(
            RentInvoiceLineItemEntity(invoiceId = invoiceId, label = label.trim(), amount = amount)
        )
        val updatedItems = rentDao.getLineItemsForInvoice(invoiceId)
        val newTotal = updatedItems.sumOf { it.amount }
        rentDao.updateInvoice(invoice.copy(amountDue = newTotal))
        return Result.success(Unit)
    }

    suspend fun updateInvoiceAmountDue(
        actorId: Long,
        invoiceId: Long,
        newAmountDue: Long,
        newDueDate: String? = null
    ): Result<Unit> {
        val actor = userDao.getById(actorId)
        if (actor?.role != UserRole.ADMIN || !actor.isActive) {
            return Result.failure(IllegalStateException("Only Admin can edit amount due"))
        }
        if (newAmountDue < 0L) {
            return Result.failure(IllegalArgumentException("Amount due cannot be negative"))
        }

        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return withContext(Dispatchers.IO) {
                runCatching {
                    api.updateInvoice(bearer, invoiceId, UpdateInvoiceRequest(newAmountDue, newDueDate))
                    applySnapshotToRoom(api.getSyncState(bearer))
                }
            }
        }

        val invoice = rentDao.getInvoiceById(invoiceId)
            ?: return Result.failure(IllegalArgumentException("Invoice not found"))

        val lineItems = rentDao.getLineItemsForInvoice(invoiceId)
        if (lineItems.size == 1) {
            rentDao.updateLineItem(lineItems.first().copy(amount = newAmountDue))
        } else if (lineItems.size > 1) {
            val currentSum = lineItems.sumOf { it.amount }
            val diff = newAmountDue - currentSum
            if (diff != 0L) {
                val existingAdj = lineItems.lastOrNull { it.label == "Manual Adjustment" }
                if (existingAdj != null) {
                    rentDao.updateLineItem(existingAdj.copy(amount = existingAdj.amount + diff))
                } else {
                    rentDao.insertLineItem(
                        RentInvoiceLineItemEntity(
                            invoiceId = invoiceId,
                            label = "Manual Adjustment",
                            amount = diff
                        )
                    )
                }
            }
        } else {
            rentDao.insertLineItem(
                RentInvoiceLineItemEntity(
                    invoiceId = invoiceId,
                    label = "Rent Amount",
                    amount = newAmountDue
                )
            )
        }

        val cleanedDueDate = newDueDate?.trim()?.takeIf { it.isNotEmpty() } ?: invoice.dueDate
        rentDao.updateInvoice(
            invoice.copy(
                amountDue = newAmountDue,
                dueDate = cleanedDueDate
            )
        )
        return Result.success(Unit)
    }

    private fun validateTrxSyntax(
        isAdmin: Boolean,
        method: PaymentMethod,
        rawTransactionRef: String
    ): Result<String> {
        val cleanTrx = rawTransactionRef.trim().uppercase()
        if (!isAdmin && method != PaymentMethod.CASH) {
            if (cleanTrx.length < 4 || cleanTrx in genericTrxPlaceholders) {
                return Result.failure(IllegalArgumentException("TRX_REQUIRED"))
            }
        }
        return Result.success(cleanTrx)
    }

    private suspend fun insertLocalPaymentGuarded(
        actorId: Long,
        isAdmin: Boolean,
        invoiceId: Long,
        amount: Long,
        method: PaymentMethod,
        cleanTrx: String,
        senderPhone: String,
        reqId: String?
    ): Result<Unit> {
        if (cleanTrx.isNotBlank() && cleanTrx !in genericTrxPlaceholders) {
            val dup = rentDao.findActivePaymentByTrx(cleanTrx)
            if (dup != null) {
                return Result.failure(IllegalStateException("TRX_ALREADY_USED"))
            }
        }
        val finalTrx = cleanTrx.ifBlank { method.name }
        val cutoff = System.currentTimeMillis() - 30_000L
        val rapidDup = rentDao.findRecentMatchingPayment(
            invoiceId = invoiceId,
            recordedByUserId = actorId,
            amount = amount,
            method = method,
            transactionRef = finalTrx,
            cutoffMillis = cutoff
        )
        if (rapidDup != null) {
            if (reqId != null) processedPaymentReqIds.add(reqId)
            return Result.success(Unit)
        }
        val payment = RentPaymentEntity(
            invoiceId = invoiceId,
            amount = amount,
            method = method,
            status = if (isAdmin) PaymentStatus.VERIFIED else PaymentStatus.PENDING,
            senderPhone = senderPhone.trim(),
            transactionRef = finalTrx,
            recordedByUserId = actorId
        )
        rentDao.insertPayment(payment)
        if (reqId != null) processedPaymentReqIds.add(reqId)
        return Result.success(Unit)
    }

    suspend fun recordPayment(
        actorId: Long,
        invoiceId: Long,
        amount: Long,
        method: PaymentMethod,
        transactionRef: String,
        senderPhone: String = "",
        clientRequestId: String? = null
    ): Result<Unit> = paymentMutex.withLock {
        val reqId = clientRequestId?.trim()?.takeIf { it.isNotEmpty() }
        if (reqId != null && reqId in processedPaymentReqIds) {
            return@withLock Result.success(Unit)
        }

        val actor = userDao.getById(actorId)
            ?: return@withLock Result.failure(IllegalStateException("Unauthorized"))
        if (!actor.isActive) {
            return@withLock Result.failure(IllegalStateException("Account inactive"))
        }
        if (amount <= 0L) {
            return@withLock Result.failure(IllegalArgumentException("Payment amount must be positive"))
        }

        val isAdmin = actor.role == UserRole.ADMIN
        val cleanTrx = validateTrxSyntax(isAdmin, method, transactionRef).getOrElse {
            return@withLock Result.failure(it)
        }

        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return@withLock withContext(Dispatchers.IO) {
                runCatching {
                    api.createPayment(
                        bearer,
                        invoiceId,
                        CreatePaymentRequest(
                            amount = amount,
                            method = method.name,
                            transaction_ref = cleanTrx.ifBlank { method.name },
                            sender_phone = senderPhone.trim(),
                            client_request_id = reqId
                        )
                    )
                    if (reqId != null) processedPaymentReqIds.add(reqId)
                    applySnapshotToRoom(api.getSyncState(bearer))
                }.recoverCatching { err ->
                    val detail = BackendApiService.extractErrorDetail(err)
                    throw IllegalStateException(detail, err)
                }
            }
        }

        rentDao.getInvoiceById(invoiceId)
            ?: return@withLock Result.failure(IllegalArgumentException("Invoice not found"))
        return@withLock insertLocalPaymentGuarded(
            actorId = actorId,
            isAdmin = isAdmin,
            invoiceId = invoiceId,
            amount = amount,
            method = method,
            cleanTrx = cleanTrx,
            senderPhone = senderPhone,
            reqId = reqId
        )
    }

    suspend fun submitMemberPaymentForMonth(
        actorId: Long,
        month: String,
        amount: Long,
        method: PaymentMethod,
        transactionRef: String,
        senderPhone: String = "",
        clientRequestId: String? = null
    ): Result<Unit> = paymentMutex.withLock {
        val reqId = clientRequestId?.trim()?.takeIf { it.isNotEmpty() }
        if (reqId != null && reqId in processedPaymentReqIds) {
            return@withLock Result.success(Unit)
        }

        val actor = userDao.getById(actorId)
            ?: return@withLock Result.failure(IllegalStateException("Unauthorized"))
        if (!actor.isActive) {
            return@withLock Result.failure(IllegalStateException("Account inactive"))
        }
        if (amount <= 0L) {
            return@withLock Result.failure(IllegalArgumentException("Payment amount must be positive"))
        }

        val isAdmin = actor.role == UserRole.ADMIN
        val cleanTrx = validateTrxSyntax(isAdmin, method, transactionRef).getOrElse {
            return@withLock Result.failure(it)
        }

        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return@withLock withContext(Dispatchers.IO) {
                runCatching {
                    api.selfPay(
                        bearer,
                        SelfPayRequest(
                            month = month,
                            amount = amount,
                            method = method.name,
                            transaction_ref = cleanTrx.ifBlank { method.name },
                            sender_phone = senderPhone.trim(),
                            client_request_id = reqId
                        )
                    )
                    if (reqId != null) processedPaymentReqIds.add(reqId)
                    applySnapshotToRoom(api.getSyncState(bearer))
                }.recoverCatching { err ->
                    if (err is HttpException && err.code() == 404) {
                        val detail = BackendApiService.extractErrorDetail(err)
                        if (detail.equals("Not Found", ignoreCase = true)) {
                            throw IllegalStateException("BACKEND_OUTDATED", err)
                        }
                        throw IllegalStateException(detail, err)
                    }
                    throw IllegalStateException(BackendApiService.extractErrorDetail(err), err)
                }
            }
        }

        val tenancy = tenancyDao.getLatestTenancyForUser(actorId)
            ?: return@withLock Result.failure(IllegalStateException("Active flat tenancy not found"))
        ensureInvoiceForTenancy(tenancy, month)
        val invoice = rentDao.getInvoiceByTenancyAndMonth(tenancy.id, month)
            ?: return@withLock Result.failure(IllegalStateException("Could not prepare monthly invoice"))

        return@withLock insertLocalPaymentGuarded(
            actorId = actorId,
            isAdmin = isAdmin,
            invoiceId = invoice.id,
            amount = amount,
            method = method,
            cleanTrx = cleanTrx,
            senderPhone = senderPhone,
            reqId = reqId
        )
    }

    suspend fun approvePayment(actorId: Long, paymentId: Long): Result<Unit> {
        val actor = userDao.getById(actorId)
        if (actor?.role != UserRole.ADMIN || !actor.isActive) {
            return Result.failure(IllegalStateException("Only Admin can approve payments"))
        }
        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return withContext(Dispatchers.IO) {
                runCatching {
                    api.approvePayment(bearer, paymentId)
                    applySnapshotToRoom(api.getSyncState(bearer))
                }
            }
        }
        val p = rentDao.getPaymentById(paymentId)
            ?: return Result.failure(IllegalArgumentException("Payment not found"))
        rentDao.updatePayment(p.copy(status = PaymentStatus.VERIFIED))
        return Result.success(Unit)
    }

    suspend fun rejectPayment(actorId: Long, paymentId: Long, reason: String): Result<Unit> {
        val actor = userDao.getById(actorId)
        if (actor?.role != UserRole.ADMIN || !actor.isActive) {
            return Result.failure(IllegalStateException("Only Admin can reject payments"))
        }
        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return withContext(Dispatchers.IO) {
                runCatching {
                    api.rejectPayment(bearer, paymentId, ReasonRequest(reason.trim()))
                    applySnapshotToRoom(api.getSyncState(bearer))
                }
            }
        }
        val p = rentDao.getPaymentById(paymentId)
            ?: return Result.failure(IllegalArgumentException("Payment not found"))
        rentDao.updatePayment(
            p.copy(
                status = PaymentStatus.REJECTED,
                reversalReason = reason.trim().ifBlank { "Rejected by Admin" }
            )
        )
        return Result.success(Unit)
    }

    suspend fun reversePayment(
        actorId: Long,
        originalPaymentId: Long,
        reason: String
    ): Result<Unit> {
        val actor = userDao.getById(actorId)
        if (actor?.role != UserRole.ADMIN || !actor.isActive) {
            return Result.failure(IllegalStateException("Only Admin can reverse payments"))
        }
        if (reason.isBlank()) {
            return Result.failure(IllegalArgumentException("Reversal reason is required"))
        }

        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return withContext(Dispatchers.IO) {
                runCatching {
                    api.reversePayment(bearer, originalPaymentId, ReasonRequest(reason.trim()))
                    applySnapshotToRoom(api.getSyncState(bearer))
                }
            }
        }

        val original = rentDao.getPaymentById(originalPaymentId)
            ?: return Result.failure(IllegalArgumentException("Original payment not found"))
        if (original.amount <= 0L || original.reversedPaymentId != null || original.status != PaymentStatus.VERIFIED) {
            return Result.failure(IllegalStateException("Cannot reverse this entry"))
        }
        if (rentDao.countReversalsFor(originalPaymentId) > 0) {
            return Result.failure(IllegalStateException("This payment has already been reversed"))
        }

        val reversal = RentPaymentEntity(
            invoiceId = original.invoiceId,
            amount = -original.amount,
            method = original.method,
            status = PaymentStatus.VERIFIED,
            senderPhone = original.senderPhone,
            transactionRef = "REV-${original.transactionRef}",
            recordedByUserId = actorId,
            reversedPaymentId = original.id,
            reversalReason = reason.trim()
        )
        rentDao.insertPayment(reversal)
        return Result.success(Unit)
    }

    // --- Scheduled 1st, 5th & 10th Automation ---

    suspend fun runScheduledChecks(forceReminderCheck: Boolean = false): Int {
        val currentMonth = DateUtils.currentMonth()
        val lastInvoiceMonth = prefs.lastInvoiceMonth.first()
        if (lastInvoiceMonth != currentMonth && getRemoteContext() == null) {
            generateInvoicesForMonth(currentMonth, notify = true)
            prefs.setLastInvoiceMonth(currentMonth)
        }

        val todayIso = DateUtils.todayIso()
        val day = DateUtils.dayOfMonth()
        val lastReminderDate = prefs.lastReminderDate.first()

        val shouldRemind = forceReminderCheck || ((day == 5 || day == 10) && lastReminderDate != todayIso)
        if (!shouldRemind) return 0

        val invoices = rentDao.getInvoicesForMonth(currentMonth)
        var overdueCount = 0
        for (invoice in invoices) {
            val paid = rentDao.getPaymentsForInvoice(invoice.id)
                .filter { it.status == PaymentStatus.VERIFIED }
                .sumOf { it.amount }
            val status = computeInvoiceStatus(invoice.amountDue, paid, invoice.dueDate, todayIso)
            if (status == InvoiceStatus.DUE || status == InvoiceStatus.OVERDUE || status == InvoiceStatus.PARTIAL) {
                overdueCount++
            }
        }
        if (overdueCount > 0) {
            notifications.notifyRentEvent(
                title = "Rent Payment Reminder",
                body = "$overdueCount flat(s) still have unpaid rent for $currentMonth.",
                notificationId = 510
            )
        }
        prefs.setLastReminderDate(todayIso)
        return overdueCount
    }

    // --- Group & Private Chat ---

    fun observeGroupMessages(): Flow<List<ChatMessageEntity>> = chatDao.observeGroupMessages()

    fun observePrivateMessages(viewer: UserEntity, selectedTenantId: Long?): Flow<List<ChatMessageEntity>> {
        val targetTenantId = when (viewer.role) {
            UserRole.ADMIN -> selectedTenantId ?: return flowOf(emptyList())
            UserRole.TENANT -> viewer.id
            UserRole.MANAGER -> selectedTenantId ?: return flowOf(emptyList())
        }
        return chatDao.observePrivateMessages(targetTenantId)
    }

    fun observeAdminPrivateInbox(): Flow<List<PrivateChatThreadSummary>> {
        return combine(
            userDao.observeAllTenants(),
            tenancyDao.observeAllTenancies(),
            chatDao.observeAllPrivateMessages()
        ) { tenants, tenancies, messages ->
            val tenancyByUser = tenancies.groupBy { it.userId }.mapValues { (_, list) ->
                list.firstOrNull { it.isActive } ?: list.firstOrNull()
            }
            val msgsByTenant = messages.groupBy { it.tenantUserId }

            tenants.map { tenant ->
                val threadMsgs = msgsByTenant[tenant.id].orEmpty()
                PrivateChatThreadSummary(
                    tenantUser = tenant,
                    tenancy = tenancyByUser[tenant.id],
                    lastMessage = threadMsgs.firstOrNull(),
                    unreadCount = threadMsgs.count { !it.isReadByAdmin && it.senderRole == UserRole.TENANT }
                )
            }.sortedWith(
                compareByDescending<PrivateChatThreadSummary> { it.lastMessage?.createdAt ?: 0L }
                    .thenBy { it.tenancy?.flatNumber ?: it.tenantUser.fullName }
            )
        }
    }

    suspend fun sendGroupMessage(senderId: Long, content: String): Result<Unit> {
        val text = content.trim()
        if (text.isEmpty()) return Result.failure(IllegalArgumentException("Empty message"))
        val sender = userDao.getById(senderId)
            ?: return Result.failure(IllegalStateException("User not found"))
        if (!sender.isActive) {
            return Result.failure(IllegalStateException("Deactivated users cannot send messages"))
        }

        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return withContext(Dispatchers.IO) {
                runCatching {
                    api.sendMessage(bearer, CreateMessageRequest(ChatChannel.GROUP.name, null, text))
                    applySnapshotToRoom(api.getSyncState(bearer))
                }
            }
        }

        val flat = if (sender.role == UserRole.TENANT) {
            tenancyDao.getLatestTenancyForUser(sender.id)?.flatNumber
        } else null

        val message = ChatMessageEntity(
            channelType = ChatChannel.GROUP,
            tenantUserId = null,
            senderUserId = sender.id,
            senderName = sender.fullName,
            senderFlat = flat,
            senderRole = sender.role,
            content = text,
            isReadByAdmin = true,
            isReadByTenant = true
        )
        val id = chatDao.insertMessage(message)
        notifications.notifyNewMessage(
            title = if (sender.role == UserRole.ADMIN) "${sender.fullName} (Admin)" else "${sender.fullName} (${flat ?: ""})",
            message = text,
            notificationId = (1000 + id).toInt()
        )
        return Result.success(Unit)
    }

    suspend fun sendPrivateMessage(
        senderId: Long,
        targetTenantUserId: Long,
        content: String
    ): Result<Unit> {
        val text = content.trim()
        if (text.isEmpty()) return Result.failure(IllegalArgumentException("Empty message"))
        val sender = userDao.getById(senderId)
            ?: return Result.failure(IllegalStateException("User not found"))
        if (!sender.isActive) {
            return Result.failure(IllegalStateException("Deactivated users cannot send messages"))
        }
        if (sender.role == UserRole.TENANT && sender.id != targetTenantUserId) {
            return Result.failure(SecurityException("Tenants cannot message other tenants privately"))
        }

        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return withContext(Dispatchers.IO) {
                runCatching {
                    api.sendMessage(bearer, CreateMessageRequest(ChatChannel.PRIVATE.name, targetTenantUserId, text))
                    applySnapshotToRoom(api.getSyncState(bearer))
                }
            }
        }

        val targetTenant = userDao.getById(targetTenantUserId)
        if (targetTenant == null || targetTenant.role != UserRole.TENANT) {
            return Result.failure(IllegalArgumentException("Invalid private chat recipient"))
        }

        val flat = tenancyDao.getLatestTenancyForUser(targetTenantUserId)?.flatNumber
        val message = ChatMessageEntity(
            channelType = ChatChannel.PRIVATE,
            tenantUserId = targetTenantUserId,
            senderUserId = sender.id,
            senderName = sender.fullName,
            senderFlat = if (sender.role == UserRole.TENANT) flat else null,
            senderRole = sender.role,
            content = text,
            isReadByAdmin = sender.role == UserRole.ADMIN,
            isReadByTenant = sender.role == UserRole.TENANT
        )
        val id = chatDao.insertMessage(message)
        notifications.notifyNewMessage(
            title = if (sender.role == UserRole.ADMIN) "Message from Landlord" else "${sender.fullName} (${flat ?: ""})",
            message = text,
            notificationId = (2000 + id).toInt()
        )
        return Result.success(Unit)
    }

    suspend fun togglePinGroupMessage(actorId: Long, messageId: Long, pin: Boolean): Result<Unit> {
        val actor = userDao.getById(actorId)
        if (actor?.role != UserRole.ADMIN || !actor.isActive) {
            return Result.failure(IllegalStateException("Only Admin can pin messages"))
        }

        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return withContext(Dispatchers.IO) {
                runCatching {
                    api.pinMessage(bearer, messageId, PinMessageRequest(pin))
                    applySnapshotToRoom(api.getSyncState(bearer))
                }
            }
        }

        chatDao.unpinAllGroupMessages()
        if (pin) {
            chatDao.setGroupMessagePinned(messageId, true)
        }
        return Result.success(Unit)
    }

    suspend fun markPrivateThreadRead(viewer: UserEntity, tenantUserId: Long) {
        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            withContext(Dispatchers.IO) {
                runCatching { api.markPrivateRead(bearer, tenantUserId) }
            }
        }
        if (viewer.role == UserRole.ADMIN) {
            chatDao.markPrivateThreadReadByAdmin(tenantUserId)
        } else if (viewer.id == tenantUserId) {
            chatDao.markPrivateThreadReadByTenant(tenantUserId)
        }
    }

    // --- Notices ---

    fun observeNotices(): Flow<List<NoticeEntity>> = noticeDao.observeAllNotices()

    suspend fun postNotice(
        actorId: Long,
        title: String,
        body: String,
        category: NoticeCategory,
        isPinned: Boolean
    ): Result<Unit> {
        val actor = userDao.getById(actorId)
        if (actor?.role != UserRole.ADMIN || !actor.isActive) {
            return Result.failure(IllegalStateException("Only Admin can post notices"))
        }
        if (title.isBlank() || body.isBlank()) {
            return Result.failure(IllegalArgumentException("Title and details are required"))
        }

        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return withContext(Dispatchers.IO) {
                runCatching {
                    api.createNotice(bearer, CreateNoticeRequest(title.trim(), body.trim(), category.name, isPinned))
                    applySnapshotToRoom(api.getSyncState(bearer))
                }
            }
        }

        val notice = NoticeEntity(
            title = title.trim(),
            body = body.trim(),
            category = category,
            createdByUserId = actorId,
            isPinned = isPinned
        )
        val id = noticeDao.insertNotice(notice)
        notifications.notifyNewNotice(
            title = "Notice: ${notice.title}",
            body = notice.body,
            notificationId = (3000 + id).toInt()
        )
        return Result.success(Unit)
    }

    suspend fun deleteNotice(actorId: Long, noticeId: Long): Result<Unit> {
        val actor = userDao.getById(actorId)
        if (actor?.role != UserRole.ADMIN || !actor.isActive) {
            return Result.failure(IllegalStateException("Only Admin can delete notices"))
        }

        val remote = getRemoteContext()
        if (remote != null) {
            val (api, bearer) = remote
            return withContext(Dispatchers.IO) {
                runCatching {
                    api.deleteNotice(bearer, noticeId)
                    applySnapshotToRoom(api.getSyncState(bearer))
                }
            }
        }

        noticeDao.deleteNotice(noticeId)
        return Result.success(Unit)
    }

    // --- Dashboard Summary ---

    fun observeBuildingSummary(month: String): Flow<BuildingSummary> {
        return combine(
            tenancyDao.observeAllTenancies(),
            rentDao.observeInvoicesForMonth(month),
            rentDao.observeAllPayments(),
            chatDao.observeAllPrivateMessages(),
            noticeDao.observeAllNotices()
        ) { tenancies, invoices, payments, privateMsgs, notices ->
            val active = tenancies.filter { it.isActive }
            val distinctActiveFlats = active
                .map { it.flatNumber.trim().uppercase() }
                .filter { it.isNotEmpty() }
                .distinct()
                .size
            val inactive = tenancies.count { !it.isActive }
            val totalResidents = active.sumOf { it.membersCount }
            val paymentsByInv = payments.groupBy { it.invoiceId }
            val today = DateUtils.todayIso()

            var expected = 0L
            var collected = 0L
            var overdue = 0
            invoices.forEach { inv ->
                val paid = paymentsByInv[inv.id].orEmpty()
                    .filter { it.status == PaymentStatus.VERIFIED }
                    .sumOf { it.amount }
                expected += inv.amountDue
                collected += paid.coerceAtLeast(0L)
                if (computeInvoiceStatus(inv.amountDue, paid, inv.dueDate, today) == InvoiceStatus.OVERDUE) {
                    overdue++
                }
            }
            val due = (expected - collected).coerceAtLeast(0L)
            val pendingPayments = payments.count { it.status == PaymentStatus.PENDING }
            val unreadPrivate = privateMsgs.count { !it.isReadByAdmin && it.senderRole == UserRole.TENANT }

            BuildingSummary(
                activeTenantsCount = distinctActiveFlats,
                totalResidentsCount = totalResidents,
                inactiveTenanciesCount = inactive,
                monthCollected = collected,
                monthExpected = expected,
                monthDue = due,
                overdueCount = overdue,
                pendingPaymentsCount = pendingPayments,
                unreadPrivateCount = unreadPrivate,
                latestNotice = notices.firstOrNull()
            )
        }
    }

    private fun com.example.data.remote.UserDto.fullNameSafe(): String = full_name.ifBlank { "Admin" }
}
