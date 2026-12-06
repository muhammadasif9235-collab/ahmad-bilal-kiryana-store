package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.AppLanguage
import com.example.i18n.formatPkr
import com.example.i18n.pick
import com.example.i18n.unitLabel
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.SaffronSecondary
import com.example.ui.theme.UdharCrimson
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

object QuickMeasureCalculator {
    data class WeightPreset(
        val weight: Double,
        val keyTag: String,
        val inlineUrduKg: String,
        val inlineEngKg: String,
        val inlineUrduLiter: String,
        val inlineEngLiter: String,
        val barUrduKg: String,
        val barEngKg: String,
        val barUrduLiter: String,
        val barEngLiter: String
    ) {
        fun inlineLabel(unit: String, language: AppLanguage): String {
            val isLiter = isLiterUnit(unit)
            return if (isLiter) language.pick(inlineUrduLiter, inlineEngLiter)
            else language.pick(inlineUrduKg, inlineEngKg)
        }

        fun barLabel(unit: String, language: AppLanguage): String {
            val isLiter = isLiterUnit(unit)
            return if (isLiter) language.pick(barUrduLiter, barEngLiter)
            else language.pick(barUrduKg, barEngKg)
        }
    }

    val WEIGHT_PRESETS: List<WeightPreset> = listOf(
        WeightPreset(0.125, "0_125", "ادھ پاؤ", "125g", "ادھ پاؤ", "125ml", "ادھ پاؤ (125g)", "125g", "ادھ پاؤ (125ml)", "125ml"),
        WeightPreset(0.25, "0_25", "پاؤ", "250g", "پاؤ", "250ml", "پاؤ (250g)", "250g", "پاؤ (250ml)", "250ml"),
        WeightPreset(0.5, "0_5", "آدھا کلو", "500g", "آدھا لیٹر", "500ml", "آدھا کلو (500g)", "500g", "آدھا لیٹر (500ml)", "500ml"),
        WeightPreset(0.75, "0_75", "تین پاؤ", "750g", "تین پاؤ", "750ml", "تین پاؤ (750g)", "750g", "تین پاؤ (750ml)", "750ml"),
        WeightPreset(1.0, "1_0", "1 کلو", "1kg", "1 لیٹر", "1L", "1 کلو", "1kg", "1 لیٹر", "1L"),
        WeightPreset(1.5, "1_5", "1.5 کلو", "1.5kg", "1.5 لیٹر", "1.5L", "1.5 کلو", "1.5kg", "1.5 لیٹر", "1.5L"),
        WeightPreset(2.0, "2_0", "2 کلو", "2kg", "2 لیٹر", "2L", "2 کلو", "2kg", "2 لیٹر", "2L")
    )

    val PACK_QTY_PRESETS: List<Double> = listOf(1.0, 2.0, 3.0, 5.0)
    val RUPEE_PRESETS: List<Int> = listOf(50, 100, 200, 300, 400, 500, 1000)

    fun isKgUnit(unit: String): Boolean =
        unit.equals("kg", ignoreCase = true)

    fun isLiterUnit(unit: String): Boolean =
        unit.equals("liter", ignoreCase = true) || unit.equals("l", ignoreCase = true)

    fun isWeightOrVolumeUnit(unit: String): Boolean =
        isKgUnit(unit) || isLiterUnit(unit)

    /**
     * Converts a desired rupee amount (e.g. Rs. 100) at unitPrice (e.g. Rs. 320/kg)
     * into exact weight/quantity (0.3125 kg) so unitPrice * weight == amountPkr cleanly.
     */
    fun quantityForRupeeAmount(amountPkr: Double, unitPrice: Double): Double {
        if (amountPkr <= 0.0 || unitPrice <= 0.0) return 0.0
        return (amountPkr / unitPrice).coerceAtLeast(0.0005)
    }

    fun roundMoney(value: Double): Double = round(value * 100.0) / 100.0

    fun formatExactQty3(qty: Double): String {
        val rounded = round(qty * 1000.0) / 1000.0
        return if (rounded % 1.0 == 0.0) rounded.toLong().toString()
        else String.format(Locale.US, "%.3f", rounded).trimEnd('0').trimEnd('.')
    }

    fun formatMeasureSummary(qty: Double, unit: String, language: AppLanguage): String {
        if (qty <= 0.0) return ""
        val qtyStr = "${formatExactQty3(qty)} ${unitLabel(unit, language)}"
        if (!isWeightOrVolumeUnit(unit)) return qtyStr
        val subAmount = round(qty * 1000.0).toLong()
        val subSuffix = if (isLiterUnit(unit)) "ml" else "g"
        return if (subAmount < 1000L) "$qtyStr ($subAmount$subSuffix)" else qtyStr
    }

    fun isWeightSelected(currentQty: Double, presetWeight: Double): Boolean =
        currentQty > 0.0 && abs(currentQty - presetWeight) < 0.001

    fun isRupeeSelected(currentLineTotal: Double, amountPkr: Int): Boolean =
        currentLineTotal > 0.0 && abs(currentLineTotal - amountPkr.toDouble()) < 0.5
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InlineQuickMeasureAndRupeeStrip(
    unit: String,
    unitPrice: Double,
    currentQty: Double,
    currentLineTotal: Double,
    accentColor: Color,
    language: AppLanguage,
    onSelectWeight: (Double) -> Unit,
    onSelectRupeeAmount: (Int) -> Unit,
    onOpenCustomWeight: () -> Unit,
    onOpenCustomRupee: () -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String? = null
) {
    val isWeightUnit = QuickMeasureCalculator.isWeightOrVolumeUnit(unit)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Row 1: Screen-fitted Weight / Pack Quantity grid (zero horizontal scroll)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isWeightUnit) {
                QuickMeasureCalculator.WEIGHT_PRESETS.forEach { preset ->
                    val selected = QuickMeasureCalculator.isWeightSelected(currentQty, preset.weight)
                    QuickPillChip(
                        text = preset.inlineLabel(unit, language),
                        selected = selected,
                        selectedContainer = accentColor,
                        selectedContent = Color.White,
                        unselectedContainer = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        unselectedContent = MaterialTheme.colorScheme.onSurface,
                        minHeightDp = 28,
                        horizontalPadDp = 7,
                        verticalPadDp = 4,
                        onClick = { onSelectWeight(preset.weight) },
                        modifier = if (testTagPrefix != null) Modifier.testTag("${testTagPrefix}_w_${preset.keyTag}") else Modifier
                    )
                }
            } else {
                QuickMeasureCalculator.PACK_QTY_PRESETS.forEach { presetQty ->
                    val selected = QuickMeasureCalculator.isWeightSelected(currentQty, presetQty)
                    val label = "${QuickMeasureCalculator.formatExactQty3(presetQty)} ${unitLabel(unit, language)}"
                    QuickPillChip(
                        text = label,
                        selected = selected,
                        selectedContainer = accentColor,
                        selectedContent = Color.White,
                        unselectedContainer = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        unselectedContent = MaterialTheme.colorScheme.onSurface,
                        minHeightDp = 28,
                        horizontalPadDp = 7,
                        verticalPadDp = 4,
                        onClick = { onSelectWeight(presetQty) },
                        modifier = if (testTagPrefix != null) Modifier.testTag("${testTagPrefix}_q_${presetQty.toInt()}") else Modifier
                    )
                }
            }

            QuickPillChip(
                text = language.pick("کسٹم", "Custom"),
                selected = false,
                selectedContainer = accentColor,
                selectedContent = Color.White,
                unselectedContainer = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                unselectedContent = accentColor,
                borderColor = accentColor.copy(alpha = 0.45f),
                minHeightDp = 28,
                horizontalPadDp = 7,
                verticalPadDp = 4,
                onClick = onOpenCustomWeight,
                modifier = if (testTagPrefix != null) Modifier.testTag("${testTagPrefix}_custom_w") else Modifier
            )
        }

        // Row 2: Screen-fitted Rupee Amount grid (Rs. 50, 100, 200, 300, 400, 500, 1000 + Custom)
        if (unitPrice > 0.0) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                QuickMeasureCalculator.RUPEE_PRESETS.forEach { amt ->
                    val selected = QuickMeasureCalculator.isRupeeSelected(currentLineTotal, amt)
                    val label = language.pick("$amt روپے", "Rs.$amt")
                    QuickPillChip(
                        text = label,
                        selected = selected,
                        selectedContainer = SaffronSecondary,
                        selectedContent = Color.White,
                        unselectedContainer = GoldShimmer.copy(alpha = 0.16f),
                        unselectedContent = MaterialTheme.colorScheme.onSurface,
                        borderColor = if (selected) SaffronSecondary else SaffronSecondary.copy(alpha = 0.45f),
                        minHeightDp = 28,
                        horizontalPadDp = 7,
                        verticalPadDp = 4,
                        onClick = { onSelectRupeeAmount(amt) },
                        modifier = if (testTagPrefix != null) Modifier.testTag("${testTagPrefix}_rs_$amt") else Modifier
                    )
                }

                QuickPillChip(
                    text = language.pick("اپنی رقم", "Other Rs."),
                    selected = false,
                    selectedContainer = SaffronSecondary,
                    selectedContent = Color.White,
                    unselectedContainer = GoldShimmer.copy(alpha = 0.12f),
                    unselectedContent = SaffronSecondary,
                    borderColor = SaffronSecondary.copy(alpha = 0.5f),
                    minHeightDp = 28,
                    horizontalPadDp = 7,
                    verticalPadDp = 4,
                    onClick = onOpenCustomRupee,
                    modifier = if (testTagPrefix != null) Modifier.testTag("${testTagPrefix}_custom_rs") else Modifier
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PinnedBottomQuickMeasureBar(
    itemName: String,
    unit: String,
    unitPrice: Double,
    currentQty: Double,
    currentLineTotal: Double,
    accentColor: Color,
    language: AppLanguage,
    onSelectWeight: (Double) -> Unit,
    onSelectRupeeAmount: (Int) -> Unit,
    onOpenCustomWeight: () -> Unit,
    onOpenCustomRupee: () -> Unit,
    onRemoveItem: (() -> Unit)?,
    onCloseBar: () -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    val isWeightUnit = QuickMeasureCalculator.isWeightOrVolumeUnit(unit)
    val selectedSummary = if (currentQty > 0.0) {
        val measure = QuickMeasureCalculator.formatMeasureSummary(currentQty, unit, language)
        "$measure = ${formatPkr(QuickMeasureCalculator.roundMoney(currentLineTotal), language)}"
    } else {
        language.pick("وزن یا روپے منتخب کریں", "Select weight or rupee amount")
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, accentColor),
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_bottom_quick_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Header: Focused item name, unit rate, live selection badge, remove & close actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$itemName • ${formatPkr(unitPrice, language)} / ${unitLabel(unit, language)}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = selectedSummary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (currentQty > 0.0) ProfitGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("${testTagPrefix}_bottom_bar_summary")
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (currentQty > 0.0 && onRemoveItem != null) {
                        IconButton(
                            onClick = onRemoveItem,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("${testTagPrefix}_bottom_bar_remove")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = language.pick("آئٹم ہٹائیں", "Remove item"),
                                tint = UdharCrimson,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onCloseBar,
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("${testTagPrefix}_bottom_bar_close")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = language.pick("بار بند کریں", "Close quick bar"),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            // Row 1: Weight / Measure Presets (Wrapped cleanly inside screen width — zero scroll)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Default.Scale,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.padding(top = 8.dp).size(16.dp)
                )
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isWeightUnit) {
                        QuickMeasureCalculator.WEIGHT_PRESETS.forEach { preset ->
                            val selected = QuickMeasureCalculator.isWeightSelected(currentQty, preset.weight)
                            QuickPillChip(
                                text = preset.barLabel(unit, language),
                                selected = selected,
                                selectedContainer = accentColor,
                                selectedContent = Color.White,
                                unselectedContainer = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                unselectedContent = MaterialTheme.colorScheme.onSurface,
                                minHeightDp = 34,
                                horizontalPadDp = 8,
                                onClick = { onSelectWeight(preset.weight) },
                                modifier = Modifier.testTag("${testTagPrefix}_bottom_weight_${preset.keyTag}")
                            )
                        }
                    } else {
                        QuickMeasureCalculator.PACK_QTY_PRESETS.forEach { qty ->
                            val selected = QuickMeasureCalculator.isWeightSelected(currentQty, qty)
                            QuickPillChip(
                                text = "${QuickMeasureCalculator.formatExactQty3(qty)} ${unitLabel(unit, language)}",
                                selected = selected,
                                selectedContainer = accentColor,
                                selectedContent = Color.White,
                                unselectedContainer = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                unselectedContent = MaterialTheme.colorScheme.onSurface,
                                minHeightDp = 34,
                                horizontalPadDp = 8,
                                onClick = { onSelectWeight(qty) },
                                modifier = Modifier.testTag("${testTagPrefix}_bottom_qty_${qty.toInt()}")
                            )
                        }
                        listOf(
                            QuickMeasureCalculator.WEIGHT_PRESETS[1],
                            QuickMeasureCalculator.WEIGHT_PRESETS[2]
                        ).forEach { fracPreset ->
                            val selected = QuickMeasureCalculator.isWeightSelected(currentQty, fracPreset.weight)
                            QuickPillChip(
                                text = fracPreset.inlineLabel("kg", language),
                                selected = selected,
                                selectedContainer = accentColor,
                                selectedContent = Color.White,
                                unselectedContainer = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                unselectedContent = MaterialTheme.colorScheme.onSurface,
                                minHeightDp = 34,
                                horizontalPadDp = 8,
                                onClick = { onSelectWeight(fracPreset.weight) },
                                modifier = Modifier.testTag("${testTagPrefix}_bottom_weight_${fracPreset.keyTag}")
                            )
                        }
                    }

                    QuickPillChip(
                        text = language.pick("کسٹم وزن", "Custom Qty"),
                        selected = false,
                        selectedContainer = accentColor,
                        selectedContent = Color.White,
                        unselectedContainer = accentColor.copy(alpha = 0.1f),
                        unselectedContent = accentColor,
                        borderColor = accentColor.copy(alpha = 0.45f),
                        minHeightDp = 34,
                        horizontalPadDp = 8,
                        onClick = onOpenCustomWeight,
                        modifier = Modifier.testTag("${testTagPrefix}_bottom_custom_weight")
                    )
                }
            }

            // Row 2: Rupee Amount Presets (Wrapped cleanly inside screen width — zero scroll)
            if (unitPrice > 0.0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Calculate,
                        contentDescription = null,
                        tint = SaffronSecondary,
                        modifier = Modifier.padding(top = 8.dp).size(16.dp)
                    )
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        QuickMeasureCalculator.RUPEE_PRESETS.forEach { amt ->
                            val selected = QuickMeasureCalculator.isRupeeSelected(currentLineTotal, amt)
                            QuickPillChip(
                                text = language.pick("$amt روپے", "Rs.$amt"),
                                selected = selected,
                                selectedContainer = SaffronSecondary,
                                selectedContent = Color.White,
                                unselectedContainer = GoldShimmer.copy(alpha = 0.2f),
                                unselectedContent = MaterialTheme.colorScheme.onSurface,
                                borderColor = if (selected) SaffronSecondary else SaffronSecondary.copy(alpha = 0.45f),
                                minHeightDp = 34,
                                horizontalPadDp = 8,
                                onClick = { onSelectRupeeAmount(amt) },
                                modifier = Modifier.testTag("${testTagPrefix}_bottom_rupee_$amt")
                            )
                        }

                        QuickPillChip(
                            text = language.pick("اپنی رقم", "Other Rs."),
                            selected = false,
                            selectedContainer = SaffronSecondary,
                            selectedContent = Color.White,
                            unselectedContainer = GoldShimmer.copy(alpha = 0.12f),
                            unselectedContent = SaffronSecondary,
                            borderColor = SaffronSecondary.copy(alpha = 0.55f),
                            minHeightDp = 34,
                            horizontalPadDp = 8,
                            onClick = onOpenCustomRupee,
                            modifier = Modifier.testTag("${testTagPrefix}_bottom_custom_rupee")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickPillChip(
    text: String,
    selected: Boolean,
    selectedContainer: Color,
    selectedContent: Color,
    unselectedContainer: Color,
    unselectedContent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    minHeightDp: Int = 32,
    horizontalPadDp: Int = 9,
    verticalPadDp: Int = 5
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) selectedContainer else unselectedContainer,
        contentColor = if (selected) selectedContent else unselectedContent,
        border = borderColor?.let { BorderStroke(1.dp, it) },
        modifier = modifier.heightIn(min = minHeightDp.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = horizontalPadDp.dp, vertical = verticalPadDp.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SharedCustomWeightDialog(
    itemName: String,
    unit: String,
    unitPrice: Double,
    language: AppLanguage,
    currentCartQty: Double,
    onApplyWeight: (Double) -> Unit,
    onSwitchToRupeeCalc: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val isWeight = QuickMeasureCalculator.isWeightOrVolumeUnit(unit)
    val isKg = QuickMeasureCalculator.isKgUnit(unit)
    var inputInGrams by remember(itemName, unit) { mutableStateOf(false) }
    var qtyText by remember(itemName, currentCartQty) {
        mutableStateOf(
            if (currentCartQty > 0.0) QuickMeasureCalculator.formatExactQty3(currentCartQty) else ""
        )
    }

    val parsedInput = qtyText.toDoubleOrNull() ?: 0.0
    val finalWeight = if (isWeight && inputInGrams) parsedInput / 1000.0 else parsedInput
    val validWeight = finalWeight >= 0.0005
    val previewTotal = QuickMeasureCalculator.roundMoney(finalWeight * unitPrice)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isWeight) language.pick("کسٹم وزن درج کریں", "Enter Custom Weight")
                else language.pick("مقدار درج کریں", "Enter Quantity"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "$itemName • ${formatPkr(unitPrice, language)} / ${unitLabel(unit, language)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )

                // Quick weight / pack preset chips right inside dialog (FlowRow — zero horizontal scroll)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isWeight) {
                        QuickMeasureCalculator.WEIGHT_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = QuickMeasureCalculator.isWeightSelected(finalWeight, preset.weight),
                                onClick = {
                                    inputInGrams = false
                                    qtyText = QuickMeasureCalculator.formatExactQty3(preset.weight)
                                },
                                label = { Text(preset.barLabel(unit, language), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    } else {
                        listOf(0.5, 1.0, 2.0, 3.0, 5.0, 10.0).forEach { preset ->
                            FilterChip(
                                selected = QuickMeasureCalculator.isWeightSelected(finalWeight, preset),
                                onClick = { qtyText = QuickMeasureCalculator.formatExactQty3(preset) },
                                label = { Text(QuickMeasureCalculator.formatExactQty3(preset), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                if (isWeight) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !inputInGrams,
                            onClick = { inputInGrams = false },
                            label = { Text(if (isKg) "kg" else "L") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = inputInGrams,
                            onClick = { inputInGrams = true },
                            label = { Text(if (isKg) "g" else "ml") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { raw -> qtyText = raw.filter { it.isDigit() || it == '.' } },
                    label = { Text(language.pick("مقدار / وزن (0 لکھنے سے ختم)", "Quantity / Weight")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (validWeight) {
                    Text(
                        text = "${language.pick("کل رقم:", "Total:")} ${formatPkr(previewTotal, language)} (${QuickMeasureCalculator.formatMeasureSummary(finalWeight, unit, language)})",
                        fontWeight = FontWeight.Bold,
                        color = ProfitGreen
                    )
                }

                if (unitPrice > 0.0 && onSwitchToRupeeCalc != null) {
                    TextButton(onClick = onSwitchToRupeeCalc) {
                        Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(language.pick("روپے کے حساب سے دیں (مثلاً 100 روپے)", "Buy by Rupee Amount"))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (parsedInput == 0.0 && currentCartQty > 0.0) {
                        onApplyWeight(0.0)
                    } else if (validWeight) {
                        onApplyWeight(finalWeight)
                    }
                },
                enabled = validWeight || (qtyText.trim() == "0" && currentCartQty > 0.0)
            ) {
                Text(language.pick("لاگو کریں", "Apply"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(language.pick("منسوخ", "Cancel"))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SharedBuyByRupeeDialog(
    itemName: String,
    unit: String,
    unitPrice: Double,
    language: AppLanguage,
    currentCartQty: Double,
    onApplyRupeeWeight: (exactWeight: Double, replaceExisting: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var amountStr by remember(itemName) { mutableStateOf("") }
    var replaceExisting by remember(currentCartQty) { mutableStateOf(true) }
    val amountPkr = amountStr.toDoubleOrNull() ?: 0.0
    val isValid = amountPkr > 0.0 && unitPrice > 0.0
    val exactWeight = if (isValid) QuickMeasureCalculator.quantityForRupeeAmount(amountPkr, unitPrice) else 0.0
    val subSuffix = if (QuickMeasureCalculator.isLiterUnit(unit)) "ml" else "g"
    val gramsOrMl = round(exactWeight * 1000.0).toLong()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = language.pick("رقم کے حساب سے دیں", "Buy by Rupee Amount"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "$itemName • ${formatPkr(unitPrice, language)} / ${unitLabel(unit, language)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    QuickMeasureCalculator.RUPEE_PRESETS.forEach { presetAmt ->
                        FilterChip(
                            selected = abs(amountPkr - presetAmt.toDouble()) < 0.01,
                            onClick = { amountStr = presetAmt.toString() },
                            label = {
                                Text(
                                    text = language.pick("$presetAmt روپے", "Rs.$presetAmt"),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { raw -> amountStr = raw.filter { it.isDigit() || it == '.' } },
                    label = { Text(language.pick("مطلوبہ رقم (روپے)", "Enter PKR Amount")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (currentCartQty > 0.0) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = replaceExisting,
                            onClick = { replaceExisting = true },
                            label = { Text(language.pick("نئی رقم سیٹ کریں", "Set Amount"), style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = !replaceExisting,
                            onClick = { replaceExisting = false },
                            label = { Text(language.pick("مزید جمع کریں", "Add Extra"), style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (isValid) {
                    val weightText = if (QuickMeasureCalculator.isWeightOrVolumeUnit(unit)) {
                        "${QuickMeasureCalculator.formatExactQty3(exactWeight)} ${unitLabel(unit, language)} ($gramsOrMl$subSuffix)"
                    } else {
                        "${QuickMeasureCalculator.formatExactQty3(exactWeight)} ${unitLabel(unit, language)}"
                    }
                    Text(
                        text = "${language.pick("صحیح مقدار:", "Weight / Qty:")} $weightText = ${formatPkr(amountPkr, language)}",
                        fontWeight = FontWeight.Bold,
                        color = ProfitGreen
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApplyRupeeWeight(exactWeight, replaceExisting && currentCartQty > 0.0) },
                enabled = isValid
            ) {
                Text(language.pick("بل میں شامل کریں", "Apply to Bill"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(language.pick("منسوخ", "Cancel"))
            }
        }
    )
}
