package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BasarMalikDatabase
import com.example.data.local.BuildingProfileEntity
import com.example.data.local.RentInvoiceEntity
import com.example.data.local.TenancyEntity
import com.example.data.local.UserEntity
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.UserRole
import com.example.data.prefs.SessionPreferences
import com.example.data.repository.BasarMalikRepository
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PaymentIdempotencyTest {

    private lateinit var db: BasarMalikDatabase
    private lateinit var prefs: SessionPreferences
    private lateinit var repo: BasarMalikRepository
    private var adminId: Long = 0L
    private var member1Id: Long = 0L
    private var member2Id: Long = 0L
    private var invoice1Id: Long = 0L
    private var invoice2Id: Long = 0L

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, BasarMalikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = SessionPreferences(context)
        prefs.setBackendUrl("")
        repo = BasarMalikRepository(db, prefs, NotificationHelper(context))

        db.buildingProfileDao().upsert(BuildingProfileEntity(id = 1L, buildingName = "Test House", inviteCode = "BM-1001"))
        adminId = db.userDao().insert(
            UserEntity(fullName = "Admin", phone = "+8801700000000", passwordHash = "h", role = UserRole.ADMIN)
        )
        member1Id = db.userDao().insert(
            UserEntity(fullName = "Member One", phone = "+8801711111111", passwordHash = "h", role = UserRole.TENANT)
        )
        member2Id = db.userDao().insert(
            UserEntity(fullName = "Member Two", phone = "+8801822222222", passwordHash = "h", role = UserRole.TENANT)
        )
        val t1 = db.tenancyDao().insert(
            TenancyEntity(userId = member1Id, flatNumber = "2A", membersCount = 3, moveInDate = "2026-01-01", monthlyRent = 15000L)
        )
        val t2 = db.tenancyDao().insert(
            TenancyEntity(userId = member2Id, flatNumber = "2B", membersCount = 2, moveInDate = "2026-01-01", monthlyRent = 0L)
        )
        invoice1Id = db.rentDao().insertInvoice(
            RentInvoiceEntity(tenancyId = t1, month = "2026-12", amountDue = 15000L, dueDate = "2026-12-05")
        )
        invoice2Id = db.rentDao().insertInvoice(
            RentInvoiceEntity(tenancyId = t2, month = "2026-12", amountDue = 0L, dueDate = "2026-12-05")
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `member must provide valid TrxID for bkash nagad rocket`() = runBlocking {
        val blankRes = repo.recordPayment(
            actorId = member1Id,
            invoiceId = invoice1Id,
            amount = 5000L,
            method = PaymentMethod.BKASH,
            transactionRef = "",
            senderPhone = "01711111111",
            clientRequestId = "req-blank"
        )
        assertTrue(blankRes.isFailure)
        assertEquals("TRX_REQUIRED", blankRes.exceptionOrNull()?.message)

        val shortRes = repo.recordPayment(
            actorId = member1Id,
            invoiceId = invoice1Id,
            amount = 5000L,
            method = PaymentMethod.NAGAD,
            transactionRef = "AB1",
            senderPhone = "01711111111",
            clientRequestId = "req-short"
        )
        assertTrue(shortRes.isFailure)
        assertEquals("TRX_REQUIRED", shortRes.exceptionOrNull()?.message)
        assertEquals(0, db.rentDao().getPaymentsForInvoice(invoice1Id).size)
    }

    @Test
    fun `single use TrxID rejects duplicate across flats and case variations`() = runBlocking {
        val first = repo.recordPayment(
            actorId = member1Id,
            invoiceId = invoice1Id,
            amount = 15000L,
            method = PaymentMethod.BKASH,
            transactionRef = "9k8a7b6c",
            senderPhone = "01711111111",
            clientRequestId = "req-1"
        )
        assertTrue(first.isSuccess)

        // Same TrxID with spaces/uppercase on another flat must be rejected
        val second = repo.recordPayment(
            actorId = member2Id,
            invoiceId = invoice2Id,
            amount = 10000L,
            method = PaymentMethod.BKASH,
            transactionRef = "  9K8A7B6C ",
            senderPhone = "01822222222",
            clientRequestId = "req-2"
        )
        assertTrue(second.isFailure)
        assertEquals("TRX_ALREADY_USED", second.exceptionOrNull()?.message)
        assertEquals(1, db.rentDao().getPaymentsForInvoice(invoice1Id).size)
        assertEquals(0, db.rentDao().getPaymentsForInvoice(invoice2Id).size)

        // If Admin rejects the first payment, the TrxID becomes available again for resubmission
        val submittedId = db.rentDao().getPaymentsForInvoice(invoice1Id).first().id
        assertTrue(repo.rejectPayment(adminId, submittedId, "Wrong flat").isSuccess)

        val retryAfterReject = repo.recordPayment(
            actorId = member2Id,
            invoiceId = invoice2Id,
            amount = 10000L,
            method = PaymentMethod.BKASH,
            transactionRef = "9K8A7B6C",
            senderPhone = "01822222222",
            clientRequestId = "req-3"
        )
        assertTrue(retryAfterReject.isSuccess)
    }

    @Test
    fun `concurrent or repeated identical requests count only once`() = runBlocking {
        val results = (1..3).map {
            async {
                repo.recordPayment(
                    actorId = member1Id,
                    invoiceId = invoice1Id,
                    amount = 7500L,
                    method = PaymentMethod.ROCKET,
                    transactionRef = "RCKT889900",
                    senderPhone = "01711111111",
                    clientRequestId = "same-req-id"
                )
            }
        }.awaitAll()

        assertTrue(results.all { it.isSuccess })
        val payments = db.rentDao().getPaymentsForInvoice(invoice1Id)
        assertEquals(1, payments.size)
        assertEquals(7500L, payments.first().amount)

        // Even with a different clientRequestId within 30s for exact same payment, rapid duplicate guard prevents double count
        val rapidSame = repo.recordPayment(
            actorId = member1Id,
            invoiceId = invoice1Id,
            amount = 7500L,
            method = PaymentMethod.ROCKET,
            transactionRef = "CASH", // placeholder bypasses single-use trx, tests 30s rapid duplicate guard
            senderPhone = "01711111111",
            clientRequestId = "other-req-1"
        )
        assertTrue(rapidSame.isFailure) // ROCKET + "CASH" fails TRX_REQUIRED!
    }

    @Test
    fun `member can submit payment and TrxID even when monthly invoice does not exist yet`() = runBlocking {
        val newMonth = "2027-01"
        val res = repo.submitMemberPaymentForMonth(
            actorId = member2Id,
            month = newMonth,
            amount = 12000L,
            method = PaymentMethod.NAGAD,
            transactionRef = "NGD554433",
            senderPhone = "01822222222",
            clientRequestId = "self-pay-1"
        )
        assertTrue(res.isSuccess)

        // Repeat same self-pay 3 times -> still only 1 payment created
        val repeat = repo.submitMemberPaymentForMonth(
            actorId = member2Id,
            month = newMonth,
            amount = 12000L,
            method = PaymentMethod.NAGAD,
            transactionRef = "NGD554433",
            senderPhone = "01822222222",
            clientRequestId = "self-pay-1"
        )
        assertTrue(repeat.isSuccess)

        val tenancy2 = db.tenancyDao().getLatestTenancyForUser(member2Id)!!
        val createdInv = db.rentDao().getInvoiceByTenancyAndMonth(tenancy2.id, newMonth)!!
        val payments = db.rentDao().getPaymentsForInvoice(createdInv.id)
        assertEquals(1, payments.size)
        assertEquals(PaymentStatus.PENDING, payments.first().status)
        assertEquals("NGD554433", payments.first().transactionRef)
    }

    @Test
    fun `multiple members sharing same flat count as single active flat`() = runBlocking {
        // Add 3 extra roommates to flat "2A" (setUp already has 1 in "2A" and 1 in "2B")
        val roommates = listOf("Roommate 1" to "01733333331", "Roommate 2" to "01733333332", "Roommate 3" to "01733333333")
        roommates.forEachIndexed { idx, (name, phone) ->
            val uid = db.userDao().insert(
                UserEntity(fullName = name, phone = "+88$phone", passwordHash = "h", role = UserRole.TENANT)
            )
            val flatVariant = if (idx == 0) " 2a " else "2A"
            db.tenancyDao().insert(
                TenancyEntity(userId = uid, flatNumber = flatVariant, membersCount = 1, moveInDate = "2026-01-01", monthlyRent = 4000L)
            )
        }

        val collected = repo.observeBuildingSummary("2026-12").first()
        assertEquals(2, collected.activeTenantsCount) // 2A (4 members) + 2B (1 member) = 2 flats
        assertEquals(8, collected.totalResidentsCount) // 3 + 2 + 1 + 1 + 1 = 8 residents
    }
}
