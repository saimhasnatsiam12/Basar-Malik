package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BasarMalikDatabase
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.UserRole
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseMigrationTest {

    @Test
    fun `migrate 1 to 2 preserves data and drops legacy partial index`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v1_to_v2.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) {
            dbFile.delete()
        }

        // Create an exact v1 database on disk including the legacy partial index
        val v1Db = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        v1Db.execSQL("PRAGMA foreign_keys = OFF")
        v1Db.execSQL("CREATE TABLE IF NOT EXISTS `users` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fullName` TEXT NOT NULL, `phone` TEXT NOT NULL, `passwordHash` TEXT NOT NULL, `role` TEXT NOT NULL, `isActive` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
        v1Db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_users_phone` ON `users` (`phone`)")
        v1Db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_users_single_admin` ON `users`(`role`) WHERE `role` = 'ADMIN'")

        v1Db.execSQL("CREATE TABLE IF NOT EXISTS `tenancies` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `userId` INTEGER NOT NULL, `flatNumber` TEXT NOT NULL, `membersCount` INTEGER NOT NULL, `moveInDate` TEXT NOT NULL, `moveOutDate` TEXT, `monthlyRent` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )")
        v1Db.execSQL("CREATE INDEX IF NOT EXISTS `index_tenancies_userId` ON `tenancies` (`userId`)")
        v1Db.execSQL("CREATE INDEX IF NOT EXISTS `index_tenancies_flatNumber` ON `tenancies` (`flatNumber`)")

        v1Db.execSQL("CREATE TABLE IF NOT EXISTS `rent_invoices` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `tenancyId` INTEGER NOT NULL, `month` TEXT NOT NULL, `amountDue` INTEGER NOT NULL, `dueDate` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`tenancyId`) REFERENCES `tenancies`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )")
        v1Db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_rent_invoices_tenancyId_month` ON `rent_invoices` (`tenancyId`, `month`)")
        v1Db.execSQL("CREATE INDEX IF NOT EXISTS `index_rent_invoices_month` ON `rent_invoices` (`month`)")

        v1Db.execSQL("CREATE TABLE IF NOT EXISTS `rent_invoice_line_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `invoiceId` INTEGER NOT NULL, `label` TEXT NOT NULL, `amount` INTEGER NOT NULL, FOREIGN KEY(`invoiceId`) REFERENCES `rent_invoices`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        v1Db.execSQL("CREATE INDEX IF NOT EXISTS `index_rent_invoice_line_items_invoiceId` ON `rent_invoice_line_items` (`invoiceId`)")

        v1Db.execSQL("CREATE TABLE IF NOT EXISTS `rent_payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `invoiceId` INTEGER NOT NULL, `amount` INTEGER NOT NULL, `method` TEXT NOT NULL, `transactionRef` TEXT NOT NULL, `recordedByUserId` INTEGER NOT NULL, `reversedPaymentId` INTEGER, `reversalReason` TEXT, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`invoiceId`) REFERENCES `rent_invoices`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )")
        v1Db.execSQL("CREATE INDEX IF NOT EXISTS `index_rent_payments_invoiceId` ON `rent_payments` (`invoiceId`)")
        v1Db.execSQL("CREATE INDEX IF NOT EXISTS `index_rent_payments_reversedPaymentId` ON `rent_payments` (`reversedPaymentId`)")

        v1Db.execSQL("CREATE TABLE IF NOT EXISTS `chat_messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `channelType` TEXT NOT NULL, `tenantUserId` INTEGER, `senderUserId` INTEGER NOT NULL, `senderName` TEXT NOT NULL, `senderFlat` TEXT, `senderRole` TEXT NOT NULL, `content` TEXT NOT NULL, `isPinned` INTEGER NOT NULL, `isReadByAdmin` INTEGER NOT NULL, `isReadByTenant` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
        v1Db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_channelType_tenantUserId` ON `chat_messages` (`channelType`, `tenantUserId`)")
        v1Db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_createdAt` ON `chat_messages` (`createdAt`)")

        v1Db.execSQL("CREATE TABLE IF NOT EXISTS `notices` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `body` TEXT NOT NULL, `category` TEXT NOT NULL, `createdByUserId` INTEGER NOT NULL, `isPinned` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
        v1Db.execSQL("CREATE INDEX IF NOT EXISTS `index_notices_createdAt` ON `notices` (`createdAt`)")

        // Seed realistic v1 records
        v1Db.execSQL("INSERT INTO users (id, fullName, phone, passwordHash, role, isActive, createdAt) VALUES (1, 'Owner Bhai', '+8801711111111', 'hash', 'ADMIN', 1, 1000)")
        v1Db.execSQL("INSERT INTO users (id, fullName, phone, passwordHash, role, isActive, createdAt) VALUES (2, 'Rahim Uddin', '+8801822222222', 'hash', 'TENANT', 1, 1000)")
        v1Db.execSQL("INSERT INTO tenancies (id, userId, flatNumber, membersCount, moveInDate, moveOutDate, monthlyRent, isActive, createdAt) VALUES (1, 2, '2A', 4, '2026-01-01', NULL, 15000, 1, 1000)")
        v1Db.execSQL("INSERT INTO rent_invoices (id, tenancyId, month, amountDue, dueDate, createdAt) VALUES (1, 1, '2026-12', 15000, '2026-12-05', 1000)")
        v1Db.execSQL("INSERT INTO rent_payments (id, invoiceId, amount, method, transactionRef, recordedByUserId, reversedPaymentId, reversalReason, createdAt) VALUES (1, 1, 15000, 'BKASH', 'TRX123', 1, NULL, NULL, 2000)")
        v1Db.version = 1
        v1Db.close()

        // Open with Room v2 and run MIGRATION_1_2 + full schema validation
        val roomDb = Room.databaseBuilder(context, BasarMalikDatabase::class.java, dbName)
            .addMigrations(BasarMalikDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        try {
            val admin = roomDb.userDao().getAdmin()
            assertNotNull(admin)
            assertEquals("Owner Bhai", admin?.fullName)
            assertEquals(UserRole.ADMIN, admin?.role)

            val payments = roomDb.rentDao().getPaymentsForInvoice(1L)
            assertEquals(1, payments.size)
            assertEquals(PaymentMethod.BKASH, payments[0].method)
            assertEquals(PaymentStatus.VERIFIED, payments[0].status)
            assertEquals("", payments[0].senderPhone)

            assertNull(roomDb.buildingProfileDao().getProfile())
        } finally {
            roomDb.close()
            dbFile.delete()
        }
    }
}
