package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class ImportedAccountKind {
    CUSTOMER,
    WHOLESALER
}

data class ImportedLedgerRow(
    val id: String = UUID.randomUUID().toString(),
    val selected: Boolean = true,
    val dateIso: String,
    val timeStr: String,
    val timestampMs: Long,
    val partyName: String,
    val isDebitOrPurchase: Boolean,
    val amount: Double,
    val invoiceOrRef: String,
    val note: String
)

data class ParsedLedgerResult(
    val fileName: String,
    val detectedPartyName: String,
    val detectedPartyPhone: String,
    val suggestedKind: ImportedAccountKind,
    val summaryNote: String,
    val rows: List<ImportedLedgerRow>
)

sealed interface LedgerImportUiState {
    data object Idle : LedgerImportUiState
    data class Parsing(val fileName: String) : LedgerImportUiState
    data class Ready(val result: ParsedLedgerResult) : LedgerImportUiState
    data class Error(val message: String) : LedgerImportUiState
}

object LedgerDocumentParser {

    private const val TAG = "LedgerDocumentParser"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L
    private const val MAX_INLINE_BYTES = 18 * 1024 * 1024 // 18 MB safety cap (< 20MB limit)
    private const val MAX_TEXT_CHARS = 45_000

    @Volatile
    private var appCheckAttestationBlocked = false

    private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
        "unavailable",
        "overloaded",
        "high demand",
        "resource exhausted",
        "resource_exhausted",
        "quota",
        "rate limit",
        "too many requests",
        "deadline exceeded"
    )

    private val ledgerSchema = Schema.obj(
        properties = mapOf(
            "detectedPartyName" to Schema.string(
                description = "Primary customer, wholesaler, or account name at document header, or empty string if multi-party or unknown"
            ),
            "detectedPartyPhone" to Schema.string(
                description = "Phone number if found at document header, else empty string"
            ),
            "suggestedKind" to Schema.enumeration(
                values = listOf("CUSTOMER", "WHOLESALER"),
                description = "CUSTOMER for customer udhar/credit accounts; WHOLESALER for supplier/vendor stock purchase accounts"
            ),
            "summaryNote" to Schema.string(
                description = "Short 1-sentence summary of the extracted ledger"
            ),
            "entries" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "date" to Schema.string(description = "Transaction date normalized strictly to YYYY-MM-DD"),
                        "time" to Schema.string(description = "24-hour time HH:mm if visible, else empty string"),
                        "partyName" to Schema.string(description = "Party/customer/wholesaler name on this row if multi-party table, else empty string"),
                        "direction" to Schema.enumeration(
                            values = listOf("OUT_DEBIT_OR_PURCHASE", "IN_CREDIT_OR_PAID"),
                            description = "OUT_DEBIT_OR_PURCHASE if customer took udhar/goods ('Diye'/'You Gave'/'Debit') OR wholesaler stock bill was added; IN_CREDIT_OR_PAID if customer paid/returned money ('Liye'/'You Got'/'Credit') OR cash/payment was paid to wholesaler"
                        ),
                        "amount" to Schema.double(description = "Positive numeric transaction amount in PKR"),
                        "invoiceOrRef" to Schema.string(description = "Invoice, bill, or reference ID if shown, else empty string"),
                        "note" to Schema.string(description = "Item details, description, or note in original Urdu/English")
                    ),
                    optionalProperties = listOf("time", "partyName", "invoiceOrRef", "note")
                ),
                description = "Chronological list of all transaction rows; exclude page headers and grand-total footer summary rows"
            )
        ),
        optionalProperties = listOf("detectedPartyName", "detectedPartyPhone", "summaryNote")
    )

    private val systemPrompt = content {
        text(
            """
            You are an expert Pakistani Kiryana shop & accounting ledger extractor.
            You read exported ledger PDFs, CSV tables, text files, and photos from apps like DigiKhata, Udhaar Book, EasyKhata, KhataBook, Vyapar, or bank/wholesaler statements (in Urdu, Roman Urdu, or English).
            Extract EVERY valid date-wise transaction row faithfully into the required JSON schema.
            Rules:
            - Normalize dates strictly to YYYY-MM-DD. If the year is omitted, infer ${Calendar.getInstance().get(Calendar.YEAR)}.
            - Classify direction carefully:
              * OUT_DEBIT_OR_PURCHASE: Customer Udhar Given / You Gave / Diye / Debit / مال دیا / ادھار دیا / Supplier Stock Bill Purchased / مال خریدا.
              * IN_CREDIT_OR_PAID: Cash Received / You Got / Liye / Wapasi / Credit / رقم وصولی / جمع / Payment Paid to Supplier / رقم ادا کی.
            - Ignore column headers, page numbers, and total/summary footer rows (like "Total Gave", "Net Balance").
            - Keep amount strictly positive (> 0).
            - Preserve Urdu/English item notes cleanly.
            """.trimIndent()
        )
    }

    private fun buildGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = ledgerSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildGenerationConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildGenerationConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase(Locale.ROOT)
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun parseUri(
        context: Context,
        uri: Uri,
        hintKind: ImportedAccountKind
    ): ParsedLedgerResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val fileName = resolveFileName(context, uri)
        val mimeType = (resolver.getType(uri) ?: "").lowercase(Locale.ROOT)
        val lowerName = fileName.lowercase(Locale.ROOT)

        val isPdf = mimeType == "application/pdf" || lowerName.endsWith(".pdf")
        val isImage = mimeType.startsWith("image/") ||
            lowerName.endsWith(".png") || lowerName.endsWith(".jpg") ||
            lowerName.endsWith(".jpeg") || lowerName.endsWith(".webp")

        val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("فائل کھولی نہ جا سکی (Could not open file)")
        if (rawBytes.isEmpty()) {
            throw IllegalStateException("منتخب فائل خالی ہے (Selected file is empty)")
        }
        if (isPdf && rawBytes.size > MAX_INLINE_BYTES) {
            throw IllegalStateException("PDF فائل 18MB سے بڑی ہے، براہِ کرم چھوٹی فائل منتخب کریں")
        }

        val promptHeader = """
            Analyze this uploaded ledger file ("$fileName").
            User opened this import from the ${if (hintKind == ImportedAccountKind.WHOLESALER) "Wholesaler Payable Khata" else "Customer Receivable Khata"} tab.
            Extract all date-wise transactions cleanly in JSON format.
        """.trimIndent()

        // Fast-path local parsing if App Check attestation already returned 403 on this non-Play build
        if (appCheckAttestationBlocked && !isImage) {
            return@withContext parseLocallyOrThrowFriendly(
                context = context,
                fileName = fileName,
                mimeType = mimeType,
                bytes = rawBytes,
                hintKind = hintKind
            )
        }

        val aiContent = when {
            isPdf -> content {
                inlineData(rawBytes, "application/pdf")
                text(promptHeader)
            }

            isImage -> {
                val bitmap = decodeScaledBitmap(rawBytes, maxDimension = 1600)
                    ?: throw IllegalStateException("تصویر پڑھی نہ جا سکی (Invalid image format)")
                content {
                    image(bitmap)
                    text(promptHeader)
                }
            }

            else -> {
                val textBody = rawBytes.toString(Charsets.UTF_8)
                if (textBody.isBlank()) throw IllegalStateException("فائل میں کوئی تحریر موجود نہیں ہے")
                val safeText = textBody.take(MAX_TEXT_CHARS)
                content {
                    text("$promptHeader\n\n--- FILE CONTENT ---\n$safeText")
                }
            }
        }

        try {
            ensureValidAppCheckToken(forceRefresh = false)

            val jsonString = try {
                streamLedgerJson(aiContent)
            } catch (e: Exception) {
                if (isAppCheckFailure(e)) {
                    Log.w(TAG, "AI call rejected App Check token; forcing token refresh and retrying once", e)
                    ensureValidAppCheckToken(forceRefresh = true)
                    streamLedgerJson(aiContent)
                } else {
                    throw e
                }
            }

            if (jsonString.isBlank()) {
                throw IllegalStateException("AI ماڈل سے کوئی جواب موصول نہیں ہوا (Empty response)")
            }

            val parsed = parseJsonResult(fileName = fileName, jsonString = jsonString, hintKind = hintKind)
            if (parsed.rows.isNotEmpty() || isImage) {
                return@withContext parsed
            }
            // If cloud returned 0 rows for a PDF/CSV, also check local parser
            val localBackup = runCatching {
                LocalLedgerFileParser.parseBytes(context, fileName, mimeType, rawBytes, hintKind).result
            }.getOrNull()
            localBackup ?: parsed
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Cloud parsing timed out; attempting local fallback", e)
            if (!isImage) {
                return@withContext parseLocallyOrThrowFriendly(
                    context = context,
                    fileName = fileName,
                    mimeType = mimeType,
                    bytes = rawBytes,
                    hintKind = hintKind
                )
            }
            throw IllegalStateException("فائل پڑھنے میں وقت زیادہ لگ گیا۔ براہِ کرم انٹرنیٹ چیک کر کے دوبارہ کوشش کریں یا PDF/CSV فائل منتخب کریں۔")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isAppCheckFailure(e)) {
                appCheckAttestationBlocked = true
                Log.w(TAG, "App Check attestation failed on this build; using on-device parser fallback", e)
                if (isImage) {
                    throw IllegalStateException(
                        "تصویر سے خودکار اندراج کے لیے پلے اسٹور والی تصدیق درکار ہے۔ اس فون پر براہِ کرم کھاتہ ایپ کی PDF یا CSV فائل منتخب کریں۔"
                    )
                }
                return@withContext parseLocallyOrThrowFriendly(
                    context = context,
                    fileName = fileName,
                    mimeType = mimeType,
                    bytes = rawBytes,
                    hintKind = hintKind
                )
            }

            // On any cloud/network/offline failure for PDF/CSV/TXT, always recover or fail with clean Urdu guidance
            if (!isImage) {
                Log.w(TAG, "Cloud parsing failed (${e.javaClass.simpleName}); falling back to on-device parser", e)
                return@withContext parseLocallyOrThrowFriendly(
                    context = context,
                    fileName = fileName,
                    mimeType = mimeType,
                    bytes = rawBytes,
                    hintKind = hintKind
                )
            }
            throw IllegalStateException(
                "تصویر پڑھنے میں عارضی مسئلہ پیش آیا۔ براہِ کرم انٹرنیٹ چیک کریں یا کھاتہ ایپ کی PDF / CSV فائل منتخب کریں۔"
            )
        }
    }

    private fun parseJsonResult(
        fileName: String,
        jsonString: String,
        hintKind: ImportedAccountKind
    ): ParsedLedgerResult {
        val root = JSONObject(jsonString)
        val detectedPartyName = root.optString("detectedPartyName", "").trim()
        val detectedPartyPhone = root.optString("detectedPartyPhone", "").trim()
        val suggestedRaw = root.optString("suggestedKind", hintKind.name).trim().uppercase(Locale.ROOT)
        val suggestedKind = if (suggestedRaw == ImportedAccountKind.WHOLESALER.name) {
            ImportedAccountKind.WHOLESALER
        } else {
            ImportedAccountKind.CUSTOMER
        }
        val summaryNote = root.optString("summaryNote", "").trim()

        val entriesArray = root.optJSONArray("entries")
        val rows = buildList {
            if (entriesArray != null) {
                for (i in 0 until entriesArray.length()) {
                    val obj = entriesArray.optJSONObject(i) ?: continue
                    val amt = obj.optDouble("amount", 0.0)
                    if (amt <= 0.0 || amt.isNaN() || amt.isInfinite()) continue
                    val rawDate = obj.optString("date", "").trim()
                    val rawTime = obj.optString("time", "").trim()
                    val (normDate, timestampMs) = parseDateTimeToEpochMs(rawDate, rawTime, offsetIndex = i)
                    val dirRaw = obj.optString("direction", "OUT_DEBIT_OR_PURCHASE").trim().uppercase(Locale.ROOT)
                    val isDebitOrPurchase = dirRaw != "IN_CREDIT_OR_PAID"
                    add(
                        ImportedLedgerRow(
                            dateIso = normDate,
                            timeStr = rawTime,
                            timestampMs = timestampMs,
                            partyName = obj.optString("partyName", "").trim(),
                            isDebitOrPurchase = isDebitOrPurchase,
                            amount = amt,
                            invoiceOrRef = obj.optString("invoiceOrRef", "").trim(),
                            note = obj.optString("note", "").trim()
                        )
                    )
                }
            }
        }.sortedBy { it.timestampMs }

        return ParsedLedgerResult(
            fileName = fileName,
            detectedPartyName = detectedPartyName,
            detectedPartyPhone = detectedPartyPhone,
            suggestedKind = suggestedKind,
            summaryNote = summaryNote,
            rows = rows
        )
    }

    private fun parseDateTimeToEpochMs(
        rawDate: String,
        rawTime: String,
        offsetIndex: Int
    ): Pair<String, Long> {
        val isoFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val candidates = listOf(
            isoFormatter,
            SimpleDateFormat("dd/MM/yyyy", Locale.US),
            SimpleDateFormat("dd-MM-yyyy", Locale.US),
            SimpleDateFormat("dd MMM yyyy", Locale.US)
        )
        var parsedDate = candidates.firstNotNullOfOrNull { fmt ->
            runCatching { fmt.parse(rawDate) }.getOrNull()
        }
        val cal = Calendar.getInstance()
        if (parsedDate != null) {
            cal.time = parsedDate
        }
        // Apply HH:mm if present, else noon + offset seconds to preserve table order
        val timeParts = rawTime.split(":")
        if (timeParts.size >= 2) {
            val h = timeParts[0].trim().toIntOrNull()?.coerceIn(0, 23) ?: 12
            val m = timeParts[1].trim().toIntOrNull()?.coerceIn(0, 59) ?: 0
            cal.set(Calendar.HOUR_OF_DAY, h)
            cal.set(Calendar.MINUTE, m)
            cal.set(Calendar.SECOND, (offsetIndex % 60))
        } else {
            cal.set(Calendar.HOUR_OF_DAY, 12)
            cal.set(Calendar.MINUTE, (offsetIndex / 60) % 60)
            cal.set(Calendar.SECOND, offsetIndex % 60)
        }
        cal.set(Calendar.MILLISECOND, 0)
        val normIso = isoFormatter.format(cal.time)
        return normIso to cal.timeInMillis
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "ledger_file"
    }

    private fun decodeScaledBitmap(bytes: ByteArray, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private suspend fun streamLedgerJson(aiContent: com.google.firebase.ai.type.Content): String {
        return runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(aiContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
    }

    private fun parseLocallyOrThrowFriendly(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        hintKind: ImportedAccountKind
    ): ParsedLedgerResult {
        val outcome = LocalLedgerFileParser.parseBytes(
            context = context,
            fileName = fileName,
            mimeType = mimeType,
            bytes = bytes,
            hintKind = hintKind
        )
        if (outcome.result != null && outcome.result.rows.isNotEmpty()) {
            return outcome.result
        }
        if (outcome.isImageOnlyPdf) {
            throw IllegalStateException(
                "اس پی ڈی ایف میں پڑھنے کے قابل ٹیکسٹ موجود نہیں ہے (ممکن ہے یہ اسکین تصویر ہو)۔ براہِ کرم کھاتہ ایپ سے براہِ راست ایکسپورٹ کی گئی PDF یا CSV فائل منتخب کریں۔"
            )
        }
        throw IllegalStateException(
            "اس فائل میں واضح تاریخ وار لین دین (ادھار / وصولی) نہیں مل سکا۔ براہِ کرم درست کھاتہ PDF یا CSV فائل منتخب کریں۔"
        )
    }

    private fun isAppCheckFailure(e: Throwable): Boolean {
        var cur: Throwable? = e
        while (cur != null) {
            if (cur is AppCheckAttestationException) return true
            val className = cur::class.java.name.lowercase(Locale.ROOT)
            val msg = cur.message.orEmpty().lowercase(Locale.ROOT)
            if ("appcheck" in className ||
                "app check" in msg ||
                "app attestation" in msg ||
                "attestation failed" in msg ||
                "attestation" in msg ||
                "play_integrity" in msg ||
                "playintegrity" in msg ||
                "recaptcha" in msg ||
                "permission_denied" in msg ||
                "unauthenticated" in msg ||
                Regex("\\b403\\b").containsMatchIn(msg)
            ) {
                return true
            }
            cur = cur.cause
        }
        return false
    }

    private class AppCheckAttestationException(message: String, cause: Throwable? = null) :
        IllegalStateException(message, cause)

    private suspend fun ensureValidAppCheckToken(forceRefresh: Boolean) {
        try {
            val token = withTimeout(10_000L) {
                awaitTask(FirebaseAppCheck.getInstance().getAppCheckToken(forceRefresh))
            }
            if (token.token.isBlank()) {
                throw AppCheckAttestationException("App Check returned an empty token.")
            }
            Log.d(TAG, "Firebase App Check token obtained (forceRefresh=$forceRefresh, len=${token.token.length})")
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Firebase App Check token fetch timed out (forceRefresh=$forceRefresh)")
            throw AppCheckAttestationException("App Check timed out.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Firebase App Check token fetch failed (forceRefresh=$forceRefresh)", e)
            throw AppCheckAttestationException(
                e.localizedMessage ?: e.message ?: "App Check failed",
                e
            )
        }
    }

    private suspend fun <T> awaitTask(task: Task<T>): T = suspendCancellableCoroutine { cont ->
        task.addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }.addOnFailureListener { err ->
            if (cont.isActive) cont.resumeWithException(err)
        }.addOnCanceledListener {
            cont.cancel()
        }
    }
}
