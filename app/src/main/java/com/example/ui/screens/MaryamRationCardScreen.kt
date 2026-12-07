package com.example.ui.screens

import android.app.DatePickerDialog
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contactless
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.PriceChange
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.CatalogNameMatcher
import com.example.data.Customer
import com.example.data.DailyCardBucket
import com.example.data.MaryamRationCatalogData
import com.example.data.UrduEnglishTransliterator
import com.example.data.MonthlyCardBucket
import com.example.data.PosGraphAnalytics
import com.example.data.Product
import com.example.data.RationBillDraft
import com.example.data.RationCardBill
import com.example.data.RationCardItem
import com.example.data.RationCartItem
import com.example.i18n.AppLanguage
import com.example.i18n.formatLtrCode
import com.example.i18n.formatPkr
import com.example.i18n.formatPkrExact
import com.example.i18n.formatQty
import com.example.i18n.pick
import com.example.i18n.unitLabel
import com.example.services.NfcHardwareStatus
import com.example.services.NfcRationCardReader
import com.example.services.ReceiptFormatter
import com.example.services.ScannedNfcCard
import com.example.ui.components.LtrCodeOutlinedTextField
import com.example.ui.components.LtrCodeText
import com.example.ui.components.PagedViewport
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldPrimaryDark
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.RationAmberGold
import com.example.ui.theme.RationImperialGreen
import com.example.ui.theme.SaffronSecondary
import com.example.ui.theme.UdharCrimson
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val QUICK_SCAN_TAG = "[QUICK_CARD_SCAN]"

enum class PosCardMode {
    MARYAM_RATION,
    GENERAL_CARD
}

enum class RationCardTab {
    BILL,
    GRAPH,
    ITEMS,
    HISTORY
}

private val QUICK_SERVICE_FEE_PRESETS = listOf(0L, 50L, 100L, 150L, 200L)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MaryamRationCardScreen(
    language: AppLanguage,
    rationItems: List<RationCardItem>,
    rationBills: List<RationCardBill>,
    scannedNfcCard: ScannedNfcCard?,
    isBusy: Boolean,
    onClearScannedNfc: () -> Unit,
    onSaveRationItem: (String?, String, String, String, Double, Int) -> Unit,
    onDeleteRationItem: (String) -> Unit,
    onCheckoutRationBill: (
        cartItems: List<RationCartItem>,
        cardUid: String,
        cardNumber: String,
        beneficiaryName: String,
        cnic: String,
        phone: String,
        subsidyLimit: Double,
        feeDeduction: Double,
        alreadyUsedThisMonth: Double,
        scannedViaNfc: Boolean,
        note: String,
        monthsCount: Int,
        manualCashTopUpOverride: Double?,
        onSuccessClear: () -> Unit
    ) -> Unit,
    onUpdateRationBill: (
        existingBill: RationCardBill,
        newTotalAmount: Double,
        newSubsidyLimit: Double,
        newFeeDeduction: Double,
        newBeneficiaryName: String,
        newCardNumber: String,
        newNote: String,
        monthsCount: Int,
        manualCashTopUpOverride: Double?,
        onUpdated: (RationCardBill) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onOpenReceipt: (RationCardBill) -> Unit,
    onOpenCharityFund: () -> Unit,
    customers: List<Customer> = emptyList(),
    onOpenCardScanner: () -> Unit = {},
    lowStockProducts: List<Product> = emptyList(),
    onOpenLowStockReport: () -> Unit = {},
    draft: RationBillDraft = RationBillDraft(),
    onUpdateDraft: ((RationBillDraft) -> RationBillDraft) -> Unit = {},
    onOpenBillingPage: () -> Unit = {},
    onCloseBillingPage: () -> Unit = {},
    onAddOrIncrementCart: (RationCardItem, Double) -> Unit = { _, _ -> },
    onSetCartQuantity: (RationCardItem, Double) -> Unit = { _, _ -> },
    onSetCartCustomPrice: (String, Double?) -> Unit = { _, _ -> },
    onLoadStandard3000Pack: (Boolean) -> Unit = {},
    onClearCartOnly: () -> Unit = {},
    onDiscardDraft: () -> Unit = {},
    allProducts: List<Product> = emptyList()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val productsById = remember(allProducts) { allProducts.associateBy { it.id } }
    var nfcStatus by remember(context) {
        mutableStateOf(
            runCatching { NfcRationCardReader.checkHardwareStatus(context) }.getOrDefault(NfcHardwareStatus.NOT_SUPPORTED)
        )
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                nfcStatus = runCatching { NfcRationCardReader.checkHardwareStatus(context) }
                    .getOrDefault(NfcHardwareStatus.NOT_SUPPORTED)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val currentMonthKey = remember { SimpleDateFormat("yyyy-MM", Locale.US).format(Date()) }

    val posMode = remember(draft.posModeName) {
        PosCardMode.entries.firstOrNull { it.name == draft.posModeName } ?: PosCardMode.MARYAM_RATION
    }
    val activeTab = remember(draft.activeTabName) {
        RationCardTab.entries.firstOrNull { it.name == draft.activeTabName } ?: RationCardTab.BILL
    }

    val currentDateKey = remember { PosGraphAnalytics.formatDateKey(System.currentTimeMillis()) }

    var graphStep by remember { mutableIntStateOf(0) } // 0 = Graph & Summary, 1 = Quick Log NFC
    var graphPeriodMode by remember { mutableIntStateOf(0) } // 0 = Monthly, 1 = Daily (Date-Wise)
    var govtFeePercentStr by remember { mutableStateOf("2.32") }
    var showEditFeePercentDialog by remember { mutableStateOf(false) }
    var selectedGraphMonthKey by remember { mutableStateOf(currentMonthKey) }
    var selectedGraphDateKey by remember { mutableStateOf(currentDateKey) }
    var monthlyChartPage by remember { mutableIntStateOf(1) }
    var monthlyListPage by remember { mutableIntStateOf(0) }
    var dailyChartPage by remember { mutableIntStateOf(0) }
    var dailyListPage by remember { mutableIntStateOf(0) }
    var catalogPage by remember { mutableIntStateOf(0) }
    var historyPage by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedGraphMonthKey) { monthlyListPage = 0 }
    LaunchedEffect(selectedGraphDateKey) { dailyListPage = 0 }

    var catalogSearchQuery by remember { mutableStateOf("") }
    var historySearch by remember { mutableStateOf("") }

    var editingItem by remember { mutableStateOf<RationCardItem?>(null) }
    var deletingItem by remember { mutableStateOf<RationCardItem?>(null) }
    var showAddItemDialog by remember { mutableStateOf(false) }
    var editingBill by remember { mutableStateOf<RationCardBill?>(null) }
    var showProgramInfoDialog by remember { mutableStateOf(false) }

    // Enrich beneficiary details when Room finishes loading after an NFC cold-start tap
    LaunchedEffect(rationBills.size, customers.size, draft.scannedViaNfc, draft.cardUid, draft.cardNumber, draft.cnic) {
        if (!draft.scannedViaNfc || draft.beneficiaryName.isNotBlank()) return@LaunchedEffect
        val keyUid = draft.cardUid.trim()
        val keyCard = draft.cardNumber.trim()
        val keyCnic = draft.cnic.trim()
        if (keyUid.isBlank() && keyCard.isBlank() && keyCnic.isBlank()) return@LaunchedEffect

        val prevBill = rationBills.firstOrNull { bill ->
            (keyUid.isNotBlank() && bill.cardUid.equals(keyUid, ignoreCase = true)) ||
                (keyCard.isNotBlank() && bill.cardNumber.equals(keyCard, ignoreCase = true)) ||
                (keyCnic.isNotBlank() && bill.cnic.equals(keyCnic, ignoreCase = true))
        }
        val matchedCustomer = if (prevBill == null && keyCnic.isNotBlank()) {
            customers.firstOrNull { it.phone.contains(keyCnic) || it.address.contains(keyCnic) }
        } else null

        val resolvedName = prevBill?.beneficiaryName.orEmpty().ifBlank { matchedCustomer?.name.orEmpty() }
        val resolvedCnic = prevBill?.cnic.orEmpty()
        val resolvedPhone = prevBill?.phone.orEmpty()
        if (resolvedName.isNotBlank() || resolvedCnic.isNotBlank() || resolvedPhone.isNotBlank()) {
            onUpdateDraft { current ->
                if (current.beneficiaryName.isNotBlank()) current
                else current.copy(
                    beneficiaryName = resolvedName.ifBlank { current.beneficiaryName },
                    cnic = resolvedCnic.ifBlank { current.cnic },
                    phone = resolvedPhone.ifBlank { current.phone },
                    nameAutoFilledFromCard = resolvedName.isNotBlank(),
                    quickLogName = resolvedName.ifBlank { current.quickLogName },
                    generalCustomerName = resolvedName.ifBlank { current.generalCustomerName }
                )
            }
        }
    }

    val alreadyUsedThisMonth = remember(draft.cardUid, draft.cnic, draft.cardNumber, rationBills, currentMonthKey) {
        val keyUid = draft.cardUid.trim()
        val keyCnic = draft.cnic.trim()
        val keyCard = draft.cardNumber.trim()
        if (keyUid.isBlank() && keyCnic.isBlank() && keyCard.isBlank()) 0.0
        else rationBills.filter { bill ->
            !bill.note.contains(QUICK_SCAN_TAG) && bill.monthKey == currentMonthKey && (
                (keyUid.isNotBlank() && bill.cardUid.equals(keyUid, ignoreCase = true)) ||
                    (keyCnic.isNotBlank() && bill.cnic.equals(keyCnic, ignoreCase = true)) ||
                    (keyCard.isNotBlank() && bill.cardNumber.equals(keyCard, ignoreCase = true))
                )
        }.sumOf { it.subsidyUsed }
    }

    val matchedManualBeneficiary = remember(draft.cnic, draft.cardNumber, draft.beneficiaryName, rationBills) {
        val keyCnic = draft.cnic.trim()
        val keyCard = draft.cardNumber.trim()
        if (draft.beneficiaryName.isNotBlank() || (keyCnic.length < 5 && keyCard.length < 4)) null
        else rationBills.firstOrNull { bill ->
            (keyCnic.length >= 5 && bill.cnic.equals(keyCnic, ignoreCase = true)) ||
                (keyCard.length >= 4 && bill.cardNumber.equals(keyCard, ignoreCase = true))
        }
    }

    val recentQuickSelectCards = remember(rationBills) {
        val seen = mutableSetOf<String>()
        buildList {
            for (bill in rationBills) {
                if (bill.beneficiaryName.isBlank()) continue
                val key = (bill.cardNumber.ifBlank { bill.cnic.ifBlank { bill.beneficiaryName } }).lowercase()
                if (seen.add(key)) {
                    add(bill)
                    if (size >= 5) break
                }
            }
        }
    }

    val monthlyBuckets = remember(rationBills) {
        PosGraphAnalytics.buildMonthlyBuckets(rationBills)
    }

    val dailyBuckets = remember(rationBills, selectedGraphMonthKey) {
        PosGraphAnalytics.buildDailyBucketsForMonth(rationBills, selectedGraphMonthKey)
    }

    val subsidyLimit = (draft.subsidyLimitStr.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 1_000_000.0)
    val feeDeduction = (draft.feeDeductionStr.toDoubleOrNull() ?: 0.0).coerceIn(0.0, subsidyLimit)
    val perMonthNetRation = (subsidyLimit - feeDeduction).coerceAtLeast(0.0)
    val netRationValue = (perMonthNetRation * draft.selectedMonths.coerceIn(1, 3)).coerceAtLeast(0.0)

    val filteredCatalogItems = remember(rationItems, catalogSearchQuery) {
        val q = catalogSearchQuery.trim().lowercase()
        if (q.isBlank()) rationItems
        else rationItems.filter { it.nameUrdu.lowercase().contains(q) || it.nameEnglish.lowercase().contains(q) }
    }

    val filteredHistory = remember(rationBills, historySearch) {
        val q = historySearch.trim().lowercase()
        if (q.isBlank()) rationBills
        else rationBills.filter {
            it.beneficiaryName.lowercase().contains(q) ||
                it.cnic.lowercase().contains(q) ||
                it.cardNumber.lowercase().contains(q) ||
                it.cardUid.lowercase().contains(q) ||
                it.billNumber.lowercase().contains(q)
        }
    }

    // Auto-shift to dedicated full-screen billing page once a card is selected, scanned, or confirmed
    if (posMode == PosCardMode.MARYAM_RATION && draft.isBillingPageOpen) {
        MaryamRationBillingPage(
            language = language,
            draft = draft,
            rationItems = rationItems,
            allProducts = allProducts,
            alreadyUsedThisMonth = alreadyUsedThisMonth,
            isBusy = isBusy,
            onBackToCardSelection = onCloseBillingPage,
            onUpdateDraft = onUpdateDraft,
            onAddOrIncrementCart = onAddOrIncrementCart,
            onSetCartQuantity = onSetCartQuantity,
            onSetCartCustomPrice = onSetCartCustomPrice,
            onLoadStandard3000Pack = { onLoadStandard3000Pack(true) },
            onClearCartOnly = onClearCartOnly,
            onDiscardDraft = {
                onDiscardDraft()
                onClearScannedNfc()
            },
            onCheckoutBill = {
                onCheckoutRationBill(
                    draft.cartItems,
                    draft.cardUid,
                    draft.cardNumber,
                    draft.beneficiaryName,
                    draft.cnic,
                    draft.phone,
                    subsidyLimit,
                    feeDeduction,
                    alreadyUsedThisMonth,
                    draft.scannedViaNfc,
                    draft.note,
                    draft.selectedMonths.coerceIn(1, 3),
                    null
                ) {
                    onDiscardDraft()
                    onClearScannedNfc()
                }
            }
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Optional slim low-stock alert strip
            if (lowStockProducts.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, UdharCrimson.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().clickable { onOpenLowStockReport() }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = UdharCrimson, modifier = Modifier.size(15.dp))
                            Text(
                                text = language.pick("کم اسٹاک: ${lowStockProducts.size} اشیاء", "Low Stock: ${lowStockProducts.size} items"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = UdharCrimson
                            )
                        }
                        Text(
                            text = language.pick("رپورٹ PDF", "View PDF"),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = RationImperialGreen
                        )
                    }
                }
            }

            // Compact Mode Selector Row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val isRationSelected = posMode == PosCardMode.MARYAM_RATION
                Surface(
                    modifier = Modifier.weight(1f).clickable {
                        onUpdateDraft { it.copy(posModeName = PosCardMode.MARYAM_RATION.name) }
                    }.testTag("pos_mode_maryam_card"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, if (isRationSelected) GoldShimmer else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    color = if (isRationSelected) RationImperialGreen else MaterialTheme.colorScheme.surface,
                    shadowElevation = if (isRationSelected) 4.dp else 1.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.CreditCard, contentDescription = null, tint = if (isRationSelected) GoldShimmer else RationImperialGreen, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = language.pick("راشن کارڈ POS", "Ration Card POS"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isRationSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = language.pick("بلنگ • ماہانہ گراف", "Bill • Graph"),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isRationSelected) GoldShimmer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                val isGeneralSelected = posMode == PosCardMode.GENERAL_CARD
                Surface(
                    modifier = Modifier.weight(1f).clickable {
                        onUpdateDraft { it.copy(posModeName = PosCardMode.GENERAL_CARD.name, isBillingPageOpen = false) }
                    }.testTag("pos_mode_general_card"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.5.dp, if (isGeneralSelected) GoldShimmer else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    color = if (isGeneralSelected) EmeraldPrimaryDark else MaterialTheme.colorScheme.surface,
                    shadowElevation = if (isGeneralSelected) 4.dp else 1.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Contactless, contentDescription = null, tint = if (isGeneralSelected) GoldShimmer else RationAmberGold, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = language.pick("عام کارڈ پیمنٹ", "General Card POS"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isGeneralSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = language.pick("ڈیبٹ / بینک NFC", "Debit / Bank NFC"),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isGeneralSelected) GoldShimmer else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (posMode == PosCardMode.GENERAL_CARD) {
                // Single-viewport General Card Terminal
                Card(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.4.dp, RationAmberGold.copy(alpha = 0.7f)),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(
                                color = EmeraldPrimaryDark,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.size(40.dp).clip(CircleShape).background(if (draft.scannedViaNfc && draft.cardUid.isNotBlank()) ProfitGreen else RationAmberGold),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Contactless, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = language.pick("عام بینک / ڈیبٹ کارڈ پیمنٹ", "General Bank / Debit Card Payment"),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White
                                        )
                                        if (draft.cardUid.isNotBlank()) {
                                            LtrCodeText(
                                                text = "NFC UID: ${draft.cardUid}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = GoldShimmer
                                            )
                                        } else {
                                            Text(
                                                text = language.pick("کارڈ فون کے پیچھے ٹچ کریں یا تفصیل درج کریں", "Tap card on phone back or type details"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = GoldShimmer
                                            )
                                        }
                                    }
                                    IconButton(onClick = onOpenCardScanner) {
                                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = Color.White)
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = draft.generalAmountStr,
                                onValueChange = { raw ->
                                    val clean = raw.filter { c -> c.isDigit() || c == '.' }
                                    onUpdateDraft { it.copy(generalAmountStr = clean) }
                                },
                                label = { Text(language.pick("وصول کی جانے والی رقم (روپے)*", "Payment Amount (PKR)*")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            LtrCodeOutlinedTextField(
                                value = draft.generalCardDigits,
                                onValueChange = { v -> onUpdateDraft { it.copy(generalCardDigits = v) } },
                                label = language.pick("کارڈ نمبر / آخری 4 ہندسے", "Card Number / Last 4 Digits"),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = draft.generalCustomerName,
                                onValueChange = { v -> onUpdateDraft { it.copy(generalCustomerName = v) } },
                                label = { Text(language.pick("کسٹمر کا نام (اختیاری)", "Customer Name (Optional)")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = draft.generalReferenceNote,
                                onValueChange = { v -> onUpdateDraft { it.copy(generalReferenceNote = v) } },
                                label = { Text(language.pick("بینک / ٹرانزیکشن تفصیل", "Bank / Transaction Reference")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Button(
                            onClick = {
                                val amt = draft.generalAmountStr.toDoubleOrNull() ?: 0.0
                                if (amt > 0.0) {
                                    val payItem = RationCardItem("general_card_pos", "عام کارڈ پیمنٹ (${draft.generalCardDigits.ifBlank { "NFC" }})", "Card Payment (${draft.generalCardDigits.ifBlank { "NFC" }})", "tx", amt, 0)
                                    onCheckoutRationBill(
                                        listOf(RationCartItem(item = payItem, quantity = 1.0)),
                                        draft.cardUid,
                                        draft.generalCardDigits.ifBlank { "CARD-POS" },
                                        draft.generalCustomerName.ifBlank { language.pick("کارڈ کسٹمر", "Card Customer") },
                                        "", "", 0.0, 0.0, 0.0, draft.scannedViaNfc,
                                        draft.generalReferenceNote.ifBlank { "General Card POS Payment" },
                                        1, null
                                    ) {
                                        onUpdateDraft {
                                            it.copy(
                                                generalAmountStr = "",
                                                generalCardDigits = "",
                                                generalCustomerName = "",
                                                generalReferenceNote = "",
                                                cardUid = "",
                                                scannedViaNfc = false
                                            )
                                        }
                                        onClearScannedNfc()
                                    }
                                }
                            },
                            enabled = !isBusy && (draft.generalAmountStr.toDoubleOrNull() ?: 0.0) > 0.0,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RationImperialGreen),
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            Icon(Icons.Default.ReceiptLong, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(language.pick("کارڈ پیمنٹ محفوظ کریں اور رسید بنائیں", "Complete Card Payment & Print Receipt"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                // Imperial Emerald Header Banner (Compact)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.2.dp, GoldShimmer.copy(alpha = 0.7f)),
                    shadowElevation = 3.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(listOf(EmeraldPrimaryDark, RationImperialGreen, EmeraldPrimary)))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = language.pick("مریم نواز راشن کارڈ POS", "Maryam Nawaz Ration Card POS"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1
                            )
                            Text(
                                text = language.pick(
                                    "${draft.selectedMonths} مہینہ • کوٹہ ${subsidyLimit.toLong()} - فیس ${feeDeduction.toLong()} = خالص ${netRationValue.toLong()}",
                                    "${draft.selectedMonths} Mo • Quota ${subsidyLimit.toLong()} - Fee ${feeDeduction.toLong()} = Net Rs.${netRationValue.toLong()}"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldShimmer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row {
                            IconButton(onClick = onOpenCharityFund, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Default.VolunteerActivism, contentDescription = null, tint = GoldShimmer, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { showProgramInfoDialog = true }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = GoldShimmer, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }

                // 4 Main Tabs inside Maryam Ration Card
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(2.dp)) {
                        val tabs = listOf(
                            RationCardTab.BILL to language.pick("نیا بل", "New Bill"),
                            RationCardTab.GRAPH to language.pick("گراف", "Graph"),
                            RationCardTab.ITEMS to language.pick("اشیاء", "Items"),
                            RationCardTab.HISTORY to language.pick("ریکارڈ (${rationBills.size})", "History")
                        )
                        tabs.forEachIndexed { idx, (tab, title) ->
                            SegmentedButton(
                                selected = activeTab == tab,
                                onClick = { onUpdateDraft { it.copy(activeTabName = tab.name) } },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                                modifier = Modifier.testTag("ration_tab_${tab.name.lowercase()}")
                            ) {
                                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                when (activeTab) {
                    RationCardTab.BILL -> {
                        // Active Draft Resume Banner if user pressed Back from full-screen billing page
                        if (draft.hasActiveWork()) {
                            Surface(
                                color = EmeraldPrimaryDark,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.3.dp, GoldShimmer),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenBillingPage() }
                                    .testTag("resume_ration_billing_button")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.ShoppingCart, contentDescription = null, tint = GoldShimmer, modifier = Modifier.size(18.dp))
                                        Column {
                                            Text(
                                                text = language.pick(
                                                    "غیر محفوظ بل جاری ہے (${draft.cartItems.size} آئٹمز) — بلنگ پیج کھولیں",
                                                    "Active Draft (${draft.cartItems.size} items) — Open Billing Page"
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (draft.beneficiaryName.isNotBlank() || draft.cardNumber.isNotBlank()) {
                                                val formattedCard = formatLtrCode(draft.cardNumber)
                                                if (draft.beneficiaryName.isBlank()) {
                                                    LtrCodeText(
                                                        text = draft.cardNumber,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = GoldShimmer,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                } else {
                                                    Text(
                                                        text = listOf(draft.beneficiaryName, formattedCard).filter { it.isNotBlank() }.joinToString(" • "),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = GoldShimmer,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                onDiscardDraft()
                                                onClearScannedNfc()
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = language.pick("مسودہ ختم", "Discard"), tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                                        }
                                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = GoldShimmer, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }

                        // Slim NFC + QR Scan Bar (Auto-opens Full-Screen Billing on Scan)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.4.dp, if (draft.scannedViaNfc && draft.cardUid.isNotBlank()) ProfitGreen else RationImperialGreen.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier.size(32.dp).clip(CircleShape).background(if (draft.scannedViaNfc && draft.cardUid.isNotBlank()) ProfitGreen else RationImperialGreen),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (draft.scannedViaNfc && draft.cardUid.isNotBlank()) Icons.Default.CheckCircle else Icons.Default.Nfc,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = if (draft.scannedViaNfc && draft.cardUid.isNotBlank()) {
                                                if (draft.nameAutoFilledFromCard && draft.beneficiaryName.isNotBlank()) {
                                                    language.pick("کارڈ اسکین: ${draft.beneficiaryName}", "Scanned: ${draft.beneficiaryName}")
                                                } else language.pick("کارڈ اسکین ہو گیا!", "Card Scanned!")
                                            } else language.pick("کارڈ ٹچ / QR اسکین (خودکار بلنگ پیج کھلے گا)", "Tap Card or Scan QR (Auto-opens Billing)"),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (draft.cardUid.isNotBlank()) {
                                            val displayCard = draft.cardNumber.ifBlank { draft.cardUid }
                                            LtrCodeText(
                                                text = if (displayCard == draft.cardUid) "UID: ${draft.cardUid}" else "$displayCard • UID: ${draft.cardUid}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ProfitGreen,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = onOpenCardScanner, modifier = Modifier.testTag("pos_open_card_qr_scanner")) {
                                        Icon(Icons.Default.QrCodeScanner, contentDescription = language.pick("کارڈ QR اسکین کریں", "Scan Card QR"), tint = RationImperialGreen)
                                    }
                                    if (nfcStatus == NfcHardwareStatus.DISABLED) {
                                        FilledTonalButton(
                                            onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) } },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) { Text(language.pick("NFC آن", "Enable NFC"), style = MaterialTheme.typography.labelSmall) }
                                    } else if (draft.cardUid.isNotBlank()) {
                                        TextButton(
                                            onClick = {
                                                onDiscardDraft()
                                                onClearScannedNfc()
                                            }
                                        ) { Text(language.pick("صاف", "Clear"), style = MaterialTheme.typography.labelSmall) }
                                    }
                                }
                            }
                        }

                        // Quick Recent Cards Grid (FlowRow — zero horizontal scroll)
                        if (recentQuickSelectCards.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = language.pick("حالیہ کارڈ:", "Recent:"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                recentQuickSelectCards.take(4).forEach { pastBill ->
                                    FilterChip(
                                        selected = draft.cardNumber.isNotBlank() && draft.cardNumber == pastBill.cardNumber,
                                        onClick = {
                                            onUpdateDraft { cur ->
                                                cur.copy(
                                                    posModeName = PosCardMode.MARYAM_RATION.name,
                                                    activeTabName = RationCardTab.BILL.name,
                                                    cardUid = pastBill.cardUid.ifBlank { cur.cardUid },
                                                    cardNumber = pastBill.cardNumber,
                                                    beneficiaryName = pastBill.beneficiaryName,
                                                    cnic = pastBill.cnic,
                                                    phone = pastBill.phone,
                                                    scannedViaNfc = pastBill.scannedViaNfc,
                                                    nameAutoFilledFromCard = true,
                                                    isBillingPageOpen = true
                                                )
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = pastBill.beneficiaryName,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = RationImperialGreen,
                                            selectedLabelColor = Color.White,
                                            containerColor = MaterialTheme.colorScheme.surface
                                        )
                                    )
                                }
                            }
                        }

                        // Card Selection & Quota Form (Fits cleanly in 1 mobile viewport; shifts to full-screen Billing Page on Confirm)
                        Card(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(12.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = draft.beneficiaryName,
                                        onValueChange = { v ->
                                            onUpdateDraft { it.copy(beneficiaryName = v, nameAutoFilledFromCard = false) }
                                        },
                                        label = { Text(language.pick("صارف کا نام*", "Beneficiary Name*")) },
                                        supportingText = if (draft.nameAutoFilledFromCard && draft.beneficiaryName.isNotBlank()) {
                                            { Text(language.pick("کارڈ سے نام شامل ہو گیا", "Name auto-filled from card"), color = ProfitGreen, style = MaterialTheme.typography.labelSmall) }
                                        } else if (matchedManualBeneficiary != null && matchedManualBeneficiary.beneficiaryName.isNotBlank()) {
                                            {
                                                Text(
                                                    text = language.pick("ریکارڈ ملا: ${matchedManualBeneficiary.beneficiaryName} (ٹیپ کریں)", "Match: ${matchedManualBeneficiary.beneficiaryName} (tap to open billing)"),
                                                    color = RationImperialGreen,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.clickable {
                                                        onUpdateDraft { cur ->
                                                            cur.copy(
                                                                beneficiaryName = matchedManualBeneficiary.beneficiaryName,
                                                                cnic = cur.cnic.ifBlank { matchedManualBeneficiary.cnic },
                                                                phone = cur.phone.ifBlank { matchedManualBeneficiary.phone },
                                                                nameAutoFilledFromCard = true,
                                                                isBillingPageOpen = true
                                                            )
                                                        }
                                                    }
                                                )
                                            }
                                        } else null,
                                        trailingIcon = if (draft.nameAutoFilledFromCard && draft.beneficiaryName.isNotBlank()) {
                                            { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ProfitGreen) }
                                        } else null,
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("pos_beneficiary_name_input")
                                    )

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        LtrCodeOutlinedTextField(
                                            value = draft.cardNumber,
                                            onValueChange = { v -> onUpdateDraft { it.copy(cardNumber = v) } },
                                            label = language.pick("کارڈ نمبر / BOP", "Card #"),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f).testTag("pos_card_number_input")
                                        )
                                        LtrCodeOutlinedTextField(
                                            value = draft.cnic,
                                            onValueChange = { v -> onUpdateDraft { it.copy(cnic = v) } },
                                            label = language.pick("شناختی کارڈ", "CNIC"),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(language.pick("راشن مہینے:", "Months:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        listOf(1, 2, 3).forEach { m ->
                                            FilterChip(
                                                selected = draft.selectedMonths == m,
                                                onClick = { onUpdateDraft { it.copy(selectedMonths = m) } },
                                                label = { Text(language.pick("$m مہینہ", "$m Mo"), style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = draft.subsidyLimitStr,
                                            onValueChange = { raw ->
                                                val clean = raw.filter { c -> c.isDigit() || c == '.' }
                                                onUpdateDraft { it.copy(subsidyLimitStr = clean) }
                                            },
                                            label = { Text(language.pick("ماہانہ کوٹہ", "Quota")) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = draft.feeDeductionStr,
                                            onValueChange = { raw ->
                                                val clean = raw.filter { c -> c.isDigit() || c == '.' }
                                                onUpdateDraft { it.copy(feeDeductionStr = clean) }
                                            },
                                            label = { Text(language.pick("سروس فیس", "Fee")) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        QUICK_SERVICE_FEE_PRESETS.forEach { presetFee ->
                                            FilterChip(
                                                selected = feeDeduction.toLong() == presetFee,
                                                onClick = { onUpdateDraft { it.copy(feeDeductionStr = presetFee.toString()) } },
                                                label = { Text("$presetFee", style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(language.pick("کل راشن لمٹ (${draft.selectedMonths} مہینہ):", "Net Limit (${draft.selectedMonths} mo):"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                        Text(formatPkr(netRationValue, language), fontWeight = FontWeight.ExtraBold, color = ProfitGreen)
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilledTonalButton(
                                            onClick = { onLoadStandard3000Pack(true) },
                                            modifier = Modifier.weight(1f).height(48.dp)
                                        ) {
                                            Text(language.pick("3000 پیک لوڈ", "3000 Pack"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Button(
                                            onClick = { onOpenBillingPage() },
                                            colors = ButtonDefaults.buttonColors(containerColor = RationImperialGreen),
                                            modifier = Modifier.weight(1.25f).height(48.dp).testTag("start_ration_billing_button")
                                        ) {
                                            Text(language.pick("کارڈ تصدیق و بلنگ →", "Open Billing →"), maxLines = 1, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    RationCardTab.GRAPH -> {
                        // Sub-view toggle: Graph & Summary vs Quick Card Log (fits in 1 screen)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = graphStep == 0,
                                onClick = { graphStep = 0 },
                                label = { Text(language.pick("گراف و حساب", "Graph & Summary"), fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RationImperialGreen,
                                    selectedLabelColor = Color.White,
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier.weight(1f).testTag("pos_graph_summary_tab")
                            )
                            FilterChip(
                                selected = graphStep == 1,
                                onClick = { graphStep = 1 },
                                label = { Text(language.pick("+ فوری کارڈ اندراج", "+ Quick NFC Log"), fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RationAmberGold,
                                    selectedLabelColor = Color.White,
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier.weight(1f).testTag("pos_graph_quick_log_tab")
                            )
                        }

                        if (graphStep == 1) {
                            // Single-screen Quick Card Log
                            Card(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.4.dp, RationImperialGreen.copy(alpha = 0.6f)),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(14.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(
                                                modifier = Modifier.size(38.dp).clip(CircleShape).background(if (draft.scannedViaNfc && draft.cardUid.isNotBlank()) ProfitGreen else RationImperialGreen),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Default.Nfc, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(language.pick("فوری کارڈ اندراج (NFC ٹچ و نام)", "Quick Card Log (NFC & Name)"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                if (draft.cardUid.isNotBlank()) {
                                                    LtrCodeText(
                                                        text = "NFC UID: ${draft.cardUid}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = ProfitGreen
                                                    )
                                                } else {
                                                    Text(
                                                        text = language.pick("دوسرے فون سے کارڈ کرنے کے بعد یہاں ٹچ کریں", "Tap ration card on phone back to fill"),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            LtrCodeOutlinedTextField(
                                                value = draft.quickLogCardNo,
                                                onValueChange = { v -> onUpdateDraft { it.copy(quickLogCardNo = v) } },
                                                label = language.pick("کارڈ نمبر (NFC)", "Card Number"),
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = draft.quickLogName,
                                                onValueChange = { v -> onUpdateDraft { it.copy(quickLogName = v) } },
                                                label = { Text(language.pick("بندے کا نام*", "Holder Name*")) },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = draft.quickLogAmountStr,
                                                onValueChange = { raw ->
                                                    val clean = raw.filter { c -> c.isDigit() || c == '.' }
                                                    onUpdateDraft { it.copy(quickLogAmountStr = clean) }
                                                },
                                                label = { Text(language.pick("کارڈ رقم (روپے)", "Card Amount (Rs.)")) },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = govtFeePercentStr,
                                                onValueChange = { govtFeePercentStr = it.filter { c -> c.isDigit() || c == '.' } },
                                                label = { Text(language.pick("سرکاری فیس (%)", "Govt Fee (%)")) },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                singleLine = true,
                                                modifier = Modifier.weight(0.85f)
                                            )
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            val amt = draft.quickLogAmountStr.toDoubleOrNull() ?: 3000.0
                                            if (draft.quickLogName.isNotBlank() && amt > 0.0) {
                                                val logItem = RationCardItem("quick_nfc_card", "راشن کارڈ انٹری", "Ration Card Log", "card", amt, 0)
                                                onCheckoutRationBill(
                                                    listOf(RationCartItem(item = logItem, quantity = 1.0)),
                                                    draft.cardUid,
                                                    draft.quickLogCardNo.ifBlank { draft.cardUid.ifBlank { "NFC-CARD" } },
                                                    draft.quickLogName.trim(),
                                                    "", "", amt, 0.0, 0.0, draft.scannedViaNfc,
                                                    "$QUICK_SCAN_TAG | Monthly Card Entry",
                                                    1, null
                                                ) {
                                                    onUpdateDraft {
                                                        it.copy(
                                                            quickLogName = "",
                                                            quickLogCardNo = "",
                                                            cardUid = "",
                                                            scannedViaNfc = false
                                                        )
                                                    }
                                                    selectedGraphMonthKey = currentMonthKey
                                                    selectedGraphDateKey = currentDateKey
                                                    graphStep = 0
                                                    onClearScannedNfc()
                                                }
                                            }
                                        },
                                        enabled = !isBusy && draft.quickLogName.isNotBlank() && (draft.quickLogAmountStr.toDoubleOrNull() ?: 0.0) > 0.0,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = RationImperialGreen),
                                        modifier = Modifier.fillMaxWidth().height(50.dp)
                                    ) {
                                        Icon(Icons.Default.BarChart, contentDescription = null)
                                        Spacer(Modifier.size(6.dp))
                                        Text(language.pick("کارڈ گراف میں محفوظ کریں", "Save Card to Graph"), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        } else {
                            // Period Mode Switch: Monthly vs Daily (Date-Wise)
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = graphPeriodMode == 0,
                                    onClick = { graphPeriodMode = 0 },
                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                                    modifier = Modifier.testTag("pos_graph_mode_monthly")
                                ) {
                                    Text(
                                        text = language.pick("ماہانہ گراف", "Monthly"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                SegmentedButton(
                                    selected = graphPeriodMode == 1,
                                    onClick = { graphPeriodMode = 1 },
                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                                    modifier = Modifier.testTag("pos_graph_mode_daily")
                                ) {
                                    Text(
                                        text = language.pick("روزانہ (ڈیٹ وائز)", "Daily (Date-Wise)"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            val feeRate = (govtFeePercentStr.toDoubleOrNull() ?: 2.32).coerceIn(0.0, 100.0)

                            if (graphPeriodMode == 0) {
                                // Monthly Graph + KPI + Fit-to-Screen Paged Log List (Zero Scroll)
                                val activeBucket = monthlyBuckets.firstOrNull { it.monthKey == selectedGraphMonthKey } ?: monthlyBuckets.last()
                                val totalCardsCount = activeBucket.cardsCount
                                val totalGrossAmount = activeBucket.grossAmount
                                val govtFeeCut = activeBucket.govtFeeCut(feeRate)
                                val netRemainingAfterFee = activeBucket.netAfterFee(feeRate)
                                val maxCount = (monthlyBuckets.maxOfOrNull { it.cardsCount } ?: 1).coerceAtLeast(1)
                                val monthChunks = remember(monthlyBuckets) { monthlyBuckets.chunked(6) }
                                LaunchedEffect(activeBucket.monthKey, monthChunks.size) {
                                    val targetChunk = monthChunks.indexOfFirst { chunk ->
                                        chunk.any { it.monthKey == activeBucket.monthKey }
                                    }
                                    if (targetChunk >= 0) monthlyChartPage = targetChunk
                                }
                                val safeMonthChartPage = monthlyChartPage.coerceIn(0, (monthChunks.size - 1).coerceAtLeast(0))
                                val visibleMonthBars = monthChunks.getOrElse(safeMonthChartPage) { monthlyBuckets }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState())
                                        .padding(bottom = 80.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Card(
                                        modifier = Modifier.fillMaxWidth().testTag("monthly_summary_card"),
                                        shape = RoundedCornerShape(18.dp),
                                        border = BorderStroke(1.2.dp, GoldShimmer.copy(alpha = 0.65f)),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${activeBucket.fullLabel} ($totalCardsCount)",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = RationImperialGreen
                                                )
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Surface(
                                                        color = RationImperialGreen.copy(alpha = 0.12f),
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier
                                                            .clickable { graphPeriodMode = 1 }
                                                            .testTag("monthly_open_daily_btn")
                                                    ) {
                                                        Text(
                                                            text = language.pick("ڈیٹ وائز →", "Days →"),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = RationImperialGreen,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                    Surface(
                                                        color = UdharCrimson.copy(alpha = 0.10f),
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier
                                                            .clickable { showEditFeePercentDialog = true }
                                                            .testTag("edit_fee_percent_btn")
                                                    ) {
                                                        Text(
                                                            text = "${language.pick("فیس", "Fee")}: $feeRate% ✎",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = UdharCrimson,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                            }

                                            // 6-Month Chart Page Row (Fits screen width — zero horizontal scroll)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                verticalAlignment = Alignment.Bottom
                                            ) {
                                                if (monthChunks.size > 1) {
                                                    IconButton(
                                                        onClick = { monthlyChartPage = (safeMonthChartPage - 1).coerceAtLeast(0) },
                                                        enabled = safeMonthChartPage > 0,
                                                        modifier = Modifier.size(28.dp).testTag("monthly_chart_prev_btn")
                                                    ) {
                                                        Icon(Icons.Default.ChevronLeft, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                                visibleMonthBars.forEach { bucket ->
                                                    val isSelected = bucket.monthKey == activeBucket.monthKey
                                                    val ratio = (bucket.cardsCount.toFloat() / maxCount.toFloat()).coerceIn(0.08f, 1f)
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(if (isSelected) RationImperialGreen.copy(alpha = 0.14f) else Color.Transparent)
                                                            .clickable { selectedGraphMonthKey = bucket.monthKey }
                                                            .testTag("monthly_bar_${bucket.monthKey}")
                                                            .padding(horizontal = 2.dp, vertical = 3.dp)
                                                    ) {
                                                        Text("${bucket.cardsCount}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if (isSelected) RationImperialGreen else MaterialTheme.colorScheme.onSurfaceVariant)
                                                        Canvas(modifier = Modifier.size(width = 18.dp, height = 40.dp)) {
                                                            val barH = size.height * ratio
                                                            drawRoundRect(
                                                                color = if (isSelected) RationImperialGreen else SaffronSecondary.copy(alpha = 0.7f),
                                                                topLeft = Offset(0f, size.height - barH),
                                                                size = Size(size.width, barH),
                                                                cornerRadius = CornerRadius(6f, 6f)
                                                            )
                                                        }
                                                        Text(bucket.shortLabel, style = MaterialTheme.typography.labelSmall, fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium, maxLines = 1)
                                                    }
                                                }
                                                if (monthChunks.size > 1) {
                                                    IconButton(
                                                        onClick = { monthlyChartPage = (safeMonthChartPage + 1).coerceAtMost(monthChunks.lastIndex) },
                                                        enabled = safeMonthChartPage < monthChunks.lastIndex,
                                                        modifier = Modifier.size(28.dp).testTag("monthly_chart_next_btn")
                                                    ) {
                                                        Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }

                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Surface(color = RationImperialGreen.copy(alpha = 0.12f), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                                                    Column(modifier = Modifier.padding(7.dp)) {
                                                        Text(language.pick("کل اماؤنٹ", "Gross"), style = MaterialTheme.typography.labelSmall)
                                                        Text(formatPkrExact(totalGrossAmount, language), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = RationImperialGreen, maxLines = 1)
                                                    }
                                                }
                                                Surface(color = UdharCrimson.copy(alpha = 0.10f), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                                                    Column(modifier = Modifier.padding(7.dp)) {
                                                        Text(language.pick("فیس ($feeRate%)", "Fee Cut"), style = MaterialTheme.typography.labelSmall)
                                                        Text("-${formatPkrExact(govtFeeCut, language)}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = UdharCrimson, maxLines = 1)
                                                    }
                                                }
                                                Surface(color = ProfitGreen.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                                                    Column(modifier = Modifier.padding(7.dp)) {
                                                        Text(language.pick("خالص بقایا", "Net"), style = MaterialTheme.typography.labelSmall)
                                                        Text(formatPkrExact(netRemainingAfterFee, language), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = ProfitGreen, maxLines = 1)
                                                    }
                                                }
                                            }

                                            val sampleCut = PosGraphAnalytics.roundMoney2((3000.0 * feeRate) / 100.0)
                                            val sampleNet = PosGraphAnalytics.roundMoney2(3000.0 - sampleCut)
                                            Text(
                                                text = language.pick(
                                                    "1 کارڈ (3,000) × $feeRate% = ${formatPkrExact(sampleCut, language)} فیس • بقایا: ${formatPkrExact(sampleNet, language)}",
                                                    "1 Card (3,000) × $feeRate% = ${formatPkrExact(sampleCut, language)} fee • Net: ${formatPkrExact(sampleNet, language)}"
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.testTag("monthly_fee_formula_text")
                                            )
                                        }
                                    }

                                    if (activeBucket.logs.isEmpty()) {
                                        Text(
                                            text = language.pick("اس مہینے میں کوئی کارڈ انٹری نہیں", "No card logs in this month"),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(16.dp)
                                        )
                                    } else {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().testTag("monthly_cards_list"),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            activeBucket.logs.forEach { entry ->
                                                val entryFeeCut = PosGraphAnalytics.perCardGovtFeeCut(entry, feeRate)
                                                Card(
                                                    modifier = Modifier.fillMaxWidth().clickable { onOpenReceipt(entry) },
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                                ) {
                                                    Row(modifier = Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(entry.beneficiaryName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                            LtrCodeText(
                                                                text = "${entry.cardNumber.ifBlank { entry.cardUid }} • ${ReceiptFormatter.formatDateTime(entry.createdAt?.toDate()?.time ?: System.currentTimeMillis())}",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1
                                                            )
                                                        }
                                                        Column(horizontalAlignment = Alignment.End) {
                                                            Text(formatPkrExact(entry.totalAmount, language), fontWeight = FontWeight.ExtraBold, color = RationImperialGreen)
                                                            Text(
                                                                text = "${language.pick("فیس", "Fee")}: -${formatPkrExact(entryFeeCut, language)}",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = UdharCrimson,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                // Daily / Date-Wise Graph + 7-Day Window + Fit-to-Screen Paged Card List
                                val resolvedDateKey = remember(dailyBuckets, selectedGraphDateKey, currentDateKey) {
                                    PosGraphAnalytics.resolveSelectedDateKey(
                                        dailyBuckets = dailyBuckets,
                                        currentSelectedDateKey = selectedGraphDateKey,
                                        todayDateKey = currentDateKey
                                    )
                                }
                                val activeDailyBucket = remember(dailyBuckets, resolvedDateKey, rationBills) {
                                    dailyBuckets.firstOrNull { it.dateKey == resolvedDateKey }
                                        ?: PosGraphAnalytics.buildFallbackDailyBucket(resolvedDateKey, rationBills)
                                }
                                val dailyMaxCount = remember(dailyBuckets) {
                                    (dailyBuckets.maxOfOrNull { it.cardsCount } ?: 1).coerceAtLeast(1)
                                }
                                val activeDaysInMonth = remember(dailyBuckets) {
                                    dailyBuckets.filter { it.cardsCount > 0 }.asReversed()
                                }
                                val dayChunks = remember(dailyBuckets) { dailyBuckets.chunked(7) }
                                LaunchedEffect(activeDailyBucket.dateKey, dayChunks.size) {
                                    val foundChunk = dayChunks.indexOfFirst { chunk ->
                                        chunk.any { it.dateKey == activeDailyBucket.dateKey }
                                    }
                                    if (foundChunk >= 0) dailyChartPage = foundChunk
                                }
                                val safeDailyChartPage = dailyChartPage.coerceIn(0, (dayChunks.size - 1).coerceAtLeast(0))
                                val visibleDayBars = dayChunks.getOrElse(safeDailyChartPage) { dailyBuckets }

                                val stepDateByDays: (Int) -> Unit = { deltaDays ->
                                    val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                                    val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)
                                    val cal = Calendar.getInstance().apply {
                                        time = runCatching { keyFmt.parse(activeDailyBucket.dateKey) }.getOrNull() ?: Date()
                                        add(Calendar.DAY_OF_MONTH, deltaDays)
                                    }
                                    selectedGraphMonthKey = monthFmt.format(cal.time)
                                    selectedGraphDateKey = keyFmt.format(cal.time)
                                }

                                val openNativeDatePicker: () -> Unit = {
                                    val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                                    val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)
                                    val cal = Calendar.getInstance().apply {
                                        time = runCatching { keyFmt.parse(activeDailyBucket.dateKey) }.getOrNull() ?: Date()
                                    }
                                    DatePickerDialog(
                                        context,
                                        { _, year, month, dayOfMonth ->
                                            val pickedCal = Calendar.getInstance().apply {
                                                set(Calendar.YEAR, year)
                                                set(Calendar.MONTH, month)
                                                set(Calendar.DAY_OF_MONTH, dayOfMonth)
                                            }
                                            selectedGraphMonthKey = monthFmt.format(pickedCal.time)
                                            selectedGraphDateKey = keyFmt.format(pickedCal.time)
                                        },
                                        cal.get(Calendar.YEAR),
                                        cal.get(Calendar.MONTH),
                                        cal.get(Calendar.DAY_OF_MONTH)
                                    ).show()
                                }

                                val dailyCardsCount = activeDailyBucket.cardsCount
                                val dailyGrossAmount = activeDailyBucket.grossAmount
                                val dailyGovtFeeCut = activeDailyBucket.govtFeeCut(feeRate)
                                val dailyServiceFee = activeDailyBucket.serviceFeeTotal
                                val dailyNetAmount = activeDailyBucket.netAfterFee(feeRate)
                                val activeMonthLabel = monthlyBuckets.firstOrNull { it.monthKey == activeDailyBucket.monthKey }?.fullLabel
                                    ?: activeDailyBucket.monthKey

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState())
                                        .padding(bottom = 80.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Card(
                                        modifier = Modifier.fillMaxWidth().testTag("daily_summary_card"),
                                        shape = RoundedCornerShape(18.dp),
                                        border = BorderStroke(1.2.dp, GoldShimmer.copy(alpha = 0.65f)),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            // Date Controls & Fee Badge
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    IconButton(
                                                        onClick = { stepDateByDays(-1) },
                                                        modifier = Modifier.size(32.dp).testTag("daily_prev_day_btn")
                                                    ) {
                                                        Icon(
                                                            Icons.Default.ChevronLeft,
                                                            contentDescription = language.pick("پچھلا دن", "Previous Day"),
                                                            tint = RationImperialGreen
                                                        )
                                                    }
                                                    Column(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .clickable { openNativeDatePicker() }
                                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                                            .testTag("daily_selected_date_header")
                                                    ) {
                                                        LtrCodeText(
                                                            text = activeDailyBucket.fullLabel + if (activeDailyBucket.dateKey == currentDateKey) language.pick(" (آج)", " (Today)") else "",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = RationImperialGreen,
                                                            maxLines = 1
                                                        )
                                                        Text(
                                                            text = "$activeMonthLabel • ${language.pick("کارڈ: $dailyCardsCount", "Cards: $dailyCardsCount")}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = { stepDateByDays(1) },
                                                        modifier = Modifier.size(32.dp).testTag("daily_next_day_btn")
                                                    ) {
                                                        Icon(
                                                            Icons.Default.ChevronRight,
                                                            contentDescription = language.pick("اگلا دن", "Next Day"),
                                                            tint = RationImperialGreen
                                                        )
                                                    }
                                                }

                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Surface(
                                                        color = RationImperialGreen.copy(alpha = 0.12f),
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier
                                                            .clickable { openNativeDatePicker() }
                                                            .testTag("daily_pick_date_btn")
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = RationImperialGreen, modifier = Modifier.size(14.dp))
                                                            Text(
                                                                text = language.pick("تاریخ", "Date"),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.Bold,
                                                                color = RationImperialGreen
                                                            )
                                                        }
                                                    }
                                                    Surface(
                                                        color = UdharCrimson.copy(alpha = 0.10f),
                                                        shape = RoundedCornerShape(8.dp),
                                                        modifier = Modifier
                                                            .clickable { showEditFeePercentDialog = true }
                                                            .testTag("daily_edit_fee_percent_btn")
                                                    ) {
                                                        Text(
                                                            text = "$feeRate% ✎",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = UdharCrimson,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                                                        )
                                                    }
                                                }
                                            }

                                            // 7-Day Window Bar Chart (Fits screen width — zero horizontal scroll)
                                            Row(
                                                modifier = Modifier.fillMaxWidth().testTag("daily_bar_chart"),
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                verticalAlignment = Alignment.Bottom
                                            ) {
                                                if (dayChunks.size > 1) {
                                                    IconButton(
                                                        onClick = { dailyChartPage = (safeDailyChartPage - 1).coerceAtLeast(0) },
                                                        enabled = safeDailyChartPage > 0,
                                                        modifier = Modifier.size(26.dp).testTag("daily_chart_prev_btn")
                                                    ) {
                                                        Icon(Icons.Default.ChevronLeft, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    }
                                                }
                                                visibleDayBars.forEach { bucket ->
                                                    val isSelected = bucket.dateKey == activeDailyBucket.dateKey
                                                    val hasCards = bucket.cardsCount > 0
                                                    val ratio = if (hasCards) {
                                                        (bucket.cardsCount.toFloat() / dailyMaxCount.toFloat()).coerceIn(0.16f, 1f)
                                                    } else {
                                                        0.07f
                                                    }
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 48.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(
                                                                when {
                                                                    isSelected -> RationImperialGreen.copy(alpha = 0.16f)
                                                                    hasCards -> SaffronSecondary.copy(alpha = 0.08f)
                                                                    else -> Color.Transparent
                                                                }
                                                            )
                                                            .clickable { selectedGraphDateKey = bucket.dateKey }
                                                            .testTag("daily_bar_${bucket.dateKey}")
                                                            .padding(horizontal = 2.dp, vertical = 2.dp)
                                                    ) {
                                                        Text(
                                                            text = "${bucket.cardsCount}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = if (isSelected || hasCards) FontWeight.Bold else FontWeight.Normal,
                                                            color = when {
                                                                isSelected -> RationImperialGreen
                                                                hasCards -> MaterialTheme.colorScheme.onSurface
                                                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                                            }
                                                        )
                                                        Canvas(modifier = Modifier.size(width = 16.dp, height = 34.dp)) {
                                                            val barH = size.height * ratio
                                                            drawRoundRect(
                                                                color = when {
                                                                    isSelected -> RationImperialGreen
                                                                    hasCards -> SaffronSecondary.copy(alpha = 0.85f)
                                                                    else -> Color.Gray.copy(alpha = 0.25f)
                                                                },
                                                                topLeft = Offset(0f, size.height - barH),
                                                                size = Size(size.width, barH),
                                                                cornerRadius = CornerRadius(6f, 6f)
                                                            )
                                                        }
                                                        Text(
                                                            text = bucket.dayOfMonthLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                                            color = if (isSelected) RationImperialGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                if (dayChunks.size > 1) {
                                                    IconButton(
                                                        onClick = { dailyChartPage = (safeDailyChartPage + 1).coerceAtMost(dayChunks.lastIndex) },
                                                        enabled = safeDailyChartPage < dayChunks.lastIndex,
                                                        modifier = Modifier.size(26.dp).testTag("daily_chart_next_btn")
                                                    ) {
                                                        Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    }
                                                }
                                            }

                                            // Quick Jump Chips for Active Days (FlowRow — zero horizontal scroll)
                                            if (activeDaysInMonth.isNotEmpty()) {
                                                val displayActiveDays = if (activeDaysInMonth.size <= 6) {
                                                    activeDaysInMonth
                                                } else {
                                                    val selIdx = activeDaysInMonth.indexOfFirst { it.dateKey == activeDailyBucket.dateKey }.coerceAtLeast(0)
                                                    val startIdx = (selIdx - 2).coerceIn(0, activeDaysInMonth.size - 6)
                                                    activeDaysInMonth.subList(startIdx, startIdx + 6)
                                                }
                                                FlowRow(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    displayActiveDays.forEach { dayBucket ->
                                                        val isSel = dayBucket.dateKey == activeDailyBucket.dateKey
                                                        FilterChip(
                                                            selected = isSel,
                                                            onClick = { selectedGraphDateKey = dayBucket.dateKey },
                                                            label = {
                                                                LtrCodeText(
                                                                    text = "${dayBucket.shortLabel} (${dayBucket.cardsCount})",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = if (isSel) Color.White else MaterialTheme.colorScheme.onSurface
                                                                )
                                                            },
                                                            colors = FilterChipDefaults.filterChipColors(
                                                                selectedContainerColor = RationImperialGreen,
                                                                selectedLabelColor = Color.White,
                                                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                                            ),
                                                            modifier = Modifier.height(30.dp).testTag("daily_chip_${dayBucket.dateKey}")
                                                        )
                                                    }
                                                }
                                            }

                                            // 2x2 Summary KPI Grid for Selected Date (Cards, Gross, Fee Cut, Net — exact 2-decimal PKR)
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Surface(color = RationAmberGold.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                                                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                                        Text(language.pick("کارڈ تعداد", "Cards Done"), style = MaterialTheme.typography.labelSmall)
                                                        Text(
                                                            text = "$dailyCardsCount ${language.pick("کارڈ", "Cards")}",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = EmeraldPrimaryDark,
                                                            maxLines = 1,
                                                            modifier = Modifier.testTag("daily_summary_cards_count")
                                                        )
                                                    }
                                                }
                                                Surface(color = RationImperialGreen.copy(alpha = 0.12f), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                                                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                                        Text(language.pick("کل پیسے", "Total Amount"), style = MaterialTheme.typography.labelSmall)
                                                        Text(
                                                            text = formatPkrExact(dailyGrossAmount, language),
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = RationImperialGreen,
                                                            maxLines = 1,
                                                            modifier = Modifier.testTag("daily_summary_total_amount")
                                                        )
                                                    }
                                                }
                                            }
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Surface(color = UdharCrimson.copy(alpha = 0.10f), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                                                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                                        Text(language.pick("فیس کٹوتی ($feeRate%)", "Fee Cut ($feeRate%)"), style = MaterialTheme.typography.labelSmall)
                                                        Text(
                                                            text = "-${formatPkrExact(dailyGovtFeeCut, language)}",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = UdharCrimson,
                                                            maxLines = 1,
                                                            modifier = Modifier.testTag("daily_summary_fee_cut")
                                                        )
                                                        if (dailyServiceFee > 0.0) {
                                                            Text(
                                                                text = language.pick("سروس فیس: ${formatPkrExact(dailyServiceFee, language)}", "Service Fee: ${formatPkrExact(dailyServiceFee, language)}"),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = UdharCrimson,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                }
                                                Surface(color = ProfitGreen.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                                                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                                        Text(language.pick("خالص رقم", "Net Amount"), style = MaterialTheme.typography.labelSmall)
                                                        Text(
                                                            text = formatPkrExact(dailyNetAmount, language),
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = ProfitGreen,
                                                            maxLines = 1,
                                                            modifier = Modifier.testTag("daily_summary_net_amount")
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Text(
                                        text = language.pick(
                                            "${activeDailyBucket.fullLabel} کے کارڈز ($dailyCardsCount)",
                                            "Cards on ${activeDailyBucket.fullLabel} ($dailyCardsCount)"
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )

                                    if (activeDailyBucket.logs.isEmpty()) {
                                        Card(
                                            modifier = Modifier.fillMaxWidth().testTag("daily_empty_state"),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                        ) {
                                            Column(
                                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                                verticalArrangement = Arrangement.Center,
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Icon(Icons.Default.CreditCard, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(28.dp))
                                                Spacer(Modifier.size(4.dp))
                                                Text(
                                                    text = language.pick(
                                                        "${activeDailyBucket.fullLabel} کو کوئی کارڈ انٹری نہیں ہوئی",
                                                        "No cards recorded on ${activeDailyBucket.fullLabel}"
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    textAlign = TextAlign.Center,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(Modifier.size(6.dp))
                                                OutlinedButton(onClick = { graphStep = 1 }) {
                                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.size(4.dp))
                                                    Text(language.pick("فوری کارڈ اندراج کریں", "Log a Card Now"))
                                                }
                                            }
                                        }
                                    } else {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().testTag("daily_cards_list"),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            activeDailyBucket.logs.forEach { entry ->
                                                val entryFeeCut = PosGraphAnalytics.perCardGovtFeeCut(entry, feeRate)
                                                val entryTime = PosGraphAnalytics.formatTimeAmPm(entry.createdAt?.toDate()?.time ?: 0L)
                                                val cardCode = entry.cardNumber.ifBlank { entry.cardUid.ifBlank { entry.billNumber } }
                                                Card(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable { onOpenReceipt(entry) }
                                                        .testTag("daily_card_item_${entry.id}"),
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                            Text(
                                                                text = entry.beneficiaryName.ifBlank { language.pick("نامعلوم صارف", "Unknown Holder") },
                                                                fontWeight = FontWeight.Bold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            LtrCodeText(
                                                                text = listOfNotNull(
                                                                    cardCode.takeIf { it.isNotBlank() },
                                                                    entry.cnic.takeIf { it.isNotBlank() },
                                                                    entryTime
                                                                ).joinToString(" • "),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        Column(horizontalAlignment = Alignment.End) {
                                                            Text(
                                                                text = formatPkrExact(entry.totalAmount, language),
                                                                fontWeight = FontWeight.ExtraBold,
                                                                color = RationImperialGreen
                                                            )
                                                            Text(
                                                                text = buildString {
                                                                    append(language.pick("فیس: ", "Fee: "))
                                                                    append("-${formatPkrExact(entryFeeCut, language)}")
                                                                    if (entry.feeDeduction > 0.0) {
                                                                        append(" (+${formatPkrExact(entry.feeDeduction, language)})")
                                                                    }
                                                                },
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = UdharCrimson,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    RationCardTab.ITEMS -> {
                        Surface(
                            color = RationImperialGreen.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RationImperialGreen.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = language.pick(
                                    "اسٹاک اور POS کی مشترکہ لسٹ (${rationItems.size} اشیاء) — دونوں جگہ ایک جیسا ڈیٹا",
                                    "Unified Stock & POS Catalog (${rationItems.size} items) — Auto-synced"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = RationImperialGreen,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = catalogSearchQuery,
                                onValueChange = {
                                    catalogSearchQuery = it
                                    catalogPage = 0
                                },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                placeholder = { Text(language.pick("تلاش کریں...", "Search items...")) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = { showAddItemDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = RationImperialGreen)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(4.dp))
                                Text(language.pick("نئی چیز", "Add"))
                            }
                        }
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag("ration_catalog_list"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredCatalogItems, key = { it.id }) { item ->
                                val linkedProd = productsById[item.id]
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(11.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.nameUrdu.ifBlank { item.nameEnglish }, fontWeight = FontWeight.Bold)
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${formatPkr(item.price, language)} / ${unitLabel(item.unit, language)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = RationImperialGreen,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (linkedProd != null) {
                                                    Text(
                                                        text = "• ${language.pick("اسٹاک", "Stock")}: ${formatQty(linkedProd.stockQty)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (linkedProd.isOutOfStock()) UdharCrimson else ProfitGreen,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                        Row {
                                            IconButton(onClick = { editingItem = item }) { Icon(Icons.Default.PriceChange, contentDescription = language.pick("ریٹ ایڈیٹ کریں", "Edit Rate")) }
                                            IconButton(onClick = { deletingItem = item }) { Icon(Icons.Default.Delete, contentDescription = language.pick("آئٹم حذف کریں", "Delete Item"), tint = UdharCrimson) }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    RationCardTab.HISTORY -> {
                        OutlinedTextField(
                            value = historySearch,
                            onValueChange = {
                                historySearch = it
                                historyPage = 0
                            },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            placeholder = { Text(language.pick("نام، کارڈ یا بل نمبر تلاش کریں...", "Search history...")) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag("ration_history_list"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredHistory, key = { it.id }) { bill ->
                                Card(
                                    modifier = Modifier.fillMaxWidth().clickable { onOpenReceipt(bill) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(11.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(bill.beneficiaryName, fontWeight = FontWeight.Bold)
                                            val historyMeta = buildString {
                                                append(bill.billNumber)
                                                if (bill.cardNumber.isNotBlank()) append(" • ${bill.cardNumber}")
                                                append(" • ")
                                                append(ReceiptFormatter.formatDateTime(bill.createdAt?.toDate()?.time ?: System.currentTimeMillis()))
                                            }
                                            LtrCodeText(
                                                text = historyMeta,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (bill.note.isNotBlank()) {
                                                Text(bill.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(formatPkrExact(bill.totalAmount, language), fontWeight = FontWeight.Bold, color = RationImperialGreen)
                                            IconButton(onClick = { editingBill = bill }) {
                                                Icon(
                                                    imageVector = Icons.Default.Edit,
                                                    contentDescription = language.pick("بل ایڈٹ کریں", "Edit Bill"),
                                                    tint = SaffronSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val billBeingEdited = editingBill
    if (billBeingEdited != null) {
        var editName by remember(billBeingEdited) { mutableStateOf(billBeingEdited.beneficiaryName) }
        var editCardNo by remember(billBeingEdited) { mutableStateOf(billBeingEdited.cardNumber) }
        var editTotalStr by remember(billBeingEdited) { mutableStateOf(billBeingEdited.totalAmount.toLong().toString()) }
        var editQuotaStr by remember(billBeingEdited) { mutableStateOf(billBeingEdited.subsidyLimit.toLong().toString()) }
        var editFeeStr by remember(billBeingEdited) { mutableStateOf(billBeingEdited.feeDeduction.toLong().toString()) }
        var editMonths by remember(billBeingEdited) {
            val detectedMonths = when {
                billBeingEdited.note.contains("3 مہین") -> 3
                billBeingEdited.note.contains("2 مہین") -> 2
                billBeingEdited.totalAmount > 4500.0 -> ((billBeingEdited.totalAmount / 2900.0).toInt()).coerceIn(1, 6)
                else -> 1
            }
            mutableIntStateOf(detectedMonths)
        }
        var editCashTopUpStr by remember(billBeingEdited) { mutableStateOf(billBeingEdited.cashTopUp.toLong().toString()) }
        var editNote by remember(billBeingEdited) { mutableStateOf(billBeingEdited.note) }

        AlertDialog(
            onDismissRequest = { editingBill = null },
            title = { Text(language.pick("راشن کارڈ بل ایڈٹ کریں", "Edit Ration Card Bill")) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editName, onValueChange = { editName = it }, label = { Text(language.pick("صارف کا نام", "Beneficiary Name")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    LtrCodeOutlinedTextField(value = editCardNo, onValueChange = { editCardNo = it }, label = language.pick("کارڈ نمبر", "Card Number"), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(language.pick("مہینے:", "Months:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        listOf(1, 2, 3).forEach { m ->
                            FilterChip(
                                selected = editMonths == m,
                                onClick = {
                                    editMonths = m
                                    val q = editQuotaStr.toDoubleOrNull() ?: 3000.0
                                    val f = editFeeStr.toDoubleOrNull() ?: 100.0
                                    val netMulti = ((q - f).coerceAtLeast(0.0)) * m
                                    val curTot = editTotalStr.toDoubleOrNull() ?: 0.0
                                    editCashTopUpStr = (curTot - netMulti).coerceAtLeast(0.0).toLong().toString()
                                },
                                label = { Text(language.pick("$m مہینہ", "$m Mo"), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = editTotalStr,
                        onValueChange = { raw ->
                            val clean = raw.filter { c -> c.isDigit() || c == '.' }
                            editTotalStr = clean
                            val newTot = clean.toDoubleOrNull() ?: 0.0
                            val q = editQuotaStr.toDoubleOrNull() ?: 3000.0
                            val f = editFeeStr.toDoubleOrNull() ?: 100.0
                            val netAllowance = ((q - f).coerceAtLeast(0.0)) * editMonths
                            editCashTopUpStr = (newTot - netAllowance).coerceAtLeast(0.0).toLong().toString()
                        },
                        label = { Text(language.pick("کل بل رقم", "Total Bill Amount")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = editQuotaStr, onValueChange = { editQuotaStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(language.pick("ماہانہ کوٹہ", "Quota")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = editFeeStr, onValueChange = { editFeeStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(language.pick("فیس", "Fee")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = editCashTopUpStr, onValueChange = { editCashTopUpStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(language.pick("اضافی نقد رقم", "Cash Top-Up")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = editNote, onValueChange = { editNote = it }, label = { Text(language.pick("نوٹ / تفصیل", "Note")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val targetBill = billBeingEdited
                        val newTot = editTotalStr.toDoubleOrNull() ?: targetBill.totalAmount
                        val newQ = editQuotaStr.toDoubleOrNull() ?: targetBill.subsidyLimit
                        val newF = editFeeStr.toDoubleOrNull() ?: targetBill.feeDeduction
                        val cashOverride = editCashTopUpStr.toDoubleOrNull()
                        editingBill = null
                        onUpdateRationBill(
                            targetBill,
                            newTot,
                            newQ,
                            newF,
                            editName.ifBlank { targetBill.beneficiaryName },
                            editCardNo,
                            editNote,
                            editMonths,
                            cashOverride
                        ) { }
                    }
                ) { Text(language.pick("اپڈیٹ محفوظ کریں", "Save Changes")) }
            },
            dismissButton = {
                TextButton(onClick = { editingBill = null }) { Text(language.pick("منسوخ", "Cancel")) }
            }
        )
    }

    if (showAddItemDialog || editingItem != null) {
        var nameUrdu by remember(editingItem?.id) { mutableStateOf(editingItem?.nameUrdu ?: "") }
        var nameEnglish by remember(editingItem?.id) { mutableStateOf(editingItem?.nameEnglish ?: "") }
        var lastAutoEnglish by remember(editingItem?.id) { mutableStateOf(editingItem?.nameEnglish ?: "") }
        var unit by remember(editingItem?.id) { mutableStateOf(editingItem?.unit ?: "kg") }
        var priceStr by remember(editingItem?.id) { mutableStateOf(editingItem?.price?.toLong()?.toString() ?: "") }
        val duplicateMatch = remember(nameUrdu, nameEnglish, rationItems, editingItem?.id) {
            CatalogNameMatcher.findDuplicateRationItem(
                items = rationItems,
                candidateUrdu = nameUrdu,
                candidateEnglish = nameEnglish,
                excludeId = editingItem?.id
            )
        }
        AlertDialog(
            onDismissRequest = { showAddItemDialog = false; editingItem = null },
            title = { Text(if (editingItem == null) language.pick("نئی چیز شامل کریں", "Add Item") else language.pick("ریٹ ایڈیٹ کریں", "Edit Rate")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameUrdu,
                        onValueChange = { newUrdu ->
                            nameUrdu = newUrdu
                            if (nameEnglish.isBlank() || nameEnglish == lastAutoEnglish) {
                                val auto = UrduEnglishTransliterator.transliterateOrTranslate(newUrdu)
                                lastAutoEnglish = auto
                                nameEnglish = auto
                            }
                        },
                        label = { Text("اردو نام*") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = nameEnglish,
                        onValueChange = { nameEnglish = it },
                        label = { Text("انگلش نام") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (duplicateMatch != null) {
                        Surface(
                            color = SaffronSecondary.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, SaffronSecondary.copy(alpha = 0.7f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WarningAmber,
                                        contentDescription = null,
                                        tint = SaffronSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = language.pick(
                                            "یہ آئٹم پہلے سے موجود ہے — محفوظ کرنے پر خودکار مرج ہو جائے گا!",
                                            "Already exists — saving will auto-merge into it!"
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = SaffronSecondary
                                    )
                                }
                                Text(
                                    text = "${duplicateMatch.nameUrdu.ifBlank { duplicateMatch.nameEnglish }} • ${formatPkr(duplicateMatch.price, language)} / ${unitLabel(duplicateMatch.unit, language)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                FilledTonalButton(
                                    onClick = {
                                        showAddItemDialog = false
                                        editingItem = duplicateMatch
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = language.pick(
                                            "موجودہ آئٹم کھولیں",
                                            "Open Existing Item"
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = priceStr, onValueChange = { priceStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("قیمت*") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("یونٹ") }, singleLine = true, modifier = Modifier.weight(0.9f))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val p = priceStr.toDoubleOrNull() ?: 0.0
                        if (nameUrdu.isNotBlank()) {
                            onSaveRationItem(editingItem?.id, nameUrdu, nameEnglish, unit, p, editingItem?.sortOrder ?: (rationItems.size + 1))
                            showAddItemDialog = false
                            editingItem = null
                        }
                    },
                    enabled = nameUrdu.isNotBlank() && priceStr.toDoubleOrNull() != null
                ) {
                    Text(
                        if (duplicateMatch != null) language.pick("مرج اور محفوظ کریں", "Merge & Save")
                        else language.pick("محفوظ کریں", "Save")
                    )
                }
            },
            dismissButton = { TextButton(onClick = { showAddItemDialog = false; editingItem = null }) { Text(language.pick("منسوخ", "Cancel")) } }
        )
    }

    val itemPendingDelete = deletingItem
    if (itemPendingDelete != null) {
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            title = {
                Text(
                    text = language.pick(
                        "آئٹم POS اور اسٹاک سے حذف کریں؟",
                        "Delete Item from POS & Stock?"
                    ),
                    fontWeight = FontWeight.Bold,
                    color = UdharCrimson
                )
            },
            text = {
                Text(
                    text = language.pick(
                        "\"${itemPendingDelete.nameUrdu.ifBlank { itemPendingDelete.nameEnglish }}\" کو حذف کرنے کے بعد یہ POS اور اسٹاک دونوں جگہ سے مستقل ختم ہو جائے گا۔",
                        "\"${itemPendingDelete.nameEnglish.ifBlank { itemPendingDelete.nameUrdu }}\" will be permanently removed from both POS and Stock."
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteRationItem(itemPendingDelete.id)
                        deletingItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = UdharCrimson)
                ) {
                    Text(language.pick("حذف کریں", "Delete"))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingItem = null }) {
                    Text(language.pick("منسوخ", "Cancel"))
                }
            }
        )
    }

    if (showProgramInfoDialog) {
        AlertDialog(
            onDismissRequest = { showProgramInfoDialog = false },
            title = { Text(language.pick("POS کارڈ معلومات", "POS Card Info")) },
            text = { Text(language.pick("ایک کارڈ پر 1، 2 یا 3 مہینے کا راشن منتخب کیا جا سکتا ہے اور ریکارڈ میں ہر بل کو ایڈٹ کر کے رقم یا نقد/کارڈ کی تقسیم بدلی جا سکتی ہے۔ ہیلپ لائن: 1105", "Select 1, 2, or 3 ration months on a single card and edit any saved bill from History to adjust total amount or cash top-up. Helpline: 1105")) },
            confirmButton = { Button(onClick = { showProgramInfoDialog = false }) { Text(language.pick("ٹھیک ہے", "OK")) } }
        )
    }

    if (showEditFeePercentDialog) {
        var tempFeeStr by remember(showEditFeePercentDialog) { mutableStateOf(govtFeePercentStr) }
        val previewRate = (tempFeeStr.toDoubleOrNull() ?: 2.32).coerceIn(0.0, 100.0)
        val previewCut = PosGraphAnalytics.roundMoney2((3000.0 * previewRate) / 100.0)
        val previewNet = PosGraphAnalytics.roundMoney2(3000.0 - previewCut)
        AlertDialog(
            onDismissRequest = { showEditFeePercentDialog = false },
            title = { Text(language.pick("فیس کٹوتی شرح (%)", "Govt / POS Fee Rate (%)"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tempFeeStr,
                        onValueChange = { raw -> tempFeeStr = raw.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text(language.pick("فیس فیصد (%)", "Fee Percentage (%)")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("fee_percent_dialog_input")
                    )
                    Text(
                        text = language.pick(
                            "3,000 روپے کے 1 کارڈ پر $previewRate% = ${formatPkrExact(previewCut, language)} • خالص: ${formatPkrExact(previewNet, language)}",
                            "Per Rs. 3,000 card @ $previewRate% = ${formatPkrExact(previewCut, language)} • Net: ${formatPkrExact(previewNet, language)}"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = RationImperialGreen
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = (tempFeeStr.toDoubleOrNull() ?: 2.32).coerceIn(0.0, 100.0)
                        govtFeePercentStr = parsed.toString()
                        showEditFeePercentDialog = false
                    }
                ) {
                    Text(language.pick("محفوظ کریں", "Apply"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditFeePercentDialog = false }) {
                    Text(language.pick("منسوخ", "Cancel"))
                }
            }
        )
    }
}
