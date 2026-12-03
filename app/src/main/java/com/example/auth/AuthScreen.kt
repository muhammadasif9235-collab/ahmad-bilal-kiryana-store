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
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.credentials.CredentialManager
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
import com.example.ui.theme.SaffronSecondary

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
    onLocalOwnerLogin: () -> Unit,
    onGoogleAuthSuccess: () -> Unit,
    onGuestLogin: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { lazy { CredentialManager.create(context) } }

    var isSignUpMode by remember {
        mutableStateOf(ShopSecurityVault.getRegisteredEmail(context).isBlank())
    }
    var ownerNameInput by remember { mutableStateOf(ShopSecurityVault.getRegisteredName(context)) }
    var emailInput by remember { mutableStateOf(ShopSecurityVault.getRegisteredEmail(context)) }
    var passwordInput by remember { mutableStateOf("") }
    var stayLoggedIn by remember { mutableStateOf(ShopSecurityVault.isStayLoggedIn(context)) }

    var isGoogleLoading by remember { mutableStateOf(false) }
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

    Box(modifier = Modifier.fillMaxSize()) {
        // Rich full-bleed emerald & gold geometric illustration background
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
                                imageVector = Icons.Default.Storefront,
                                contentDescription = null,
                                tint = GoldShimmer,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = language.pick("پریمیم POS سوئٹ", "Premium Kiryana POS"),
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

                // Compact Executive Store Crest & Title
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
                            "POS بلنگ • ڈیجیٹل کھاتہ • روزنامچہ • NFC راشن کارڈ",
                            "Smart POS • Digital Khata • Cashbook • NFC Ration Card"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldShimmer,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Crisp High-Contrast Frosted Surface Auth Card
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
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = isSignUpMode,
                                onClick = {
                                    isSignUpMode = true
                                    errorMessage = null
                                },
                                shape = SegmentedButtonDefaults.itemShape(0, 2)
                            ) {
                                Text(
                                    text = language.pick("نیا اکاؤنٹ (Sign Up)", "Create Account"),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                            SegmentedButton(
                                selected = !isSignUpMode,
                                onClick = {
                                    isSignUpMode = false
                                    errorMessage = null
                                },
                                shape = SegmentedButtonDefaults.itemShape(1, 2)
                            ) {
                                Text(
                                    text = language.pick("لاگ اِن (Sign In)", "Sign In"),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }

                        if (isSignUpMode) {
                            OutlinedTextField(
                                value = ownerNameInput,
                                onValueChange = { ownerNameInput = it },
                                label = { Text(language.pick("دکاندار کا نام*", "Owner Name*"), maxLines = 1) },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = EmeraldPrimary) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it },
                            label = { Text(language.pick("ای میل یا موبائل آئی ڈی*", "Email or Mobile ID*"), maxLines = 1) },
                            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null, tint = EmeraldPrimary) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it },
                            label = { Text(language.pick("پاس ورڈ (کم از کم 4 ہندسے)*", "Password (min 4 chars)*"), maxLines = 1) },
                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null, tint = EmeraldPrimary) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { stayLoggedIn = !stayLoggedIn },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = stayLoggedIn,
                                onCheckedChange = { stayLoggedIn = it },
                                colors = CheckboxDefaults.colors(checkedColor = EmeraldPrimary)
                            )
                            Text(
                                text = language.pick(
                                    "مجھے لاگ اِن رکھیں (Stay Logged In)",
                                    "Remember Me (Stay Logged In)"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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

                        // Primary CTA Button
                        Button(
                            onClick = {
                                val email = emailInput.trim()
                                val pass = passwordInput.trim()
                                if (email.isBlank() || pass.length < 4) {
                                    errorMessage = language.pick(
                                        "براہِ کرم درست ای میل/آئی ڈی اور کم از کم 4 ہندسوں کا پاس ورڈ لکھیں۔",
                                        "Please enter valid Email/ID and at least 4-character password."
                                    )
                                    return@Button
                                }
                                if (!isSignUpMode && !ShopSecurityVault.verifyLocalAccount(context, email, pass)) {
                                    errorMessage = language.pick(
                                        "غلط ای میل یا پاس ورڈ! اگر نیا اکاؤنٹ بنانا ہے تو اوپر «نیا اکاؤنٹ» منتخب کریں۔",
                                        "Invalid Email or Password! Tap 'Create Account' above to sign up."
                                    )
                                    return@Button
                                }
                                requireLegalConsentFirst {
                                    if (isSignUpMode) {
                                        val name = ownerNameInput.trim().ifBlank { "Shop Owner" }
                                        ShopSecurityVault.saveRegisteredAccount(context, name, email, pass)
                                    }
                                    ShopSecurityVault.setStayLoggedIn(context, stayLoggedIn)
                                    ShopSecurityVault.setGuestMode(context, false)
                                    onLocalOwnerLogin()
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
                                .testTag("local_owner_login_button")
                        ) {
                            Icon(Icons.Default.Storefront, contentDescription = null, tint = GoldShimmer, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isSignUpMode) {
                                    language.pick("اکاؤنٹ بنائیں اور دکان کھولیں", "Sign Up & Open Store")
                                } else {
                                    language.pick("لاگ اِن کریں اور دکان کھولیں", "Login & Open Store")
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        HorizontalDivider()

                        // Compact Side-by-Side Google + Guest Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    requireLegalConsentFirst {
                                        errorMessage = null
                                        isGoogleLoading = true
                                        onGoogleSignInClicked(
                                            context = context,
                                            credentialManager = credentialManager.value,
                                            onAuthSuccess = {
                                                isGoogleLoading = false
                                                ShopSecurityVault.setStayLoggedIn(context, stayLoggedIn)
                                                ShopSecurityVault.setGuestMode(context, false)
                                                onGoogleAuthSuccess()
                                            },
                                            onAuthError = { _ ->
                                                isGoogleLoading = false
                                                errorMessage = language.pick(
                                                    "اس ڈیوائس پر گوگل لاگ اِن دستیاب نہیں — اوپر ای میل/پاس ورڈ استعمال کریں۔",
                                                    "Google Sign-In unavailable — use Email/Password above."
                                                )
                                            },
                                            scope = scope,
                                            onAuthCancelled = { isGoogleLoading = false }
                                        )
                                    }
                                },
                                enabled = !isGoogleLoading,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.2.dp, SaffronSecondary),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("google_sign_in_button")
                            ) {
                                if (isGoogleLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.CloudDone, contentDescription = null, tint = SaffronSecondary, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = language.pick("گوگل لاگ اِن", "Google"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = SaffronSecondary,
                                        maxLines = 1
                                    )
                                }
                            }

                            FilledTonalButton(
                                onClick = {
                                    requireLegalConsentFirst {
                                        ShopSecurityVault.setGuestMode(context, true)
                                        ShopSecurityVault.setStayLoggedIn(context, false)
                                        onGuestLogin()
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("guest_mode_login_button")
                            ) {
                                Icon(Icons.Default.PersonOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = language.pick("گیسٹ موڈ", "Guest Mode"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Compact Bottom Legal Links on Dark Translucent Pill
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
