package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.ChatChannel
import com.example.data.model.NoticeCategory
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.UserRole

@Entity(
    tableName = "users",
    indices = [
        Index(value = ["phone"], unique = true)
    ]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fullName: String,
    val phone: String,
    val passwordHash: String,
    val role: UserRole,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tenancies",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["userId"]),
        Index(value = ["flatNumber"])
    ]
)
data class TenancyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val flatNumber: String,
    val membersCount: Int,
    val moveInDate: String,
    val moveOutDate: String? = null,
    val monthlyRent: Long,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "rent_invoices",
    foreignKeys = [
        ForeignKey(
            entity = TenancyEntity::class,
            parentColumns = ["id"],
            childColumns = ["tenancyId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["tenancyId", "month"], unique = true),
        Index(value = ["month"])
    ]
)
data class RentInvoiceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tenancyId: Long,
    val month: String, // YYYY-MM
    val amountDue: Long,
    val dueDate: String, // YYYY-MM-DD
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "rent_invoice_line_items",
    foreignKeys = [
        ForeignKey(
            entity = RentInvoiceEntity::class,
            parentColumns = ["id"],
            childColumns = ["invoiceId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["invoiceId"])]
)
data class RentInvoiceLineItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceId: Long,
    val label: String,
    val amount: Long
)

@Entity(tableName = "building_profile")
data class BuildingProfileEntity(
    @PrimaryKey val id: Long = 1L,
    val buildingName: String = "Basar Malik",
    val inviteCode: String = "",
    val adminName: String = "",
    val adminPhone: String = "",
    val bkashNumber: String = "",
    val bkashType: String = "Personal",
    val nagadNumber: String = "",
    val nagadType: String = "Personal",
    val rocketNumber: String = "",
    val rocketType: String = "Personal",
    val bankDetails: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "rent_payments",
    foreignKeys = [
        ForeignKey(
            entity = RentInvoiceEntity::class,
            parentColumns = ["id"],
            childColumns = ["invoiceId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["invoiceId"]),
        Index(value = ["reversedPaymentId"])
    ]
)
data class RentPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceId: Long,
    val amount: Long, // Positive for payment, negative for reversal
    val method: PaymentMethod,
    val status: PaymentStatus = PaymentStatus.VERIFIED,
    val senderPhone: String = "",
    val transactionRef: String,
    val recordedByUserId: Long,
    val reversedPaymentId: Long? = null,
    val reversalReason: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_messages",
    indices = [
        Index(value = ["channelType", "tenantUserId"]),
        Index(value = ["createdAt"])
    ]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val channelType: ChatChannel,
    val tenantUserId: Long? = null, // Identifies tenant participant for 1-to-1 PRIVATE chat with ADMIN
    val senderUserId: Long,
    val senderName: String,
    val senderFlat: String?,
    val senderRole: UserRole,
    val content: String,
    val isPinned: Boolean = false,
    val isReadByAdmin: Boolean = false,
    val isReadByTenant: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "notices",
    indices = [Index(value = ["createdAt"])]
)
data class NoticeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String,
    val category: NoticeCategory,
    val createdByUserId: Long,
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
