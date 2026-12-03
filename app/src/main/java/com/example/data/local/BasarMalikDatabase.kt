package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.ChatChannel
import com.example.data.model.NoticeCategory
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.UserRole

class BasarMalikConverters {
    @TypeConverter fun fromRole(value: UserRole): String = value.name
    @TypeConverter fun toRole(value: String): UserRole = UserRole.valueOf(value)

    @TypeConverter fun fromMethod(value: PaymentMethod): String = value.name
    @TypeConverter fun toMethod(value: String): PaymentMethod = runCatching {
        PaymentMethod.valueOf(value)
    }.getOrDefault(PaymentMethod.CASH)

    @TypeConverter fun fromPaymentStatus(value: PaymentStatus): String = value.name
    @TypeConverter fun toPaymentStatus(value: String): PaymentStatus = runCatching {
        PaymentStatus.valueOf(value)
    }.getOrDefault(PaymentStatus.VERIFIED)

    @TypeConverter fun fromChannel(value: ChatChannel): String = value.name
    @TypeConverter fun toChannel(value: String): ChatChannel = ChatChannel.valueOf(value)

    @TypeConverter fun fromCategory(value: NoticeCategory): String = value.name
    @TypeConverter fun toCategory(value: String): NoticeCategory = NoticeCategory.valueOf(value)
}

@Database(
    entities = [
        BuildingProfileEntity::class,
        UserEntity::class,
        TenancyEntity::class,
        RentInvoiceEntity::class,
        RentInvoiceLineItemEntity::class,
        RentPaymentEntity::class,
        ChatMessageEntity::class,
        NoticeEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(BasarMalikConverters::class)
abstract class BasarMalikDatabase : RoomDatabase() {
    abstract fun buildingProfileDao(): BuildingProfileDao
    abstract fun userDao(): UserDao
    abstract fun tenancyDao(): TenancyDao
    abstract fun rentDao(): RentDao
    abstract fun chatDao(): ChatDao
    abstract fun noticeDao(): NoticeDao

    companion object {
        @Volatile
        private var INSTANCE: BasarMalikDatabase? = null

        internal val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP INDEX IF EXISTS index_users_single_admin")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `building_profile` (
                        `id` INTEGER NOT NULL,
                        `buildingName` TEXT NOT NULL,
                        `inviteCode` TEXT NOT NULL,
                        `adminName` TEXT NOT NULL,
                        `adminPhone` TEXT NOT NULL,
                        `bkashNumber` TEXT NOT NULL,
                        `bkashType` TEXT NOT NULL,
                        `nagadNumber` TEXT NOT NULL,
                        `nagadType` TEXT NOT NULL,
                        `rocketNumber` TEXT NOT NULL,
                        `rocketType` TEXT NOT NULL,
                        `bankDetails` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "ALTER TABLE `rent_payments` ADD COLUMN `status` TEXT NOT NULL DEFAULT 'VERIFIED'"
                )
                db.execSQL(
                    "ALTER TABLE `rent_payments` ADD COLUMN `senderPhone` TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        fun getInstance(context: Context): BasarMalikDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BasarMalikDatabase::class.java,
                    "basar_malik.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
