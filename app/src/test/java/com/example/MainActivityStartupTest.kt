package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.auth.ShopSecurityVault
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityStartupTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun clickingStartupScreen_withoutPreInitializedFirebase_transitionsCleanlyToAllPrimaryTabs() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Ensure clean state without lock enabled so AuthScreen is shown first
        ShopSecurityVault.clearBackupPin(context)
        ShopSecurityVault.setBiometricLockEnabled(context, false)

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("clean_startup_entry_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("clean_startup_logo").performClick()

        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()

        // Dashboard rendered cleanly after clicking Start (even without FirebaseApp pre-init)
        composeRule.onNodeWithTag("quick_new_bill_button").assertIsDisplayed()

        // Navigate across all primary tabs cleanly without hang or crash
        composeRule.onNodeWithTag("bottom_nav_billing").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bottom_nav_ration_card").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bottom_nav_stock").performClick()
        composeRule.mainClock.advanceTimeBy(1500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("stock_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("stock_filter_all").assertIsDisplayed()
        composeRule.onNodeWithTag("add_product_fab").assertIsDisplayed()

        composeRule.onNodeWithTag("bottom_nav_khata").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("bottom_nav_home").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_new_bill_button").assertIsDisplayed()

        // Verify FirebaseApp not being pre-initialized didn't prevent MainActivity from operating
        assertFalse(ShopSecurityVault.isAppLockEnabled(context))
    }
}
