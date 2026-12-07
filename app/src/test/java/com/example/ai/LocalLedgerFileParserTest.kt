package com.example.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.Deflater

class LocalLedgerFileParserTest {

    private val context: android.content.Context? = null

    @Test
    fun parsesFlateCompressedDigitalKhataPdf() {
        val pageStream = """
            BT
            /F1 12 Tf
            40 760 Td (Customer: Haji Akbar Kiryana 0300-1234567) Tj
            0 -24 Td (Date) Tj 90 0 Td (Details) Tj 170 0 Td (You Gave) Tj 80 0 Td (You Got) Tj 80 0 Td (Balance) Tj
            -420 -20 Td (01 Dec 2025) Tj 90 0 Td (Chini 50kg) Tj 170 0 Td (7,500) Tj 80 0 Td (0) Tj 80 0 Td (7,500) Tj
            -420 -20 Td (03 Dec 2025) Tj 90 0 Td (Cash Wasooli) Tj 170 0 Td (0) Tj 80 0 Td (3,000) Tj 80 0 Td (4,500) Tj
            -420 -20 Td (Total) Tj 260 0 Td (7,500) Tj 80 0 Td (3,000) Tj 80 0 Td (4,500) Tj
            ET
        """.trimIndent()

        val pdfBytes = buildSinglePagePdf(contentStream = pageStream, toUnicodeCmap = null)
        val outcome = LocalLedgerFileParser.parseBytes(
            context = context,
            fileName = "haji_akbar_khata.pdf",
            mimeType = "application/pdf",
            bytes = pdfBytes,
            hintKind = ImportedAccountKind.CUSTOMER
        )

        val result = outcome.result
        assertNotNull(result)
        result!!
        assertEquals("Haji Akbar Kiryana", result.detectedPartyName)
        assertEquals("0300-1234567", result.detectedPartyPhone)
        assertEquals(2, result.rows.size)

        val row1 = result.rows[0]
        assertEquals("2025-12-01", row1.dateIso)
        assertTrue(row1.isDebitOrPurchase)
        assertEquals(7500.0, row1.amount, 0.01)
        assertTrue(row1.note.contains("Chini"))

        val row2 = result.rows[1]
        assertEquals("2025-12-03", row2.dateIso)
        assertFalse(row2.isDebitOrPurchase)
        assertEquals(3000.0, row2.amount, 0.01)
    }

    @Test
    fun parsesPdfWithToUnicodeCmapAndRunningBalance() {
        // Map 16-bit glyph IDs: 0001 -> '0', 0002 -> '5', 0003 -> '-', 0004 -> '1', 0005 -> '2',
        // 0006 -> '2', 0007 -> '0', 0008 -> '5', 0009 -> ' ', 000A -> 'A', 000B -> 't', 000C -> 'a',
        // 000D -> '4', 000E -> '3'
        val cmap = """
            /CIDInit /ProcSet findresource begin
            12 dict begin
            begincmap
            /CMapType 2 def
            begincodespacerange
            <0000> <FFFF>
            endcodespacerange
            14 beginbfchar
            <0001> <0030>
            <0002> <0035>
            <0003> <002D>
            <0004> <0031>
            <0005> <0032>
            <0006> <0032>
            <0007> <0030>
            <0008> <0035>
            <0009> <0020>
            <000A> <0041>
            <000B> <0074>
            <000C> <0061>
            <000D> <0034>
            <000E> <0033>
            endbfchar
            endcmap
        """.trimIndent()

        // Row 1: "05-12-2025"  "Ata"  "500"  "500"
        // Row 2: "05-12-2025"  "Ata"  "200"  "300" (balance dropped from 500 to 300 => Credit!)
        val dateHex = "0001000200030004000500030006000700060008" // 05-12-2025
        val ataHex = "000A000B000B000C" // Atta
        val fiveHundred = "000200010001" // 500
        val twoHundred = "000500010001" // 200
        val threeHundred = "000E00010001" // 300

        val stream = """
            BT
            /F1 11 Tf
            40 700 Td <$dateHex> Tj 100 0 Td <$ataHex> Tj 120 0 Td <$fiveHundred> Tj 100 0 Td <$fiveHundred> Tj
            -320 -20 Td <$dateHex> Tj 100 0 Td <$ataHex> Tj 120 0 Td <$twoHundred> Tj 100 0 Td <$threeHundred> Tj
            ET
        """.trimIndent()

        val pdfBytes = buildSinglePagePdf(contentStream = stream, toUnicodeCmap = cmap)
        val outcome = LocalLedgerFileParser.parseBytes(
            context = context,
            fileName = "unicode_ledger.pdf",
            mimeType = "application/pdf",
            bytes = pdfBytes,
            hintKind = ImportedAccountKind.CUSTOMER
        )

        val result = outcome.result
        assertNotNull(result)
        assertEquals(2, result!!.rows.size)
        assertEquals(500.0, result.rows[0].amount, 0.01)
        assertTrue(result.rows[0].isDebitOrPurchase)
        assertEquals(200.0, result.rows[1].amount, 0.01)
        assertFalse(result.rows[1].isDebitOrPurchase)
    }

    @Test
    fun parsesCsvLedgerCleanly() {
        val csv = """
            Party: Al-Noor Traders 0321-7654321
            Date,Description,Purchased,Paid,Balance
            2025-12-01,Cooking Oil Carton,12000,0,12000
            2025-12-04,HBL Online Paid,0,5000,7000
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)

        val outcome = LocalLedgerFileParser.parseBytes(
            context = context,
            fileName = "wholesaler.csv",
            mimeType = "text/csv",
            bytes = csv,
            hintKind = ImportedAccountKind.WHOLESALER
        )

        val result = outcome.result
        assertNotNull(result)
        assertEquals("Al-Noor Traders", result!!.detectedPartyName)
        assertEquals("0321-7654321", result.detectedPartyPhone)
        assertEquals(2, result.rows.size)
        assertEquals(12000.0, result.rows[0].amount, 0.01)
        assertTrue(result.rows[0].isDebitOrPurchase)
        assertEquals(5000.0, result.rows[1].amount, 0.01)
        assertFalse(result.rows[1].isDebitOrPurchase)
    }

    @Test
    fun parsesSkiaYFlippedPdfWithBlankColumnsAndUrduDigits() {
        val stream = """
            1 0 0 -1 0 842 cm
            BT
            /F1 11 Tf
            1 0 0 -1 40 80 Tm (Customer: Bismillah Store 0311-9876543) Tj
            1 0 0 -1 40 120 Tm (Date) Tj
            1 0 0 -1 140 120 Tm (Details) Tj
            1 0 0 -1 280 120 Tm (You Gave) Tj
            1 0 0 -1 370 120 Tm (You Got) Tj
            1 0 0 -1 460 120 Tm (Balance) Tj
            1 0 0 -1 40 150 Tm [(01 Dec) -200 (2025)] TJ
            1 0 0 -1 140 150 Tm (Daal Chana) Tj
            1 0 0 -1 280 150 Tm (4,200) Tj
            1 0 0 -1 460 150 Tm (4,200) Tj
            1 0 0 -1 40 180 Tm (02 Dec 2025) Tj
            1 0 0 -1 370 180 Tm (1,500) Tj
            1 0 0 -1 460 180 Tm (2,700) Tj
            ET
        """.trimIndent()

        val pdfBytes = buildSinglePagePdf(contentStream = stream, toUnicodeCmap = null)
        val outcome = LocalLedgerFileParser.parseBytes(
            context = context,
            fileName = "skia_khata.pdf",
            mimeType = "application/pdf",
            bytes = pdfBytes,
            hintKind = ImportedAccountKind.CUSTOMER
        )

        val result = outcome.result
        assertNotNull(result)
        result!!
        assertEquals("Bismillah Store", result.detectedPartyName)
        assertEquals("0311-9876543", result.detectedPartyPhone)
        assertEquals(2, result.rows.size)

        assertEquals("2025-12-01", result.rows[0].dateIso)
        assertTrue(result.rows[0].isDebitOrPurchase)
        assertEquals(4200.0, result.rows[0].amount, 0.01)

        assertEquals("2025-12-02", result.rows[1].dateIso)
        assertFalse(result.rows[1].isDebitOrPurchase)
        assertEquals(1500.0, result.rows[1].amount, 0.01)
    }

    @Test
    fun imageOnlyPdfReturnsNullWithoutCrashing() {
        val stream = "q 300 0 0 400 0 0 cm /Im1 Do Q"
        val pdfBytes = buildSinglePagePdf(contentStream = stream, toUnicodeCmap = null)
        val outcome = LocalLedgerFileParser.parseBytes(
            context = context,
            fileName = "scan.pdf",
            mimeType = "application/pdf",
            bytes = pdfBytes,
            hintKind = ImportedAccountKind.CUSTOMER
        )
        assertNull(outcome.result)
    }

    private fun buildSinglePagePdf(contentStream: String, toUnicodeCmap: String?): ByteArray {
        val compressedContent = deflate(contentStream.toByteArray(StandardCharsets.ISO_8859_1))
        val out = ByteArrayOutputStream()
        fun writeStr(s: String) = out.write(s.toByteArray(StandardCharsets.ISO_8859_1))

        writeStr("%PDF-1.4\n")
        writeStr("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        writeStr("2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n")
        writeStr("3 0 obj\n<< /Type /Page /Parent 2 0 R /Resources << /Font << /F1 5 0 R >> >> /Contents 4 0 R >>\nendobj\n")
        writeStr("4 0 obj\n<< /Filter /FlateDecode /Length ${compressedContent.size} >>\nstream\n")
        out.write(compressedContent)
        writeStr("\nendstream\nendobj\n")
        if (toUnicodeCmap != null) {
            val compressedCmap = deflate(toUnicodeCmap.toByteArray(StandardCharsets.ISO_8859_1))
            writeStr("5 0 obj\n<< /Type /Font /Subtype /Type0 /ToUnicode 6 0 R >>\nendobj\n")
            writeStr("6 0 obj\n<< /Filter /FlateDecode /Length ${compressedCmap.size} >>\nstream\n")
            out.write(compressedCmap)
            writeStr("\nendstream\nendobj\n")
        } else {
            writeStr("5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n")
        }
        writeStr("%%EOF")
        return out.toByteArray()
    }

    private fun deflate(input: ByteArray): ByteArray {
        val deflater = Deflater()
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            out.write(buf, 0, count)
        }
        deflater.end()
        return out.toByteArray()
    }
}
