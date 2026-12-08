package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.ImportedAccountKind
import com.example.ai.ImportedLedgerRow
import com.example.ai.LedgerImportUiState
import com.example.data.Customer
import com.example.data.Wholesaler
import com.example.i18n.AppLanguage
import com.example.i18n.formatPkr
import com.example.i18n.pick
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.KhataRoyalIndigo
import com.example.ui.theme.KhataViolet
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.StockTerracotta
import com.example.ui.theme.StockTerracottaDark
import com.example.ui.theme.UdharCrimson
import com.example.ui.theme.WarningAmber

@Composable
fun LedgerImportDialog(
    language: AppLanguage,
    initialKind: ImportedAccountKind,
    preselectedCustomerId: String? = null,
    preselectedWholesalerId: String? = null,
    customers: List<Customer>,
    wholesalers: List<Wholesaler>,
    importState: LedgerImportUiState,
    isBusy: Boolean,
    onPickDocument: (Uri, ImportedAccountKind) -> Unit,
    onUpdateRow: (String, (ImportedLedgerRow) -> ImportedLedgerRow) -> Unit,
    onToggleAllRows: (Boolean) -> Unit,
    onFlipAllDirections: () -> Unit,
    onCommitCustomerImport: (targetCustomerId: String?, partyName: String, partyPhone: String) -> Unit,
    onCommitWholesalerImport: (targetWholesalerId: String?, partyName: String, partyPhone: String, partyCity: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var targetKind by rememberSaveable(initialKind) { mutableStateOf(initialKind) }
    var useMultiPartyByRowName by rememberSaveable { mutableStateOf(false) }

    var selectedCustomerId by rememberSaveable(preselectedCustomerId) { mutableStateOf(preselectedCustomerId) }
    var selectedWholesalerId by rememberSaveable(preselectedWholesalerId) { mutableStateOf(preselectedWholesalerId) }
    var newPartyName by rememberSaveable { mutableStateOf("") }
    var newPartyPhone by rememberSaveable { mutableStateOf("") }
    var newPartyCity by rememberSaveable { mutableStateOf("") }
    var partyDropdownExpanded by remember { mutableStateOf(false) }

    val readyResult = (importState as? LedgerImportUiState.Ready)?.result

    LaunchedEffect(readyResult?.fileName) {
        if (readyResult != null) {
            if (preselectedCustomerId == null && preselectedWholesalerId == null) {
                targetKind = readyResult.suggestedKind
            }
            if (newPartyName.isBlank() && readyResult.detectedPartyName.isNotBlank()) {
                newPartyName = readyResult.detectedPartyName
            }
            if (newPartyPhone.isBlank() && readyResult.detectedPartyPhone.isNotBlank()) {
                newPartyPhone = readyResult.detectedPartyPhone
            }
            val distinctParties = readyResult.rows.map { it.partyName.trim() }.filter { it.isNotBlank() }.distinct()
            if (distinctParties.size > 1 && preselectedCustomerId == null && preselectedWholesalerId == null) {
                useMultiPartyByRowName = true
            }
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onPickDocument(uri, targetKind)
        }
    }

    val launchPicker = {
        openDocLauncher.launch(
            arrayOf(
                "application/pdf",
                "text/csv",
                "text/comma-separated-values",
                "text/plain",
                "application/vnd.ms-excel",
                "image/*"
            )
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 8.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.94f),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                // Header Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                if (targetKind == ImportedAccountKind.WHOLESALER) {
                                    listOf(StockTerracottaDark, StockTerracotta)
                                } else {
                                    listOf(KhataRoyalIndigo, KhataViolet)
                                }
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PictureAsPdf,
                                contentDescription = null,
                                tint = GoldShimmer,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    text = language.pick("PDF / کھاتہ فائل امپورٹ", "Import Ledger PDF / File"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = language.pick(
                                        "دوسری ایپ کا کھاتہ تاریخ وار خودکار شامل کریں",
                                        "Auto-extract date-wise entries from DigiKhata/PDF/CSV"
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = language.pick("بند کریں", "Close"),
                                tint = Color.White
                            )
                        }
                    }
                }

                when (importState) {
                    LedgerImportUiState.Idle -> {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = KhataRoyalIndigo.copy(alpha = 0.1f),
                                modifier = Modifier.size(76.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.UploadFile,
                                        contentDescription = null,
                                        tint = KhataRoyalIndigo,
                                        modifier = Modifier.size(40.dp)
                                    )
                                }
                            }

                            Text(
                                text = language.pick(
                                    "کسی بھی دوسری ایپ کا کھاتہ یہاں شامل کریں",
                                    "Import Any External Khata Statement"
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = language.pick("کون سی فائلیں سپورٹ ہیں:", "Supported File Formats:"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = KhataRoyalIndigo
                                    )
                                    Text(
                                        text = language.pick(
                                            "• DigiKhata / Udhaar Book / EasyKhata کی ڈاؤن لوڈ کی ہوئی PDF فائل\n• بینک سٹیٹمنٹ یا سپلائر بل PDF\n• CSV / ٹیکسٹ لیجر فائل\n• رجسٹر یا کھاتہ پیج کی تصویر / اسکرین شاٹ",
                                            "• Exported PDF from DigiKhata, Udhaar Book, EasyKhata, KhataBook\n• Supplier invoice or bank statement PDF\n• CSV or Text ledger tables\n• Photo or screenshot of a written ledger"
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = targetKind == ImportedAccountKind.CUSTOMER,
                                    onClick = { targetKind = ImportedAccountKind.CUSTOMER },
                                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                                ) {
                                    Text(language.pick("گاہک کھاتہ (لینے ہیں)", "Customer Khata"))
                                }
                                SegmentedButton(
                                    selected = targetKind == ImportedAccountKind.WHOLESALER,
                                    onClick = { targetKind = ImportedAccountKind.WHOLESALER },
                                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                                ) {
                                    Text(language.pick("ہول سیلر کھاتہ (دینے ہیں)", "Wholesaler Khata"))
                                }
                            }

                            Button(
                                onClick = launchPicker,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = KhataRoyalIndigo),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("ledger_import_pick_file_btn")
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null)
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = language.pick("پی ڈی ایف / تصویر / فائل منتخب کریں", "Select PDF / Image / File"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    is LedgerImportUiState.Parsing -> {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = KhataRoyalIndigo,
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = language.pick(
                                        "فائل کا ڈیٹا اور تاریخ وار حساب پڑھا جا رہا ہے...",
                                        "Extracting date-wise ledger entries..."
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = importState.fileName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    is LedgerImportUiState.Error -> {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = UdharCrimson,
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = language.pick("فائل پڑھنے میں مسئلہ پیش آیا", "Could Not Parse File"),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = UdharCrimson
                                )
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = UdharCrimson.copy(alpha = 0.08f)),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = importState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = UdharCrimson,
                                        modifier = Modifier.padding(12.dp),
                                        textAlign = TextAlign.Center
                                    )
                                }
                                Button(
                                    onClick = launchPicker,
                                    colors = ButtonDefaults.buttonColors(containerColor = KhataRoyalIndigo)
                                ) {
                                    Icon(Icons.Default.UploadFile, contentDescription = null)
                                    Spacer(Modifier.size(6.dp))
                                    Text(language.pick("دوسری فائل منتخب کریں", "Choose Another File"))
                                }
                            }
                        }
                    }

                    is LedgerImportUiState.Ready -> {
                        val parsed = importState.result
                        val selectedRows = parsed.rows.filter { it.selected }
                        val debitTotal = selectedRows.filter { it.isDebitOrPurchase }.sumOf { it.amount }
                        val creditTotal = selectedRows.filter { !it.isDebitOrPurchase }.sumOf { it.amount }
                        val netTotal = debitTotal - creditTotal
                        val allSelected = parsed.rows.isNotEmpty() && parsed.rows.all { it.selected }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // File Badge + Re-upload
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Description, contentDescription = null, tint = ProfitGreen, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "${parsed.fileName} (${parsed.rows.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                TextButton(onClick = launchPicker) {
                                    Text(language.pick("دوسری فائل", "Change File"))
                                }
                            }

                            // Target Khata Kind Switch
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = targetKind == ImportedAccountKind.CUSTOMER,
                                    onClick = { targetKind = ImportedAccountKind.CUSTOMER },
                                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                                ) {
                                    Text(
                                        text = language.pick("گاہک کھاتہ (لینے ہیں)", "Customer Khata"),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                SegmentedButton(
                                    selected = targetKind == ImportedAccountKind.WHOLESALER,
                                    onClick = { targetKind = ImportedAccountKind.WHOLESALER },
                                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                                ) {
                                    Text(
                                        text = language.pick("ہول سیلر کھاتہ (دینے ہیں)", "Wholesaler Khata"),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Destination Mode: Single Account vs Auto Multi-Party
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = !useMultiPartyByRowName,
                                    onClick = { useMultiPartyByRowName = false },
                                    label = { Text(language.pick("ایک کھاتہ میں شامل کریں", "Single Account"), style = MaterialTheme.typography.labelSmall) }
                                )
                                FilterChip(
                                    selected = useMultiPartyByRowName,
                                    onClick = { useMultiPartyByRowName = true },
                                    label = { Text(language.pick("ہر نام کا الگ کھاتہ", "Auto by Party Name"), style = MaterialTheme.typography.labelSmall) }
                                )
                            }

                            if (!useMultiPartyByRowName) {
                                // Select existing customer/wholesaler or New
                                val currentPartyLabel = if (targetKind == ImportedAccountKind.CUSTOMER) {
                                    customers.firstOrNull { it.id == selectedCustomerId }?.name
                                        ?: language.pick("+ نیا کسٹمر بنائیں", "+ Create New Customer")
                                } else {
                                    wholesalers.firstOrNull { it.id == selectedWholesalerId }?.name
                                        ?: language.pick("+ نیا ہول سیلر بنائیں", "+ Create New Wholesaler")
                                }

                                Box(modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { partyDropdownExpanded = true },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "${language.pick("کھاتہ منتخب کریں:", "Target:")} $currentPartyLabel",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                                    }
                                    DropdownMenu(
                                        expanded = partyDropdownExpanded,
                                        onDismissRequest = { partyDropdownExpanded = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    language.pick("+ نیا کھاتہ بنائیں", "+ Create New Account"),
                                                    fontWeight = FontWeight.Bold,
                                                    color = KhataRoyalIndigo
                                                )
                                            },
                                            onClick = {
                                                if (targetKind == ImportedAccountKind.CUSTOMER) selectedCustomerId = null
                                                else selectedWholesalerId = null
                                                partyDropdownExpanded = false
                                            }
                                        )
                                        if (targetKind == ImportedAccountKind.CUSTOMER) {
                                            customers.forEach { c ->
                                                DropdownMenuItem(
                                                    text = { Text("${c.name} (${formatPkr(c.balance, language)})") },
                                                    onClick = {
                                                        selectedCustomerId = c.id
                                                        partyDropdownExpanded = false
                                                    }
                                                )
                                            }
                                        } else {
                                            wholesalers.forEach { w ->
                                                DropdownMenuItem(
                                                    text = { Text("${w.name} (${formatPkr(w.payableBalance, language)})") },
                                                    onClick = {
                                                        selectedWholesalerId = w.id
                                                        partyDropdownExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                val needsNewFields = (targetKind == ImportedAccountKind.CUSTOMER && selectedCustomerId == null) ||
                                    (targetKind == ImportedAccountKind.WHOLESALER && selectedWholesalerId == null)
                                if (needsNewFields) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = newPartyName,
                                            onValueChange = { newPartyName = it },
                                            label = { Text(language.pick("نام*", "Name*")) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1.3f)
                                        )
                                        OutlinedTextField(
                                            value = newPartyPhone,
                                            onValueChange = { newPartyPhone = it },
                                            label = { Text(language.pick("فون", "Phone")) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }

                            // KPI Summary Strip
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = UdharCrimson.copy(alpha = 0.1f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(
                                            text = if (targetKind == ImportedAccountKind.CUSTOMER) language.pick("ادھار دیا", "Debit") else language.pick("مال خریدا", "Purchased"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = UdharCrimson
                                        )
                                        Text(formatPkr(debitTotal, language), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = UdharCrimson)
                                    }
                                }
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = ProfitGreen.copy(alpha = 0.1f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(
                                            text = if (targetKind == ImportedAccountKind.CUSTOMER) language.pick("رقم وصول", "Credit") else language.pick("رقم ادا کی", "Paid"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ProfitGreen
                                        )
                                        Text(formatPkr(creditTotal, language), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = ProfitGreen)
                                    }
                                }
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = KhataRoyalIndigo.copy(alpha = 0.1f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(language.pick("خالص فرق", "Net"), style = MaterialTheme.typography.labelSmall, color = KhataRoyalIndigo)
                                        Text(formatPkr(netTotal, language), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = KhataRoyalIndigo)
                                    }
                                }
                            }

                            // Bulk controls
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { onToggleAllRows(!allSelected) }
                                ) {
                                    Checkbox(
                                        checked = allSelected,
                                        onCheckedChange = { onToggleAllRows(it) }
                                    )
                                    Text(
                                        text = language.pick("سب (${selectedRows.size}/${parsed.rows.size})", "All (${selectedRows.size})"),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                OutlinedButton(
                                    onClick = onFlipAllDirections,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text(language.pick("ان / آؤٹ الٹیں", "Flip In/Out"), style = MaterialTheme.typography.labelSmall)
                                }
                            }

                            HorizontalDivider()

                            // Preview List
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .testTag("ledger_import_preview_list"),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(parsed.rows, key = { it.id }) { row ->
                                    val debitLabel = if (targetKind == ImportedAccountKind.CUSTOMER) {
                                        language.pick("ادھار دیا (آؤٹ)", "Udhar Out")
                                    } else {
                                        language.pick("مال خریدا", "Stock In")
                                    }
                                    val creditLabel = if (targetKind == ImportedAccountKind.CUSTOMER) {
                                        language.pick("رقم وصول (ان)", "Received In")
                                    } else {
                                        language.pick("رقم ادا کی", "Paid Out")
                                    }
                                    val dirColor = if (row.isDebitOrPurchase) UdharCrimson else ProfitGreen

                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (row.selected) dirColor.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                        ),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (row.selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = row.selected,
                                                onCheckedChange = { checked ->
                                                    onUpdateRow(row.id) { it.copy(selected = checked) }
                                                }
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                                        shape = RoundedCornerShape(6.dp)
                                                    ) {
                                                        Text(
                                                            text = row.dateIso + if (row.timeStr.isNotBlank()) " ${row.timeStr}" else "",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                    if (row.partyName.isNotBlank()) {
                                                        Text(
                                                            text = row.partyName,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = KhataRoyalIndigo,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                if (row.note.isNotBlank() || row.invoiceOrRef.isNotBlank()) {
                                                    Text(
                                                        text = listOf(
                                                            row.invoiceOrRef.takeIf { it.isNotBlank() }?.let { "#$it" },
                                                            row.note.takeIf { it.isNotBlank() }
                                                        ).filterNotNull().joinToString(" • "),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Column(
                                                horizontalAlignment = Alignment.End,
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = formatPkr(row.amount, language),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = dirColor
                                                )
                                                Surface(
                                                    color = dirColor.copy(alpha = 0.14f),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.clickable {
                                                        onUpdateRow(row.id) { it.copy(isDebitOrPurchase = !it.isDebitOrPurchase) }
                                                    }
                                                ) {
                                                    Text(
                                                        text = if (row.isDebitOrPurchase) debitLabel else creditLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = dirColor,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Bottom Confirm Button
                            val canSave = selectedRows.isNotEmpty() && !isBusy
                            Button(
                                onClick = {
                                    if (targetKind == ImportedAccountKind.CUSTOMER) {
                                        onCommitCustomerImport(
                                            if (useMultiPartyByRowName) null else selectedCustomerId,
                                            newPartyName.ifBlank { parsed.detectedPartyName },
                                            newPartyPhone.ifBlank { parsed.detectedPartyPhone }
                                        )
                                    } else {
                                        onCommitWholesalerImport(
                                            if (useMultiPartyByRowName) null else selectedWholesalerId,
                                            newPartyName.ifBlank { parsed.detectedPartyName },
                                            newPartyPhone.ifBlank { parsed.detectedPartyPhone },
                                            newPartyCity
                                        )
                                    }
                                },
                                enabled = canSave,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (targetKind == ImportedAccountKind.WHOLESALER) StockTerracottaDark else ProfitGreen
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp, bottom = 4.dp)
                                    .height(52.dp)
                                    .testTag("ledger_import_confirm_save_btn")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null)
                                Spacer(Modifier.size(8.dp))
                                Text(
                                    text = language.pick(
                                        "منتخب ${selectedRows.size} انٹریاں کھاتہ میں شامل کریں",
                                        "Import ${selectedRows.size} Selected Entries"
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
