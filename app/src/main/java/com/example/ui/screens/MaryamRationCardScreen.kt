package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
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
import com.example.data.Customer
import com.example.data.MaryamRationCatalogData
import com.example.data.Product
import com.example.data.RationCardBill
import com.example.data.RationCardItem
import com.example.data.RationCartItem
import com.example.i18n.AppLanguage
import com.example.i18n.formatPkr
import com.example.i18n.formatQty
import com.example.i18n.pick
import com.example.i18n.unitLabel
import com.example.services.NfcHardwareStatus
import com.example.services.NfcRationCardReader
import com.example.services.ReceiptFormatter
import com.example.services.ScannedNfcCard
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

data class MonthlyCardBucket(
    val monthKey: String,
    val shortLabel: String,
    val fullLabel: String,
    val logs: List<RationCardBill>
)

private val QUICK_SERVICE_FEE_PRESETS = listOf(0L, 50L, 100L, 150L, 200L)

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
    onOpenLowStockReport: () -> Unit = {}
) {
    val context = LocalContext.current
    val nfcStatus = remember(context) {
        runCatching { NfcRationCardReader.checkHardwareStatus(context) }.getOrDefault(NfcHardwareStatus.NOT_SUPPORTED)
    }
    val currentMonthKey = remember { SimpleDateFormat("yyyy-MM", Locale.US).format(Date()) }

    var posMode by remember { mutableStateOf(PosCardMode.MARYAM_RATION) }
    var activeTab by remember { mutableStateOf(RationCardTab.BILL) }
    // Sub-views inside BILL and GRAPH tabs keep each screen within one mobile viewport
    var billStep by remember { mutableIntStateOf(0) } // 0 = Card & Quota, 1 = Items & Cart
    var graphStep by remember { mutableIntStateOf(0) } // 0 = Graph & Summary, 1 = Quick Log NFC
    var showCartModal by remember { mutableStateOf(false) }

    var cardUid by remember { mutableStateOf("") }
    var cardNumber by remember { mutableStateOf("") }
    var beneficiaryName by remember { mutableStateOf("") }
    var cnic by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var subsidyLimitStr by remember { mutableStateOf("3000") }
    var feeDeductionStr by remember { mutableStateOf("100") }
    var selectedMonths by remember { mutableIntStateOf(1) }
    var note by remember { mutableStateOf("") }
    var scannedViaNfc by remember { mutableStateOf(false) }

    var quickLogName by remember { mutableStateOf("") }
    var quickLogCardNo by remember { mutableStateOf("") }
    var quickLogAmountStr by remember { mutableStateOf("3000") }
    var govtFeePercentStr by remember { mutableStateOf("2.32") }
    var selectedGraphMonthKey by remember { mutableStateOf(currentMonthKey) }

    var generalCustomerName by remember { mutableStateOf("") }
    var generalCardDigits by remember { mutableStateOf("") }
    var generalAmountStr by remember { mutableStateOf("") }
    var generalReferenceNote by remember { mutableStateOf("") }

    var cartItems by remember { mutableStateOf<List<RationCartItem>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var catalogSearchQuery by remember { mutableStateOf("") }
    var historySearch by remember { mutableStateOf("") }

    var editingItem by remember { mutableStateOf<RationCardItem?>(null) }
    var showAddItemDialog by remember { mutableStateOf(false) }
    var editingCartPriceItem by remember { mutableStateOf<RationCartItem?>(null) }
    var editingBill by remember { mutableStateOf<RationCardBill?>(null) }
    var showProgramInfoDialog by remember { mutableStateOf(false) }
    var nameAutoFilledFromCard by remember { mutableStateOf(false) }

    LaunchedEffect(scannedNfcCard?.scannedAtMs) {
        val card = scannedNfcCard ?: return@LaunchedEffect
        cardUid = card.uidHex
        scannedViaNfc = true

        val detectedNum = when {
            card.maskedPan.isNotBlank() -> card.maskedPan
            card.suggestedCardNumber.isNotBlank() -> card.suggestedCardNumber.take(60)
            card.ndefText.isNotBlank() -> card.ndefText.take(60)
            else -> card.uidHex
        }
        if (detectedNum.isNotBlank()) {
            cardNumber = detectedNum
            quickLogCardNo = detectedNum
            generalCardDigits = detectedNum
        }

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

        if (resolvedName.isNotBlank()) {
            beneficiaryName = resolvedName
            quickLogName = resolvedName
            generalCustomerName = resolvedName
            nameAutoFilledFromCard = true
        } else {
            beneficiaryName = ""
            quickLogName = ""
            generalCustomerName = ""
            nameAutoFilledFromCard = false
        }

        if (resolvedCnic.isNotBlank()) {
            cnic = resolvedCnic
        }
        if (prevBill?.phone?.isNotBlank() == true) {
            phone = prevBill.phone
        }
    }

    val alreadyUsedThisMonth = remember(cardUid, cnic, cardNumber, rationBills, currentMonthKey) {
        val keyUid = cardUid.trim()
        val keyCnic = cnic.trim()
        val keyCard = cardNumber.trim()
        if (keyUid.isBlank() && keyCnic.isBlank() && keyCard.isBlank()) 0.0
        else rationBills.filter { bill ->
            !bill.note.contains(QUICK_SCAN_TAG) && bill.monthKey == currentMonthKey && (
                (keyUid.isNotBlank() && bill.cardUid.equals(keyUid, ignoreCase = true)) ||
                    (keyCnic.isNotBlank() && bill.cnic.equals(keyCnic, ignoreCase = true)) ||
                    (keyCard.isNotBlank() && bill.cardNumber.equals(keyCard, ignoreCase = true))
                )
        }.sumOf { it.subsidyUsed }
    }

    val matchedManualBeneficiary = remember(cnic, cardNumber, beneficiaryName, rationBills) {
        val keyCnic = cnic.trim()
        val keyCard = cardNumber.trim()
        if (beneficiaryName.isNotBlank() || (keyCnic.length < 5 && keyCard.length < 4)) null
        else rationBills.firstOrNull { bill ->
            (keyCnic.length >= 5 && bill.cnic.equals(keyCnic, ignoreCase = true)) ||
                (keyCard.length >= 4 && bill.cardNumber.equals(keyCard, ignoreCase = true))
        }
    }

    val monthlyBuckets = remember(rationBills, language) {
        val keyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val shortFmt = SimpleDateFormat("MMM", Locale.US)
        val fullFmt = SimpleDateFormat("MMMM yyyy", Locale.US)
        val byMonth = rationBills.groupBy { it.monthKey }
        (11 downTo 0).map { offset ->
            val cal = Calendar.getInstance().apply { add(Calendar.MONTH, -offset) }
            val mKey = keyFmt.format(cal.time)
            MonthlyCardBucket(
                monthKey = mKey,
                shortLabel = shortFmt.format(cal.time),
                fullLabel = fullFmt.format(cal.time),
                logs = byMonth[mKey].orEmpty()
            )
        }
    }

    val subsidyLimit = (subsidyLimitStr.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 1_000_000.0)
    val feeDeduction = (feeDeductionStr.toDoubleOrNull() ?: 0.0).coerceIn(0.0, subsidyLimit)
    val perMonthNetRation = (subsidyLimit - feeDeduction).coerceAtLeast(0.0)
    val netRationValue = (perMonthNetRation * selectedMonths).coerceAtLeast(0.0)
    val availableAllowance = (netRationValue - alreadyUsedThisMonth).coerceAtLeast(0.0)
    val cartTotal = cartItems.sumOf { it.lineTotal }
    val subsidyDeducted = cartTotal.coerceAtMost(availableAllowance)
    val extraCashNeeded = (cartTotal - subsidyDeducted).coerceAtLeast(0.0)

    val filteredItems = remember(rationItems, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) rationItems
        else rationItems.filter { it.nameUrdu.lowercase().contains(q) || it.nameEnglish.lowercase().contains(q) }
    }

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

    fun addOrIncrementCart(item: RationCardItem, delta: Double = 1.0) {
        val existingIdx = cartItems.indexOfFirst { it.item.id == item.id }
        cartItems = if (existingIdx >= 0) {
            val mut = cartItems.toMutableList()
            val cur = mut[existingIdx]
            val nextQty = cur.quantity + delta
            if (nextQty <= 0.0) mut.removeAt(existingIdx)
            else mut[existingIdx] = cur.copy(quantity = nextQty)
            mut
        } else if (delta > 0.0) cartItems + RationCartItem(item = item, quantity = delta)
        else cartItems
    }

    fun loadStandard3000Pack() {
        val preset = MaryamRationCatalogData.standard3000PackQuantities
        val byId = rationItems.associateBy { it.id }
        val built = preset.mapNotNull { (docId, qty) -> byId[docId]?.let { RationCartItem(item = it, quantity = qty) } }
        cartItems = if (built.isNotEmpty()) built else rationItems.take(5).map { RationCartItem(it, 1.0) }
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
                    modifier = Modifier.weight(1f).clickable { posMode = PosCardMode.MARYAM_RATION }.testTag("pos_mode_maryam_card"),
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
                    modifier = Modifier.weight(1f).clickable { posMode = PosCardMode.GENERAL_CARD }.testTag("pos_mode_general_card"),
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
                                        modifier = Modifier.size(40.dp).clip(CircleShape).background(if (scannedViaNfc && cardUid.isNotBlank()) ProfitGreen else RationAmberGold),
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
                                        Text(
                                            text = if (cardUid.isNotBlank()) "NFC UID: $cardUid" else language.pick("کارڈ فون کے پیچھے ٹچ کریں یا تفصیل درج کریں", "Tap card on phone back or type details"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = GoldShimmer
                                        )
                                    }
                                    IconButton(onClick = onOpenCardScanner) {
                                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = Color.White)
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = generalAmountStr,
                                onValueChange = { generalAmountStr = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text(language.pick("وصول کی جانے والی رقم (روپے)*", "Payment Amount (PKR)*")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = generalCardDigits,
                                onValueChange = { generalCardDigits = it },
                                label = { Text(language.pick("کارڈ نمبر / آخری 4 ہندسے", "Card Number / Last 4 Digits")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = generalCustomerName,
                                onValueChange = { generalCustomerName = it },
                                label = { Text(language.pick("کسٹمر کا نام (اختیاری)", "Customer Name (Optional)")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = generalReferenceNote,
                                onValueChange = { generalReferenceNote = it },
                                label = { Text(language.pick("بینک / ٹرانزیکشن تفصیل", "Bank / Transaction Reference")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Button(
                            onClick = {
                                val amt = generalAmountStr.toDoubleOrNull() ?: 0.0
                                if (amt > 0.0) {
                                    val payItem = RationCardItem("general_card_pos", "عام کارڈ پیمنٹ (${generalCardDigits.ifBlank { "NFC" }})", "Card Payment (${generalCardDigits.ifBlank { "NFC" }})", "tx", amt, 0)
                                    onCheckoutRationBill(
                                        listOf(RationCartItem(item = payItem, quantity = 1.0)),
                                        cardUid, generalCardDigits.ifBlank { "CARD-POS" },
                                        generalCustomerName.ifBlank { language.pick("کارڈ کسٹمر", "Card Customer") },
                                        "", "", 0.0, 0.0, 0.0, scannedViaNfc,
                                        generalReferenceNote.ifBlank { "General Card POS Payment" },
                                        1, null
                                    ) {
                                        generalAmountStr = ""; generalCardDigits = ""; generalCustomerName = ""; generalReferenceNote = ""
                                        cardUid = ""; scannedViaNfc = false; onClearScannedNfc()
                                    }
                                }
                            },
                            enabled = !isBusy && (generalAmountStr.toDoubleOrNull() ?: 0.0) > 0.0,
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
                                    "$selectedMonths مہینہ • کوٹہ ${subsidyLimit.toLong()} - فیس ${feeDeduction.toLong()} = خالص ${netRationValue.toLong()}",
                                    "$selectedMonths Mo • Quota ${subsidyLimit.toLong()} - Fee ${feeDeduction.toLong()} = Net Rs.${netRationValue.toLong()}"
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
                            RationCardTab.GRAPH to language.pick("ماہانہ گراف", "Graph"),
                            RationCardTab.ITEMS to language.pick("اشیاء", "Items"),
                            RationCardTab.HISTORY to language.pick("ریکارڈ (${rationBills.size})", "History")
                        )
                        tabs.forEachIndexed { idx, (tab, title) ->
                            SegmentedButton(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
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
                        // Slim NFC + QR Scan Bar
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.4.dp, if (scannedViaNfc && cardUid.isNotBlank()) ProfitGreen else RationImperialGreen.copy(alpha = 0.45f)),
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
                                        modifier = Modifier.size(32.dp).clip(CircleShape).background(if (scannedViaNfc && cardUid.isNotBlank()) ProfitGreen else RationImperialGreen),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (scannedViaNfc && cardUid.isNotBlank()) Icons.Default.CheckCircle else Icons.Default.Nfc,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = if (scannedViaNfc && cardUid.isNotBlank()) {
                                                if (nameAutoFilledFromCard && beneficiaryName.isNotBlank()) {
                                                    language.pick("کارڈ اسکین: $beneficiaryName", "Scanned: $beneficiaryName")
                                                } else language.pick("کارڈ اسکین ہو گیا!", "Card Scanned!")
                                            } else language.pick("راشن کارڈ ٹچ کریں یا QR اسکین کریں", "Tap Ration Card or Scan QR"),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (cardUid.isNotBlank()) {
                                            Text(
                                                text = "${cardNumber.ifBlank { cardUid }} • UID: $cardUid",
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
                                    } else if (cardUid.isNotBlank()) {
                                        TextButton(
                                            onClick = {
                                                cardUid = ""; cardNumber = ""; beneficiaryName = ""; cnic = ""
                                                scannedViaNfc = false; nameAutoFilledFromCard = false; onClearScannedNfc()
                                            }
                                        ) { Text(language.pick("صاف", "Clear"), style = MaterialTheme.typography.labelSmall) }
                                    }
                                }
                            }
                        }

                        // 2 Sub-view pills so BILL stays inside 1 mobile viewport
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = billStep == 0,
                                onClick = { billStep = 0 },
                                label = { Text(language.pick("1. صارف و کوٹہ", "1. Card & Quota"), fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RationImperialGreen,
                                    selectedLabelColor = Color.White,
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = billStep == 1,
                                onClick = { billStep = 1 },
                                label = {
                                    Text(
                                        text = language.pick("2. سامان (${cartItems.size})", "2. Items & Cart (${cartItems.size})"),
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = RationAmberGold,
                                    selectedLabelColor = Color.White,
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (billStep == 0) {
                            // Card & Beneficiary Step (Fits cleanly in 1 screen)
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
                                            value = beneficiaryName,
                                            onValueChange = { beneficiaryName = it; nameAutoFilledFromCard = false },
                                            label = { Text(language.pick("صارف کا نام*", "Beneficiary Name*")) },
                                            supportingText = if (nameAutoFilledFromCard && beneficiaryName.isNotBlank()) {
                                                { Text(language.pick("اسکین شدہ کارڈ سے نام شامل ہو گیا", "Name auto-filled from card"), color = ProfitGreen, style = MaterialTheme.typography.labelSmall) }
                                            } else if (matchedManualBeneficiary != null && matchedManualBeneficiary.beneficiaryName.isNotBlank()) {
                                                {
                                                    Text(
                                                        text = language.pick("ریکارڈ ملا: ${matchedManualBeneficiary.beneficiaryName} (ٹیپ کریں)", "Match: ${matchedManualBeneficiary.beneficiaryName} (tap)"),
                                                        color = RationImperialGreen,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.clickable {
                                                            beneficiaryName = matchedManualBeneficiary.beneficiaryName
                                                            if (cnic.isBlank()) cnic = matchedManualBeneficiary.cnic
                                                            nameAutoFilledFromCard = true
                                                        }
                                                    )
                                                }
                                            } else null,
                                            trailingIcon = if (nameAutoFilledFromCard && beneficiaryName.isNotBlank()) {
                                                { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ProfitGreen) }
                                            } else null,
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth().testTag("pos_beneficiary_name_input")
                                        )

                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = cardNumber,
                                                onValueChange = { cardNumber = it },
                                                label = { Text(language.pick("کارڈ نمبر / BOP", "Card #")) },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f).testTag("pos_card_number_input")
                                            )
                                            OutlinedTextField(
                                                value = cnic,
                                                onValueChange = { cnic = it },
                                                label = { Text(language.pick("شناختی کارڈ", "CNIC")) },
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
                                                    selected = selectedMonths == m,
                                                    onClick = { selectedMonths = m },
                                                    label = { Text(language.pick("$m مہینہ", "$m Mo"), style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = subsidyLimitStr,
                                                onValueChange = { subsidyLimitStr = it.filter { c -> c.isDigit() || c == '.' } },
                                                label = { Text(language.pick("ماہانہ کوٹہ", "Quota")) },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = feeDeductionStr,
                                                onValueChange = { feeDeductionStr = it.filter { c -> c.isDigit() || c == '.' } },
                                                label = { Text(language.pick("سروس فیس", "Fee")) },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }

                                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            QUICK_SERVICE_FEE_PRESETS.forEach { presetFee ->
                                                FilterChip(
                                                    selected = feeDeduction.toLong() == presetFee,
                                                    onClick = { feeDeductionStr = presetFee.toString() },
                                                    label = { Text("Rs.$presetFee", style = MaterialTheme.typography.labelSmall) }
                                                )
                                            }
                                        }
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(language.pick("کل راشن لمٹ ($selectedMonths مہینہ):", "Net Limit ($selectedMonths mo):"), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                            Text(formatPkr(netRationValue, language), fontWeight = FontWeight.ExtraBold, color = ProfitGreen)
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            FilledTonalButton(
                                                onClick = {
                                                    loadStandard3000Pack()
                                                    billStep = 1
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) { Text(language.pick("اسٹینڈرڈ پیک لوڈ", "Standard Pack"), maxLines = 1) }
                                            Button(
                                                onClick = { billStep = 1 },
                                                colors = ButtonDefaults.buttonColors(containerColor = RationImperialGreen),
                                                modifier = Modifier.weight(1f)
                                            ) { Text(language.pick("اشیاء منتخب کریں →", "Pick Items →"), maxLines = 1) }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Step 1: Search + Items LazyColumn + Pinned Checkout Bar
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    placeholder = { Text(language.pick("راشن تلاش کریں...", "Search ration items..."), style = MaterialTheme.typography.bodySmall) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalButton(
                                    onClick = { loadStandard3000Pack() },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                                ) {
                                    Text(language.pick("اسٹینڈرڈ", "3000 Pack"), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }

                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(filteredItems, key = { it.id }) { item ->
                                    val inCartQty = cartItems.firstOrNull { it.item.id == item.id }?.quantity ?: 0.0
                                    Card(
                                        modifier = Modifier.fillMaxWidth().clickable { addOrIncrementCart(item, 1.0) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = if (inCartQty > 0) BorderStroke(1.2.dp, RationImperialGreen) else null
                                    ) {
                                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(item.nameUrdu.ifBlank { item.nameEnglish }, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${formatPkr(item.price, language)} / ${unitLabel(item.unit, language)}", style = MaterialTheme.typography.labelSmall, color = RationImperialGreen)
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                IconButton(onClick = { editingItem = item }, modifier = Modifier.size(34.dp)) {
                                                    Icon(Icons.Default.PriceChange, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                if (inCartQty > 0) {
                                                    IconButton(onClick = { addOrIncrementCart(item, -1.0) }, modifier = Modifier.size(32.dp)) {
                                                        Icon(Icons.Default.Remove, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    }
                                                    Surface(color = RationImperialGreen, shape = RoundedCornerShape(50.dp)) {
                                                        Text(formatQty(inCartQty), color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp))
                                                    }
                                                    IconButton(onClick = { addOrIncrementCart(item, 1.0) }, modifier = Modifier.size(32.dp)) {
                                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    }
                                                } else {
                                                    FilledTonalButton(onClick = { addOrIncrementCart(item, 1.0) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                                                        Text(language.pick("شامل", "Add"), style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Pinned Bottom Checkout Dock whenever cart has items
                        if (cartItems.isNotEmpty()) {
                            Surface(
                                color = EmeraldPrimaryDark,
                                contentColor = Color.White,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.2.dp, GoldShimmer),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f).clickable { showCartModal = true }
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Default.ShoppingCart, contentDescription = null, tint = GoldShimmer, modifier = Modifier.size(16.dp))
                                            Text(
                                                text = "${formatPkr(cartTotal, language)} (${cartItems.size})",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = Color.White
                                            )
                                        }
                                        Text(
                                            text = if (extraCashNeeded > 0.0) {
                                                language.pick("کارڈ ${subsidyDeducted.toLong()} + نقد ${extraCashNeeded.toLong()} • تفصیل دیکھیں", "Card ${subsidyDeducted.toLong()} + Cash ${extraCashNeeded.toLong()} • Tap Cart")
                                            } else {
                                                language.pick("مکمل کارڈ سے ادائیگی • کارٹ دیکھیں", "Fully Covered by Card • Tap Cart")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = GoldShimmer,
                                            maxLines = 1
                                        )
                                    }
                                    Button(
                                        onClick = {
                                            onCheckoutRationBill(
                                                cartItems, cardUid, cardNumber, beneficiaryName, cnic, phone,
                                                subsidyLimit, feeDeduction, alreadyUsedThisMonth, scannedViaNfc,
                                                note, selectedMonths, null
                                            ) {
                                                cartItems = emptyList(); beneficiaryName = ""; cnic = ""; phone = ""; cardNumber = ""; cardUid = ""; note = ""; scannedViaNfc = false; selectedMonths = 1; billStep = 0; onClearScannedNfc()
                                            }
                                        },
                                        enabled = !isBusy,
                                        colors = ButtonDefaults.buttonColors(containerColor = GoldShimmer, contentColor = EmeraldPrimaryDark),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Text(language.pick("بل محفوظ", "Checkout"), fontWeight = FontWeight.ExtraBold)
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
                                modifier = Modifier.weight(1f)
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
                                modifier = Modifier.weight(1f)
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
                                                modifier = Modifier.size(38.dp).clip(CircleShape).background(if (scannedViaNfc && cardUid.isNotBlank()) ProfitGreen else RationImperialGreen),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Default.Nfc, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(language.pick("فوری کارڈ اندراج (NFC ٹچ و نام)", "Quick Card Log (NFC & Name)"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                Text(
                                                    text = if (cardUid.isNotBlank()) "NFC UID: $cardUid" else language.pick("دوسرے فون سے کارڈ کرنے کے بعد یہاں ٹچ کریں", "Tap ration card on phone back to fill"),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (cardUid.isNotBlank()) ProfitGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = quickLogCardNo,
                                                onValueChange = { quickLogCardNo = it },
                                                label = { Text(language.pick("کارڈ نمبر (NFC)", "Card Number")) },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = quickLogName,
                                                onValueChange = { quickLogName = it },
                                                label = { Text(language.pick("بندے کا نام*", "Holder Name*")) },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = quickLogAmountStr,
                                                onValueChange = { quickLogAmountStr = it.filter { c -> c.isDigit() || c == '.' } },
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
                                            val amt = quickLogAmountStr.toDoubleOrNull() ?: 3000.0
                                            if (quickLogName.isNotBlank() && amt > 0.0) {
                                                val logItem = RationCardItem("quick_nfc_card", "راشن کارڈ انٹری", "Ration Card Log", "card", amt, 0)
                                                onCheckoutRationBill(
                                                    listOf(RationCartItem(item = logItem, quantity = 1.0)),
                                                    cardUid,
                                                    quickLogCardNo.ifBlank { cardUid.ifBlank { "NFC-CARD" } },
                                                    quickLogName.trim(),
                                                    "", "", amt, 0.0, 0.0, scannedViaNfc,
                                                    "$QUICK_SCAN_TAG | Monthly Card Entry",
                                                    1, null
                                                ) {
                                                    quickLogName = ""; quickLogCardNo = ""; cardUid = ""
                                                    scannedViaNfc = false; graphStep = 0; onClearScannedNfc()
                                                }
                                            }
                                        },
                                        enabled = !isBusy && quickLogName.isNotBlank() && (quickLogAmountStr.toDoubleOrNull() ?: 0.0) > 0.0,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = RationImperialGreen),
                                        modifier = Modifier.fillMaxWidth().height(50.dp)
                                    ) {
                                        Icon(Icons.Default.BarChart, contentDescription = null)
                                        Spacer(Modifier.size(6.dp))
                                        Text(language.pick("کارڈ ماہانہ گراف میں محفوظ کریں", "Save Card to Monthly Graph"), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        } else {
                            // Graph + KPI + Scrollable Month Log list
                            val activeBucket = monthlyBuckets.firstOrNull { it.monthKey == selectedGraphMonthKey } ?: monthlyBuckets.last()
                            val totalCardsCount = activeBucket.logs.size
                            val totalGrossAmount = activeBucket.logs.sumOf { it.totalAmount }
                            val feeRate = (govtFeePercentStr.toDoubleOrNull() ?: 2.32).coerceIn(0.0, 100.0)
                            val govtFeeCut = (totalGrossAmount * feeRate) / 100.0
                            val netRemainingAfterFee = (totalGrossAmount - govtFeeCut).coerceAtLeast(0.0)
                            val maxCount = (monthlyBuckets.maxOfOrNull { it.logs.size } ?: 1).coerceAtLeast(1)

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.2.dp, GoldShimmer.copy(alpha = 0.65f)),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "${activeBucket.fullLabel} ($totalCardsCount)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = RationImperialGreen
                                        )
                                        Text(
                                            text = "${language.pick("فیس", "Fee")}: $feeRate%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = UdharCrimson,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        monthlyBuckets.forEach { bucket ->
                                            val isSelected = bucket.monthKey == activeBucket.monthKey
                                            val ratio = (bucket.logs.size.toFloat() / maxCount.toFloat()).coerceIn(0.08f, 1f)
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(if (isSelected) RationImperialGreen.copy(alpha = 0.14f) else Color.Transparent)
                                                    .clickable { selectedGraphMonthKey = bucket.monthKey }
                                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                                            ) {
                                                Text("${bucket.logs.size}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if (isSelected) RationImperialGreen else MaterialTheme.colorScheme.onSurfaceVariant)
                                                Canvas(modifier = Modifier.size(width = 20.dp, height = 54.dp)) {
                                                    val barH = size.height * ratio
                                                    drawRoundRect(
                                                        color = if (isSelected) RationImperialGreen else SaffronSecondary.copy(alpha = 0.7f),
                                                        topLeft = Offset(0f, size.height - barH),
                                                        size = Size(size.width, barH),
                                                        cornerRadius = CornerRadius(6f, 6f)
                                                    )
                                                }
                                                Text(bucket.shortLabel, style = MaterialTheme.typography.labelSmall, fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium)
                                            }
                                        }
                                    }

                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Surface(color = RationImperialGreen.copy(alpha = 0.12f), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text(language.pick("کل اماؤنٹ", "Gross"), style = MaterialTheme.typography.labelSmall)
                                                Text(formatPkr(totalGrossAmount, language), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = RationImperialGreen, maxLines = 1)
                                            }
                                        }
                                        Surface(color = UdharCrimson.copy(alpha = 0.10f), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text(language.pick("فیس ($feeRate%)", "Fee Cut"), style = MaterialTheme.typography.labelSmall)
                                                Text("-${formatPkr(govtFeeCut, language)}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = UdharCrimson, maxLines = 1)
                                            }
                                        }
                                        Surface(color = ProfitGreen.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f)) {
                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text(language.pick("خالص بقایا", "Net"), style = MaterialTheme.typography.labelSmall)
                                                Text(formatPkr(netRemainingAfterFee, language), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = ProfitGreen, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }

                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(activeBucket.logs, key = { "graph_${it.id}" }) { entry ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth().clickable { onOpenReceipt(entry) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Row(modifier = Modifier.fillMaxWidth().padding(11.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(entry.beneficiaryName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    text = "${entry.cardNumber.ifBlank { entry.cardUid }} • ${ReceiptFormatter.formatDateTime(entry.createdAt?.toDate()?.time ?: System.currentTimeMillis())}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                            }
                                            Text(formatPkr(entry.totalAmount, language), fontWeight = FontWeight.ExtraBold, color = RationImperialGreen)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    RationCardTab.ITEMS -> {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = catalogSearchQuery,
                                onValueChange = { catalogSearchQuery = it },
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
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredCatalogItems, key = { it.id }) { item ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(11.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.nameUrdu.ifBlank { item.nameEnglish }, fontWeight = FontWeight.Bold)
                                            Text("${formatPkr(item.price, language)} / ${unitLabel(item.unit, language)}", style = MaterialTheme.typography.labelSmall, color = RationImperialGreen)
                                        }
                                        Row {
                                            IconButton(onClick = { editingItem = item }) { Icon(Icons.Default.PriceChange, contentDescription = null) }
                                            IconButton(onClick = { onDeleteRationItem(item.id) }) { Icon(Icons.Default.Delete, contentDescription = null, tint = UdharCrimson) }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    RationCardTab.HISTORY -> {
                        OutlinedTextField(
                            value = historySearch,
                            onValueChange = { historySearch = it },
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
                            modifier = Modifier.weight(1f).fillMaxWidth(),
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
                                            Text(
                                                text = "${bill.billNumber} • ${ReceiptFormatter.formatDateTime(bill.createdAt?.toDate()?.time ?: System.currentTimeMillis())}",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                            if (bill.note.isNotBlank()) {
                                                Text(bill.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(formatPkr(bill.totalAmount, language), fontWeight = FontWeight.Bold, color = RationImperialGreen)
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

    if (showCartModal && cartItems.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showCartModal = false },
            title = { Text(language.pick("راشن بل کارٹ (${cartItems.size})", "Ration Bill Cart (${cartItems.size})"), fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    cartItems.forEach { ci ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ci.item.nameUrdu.ifBlank { ci.item.nameEnglish }, fontWeight = FontWeight.Bold)
                                Text("${formatPkr(ci.effectivePrice, language)} x ${formatQty(ci.quantity)} = ${formatPkr(ci.lineTotal, language)}", style = MaterialTheme.typography.labelSmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { editingCartPriceItem = ci }) { Icon(Icons.Default.Edit, contentDescription = null, tint = SaffronSecondary, modifier = Modifier.size(18.dp)) }
                                IconButton(onClick = { addOrIncrementCart(ci.item, -1.0) }) { Icon(Icons.Default.Remove, contentDescription = null, modifier = Modifier.size(18.dp)) }
                                Text(formatQty(ci.quantity), fontWeight = FontWeight.Bold)
                                IconButton(onClick = { addOrIncrementCart(ci.item, 1.0) }) { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showCartModal = false }) { Text(language.pick("ٹھیک ہے", "Done")) }
            },
            dismissButton = {
                TextButton(onClick = { cartItems = emptyList(); showCartModal = false }) { Text(language.pick("کارٹ خالی", "Clear All"), color = UdharCrimson) }
            }
        )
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
                    OutlinedTextField(value = editCardNo, onValueChange = { editCardNo = it }, label = { Text(language.pick("کارڈ نمبر", "Card Number")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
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
        var nameUrdu by remember(editingItem) { mutableStateOf(editingItem?.nameUrdu ?: "") }
        var nameEnglish by remember(editingItem) { mutableStateOf(editingItem?.nameEnglish ?: "") }
        var unit by remember(editingItem) { mutableStateOf(editingItem?.unit ?: "kg") }
        var priceStr by remember(editingItem) { mutableStateOf(editingItem?.price?.toLong()?.toString() ?: "") }
        AlertDialog(
            onDismissRequest = { showAddItemDialog = false; editingItem = null },
            title = { Text(if (editingItem == null) language.pick("نئی چیز شامل کریں", "Add Item") else language.pick("ریٹ ایڈیٹ کریں", "Edit Rate")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = nameUrdu, onValueChange = { nameUrdu = it }, label = { Text("اردو نام*") }, singleLine = true)
                    OutlinedTextField(value = nameEnglish, onValueChange = { nameEnglish = it }, label = { Text("انگلش نام") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = priceStr, onValueChange = { priceStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("قیمت*") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("یونٹ") }, singleLine = true, modifier = Modifier.weight(0.9f))
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val p = priceStr.toDoubleOrNull() ?: 0.0
                    if (nameUrdu.isNotBlank()) { onSaveRationItem(editingItem?.id, nameUrdu, nameEnglish, unit, p, editingItem?.sortOrder ?: (rationItems.size + 1)); showAddItemDialog = false; editingItem = null }
                }, enabled = nameUrdu.isNotBlank() && priceStr.toDoubleOrNull() != null) { Text(language.pick("محفوظ کریں", "Save")) }
            },
            dismissButton = { TextButton(onClick = { showAddItemDialog = false; editingItem = null }) { Text(language.pick("منسوخ", "Cancel")) } }
        )
    }

    val priceTarget = editingCartPriceItem
    if (priceTarget != null) {
        var newRateStr by remember(priceTarget) { mutableStateOf(priceTarget.effectivePrice.toLong().toString()) }
        AlertDialog(
            onDismissRequest = { editingCartPriceItem = null },
            title = { Text(language.pick("قیمت تبدیل کریں", "Edit Price")) },
            text = { OutlinedTextField(value = newRateStr, onValueChange = { newRateStr = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(language.pick("نئی قیمت (روپے)", "New Price")) }, singleLine = true) },
            confirmButton = {
                Button(onClick = {
                    newRateStr.toDoubleOrNull()?.let { parsed -> cartItems = cartItems.map { if (it.item.id == priceTarget.item.id) it.copy(customUnitPrice = parsed) else it } }
                    editingCartPriceItem = null
                }) { Text(language.pick("لاگو کریں", "Apply")) }
            },
            dismissButton = { TextButton(onClick = { editingCartPriceItem = null }) { Text(language.pick("منسوخ", "Cancel")) } }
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
}
