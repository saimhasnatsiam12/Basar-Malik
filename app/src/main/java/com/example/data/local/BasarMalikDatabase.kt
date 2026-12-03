package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.ChatChannel
import com.example.data.model.NoticeCategory
import com.example.data.model.PaymentMethod
import com.example.data.model.UserRole

class BasarMalikConverters {
    @TypeConverter fun fromRole(value: UserRole): String = value.name
    @TypeConverter fun toRole(value: String): UserRole = UserRole.valueOf(value)

    @TypeConverter fun fromMethod(value: PaymentMethod): String = value.name
    @TypeConverter fun toMethod(value: String): PaymentMethod = PaymentMethod.valueOf(value)

    @TypeConverter fun fromChannel(value: ChatChannel): String = value.name
    @TypeConverter fun toChannel(value: String): ChatChannel = ChatChannel.valueOf(value)

    @TypeConverter fun fromCategory(value: NoticeCategory): String = value.name
    @TypeConverter fun toCategory(value: String): NoticeCategory = NoticeCategory.valueOf(value)
}

@Database(
    entities = [
        UserEntity::class,
        TenancyEntity::class,
        RentInvoiceEntity::class,
        RentInvoiceLineItemEntity::class,
        RentPaymentEntity::class,
        ChatMessageEntity::class,
        NoticeEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(BasarMalikConverters::class)
abstract class BasarMalikDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun tenancyDao(): TenancyDao
    abstract fun rentDao(): RentDao
    abstract fun chatDao(): ChatDao
    abstract fun noticeDao(): NoticeDao

    companion object {
        @Volatile
        private var INSTANCE: BasarMalikDatabase? = null

        fun getInstance(context: Context): BasarMalikDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BasarMalikDatabase::class.java,
                    "basar_malik.db"
                )
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            // Enforce exactly one ADMIN via partial unique index
                            db.execSQL(
                                "CREATE UNIQUE INDEX IF NOT EXISTS index_users_single_admin ON users(role) WHERE role = 'ADMIN'"
                            )
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
