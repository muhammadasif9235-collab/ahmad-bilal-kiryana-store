package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.MaryamRationCatalogData
import com.example.data.ProductCategory
import com.example.data.RationCardItem
import com.example.data.RationCartItem
import com.example.data.ShopCloudBackupService
import com.example.data.ShopRepository
import com.example.data.local.ShopLocalDatabase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UnifiedCatalogSyncTest {

    private lateinit var context: Context
    private lateinit var db: ShopLocalDatabase
    private lateinit var repository: ShopRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("1:1234567890:android:testappid")
                    .setApiKey("test-api-key-placeholder")
                    .setProjectId("test-kiryana-project")
                    .build()
            )
        }
        db = Room.inMemoryDatabaseBuilder(context, ShopLocalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ShopRepository(
            localDb = db,
            cloudBackupService = ShopCloudBackupService(context)
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun seeding_mergesAliasedCatalogWithoutDuplicates() = runTest {
        repository.seedGujratCatalogIfEmpty().getOrThrow()
        repository.seedMaryamRationItemsIfEmpty(seedDefaultItemsIfNeeded = true).getOrThrow()

        val dao = db.shopDao()
        val products = dao.getAllProductsOnce()
        val legacyRationItems = dao.getAllRationCardItemsOnce()

        // Aliased ID should merge into prod_atta_10kg without duplicating mn_atta_10kg
        assertNull(products.firstOrNull { it.id == "mn_atta_10kg" })
        val atta = products.firstOrNull { it.id == "prod_atta_10kg" }
        assertNotNull(atta)
        val expectedAttaPrice = MaryamRationCatalogData.defaultItems.first { it.docId == "mn_atta_10kg" }.price
        assertEquals(expectedAttaPrice, atta!!.sellingPrice, 0.01)

        // Distinct ration item should exist in unified products table
        assertNotNull(products.firstOrNull { it.id == "mn_ghee_1kg" })
        assertTrue(legacyRationItems.isEmpty())
    }

    @Test
    fun rationItemAndStockProduct_stayBidirectionallySyncedAcrossCrud() = runTest {
        val dao = db.shopDao()

        // 1. Add item from POS Card side -> appears in Stock products table
        repository.saveRationCardItem(
            existingId = null,
            nameUrdu = "کالا نمک",
            nameEnglish = "Black Salt",
            unit = "kg",
            price = 180.0,
            sortOrder = 100
        ).getOrThrow()

        val syncedProduct = dao.getAllProductsOnce().firstOrNull { it.nameUrdu == "کالا نمک" }
        assertNotNull(syncedProduct)
        val createdId = syncedProduct!!.id
        assertEquals(180.0, syncedProduct.sellingPrice, 0.01)
        assertFalse(syncedProduct.autoPriceEnabled)

        // 2. Update stock qty & cost from Stock screen
        repository.saveProduct(
            existingId = createdId,
            nameUrdu = "کالا نمک",
            nameEnglish = "Black Salt",
            category = ProductCategory.SPICES,
            unit = "kg",
            costPrice = 140.0,
            sellingPrice = 180.0,
            marginPercent = 10.0,
            autoPriceEnabled = false,
            stockQty = 25.0,
            lowStockThreshold = 5.0,
            barcode = "888001"
        ).getOrThrow()

        // 3. Edit price from POS Card side -> preserves Stock costPrice, stockQty, barcode
        repository.saveRationCardItem(
            existingId = createdId,
            nameUrdu = "کالا نمک اسپیشل",
            nameEnglish = "Black Salt Special",
            unit = "kg",
            price = 195.0,
            sortOrder = 100
        ).getOrThrow()

        val afterPosEdit = dao.getProductById(createdId)!!
        assertEquals(195.0, afterPosEdit.sellingPrice, 0.01)
        assertEquals(140.0, afterPosEdit.costPrice, 0.01)
        assertEquals(25.0, afterPosEdit.stockQty, 0.01)
        assertEquals("888001", afterPosEdit.barcode)

        // 4. Add another product from Stock side -> create POS ration bill using it -> stock deducts
        repository.saveProduct(
            existingId = null,
            nameUrdu = "سرخ لوبیا",
            nameEnglish = "Red Kidney Beans",
            category = ProductCategory.SUGAR_PULSES,
            unit = "kg",
            costPrice = 340.0,
            sellingPrice = 380.0,
            marginPercent = 10.0,
            autoPriceEnabled = false,
            stockQty = 10.0,
            lowStockThreshold = 2.0,
            barcode = ""
        ).getOrThrow()

        val stockCreatedProd = dao.getAllProductsOnce().first { it.nameUrdu == "سرخ لوبیا" }
        val rationItemView = RationCardItem(
            id = stockCreatedProd.id,
            nameUrdu = stockCreatedProd.nameUrdu,
            nameEnglish = stockCreatedProd.nameEnglish,
            unit = stockCreatedProd.unit,
            price = stockCreatedProd.sellingPrice
        )
        repository.createRationCardBill(
            cardUid = "CARD01",
            cardNumber = "6221-0001",
            beneficiaryName = "Tariq Mehmood",
            cnic = "",
            phone = "",
            subsidyLimit = 3000.0,
            feeDeduction = 0.0,
            alreadyUsedThisMonth = 0.0,
            cartItems = listOf(RationCartItem(item = rationItemView, quantity = 3.0)),
            scannedViaNfc = false,
            note = ""
        ).getOrThrow()

        val afterBill = dao.getProductById(stockCreatedProd.id)!!
        assertEquals(7.0, afterBill.stockQty, 0.01)

        // 5. Delete from POS side removes from Stock; delete from Stock removes completely
        repository.deleteRationCardItem(createdId).getOrThrow()
        assertNull(dao.getProductById(createdId))

        repository.deleteProduct(stockCreatedProd.id).getOrThrow()
        assertNull(dao.getProductById(stockCreatedProd.id))

        // Re-running migration without default re-seeding must not resurrect deleted items
        repository.seedMaryamRationItemsIfEmpty(seedDefaultItemsIfNeeded = false).getOrThrow()
        assertNull(dao.getProductById(createdId))
        assertNull(dao.getProductById(stockCreatedProd.id))
    }
}
