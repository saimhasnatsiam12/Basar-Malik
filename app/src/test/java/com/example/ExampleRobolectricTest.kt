package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.prefs.SessionPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    private val composeRule = createAndroidComposeRule<MainActivity>()

    private val offlinePrefsRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                runBlocking {
                    SessionPreferences(ApplicationProvider.getApplicationContext()).setBackendUrl("")
                }
                base.evaluate()
            }
        }
    }

    @get:Rule
    val ruleChain: RuleChain = RuleChain.outerRule(offlinePrefsRule).around(composeRule)

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Basar Malik", appName)
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        assertNotNull("Launch intent must not be null!", launchIntent)
        assertEquals(MainActivity::class.java.name, launchIntent?.component?.className)
    }

    @Test
    fun `admin setup creates account and configures bkash nagad rocket numbers`() {
        composeRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeRule.onNodeWithTag("auth_submit_button").assertExists()
                true
            }.getOrDefault(false)
        }

        composeRule.onNodeWithTag("admin_name_input").performScrollTo().performTextInput("Tariqul Islam")
        composeRule.onNodeWithTag("phone_input").performScrollTo().performTextInput("01712345678")
        composeRule.onNodeWithTag("password_input").performScrollTo().performTextInput("pass1234")
        composeRule.onNodeWithTag("auth_submit_button").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeRule.onNodeWithTag("nav_tenants").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // Toggle language to Bengali and verify tab label
        composeRule.onNodeWithTag("language_toggle_button").performClick()
        composeRule.waitUntil(timeoutMillis = 3000) {
            runCatching {
                composeRule.onNodeWithText("সদস্য").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        // Navigate to Rent and add separate bKash, Nagad, and Rocket numbers
        composeRule.onNodeWithTag("nav_rent").performClick()
        composeRule.waitUntil(timeoutMillis = 3000) {
            runCatching {
                composeRule.onNodeWithTag("edit_payment_accounts_btn").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("edit_payment_accounts_btn").performClick()

        composeRule.onNodeWithTag("bkash_number_input").performScrollTo().performTextInput("01711111111")
        composeRule.onNodeWithTag("nagad_number_input").performScrollTo().performTextInput("01822222222")
        composeRule.onNodeWithTag("rocket_number_input").performScrollTo().performTextInput("01933333333")
        composeRule.onNodeWithTag("save_payment_accounts_btn").performClick()

        composeRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeRule.onNodeWithTag("save_payment_accounts_btn").assertDoesNotExist()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("payment_accounts_card").performClick()

        composeRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeRule.onNodeWithTag("payment_accounts_dialog").assertExists()
                composeRule.onNodeWithText("+8801711111111").assertExists()
                composeRule.onNodeWithText("+8801822222222").assertExists()
                composeRule.onNodeWithText("+8801933333333").assertExists()
                true
            }.getOrDefault(false)
        }
    }

    @Test
    fun `left 3 dot menu opens developer info dialog with photo headline and bio`() {
        composeRule.waitUntil(timeoutMillis = 5000) {
            runCatching {
                composeRule.onNodeWithTag("left_developer_menu_button").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeRule.onNodeWithTag("left_developer_menu_button").performClick()

        composeRule.waitUntil(timeoutMillis = 3000) {
            runCatching {
                composeRule.onNodeWithTag("developer_about_dialog").assertIsDisplayed()
                true
            }.getOrDefault(false)
        }

        composeRule.onNodeWithTag("developer_portrait_image").assertIsDisplayed()
        composeRule.onNodeWithTag("developer_headline_text").assertIsDisplayed()
        composeRule.onNodeWithText("Made by Saim Hasnat Siam").assertIsDisplayed()
        composeRule.onNodeWithTag("developer_bio_text").assertIsDisplayed()

        composeRule.onNodeWithTag("close_developer_info_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("developer_about_dialog").assertDoesNotExist()
    }
}
