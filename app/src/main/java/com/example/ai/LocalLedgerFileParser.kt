package com.example.ai

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.zip.Inflater
import kotlin.math.abs

/**
 * Pure on-device parser for ledger CSV, plain-text, and digital PDF files
 * (e.g., DigiKhata, Udhaar Book, EasyKhata, KhataBook, Vyapar, bank statements).
 * Used cleanly as an offline/non-Play-build fallback whenever cloud Firebase AI
 * attestation is unavailable on side-loaded builds.
 */
object LocalLedgerFileParser {

    private const val TAG = "LocalLedgerFileParser"
    private const val MAX_STREAM_DECODE_BYTES = 4 * 1024 * 1024

    private data class ToUnicodeMap(
        val byteWidth: Int,
        val map: Map<Int, String>
    )

    private data class PdfStreamBlock(
        val objId: Int?,
        val dictText: String,
        val rawBytes: ByteArray
    )

    private data class PdfMatrix(
        val a: Float = 1f,
        val b: Float = 0f,
        val c: Float = 0f,
        val d: Float = 1f,
        val e: Float = 0f,
        val f: Float = 0f
    ) {
        fun multiply(other: PdfMatrix): PdfMatrix = PdfMatrix(
            a = a * other.a + b * other.c,
            b = a * other.b + b * other.d,
            c = c * other.a + d * other.c,
            d = c * other.b + d * other.d,
            e = e * other.a + f * other.c + other.e,
            f = e * other.b + f * other.d + other.f
        )

        fun transformPoint(x: Float, y: Float): Pair<Float, Float> {
            val px = a * x + c * y + e
            val py = b * x + d * y + f
            return px to py
        }

        fun translated(tx: Float, ty: Float): PdfMatrix {
            val (ne, nf) = transformPoint(tx, ty)
            return copy(e = ne, f = nf)
        }
    }

    private data class TextRun(
        val pageIndex: Int,
        val x: Float,
        val y: Float,
        val fontSize: Float,
        val text: String
    )

    private data class CellFragment(
        val xStart: Float,
        val xEnd: Float,
        val text: String
    ) {
        val xCenter: Float get() = (xStart + xEnd) * 0.5f
    }

    private data class ParsedLineRow(
        val lineText: String,
        val cells: List<String>,
        val cellCentersX: List<Float> = emptyList()
    )

    private data class ColumnProfile(
        val dateCol: Int = -1,
        val debitCol: Int = -1,
        val creditCol: Int = -1,
        val balanceCol: Int = -1,
        val dateX: Float? = null,
        val debitX: Float? = null,
        val creditX: Float? = null,
        val balanceX: Float? = null
    )

    data class LocalParseOutcome(
        val result: ParsedLedgerResult?,
        val isImageOnlyPdf: Boolean = false
    )

    fun parseBytes(
        context: Context?,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        hintKind: ImportedAccountKind
    ): LocalParseOutcome {
        val lowerName = fileName.lowercase(Locale.ROOT)
        val isPdf = mimeType == "application/pdf" ||
            lowerName.endsWith(".pdf") ||
            looksLikePdf(bytes)

        if (isPdf) {
            val pdfRows = extractPdfRows(bytes)
            val pageCount = if (context != null) countPdfPagesSafe(context, bytes) else 0
            if (pdfRows.isEmpty()) {
                return LocalParseOutcome(
                    result = null,
                    isImageOnlyPdf = pageCount > 0
                )
            }
            val parsed = parseRowsToLedgerResult(
                fileName = fileName,
                rowsInput = pdfRows,
                hintKind = hintKind,
                isCsv = false
            )
            return LocalParseOutcome(
                result = if (parsed.rows.isEmpty()) null else parsed,
                isImageOnlyPdf = parsed.rows.isEmpty() && pageCount > 0
            )
        }

        val text = bytes.toString(StandardCharsets.UTF_8)
        val isCsv = mimeType.contains("csv") || lowerName.endsWith(".csv")
        val rawRows = text.lines()
            .map { normalizeExtractedText(it).trim() }
            .filter { it.isNotEmpty() }
            .map { line ->
                val cells = if (isCsv) {
                    splitCsvLine(line)
                } else {
                    line.split("|").map { it.trim() }.filter { it.isNotEmpty() }
                }
                ParsedLineRow(lineText = line, cells = cells)
            }
        val parsed = parseRowsToLedgerResult(
            fileName = fileName,
            rowsInput = rawRows,
            hintKind = hintKind,
            isCsv = isCsv
        )
        return LocalParseOutcome(
            result = if (parsed.rows.isEmpty()) null else parsed,
            isImageOnlyPdf = false
        )
    }

    private fun looksLikePdf(bytes: ByteArray): Boolean {
        val limit = minOf(bytes.size, 1024)
        if (limit < 5) return false
        val head = String(bytes, 0, limit, StandardCharsets.ISO_8859_1)
        return "%PDF-" in head
    }

    private fun countPdfPagesSafe(context: Context, bytes: ByteArray): Int {
        var tempFile: File? = null
        return try {
            tempFile = File.createTempFile("ledger_probe_", ".pdf", context.cacheDir)
            tempFile.writeBytes(bytes)
            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "PdfRenderer probe skipped", e)
            0
        } finally {
            tempFile?.delete()
        }
    }

    // --- PDF Stream & CMap Extraction ---

    private fun extractPdfRows(bytes: ByteArray): List<ParsedLineRow> {
        val latin = String(bytes, StandardCharsets.ISO_8859_1)
        val blocks = extractStreamBlocks(bytes, latin)
        if (blocks.isEmpty()) return emptyList()

        val objHeaders = parseObjectHeaders(latin)
        val decompressedByObj = mutableMapOf<Int, String>()
        val cmapsByObj = mutableMapOf<Int, ToUnicodeMap>()
        val contentStreams = mutableListOf<Pair<Int?, String>>()

        blocks.forEachIndexed { idx, block ->
            if (isImageStream(block.dictText)) return@forEachIndexed
            val decodedBytes = if ("/FlateDecode" in block.dictText || "/Fl" in block.dictText) {
                inflateSafe(block.rawBytes) ?: return@forEachIndexed
            } else {
                block.rawBytes
            }
            val text = String(decodedBytes, StandardCharsets.ISO_8859_1)
            if (block.objId != null) {
                decompressedByObj[block.objId] = text
            }
            if ("beginbfchar" in text || "beginbfrange" in text) {
                val cmap = parseToUnicodeCMap(text)
                if (cmap.map.isNotEmpty() && block.objId != null) {
                    cmapsByObj[block.objId] = cmap
                }
            } else if (looksLikeContentStream(text)) {
                contentStreams.add(block.objId to text)
            } else if ("/ObjStm" in block.dictText) {
                objHeaders.putAll(parseObjectHeaders(text))
            }
            if (idx > 600 && contentStreams.size > 200) return@forEachIndexed
        }

        if (contentStreams.isEmpty()) return emptyList()

        val fontToCmap = mutableMapOf<Int, ToUnicodeMap>()
        val toUnicodeRefRegex = Regex("/ToUnicode\\s+(\\d+)\\s+\\d+\\s+R")
        for ((objId, header) in objHeaders) {
            val match = toUnicodeRefRegex.find(header) ?: continue
            val cmapId = match.groupValues[1].toIntOrNull() ?: continue
            val cmap = cmapsByObj[cmapId] ?: continue
            fontToCmap[objId] = cmap
        }

        val fontTagRegex = Regex("/([A-Za-z0-9_.-]+)\\s+(\\d+)\\s+\\d+\\s+R")
        val globalFontTags = mutableMapOf<String, ToUnicodeMap>()
        for ((_, header) in objHeaders) {
            for (m in fontTagRegex.findAll(header)) {
                val tag = m.groupValues[1]
                val refId = m.groupValues[2].toIntOrNull() ?: continue
                val cmap = fontToCmap[refId] ?: cmapsByObj[refId]
                if (cmap != null) {
                    globalFontTags[tag] = cmap
                }
            }
        }
        val mergedFallbackCmap = if (cmapsByObj.isNotEmpty()) {
            val combined = mutableMapOf<Int, String>()
            var width = 1
            cmapsByObj.values.forEach { cm ->
                combined.putAll(cm.map)
                if (cm.byteWidth > width) width = cm.byteWidth
            }
            ToUnicodeMap(width, combined)
        } else {
            null
        }

        val orderedContent = orderStreamsByPages(objHeaders, decompressedByObj, contentStreams)

        val allRuns = mutableListOf<TextRun>()
        orderedContent.forEachIndexed { pageIndex, streamText ->
            allRuns += extractRunsFromContentStream(
                pageIndex = pageIndex,
                streamText = streamText,
                fontTags = globalFontTags,
                fallbackCmap = mergedFallbackCmap
            )
        }

        if (allRuns.isEmpty()) return emptyList()
        return reconstructPdfRows(allRuns)
    }

    private fun extractStreamBlocks(bytes: ByteArray, latin: String): List<PdfStreamBlock> {
        val result = mutableListOf<PdfStreamBlock>()
        var cursor = 0
        val objPattern = Regex("(\\d+)\\s+\\d+\\s+obj\\b")

        while (cursor < latin.length) {
            val streamIdx = latin.indexOf("stream", cursor)
            if (streamIdx < 0) break

            val prevChar = if (streamIdx > 0) latin[streamIdx - 1] else ' '
            val afterIdx = streamIdx + 6
            val hasLineBreakAfter = afterIdx < latin.length &&
                (latin[afterIdx] == '\n' || latin[afterIdx] == '\r')
            if ((prevChar !in charArrayOf('>', ' ', '\n', '\r', '\t')) || !hasLineBreakAfter) {
                cursor = afterIdx
                continue
            }

            var dataStart = afterIdx
            if (dataStart < latin.length && latin[dataStart] == '\r') dataStart++
            if (dataStart < latin.length && latin[dataStart] == '\n') dataStart++

            val endStreamIdx = latin.indexOf("endstream", dataStart)
            if (endStreamIdx < 0) break

            var dataEnd = endStreamIdx
            if (dataEnd > dataStart && bytes[dataEnd - 1] == '\n'.code.toByte()) dataEnd--
            if (dataEnd > dataStart && bytes[dataEnd - 1] == '\r'.code.toByte()) dataEnd--

            val lookBackStart = maxOf(0, streamIdx - 2400)
            val headerSlice = latin.substring(lookBackStart, streamIdx)
            val dictStart = headerSlice.lastIndexOf("<<")
            val dictText = if (dictStart >= 0) headerSlice.substring(dictStart) else headerSlice
            val objId = objPattern.findAll(headerSlice).lastOrNull()?.groupValues?.get(1)?.toIntOrNull()

            if (dataEnd > dataStart) {
                result += PdfStreamBlock(
                    objId = objId,
                    dictText = dictText,
                    rawBytes = bytes.copyOfRange(dataStart, dataEnd)
                )
            }
            cursor = endStreamIdx + 9
        }
        return result
    }

    private fun parseObjectHeaders(text: String): MutableMap<Int, String> {
        val map = mutableMapOf<Int, String>()
        val objRegex = Regex("(\\d+)\\s+\\d+\\s+obj\\b([\\s\\S]{0,4000}?)(?:stream|endobj)")
        for (m in objRegex.findAll(text)) {
            val id = m.groupValues[1].toIntOrNull() ?: continue
            map[id] = m.groupValues[2]
        }
        return map
    }

    private fun isImageStream(dictText: String): Boolean {
        return "/Subtype /Image" in dictText ||
            "/Subtype/Image" in dictText ||
            "/DCTDecode" in dictText ||
            "/JPXDecode" in dictText ||
            "/CCITTFaxDecode" in dictText
    }

    private fun looksLikeContentStream(text: String): Boolean {
        return "BT" in text && ("Tj" in text || "TJ" in text)
    }

    private fun orderStreamsByPages(
        objHeaders: Map<Int, String>,
        decompressedByObj: Map<Int, String>,
        fallbackStreams: List<Pair<Int?, String>>
    ): List<String> {
        val pageEntries = objHeaders.entries
            .filter { (_, h) -> ("/Type /Page" in h || "/Type/Page" in h) && "/Type /Pages" !in h && "/Type/Pages" !in h }
            .sortedBy { it.key }

        if (pageEntries.isEmpty()) return fallbackStreams.map { it.second }

        val singleRef = Regex("/Contents\\s+(\\d+)\\s+\\d+\\s+R")
        val arrayRef = Regex("/Contents\\s*\\[([^\\]]+)\\]")
        val refRegex = Regex("(\\d+)\\s+\\d+\\s+R")

        val ordered = mutableListOf<String>()

        for ((_, header) in pageEntries) {
            val pageBuffer = StringBuilder()
            val arrMatch = arrayRef.find(header)
            if (arrMatch != null) {
                for (r in refRegex.findAll(arrMatch.groupValues[1])) {
                    val id = r.groupValues[1].toIntOrNull() ?: continue
                    val stream = decompressedByObj[id] ?: continue
                    if (looksLikeContentStream(stream)) {
                        pageBuffer.append(stream).append('\n')
                    }
                }
            } else {
                val singleMatch = singleRef.find(header)
                val id = singleMatch?.groupValues?.get(1)?.toIntOrNull()
                if (id != null) {
                    val stream = decompressedByObj[id]
                    if (stream != null && looksLikeContentStream(stream)) {
                        pageBuffer.append(stream).append('\n')
                    }
                }
            }
            if (pageBuffer.isNotEmpty()) {
                ordered += pageBuffer.toString()
            }
        }

        return ordered.ifEmpty { fallbackStreams.map { it.second } }
    }

    private fun inflateSafe(raw: ByteArray): ByteArray? {
        fun tryInflate(nowrap: Boolean): ByteArray? {
            val inflater = Inflater(nowrap)
            return try {
                inflater.setInput(raw)
                val out = ByteArrayOutputStream(minOf(raw.size * 3, 65536))
                val buf = ByteArray(4096)
                var total = 0
                while (!inflater.finished() && total < MAX_STREAM_DECODE_BYTES) {
                    val count = inflater.inflate(buf)
                    if (count == 0) {
                        if (inflater.needsInput() || inflater.needsDictionary()) break
                    } else {
                        out.write(buf, 0, count)
                        total += count
                    }
                }
                val bytes = out.toByteArray()
                if (bytes.isNotEmpty()) bytes else null
            } catch (_: Exception) {
                null
            } finally {
                inflater.end()
            }
        }
        return tryInflate(nowrap = false) ?: tryInflate(nowrap = true)
    }

    private fun parseToUnicodeCMap(cmapText: String): ToUnicodeMap {
        val map = mutableMapOf<Int, String>()
        var byteWidth = 1

        val bfCharBlock = Regex("beginbfchar([\\s\\S]*?)endbfchar")
        val bfCharPair = Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>")
        for (block in bfCharBlock.findAll(cmapText)) {
            for (pair in bfCharPair.findAll(block.groupValues[1])) {
                val srcHex = pair.groupValues[1]
                val dstHex = pair.groupValues[2]
                byteWidth = maxOf(byteWidth, (srcHex.length + 1) / 2)
                val code = srcHex.toIntOrNull(16) ?: continue
                val unicode = decodeUtf16Hex(dstHex)
                if (unicode.isNotEmpty()) map[code] = unicode
            }
        }

        val bfRangeBlock = Regex("beginbfrange([\\s\\S]*?)endbfrange")
        val bfRangeDirect = Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>")
        val bfRangeArray = Regex("<([0-9A-Fa-f]+)>\\s*<([0-9A-Fa-f]+)>\\s*\\[([^\\]]+)\\]")
        val hexItem = Regex("<([0-9A-Fa-f]+)>")

        for (block in bfRangeBlock.findAll(cmapText)) {
            val body = block.groupValues[1]
            for (m in bfRangeDirect.findAll(body)) {
                val start = m.groupValues[1].toIntOrNull(16) ?: continue
                val end = m.groupValues[2].toIntOrNull(16) ?: continue
                val dstStart = m.groupValues[3].toIntOrNull(16) ?: continue
                byteWidth = maxOf(byteWidth, (m.groupValues[1].length + 1) / 2)
                if (end - start in 0..4096) {
                    for (offset in 0..(end - start)) {
                        map[start + offset] = String(Character.toChars(dstStart + offset))
                    }
                }
            }
            for (m in bfRangeArray.findAll(body)) {
                val start = m.groupValues[1].toIntOrNull(16) ?: continue
                val end = m.groupValues[2].toIntOrNull(16) ?: continue
                byteWidth = maxOf(byteWidth, (m.groupValues[1].length + 1) / 2)
                val items = hexItem.findAll(m.groupValues[3]).toList()
                for (idx in items.indices) {
                    if (start + idx > end) break
                    val uni = decodeUtf16Hex(items[idx].groupValues[1])
                    if (uni.isNotEmpty()) map[start + idx] = uni
                }
            }
        }

        return ToUnicodeMap(byteWidth = byteWidth, map = map)
    }

    private fun decodeUtf16Hex(hex: String): String {
        val clean = hex.trim()
        if (clean.length < 2) return ""
        val padded = if (clean.length % 2 != 0) "0$clean" else clean
        if (padded.length == 2) {
            val code = padded.toIntOrNull(16) ?: return ""
            return code.toChar().toString()
        }
        val sb = StringBuilder()
        var i = 0
        while (i + 3 < padded.length) {
            val code = padded.substring(i, i + 4).toIntOrNull(16) ?: 0
            if (code != 0) sb.append(code.toChar())
            i += 4
        }
        return sb.toString()
    }

    private fun extractRunsFromContentStream(
        pageIndex: Int,
        streamText: String,
        fontTags: Map<String, ToUnicodeMap>,
        fallbackCmap: ToUnicodeMap?
    ): List<TextRun> {
        val runs = mutableListOf<TextRun>()
        var ctm = PdfMatrix()
        var textMatrix = PdfMatrix()
        var lineMatrix = PdfMatrix()
        var leading = 14f
        var fontSize = 11f
        val ctmStack = ArrayDeque<PdfMatrix>()
        var currentFontTag: String? = null

        val tokens = tokenizePdfStream(streamText)
        val numStack = mutableListOf<Float>()
        var lastLiteral: String? = null
        var lastHex: String? = null
        var lastArray: List<Any>? = null

        fun resolveCmap(): ToUnicodeMap? =
            currentFontTag?.let { fontTags[it] } ?: fallbackCmap

        fun emitText(raw: String) {
            val normalized = normalizeExtractedText(raw)
            if (normalized.isNotEmpty()) {
                val (px, py) = ctm.transformPoint(textMatrix.e, textMatrix.f)
                val effectiveSize = abs(textMatrix.a * ctm.a).let { scale ->
                    if (scale > 0.01f) fontSize * scale else fontSize
                }.coerceIn(6f, 24f)
                runs += TextRun(
                    pageIndex = pageIndex,
                    x = px,
                    y = py,
                    fontSize = effectiveSize,
                    text = normalized
                )
            }
        }

        var i = 0
        while (i < tokens.size) {
            when (val tok = tokens[i]) {
                is PdfTok.Num -> numStack.add(tok.value)
                is PdfTok.Str -> {
                    lastLiteral = tok.value
                    lastHex = null
                    lastArray = null
                }
                is PdfTok.Hex -> {
                    lastHex = tok.hex
                    lastLiteral = null
                    lastArray = null
                }
                is PdfTok.Arr -> {
                    lastArray = tok.items
                    lastLiteral = null
                    lastHex = null
                }
                is PdfTok.Name -> {
                    if (i + 2 < tokens.size && tokens[i + 2] is PdfTok.Op && (tokens[i + 2] as PdfTok.Op).op == "Tf") {
                        currentFontTag = tok.name
                        (tokens[i + 1] as? PdfTok.Num)?.let { fontSize = abs(it.value).coerceIn(5f, 36f) }
                    }
                }
                is PdfTok.Op -> {
                    when (tok.op) {
                        "q" -> ctmStack.addLast(ctm)
                        "Q" -> if (ctmStack.isNotEmpty()) {
                            ctm = ctmStack.removeLast()
                        }
                        "cm" -> {
                            if (numStack.size >= 6) {
                                val s = numStack.size
                                val m = PdfMatrix(
                                    a = numStack[s - 6],
                                    b = numStack[s - 5],
                                    c = numStack[s - 4],
                                    d = numStack[s - 3],
                                    e = numStack[s - 2],
                                    f = numStack[s - 1]
                                )
                                ctm = m.multiply(ctm)
                            }
                            numStack.clear()
                        }
                        "BT" -> {
                            textMatrix = PdfMatrix()
                            lineMatrix = PdfMatrix()
                            numStack.clear()
                        }
                        "ET" -> numStack.clear()
                        "TL" -> {
                            numStack.lastOrNull()?.let { leading = abs(it) }
                            numStack.clear()
                        }
                        "Tm" -> {
                            if (numStack.size >= 6) {
                                val s = numStack.size
                                val m = PdfMatrix(
                                    a = numStack[s - 6],
                                    b = numStack[s - 5],
                                    c = numStack[s - 4],
                                    d = numStack[s - 3],
                                    e = numStack[s - 2],
                                    f = numStack[s - 1]
                                )
                                lineMatrix = m
                                textMatrix = m
                            }
                            numStack.clear()
                        }
                        "Td", "TD" -> {
                            if (numStack.size >= 2) {
                                val ty = numStack[numStack.size - 1]
                                val tx = numStack[numStack.size - 2]
                                if (tok.op == "TD") leading = abs(ty)
                                lineMatrix = lineMatrix.translated(tx, ty)
                                textMatrix = lineMatrix
                            }
                            numStack.clear()
                        }
                        "T*" -> {
                            lineMatrix = lineMatrix.translated(0f, -leading)
                            textMatrix = lineMatrix
                            numStack.clear()
                        }
                        "Tj", "'", "\"" -> {
                            if (tok.op == "'" || tok.op == "\"") {
                                lineMatrix = lineMatrix.translated(0f, -leading)
                                textMatrix = lineMatrix
                            }
                            val cmap = resolveCmap()
                            val lit = lastLiteral
                            val hex = lastHex
                            val decoded = when {
                                lit != null -> lit
                                hex != null -> decodeHexString(hex, cmap)
                                else -> ""
                            }
                            emitText(decoded)
                            lastLiteral = null
                            lastHex = null
                            numStack.clear()
                        }
                        "TJ" -> {
                            val arr = lastArray
                            if (arr != null) {
                                val cmap = resolveCmap()
                                val sb = StringBuilder()
                                for (item in arr) {
                                    when (item) {
                                        is PdfTok.Str -> sb.append(item.value)
                                        is PdfTok.Hex -> sb.append(decodeHexString(item.hex, cmap))
                                        is PdfTok.Num -> if (item.value < -160f && sb.isNotEmpty() && sb.last() != ' ') {
                                            sb.append(' ')
                                        }
                                    }
                                }
                                emitText(sb.toString())
                            }
                            lastArray = null
                            numStack.clear()
                        }
                        else -> numStack.clear()
                    }
                }
            }
            i++
        }

        return runs
    }

    private sealed interface PdfTok {
        data class Num(val value: Float) : PdfTok
        data class Str(val value: String) : PdfTok
        data class Hex(val hex: String) : PdfTok
        data class Name(val name: String) : PdfTok
        data class Arr(val items: List<Any>) : PdfTok
        data class Op(val op: String) : PdfTok
    }

    private fun tokenizePdfStream(s: String): List<PdfTok> {
        val out = mutableListOf<PdfTok>()
        var i = 0
        val n = s.length

        fun skipWs() {
            while (i < n) {
                val c = s[i]
                if (c == '%') {
                    while (i < n && s[i] != '\n' && s[i] != '\r') i++
                } else if (c.isWhitespace()) {
                    i++
                } else {
                    break
                }
            }
        }

        fun readLiteral(): PdfTok.Str {
            i++ // skip '('
            val sb = StringBuilder()
            var depth = 1
            while (i < n && depth > 0) {
                val c = s[i++]
                when (c) {
                    '(' -> { depth++; sb.append('(') }
                    ')' -> {
                        depth--
                        if (depth > 0) sb.append(')')
                    }
                    '\\' -> {
                        if (i >= n) break
                        when (val esc = s[i++]) {
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            '(', ')', '\\' -> sb.append(esc)
                            '\r' -> if (i < n && s[i] == '\n') i++
                            '\n' -> {}
                            in '0'..'7' -> {
                                val oct = StringBuilder().append(esc)
                                repeat(2) {
                                    if (i < n && s[i] in '0'..'7') oct.append(s[i++])
                                }
                                oct.toString().toIntOrNull(8)?.let { sb.append(it.toChar()) }
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return PdfTok.Str(sb.toString())
        }

        fun readHex(): PdfTok.Hex {
            i++ // skip '<'
            val sb = StringBuilder()
            while (i < n && s[i] != '>') {
                val c = s[i++]
                if (!c.isWhitespace()) sb.append(c)
            }
            if (i < n && s[i] == '>') i++
            return PdfTok.Hex(sb.toString())
        }

        while (i < n) {
            skipWs()
            if (i >= n) break
            when (s[i]) {
                '(' -> out += readLiteral()
                '<' -> {
                    if (i + 1 < n && s[i + 1] == '<') {
                        i += 2
                        var dictDepth = 1
                        while (i < n && dictDepth > 0) {
                            if (s[i] == '<' && i + 1 < n && s[i + 1] == '<') { dictDepth++; i += 2 }
                            else if (s[i] == '>' && i + 1 < n && s[i + 1] == '>') { dictDepth--; i += 2 }
                            else i++
                        }
                    } else {
                        out += readHex()
                    }
                }
                '[' -> {
                    i++
                    val arrItems = mutableListOf<Any>()
                    while (i < n && s[i] != ']') {
                        skipWs()
                        if (i >= n || s[i] == ']') break
                        when (s[i]) {
                            '(' -> arrItems += readLiteral()
                            '<' -> arrItems += readHex()
                            else -> {
                                val start = i
                                while (i < n && !s[i].isWhitespace() && s[i] !in charArrayOf('[', ']', '(', '<', '/')) i++
                                val num = s.substring(start, i).toFloatOrNull()
                                if (num != null) arrItems += PdfTok.Num(num)
                            }
                        }
                    }
                    if (i < n && s[i] == ']') i++
                    out += PdfTok.Arr(arrItems)
                }
                '/' -> {
                    i++
                    val start = i
                    while (i < n && !s[i].isWhitespace() && s[i] !in charArrayOf('[', ']', '(', '<', '>', '/', '%')) i++
                    out += PdfTok.Name(s.substring(start, i))
                }
                else -> {
                    val start = i
                    while (i < n && !s[i].isWhitespace() && s[i] !in charArrayOf('[', ']', '(', '<', '>', '/', '%')) i++
                    val word = s.substring(start, i)
                    if (word.isNotEmpty()) {
                        val num = word.toFloatOrNull()
                        if (num != null) out += PdfTok.Num(num) else out += PdfTok.Op(word)
                    }
                }
            }
        }
        return out
    }

    private fun decodeHexString(hex: String, cmap: ToUnicodeMap?): String {
        val clean = hex.trim()
        if (clean.isEmpty()) return ""
        val padded = if (clean.length % 2 != 0) "${clean}0" else clean

        if (padded.startsWith("FEFF", ignoreCase = true) && padded.length >= 8) {
            return decodeUtf16Hex(padded.substring(4))
        }

        if (cmap != null && cmap.map.isNotEmpty()) {
            val step = (cmap.byteWidth * 2).coerceIn(2, 4)
            if (padded.length % step == 0) {
                val sb = StringBuilder()
                var matched = 0
                var i = 0
                while (i + step <= padded.length) {
                    val code = padded.substring(i, i + step).toIntOrNull(16)
                    if (code != null) {
                        val mapped = cmap.map[code]
                        if (mapped != null) {
                            sb.append(mapped)
                            matched++
                        } else if (code in 32..126) {
                            sb.append(code.toChar())
                        }
                    }
                    i += step
                }
                if (matched > 0 || sb.isNotEmpty()) return sb.toString()
            }
        }

        val sb = StringBuilder()
        var i = 0
        while (i + 1 < padded.length) {
            val b = padded.substring(i, i + 2).toIntOrNull(16) ?: 0
            if (b in 32..126) sb.append(b.toChar())
            i += 2
        }
        return sb.toString()
    }

    private fun reconstructPdfRows(runs: List<TextRun>): List<ParsedLineRow> {
        val byPage = runs.groupBy { it.pageIndex }.toSortedMap()
        val parsedRows = mutableListOf<ParsedLineRow>()

        for ((_, pageRuns) in byPage) {
            val sortedY = pageRuns.sortedByDescending { it.y }
            val rows = mutableListOf<MutableList<TextRun>>()
            for (run in sortedY) {
                val targetRow = rows.lastOrNull()?.takeIf { abs(it.first().y - run.y) <= 3.5f }
                if (targetRow != null) {
                    targetRow += run
                } else {
                    rows += mutableListOf(run)
                }
            }

            for (row in rows) {
                val sortedX = row.sortedBy { it.x }
                val cellFrags = mutableListOf<CellFragment>()
                var currentText = StringBuilder()
                var curStartX = 0f
                var curEndX = 0f

                for (frag in sortedX) {
                    val t = frag.text.trim()
                    if (t.isEmpty()) continue
                    val charWidth = (frag.fontSize * 0.45f).coerceIn(3.0f, 8.0f)
                    val fragEndX = frag.x + (t.length * charWidth)

                    if (currentText.isEmpty()) {
                        curStartX = frag.x
                        curEndX = fragEndX
                        currentText.append(t)
                    } else {
                        val gap = frag.x - curEndX
                        if (gap > 14f) {
                            cellFrags += CellFragment(curStartX, curEndX, currentText.toString().trim())
                            currentText = StringBuilder(t)
                            curStartX = frag.x
                            curEndX = fragEndX
                        } else {
                            if (gap > 2.5f && !currentText.endsWith(" ")) {
                                currentText.append(' ')
                            }
                            currentText.append(t)
                            curEndX = maxOf(curEndX, fragEndX)
                        }
                    }
                }
                if (currentText.isNotEmpty()) {
                    cellFrags += CellFragment(curStartX, curEndX, currentText.toString().trim())
                }

                if (cellFrags.isNotEmpty()) {
                    parsedRows += ParsedLineRow(
                        lineText = cellFrags.joinToString(" | ") { it.text },
                        cells = cellFrags.map { it.text },
                        cellCentersX = cellFrags.map { it.xCenter }
                    )
                }
            }
        }
        return parsedRows
    }

    private fun normalizeExtractedText(input: String): String {
        val nfkc = Normalizer.normalize(input, Normalizer.Form.NFKC)
        val sb = StringBuilder(nfkc.length)
        for (ch in nfkc) {
            when (ch) {
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - '\u0660'.code)).toChar())
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - '\u06F0'.code)).toChar())
                '\u00A0' -> sb.append(' ')
                else -> if (!ch.isISOControl() || ch == '\t') sb.append(ch)
            }
        }
        return sb.toString()
    }

    // --- Ledger Row Parsing (PDF rows & CSV/TXT) ---

    private val PHONE_REGEX = Regex("(?:\\+?92|0)3\\d{2}[-\\s]?\\d{7}")
    private val DATE_REGEX = Regex(
        "\\b(?:\\d{4}[-/]\\d{1,2}[-/]\\d{1,2}|" +
            "\\d{1,2}[-/.]\\d{1,2}[-/.]\\d{2,4}|" +
            "\\d{1,2}[\\s-]+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*[\\s,-]+\\d{2,4}|" +
            "(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\\s+\\d{1,2},?\\s+\\d{2,4})\\b",
        RegexOption.IGNORE_CASE
    )
    private val TIME_REGEX = Regex("\\b\\d{1,2}:\\d{2}(?:\\s?[AP]M)?\\b", RegexOption.IGNORE_CASE)
    private val AMOUNT_REGEX = Regex("(?:Rs\\.?|PKR|₨)?\\s*([0-9]{1,3}(?:,[0-9]{2,3})+(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)", RegexOption.IGNORE_CASE)

    private val DEBIT_KEYWORDS = listOf(
        "you gave", "gave", "diye", "diya", "debit", "dr", "udhar", "udhaar",
        "purchase", "purchased", "purchases", "stock in", "bill", "invoice",
        "ادھار", "دیا", "دیے", "بنام", "خریدا", "خریداری"
    )
    private val CREDIT_KEYWORDS = listOf(
        "you got", "got", "liye", "liya", "credit", "cr", "received", "recovery",
        "wasool", "wasooli", "paid", "payment", "payments", "cash in", "jama",
        "وصول", "لیا", "لیے", "جمع", "ادائیگی", "ادا"
    )
    private val SKIP_LINE_KEYWORDS = listOf(
        "grand total", "total gave", "total got", "net balance", "closing balance",
        "total debit", "total credit", "powered by", "generated by", "page ", "report summary",
        "کل میزان", "کل ادھار", "کل وصولی", "کل بقایا"
    )

    private val DEBIT_TOKEN_REGEXES = DEBIT_KEYWORDS.map(::buildKeywordRegex)
    private val CREDIT_TOKEN_REGEXES = CREDIT_KEYWORDS.map(::buildKeywordRegex)

    private fun buildKeywordRegex(keyword: String): Regex {
        return Regex("(?<![\\p{L}\\p{N}])${Regex.escape(keyword)}(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
    }

    private fun containsAnyKeyword(text: String, patterns: List<Regex>): Boolean {
        return patterns.any { it.containsMatchIn(text) }
    }

    private fun parseRowsToLedgerResult(
        fileName: String,
        rowsInput: List<ParsedLineRow>,
        hintKind: ImportedAccountKind,
        isCsv: Boolean
    ): ParsedLedgerResult {
        var detectedPhone = ""
        var detectedPartyName = ""
        var suggestedKind = hintKind
        var columnProfile = ColumnProfile()

        // Inspect header lines
        for ((idx, row) in rowsInput.take(25).withIndex()) {
            val line = row.lineText
            val lower = line.lowercase(Locale.ROOT)
            if (detectedPhone.isEmpty()) {
                PHONE_REGEX.find(line)?.let { detectedPhone = it.value.trim() }
            }
            if ("supplier" in lower || "wholesaler" in lower || "vendor" in lower || "ہول سیلر" in lower) {
                suggestedKind = ImportedAccountKind.WHOLESALER
            } else if ("customer" in lower || "گاہک" in lower) {
                suggestedKind = ImportedAccountKind.CUSTOMER
            }
            if (columnProfile.debitCol == -1 && columnProfile.creditCol == -1) {
                detectColumnProfile(row)?.let { columnProfile = it }
            }
            if (detectedPartyName.isEmpty() && idx < 10 && !DATE_REGEX.containsMatchIn(line)) {
                val labeledParty = extractLabeledParty(line)
                if (labeledParty.isNotEmpty()) {
                    detectedPartyName = labeledParty
                }
            }
        }

        val rows = mutableListOf<ImportedLedgerRow>()
        var runningBalance: Double? = null
        var pendingNote = ""
        var rowIndex = 0

        for (row in rowsInput) {
            val rawLine = row.lineText
            val lower = rawLine.lowercase(Locale.ROOT)
            if (SKIP_LINE_KEYWORDS.any { it in lower } && !DATE_REGEX.containsMatchIn(rawLine)) continue
            if (detectColumnProfile(row) != null) continue

            val dateMatch = DATE_REGEX.find(rawLine)
            if (dateMatch == null) {
                val isSummaryWord = lower == "total" || lower.startsWith("total ") || lower.startsWith("total|")
                if (!AMOUNT_REGEX.containsMatchIn(rawLine) && rawLine.length in 3..60 && rows.isNotEmpty() && !isSummaryWord) {
                    val last = rows.last()
                    if (last.note.isBlank()) {
                        rows[rows.lastIndex] = last.copy(note = rawLine.take(120))
                    }
                } else if (rawLine.length in 3..60 && !SKIP_LINE_KEYWORDS.any { it in lower } && !isSummaryWord) {
                    pendingNote = rawLine
                }
                continue
            }

            val rawDate = dateMatch.value.trim()
            val rawTime = TIME_REGEX.find(rawLine)?.value?.trim().orEmpty()
            val (normDate, timestampMs) = normalizeDateTime(rawDate, rawTime, rowIndex)

            val parsedRow = extractAmountsAndDirection(
                row = row,
                rawDate = rawDate,
                rawTime = rawTime,
                profile = columnProfile,
                prevBalance = runningBalance,
                hintKind = suggestedKind,
                isCsv = isCsv
            ) ?: continue

            val (amount, isDebit, newBalance) = parsedRow
            if (newBalance != null) runningBalance = newBalance

            val noteText = extractNoteFromLine(rawLine, rawDate, rawTime, detectedPhone)
                .ifBlank { pendingNote }
            pendingNote = ""

            rows += ImportedLedgerRow(
                dateIso = normDate,
                timeStr = rawTime,
                timestampMs = timestampMs,
                partyName = "",
                isDebitOrPurchase = isDebit,
                amount = amount,
                invoiceOrRef = "",
                note = noteText.take(140)
            )
            rowIndex++
        }

        val sortedRows = rows.sortedBy { it.timestampMs }
        return ParsedLedgerResult(
            fileName = fileName,
            detectedPartyName = detectedPartyName,
            detectedPartyPhone = detectedPhone,
            suggestedKind = suggestedKind,
            summaryNote = if (sortedRows.isNotEmpty()) {
                "فائل سے ${sortedRows.size} تاریخ وار اندراجات لوکل طور پر پڑھے گئے"
            } else {
                ""
            },
            rows = sortedRows
        )
    }

    private fun extractLabeledParty(line: String): String {
        val labelRegex = Regex("(?:Customer|Party|Supplier|Wholesaler|Account|Name|نام|کھاتہ)\\s*[:\\-]\\s*(.+)", RegexOption.IGNORE_CASE)
        val match = labelRegex.find(line) ?: return ""
        return match.groupValues[1].replace(PHONE_REGEX, "").trim().trim('|', '-', ':')
    }

    private fun detectColumnProfile(row: ParsedLineRow): ColumnProfile? {
        val line = row.lineText
        if (DATE_REGEX.containsMatchIn(line) || PHONE_REGEX.containsMatchIn(line)) return null
        if (Regex("\\b\\d{2,}").containsMatchIn(line)) return null

        val cells = row.cells
        if (cells.size < 3) return null

        var dateCol = -1
        var debitCol = -1
        var creditCol = -1
        var balCol = -1
        var dateX: Float? = null
        var debitX: Float? = null
        var creditX: Float? = null
        var balX: Float? = null

        cells.forEachIndexed { i, cell ->
            val l = cell.lowercase(Locale.ROOT)
            val x = row.cellCentersX.getOrNull(i)
            when {
                dateCol == -1 && ("date" in l || "تاریخ" in l) -> {
                    dateCol = i
                    dateX = x
                }
                debitCol == -1 && containsAnyKeyword(l, DEBIT_TOKEN_REGEXES) -> {
                    debitCol = i
                    debitX = x
                }
                creditCol == -1 && containsAnyKeyword(l, CREDIT_TOKEN_REGEXES) -> {
                    creditCol = i
                    creditX = x
                }
                balCol == -1 && ("balance" in l || "bal" in l || "بقایا" in l) -> {
                    balCol = i
                    balX = x
                }
            }
        }

        val matchedCount = listOf(dateCol >= 0, debitCol >= 0, creditCol >= 0, balCol >= 0).count { it }
        return if (matchedCount >= 2 && (debitCol >= 0 || creditCol >= 0)) {
            ColumnProfile(
                dateCol = dateCol,
                debitCol = debitCol,
                creditCol = creditCol,
                balanceCol = balCol,
                dateX = dateX,
                debitX = debitX,
                creditX = creditX,
                balanceX = balX
            )
        } else {
            null
        }
    }

    private fun extractAmountsAndDirection(
        row: ParsedLineRow,
        rawDate: String,
        rawTime: String,
        profile: ColumnProfile,
        prevBalance: Double?,
        hintKind: ImportedAccountKind,
        isCsv: Boolean
    ): Triple<Double, Boolean, Double?>? {
        val cells = row.cells

        // 1. PDF X-coordinate column alignment (handles omitted "0" / blank cells cleanly)
        if (!isCsv && row.cellCentersX.size == cells.size &&
            profile.debitX != null && profile.creditX != null
        ) {
            val anchored = extractByPdfColumnX(row, profile)
            if (anchored != null) return anchored
        }

        // 2. Index-based column alignment (exact for CSV or full-cell PDF rows)
        if (cells.size >= 3 && (profile.debitCol >= 0 || profile.creditCol >= 0) &&
            (isCsv || cells.size >= maxOf(profile.debitCol, profile.creditCol, profile.balanceCol) + 1)
        ) {
            val debitVal = cells.getOrNull(profile.debitCol)?.let(::parseSingleAmount) ?: 0.0
            val creditVal = cells.getOrNull(profile.creditCol)?.let(::parseSingleAmount) ?: 0.0
            val balVal = cells.getOrNull(profile.balanceCol)?.let(::parseSingleAmount)
            if (debitVal > 0.0 && creditVal == 0.0) {
                return Triple(debitVal, true, balVal)
            }
            if (creditVal > 0.0 && debitVal == 0.0) {
                return Triple(creditVal, false, balVal)
            }
        }

        // 3. Fallback: strip date, time, and phone cleanly (never replace empty strings!)
        var cleaned = row.lineText
        if (rawDate.isNotEmpty()) cleaned = cleaned.replace(rawDate, " ")
        if (rawTime.isNotEmpty()) cleaned = cleaned.replace(rawTime, " ")
        cleaned = cleaned.replace(PHONE_REGEX, " ")

        val numbers = AMOUNT_REGEX.findAll(cleaned)
            .mapNotNull { m -> m.groupValues[1].replace(",", "").toDoubleOrNull() }
            .filter { !it.isNaN() && !it.isInfinite() && it >= 0.0 }
            .toList()

        if (numbers.isEmpty()) return null

        val hasDebitWord = containsAnyKeyword(cleaned, DEBIT_TOKEN_REGEXES)
        val hasCreditWord = containsAnyKeyword(cleaned, CREDIT_TOKEN_REGEXES)

        return when {
            numbers.size >= 3 -> {
                val first = numbers[numbers.size - 3]
                val second = numbers[numbers.size - 2]
                val bal = numbers.last()
                when {
                    first > 0.0 && second == 0.0 -> Triple(first, true, bal)
                    second > 0.0 && first == 0.0 -> Triple(second, false, bal)
                    first > 0.0 -> Triple(first, !hasCreditWord, bal)
                    second > 0.0 -> Triple(second, false, bal)
                    else -> null
                }
            }
            numbers.size == 2 -> {
                val amt = numbers[0]
                val bal = numbers[1]
                if (amt <= 0.0) return null
                val isDebit = when {
                    hasDebitWord && !hasCreditWord -> true
                    hasCreditWord && !hasDebitWord -> false
                    prevBalance != null && abs((prevBalance + amt) - bal) < 1.5 -> true
                    prevBalance != null && abs((prevBalance - amt) - bal) < 1.5 -> false
                    else -> hintKind == ImportedAccountKind.CUSTOMER
                }
                Triple(amt, isDebit, bal)
            }
            else -> {
                val amt = numbers[0]
                if (amt <= 0.0) return null
                val isDebit = when {
                    hasCreditWord && !hasDebitWord -> false
                    hasDebitWord && !hasCreditWord -> true
                    else -> true
                }
                Triple(amt, isDebit, null)
            }
        }
    }

    private fun extractByPdfColumnX(
        row: ParsedLineRow,
        profile: ColumnProfile
    ): Triple<Double, Boolean, Double?>? {
        val debitX = profile.debitX ?: return null
        val creditX = profile.creditX ?: return null
        val balX = profile.balanceX
        val maxDist = (abs(creditX - debitX) * 0.65f).coerceIn(45f, 110f)

        var debitVal = 0.0
        var creditVal = 0.0
        var balVal: Double? = null

        val targets = buildList {
            add("DEBIT" to debitX)
            add("CREDIT" to creditX)
            if (balX != null) add("BAL" to balX)
        }

        row.cells.forEachIndexed { i, cell ->
            if (DATE_REGEX.containsMatchIn(cell) || PHONE_REGEX.containsMatchIn(cell)) return@forEachIndexed
            val amt = parsePureAmountCell(cell) ?: return@forEachIndexed
            val cx = row.cellCentersX[i]
            val nearest = targets.minByOrNull { abs(it.second - cx) } ?: return@forEachIndexed
            if (abs(nearest.second - cx) > maxDist) return@forEachIndexed
            when (nearest.first) {
                "DEBIT" -> debitVal = amt
                "CREDIT" -> creditVal = amt
                "BAL" -> balVal = amt
            }
        }

        return when {
            debitVal > 0.0 && creditVal == 0.0 -> Triple(debitVal, true, balVal)
            creditVal > 0.0 && debitVal == 0.0 -> Triple(creditVal, false, balVal)
            else -> null
        }
    }

    private fun parsePureAmountCell(cell: String): Double? {
        val cleaned = cell.replace(PHONE_REGEX, "").trim()
        if (cleaned.isEmpty() || cleaned == "-" || cleaned == "--") return 0.0
        val stripped = cleaned
            .replace(Regex("(?:Rs\\.?|PKR|₨|Dr|Cr|\\(|\\))", RegexOption.IGNORE_CASE), "")
            .trim()
        if (!Regex("^[0-9]{1,3}(?:,[0-9]{2,3})+(?:\\.[0-9]{1,2})?$|^[0-9]+(?:\\.[0-9]{1,2})?$").matches(stripped)) {
            return null
        }
        return stripped.replace(",", "").toDoubleOrNull()
    }

    private fun parseSingleAmount(cell: String): Double? {
        val cleaned = cell.replace(PHONE_REGEX, "").trim()
        if (cleaned.isEmpty() || cleaned == "-" || cleaned == "--") return 0.0
        val m = AMOUNT_REGEX.find(cleaned) ?: return null
        return m.groupValues[1].replace(",", "").toDoubleOrNull()
    }

    private fun extractNoteFromLine(
        rawLine: String,
        rawDate: String,
        rawTime: String,
        phone: String
    ): String {
        var res = rawLine
        if (rawDate.isNotEmpty()) res = res.replace(rawDate, " ")
        if (rawTime.isNotEmpty()) res = res.replace(rawTime, " ")
        if (phone.isNotEmpty()) res = res.replace(phone, " ")
        return res
            .replace(AMOUNT_REGEX, " ")
            .replace("|", " ")
            .replace(Regex("\\s{2,}"), " ")
            .trim(' ', '-', ',', ':', '|')
    }

    private fun splitCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        for (c in line) {
            when {
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> {
                    out += sb.toString().trim()
                    sb.setLength(0)
                }
                else -> sb.append(c)
            }
        }
        out += sb.toString().trim()
        return out
    }

    private fun normalizeDateTime(rawDate: String, rawTime: String, offsetIndex: Int): Pair<String, Long> {
        val isoFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val cleanDate = rawDate.replace(",", " ").replace(Regex("\\s+"), " ").trim()
        val formats = listOf(
            "yyyy-MM-dd", "yyyy/MM/dd",
            "dd/MM/yyyy", "dd-MM-yyyy", "dd.MM.yyyy",
            "dd/MM/yy", "dd-MM-yy",
            "dd MMM yyyy", "dd-MMM-yyyy", "dd MMM yy", "dd-MMM-yy",
            "MMM dd yyyy"
        )
        val parsedDate = formats.firstNotNullOfOrNull { pattern ->
            runCatching {
                SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(cleanDate)
            }.getOrNull()
        }
        val cal = Calendar.getInstance()
        if (parsedDate != null) {
            cal.time = parsedDate
            if (cal.get(Calendar.YEAR) < 100) {
                cal.add(Calendar.YEAR, 2000)
            }
        }
        val timeParts = rawTime.replace(Regex("[APMapm\\s]"), "").split(":")
        if (timeParts.size >= 2) {
            var h = timeParts[0].toIntOrNull()?.coerceIn(0, 23) ?: 12
            val m = timeParts[1].toIntOrNull()?.coerceIn(0, 59) ?: 0
            if ("pm" in rawTime.lowercase(Locale.ROOT) && h in 1..11) h += 12
            if ("am" in rawTime.lowercase(Locale.ROOT) && h == 12) h = 0
            cal.set(Calendar.HOUR_OF_DAY, h)
            cal.set(Calendar.MINUTE, m)
        } else {
            cal.set(Calendar.HOUR_OF_DAY, 12)
            cal.set(Calendar.MINUTE, (offsetIndex / 60) % 60)
        }
        cal.set(Calendar.SECOND, offsetIndex % 60)
        cal.set(Calendar.MILLISECOND, 0)
        return isoFormatter.format(cal.time) to cal.timeInMillis
    }
}
