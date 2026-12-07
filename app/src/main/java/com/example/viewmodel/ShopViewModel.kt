package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ImportedAccountKind
import com.example.ai.ImportedLedgerRow
import com.example.ai.LedgerDocumentParser
import com.example.ai.LedgerImportUiState
import com.example.data.BusinessType
import com.example.data.CartItem
import com.example.data.CatalogNameMatcher
import com.example.data.Customer
import com.example.data.DailyCashEntry
import com.example.data.DailyCashType
import com.example.data.DailyPaymentSource
import com.example.data.DonationEntryType
import com.example.data.DonationStatus
import com.example.data.DraftBillStorage
import com.example.data.DuplicateCatalogItemException
import com.example.data.LedgerEntry
import com.example.data.LedgerEntryType
import com.example.data.MaryamRationCatalogData
import com.example.data.Order
import com.example.data.OrderItem
import com.example.data.OrderStatus
import com.example.data.PaymentMethod
import com.example.data.Product
import com.example.data.ProductCategory
import com.example.data.RationBillDraft
import com.example.data.RationCardBill
import com.example.data.RationCardItem
import com.example.data.RationCartItem
import com.example.data.RationDonation
import com.example.data.RegularBillDraft
import com.example.data.ShopPreferences
import com.example.data.ShopRepository
import com.example.data.ShopSettings
import com.example.data.StockDuplicateSummary
import com.example.data.StockMovement
import com.example.data.StockMovementType
import com.example.data.UiState
import com.example.data.Wholesaler
import com.example.data.WholesalerEntryType
import com.example.data.WholesalerLedgerEntry
import com.example.i18n.AppLanguage
import com.example.i18n.formatLtrCode
import com.example.i18n.pick
import com.example.services.BluetoothPrinterManager
import com.example.services.NetworkMonitor
import com.example.services.PairedBluetoothPrinter
import com.example.services.ScannedNfcCard
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

data class ShopAnalytics(
    val todaySales: Double = 0.0,
    val todayProfit: Double = 0.0,
    val totalSalesAllTime: Double = 0.0,
    val totalProfitAllTime: Double = 0.0,
    val totalUdharReceivable: Double = 0.0,
    val totalInventoryValue: Double = 0.0,
    val lowStockCount: Int = 0,
    val pendingOrderCount: Int = 0,
    val dailySalesLast7Days: List<Pair<String, Double>> = emptyList()
)

class ShopViewModel(
    private val repository: ShopRepository,
    private val preferences: ShopPreferences,
    private val networkMonitor: NetworkMonitor,
    private val bluetoothPrinterManager: BluetoothPrinterManager,
    private val draftStorage: DraftBillStorage? = null
) : ViewModel() {

    private companion object {
        const val TAG = "ShopViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }

    val settings: StateFlow<ShopSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ShopSettings())

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnlineFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), networkMonitor.isCurrentlyOnline())

    val productsState: StateFlow<UiState<List<Product>>> =
        repository.observeProducts().toUiState("products")

    val customersState: StateFlow<UiState<List<Customer>>> =
        repository.observeCustomers().toUiState("customers")

    val ordersState: StateFlow<UiState<List<Order>>> =
        repository.observeOrders().toUiState("orders")

    val ledgerState: StateFlow<UiState<List<LedgerEntry>>> =
        repository.observeLedgerEntries().toUiState("ledgerEntries")

    val stockMovementsState: StateFlow<UiState<List<StockMovement>>> =
        repository.observeStockMovements().toUiState("stockMovements")

    val donationsState: StateFlow<UiState<List<RationDonation>>> =
        repository.observeDonations().toUiState("donations")

    private val rationSortOrderById: Map<String, Int> = buildMap {
        MaryamRationCatalogData.defaultItems.forEach { seed ->
            put(seed.docId, seed.sortOrder)
            ShopRepository.RATION_TO_PRODUCT_ID_ALIAS[seed.docId]?.let { prodId ->
                put(prodId, seed.sortOrder)
            }
        }
    }

    val rationItemsState: StateFlow<UiState<List<RationCardItem>>> =
        combine(
            repository.observeProducts(),
            repository.observeRationCardItems()
        ) { products, legacyRationItems ->
            buildUnifiedRationItems(products, legacyRationItems)
        }
            .flowOn(Dispatchers.Default)
            .toUiState("rationItems")

    val rationCardBillsState: StateFlow<UiState<List<RationCardBill>>> =
        repository.observeRationCardBills().toUiState("rationCardBills")

    val dailyCashEntriesState: StateFlow<UiState<List<DailyCashEntry>>> =
        repository.observeDailyCashEntries().toUiState("dailyCashEntries")

    val wholesalersState: StateFlow<UiState<List<Wholesaler>>> =
        repository.observeWholesalers().toUiState("wholesalers")

    val wholesalerEntriesState: StateFlow<UiState<List<WholesalerLedgerEntry>>> =
        repository.observeWholesalerEntries().toUiState("wholesalerEntries")

    private val _ledgerImportState = MutableStateFlow<LedgerImportUiState>(LedgerImportUiState.Idle)
    val ledgerImportState: StateFlow<LedgerImportUiState> = _ledgerImportState.asStateFlow()

    val analytics: StateFlow<ShopAnalytics> = combine(
        productsState,
        customersState,
        ordersState
    ) { prodState, custState, ordState ->
        val products = (prodState as? UiState.Success)?.data ?: emptyList()
        val customers = (custState as? UiState.Success)?.data ?: emptyList()
        val orders = (ordState as? UiState.Success)?.data ?: emptyList()
        computeAnalytics(products, customers, orders)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ShopAnalytics())

    val usedInStockOrPosIds: StateFlow<Set<String>> = combine(
        stockMovementsState,
        ordersState,
        rationCardBillsState
    ) { movState, ordState, billState ->
        val movements = (movState as? UiState.Success)?.data ?: emptyList()
        val orders = (ordState as? UiState.Success)?.data ?: emptyList()
        val bills = (billState as? UiState.Success)?.data ?: emptyList()
        buildSet {
            movements.forEach { if (it.productId.isNotBlank()) add(it.productId) }
            orders.forEach { ord ->
                ord.items.forEach { if (it.productId.isNotBlank()) add(it.productId) }
            }
            bills.forEach { bill ->
                bill.items.forEach { item ->
                    if (item.productId.isNotBlank()) {
                        add(item.productId)
                        ShopRepository.RATION_TO_PRODUCT_ID_ALIAS[item.productId]?.let { add(it) }
                    }
                }
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptySet())

    val stockDuplicateSummary: StateFlow<StockDuplicateSummary> = combine(
        productsState,
        usedInStockOrPosIds
    ) { prodState, usedIds ->
        val products = (prodState as? UiState.Success)?.data ?: emptyList()
        CatalogNameMatcher.computeStockDuplicateSummary(products, usedIds)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), StockDuplicateSummary())

    private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    private val initialRegularDraft = draftStorage?.loadRegularDraft() ?: RegularBillDraft()
    private var pendingRestoredCustomerId: String? = initialRegularDraft.selectedCustomerId

    private val _cartItems = MutableStateFlow<List<CartItem>>(initialRegularDraft.cartItems)
    val cartItems: StateFlow<List<CartItem>> = _cartItems.asStateFlow()

    private val _selectedCustomer = MutableStateFlow<Customer?>(null)
    val selectedCustomer: StateFlow<Customer?> = _selectedCustomer.asStateFlow()

    private val _manualCustomerName = MutableStateFlow(initialRegularDraft.manualCustomerName)
    val manualCustomerName: StateFlow<String> = _manualCustomerName.asStateFlow()

    private val _manualCustomerPhone = MutableStateFlow(initialRegularDraft.manualCustomerPhone)
    val manualCustomerPhone: StateFlow<String> = _manualCustomerPhone.asStateFlow()

    private val _rationDraft = MutableStateFlow(draftStorage?.loadRationDraft() ?: RationBillDraft())
    val rationDraft: StateFlow<RationBillDraft> = _rationDraft.asStateFlow()

    private val _activeReceiptOrder = MutableStateFlow<Order?>(null)
    val activeReceiptOrder: StateFlow<Order?> = _activeReceiptOrder.asStateFlow()

    private val _activePaymentReceipt = MutableStateFlow<LedgerEntry?>(null)
    val activePaymentReceipt: StateFlow<LedgerEntry?> = _activePaymentReceipt.asStateFlow()

    private val _activeRationCardReceipt = MutableStateFlow<RationCardBill?>(null)
    val activeRationCardReceipt: StateFlow<RationCardBill?> = _activeRationCardReceipt.asStateFlow()

    private val _scannedNfcCard = MutableStateFlow<ScannedNfcCard?>(null)
    val scannedNfcCard: StateFlow<ScannedNfcCard?> = _scannedNfcCard.asStateFlow()

    private val _pendingPosScannedCardNumber = MutableStateFlow<String?>(null)
    val pendingPosScannedCardNumber: StateFlow<String?> = _pendingPosScannedCardNumber.asStateFlow()

    private val _pairedPrinters = MutableStateFlow<List<PairedBluetoothPrinter>>(emptyList())
    val pairedPrinters: StateFlow<List<PairedBluetoothPrinter>> = _pairedPrinters.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            delay(150)
            val alreadyMigrated = runCatching {
                preferences.settingsFlow.first().unifiedCatalogMigrated
            }.getOrDefault(false)
            val hasZeroProducts = repository.countProductsOnce() == 0
            val seedDefaults = !alreadyMigrated || hasZeroProducts
            repository.seedGujratCatalogIfEmpty(seedMissingDefaults = seedDefaults)
            repository.seedMaryamRationItemsIfEmpty(seedDefaultItemsIfNeeded = seedDefaults)
            val mergeReport = repository.deduplicateUnifiedCatalogWithReport().getOrNull()
            if (mergeReport != null) {
                if (mergeReport.idRemap.isNotEmpty()) {
                    remapDraftProductIds(mergeReport.idRemap)
                }
                if (mergeReport.mergedCount > 0) {
                    showMessage(
                        "${mergeReport.mergedCount} ڈپلیکیٹ آئٹمز خودکار ایک آئٹم میں مرج ہو گئے",
                        "Auto-merged ${mergeReport.mergedCount} duplicate items"
                    )
                }
            }
            if (!alreadyMigrated) {
                runCatching { preferences.markUnifiedCatalogMigrated() }
            }
        }
        viewModelScope.launch {
            customersState.collect { state ->
                val targetId = pendingRestoredCustomerId ?: return@collect
                if (state is UiState.Success) {
                    val matched = state.data.firstOrNull { it.id == targetId }
                    if (matched != null && _selectedCustomer.value == null) {
                        _selectedCustomer.value = matched
                        if (_manualCustomerName.value.isBlank()) _manualCustomerName.value = matched.name
                        if (_manualCustomerPhone.value.isBlank()) _manualCustomerPhone.value = matched.phone
                    }
                    pendingRestoredCustomerId = null
                }
            }
        }
    }

    private fun persistRegularDraftNow() {
        val draft = RegularBillDraft(
            cartItems = _cartItems.value,
            selectedCustomerId = _selectedCustomer.value?.id ?: pendingRestoredCustomerId,
            manualCustomerName = _manualCustomerName.value,
            manualCustomerPhone = _manualCustomerPhone.value,
            updatedAtMs = System.currentTimeMillis()
        )
        if (draft.hasActiveWork()) {
            draftStorage?.saveRegularDraft(draft)
        } else {
            draftStorage?.clearRegularDraft()
        }
    }

    private fun remapDraftProductIds(idRemap: Map<String, String>) {
        if (idRemap.isEmpty()) return
        if (_cartItems.value.any { it.product.id in idRemap }) {
            _cartItems.update { current ->
                val mergedById = linkedMapOf<String, CartItem>()
                for (ci in current) {
                    val targetId = idRemap[ci.product.id] ?: ci.product.id
                    val normalized = if (targetId != ci.product.id) {
                        ci.copy(product = ci.product.copy(id = targetId))
                    } else {
                        ci
                    }
                    val existing = mergedById[targetId]
                    mergedById[targetId] = if (existing == null) {
                        normalized
                    } else {
                        existing.copy(quantity = existing.quantity + normalized.quantity)
                    }
                }
                mergedById.values.toList()
            }
            persistRegularDraftNow()
        }
        if (_rationDraft.value.cartItems.any { it.item.id in idRemap }) {
            updateRationDraft { current ->
                val mergedById = linkedMapOf<String, RationCartItem>()
                for (ci in current.cartItems) {
                    val targetId = idRemap[ci.item.id] ?: ci.item.id
                    val normalized = if (targetId != ci.item.id) {
                        ci.copy(item = ci.item.copy(id = targetId))
                    } else {
                        ci
                    }
                    val existing = mergedById[targetId]
                    mergedById[targetId] = if (existing == null) {
                        normalized
                    } else {
                        existing.copy(quantity = existing.quantity + normalized.quantity)
                    }
                }
                current.copy(cartItems = mergedById.values.toList())
            }
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun postMessage(message: String) {
        _statusBanner.value = message
    }

    private fun showMessage(urdu: String, english: String) {
        _statusBanner.value = settings.value.language.pick(urdu, english)
    }

    fun toggleLanguage() {
        viewModelScope.launch {
            val next = if (settings.value.language == AppLanguage.URDU) AppLanguage.ENGLISH else AppLanguage.URDU
            preferences.setLanguage(next)
        }
    }

    fun updateDefaultMargin(margin: Double) {
        viewModelScope.launch {
            preferences.setDefaultMargin(margin)
            showMessage("منافع کی شرح محفوظ ہو گئی", "Default profit margin saved")
        }
    }

    fun updateShopPhone(phone: String) {
        viewModelScope.launch {
            preferences.setShopPhone(phone)
            showMessage("دکان کا فون نمبر محفوظ ہو گیا", "Shop phone number saved")
        }
    }

    fun updateHblBankDetails(
        accountTitle: String,
        accountNumber: String,
        iban: String,
        branchName: String,
        bankName: String = settings.value.bankName
    ) {
        viewModelScope.launch {
            preferences.setHblBankDetails(accountTitle, accountNumber, iban, branchName, bankName)
            showMessage("بینک اکاؤنٹ اور RAAST QR تفصیلات محفوظ ہو گئیں", "Bank account & RAAST QR settings saved")
        }
    }

    fun saveStoreProfile(
        storeNameUrdu: String,
        storeNameEnglish: String,
        addressUrdu: String,
        addressEnglish: String,
        phone: String,
        bankName: String,
        accountTitle: String,
        accountNumber: String,
        iban: String,
        branchName: String
    ) {
        viewModelScope.launch {
            preferences.saveStoreProfile(
                storeNameUrdu = storeNameUrdu,
                storeNameEnglish = storeNameEnglish,
                addressUrdu = addressUrdu,
                addressEnglish = addressEnglish,
                phone = phone,
                bankName = bankName,
                accountTitle = accountTitle,
                accountNumber = accountNumber,
                iban = iban,
                branchName = branchName,
                markSetupCompleted = true
            )
            showMessage("دکان کا پروفائل اور بینک سیٹ اپ محفوظ ہو گیا!", "Store profile & bank setup saved!")
        }
    }

    fun updateDefaultPosFee(fee: Double) {
        viewModelScope.launch {
            preferences.setDefaultPosFee(fee)
            showMessage("ڈیفالٹ POS سروس فیس محفوظ ہو گئی (Rs. ${fee.toLong()})", "Default POS fee saved (Rs. ${fee.toLong()})")
        }
    }

    fun updateShopGpsLocation(
        latitude: Double,
        longitude: Double,
        detectedAddress: String?
    ) {
        viewModelScope.launch {
            preferences.setShopLocation(
                latitude = latitude,
                longitude = longitude,
                addressUrdu = detectedAddress,
                addressEnglish = detectedAddress
            )
            showMessage(
                "دکان کی GPS لوکیشن اور پتہ محفوظ ہو گیا!",
                "Shop GPS location & address saved!"
            )
        }
    }

    fun selectCustomerForBill(customer: Customer?) {
        pendingRestoredCustomerId = null
        _selectedCustomer.value = customer
        if (customer != null) {
            _manualCustomerName.value = customer.name
            _manualCustomerPhone.value = customer.phone
        }
        persistRegularDraftNow()
    }

    fun updateManualCustomerName(name: String) {
        _manualCustomerName.value = name
        if (_selectedCustomer.value?.name != name) {
            pendingRestoredCustomerId = null
            _selectedCustomer.value = null
        }
        persistRegularDraftNow()
    }

    fun updateManualCustomerPhone(phone: String) {
        _manualCustomerPhone.value = phone
        persistRegularDraftNow()
    }

    fun addProductToCart(product: Product, qtyDelta: Double = 1.0) {
        if (qtyDelta <= 0.0) return
        _cartItems.update { current ->
            val idx = current.indexOfFirst { it.product.id == product.id }
            if (idx >= 0) {
                val updated = current.toMutableList()
                val existing = updated[idx]
                updated[idx] = existing.copy(quantity = (existing.quantity + qtyDelta).coerceAtLeast(0.001))
                updated
            } else {
                current + CartItem(product = product, quantity = qtyDelta.coerceAtLeast(0.001))
            }
        }
        persistRegularDraftNow()
    }

    fun addProductByRupeeAmount(product: Product, amountPkr: Double, replaceExisting: Boolean = false) {
        if (amountPkr <= 0.0 || product.sellingPrice <= 0.0) return
        val exactWeight = (amountPkr / product.sellingPrice).coerceAtLeast(0.001)
        if (replaceExisting) {
            setCartItemQuantity(product.id, exactWeight)
        } else {
            addProductToCart(product, exactWeight)
        }
    }

    fun setCartItemQuantity(productId: String, newQty: Double) {
        _cartItems.update { current ->
            if (newQty <= 0.0005) {
                current.filterNot { it.product.id == productId }
            } else {
                val exists = current.any { it.product.id == productId }
                if (exists) {
                    current.map { if (it.product.id == productId) it.copy(quantity = newQty) else it }
                } else {
                    val product = (productsState.value as? UiState.Success)?.data
                        ?.firstOrNull { it.id == productId }
                    if (product != null) {
                        current + CartItem(product = product, quantity = newQty)
                    } else {
                        current
                    }
                }
            }
        }
        persistRegularDraftNow()
    }

    fun setCartItemCustomPrice(productId: String, customPrice: Double) {
        _cartItems.update { current ->
            current.map {
                if (it.product.id == productId) it.copy(customUnitPrice = customPrice.coerceAtLeast(0.0)) else it
            }
        }
        persistRegularDraftNow()
    }

    fun clearCart() {
        pendingRestoredCustomerId = null
        _cartItems.value = emptyList()
        _selectedCustomer.value = null
        _manualCustomerName.value = ""
        _manualCustomerPhone.value = ""
        draftStorage?.clearRegularDraft()
    }

    fun addProductByBarcode(barcode: String): Boolean {
        val products = (productsState.value as? UiState.Success)?.data ?: return false
        val matched = products.firstOrNull {
            it.barcode.equals(barcode.trim(), ignoreCase = true)
        }
        return if (matched != null) {
            addProductToCart(matched, 1.0)
            showMessage(
                "${matched.nameUrdu} بل میں شامل ہو گیا",
                "Added ${matched.nameEnglish} to bill"
            )
            true
        } else {
            showMessage(
                "بارکوڈ ($barcode) کسی آئٹم سے میچ نہیں ہوا",
                "No item matched barcode: $barcode"
            )
            false
        }
    }

    fun checkoutCart(
        paymentMethod: PaymentMethod,
        discount: Double,
        paidAmount: Double,
        saveAsPendingOrder: Boolean,
        note: String
    ) {
        val items = _cartItems.value
        if (items.isEmpty()) {
            showMessage("بل میں کم از کم ایک آئٹم شامل کریں", "Add at least one item to the bill")
            return
        }

        val (unpackedPhone, cleanNote) = if (note.startsWith("\u001FCP:")) {
            val endIdx = note.indexOf('\u001F', startIndex = 4)
            if (endIdx > 4) {
                val phonePart = note.substring(4, endIdx).trim()
                val restNote = note.substring(endIdx + 1)
                phonePart to restNote
            } else {
                "" to note
            }
        } else {
            "" to note
        }
        val effectivePhone = unpackedPhone.ifBlank { _manualCustomerPhone.value.trim() }

        val cleanManualName = _manualCustomerName.value.trim()
        val isWalkInPlaceholder = cleanManualName.isBlank() ||
            cleanManualName.equals("نقد کسٹمر", ignoreCase = true) ||
            cleanManualName.equals("Walk-in Customer", ignoreCase = true)
        val subtotal = items.sumOf { it.lineTotal }
        val grandTotal = (subtotal - discount.coerceIn(0.0, subtotal)).coerceAtLeast(0.0)
        val estimatedUdhar = when {
            saveAsPendingOrder -> 0.0
            paymentMethod == PaymentMethod.UDHAR -> grandTotal
            paymentMethod == PaymentMethod.PARTIAL -> (grandTotal - paidAmount.coerceIn(0.0, grandTotal)).coerceAtLeast(0.0)
            else -> 0.0
        }
        val isCreditMode = !saveAsPendingOrder &&
            (paymentMethod == PaymentMethod.UDHAR || paymentMethod == PaymentMethod.PARTIAL) &&
            estimatedUdhar > 0.0
        if (isCreditMode && _selectedCustomer.value == null && isWalkInPlaceholder) {
            showMessage(
                "ادھار بل کے لیے کسٹمر منتخب کریں یا نیا کسٹمر نام درج کریں",
                "Select a customer or type a new customer name for credit billing"
            )
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createOrderOrBill(
                cartItems = items,
                customer = _selectedCustomer.value,
                customerNameInput = cleanManualName,
                customerPhoneInput = effectivePhone,
                paymentMethod = paymentMethod,
                discount = discount,
                paidAmountInput = paidAmount,
                saveAsPendingOrder = saveAsPendingOrder,
                note = cleanNote
            )
            _isBusy.value = false
            result.onSuccess { createdOrder ->
                clearCart()
                _activeReceiptOrder.value = createdOrder
                if (saveAsPendingOrder) {
                    showMessage("آرڈر محفوظ ہو گیا (#${createdOrder.billNumber})", "Order saved (#${createdOrder.billNumber})")
                } else if (createdOrder.remainingUdhar > 0.0) {
                    showMessage(
                        "بل بن گیا اور ادھار کھاتہ میں خودکار درج ہو گیا (#${createdOrder.billNumber})",
                        "Bill saved & credit auto-posted to Khata (#${createdOrder.billNumber})"
                    )
                } else {
                    showMessage("بل بن گیا اور خودکار رسید تیار ہے", "Bill completed & receipt generated")
                }
            }.onFailure { err ->
                showMessage("بل محفوظ نہ ہو سکا: ${err.localizedMessage}", "Failed to save bill: ${err.localizedMessage}")
            }
        }
    }

    fun completePendingOrder(order: Order, paymentMethod: PaymentMethod) {
        val products = (productsState.value as? UiState.Success)?.data ?: emptyList()
        val customers = (customersState.value as? UiState.Success)?.data ?: emptyList()
        val customer = customers.firstOrNull { it.id == order.customerId }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.completePendingOrder(order, products, customer, paymentMethod)
            _isBusy.value = false
            result.onSuccess { completed ->
                _activeReceiptOrder.value = completed
                showMessage("آرڈر مکمل ہو گیا اور رسید تیار ہے", "Order completed & receipt generated")
            }.onFailure { err ->
                showMessage("آرڈر مکمل نہ ہو سکا: ${err.localizedMessage}", "Failed: ${err.localizedMessage}")
            }
        }
    }

    fun cancelPendingOrder(orderId: String) {
        viewModelScope.launch {
            repository.cancelPendingOrder(orderId).onSuccess {
                showMessage("آرڈر منسوخ کر دیا گیا", "Order cancelled")
            }
        }
    }

    fun deleteOrder(orderId: String) {
        viewModelScope.launch {
            repository.deleteOrder(orderId).onSuccess {
                showMessage("بل ریکارڈ ڈیلیٹ ہو گیا", "Bill record deleted")
            }
        }
    }

    fun updateExistingOrder(
        existingOrder: Order,
        updatedItems: List<OrderItem>,
        discount: Double,
        extraCharges: Double,
        finalTotalOverride: Double?,
        paymentMethod: PaymentMethod,
        paidAmountInput: Double,
        note: String,
        onUpdated: (Order) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateExistingOrder(
                existingOrder = existingOrder,
                updatedItems = updatedItems,
                discount = discount,
                extraCharges = extraCharges,
                finalTotalOverride = finalTotalOverride,
                paymentMethod = paymentMethod,
                paidAmountInput = paidAmountInput,
                note = note
            )
            _isBusy.value = false
            result.onSuccess { updatedOrder ->
                _activeReceiptOrder.value = updatedOrder
                onUpdated(updatedOrder)
                showMessage(
                    "بل #${updatedOrder.billNumber} اپڈیٹ ہو گیا اور کھاتہ بیلنس خودکار درست ہو گیا!",
                    "Bill #${updatedOrder.billNumber} updated & Khata balance recalculated!"
                )
            }.onFailure { err ->
                showMessage(
                    "بل اپڈیٹ نہ ہو سکا: ${err.localizedMessage}",
                    "Bill update failed: ${err.localizedMessage}"
                )
            }
        }
    }

    fun openReceipt(order: Order) {
        _activeReceiptOrder.value = order
    }

    fun dismissReceipt() {
        _activeReceiptOrder.value = null
    }

    fun openPaymentReceipt(entry: LedgerEntry) {
        _activePaymentReceipt.value = entry
    }

    fun dismissPaymentReceipt() {
        _activePaymentReceipt.value = null
    }

    fun saveProduct(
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
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveProduct(
                existingId, nameUrdu, nameEnglish, category, unit,
                costPrice, sellingPrice, marginPercent, autoPriceEnabled,
                stockQty, lowStockThreshold, barcode
            )
            _isBusy.value = false
            result.onSuccess { outcome ->
                if (outcome.mergedIntoExisting) {
                    showMessage(
                        "آئٹم «${outcome.mergedNameUrdu}» میں خودکار مرج ہو گیا (اسٹاک و ریٹ محفوظ)",
                        "Auto-merged into existing item \"${outcome.mergedNameEnglish}\""
                    )
                } else {
                    showMessage(
                        "آئٹم اسٹاک اور POS دونوں میں محفوظ ہو گیا",
                        "Item saved & synced to Stock and POS"
                    )
                }
            }.onFailure { err ->
                if (err is DuplicateCatalogItemException) {
                    _statusBanner.value = err.localizedMessageFor(settings.value.language)
                } else {
                    showMessage("آئٹم محفوظ نہ ہو سکا: ${err.localizedMessage}", "Save failed: ${err.localizedMessage}")
                }
            }
        }
    }

    fun deleteProduct(productId: String) {
        viewModelScope.launch {
            repository.deleteProduct(productId).onSuccess {
                showMessage("آئٹم اسٹاک اور POS سے حذف کر دیا گیا", "Item deleted from Stock & POS")
            }.onFailure { err ->
                showMessage("آئٹم حذف نہ ہو سکا: ${err.localizedMessage}", "Delete failed: ${err.localizedMessage}")
            }
        }
    }

    fun cleanEmptyDuplicates() {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deduplicateUnifiedCatalogWithReport()
            _isBusy.value = false
            result.onSuccess { report ->
                if (report.idRemap.isNotEmpty()) {
                    remapDraftProductIds(report.idRemap)
                }
                val count = report.mergedCount
                if (count > 0) {
                    showMessage(
                        "$count ڈپلیکیٹ آئٹمز محفوظ طریقے سے ایک آئٹم میں مرج ہو گئے",
                        "Safely merged $count duplicate items"
                    )
                } else {
                    showMessage(
                        "کوئی ڈپلیکیٹ آئٹم موجود نہیں ملا",
                        "No duplicate items found"
                    )
                }
            }.onFailure { err ->
                showMessage(
                    "ڈپلیکیٹس مرج نہ ہو سکے: ${err.localizedMessage}",
                    "Merge failed: ${err.localizedMessage}"
                )
            }
        }
    }

    fun reloadDefaultCatalog() {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.reloadDefaultKiryanaCatalog()
            _isBusy.value = false
            result.onSuccess { count ->
                showMessage(
                    if (count > 0) "$count کریانہ آئٹمز اسٹاک میں لوڈ ہو گئے"
                    else "تمام کریانہ آئٹمز پہلے سے موجود ہیں",
                    if (count > 0) "Loaded $count Kiryana items into Stock"
                    else "Kiryana catalog is already up to date"
                )
            }.onFailure { err ->
                showMessage(
                    "اسٹاک لوڈ نہ ہو سکا: ${err.localizedMessage}",
                    "Could not load catalog: ${err.localizedMessage}"
                )
            }
        }
    }

    fun switchBusinessType(
        businessType: BusinessType,
        clearExistingProducts: Boolean = true
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.applyBusinessCatalog(
                businessType = businessType,
                clearExistingProducts = clearExistingProducts
            )
            _isBusy.value = false
            result.onSuccess { count ->
                showMessage(
                    "${businessType.titleUrdu} کی $count اشیاء لوڈ ہو گئیں",
                    "Loaded $count items for ${businessType.titleEnglish}"
                )
            }.onFailure { err ->
                showMessage(
                    "کاروبار تبدیل نہ ہو سکا: ${err.localizedMessage}",
                    "Failed to switch business: ${err.localizedMessage}"
                )
            }
        }
    }

    fun syncGujratMarketRates() {
        val products = (productsState.value as? UiState.Success)?.data ?: emptyList()
        val currentSettings = settings.value
        val deviceLocale = Locale.getDefault()
        val countryCode = deviceLocale.country.ifBlank { "PK" }

        val addressEn = currentSettings.shopAddressEnglish.trim()
        val addressUr = currentSettings.shopAddressUrdu.trim()
        val combinedHint = "$addressEn $addressUr"

        val displayRegionUr = when {
            addressUr.isNotBlank() -> addressUr
            addressEn.isNotBlank() -> addressEn
            countryCode.equals("PK", ignoreCase = true) -> "مقامی پاکستان منڈی"
            else -> deviceLocale.getDisplayCountry(Locale.ENGLISH).ifBlank { countryCode }
        }
        val displayRegionEn = when {
            addressEn.isNotBlank() -> addressEn
            addressUr.isNotBlank() -> addressUr
            countryCode.equals("PK", ignoreCase = true) -> "Local Pakistan Market"
            else -> deviceLocale.getDisplayCountry(Locale.ENGLISH).ifBlank { countryCode }
        }

        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.applyGujratMarketRates(
                products = products,
                fallbackMarginPercent = currentSettings.defaultMarginPercent,
                locationHint = combinedHint,
                countryCode = countryCode
            )
            _isBusy.value = false
            result.onSuccess { count ->
                preferences.setLastRateSyncTime(System.currentTimeMillis())
                showMessage(
                    "$displayRegionUr کی مقامی مارکیٹ کے مطابق $count اشیاء کی قیمتیں اپڈیٹ ہو گئیں",
                    "Auto-updated $count item prices for $displayRegionEn market"
                )
            }.onFailure { err ->
                showMessage(
                    "قیمتیں اپڈیٹ نہ ہو سکیں: ${err.localizedMessage}",
                    "Update failed: ${err.localizedMessage}"
                )
            }
        }
    }

    fun recordStockMovement(
        product: Product,
        type: StockMovementType,
        quantity: Double,
        newUnitCost: Double,
        note: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.recordStockMovement(product, type, quantity, newUnitCost, note)
            _isBusy.value = false
            result.onSuccess {
                showMessage("اسٹاک ریکارڈ اپڈیٹ ہو گیا", "Stock movement recorded")
            }.onFailure { err ->
                showMessage("اسٹاک اپڈیٹ نہ ہو سکا: ${err.localizedMessage}", "Stock update failed: ${err.localizedMessage}")
            }
        }
    }

    fun addCustomer(name: String, phone: String, address: String, openingUdhar: Double) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addCustomer(name, phone, address, openingUdhar)
            _isBusy.value = false
            result.onSuccess {
                showMessage("نیا کسٹمر کھاتہ شامل ہو گیا", "Customer added to Udhar Khata")
            }.onFailure { err ->
                showMessage("کسٹمر محفوظ نہ ہو سکا: ${err.localizedMessage}", "Failed: ${err.localizedMessage}")
            }
        }
    }

    fun recordCustomerTransaction(
        customer: Customer,
        entryType: LedgerEntryType,
        amount: Double,
        note: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.recordLedgerTransaction(customer, entryType, amount, note)
            _isBusy.value = false
            result.onSuccess { entry ->
                _activePaymentReceipt.value = entry
                val msgUr = if (entryType == LedgerEntryType.CREDIT) "وصولی درج ہو گئی" else "ادھار درج ہو گیا"
                val msgEn = if (entryType == LedgerEntryType.CREDIT) "Payment received" else "Udhar recorded"
                showMessage(msgUr, msgEn)
            }.onFailure { err ->
                showMessage("اندراج نہ ہو سکا: ${err.localizedMessage}", "Failed: ${err.localizedMessage}")
            }
        }
    }

    fun updateCustomerTransaction(
        entry: LedgerEntry,
        newType: LedgerEntryType,
        newAmount: Double,
        newNote: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateLedgerTransaction(entry, newType, newAmount, newNote)
            _isBusy.value = false
            result.onSuccess {
                showMessage("کھاتہ انٹری اپڈیٹ ہو گئی اور بیلنس تازہ ہو گیا", "Ledger entry updated & balance recalculated")
            }.onFailure { err ->
                showMessage("اپڈیٹ نہ ہو سکا: ${err.localizedMessage}", "Update failed: ${err.localizedMessage}")
            }
        }
    }

    fun deleteCustomerTransaction(entry: LedgerEntry) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteLedgerTransaction(entry)
            _isBusy.value = false
            result.onSuccess {
                showMessage("انٹری ڈیلیٹ ہو گئی اور بقایا بیلنس اپڈیٹ ہو گیا", "Entry deleted & remaining balance recalculated")
            }.onFailure { err ->
                showMessage("ڈیلیٹ نہ ہو سکا: ${err.localizedMessage}", "Delete failed: ${err.localizedMessage}")
            }
        }
    }

    fun deleteCustomer(customerId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteCustomer(customerId)
            _isBusy.value = false
            result.onSuccess {
                showMessage("کسٹمر کھاتہ مستقل طور پر ڈیلیٹ ہو گیا", "Customer account permanently deleted")
            }.onFailure { err ->
                showMessage("کھاتہ ڈیلیٹ نہ ہو سکا: ${err.localizedMessage}", "Failed to delete customer: ${err.localizedMessage}")
            }
        }
    }

    fun recordRationDonation(
        entryType: DonationEntryType,
        personName: String,
        phone: String,
        amount: Double,
        rationSummary: String,
        paymentRef: String,
        senderAccount: String = "",
        transactionId: String = "",
        receiptImagePath: String = ""
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.recordRationDonation(
                entryType = entryType,
                personName = personName,
                phone = phone,
                amount = amount,
                rationSummary = rationSummary,
                paymentRef = paymentRef,
                senderAccount = senderAccount,
                transactionId = transactionId,
                receiptImagePath = receiptImagePath
            )
            _isBusy.value = false
            result.onSuccess {
                if (entryType == DonationEntryType.DONATION_IN) {
                    showMessage(
                        "عطیہ «تصدیق باقی (PENDING)» کے طور پر محفوظ ہو گیا۔ HBL میں رقم چیک کر کے تصدیق کریں۔",
                        "Donation submitted as PENDING. Verify in HBL to add to the official fund."
                    )
                } else {
                    showMessage("مستحق خاندان کو راشن کی تقسیم درج ہو گئی", "Ration distribution recorded")
                }
            }.onFailure { err ->
                showMessage("اندراج نہ ہو سکا: ${err.localizedMessage}", "Failed: ${err.localizedMessage}")
            }
        }
    }

    fun updateDonationStatus(donationId: String, newStatus: DonationStatus) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateDonationStatus(donationId, newStatus)
            _isBusy.value = false
            result.onSuccess {
                when (newStatus) {
                    DonationStatus.VERIFIED -> showMessage(
                        "عطیہ تصدیق ہو گیا اور HBL راشن فنڈ میں شامل کر دیا گیا۔ جزاک اللہ خیراً!",
                        "Donation VERIFIED and added to official HBL Charity Fund!"
                    )
                    DonationStatus.REJECTED -> showMessage(
                        "عطیہ مسترد کر دیا گیا (فنڈ میں شامل نہیں کیا گیا)",
                        "Donation marked as REJECTED (not added to fund)"
                    )
                    DonationStatus.PENDING -> showMessage("اسٹیٹس اپڈیٹ ہو گیا", "Status updated")
                }
            }.onFailure { err ->
                showMessage("اسٹیٹس تبدیل نہ ہو سکا: ${err.localizedMessage}", "Update failed: ${err.localizedMessage}")
            }
        }
    }

    fun updateRationDraft(transform: (RationBillDraft) -> RationBillDraft) {
        var nextState = _rationDraft.value
        _rationDraft.update { current ->
            nextState = transform(current).copy(updatedAtMs = System.currentTimeMillis())
            nextState
        }
        draftStorage?.saveRationDraft(nextState)
    }

    fun openRationBillingPage() {
        updateRationDraft {
            it.copy(
                posModeName = "MARYAM_RATION",
                activeTabName = "BILL",
                isBillingPageOpen = true
            )
        }
    }

    fun closeRationBillingPage() {
        updateRationDraft { it.copy(isBillingPageOpen = false) }
    }

    fun addOrIncrementRationCart(item: RationCardItem, delta: Double = 1.0) {
        updateRationDraft { current ->
            val list = current.cartItems
            val existingIdx = list.indexOfFirst { it.item.id == item.id }
            val updated = if (existingIdx >= 0) {
                val mut = list.toMutableList()
                val cur = mut[existingIdx]
                val nextQty = cur.quantity + delta
                if (nextQty <= 0.0005) mut.removeAt(existingIdx)
                else mut[existingIdx] = cur.copy(quantity = nextQty)
                mut
            } else if (delta > 0.0005) {
                list + RationCartItem(item = item, quantity = delta)
            } else {
                list
            }
            current.copy(cartItems = updated)
        }
    }

    fun setRationCartItemQuantity(item: RationCardItem, newQty: Double) {
        updateRationDraft { current ->
            val list = current.cartItems
            val updated = if (newQty <= 0.0005) {
                list.filterNot { it.item.id == item.id }
            } else {
                val exists = list.any { it.item.id == item.id }
                if (exists) {
                    list.map { if (it.item.id == item.id) it.copy(quantity = newQty) else it }
                } else {
                    list + RationCartItem(item = item, quantity = newQty)
                }
            }
            current.copy(cartItems = updated)
        }
    }

    fun setRationCartItemCustomPrice(itemId: String, customPrice: Double?) {
        updateRationDraft { current ->
            current.copy(
                cartItems = current.cartItems.map {
                    if (it.item.id == itemId) it.copy(customUnitPrice = customPrice?.coerceAtLeast(0.0)) else it
                }
            )
        }
    }

    fun clearRationCartOnly() {
        updateRationDraft { it.copy(cartItems = emptyList()) }
    }

    fun loadStandard3000RationPack(openBillingPage: Boolean = true) {
        val availableItems: List<RationCardItem> = (rationItemsState.value as? UiState.Success)?.data
            ?.takeIf { it.isNotEmpty() }
            ?: MaryamRationCatalogData.defaultItems.map { seed ->
                RationCardItem(
                    id = seed.docId,
                    nameUrdu = seed.nameUrdu,
                    nameEnglish = seed.nameEnglish,
                    unit = seed.unit,
                    price = seed.price,
                    sortOrder = seed.sortOrder
                )
            }
        val preset = MaryamRationCatalogData.standard3000PackQuantities
        val byId = availableItems.associateBy { it.id }
        val seedsById = MaryamRationCatalogData.defaultItems.associateBy { it.docId }
        val built = preset.mapNotNull { (docId, qty) ->
            val matched = byId[docId]
                ?: ShopRepository.RATION_TO_PRODUCT_ID_ALIAS[docId]?.let { byId[it] }
                ?: seedsById[docId]?.let { seed ->
                    availableItems.firstOrNull { item ->
                        item.nameUrdu.equals(seed.nameUrdu, ignoreCase = true) ||
                            item.nameEnglish.equals(seed.nameEnglish, ignoreCase = true)
                    }
                }
            matched?.let { RationCartItem(item = it, quantity = qty) }
        }
        val finalCart = if (built.isNotEmpty()) built else availableItems.take(5).map { RationCartItem(it, 1.0) }
        updateRationDraft { current ->
            current.copy(
                posModeName = if (openBillingPage) "MARYAM_RATION" else current.posModeName,
                activeTabName = if (openBillingPage) "BILL" else current.activeTabName,
                isBillingPageOpen = openBillingPage || current.isBillingPageOpen,
                cartItems = finalCart
            )
        }
    }

    fun discardRationDraft(keepModeAndTab: Boolean = true) {
        _scannedNfcCard.value = null
        val prev = _rationDraft.value
        val fresh = if (keepModeAndTab) {
            RationBillDraft(
                posModeName = prev.posModeName,
                activeTabName = prev.activeTabName
            )
        } else {
            RationBillDraft()
        }
        _rationDraft.value = fresh
        draftStorage?.clearRationDraft()
    }

    fun onNfcCardScanned(card: ScannedNfcCard) {
        _scannedNfcCard.value = card

        val detectedNum = when {
            card.maskedPan.isNotBlank() -> card.maskedPan
            card.suggestedCardNumber.isNotBlank() -> card.suggestedCardNumber.take(60)
            card.ndefText.isNotBlank() -> card.ndefText.take(60)
            else -> card.uidHex
        }

        val rationBills = (rationCardBillsState.value as? UiState.Success)?.data ?: emptyList()
        val customers = (customersState.value as? UiState.Success)?.data ?: emptyList()

        val prevBill = rationBills.firstOrNull { bill ->
            (card.uidHex.isNotBlank() && bill.cardUid.equals(card.uidHex, ignoreCase = true)) ||
                (detectedNum.isNotBlank() && bill.cardNumber.equals(detectedNum, ignoreCase = true)) ||
                (card.cnic.isNotBlank() && bill.cnic.equals(card.cnic, ignoreCase = true))
        }
        val matchedCustomer = if (prevBill == null && card.cnic.isNotBlank()) {
            customers.firstOrNull { it.phone.contains(card.cnic) || it.address.contains(card.cnic) }
        } else null

        val resolvedName = card.cardholderName.ifBlank {
            prevBill?.beneficiaryName.orEmpty().ifBlank { matchedCustomer?.name.orEmpty() }
        }
        val resolvedCnic = card.cnic.ifBlank { prevBill?.cnic.orEmpty() }
        val resolvedPhone = prevBill?.phone.orEmpty()

        updateRationDraft { current ->
            val isQuickLogOrGeneral = current.posModeName == "GENERAL_CARD" || current.activeTabName == "GRAPH"
            current.copy(
                posModeName = if (isQuickLogOrGeneral) current.posModeName else "MARYAM_RATION",
                activeTabName = if (isQuickLogOrGeneral) current.activeTabName else "BILL",
                isBillingPageOpen = if (isQuickLogOrGeneral) current.isBillingPageOpen else true,
                cardUid = card.uidHex,
                cardNumber = detectedNum.ifBlank { current.cardNumber },
                beneficiaryName = resolvedName,
                cnic = resolvedCnic,
                phone = if (resolvedPhone.isNotBlank()) resolvedPhone else current.phone,
                scannedViaNfc = true,
                nameAutoFilledFromCard = resolvedName.isNotBlank(),
                lastHandledScanAtMs = card.scannedAtMs,
                quickLogCardNo = detectedNum.ifBlank { current.quickLogCardNo },
                quickLogName = resolvedName,
                generalCardDigits = detectedNum.ifBlank { current.generalCardDigits },
                generalCustomerName = resolvedName
            )
        }

        val namePart = if (resolvedName.isNotBlank()) " — $resolvedName" else ""
        val rawCardDisplay = card.suggestedCardNumber.ifBlank { card.uidHex }
        showMessage(
            "POS کارڈ اسکین ہو گیا! (${formatLtrCode(rawCardDisplay)})$namePart",
            "POS Card scanned! ($rawCardDisplay)$namePart"
        )
    }

    fun clearScannedNfcCard() {
        _scannedNfcCard.value = null
    }

    fun setPendingPosScannedCardNumber(cardNo: String?) {
        _pendingPosScannedCardNumber.value = cardNo
    }

    fun saveRationCardItem(
        existingId: String?,
        nameUrdu: String,
        nameEnglish: String,
        unit: String,
        price: Double,
        sortOrder: Int
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveRationCardItem(existingId, nameUrdu, nameEnglish, unit, price, sortOrder)
            _isBusy.value = false
            result.onSuccess { outcome ->
                if (outcome.mergedIntoExisting) {
                    showMessage(
                        "آئٹم «${outcome.mergedNameUrdu}» میں خودکار مرج ہو گیا (POS اور اسٹاک ایک)",
                        "Auto-merged into existing item \"${outcome.mergedNameEnglish}\""
                    )
                } else {
                    showMessage(
                        "آئٹم POS اور اسٹاک دونوں میں محفوظ ہو گیا",
                        "Item saved & synced to POS and Stock"
                    )
                }
            }.onFailure { err ->
                if (err is DuplicateCatalogItemException) {
                    _statusBanner.value = err.localizedMessageFor(settings.value.language)
                } else {
                    showMessage("محفوظ نہ ہو سکا: ${err.localizedMessage}", "Save failed: ${err.localizedMessage}")
                }
            }
        }
    }

    fun deleteRationCardItem(itemId: String) {
        viewModelScope.launch {
            repository.deleteRationCardItem(itemId).onSuccess {
                showMessage("آئٹم POS اور اسٹاک سے حذف کر دیا گیا", "Item deleted from POS & Stock")
            }
        }
    }

    fun checkoutRationCardBill(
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
        manualCashTopUpOverride: Double? = null,
        onSuccessClear: () -> Unit
    ) {
        if (cartItems.isEmpty()) {
            showMessage("بل میں کم از کم ایک POS آئٹم شامل کریں", "Add at least one POS item")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createRationCardBill(
                cartItems = cartItems,
                cardUid = cardUid,
                cardNumber = cardNumber,
                beneficiaryName = beneficiaryName,
                cnic = cnic,
                phone = phone,
                subsidyLimit = subsidyLimit,
                feeDeduction = feeDeduction,
                alreadyUsedThisMonth = alreadyUsedThisMonth,
                scannedViaNfc = scannedViaNfc,
                note = note,
                monthsCount = monthsCount,
                manualCashTopUpOverride = manualCashTopUpOverride
            )
            _isBusy.value = false
            result.onSuccess { bill ->
                onSuccessClear()
                _activeRationCardReceipt.value = bill
                showMessage(
                    "POS کارڈ بل محفوظ ہو گیا (#${formatLtrCode(bill.billNumber)})",
                    "POS Card bill saved (#${bill.billNumber})"
                )
            }.onFailure { err ->
                showMessage("بل محفوظ نہ ہو سکا: ${err.localizedMessage}", "Failed: ${err.localizedMessage}")
            }
        }
    }

    fun updateRationCardBill(
        existingBill: RationCardBill,
        newTotalAmount: Double,
        newSubsidyLimit: Double,
        newFeeDeduction: Double,
        newBeneficiaryName: String,
        newCardNumber: String,
        newNote: String,
        monthsCount: Int = 1,
        manualCashTopUpOverride: Double? = null,
        onUpdated: (RationCardBill) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateRationCardBill(
                existingBill = existingBill,
                newTotalAmount = newTotalAmount,
                newSubsidyLimit = newSubsidyLimit,
                newFeeDeduction = newFeeDeduction,
                newBeneficiaryName = newBeneficiaryName,
                newCardNumber = newCardNumber,
                newNote = newNote,
                monthsCount = monthsCount,
                manualCashTopUpOverride = manualCashTopUpOverride
            )
            _isBusy.value = false
            result.onSuccess { updatedBill ->
                _activeRationCardReceipt.value = updatedBill
                onUpdated(updatedBill)
                showMessage(
                    "راشن کارڈ بل #${formatLtrCode(updatedBill.billNumber)} اپڈیٹ ہو گیا!",
                    "Ration card bill #${updatedBill.billNumber} updated!"
                )
            }.onFailure { err ->
                showMessage(
                    "بل اپڈیٹ نہ ہو سکا: ${err.localizedMessage}",
                    "Failed to update bill: ${err.localizedMessage}"
                )
            }
        }
    }

    fun openRationCardReceipt(bill: RationCardBill) {
        _activeRationCardReceipt.value = bill
    }

    fun dismissRationCardReceipt() {
        _activeRationCardReceipt.value = null
    }

    fun updateRationCardBill(
        existingBill: RationCardBill,
        updatedItems: List<RationCartItem>,
        beneficiaryName: String,
        cardNumber: String,
        cnic: String,
        phone: String,
        subsidyLimit: Double,
        feeDeduction: Double,
        note: String,
        onUpdated: (RationCardBill) -> Unit = {}
    ) {
        if (updatedItems.isEmpty()) {
            showMessage("بل میں کم از کم ایک POS آئٹم شامل کریں", "Add at least one POS item")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateRationCardBill(
                existingBill = existingBill,
                updatedItems = updatedItems,
                beneficiaryName = beneficiaryName,
                cardNumber = cardNumber,
                cnic = cnic,
                phone = phone,
                subsidyLimit = subsidyLimit,
                feeDeduction = feeDeduction,
                note = note
            )
            _isBusy.value = false
            result.onSuccess { updated ->
                if (_activeRationCardReceipt.value?.id == updated.id) {
                    _activeRationCardReceipt.value = updated
                }
                onUpdated(updated)
                showMessage(
                    "POS بل #${formatLtrCode(updated.billNumber)} اپڈیٹ ہو گیا",
                    "POS Bill #${updated.billNumber} updated"
                )
            }.onFailure { err ->
                showMessage("اپڈیٹ ناکام: ${err.localizedMessage}", "Update failed: ${err.localizedMessage}")
            }
        }
    }

    fun deleteRationCardBill(billId: String) {
        viewModelScope.launch {
            repository.deleteRationCardBill(billId).onSuccess {
                if (_activeRationCardReceipt.value?.id == billId) {
                    _activeRationCardReceipt.value = null
                }
                showMessage("POS کارڈ ریکارڈ ڈیلیٹ ہو گیا", "POS card bill deleted")
            }
        }
    }

    fun saveDailyCashEntry(
        existingId: String?,
        entryType: DailyCashType,
        paymentSource: DailyPaymentSource,
        categoryOrTitle: String,
        amount: Double,
        referenceId: String,
        note: String,
        entryDateMs: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveDailyCashEntry(
                existingId = existingId,
                entryType = entryType,
                paymentSource = paymentSource,
                categoryOrTitle = categoryOrTitle,
                amount = amount,
                referenceId = referenceId,
                note = note,
                entryDateMs = entryDateMs
            )
            _isBusy.value = false
            result.onSuccess {
                if (entryType == DailyCashType.CASH_IN) {
                    showMessage("آمدن / سیل کھاتے میں محفوظ ہو گئی", "Cash In / Daily Sale recorded")
                } else {
                    showMessage("اخراجات / خریداری محفوظ ہو گئی", "Cash Out / Expense recorded")
                }
            }.onFailure { err ->
                showMessage("اندراج نہ ہو سکا: ${err.localizedMessage}", "Save failed: ${err.localizedMessage}")
            }
        }
    }

    fun deleteDailyCashEntry(entryId: String) {
        viewModelScope.launch {
            repository.deleteDailyCashEntry(entryId).onSuccess {
                showMessage("روزانہ کیش انٹری ڈیلیٹ ہو گئی", "Daily cash entry deleted")
            }
        }
    }

    fun saveWholesaler(
        existingId: String?,
        name: String,
        phone: String,
        cityOrMarket: String,
        notes: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveWholesaler(existingId, name, phone, cityOrMarket, notes)
            _isBusy.value = false
            result.onSuccess {
                showMessage("ہول سیلر / سپلائر پروفائل محفوظ ہو گیا", "Wholesaler profile saved")
            }.onFailure { err ->
                showMessage("محفوظ نہ ہو سکا: ${err.localizedMessage}", "Save failed: ${err.localizedMessage}")
            }
        }
    }

    fun deleteWholesaler(wholesalerId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteWholesaler(wholesalerId)
            _isBusy.value = false
            result.onSuccess {
                showMessage("ہول سیلر کھاتہ ڈیلیٹ ہو گیا", "Wholesaler account deleted")
            }.onFailure { err ->
                showMessage("ڈیلیٹ نہ ہو سکا: ${err.localizedMessage}", "Delete failed: ${err.localizedMessage}")
            }
        }
    }

    fun recordWholesalerEntry(
        wholesaler: Wholesaler,
        entryType: WholesalerEntryType,
        amount: Double,
        invoiceNumber: String,
        description: String,
        paymentSource: DailyPaymentSource,
        referenceId: String,
        entryDateMs: Long = System.currentTimeMillis(),
        onSaved: (WholesalerLedgerEntry) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.recordWholesalerEntry(
                wholesaler = wholesaler,
                entryType = entryType,
                amount = amount,
                invoiceNumber = invoiceNumber,
                description = description,
                paymentSource = paymentSource,
                referenceId = referenceId,
                entryDateMs = entryDateMs
            )
            _isBusy.value = false
            result.onSuccess { saved ->
                onSaved(saved)
                if (entryType == WholesalerEntryType.STOCK_IN) {
                    showMessage("ہول سیلر سامان خریداری درج ہو گئی", "Wholesaler stock purchase recorded")
                } else {
                    showMessage("ہول سیلر ادائیگی درج ہو گئی", "Wholesaler payment recorded")
                }
            }.onFailure { err ->
                showMessage("اندراج نہ ہو سکا: ${err.localizedMessage}", "Save failed: ${err.localizedMessage}")
            }
        }
    }

    fun updateWholesalerEntry(
        entry: WholesalerLedgerEntry,
        newType: WholesalerEntryType,
        newAmount: Double,
        newInvoiceNumber: String,
        newDescription: String,
        newPaymentSource: DailyPaymentSource,
        newReferenceId: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateWholesalerEntry(
                entry = entry,
                newType = newType,
                newAmount = newAmount,
                newInvoiceNumber = newInvoiceNumber,
                newDescription = newDescription,
                newPaymentSource = newPaymentSource,
                newReferenceId = newReferenceId
            )
            _isBusy.value = false
            result.onSuccess {
                showMessage("ہول سیلر انٹری اپڈیٹ ہو گئی", "Wholesaler entry updated")
            }.onFailure { err ->
                showMessage("اپڈیٹ نہ ہو سکا: ${err.localizedMessage}", "Update failed: ${err.localizedMessage}")
            }
        }
    }

    fun deleteWholesalerEntry(entry: WholesalerLedgerEntry) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteWholesalerEntry(entry)
            _isBusy.value = false
            result.onSuccess {
                showMessage("ہول سیلر انٹری ڈیلیٹ ہو گئی اور بقایا تازہ ہو گیا", "Wholesaler entry deleted & balance updated")
            }.onFailure { err ->
                showMessage("ڈیلیٹ نہ ہو سکا: ${err.localizedMessage}", "Delete failed: ${err.localizedMessage}")
            }
        }
    }

    // --- PDF / CSV / LEDGER DOCUMENT AI IMPORT ---

    fun resetLedgerImportState() {
        _ledgerImportState.value = LedgerImportUiState.Idle
    }

    fun parseLedgerDocument(
        context: Context,
        uri: Uri,
        hintKind: ImportedAccountKind
    ) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            _ledgerImportState.value = LedgerImportUiState.Parsing(uri.lastPathSegment ?: "Ledger File")
            try {
                val parsed = LedgerDocumentParser.parseUri(
                    context = appContext,
                    uri = uri,
                    hintKind = hintKind
                )
                if (parsed.rows.isEmpty()) {
                    _ledgerImportState.value = LedgerImportUiState.Error(
                        "اس فائل میں کوئی واضح تاریخ وار لین دین (ان/آؤٹ) نہیں مل سکا۔ براہِ کرم واضح PDF یا CSV فائل اپلوڈ کریں۔"
                    )
                } else {
                    _ledgerImportState.value = LedgerImportUiState.Ready(parsed)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Ledger document parsing timed out", e)
                _ledgerImportState.value = LedgerImportUiState.Error(
                    "فائل پڑھنے میں وقت زیادہ لگ گیا (Timeout)۔ انٹرنیٹ چیک کر کے دوبارہ کوشش کریں۔"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Ledger document parsing failed", e)
                _ledgerImportState.value = LedgerImportUiState.Error(
                    e.localizedMessage ?: "فائل پڑھنے میں خرابی پیش آئی۔"
                )
            }
        }
    }

    fun updateImportedRow(rowId: String, transform: (ImportedLedgerRow) -> ImportedLedgerRow) {
        val current = _ledgerImportState.value as? LedgerImportUiState.Ready ?: return
        val updatedRows = current.result.rows.map { row ->
            if (row.id == rowId) transform(row) else row
        }
        _ledgerImportState.value = LedgerImportUiState.Ready(current.result.copy(rows = updatedRows))
    }

    fun toggleAllImportedRows(selected: Boolean) {
        val current = _ledgerImportState.value as? LedgerImportUiState.Ready ?: return
        val updatedRows = current.result.rows.map { it.copy(selected = selected) }
        _ledgerImportState.value = LedgerImportUiState.Ready(current.result.copy(rows = updatedRows))
    }

    fun flipAllImportedDirections() {
        val current = _ledgerImportState.value as? LedgerImportUiState.Ready ?: return
        val updatedRows = current.result.rows.map { it.copy(isDebitOrPurchase = !it.isDebitOrPurchase) }
        _ledgerImportState.value = LedgerImportUiState.Ready(current.result.copy(rows = updatedRows))
    }

    fun commitImportedCustomerLedger(
        targetCustomerId: String?,
        singlePartyName: String,
        singlePartyPhone: String,
        onComplete: () -> Unit = {}
    ) {
        val current = _ledgerImportState.value as? LedgerImportUiState.Ready ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.importCustomerLedgerBatch(
                targetCustomerId = targetCustomerId,
                singlePartyName = singlePartyName,
                singlePartyPhone = singlePartyPhone,
                rows = current.result.rows
            )
            _isBusy.value = false
            result.onSuccess { count ->
                _ledgerImportState.value = LedgerImportUiState.Idle
                showMessage(
                    "$count تاریخ وار انٹریاں کسٹمر کھاتہ میں شامل ہو گئیں",
                    "$count date-wise entries imported to Customer Khata"
                )
                onComplete()
            }.onFailure { err ->
                showMessage(
                    "کھاتہ امپورٹ ناکام: ${err.localizedMessage}",
                    "Import failed: ${err.localizedMessage}"
                )
            }
        }
    }

    fun commitImportedWholesalerLedger(
        targetWholesalerId: String?,
        singlePartyName: String,
        singlePartyPhone: String,
        singlePartyCity: String,
        onComplete: () -> Unit = {}
    ) {
        val current = _ledgerImportState.value as? LedgerImportUiState.Ready ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.importWholesalerLedgerBatch(
                targetWholesalerId = targetWholesalerId,
                singlePartyName = singlePartyName,
                singlePartyPhone = singlePartyPhone,
                singlePartyCity = singlePartyCity,
                rows = current.result.rows
            )
            _isBusy.value = false
            result.onSuccess { count ->
                _ledgerImportState.value = LedgerImportUiState.Idle
                showMessage(
                    "$count تاریخ وار انٹریاں ہول سیلر کھاتہ میں شامل ہو گئیں",
                    "$count date-wise entries imported to Wholesaler Khata"
                )
                onComplete()
            }.onFailure { err ->
                showMessage(
                    "ہول سیلر کھاتہ امپورٹ ناکام: ${err.localizedMessage}",
                    "Wholesaler import failed: ${err.localizedMessage}"
                )
            }
        }
    }

    fun printRationCardBillOnBluetooth(bill: RationCardBill) {
        val currentSettings = settings.value
        val address = currentSettings.selectedPrinterAddress
        if (address.isBlank()) {
            showMessage("پہلے سیٹنگز میں بلوٹوتھ پرنٹر منتخب کریں", "Select a Bluetooth printer in Settings first")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = bluetoothPrinterManager.printRationCardReceipt(
                deviceAddress = address,
                bill = bill,
                shopPhone = currentSettings.shopPhone,
                shopNameEnglish = currentSettings.storeNameEnglish,
                shopAddressEnglish = currentSettings.shopAddressEnglish
            )
            _isBusy.value = false
            result.onSuccess {
                showMessage("POS کارڈ رسید 58mm پرنٹر پر پرنٹ ہو گئی", "POS receipt sent to 58mm Bluetooth printer")
            }.onFailure { err ->
                showMessage("پرنٹ ناکام: ${err.localizedMessage}", "Print failed: ${err.localizedMessage}")
            }
        }
    }

    fun printLedgerEntryOnBluetooth(entry: LedgerEntry) {
        val currentSettings = settings.value
        val address = currentSettings.selectedPrinterAddress
        if (address.isBlank()) {
            showMessage("پہلے سیٹنگز میں بلوٹوتھ پرنٹر منتخب کریں", "Select a Bluetooth printer in Settings first")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = bluetoothPrinterManager.printPaymentReceipt(
                deviceAddress = address,
                entry = entry,
                shopPhone = currentSettings.shopPhone,
                shopNameEnglish = currentSettings.storeNameEnglish,
                shopAddressEnglish = currentSettings.shopAddressEnglish
            )
            _isBusy.value = false
            result.onSuccess {
                showMessage("کھاتہ رسید 58mm پرنٹر پر پرنٹ ہو گئی", "Khata receipt sent to 58mm Bluetooth printer")
            }.onFailure { err ->
                showMessage("بلوٹوتھ پرنٹ ناکام: ${err.localizedMessage}", "Bluetooth print failed: ${err.localizedMessage}")
            }
        }
    }

    fun backupLocalToCloud() {
        if (!repository.isCloudConnected()) {
            showMessage(
                "کلاؤڈ بیک اپ کے لیے پہلے گوگل اکاؤنٹ منسلک کریں (آپ کا تمام ڈیٹا فون میں محفوظ ہے)",
                "Connect a Google account first for Cloud Backup (your data is safely stored on this phone)"
            )
            return
        }
        if (!isOnline.value) {
            showMessage(
                "اس وقت آف لائن موڈ ہے — انٹرنیٹ منسلک کر کے کلاؤڈ بیک اپ کریں",
                "Currently offline — connect to the internet to run Cloud Backup"
            )
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.backupLocalToCloud()
            _isBusy.value = false
            result.onSuccess { count ->
                preferences.setLastCloudBackupTime(System.currentTimeMillis())
                showMessage(
                    "کلاؤڈ بیک اپ مکمل! $count ریکارڈز گوگل کلاؤڈ پر محفوظ ہو گئے",
                    "Cloud Backup complete! $count records backed up to Google Cloud"
                )
            }.onFailure { err ->
                showMessage(
                    "کلاؤڈ بیک اپ ناکام: ${err.localizedMessage ?: "دوبارہ کوشش کریں"}",
                    "Cloud Backup failed: ${err.localizedMessage ?: "Please try again"}"
                )
            }
        }
    }

    fun restoreCloudToLocal() {
        if (!repository.isCloudConnected()) {
            showMessage(
                "کلاؤڈ سے ری اسٹور کرنے کے لیے پہلے گوگل اکاؤنٹ منسلک کریں",
                "Connect your Google account first to restore from Cloud"
            )
            return
        }
        if (!isOnline.value) {
            showMessage(
                "ری اسٹور کے لیے انٹرنیٹ کنکشن درکار ہے",
                "Internet connection is required to restore from Cloud"
            )
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.restoreCloudToLocal()
            _isBusy.value = false
            result.onSuccess { count ->
                showMessage(
                    "کلاؤڈ سے $count ریکارڈز فون میں کامیابی سے ری اسٹور ہو گئے",
                    "Restored $count records from Google Cloud to phone"
                )
            }.onFailure { err ->
                showMessage(
                    "ری اسٹور ناکام: ${err.localizedMessage ?: "دوبارہ کوشش کریں"}",
                    "Cloud Restore failed: ${err.localizedMessage ?: "Please try again"}"
                )
            }
        }
    }

    fun refreshPairedPrinters() {
        val result = bluetoothPrinterManager.getPairedDevices()
        result.onSuccess { list ->
            _pairedPrinters.value = list
            if (list.isEmpty()) {
                showMessage(
                    "کوئی پیئرڈ بلوٹوتھ پرنٹر نہیں ملا — پہلے فون کی بلوٹوتھ سیٹنگ میں پیئر کریں",
                    "No paired Bluetooth devices found — pair your printer in Android Settings first"
                )
            }
        }.onFailure { err ->
            showMessage(
                "بلوٹوتھ دستیاب نہیں: ${err.localizedMessage}",
                "Bluetooth error: ${err.localizedMessage}"
            )
        }
    }

    fun selectBluetoothPrinter(printer: PairedBluetoothPrinter) {
        viewModelScope.launch {
            preferences.setBluetoothPrinter(printer.name, printer.address)
            showMessage(
                "بلوٹوتھ پرنٹر منتخب ہو گیا: ${printer.name}",
                "Selected Bluetooth printer: ${printer.name}"
            )
        }
    }

    fun printOrderOnBluetooth(order: Order) {
        val currentSettings = settings.value
        val address = currentSettings.selectedPrinterAddress
        if (address.isBlank()) {
            showMessage(
                "پہلے سیٹنگز میں بلوٹوتھ پرنٹر منتخب کریں",
                "Please select a Bluetooth printer in Settings first"
            )
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = bluetoothPrinterManager.printOrderReceipt(
                deviceAddress = address,
                order = order,
                shopPhone = currentSettings.shopPhone,
                shopNameEnglish = currentSettings.storeNameEnglish,
                shopAddressEnglish = currentSettings.shopAddressEnglish
            )
            _isBusy.value = false
            result.onSuccess {
                showMessage("رسید 58mm بلوٹوتھ پرنٹر پر پرنٹ ہو گئی", "Receipt sent to 58mm Bluetooth printer")
            }.onFailure { err ->
                showMessage(
                    "بلوٹوتھ پرنٹ ناکام: ${err.localizedMessage}",
                    "Bluetooth print failed: ${err.localizedMessage}"
                )
            }
        }
    }

    fun printBluetoothTestSlip() {
        val currentSettings = settings.value
        val address = currentSettings.selectedPrinterAddress
        if (address.isBlank()) {
            showMessage("پہلے بلوٹوتھ پرنٹر منتخب کریں", "Select a Bluetooth printer first")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = bluetoothPrinterManager.printTestSlip(
                deviceAddress = address,
                shopNameEnglish = currentSettings.storeNameEnglish,
                shopAddressEnglish = currentSettings.shopAddressEnglish,
                shopPhone = currentSettings.shopPhone
            )
            _isBusy.value = false
            result.onSuccess {
                showMessage("58mm ٹیسٹ پرنٹ بھیج دیا گیا", "58mm test slip sent to printer")
            }.onFailure { err ->
                showMessage("ٹیسٹ پرنٹ ناکام: ${err.localizedMessage}", "Test print failed: ${err.localizedMessage}")
            }
        }
    }

    fun computeAnalytics(
        products: List<Product>,
        customers: List<Customer>,
        orders: List<Order>
    ): ShopAnalytics {
        val completedOrders = orders.filter { it.statusEnum() == OrderStatus.COMPLETED }
        val pendingCount = orders.count { it.statusEnum() == OrderStatus.PENDING }

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfTodayMs = cal.timeInMillis

        val todayOrders = completedOrders.filter {
            (it.createdAt?.toDate()?.time ?: System.currentTimeMillis()) >= startOfTodayMs
        }

        val dayBuckets = (6 downTo 0).map { daysAgo ->
            val dayStart = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, -daysAgo)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val startMs = dayStart.timeInMillis
            val endMs = startMs + 86_400_000L
            val label = "${dayStart.get(Calendar.DAY_OF_MONTH)}/${dayStart.get(Calendar.MONTH) + 1}"
            val dayTotal = completedOrders.filter {
                val t = it.createdAt?.toDate()?.time ?: 0L
                t in startMs until endMs
            }.sumOf { it.totalAmount }
            label to dayTotal
        }

        return ShopAnalytics(
            todaySales = todayOrders.sumOf { it.totalAmount },
            todayProfit = todayOrders.sumOf { it.profitAmount },
            totalSalesAllTime = completedOrders.sumOf { it.totalAmount },
            totalProfitAllTime = completedOrders.sumOf { it.profitAmount },
            totalUdharReceivable = customers.filter { it.balance > 0 }.sumOf { it.balance },
            totalInventoryValue = products.sumOf { it.stockQty * it.costPrice },
            lowStockCount = products.count { it.isLowStock() },
            pendingOrderCount = pendingCount,
            dailySalesLast7Days = dayBuckets
        )
    }

    private fun buildUnifiedRationItems(
        products: List<Product>,
        legacyRationItems: List<RationCardItem>
    ): List<RationCardItem> {
        val productItems = products.map { prod ->
            RationCardItem(
                id = prod.id,
                nameUrdu = prod.nameUrdu,
                nameEnglish = prod.nameEnglish,
                unit = prod.unit,
                price = prod.sellingPrice,
                sortOrder = rationSortOrderById[prod.id] ?: 1000,
                createdAt = prod.createdAt,
                updatedAt = prod.updatedAt
            )
        }
        val unmatchedLegacy = legacyRationItems.filter { legacy ->
            productItems.none { prod ->
                CatalogNameMatcher.productsRepresentSameItem(
                    firstId = legacy.id,
                    firstUrdu = legacy.nameUrdu,
                    firstEnglish = legacy.nameEnglish,
                    secondId = prod.id,
                    secondUrdu = prod.nameUrdu,
                    secondEnglish = prod.nameEnglish
                )
            }
        }

        fun priorityGroup(item: RationCardItem): Int {
            val isManualCustom = !item.id.startsWith("prod_") &&
                !item.id.startsWith("mn_") &&
                !item.id.startsWith("preset_")
            return when {
                isManualCustom -> 0
                item.sortOrder in 1..999 -> 1
                item.price > 0.0 -> 2
                else -> 3
            }
        }

        return (productItems + unmatchedLegacy).sortedWith(
            compareBy<RationCardItem> { priorityGroup(it) }
                .thenBy { if (priorityGroup(it) == 0) -(it.updatedAt?.toDate()?.time ?: 0L) else 0L }
                .thenBy { if (priorityGroup(it) == 1) it.sortOrder else 0 }
                .thenBy { it.nameUrdu.lowercase(Locale.US) }
        )
    }
}
