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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
    private const val KEY_BIOMETRIC_LOCK_ENABLED = "biometric_lock_enabled_v3"
    private const val KEY_PIN_LOCK_ENABLED = "pin_lock_enabled_v3"
    private const val KEY_BACKUP_PIN = "backup_security_pin"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isPinValid(pin: String): Boolean {
        val clean = pin.trim()
        return clean.length == 4 && clean.all { it.isDigit() }
    }

    fun getBackupPin(context: Context): String =
        prefs(context).getString(KEY_BACKUP_PIN, "").orEmpty()

    fun setBackupPin(context: Context, pin: String) {
        val clean = pin.filter { it.isDigit() }.take(4)
        prefs(context).edit()
            .putString(KEY_BACKUP_PIN, clean)
            .putBoolean(KEY_PIN_LOCK_ENABLED, isPinValid(clean))
            .apply()
    }

    fun clearBackupPin(context: Context) {
        prefs(context).edit()
            .remove(KEY_BACKUP_PIN)
            .putBoolean(KEY_PIN_LOCK_ENABLED, false)
            .apply()
    }

    fun isPinConfigured(context: Context): Boolean =
        isPinValid(getBackupPin(context))

    fun isPinLockEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PIN_LOCK_ENABLED, false) && isPinConfigured(context)

    fun setPinLockEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_PIN_LOCK_ENABLED, enabled && isPinConfigured(context))
            .apply()
    }

    fun isBiometricLockEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BIOMETRIC_LOCK_ENABLED, false)

    fun setBiometricLockEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_BIOMETRIC_LOCK_ENABLED, enabled)
            .apply()
    }

    fun isAppLockEnabled(context: Context): Boolean =
        isPinLockEnabled(context) || (isBiometricLockEnabled(context) && canUseBiometric(context))

    fun verifyPin(context: Context, candidate: String): Boolean {
        val saved = getBackupPin(context)
        return isPinValid(saved) && saved == candidate.trim()
    }

    fun canUseBiometric(context: Context): Boolean {
        return try {
            val manager = BiometricManager.from(context.applicationContext)
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
            manager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
        } catch (_: Throwable) {
            false
        }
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
    customPhotoPath: String? = null,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val savedPin = remember { ShopSecurityVault.getBackupPin(context) }
    val biometricActive = remember(context) {
        ShopSecurityVault.isBiometricLockEnabled(context) && ShopSecurityVault.canUseBiometric(context)
    }
    val pinActive = remember(context) { ShopSecurityVault.isPinLockEnabled(context) }

    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun triggerFingerprint() {
        errorMsg = null
        ShopSecurityVault.launchBiometricPrompt(
            context = context,
            title = language.pick("دکان کا بائیومیٹرک لاک", "Shop Biometric Lock"),
            subtitle = if (pinActive) {
                language.pick(
                    "دکان کھولنے کے لیے فنگر پرنٹ لگائیں یا PIN استعمال کریں",
                    "Touch fingerprint sensor or use your 4-digit PIN"
                )
            } else {
                language.pick(
                    "دکان کھولنے کے لیے فنگر پرنٹ اسکین کریں",
                    "Touch fingerprint sensor to unlock store"
                )
            },
            negativeButtonText = if (pinActive) {
                language.pick("PIN استعمال کریں", "Use PIN")
            } else {
                language.pick("منسوخ", "Cancel")
            },
            onSuccess = onUnlocked,
            onError = { err -> errorMsg = err },
            onFallbackToPin = { errorMsg = null }
        )
    }

    LaunchedEffect(biometricActive) {
        if (biometricActive) {
            triggerFingerprint()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(EmeraldPrimaryDark, EmeraldPrimary, Color(0xFF065F46))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            val isCompact = maxHeight < 520.dp
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .let { if (isCompact) it.verticalScroll(rememberScrollState()) else it },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(136.dp)
                        .clip(CircleShape)
                        .border(3.dp, GoldShimmer, CircleShape)
                        .padding(2.dp)
                ) {
                    ShopLogoBadge(
                        resId = R.drawable.img_shop_logo,
                        contentDescription = shopTitle,
                        maxWidthPx = 640,
                        customPhotoPath = customPhotoPath,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }

                Text(
                    text = shopTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = when {
                        biometricActive && pinActive -> language.pick(
                            "فنگر پرنٹ لگائیں یا 4 ہندسوں کا PIN درج کریں",
                            "Scan Fingerprint or Enter 4-Digit PIN"
                        )
                        biometricActive -> language.pick(
                            "کھولنے کے لیے فنگر پرنٹ اسکین کریں",
                            "Scan Fingerprint to Unlock"
                        )
                        else -> language.pick(
                            "4 ہندسوں کا PIN درج کریں",
                            "Enter Your 4-Digit PIN"
                        )
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.92f),
                    textAlign = TextAlign.Center
                )

                if (biometricActive) {
                    Button(
                        onClick = { triggerFingerprint() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = EmeraldPrimaryDark
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("biometric_unlock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fingerprint,
                            contentDescription = null,
                            tint = EmeraldPrimaryDark
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = language.pick("فنگر پرنٹ سے کھولیں", "Unlock with Fingerprint"),
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldPrimaryDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (pinActive && savedPin.length == 4) {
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
                        placeholder = {
                            Text(
                                language.pick("4 ہندسوں کا PIN درج کریں", "Enter 4-Digit PIN"),
                                color = EmeraldPrimaryDark.copy(alpha = 0.65f),
                                maxLines = 1
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Pin, contentDescription = null, tint = EmeraldPrimaryDark)
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedBorderColor = GoldShimmer,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.85f),
                            cursorColor = EmeraldPrimaryDark
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_lock_pin_input")
                    )

                    if (biometricActive) {
                        OutlinedButton(
                            onClick = {
                                if (pinInput == savedPin) {
                                    onUnlocked()
                                } else {
                                    errorMsg = language.pick("غلط 4 ہندسوں کا PIN!", "Incorrect 4-Digit PIN!")
                                    pinInput = ""
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.5.dp, GoldShimmer),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("app_lock_pin_submit_button")
                        ) {
                            Icon(Icons.Default.LockOpen, contentDescription = null, tint = GoldShimmer)
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = language.pick("PIN سے دکان کھولیں", "Unlock Store with PIN"),
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    } else {
                        Button(
                            onClick = {
                                if (pinInput == savedPin) {
                                    onUnlocked()
                                } else {
                                    errorMsg = language.pick("غلط 4 ہندسوں کا PIN!", "Incorrect 4-Digit PIN!")
                                    pinInput = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = EmeraldPrimaryDark
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("app_lock_pin_submit_button")
                        ) {
                            Icon(Icons.Default.LockOpen, contentDescription = null, tint = EmeraldPrimaryDark)
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = language.pick("PIN سے دکان کھولیں", "Unlock Store with PIN"),
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldPrimaryDark
                            )
                        }
                    }
                }

                if (errorMsg != null) {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMsg!!,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = UdharCrimson,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}
