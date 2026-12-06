package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.RationCardBill
import com.example.data.RationCardItem
import com.example.data.RationCartItem
import com.example.i18n.AppLanguage
import com.example.i18n.formatPkr
import com.example.i18n.formatQty
import com.example.i18n.pick
import com.example.i18n.unitLabel
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.SaffronSecondary
import com.example.ui.theme.UdharCrimson
import java.util.Locale
import kotlin.math.round

private val EDITOR_FEE_PRESETS = listOf(0, 50, 70, 80, 100)

private fun formatEditorNum(value: Double): String {
    val r = round(value * 1000.0) / 1000.0
    return if (r % 1.0 == 0.0) r.toLong().toString()
    else String.format(Locale.US, "%.3f", r).trimEnd('0').trimEnd('.')
}

@Composable
fun RationBillEditorDialog(
    bill: RationCardBill,
    rationItems: List<RationCardItem>,
    language: AppLanguage,
    isBusy: Boolean,
    onSaveUpdatedBill: (
        updatedItems: List<RationCartItem>,
        beneficiaryName: String,
        cardNumber: String,
        cnic: String,
        phone: String,
        subsidyLimit: Double,
        feeDeduction: Double,
        note: String
    ) -> Unit,
    onDeleteBill: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val catalogById = remember(rationItems) { rationItems.associateBy { it.id } }
    val editableItems = remember(bill.id) {
        mutableStateListOf<RationCartItem>().apply {
            bill.items.forEach { orderItem ->
                val catalogItem = catalogById[orderItem.productId] ?: RationCardItem(
                    id = orderItem.productId.ifBlank { "item_${orderItem.nameEnglish}_${size}" },
                    nameUrdu = orderItem.nameUrdu,
                    nameEnglish = orderItem.nameEnglish,
                    unit = orderItem.unit.ifBlank { "pcs" },
                    price = orderItem.unitPrice
                )
                val customPrice = if (kotlin.math.abs(orderItem.unitPrice - catalogItem.price) > 0.001) {
                    orderItem.unitPrice
                } else {
                    null
                }
                add(RationCartItem(item = catalogItem, quantity = orderItem.quantity, customUnitPrice = customPrice))
            }
        }
    }

    var beneficiaryName by remember(bill.id) { mutableStateOf(bill.beneficiaryName) }
    var cardNumber by remember(bill.id) { mutableStateOf(bill.cardNumber) }
    var cnic by remember(bill.id) { mutableStateOf(bill.cnic) }
    var phone by remember(bill.id) { mutableStateOf(bill.phone) }
    var subsidyLimitStr by remember(bill.id) { mutableStateOf(formatEditorNum(bill.subsidyLimit)) }
    var feeDeductionStr by remember(bill.id) { mutableStateOf(formatEditorNum(bill.feeDeduction)) }
    var noteStr by remember(bill.id) { mutableStateOf(bill.note) }

    var showAddItemPicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val safeLimit = (subsidyLimitStr.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 1_000_000.0)
    val safeFee = (feeDeductionStr.toDoubleOrNull() ?: 0.0).coerceIn(0.0, safeLimit)
    val netQuota = (safeLimit - safeFee).coerceAtLeast(0.0)
    val totalAmount = editableItems.sumOf { it.lineTotal }
    val cardUsed = totalAmount.coerceAtMost(netQuota)
    val cashTopUp = (totalAmount - cardUsed).coerceAtLeast(0.0)
    val remainingQuota = (netQuota - cardUsed).coerceAtLeast(0.0)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 740.dp)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            tint = EmeraldPrimary
                        )
                        Column {
                            Text(
                                text = language.pick("POS کارڈ بل ایڈٹ کریں", "Edit POS Ration Bill"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                            Text(
                                text = "${bill.billNumber} • ${bill.monthKey}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("ration_bill_editor_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = language.pick("بل ڈیلیٹ کریں", "Delete Bill"),
                                tint = UdharCrimson
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("ration_bill_editor_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = language.pick("بند کریں", "Close")
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = beneficiaryName,
                        onValueChange = { beneficiaryName = it },
                        label = { Text(language.pick("صارف کا نام*", "Beneficiary Name*")) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ration_editor_name_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LtrCodeOutlinedTextField(
                            value = cardNumber,
                            onValueChange = { cardNumber = it },
                            label = language.pick("کارڈ نمبر", "Card #"),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        LtrCodeOutlinedTextField(
                            value = cnic,
                            onValueChange = { cnic = it },
                            label = language.pick("شناختی کارڈ", "CNIC"),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LtrCodeOutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = language.pick("موبائل نمبر", "Phone"),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = noteStr,
                            onValueChange = { noteStr = it },
                            label = { Text(language.pick("نوٹ", "Note")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = subsidyLimitStr,
                            onValueChange = { subsidyLimitStr = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(language.pick("کل کوٹہ (Rs.)", "Total Quota")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = feeDeductionStr,
                            onValueChange = { feeDeductionStr = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(language.pick("سروس فیس (Rs.)", "Service Fee")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        EDITOR_FEE_PRESETS.forEach { presetFee ->
                            FilterChip(
                                selected = safeFee.toLong() == presetFee.toLong(),
                                onClick = { feeDeductionStr = presetFee.toString() },
                                label = {
                                    Text(
                                        text = "$presetFee",
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = language.pick(
                                "بل کی اشیاء (${editableItems.size})",
                                "Bill Items (${editableItems.size})"
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        FilledTonalButton(
                            onClick = { showAddItemPicker = true },
                            modifier = Modifier.testTag("ration_editor_add_item_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(4.dp))
                            Text(language.pick("آئٹم شامل کریں", "Add Item"))
                        }
                    }

                    if (editableItems.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = UdharCrimson.copy(alpha = 0.08f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = language.pick(
                                    "کم از کم ایک آئٹم شامل کریں یا بل ڈیلیٹ کریں۔",
                                    "Add at least one item to save or delete this bill."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = UdharCrimson,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        editableItems.forEachIndexed { idx, cartItem ->
                            EditableRationCartItemRow(
                                cartItem = cartItem,
                                language = language,
                                onUpdate = { updated -> editableItems[idx] = updated },
                                onRemove = { editableItems.removeAt(idx) }
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(language.pick("خالص کوٹہ:", "Net Quota:"), style = MaterialTheme.typography.bodySmall)
                                Text(formatPkr(netQuota, language), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(language.pick("نیا بل ٹوٹل:", "Updated Bill Total:"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(formatPkr(totalAmount, language), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = EmeraldPrimary)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(language.pick("کارڈ سے کٹوتی:", "Card Used:"), style = MaterialTheme.typography.bodySmall)
                                Text(formatPkr(cardUsed, language), style = MaterialTheme.typography.bodySmall, color = ProfitGreen, fontWeight = FontWeight.SemiBold)
                            }
                            if (cashTopUp > 0.0) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(language.pick("اضافی نقد:", "Extra Cash:"), style = MaterialTheme.typography.bodySmall)
                                    Text(formatPkr(cashTopUp, language), style = MaterialTheme.typography.bodySmall, color = SaffronSecondary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(language.pick("بقایا بیلنس:", "Remaining Balance:"), style = MaterialTheme.typography.bodySmall)
                                Text(formatPkr(remainingQuota, language), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(0.85f)
                    ) {
                        Text(language.pick("منسوخ", "Cancel"))
                    }
                    Button(
                        onClick = {
                            onSaveUpdatedBill(
                                editableItems.toList(),
                                beneficiaryName,
                                cardNumber,
                                cnic,
                                phone,
                                safeLimit,
                                safeFee,
                                noteStr
                            )
                        },
                        enabled = !isBusy && editableItems.isNotEmpty() && totalAmount > 0.0,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("ration_bill_editor_save_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(language.pick("تبدیلیاں محفوظ کریں", "Save Changes"), maxLines = 1)
                    }
                }
            }
        }
    }

    if (showAddItemPicker) {
        var search by remember { mutableStateOf("") }
        val filtered = remember(rationItems, search) {
            val q = search.trim().lowercase()
            if (q.isBlank()) rationItems
            else rationItems.filter { it.nameUrdu.lowercase().contains(q) || it.nameEnglish.lowercase().contains(q) }
        }
        AlertDialog(
            onDismissRequest = { showAddItemPicker = false },
            title = { Text(language.pick("راشن آئٹم شامل کریں", "Add Ration Item")) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text(language.pick("تلاش کریں...", "Search...")) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered, key = { it.id }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .clickable {
                                        val existingIdx = editableItems.indexOfFirst { it.item.id == item.id }
                                        if (existingIdx >= 0) {
                                            val cur = editableItems[existingIdx]
                                            editableItems[existingIdx] = cur.copy(quantity = cur.quantity + 1.0)
                                        } else {
                                            editableItems.add(RationCartItem(item = item, quantity = 1.0))
                                        }
                                        showAddItemPicker = false
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (language == AppLanguage.URDU) item.nameUrdu else item.nameEnglish,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${formatPkr(item.price, language)} / ${unitLabel(item.unit, language)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldPrimary
                                    )
                                }
                                Icon(Icons.Default.Add, contentDescription = null, tint = EmeraldPrimary)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAddItemPicker = false }) {
                    Text(language.pick("بند کریں", "Close"))
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(language.pick("POS بل ڈیلیٹ کریں؟", "Delete POS Bill?")) },
            text = {
                Text(
                    language.pick(
                        "کیا آپ واقعی بل #${bill.billNumber} (${bill.beneficiaryName}) کو مستقل طور پر ڈیلیٹ کرنا چاہتے ہیں؟",
                        "Are you sure you want to permanently delete bill #${bill.billNumber} (${bill.beneficiaryName})?"
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteBill(bill.id)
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
private fun EditableRationCartItemRow(
    cartItem: RationCartItem,
    language: AppLanguage,
    onUpdate: (RationCartItem) -> Unit,
    onRemove: () -> Unit
) {
    var qtyText by remember(cartItem.item.id, cartItem.quantity) {
        mutableStateOf(QuickMeasureCalculator.formatExactQty3(cartItem.quantity))
    }
    var rateText by remember(cartItem.item.id, cartItem.effectivePrice) {
        mutableStateOf(formatEditorNum(cartItem.effectivePrice))
    }
    var showCustomWeight by remember { mutableStateOf(false) }
    var showRupeeDialog by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (language == AppLanguage.URDU) cartItem.item.nameUrdu.ifBlank { cartItem.item.nameEnglish } else cartItem.item.nameEnglish.ifBlank { cartItem.item.nameUrdu },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${QuickMeasureCalculator.formatExactQty3(cartItem.quantity)} ${unitLabel(cartItem.item.unit, language)} × ${cartItem.effectivePrice.toLong()} = ${formatPkr(cartItem.lineTotal, language)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = language.pick("آئٹم ہٹائیں", "Remove item"),
                        tint = UdharCrimson
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { raw ->
                        val cleaned = raw.filter { c -> c.isDigit() || c == '.' }
                        qtyText = cleaned
                        val parsed = cleaned.toDoubleOrNull()
                        if (parsed != null && parsed > 0.0) {
                            onUpdate(cartItem.copy(quantity = parsed))
                        }
                    },
                    label = { Text("${language.pick("مقدار", "Qty")} (${unitLabel(cartItem.item.unit, language)})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { raw ->
                        val cleaned = raw.filter { c -> c.isDigit() || c == '.' }
                        rateText = cleaned
                        val parsed = cleaned.toDoubleOrNull()
                        if (parsed != null && parsed >= 0.0) {
                            onUpdate(cartItem.copy(customUnitPrice = parsed))
                        }
                    },
                    label = { Text(language.pick("ریٹ (Rs.)", "Rate (PKR)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            InlineQuickMeasureAndRupeeStrip(
                unit = cartItem.item.unit,
                unitPrice = cartItem.effectivePrice,
                currentQty = cartItem.quantity,
                currentLineTotal = cartItem.lineTotal,
                accentColor = EmeraldPrimary,
                language = language,
                onSelectWeight = { weight ->
                    onUpdate(cartItem.copy(quantity = weight))
                },
                onSelectRupeeAmount = { amountPkr ->
                    val exactWeight = QuickMeasureCalculator.quantityForRupeeAmount(
                        amountPkr.toDouble(),
                        cartItem.effectivePrice
                    )
                    if (exactWeight > 0.0) {
                        onUpdate(cartItem.copy(quantity = exactWeight))
                    }
                },
                onOpenCustomWeight = { showCustomWeight = true },
                onOpenCustomRupee = { showRupeeDialog = true }
            )
        }
    }

    if (showCustomWeight) {
        SharedCustomWeightDialog(
            itemName = if (language == AppLanguage.URDU) cartItem.item.nameUrdu.ifBlank { cartItem.item.nameEnglish } else cartItem.item.nameEnglish.ifBlank { cartItem.item.nameUrdu },
            unit = cartItem.item.unit,
            unitPrice = cartItem.effectivePrice,
            language = language,
            currentCartQty = cartItem.quantity,
            onApplyWeight = { weight ->
                if (weight <= 0.0) onRemove() else onUpdate(cartItem.copy(quantity = weight))
                showCustomWeight = false
            },
            onSwitchToRupeeCalc = {
                showCustomWeight = false
                showRupeeDialog = true
            },
            onDismiss = { showCustomWeight = false }
        )
    }

    if (showRupeeDialog) {
        SharedBuyByRupeeDialog(
            itemName = if (language == AppLanguage.URDU) cartItem.item.nameUrdu.ifBlank { cartItem.item.nameEnglish } else cartItem.item.nameEnglish.ifBlank { cartItem.item.nameUrdu },
            unit = cartItem.item.unit,
            unitPrice = cartItem.effectivePrice,
            language = language,
            currentCartQty = cartItem.quantity,
            onApplyRupeeWeight = { exactWeight, _ ->
                onUpdate(cartItem.copy(quantity = exactWeight))
                showRupeeDialog = false
            },
            onDismiss = { showRupeeDialog = false }
        )
    }
}
