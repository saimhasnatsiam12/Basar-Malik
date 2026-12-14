package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.local.BuildingProfileEntity
import com.example.data.local.RentInvoiceEntity
import com.example.data.local.RentInvoiceLineItemEntity
import com.example.data.local.TenancyEntity
import com.example.data.local.UserEntity
import com.example.data.model.InvoiceStatus
import com.example.data.model.InvoiceWithDetails
import com.example.data.model.UserRole
import com.example.i18n.Translations
import com.example.ui.screens.RentScreen
import com.example.ui.theme.BasarMalikTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp")
class RentScreenGroupingTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `rent list shows compact name and phone and tap opens rent and payment account details`() {
        val admin = UserEntity(id = 1L, fullName = "Admin", phone = "+8801700000000", passwordHash = "h", role = UserRole.ADMIN)
        val t1User = UserEntity(id = 10L, fullName = "Karim Mia", phone = "+8801711111111", passwordHash = "h", role = UserRole.TENANT)
        val t2User = UserEntity(id = 11L, fullName = "Rahim Uddin", phone = "+8801822222222", passwordHash = "h", role = UserRole.TENANT)
        val t3User = UserEntity(id = 12L, fullName = "Salma Khatun", phone = "+8801933333333", passwordHash = "h", role = UserRole.TENANT)

        val t1 = TenancyEntity(id = 100L, userId = 10L, flatNumber = "3A", membersCount = 1, moveInDate = "2026-01-01", monthlyRent = 5500L)
        val t2 = TenancyEntity(id = 101L, userId = 11L, flatNumber = "3a", membersCount = 1, moveInDate = "2026-01-05", monthlyRent = 5500L)
        val t3 = TenancyEntity(id = 102L, userId = 12L, flatNumber = "4B", membersCount = 3, moveInDate = "2026-02-01", monthlyRent = 16000L)

        val sampleInvoices = listOf(
            InvoiceWithDetails(
                invoice = RentInvoiceEntity(id = 1L, tenancyId = 100L, month = "2026-12", amountDue = 5500L, dueDate = "2026-12-05"),
                tenancy = t1,
                tenant = t1User,
                lineItems = listOf(RentInvoiceLineItemEntity(id = 1L, invoiceId = 1L, label = "Base Monthly Rent", amount = 5500L)),
                payments = emptyList(),
                totalPaid = 0L,
                balanceRemaining = 5500L,
                computedStatus = InvoiceStatus.DUE
            ),
            InvoiceWithDetails(
                invoice = RentInvoiceEntity(id = 2L, tenancyId = 101L, month = "2026-12", amountDue = 5500L, dueDate = "2026-12-05"),
                tenancy = t2,
                tenant = t2User,
                lineItems = emptyList(),
                payments = emptyList(),
                totalPaid = 5500L,
                balanceRemaining = 0L,
                computedStatus = InvoiceStatus.PAID
            ),
            InvoiceWithDetails(
                invoice = RentInvoiceEntity(id = 3L, tenancyId = 102L, month = "2026-12", amountDue = 16000L, dueDate = "2026-12-05"),
                tenancy = t3,
                tenant = t3User,
                lineItems = emptyList(),
                payments = emptyList(),
                totalPaid = 0L,
                balanceRemaining = 16000L,
                computedStatus = InvoiceStatus.DUE
            )
        )

        val profile = BuildingProfileEntity(
            id = 1L,
            buildingName = "Green View",
            inviteCode = "BM-1234",
            bkashNumber = "+8801711000001",
            nagadNumber = "+8801811000002",
            rocketNumber = "+8801911000003"
        )

        composeRule.setContent {
            BasarMalikTheme {
                RentScreen(
                    currentUser = admin,
                    buildingProfile = profile,
                    selectedMonth = "2026-12",
                    isBengali = false,
                    invoices = sampleInvoices,
                    strings = Translations.english,
                    onShiftMonth = {},
                    onGenerateMonthInvoices = {},
                    onSavePaymentAccounts = { _, _, _, _, _, _, _, _, _ -> },
                    onRecordPayment = { _, _, _, _, _, _, _ -> },
                    onSubmitSelfPayment = { _, _, _, _, _, _ -> },
                    onApprovePayment = {},
                    onRejectPayment = { _, _, _ -> },
                    onReversePayment = { _, _, _ -> },
                    onAddUtilityCharge = { _, _, _, _ -> },
                    onUpdateAmountDue = { _, _, _, _ -> },
                    onShowMessage = {}
                )
            }
        }

        // Payment account numbers are hidden until PaymentAccountsCard is tapped
        composeRule.onNodeWithText("+8801711000001").assertDoesNotExist()
        composeRule.onNodeWithTag("payment_accounts_card").performClick()
        composeRule.onNodeWithTag("payment_accounts_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("+8801711000001").assertIsDisplayed()
        composeRule.onNodeWithText("+8801811000002").assertIsDisplayed()
        composeRule.onNodeWithText("+8801911000003").assertIsDisplayed()
        composeRule.onNodeWithTag("close_payment_accounts_dialog_btn").performClick()
        composeRule.onNodeWithTag("payment_accounts_dialog").assertDoesNotExist()

        // Rent list groups same flat ("3A" and "3a") and shows compact Name + Phone only
        composeRule.onNodeWithTag("invoice_card_3A").assertIsDisplayed()
        composeRule.onNodeWithText("2 Members").assertIsDisplayed()
        composeRule.onNodeWithText("Karim Mia").assertIsDisplayed()
        composeRule.onNodeWithText("+8801711111111").assertIsDisplayed()
        composeRule.onNodeWithText("Rahim Uddin").assertIsDisplayed()
        composeRule.onNodeWithText("৳5,500").assertDoesNotExist()

        // Tap row to view full rent details dialog
        composeRule.onNodeWithTag("rent_row_1").performClick()
        composeRule.onNodeWithTag("rent_details_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Base Monthly Rent").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("record_payment_btn_3A").assertIsDisplayed()
        composeRule.onNodeWithTag("close_rent_details_btn").performClick()
        composeRule.onNodeWithTag("rent_details_dialog").assertDoesNotExist()

        // Scroll to verify separate flat 4B renders separately
        composeRule.onNodeWithTag("rent_lazy_list").performScrollToNode(hasTestTag("invoice_card_4B"))
        composeRule.onNodeWithTag("invoice_card_4B").assertIsDisplayed()
    }
}
