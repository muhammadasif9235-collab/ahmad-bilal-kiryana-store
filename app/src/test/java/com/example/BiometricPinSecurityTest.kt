package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.auth.ShopSecurityVault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BiometricPinSecurityTest {

    @Test
    fun pinValidationAndVaultPersistence_workForBiometricAndPinOnlyAuth() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertTrue(ShopSecurityVault.isPinValid("1234"))
        assertFalse(ShopSecurityVault.isPinValid("123"))
        assertFalse(ShopSecurityVault.isPinValid("12a4"))
        assertFalse(ShopSecurityVault.isPinValid(""))

        assertFalse(ShopSecurityVault.isPinConfigured(context))
        assertFalse(ShopSecurityVault.isSecuritySetupDone(context))

        ShopSecurityVault.setBackupPin(context, "4829")
        ShopSecurityVault.setFingerprintLockEnabled(context, true)
        ShopSecurityVault.setSecuritySetupDone(context, true)

        assertTrue(ShopSecurityVault.isPinConfigured(context))
        assertTrue(ShopSecurityVault.isSecuritySetupDone(context))
        assertTrue(ShopSecurityVault.isFingerprintLockEnabled(context))
        assertEquals("4829", ShopSecurityVault.getBackupPin(context))
        assertTrue(ShopSecurityVault.verifyPin(context, "4829"))
        assertFalse(ShopSecurityVault.verifyPin(context, "0000"))

        ShopSecurityVault.setFingerprintLockEnabled(context, false)
        assertFalse(ShopSecurityVault.isFingerprintLockEnabled(context))
    }
}
