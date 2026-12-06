package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.CatalogNameMatcher
import com.example.data.DuplicateCatalogItemException
import com.example.data.MaryamRationCatalogData
import com.example.data.ProductCategory
import com.example.data.RationCardItem
import com.example.data.RationCartItem
import com.example.data.ShopCloudBackupService
import com.example.data.ShopRepository
import com.example.data.local.ProductEntity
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
        repository.seedGujratCatalogIfEmpty(seedMissingDefaults = false).getOrThrow()
        repository.seedMaryamRationItemsIfEmpty(seedDefaultItemsIfNeeded = false).getOrThrow()
        assertNull(dao.getProductById(createdId))
        assertNull(dao.getProductById(stockCreatedProd.id))
    }

    @Test
    fun wordOrderDuplicateNames_areRejectedAcrossStockAndPosButDifferentSizesAllowed() = runTest {
        // Matcher logic sanity checks
        assertTrue(CatalogNameMatcher.namesRepresentSameItem("چاول ادواڑ", "ادواڑ چاول"))
        assertTrue(CatalogNameMatcher.namesRepresentSameItem("لوکل آئل", "آئل لوکل"))
        assertFalse(CatalogNameMatcher.namesRepresentSameItem("گندم کا آٹا 10 کلو", "گندم کا آٹا 20 کلو"))

        // Save "ادواڑ چاول" in Stock
        repository.saveProduct(
            existingId = null,
            nameUrdu = "ادواڑ چاول",
            nameEnglish = "Adwar Rice",
            category = ProductCategory.FLOUR_RICE,
            unit = "kg",
            costPrice = 160.0,
            sellingPrice = 180.0,
            marginPercent = 10.0,
            autoPriceEnabled = false,
            stockQty = 15.0,
            lowStockThreshold = 5.0,
            barcode = ""
        ).getOrThrow()

        // Trying to add reversed word-order "چاول ادواڑ" from Stock fails with DuplicateCatalogItemException
        val stockDup = repository.saveProduct(
            existingId = null,
            nameUrdu = "چاول ادواڑ",
            nameEnglish = "",
            category = ProductCategory.FLOUR_RICE,
            unit = "kg",
            costPrice = 165.0,
            sellingPrice = 185.0,
            marginPercent = 10.0,
            autoPriceEnabled = false,
            stockQty = 5.0,
            lowStockThreshold = 5.0,
            barcode = ""
        )
        assertTrue(stockDup.isFailure)
        assertTrue(stockDup.exceptionOrNull() is DuplicateCatalogItemException)

        // Trying to add reversed word-order from POS side also fails with DuplicateCatalogItemException
        val posDup = repository.saveRationCardItem(
            existingId = null,
            nameUrdu = "چاول ادواڑ",
            nameEnglish = "Rice Adwar",
            unit = "kg",
            price = 190.0,
            sortOrder = 50
        )
        assertTrue(posDup.isFailure)
        assertTrue(posDup.exceptionOrNull() is DuplicateCatalogItemException)

        // Save "لوکل آئل" from POS and verify "آئل لوکل" is blocked on Stock
        repository.saveRationCardItem(
            existingId = null,
            nameUrdu = "لوکل آئل",
            nameEnglish = "Local Oil",
            unit = "liter",
            price = 525.0,
            sortOrder = 51
        ).getOrThrow()

        val oilDup = repository.saveProduct(
            existingId = null,
            nameUrdu = "آئل لوکل",
            nameEnglish = "Oil Local",
            category = ProductCategory.GHEE_OIL,
            unit = "liter",
            costPrice = 500.0,
            sellingPrice = 540.0,
            marginPercent = 8.0,
            autoPriceEnabled = false,
            stockQty = 10.0,
            lowStockThreshold = 3.0,
            barcode = ""
        )
        assertTrue(oilDup.isFailure)
        assertTrue(oilDup.exceptionOrNull() is DuplicateCatalogItemException)

        // Different pack sizes remain allowed
        repository.saveProduct(
            existingId = null,
            nameUrdu = "گندم کا آٹا 10 کلو",
            nameEnglish = "Wheat Flour 10kg",
            category = ProductCategory.FLOUR_RICE,
            unit = "bag",
            costPrice = 1180.0,
            sellingPrice = 1240.0,
            marginPercent = 5.0,
            autoPriceEnabled = true,
            stockQty = 10.0,
            lowStockThreshold = 2.0,
            barcode = ""
        ).getOrThrow()

        repository.saveProduct(
            existingId = null,
            nameUrdu = "گندم کا آٹا 20 کلو",
            nameEnglish = "Wheat Flour 20kg",
            category = ProductCategory.FLOUR_RICE,
            unit = "bag",
            costPrice = 2050.0,
            sellingPrice = 2150.0,
            marginPercent = 5.0,
            autoPriceEnabled = true,
            stockQty = 8.0,
            lowStockThreshold = 2.0,
            barcode = ""
        ).getOrThrow()
    }

    @Test
    fun deduplicateUnifiedCatalog_keepsPopulatedOrPosUsedItemsAndDeletesOnlyEmptyDuplicates() = runTest {
        val dao = db.shopDao()
        val now = System.currentTimeMillis()
        // Case 1: User already stocked & priced custom "چاول ادواڑ", while seeded "prod_adwar_rice" is EMPTY
        dao.upsertProducts(
            listOf(
                ProductEntity(
                    id = "prod_adwar_rice",
                    nameUrdu = "ادواڑ چاول",
                    nameEnglish = "Adwar Rice",
                    category = ProductCategory.FLOUR_RICE.name,
                    unit = "kg",
                    costPrice = 0.0,
                    sellingPrice = 0.0,
                    marginPercent = 10.0,
                    autoPriceEnabled = true,
                    stockQty = 0.0,
                    lowStockThreshold = 5.0,
                    barcode = "8961001000103",
                    createdAtMs = now,
                    updatedAtMs = now
                ),
                ProductEntity(
                    id = "manual_rice_adwar",
                    nameUrdu = "چاول ادواڑ",
                    nameEnglish = "Rice Adwar",
                    category = ProductCategory.FLOUR_RICE.name,
                    unit = "kg",
                    costPrice = 160.0,
                    sellingPrice = 185.0,
                    marginPercent = 10.0,
                    autoPriceEnabled = false,
                    stockQty = 14.0,
                    lowStockThreshold = 8.0,
                    barcode = "",
                    createdAtMs = now + 100,
                    updatedAtMs = now + 100
                ),
                // Case 2: Both duplicates have user data -> neither is silently deleted
                ProductEntity(
                    id = "populated_oil_1",
                    nameUrdu = "لوکل آئل",
                    nameEnglish = "Local Oil",
                    category = ProductCategory.GHEE_OIL.name,
                    unit = "liter",
                    costPrice = 510.0,
                    sellingPrice = 540.0,
                    marginPercent = 6.0,
                    autoPriceEnabled = false,
                    stockQty = 5.0,
                    lowStockThreshold = 2.0,
                    barcode = "",
                    createdAtMs = now + 200,
                    updatedAtMs = now + 200
                ),
                ProductEntity(
                    id = "populated_oil_2",
                    nameUrdu = "آئل لوکل",
                    nameEnglish = "Oil Local",
                    category = ProductCategory.GHEE_OIL.name,
                    unit = "liter",
                    costPrice = 520.0,
                    sellingPrice = 550.0,
                    marginPercent = 6.0,
                    autoPriceEnabled = false,
                    stockQty = 8.0,
                    lowStockThreshold = 2.0,
                    barcode = "",
                    createdAtMs = now + 300,
                    updatedAtMs = now + 300
                )
            )
        )

        val merged = repository.deduplicateUnifiedCatalog().getOrThrow()
        assertEquals(1, merged)

        val remaining = dao.getAllProductsOnce()
        // Empty "prod_adwar_rice" deleted; user's populated "manual_rice_adwar" preserved!
        assertNull(remaining.firstOrNull { it.id == "prod_adwar_rice" })
        val keptRice = remaining.firstOrNull { it.id == "manual_rice_adwar" }
        assertNotNull(keptRice)
        assertEquals(14.0, keptRice!!.stockQty, 0.01)
        assertEquals(185.0, keptRice.sellingPrice, 0.01)
        assertEquals("8961001000103", keptRice.barcode)

        // Both populated oil items stay intact
        assertNotNull(remaining.firstOrNull { it.id == "populated_oil_1" })
        assertNotNull(remaining.firstOrNull { it.id == "populated_oil_2" })

        // Delete populated rice item and simulate subsequent app restarts (alreadyMigrated = true -> seedMissingDefaults = false)
        repository.deleteProduct("manual_rice_adwar").getOrThrow()
        assertNull(dao.getProductById("manual_rice_adwar"))
        repository.seedGujratCatalogIfEmpty(seedMissingDefaults = false).getOrThrow()
        repository.seedMaryamRationItemsIfEmpty(seedDefaultItemsIfNeeded = false).getOrThrow()
        assertNull(dao.getProductById("manual_rice_adwar"))
        assertNull(dao.getProductById("prod_adwar_rice"))
    }

    @Test
    fun applyGujratMarketRates_updates2026MarketPricesAndPreservesUnmappedCustomPrices() = runTest {
        repository.seedGujratCatalogIfEmpty(seedMissingDefaults = true).getOrThrow()
        val dao = db.shopDao()
        val now = System.currentTimeMillis()
        dao.upsertProduct(
            ProductEntity(
                id = "custom_murabba_01",
                nameUrdu = "خاص ہوم میڈ مربہ",
                nameEnglish = "Special Homemade Murabba",
                category = ProductCategory.OTHER.name,
                unit = "jar",
                costPrice = 0.0,
                sellingPrice = 450.0,
                marginPercent = 10.0,
                autoPriceEnabled = true,
                stockQty = 4.0,
                lowStockThreshold = 1.0,
                barcode = "",
                createdAtMs = now,
                updatedAtMs = now
            )
        )

        val before = dao.getAllProductsOnce().map { it.toDomain() }
        repository.applyGujratMarketRates(
            products = before,
            fallbackMarginPercent = 8.0,
            locationHint = "Gujrat Punjab Pakistan",
            countryCode = "PK"
        ).getOrThrow()

        val atta10 = dao.getProductById("prod_atta_10kg")!!
        val pepsi15 = dao.getProductById("prod_pepsi_15l")!!
        val sugar = dao.getProductById("prod_sugar")!!
        val custom = dao.getProductById("custom_murabba_01")!!

        assertEquals(1180.0, atta10.costPrice, 0.01)
        assertTrue(atta10.sellingPrice >= 1235.0)
        assertEquals(255.0, pepsi15.costPrice, 0.01)
        assertEquals(280.0, pepsi15.sellingPrice, 0.01)
        assertEquals(135.0, sugar.costPrice, 0.01)
        // Custom unmapped product with costPrice = 0 must NOT be wiped to 0.0
        assertEquals(450.0, custom.sellingPrice, 0.01)
    }
}
