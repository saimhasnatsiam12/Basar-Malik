package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.ChatChannel
import com.example.data.model.UserRole
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE role = 'ADMIN' LIMIT 1")
    fun observeAdmin(): Flow<UserEntity?>

    @Query("SELECT * FROM users WHERE role = 'ADMIN' LIMIT 1")
    suspend fun getAdmin(): UserEntity?

    @Query("SELECT * FROM users WHERE phone = :phone LIMIT 1")
    suspend fun getByPhone(phone: String): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<UserEntity?>

    @Query("SELECT * FROM users WHERE role = 'TENANT' ORDER BY fullName ASC")
    fun observeAllTenants(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE role = 'TENANT' AND isActive = 1 ORDER BY fullName ASC")
    suspend fun getActiveTenants(): List<UserEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(user: UserEntity): Long

    @Update
    suspend fun update(user: UserEntity)
}

@Dao
interface TenancyDao {
    @Query("SELECT * FROM tenancies ORDER BY isActive DESC, flatNumber ASC")
    fun observeAllTenancies(): Flow<List<TenancyEntity>>

    @Query("SELECT * FROM tenancies WHERE isActive = 1 ORDER BY flatNumber ASC")
    suspend fun getActiveTenancies(): List<TenancyEntity>

    @Query("SELECT * FROM tenancies WHERE userId = :userId ORDER BY isActive DESC, createdAt DESC LIMIT 1")
    suspend fun getLatestTenancyForUser(userId: Long): TenancyEntity?

    @Query("SELECT * FROM tenancies WHERE userId = :userId ORDER BY isActive DESC, createdAt DESC")
    fun observeTenanciesForUser(userId: Long): Flow<List<TenancyEntity>>

    @Query("SELECT * FROM tenancies WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TenancyEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(tenancy: TenancyEntity): Long

    @Update
    suspend fun update(tenancy: TenancyEntity)
}

@Dao
interface RentDao {
    @Query("SELECT * FROM rent_invoices WHERE month = :month ORDER BY id ASC")
    fun observeInvoicesForMonth(month: String): Flow<List<RentInvoiceEntity>>

    @Query("SELECT * FROM rent_invoices ORDER BY month DESC, id DESC")
    fun observeAllInvoices(): Flow<List<RentInvoiceEntity>>

    @Query("SELECT * FROM rent_invoices WHERE tenancyId IN (SELECT id FROM tenancies WHERE userId = :userId) ORDER BY month DESC")
    fun observeInvoicesForTenantUser(userId: Long): Flow<List<RentInvoiceEntity>>

    @Query("SELECT * FROM rent_invoices WHERE tenancyId = :tenancyId AND month = :month LIMIT 1")
    suspend fun getInvoiceByTenancyAndMonth(tenancyId: Long, month: String): RentInvoiceEntity?

    @Query("SELECT * FROM rent_invoices WHERE id = :invoiceId LIMIT 1")
    suspend fun getInvoiceById(invoiceId: Long): RentInvoiceEntity?

    @Query("SELECT * FROM rent_invoices WHERE month = :month")
    suspend fun getInvoicesForMonth(month: String): List<RentInvoiceEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertInvoice(invoice: RentInvoiceEntity): Long

    @Update
    suspend fun updateInvoice(invoice: RentInvoiceEntity)

    @Query("SELECT * FROM rent_invoice_line_items")
    fun observeAllLineItems(): Flow<List<RentInvoiceLineItemEntity>>

    @Query("SELECT * FROM rent_invoice_line_items WHERE invoiceId = :invoiceId")
    suspend fun getLineItemsForInvoice(invoiceId: Long): List<RentInvoiceLineItemEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLineItem(item: RentInvoiceLineItemEntity): Long

    @Update
    suspend fun updateLineItem(item: RentInvoiceLineItemEntity)

    @Query("SELECT * FROM rent_payments ORDER BY createdAt DESC")
    fun observeAllPayments(): Flow<List<RentPaymentEntity>>

    @Query("SELECT * FROM rent_payments WHERE invoiceId = :invoiceId ORDER BY createdAt DESC")
    suspend fun getPaymentsForInvoice(invoiceId: Long): List<RentPaymentEntity>

    @Query(
        """
        SELECT p.* FROM rent_payments p
        INNER JOIN rent_invoices i ON p.invoiceId = i.id
        INNER JOIN tenancies t ON i.tenancyId = t.id
        WHERE t.userId = :userId
        ORDER BY p.createdAt DESC
        """
    )
    fun observePaymentsForTenantUser(userId: Long): Flow<List<RentPaymentEntity>>

    @Query("SELECT * FROM rent_payments WHERE id = :paymentId LIMIT 1")
    suspend fun getPaymentById(paymentId: Long): RentPaymentEntity?

    @Query("SELECT COUNT(*) FROM rent_payments WHERE reversedPaymentId = :paymentId")
    suspend fun countReversalsFor(paymentId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPayment(payment: RentPaymentEntity): Long
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages WHERE channelType = 'GROUP' ORDER BY createdAt ASC")
    fun observeGroupMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE channelType = 'PRIVATE' AND tenantUserId = :tenantUserId ORDER BY createdAt ASC")
    fun observePrivateMessages(tenantUserId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE channelType = 'PRIVATE' ORDER BY createdAt DESC")
    fun observeAllPrivateMessages(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("UPDATE chat_messages SET isPinned = 0 WHERE channelType = 'GROUP'")
    suspend fun unpinAllGroupMessages()

    @Query("UPDATE chat_messages SET isPinned = :pinned WHERE id = :messageId AND channelType = 'GROUP'")
    suspend fun setGroupMessagePinned(messageId: Long, pinned: Boolean)

    @Query("UPDATE chat_messages SET isReadByAdmin = 1 WHERE channelType = 'PRIVATE' AND tenantUserId = :tenantUserId")
    suspend fun markPrivateThreadReadByAdmin(tenantUserId: Long)

    @Query("UPDATE chat_messages SET isReadByTenant = 1 WHERE channelType = 'PRIVATE' AND tenantUserId = :tenantUserId")
    suspend fun markPrivateThreadReadByTenant(tenantUserId: Long)
}

@Dao
interface NoticeDao {
    @Query("SELECT * FROM notices ORDER BY isPinned DESC, createdAt DESC")
    fun observeAllNotices(): Flow<List<NoticeEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertNotice(notice: NoticeEntity): Long

    @Query("UPDATE notices SET isPinned = :pinned WHERE id = :noticeId")
    suspend fun setPinned(noticeId: Long, pinned: Boolean)

    @Query("DELETE FROM notices WHERE id = :noticeId")
    suspend fun deleteNotice(noticeId: Long)
}
