package com.example.data

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.example.data.local.CustomerEntity
import com.example.data.local.DailyCashEntryEntity
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.OrderEntity
import com.example.data.local.OrderItemJsonSerializer
import com.example.data.local.ProductEntity
import com.example.data.local.RationCardBillEntity
import com.example.data.local.RationCardItemEntity
import com.example.data.local.RationDonationEntity
import com.example.data.local.ShopLocalDatabase
import com.example.data.local.StockMovementEntity
import com.example.data.local.WholesalerEntity
import com.example.data.local.WholesalerLedgerEntryEntity
import com.example.ai.ImportedLedgerRow
import com.example.data.local.toFirebaseTimestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.round

/**
 * Local-first ShopRepository backed by Room SQLite so standalone APKs run 100% reliably
 * without Google Sign-In or Firebase SHA-1 setup, with optional one-tap Google Cloud Backup/Restore.
 */
class ShopRepository(
    private val localDb: ShopLocalDatabase,
    private val cloudBackupService: ShopCloudBackupService
) {
    constructor(context: Context) : this(
        localDb = ShopLocalDatabase.getInstance(context.applicationContext),
        cloudBackupService = ShopCloudBackupService(context.applicationContext)
    )

    private val dao get() = localDb.shopDao()

    private fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(20)

    private fun roundMoney(value: Double): Double = round(value * 100.0) / 100.0

    private fun roundWeight(value: Double): Double = round(value * 10_000.0) / 10_000.0

    private fun formatQtyCompact(qty: Double): String {
        val rounded = round(qty * 1000.0) / 1000.0
        return if (rounded % 1.0 == 0.0) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.3f", rounded).trimEnd('0').trimEnd('.')
        }
    }

    // --- REACTIVE LOCAL ROOM FLOWS (Zero network or sign-in dependency) ---

    fun observeProducts(): Flow<List<Product>> =
        dao.observeProducts().map { list -> list.map { it.toDomain() } }

    fun observeCustomers(): Flow<List<Customer>> =
        dao.observeCustomers().map { list -> list.map { it.toDomain() } }

    fun observeOrders(): Flow<List<Order>> =
        dao.observeOrders().map { list -> list.map { it.toDomain() } }

    fun observeLedgerEntries(): Flow<List<LedgerEntry>> =
        dao.observeLedgerEntries().map { list -> list.map { it.toDomain() } }

    fun observeStockMovements(): Flow<List<StockMovement>> =
        dao.observeStockMovements().map { list -> list.map { it.toDomain() } }

    fun observeDonations(): Flow<List<RationDonation>> =
        dao.observeDonations().map { list -> list.map { it.toDomain() } }

    fun observeRationCardItems(): Flow<List<RationCardItem>> =
        dao.observeRationCardItems().map { list -> list.map { it.toDomain() } }

    fun observeRationCardBills(): Flow<List<RationCardBill>> =
        dao.observeRationCardBills().map { list -> list.map { it.toDomain() } }

    fun observeDailyCashEntries(): Flow<List<DailyCashEntry>> =
        dao.observeDailyCashEntries().map { list -> list.map { it.toDomain() } }

    fun observeWholesalers(): Flow<List<Wholesaler>> =
        dao.observeWholesalers().map { list -> list.map { it.toDomain() } }

    fun observeWholesalerEntries(): Flow<List<WholesalerLedgerEntry>> =
        dao.observeWholesalerEntries().map { list -> list.map { it.toDomain() } }

    // --- AUTO-SEED INITIAL CATALOGS ON FIRST LAUNCH ---

    suspend fun countProductsOnce(): Int = try {
        dao.countProducts()
    } catch (_: Exception) {
        0
    }

    suspend fun reloadDefaultKiryanaCatalog(): Result<Int> {
        return seedGujratCatalogIfEmpty(seedMissingDefaults = true).also {
            seedMaryamRationItemsIfEmpty(seedDefaultItemsIfNeeded = true)
            deduplicateUnifiedCatalogWithReport()
        }
    }

    suspend fun seedGujratCatalogIfEmpty(seedMissingDefaults: Boolean = true): Result<Int> {
        return try {
            val now = System.currentTimeMillis()
            val existing = dao.getAllProductsOnce()
            val existingIds = existing.map { it.id }.toSet()

            if ("prod_fresh_milk" in existingIds) {
                dao.deleteProductById("prod_fresh_milk")
            }

            val movedProductIds = dao.getAllStockMovementsOnce().map { it.productId }.toSet()
            val legacyPreseededToZero = existing.filter { prod ->
                prod.id.startsWith("prod_") &&
                    prod.id != "prod_fresh_milk" &&
                    prod.id !in movedProductIds &&
                    prod.stockQty > 0.0
            }.map { prod ->
                prod.copy(
                    stockQty = 0.0,
                    costPrice = 0.0,
                    sellingPrice = 0.0,
                    updatedAtMs = now
                )
            }
            if (legacyPreseededToZero.isNotEmpty()) {
                dao.upsertProducts(legacyPreseededToZero)
            }

            if (!seedMissingDefaults) {
                return Result.success(0)
            }

            val existingNameKeys = buildSet(existing.size * 4) {
                for (prod in existing) {
                    addAll(CatalogNameMatcher.signatureKeysForName(prod.nameUrdu))
                    addAll(CatalogNameMatcher.signatureKeysForName(prod.nameEnglish))
                }
            }

            val missingSeeds = GujratCatalogData.initialProducts.filter { seed ->
                seed.docId !in existingIds &&
                    CatalogNameMatcher.signatureKeysForName(seed.nameUrdu).none { it in existingNameKeys } &&
                    CatalogNameMatcher.signatureKeysForName(seed.nameEnglish).none { it in existingNameKeys }
            }
            if (missingSeeds.isNotEmpty()) {
                val entities = missingSeeds.map { seed ->
                    ProductEntity(
                        id = seed.docId,
                        nameUrdu = seed.nameUrdu,
                        nameEnglish = seed.nameEnglish,
                        category = seed.category.name,
                        unit = seed.unit,
                        costPrice = 0.0,
                        sellingPrice = 0.0,
                        marginPercent = seed.marginPercent,
                        autoPriceEnabled = true,
                        stockQty = 0.0,
                        lowStockThreshold = seed.lowStockThreshold,
                        barcode = seed.barcode,
                        createdAtMs = now,
                        updatedAtMs = now
                    )
                }
                dao.upsertProducts(entities)
            }
            Result.success(missingSeeds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync Kiryana catalog", e)
            Result.failure(e)
        }
    }

    suspend fun seedMaryamRationItemsIfEmpty(seedDefaultItemsIfNeeded: Boolean = true): Result<Int> {
        return try {
            val now = System.currentTimeMillis()
            var mergedCount = 0
            localDb.withTransaction {
                val existingProducts = dao.getAllProductsOnce().toMutableList()
                val legacyRationItems = dao.getAllRationCardItemsOnce()
                val defaultSeedIds = MaryamRationCatalogData.defaultItems.associateBy { it.docId }

                val sourceItems = buildList {
                    addAll(legacyRationItems.map { it to true })
                    if (seedDefaultItemsIfNeeded) {
                        val legacyIds = legacyRationItems.map { it.id }.toSet()
                        MaryamRationCatalogData.defaultItems
                            .filter { it.docId !in legacyIds }
                            .forEach { seed ->
                                add(
                                    RationCardItemEntity(
                                        id = seed.docId,
                                        nameUrdu = seed.nameUrdu,
                                        nameEnglish = seed.nameEnglish,
                                        unit = seed.unit,
                                        price = seed.price,
                                        sortOrder = seed.sortOrder,
                                        createdAtMs = now,
                                        updatedAtMs = now
                                    ) to false
                                )
                            }
                    }
                }

                val legacyIdRemap = mutableMapOf<String, String>()
                for ((src, fromLegacyTable) in sourceItems) {
                    val aliasProdId = RATION_TO_PRODUCT_ID_ALIAS[src.id]

                    val matchedIdx = existingProducts.indexOfFirst { p ->
                        p.id == src.id ||
                            (aliasProdId != null && p.id == aliasProdId) ||
                            CatalogNameMatcher.productsRepresentSameItem(
                                firstId = src.id,
                                firstUrdu = src.nameUrdu,
                                firstEnglish = src.nameEnglish,
                                secondId = p.id,
                                secondUrdu = p.nameUrdu,
                                secondEnglish = p.nameEnglish
                            )
                    }

                    if (matchedIdx >= 0) {
                        val existingProd = existingProducts[matchedIdx]
                        val isCustomOrEditedLegacy = fromLegacyTable &&
                            defaultSeedIds[src.id]?.price?.let { kotlin.math.abs(it - src.price) > 0.01 } != false
                        if (existingProd.sellingPrice <= 0.0 && src.price > 0.0) {
                            val updated = existingProd.copy(
                                sellingPrice = src.price,
                                autoPriceEnabled = if (isCustomOrEditedLegacy) false else existingProd.autoPriceEnabled,
                                updatedAtMs = maxOf(existingProd.updatedAtMs, now)
                            )
                            dao.upsertProduct(updated)
                            existingProducts[matchedIdx] = updated
                            mergedCount++
                        }
                        if (fromLegacyTable && src.id != existingProd.id) {
                            legacyIdRemap[src.id] = existingProd.id
                        }
                    } else {
                        val inferredCategory = inferCategoryFromName(src.nameUrdu, src.nameEnglish).name
                        val created = ProductEntity(
                            id = src.id,
                            nameUrdu = src.nameUrdu.trim().take(120),
                            nameEnglish = src.nameEnglish.trim().ifBlank { src.nameUrdu.trim() }.take(120),
                            category = inferredCategory,
                            unit = src.unit.trim().ifBlank { "kg" }.take(30),
                            costPrice = 0.0,
                            sellingPrice = src.price.coerceIn(0.0, 1_000_000.0),
                            marginPercent = 8.0,
                            autoPriceEnabled = false,
                            stockQty = 0.0,
                            lowStockThreshold = 5.0,
                            barcode = "",
                            createdAtMs = src.createdAtMs.takeIf { it > 0L } ?: now,
                            updatedAtMs = src.updatedAtMs.takeIf { it > 0L } ?: now
                        )
                        dao.upsertProduct(created)
                        existingProducts.add(created)
                        mergedCount++
                    }
                }

                if (legacyIdRemap.isNotEmpty()) {
                    reassignProductReferencesInTransaction(legacyIdRemap)
                }

                for (legacy in legacyRationItems) {
                    dao.deleteRationCardItemById(legacy.id)
                }
            }
            Result.success(mergedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to sync unified POS & Stock items", e)
            Result.failure(e)
        }
    }

    /**
     * Automatically merges ALL duplicate items in Room (whether empty OR already populated with
     * stock, prices, movements, orders, or ration bills) into one canonical item per group.
     * Combines stock quantities cleanly, keeps non-zero prices/barcodes, drains legacy ration_card_items,
     * and rewrites every foreign reference (stock_movements, orders, ration_card_bills) to the survivor ID.
     */
    suspend fun deduplicateUnifiedCatalog(): Result<Int> =
        deduplicateUnifiedCatalogWithReport().map { it.mergedCount }

    suspend fun deduplicateUnifiedCatalogWithReport(): Result<CatalogMergeReport> {
        return try {
            val now = System.currentTimeMillis()
            var mergedCount = 0
            val idRemap = mutableMapOf<String, String>()

            localDb.withTransaction {
                val legacyRationItems = dao.getAllRationCardItemsOnce()
                val allProducts = dao.getAllProductsOnce().toMutableList()

                if (legacyRationItems.isNotEmpty()) {
                    val defaultSeedIds = MaryamRationCatalogData.defaultItems.associateBy { it.docId }
                    for (legacy in legacyRationItems) {
                        val aliasProdId = RATION_TO_PRODUCT_ID_ALIAS[legacy.id]
                        val matchIdx = allProducts.indexOfFirst { p ->
                            p.id == legacy.id ||
                                (aliasProdId != null && p.id == aliasProdId) ||
                                CatalogNameMatcher.productsRepresentSameItem(
                                    firstId = legacy.id,
                                    firstUrdu = legacy.nameUrdu,
                                    firstEnglish = legacy.nameEnglish,
                                    secondId = p.id,
                                    secondUrdu = p.nameUrdu,
                                    secondEnglish = p.nameEnglish
                                )
                        }
                        if (matchIdx >= 0) {
                            val target = allProducts[matchIdx]
                            val isCustomOrEdited = defaultSeedIds[legacy.id]?.price?.let {
                                kotlin.math.abs(it - legacy.price) > 0.01
                            } != false
                            if (target.sellingPrice <= 0.0 && legacy.price > 0.0) {
                                val updated = target.copy(
                                    sellingPrice = legacy.price.coerceIn(0.0, 1_000_000.0),
                                    autoPriceEnabled = if (isCustomOrEdited) false else target.autoPriceEnabled,
                                    updatedAtMs = maxOf(target.updatedAtMs, legacy.updatedAtMs, now)
                                )
                                dao.upsertProduct(updated)
                                allProducts[matchIdx] = updated
                            }
                            if (legacy.id != target.id) {
                                idRemap[legacy.id] = target.id
                            }
                        } else {
                            val inferredCategory = inferCategoryFromName(legacy.nameUrdu, legacy.nameEnglish).name
                            val created = ProductEntity(
                                id = legacy.id,
                                nameUrdu = legacy.nameUrdu.trim().take(120),
                                nameEnglish = legacy.nameEnglish.trim().ifBlank { legacy.nameUrdu.trim() }.take(120),
                                category = inferredCategory,
                                unit = legacy.unit.trim().ifBlank { "kg" }.take(30),
                                costPrice = 0.0,
                                sellingPrice = legacy.price.coerceIn(0.0, 1_000_000.0),
                                marginPercent = 8.0,
                                autoPriceEnabled = false,
                                stockQty = 0.0,
                                lowStockThreshold = 5.0,
                                barcode = "",
                                createdAtMs = legacy.createdAtMs.takeIf { it > 0L } ?: now,
                                updatedAtMs = legacy.updatedAtMs.takeIf { it > 0L } ?: now
                            )
                            dao.upsertProduct(created)
                            allProducts.add(created)
                        }
                        dao.deleteRationCardItemById(legacy.id)
                    }
                }

                if (allProducts.size > 1) {
                    val usedProductIds = buildSet {
                        dao.getAllStockMovementsOnce().forEach { mv ->
                            if (mv.productId.isNotBlank()) add(mv.productId)
                        }
                        dao.getAllOrdersOnce().forEach { ord ->
                            OrderItemJsonSerializer.decode(ord.itemsJson).forEach { item ->
                                if (item.productId.isNotBlank()) add(item.productId)
                            }
                        }
                        dao.getAllRationCardBillsOnce().forEach { bill ->
                            OrderItemJsonSerializer.decode(bill.itemsJson).forEach { item ->
                                if (item.productId.isNotBlank()) {
                                    add(item.productId)
                                    RATION_TO_PRODUCT_ID_ALIAS[item.productId]?.let { add(it) }
                                }
                            }
                        }
                    }

                    fun richnessScore(p: ProductEntity): Int =
                        (if (p.id in usedProductIds) 16 else 0) +
                            (if (p.stockQty > 0.0) 8 else 0) +
                            (if (p.sellingPrice > 0.0) 4 else 0) +
                            (if (p.costPrice > 0.0) 2 else 0) +
                            (if (p.barcode.isNotBlank()) 1 else 0)

                    // Group connected duplicate components in O(N) time
                    val clusters = CatalogNameMatcher.findDuplicateClusters(
                        items = allProducts,
                        idSelector = { it.id },
                        urduSelector = { it.nameUrdu },
                        englishSelector = { it.nameEnglish }
                    )

                    for (group in clusters) {
                        if (group.size <= 1) continue
                        val sorted = group.sortedWith(
                            compareByDescending<ProductEntity> { richnessScore(it) }
                                .thenBy { if (it.id.startsWith("prod_")) 0 else if (it.id.startsWith("mn_")) 1 else 2 }
                                .thenByDescending { it.updatedAtMs }
                                .thenBy { it.createdAtMs }
                        )
                        var survivor = sorted.first()
                        val initialSurvivor = survivor
                        for (idx in 1 until sorted.size) {
                            val duplicate = sorted[idx]
                            survivor = mergeProductEntities(
                                survivor = survivor,
                                duplicate = duplicate,
                                now = now,
                                preferDuplicateValues = false
                            )
                            idRemap[duplicate.id] = survivor.id
                            dao.deleteProductById(duplicate.id)
                            dao.deleteRationCardItemById(duplicate.id)
                            mergedCount++
                        }
                        if (survivor != initialSurvivor) {
                            dao.upsertProduct(survivor)
                        }
                    }
                }

                if (idRemap.isNotEmpty()) {
                    reassignProductReferencesInTransaction(idRemap)
                }
            }

            Result.success(CatalogMergeReport(mergedCount = mergedCount, idRemap = idRemap))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to deduplicate unified catalog", e)
            Result.failure(e)
        }
    }

    private fun mergeProductEntities(
        survivor: ProductEntity,
        duplicate: ProductEntity,
        now: Long,
        preferDuplicateValues: Boolean
    ): ProductEntity {
        val mergedStock = roundWeight((survivor.stockQty + duplicate.stockQty).coerceAtMost(1_000_000.0))

        val mergedCost = when {
            preferDuplicateValues && duplicate.costPrice > 0.0 -> duplicate.costPrice
            survivor.costPrice > 0.0 && duplicate.costPrice > 0.0 ->
                if (duplicate.updatedAtMs > survivor.updatedAtMs) duplicate.costPrice else survivor.costPrice
            survivor.costPrice > 0.0 -> survivor.costPrice
            else -> duplicate.costPrice
        }

        val useDuplicatePricing = when {
            preferDuplicateValues && duplicate.sellingPrice > 0.0 -> true
            survivor.sellingPrice <= 0.0 && duplicate.sellingPrice > 0.0 -> true
            duplicate.sellingPrice <= 0.0 -> false
            !duplicate.autoPriceEnabled && survivor.autoPriceEnabled -> true
            duplicate.autoPriceEnabled == survivor.autoPriceEnabled && duplicate.updatedAtMs > survivor.updatedAtMs -> true
            else -> false
        }

        val mergedSelling = if (useDuplicatePricing) duplicate.sellingPrice else survivor.sellingPrice
        val mergedMargin = when {
            useDuplicatePricing && duplicate.marginPercent > 0.0 -> duplicate.marginPercent
            survivor.marginPercent > 0.0 -> survivor.marginPercent
            else -> duplicate.marginPercent
        }
        val mergedAuto = if (useDuplicatePricing) duplicate.autoPriceEnabled else survivor.autoPriceEnabled

        val mergedCategory = if (survivor.category == ProductCategory.OTHER.name && duplicate.category != ProductCategory.OTHER.name) {
            duplicate.category
        } else {
            survivor.category
        }

        val mergedLowThreshold = if (preferDuplicateValues && duplicate.lowStockThreshold > 0.0) {
            duplicate.lowStockThreshold
        } else {
            maxOf(survivor.lowStockThreshold, duplicate.lowStockThreshold)
        }

        val earliestCreated = listOf(survivor.createdAtMs, duplicate.createdAtMs)
            .filter { it > 0L }
            .minOrNull() ?: now

        return survivor.copy(
            nameUrdu = survivor.nameUrdu.ifBlank { duplicate.nameUrdu },
            nameEnglish = survivor.nameEnglish.ifBlank { duplicate.nameEnglish },
            category = mergedCategory,
            unit = survivor.unit.ifBlank { duplicate.unit },
            costPrice = mergedCost,
            sellingPrice = mergedSelling,
            marginPercent = mergedMargin,
            autoPriceEnabled = mergedAuto,
            stockQty = mergedStock,
            lowStockThreshold = mergedLowThreshold,
            barcode = survivor.barcode.ifBlank { duplicate.barcode },
            createdAtMs = earliestCreated,
            updatedAtMs = maxOf(survivor.updatedAtMs, duplicate.updatedAtMs, now)
        )
    }

    private suspend fun reassignProductReferencesInTransaction(rawRemap: Map<String, String>) {
        if (rawRemap.isEmpty()) return
        // Flatten chains (a -> b -> c becomes a -> c)
        val idRemap = rawRemap.mapValues { (_, initialTarget) ->
            var cur = initialTarget
            val seen = mutableSetOf<String>()
            while (cur in rawRemap && seen.add(cur)) {
                cur = rawRemap.getValue(cur)
            }
            cur
        }.filter { (source, target) -> source.isNotBlank() && target.isNotBlank() && source != target }

        if (idRemap.isEmpty()) return

        for ((sourceId, targetId) in idRemap) {
            dao.reassignStockMovementsProductId(sourceId, targetId)
            dao.deleteRationCardItemById(sourceId)
        }

        val ordersToUpdate = dao.getAllOrdersOnce().mapNotNull { orderEntity ->
            val items = OrderItemJsonSerializer.decode(orderEntity.itemsJson)
            var changed = false
            val remappedItems = items.map { item ->
                val newTarget = idRemap[item.productId]
                if (newTarget != null && newTarget != item.productId) {
                    changed = true
                    item.copy(productId = newTarget)
                } else {
                    item
                }
            }
            if (changed) orderEntity.copy(itemsJson = OrderItemJsonSerializer.encode(remappedItems)) else null
        }
        if (ordersToUpdate.isNotEmpty()) {
            dao.upsertOrders(ordersToUpdate)
        }

        val billsToUpdate = dao.getAllRationCardBillsOnce().mapNotNull { billEntity ->
            val items = OrderItemJsonSerializer.decode(billEntity.itemsJson)
            var changed = false
            val remappedItems = items.map { item ->
                val newTarget = idRemap[item.productId]
                if (newTarget != null && newTarget != item.productId) {
                    changed = true
                    item.copy(productId = newTarget)
                } else {
                    item
                }
            }
            if (changed) billEntity.copy(itemsJson = OrderItemJsonSerializer.encode(remappedItems)) else null
        }
        if (billsToUpdate.isNotEmpty()) {
            dao.upsertRationCardBills(billsToUpdate)
        }
    }

    // --- BUSINESS CATALOG SWITCHING & INVENTORY RESET ---

    suspend fun applyBusinessCatalog(
        businessType: BusinessType,
        clearExistingProducts: Boolean = true
    ): Result<Int> {
        return try {
            val now = System.currentTimeMillis()
            val presets = BusinessCatalog.presetsFor(businessType)

            localDb.withTransaction {
                if (clearExistingProducts) {
                    val existing = dao.getAllProductsOnce()
                    for (prod in existing) {
                        dao.deleteProductById(prod.id)
                    }
                }

                val entities = presets.mapIndexed { index, item ->
                    val resolvedCategory = runCatching {
                        ProductCategory.valueOf(item.categoryName.uppercase(Locale.US))
                    }.getOrDefault(ProductCategory.OTHER)

                    ProductEntity(
                        id = "preset_${businessType.code}_${index + 1}_${newId().take(6)}",
                        nameUrdu = item.nameUrdu.trim().take(120),
                        nameEnglish = item.nameEnglish.trim().take(120),
                        category = resolvedCategory.name,
                        unit = item.unit.trim().ifBlank { "piece" }.take(30),
                        costPrice = item.costPrice.coerceIn(0.0, 1_000_000.0),
                        sellingPrice = item.sellingPrice.coerceIn(0.0, 1_000_000.0),
                        marginPercent = 0.0,
                        autoPriceEnabled = false,
                        stockQty = item.initialStock.coerceIn(0.0, 1_000_000.0),
                        lowStockThreshold = item.lowStockThreshold.coerceIn(0.0, 100_000.0),
                        barcode = "",
                        createdAtMs = now + index,
                        updatedAtMs = now + index
                    )
                }

                if (entities.isNotEmpty()) {
                    dao.upsertProducts(entities)
                }
            }

            Result.success(presets.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to apply business catalog for ${businessType.code}", e)
            Result.failure(e)
        }
    }

    // --- PRODUCT CRUD & GUJRAT MARKET RATES ---

    suspend fun saveProduct(
        existingId: String?,
        nameUrdu: String,
        nameEnglish: String,
        category: ProductCategory,
        unit: String,
        costPrice: Double,
        sellingPrice: Double,
        marginPercent: Double,
        autoPriceEnabled: Boolean,
        stockQty: Double,
        lowStockThreshold: Double,
        barcode: String
    ): Result<CatalogSaveOutcome> {
        val cleanUrdu = nameUrdu.trim().take(120)
        if (cleanUrdu.isBlank()) return Result.failure(IllegalArgumentException("Product name required"))
        val cleanEng = nameEnglish.trim().ifBlank { cleanUrdu }.take(120)
        val cleanUnit = unit.trim().ifBlank { "kg" }.take(30)
        val safeCost = costPrice.coerceIn(0.0, 1_000_000.0)
        val safeMargin = marginPercent.coerceIn(0.0, 500.0)
        val computedSelling = if (autoPriceEnabled) {
            GujratCatalogData.calculateAutoSellingPrice(safeCost, safeMargin)
        } else {
            sellingPrice.coerceIn(0.0, 1_000_000.0)
        }
        val safeStock = stockQty.coerceIn(0.0, 1_000_000.0)
        val safeLow = lowStockThreshold.coerceIn(0.0, 100_000.0)
        val cleanBarcode = barcode.trim().take(64)

        return try {
            val now = System.currentTimeMillis()
            val id = existingId?.takeIf { it.isNotBlank() } ?: newId()
            var outcome: CatalogSaveOutcome? = null

            localDb.withTransaction {
                val allProducts = dao.getAllProductsOnce()
                val existing = if (!existingId.isNullOrBlank()) allProducts.firstOrNull { it.id == id } else null
                val incomingEntity = ProductEntity(
                    id = id,
                    nameUrdu = cleanUrdu,
                    nameEnglish = cleanEng,
                    category = category.name,
                    unit = cleanUnit,
                    costPrice = safeCost,
                    sellingPrice = computedSelling,
                    marginPercent = safeMargin,
                    autoPriceEnabled = autoPriceEnabled,
                    stockQty = safeStock,
                    lowStockThreshold = safeLow,
                    barcode = cleanBarcode,
                    createdAtMs = existing?.createdAtMs ?: now,
                    updatedAtMs = now
                )

                val duplicate = CatalogNameMatcher.findDuplicateProduct(
                    products = allProducts.map { it.toDomain() },
                    candidateUrdu = cleanUrdu,
                    candidateEnglish = cleanEng,
                    excludeId = id
                )?.let { dup -> allProducts.firstOrNull { it.id == dup.id } }

                if (duplicate != null) {
                    val merged = mergeProductEntities(
                        survivor = duplicate,
                        duplicate = incomingEntity,
                        now = now,
                        preferDuplicateValues = true
                    ).let { combined ->
                        if (existing == null && duplicate.stockQty <= 0.0 && duplicate.sellingPrice <= 0.0 && duplicate.costPrice <= 0.0) {
                            combined.copy(
                                nameUrdu = cleanUrdu.ifBlank { duplicate.nameUrdu },
                                nameEnglish = cleanEng.ifBlank { duplicate.nameEnglish }
                            )
                        } else {
                            combined
                        }
                    }
                    dao.upsertProduct(merged)
                    if (existing != null && existing.id != duplicate.id) {
                        reassignProductReferencesInTransaction(mapOf(existing.id to duplicate.id))
                        dao.deleteProductById(existing.id)
                    }
                    dao.deleteRationCardItemById(duplicate.id)
                    dao.deleteRationCardItemById(id)
                    PRODUCT_TO_RATION_ID_ALIASES[duplicate.id]?.forEach { dao.deleteRationCardItemById(it) }
                    outcome = CatalogSaveOutcome(
                        productId = duplicate.id,
                        mergedIntoExisting = true,
                        mergedNameUrdu = merged.nameUrdu,
                        mergedNameEnglish = merged.nameEnglish
                    )
                } else {
                    dao.upsertProduct(incomingEntity)
                    dao.deleteRationCardItemById(id)
                    PRODUCT_TO_RATION_ID_ALIASES[id]?.forEach { aliasId ->
                        dao.deleteRationCardItemById(aliasId)
                    }
                    outcome = CatalogSaveOutcome(
                        productId = id,
                        mergedIntoExisting = false,
                        mergedNameUrdu = cleanUrdu,
                        mergedNameEnglish = cleanEng
                    )
                }
            }
            Result.success(outcome!!)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error saving product", e)
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(productId: String): Result<Unit> {
        return try {
            require(productId.isNotBlank())
            localDb.withTransaction {
                dao.deleteProductById(productId)
                dao.deleteRationCardItemById(productId)
                PRODUCT_TO_RATION_ID_ALIASES[productId]?.forEach { aliasId ->
                    dao.deleteRationCardItemById(aliasId)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting product", e)
            Result.failure(e)
        }
    }

    suspend fun applyGujratMarketRates(
        products: List<Product>,
        fallbackMarginPercent: Double,
        locationHint: String = "",
        countryCode: String = "PK"
    ): Result<Int> {
        return try {
            val autoProducts = products.filter { it.autoPriceEnabled && it.id.isNotBlank() }
            if (autoProducts.isEmpty()) return Result.success(0)

            val loc = locationHint.lowercase()
            val cleanCountry = countryCode.trim().uppercase().ifBlank { "PK" }

            val regionFactor = when {
                cleanCountry != "PK" && !loc.contains("pakistan") &&
                    !loc.contains("punjab") && !loc.contains("sindh") &&
                    !loc.contains("kpk") && !loc.contains("balochistan") &&
                    !loc.contains("kashmir") && !loc.contains("gujrat") &&
                    !loc.contains("tanda") -> {
                    when (cleanCountry) {
                        "SA", "AE", "QA", "KW", "OM", "BH" -> 1.18
                        "GB", "US", "CA", "AU", "DE", "FR", "IT", "ES" -> 1.35
                        else -> 1.15
                    }
                }
                loc.contains("balochistan") || loc.contains("quetta") || loc.contains("gwadar") ||
                    loc.contains("بلوچستان") || loc.contains("کوئٹہ") -> 1.06
                loc.contains("kashmir") || loc.contains("ajk") || loc.contains("muzaffarabad") ||
                    loc.contains("mirpur") || loc.contains("gilgit") || loc.contains("skardu") ||
                    loc.contains("کشمیر") || loc.contains("گلگت") || loc.contains("مظفرآباد") -> 1.05
                loc.contains("khyber") || loc.contains("kpk") || loc.contains("peshawar") ||
                    loc.contains("mardan") || loc.contains("swat") || loc.contains("abbottabad") ||
                    loc.contains("خیبر") || loc.contains("پشاور") -> 1.03
                loc.contains("sindh") || loc.contains("karachi") || loc.contains("hyderabad") ||
                    loc.contains("sukkur") || loc.contains("سندھ") || loc.contains("کراچی") -> 1.02
                else -> 1.00
            }

            val now = System.currentTimeMillis()
            var updatedCount = 0
            localDb.withTransaction {
                for (prod in autoProducts) {
                    val baseMarketCost = GujratCatalogData.gujratMarketCostLookup(prod)
                    if (baseMarketCost <= 0.0) continue
                    val regionalMarketCost = round(baseMarketCost * regionFactor)
                    if (regionalMarketCost <= 0.0) continue
                    val margin = if (prod.marginPercent > 0) prod.marginPercent else fallbackMarginPercent
                    val newSelling = GujratCatalogData.calculateAutoSellingPrice(regionalMarketCost, margin)
                    dao.updateProductPrices(prod.id, regionalMarketCost, newSelling, now)
                    updatedCount++
                }
            }
            Result.success(updatedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error applying location-based market rates", e)
            Result.failure(e)
        }
    }

    // --- STOCK IN / STOCK OUT ---

    suspend fun recordStockMovement(
        product: Product,
        type: StockMovementType,
        quantity: Double,
        newUnitCost: Double,
        note: String
    ): Result<Unit> {
        return try {
            require(product.id.isNotBlank())
            val safeQty = roundWeight(quantity.coerceIn(0.001, 1_000_000.0))
            val safeCost = newUnitCost.coerceIn(0.0, 1_000_000.0)
            val updatedStock = when (type) {
                StockMovementType.STOCK_IN -> roundWeight((product.stockQty + safeQty).coerceAtMost(1_000_000.0))
                StockMovementType.STOCK_OUT, StockMovementType.SALE -> roundWeight((product.stockQty - safeQty).coerceAtLeast(0.0))
                StockMovementType.ADJUSTMENT -> safeQty
            }
            val updatedSellingPrice = if (type == StockMovementType.STOCK_IN && product.autoPriceEnabled) {
                GujratCatalogData.calculateAutoSellingPrice(safeCost, product.marginPercent)
            } else {
                product.sellingPrice
            }
            val profitDelta = if (type == StockMovementType.STOCK_OUT) -(safeCost * safeQty) else 0.0
            val now = System.currentTimeMillis()

            localDb.withTransaction {
                dao.updateProductStockAndPrices(product.id, updatedStock, safeCost, updatedSellingPrice, now)
                dao.insertStockMovement(
                    StockMovementEntity(
                        id = newId(),
                        productId = product.id,
                        productNameUrdu = product.nameUrdu.take(120),
                        productNameEnglish = product.nameEnglish.take(120),
                        movementType = type.name,
                        quantity = safeQty,
                        unitCost = safeCost,
                        unitPrice = updatedSellingPrice,
                        profitDelta = profitDelta,
                        note = note.trim().take(300),
                        createdAtMs = now
                    )
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error recording stock movement", e)
            Result.failure(e)
        }
    }

    // --- CUSTOMER UDHAR KHATA ---

    suspend fun addCustomer(name: String, phone: String, address: String, openingUdhar: Double): Result<String> {
        val cleanName = name.trim().take(100)
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Customer name required"))
        val safeBalance = openingUdhar.coerceIn(-10_000_000.0, 10_000_000.0)
        val customerId = newId()
        val now = System.currentTimeMillis()

        return try {
            localDb.withTransaction {
                dao.upsertCustomer(
                    CustomerEntity(
                        id = customerId,
                        name = cleanName,
                        phone = phone.trim().take(30),
                        address = address.trim().take(200),
                        balance = safeBalance,
                        createdAtMs = now,
                        updatedAtMs = now
                    )
                )
                if (safeBalance > 0.0) {
                    dao.insertLedgerEntry(
                        LedgerEntryEntity(
                            id = newId(),
                            customerId = customerId,
                            customerName = cleanName,
                            entryType = LedgerEntryType.DEBIT.name,
                            amount = safeBalance,
                            balanceAfter = safeBalance,
                            orderId = "",
                            note = "سابقہ بقایا / Opening Udhar",
                            createdAtMs = now
                        )
                    )
                }
            }
            Result.success(customerId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error adding customer", e)
            Result.failure(e)
        }
    }

    suspend fun recordLedgerTransaction(
        customer: Customer,
        entryType: LedgerEntryType,
        amount: Double,
        note: String
    ): Result<LedgerEntry> {
        val safeAmount = amount.coerceIn(1.0, 10_000_000.0)
        val newBalance = when (entryType) {
            LedgerEntryType.DEBIT -> (customer.balance + safeAmount).coerceIn(-10_000_000.0, 10_000_000.0)
            LedgerEntryType.CREDIT -> (customer.balance - safeAmount).coerceIn(-10_000_000.0, 10_000_000.0)
        }
        val cleanNote = note.trim().take(300)
        val entryId = newId()
        val now = System.currentTimeMillis()

        return try {
            require(customer.id.isNotBlank())
            localDb.withTransaction {
                dao.updateCustomerBalance(customer.id, newBalance, now)
                dao.insertLedgerEntry(
                    LedgerEntryEntity(
                        id = entryId,
                        customerId = customer.id,
                        customerName = customer.name.take(100),
                        entryType = entryType.name,
                        amount = safeAmount,
                        balanceAfter = newBalance,
                        orderId = "",
                        note = cleanNote,
                        createdAtMs = now
                    )
                )
                if (entryType == LedgerEntryType.CREDIT) {
                    dao.upsertDailyCashEntry(
                        DailyCashEntryEntity(
                            id = newId(),
                            entryType = DailyCashType.CASH_IN.name,
                            paymentSource = DailyPaymentSource.CASH.name,
                            categoryOrTitle = "کھاتہ نقد وصولی (${customer.name})".take(120),
                            amount = safeAmount,
                            referenceId = entryId.take(12),
                            note = cleanNote.ifBlank { "Customer Khata Recovery" },
                            entryDateMs = now,
                            createdAtMs = now
                        )
                    )
                }
            }
            Result.success(
                LedgerEntry(
                    id = entryId,
                    customerId = customer.id,
                    customerName = customer.name,
                    entryType = entryType.name,
                    amount = safeAmount,
                    balanceAfter = newBalance,
                    orderId = "",
                    note = cleanNote,
                    createdAt = now.toFirebaseTimestamp()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error recording ledger transaction", e)
            Result.failure(e)
        }
    }

    suspend fun updateLedgerTransaction(
        entry: LedgerEntry,
        newType: LedgerEntryType,
        newAmount: Double,
        newNote: String
    ): Result<Unit> {
        val safeAmount = newAmount.coerceIn(1.0, 10_000_000.0)
        val cleanNote = newNote.trim().take(300)
        val now = System.currentTimeMillis()
        return try {
            require(entry.id.isNotBlank() && entry.customerId.isNotBlank())
            localDb.withTransaction {
                val allForCustomer = dao.getLedgerEntriesByCustomerOnce(entry.customerId)
                var running = 0.0
                val updated = allForCustomer.map { item ->
                    val edited = if (item.id == entry.id) {
                        item.copy(
                            entryType = newType.name,
                            amount = safeAmount,
                            note = cleanNote
                        )
                    } else {
                        item
                    }
                    running = if (edited.entryType == LedgerEntryType.DEBIT.name) {
                        (running + edited.amount).coerceIn(-10_000_000.0, 10_000_000.0)
                    } else {
                        (running - edited.amount).coerceIn(-10_000_000.0, 10_000_000.0)
                    }
                    edited.copy(balanceAfter = running)
                }
                if (updated.isNotEmpty()) {
                    dao.upsertLedgerEntries(updated)
                }
                dao.updateCustomerBalance(entry.customerId, running, now)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error updating ledger transaction", e)
            Result.failure(e)
        }
    }

    suspend fun deleteLedgerTransaction(entry: LedgerEntry): Result<Unit> {
        val now = System.currentTimeMillis()
        return try {
            require(entry.id.isNotBlank() && entry.customerId.isNotBlank())
            localDb.withTransaction {
                dao.deleteLedgerEntryById(entry.id)
                val remaining = dao.getLedgerEntriesByCustomerOnce(entry.customerId)
                var running = 0.0
                val recalculated = remaining.map { item ->
                    running = if (item.entryType == LedgerEntryType.DEBIT.name) {
                        (running + item.amount).coerceIn(-10_000_000.0, 10_000_000.0)
                    } else {
                        (running - item.amount).coerceIn(-10_000_000.0, 10_000_000.0)
                    }
                    item.copy(balanceAfter = running)
                }
                if (recalculated.isNotEmpty()) {
                    dao.upsertLedgerEntries(recalculated)
                }
                dao.updateCustomerBalance(entry.customerId, running, now)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting ledger transaction", e)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomer(customerId: String): Result<Unit> {
        return try {
            require(customerId.isNotBlank())
            localDb.withTransaction {
                dao.deleteLedgerEntriesByCustomerId(customerId)
                dao.deleteCustomerById(customerId)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting customer", e)
            Result.failure(e)
        }
    }

    // --- ORDERS & AUTOMATIC BILLING (Auto-linked with Khata & Daily Cash) ---

    suspend fun createOrderOrBill(
        cartItems: List<CartItem>,
        customer: Customer?,
        customerNameInput: String,
        customerPhoneInput: String = "",
        paymentMethod: PaymentMethod,
        discount: Double,
        paidAmountInput: Double,
        saveAsPendingOrder: Boolean,
        note: String
    ): Result<Order> {
        if (cartItems.isEmpty()) return Result.failure(IllegalArgumentException("Cart is empty"))

        val cleanCustomerName = customerNameInput.trim()
            .ifBlank { customer?.name ?: "نقد کسٹمر" }
            .take(100)
        val orderItems = cartItems.take(100).map {
            val exactLineTotal = roundMoney(it.lineTotal).coerceIn(0.0, 10_000_000.0)
            OrderItem(
                productId = it.product.id,
                nameUrdu = it.product.nameUrdu.take(120),
                nameEnglish = it.product.nameEnglish.take(120),
                unit = it.product.unit.take(30),
                quantity = roundWeight(it.quantity.coerceAtLeast(0.001)),
                unitPrice = it.effectivePrice,
                costPrice = it.product.costPrice,
                lineTotal = exactLineTotal
            )
        }
        val subtotal = roundMoney(orderItems.sumOf { it.lineTotal }).coerceIn(0.0, 10_000_000.0)
        val safeDiscount = roundMoney(discount.coerceIn(0.0, subtotal))
        val totalAmount = roundMoney((subtotal - safeDiscount).coerceAtLeast(0.0))
        val totalCost = roundMoney(cartItems.sumOf { it.lineCost }).coerceIn(0.0, 10_000_000.0)
        val profitAmount = roundMoney(totalAmount - totalCost).coerceIn(-10_000_000.0, 10_000_000.0)

        val paidAmount = when {
            saveAsPendingOrder -> 0.0
            paymentMethod == PaymentMethod.CASH -> totalAmount
            paymentMethod == PaymentMethod.UDHAR -> 0.0
            else -> roundMoney(paidAmountInput.coerceIn(0.0, totalAmount))
        }
        val remainingUdhar = if (saveAsPendingOrder) 0.0 else roundMoney((totalAmount - paidAmount).coerceAtLeast(0.0))
        val status = if (saveAsPendingOrder) OrderStatus.PENDING else OrderStatus.COMPLETED

        val billNo = "AB-" + SimpleDateFormat("MMdd-HHmmss", Locale.US).format(Date())

        val orderId = newId()
        val now = System.currentTimeMillis()
        val cleanNote = note.trim().take(300)
        val cleanPhoneInput = customerPhoneInput.trim().take(30)
        val itemizedSummary = orderItems.take(5).joinToString("، ") {
            "${it.nameUrdu} (${formatQtyCompact(it.quantity)} ${it.unit})"
        }
        val creditLedgerNote = buildString {
            append("ادھار بل #$billNo")
            if (itemizedSummary.isNotBlank()) append(" — $itemizedSummary")
            if (paidAmount > 0.0) append(" | نقد وصول: ${paidAmount.toLong()}")
        }.take(300)

        return try {
            var resolvedCustomerId = customer?.id ?: ""
            var resolvedCustomerName = cleanCustomerName

            localDb.withTransaction {
                var linkedCustomer: CustomerEntity? = if (resolvedCustomerId.isNotBlank()) {
                    dao.getCustomerById(resolvedCustomerId)
                } else {
                    null
                }

                if (status == OrderStatus.COMPLETED && remainingUdhar > 0.0 && linkedCustomer == null) {
                    val allCustomers = dao.getAllCustomersOnce()
                    val normalizedInputPhone = cleanPhoneInput.filter { it.isDigit() }
                    val matched = allCustomers.firstOrNull { c ->
                        val existingDigits = c.phone.filter { it.isDigit() }
                        c.name.equals(cleanCustomerName, ignoreCase = true) ||
                            (normalizedInputPhone.length >= 7 && existingDigits == normalizedInputPhone)
                    }
                    linkedCustomer = if (matched != null) {
                        if (matched.phone.isBlank() && cleanPhoneInput.isNotBlank()) {
                            val updatedCust = matched.copy(phone = cleanPhoneInput, updatedAtMs = now)
                            dao.upsertCustomer(updatedCust)
                            updatedCust
                        } else {
                            matched
                        }
                    } else {
                        val createdCustId = newId()
                        val newCust = CustomerEntity(
                            id = createdCustId,
                            name = cleanCustomerName,
                            phone = cleanPhoneInput,
                            address = "",
                            balance = 0.0,
                            createdAtMs = now,
                            updatedAtMs = now
                        )
                        dao.upsertCustomer(newCust)
                        newCust
                    }
                }

                if (linkedCustomer != null) {
                    resolvedCustomerId = linkedCustomer.id
                    resolvedCustomerName = linkedCustomer.name
                }

                dao.upsertOrder(
                    OrderEntity(
                        id = orderId,
                        billNumber = billNo,
                        customerId = resolvedCustomerId,
                        customerName = resolvedCustomerName,
                        status = status.name,
                        paymentMethod = paymentMethod.name,
                        subtotal = subtotal,
                        discount = safeDiscount,
                        totalAmount = totalAmount,
                        paidAmount = paidAmount,
                        remainingUdhar = remainingUdhar,
                        totalCost = totalCost,
                        profitAmount = profitAmount,
                        itemsJson = OrderItemJsonSerializer.encode(orderItems),
                        note = cleanNote,
                        createdAtMs = now,
                        updatedAtMs = now
                    )
                )

                if (status == OrderStatus.COMPLETED) {
                    for (ci in cartItems.take(100)) {
                        if (ci.product.id.isNotBlank()) {
                            val currentDbStock = dao.getProductById(ci.product.id)?.stockQty ?: ci.product.stockQty
                            val deductedQty = roundWeight(ci.quantity.coerceAtLeast(0.001))
                            val newStock = roundWeight((currentDbStock - deductedQty).coerceAtLeast(0.0))
                            dao.updateProductStock(ci.product.id, newStock, now)
                            dao.insertStockMovement(
                                StockMovementEntity(
                                    id = newId(),
                                    productId = ci.product.id,
                                    productNameUrdu = ci.product.nameUrdu.take(120),
                                    productNameEnglish = ci.product.nameEnglish.take(120),
                                    movementType = StockMovementType.SALE.name,
                                    quantity = deductedQty,
                                    unitCost = ci.product.costPrice,
                                    unitPrice = ci.effectivePrice,
                                    profitDelta = roundMoney((ci.effectivePrice - ci.product.costPrice) * ci.quantity),
                                    note = "بل #$billNo - $resolvedCustomerName".take(300),
                                    createdAtMs = now
                                )
                            )
                        }
                    }

                    if (remainingUdhar > 0.0 && linkedCustomer != null) {
                        val updatedBalance = roundMoney(linkedCustomer.balance + remainingUdhar).coerceIn(-10_000_000.0, 10_000_000.0)
                        dao.updateCustomerBalance(linkedCustomer.id, updatedBalance, now)
                        dao.insertLedgerEntry(
                            LedgerEntryEntity(
                                id = newId(),
                                customerId = linkedCustomer.id,
                                customerName = linkedCustomer.name.take(100),
                                entryType = LedgerEntryType.DEBIT.name,
                                amount = remainingUdhar,
                                balanceAfter = updatedBalance,
                                orderId = orderId,
                                note = creditLedgerNote,
                                createdAtMs = now
                            )
                        )
                    }

                    if (paidAmount > 0.0) {
                        dao.upsertDailyCashEntry(
                            DailyCashEntryEntity(
                                id = newId(),
                                entryType = DailyCashType.CASH_IN.name,
                                paymentSource = DailyPaymentSource.CASH.name,
                                categoryOrTitle = "بل نقد وصولی #$billNo ($resolvedCustomerName)".take(120),
                                amount = paidAmount,
                                referenceId = billNo,
                                note = itemizedSummary.take(300),
                                entryDateMs = now,
                                createdAtMs = now
                            )
                        )
                    }
                }
            }

            Result.success(
                Order(
                    id = orderId,
                    billNumber = billNo,
                    customerId = resolvedCustomerId,
                    customerName = resolvedCustomerName,
                    status = status.name,
                    paymentMethod = paymentMethod.name,
                    subtotal = subtotal,
                    discount = safeDiscount,
                    totalAmount = totalAmount,
                    paidAmount = paidAmount,
                    remainingUdhar = remainingUdhar,
                    totalCost = totalCost,
                    profitAmount = profitAmount,
                    items = orderItems,
                    note = cleanNote,
                    createdAt = now.toFirebaseTimestamp(),
                    updatedAt = now.toFirebaseTimestamp()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error creating order/bill", e)
            Result.failure(e)
        }
    }

    suspend fun completePendingOrder(
        order: Order,
        products: List<Product>,
        customer: Customer?,
        paymentMethod: PaymentMethod
    ): Result<Order> {
        val paid = if (paymentMethod == PaymentMethod.CASH) order.totalAmount else 0.0
        val udhar = if (paymentMethod == PaymentMethod.UDHAR) order.totalAmount else 0.0
        val now = System.currentTimeMillis()

        return try {
            require(order.id.isNotBlank() && order.statusEnum() == OrderStatus.PENDING)
            localDb.withTransaction {
                dao.updateOrderCompletion(
                    id = order.id,
                    status = OrderStatus.COMPLETED.name,
                    paymentMethod = paymentMethod.name,
                    paidAmount = paid,
                    remainingUdhar = udhar,
                    updatedAtMs = now
                )
                val prodMap = products.associateBy { it.id }
                for (item in order.items) {
                    val prod = prodMap[item.productId]
                    if (prod != null) {
                        val currentDbStock = dao.getProductById(prod.id)?.stockQty ?: prod.stockQty
                        val deductedQty = roundWeight(item.quantity.coerceAtLeast(0.001))
                        val newStock = roundWeight((currentDbStock - deductedQty).coerceAtLeast(0.0))
                        dao.updateProductStock(prod.id, newStock, now)
                        dao.insertStockMovement(
                            StockMovementEntity(
                                id = newId(),
                                productId = prod.id,
                                productNameUrdu = prod.nameUrdu.take(120),
                                productNameEnglish = prod.nameEnglish.take(120),
                                movementType = StockMovementType.SALE.name,
                                quantity = deductedQty,
                                unitCost = item.costPrice,
                                unitPrice = item.unitPrice,
                                profitDelta = roundMoney((item.unitPrice - item.costPrice) * item.quantity),
                                note = "آرڈر مکمل #${order.billNumber}".take(300),
                                createdAtMs = now
                            )
                        )
                    }
                }
                if (udhar > 0.0 && customer != null && customer.id.isNotBlank()) {
                    val updatedBalance = (customer.balance + udhar).coerceIn(-10_000_000.0, 10_000_000.0)
                    dao.updateCustomerBalance(customer.id, updatedBalance, now)
                    dao.insertLedgerEntry(
                        LedgerEntryEntity(
                            id = newId(),
                            customerId = customer.id,
                            customerName = customer.name.take(100),
                            entryType = LedgerEntryType.DEBIT.name,
                            amount = udhar,
                            balanceAfter = updatedBalance,
                            orderId = order.id,
                            note = "آرڈر #${order.billNumber} ادھار".take(300),
                            createdAtMs = now
                        )
                    )
                }
            }
            Result.success(
                order.copy(
                    status = OrderStatus.COMPLETED.name,
                    paymentMethod = paymentMethod.name,
                    paidAmount = paid,
                    remainingUdhar = udhar
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error completing pending order", e)
            Result.failure(e)
        }
    }

    suspend fun cancelPendingOrder(orderId: String): Result<Unit> {
        return try {
            dao.updateOrderStatus(orderId, OrderStatus.CANCELLED.name, System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error cancelling order", e)
            Result.failure(e)
        }
    }

    suspend fun deleteOrder(orderId: String): Result<Unit> {
        return try {
            require(orderId.isNotBlank())
            dao.deleteOrderById(orderId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting order", e)
            Result.failure(e)
        }
    }

    suspend fun updateExistingOrder(
        existingOrder: Order,
        updatedItems: List<OrderItem>,
        discount: Double,
        extraCharges: Double,
        finalTotalOverride: Double?,
        paymentMethod: PaymentMethod,
        paidAmountInput: Double,
        note: String
    ): Result<Order> {
        val now = System.currentTimeMillis()
        val sanitizedItems = updatedItems
            .filter { it.quantity > 0.0 && it.unitPrice >= 0.0 }
            .map { item ->
                val cleanQty = roundWeight(item.quantity.coerceAtLeast(0.001))
                val cleanPrice = roundMoney(item.unitPrice.coerceAtLeast(0.0))
                val cleanCost = roundMoney(item.costPrice.coerceAtLeast(0.0))
                item.copy(
                    nameUrdu = item.nameUrdu.trim().take(120),
                    nameEnglish = item.nameEnglish.trim().ifBlank { item.nameUrdu.trim() }.take(120),
                    unit = item.unit.trim().ifBlank { "pcs" }.take(24),
                    quantity = cleanQty,
                    unitPrice = cleanPrice,
                    costPrice = cleanCost,
                    lineTotal = roundMoney(cleanQty * cleanPrice)
                )
            }
        val subtotal = roundMoney(sanitizedItems.sumOf { it.lineTotal })
        val safeDiscount = roundMoney(discount.coerceAtLeast(0.0))
        val safeExtra = roundMoney(extraCharges.coerceAtLeast(0.0))
        val computedTotal = roundMoney((subtotal - safeDiscount + safeExtra).coerceAtLeast(0.0))
        val totalAmount = roundMoney(
            (finalTotalOverride?.coerceAtLeast(0.0) ?: computedTotal).coerceIn(0.0, 50_000_000.0)
        )
        val totalCost = roundMoney(sanitizedItems.sumOf { it.costPrice * it.quantity })
        val profitAmount = roundMoney(totalAmount - totalCost)

        val status = existingOrder.statusEnum()
        val paidAmount = when {
            status != OrderStatus.COMPLETED -> 0.0
            paymentMethod == PaymentMethod.CASH -> totalAmount
            paymentMethod == PaymentMethod.UDHAR -> 0.0
            else -> roundMoney(paidAmountInput.coerceIn(0.0, totalAmount))
        }
        val remainingUdhar = when {
            status != OrderStatus.COMPLETED -> 0.0
            paymentMethod == PaymentMethod.CASH -> 0.0
            paymentMethod == PaymentMethod.UDHAR -> totalAmount
            else -> roundMoney((totalAmount - paidAmount).coerceAtLeast(0.0))
        }
        val cleanNote = note.trim().take(400)

        return try {
            require(existingOrder.id.isNotBlank()) { "Invalid bill ID" }
            require(sanitizedItems.isNotEmpty() || totalAmount > 0.0) { "Bill must contain items or a valid total" }

            var preservedCreatedAtMs = existingOrder.createdAt?.toDate()?.time ?: now

            localDb.withTransaction {
                val dbOrder = dao.getOrderById(existingOrder.id)
                if (dbOrder != null) {
                    preservedCreatedAtMs = dbOrder.createdAtMs
                }
                val oldItems = if (dbOrder != null) {
                    OrderItemJsonSerializer.decode(dbOrder.itemsJson)
                } else {
                    existingOrder.items
                }

                if (status == OrderStatus.COMPLETED) {
                    val oldQtyByProduct = oldItems
                        .filter { it.productId.isNotBlank() }
                        .groupBy { it.productId }
                        .mapValues { (_, list) -> list.sumOf { it.quantity } }
                    val newQtyByProduct = sanitizedItems
                        .filter { it.productId.isNotBlank() }
                        .groupBy { it.productId }
                        .mapValues { (_, list) -> list.sumOf { it.quantity } }

                    val allProductIds = (oldQtyByProduct.keys + newQtyByProduct.keys).distinct()
                    for (prodId in allProductIds) {
                        val oldQty = oldQtyByProduct[prodId] ?: 0.0
                        val newQty = newQtyByProduct[prodId] ?: 0.0
                        val diff = roundWeight(newQty - oldQty)
                        if (kotlin.math.abs(diff) >= 0.0005) {
                            val prod = dao.getProductById(prodId) ?: continue
                            val updatedStock = roundWeight((prod.stockQty - diff).coerceAtLeast(0.0))
                            dao.updateProductStock(prodId, updatedStock, now)
                            dao.insertStockMovement(
                                StockMovementEntity(
                                    id = newId(),
                                    productId = prodId,
                                    productNameUrdu = prod.nameUrdu.take(120),
                                    productNameEnglish = prod.nameEnglish.take(120),
                                    movementType = StockMovementType.ADJUSTMENT.name,
                                    quantity = kotlin.math.abs(diff),
                                    unitCost = prod.costPrice,
                                    unitPrice = prod.sellingPrice,
                                    profitDelta = 0.0,
                                    note = "بل ایڈٹ #${existingOrder.billNumber} (${if (diff > 0) "اضافہ" else "واپسی"})".take(300),
                                    createdAtMs = now
                                )
                            )
                        }
                    }
                }

                dao.upsertOrder(
                    OrderEntity(
                        id = existingOrder.id,
                        billNumber = existingOrder.billNumber,
                        customerId = existingOrder.customerId,
                        customerName = existingOrder.customerName,
                        status = status.name,
                        paymentMethod = paymentMethod.name,
                        subtotal = subtotal,
                        discount = safeDiscount,
                        totalAmount = totalAmount,
                        paidAmount = paidAmount,
                        remainingUdhar = remainingUdhar,
                        totalCost = totalCost,
                        profitAmount = profitAmount,
                        itemsJson = OrderItemJsonSerializer.encode(sanitizedItems),
                        note = cleanNote,
                        createdAtMs = preservedCreatedAtMs,
                        updatedAtMs = now
                    )
                )

                if (status == OrderStatus.COMPLETED && existingOrder.customerId.isNotBlank()) {
                    val customer = dao.getCustomerById(existingOrder.customerId)
                    if (customer != null) {
                        val entries = dao.getLedgerEntriesByCustomerOnce(customer.id).toMutableList()
                        val linkedIdx = entries.indexOfFirst { it.orderId == existingOrder.id }
                        val itemSummary = sanitizedItems.take(3).joinToString("، ") {
                            "${it.nameUrdu} (${formatQtyBrief(it.quantity)})"
                        }
                        val updatedLedgerNote = buildString {
                            append("بل #${existingOrder.billNumber} (ترمیم شدہ)")
                            if (itemSummary.isNotBlank()) append(" — $itemSummary")
                            if (cleanNote.isNotBlank()) append(" | $cleanNote")
                        }.take(300)

                        if (remainingUdhar > 0.0) {
                            if (linkedIdx >= 0) {
                                entries[linkedIdx] = entries[linkedIdx].copy(
                                    entryType = LedgerEntryType.DEBIT.name,
                                    amount = remainingUdhar,
                                    note = updatedLedgerNote
                                )
                            } else {
                                entries.add(
                                    LedgerEntryEntity(
                                        id = newId(),
                                        customerId = customer.id,
                                        customerName = customer.name.take(100),
                                        entryType = LedgerEntryType.DEBIT.name,
                                        amount = remainingUdhar,
                                        balanceAfter = 0.0,
                                        orderId = existingOrder.id,
                                        note = updatedLedgerNote,
                                        createdAtMs = preservedCreatedAtMs
                                    )
                                )
                            }
                        } else if (linkedIdx >= 0) {
                            val removed = entries.removeAt(linkedIdx)
                            dao.deleteLedgerEntryById(removed.id)
                        }

                        var runningBalance = 0.0
                        val sorted = entries.sortedBy { it.createdAtMs }
                        val recomputed = sorted.map { item ->
                            val delta = if (item.entryType == LedgerEntryType.DEBIT.name) item.amount else -item.amount
                            runningBalance = roundMoney((runningBalance + delta).coerceIn(-10_000_000.0, 10_000_000.0))
                            item.copy(balanceAfter = runningBalance)
                        }
                        if (recomputed.isNotEmpty()) {
                            dao.upsertLedgerEntries(recomputed)
                        }
                        dao.updateCustomerBalance(customer.id, runningBalance, now)
                    }
                }
            }

            Result.success(
                existingOrder.copy(
                    status = status.name,
                    paymentMethod = paymentMethod.name,
                    subtotal = subtotal,
                    discount = safeDiscount,
                    totalAmount = totalAmount,
                    paidAmount = paidAmount,
                    remainingUdhar = remainingUdhar,
                    totalCost = totalCost,
                    profitAmount = profitAmount,
                    items = sanitizedItems,
                    note = cleanNote,
                    createdAt = preservedCreatedAtMs.toFirebaseTimestamp(),
                    updatedAt = now.toFirebaseTimestamp()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error updating existing order", e)
            Result.failure(e)
        }
    }

    // --- RATION CHARITY FUND (HBL Direct Transfer with Pending Owner Verification) ---

    suspend fun recordRationDonation(
        entryType: DonationEntryType,
        personName: String,
        phone: String,
        amount: Double,
        rationSummary: String,
        paymentRef: String,
        senderAccount: String = "",
        transactionId: String = "",
        receiptImagePath: String = ""
    ): Result<RationDonation> {
        val cleanName = personName.trim().take(100)
        val cleanPhone = phone.trim().take(30)
        val cleanSender = senderAccount.trim().take(100)
        val cleanTid = transactionId.trim().take(100)
        val cleanReceiptPath = receiptImagePath.trim().take(400)
        val safeAmount = amount.coerceIn(0.0, 10_000_000.0)

        if (safeAmount <= 0.0) {
            return Result.failure(IllegalArgumentException("Amount must be greater than zero"))
        }

        if (entryType == DonationEntryType.DONATION_IN) {
            if (cleanName.isBlank()) {
                return Result.failure(IllegalArgumentException("Donor full name is required"))
            }
            if (cleanPhone.isBlank()) {
                return Result.failure(IllegalArgumentException("Phone number is required"))
            }
            if (cleanSender.isBlank()) {
                return Result.failure(IllegalArgumentException("Sender account number / title is required"))
            }
            if (cleanTid.isBlank()) {
                return Result.failure(IllegalArgumentException("HBL Transaction ID (TID) is required"))
            }
        }

        val finalName = cleanName.ifBlank { "مستحق خاندان" }
        val cleanSummary = rationSummary.trim().take(300)
        val cleanRef = paymentRef.trim().ifBlank {
            if (entryType == DonationEntryType.DONATION_IN) "HBL TID: $cleanTid" else "Shop Counter"
        }.take(100)
        val initialStatus = if (entryType == DonationEntryType.DONATION_IN) {
            DonationStatus.PENDING
        } else {
            DonationStatus.VERIFIED
        }

        val id = newId()
        val now = System.currentTimeMillis()

        return try {
            dao.insertDonation(
                RationDonationEntity(
                    id = id,
                    entryType = entryType.name,
                    personName = finalName,
                    phone = cleanPhone,
                    amount = safeAmount,
                    rationSummary = cleanSummary,
                    paymentRef = cleanRef,
                    senderAccount = cleanSender,
                    transactionId = cleanTid,
                    receiptImagePath = cleanReceiptPath,
                    status = initialStatus.name,
                    createdAtMs = now
                )
            )
            Result.success(
                RationDonation(
                    id = id,
                    entryType = entryType.name,
                    personName = finalName,
                    phone = cleanPhone,
                    amount = safeAmount,
                    rationSummary = cleanSummary,
                    paymentRef = cleanRef,
                    senderAccount = cleanSender,
                    transactionId = cleanTid,
                    receiptImagePath = cleanReceiptPath,
                    status = initialStatus.name,
                    createdAt = now.toFirebaseTimestamp()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error recording ration donation", e)
            Result.failure(e)
        }
    }

    suspend fun updateDonationStatus(donationId: String, status: DonationStatus): Result<Unit> {
        return try {
            require(donationId.isNotBlank())
            dao.updateDonationStatus(donationId, status.name)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error updating donation status", e)
            Result.failure(e)
        }
    }

    // --- MARYAM NAWAZ RATION CARD (Unified with Stock Catalog) ---

    suspend fun saveRationCardItem(
        existingId: String?,
        nameUrdu: String,
        nameEnglish: String,
        unit: String,
        price: Double,
        sortOrder: Int
    ): Result<CatalogSaveOutcome> {
        val cleanUrdu = nameUrdu.trim().take(120)
        if (cleanUrdu.isBlank()) return Result.failure(IllegalArgumentException("Item name required"))
        val cleanEng = nameEnglish.trim().ifBlank { cleanUrdu }.take(120)
        val cleanUnit = unit.trim().ifBlank { "kg" }.take(30)
        val safePrice = price.coerceIn(0.0, 1_000_000.0)
        val rawId = existingId?.takeIf { it.isNotBlank() } ?: newId()
        val now = System.currentTimeMillis()

        return try {
            var outcome: CatalogSaveOutcome? = null
            localDb.withTransaction {
                val allProducts = dao.getAllProductsOnce()
                val directExisting = if (!existingId.isNullOrBlank()) allProducts.firstOrNull { it.id == rawId } else null
                val aliasProdId = if (directExisting == null && !existingId.isNullOrBlank()) {
                    RATION_TO_PRODUCT_ID_ALIAS[rawId]
                } else null
                val aliasExisting = aliasProdId?.let { target -> allProducts.firstOrNull { it.id == target } }
                val existingProduct = directExisting ?: aliasExisting
                val targetId = existingProduct?.id ?: rawId

                val duplicate = CatalogNameMatcher.findDuplicateProduct(
                    products = allProducts.map { it.toDomain() },
                    candidateUrdu = cleanUrdu,
                    candidateEnglish = cleanEng,
                    excludeId = targetId
                )?.let { dup -> allProducts.firstOrNull { it.id == dup.id } }

                if (duplicate != null) {
                    val incomingStock = existingProduct?.stockQty ?: 0.0
                    val mergedStock = roundWeight((duplicate.stockQty + incomingStock).coerceAtMost(1_000_000.0))
                    val mergedCost = when {
                        duplicate.costPrice > 0.0 -> duplicate.costPrice
                        else -> existingProduct?.costPrice ?: 0.0
                    }
                    val mergedSelling = if (safePrice > 0.0) safePrice else duplicate.sellingPrice
                    val mergedAuto = if (safePrice > 0.0) false else duplicate.autoPriceEnabled
                    val mergedUrdu = if (existingProduct == null && duplicate.stockQty <= 0.0 && duplicate.sellingPrice <= 0.0 && duplicate.costPrice <= 0.0) {
                        cleanUrdu.ifBlank { duplicate.nameUrdu }
                    } else {
                        duplicate.nameUrdu
                    }
                    val mergedEng = if (existingProduct == null && duplicate.stockQty <= 0.0 && duplicate.sellingPrice <= 0.0 && duplicate.costPrice <= 0.0) {
                        cleanEng.ifBlank { duplicate.nameEnglish }
                    } else {
                        duplicate.nameEnglish
                    }
                    dao.upsertProduct(
                        duplicate.copy(
                            nameUrdu = mergedUrdu,
                            nameEnglish = mergedEng,
                            unit = cleanUnit.ifBlank { duplicate.unit },
                            costPrice = mergedCost,
                            sellingPrice = mergedSelling,
                            autoPriceEnabled = mergedAuto,
                            stockQty = mergedStock,
                            barcode = duplicate.barcode.ifBlank { existingProduct?.barcode ?: "" },
                            updatedAtMs = now
                        )
                    )
                    if (existingProduct != null && existingProduct.id != duplicate.id) {
                        reassignProductReferencesInTransaction(mapOf(existingProduct.id to duplicate.id))
                        dao.deleteProductById(existingProduct.id)
                    }
                    dao.deleteRationCardItemById(rawId)
                    dao.deleteRationCardItemById(targetId)
                    dao.deleteRationCardItemById(duplicate.id)
                    PRODUCT_TO_RATION_ID_ALIASES[duplicate.id]?.forEach { dao.deleteRationCardItemById(it) }
                    outcome = CatalogSaveOutcome(
                        productId = duplicate.id,
                        mergedIntoExisting = true,
                        mergedNameUrdu = mergedUrdu,
                        mergedNameEnglish = mergedEng
                    )
                } else {
                    val categoryName = existingProduct?.category
                        ?: inferCategoryFromName(cleanUrdu, cleanEng).name

                    dao.upsertProduct(
                        ProductEntity(
                            id = targetId,
                            nameUrdu = cleanUrdu,
                            nameEnglish = cleanEng,
                            category = categoryName,
                            unit = cleanUnit,
                            costPrice = existingProduct?.costPrice ?: 0.0,
                            sellingPrice = safePrice,
                            marginPercent = existingProduct?.marginPercent ?: 8.0,
                            autoPriceEnabled = false,
                            stockQty = existingProduct?.stockQty ?: 0.0,
                            lowStockThreshold = existingProduct?.lowStockThreshold ?: 5.0,
                            barcode = existingProduct?.barcode ?: "",
                            createdAtMs = existingProduct?.createdAtMs ?: now,
                            updatedAtMs = now
                        )
                    )
                    dao.deleteRationCardItemById(rawId)
                    if (targetId != rawId) {
                        dao.deleteRationCardItemById(targetId)
                    }
                    outcome = CatalogSaveOutcome(
                        productId = targetId,
                        mergedIntoExisting = false,
                        mergedNameUrdu = cleanUrdu,
                        mergedNameEnglish = cleanEng
                    )
                }
            }
            Result.success(outcome!!)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error saving unified POS/Stock item", e)
            Result.failure(e)
        }
    }

    suspend fun deleteRationCardItem(itemId: String): Result<Unit> {
        return try {
            require(itemId.isNotBlank())
            localDb.withTransaction {
                dao.deleteRationCardItemById(itemId)
                dao.deleteProductById(itemId)
                RATION_TO_PRODUCT_ID_ALIAS[itemId]?.let { aliasId ->
                    dao.deleteProductById(aliasId)
                    dao.deleteRationCardItemById(aliasId)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting unified POS/Stock item", e)
            Result.failure(e)
        }
    }

    suspend fun createRationCardBill(
        cartItems: List<RationCartItem>,
        cardUid: String,
        cardNumber: String,
        beneficiaryName: String,
        cnic: String,
        phone: String,
        subsidyLimit: Double,
        feeDeduction: Double = MaryamRationCatalogData.DEFAULT_SERVICE_FEE_PKR,
        alreadyUsedThisMonth: Double,
        scannedViaNfc: Boolean,
        note: String,
        monthsCount: Int = 1,
        manualCashTopUpOverride: Double? = null
    ): Result<RationCardBill> {
        if (cartItems.isEmpty()) return Result.failure(IllegalArgumentException("Select at least one POS item"))

        val cleanName = beneficiaryName.trim().ifBlank { "POS کارڈ صارف" }.take(100)
        val cleanUid = cardUid.trim().take(100)
        val cleanCardNo = cardNumber.trim().take(60)
        val cleanCnic = cnic.trim().take(30)
        val cleanPhone = phone.trim().take(30)
        val safeMonths = monthsCount.coerceIn(1, 12)
        val monthSuffix = if (safeMonths > 1) "$safeMonths مہینے راشن" else ""
        val cleanNote = listOfNotNull(
            note.trim().takeIf { it.isNotBlank() },
            monthSuffix.takeIf { it.isNotBlank() && !note.contains("مہین") }
        ).joinToString(" | ").take(300)

        val monthKey = SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
        val billNo = "POS-" + SimpleDateFormat("MMdd-HHmmss", Locale.US).format(Date())

        val safeLimit = subsidyLimit.coerceIn(0.0, 1_000_000.0)
        val safeFee = feeDeduction.coerceIn(0.0, safeLimit)
        val perMonthNet = (safeLimit - safeFee).coerceAtLeast(0.0)
        val effectiveNetLimit = (perMonthNet * safeMonths).coerceAtLeast(0.0)
        val availableBeforeBill = (effectiveNetLimit - alreadyUsedThisMonth).coerceAtLeast(0.0)
        val totalAmount = roundMoney(cartItems.sumOf { it.lineTotal }).coerceIn(1.0, 10_000_000.0)

        val subsidyUsed = if (manualCashTopUpOverride != null) {
            roundMoney((totalAmount - manualCashTopUpOverride.coerceIn(0.0, totalAmount)).coerceAtLeast(0.0))
        } else {
            roundMoney(totalAmount.coerceAtMost(availableBeforeBill))
        }
        val cashTopUp = roundMoney((totalAmount - subsidyUsed).coerceAtLeast(0.0))
        val remainingSubsidy = roundMoney((availableBeforeBill - subsidyUsed).coerceAtLeast(0.0))

        val orderItems = cartItems.take(100).map {
            OrderItem(
                productId = it.item.id,
                nameUrdu = it.item.nameUrdu.take(120),
                nameEnglish = it.item.nameEnglish.take(120),
                unit = it.item.unit.take(30),
                quantity = it.quantity,
                unitPrice = it.effectivePrice,
                costPrice = it.effectivePrice,
                lineTotal = it.lineTotal
            )
        }

        val id = newId()
        val now = System.currentTimeMillis()
        return try {
            localDb.withTransaction {
                dao.insertRationCardBill(
                    RationCardBillEntity(
                        id = id,
                        billNumber = billNo,
                        cardUid = cleanUid,
                        cardNumber = cleanCardNo,
                        beneficiaryName = cleanName,
                        cnic = cleanCnic,
                        phone = cleanPhone,
                        monthKey = monthKey,
                        subsidyLimit = safeLimit,
                        feeDeduction = safeFee,
                        netSubsidyLimit = effectiveNetLimit,
                        totalAmount = totalAmount,
                        subsidyUsed = subsidyUsed,
                        cashTopUp = cashTopUp,
                        remainingSubsidy = remainingSubsidy,
                        itemsJson = OrderItemJsonSerializer.encode(orderItems),
                        scannedViaNfc = scannedViaNfc,
                        note = cleanNote,
                        createdAtMs = now
                    )
                )
                val allProducts = dao.getAllProductsOnce()
                for (ci in cartItems.take(100)) {
                    val matchedProd = findProductForOrderOrRationItem(
                        allProducts = allProducts,
                        itemId = ci.item.id,
                        nameUrdu = ci.item.nameUrdu,
                        nameEnglish = ci.item.nameEnglish
                    )
                    if (matchedProd != null) {
                        val deductedQty = roundWeight(ci.quantity.coerceAtLeast(0.001))
                        val currentStock = dao.getProductById(matchedProd.id)?.stockQty ?: matchedProd.stockQty
                        val updatedQty = roundWeight((currentStock - deductedQty).coerceAtLeast(0.0))
                        dao.updateProductStock(matchedProd.id, updatedQty, now)
                        dao.insertStockMovement(
                            StockMovementEntity(
                                id = newId(),
                                productId = matchedProd.id,
                                productNameUrdu = matchedProd.nameUrdu.take(120),
                                productNameEnglish = matchedProd.nameEnglish.take(120),
                                movementType = StockMovementType.SALE.name,
                                quantity = deductedQty,
                                unitCost = matchedProd.costPrice,
                                unitPrice = ci.effectivePrice,
                                profitDelta = roundMoney((ci.effectivePrice - matchedProd.costPrice) * ci.quantity),
                                note = "POS کارڈ #$billNo - $cleanName".take(300),
                                createdAtMs = now
                            )
                        )
                    }
                }
                dao.upsertDailyCashEntry(
                    DailyCashEntryEntity(
                        id = newId(),
                        entryType = DailyCashType.CASH_IN.name,
                        paymentSource = if (cashTopUp > 0.0 && subsidyUsed <= 0.0) DailyPaymentSource.CASH.name else DailyPaymentSource.ONLINE.name,
                        categoryOrTitle = "POS کارڈ بل #$billNo ($cleanName)".take(120),
                        amount = totalAmount,
                        referenceId = cleanCardNo.ifBlank { billNo }.take(100),
                        note = "کارڈ: ${subsidyUsed.toLong()} | فیس: ${safeFee.toLong()} | اضافی نقد: ${cashTopUp.toLong()}".take(300),
                        entryDateMs = now,
                        createdAtMs = now
                    )
                )
            }
            Result.success(
                RationCardBill(
                    id = id,
                    billNumber = billNo,
                    cardUid = cleanUid,
                    cardNumber = cleanCardNo,
                    beneficiaryName = cleanName,
                    cnic = cleanCnic,
                    phone = cleanPhone,
                    monthKey = monthKey,
                    subsidyLimit = safeLimit,
                    feeDeduction = safeFee,
                    netSubsidyLimit = effectiveNetLimit,
                    totalAmount = totalAmount,
                    subsidyUsed = subsidyUsed,
                    cashTopUp = cashTopUp,
                    remainingSubsidy = remainingSubsidy,
                    items = orderItems,
                    scannedViaNfc = scannedViaNfc,
                    note = cleanNote,
                    createdAt = now.toFirebaseTimestamp()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error creating POS card bill", e)
            Result.failure(e)
        }
    }

    suspend fun updateRationCardBill(
        existingBill: RationCardBill,
        newTotalAmount: Double,
        newSubsidyLimit: Double,
        newFeeDeduction: Double,
        newBeneficiaryName: String,
        newCardNumber: String,
        newNote: String,
        monthsCount: Int = 1,
        manualCashTopUpOverride: Double? = null
    ): Result<RationCardBill> {
        val now = System.currentTimeMillis()
        val cleanName = newBeneficiaryName.trim().ifBlank { existingBill.beneficiaryName }.take(100)
        val cleanCardNo = newCardNumber.trim().ifBlank { existingBill.cardNumber }.take(60)
        val safeMonths = monthsCount.coerceIn(1, 12)
        val safeTotal = roundMoney(newTotalAmount.coerceIn(0.0, 50_000_000.0))
        val safeLimit = roundMoney(newSubsidyLimit.coerceIn(0.0, 50_000_000.0))
        val safeFee = roundMoney(newFeeDeduction.coerceIn(0.0, safeLimit))
        val effectiveNetLimit = roundMoney(((safeLimit - safeFee).coerceAtLeast(0.0)) * safeMonths)

        val subsidyUsed = if (manualCashTopUpOverride != null) {
            roundMoney((safeTotal - manualCashTopUpOverride.coerceIn(0.0, safeTotal)).coerceAtLeast(0.0))
        } else {
            roundMoney(safeTotal.coerceAtMost(effectiveNetLimit))
        }
        val cashTopUp = roundMoney((safeTotal - subsidyUsed).coerceAtLeast(0.0))
        val remainingSubsidy = roundMoney((effectiveNetLimit - subsidyUsed).coerceAtLeast(0.0))

        val monthSuffix = if (safeMonths > 1) "$safeMonths مہینے راشن" else ""
        val cleanNote = listOfNotNull(
            newNote.trim().takeIf { it.isNotBlank() },
            monthSuffix.takeIf { it.isNotBlank() && !newNote.contains("مہین") }
        ).joinToString(" | ").take(300)

        return try {
            require(existingBill.id.isNotBlank()) { "Invalid ration bill ID" }
            val updatedEntity = RationCardBillEntity(
                id = existingBill.id,
                billNumber = existingBill.billNumber,
                cardUid = existingBill.cardUid,
                cardNumber = cleanCardNo,
                beneficiaryName = cleanName,
                cnic = existingBill.cnic,
                phone = existingBill.phone,
                monthKey = existingBill.monthKey,
                subsidyLimit = safeLimit,
                feeDeduction = safeFee,
                netSubsidyLimit = effectiveNetLimit,
                totalAmount = safeTotal,
                subsidyUsed = subsidyUsed,
                cashTopUp = cashTopUp,
                remainingSubsidy = remainingSubsidy,
                itemsJson = OrderItemJsonSerializer.encode(existingBill.items),
                scannedViaNfc = existingBill.scannedViaNfc,
                note = cleanNote,
                createdAtMs = existingBill.createdAt?.toDate()?.time ?: now
            )
            localDb.withTransaction {
                dao.insertRationCardBill(updatedEntity)
            }
            Result.success(updatedEntity.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error updating POS card bill", e)
            Result.failure(e)
        }
    }

    suspend fun updateRationCardBill(
        existingBill: RationCardBill,
        updatedItems: List<RationCartItem>,
        beneficiaryName: String,
        cardNumber: String,
        cnic: String,
        phone: String,
        subsidyLimit: Double,
        feeDeduction: Double,
        note: String,
        monthsCount: Int = 1,
        manualCashTopUpOverride: Double? = null
    ): Result<RationCardBill> {
        if (updatedItems.isEmpty()) {
            return Result.failure(IllegalArgumentException("Select at least one POS item"))
        }
        val now = System.currentTimeMillis()
        val cleanName = beneficiaryName.trim().ifBlank { existingBill.beneficiaryName }.take(100)
        val cleanCardNo = cardNumber.trim().take(60)
        val cleanCnic = cnic.trim().take(30)
        val cleanPhone = phone.trim().take(30)
        val safeMonths = monthsCount.coerceIn(1, 12)
        val safeLimit = roundMoney(subsidyLimit.coerceIn(0.0, 50_000_000.0))
        val safeFee = roundMoney(feeDeduction.coerceIn(0.0, safeLimit))
        val effectiveNetLimit = roundMoney(((safeLimit - safeFee).coerceAtLeast(0.0)) * safeMonths)
        val totalAmount = roundMoney(updatedItems.sumOf { it.lineTotal }).coerceIn(1.0, 50_000_000.0)

        val subsidyUsed = if (manualCashTopUpOverride != null) {
            roundMoney((totalAmount - manualCashTopUpOverride.coerceIn(0.0, totalAmount)).coerceAtLeast(0.0))
        } else {
            roundMoney(totalAmount.coerceAtMost(effectiveNetLimit))
        }
        val cashTopUp = roundMoney((totalAmount - subsidyUsed).coerceAtLeast(0.0))
        val remainingSubsidy = roundMoney((effectiveNetLimit - subsidyUsed).coerceAtLeast(0.0))

        val monthSuffix = if (safeMonths > 1) "$safeMonths مہینے راشن" else ""
        val cleanNote = listOfNotNull(
            note.trim().takeIf { it.isNotBlank() },
            monthSuffix.takeIf { it.isNotBlank() && !note.contains("مہین") }
        ).joinToString(" | ").take(300)

        val orderItems = updatedItems.take(100).map {
            OrderItem(
                productId = it.item.id,
                nameUrdu = it.item.nameUrdu.take(120),
                nameEnglish = it.item.nameEnglish.take(120),
                unit = it.item.unit.take(30),
                quantity = it.quantity,
                unitPrice = it.effectivePrice,
                costPrice = it.effectivePrice,
                lineTotal = it.lineTotal
            )
        }

        return try {
            require(existingBill.id.isNotBlank()) { "Invalid ration bill ID" }
            val updatedEntity = RationCardBillEntity(
                id = existingBill.id,
                billNumber = existingBill.billNumber,
                cardUid = existingBill.cardUid,
                cardNumber = cleanCardNo,
                beneficiaryName = cleanName,
                cnic = cleanCnic,
                phone = cleanPhone,
                monthKey = existingBill.monthKey,
                subsidyLimit = safeLimit,
                feeDeduction = safeFee,
                netSubsidyLimit = effectiveNetLimit,
                totalAmount = totalAmount,
                subsidyUsed = subsidyUsed,
                cashTopUp = cashTopUp,
                remainingSubsidy = remainingSubsidy,
                itemsJson = OrderItemJsonSerializer.encode(orderItems),
                scannedViaNfc = existingBill.scannedViaNfc,
                note = cleanNote,
                createdAtMs = existingBill.createdAt?.toDate()?.time ?: now
            )

            localDb.withTransaction {
                val allProducts = dao.getAllProductsOnce()
                val updatedStocks = mutableMapOf<String, Double>()
                for (oldItem in existingBill.items) {
                    val matchedProd = findProductForOrderOrRationItem(
                        allProducts = allProducts,
                        itemId = oldItem.productId,
                        nameUrdu = oldItem.nameUrdu,
                        nameEnglish = oldItem.nameEnglish
                    )
                    if (matchedProd != null) {
                        val current = updatedStocks[matchedProd.id] ?: matchedProd.stockQty
                        updatedStocks[matchedProd.id] = roundWeight((current + oldItem.quantity).coerceAtLeast(0.0))
                    }
                }
                for (ci in updatedItems.take(100)) {
                    val matchedProd = findProductForOrderOrRationItem(
                        allProducts = allProducts,
                        itemId = ci.item.id,
                        nameUrdu = ci.item.nameUrdu,
                        nameEnglish = ci.item.nameEnglish
                    )
                    if (matchedProd != null) {
                        val current = updatedStocks[matchedProd.id] ?: matchedProd.stockQty
                        updatedStocks[matchedProd.id] = roundWeight((current - ci.quantity).coerceAtLeast(0.0))
                    }
                }
                updatedStocks.forEach { (prodId, newQty) ->
                    dao.updateProductStock(prodId, newQty, now)
                }
                dao.insertRationCardBill(updatedEntity)
            }
            Result.success(updatedEntity.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error updating POS card bill items", e)
            Result.failure(e)
        }
    }

    suspend fun deleteRationCardBill(billId: String): Result<Unit> {
        return try {
            require(billId.isNotBlank())
            dao.deleteRationCardBillById(billId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting POS card bill", e)
            Result.failure(e)
        }
    }

    // --- DAILY CASH IN / OUT LEDGER ---

    suspend fun saveDailyCashEntry(
        existingId: String?,
        entryType: DailyCashType,
        paymentSource: DailyPaymentSource,
        categoryOrTitle: String,
        amount: Double,
        referenceId: String,
        note: String,
        entryDateMs: Long
    ): Result<DailyCashEntry> {
        val safeAmount = amount.coerceIn(0.0, 100_000_000.0)
        if (safeAmount <= 0.0) return Result.failure(IllegalArgumentException("Amount must be greater than zero"))
        val cleanTitle = categoryOrTitle.trim().ifBlank {
            if (entryType == DailyCashType.CASH_IN) "آج کی مکمل سیل / Daily Sale" else "خریداری / اخراجات"
        }.take(120)
        val cleanRef = referenceId.trim().take(100)
        val cleanNote = note.trim().take(300)
        val id = existingId?.takeIf { it.isNotBlank() } ?: newId()
        val now = System.currentTimeMillis()
        val finalDateMs = if (entryDateMs > 0L) entryDateMs else now

        return try {
            val entity = DailyCashEntryEntity(
                id = id,
                entryType = entryType.name,
                paymentSource = paymentSource.name,
                categoryOrTitle = cleanTitle,
                amount = safeAmount,
                referenceId = cleanRef,
                note = cleanNote,
                entryDateMs = finalDateMs,
                createdAtMs = now
            )
            dao.upsertDailyCashEntry(entity)
            Result.success(entity.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error saving daily cash entry", e)
            Result.failure(e)
        }
    }

    suspend fun deleteDailyCashEntry(entryId: String): Result<Unit> {
        return try {
            require(entryId.isNotBlank())
            dao.deleteDailyCashEntryById(entryId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting daily cash entry", e)
            Result.failure(e)
        }
    }

    // --- WHOLESALERS / SUPPLIERS IN / OUT LEDGER ---

    suspend fun saveWholesaler(
        existingId: String?,
        name: String,
        phone: String,
        cityOrMarket: String,
        notes: String
    ): Result<String> {
        val cleanName = name.trim().take(120)
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Wholesaler name is required"))
        val id = existingId?.takeIf { it.isNotBlank() } ?: newId()
        val now = System.currentTimeMillis()

        return try {
            val existing = if (!existingId.isNullOrBlank()) dao.getWholesalerById(id) else null
            dao.upsertWholesaler(
                WholesalerEntity(
                    id = id,
                    name = cleanName,
                    phone = phone.trim().take(30),
                    cityOrMarket = cityOrMarket.trim().take(120),
                    notes = notes.trim().take(300),
                    totalPurchased = existing?.totalPurchased ?: 0.0,
                    totalPaid = existing?.totalPaid ?: 0.0,
                    payableBalance = existing?.payableBalance ?: 0.0,
                    createdAtMs = existing?.createdAtMs ?: now,
                    updatedAtMs = now
                )
            )
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error saving wholesaler", e)
            Result.failure(e)
        }
    }

    suspend fun deleteWholesaler(wholesalerId: String): Result<Unit> {
        return try {
            require(wholesalerId.isNotBlank())
            localDb.withTransaction {
                dao.deleteWholesalerEntriesByWholesalerId(wholesalerId)
                dao.deleteWholesalerById(wholesalerId)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting wholesaler", e)
            Result.failure(e)
        }
    }

    suspend fun recordWholesalerEntry(
        wholesaler: Wholesaler,
        entryType: WholesalerEntryType,
        amount: Double,
        invoiceNumber: String,
        description: String,
        paymentSource: DailyPaymentSource,
        referenceId: String,
        entryDateMs: Long
    ): Result<WholesalerLedgerEntry> {
        val safeAmount = amount.coerceIn(0.0, 100_000_000.0)
        if (safeAmount <= 0.0) return Result.failure(IllegalArgumentException("Amount must be greater than zero"))
        if (wholesaler.id.isBlank()) return Result.failure(IllegalArgumentException("Invalid wholesaler"))

        val entryId = newId()
        val now = System.currentTimeMillis()
        val finalDateMs = if (entryDateMs > 0L) entryDateMs else now

        return try {
            var savedEntry: WholesalerLedgerEntry? = null
            localDb.withTransaction {
                val existingList = dao.getWholesalerEntriesByWholesalerOnce(wholesaler.id)
                val newEntity = WholesalerLedgerEntryEntity(
                    id = entryId,
                    wholesalerId = wholesaler.id,
                    wholesalerName = wholesaler.name.take(120),
                    entryType = entryType.name,
                    invoiceNumber = invoiceNumber.trim().take(60),
                    description = description.trim().take(300),
                    paymentSource = paymentSource.name,
                    referenceId = referenceId.trim().take(100),
                    amount = safeAmount,
                    balanceAfter = 0.0,
                    entryDateMs = finalDateMs,
                    createdAtMs = now
                )
                val combined = (existingList + newEntity).sortedWith(
                    compareBy<WholesalerLedgerEntryEntity> { it.entryDateMs }.thenBy { it.createdAtMs }
                )
                var runningPurchased = 0.0
                var runningPaid = 0.0
                var runningBalance = 0.0
                val recalculated = combined.map { item ->
                    if (item.entryType == WholesalerEntryType.STOCK_IN.name) {
                        runningPurchased += item.amount
                        runningBalance += item.amount
                    } else {
                        runningPaid += item.amount
                        runningBalance -= item.amount
                    }
                    item.copy(balanceAfter = runningBalance)
                }
                dao.upsertWholesalerEntries(recalculated)
                dao.updateWholesalerTotals(
                    id = wholesaler.id,
                    totalPurchased = runningPurchased,
                    totalPaid = runningPaid,
                    payableBalance = runningBalance,
                    updatedAtMs = now
                )
                if (entryType == WholesalerEntryType.PAYMENT_OUT) {
                    dao.upsertDailyCashEntry(
                        DailyCashEntryEntity(
                            id = newId(),
                            entryType = DailyCashType.CASH_OUT.name,
                            paymentSource = paymentSource.name,
                            categoryOrTitle = "ہول سیلر ادائیگی (${wholesaler.name})".take(120),
                            amount = safeAmount,
                            referenceId = referenceId.trim().take(100),
                            note = description.trim().ifBlank { "Supplier Payment Out" }.take(300),
                            entryDateMs = finalDateMs,
                            createdAtMs = now
                        )
                    )
                }
                savedEntry = recalculated.first { it.id == entryId }.toDomain()
            }
            Result.success(savedEntry!!)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error recording wholesaler entry", e)
            Result.failure(e)
        }
    }

    suspend fun updateWholesalerEntry(
        entry: WholesalerLedgerEntry,
        newType: WholesalerEntryType,
        newAmount: Double,
        newInvoiceNumber: String,
        newDescription: String,
        newPaymentSource: DailyPaymentSource,
        newReferenceId: String
    ): Result<Unit> {
        val safeAmount = newAmount.coerceIn(0.0, 100_000_000.0)
        if (safeAmount <= 0.0) return Result.failure(IllegalArgumentException("Amount must be greater than zero"))
        val now = System.currentTimeMillis()
        return try {
            require(entry.id.isNotBlank() && entry.wholesalerId.isNotBlank())
            localDb.withTransaction {
                val all = dao.getWholesalerEntriesByWholesalerOnce(entry.wholesalerId)
                var runningPurchased = 0.0
                var runningPaid = 0.0
                var runningBalance = 0.0
                val recalculated = all.map { item ->
                    val edited = if (item.id == entry.id) {
                        item.copy(
                            entryType = newType.name,
                            amount = safeAmount,
                            invoiceNumber = newInvoiceNumber.trim().take(60),
                            description = newDescription.trim().take(300),
                            paymentSource = newPaymentSource.name,
                            referenceId = newReferenceId.trim().take(100)
                        )
                    } else {
                        item
                    }
                    if (edited.entryType == WholesalerEntryType.STOCK_IN.name) {
                        runningPurchased += edited.amount
                        runningBalance += edited.amount
                    } else {
                        runningPaid += edited.amount
                        runningBalance -= edited.amount
                    }
                    edited.copy(balanceAfter = runningBalance)
                }
                if (recalculated.isNotEmpty()) {
                    dao.upsertWholesalerEntries(recalculated)
                }
                dao.updateWholesalerTotals(
                    id = entry.wholesalerId,
                    totalPurchased = runningPurchased,
                    totalPaid = runningPaid,
                    payableBalance = runningBalance,
                    updatedAtMs = now
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error updating wholesaler entry", e)
            Result.failure(e)
        }
    }

    suspend fun deleteWholesalerEntry(entry: WholesalerLedgerEntry): Result<Unit> {
        return try {
            require(entry.id.isNotBlank() && entry.wholesalerId.isNotBlank())
            val now = System.currentTimeMillis()
            localDb.withTransaction {
                dao.deleteWholesalerEntryById(entry.id)
                val remaining = dao.getWholesalerEntriesByWholesalerOnce(entry.wholesalerId)
                var runningPurchased = 0.0
                var runningPaid = 0.0
                var runningBalance = 0.0
                val recalculated = remaining.map { item ->
                    if (item.entryType == WholesalerEntryType.STOCK_IN.name) {
                        runningPurchased += item.amount
                        runningBalance += item.amount
                    } else {
                        runningPaid += item.amount
                        runningBalance -= item.amount
                    }
                    item.copy(balanceAfter = runningBalance)
                }
                if (recalculated.isNotEmpty()) {
                    dao.upsertWholesalerEntries(recalculated)
                }
                dao.updateWholesalerTotals(
                    id = entry.wholesalerId,
                    totalPurchased = runningPurchased,
                    totalPaid = runningPaid,
                    payableBalance = runningBalance,
                    updatedAtMs = now
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting wholesaler entry", e)
            Result.failure(e)
        }
    }

    suspend fun importCustomerLedgerBatch(
        targetCustomerId: String?,
        singlePartyName: String,
        singlePartyPhone: String,
        rows: List<ImportedLedgerRow>
    ): Result<Int> {
        val validRows = rows.filter { it.selected && it.amount > 0.0 }
        if (validRows.isEmpty()) {
            return Result.failure(IllegalArgumentException("No selected ledger entries to import"))
        }
        val now = System.currentTimeMillis()
        return try {
            localDb.withTransaction {
                val existingCustomers = dao.getAllCustomersOnce().toMutableList()
                val grouped = mutableMapOf<String, MutableList<ImportedLedgerRow>>()

                suspend fun resolveCustomer(preferredId: String?, partyLabel: String): CustomerEntity {
                    if (!preferredId.isNullOrBlank()) {
                        existingCustomers.firstOrNull { it.id == preferredId }?.let { return it }
                    }
                    val cleanName = partyLabel.trim().ifBlank { singlePartyName.trim() }
                        .ifBlank { "درآمد شدہ کسٹمر" }
                        .take(100)
                    existingCustomers.firstOrNull {
                        it.name.trim().equals(cleanName, ignoreCase = true)
                    }?.let { return it }

                    val created = CustomerEntity(
                        id = newId(),
                        name = cleanName,
                        phone = singlePartyPhone.trim().take(30),
                        address = "",
                        balance = 0.0,
                        createdAtMs = now,
                        updatedAtMs = now
                    )
                    dao.upsertCustomer(created)
                    existingCustomers.add(created)
                    return created
                }

                for (row in validRows) {
                    val cust = resolveCustomer(
                        preferredId = targetCustomerId,
                        partyLabel = if (!targetCustomerId.isNullOrBlank()) "" else row.partyName
                    )
                    grouped.getOrPut(cust.id) { mutableListOf() }.add(row)
                }

                for ((custId, custRows) in grouped) {
                    val cust = existingCustomers.first { it.id == custId }
                    val newEntities = custRows.map { row ->
                        val noteText = buildString {
                            if (row.invoiceOrRef.isNotBlank()) append("#${row.invoiceOrRef} ")
                            append(row.note.ifBlank { "PDF/File Import (${row.dateIso})" })
                        }.trim().take(300)
                        LedgerEntryEntity(
                            id = newId(),
                            customerId = cust.id,
                            customerName = cust.name.take(100),
                            entryType = if (row.isDebitOrPurchase) LedgerEntryType.DEBIT.name else LedgerEntryType.CREDIT.name,
                            amount = row.amount.coerceIn(0.01, 100_000_000.0),
                            balanceAfter = 0.0,
                            orderId = row.invoiceOrRef.take(60),
                            note = noteText,
                            createdAtMs = if (row.timestampMs > 0L) row.timestampMs else now
                        )
                    }
                    val existing = dao.getLedgerEntriesByCustomerOnce(custId)
                    val sorted = (existing + newEntities).sortedWith(
                        compareBy<LedgerEntryEntity> { it.createdAtMs }.thenBy { it.id }
                    )
                    var running = 0.0
                    val recalculated = sorted.map { item ->
                        running = if (item.entryType == LedgerEntryType.DEBIT.name) {
                            (running + item.amount).coerceIn(-100_000_000.0, 100_000_000.0)
                        } else {
                            (running - item.amount).coerceIn(-100_000_000.0, 100_000_000.0)
                        }
                        item.copy(balanceAfter = running)
                    }
                    dao.upsertLedgerEntries(recalculated)
                    dao.updateCustomerBalance(custId, running, now)
                }
            }
            Result.success(validRows.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error importing customer ledger batch", e)
            Result.failure(e)
        }
    }

    suspend fun importWholesalerLedgerBatch(
        targetWholesalerId: String?,
        singlePartyName: String,
        singlePartyPhone: String,
        singlePartyCity: String,
        rows: List<ImportedLedgerRow>
    ): Result<Int> {
        val validRows = rows.filter { it.selected && it.amount > 0.0 }
        if (validRows.isEmpty()) {
            return Result.failure(IllegalArgumentException("No selected wholesaler entries to import"))
        }
        val now = System.currentTimeMillis()
        return try {
            localDb.withTransaction {
                val existingWs = dao.getAllWholesalersOnce().toMutableList()
                val grouped = mutableMapOf<String, MutableList<ImportedLedgerRow>>()

                suspend fun resolveWholesaler(preferredId: String?, partyLabel: String): WholesalerEntity {
                    if (!preferredId.isNullOrBlank()) {
                        existingWs.firstOrNull { it.id == preferredId }?.let { return it }
                    }
                    val cleanName = partyLabel.trim().ifBlank { singlePartyName.trim() }
                        .ifBlank { "درآمد شدہ ہول سیلر" }
                        .take(120)
                    existingWs.firstOrNull {
                        it.name.trim().equals(cleanName, ignoreCase = true)
                    }?.let { return it }

                    val created = WholesalerEntity(
                        id = newId(),
                        name = cleanName,
                        phone = singlePartyPhone.trim().take(30),
                        cityOrMarket = singlePartyCity.trim().take(120),
                        notes = "PDF/File Import",
                        totalPurchased = 0.0,
                        totalPaid = 0.0,
                        payableBalance = 0.0,
                        createdAtMs = now,
                        updatedAtMs = now
                    )
                    dao.upsertWholesaler(created)
                    existingWs.add(created)
                    return created
                }

                for (row in validRows) {
                    val ws = resolveWholesaler(
                        preferredId = targetWholesalerId,
                        partyLabel = if (!targetWholesalerId.isNullOrBlank()) "" else row.partyName
                    )
                    grouped.getOrPut(ws.id) { mutableListOf() }.add(row)
                }

                for ((wsId, wsRows) in grouped) {
                    val ws = existingWs.first { it.id == wsId }
                    val newEntities = wsRows.map { row ->
                        val dateMs = if (row.timestampMs > 0L) row.timestampMs else now
                        WholesalerLedgerEntryEntity(
                            id = newId(),
                            wholesalerId = ws.id,
                            wholesalerName = ws.name.take(120),
                            entryType = if (row.isDebitOrPurchase) WholesalerEntryType.STOCK_IN.name else WholesalerEntryType.PAYMENT_OUT.name,
                            invoiceNumber = row.invoiceOrRef.take(60),
                            description = row.note.ifBlank { "PDF/File Import (${row.dateIso})" }.take(300),
                            paymentSource = DailyPaymentSource.CASH.name,
                            referenceId = row.invoiceOrRef.take(100),
                            amount = row.amount.coerceIn(0.01, 100_000_000.0),
                            balanceAfter = 0.0,
                            entryDateMs = dateMs,
                            createdAtMs = now
                        )
                    }
                    val existing = dao.getWholesalerEntriesByWholesalerOnce(wsId)
                    val sorted = (existing + newEntities).sortedWith(
                        compareBy<WholesalerLedgerEntryEntity> { it.entryDateMs }.thenBy { it.createdAtMs }
                    )
                    var runningPurchased = 0.0
                    var runningPaid = 0.0
                    var runningBalance = 0.0
                    val recalculated = sorted.map { item ->
                        if (item.entryType == WholesalerEntryType.STOCK_IN.name) {
                            runningPurchased += item.amount
                            runningBalance += item.amount
                        } else {
                            runningPaid += item.amount
                            runningBalance -= item.amount
                        }
                        item.copy(balanceAfter = runningBalance)
                    }
                    dao.upsertWholesalerEntries(recalculated)
                    dao.updateWholesalerTotals(
                        id = wsId,
                        totalPurchased = runningPurchased,
                        totalPaid = runningPaid,
                        payableBalance = runningBalance,
                        updatedAtMs = now
                    )
                }
            }
            Result.success(validRows.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error importing wholesaler ledger batch", e)
            Result.failure(e)
        }
    }

    // --- OPTIONAL GOOGLE CLOUD BACKUP & RESTORE ---

    fun isCloudConnected(): Boolean = cloudBackupService.isGoogleSignedIn()

    suspend fun backupLocalToCloud(): Result<Int> = cloudBackupService.backupLocalToCloud(localDb)

    suspend fun restoreCloudToLocal(): Result<Int> {
        val result = cloudBackupService.restoreCloudToLocal(localDb)
        if (result.isSuccess) {
            seedMaryamRationItemsIfEmpty(seedDefaultItemsIfNeeded = false)
            deduplicateUnifiedCatalogWithReport()
        }
        return result
    }

    private fun findProductForOrderOrRationItem(
        allProducts: List<ProductEntity>,
        itemId: String,
        nameUrdu: String,
        nameEnglish: String
    ): ProductEntity? {
        if (itemId.isNotBlank()) {
            allProducts.firstOrNull { it.id == itemId }?.let { return it }
            RATION_TO_PRODUCT_ID_ALIAS[itemId]?.let { alias ->
                allProducts.firstOrNull { it.id == alias }?.let { return it }
            }
        }
        val baseUrdu = nameUrdu.substringBefore("(").trim()
        return allProducts.firstOrNull { p ->
            (nameUrdu.isNotBlank() && p.nameUrdu.equals(nameUrdu, ignoreCase = true)) ||
                (nameEnglish.isNotBlank() && p.nameEnglish.equals(nameEnglish, ignoreCase = true)) ||
                (baseUrdu.length >= 2 && p.nameUrdu.contains(baseUrdu, ignoreCase = true))
        }
    }

    private fun formatQtyBrief(qty: Double): String {
        val rounded = roundWeight(qty)
        return if (kotlin.math.abs(rounded - rounded.toLong()) < 0.0005) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.3f", rounded).trimEnd('0').trimEnd('.')
        }
    }

    companion object {
        private const val TAG = "ShopRepository"

        val RATION_TO_PRODUCT_ID_ALIAS: Map<String, String> = mapOf(
            "mn_atta_10kg" to "prod_atta_10kg",
            "mn_atta_20kg" to "prod_atta_20kg",
            "mn_sugar_1kg" to "prod_sugar",
            "mn_daal_chana" to "prod_daal_chana",
            "mn_daal_masoor" to "prod_daal_masoor_washed",
            "mn_daal_moong" to "prod_daal_moong_washed",
            "mn_daal_mash" to "prod_daal_mash_washed",
            "mn_rice_basmati" to "prod_basmati_super",
            "mn_besan_1kg" to "prod_besan",
            "mn_salt_800g" to "prod_salt",
            "mn_red_chili" to "prod_red_chilli",
            "mn_turmeric" to "prod_turmeric"
        )

        val PRODUCT_TO_RATION_ID_ALIASES: Map<String, List<String>> =
            RATION_TO_PRODUCT_ID_ALIAS.entries.groupBy({ it.value }, { it.key })

        fun inferCategoryFromName(nameUrdu: String, nameEnglish: String): ProductCategory {
            val combined = "$nameUrdu $nameEnglish".lowercase(Locale.US)
            return when {
                combined.contains("آٹا") || combined.contains("چاول") || combined.contains("atta") ||
                    combined.contains("flour") || combined.contains("rice") || combined.contains("maida") ||
                    combined.contains("suji") -> ProductCategory.FLOUR_RICE
                combined.contains("گھی") || combined.contains("تیل") || combined.contains("آئل") ||
                    combined.contains("ghee") || combined.contains("oil") -> ProductCategory.GHEE_OIL
                combined.contains("چینی") || combined.contains("دال") || combined.contains("بیسن") ||
                    combined.contains("چنا") || combined.contains("sugar") || combined.contains("daal") ||
                    combined.contains("besan") || combined.contains("chana") || combined.contains("gur") -> ProductCategory.SUGAR_PULSES
                combined.contains("چائے") || combined.contains("پتی") || combined.contains("دودھ") ||
                    combined.contains("tea") || combined.contains("milk") || combined.contains("egg") ||
                    combined.contains("انڈ") -> ProductCategory.TEA_DAIRY
                combined.contains("نمک") || combined.contains("مرچ") || combined.contains("ہلدی") ||
                    combined.contains("مصالح") || combined.contains("salt") || combined.contains("chili") ||
                    combined.contains("chilli") || combined.contains("turmeric") || combined.contains("masala") -> ProductCategory.SPICES
                combined.contains("صابن") || combined.contains("سرف") || combined.contains("پیمپر") ||
                    combined.contains("soap") || combined.contains("surf") || combined.contains("diaper") -> ProductCategory.SOAP_CLEANING
                combined.contains("بوتل") || combined.contains("جوس") || combined.contains("بسکٹ") ||
                    combined.contains("لیز") || combined.contains("چپس") || combined.contains("juice") ||
                    combined.contains("biscuit") || combined.contains("pepsi") || combined.contains("coke") -> ProductCategory.DRINKS_SNACKS
                else -> ProductCategory.OTHER
            }
        }
    }
}
