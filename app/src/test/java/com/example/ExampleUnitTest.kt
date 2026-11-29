package com.example

import com.example.services.NfcRationCardReader
import com.example.services.RaastEmvQrHelper
import com.example.services.ScannedCodeKind
import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun emvCardholderName_formatsSlashAndCaps() {
    assertEquals(
      "Muhammad Asif",
      NfcRationCardReader.formatEmvCardholderName("ASIF/MUHAMMAD   ".toByteArray())
    )
    assertEquals(
      "Fatima Bibi",
      NfcRationCardReader.formatEmvCardholderName("FATIMA BIBI".toByteArray())
    )
    assertEquals(
      "",
      NfcRationCardReader.formatEmvCardholderName(" / ".toByteArray())
    )
  }

  @Test
  fun rationQrParser_extractsHolderNameCnicAndCard() {
    val qrPayload = "NAME: Muhammad Asif | CNIC: 34201-1234567-1 | CARD: 6221261234567890"
    val parsed = RaastEmvQrHelper.parseScannedCode(qrPayload)
    assertEquals(ScannedCodeKind.RATION_OR_CNIC_CARD, parsed.kind)
    assertEquals("Muhammad Asif", parsed.holderName)
    assertEquals("34201-1234567-1", parsed.cnic)
    assertEquals("6221 **** **** 7890", parsed.accountOrIban)
  }
}
