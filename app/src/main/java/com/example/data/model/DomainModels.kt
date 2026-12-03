package com.example.data.model

import com.example.data.local.ChatMessageEntity
import com.example.data.local.NoticeEntity
import com.example.data.local.RentInvoiceEntity
import com.example.data.local.RentInvoiceLineItemEntity
import com.example.data.local.RentPaymentEntity
import com.example.data.local.TenancyEntity
import com.example.data.local.UserEntity

data class TenantWithTenancy(
    val user: UserEntity,
    val tenancy: TenancyEntity
)

data class InvoiceWithDetails(
    val invoice: RentInvoiceEntity,
    val tenancy: TenancyEntity,
    val tenant: UserEntity,
    val lineItems: List<RentInvoiceLineItemEntity>,
    val payments: List<RentPaymentEntity>,
    val totalPaid: Long,
    val balanceRemaining: Long,
    val computedStatus: InvoiceStatus
)

data class PrivateChatThreadSummary(
    val tenantUser: UserEntity,
    val tenancy: TenancyEntity?,
    val lastMessage: ChatMessageEntity?,
    val unreadCount: Int
)

data class BuildingSummary(
    val activeTenantsCount: Int,
    val totalResidentsCount: Int,
    val inactiveTenanciesCount: Int,
    val monthCollected: Long,
    val monthExpected: Long,
    val monthDue: Long,
    val overdueCount: Int,
    val pendingPaymentsCount: Int = 0,
    val unreadPrivateCount: Int,
    val latestNotice: NoticeEntity?
)
