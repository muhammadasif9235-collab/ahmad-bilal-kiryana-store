package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.CatalogNameMatcher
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
    fun wordOrderAndAutoSeedDuplicates_autoMergeWithoutCreatingSecondRowAndKeepSizesSeparate() = runTest {
        val dao = db.shopDao()

        // Matcher logic sanity checks across Urdu permutations & unitary 1kg/1L suffixes
        assertTrue(CatalogNameMatcher.namesRepresentSameItem("چاول ادواڑ", "ادواڑ چاول"))
        assertTrue(CatalogNameMatcher.namesRepresentSameItem("لوکل آئل", "آئل لوکل"))
        assertTrue(CatalogNameMatcher.namesRepresentSameItem("لوکل آئل (1 لیٹر)", "آئل لوکل"))
        assertTrue(CatalogNameMatcher.namesRepresentSameItem("لوکل بناسپتی گھی (1 کلو)", "گھی لوکل"))
        assertTrue(CatalogNameMatcher.namesRepresentSameItem("آئل اور چاول", "چاول اور آئل"))
        assertTrue(CatalogNameMatcher.namesRepresentSameItem("آئل اور چاول", "چاول آئل"))
        assertFalse(CatalogNameMatcher.namesRepresentSameItem("گندم کا آٹا 10 کلو", "گندم کا آٹا 20 کلو"))
        assertFalse(CatalogNameMatcher.namesRepresentSameItem("سفید چنا کابلی", "کالا چنا دیسی"))
        assertFalse(CatalogNameMatcher.namesRepresentSameItem("دیسی گھی", "بناسپتی گھی (1 کلو پیک)"))
        assertFalse(CatalogNameMatcher.namesRepresentSameItem("پیپسی بوتل (1 لیٹر)", "پیپسی بوتل (1.5 لیٹر)"))

        // Save "ادواڑ چاول" in Stock (15 kg @ Rs. 180)
        val firstSave = repository.saveProduct(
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
        assertFalse(firstSave.mergedIntoExisting)

        // Adding reversed word-order "چاول ادواڑ" (+5 kg @ Rs. 185) auto-merges into the existing row
        val stockMerge = repository.saveProduct(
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
        ).getOrThrow()
        assertTrue(stockMerge.mergedIntoExisting)
        assertEquals(firstSave.productId, stockMerge.productId)

        val mergedRice = dao.getProductById(firstSave.productId)!!
        assertEquals(20.0, mergedRice.stockQty, 0.01)
        assertEquals(185.0, mergedRice.sellingPrice, 0.01)
        assertEquals(1, dao.getAllProductsOnce().size)

        // Adding from POS side with reversed word order also auto-merges without creating a 2nd row
        val posMerge = repository.saveRationCardItem(
            existingId = null,
            nameUrdu = "چاول ادواڑ",
            nameEnglish = "Rice Adwar",
            unit = "kg",
            price = 190.0,
            sortOrder = 50
        ).getOrThrow()
        assertTrue(posMerge.mergedIntoExisting)
        assertEquals(firstSave.productId, posMerge.productId)
        assertEquals(190.0, dao.getProductById(firstSave.productId)!!.sellingPrice, 0.01)
        assertEquals(20.0, dao.getProductById(firstSave.productId)!!.stockQty, 0.01)
        assertEquals(1, dao.getAllProductsOnce().size)

        // Save "لوکل آئل" from POS and add "آئل لوکل" from Stock -> merges into 1 row
        val oilPos = repository.saveRationCardItem(
            existingId = null,
            nameUrdu = "لوکل آئل",
            nameEnglish = "Local Oil",
            unit = "liter",
            price = 525.0,
            sortOrder = 51
        ).getOrThrow()

        val oilStockMerge = repository.saveProduct(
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
        ).getOrThrow()
        assertTrue(oilStockMerge.mergedIntoExisting)
        assertEquals(oilPos.productId, oilStockMerge.productId)
        assertEquals(10.0, dao.getProductById(oilPos.productId)!!.stockQty, 0.01)
        assertEquals(540.0, dao.getProductById(oilPos.productId)!!.sellingPrice, 0.01)
        assertEquals(2, dao.getAllProductsOnce().size)

        // Different pack sizes remain distinct rows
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
        assertEquals(4, dao.getAllProductsOnce().size)
    }

    @Test
    fun deduplicateUnifiedCatalog_mergesBothEmptyAndPopulatedDuplicatesAndRemapsAllReferences() = runTest {
        val dao = db.shopDao()
        val now = System.currentTimeMillis()
        dao.upsertProducts(
            listOf(
                // Case 1: Empty seeded item + populated custom duplicate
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
                // Case 2: Populated older-version duplicate pair ("لوکل آئل" vs "آئل لوکل")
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
                ),
                // Case 3: Seeded Local Ghee + custom "گھی لوکل"
                ProductEntity(
                    id = "prod_local_ghee_1kg",
                    nameUrdu = "لوکل بناسپتی گھی (1 کلو)",
                    nameEnglish = "Local Banaspati Ghee 1kg",
                    category = ProductCategory.GHEE_OIL.name,
                    unit = "pack",
                    costPrice = 515.0,
                    sellingPrice = 545.0,
                    marginPercent = 6.0,
                    autoPriceEnabled = true,
                    stockQty = 4.0,
                    lowStockThreshold = 3.0,
                    barcode = "8961002000155",
                    createdAtMs = now + 400,
                    updatedAtMs = now + 400
                ),
                ProductEntity(
                    id = "custom_ghee_local",
                    nameUrdu = "گھی لوکل",
                    nameEnglish = "Ghee Local",
                    category = ProductCategory.GHEE_OIL.name,
                    unit = "kg",
                    costPrice = 510.0,
                    sellingPrice = 535.0,
                    marginPercent = 6.0,
                    autoPriceEnabled = false,
                    stockQty = 3.0,
                    lowStockThreshold = 2.0,
                    barcode = "",
                    createdAtMs = now + 500,
                    updatedAtMs = now + 500
                ),
                // Case 4: "آئل اور چاول" vs "چاول اور آئل"
                ProductEntity(
                    id = "combo_oil_rice_1",
                    nameUrdu = "آئل اور چاول",
                    nameEnglish = "Oil and Rice",
                    category = ProductCategory.OTHER.name,
                    unit = "pack",
                    costPrice = 650.0,
                    sellingPrice = 700.0,
                    marginPercent = 8.0,
                    autoPriceEnabled = false,
                    stockQty = 2.0,
                    lowStockThreshold = 1.0,
                    barcode = "",
                    createdAtMs = now + 600,
                    updatedAtMs = now + 600
                ),
                ProductEntity(
                    id = "combo_oil_rice_2",
                    nameUrdu = "چاول اور آئل",
                    nameEnglish = "Rice and Oil",
                    category = ProductCategory.OTHER.name,
                    unit = "pack",
                    costPrice = 660.0,
                    sellingPrice = 720.0,
                    marginPercent = 8.0,
                    autoPriceEnabled = false,
                    stockQty = 6.0,
                    lowStockThreshold = 1.0,
                    barcode = "",
                    createdAtMs = now + 700,
                    updatedAtMs = now + 700
                )
            )
        )

        // Add stock movement, order, and ration bill pointing to populated_oil_1 so populated_oil_2 must remap into populated_oil_1 (or vice versa cleanly)
        dao.insertStockMovement(
            com.example.data.local.StockMovementEntity(
                id = "mv_oil_2",
                productId = "populated_oil_2",
                productNameUrdu = "آئل لوکل",
                productNameEnglish = "Oil Local",
                movementType = "STOCK_IN",
                quantity = 8.0,
                unitCost = 520.0,
                unitPrice = 550.0,
                profitDelta = 0.0,
                note = "Legacy stock",
                createdAtMs = now
            )
        )
        dao.upsertOrder(
            com.example.data.local.OrderEntity(
                id = "ord_oil_1",
                billNumber = "AB-001",
                customerId = "",
                customerName = "Walk-in",
                status = "COMPLETED",
                paymentMethod = "CASH",
                subtotal = 540.0,
                discount = 0.0,
                totalAmount = 540.0,
                paidAmount = 540.0,
                remainingUdhar = 0.0,
                totalCost = 510.0,
                profitAmount = 30.0,
                itemsJson = com.example.data.local.OrderItemJsonSerializer.encode(
                    listOf(com.example.data.OrderItem(productId = "populated_oil_1", nameUrdu = "لوکل آئل", quantity = 1.0, unitPrice = 540.0, lineTotal = 540.0))
                ),
                note = "",
                createdAtMs = now,
                updatedAtMs = now
            )
        )
        dao.insertRationCardBill(
            com.example.data.local.RationCardBillEntity(
                id = "bill_ghee_custom",
                billNumber = "POS-001",
                cardUid = "",
                cardNumber = "6221-1",
                beneficiaryName = "Test",
                cnic = "",
                phone = "",
                monthKey = "2026-12",
                subsidyLimit = 3000.0,
                feeDeduction = 100.0,
                netSubsidyLimit = 2900.0,
                totalAmount = 535.0,
                subsidyUsed = 535.0,
                cashTopUp = 0.0,
                remainingSubsidy = 2365.0,
                itemsJson = com.example.data.local.OrderItemJsonSerializer.encode(
                    listOf(com.example.data.OrderItem(productId = "custom_ghee_local", nameUrdu = "گھی لوکل", quantity = 1.0, unitPrice = 535.0, lineTotal = 535.0))
                ),
                scannedViaNfc = false,
                note = "",
                createdAtMs = now
            )
        )

        val report = repository.deduplicateUnifiedCatalogWithReport().getOrThrow()
        assertEquals(4, report.mergedCount)

        val remaining = dao.getAllProductsOnce()
        assertEquals(4, remaining.size)

        // Rice: empty prod_adwar_rice merged into manual_rice_adwar
        assertNull(remaining.firstOrNull { it.id == "prod_adwar_rice" })
        val keptRice = remaining.first { it.id == "manual_rice_adwar" }
        assertEquals(14.0, keptRice.stockQty, 0.01)
        assertEquals(185.0, keptRice.sellingPrice, 0.01)
        assertEquals("8961001000103", keptRice.barcode)

        // Oil: BOTH populated rows merged into 1 with combined stockQty (5 + 8 = 13)
        val oilRows = remaining.filter { it.id == "populated_oil_1" || it.id == "populated_oil_2" }
        assertEquals(1, oilRows.size)
        val keptOil = oilRows.single()
        assertEquals(13.0, keptOil.stockQty, 0.01)
        assertEquals(550.0, keptOil.sellingPrice, 0.01)
        // Foreign references in movements and orders both point to surviving oil ID
        assertEquals(keptOil.id, dao.getAllStockMovementsOnce().single().productId)
        assertEquals(keptOil.id, com.example.data.local.OrderItemJsonSerializer.decode(dao.getAllOrdersOnce().single().itemsJson).single().productId)

        // Ghee: BOTH populated rows merged into 1 with combined stockQty (4 + 3 = 7)
        val gheeRows = remaining.filter { it.id == "prod_local_ghee_1kg" || it.id == "custom_ghee_local" }
        assertEquals(1, gheeRows.size)
        val keptGhee = gheeRows.single()
        assertEquals(7.0, keptGhee.stockQty, 0.01)
        assertEquals(535.0, keptGhee.sellingPrice, 0.01) // manual price preserved over auto-price
        assertEquals(keptGhee.id, com.example.data.local.OrderItemJsonSerializer.decode(dao.getAllRationCardBillsOnce().single().itemsJson).single().productId)

        // Combo: "آئل اور چاول" + "چاول اور آئل" merged into 1 with combined stockQty (2 + 6 = 8)
        val comboRows = remaining.filter { it.id.startsWith("combo_oil_rice_") }
        assertEquals(1, comboRows.size)
        assertEquals(8.0, comboRows.single().stockQty, 0.01)
        assertEquals(720.0, comboRows.single().sellingPrice, 0.01)

        // Delete rice item and simulate subsequent app restarts (alreadyMigrated = true -> seedMissingDefaults = false)
        repository.deleteProduct("manual_rice_adwar").getOrThrow()
        assertNull(dao.getProductById("manual_rice_adwar"))
        repository.seedGujratCatalogIfEmpty(seedMissingDefaults = false).getOrThrow()
        repository.seedMaryamRationItemsIfEmpty(seedDefaultItemsIfNeeded = false).getOrThrow()
        assertNull(dao.getProductById("manual_rice_adwar"))
        assertNull(dao.getProductById("prod_adwar_rice"))
    }

    @Test
    fun seededGujratCatalog_hasZeroFalsePositiveCollisions() {
        val seeds = com.example.data.GujratCatalogData.initialProducts
        for (i in seeds.indices) {
            for (j in (i + 1) until seeds.size) {
                val a = seeds[i]
                val b = seeds[j]
                assertFalse(
                    "Unexpected collision between ${a.docId} (${a.nameUrdu}) and ${b.docId} (${b.nameUrdu})",
                    CatalogNameMatcher.productsRepresentSameItem(
                        firstId = a.docId,
                        firstUrdu = a.nameUrdu,
                        firstEnglish = a.nameEnglish,
                        secondId = b.docId,
                        secondUrdu = b.nameUrdu,
                        secondEnglish = b.nameEnglish
                    )
                )
            }
        }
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
