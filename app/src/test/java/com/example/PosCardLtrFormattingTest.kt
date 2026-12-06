package com.example

import com.example.data.OrderItem
import com.example.data.RationCardBill
import com.example.i18n.AppLanguage
import com.example.i18n.formatLtrCode
import com.example.i18n.stripBidiControls
import com.example.services.NfcRationCardReader
import com.example.services.ReceiptFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.Bidi

class PosCardLtrFormattingTest {

    @Test
    fun formatLtrCode_isIdempotentAndPreservesLeftToRightOrderUnderRtlBidi() {
        val pan = NfcRationCardReader.maskCardPan("6221000011111234")
        assertEquals("6221 **** **** 1234", pan)

        val isolated = formatLtrCode(pan)
        assertEquals("\u20666221 **** **** 1234\u2069", isolated)
        assertEquals(isolated, formatLtrCode(isolated))
        assertEquals(pan, stripBidiControls(isolated))

        // Verify with ICU/JVM Bidi in RTL paragraph that even inside Urdu text,
        // the isolated card number keeps every character strictly at an even (LTR) embedding level.
        val urduLine = "کارڈ نمبر: $isolated"
        val bidi = Bidi(urduLine, Bidi.DIRECTION_RIGHT_TO_LEFT)
        val firstDigitIdx = urduLine.indexOf("6221")
        val lastDigitIdx = urduLine.indexOf("1234") + 3
        val runCount = bidi.runCount
        var panRunLevel = -1
        for (i in 0 until runCount) {
            val start = bidi.getRunStart(i)
            val limit = bidi.getRunLimit(i)
            if (firstDigitIdx >= start && lastDigitIdx < limit) {
                panRunLevel = bidi.getRunLevel(i)
            }
        }
        assertTrue(
            "Card number should form a single LTR run (even level) inside RTL Urdu text",
            panRunLevel >= 0 && panRunLevel % 2 == 0
        )
    }

    @Test
    fun rationCardShareTextAndHtml_keepCardNumbersAndCnicsIsolatedLtrInUrdu() {
        val bill = RationCardBill(
            id = "bill_1",
            billNumber = "RC-2026-001",
            beneficiaryName = "احمد بلال",
            cardNumber = "6221 **** **** 1234",
            cnic = "34201-1234567-1",
            items = listOf(
                OrderItem(
                    productId = "flour",
                    nameUrdu = "آٹا",
                    nameEnglish = "Flour",
                    unit = "kg",
                    quantity = 10.0,
                    unitPrice = 100.0,
                    lineTotal = 1000.0
                )
            ),
            totalAmount = 1000.0,
            subsidyUsed = 1000.0
        )

        val shareText = ReceiptFormatter.buildRationCardShareText(bill, AppLanguage.URDU)
        assertTrue(shareText.contains("\u20666221 **** **** 1234\u2069"))
        assertTrue(shareText.contains("\u206634201-1234567-1\u2069"))
        assertTrue(shareText.contains("\u2066RC-2026-001\u2069"))

        val html = ReceiptFormatter.buildRationCardPrintableHtml(bill, AppLanguage.URDU)
        assertTrue(html.contains("<span dir=\"ltr\" style=\"unicode-bidi:isolate;\">6221 **** **** 1234</span>"))
        assertTrue(html.contains("<span dir=\"ltr\" style=\"unicode-bidi:isolate;\">34201-1234567-1</span>"))
        assertTrue(html.contains("<span dir=\"ltr\" style=\"unicode-bidi:isolate;\">RC-2026-001</span>"))
    }
}
