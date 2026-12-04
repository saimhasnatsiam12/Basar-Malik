package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.PaymentMethod
import kotlinx.coroutines.flow.Flow

@Dao
interface BuildingProfileDao {
    @Query("SELECT * FROM building_profile WHERE id = 1 LIMIT 1")
    fun observeProfile(): Flow<BuildingProfileEntity?>

    @Query("SELECT * FROM building_profile WHERE id = 1 LIMIT 1")
    suspend fun getProfile(): BuildingProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: BuildingProfileEntity)

    @Query("DELETE FROM building_profile")
    suspend fun clearAll()
}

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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(user: UserEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(users: List<UserEntity>)

    @Update
    suspend fun update(user: UserEntity)

    @Query("DELETE FROM users")
    suspend fun clearAll()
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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tenancy: TenancyEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tenancies: List<TenancyEntity>)

    @Update
    suspend fun update(tenancy: TenancyEntity)

    @Query("DELETE FROM tenancies")
    suspend fun clearAll()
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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvoice(invoice: RentInvoiceEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvoices(invoices: List<RentInvoiceEntity>)

    @Update
    suspend fun updateInvoice(invoice: RentInvoiceEntity)

    @Query("SELECT * FROM rent_invoice_line_items")
    fun observeAllLineItems(): Flow<List<RentInvoiceLineItemEntity>>

    @Query("SELECT * FROM rent_invoice_line_items WHERE invoiceId = :invoiceId")
    suspend fun getLineItemsForInvoice(invoiceId: Long): List<RentInvoiceLineItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLineItem(item: RentInvoiceLineItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLineItems(items: List<RentInvoiceLineItemEntity>)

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

    @Query(
        """
        SELECT * FROM rent_payments
        WHERE UPPER(TRIM(transactionRef)) = UPPER(TRIM(:trx))
        AND amount > 0
        AND status != 'REJECTED'
        LIMIT 1
        """
    )
    suspend fun findActivePaymentByTrx(trx: String): RentPaymentEntity?

    @Query(
        """
        SELECT * FROM rent_payments
        WHERE invoiceId = :invoiceId
        AND recordedByUserId = :recordedByUserId
        AND amount = :amount
        AND method = :method
        AND UPPER(TRIM(transactionRef)) = UPPER(TRIM(:transactionRef))
        AND status != 'REJECTED'
        AND createdAt >= :cutoffMillis
        LIMIT 1
        """
    )
    suspend fun findRecentMatchingPayment(
        invoiceId: Long,
        recordedByUserId: Long,
        amount: Long,
        method: PaymentMethod,
        transactionRef: String,
        cutoffMillis: Long
    ): RentPaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: RentPaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayments(payments: List<RentPaymentEntity>)

    @Update
    suspend fun updatePayment(payment: RentPaymentEntity)

    @Query("DELETE FROM rent_payments")
    suspend fun clearAllPayments()

    @Query("DELETE FROM rent_invoice_line_items")
    suspend fun clearAllLineItems()

    @Query("DELETE FROM rent_invoices")
    suspend fun clearAllInvoices()
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages WHERE channelType = 'GROUP' ORDER BY createdAt ASC")
    fun observeGroupMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE channelType = 'PRIVATE' AND tenantUserId = :tenantUserId ORDER BY createdAt ASC")
    fun observePrivateMessages(tenantUserId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE channelType = 'PRIVATE' ORDER BY createdAt DESC")
    fun observeAllPrivateMessages(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(messages: List<ChatMessageEntity>)

    @Query("UPDATE chat_messages SET isPinned = 0 WHERE channelType = 'GROUP'")
    suspend fun unpinAllGroupMessages()

    @Query("UPDATE chat_messages SET isPinned = :pinned WHERE id = :messageId AND channelType = 'GROUP'")
    suspend fun setGroupMessagePinned(messageId: Long, pinned: Boolean)

    @Query("UPDATE chat_messages SET isReadByAdmin = 1 WHERE channelType = 'PRIVATE' AND tenantUserId = :tenantUserId")
    suspend fun markPrivateThreadReadByAdmin(tenantUserId: Long)

    @Query("UPDATE chat_messages SET isReadByTenant = 1 WHERE channelType = 'PRIVATE' AND tenantUserId = :tenantUserId")
    suspend fun markPrivateThreadReadByTenant(tenantUserId: Long)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

@Dao
interface NoticeDao {
    @Query("SELECT * FROM notices ORDER BY isPinned DESC, createdAt DESC")
    fun observeAllNotices(): Flow<List<NoticeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotice(notice: NoticeEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(notices: List<NoticeEntity>)

    @Query("UPDATE notices SET isPinned = :pinned WHERE id = :noticeId")
    suspend fun setPinned(noticeId: Long, pinned: Boolean)

    @Query("DELETE FROM notices WHERE id = :noticeId")
    suspend fun deleteNotice(noticeId: Long)

    @Query("DELETE FROM notices")
    suspend fun clearAll()
}
