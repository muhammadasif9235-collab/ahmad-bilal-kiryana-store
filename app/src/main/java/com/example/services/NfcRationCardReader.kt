package com.example.services

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.ToneGenerator
import android.nfc.NdefMessage
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.nfc.tech.MifareClassic
import android.nfc.tech.MifareUltralight
import android.nfc.tech.Ndef
import android.nfc.tech.NfcA
import android.nfc.tech.NfcB
import android.nfc.tech.NfcF
import android.nfc.tech.NfcV
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.math.BigInteger

enum class NfcHardwareStatus {
    READY,
    DISABLED,
    NOT_SUPPORTED
}

data class ScannedNfcCard(
    val uidHex: String,
    val uidDecimal: String = "",
    val techSummary: String,
    val ndefText: String = "",
    val suggestedCardNumber: String = "",
    val maskedPan: String = "",
    val cardholderName: String = "",
    val cnic: String = "",
    val scannedAtMs: Long = System.currentTimeMillis()
)

object NfcRationCardReader {

    private val SUPPORTED_TECH_LISTS: Array<Array<String>> = arrayOf(
        arrayOf(NfcA::class.java.name),
        arrayOf(NfcB::class.java.name),
        arrayOf(NfcF::class.java.name),
        arrayOf(NfcV::class.java.name),
        arrayOf(IsoDep::class.java.name),
        arrayOf(MifareClassic::class.java.name),
        arrayOf(MifareUltralight::class.java.name),
        arrayOf(Ndef::class.java.name)
    )

    private val KNOWN_EMV_AIDS: List<ByteArray> = listOf(
        hexToBytes("A000000333010101"), // UnionPay / PayPak Debit (BOP Ration Card)
        hexToBytes("A000000333010102"), // UnionPay Credit
        hexToBytes("A000000333010103"), // UnionPay Quasi-Credit
        hexToBytes("A0000000031010"),   // Visa Debit / Credit
        hexToBytes("A0000000041010")    // Mastercard
    )

    fun maskCardPan(rawDigits: String): String {
        val digits = rawDigits.filter { it.isDigit() }
        if (digits.length < 12) return ""
        val first4 = digits.take(4)
        val last4 = digits.takeLast(4)
        return "$first4 **** **** $last4"
    }

    fun checkHardwareStatus(context: Context): NfcHardwareStatus {
        return try {
            val adapter = NfcAdapter.getDefaultAdapter(context) ?: return NfcHardwareStatus.NOT_SUPPORTED
            if (adapter.isEnabled) NfcHardwareStatus.READY else NfcHardwareStatus.DISABLED
        } catch (_: Throwable) {
            NfcHardwareStatus.NOT_SUPPORTED
        }
    }

    fun enableNfcReading(
        activity: Activity,
        onCardScanned: (ScannedNfcCard) -> Unit
    ) {
        val adapter = try {
            NfcAdapter.getDefaultAdapter(activity)
        } catch (_: Throwable) {
            null
        } ?: return
        val enabled = try {
            adapter.isEnabled
        } catch (_: Throwable) {
            false
        }
        if (!enabled) return

        // Use ReaderMode as the primary exclusive NFC foreground mechanism (API 19+):
        // Avoid calling enableForegroundDispatch at the same time, which conflicts on MIUI/Samsung HALs
        // and lets external Wallet/Banking apps intercept contactless EMV smart cards.
        val readerFlags = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_NFC_V or
            NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS

        val extras = Bundle().apply {
            putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, 250)
        }

        val readerEnabled = try {
            adapter.enableReaderMode(
                activity,
                { tag ->
                    val card = extractCardFromTag(tag)
                    if (card != null) {
                        playScanFeedback(activity.applicationContext)
                        activity.runOnUiThread {
                            onCardScanned(card)
                        }
                    }
                },
                readerFlags,
                extras
            )
            true
        } catch (_: Throwable) {
            false
        }

        if (!readerEnabled) {
            try {
                val intent = Intent(activity, activity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val pendingIntent = PendingIntent.getActivity(activity, 0, intent, piFlags)
                val filters = arrayOf(
                    IntentFilter(NfcAdapter.ACTION_NDEF_DISCOVERED),
                    IntentFilter(NfcAdapter.ACTION_TECH_DISCOVERED),
                    IntentFilter(NfcAdapter.ACTION_TAG_DISCOVERED)
                )
                adapter.enableForegroundDispatch(activity, pendingIntent, filters, SUPPORTED_TECH_LISTS)
            } catch (_: Throwable) {
            }
        }
    }

    fun disableNfcReading(activity: Activity) {
        val adapter = try {
            NfcAdapter.getDefaultAdapter(activity)
        } catch (_: Throwable) {
            null
        } ?: return
        try {
            adapter.disableReaderMode(activity)
        } catch (_: Throwable) {
        }
        try {
            adapter.disableForegroundDispatch(activity)
        } catch (_: Throwable) {
        }
    }

    fun extractCardFromIntent(context: Context, intent: Intent?): ScannedNfcCard? {
        if (intent == null) return null
        val action = intent.action ?: return null
        if (action != NfcAdapter.ACTION_TAG_DISCOVERED &&
            action != NfcAdapter.ACTION_TECH_DISCOVERED &&
            action != NfcAdapter.ACTION_NDEF_DISCOVERED
        ) {
            return null
        }

        val tag: Tag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
        } ?: return null

        val intentNdefText = extractNdefTextFromIntent(intent)
        val card = extractCardFromTag(tag, preReadNdefText = intentNdefText) ?: return null
        playScanFeedback(context.applicationContext)
        return card
    }

    fun extractCardFromTag(tag: Tag, preReadNdefText: String = ""): ScannedNfcCard? {
        val idBytes = tag.id ?: return null
        val uidHex = idBytes.joinToString(":") { byte -> "%02X".format(byte) }
        if (uidHex.isBlank()) return null

        val compactUid = idBytes.joinToString("") { byte -> "%02X".format(byte) }
        val uidDecimal = try {
            BigInteger(1, idBytes).toString()
        } catch (_: Exception) {
            ""
        }

        val techList = tag.techList?.map { it.substringAfterLast('.') } ?: emptyList()
        val techSummary = techList.take(4).joinToString(" • ").ifBlank { "NFC Smart Card" }

        var ndefText = preReadNdefText.trim()
        if (ndefText.isBlank()) {
            ndefText = readNdefTextFromTag(tag)
        }

        // Read actual 16-digit EMV Card Number (PAN) and Cardholder Name (Tag 5F20/9F0B) from BOP / PayPak / Visa / MC chip
        var maskedPan = ""
        var emvCardholderName = ""
        if (techList.any { it.equals("IsoDep", ignoreCase = true) }) {
            val emvDetails = readEmvCardDetails(tag)
            if (emvDetails.pan.isNotBlank()) {
                maskedPan = maskCardPan(emvDetails.pan)
            }
            emvCardholderName = emvDetails.cardholderName
        }

        val ndefMeta = extractMetadataFromText(ndefText)
        if (maskedPan.isBlank() && ndefText.count { it.isDigit() } >= 12) {
            maskedPan = maskCardPan(ndefText)
        }

        val resolvedName = emvCardholderName.ifBlank { ndefMeta.holderName }
        val resolvedCnic = ndefMeta.cnic

        val suggestedCardNo = when {
            maskedPan.isNotBlank() -> maskedPan
            ndefMeta.cardNumber.isNotBlank() -> ndefMeta.cardNumber
            ndefText.isNotBlank() -> ndefText.take(60)
            else -> "BOP-$compactUid"
        }

        return ScannedNfcCard(
            uidHex = uidHex,
            uidDecimal = uidDecimal,
            techSummary = techSummary,
            ndefText = ndefText,
            suggestedCardNumber = suggestedCardNo,
            maskedPan = maskedPan,
            cardholderName = resolvedName,
            cnic = resolvedCnic,
            scannedAtMs = System.currentTimeMillis()
        )
    }
        private fun extractNdefTextFromIntent(intent: Intent): String {
        return try {
            val rawMsgs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
            }
            val firstMsg = rawMsgs?.firstOrNull() as? NdefMessage ?: return ""
            decodeNdefMessage(firstMsg)
        } catch (_: Exception) {
            ""
        }
    }

    private fun readNdefTextFromTag(tag: Tag): String {
        val ndef = Ndef.get(tag) ?: return ""
        return try {
            val cached = ndef.cachedNdefMessage
            if (cached != null) {
                decodeNdefMessage(cached)
            } else {
                ndef.connect()
                val msg = ndef.ndefMessage
                ndef.close()
                if (msg != null) decodeNdefMessage(msg) else ""
            }
        } catch (_: Exception) {
            try {
                ndef.close()
            } catch (_: Exception) {
            }
            ""
        }
    }

    private data class EmvCardDetails(
        val pan: String = "",
        val cardholderName: String = ""
    )

    private data class TextCardMetadata(
        val holderName: String = "",
        val cnic: String = "",
        val cardNumber: String = ""
    )

    /**
     * Safely reads the EMV Application PAN (Tag 5A / 57) AND Cardholder Name (Tag 5F20 / 9F0B)
     * from contactless smart cards (Bank of Punjab / PayPak / UnionPay / Visa / MC).
     */
    private fun readEmvCardDetails(tag: Tag): EmvCardDetails {
        val isoDep = IsoDep.get(tag) ?: return EmvCardDetails()
        return try {
            isoDep.timeout = 1200
            isoDep.connect()

            val candidateAids = mutableListOf<ByteArray>()

            // 1. Query PPSE (2PAY.SYS.DDF01) to discover the card's actual AID
            val ppseCmd = hexToBytes("00A404000E325041592E5359532E444446303100")
            val ppseResp = transceiveSafe(isoDep, ppseCmd)
            if (isSuccessSw(ppseResp)) {
                extractAllTlvValues(ppseResp, 0x4F).forEach { aid ->
                    if (aid.size in 5..16) candidateAids.add(aid)
                }
            }

            // 2. Append standard BOP / PayPak / UnionPay / Visa / MC AIDs as fallback
            KNOWN_EMV_AIDS.forEach { known ->
                if (candidateAids.none { it.contentEquals(known) }) {
                    candidateAids.add(known)
                }
            }

            var foundPan = ""
            var foundName = ""

            // 3. Select each AID and read AFL + SFI records for Tag 5A/57 (PAN) and Tag 5F20/9F0B (Cardholder Name)
            for (aid in candidateAids) {
                if (!isoDep.isConnected) break
                val selectCmd = byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, aid.size.toByte()) +
                    aid + byteArrayOf(0x00)
                val selectResp = transceiveSafe(isoDep, selectCmd)
                if (!isoDep.isConnected) break
                if (!isSuccessSw(selectResp)) continue

                if (foundPan.isBlank()) foundPan = findPanInResponse(selectResp).orEmpty()
                if (foundName.isBlank()) foundName = findCardholderNameInResponse(selectResp).orEmpty()
                if (foundPan.isNotBlank() && foundName.isNotBlank()) break

                // Build GPO command (honoring PDOL Tag 9F38 if requested, with empty PDOL fallback)
                val gpoCmd = buildGpoCommand(selectResp)
                var gpoResp = transceiveSafe(isoDep, gpoCmd)
                if (!isoDep.isConnected) break
                if (!isSuccessSw(gpoResp) && !gpoCmd.contentEquals(hexToBytes("80A8000002830000"))) {
                    gpoResp = transceiveSafe(isoDep, hexToBytes("80A8000002830000"))
                    if (!isoDep.isConnected) break
                }

                val aflTargets = mutableListOf<Pair<Int, Int>>()
                if (isSuccessSw(gpoResp)) {
                    if (foundPan.isBlank()) foundPan = findPanInResponse(gpoResp).orEmpty()
                    if (foundName.isBlank()) foundName = findCardholderNameInResponse(gpoResp).orEmpty()
                    aflTargets.addAll(parseAflTargets(gpoResp))
                }

                // Read AFL records first (exact SFI & record numbers reported by the card)
                for ((sfi, rec) in aflTargets) {
                    if (!isoDep.isConnected || (foundPan.isNotBlank() && foundName.isNotBlank())) break
                    val p2 = ((sfi shl 3) or 0x04).toByte()
                    val readCmd = byteArrayOf(0x00, 0xB2.toByte(), rec.toByte(), p2, 0x00)
                    val recResp = transceiveSafe(isoDep, readCmd)
                    if (!isoDep.isConnected) break
                    if (isSuccessSw(recResp)) {
                        if (foundPan.isBlank()) foundPan = findPanInResponse(recResp).orEmpty()
                        if (foundName.isBlank()) foundName = findCardholderNameInResponse(recResp).orEmpty()
                    }
                }

                // Fallback: Only probe common SFI 1..3 records if PAN is still missing or card returned no AFL
                if (isoDep.isConnected && (foundPan.isBlank() || (aflTargets.isEmpty() && foundName.isBlank()))) {
                    outer@ for (sfi in 1..3) {
                        val p2 = ((sfi shl 3) or 0x04).toByte()
                        for (rec in 1..4) {
                            if (!isoDep.isConnected) break@outer
                            if (aflTargets.any { it.first == sfi && it.second == rec }) continue
                            val readCmd = byteArrayOf(0x00, 0xB2.toByte(), rec.toByte(), p2, 0x00)
                            val recResp = transceiveSafe(isoDep, readCmd)
                            if (!isoDep.isConnected) break@outer
                            if (isSuccessSw(recResp)) {
                                if (foundPan.isBlank()) foundPan = findPanInResponse(recResp).orEmpty()
                                if (foundName.isBlank()) foundName = findCardholderNameInResponse(recResp).orEmpty()
                                if (foundPan.isNotBlank() && foundName.isNotBlank()) break@outer
                            }
                        }
                    }
                }

                if (foundPan.isNotBlank()) break
            }

            runCatching { isoDep.close() }
            EmvCardDetails(pan = foundPan, cardholderName = foundName)
        } catch (_: Exception) {
            runCatching { isoDep.close() }
            EmvCardDetails()
        }
    }

    private fun buildGpoCommand(selectResp: ByteArray): ByteArray {
        val defaultGpo = hexToBytes("80A8000002830000")
        if (selectResp.size <= 2) return defaultGpo
        val payload = selectResp.copyOfRange(0, selectResp.size - 2)
        val pdolBytes = extractAllTlvValues(payload, 0x9F38).firstOrNull() ?: return defaultGpo
        if (pdolBytes.isEmpty()) return defaultGpo

        var totalPdolDataLen = 0
        var idx = 0
        while (idx < pdolBytes.size) {
            val first = pdolBytes[idx].toInt() and 0xFF
            idx++
            if ((first and 0x1F) == 0x1F && idx < pdolBytes.size) {
                idx++
            }
            if (idx >= pdolBytes.size) break
            val reqLen = pdolBytes[idx].toInt() and 0xFF
            idx++
            if (reqLen in 1..64) totalPdolDataLen += reqLen
        }
        if (totalPdolDataLen <= 0 || totalPdolDataLen > 128) return defaultGpo

        val pdolData = ByteArray(totalPdolDataLen)
        val lc = 2 + totalPdolDataLen
        return byteArrayOf(
            0x80.toByte(),
            0xA8.toByte(),
            0x00,
            0x00,
            lc.toByte(),
            0x83.toByte(),
            totalPdolDataLen.toByte()
        ) + pdolData + byteArrayOf(0x00)
    }

    private fun parseAflTargets(gpoResp: ByteArray): List<Pair<Int, Int>> {
        if (gpoResp.size <= 2) return emptyList()
        val payload = gpoResp.copyOfRange(0, gpoResp.size - 2)
        val aflList = mutableListOf<ByteArray>()
        aflList.addAll(extractAllTlvValues(payload, 0x94))
        // Format 1 GPO response (Tag 0x80): 2-byte AIP followed by AFL bytes
        if (aflList.isEmpty()) {
            extractAllTlvValues(payload, 0x80).firstOrNull()?.let { f1 ->
                if (f1.size >= 6) {
                    aflList.add(f1.copyOfRange(2, f1.size))
                }
            }
        }
        val targets = mutableListOf<Pair<Int, Int>>()
        for (afl in aflList) {
            var i = 0
            while (i + 3 < afl.size) {
                val sfi = (afl[i].toInt() and 0xFF) ushr 3
                val firstRec = afl[i + 1].toInt() and 0xFF
                val lastRec = afl[i + 2].toInt() and 0xFF
                if (sfi in 1..30 && firstRec >= 1 && lastRec >= firstRec && lastRec <= 20) {
                    for (rec in firstRec..lastRec) {
                        targets.add(sfi to rec)
                    }
                }
                i += 4
            }
        }
        return targets
    }

    private fun transceiveSafe(isoDep: IsoDep, command: ByteArray): ByteArray {
        return try {
            isoDep.transceive(command)
        } catch (_: Exception) {
            ByteArray(0)
        }
    }

    private fun isSuccessSw(resp: ByteArray): Boolean {
        if (resp.size < 2) return false
        val sw1 = resp[resp.size - 2].toInt() and 0xFF
        val sw2 = resp[resp.size - 1].toInt() and 0xFF
        return sw1 == 0x90 && sw2 == 0x00
    }

    private fun findPanInResponse(resp: ByteArray): String? {
        if (resp.size <= 2) return null
        val payload = resp.copyOfRange(0, resp.size - 2)

        // Tag 5A: Application Primary Account Number (BCD)
        extractAllTlvValues(payload, 0x5A).firstOrNull()?.let { panBytes ->
            val pan = bcdToDigits(panBytes)
            if (pan.length in 13..19 && luhnCheck(pan)) return pan
        }

        // Tag 57: Track 2 Equivalent Data (PAN followed by 'D')
        extractAllTlvValues(payload, 0x57).firstOrNull()?.let { track2Bytes ->
            val hex = track2Bytes.joinToString("") { "%02X".format(it) }
            val pan = hex.substringBefore('D').filter { it.isDigit() }
            if (pan.length in 13..19 && luhnCheck(pan)) return pan
        }

        return null
    }

    private fun findCardholderNameInResponse(resp: ByteArray): String? {
        if (resp.size <= 2) return null
        val payload = resp.copyOfRange(0, resp.size - 2)

        val extended = extractAllTlvValues(payload, 0x9F0B).firstOrNull()
            ?.let(::formatEmvCardholderName)
        if (!extended.isNullOrBlank()) return extended

        val primary = extractAllTlvValues(payload, 0x5F20).firstOrNull()
            ?.let(::formatEmvCardholderName)
        if (!primary.isNullOrBlank()) return primary

        return null
    }

    internal fun formatEmvCardholderName(rawBytes: ByteArray): String {
        val raw = String(rawBytes, Charsets.UTF_8)
            .replace(Regex("[^\\p{L} .'-/]"), " ")
            .trim()
        return normalizeExtractedHolderName(raw)
    }

    internal fun normalizeExtractedHolderName(rawInput: String): String {
        val cleaned = rawInput
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('/', '-', '.', ',')
        if (cleaned.isBlank()) return ""

        val upperCheck = cleaned.uppercase(java.util.Locale.US)
        val ignoredPlaceholders = setOf(
            "CARDHOLDER", "CARD HOLDER", "VALUED CUSTOMER", "PREFERRED CUSTOMER",
            "CUSTOMER", "RASHAN", "RATION CARD", "BOP", "PAYPAK", "VISA", "MASTERCARD", "N/A", "NONE"
        )
        if (upperCheck in ignoredPlaceholders) return ""

        val reordered = if (cleaned.contains("/")) {
            val parts = cleaned.split("/").map { it.trim() }.filter { it.isNotBlank() }
            when (parts.size) {
                0 -> ""
                1 -> parts[0]
                2 -> "${parts[1]} ${parts[0]}"
                else -> parts.joinToString(" ")
            }
        } else {
            cleaned
        }

        val lettersCount = reordered.count { it.isLetter() }
        if (lettersCount < 2) return ""

        // Convert ALL-CAPS ASCII chip names into clean Title Case while preserving Urdu script untouched
        val hasAsciiLetters = reordered.any { it in 'A'..'Z' || it in 'a'..'z' }
        val isAllUpperAscii = hasAsciiLetters && reordered.none { it in 'a'..'z' }
        return if (isAllUpperAscii) {
            reordered.split(" ")
                .filter { it.isNotBlank() }
                .joinToString(" ") { word ->
                    word.lowercase(java.util.Locale.US).replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(java.util.Locale.US) else ch.toString()
                    }
                }
        } else {
            reordered
        }
    }

    private fun extractMetadataFromText(text: String): TextCardMetadata {
        if (text.isBlank()) return TextCardMetadata()

        val cnicRegex = Regex("\\b\\d{5}-?\\d{7}-?\\d\\b")
        val cnic = cnicRegex.find(text)?.value.orEmpty()

        val textWithoutCnic = if (cnic.isNotBlank()) text.replace(cnic, " ") else text
        val rawPan = Regex("(?:\\d[ -]?){12,19}")
            .findAll(textWithoutCnic)
            .map { it.value.filter { ch -> ch.isDigit() } }
            .firstOrNull { it.length in 12..19 }
            .orEmpty()
        val masked = if (rawPan.length >= 12) maskCardPan(rawPan) else ""

        // 1. JSON format: {"name": "...", "beneficiaryName": "..."}
        val jsonName = Regex("\"(?:name|beneficiaryName|holderName|fullName|cardHolder|customerName)\"\\s*:\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        if (jsonName.isNotBlank()) {
            val formatted = normalizeExtractedHolderName(jsonName)
            if (formatted.isNotBlank()) return TextCardMetadata(formatted, cnic, masked)
        }

        // 2. Key-Value / vCard format: NAME: ..., Holder: ..., FN: ..., نام: ...
        val kvName = Regex("(?:^|[|\\n;,&])\\s*(?:name|beneficiary|holder|full_?name|cardholder|fn|نام)\\s*[:=]\\s*([^|\\n;&]+)", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        if (kvName.isNotBlank()) {
            val formatted = normalizeExtractedHolderName(kvName)
            if (formatted.isNotBlank()) return TextCardMetadata(formatted, cnic, masked)
        }

        // 3. Delimited lines/segments (e.g., "MUHAMMAD ASIF | 34201-1234567-1 | 6221...")
        val segments = text.split('\n', '|', ';', ',').map { it.trim() }
        for (seg in segments) {
            if (seg.isBlank()) continue
            if (seg.contains("http", ignoreCase = true) || seg.startsWith("PK", ignoreCase = true)) continue
            if (seg.count { it.isDigit() } > 2) continue
            val candidate = normalizeExtractedHolderName(seg)
            if (candidate.length >= 3) {
                return TextCardMetadata(candidate, cnic, masked)
            }
        }

        return TextCardMetadata("", cnic, masked)
    }

    private fun extractAllTlvValues(data: ByteArray, targetTag: Int): List<ByteArray> {
        val results = mutableListOf<ByteArray>()
        var i = 0
        while (i < data.size) {
            val firstByte = data[i].toInt() and 0xFF
            if (firstByte == 0x00 || firstByte == 0xFF) {
                i++
                continue
            }
            var tag = firstByte
            i++
            if ((firstByte and 0x1F) == 0x1F && i < data.size) {
                tag = (tag shl 8) or (data[i].toInt() and 0xFF)
                i++
            }
            if (i >= data.size) break

            var len = data[i].toInt() and 0xFF
            i++
            if ((len and 0x80) != 0) {
                val numLenBytes = len and 0x7F
                if (numLenBytes == 0 || i + numLenBytes > data.size) break
                len = 0
                for (b in 0 until numLenBytes) {
                    len = (len shl 8) or (data[i].toInt() and 0xFF)
                    i++
                }
            }
                        if (len < 0 || i + len > data.size) break

            val value = data.copyOfRange(i, i + len)
            if (tag == targetTag) {
                results.add(value)
            }
            if ((firstByte and 0x20) != 0) {
                results.addAll(extractAllTlvValues(value, targetTag))
            }
            i += len
        }
        return results
    }

    private fun bcdToDigits(bytes: ByteArray): String {
        val sb = StringBuilder()
        for (b in bytes) {
            val hi = (b.toInt() ushr 4) and 0x0F
            val lo = b.toInt() and 0x0F
            if (hi in 0..9) sb.append(hi)
            if (lo in 0..9) sb.append(lo)
        }
        return sb.toString()
    }

    private fun luhnCheck(digits: String): Boolean {
        var sum = 0
        var alternate = false
        for (idx in digits.length - 1 downTo 0) {
            var n = digits[idx] - '0'
            if (alternate) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            alternate = !alternate
        }
        return sum % 10 == 0
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.filter { !it.isWhitespace() }
        return ByteArray(clean.length / 2) { idx ->
            clean.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
        }
    }

    private fun decodeNdefMessage(message: NdefMessage): String {
        for (record in message.records) {
            val payload = record.payload ?: continue
            if (payload.isEmpty()) continue
            if (payload.size > 3 && record.tnf == android.nfc.NdefRecord.TNF_WELL_KNOWN &&
                record.type.contentEquals(android.nfc.NdefRecord.RTD_TEXT)
            ) {
                val status = payload[0].toInt()
                val langLen = status and 0x3F
                val charset = if ((status and 0x80) == 0) Charsets.UTF_8 else Charsets.UTF_16
                if (1 + langLen < payload.size) {
                    return String(payload, 1 + langLen, payload.size - 1 - langLen, charset).trim()
                }
            }
            val plain = String(payload, Charsets.UTF_8)
                .filter { it.code in 32..126 || it.isLetterOrDigit() }
                .trim()
            if (plain.length >= 4) return plain
        }
        return ""
    }

    fun playScanFeedback(context: Context) {
        try {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(110L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(110L)
                }
            }
        } catch (_: Exception) {
        }

        try {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
            tone.startTone(ToneGenerator.TONE_PROP_ACK, 150)
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                {
                    try {
                        tone.release()
                    } catch (_: Throwable) {
                    }
                },
                250L
            )
        } catch (_: Exception) {
        }
    }
}

