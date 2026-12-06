package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PriceChange
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Product
import com.example.data.RationBillDraft
import com.example.data.RationCardItem
import com.example.data.RationCartItem
import com.example.i18n.AppLanguage
import com.example.i18n.formatLtrCode
import com.example.i18n.formatPkr
import com.example.i18n.formatQty
import com.example.i18n.pick
import com.example.i18n.unitLabel
import com.example.ui.components.InlineQuickMeasureAndRupeeStrip
import com.example.ui.components.LtrCodeOutlinedTextField
import com.example.ui.components.LtrCodeText
import com.example.ui.components.PagedViewport
import com.example.ui.components.PinnedBottomQuickMeasureBar
import com.example.ui.components.QuickMeasureCalculator
import com.example.ui.components.SharedBuyByRupeeDialog
import com.example.ui.components.SharedCustomWeightDialog
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldPrimaryDark
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.RationAmberGold
import com.example.ui.theme.RationImperialGreen
import com.example.ui.theme.SaffronSecondary
import com.example.ui.theme.UdharCrimson

private val BILLING_FEE_PRESETS = listOf(0L, 50L, 100L, 150L, 200L)

@Composable
fun MaryamRationBillingPage(
    language: AppLanguage,
    draft: RationBillDraft,
    rationItems: List<RationCardItem>,
    alreadyUsedThisMonth: Double,
    isBusy: Boolean,
    onBackToCardSelection: () -> Unit,
    onUpdateDraft: ((RationBillDraft) -> RationBillDraft) -> Unit,
    onAddOrIncrementCart: (RationCardItem, Double) -> Unit,
    onSetCartQuantity: (RationCardItem, Double) -> Unit,
    onSetCartCustomPrice: (String, Double?) -> Unit,
    onLoadStandard3000Pack: () -> Unit,
    onClearCartOnly: () -> Unit,
    onDiscardDraft: () -> Unit,
    onCheckoutBill: () -> Unit,
    allProducts: List<Product> = emptyList()
) {
    BackHandler { onBackToCardSelection() }

    val productsById = remember(allProducts) { allProducts.associateBy { it.id } }
    var searchQuery by remember { mutableStateOf("") }
    var showOnlySelected by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var showQuotaEditorDialog by remember { mutableStateOf(false) }
    var editingPriceItem by remember { mutableStateOf<RationCartItem?>(null) }
    var editingQtyItem by remember { mutableStateOf<RationCartItem?>(null) }
    var rupeeCalcItem by remember { mutableStateOf<RationCardItem?>(null) }
    var focusedItemId by remember { mutableStateOf<String?>(null) }
    var itemsPage by remember { mutableIntStateOf(0) }

    val cartItems = draft.cartItems
    val cartMap = remember(cartItems) { cartItems.associateBy { it.item.id } }

    // Ensure items added in a saved draft still appear even if Show Selected Only is toggled
    val catalogPlusDraftItems = remember(rationItems, cartItems) {
        val existingIds = rationItems.map { it.id }.toSet()
        val extraFromDraft = cartItems.map { it.item }.filter { it.id !in existingIds }
        rationItems + extraFromDraft
    }
    val focusedItem = remember(focusedItemId, catalogPlusDraftItems) {
        focusedItemId?.let { id -> catalogPlusDraftItems.firstOrNull { it.id == id } }
    }

    val filteredItems = remember(catalogPlusDraftItems, searchQuery, showOnlySelected, cartMap) {
        val q = searchQuery.trim().lowercase()
        catalogPlusDraftItems.filter { item ->
            val matchesCart = !showOnlySelected || cartMap.containsKey(item.id)
            val matchesQuery = q.isBlank() ||
                item.nameUrdu.lowercase().contains(q) ||
                item.nameEnglish.lowercase().contains(q)
            matchesCart && matchesQuery
        }
    }

    val subsidyLimit = (draft.subsidyLimitStr.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 1_000_000.0)
    val feeDeduction = (draft.feeDeductionStr.toDoubleOrNull() ?: 0.0).coerceIn(0.0, subsidyLimit)
    val perMonthNet = (subsidyLimit - feeDeduction).coerceAtLeast(0.0)
    val netRationValue = (perMonthNet * draft.selectedMonths.coerceIn(1, 3)).coerceAtLeast(0.0)
    val availableAllowance = (netRationValue - alreadyUsedThisMonth).coerceAtLeast(0.0)
    val cartTotal = cartItems.sumOf { it.lineTotal }
    val subsidyDeducted = cartTotal.coerceAtMost(availableAllowance)
    val extraCashNeeded = (cartTotal - subsidyDeducted).coerceAtLeast(0.0)
    val remainingAllowance = (availableAllowance - subsidyDeducted).coerceAtLeast(0.0)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Dedicated Full-Screen Card & Beneficiary Header
            Surface(
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.3.dp, GoldShimmer.copy(alpha = 0.75f)),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(EmeraldPrimaryDark, RationImperialGreen, EmeraldPrimary)))
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onBackToCardSelection,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ration_billing_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = language.pick("کارڈ اسکرین پر واپس", "Back to Card Screen"),
                                tint = Color.White
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onBackToCardSelection() }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = draft.beneficiaryName.ifBlank {
                                        language.pick("راشن کارڈ بلنگ", "Ration Card Billing")
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (draft.scannedViaNfc) {
                                    Surface(
                                        color = ProfitGreen,
                                        shape = RoundedCornerShape(50.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                                            Text("CARD", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                            val cardOrUid = draft.cardNumber.ifBlank { draft.cardUid }
                            if (cardOrUid.isNotBlank()) {
                                val headerCodeText = if (draft.cnic.isNotBlank()) {
                                    "$cardOrUid • ${draft.cnic}"
                                } else {
                                    cardOrUid
                                }
                                LtrCodeText(
                                    text = headerCodeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GoldShimmer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(
                                    text = buildString {
                                        append(language.pick("دستی کارڈ", "Manual Card"))
                                        if (draft.cnic.isNotBlank()) append(" • ${formatLtrCode(draft.cnic)}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GoldShimmer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = { showQuotaEditorDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ration_billing_quota_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = language.pick("کوٹہ اور فیس تبدیل کریں", "Edit Quota & Fee"),
                                tint = GoldShimmer
                            )
                        }

                        IconButton(
                            onClick = { showDiscardConfirm = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ration_billing_discard_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = language.pick("مسودہ ختم کریں", "Discard Draft"),
                                tint = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }

                    // Live Months Selector & Card Allowance Pill Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            listOf(1, 2, 3).forEach { m ->
                                val selected = draft.selectedMonths == m
                                Surface(
                                    onClick = { onUpdateDraft { it.copy(selectedMonths = m) } },
                                    color = if (selected) GoldShimmer else Color.White.copy(alpha = 0.16f),
                                    contentColor = if (selected) EmeraldPrimaryDark else Color.White,
                                    shape = RoundedCornerShape(50.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = language.pick("$m مہینہ", "${m}M"),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            onClick = { showQuotaEditorDialog = true },
                            color = if (extraCashNeeded > 0.0) RationAmberGold else Color.Black.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = if (extraCashNeeded > 0.0) {
                                    language.pick(
                                        "اضافی نقد: ${formatPkr(extraCashNeeded, language)}",
                                        "Extra Cash: ${formatPkr(extraCashNeeded, language)}"
                                    )
                                } else {
                                    language.pick(
                                        "باقی کارڈ: ${formatPkr(remainingAllowance, language)}",
                                        "Card Left: ${formatPkr(remainingAllowance, language)}"
                                    )
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 2. Search + Quick Filter & 3000 Pack Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        itemsPage = 0
                    },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = if (searchQuery.isNotBlank()) {
                        {
                            IconButton(onClick = {
                                searchQuery = ""
                                itemsPage = 0
                            }) {
                                Icon(Icons.Default.Close, contentDescription = language.pick("صاف کریں", "Clear"), modifier = Modifier.size(18.dp))
                            }
                        }
                    } else null,
                    placeholder = { Text(language.pick("راشن آئٹم تلاش کریں...", "Search ration items..."), style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.weight(1f)
                )

                FilledTonalButton(
                    onClick = onLoadStandard3000Pack,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(50.dp).testTag("ration_billing_pack_3000_btn")
                ) {
                    Text(
                        text = language.pick("3000 پیک", "3000 Pack"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Quick View Filter Chips: All vs Selected in Bill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !showOnlySelected,
                    onClick = {
                        showOnlySelected = false
                        itemsPage = 0
                    },
                    label = {
                        Text(
                            text = language.pick("تمام اشیاء (${catalogPlusDraftItems.size})", "All Items (${catalogPlusDraftItems.size})"),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RationImperialGreen,
                        selectedLabelColor = Color.White,
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = showOnlySelected,
                    onClick = {
                        showOnlySelected = true
                        itemsPage = 0
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.ShoppingCart,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = language.pick("بل میں شامل (${cartItems.size})", "In Bill (${cartItems.size})"),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium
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

            // 3. Full-Viewport Comfortable Item Selection List
            if (filteredItems.isEmpty()) {
                Card(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ShoppingCart,
                            contentDescription = null,
                            tint = RationImperialGreen.copy(alpha = 0.55f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = if (showOnlySelected) {
                                language.pick("ابھی بل میں کوئی آئٹم شامل نہیں ہے", "No items selected in the bill yet")
                            } else {
                                language.pick("اس تلاش سے کوئی آئٹم نہیں ملا", "No ration items match your search")
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (showOnlySelected) {
                            Spacer(Modifier.height(10.dp))
                            FilledTonalButton(onClick = { showOnlySelected = false }) {
                                Text(language.pick("تمام اشیاء دیکھیں", "Browse All Items"))
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("ration_billing_items_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredItems, key = { it.id }) { item ->
                        val cartEntry = cartMap[item.id]
                        val inCartQty = cartEntry?.quantity ?: 0.0
                        val activeUnitPrice = cartEntry?.effectivePrice ?: item.price
                        val hasCustomPrice = cartEntry?.customUnitPrice != null
                        val isFocused = focusedItemId == item.id

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { focusedItemId = item.id }
                                .testTag("ration_item_card_${item.id}"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (inCartQty > 0.0) {
                                    MaterialTheme.colorScheme.surface
                                } else {
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)
                                }
                            ),
                            border = when {
                                isFocused -> BorderStroke(2.dp, GoldShimmer)
                                inCartQty > 0.0 -> BorderStroke(1.6.dp, RationImperialGreen)
                                else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            },
                            elevation = CardDefaults.cardElevation(defaultElevation = if (isFocused || inCartQty > 0.0) 3.dp else 1.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.nameUrdu.ifBlank { item.nameEnglish },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.nameEnglish.isNotBlank() && item.nameUrdu.isNotBlank()) {
                                            Text(
                                                text = item.nameEnglish,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        val linkedProd = productsById[item.id]
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${formatPkr(activeUnitPrice, language)} / ${unitLabel(item.unit, language)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (hasCustomPrice) SaffronSecondary else RationImperialGreen
                                            )
                                            if (linkedProd != null) {
                                                Text(
                                                    text = "• ${language.pick("اسٹاک", "Stock")}: ${QuickMeasureCalculator.formatExactQty3(linkedProd.stockQty)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (linkedProd.isOutOfStock()) UdharCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (cartEntry != null && inCartQty > 0.0) {
                                                Text(
                                                    text = "= ${formatPkr(cartEntry.lineTotal, language)}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = ProfitGreen
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (cartEntry != null) {
                                            IconButton(
                                                onClick = { editingPriceItem = cartEntry },
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.PriceChange,
                                                    contentDescription = language.pick("ریٹ تبدیل کریں", "Edit Unit Price"),
                                                    tint = SaffronSecondary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            FilledTonalIconButton(
                                                onClick = {
                                                    focusedItemId = item.id
                                                    val step = if (QuickMeasureCalculator.isWeightOrVolumeUnit(item.unit)) 0.25 else 1.0
                                                    onAddOrIncrementCart(item, -step)
                                                },
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Remove,
                                                    contentDescription = language.pick("کم کریں", "Decrease"),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Surface(
                                                onClick = {
                                                    focusedItemId = item.id
                                                    editingQtyItem = cartEntry
                                                },
                                                color = RationImperialGreen,
                                                shape = RoundedCornerShape(50.dp),
                                                modifier = Modifier.height(36.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(horizontal = 12.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = QuickMeasureCalculator.formatExactQty3(inCartQty),
                                                        color = Color.White,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                }
                                            }
                                            FilledIconButton(
                                                onClick = {
                                                    focusedItemId = item.id
                                                    onAddOrIncrementCart(item, 1.0)
                                                },
                                                colors = IconButtonDefaults.filledIconButtonColors(containerColor = RationImperialGreen),
                                                modifier = Modifier.size(40.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Add,
                                                    contentDescription = language.pick("بڑھائیں", "Increase"),
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        } else {
                                            FilledTonalButton(
                                                onClick = {
                                                    focusedItemId = item.id
                                                    onAddOrIncrementCart(item, 1.0)
                                                },
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.height(42.dp)
                                            ) {
                                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(language.pick("شامل", "Add"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }

                                InlineQuickMeasureAndRupeeStrip(
                                    unit = item.unit,
                                    unitPrice = activeUnitPrice,
                                    currentQty = inCartQty,
                                    currentLineTotal = cartEntry?.lineTotal ?: 0.0,
                                    accentColor = RationImperialGreen,
                                    language = language,
                                    onSelectWeight = { selectedWeight ->
                                        focusedItemId = item.id
                                        onSetCartQuantity(item, selectedWeight)
                                    },
                                    onSelectRupeeAmount = { amountPkr ->
                                        focusedItemId = item.id
                                        val exactWeight = QuickMeasureCalculator.quantityForRupeeAmount(amountPkr.toDouble(), activeUnitPrice)
                                        if (exactWeight > 0.0) onSetCartQuantity(item, exactWeight)
                                    },
                                    onOpenCustomWeight = {
                                        focusedItemId = item.id
                                        editingQtyItem = cartEntry ?: RationCartItem(item = item, quantity = inCartQty)
                                    },
                                    onOpenCustomRupee = {
                                        focusedItemId = item.id
                                        rupeeCalcItem = item
                                    },
                                    testTagPrefix = "ration_item_${item.id}"
                                )
                            }
                        }
                    }
                }
            }

            if (focusedItem != null) {
                val focusedEntry = cartMap[focusedItem.id]
                val focusedPrice = focusedEntry?.effectivePrice ?: focusedItem.price
                PinnedBottomQuickMeasureBar(
                    itemName = focusedItem.nameUrdu.ifBlank { focusedItem.nameEnglish },
                    unit = focusedItem.unit,
                    unitPrice = focusedPrice,
                    currentQty = focusedEntry?.quantity ?: 0.0,
                    currentLineTotal = focusedEntry?.lineTotal ?: 0.0,
                    accentColor = RationImperialGreen,
                    language = language,
                    onSelectWeight = { weight -> onSetCartQuantity(focusedItem, weight) },
                    onSelectRupeeAmount = { amountPkr ->
                        val exactWeight = QuickMeasureCalculator.quantityForRupeeAmount(amountPkr.toDouble(), focusedPrice)
                        if (exactWeight > 0.0) onSetCartQuantity(focusedItem, exactWeight)
                    },
                    onOpenCustomWeight = {
                        editingQtyItem = focusedEntry ?: RationCartItem(item = focusedItem, quantity = 0.0)
                    },
                    onOpenCustomRupee = { rupeeCalcItem = focusedItem },
                    onRemoveItem = { onSetCartQuantity(focusedItem, 0.0) },
                    onCloseBar = { focusedItemId = null },
                    testTagPrefix = "ration"
                )
            }

            // 4. Dedicated Pinned Checkout & Totals Bar (Always visible, no bottom sheet)
            Surface(
                color = EmeraldPrimaryDark,
                contentColor = Color.White,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.3.dp, GoldShimmer),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = language.pick("کل بل (${cartItems.size} آئٹم)", "Bill Total (${cartItems.size})"),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                            Text(
                                text = formatPkr(cartTotal, language),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = GoldShimmer
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = language.pick("کارڈ کٹوتی", "Card Cut"),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                            Text(
                                text = formatPkr(subsidyDeducted, language),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = if (extraCashNeeded > 0.0) language.pick("نقد وصولی", "Extra Cash") else language.pick("کارڈ بقایا", "Card Left"),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                            Text(
                                text = formatPkr(if (extraCashNeeded > 0.0) extraCashNeeded else remainingAllowance, language),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (extraCashNeeded > 0.0) GoldShimmer else Color(0xFF81F7B4)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (cartItems.isNotEmpty()) {
                            OutlinedButton(
                                onClick = onClearCartOnly,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier.height(50.dp)
                            ) {
                                Text(language.pick("کارٹ صاف", "Clear"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }

                        Button(
                            onClick = onCheckoutBill,
                            enabled = cartItems.isNotEmpty() && !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldShimmer,
                                contentColor = EmeraldPrimaryDark,
                                disabledContainerColor = Color.White.copy(alpha = 0.2f),
                                disabledContentColor = Color.White.copy(alpha = 0.55f)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("ration_checkout_button")
                        ) {
                            Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = language.pick("بل محفوظ کریں اور رسید بنائیں", "Save Bill & Print Receipt"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    // Custom Unit Price Dialog
    val priceTarget = editingPriceItem
    if (priceTarget != null) {
        var newRateStr by remember(priceTarget) {
            mutableStateOf(
                if (priceTarget.effectivePrice % 1.0 == 0.0) priceTarget.effectivePrice.toLong().toString()
                else priceTarget.effectivePrice.toString()
            )
        }
        AlertDialog(
            onDismissRequest = { editingPriceItem = null },
            title = { Text(language.pick("قیمت تبدیل کریں", "Edit Unit Price"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = priceTarget.item.nameUrdu.ifBlank { priceTarget.item.nameEnglish },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = newRateStr,
                        onValueChange = { newRateStr = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text(language.pick("نئی قیمت فی یونٹ (روپے)", "New Price per Unit (PKR)")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        newRateStr.toDoubleOrNull()?.let { parsed ->
                            onSetCartCustomPrice(priceTarget.item.id, parsed)
                        }
                        editingPriceItem = null
                    }
                ) { Text(language.pick("لاگو کریں", "Apply")) }
            },
            dismissButton = {
                TextButton(onClick = { editingPriceItem = null }) {
                    Text(language.pick("منسوخ", "Cancel"))
                }
            }
        )
    }

    // Custom Quantity Dialog (supports ادھ پاؤ, پاؤ, آدھا کلو, تین پاؤ & decimals)
    val qtyTarget = editingQtyItem
    if (qtyTarget != null) {
        SharedCustomWeightDialog(
            itemName = qtyTarget.item.nameUrdu.ifBlank { qtyTarget.item.nameEnglish },
            unit = qtyTarget.item.unit,
            unitPrice = qtyTarget.effectivePrice,
            language = language,
            currentCartQty = qtyTarget.quantity,
            onApplyWeight = { newQty ->
                focusedItemId = qtyTarget.item.id
                onSetCartQuantity(qtyTarget.item, newQty)
                editingQtyItem = null
            },
            onSwitchToRupeeCalc = {
                val targetItem = qtyTarget.item
                editingQtyItem = null
                rupeeCalcItem = targetItem
            },
            onDismiss = { editingQtyItem = null }
        )
    }

    // Buy by Rupee Amount Dialog (e.g. Rs. 50 / 100 / 200 / 300 / 400 -> exact weight)
    val rupeeTarget = rupeeCalcItem
    if (rupeeTarget != null) {
        val currentEntry = cartMap[rupeeTarget.id]
        val currentCartQty = currentEntry?.quantity ?: 0.0
        val unitRate = currentEntry?.effectivePrice ?: rupeeTarget.price
        SharedBuyByRupeeDialog(
            itemName = rupeeTarget.nameUrdu.ifBlank { rupeeTarget.nameEnglish },
            unit = rupeeTarget.unit,
            unitPrice = unitRate,
            language = language,
            currentCartQty = currentCartQty,
            onApplyRupeeWeight = { exactWeight, replaceExisting ->
                focusedItemId = rupeeTarget.id
                if (replaceExisting || currentCartQty <= 0.0) {
                    onSetCartQuantity(rupeeTarget, exactWeight)
                } else {
                    onAddOrIncrementCart(rupeeTarget, exactWeight)
                }
                rupeeCalcItem = null
            },
            onDismiss = { rupeeCalcItem = null }
        )
    }

    // Quota, Fee, Months & Note Quick Editor Dialog
    if (showQuotaEditorDialog) {
        var editName by remember(showQuotaEditorDialog) { mutableStateOf(draft.beneficiaryName) }
        var editCardNo by remember(showQuotaEditorDialog) { mutableStateOf(draft.cardNumber) }
        var editMonths by remember(showQuotaEditorDialog) { mutableIntStateOf(draft.selectedMonths.coerceIn(1, 3)) }
        var editQuotaStr by remember(showQuotaEditorDialog) { mutableStateOf(draft.subsidyLimitStr) }
        var editFeeStr by remember(showQuotaEditorDialog) { mutableStateOf(draft.feeDeductionStr) }
        var editNote by remember(showQuotaEditorDialog) { mutableStateOf(draft.note) }

        AlertDialog(
            onDismissRequest = { showQuotaEditorDialog = false },
            title = { Text(language.pick("کارڈ، کوٹہ اور فیس سیٹنگ", "Card, Quota & Fee Settings"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text(language.pick("صارف کا نام", "Beneficiary Name")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LtrCodeOutlinedTextField(
                        value = editCardNo,
                        onValueChange = { editCardNo = it },
                        label = language.pick("کارڈ نمبر", "Card Number"),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(language.pick("مہینے:", "Months:"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        listOf(1, 2, 3).forEach { m ->
                            FilterChip(
                                selected = editMonths == m,
                                onClick = { editMonths = m },
                                label = { Text(language.pick("$m مہینہ", "$m Mo"), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = editQuotaStr,
                            onValueChange = { editQuotaStr = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(language.pick("ماہانہ کوٹہ", "Quota")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = editFeeStr,
                            onValueChange = { editFeeStr = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(language.pick("سروس فیس", "Fee")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BILLING_FEE_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = editFeeStr.toLongOrNull() == preset,
                                onClick = { editFeeStr = preset.toString() },
                                label = { Text("$preset", style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = editNote,
                        onValueChange = { editNote = it },
                        label = { Text(language.pick("نوٹ / تفصیل (اختیاری)", "Bill Note (Optional)")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateDraft {
                            it.copy(
                                beneficiaryName = editName,
                                cardNumber = editCardNo,
                                selectedMonths = editMonths,
                                subsidyLimitStr = editQuotaStr.ifBlank { "3000" },
                                feeDeductionStr = editFeeStr,
                                note = editNote
                            )
                        }
                        showQuotaEditorDialog = false
                    }
                ) { Text(language.pick("محفوظ کریں", "Save")) }
            },
            dismissButton = {
                TextButton(onClick = { showQuotaEditorDialog = false }) {
                    Text(language.pick("منسوخ", "Cancel"))
                }
            }
        )
    }

    // Discard Unsaved Draft Confirmation Dialog
    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            title = { Text(language.pick("غیر محفوظ بل ختم کریں؟", "Discard Unsaved Draft?"), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    language.pick(
                        "یہ مسودہ اسکرین آف یا لاک ہونے پر بھی محفوظ رہتا ہے۔ کیا آپ واقعی کارڈ اور کارٹ کا تمام غیر محفوظ ڈیٹا صاف کرنا چاہتے ہیں؟",
                        "This draft stays saved across screen lock and re-login. Are you sure you want to discard the selected card and items?"
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardConfirm = false
                        onDiscardDraft()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = UdharCrimson)
                ) {
                    Text(language.pick("ہاں، مسودہ ختم کریں", "Yes, Discard Draft"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) {
                    Text(language.pick("نہیں، جاری رکھیں", "Keep Editing"))
                }
            }
        )
    }
}
