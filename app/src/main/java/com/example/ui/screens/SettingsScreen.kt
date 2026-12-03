package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.auth.ShopSecurityVault
import com.example.data.ShopSettings
import com.example.i18n.AppLanguage
import com.example.i18n.pick
import com.example.services.LocationHelper
import com.example.services.PairedBluetoothPrinter
import com.example.ui.components.LegalDocumentTab
import com.example.ui.components.LegalDocumentsDialog
import com.example.ui.components.ShopLogoBadge
import com.example.ui.theme.BillingCobalt
import com.example.ui.theme.CharityForest
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.KhataRoyalIndigo
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.SettingsSlate
import com.example.ui.theme.StockTerracotta
import com.example.ui.theme.UdharCrimson
import java.io.File
import java.util.Locale
import kotlinx.coroutines.launch

private val QUICK_PAKISTAN_BANKS = listOf(
    "HBL", "Meezan Bank", "UBL", "MCB", "Allied Bank",
    "JazzCash", "EasyPaisa", "SadaPay", "NayaPay"
)

private const val PROFILE_PHOTO_PREFS = "ahmad_bilal_profile_photo"
private const val KEY_SHOP_PHOTO_PATH = "custom_shop_photo_path"
private const val KEY_LIVE_RATES_ENABLED = "live_rates_auto_update_enabled"

fun getSavedShopPhotoPath(context: Context): String? =
    context.applicationContext
        .getSharedPreferences(PROFILE_PHOTO_PREFS, Context.MODE_PRIVATE)
        .getString(KEY_SHOP_PHOTO_PATH, null)

private fun isLiveRatesEnabled(context: Context): Boolean =
    context.applicationContext
        .getSharedPreferences(PROFILE_PHOTO_PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_LIVE_RATES_ENABLED, true)

private fun setLiveRatesEnabled(context: Context, enabled: Boolean) {
    context.applicationContext
        .getSharedPreferences(PROFILE_PHOTO_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(KEY_LIVE_RATES_ENABLED, enabled)
        .apply()
}

private fun copyUriToInternalPhoto(context: Context, uri: Uri): String? {
    return try {
        val destFile = File(context.filesDir, "shop_profile_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output -> input.copyTo(output) }
        }
        context.applicationContext
            .getSharedPreferences(PROFILE_PHOTO_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SHOP_PHOTO_PATH, destFile.absolutePath)
            .apply()
        destFile.absolutePath
    } catch (_: Exception) {
        null
    }
}

private fun clearSavedShopPhoto(context: Context) {
    context.applicationContext
        .getSharedPreferences(PROFILE_PHOTO_PREFS, Context.MODE_PRIVATE)
        .edit()
        .remove(KEY_SHOP_PHOTO_PATH)
        .apply()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    language: AppLanguage,
    settings: ShopSettings,
    pairedPrinters: List<PairedBluetoothPrinter>,
    onToggleLanguage: () -> Unit,
    onSyncGujratRates: () -> Unit,
    onUpdateDefaultMargin: (Double) -> Unit,
    onUpdateShopPhone: (String) -> Unit,
    onSaveStoreProfile: (
        storeNameUrdu: String,
        storeNameEnglish: String,
        addressUrdu: String,
        addressEnglish: String,
        phone: String,
        bankName: String,
        accountTitle: String,
        accountNumber: String,
        iban: String,
        branchName: String
    ) -> Unit,
    onRefreshPairedPrinters: () -> Unit,
    onSelectBluetoothPrinter: (PairedBluetoothPrinter) -> Unit,
    onTestBluetoothPrint: () -> Unit,
    onOpenRationFund: () -> Unit,
    onLockAppNow: () -> Unit,
    onUpdateShopLocation: (Double, Double, String?) -> Unit = { _, _, _ -> },
    onOpenBusinessSetup: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Focused sub-screen state so Settings Hub fits cleanly inside 1 mobile viewport without scrolling
    var activeCategory by remember { mutableStateOf<String?>(null) }

    var customPhotoPath by remember { mutableStateOf(getSavedShopPhotoPath(context)) }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            copyUriToInternalPhoto(context, uri)?.let { saved ->
                customPhotoPath = saved
            }
        }
    }

    var storeNameUrduInput by remember(settings.storeNameUrdu) { mutableStateOf(settings.storeNameUrdu) }
    var storeNameEnglishInput by remember(settings.storeNameEnglish) { mutableStateOf(settings.storeNameEnglish) }
    var phoneInput by remember(settings.shopPhone) { mutableStateOf(settings.shopPhone) }
    var addressUrduInput by remember(settings.shopAddressUrdu) { mutableStateOf(settings.shopAddressUrdu) }
    var addressEnglishInput by remember(settings.shopAddressEnglish) { mutableStateOf(settings.shopAddressEnglish) }

    var bankNameInput by remember(settings.bankName) { mutableStateOf(settings.bankName) }
    var accountTitleInput by remember(settings.hblAccountTitle) { mutableStateOf(settings.hblAccountTitle) }
    var accountNumberInput by remember(settings.hblAccountNumber) { mutableStateOf(settings.hblAccountNumber) }
    var ibanInput by remember(settings.hblIban) { mutableStateOf(settings.hblIban) }
    var branchInput by remember(settings.hblBranchName) { mutableStateOf(settings.hblBranchName) }

    var liveRatesEnabled by remember { mutableStateOf(isLiveRatesEnabled(context)) }
    var marginInput by remember(settings.defaultMarginPercent) { mutableStateOf(settings.defaultMarginPercent.toString()) }

    var isDetectingShopGps by remember { mutableStateOf(false) }
    var shopGpsError by remember { mutableStateOf<String?>(null) }
    var activeLegalTab by remember { mutableStateOf<LegalDocumentTab?>(null) }

    val biometricSupported = remember(context) { ShopSecurityVault.canUseBiometric(context) }
    var biometricEnabled by remember { mutableStateOf(ShopSecurityVault.isBiometricLockEnabled(context)) }
    var pinLockEnabled by remember { mutableStateOf(ShopSecurityVault.isPinLockEnabled(context)) }
    var backupPinInput by remember { mutableStateOf(ShopSecurityVault.getBackupPin(context)) }
    var securityNotice by remember { mutableStateOf<String?>(null) }
    var securityError by remember { mutableStateOf<String?>(null) }
    val anyLockEnabled = (pinLockEnabled && ShopSecurityVault.isPinConfigured(context)) ||
        (biometricEnabled && biometricSupported)

    fun detectAndSaveShopGps() {
        if (isDetectingShopGps) return
        scope.launch {
            isDetectingShopGps = true
            shopGpsError = null
            val result = LocationHelper.detectCurrentLocation(context)
            isDetectingShopGps = false
            result.onSuccess { loc ->
                addressUrduInput = loc.addressLine
                addressEnglishInput = loc.addressLine
                onUpdateShopLocation(loc.latitude, loc.longitude, loc.addressLine)
            }.onFailure { err ->
                shopGpsError = err.localizedMessage ?: language.pick(
                    "GPS لوکیشن حاصل نہ ہو سکی — براہِ کرم موبائل GPS آن کریں۔",
                    "Could not detect shop GPS — please enable device Location."
                )
            }
        }
    }

    val shopLocationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) detectAndSaveShopGps()
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) onRefreshPairedPrinters()
    }

    val personalBankSubtitle = remember(settings.bankName, settings.hblAccountTitle, language) {
        val parts = listOfNotNull(
            settings.bankName.trim().takeIf { it.isNotBlank() },
            settings.hblAccountTitle.trim().takeIf { it.isNotBlank() }
        )
        if (parts.isEmpty()) language.pick("بینک / RAAST سیٹنگ", "Bank / RAAST QR")
        else parts.joinToString(" • ")
    }

    if (activeCategory != null) {
        BackHandler { activeCategory = null }
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val headerTitle = when (activeCategory) {
                    "profile" -> language.pick("دکان کا پروفائل و GPS", "Shop Profile & GPS")
                    "bank" -> language.pick("ذاتی بینک و RAAST QR", "Personal Bank & RAAST QR")
                    "security" -> language.pick("بائیومیٹرک و 4 ہندسوں کا PIN", "Biometric & 4-Digit PIN")
                    "printer" -> language.pick("58mm بلوٹوتھ پرنٹر", "58mm Bluetooth Printer")
                    "market" -> language.pick("مارکیٹ ریٹ، منافع و زبان", "Market Rates, Margin & Language")
                    else -> language.pick("قانونی شرائط و راشن فنڈ", "Legal Policies & Ration Fund")
                }

                SettingsDetailSubHeader(
                    title = headerTitle,
                    backLabel = language.pick("واپس", "Back"),
                    onBack = { activeCategory = null }
                )

                Card(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (activeCategory) {
                            "profile" -> {
                                OutlinedTextField(value = storeNameUrduInput, onValueChange = { storeNameUrduInput = it }, label = { Text(language.pick("دکان کا نام (اردو)", "Shop Name (Urdu)")) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("settings_shop_name_urdu_input"))
                                OutlinedTextField(value = storeNameEnglishInput, onValueChange = { storeNameEnglishInput = it }, label = { Text(language.pick("دکان کا نام (English)", "Shop Name (English)")) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("settings_shop_name_english_input"))
                                OutlinedTextField(value = phoneInput, onValueChange = { phoneInput = it }, label = { Text(language.pick("فون / واٹس ایپ نمبر", "Phone / WhatsApp")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth().testTag("settings_shop_phone_input"))
                                OutlinedTextField(value = addressUrduInput, onValueChange = { addressUrduInput = it }, label = { Text(language.pick("پتہ (اردو)", "Address (Urdu)")) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("settings_shop_address_urdu_input"))
                                OutlinedTextField(value = addressEnglishInput, onValueChange = { addressEnglishInput = it }, label = { Text(language.pick("پتہ (English)", "Address (English)")) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("settings_shop_address_english_input"))
                                FilledTonalButton(
                                    onClick = {
                                        if (LocationHelper.hasLocationPermission(context)) detectAndSaveShopGps()
                                        else shopLocationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                    },
                                    enabled = !isDetectingShopGps,
                                    modifier = Modifier.fillMaxWidth().testTag("settings_detect_shop_gps_button")
                                ) {
                                    if (isDetectingShopGps) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    else Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(language.pick("GPS لوکیشن خودکار حاصل کریں", "Auto-Detect GPS Location"))
                                }
                                if (settings.shopLatitude != 0.0 || settings.shopLongitude != 0.0) {
                                    val mapsUrl = LocationHelper.buildGoogleMapsUrl(settings.shopLatitude, settings.shopLongitude)
                                    Text(
                                        text = String.format(Locale.US, "GPS: %.5f, %.5f", settings.shopLatitude, settings.shopLongitude),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ProfitGreen,
                                        modifier = Modifier.clickable {
                                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mapsUrl)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }) }
                                        }
                                    )
                                }
                                if (shopGpsError != null) Text(shopGpsError!!, style = MaterialTheme.typography.labelSmall, color = UdharCrimson)
                                Button(
                                    onClick = {
                                        onSaveStoreProfile(storeNameUrduInput, storeNameEnglishInput, addressUrduInput, addressEnglishInput, phoneInput, bankNameInput, accountTitleInput, accountNumberInput, ibanInput, branchInput)
                                    },
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_save_profile_button")
                                ) {
                                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(language.pick("پروفائل محفوظ کریں", "Save Profile"))
                                }
                            }

                            "bank" -> {
                                Text(
                                    text = language.pick("یہ خانے مکمل طور پر اختیاری ہیں — اپنا ذاتی بینک اکاؤنٹ درج کریں یا خالی چھوڑ دیں۔", "These fields are optional — enter your personal bank details or leave blank."),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    QUICK_PAKISTAN_BANKS.forEach { bank ->
                                        FilterChip(selected = bankNameInput.equals(bank, ignoreCase = true), onClick = { bankNameInput = bank }, label = { Text(bank, style = MaterialTheme.typography.labelSmall) })
                                    }
                                }
                                OutlinedTextField(value = bankNameInput, onValueChange = { bankNameInput = it }, label = { Text(language.pick("بینک کا نام (اختیاری)", "Bank Name (Optional)")) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("settings_bank_name_input"))
                                OutlinedTextField(value = accountTitleInput, onValueChange = { accountTitleInput = it }, label = { Text(language.pick("اکاؤنٹ ہولڈر کا نام (اختیاری)", "Account Title (Optional)")) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("settings_bank_title_input"))
                                OutlinedTextField(value = ibanInput, onValueChange = { ibanInput = it.uppercase().replace(" ", "") }, label = { Text(language.pick("ذاتی IBAN (اختیاری)", "Personal IBAN (Optional)")) }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters), singleLine = true, modifier = Modifier.fillMaxWidth().testTag("settings_bank_iban_input"))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = accountNumberInput, onValueChange = { accountNumberInput = it }, label = { Text(language.pick("اکاؤنٹ نمبر", "Account #")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f).testTag("settings_bank_account_input"))
                                    OutlinedTextField(value = branchInput, onValueChange = { branchInput = it }, label = { Text(language.pick("برانچ", "Branch")) }, singleLine = true, modifier = Modifier.weight(1f).testTag("settings_bank_branch_input"))
                                }
                                Button(
                                    onClick = {
                                        onSaveStoreProfile(storeNameUrduInput, storeNameEnglishInput, addressUrduInput, addressEnglishInput, phoneInput, bankNameInput, accountTitleInput, accountNumberInput, ibanInput, branchInput)
                                    },
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(language.pick("بینک تفصیل محفوظ کریں", "Save Bank Details"))
                                }
                            }

                            "security" -> {
                                Surface(
                                    color = if (anyLockEnabled) ProfitGreen.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = when {
                                            biometricEnabled && biometricSupported && pinLockEnabled -> language.pick(
                                                "سیکیورٹی فعال: بائیومیٹرک (فنگر پرنٹ) اور 4 ہندسوں کا PIN دونوں آن ہیں۔",
                                                "Lock Active: Both Biometric (Fingerprint) and 4-Digit PIN are enabled."
                                            )
                                            biometricEnabled && biometricSupported -> language.pick(
                                                "سیکیورٹی فعال: صرف بائیومیٹرک (فنگر پرنٹ) لاک آن ہے۔",
                                                "Lock Active: Biometric (Fingerprint) lock is enabled."
                                            )
                                            pinLockEnabled -> language.pick(
                                                "سیکیورٹی فعال: 4 ہندسوں کا PIN لاک آن ہے۔",
                                                "Lock Active: 4-Digit PIN lock is enabled."
                                            )
                                            else -> language.pick(
                                                "ابھی کوئی لاک آن نہیں — نیچے سے PIN یا بائیومیٹرک فعال کریں۔",
                                                "No app lock active — enable PIN or Biometric lock below."
                                            )
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (anyLockEnabled) ProfitGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                }

                                // 1. Biometric / Fingerprint Lock Toggle
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = language.pick(
                                                "بائیومیٹرک / فنگر پرنٹ لاک",
                                                "Biometric / Fingerprint Lock"
                                            ),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (biometricSupported) {
                                                language.pick(
                                                    "ایپ کھولنے پر فنگر پرنٹ اسکین مانگیں",
                                                    "Require fingerprint when opening app"
                                                )
                                            } else {
                                                language.pick(
                                                    "اس ڈیوائس پر فنگر پرنٹ رجسٹر نہیں",
                                                    "No fingerprint enrolled on this device"
                                                )
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = biometricEnabled && biometricSupported,
                                        onCheckedChange = { wantEnable ->
                                            securityError = null
                                            securityNotice = null
                                            if (wantEnable) {
                                                if (!biometricSupported) {
                                                    securityError = language.pick(
                                                        "پہلے فون کی سیٹنگز میں فنگر پرنٹ شامل کریں، یا نیچے 4 ہندسوں کا PIN استعمال کریں۔",
                                                        "Enroll a fingerprint in device Settings first, or use the 4-Digit PIN below."
                                                    )
                                                } else {
                                                    ShopSecurityVault.launchBiometricPrompt(
                                                        context = context,
                                                        title = language.pick("فنگر پرنٹ تصدیق", "Verify Fingerprint"),
                                                        subtitle = language.pick("بائیومیٹرک لاک آن کرنے کے لیے انگلی لگائیں", "Touch sensor to enable biometric lock"),
                                                        negativeButtonText = language.pick("منسوخ", "Cancel"),
                                                        onSuccess = {
                                                            biometricEnabled = true
                                                            ShopSecurityVault.setBiometricLockEnabled(context, true)
                                                            securityNotice = language.pick("بائیومیٹرک لاک آن ہو گیا!", "Biometric lock enabled!")
                                                        },
                                                        onError = { err -> securityError = err },
                                                        onFallbackToPin = { securityError = null }
                                                    )
                                                }
                                            } else {
                                                biometricEnabled = false
                                                ShopSecurityVault.setBiometricLockEnabled(context, false)
                                                securityNotice = language.pick("بائیومیٹرک لاک بند کر دیا گیا۔", "Biometric lock disabled.")
                                            }
                                        },
                                        modifier = Modifier.testTag("settings_biometric_switch")
                                    )
                                }

                                HorizontalDivider()

                                // 2. 4-Digit PIN Lock Toggle
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = language.pick("4 ہندسوں کا PIN لاک", "4-Digit PIN Lock"),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (ShopSecurityVault.isPinConfigured(context)) {
                                                language.pick("PIN سیٹ ہے — آن یا آف کریں", "PIN saved — toggle lock ON or OFF")
                                            } else {
                                                language.pick("نیچے 4 ہندسوں کا PIN درج کر کے محفوظ کریں", "Enter and save a 4-digit PIN below")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = pinLockEnabled,
                                        onCheckedChange = { wantEnable ->
                                            securityError = null
                                            securityNotice = null
                                            if (wantEnable) {
                                                when {
                                                    ShopSecurityVault.isPinConfigured(context) -> {
                                                        pinLockEnabled = true
                                                        ShopSecurityVault.setPinLockEnabled(context, true)
                                                        securityNotice = language.pick("PIN لاک آن ہو گیا!", "PIN lock enabled!")
                                                    }
                                                    ShopSecurityVault.isPinValid(backupPinInput) -> {
                                                        ShopSecurityVault.setBackupPin(context, backupPinInput)
                                                        pinLockEnabled = true
                                                        securityNotice = language.pick("4 ہندسوں کا PIN محفوظ اور آن ہو گیا!", "4-Digit PIN saved & enabled!")
                                                    }
                                                    else -> {
                                                        securityError = language.pick(
                                                            "پہلے نیچے 4 ہندسوں کا PIN لکھ کر محفوظ دبائیں۔",
                                                            "Enter a 4-digit PIN below and tap Save first."
                                                        )
                                                    }
                                                }
                                            } else {
                                                pinLockEnabled = false
                                                ShopSecurityVault.setPinLockEnabled(context, false)
                                                securityNotice = language.pick("PIN لاک بند کر دیا گیا۔", "PIN lock disabled.")
                                            }
                                        },
                                        modifier = Modifier.testTag("settings_pin_lock_switch")
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = backupPinInput,
                                        onValueChange = {
                                            backupPinInput = it.filter { c -> c.isDigit() }.take(4)
                                            securityError = null
                                            securityNotice = null
                                        },
                                        label = { Text(language.pick("4 ہندسوں کا PIN سیٹ/تبدیل کریں", "Set / Change 4-Digit PIN")) },
                                        leadingIcon = { Icon(Icons.Default.Pin, contentDescription = null) },
                                        visualTransformation = PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("settings_pin_input")
                                    )
                                    Button(
                                        onClick = {
                                            if (ShopSecurityVault.isPinValid(backupPinInput)) {
                                                ShopSecurityVault.setBackupPin(context, backupPinInput)
                                                pinLockEnabled = true
                                                securityError = null
                                                securityNotice = language.pick("4 ہندسوں کا PIN محفوظ اور فعال ہو گیا!", "4-Digit PIN saved & enabled!")
                                            } else {
                                                securityNotice = null
                                                securityError = language.pick("پورے 4 ہندسے درج کریں!", "Enter exactly 4 digits!")
                                            }
                                        },
                                        modifier = Modifier.height(48.dp).testTag("settings_save_pin_button")
                                    ) {
                                        Text(language.pick("محفوظ", "Save"))
                                    }
                                }

                                if (ShopSecurityVault.isPinConfigured(context)) {
                                    OutlinedButton(
                                        onClick = {
                                            ShopSecurityVault.clearBackupPin(context)
                                            backupPinInput = ""
                                            pinLockEnabled = false
                                            securityError = null
                                            securityNotice = language.pick("PIN ختم کر دیا گیا۔", "4-Digit PIN removed.")
                                        },
                                        modifier = Modifier.fillMaxWidth().height(46.dp).testTag("settings_clear_pin_button")
                                    ) {
                                        Text(language.pick("PIN ختم کریں", "Remove PIN Lock"), color = UdharCrimson)
                                    }
                                }

                                if (biometricSupported) {
                                    OutlinedButton(
                                        onClick = {
                                            ShopSecurityVault.launchBiometricPrompt(
                                                context = context,
                                                title = language.pick("فنگر پرنٹ ٹیسٹ", "Test Fingerprint"),
                                                subtitle = language.pick("سینسر چیک کرنے کے لیے انگلی لگائیں", "Touch sensor to verify"),
                                                negativeButtonText = language.pick("بند کریں", "Close"),
                                                onSuccess = {
                                                    securityError = null
                                                    securityNotice = language.pick("فنگر پرنٹ کامیابی سے تصدیق ہو گیا!", "Fingerprint verified successfully!")
                                                },
                                                onError = { err -> securityError = err }
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth().height(48.dp)
                                    ) {
                                        Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text(language.pick("فنگر پرنٹ ٹیسٹ کریں", "Test Fingerprint Sensor"))
                                    }
                                }
                                if (anyLockEnabled) {
                                    Button(
                                        onClick = { onLockAppNow() },
                                        colors = ButtonDefaults.buttonColors(containerColor = KhataRoyalIndigo, contentColor = Color.White),
                                        modifier = Modifier.fillMaxWidth().height(48.dp)
                                    ) {
                                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text(language.pick("ابھی ایپ لاک کریں", "Lock App Immediately"))
                                    }
                                }
                                if (securityNotice != null) Text(securityNotice!!, style = MaterialTheme.typography.labelSmall, color = ProfitGreen)
                                if (securityError != null) Text(securityError!!, style = MaterialTheme.typography.labelSmall, color = UdharCrimson)
                            }

                            "printer" -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                btPermissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN))
                                            } else onRefreshPairedPrinters()
                                        },
                                        modifier = Modifier.weight(1f).testTag("settings_scan_bluetooth_button")
                                    ) {
                                        Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text(language.pick("پرنٹر تلاش", "Find Printers"))
                                    }
                                    OutlinedButton(
                                        onClick = onTestBluetoothPrint,
                                        enabled = settings.selectedPrinterAddress.isNotBlank(),
                                        modifier = Modifier.weight(1f).testTag("settings_test_print_button")
                                    ) { Text(language.pick("ٹیسٹ پرنٹ", "Test Print")) }
                                }
                                pairedPrinters.forEach { printer ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable { onSelectBluetoothPrinter(printer) }.padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${printer.name} (${printer.address})", style = MaterialTheme.typography.bodySmall)
                                        if (printer.address == settings.selectedPrinterAddress) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ProfitGreen)
                                        }
                                    }
                                }
                            }

                            "market" -> {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(language.pick("لائیو ریٹس اپڈیٹ (آن / آف)", "Live Market Rate Updates (ON / OFF)"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = if (liveRatesEnabled) language.pick("آن: علاقائی منڈی ریٹس فعال", "ON: Receiving live regional updates") else language.pick("آف: مینول موڈ فعال", "OFF: Manual mode active"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = liveRatesEnabled,
                                        onCheckedChange = { enabled ->
                                            liveRatesEnabled = enabled
                                            setLiveRatesEnabled(context, enabled)
                                            if (enabled) onSyncGujratRates()
                                        },
                                        modifier = Modifier.testTag("settings_live_rates_switch")
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = marginInput,
                                        onValueChange = { marginInput = it.filter { c -> c.isDigit() || c == '.' } },
                                        label = { Text(language.pick("خودکار منافع (%)", "Auto Margin (%)")) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilledTonalButton(onClick = { marginInput.toDoubleOrNull()?.let(onUpdateDefaultMargin) }) {
                                        Text(language.pick("محفوظ", "Save"))
                                    }
                                }
                                Button(onClick = onToggleLanguage, modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_language_toggle_button")) {
                                    Text(if (language == AppLanguage.URDU) "Switch to English (LTR)" else "اردو میں تبدیل کریں (RTL)")
                                }
                            }

                            "legal" -> {
                                FilledTonalButton(onClick = onOpenRationFund, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                                    Icon(Icons.Default.VolunteerActivism, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text(language.pick("راشن امداد فنڈ (HBL) کھولیں", "Open Ration Charity Fund (HBL)"))
                                }
                                HorizontalDivider()
                                Text(language.pick("قانونی دستاویزات", "Legal Documents"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = { activeLegalTab = LegalDocumentTab.PRIVACY_POLICY },
                                        modifier = Modifier.weight(1f).testTag("settings_privacy_policy_button")
                                    ) {
                                        Icon(Icons.Default.Policy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text(language.pick("پرائیویسی", "Privacy"))
                                    }
                                    OutlinedButton(
                                        onClick = { activeLegalTab = LegalDocumentTab.TERMS_AND_CONDITIONS },
                                        modifier = Modifier.weight(1f).testTag("settings_terms_conditions_button")
                                    ) {
                                        Icon(Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text(language.pick("شرائط و ضوابط", "Terms"))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        // Single-Viewport Settings Hub (Zero Outer Vertical Scroll)
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Compact Profile Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.2.dp, GoldShimmer),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .border(2.dp, GoldShimmer, CircleShape)
                                    .clickable { photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                            ) {
                                ShopLogoBadge(
                                    resId = R.drawable.img_shop_logo,
                                    contentDescription = settings.storeNameEnglish,
                                    customPhotoPath = customPhotoPath,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = language.pick(settings.storeNameUrdu, settings.storeNameEnglish),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = EmeraldPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = language.pick("بائیومیٹرک و PIN محفوظ مقامی سٹور", "Biometric & PIN Secured Local Store"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilledTonalButton(
                                        onClick = { photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text(language.pick("تصویر", "Photo"), style = MaterialTheme.typography.labelSmall)
                                    }
                                    if (customPhotoPath != null) {
                                        OutlinedButton(
                                            onClick = { clearSavedShopPhoto(context); customPhotoPath = null },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) { Text(language.pick("بحال", "Reset"), style = MaterialTheme.typography.labelSmall) }
                                    }
                                }
                            }
                        }
                    }

                    // Business Type Quick Switch
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.2.dp, EmeraldPrimary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().clickable { onOpenBusinessSetup() }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Category, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                            Text(
                                text = language.pick("کاروبار کی قسم تبدیل کریں (15+ کاروبار)", "Business Type & Ready-Made Items (15+)"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // 2x3 High-Contrast Category Cards Grid
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingsCategoryTile(
                                title = language.pick("پروفائل و GPS", "Profile & GPS"),
                                subtitle = settings.shopPhone.ifBlank { language.pick("فون اور پتہ", "Name & address") },
                                icon = Icons.Default.Store,
                                accent = EmeraldPrimary,
                                onClick = { activeCategory = "profile" },
                                modifier = Modifier.weight(1f)
                            )
                            SettingsCategoryTile(
                                title = language.pick("بینک و QR", "Bank & QR"),
                                subtitle = personalBankSubtitle,
                                icon = Icons.Default.AccountBalance,
                                accent = ProfitGreen,
                                onClick = { activeCategory = "bank" },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingsCategoryTile(
                                title = language.pick("بائیومیٹرک / PIN", "Biometric / PIN"),
                                subtitle = when {
                                    biometricEnabled && biometricSupported && pinLockEnabled -> language.pick("فنگرپرنٹ + PIN آن", "Biometric + PIN ON")
                                    biometricEnabled && biometricSupported -> language.pick("فنگرپرنٹ لاک ON", "Biometric ON")
                                    pinLockEnabled -> language.pick("PIN لاک ON", "PIN Lock ON")
                                    else -> language.pick("لاک آف • سیٹ کریں", "Off • Tap to set")
                                },
                                icon = Icons.Default.Fingerprint,
                                accent = KhataRoyalIndigo,
                                onClick = { activeCategory = "security" },
                                modifier = Modifier.weight(1f)
                            )
                            SettingsCategoryTile(
                                title = language.pick("بلوٹوتھ پرنٹر", "Thermal Printer"),
                                subtitle = settings.selectedPrinterName.ifBlank { language.pick("58mm پرنٹر", "Select printer") },
                                icon = Icons.Default.Print,
                                accent = BillingCobalt,
                                onClick = { activeCategory = "printer" },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SettingsCategoryTile(
                                title = language.pick("ریٹس و زبان", "Rates & Lang"),
                                subtitle = "${settings.defaultMarginPercent}% • ${if (language == AppLanguage.URDU) "اردو" else "English"}",
                                icon = Icons.Default.Language,
                                accent = StockTerracotta,
                                onClick = { activeCategory = "market" },
                                modifier = Modifier.weight(1f)
                            )
                            SettingsCategoryTile(
                                title = language.pick("قوانین و پرائیویسی", "Legal & Privacy"),
                                subtitle = language.pick("PECA 2016 • شرائط", "Policies & Terms"),
                                icon = Icons.Default.Policy,
                                accent = CharityForest,
                                onClick = { activeCategory = "legal" },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Bottom Row: Ration Fund + Lock / Security Setup
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = onOpenRationFund,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = CharityForest),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.VolunteerActivism, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(language.pick("راشن امداد فنڈ", "Ration Fund"), maxLines = 1, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            if (ShopSecurityVault.isAppLockEnabled(context)) {
                                onLockAppNow()
                            } else {
                                securityNotice = null
                                securityError = language.pick(
                                    "ایپ لاک کرنے سے پہلے PIN یا بائیومیٹرک لاک آن کریں۔",
                                    "Enable a 4-Digit PIN or Biometric lock first."
                                )
                                activeCategory = "security"
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = KhataRoyalIndigo, contentColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("settings_lock_app_button")
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(
                            text = if (anyLockEnabled) {
                                language.pick("ایپ لاک کریں", "Lock App")
                            } else {
                                language.pick("PIN / بائیومیٹرک سیٹ", "Set PIN / Lock")
                            },
                            maxLines = 1,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    val legalTab = activeLegalTab
    if (legalTab != null) {
        LegalDocumentsDialog(
            initialTab = legalTab,
            language = language,
            onDismiss = { activeLegalTab = null }
        )
    }
}

@Composable
private fun SettingsCategoryTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.45f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(color = accent.copy(alpha = 0.14f), shape = CircleShape, modifier = Modifier.size(36.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SettingsDetailSubHeader(
    title: String,
    backLabel: String,
    onBack: () -> Unit
) {
    Surface(
        color = SettingsSlate,
        contentColor = Color.White,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = backLabel, tint = Color.White)
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}
