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
import com.example.data.local.TenancyEntity
import com.example.data.local.UserEntity
import com.example.data.model.TenantWithTenancy
import com.example.data.model.UserRole
import com.example.i18n.Translations
import com.example.ui.screens.TenantsScreen
import com.example.ui.theme.BasarMalikTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp")
class TenantsScreenGroupingTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `same flat members share one flat card and tap opens full details with WhatsApp`() {
        val sampleTenants = listOf(
            TenantWithTenancy(
                user = UserEntity(id = 10L, fullName = "Karim Mia", phone = "+8801711111111", passwordHash = "h", role = UserRole.TENANT),
                tenancy = TenancyEntity(id = 100L, userId = 10L, flatNumber = "3A", membersCount = 1, moveInDate = "2026-01-01", monthlyRent = 5500L)
            ),
            TenantWithTenancy(
                user = UserEntity(id = 11L, fullName = "Rahim Uddin", phone = "+8801822222222", passwordHash = "h", role = UserRole.TENANT),
                tenancy = TenancyEntity(id = 101L, userId = 11L, flatNumber = "3a", membersCount = 1, moveInDate = "2026-01-05", monthlyRent = 5500L)
            ),
            TenantWithTenancy(
                user = UserEntity(id = 12L, fullName = "Salma Khatun", phone = "+8801933333333", passwordHash = "h", role = UserRole.TENANT),
                tenancy = TenancyEntity(id = 102L, userId = 12L, flatNumber = "4B", membersCount = 3, moveInDate = "2026-02-01", monthlyRent = 16000L)
            )
        )

        composeRule.setContent {
            BasarMalikTheme {
                TenantsScreen(
                    tenants = sampleTenants,
                    buildingProfile = BuildingProfileEntity(id = 1L, buildingName = "Green View", inviteCode = "BM-1234"),
                    backendUrl = "https://basar-malik.onrender.com",
                    isCloudSynced = true,
                    activeFlatsCount = 2,
                    totalResidents = 5,
                    searchQuery = "",
                    showMovedOut = false,
                    strings = Translations.english,
                    onSearchChange = {},
                    onToggleShowMovedOut = {},
                    onCreateTenant = { _, _, _, _, _, _, _, _ -> },
                    onUpdateTenancy = { _, _, _, _, _, _, _, _ -> },
                    onResetPassword = { _, _, _ -> },
                    onEndTenancy = {},
                    onOpenServerSettings = {},
                    onLinkBuildingToServer = { _, _ -> },
                    onShowMessage = {}
                )
            }
        }

        // Top summary pill counts 2 distinct flats
        composeRule.onNodeWithText("2 flats • 5 residents").assertIsDisplayed()

        // Same flat ("3A" and "3a") grouped into 1 flat card ("2 Members")
        composeRule.onNodeWithTag("tenant_card_3A").assertIsDisplayed()
        composeRule.onNodeWithText("2 Members").assertIsDisplayed()

        // Compact rows show Name + Phone, hiding full rent/date details until tapped
        composeRule.onNodeWithText("Karim Mia").assertIsDisplayed()
        composeRule.onNodeWithText("+8801711111111").assertIsDisplayed()
        composeRule.onNodeWithText("Rahim Uddin").assertIsDisplayed()
        composeRule.onNodeWithText("৳5,500").assertDoesNotExist()

        // Tapping member row opens full details dialog with single-line WhatsApp action & rent details
        composeRule.onNodeWithTag("tenant_row_10").performClick()
        composeRule.onNodeWithTag("member_details_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("৳5,500").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("member_whatsapp_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("WhatsApp").assertIsDisplayed()

        composeRule.onNodeWithTag("close_member_details_btn").performClick()
        composeRule.onNodeWithTag("member_details_dialog").assertDoesNotExist()

        // Scroll to verify separate flat ("4B") renders in its own flat card
        composeRule.onNodeWithTag("tenants_lazy_list").performScrollToNode(hasTestTag("tenant_card_4B"))
        composeRule.onNodeWithTag("tenant_card_4B").assertIsDisplayed()
        composeRule.onNodeWithText("1 Members").assertIsDisplayed()
    }
}
