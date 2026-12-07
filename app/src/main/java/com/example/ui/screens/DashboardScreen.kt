package com.example.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.Order
import com.example.data.Product
import com.example.data.ShopSettings
import com.example.i18n.AppLanguage
import com.example.i18n.formatPkr
import com.example.i18n.pick
import com.example.ui.components.AsyncBannerImage
import com.example.ui.components.PagedViewport
import com.example.ui.components.ShopLogoBadge
import com.example.ui.theme.BillingCobalt
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldPrimaryDark
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.KhataRoyalIndigo
import com.example.ui.theme.OrderExpressOrange
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.RationImperialGreen
import com.example.ui.theme.SaffronSecondary
import com.example.ui.theme.StockTerracotta
import com.example.ui.theme.StockTerracottaDark
import com.example.ui.theme.UdharCrimson
import com.example.ui.theme.WarningAmber
import com.example.viewmodel.ShopAnalytics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private const val DASHBOARD_DEFAULT_SHOP_ADDRESS =
    "احمد بلال کریانہ سٹور محلہ محمد نگر ٹانڈہ تحصیل و ضلع گجرات پاکستان"

private enum class HomeSubView {
    OVERVIEW,
    ANALYTICS
}

@Composable
fun DashboardScreen(
    language: AppLanguage,
    analytics: ShopAnalytics,
    recentOrders: List<Order>,
    lowStockProducts: List<Product>,
    rationCardsServedCount: Int,
    onGoToBilling: () -> Unit,
    onOpenBarcodeScanner: () -> Unit,
    onGoToStock: () -> Unit,
    onGoToKhata: () -> Unit,
    onOpenMaryamRationCard: () -> Unit,
    onOpenRationFund: () -> Unit,
    onSyncGujratRates: () -> Unit,
    onOpenReceipt: (Order) -> Unit,
    todayManualCashNet: Double = 0.0,
    onOpenRoznamcha: () -> Unit = {},
    onOpenCustomerOrder: () -> Unit = {},
    onEditOrder: (Order) -> Unit = {},
    onDeleteOrder: (Order) -> Unit = {},
    onOpenLowStockReport: () -> Unit = {},
    settings: ShopSettings = ShopSettings(),
    onOpenWholesalerKhata: () -> Unit = {}
) {
    val context = LocalContext.current
    val customPhotoPath = remember { getSavedShopPhotoPath(context) }
    var subView by remember { mutableStateOf(HomeSubView.OVERVIEW) }

    val rateUpdatePrefs = remember(context) {
        context.applicationContext.getSharedPreferences("ahmad_bilal_profile_photo", Context.MODE_PRIVATE)
    }
    var rateAutoUpdateOn by remember {
        mutableStateOf(rateUpdatePrefs.getBoolean("live_rates_auto_update_enabled", true))
    }

    val displayShopTitle = if (language == AppLanguage.URDU) {
        settings.storeNameUrdu.ifBlank { "احمد بلال کریانہ سٹور" }
    } else {
        settings.storeNameEnglish.ifBlank { "Ahmad Bilal Kiryana Store" }
    }
    val displayShopAddress = if (language == AppLanguage.URDU) {
        settings.shopAddressUrdu.ifBlank { DASHBOARD_DEFAULT_SHOP_ADDRESS }
    } else {
        settings.shopAddressEnglish.ifBlank { DASHBOARD_DEFAULT_SHOP_ADDRESS }
    }

    if (subView == HomeSubView.ANALYTICS) {
        BackHandler { subView = HomeSubView.OVERVIEW }
        DashboardAnalyticsSubScreen(
            language = language,
            analytics = analytics,
            recentOrders = recentOrders,
            onBack = { subView = HomeSubView.OVERVIEW },
            onOpenReceipt = onOpenReceipt,
            onEditOrder = onEditOrder,
            onDeleteOrder = onDeleteOrder
        )
        return
    }

    // Executive Home Workspace: Always vertically scrollable with spacious cards so Urdu/English text never clips
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Compact Executive Store Hero Banner with Bespoke Illustration + Clock + Rates Switch
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.2.dp, GoldShimmer.copy(alpha = 0.7f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    AsyncBannerImage(
                        resId = R.drawable.img_home_banner_1796283673269,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xE8042F26),
                                        Color(0xCC064E3B),
                                        Color(0x99065F46)
                                    )
                                )
                            )
                    )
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
                            DashboardDateTimeBadge()

                            Surface(
                                color = Color.Black.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(50.dp),
                                border = BorderStroke(1.dp, if (rateAutoUpdateOn) GoldShimmer else Color.White.copy(alpha = 0.3f)),
                                modifier = Modifier.testTag("dashboard_rate_sync_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 1.dp, bottom = 1.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (rateAutoUpdateOn) language.pick("ریٹ آن", "Live") else language.pick("ریٹ آف", "Off"),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (rateAutoUpdateOn) GoldShimmer else Color.White,
                                        maxLines = 1
                                    )
                                    Switch(
                                        checked = rateAutoUpdateOn,
                                        onCheckedChange = { checked ->
                                            rateAutoUpdateOn = checked
                                            rateUpdatePrefs.edit()
                                                .putBoolean("live_rates_auto_update_enabled", checked)
                                                .apply()
                                            if (checked) onSyncGujratRates()
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = EmeraldPrimaryDark,
                                            checkedTrackColor = GoldShimmer,
                                            uncheckedThumbColor = Color.White,
                                            uncheckedTrackColor = Color.White.copy(alpha = 0.28f)
                                        )
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .border(2.dp, GoldShimmer, CircleShape)
                            ) {
                                ShopLogoBadge(
                                    resId = R.drawable.img_shop_logo,
                                    contentDescription = displayShopTitle,
                                    customPhotoPath = customPhotoPath,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayShopTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = if (language == AppLanguage.URDU) 18.sp else 16.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = displayShopAddress,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GoldShimmer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 2. High-Contrast 4-Action Dock (Bright Crisp Buttons on Opaque Surface)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.25f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Default.AddShoppingCart,
                        label = language.pick("نیا بل", "New Bill"),
                        containerColor = BillingCobalt,
                        contentColor = Color.White,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("quick_new_bill_button"),
                        onClick = onGoToBilling
                    )
                    QuickActionTile(
                        icon = Icons.Default.QrCodeScanner,
                        label = language.pick("بارکوڈ", "Scan"),
                        containerColor = EmeraldPrimary,
                        contentColor = Color.White,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("quick_scan_button"),
                        onClick = onOpenBarcodeScanner
                    )
                    QuickActionTile(
                        icon = Icons.Default.Inventory2,
                        label = language.pick("اسٹاک", "Stock"),
                        containerColor = StockTerracotta,
                        contentColor = Color.White,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("quick_stock_button"),
                        onClick = onGoToStock
                    )
                    QuickActionTile(
                        icon = Icons.Default.AccountBalanceWallet,
                        label = language.pick("کھاتہ", "Khata"),
                        containerColor = KhataRoyalIndigo,
                        contentColor = Color.White,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("quick_khata_button"),
                        onClick = onGoToKhata
                    )
                }
            }

            // 3. Operational Module Shortcuts & KPI Tiles (IntrinsicSize.Min rows prevent vertical slicing)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                val gridRowModifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)

                Row(
                    modifier = gridRowModifier,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeModuleCard(
                        title = language.pick("روزنامچہ", "Roznamcha"),
                        subtitle = "${language.pick("آج کی بچت", "Today")}: ${formatPkr(todayManualCashNet, language)}",
                        icon = Icons.Default.MenuBook,
                        accentColor = ProfitGreen,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("dashboard_roznamcha_card"),
                        onClick = onOpenRoznamcha
                    )
                    HomeModuleCard(
                        title = language.pick("آن لائن آرڈر", "Order Now"),
                        subtitle = language.pick("واٹس ایپ + آٹو GPS", "WhatsApp + GPS"),
                        icon = Icons.Default.LocalShipping,
                        accentColor = OrderExpressOrange,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("dashboard_customer_order_card"),
                        onClick = onOpenCustomerOrder
                    )
                }

                Row(
                    modifier = gridRowModifier,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeModuleCard(
                        title = language.pick("POS راشن کارڈ", "Ration Card"),
                        subtitle = language.pick("$rationCardsServedCount کارڈ ریکارڈ", "$rationCardsServedCount cards logged"),
                        icon = Icons.Default.CreditCard,
                        accentColor = RationImperialGreen,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = onOpenMaryamRationCard
                    )
                    HomeModuleCard(
                        title = language.pick("راشن امداد فنڈ", "Charity Fund"),
                        subtitle = language.pick("HBL تصدیق شدہ فنڈ", "Verified HBL Fund"),
                        icon = Icons.Default.VolunteerActivism,
                        accentColor = SaffronSecondary,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("dashboard_ration_fund_card"),
                        onClick = onOpenRationFund
                    )
                }

                // 4. Compact 2x2 KPI Summary Row
                Row(
                    modifier = gridRowModifier,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KpiCompactTile(
                        title = language.pick("آج کی فروخت", "Today's Sales"),
                        value = formatPkr(analytics.todaySales, language),
                        icon = Icons.Default.PointOfSale,
                        accentColor = BillingCobalt,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = onGoToBilling
                    )
                    KpiCompactTile(
                        title = language.pick("آج کا منافع", "Today's Profit"),
                        value = formatPkr(analytics.todayProfit, language),
                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                        accentColor = ProfitGreen,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = { subView = HomeSubView.ANALYTICS }
                    )
                }

                Row(
                    modifier = gridRowModifier,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KpiCompactTile(
                        title = language.pick("کل ادھار وصولی", "Udhar Due"),
                        value = formatPkr(analytics.totalUdharReceivable, language),
                        icon = Icons.Default.AccountBalanceWallet,
                        accentColor = UdharCrimson,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = onGoToKhata
                    )
                    KpiCompactTile(
                        title = language.pick("اسٹاک مالیت", "Stock Value"),
                        value = formatPkr(analytics.totalInventoryValue, language),
                        icon = Icons.Default.Inventory2,
                        accentColor = if (lowStockProducts.isNotEmpty()) WarningAmber else StockTerracotta,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = onGoToStock
                    )
                }
            }

            // Dedicated Wholesaler Khata Button/Card
            Card(
                onClick = onOpenWholesalerKhata,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, GoldShimmer.copy(alpha = 0.5f)),
                colors = CardDefaults.cardColors(containerColor = StockTerracottaDark.copy(alpha = 0.92f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag("dashboard_wholesaler_khata_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Store,
                            contentDescription = null,
                            tint = GoldShimmer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = language.pick(
                                "ہول سیلر کھاتہ (مال کی خریداری، ادھار و ادائیگیاں)",
                                "Wholesaler Ledger (Purchases & Payments)"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 2
                        )
                    }
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = language.pick("کھولیں ←", "Open →"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = GoldShimmer,
                        maxLines = 1
                    )
                }
            }

            // 5. Bottom Action Strip: Open 7-Day Graph Sub-View & Low Stock Report PDF
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { subView = HomeSubView.ANALYTICS },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldPrimaryDark,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 54.dp)
                        .testTag("dashboard_open_analytics_button")
                ) {
                    Icon(Icons.Default.BarChart, contentDescription = null, tint = GoldShimmer, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(
                        text = language.pick("7 دن کا گراف و بل", "Sales Graph & Bills"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                }

                Button(
                    onClick = onOpenLowStockReport,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (lowStockProducts.isNotEmpty()) UdharCrimson else MaterialTheme.colorScheme.secondary,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 54.dp)
                        .testTag("dashboard_low_stock_pdf_button")
                ) {
                    Icon(
                        imageVector = if (lowStockProducts.isNotEmpty()) Icons.Default.WarningAmber else Icons.Default.PictureAsPdf,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.size(5.dp))
                    Text(
                        text = language.pick(
                            "کم اسٹاک (${lowStockProducts.size}) PDF",
                            "Low (${lowStockProducts.size}) PDF"
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardAnalyticsSubScreen(
    language: AppLanguage,
    analytics: ShopAnalytics,
    recentOrders: List<Order>,
    onBack: () -> Unit,
    onOpenReceipt: (Order) -> Unit,
    onEditOrder: (Order) -> Unit,
    onDeleteOrder: (Order) -> Unit
) {
    val weekTotal = remember(analytics.dailySalesLast7Days) { analytics.dailySalesLast7Days.sumOf { it.second } }
    val weekAvg = remember(weekTotal, analytics.dailySalesLast7Days) {
        weekTotal / analytics.dailySalesLast7Days.size.coerceAtLeast(1)
    }
    var recentPage by remember { mutableIntStateOf(0) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onBack,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text(language.pick("واپس ہوم", "Back Home"), fontWeight = FontWeight.Bold)
                }
                Text(
                    text = language.pick("ہفتہ وار گراف اور حالیہ بل", "7-Day Graph & Recent Bills"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.3f)),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = language.pick(
                            "7 دن کی کل فروخت: ${formatPkr(weekTotal, AppLanguage.URDU)} • اوسط: ${formatPkr(weekAvg, AppLanguage.URDU)}",
                            "7-Day Total: ${formatPkr(weekTotal, AppLanguage.ENGLISH)} • Avg: ${formatPkr(weekAvg, AppLanguage.ENGLISH)}"
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldPrimary
                    )
                    SalesBarChart(
                        buckets = analytics.dailySalesLast7Days,
                        barColor = EmeraldPrimary,
                        highlightColor = SaffronSecondary
                    )
                }
            }

            Text(
                text = language.pick("حالیہ بلز (${recentOrders.size})", "Recent Bills (${recentOrders.size})"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            PagedViewport(
                items = recentOrders,
                estimatedItemHeightDp = 72.dp,
                currentPage = recentPage,
                onPageChange = { recentPage = it },
                language = language,
                itemSpacingDp = 8.dp,
                minItemsPerPage = 2,
                maxItemsPerPage = 8,
                testTagPrefix = "dashboard_recent",
                accentColor = EmeraldPrimary,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                emptyContent = {
                    Text(
                        language.pick("ابھی کوئی بل موجود نہیں", "No recent bills yet"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            ) { order ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenReceipt(order) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                order.customerName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${order.billNumber} • ${order.items.size} ${language.pick("اشیاء", "items")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                formatPkr(order.totalAmount, language),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldPrimary
                            )
                            IconButton(onClick = { onEditOrder(order) }) {
                                Icon(Icons.Default.Edit, contentDescription = language.pick("ایڈٹ", "Edit"), tint = SaffronSecondary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteOrder(order) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = language.pick("ڈیلیٹ", "Delete"), tint = UdharCrimson, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(14.dp),
        shadowElevation = 2.dp,
        modifier = modifier
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun HomeModuleCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .heightIn(min = 76.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.1.dp, accentColor.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accentColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = title, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun KpiCompactTile(
    title: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .heightIn(min = 76.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.fillMaxWidth().height(3.dp).background(accentColor))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.size(4.dp))
                    Icon(imageVector = icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = accentColor,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun SalesBarChart(
    buckets: List<Pair<String, Double>>,
    barColor: Color,
    highlightColor: Color
) {
    val maxVal = (buckets.maxOfOrNull { it.second } ?: 0.0).coerceAtLeast(100.0)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            buckets.forEachIndexed { index, (_, amount) ->
                val shortAmt = when {
                    amount >= 1000.0 -> String.format(Locale.US, "%.1fk", amount / 1000.0)
                    amount > 0.0 -> "${amount.toLong()}"
                    else -> "0"
                }
                Text(
                    text = shortAmt,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (index == buckets.lastIndex) FontWeight.Bold else FontWeight.Normal,
                    color = if (index == buckets.lastIndex) highlightColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
            if (size.width <= 1f || size.height <= 1f) return@Canvas
            val count = buckets.size.coerceAtLeast(1)
            val gap = 14f
            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(12f)
            buckets.forEachIndexed { index, pair ->
                val ratio = (pair.second / maxVal).toFloat().coerceIn(0.08f, 1f)
                val barHeight = size.height * ratio
                val x = index * (barWidth + gap)
                val y = size.height - barHeight
                drawRoundRect(
                    color = if (index == buckets.lastIndex) highlightColor else barColor.copy(alpha = 0.85f),
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(14f, 14f)
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            buckets.forEach { (label, _) ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DashboardDateTimeBadge() {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            nowMillis = System.currentTimeMillis()
        }
    }
    val liveTimeText = remember(nowMillis) {
        SimpleDateFormat("hh:mm a", Locale.US).format(Date(nowMillis))
    }
    val liveDateText = remember(nowMillis) {
        SimpleDateFormat("EEE, dd MMM", Locale.US).format(Date(nowMillis))
    }

    Surface(
        color = Color.Black.copy(alpha = 0.35f),
        shape = RoundedCornerShape(50.dp),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.CalendarToday, contentDescription = null, tint = GoldShimmer, modifier = Modifier.size(12.dp))
            Text(liveDateText, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
            Text("•", color = GoldShimmer, style = MaterialTheme.typography.labelSmall)
            Icon(Icons.Default.AccessTime, contentDescription = null, tint = Color(0xFF86EFAC), modifier = Modifier.size(12.dp))
            Text(liveTimeText, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = Color(0xFF86EFAC), maxLines = 1)
        }
    }
}
