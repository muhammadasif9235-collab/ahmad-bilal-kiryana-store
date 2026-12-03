package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.CartItem
import com.example.data.DraftBillCodec
import com.example.data.DraftBillStorage
import com.example.data.Product
import com.example.data.ProductCategory
import com.example.data.RationBillDraft
import com.example.data.RationCardItem
import com.example.data.RationCartItem
import com.example.data.RegularBillDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DraftBillPersistenceTest {

    @Test
    fun rationDraftCodec_preservesCardItemsCustomPriceAndBillingPageState() {
        val flour = RationCardItem(
            id = "ration_atta_10kg",
            nameUrdu = "آٹا 10 کلو",
            nameEnglish = "Flour 10kg",
            unit = "bag",
            price = 950.0,
            sortOrder = 1
        )
        val sugar = RationCardItem(
            id = "ration_sugar_kg",
            nameUrdu = "چینی",
            nameEnglish = "Sugar",
            unit = "kg",
            price = 140.0,
            sortOrder = 2
        )

        val draft = RationBillDraft(
            posModeName = "MARYAM_RATION",
            activeTabName = "BILL",
            isBillingPageOpen = true,
            cardUid = "AABBCC1122",
            cardNumber = "6221 **** **** 7890",
            beneficiaryName = "Muhammad Asif",
            cnic = "34201-1234567-1",
            phone = "03001234567",
            subsidyLimitStr = "3000",
            feeDeductionStr = "100",
            selectedMonths = 2,
            note = "2 month pack",
            scannedViaNfc = true,
            nameAutoFilledFromCard = true,
            lastHandledScanAtMs = 1712345678901L,
            cartItems = listOf(
                RationCartItem(item = flour, quantity = 2.0, customUnitPrice = null),
                RationCartItem(item = sugar, quantity = 3.5, customUnitPrice = 135.0)
            ),
            updatedAtMs = 1712345679999L
        )

        val encoded = DraftBillCodec.encodeRationDraft(draft)
        val decoded = DraftBillCodec.decodeRationDraft(encoded)

        assertTrue(decoded.isBillingPageOpen)
        assertTrue(decoded.shouldResumeBillingDestination())
        assertEquals("Muhammad Asif", decoded.beneficiaryName)
        assertEquals("6221 **** **** 7890", decoded.cardNumber)
        assertEquals("34201-1234567-1", decoded.cnic)
        assertEquals(2, decoded.selectedMonths)
        assertEquals("3000", decoded.subsidyLimitStr)
        assertEquals("100", decoded.feeDeductionStr)
        assertEquals(2, decoded.cartItems.size)
        assertEquals(2.0, decoded.cartItems[0].quantity, 0.001)
        assertNull(decoded.cartItems[0].customUnitPrice)
        assertEquals(3.5, decoded.cartItems[1].quantity, 0.001)
        assertEquals(135.0, decoded.cartItems[1].customUnitPrice!!, 0.001)
    }

    @Test
    fun draftBillStorage_persistsAcrossReloadAndClearsOnlyOnExplicitClear() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val storage = DraftBillStorage(context)
        storage.clearRationDraft()
        storage.clearRegularDraft()

        val item = RationCardItem(
            id = "ration_ghee_kg",
            nameUrdu = "گھی",
            nameEnglish = "Ghee",
            unit = "kg",
            price = 480.0
        )
        val unsavedRation = RationBillDraft(
            isBillingPageOpen = true,
            cardUid = "NFC9988",
            cardNumber = "9988-7766",
            beneficiaryName = "Fatima Bibi",
            selectedMonths = 3,
            cartItems = listOf(RationCartItem(item = item, quantity = 2.0, customUnitPrice = 470.0))
        )
        storage.saveRationDraft(unsavedRation)

        // Simulate fresh Storage instance after app lock / re-login / process restart
        val reloadedStorage = DraftBillStorage(context)
        val restoredRation = reloadedStorage.loadRationDraft()
        assertTrue(restoredRation.hasActiveWork())
        assertTrue(restoredRation.isBillingPageOpen)
        assertEquals("Fatima Bibi", restoredRation.beneficiaryName)
        assertEquals(3, restoredRation.selectedMonths)
        assertEquals(1, restoredRation.cartItems.size)
        assertEquals(940.0, restoredRation.cartItems[0].lineTotal, 0.001)

        val prod = Product(
            id = "p1",
            nameUrdu = "چینی",
            nameEnglish = "Sugar",
            category = ProductCategory.SUGAR_PULSES.name,
            unit = "kg",
            costPrice = 130.0,
            sellingPrice = 145.0
        )
        storage.saveRegularDraft(
            RegularBillDraft(
                cartItems = listOf(CartItem(product = prod, quantity = 2.5, customUnitPrice = 140.0)),
                selectedCustomerId = "cust_1",
                manualCustomerName = "Haji Akram",
                manualCustomerPhone = "03009876543"
            )
        )
        val restoredRegular = reloadedStorage.loadRegularDraft()
        assertTrue(restoredRegular.hasActiveWork())
        assertEquals("cust_1", restoredRegular.selectedCustomerId)
        assertEquals("Haji Akram", restoredRegular.manualCustomerName)
        assertEquals(1, restoredRegular.cartItems.size)
        assertEquals(2.5, restoredRegular.cartItems[0].quantity, 0.001)

        reloadedStorage.clearRationDraft()
        reloadedStorage.clearRegularDraft()
        assertFalse(reloadedStorage.loadRationDraft().hasActiveWork())
        assertFalse(reloadedStorage.loadRegularDraft().hasActiveWork())
    }
}
