package com.example.auth

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.i18n.AppLanguage
import com.example.i18n.pick
import com.example.ui.components.ShopLogoBadge
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldPrimaryDark
import com.example.ui.theme.GoldShimmer
import com.example.ui.theme.UdharCrimson

object ShopSecurityVault {
    private const val PREFS_NAME = "ahmad_bilal_security_vault"
    private const val KEY_SECURITY_SETUP_DONE = "security_setup_done_v2"
    private const val KEY_FINGERPRINT_ENABLED = "fingerprint_lock_enabled"
    private const val KEY_BACKUP_PIN = "backup_security_pin"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isPinValid(pin: String): Boolean {
        val clean = pin.trim()
        return clean.length == 4 && clean.all { it.isDigit() }
    }

    fun isPinConfigured(context: Context): Boolean =
        isPinValid(getBackupPin(context))

    fun isSecuritySetupDone(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SECURITY_SETUP_DONE, false) || isPinConfigured(context)

    fun setSecuritySetupDone(context: Context, done: Boolean) {
        prefs(context).edit().putBoolean(KEY_SECURITY_SETUP_DONE, done).apply()
    }

    fun isFingerprintLockEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FINGERPRINT_ENABLED, true)

    fun setFingerprintLockEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_FINGERPRINT_ENABLED, enabled).apply()
    }

    fun getBackupPin(context: Context): String =
        prefs(context).getString(KEY_BACKUP_PIN, "").orEmpty()

    fun setBackupPin(context: Context, pin: String) {
        val clean = pin.filter { it.isDigit() }.take(4)
        prefs(context).edit().putString(KEY_BACKUP_PIN, clean).apply()
    }

    fun verifyPin(context: Context, candidate: String): Boolean {
        val saved = getBackupPin(context)
        return isPinValid(saved) && saved == candidate.trim()
    }

    fun canUseBiometric(context: Context): Boolean {
        val manager = BiometricManager.from(context)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        return manager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun launchBiometricPrompt(
        context: Context,
        title: String,
        subtitle: String,
        negativeButtonText: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
        onFallbackToPin: () -> Unit = {}
    ) {
        val activity = context as? FragmentActivity
        if (activity == null) {
            onError("Biometric prompt requires FragmentActivity")
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    when (errorCode) {
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_CANCELED -> onFallbackToPin()
                        else -> onError(errString.toString())
                    }
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            .setNegativeButtonText(negativeButtonText)
            .build()
        prompt.authenticate(promptInfo)
    }
}

@Composable
fun FingerprintAppLockScreen(
    language: AppLanguage,
    shopTitle: String,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val savedPin = remember { ShopSecurityVault.getBackupPin(context) }
    val biometricSupported = remember(context) { ShopSecurityVault.canUseBiometric(context) }
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun triggerFingerprint() {
        errorMsg = null
        ShopSecurityVault.launchBiometricPrompt(
            context = context,
            title = language.pick("دکان کا بائیومیٹرک لاک", "Shop Biometric Lock"),
            subtitle = language.pick(
                "دکان کھولنے کے لیے فنگر پرنٹ لگائیں یا PIN استعمال کریں",
                "Touch fingerprint sensor or use your 4-digit PIN"
            ),
            negativeButtonText = language.pick("PIN استعمال کریں", "Use PIN"),
            onSuccess = onUnlocked,
            onError = { err ->
                errorMsg = err
            },
            onFallbackToPin = {
                errorMsg = null
            }
        )
    }

    LaunchedEffect(biometricSupported) {
        if (biometricSupported) {
            triggerFingerprint()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(EmeraldPrimaryDark, EmeraldPrimary, EmeraldBright)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            val isCompact = maxHeight < 520.dp
            Card(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .let { if (isCompact) it.verticalScroll(rememberScrollState()) else it },
                shape = RoundedCornerShape(26.dp),
                border = BorderStroke(1.5.dp, GoldShimmer),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .clip(CircleShape)
                            .border(2.dp, GoldShimmer, CircleShape)
                            .padding(2.dp)
                    ) {
                        ShopLogoBadge(
                            resId = R.drawable.img_shop_logo,
                            contentDescription = shopTitle,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    }

                    Text(
                        text = shopTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Surface(
                        color = EmeraldPrimary.copy(alpha = 0.12f),
                        shape = CircleShape,
                        modifier = Modifier.size(62.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = null,
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }

                    Text(
                        text = language.pick(
                            "دکان محفوظ ہے — فنگر پرنٹ یا 4 ہندسوں کا PIN لگائیں",
                            "Store Locked — Scan Fingerprint or Enter 4-Digit PIN"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    if (biometricSupported) {
                        Button(
                            onClick = { triggerFingerprint() },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("biometric_unlock_button")
                        ) {
                            Icon(Icons.Default.Fingerprint, contentDescription = null, tint = GoldShimmer)
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = language.pick("فنگر پرنٹ / بائیومیٹرک سے کھولیں", "Unlock with Fingerprint / Biometric"),
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = language.pick(
                                    "اس ڈیوائس پر فنگر پرنٹ دستیاب نہیں — اپنا 4 ہندسوں کا PIN درج کریں",
                                    "Biometric not enrolled on this device — enter your 4-digit PIN below"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    if (savedPin.length == 4) {
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(4)
                                pinInput = digits
                                errorMsg = null
                                if (digits.length == 4) {
                                    if (digits == savedPin) {
                                        onUnlocked()
                                    } else {
                                        errorMsg = language.pick("غلط 4 ہندسوں کا PIN!", "Incorrect 4-Digit PIN!")
                                        pinInput = ""
                                    }
                                }
                            },
                            label = {
                                Text(
                                    language.pick("4 ہندسوں کا PIN درج کریں", "Enter 4-Digit PIN"),
                                    maxLines = 1
                                )
                            },
                            leadingIcon = { Icon(Icons.Default.Pin, contentDescription = null, tint = EmeraldPrimary) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("app_lock_pin_input")
                        )

                        OutlinedButton(
                            onClick = {
                                if (pinInput == savedPin) {
                                    onUnlocked()
                                } else {
                                    errorMsg = language.pick("غلط 4 ہندسوں کا PIN!", "Incorrect 4-Digit PIN!")
                                    pinInput = ""
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.2.dp, EmeraldPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("app_lock_pin_submit_button")
                        ) {
                            Icon(Icons.Default.LockOpen, contentDescription = null, tint = EmeraldPrimary)
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = language.pick("PIN سے دکان کھولیں", "Unlock Store with PIN"),
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                        }
                    } else if (!biometricSupported) {
                        Button(
                            onClick = onUnlocked,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(Icons.Default.LockOpen, contentDescription = null, tint = GoldShimmer)
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = language.pick("دکان کھولیں", "Open Store"),
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    if (errorMsg != null) {
                        Surface(
                            color = UdharCrimson.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMsg!!,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = UdharCrimson,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
