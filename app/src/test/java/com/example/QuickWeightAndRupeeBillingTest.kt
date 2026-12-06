package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.CartItem
import com.example.data.Product
import com.example.data.ProductCategory
import com.example.data.RationBillDraft
import com.example.data.RationCardItem
import com.example.data.RationCartItem
import com.example.i18n.AppLanguage
import com.example.ui.components.QuickMeasureCalculator
import com.example.ui.screens.BillingScreen
import com.example.ui.screens.MaryamRationBillingPage
import com.example.ui.theme.KiryanaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class QuickWeightAndRupeeBillingTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun calculator_daalChana320_calculatesExactWeightsAndSummaries() {
        val qty100 = QuickMeasureCalculator.quantityForRupeeAmount(100.0, 320.0)
        assertEquals(0.3125, qty100, 0.0001)
        assertEquals(100.0, qty100 * 320.0, 0.001)
        assertEquals("0.312 کلو (312g)", QuickMeasureCalculator.formatMeasureSummary(qty100, "kg", AppLanguage.URDU))

        val qty50 = QuickMeasureCalculator.quantityForRupeeAmount(50.0, 320.0)
        assertEquals(0.15625, qty50, 0.0001)
        assertEquals(50.0, qty50 * 320.0, 0.001)
        assertEquals("0.156 کلو (156g)", QuickMeasureCalculator.formatMeasureSummary(qty50, "kg", AppLanguage.URDU))

        val qty200 = QuickMeasureCalculator.quantityForRupeeAmount(200.0, 320.0)
        assertEquals(0.625, qty200, 0.0001)
        assertEquals(200.0, qty200 * 320.0, 0.001)

        assertEquals(40.0, 0.125 * 320.0, 0.001) // ادھ پاؤ
        assertEquals(80.0, 0.25 * 320.0, 0.001)  // پاؤ
        assertEquals(160.0, 0.5 * 320.0, 0.001)  // آدھا کلو
    }

    @Test
    fun regularBilling_selectingItemOpensBottomBar_andAppliesWeightAndRupeeAmounts() {
        val daalChana = Product(
            id = "daal_chana",
            nameUrdu = "چنے کی دال",
            nameEnglish = "Daal Chana",
            category = ProductCategory.SUGAR_PULSES.name,
            unit = "kg",
            sellingPrice = 320.0,
            costPrice = 280.0,
            stockQty = 50.0
        )
        var latestCart: List<CartItem> = emptyList()

        composeRule.setContent {
            KiryanaTheme(language = AppLanguage.URDU, darkTheme = false) {
                var cart by remember { mutableStateOf<List<CartItem>>(emptyList()) }
                latestCart = cart
                BillingScreen(
                    language = AppLanguage.URDU,
                    products = listOf(daalChana),
                    customers = emptyList(),
                    orders = emptyList(),
                    cartItems = cart,
                    selectedCustomer = null,
                    manualCustomerName = "",
                    isBusy = false,
                    onSelectCustomer = {},
                    onManualCustomerNameChange = {},
                    onAddProductToCart = { prod, delta ->
                        val idx = cart.indexOfFirst { it.product.id == prod.id }
                        cart = if (idx >= 0) {
                            cart.toMutableList().apply { this[idx] = this[idx].copy(quantity = this[idx].quantity + delta) }
                        } else {
                            cart + CartItem(prod, delta)
                        }
                    },
                    onSetCartItemQuantity = { prodId, newQty ->
                        cart = if (newQty <= 0.0005) {
                            cart.filterNot { it.product.id == prodId }
                        } else {
                            cart.map { if (it.product.id == prodId) it.copy(quantity = newQty) else it }
                        }
                    },
                    onClearCart = { cart = emptyList() },
                    onCheckout = { _, _, _, _, _ -> },
                    onOpenScanner = {},
                    onOpenReceipt = {},
                    onCompletePendingOrder = { _, _ -> },
                    onCancelPendingOrder = {}
                )
            }
        }

        composeRule.waitForIdle()

        // Tap item card -> opens PinnedBottomQuickMeasureBar above checkout bar
        composeRule.onNodeWithTag("billing_product_card_daal_chana").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("billing_bottom_quick_bar").assertIsDisplayed()

        // Tap 100 روپے preset -> adds exact 0.3125 kg = Rs. 100
        composeRule.onNodeWithTag("billing_bottom_rupee_100").performClick()
        composeRule.waitForIdle()
        assertEquals(1, latestCart.size)
        assertEquals(0.3125, latestCart.first().quantity, 0.0001)
        assertEquals(100.0, latestCart.first().lineTotal, 0.01)
        composeRule.onNodeWithTag("billing_bottom_bar_summary").assertTextContains("312g", substring = true)
        composeRule.onNodeWithTag("billing_bottom_bar_summary").assertTextContains("100", substring = true)

        // Tap پاؤ (0.25) -> updates to 0.25 kg = Rs. 80
        composeRule.onNodeWithTag("billing_bottom_weight_0_25").performClick()
        composeRule.waitForIdle()
        assertEquals(0.25, latestCart.first().quantity, 0.0001)
        assertEquals(80.0, latestCart.first().lineTotal, 0.01)

        // Tap ادھ پاؤ (0.125) -> updates to 0.125 kg = Rs. 40
        composeRule.onNodeWithTag("billing_bottom_weight_0_125").performClick()
        composeRule.waitForIdle()
        assertEquals(0.125, latestCart.first().quantity, 0.0001)
        assertEquals(40.0, latestCart.first().lineTotal, 0.01)
    }

    @Test
    fun posRationBilling_selectingItemOpensBottomBar_andAppliesWeightAndRupeeAmounts() {
        val daalChana = RationCardItem(
            id = "ration_daal_chana",
            nameUrdu = "چنے کی دال",
            nameEnglish = "Daal Chana",
            unit = "kg",
            price = 320.0
        )
        var latestDraft = RationBillDraft(isBillingPageOpen = true)

        composeRule.setContent {
            KiryanaTheme(language = AppLanguage.URDU, darkTheme = false) {
                var draft by remember {
                    mutableStateOf(
                        RationBillDraft(
                            beneficiaryName = "فاطمہ بی بی",
                            cardNumber = "6221 **** **** 1234",
                            isBillingPageOpen = true
                        )
                    )
                }
                latestDraft = draft
                MaryamRationBillingPage(
                    language = AppLanguage.URDU,
                    draft = draft,
                    rationItems = listOf(daalChana),
                    alreadyUsedThisMonth = 0.0,
                    isBusy = false,
                    onBackToCardSelection = {},
                    onUpdateDraft = { transform -> draft = transform(draft) },
                    onAddOrIncrementCart = { item, delta ->
                        val idx = draft.cartItems.indexOfFirst { it.item.id == item.id }
                        val updated = if (idx >= 0) {
                            val cur = draft.cartItems[idx]
                            val next = cur.quantity + delta
                            if (next <= 0.0005) draft.cartItems.filterNot { it.item.id == item.id }
                            else draft.cartItems.toMutableList().apply { this[idx] = cur.copy(quantity = next) }
                        } else if (delta > 0.0005) {
                            draft.cartItems + RationCartItem(item, delta)
                        } else draft.cartItems
                        draft = draft.copy(cartItems = updated)
                    },
                    onSetCartQuantity = { item, newQty ->
                        val updated = if (newQty <= 0.0005) {
                            draft.cartItems.filterNot { it.item.id == item.id }
                        } else if (draft.cartItems.any { it.item.id == item.id }) {
                            draft.cartItems.map { if (it.item.id == item.id) it.copy(quantity = newQty) else it }
                        } else {
                            draft.cartItems + RationCartItem(item, newQty)
                        }
                        draft = draft.copy(cartItems = updated)
                    },
                    onSetCartCustomPrice = { _, _ -> },
                    onLoadStandard3000Pack = {},
                    onClearCartOnly = { draft = draft.copy(cartItems = emptyList()) },
                    onDiscardDraft = {},
                    onCheckoutBill = {}
                )
            }
        }

        composeRule.waitForIdle()

        // Tap POS card item -> bottom quick bar appears above checkout bar
        composeRule.onNodeWithTag("ration_item_card_ration_daal_chana").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ration_bottom_quick_bar").assertIsDisplayed()

        // Tap 50 روپے -> 0.15625 kg = Rs. 50
        composeRule.onNodeWithTag("ration_bottom_rupee_50").performClick()
        composeRule.waitForIdle()
        assertEquals(1, latestDraft.cartItems.size)
        assertEquals(0.15625, latestDraft.cartItems.first().quantity, 0.0001)
        assertEquals(50.0, latestDraft.cartItems.first().lineTotal, 0.01)

        // Tap 200 روپے -> 0.625 kg = Rs. 200
        composeRule.onNodeWithTag("ration_bottom_rupee_200").performClick()
        composeRule.waitForIdle()
        assertEquals(0.625, latestDraft.cartItems.first().quantity, 0.0001)
        assertEquals(200.0, latestDraft.cartItems.first().lineTotal, 0.01)

        // Tap آدھا کلو (0.5) -> 0.5 kg = Rs. 160
        composeRule.onNodeWithTag("ration_bottom_weight_0_5").performClick()
        composeRule.waitForIdle()
        assertEquals(0.5, latestDraft.cartItems.first().quantity, 0.0001)
        assertEquals(160.0, latestDraft.cartItems.first().lineTotal, 0.01)
    }
}
