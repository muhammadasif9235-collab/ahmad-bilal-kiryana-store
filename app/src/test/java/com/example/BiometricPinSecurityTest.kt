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
    fun freshInstall_hasNoLockEnabledUntilConfiguredInSettings() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertFalse(ShopSecurityVault.isPinConfigured(context))
        assertFalse(ShopSecurityVault.isPinLockEnabled(context))
        assertFalse(ShopSecurityVault.isBiometricLockEnabled(context))
        assertFalse(ShopSecurityVault.isAppLockEnabled(context))
    }

    @Test
    fun pinAndBiometricSettingsToggles_controlAppLockCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertTrue(ShopSecurityVault.isPinValid("1234"))
        assertFalse(ShopSecurityVault.isPinValid("123"))
        assertFalse(ShopSecurityVault.isPinValid("12a4"))
        assertFalse(ShopSecurityVault.isPinValid(""))

        // Enabling PIN in Settings enables lock and verifies PIN
        ShopSecurityVault.setBackupPin(context, "4829")
        assertTrue(ShopSecurityVault.isPinConfigured(context))
        assertTrue(ShopSecurityVault.isPinLockEnabled(context))
        assertTrue(ShopSecurityVault.isAppLockEnabled(context))
        assertEquals("4829", ShopSecurityVault.getBackupPin(context))
        assertTrue(ShopSecurityVault.verifyPin(context, "4829"))
        assertFalse(ShopSecurityVault.verifyPin(context, "0000"))

        // Disabling PIN lock in Settings turns app lock back off when biometric is off
        ShopSecurityVault.setPinLockEnabled(context, false)
        assertFalse(ShopSecurityVault.isPinLockEnabled(context))
        assertFalse(ShopSecurityVault.isAppLockEnabled(context))

        // Clearing PIN removes saved PIN completely
        ShopSecurityVault.clearBackupPin(context)
        assertFalse(ShopSecurityVault.isPinConfigured(context))
        assertEquals("", ShopSecurityVault.getBackupPin(context))
    }
}
