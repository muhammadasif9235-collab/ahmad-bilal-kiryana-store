package com.example

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.services.NfcHardwareStatus
import com.example.services.NfcRationCardReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NfcRationCardReaderTest {

    @Test
    fun checkHardwareStatusAndLifecycleHooks_runSafelyWithoutHardware() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val status = NfcRationCardReader.checkHardwareStatus(context)
        assertTrue(
            status == NfcHardwareStatus.NOT_SUPPORTED ||
                status == NfcHardwareStatus.DISABLED ||
                status == NfcHardwareStatus.READY
        )

        val controller = Robolectric.buildActivity(Activity::class.java).create().start().resume()
        val activity = controller.get()
        NfcRationCardReader.enableNfcReading(activity) {}
        NfcRationCardReader.disableNfcReading(activity)
        controller.pause().stop().destroy()
    }

    @Test
    fun extractCardFromIntent_returnsNullSafelyForNonNfcOrEmptyIntents() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertNull(NfcRationCardReader.extractCardFromIntent(context, null))
        assertNull(NfcRationCardReader.extractCardFromIntent(context, Intent(Intent.ACTION_MAIN)))
        assertNull(
            NfcRationCardReader.extractCardFromIntent(
                context,
                Intent(android.nfc.NfcAdapter.ACTION_TAG_DISCOVERED)
            )
        )
    }

    @Test
    fun maskCardPanAndNormalizeHolderName_handleEmvCardMetadataCleanly() {
        assertEquals("6221 **** **** 9876", NfcRationCardReader.maskCardPan("6221-0000-1111-9876"))
        assertEquals("", NfcRationCardReader.maskCardPan("1234567890"))

        assertEquals(
            "Muhammad Asif",
            NfcRationCardReader.normalizeExtractedHolderName("ASIF/MUHAMMAD")
        )
        assertEquals(
            "احمد بلال",
            NfcRationCardReader.normalizeExtractedHolderName("  احمد بلال  ")
        )
        assertEquals("", NfcRationCardReader.normalizeExtractedHolderName("CARDHOLDER"))
        assertEquals("", NfcRationCardReader.normalizeExtractedHolderName("VALUED CUSTOMER"))
        assertEquals(
            "Tariq Mehmood",
            NfcRationCardReader.formatEmvCardholderName("MEHMOOD/TARIQ   ".toByteArray(Charsets.UTF_8))
        )
    }
}
