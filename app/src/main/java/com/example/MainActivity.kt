package com.example

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.ai.configureAppCheck
import com.example.auth.AuthScreen
import com.example.auth.FingerprintAppLockScreen
import com.example.auth.ForceUpdateGateDialog
import com.example.auth.ShopSecurityVault
import com.example.data.DailyCashType
import com.example.data.DailyPaymentSource
import com.example.data.DraftBillStorage
import com.example.data.Order
import com.example.data.RationCardBill
import com.example.data.ShopPreferences
import com.example.data.ShopRepository
import com.example.data.StockMovementType
import com.example.data.UiState
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppLanguage
import com.example.i18n.pick
import com.example.services.BarcodeScannerDialog
import com.example.services.BluetoothPrinterManager
import com.example.services.NetworkMonitor
import com.example.services.NfcRationCardReader
import com.example.services.QrScanAndPaymentDialog
import com.example.services.ScannedNfcCard
import com.example.ui.components.AutoReceiptDialog
import com.example.ui.components.BillEditorDialog
import com.example.ui.components.LiveMarketRateTicker
import com.example.ui.components.LowStockReportDialog
import com.example.ui.components.PageSectionTheme
import com.example.ui.components.PageThemedBackdrop
import com.example.ui.components.PaymentReceiptDialog
import com.example.ui.components.RationBillEditorDialog
import com.example.ui.components.RationCardReceiptDialog
import com.example.ui.components.pagePaletteFor
import com.example.ui.screens.BillingScreen
import com.example.ui.screens.BusinessSetupScreen
import com.example.ui.screens.CustomerOrderScreen
import com.example.ui.screens.DailyRoznamchaScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.KhataScreen
import com.example.ui.screens.MaryamRationCardScreen
import com.example.ui.screens.RationFundScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StockScreen
import com.example.ui.screens.getSavedShopPhotoPath
import com.example.ui.screens.isManualRoznamchaEntry
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.KiryanaTheme
import com.example.ui.theme.ProfitGreen
import com.example.viewmodel.ShopViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

enum class ShopDestination(
    val route: String,
    val titleUrdu: String,
    val titleEnglish: String,
    val icon: ImageVector
) {
    HOME("home", "ہوم", "Home", Icons.Default.Home),
    BILLING("billing", "بل / POS", "Billing", Icons.Default.PointOfSale),
    RATION_CARD("ration_card", "POS کارڈ", "POS Card", Icons.Default.CreditCard),
    STOCK("stock", "اسٹاک", "Stock", Icons.Default.Inventory2),
    KHATA("khata", "کھاتہ", "Khata", Icons.AutoMirrored.Filled.MenuBook),
    ROZNAMCHA("roznamcha", "روزنامچہ", "Cashbook", Icons.Default.AccountBalanceWallet),
    CUSTOMER_ORDER("customer_order", "آن لائن آرڈر", "Online Order", Icons.Default.LocalShipping),
    RATION_FUND("ration_fund", "راشن فنڈ", "Ration Fund", Icons.Default.VolunteerActivism),
    SETTINGS("settings", "سیٹنگز", "Settings", Icons.Default.Settings)
}

private val PRIMARY_NAV_DESTINATIONS = listOf(
    ShopDestination.HOME,
    ShopDestination.BILLING,
    ShopDestination.RATION_CARD,
    ShopDestination.STOCK,
    ShopDestination.KHATA
)

private val MORE_MENU_DESTINATIONS = listOf(
    ShopDestination.ROZNAMCHA,
    ShopDestination.CUSTOMER_ORDER,
    ShopDestination.RATION_FUND,
    ShopDestination.SETTINGS
)

private const val PROFILE_PREFS_NAME = "ahmad_bilal_profile_photo"
private const val KEY_LIVE_RATES_ENABLED = "live_rates_auto_update_enabled"

class MainActivity : FragmentActivity() {

    private lateinit var preferences: ShopPreferences
    private lateinit var shopViewModel: ShopViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        val appCtx = applicationContext
        preferences = ShopPreferences(appCtx)
        val repository = ShopRepository(appCtx)
        val networkMonitor = NetworkMonitor(appCtx)
        val bluetoothPrinterManager = BluetoothPrinterManager(appCtx)
        val draftStorage = DraftBillStorage(appCtx)

        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ShopViewModel(
                    repository = repository,
                    preferences = preferences,
                    networkMonitor = networkMonitor,
                    bluetoothPrinterManager = bluetoothPrinterManager,
                    draftStorage = draftStorage
                ) as T
            }
        }
        shopViewModel = ViewModelProvider(this, factory)[ShopViewModel::class.java]

        handleNfcIntentAsync(intent)

        setContent {
            KiryanaShopApp(
                viewModel = shopViewModel,
                preferences = preferences
            )
        }
    }

    override fun onResume() {
        super.onResume()
        NfcRationCardReader.enableNfcReading(this) { card ->
            shopViewModel.onNfcCardScanned(card)
        }
    }

    override fun onPause() {
        NfcRationCardReader.disableNfcReading(this)
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNfcIntentAsync(intent)
    }

    private fun handleNfcIntentAsync(intent: Intent?) {
        if (intent == null) return
        val appContext = applicationContext
        lifecycleScope.launch {
            val card = withContext(Dispatchers.IO) {
                NfcRationCardReader.extractCardFromIntent(appContext, intent)
            }
            if (card != null) {
                shopViewModel.onNfcCardScanned(card)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KiryanaShopApp(
    viewModel: ShopViewModel,
    preferences: ShopPreferences
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val analytics by viewModel.analytics.collectAsStateWithLifecycle()
    val pairedPrinters by viewModel.pairedPrinters.collectAsStateWithLifecycle()

    val productsState by viewModel.productsState.collectAsStateWithLifecycle()
    val customersState by viewModel.customersState.collectAsStateWithLifecycle()
    val ordersState by viewModel.ordersState.collectAsStateWithLifecycle()
    val ledgerState by viewModel.ledgerState.collectAsStateWithLifecycle()
    val stockMovementsState by viewModel.stockMovementsState.collectAsStateWithLifecycle()
    val donationsState by viewModel.donationsState.collectAsStateWithLifecycle()
    val rationItemsState by viewModel.rationItemsState.collectAsStateWithLifecycle()
    val rationBillsState by viewModel.rationCardBillsState.collectAsStateWithLifecycle()
    val dailyCashState by viewModel.dailyCashEntriesState.collectAsStateWithLifecycle()
    val wholesalersState by viewModel.wholesalersState.collectAsStateWithLifecycle()
    val wholesalerEntriesState by viewModel.wholesalerEntriesState.collectAsStateWithLifecycle()
    val ledgerImportState by viewModel.ledgerImportState.collectAsStateWithLifecycle()
    val usedProductIds by viewModel.usedInStockOrPosIds.collectAsStateWithLifecycle()
    val stockDuplicateSummary by viewModel.stockDuplicateSummary.collectAsStateWithLifecycle()

    val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
    val selectedCustomer by viewModel.selectedCustomer.collectAsStateWithLifecycle()
    val manualCustomerName by viewModel.manualCustomerName.collectAsStateWithLifecycle()
    val manualCustomerPhone by viewModel.manualCustomerPhone.collectAsStateWithLifecycle()
    val rationDraft by viewModel.rationDraft.collectAsStateWithLifecycle()

    val scannedNfcCard by viewModel.scannedNfcCard.collectAsStateWithLifecycle()
    val activeReceiptOrder by viewModel.activeReceiptOrder.collectAsStateWithLifecycle()
    val activePaymentReceipt by viewModel.activePaymentReceipt.collectAsStateWithLifecycle()
    val activeRationCardReceipt by viewModel.activeRationCardReceipt.collectAsStateWithLifecycle()

    val products = (productsState as? UiState.Success)?.data ?: emptyList()
    val customers = (customersState as? UiState.Success)?.data ?: emptyList()
    val orders = (ordersState as? UiState.Success)?.data ?: emptyList()
    val ledgerEntries = (ledgerState as? UiState.Success)?.data ?: emptyList()
    val wholesalers = (wholesalersState as? UiState.Success)?.data ?: emptyList()
    val wholesalerEntries = (wholesalerEntriesState as? UiState.Success)?.data ?: emptyList()
    val stockMovements = (stockMovementsState as? UiState.Success)?.data ?: emptyList()
    val donations = (donationsState as? UiState.Success)?.data ?: emptyList()
    val rationItems = (rationItemsState as? UiState.Success)?.data ?: emptyList()
    val rationBills = (rationBillsState as? UiState.Success)?.data ?: emptyList()
    val dailyCashEntries = (dailyCashState as? UiState.Success)?.data ?: emptyList()

    val lowStockProducts = remember(products) { products.filter { it.isLowStock() } }

    val startOfTodayMs = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val todayManualCashNet = remember(dailyCashEntries, startOfTodayMs) {
        dailyCashEntries
            .filter { isManualRoznamchaEntry(it) && it.entryDateMs >= startOfTodayMs }
            .sumOf { entry ->
                if (entry.entryTypeEnum() == DailyCashType.CASH_IN) entry.amount else -entry.amount
            }
    }

    val language = settings.language
    var currentDestination by rememberSaveable {
        mutableStateOf(
            if (rationDraft.shouldResumeBillingDestination()) ShopDestination.RATION_CARD
            else ShopDestination.HOME
        )
    }
    var showBusinessSetup by rememberSaveable { mutableStateOf(false) }
    var khataInitialTab by rememberSaveable { mutableIntStateOf(0) }

    var isAppUnlocked by remember {
        mutableStateOf(!ShopSecurityVault.isAppLockEnabled(context))
    }
    var showEntrySplash by rememberSaveable {
        mutableStateOf(!ShopSecurityVault.isAppLockEnabled(context))
    }

    // Ensure local owner status stays marked cleanly without blocking entry
    LaunchedEffect(Unit) {
        if (!settings.localOwnerLoggedIn) {
            scope.launch { preferences.setLocalOwnerLoggedIn(true) }
        }
    }

    // Re-lock app when going to background ONLY if user has enabled PIN or Biometric lock in Settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && ShopSecurityVault.isAppLockEnabled(context)) {
                isAppUnlocked = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Observe live rates toggle preference
    val profilePrefs = remember(context) {
        context.applicationContext.getSharedPreferences(PROFILE_PREFS_NAME, Context.MODE_PRIVATE)
    }
    var liveRatesEnabled by remember {
        mutableStateOf(profilePrefs.getBoolean(KEY_LIVE_RATES_ENABLED, true))
    }
    DisposableEffect(profilePrefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
            if (key == KEY_LIVE_RATES_ENABLED) {
                liveRatesEnabled = sp.getBoolean(KEY_LIVE_RATES_ENABLED, true)
            }
        }
        profilePrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { profilePrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    // Automatically jump to POS Card screen whenever a new NFC/QR card scan arrives
    var navigatedForScanAtMs by rememberSaveable { mutableStateOf(0L) }
    LaunchedEffect(scannedNfcCard?.scannedAtMs, isAppUnlocked) {
        val scanTs = scannedNfcCard?.scannedAtMs ?: 0L
        if (scanTs > 0L && scanTs != navigatedForScanAtMs && isAppUnlocked) {
            navigatedForScanAtMs = scanTs
            showEntrySplash = false
            currentDestination = ShopDestination.RATION_CARD
        }
    }

    // Status snackbar handler
    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    // Modal Dialog States
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var showQrPaymentModal by remember { mutableStateOf(false) }
    var qrModalInitialTab by remember { mutableStateOf(0) }
    var showLowStockReport by remember { mutableStateOf(false) }
    var editingOrder by remember { mutableStateOf<Order?>(null) }
    var editingRationBill by remember { mutableStateOf<RationCardBill?>(null) }

    KiryanaTheme(language = language) {
        CompositionLocalProvider(LocalAppLanguage provides language) {
            // Force Update Gate Check (Firebase app_config/version_control)
            ForceUpdateGateDialog(
                currentVersionCode = BuildConfig.VERSION_CODE.toLong(),
                language = language,
                isOnline = isOnline
            )

            val savedCustomPhotoPath = remember(showEntrySplash, isAppUnlocked) {
                getSavedShopPhotoPath(context)
            }
            when {
                ShopSecurityVault.isAppLockEnabled(context) && !isAppUnlocked -> {
                    FingerprintAppLockScreen(
                        language = language,
                        shopTitle = language.pick(settings.storeNameUrdu, settings.storeNameEnglish),
                        customPhotoPath = savedCustomPhotoPath,
                        onUnlocked = {
                            isAppUnlocked = true
                            showEntrySplash = false
                        }
                    )
                }

                showEntrySplash -> {
                    AuthScreen(
                        customPhotoPath = savedCustomPhotoPath,
                        onContinue = {
                            if (showEntrySplash) {
                                showEntrySplash = false
                            }
                        }
                    )
                }

                showBusinessSetup -> {
                    BackHandler { showBusinessSetup = false }
                    BusinessSetupScreen(
                        language = language,
                        initialShopNameUrdu = settings.storeNameUrdu,
                        initialShopNameEnglish = settings.storeNameEnglish,
                        initialCityUrdu = settings.shopAddressUrdu,
                        isBusy = isBusy,
                        onCompleteSetup = { selectedType, shopNameUr, shopNameEn, cityUr, loadPresets ->
                            viewModel.saveStoreProfile(
                                storeNameUrdu = shopNameUr.ifBlank { settings.storeNameUrdu },
                                storeNameEnglish = shopNameEn.ifBlank { settings.storeNameEnglish },
                                addressUrdu = cityUr.ifBlank { settings.shopAddressUrdu },
                                addressEnglish = cityUr.ifBlank { settings.shopAddressEnglish },
                                phone = settings.shopPhone,
                                bankName = settings.bankName,
                                accountTitle = settings.hblAccountTitle,
                                accountNumber = settings.hblAccountNumber,
                                iban = settings.hblIban,
                                branchName = settings.hblBranchName
                            )
                            if (loadPresets) {
                                viewModel.switchBusinessType(selectedType, clearExistingProducts = true)
                            }
                            showBusinessSetup = false
                        }
                    )
                }

                else -> {
                    if (currentDestination != ShopDestination.HOME) {
                        BackHandler { currentDestination = ShopDestination.HOME }
                    }

                    var showMoreMenu by remember { mutableStateOf(false) }
                    val destinationTheme = remember(currentDestination) {
                        when (currentDestination) {
                            ShopDestination.HOME -> PageSectionTheme.HOME
                            ShopDestination.BILLING -> PageSectionTheme.BILLING
                            ShopDestination.RATION_CARD -> PageSectionTheme.RATION_CARD
                            ShopDestination.STOCK -> PageSectionTheme.STOCK
                            ShopDestination.KHATA -> PageSectionTheme.KHATA
                            ShopDestination.ROZNAMCHA -> PageSectionTheme.ROZNAMCHA
                            ShopDestination.CUSTOMER_ORDER -> PageSectionTheme.CUSTOMER_ORDER
                            ShopDestination.RATION_FUND -> PageSectionTheme.RATION_FUND
                            ShopDestination.SETTINGS -> PageSectionTheme.SETTINGS
                        }
                    }
                    val activePalette = pagePaletteFor(destinationTheme)
                    val animatedTopBarColor by androidx.compose.animation.animateColorAsState(
                        targetValue = activePalette.topBarColor,
                        label = "topBarColor"
                    )

                    val isFullScreenRationBilling = currentDestination == ShopDestination.RATION_CARD &&
                        rationDraft.shouldResumeBillingDestination()

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useNavigationRail = maxWidth >= 840.dp

                        Scaffold(
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                            topBar = {
                                Column {
                                    TopAppBar(
                                        colors = TopAppBarDefaults.topAppBarColors(
                                            containerColor = animatedTopBarColor,
                                            titleContentColor = Color.White,
                                            actionIconContentColor = Color.White
                                        ),
                                        title = {
                                            Column {
                                                Text(
                                                    text = language.pick(settings.storeNameUrdu, settings.storeNameEnglish),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = language.pick(
                                                            currentDestination.titleUrdu,
                                                            currentDestination.titleEnglish
                                                        ),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = GoldShimmer,
                                                        maxLines = 1
                                                    )
                                                    Surface(
                                                        color = if (isOnline) ProfitGreen.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.16f),
                                                        shape = RoundedCornerShape(50.dp),
                                                        border = BorderStroke(
                                                            0.6.dp,
                                                            if (isOnline) ProfitGreen else Color.White.copy(alpha = 0.4f)
                                                        )
                                                    ) {
                                                        Text(
                                                            text = if (isOnline) language.pick("آن لائن", "Online") else language.pick("آف لائن", "Offline"),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = Color.White,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        actions = {
                                            IconButton(
                                                onClick = {
                                                    qrModalInitialTab = 0
                                                    showQrPaymentModal = true
                                                },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("top_bar_qr_payment_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.QrCodeScanner,
                                                    contentDescription = language.pick("QR سکین و پیمنٹ", "QR Scan & Payment")
                                                )
                                            }
                                            IconButton(
                                                onClick = { viewModel.toggleLanguage() },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("top_bar_language_toggle")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Language,
                                                    contentDescription = language.pick("زبان تبدیل کریں", "Switch Language")
                                                )
                                            }
                                            Box {
                                                IconButton(
                                                    onClick = { showMoreMenu = true },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("top_bar_more_menu_button")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.MoreHoriz,
                                                        contentDescription = language.pick("مزید اختیارات", "More Options")
                                                    )
                                                }
                                                DropdownMenu(
                                                    expanded = showMoreMenu,
                                                    onDismissRequest = { showMoreMenu = false }
                                                ) {
                                                    MORE_MENU_DESTINATIONS.forEach { dest ->
                                                        DropdownMenuItem(
                                                            leadingIcon = {
                                                                Icon(
                                                                    imageVector = dest.icon,
                                                                    contentDescription = null,
                                                                    tint = if (currentDestination == dest) activePalette.primaryAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                                                )
                                                            },
                                                            text = {
                                                                Text(
                                                                    text = language.pick(dest.titleUrdu, dest.titleEnglish),
                                                                    fontWeight = if (currentDestination == dest) FontWeight.Bold else FontWeight.Normal
                                                                )
                                                            },
                                                            onClick = {
                                                                showMoreMenu = false
                                                                currentDestination = dest
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    )
                                    if (!isFullScreenRationBilling) {
                                        LiveMarketRateTicker(
                                            language = language,
                                            settings = settings,
                                            products = products,
                                            isLiveAutoSyncOn = liveRatesEnabled,
                                            onSyncRates = { viewModel.syncGujratMarketRates() }
                                        )
                                    }
                                    if (isBusy) {
                                        LinearProgressIndicator(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(3.dp),
                                            color = GoldShimmer
                                        )
                                    }
                                }
                            },
                            bottomBar = {
                                if (!useNavigationRail && !isFullScreenRationBilling) {
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 6.dp
                                    ) {
                                        PRIMARY_NAV_DESTINATIONS.forEach { dest ->
                                            val selected = currentDestination == dest
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { currentDestination = dest },
                                                icon = {
                                                    Icon(
                                                        imageVector = dest.icon,
                                                        contentDescription = language.pick(dest.titleUrdu, dest.titleEnglish)
                                                    )
                                                },
                                                label = {
                                                    Text(
                                                        text = language.pick(dest.titleUrdu, dest.titleEnglish),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                    )
                                                },
                                                modifier = Modifier.testTag("bottom_nav_${dest.route}")
                                            )
                                        }
                                    }
                                }
                            }
                        ) { innerPadding ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                if (useNavigationRail && !isFullScreenRationBilling) {
                                    NavigationRail(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .width(84.dp),
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ) {
                                        Spacer(Modifier.height(8.dp))
                                        (PRIMARY_NAV_DESTINATIONS + ShopDestination.ROZNAMCHA + ShopDestination.SETTINGS).forEach { dest ->
                                            val selected = currentDestination == dest
                                            NavigationRailItem(
                                                selected = selected,
                                                onClick = { currentDestination = dest },
                                                icon = {
                                                    Icon(
                                                        imageVector = dest.icon,
                                                        contentDescription = language.pick(dest.titleUrdu, dest.titleEnglish)
                                                    )
                                                },
                                                label = {
                                                    Text(
                                                        text = language.pick(dest.titleUrdu, dest.titleEnglish),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                },
                                                modifier = Modifier.testTag("rail_nav_${dest.route}")
                                            )
                                        }
                                    }
                                }

                                PageThemedBackdrop(
                                    theme = destinationTheme,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    when (currentDestination) {
                                        ShopDestination.HOME -> {
                                            DashboardScreen(
                                                language = language,
                                                analytics = analytics,
                                                recentOrders = orders,
                                                lowStockProducts = lowStockProducts,
                                                rationCardsServedCount = rationBills.size,
                                                onGoToBilling = { currentDestination = ShopDestination.BILLING },
                                                onOpenBarcodeScanner = { showBarcodeScanner = true },
                                                onGoToStock = { currentDestination = ShopDestination.STOCK },
                                                onGoToKhata = {
                                                    khataInitialTab = 0
                                                    currentDestination = ShopDestination.KHATA
                                                },
                                                onOpenWholesalerKhata = {
                                                    khataInitialTab = 1
                                                    currentDestination = ShopDestination.KHATA
                                                },
                                                onOpenMaryamRationCard = { currentDestination = ShopDestination.RATION_CARD },
                                                onOpenRationFund = { currentDestination = ShopDestination.RATION_FUND },
                                                onSyncGujratRates = { viewModel.syncGujratMarketRates() },
                                                onOpenReceipt = { order -> viewModel.openReceipt(order) },
                                                todayManualCashNet = todayManualCashNet,
                                                onOpenRoznamcha = { currentDestination = ShopDestination.ROZNAMCHA },
                                                onOpenCustomerOrder = { currentDestination = ShopDestination.CUSTOMER_ORDER },
                                                onEditOrder = { order -> editingOrder = order },
                                                onDeleteOrder = { order -> viewModel.deleteOrder(order.id) },
                                                onOpenLowStockReport = { showLowStockReport = true },
                                                settings = settings
                                            )
                                        }

                                        ShopDestination.BILLING -> {
                                            BillingScreen(
                                                language = language,
                                                products = products,
                                                customers = customers,
                                                orders = orders,
                                                cartItems = cartItems,
                                                selectedCustomer = selectedCustomer,
                                                manualCustomerName = manualCustomerName,
                                                isBusy = isBusy,
                                                onSelectCustomer = viewModel::selectCustomerForBill,
                                                onManualCustomerNameChange = viewModel::updateManualCustomerName,
                                                onAddProductToCart = viewModel::addProductToCart,
                                                onSetCartItemQuantity = viewModel::setCartItemQuantity,
                                                onClearCart = viewModel::clearCart,
                                                onCheckout = viewModel::checkoutCart,
                                                onOpenScanner = { showBarcodeScanner = true },
                                                onOpenReceipt = viewModel::openReceipt,
                                                onCompletePendingOrder = viewModel::completePendingOrder,
                                                onCancelPendingOrder = viewModel::cancelPendingOrder,
                                                manualCustomerPhone = manualCustomerPhone,
                                                onManualCustomerPhoneChange = viewModel::updateManualCustomerPhone,
                                                onEditOrder = { order -> editingOrder = order },
                                                onDeleteOrder = { order -> viewModel.deleteOrder(order.id) },
                                                onOpenLowStockReport = { showLowStockReport = true }
                                            )
                                        }

                                        ShopDestination.RATION_CARD -> {
                                            MaryamRationCardScreen(
                                                language = language,
                                                rationItems = rationItems,
                                                rationBills = rationBills,
                                                scannedNfcCard = scannedNfcCard,
                                                isBusy = isBusy,
                                                onClearScannedNfc = viewModel::clearScannedNfcCard,
                                                onSaveRationItem = viewModel::saveRationCardItem,
                                                onDeleteRationItem = viewModel::deleteRationCardItem,
                                                onCheckoutRationBill = viewModel::checkoutRationCardBill,
                                                onUpdateRationBill = { existingBill, newTotalAmount, newSubsidyLimit, newFeeDeduction, newBeneficiaryName, newCardNumber, newNote, monthsCount, manualCashTopUpOverride, onUpdated ->
                                                    viewModel.updateRationCardBill(
                                                        existingBill = existingBill,
                                                        newTotalAmount = newTotalAmount,
                                                        newSubsidyLimit = newSubsidyLimit,
                                                        newFeeDeduction = newFeeDeduction,
                                                        newBeneficiaryName = newBeneficiaryName,
                                                        newCardNumber = newCardNumber,
                                                        newNote = newNote,
                                                        monthsCount = monthsCount,
                                                        manualCashTopUpOverride = manualCashTopUpOverride,
                                                        onUpdated = onUpdated
                                                    )
                                                },
                                                onOpenReceipt = viewModel::openRationCardReceipt,
                                                onOpenCharityFund = { currentDestination = ShopDestination.RATION_FUND },
                                                customers = customers,
                                                onOpenCardScanner = {
                                                    qrModalInitialTab = 1
                                                    showQrPaymentModal = true
                                                },
                                                lowStockProducts = lowStockProducts,
                                                onOpenLowStockReport = { showLowStockReport = true },
                                                draft = rationDraft,
                                                onUpdateDraft = viewModel::updateRationDraft,
                                                onOpenBillingPage = viewModel::openRationBillingPage,
                                                onCloseBillingPage = viewModel::closeRationBillingPage,
                                                onAddOrIncrementCart = viewModel::addOrIncrementRationCart,
                                                onSetCartQuantity = viewModel::setRationCartItemQuantity,
                                                onSetCartCustomPrice = viewModel::setRationCartItemCustomPrice,
                                                onLoadStandard3000Pack = viewModel::loadStandard3000RationPack,
                                                onClearCartOnly = viewModel::clearRationCartOnly,
                                                onDiscardDraft = viewModel::discardRationDraft,
                                                allProducts = products
                                            )
                                        }

                                        ShopDestination.STOCK -> {
                                            StockScreen(
                                                language = language,
                                                products = products,
                                                movements = stockMovements,
                                                analytics = analytics,
                                                defaultMarginPercent = settings.defaultMarginPercent,
                                                usedProductIds = usedProductIds,
                                                duplicateSummary = stockDuplicateSummary,
                                                isLoading = productsState is UiState.Loading,
                                                errorMessage = (productsState as? UiState.Error)?.message,
                                                onReloadCatalog = viewModel::reloadDefaultCatalog,
                                                onSaveProduct = viewModel::saveProduct,
                                                onDeleteProduct = viewModel::deleteProduct,
                                                onCleanEmptyDuplicates = viewModel::cleanEmptyDuplicates,
                                                onRecordStockMovement = viewModel::recordStockMovement,
                                                onSyncGujratMarketRates = viewModel::syncGujratMarketRates,
                                                onOpenLowStockReport = { showLowStockReport = true }
                                            )
                                        }

                                        ShopDestination.KHATA -> {
                                            KhataScreen(
                                                language = language,
                                                customers = customers,
                                                ledgerEntries = ledgerEntries,
                                                orders = orders,
                                                onAddCustomer = viewModel::addCustomer,
                                                onRecordTransaction = viewModel::recordCustomerTransaction,
                                                onOpenEntryReceipt = viewModel::openPaymentReceipt,
                                                onEditOrder = { order -> editingOrder = order },
                                                onUpdateTransaction = viewModel::updateCustomerTransaction,
                                                onDeleteTransaction = viewModel::deleteCustomerTransaction,
                                                onDeleteCustomer = viewModel::deleteCustomer,
                                                wholesalers = wholesalers,
                                                wholesalerEntries = wholesalerEntries,
                                                initialKhataTab = khataInitialTab,
                                                onSaveWholesaler = viewModel::saveWholesaler,
                                                onDeleteWholesaler = viewModel::deleteWholesaler,
                                                onRecordWholesalerEntry = viewModel::recordWholesalerEntry,
                                                onUpdateWholesalerEntry = viewModel::updateWholesalerEntry,
                                                onDeleteWholesalerEntry = viewModel::deleteWholesalerEntry,
                                                ledgerImportState = ledgerImportState,
                                                isBusy = isBusy,
                                                onParseLedgerDocument = viewModel::parseLedgerDocument,
                                                onResetLedgerImport = viewModel::resetLedgerImportState,
                                                onUpdateImportedRow = viewModel::updateImportedRow,
                                                onToggleAllImportedRows = viewModel::toggleAllImportedRows,
                                                onFlipAllImportedDirections = viewModel::flipAllImportedDirections,
                                                onCommitCustomerImport = viewModel::commitImportedCustomerLedger,
                                                onCommitWholesalerImport = viewModel::commitImportedWholesalerLedger
                                            )
                                        }

                                        ShopDestination.ROZNAMCHA -> {
                                            DailyRoznamchaScreen(
                                                language = language,
                                                settings = settings,
                                                allCashEntries = dailyCashEntries,
                                                onSaveEntry = viewModel::saveDailyCashEntry,
                                                onDeleteEntry = viewModel::deleteDailyCashEntry,
                                                totalKhataUdhar = analytics.totalUdharReceivable
                                            )
                                        }

                                        ShopDestination.CUSTOMER_ORDER -> {
                                            CustomerOrderScreen(
                                                language = language,
                                                settings = settings,
                                                products = products,
                                                onShowMessage = viewModel::postMessage
                                            )
                                        }

                                        ShopDestination.RATION_FUND -> {
                                            RationFundScreen(
                                                language = language,
                                                donations = donations,
                                                onRecordEntry = viewModel::recordRationDonation,
                                                onUpdateDonationStatus = viewModel::updateDonationStatus,
                                                onShowMessage = viewModel::postMessage
                                            )
                                        }

                                        ShopDestination.SETTINGS -> {
                                            SettingsScreen(
                                                language = language,
                                                settings = settings,
                                                pairedPrinters = pairedPrinters,
                                                onToggleLanguage = viewModel::toggleLanguage,
                                                onSyncGujratRates = viewModel::syncGujratMarketRates,
                                                onUpdateDefaultMargin = viewModel::updateDefaultMargin,
                                                onUpdateShopPhone = viewModel::updateShopPhone,
                                                onSaveStoreProfile = viewModel::saveStoreProfile,
                                                onRefreshPairedPrinters = viewModel::refreshPairedPrinters,
                                                onSelectBluetoothPrinter = viewModel::selectBluetoothPrinter,
                                                onTestBluetoothPrint = viewModel::printBluetoothTestSlip,
                                                onOpenRationFund = { currentDestination = ShopDestination.RATION_FUND },
                                                onLockAppNow = {
                                                    if (ShopSecurityVault.isAppLockEnabled(context)) {
                                                        isAppUnlocked = false
                                                    }
                                                },
                                                onUpdateShopLocation = viewModel::updateShopGpsLocation,
                                                onOpenBusinessSetup = { showBusinessSetup = true }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // --- MODAL DIALOGS ---

                    activeReceiptOrder?.let { receiptOrder ->
                        val custPhone = customers.firstOrNull { it.id == receiptOrder.customerId }?.phone.orEmpty()
                        AutoReceiptDialog(
                            order = receiptOrder,
                            language = language,
                            settings = settings,
                            customerPhone = custPhone,
                            hasBluetoothPrinter = settings.selectedPrinterAddress.isNotBlank(),
                            onBluetoothPrint = { viewModel.printOrderOnBluetooth(receiptOrder) },
                            onEditOrder = { orderToEdit ->
                                viewModel.dismissReceipt()
                                editingOrder = orderToEdit
                            },
                            onDeleteOrder = { orderToDelete ->
                                viewModel.dismissReceipt()
                                viewModel.deleteOrder(orderToDelete.id)
                            },
                            onDismiss = { viewModel.dismissReceipt() }
                        )
                    }

                    editingOrder?.let { orderToEdit ->
                        BillEditorDialog(
                            order = orderToEdit,
                            products = products,
                            language = language,
                            isBusy = isBusy,
                            onSaveUpdatedOrder = { updatedItems, discount, extraCharges, finalTotalOverride, paymentMethod, paidAmount, note ->
                                viewModel.updateExistingOrder(
                                    existingOrder = orderToEdit,
                                    updatedItems = updatedItems,
                                    discount = discount,
                                    extraCharges = extraCharges,
                                    finalTotalOverride = finalTotalOverride,
                                    paymentMethod = paymentMethod,
                                    paidAmountInput = paidAmount,
                                    note = note,
                                    onUpdated = {
                                        editingOrder = null
                                    }
                                )
                            },
                            onDismiss = { editingOrder = null }
                        )
                    }

                    activeRationCardReceipt?.let { rationBill ->
                        RationCardReceiptDialog(
                            bill = rationBill,
                            language = language,
                            settings = settings,
                            onBluetoothPrint = { viewModel.printRationCardBillOnBluetooth(rationBill) },
                            onEditBill = { billToEdit ->
                                viewModel.dismissRationCardReceipt()
                                editingRationBill = billToEdit
                            },
                            onDismiss = { viewModel.dismissRationCardReceipt() }
                        )
                    }

                    editingRationBill?.let { billToEdit ->
                        RationBillEditorDialog(
                            bill = billToEdit,
                            rationItems = rationItems,
                            language = language,
                            isBusy = isBusy,
                            onSaveUpdatedBill = { updatedItems, beneficiaryName, cardNumber, cnic, phone, subsidyLimit, feeDeduction, note ->
                                viewModel.updateRationCardBill(
                                    existingBill = billToEdit,
                                    updatedItems = updatedItems,
                                    beneficiaryName = beneficiaryName,
                                    cardNumber = cardNumber,
                                    cnic = cnic,
                                    phone = phone,
                                    subsidyLimit = subsidyLimit,
                                    feeDeduction = feeDeduction,
                                    note = note,
                                    onUpdated = {
                                        editingRationBill = null
                                    }
                                )
                            },
                            onDeleteBill = { billId ->
                                editingRationBill = null
                                viewModel.deleteRationCardBill(billId)
                            },
                            onDismiss = { editingRationBill = null }
                        )
                    }

                    activePaymentReceipt?.let { entry ->
                        val custPhone = customers.firstOrNull { it.id == entry.customerId }?.phone.orEmpty()
                        PaymentReceiptDialog(
                            entry = entry,
                            language = language,
                            settings = settings,
                            customerPhone = custPhone,
                            onBluetoothPrint = { viewModel.printLedgerEntryOnBluetooth(entry) },
                            onDismiss = { viewModel.dismissPaymentReceipt() }
                        )
                    }

                    if (showBarcodeScanner) {
                        BarcodeScannerDialog(
                            language = language,
                            onBarcodeScanned = { code ->
                                showBarcodeScanner = false
                                if (viewModel.addProductByBarcode(code)) {
                                    currentDestination = ShopDestination.BILLING
                                }
                            },
                            onDismiss = { showBarcodeScanner = false }
                        )
                    }

                    if (showQrPaymentModal) {
                        QrScanAndPaymentDialog(
                            language = language,
                            settings = settings,
                            initialTab = qrModalInitialTab,
                            onRecordPaymentReceived = { amountPkr, referenceNote ->
                                viewModel.saveDailyCashEntry(
                                    existingId = null,
                                    entryType = DailyCashType.CASH_IN,
                                    paymentSource = DailyPaymentSource.HBL_QR,
                                    categoryOrTitle = language.pick("بینک QR پیمنٹ وصولی", "Bank QR Payment Received"),
                                    amount = amountPkr,
                                    referenceId = referenceNote,
                                    note = referenceNote
                                )
                            },
                            onScannedProductBarcode = { code ->
                                if (viewModel.addProductByBarcode(code)) {
                                    currentDestination = ShopDestination.BILLING
                                }
                            },
                            onScannedCardNumber = { cardNo ->
                                viewModel.onNfcCardScanned(
                                    ScannedNfcCard(
                                        uidHex = cardNo,
                                        techSummary = "QR Card Scan",
                                        suggestedCardNumber = cardNo,
                                        maskedPan = cardNo
                                    )
                                )
                                currentDestination = ShopDestination.RATION_CARD
                            },
                            onScannedCardResult = { parsed ->
                                val cardNo = parsed.accountOrIban.ifBlank { parsed.rawValue }
                                viewModel.onNfcCardScanned(
                                    ScannedNfcCard(
                                        uidHex = cardNo,
                                        techSummary = "QR Card Scan",
                                        suggestedCardNumber = cardNo,
                                        maskedPan = cardNo,
                                        cardholderName = parsed.holderName,
                                        cnic = parsed.cnic
                                    )
                                )
                                currentDestination = ShopDestination.RATION_CARD
                            },
                            onShowMessage = viewModel::postMessage,
                            onDismiss = { showQrPaymentModal = false }
                        )
                    }

                    if (showLowStockReport) {
                        LowStockReportDialog(
                            language = language,
                            settings = settings,
                            lowStockProducts = lowStockProducts,
                            onUpdateThreshold = { prod, newThreshold ->
                                viewModel.saveProduct(
                                    existingId = prod.id,
                                    nameUrdu = prod.nameUrdu,
                                    nameEnglish = prod.nameEnglish,
                                    category = prod.categoryEnum(),
                                    unit = prod.unit,
                                    costPrice = prod.costPrice,
                                    sellingPrice = prod.sellingPrice,
                                    marginPercent = prod.marginPercent,
                                    autoPriceEnabled = prod.autoPriceEnabled,
                                    stockQty = prod.stockQty,
                                    lowStockThreshold = newThreshold,
                                    barcode = prod.barcode
                                )
                            },
                            onQuickRestock = { prod, qty ->
                                viewModel.recordStockMovement(
                                    product = prod,
                                    type = StockMovementType.STOCK_IN,
                                    quantity = qty,
                                    newUnitCost = prod.costPrice,
                                    note = language.pick("کم اسٹاک فوری ری اسٹاک", "Low Stock Quick Restock")
                                )
                            },
                            onReportGeneratedMessage = viewModel::postMessage,
                            onDismiss = { showLowStockReport = false }
                        )
                    }
                }
            }
        }
    }
}
