package com.example.auth

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.i18n.AppLanguage
import com.example.i18n.pick
import com.example.ui.components.AsyncBannerImage
import com.example.ui.components.LegalDocumentTab
import com.example.ui.components.LegalDocumentsDialog
import com.example.ui.components.ShopLogoBadge
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldPrimaryDark
import com.example.ui.theme.GoldShimmer

private const val LEGAL_CONSENT_PREFS = "ahmad_bilal_legal_consent"
private const val KEY_FIRST_TIME_LEGAL_ACCEPTED = "first_time_legal_accepted_v1"

private fun hasAcceptedFirstTimeLegal(context: Context): Boolean =
    context.applicationContext
        .getSharedPreferences(LEGAL_CONSENT_PREFS, Context.MODE_PRIVATE)
        .getBoolean(KEY_FIRST_TIME_LEGAL_ACCEPTED, false)

private fun saveFirstTimeLegalAccepted(context: Context) {
    context.applicationContext
        .getSharedPreferences(LEGAL_CONSENT_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(KEY_FIRST_TIME_LEGAL_ACCEPTED, true)
        .apply()
}

@Composable
fun AuthScreen(
    language: AppLanguage,
    onToggleLanguage: () -> Unit,
    onSecuritySetupComplete: (pin: String, enableLock: Boolean) -> Unit
) {
    val context = LocalContext.current
    val biometricSupported = remember(context) { ShopSecurityVault.canUseBiometric(context) }

    var pinInput by remember { mutableStateOf("") }
    var confirmPinInput by remember { mutableStateOf("") }
    var enableAppLock by remember { mutableStateOf(true) }

    var errorMessage by remember { mutableStateOf<String?>(null) }
    var legalAccepted by remember { mutableStateOf(hasAcceptedFirstTimeLegal(context)) }
    var showMandatoryConsentGate by remember { mutableStateOf(false) }
    var pendingProceedAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var activeLegalDialogTab by remember { mutableStateOf<LegalDocumentTab?>(null) }

    fun requireLegalConsentFirst(proceed: () -> Unit) {
        if (legalAccepted) {
            proceed()
        } else {
            pendingProceedAction = proceed
            showMandatoryConsentGate = true
        }
    }

    fun validatePins(): String? {
        val cleanPin = pinInput.trim()
        val cleanConfirm = confirmPinInput.trim()
        return when {
            !ShopSecurityVault.isPinValid(cleanPin) -> language.pick(
                "براہِ کرم 4 ہندسوں کا خفیہ PIN درج کریں۔",
                "Please enter a 4-digit security PIN."
            )
            cleanPin != cleanConfirm -> language.pick(
                "دونوں PIN ایک جیسے نہیں ہیں — دوبارہ چیک کریں۔",
                "Both PIN fields must match."
            )
            else -> null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AsyncBannerImage(
            resId = R.drawable.img_auth_backdrop_1796283674129,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0x55022C22),
                            Color(0x9904251D),
                            Color(0xDD031312)
                        )
                    )
                )
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            val isVeryShortScreen = maxHeight < 580.dp
            val containerModifier = if (isVeryShortScreen) {
                Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            } else {
                Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            }

            Column(
                modifier = containerModifier,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (isVeryShortScreen) {
                    Arrangement.spacedBy(10.dp)
                } else {
                    Arrangement.SpaceBetween
                }
            ) {
                // Top Bar: Badge + Language Switcher
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50.dp),
                        border = BorderStroke(1.dp, GoldShimmer.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = GoldShimmer,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = language.pick("بائیومیٹرک و PIN تحفظ", "Biometric & PIN Security"),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    Button(
                        onClick = onToggleLanguage,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.18f),
                            contentColor = Color.White
                        ),
                        border = BorderStroke(1.dp, GoldShimmer.copy(alpha = 0.65f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(50.dp),
                        modifier = Modifier.testTag("auth_language_toggle")
                    ) {
                        Icon(Icons.Default.Language, contentDescription = null, tint = GoldShimmer, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(5.dp))
                        Text(
                            text = if (language == AppLanguage.URDU) "English" else "اردو",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Store Crest & Title
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .border(
                                width = 2.5.dp,
                                brush = Brush.linearGradient(listOf(GoldShimmer, Color(0xFFF59E0B), GoldShimmer)),
                                shape = CircleShape
                            )
                    ) {
                        ShopLogoBadge(
                            resId = R.drawable.img_shop_logo,
                            contentDescription = "Store Logo",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    }
                    Text(
                        text = language.pick("احمد بلال کریانہ سٹور ٹانڈہ", "Ahmad Bilal Kiryana Store, Tanda"),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = if (language == AppLanguage.URDU) 20.sp else 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = language.pick(
                            "مکمل آف لائن و محفوظ — صرف فنگر پرنٹ اور 4 ہندسوں کا PIN",
                            "100% Private Local Store — Fingerprint & 4-Digit PIN Only"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldShimmer,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // High-Contrast Biometric & PIN Setup Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.2.dp, GoldShimmer.copy(alpha = 0.6f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = EmeraldPrimary.copy(alpha = 0.12f),
                                shape = CircleShape,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Fingerprint,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = language.pick(
                                        "دکان کی سیکیورٹی (بائیومیٹرک و PIN)",
                                        "Shop Security Setup (Biometric & PIN)"
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = EmeraldPrimary
                                )
                                Text(
                                    text = language.pick(
                                        "گوگل اکاؤنٹ کے بغیر اپنا 4 ہندسوں کا PIN سیٹ کریں",
                                        "No Google account needed — set your 4-digit shop PIN"
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = { raw ->
                                pinInput = raw.filter { it.isDigit() }.take(4)
                                errorMessage = null
                            },
                            label = { Text(language.pick("نیا 4 ہندسوں کا PIN*", "New 4-Digit PIN*"), maxLines = 1) },
                            leadingIcon = { Icon(Icons.Default.Pin, contentDescription = null, tint = EmeraldPrimary) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_pin_input")
                        )

                        OutlinedTextField(
                            value = confirmPinInput,
                            onValueChange = { raw ->
                                confirmPinInput = raw.filter { it.isDigit() }.take(4)
                                errorMessage = null
                            },
                            label = { Text(language.pick("PIN کی تصدیق کریں*", "Confirm 4-Digit PIN*"), maxLines = 1) },
                            leadingIcon = { Icon(Icons.Default.Pin, contentDescription = null, tint = EmeraldPrimary) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_confirm_pin_input")
                        )

                        Surface(
                            color = EmeraldPrimary.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { enableAppLock = !enableAppLock }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = language.pick(
                                            "ایپ لاک (فنگر پرنٹ + PIN) آن رکھیں",
                                            "Lock App with Fingerprint & PIN"
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (biometricSupported) {
                                            language.pick("فنگر پرنٹ سینسر تیار ہے", "Fingerprint sensor ready")
                                        } else {
                                            language.pick("4 ہندسوں کا PIN لاک فعال رہے گا", "4-Digit PIN lock active")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = enableAppLock,
                                    onCheckedChange = { enableAppLock = it },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = EmeraldPrimary)
                                )
                            }
                        }

                        if (errorMessage != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage!!,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val err = validatePins()
                                if (err != null) {
                                    errorMessage = err
                                    return@Button
                                }
                                requireLegalConsentFirst {
                                    onSecuritySetupComplete(pinInput.trim(), enableAppLock)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldPrimaryDark,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("setup_pin_save_button")
                        ) {
                            Icon(Icons.Default.Storefront, contentDescription = null, tint = GoldShimmer, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = language.pick(
                                    "PIN محفوظ کریں اور دکان کھولیں",
                                    "Save PIN & Open Store"
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        if (biometricSupported) {
                            OutlinedButton(
                                onClick = {
                                    val err = validatePins()
                                    if (err != null) {
                                        errorMessage = err
                                        return@OutlinedButton
                                    }
                                    requireLegalConsentFirst {
                                        ShopSecurityVault.launchBiometricPrompt(
                                            context = context,
                                            title = language.pick("فنگر پرنٹ کی تصدیق", "Verify Fingerprint"),
                                            subtitle = language.pick(
                                                "فنگر پرنٹ جوڑ کر دکان کھولیں",
                                                "Scan fingerprint to link & open store"
                                            ),
                                            negativeButtonText = language.pick("منسوخ", "Cancel"),
                                            onSuccess = {
                                                onSecuritySetupComplete(pinInput.trim(), true)
                                            },
                                            onError = { bioErr ->
                                                errorMessage = bioErr
                                            }
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.2.dp, EmeraldPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("setup_biometric_verify_button")
                            ) {
                                Icon(Icons.Default.Fingerprint, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = language.pick(
                                        "فنگر پرنٹ اسکین کر کے دکان کھولیں",
                                        "Verify Fingerprint & Open Store"
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary
                                )
                            }
                        }
                    }
                }

                // Compact Bottom Legal Links
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { activeLegalDialogTab = LegalDocumentTab.PRIVACY_POLICY }) {
                        Icon(Icons.Default.Policy, contentDescription = null, tint = GoldShimmer, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(
                            text = language.pick("پرائیویسی پالیسی", "Privacy Policy"),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                    Text("•", color = GoldShimmer, style = MaterialTheme.typography.labelSmall)
                    TextButton(onClick = { activeLegalDialogTab = LegalDocumentTab.TERMS_AND_CONDITIONS }) {
                        Icon(Icons.Default.Gavel, contentDescription = null, tint = GoldShimmer, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(
                            text = language.pick("شرائط و ضوابط", "Terms & Rules"),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }

    if (showMandatoryConsentGate) {
        AlertDialog(
            onDismissRequest = { showMandatoryConsentGate = false },
            icon = { Icon(Icons.Default.Policy, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(32.dp)) },
            title = {
                Text(
                    text = language.pick(
                        "پرائیویسی پالیسی اور شرائط و ضوابط",
                        "Privacy Policy & Terms of Use"
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = language.pick(
                            "ایپ استعمال کرنے سے پہلے براہِ کرم پرائیویسی پالیسی اور شرائط سے اتفاق کریں۔ یہ ایک نجی دکان POS سسٹم ہے (غیر سرکاری) اور آپ کا ڈیٹا PECA 2016 کے تحت محفوظ رہتا ہے۔",
                            "Before entering the app, please review and accept our Privacy Policy and Terms & Conditions. This is an independent private POS app (Non-Government) compliant with PECA 2016."
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { activeLegalDialogTab = LegalDocumentTab.PRIVACY_POLICY },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(language.pick("پرائیویسی پڑھیں", "Read Privacy"), style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = { activeLegalDialogTab = LegalDocumentTab.TERMS_AND_CONDITIONS },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(language.pick("شرائط پڑھیں", "Read Terms"), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        saveFirstTimeLegalAccepted(context)
                        legalAccepted = true
                        showMandatoryConsentGate = false
                        pendingProceedAction?.invoke()
                        pendingProceedAction = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = GoldShimmer)
                    Spacer(Modifier.size(6.dp))
                    Text(
                        text = language.pick("منظور ہے اور آگے بڑھیں", "I Agree & Continue"),
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showMandatoryConsentGate = false }) {
                    Text(language.pick("منسوخ", "Cancel"))
                }
            }
        )
    }

    val legalTab = activeLegalDialogTab
    if (legalTab != null) {
        LegalDocumentsDialog(
            initialTab = legalTab,
            language = language,
            onDismiss = { activeLegalDialogTab = null }
        )
    }
}
