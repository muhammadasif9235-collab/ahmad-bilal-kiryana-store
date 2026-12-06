package com.example.ui.components

import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Product
import com.example.data.ShopCloudBackupService
import com.example.data.ShopSettings
import com.example.i18n.AppLanguage
import com.example.i18n.pick
import com.google.firebase.FirebaseApp
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

private const val FULL_SHOP_ADDRESS_URDU =
    "احمد بلال کریانہ سٹور محلہ محمد نگر ٹانڈہ تحصیل و ضلع گجرات پاکستان"

data class TickerRateEntry(
    val categoryUrdu: String,
    val categoryEnglish: String,
    val nameUrdu: String,
    val nameEnglish: String,
    val priceTextUrdu: String,
    val priceTextEnglish: String,
    val isShopPromo: Boolean = false
)

data class ResolvedMarketRegion(
    val regionKey: String,
    val labelUrdu: String,
    val labelEnglish: String,
    val isGujratArea: Boolean
)

object DailyMarketTickerManager {
    private const val PREFS_NAME = "ahmad_bilal_daily_ticker_cache"
    private const val RATE_VERSION_TAG = "v8_2_akbari_metro_2026_1"
    private const val TWENTY_FOUR_HOURS_MS = 24L * 60L * 60L * 1000L

    fun resolveRegionInfo(context: Context, settings: ShopSettings): ResolvedMarketRegion {
        val combinedAddress = "${settings.shopAddressUrdu}${settings.shopAddressEnglish}".lowercase(Locale.ROOT)
        val gpsCity = tryDetectCityFromCoordinates(
            context = context,
            lat = settings.shopLatitude,
            lng = settings.shopLongitude
        )

        val rawLocationText = listOfNotNull(
            gpsCity?.takeIf { it.isNotBlank() },
            combinedAddress.takeIf { it.isNotBlank() }
        ).joinToString(" ").lowercase(Locale.ROOT)

        return when {
            rawLocationText.contains("gujrat") || rawLocationText.contains("گجرات") ||
                rawLocationText.contains("tanda") || rawLocationText.contains("ٹانڈہ") ||
                rawLocationText.contains("kharian") || rawLocationText.contains("کھاریاں") ||
                rawLocationText.contains("lalamusa") || rawLocationText.contains("لالہ موسیٰ") ||
                rawLocationText.contains("sarai alamgir") || rawLocationText.contains("سرائے عالمگیر") ->
                ResolvedMarketRegion("gujrat", "گجرات / اکبری منڈی", "Gujrat / Akbari Mandi", isGujratArea = true)

            rawLocationText.contains("lahore") || rawLocationText.contains("لاہور") ->
                ResolvedMarketRegion("lahore", "لاہور اکبری منڈی", "Lahore Akbari Mandi", isGujratArea = false)

            rawLocationText.contains("gujranwala") || rawLocationText.contains("گوجرانوالہ") ->
                ResolvedMarketRegion("gujranwala", "گوجرانوالہ منڈی", "Gujranwala Mandi", isGujratArea = false)

            rawLocationText.contains("sialkot") || rawLocationText.contains("سیالکوٹ") ->
                ResolvedMarketRegion("sialkot", "سیالکوٹ منڈی", "Sialkot Mandi", isGujratArea = false)

            rawLocationText.contains("faisalabad") || rawLocationText.contains("فیصل آباد") ->
                ResolvedMarketRegion("faisalabad", "فیصل آباد منڈی", "Faisalabad Mandi", isGujratArea = false)

            rawLocationText.contains("multan") || rawLocationText.contains("ملتان") ->
                ResolvedMarketRegion("multan", "ملتان منڈی", "Multan Mandi", isGujratArea = false)

            rawLocationText.contains("karachi") || rawLocationText.contains("کراچی") ->
                ResolvedMarketRegion("karachi", "کراچی جوڑیا بازار", "Karachi Jodia Bazar", isGujratArea = false)

            rawLocationText.contains("rawalpindi") || rawLocationText.contains("راولپنڈی") ||
                rawLocationText.contains("islamabad") || rawLocationText.contains("اسلام آباد") ->
                ResolvedMarketRegion("twin_cities", "راولپنڈی / اسلام آباد منڈی", "Rwp / Isb Mandi", isGujratArea = false)

            else -> {
                val cleanCity = gpsCity?.trim().orEmpty()
                if (cleanCity.isNotBlank()) {
                    val slug = cleanCity.lowercase(Locale.ROOT)
                        .replace(Regex("[^a-z0-9]+"), "_")
                        .trim('_')
                        .ifBlank { "local_market" }
                    ResolvedMarketRegion(
                        regionKey = slug,
                        labelUrdu = "$cleanCity مارکیٹ",
                        labelEnglish = "$cleanCity Market",
                        isGujratArea = false
                    )
                } else {
                    ResolvedMarketRegion(
                        regionKey = "local_market",
                        labelUrdu = "مقامی / بڑی مارکیٹ",
                        labelEnglish = "Major Pakistan Market",
                        isGujratArea = false
                    )
                }
            }
        }
    }

    private fun tryDetectCityFromCoordinates(
        context: Context,
        lat: Double,
        lng: Double
    ): String? {
        var targetLat = lat
        var targetLng = lng

        if (targetLat == 0.0 && targetLng == 0.0) {
            try {
                val lm = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                val providers = lm?.getProviders(true).orEmpty()
                var bestLoc: Location? = null
                for (provider in providers) {
                    val loc = try {
                        lm?.getLastKnownLocation(provider)
                    } catch (_: SecurityException) {
                        null
                    }
                    if (loc != null && (bestLoc == null || loc.accuracy < bestLoc.accuracy)) {
                        bestLoc = loc
                    }
                }
                if (bestLoc != null) {
                    targetLat = bestLoc.latitude
                    targetLng = bestLoc.longitude
                }
            } catch (_: Throwable) {
            }
        }

        if (targetLat == 0.0 && targetLng == 0.0) return null

        return try {
            if (!Geocoder.isPresent()) return null
            val geocoder = Geocoder(context.applicationContext, Locale.ENGLISH)
            @Suppress("DEPRECATION")
            val addresses = geocoder.getFromLocation(targetLat, targetLng, 1)
            val addr = addresses?.firstOrNull()
            addr?.locality?.takeIf { it.isNotBlank() }
                ?: addr?.subAdminArea?.takeIf { it.isNotBlank() }
                ?: addr?.adminArea?.takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            null
        }
    }

    fun getDefaultRatesForRegion(region: ResolvedMarketRegion): List<TickerRateEntry> {
        val catUr = region.labelUrdu
        val catEn = region.labelEnglish
        return listOf(
            TickerRateEntry(
                catUr, catEn,
                "آٹا سرکاری / چکی (10 کلو تھیلا)", "Flour 10kg Bag (Punjab)",
                "روپے 1,240–1,275 / تھیلا", "Rs 1,240–1,275 / bag"
            ),
            TickerRateEntry(
                catUr, catEn,
                "آٹا تھیلا (20 کلو)", "Flour 20kg Bag",
                "روپے 2,150–2,200 / تھیلا", "Rs 2,150–2,200 / bag"
            ),
            TickerRateEntry(
                catUr, catEn,
                "چینی سفید (اکبری منڈی تھوک/پرچون)", "White Sugar (Akbari Mandi)",
                "روپے 135–150 / کلو", "Rs 135–150 / kg"
            ),
            TickerRateEntry(
                catUr, catEn,
                "ڈالڈا / صوفی / حبیب گھی (1 کلو)", "Dalda / Sufi / Habib Ghee (1kg)",
                "روپے 580–615 / کلو", "Rs 580–615 / kg"
            ),
            TickerRateEntry(
                catUr, catEn,
                "کوکنگ آئل (1 لیٹر پاؤچ)", "Cooking Oil (1L Pouch)",
                "روپے 590–630 / لیٹر", "Rs 590–630 / L"
            ),
            TickerRateEntry(
                catUr, catEn,
                "دال چنا (اکبری منڈی)", "Chana Dal (Akbari Mandi)",
                "روپے 270–295 / کلو", "Rs 270–295 / kg"
            ),
            TickerRateEntry(
                catUr, catEn,
                "دال مونگ دھلی", "Daal Moong Washed",
                "روپے 330–360 / کلو", "Rs 330–360 / kg"
            ),
            TickerRateEntry(
                catUr, catEn,
                "دال ماش دھلی", "Daal Mash Washed",
                "روپے 430–465 / کلو", "Rs 430–465 / kg"
            ),
            TickerRateEntry(
                catUr, catEn,
                "دال مسور", "Masoor Dal",
                "روپے 275–305 / کلو", "Rs 275–305 / kg"
            ),
            TickerRateEntry(
                catUr, catEn,
                "چاول سپر کرنل باسمتی", "Super Kernel Basmati Rice",
                "روپے 325–360 / کلو", "Rs 325–360 / kg"
            ),
            TickerRateEntry(
                catUr, catEn,
                "چاول کائنات / سیلا", "Kainat / Sella Rice",
                "روپے 265–300 / کلو", "Rs 265–300 / kg"
            ),
            TickerRateEntry(
                catUr, catEn,
                "خالص بیسن", "Gram Flour (Besan)",
                "روپے 265–290 / کلو", "Rs 265–290 / kg"
            ),
            TickerRateEntry(
                catUr, catEn,
                "لپٹن / ٹپال / سپریم پتی (آدھا کلو)", "Lipton / Tapal / Supreme (~500g)",
                "روپے 940–1,020 / پیک", "Rs 940–1,020 / pack"
            ),
            TickerRateEntry(
                catUr, catEn,
                "اولپرز / ملک پیک دودھ (1 لیٹر)", "Olper's / MilkPak Milk (1L)",
                "روپے 340–370 / پیک", "Rs 340–370 / pack"
            ),
            TickerRateEntry(
                catUr, catEn,
                "پیپسی / کوکا کولا (1.5 لیٹر)", "Pepsi / Coke (1.5L)",
                "روپے 270–290 / بوتل", "Rs 270–290 / btl"
            ),
            TickerRateEntry(
                catUr, catEn,
                "برائلر مرغی زندہ (پرچون)", "Live Broiler (Retail)",
                "روپے 420–440 / کلو", "Rs 420–440 / kg"
            ),
            TickerRateEntry(
                catUr, catEn,
                "برائلر مرغی گوشت (پرچون)", "Chicken Meat (Retail)",
                "روپے 620–645 / کلو", "Rs 620–645 / kg"
            ),
            TickerRateEntry(
                catUr, catEn,
                "انڈہ فارمی فی درجن", "Farm Eggs Per Dozen",
                "روپے 295–310 / درجن", "Rs 295–310 / dozen"
            ),
            TickerRateEntry(catUr, catEn, "آلو نیا", "Fresh Potato", "روپے 45–55 / کلو", "Rs 45–55 / kg"),
            TickerRateEntry(catUr, catEn, "پیاز", "Onion", "روپے 100–120 / کلو", "Rs 100–120 / kg"),
            TickerRateEntry(catUr, catEn, "ٹماٹر", "Tomato", "روپے 90–110 / کلو", "Rs 90–110 / kg"),
            TickerRateEntry(catUr, catEn, "ادرک", "Ginger", "روپے 500–580 / کلو", "Rs 500–580 / kg"),
            TickerRateEntry(catUr, catEn, "لہسن دیسی", "Local Garlic", "روپے 360–420 / کلو", "Rs 360–420 / kg"),
            TickerRateEntry(catUr, catEn, "کالا چنا / سفید چنا", "Black / White Chana", "روپے 255 / 370 کلو", "Rs 255 / 370 kg")
        )
    }

    suspend fun loadDailyRates(
        context: Context,
        settings: ShopSettings,
        shopProducts: List<Product>
    ): Pair<ResolvedMarketRegion, List<TickerRateEntry>> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val region = resolveRegionInfo(appCtx, settings)
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val keyVersion = "rate_version_${region.regionKey}"
        val keyLastFetch = "last_fetch_ms_${region.regionKey}"
        val keyRatesJson = "cached_rates_json_${region.regionKey}"

        val savedVersion = prefs.getString(keyVersion, null)
        if (savedVersion != RATE_VERSION_TAG) {
            prefs.edit()
                .remove(keyLastFetch)
                .remove(keyRatesJson)
                .putString(keyVersion, RATE_VERSION_TAG)
                .apply()
        }

        val lastFetch = prefs.getLong(keyLastFetch, 0L)
        val now = System.currentTimeMillis()
        val cachedJson = prefs.getString(keyRatesJson, null)

        if (!cachedJson.isNullOrBlank() && (now - lastFetch) < TWENTY_FOUR_HOURS_MS) {
            val parsed = parseJsonRates(cachedJson, region)
            if (parsed.isNotEmpty()) return@withContext region to parsed
        }

        val cloudRates = tryFetchFromFirestore(appCtx, region)
        if (cloudRates.isNotEmpty()) {
            prefs.edit()
                .putLong(keyLastFetch, now)
                .putString(keyRatesJson, toJsonString(cloudRates))
                .apply()
            return@withContext region to cloudRates
        }

        if (!cachedJson.isNullOrBlank()) {
            val parsed = parseJsonRates(cachedJson, region)
            if (parsed.isNotEmpty()) return@withContext region to parsed
        }

        val liveShopItems = shopProducts
            .filter { it.sellingPrice > 0 }
            .take(6)
            .map { prod ->
                val priceInt = prod.sellingPrice.toInt()
                TickerRateEntry(
                    categoryUrdu = "دکان ریٹ",
                    categoryEnglish = "Store Rate",
                    nameUrdu = prod.nameUrdu,
                    nameEnglish = prod.nameEnglish,
                    priceTextUrdu = "روپے $priceInt / ${prod.unit}",
                    priceTextEnglish = "Rs $priceInt / ${prod.unit}"
                )
            }

        val fallbackList = (getDefaultRatesForRegion(region) + liveShopItems).distinctBy { it.nameUrdu }
        region to fallbackList
    }

    private suspend fun tryFetchFromFirestore(
        appContext: Context,
        region: ResolvedMarketRegion
    ): List<TickerRateEntry> {
        if (FirebaseApp.getApps(appContext).isEmpty()) return emptyList()
        return try {
            withTimeoutOrNull(3500L) {
                val db = ShopCloudBackupService.createConfiguredFirestore(appContext)
                val doc = if (region.regionKey != "local_market") {
                    val regionalSnap = db.collection("market_rates").document(region.regionKey).get().await()
                    if (regionalSnap.exists()) regionalSnap else db.collection("market_rates").document("daily").get().await()
                } else {
                    db.collection("market_rates").document("daily").get().await()
                }

                val rawItems = doc.get("items") as? List<*> ?: return@withTimeoutOrNull emptyList()
                rawItems.mapNotNull { entry ->
                    val map = entry as? Map<*, *> ?: return@mapNotNull null
                    val nameUr = map["nameUrdu"]?.toString()?.trim().orEmpty()
                    val priceUr = map["priceUrdu"]?.toString()?.trim().orEmpty()
                    if (nameUr.isBlank() || priceUr.isBlank()) return@mapNotNull null

                    TickerRateEntry(
                        categoryUrdu = map["categoryUrdu"]?.toString()?.trim().orEmpty().ifBlank { region.labelUrdu },
                        categoryEnglish = map["categoryEnglish"]?.toString()?.trim().orEmpty().ifBlank { region.labelEnglish },
                        nameUrdu = nameUr,
                        nameEnglish = map["nameEnglish"]?.toString()?.trim().orEmpty().ifBlank { nameUr },
                        priceTextUrdu = priceUr,
                        priceTextEnglish = map["priceEnglish"]?.toString()?.trim().orEmpty().ifBlank { priceUr }
                    )
                }
            } ?: emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun toJsonString(list: List<TickerRateEntry>): String {
        val arr = JSONArray()
        list.forEach { item ->
            val obj = JSONObject()
            obj.put("cu", item.categoryUrdu)
            obj.put("ce", item.categoryEnglish)
            obj.put("nu", item.nameUrdu)
            obj.put("ne", item.nameEnglish)
            obj.put("pu", item.priceTextUrdu)
            obj.put("pe", item.priceTextEnglish)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun parseJsonRates(json: String, region: ResolvedMarketRegion): List<TickerRateEntry> {
        return try {
            val arr = JSONArray(json)
            val result = mutableListOf<TickerRateEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                result.add(
                    TickerRateEntry(
                        categoryUrdu = obj.optString("cu", region.labelUrdu),
                        categoryEnglish = obj.optString("ce", region.labelEnglish),
                        nameUrdu = obj.optString("nu"),
                        nameEnglish = obj.optString("ne"),
                        priceTextUrdu = obj.optString("pu"),
                        priceTextEnglish = obj.optString("pe")
                    )
                )
            }
            result
        } catch (_: Throwable) {
            emptyList()
        }
    }
}

@androidx.compose.runtime.Composable
fun LiveMarketRateTicker(
    language: AppLanguage,
    settings: ShopSettings,
    products: List<Product>,
    modifier: Modifier = Modifier,
    isLiveAutoSyncOn: Boolean = true,
    onSyncRates: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var showRatesBoardDialog by androidx.compose.runtime.remember { mutableStateOf(false) }
    var resolvedRegion by remember {
        mutableStateOf(
            ResolvedMarketRegion(
                regionKey = "gujrat",
                labelUrdu = "گجرات منڈی",
                labelEnglish = "Gujrat Mandi",
                isGujratArea = true
            )
        )
    }
    var rawRates by remember {
        mutableStateOf(DailyMarketTickerManager.getDefaultRatesForRegion(resolvedRegion))
    }

    LaunchedEffect(
        settings.shopAddressUrdu,
        settings.shopAddressEnglish,
        settings.shopLatitude,
        settings.shopLongitude,
        isLiveAutoSyncOn
    ) {
        val (region, rates) = DailyMarketTickerManager.loadDailyRates(context, settings, products)
        resolvedRegion = region
        rawRates = rates
    }

    val tickerChunks = remember(rawRates, settings.shopAddressUrdu, settings.shopAddressEnglish, language) {
        val cleanAddressUr = settings.shopAddressUrdu
            .replace("مین بازار ٹانڈہ", "")
            .replace("مین بازار", "")
            .trim()
            .ifBlank { FULL_SHOP_ADDRESS_URDU }

        val urduBannerText = if (cleanAddressUr.contains("احمد بلال کریانہ سٹور")) {
            cleanAddressUr
        } else {
            FULL_SHOP_ADDRESS_URDU
        }

        val shopPromo = TickerRateEntry(
            categoryUrdu = "خوش آمدید",
            categoryEnglish = "Welcome",
            nameUrdu = urduBannerText,
            nameEnglish = FULL_SHOP_ADDRESS_URDU,
            priceTextUrdu = "تازہ و معیاری اشیاء اور مناسب نرخ",
            priceTextEnglish = "تازہ و معیاری اشیاء اور مناسب نرخ",
            isShopPromo = true
        )

        val chunks = rawRates
            .chunked(4)
            .mapIndexed { idx, batch ->
                val listWithPromo = if (idx % 2 == 0) listOf(shopPromo) + batch else batch
                listWithPromo.joinToString(separator = "   ✦   ") { item ->
                    if (item.isShopPromo) {
                        language.pick(
                            "★ ${item.nameUrdu} — ${item.priceTextUrdu} ★",
                            "★ ${item.nameEnglish} — ${item.priceTextEnglish} ★"
                        )
                    } else {
                        language.pick(
                            "${item.nameUrdu}: ${item.priceTextUrdu}",
                            "${item.nameEnglish}: ${item.priceTextEnglish}"
                        )
                    }
                }.take(320)
            }
        chunks.ifEmpty {
            listOf(language.pick("★ $FULL_SHOP_ADDRESS_URDU ★", "★ $FULL_SHOP_ADDRESS_URDU ★"))
        }
    }

    var chunkIndex by remember(tickerChunks.size) { mutableIntStateOf(0) }
    LaunchedEffect(tickerChunks.size) {
        if (tickerChunks.size <= 1) return@LaunchedEffect
        while (true) {
            delay(11_000L)
            chunkIndex = (chunkIndex + 1) % tickerChunks.size
        }
    }

    val activeTickerText = tickerChunks.getOrElse(chunkIndex % tickerChunks.size) { tickerChunks.first() }

    Surface(
        color = Color(0xFF04291F),
        modifier = modifier
            .fillMaxWidth()
            .border(width = 0.8.dp, color = Color(0xFFF59E0B).copy(alpha = 0.55f))
            .clickable { showRatesBoardDialog = true }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isLiveAutoSyncOn) Color(0xFFD97706) else Color(0xFF475569))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isLiveAutoSyncOn) Color(0xFF86EFAC) else Color.White)
                )
                Text(
                    text = language.pick(resolvedRegion.labelUrdu, resolvedRegion.labelEnglish),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = activeTickerText,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFFEF3C7),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .basicMarquee(
                        iterations = Int.MAX_VALUE,
                        repeatDelayMillis = 400,
                        initialDelayMillis = 250,
                        velocity = 42.dp
                    )
            )
        }
    }

    if (showRatesBoardDialog) {
        AlertDialog(
            onDismissRequest = { showRatesBoardDialog = false },
            title = {
                Text(
                    text = language.pick(
                        "آج کے ${resolvedRegion.labelUrdu} ریٹس",
                        "Today's ${resolvedRegion.labelEnglish} Rates"
                    ),
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(rawRates.size) { index ->
                        val item = rawRates[index]
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = language.pick(item.nameUrdu, item.nameEnglish),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = language.pick(item.priceTextUrdu, item.priceTextEnglish),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (onSyncRates != null) {
                    Button(
                        onClick = {
                            onSyncRates()
                            showRatesBoardDialog = false
                        }
                    ) {
                        Text(language.pick("ریٹس اپڈیٹ کریں", "Sync Rates"))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showRatesBoardDialog = false }) {
                    Text(language.pick("بند کریں", "Close"))
                }
            }
        )
    }
}
