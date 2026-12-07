package com.example.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.DailyPaymentSource
import com.example.data.Wholesaler
import com.example.data.WholesalerEntryType
import com.example.data.WholesalerLedgerEntry
import com.example.i18n.AppLanguage
import com.example.i18n.formatPkr
import com.example.i18n.pick
import com.example.services.ReceiptFormatter
import com.example.ui.components.LiveCalculatorAmountField
import com.example.ui.components.LiveCalculatorEngine
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.KhataRoyalIndigo
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.StockTerracotta
import com.example.ui.theme.StockTerracottaDark
import com.example.ui.theme.UdharCrimson

private fun buildWholesalerShareMessage(
    wholesaler: Wholesaler,
    entries: List<WholesalerLedgerEntry>,
    language: AppLanguage
): String {
    val totalPurchasedStr = formatPkr(wholesaler.totalPurchased, language)
    val totalPaidStr = formatPkr(wholesaler.totalPaid, language)
    val balanceStr = formatPkr(wholesaler.payableBalance, language)

    return buildString {
        appendLine("📦 *ہول سیلر کھاتہ اسٹیٹمنٹ*")
        appendLine("نام: ${wholesaler.name}")
        if (wholesaler.cityOrMarket.isNotBlank()) appendLine("مارکیٹ/شہر: ${wholesaler.cityOrMarket}")
        if (wholesaler.phone.isNotBlank()) appendLine("فون: ${wholesaler.phone}")
        appendLine("--------------------------")
        appendLine("کل مال خریدا گیا: $totalPurchasedStr")
        appendLine("کل ادا شدہ رقم: $totalPaidStr")
        appendLine("واجب الادا بقایا: $balanceStr")
        appendLine("--------------------------")
        appendLine("حالیہ ٹرانزیکشنز:")
        entries.take(5).forEach { entry ->
            val isStock = entry.entryTypeEnum() == WholesalerEntryType.STOCK_IN
            val prefix = if (isStock) "📦 مال لیا" else "💵 رقم دی"
            val amt = formatPkr(entry.amount, language)
            val dt = ReceiptFormatter.formatDateTime(entry.entryDateMs)
            appendLine("• $prefix: $amt ($dt)")
            if (entry.invoiceNumber.isNotBlank()) appendLine("   بل نمبر: ${entry.invoiceNumber}")
            if (entry.description.isNotBlank()) appendLine("   تفصیل: ${entry.description}")
        }
        appendLine("--------------------------")
        appendLine("احمد بلال کریانہ سٹور ٹانڈہ")
    }
}

private fun shareText(context: Context, text: String, title: String) {
    val sendIntent = Intent().apply {
        action = Intent.ACTION_SEND
        putExtra(Intent.EXTRA_TEXT, text)
        type = "text/plain"
    }
    context.startActivity(Intent.createChooser(sendIntent, title))
}

@Composable
fun WholesalerKhataView(
    language: AppLanguage,
    wholesalers: List<Wholesaler>,
    wholesalerEntries: List<WholesalerLedgerEntry>,
    onSaveWholesaler: (String?, String, String, String, String) -> Unit,
    onDeleteWholesaler: (String) -> Unit,
    onRecordWholesalerEntry: (Wholesaler, WholesalerEntryType, Double, String, String, DailyPaymentSource, String, Long, (WholesalerLedgerEntry) -> Unit) -> Unit,
    onUpdateWholesalerEntry: (WholesalerLedgerEntry, WholesalerEntryType, Double, String, String, DailyPaymentSource, String) -> Unit,
    onDeleteWholesalerEntry: (WholesalerLedgerEntry) -> Unit,
    onOpenPdfImport: () -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedWholesalerId by remember { mutableStateOf<String?>(null) }

    val selectedWholesaler = remember(wholesalers, selectedWholesalerId) {
        wholesalers.firstOrNull { it.id == selectedWholesalerId }
    }

    val totalPayable = remember(wholesalers) {
        wholesalers.sumOf { it.payableBalance }
    }
    val totalPurchasedAll = remember(wholesalers) {
        wholesalers.sumOf { it.totalPurchased }
    }
    val totalPaidAll = remember(wholesalers) {
        wholesalers.sumOf { it.totalPaid }
    }

    val filteredWholesalers = remember(wholesalers, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) wholesalers
        else wholesalers.filter {
            it.name.contains(q, true) || it.phone.contains(q, true) || it.cityOrMarket.contains(q, true)
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Wholesaler Total Payable KPI Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.2.dp, GoldShimmer.copy(alpha = 0.7f)),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.horizontalGradient(listOf(StockTerracottaDark, StockTerracotta)))
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = language.pick("کل واجب الادا رقم (ہول سیلرز کو دینی ہے)", "Total Payable to Wholesalers"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                                Text(
                                    text = formatPkr(totalPayable, language),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "${wholesalers.size}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = GoldShimmer
                                    )
                                    Text(
                                        text = language.pick("سپلائرز", "Suppliers"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(
                                        text = language.pick("کل مال خریدا گیا", "Total Purchases"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                    Text(
                                        text = formatPkr(totalPurchasedAll, language),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                            Surface(
                                color = Color.Black.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(
                                        text = language.pick("کل ادا شدہ رقم", "Total Paid Out"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                    Text(
                                        text = formatPkr(totalPaidAll, language),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ProfitGreen
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Search Bar & Add Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(language.pick("ہول سیلر کا نام، مارکیٹ یا فون تلاش کریں...", "Search wholesaler by name, market or phone..."))
                    },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = StockTerracotta
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wholesaler_search_input")
                )
                FilledTonalButton(
                    onClick = onOpenPdfImport,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("ws_open_pdf_import_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.UploadFile,
                        contentDescription = language.pick("پی ڈی ایف امپورٹ", "Import PDF / File"),
                        tint = StockTerracottaDark,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        text = "PDF",
                        fontWeight = FontWeight.Bold,
                        color = StockTerracottaDark
                    )
                }
                Button(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StockTerracotta),
                    modifier = Modifier.testTag("add_wholesaler_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(language.pick("نیا", "Add"), fontWeight = FontWeight.Bold)
                }
            }

            // Wholesalers List
            if (filteredWholesalers.isEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Store,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = language.pick(
                                "ابھی کوئی ہول سیلر / سپلائر ایڈ نہیں ہے۔ اوپر 'نیا ہول سیلر' بٹن سے شامل کریں۔",
                                "No wholesalers added yet. Tap 'Add' above to register suppliers."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("wholesalers_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredWholesalers, key = { it.id }) { ws ->
                        val hasBalance = ws.payableBalance > 0.0
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedWholesalerId = ws.id }
                                .testTag("wholesaler_item_${ws.id}"),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                if (hasBalance) 1.2.dp else 1.dp,
                                if (hasBalance) UdharCrimson.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            ),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(if (hasBalance) UdharCrimson.copy(alpha = 0.14f) else ProfitGreen.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Store,
                                            contentDescription = null,
                                            tint = if (hasBalance) UdharCrimson else ProfitGreen,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = ws.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val subInfo = listOf(ws.cityOrMarket, ws.phone).filter { it.isNotBlank() }.joinToString(" • ")
                                        if (subInfo.isNotBlank()) {
                                            Text(
                                                text = subInfo,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = "${language.pick("مال خریداری", "Purchased")}: ${formatPkr(ws.totalPurchased, language)} • ${language.pick("ادا شدہ", "Paid")}: ${formatPkr(ws.totalPaid, language)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = formatPkr(ws.payableBalance, language),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (hasBalance) UdharCrimson else ProfitGreen
                                    )
                                    Text(
                                        text = if (hasBalance) language.pick("دینے ہیں (بقایا)", "Payable Due") else language.pick("حساب صاف", "Clear"),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (hasBalance) UdharCrimson else ProfitGreen
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddWholesalerDialog(
            language = language,
            onConfirm = { name, phone, city, notes ->
                onSaveWholesaler(null, name, phone, city, notes)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }

    if (selectedWholesaler != null) {
        val entries = remember(wholesalerEntries, selectedWholesaler.id) {
            wholesalerEntries.filter { it.wholesalerId == selectedWholesaler.id }
                .sortedByDescending { it.entryDateMs }
        }
        WholesalerDetailDialog(
            language = language,
            wholesaler = selectedWholesaler,
            entries = entries,
            onRecordEntry = { type, amount, invoiceNo, desc, source ->
                onRecordWholesalerEntry(
                    selectedWholesaler,
                    type,
                    amount,
                    invoiceNo,
                    desc,
                    source,
                    "",
                    System.currentTimeMillis()
                ) {}
            },
            onUpdateEntry = onUpdateWholesalerEntry,
            onDeleteEntry = onDeleteWholesalerEntry,
            onDeleteWholesaler = {
                onDeleteWholesaler(selectedWholesaler.id)
                selectedWholesalerId = null
            },
            onDismiss = { selectedWholesalerId = null }
        )
    }
}

@Composable
private fun AddWholesalerDialog(
    language: AppLanguage,
    onConfirm: (name: String, phone: String, city: String, notes: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = language.pick("نیا ہول سیلر / سپلائر کھاتہ شامل کریں", "Add New Wholesaler / Supplier"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(language.pick("ہول سیلر یا فرم کا نام*", "Wholesaler Name*")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_ws_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(language.pick("فون نمبر (اختیاری)", "Phone Number (Optional)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_ws_phone_input")
                )
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = { Text(language.pick("شہر یا مارکیٹ (مثلاً گوجرانوالہ، لاہور، ٹانڈہ)", "City or Market")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_ws_city_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(language.pick("اضافی نوٹ یا تفصیل", "Notes (Optional)")) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) onConfirm(name.trim(), phone.trim(), city.trim(), notes.trim())
                },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = StockTerracotta),
                modifier = Modifier.testTag("save_ws_btn")
            ) {
                Text(language.pick("محفوظ کریں", "Save"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(language.pick("منسوخ", "Cancel"))
            }
        }
    )
}

@Composable
private fun WholesalerDetailDialog(
    language: AppLanguage,
    wholesaler: Wholesaler,
    entries: List<WholesalerLedgerEntry>,
    onRecordEntry: (type: WholesalerEntryType, amount: Double, invoiceNo: String, desc: String, source: DailyPaymentSource) -> Unit,
    onUpdateEntry: (entry: WholesalerLedgerEntry, type: WholesalerEntryType, amount: Double, invoiceNo: String, desc: String, source: DailyPaymentSource, refId: String) -> Unit,
    onDeleteEntry: (WholesalerLedgerEntry) -> Unit,
    onDeleteWholesaler: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showStockInDialog by remember { mutableStateOf(false) }
    var showPaymentOutDialog by remember { mutableStateOf(false) }
    var entryToEdit by remember { mutableStateOf<WholesalerLedgerEntry?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Top Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = language.pick("بند کریں", "Close"))
                        }
                        Column {
                            Text(
                                text = wholesaler.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            val sub = listOf(wholesaler.cityOrMarket, wholesaler.phone).filter { it.isNotBlank() }.joinToString(" • ")
                            if (sub.isNotBlank()) {
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row {
                        IconButton(onClick = {
                            val msg = buildWholesalerShareMessage(wholesaler, entries, language)
                            shareText(context, msg, language.pick("ہول سیلر کھاتہ اسٹیٹمنٹ", "Wholesaler Statement"))
                        }) {
                            Icon(Icons.Default.Share, contentDescription = language.pick("شیئر", "Share"), tint = ProfitGreen)
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Default.Delete, contentDescription = language.pick("ڈیلیٹ", "Delete"), tint = UdharCrimson)
                        }
                    }
                }

                // 3 KPI Boxes: Total Purchases, Total Paid, Net Due
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = StockTerracotta.copy(alpha = 0.12f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(language.pick("کل مال خریدا", "Purchased"), style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = formatPkr(wholesaler.totalPurchased, language),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = StockTerracottaDark
                            )
                        }
                    }
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = ProfitGreen.copy(alpha = 0.12f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(language.pick("ادا شدہ رقم", "Paid Out"), style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = formatPkr(wholesaler.totalPaid, language),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = ProfitGreen
                            )
                        }
                    }
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (wholesaler.payableBalance > 0) UdharCrimson.copy(alpha = 0.14f) else ProfitGreen.copy(alpha = 0.12f)
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = language.pick("واجب الادا باقی", "Due Balance"),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (wholesaler.payableBalance > 0) UdharCrimson else ProfitGreen
                            )
                            Text(
                                text = formatPkr(wholesaler.payableBalance, language),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (wholesaler.payableBalance > 0) UdharCrimson else ProfitGreen
                            )
                        }
                    }
                }

                // 2 Action Buttons: + مال خریدا (بل) & - رقم ادا کی
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { showStockInDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = StockTerracotta),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("ws_btn_stock_in")
                    ) {
                        Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(language.pick("+ مال خریدا (بل)", "+ Purchase Stock"), fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = { showPaymentOutDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ProfitGreen),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("ws_btn_payment_out")
                    ) {
                        Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(language.pick("- رقم ادا کی", "- Pay Cash/Bank"), fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                Text(
                    text = language.pick("کھاتہ تفصیل و ٹرانزیکشن ہسٹری (${entries.size})", "Ledger Transactions (${entries.size})"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                // Entries List
                if (entries.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = language.pick("ابھی کوئی انٹری موجود نہیں ہے۔ اوپر دیے گئے بٹنوں سے خریداری یا ادائیگی درج کریں۔", "No transactions yet. Tap buttons above to record purchases or payments."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(entries, key = { it.id }) { item ->
                            val isStockIn = item.entryTypeEnum() == WholesalerEntryType.STOCK_IN
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isStockIn) StockTerracotta.copy(alpha = 0.4f) else ProfitGreen.copy(alpha = 0.4f)
                                ),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(if (isStockIn) StockTerracotta.copy(alpha = 0.15f) else ProfitGreen.copy(alpha = 0.15f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isStockIn) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                                                contentDescription = null,
                                                tint = if (isStockIn) StockTerracottaDark else ProfitGreen,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = if (isStockIn) {
                                                    language.pick("مال خریدا (بل)", "Stock Purchase")
                                                } else {
                                                    "${language.pick("رقم ادا کی", "Payment Paid")} • ${item.paymentSourceEnum().name}"
                                                },
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isStockIn) StockTerracottaDark else ProfitGreen
                                            )
                                            val meta = buildString {
                                                if (item.invoiceNumber.isNotBlank()) append("${language.pick("بل#", "Bill#")}: ${item.invoiceNumber} • ")
                                                append(ReceiptFormatter.formatDateTime(item.entryDateMs))
                                            }
                                            Text(
                                                text = meta,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (item.description.isNotBlank()) {
                                                Text(
                                                    text = item.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = (if (isStockIn) "+" else "-") + formatPkr(item.amount, language),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isStockIn) StockTerracottaDark else ProfitGreen
                                        )
                                        Text(
                                            text = "${language.pick("بقایا", "Bal")}: ${formatPkr(item.balanceAfter, language)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row {
                                            IconButton(
                                                onClick = { entryToEdit = item },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.Edit, contentDescription = language.pick("ایڈٹ", "Edit"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                onClick = { onDeleteEntry(item) },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = language.pick("ڈیلیٹ", "Delete"), tint = UdharCrimson, modifier = Modifier.size(16.dp))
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

    if (showStockInDialog) {
        RecordWholesalerTransactionDialog(
            language = language,
            title = language.pick("+ مال خریدا (بل و ادھار اندراج)", "Record Stock Purchase"),
            initialType = WholesalerEntryType.STOCK_IN,
            onConfirm = { amt, inv, desc, source ->
                onRecordEntry(WholesalerEntryType.STOCK_IN, amt, inv, desc, source)
                showStockInDialog = false
            },
            onDismiss = { showStockInDialog = false }
        )
    }

    if (showPaymentOutDialog) {
        RecordWholesalerTransactionDialog(
            language = language,
            title = language.pick("- رقم ادا کی (کیش / آن لائن ادائیگی)", "Record Payment to Wholesaler"),
            initialType = WholesalerEntryType.PAYMENT_OUT,
            onConfirm = { amt, inv, desc, source ->
                onRecordEntry(WholesalerEntryType.PAYMENT_OUT, amt, inv, desc, source)
                showPaymentOutDialog = false
            },
            onDismiss = { showPaymentOutDialog = false }
        )
    }

    val editing = entryToEdit
    if (editing != null) {
        RecordWholesalerTransactionDialog(
            language = language,
            title = language.pick("ہول سیلر انٹری ترمیم کریں", "Edit Wholesaler Entry"),
            initialType = editing.entryTypeEnum(),
            initialAmount = editing.amount,
            initialInvoice = editing.invoiceNumber,
            initialDescription = editing.description,
            initialSource = editing.paymentSourceEnum(),
            onConfirm = { amt, inv, desc, source ->
                onUpdateEntry(editing, editing.entryTypeEnum(), amt, inv, desc, source, editing.referenceId)
                entryToEdit = null
            },
            onDismiss = { entryToEdit = null }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = {
                Text(language.pick("ہول سیلر کھاتہ ڈیلیٹ کریں؟", "Delete Wholesaler Account?"), fontWeight = FontWeight.Bold, color = UdharCrimson)
            },
            text = {
                Text(language.pick("کیا آپ واقعی '${wholesaler.name}' کا مکمل کھاتہ اور تمام ٹرانزیکشنز ڈیلیٹ کرنا چاہتے ہیں؟", "Are you sure you want to delete this wholesaler and all their entries?"))
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteWholesaler()
                        showDeleteConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = UdharCrimson)
                ) {
                    Text(language.pick("جی ہاں، ڈیلیٹ کریں", "Yes, Delete"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(language.pick("منسوخ", "Cancel"))
                }
            }
        )
    }
}

@Composable
private fun RecordWholesalerTransactionDialog(
    language: AppLanguage,
    title: String,
    initialType: WholesalerEntryType,
    initialAmount: Double = 0.0,
    initialInvoice: String = "",
    initialDescription: String = "",
    initialSource: DailyPaymentSource = DailyPaymentSource.CASH,
    onConfirm: (amount: Double, invoiceNumber: String, description: String, source: DailyPaymentSource) -> Unit,
    onDismiss: () -> Unit
) {
    var amountStr by remember { mutableStateOf(if (initialAmount > 0) initialAmount.toLong().toString() else "") }
    var invoiceNumber by remember { mutableStateOf(initialInvoice) }
    var description by remember { mutableStateOf(initialDescription) }
    var selectedSource by remember { mutableStateOf(initialSource) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiveCalculatorAmountField(
                    expression = amountStr,
                    onExpressionChange = { amountStr = it },
                    language = language,
                    label = language.pick("رقم (روپے)*", "Amount (Rs.)*"),
                    modifier = Modifier.fillMaxWidth().testTag("ws_trans_amount_input")
                )

                OutlinedTextField(
                    value = invoiceNumber,
                    onValueChange = { invoiceNumber = it },
                    label = { Text(language.pick("بل / بلٹی نمبر (اختیاری)", "Invoice / Bilty Number")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("ws_trans_invoice_input")
                )

                if (initialType == WholesalerEntryType.PAYMENT_OUT) {
                    Text(
                        text = language.pick("ادائیگی کا طریقہ:", "Payment Source:"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            DailyPaymentSource.CASH to language.pick("نقد (کیش)", "Cash"),
                            DailyPaymentSource.HBL_QR to language.pick("بینک / QR", "Bank / QR"),
                            DailyPaymentSource.ONLINE to language.pick("آن لائن", "Online")
                        ).forEach { (source, label) ->
                            FilterChip(
                                selected = selectedSource == source,
                                onClick = { selectedSource = source },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = {
                        Text(
                            if (initialType == WholesalerEntryType.STOCK_IN) language.pick("خریدے گئے سامان کی تفصیل (مثلاً 10 بوری آٹا)", "Items purchased")
                            else language.pick("نوٹ یا ادائیگی حوالہ", "Payment note / Reference")
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("ws_trans_desc_input")
                )
            }
        },
        confirmButton = {
            val validAmt = LiveCalculatorEngine.evaluate(amountStr)
            Button(
                onClick = {
                    if (validAmt > 0.0) {
                        onConfirm(validAmt, invoiceNumber.trim(), description.trim(), selectedSource)
                    }
                },
                enabled = validAmt > 0.0,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (initialType == WholesalerEntryType.STOCK_IN) StockTerracotta else ProfitGreen
                ),
                modifier = Modifier.testTag("ws_trans_confirm_btn")
            ) {
                Text(language.pick("محفوظ کریں", "Save"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(language.pick("منسوخ", "Cancel"))
            }
        }
    )
}
