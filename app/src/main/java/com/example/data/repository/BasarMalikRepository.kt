package com.example.data.repository

import com.example.data.local.BasarMalikDatabase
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
import com.example.data.model.PrivateChatThreadSummary
import com.example.data.model.TenantWithTenancy
import com.example.data.model.UserRole
import com.example.data.prefs.SessionPreferences
import com.example.data.security.DateUtils
import com.example.data.security.PasswordHasher
import com.example.data.security.PhoneUtils
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf

sealed class AuthResult {
    data class Success(val user: UserEntity) : AuthResult()
    data class Error(val messageKey: String) : AuthResult()
}

class BasarMalikRepository(
    private val db: BasarMalikDatabase,
    private val prefs: SessionPreferences,
    private val notifications: NotificationHelper
) {
    private val userDao = db.userDao()
    private val tenancyDao = db.tenancyDao()
    private val rentDao = db.rentDao()
    private val chatDao = db.chatDao()
    private val noticeDao = db.noticeDao()

    fun observeAdminExists(): Flow<Boolean> = userDao.observeAdmin().combine(flowOf(Unit)) { admin, _ ->
        admin != null
    }

    fun observeCurrentUser(userId: Long?): Flow<UserEntity?> {
        return if (userId == null) flowOf(null) else userDao.observeById(userId)
    }

    suspend fun createInitialAdmin(
        fullName: String,
        rawPhone: String,
        password: String
    ): AuthResult {
        if (userDao.getAdmin() != null) {
            return AuthResult.Error("Admin account already exists")
        }
        val phone = PhoneUtils.normalizeBdPhone(rawPhone)
        if (!PhoneUtils.isValidBdPhone(phone)) {
            return AuthResult.Error("INVALID_PHONE")
        }
        if (password.length < 4) {
            return AuthResult.Error("SHORT_PASSWORD")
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
        prefs.setLoggedInUserId(id)
        return AuthResult.Success(created)
    }

    suspend fun login(rawPhone: String, password: String): AuthResult {
        val phone = PhoneUtils.normalizeBdPhone(rawPhone)
        if (!PhoneUtils.isValidBdPhone(phone)) {
            return AuthResult.Error("INVALID_PHONE")
        }
        val user = userDao.getByPhone(phone) ?: return AuthResult.Error("INVALID_CREDENTIALS")
        if (!user.isActive) {
            return AuthResult.Error("DEACTIVATED")
        }
        if (!PasswordHasher.verify(password, user.passwordHash)) {
            return AuthResult.Error("INVALID_CREDENTIALS")
        }
        prefs.setLoggedInUserId(user.id)
        return AuthResult.Success(user)
    }

    suspend fun logout() {
        prefs.setLoggedInUserId(null)
    }

    // --- Tenants Management (ADMIN only) ---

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
            return Result.failure(IllegalStateException("Only active Admin can create tenant accounts"))
        }
        val phone = PhoneUtils.normalizeBdPhone(rawPhone)
        if (!PhoneUtils.isValidBdPhone(phone)) {
            return Result.failure(IllegalArgumentException("INVALID_PHONE"))
        }
        if (password.length < 4) {
            return Result.failure(IllegalArgumentException("SHORT_PASSWORD"))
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

        // Ensure current month invoice exists for newly added tenant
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
        val tenancy = tenancyDao.getById(tenancyId)
            ?: return Result.failure(IllegalArgumentException("Tenancy not found"))
        val user = userDao.getById(tenancy.userId)
            ?: return Result.failure(IllegalArgumentException("User not found"))

        val phone = PhoneUtils.normalizeBdPhone(rawPhone)
        if (!PhoneUtils.isValidBdPhone(phone)) {
            return Result.failure(IllegalArgumentException("INVALID_PHONE"))
        }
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
        val tenancy = tenancyDao.getById(tenancyId)
            ?: return Result.failure(IllegalArgumentException("Tenancy not found"))
        val user = userDao.getById(tenancy.userId)
            ?: return Result.failure(IllegalArgumentException("User not found"))

        // Deactivate account & tenancy while preserving all invoices, payments, and chat history
        tenancyDao.update(tenancy.copy(isActive = false, moveOutDate = DateUtils.todayIso()))
        userDao.update(user.copy(isActive = false))
        return Result.success(Unit)
    }

    // --- Rent Invoices & Immutable Payments ---

    fun observeInvoicesForMonth(viewer: UserEntity, month: String): Flow<List<InvoiceWithDetails>> {
        val invoicesFlow = if (viewer.role == UserRole.ADMIN) {
            rentDao.observeInvoicesForMonth(month)
        } else {
            // Strict isolation: tenant NEVER sees another tenant's rent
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
                    val totalPaid = invoicePayments.sumOf { it.amount }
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

    suspend fun recordPayment(
        actorId: Long,
        invoiceId: Long,
        amount: Long,
        method: PaymentMethod,
        transactionRef: String
    ): Result<Unit> {
        val actor = userDao.getById(actorId)
        if (actor?.role != UserRole.ADMIN || !actor.isActive) {
            return Result.failure(IllegalStateException("Only Admin can record payments"))
        }
        if (amount <= 0L) {
            return Result.failure(IllegalArgumentException("Payment amount must be positive"))
        }
        rentDao.getInvoiceById(invoiceId)
            ?: return Result.failure(IllegalArgumentException("Invoice not found"))

        val payment = RentPaymentEntity(
            invoiceId = invoiceId,
            amount = amount,
            method = method,
            transactionRef = transactionRef.trim().ifBlank { method.name },
            recordedByUserId = actorId
        )
        rentDao.insertPayment(payment)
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
        val original = rentDao.getPaymentById(originalPaymentId)
            ?: return Result.failure(IllegalArgumentException("Original payment not found"))
        if (original.amount <= 0L || original.reversedPaymentId != null) {
            return Result.failure(IllegalStateException("Cannot reverse a reversal entry"))
        }
        if (rentDao.countReversalsFor(originalPaymentId) > 0) {
            return Result.failure(IllegalStateException("This payment has already been reversed"))
        }

        val reversal = RentPaymentEntity(
            invoiceId = original.invoiceId,
            amount = -original.amount,
            method = original.method,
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
        if (lastInvoiceMonth != currentMonth) {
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
            val paid = rentDao.getPaymentsForInvoice(invoice.id).sumOf { it.amount }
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

    // --- Group & Private Chat (with active & permission checks) ---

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
                val unread = threadMsgs.count { !it.isReadByAdmin && it.senderUserId != tenant.id == false }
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

        // Security rule: tenants may ONLY post to their own 1-to-1 thread with Admin
        if (sender.role == UserRole.TENANT && sender.id != targetTenantUserId) {
            return Result.failure(SecurityException("Tenants cannot message other tenants privately"))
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
        chatDao.unpinAllGroupMessages()
        if (pin) {
            chatDao.setGroupMessagePinned(messageId, true)
        }
        return Result.success(Unit)
    }

    suspend fun markPrivateThreadRead(viewer: UserEntity, tenantUserId: Long) {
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
            val inactive = tenancies.count { !it.isActive }
            val totalResidents = active.sumOf { it.membersCount }
            val paymentsByInv = payments.groupBy { it.invoiceId }
            val today = DateUtils.todayIso()

            var expected = 0L
            var collected = 0L
            var overdue = 0
            invoices.forEach { inv ->
                val paid = paymentsByInv[inv.id].orEmpty().sumOf { it.amount }
                expected += inv.amountDue
                collected += paid.coerceAtLeast(0L)
                if (computeInvoiceStatus(inv.amountDue, paid, inv.dueDate, today) == InvoiceStatus.OVERDUE) {
                    overdue++
                }
            }
            val due = (expected - collected).coerceAtLeast(0L)
            val unreadPrivate = privateMsgs.count { !it.isReadByAdmin && it.senderRole == UserRole.TENANT }

            BuildingSummary(
                activeTenantsCount = active.size,
                totalResidentsCount = totalResidents,
                inactiveTenanciesCount = inactive,
                monthCollected = collected,
                monthExpected = expected,
                monthDue = due,
                overdueCount = overdue,
                unreadPrivateCount = unreadPrivate,
                latestNotice = notices.firstOrNull()
            )
        }
    }
}
