package com.example.data

import com.example.i18n.AppLanguage
import com.example.i18n.pick
import java.util.Locale

class DuplicateCatalogItemException(
    val existingProductId: String,
    val existingNameUrdu: String,
    val existingNameEnglish: String,
    val messageUrdu: String,
    val messageEnglish: String
) : IllegalArgumentException(messageEnglish) {
    fun localizedMessageFor(language: AppLanguage): String =
        language.pick(messageUrdu, messageEnglish)
}

data class CatalogSaveOutcome(
    val productId: String,
    val mergedIntoExisting: Boolean,
    val mergedNameUrdu: String,
    val mergedNameEnglish: String
)

data class CatalogMergeReport(
    val mergedCount: Int = 0,
    val idRemap: Map<String, String> = emptyMap()
)

/**
 * Canonicalizes Kiryana & POS product names so word-order permutations
 * (e.g. "چاول ادواڑ" vs "ادواڑ چاول", "لوکل آئل" vs "آئل لوکل"),
 * Arabic/Urdu Unicode glyph variants, and extra spacing/joiners are recognized
 * as the same product, while preserving numeric quantities/sizes (e.g. "10" vs "20", "1.5" vs "1").
 */
object CatalogNameMatcher {

    private val URDU_ENGLISH_STOP_TOKENS = setOf(
        "اور", "و", "کا", "کی", "کے", "کو", "والا", "والی", "والے", "خالص",
        "پیک", "پیکٹ", "پاؤچ", "تھیلا", "عدد",
        "the", "of", "and", "or", "with", "pure", "pack", "packet", "pouch", "bag", "pc", "pcs", "piece"
    )

    private val UNITARY_ONE_UNIT_REGEX = Regex(
        "(?<!\\d|\\.)1\\s*(?:کلو|لیٹر|عدد|پیک|kg|kilo|ltr|liter|litre|l|pc|pcs|piece|pack)(?![a-zA-Z0-9\\u0600-\\u06FF])"
    )
    private val DIGIT_TO_LETTER_REGEX = Regex("(\\d)([a-zA-Z\\u0600-\\u06FF])")
    private val LETTER_TO_DIGIT_REGEX = Regex("([a-zA-Z\\u0600-\\u06FF])(\\d)")
    private val DIACRITICS_REGEX = Regex("[\u064B-\u065F\u0670\u06D6-\u06ED\u0640\u200D\u200E\u200F\u061C]")
    private val PUNCTUATION_BETWEEN_NON_DIGITS = Regex("(?<!\\d)\\.(?!\\d)|[,،؛:!?()\\[\\]{}/\\\\\\-–—_+*&\"'`~]+")
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun normalizeRawText(input: String): String {
        if (input.isBlank()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input.trim().lowercase(Locale.US)) {
            val mapped = when (ch) {
                '\u0622', '\u0623', '\u0625', '\u0671' -> '\u0627' // آ أ إ ٱ -> ا
                '\u064A', '\u0649', '\u0626', '\u06CD' -> '\u06CC' // ي ى ئ ۍ -> ی
                '\u0643', '\u06AA' -> '\u06A9'                     // ك ک
                '\u0629', '\u0647', '\u06C0', '\u06C2' -> '\u06C1' // ة ه ۀ ۂ -> ہ
                '\u0624' -> '\u0648'                               // ؤ -> و
                '\u200C' -> ' '                                    // ZWNJ -> space
                '\u0679' -> '\u0679'                               // ٹ keep
                else -> ch
            }
            sb.append(mapped)
        }
        return DIACRITICS_REGEX.replace(sb.toString(), "")
            .let { PUNCTUATION_BETWEEN_NON_DIGITS.replace(it, " ") }
            .let { DIGIT_TO_LETTER_REGEX.replace(it, "$1 $2") }
            .let { LETTER_TO_DIGIT_REGEX.replace(it, "$1 $2") }
            .replace("chilli", "chili")
            .replace("litre", "liter")
            .let { WHITESPACE_REGEX.replace(it, " ").trim() }
    }

    private fun stripUnitaryPackSuffix(normalized: String): String =
        UNITARY_ONE_UNIT_REGEX.replace(normalized, " ")
            .let { WHITESPACE_REGEX.replace(it, " ").trim() }

    /**
     * Order-independent token list for comparison.
     * Example:
     *   "چاول ادواڑ" -> ["ادواڑ", "چاول"]
     *   "ادواڑ چاول" -> ["ادواڑ", "چاول"]
     *   "لوکل آئل"   -> ["ایل", "لوکل"]
     *   "آئل لوکل"   -> ["ایل", "لوکل"]
     *   "آئل اور چاول" vs "چاول اور آئل" -> ["ایل", "چاول"]
     *   "لوکل بناسپتی گھی (1 کلو)" vs "گھی لوکل" -> ["لوکل", "گھی"]
     */
    fun canonicalTokens(input: String): List<String> {
        val norm = stripUnitaryPackSuffix(normalizeRawText(input))
        if (norm.isBlank()) return emptyList()
        val rawTokens = norm.split(' ').filter { it.isNotBlank() }
        val tokenSet = rawTokens.toSet()
        val hasGhee = "گھی" in tokenSet || "ghee" in tokenSet
        val hasOil = "ایل" in tokenSet || "تیل" in tokenSet || "oil" in tokenSet
        val filtered = rawTokens.filter { token ->
            if (token in URDU_ENGLISH_STOP_TOKENS) return@filter false
            if (hasGhee && (token == "بناسپتی" || token == "banaspati")) return@filter false
            if (hasOil && (token == "کوکنگ" || token == "cooking")) return@filter false
            true
        }
        return (if (filtered.isNotEmpty()) filtered else rawTokens).sorted()
    }

    fun canonicalSignature(input: String): String {
        val tokens = canonicalTokens(input)
        return if (tokens.isEmpty()) "" else tokens.joinToString("|")
    }

    fun joinedSignature(input: String): String {
        val tokens = canonicalTokens(input)
        return tokens.joinToString("")
    }

    /**
     * Extracts numeric size tokens (e.g. "10", "20", "1.5", "250") after ignoring unitary "1 kg/L"
     * so items of different sizes never falsely collide (e.g. "10kg Atta" vs "20kg Atta", "1.5L" vs "1L").
     */
    private fun numericTokens(input: String): Set<String> =
        Regex("\\d+(?:\\.\\d+)?")
            .findAll(stripUnitaryPackSuffix(input))
            .map { it.value }
            .toSet()

    fun namesRepresentSameItem(first: String, second: String): Boolean {
        val normA = normalizeRawText(first)
        val normB = normalizeRawText(second)
        if (normA.isBlank() || normB.isBlank()) return false
        if (normA == normB) return true

        val numsA = numericTokens(normA)
        val numsB = numericTokens(normB)
        if (numsA != numsB) return false

        val sigA = canonicalSignature(normA)
        val sigB = canonicalSignature(normB)
        if (sigA.isNotBlank() && sigA == sigB) return true

        // Handle missing space vs spaced (e.g., "چاولادواڑ" vs "چاول ادواڑ")
        val joinedA = joinedSignature(normA)
        val joinedB = joinedSignature(normB)
        return joinedA.isNotBlank() && joinedA == joinedB
    }

    fun productsRepresentSameItem(
        firstId: String,
        firstUrdu: String,
        firstEnglish: String,
        secondId: String,
        secondUrdu: String,
        secondEnglish: String
    ): Boolean {
        if (firstId.isNotBlank() && secondId.isNotBlank()) {
            if (firstId == secondId) return true
            if (ShopRepository.RATION_TO_PRODUCT_ID_ALIAS[firstId] == secondId ||
                ShopRepository.RATION_TO_PRODUCT_ID_ALIAS[secondId] == firstId
            ) {
                return true
            }
        }
        return namesRepresentSameItem(firstUrdu, secondUrdu) ||
            namesRepresentSameItem(firstEnglish, secondEnglish) ||
            namesRepresentSameItem(firstUrdu, secondEnglish) ||
            namesRepresentSameItem(firstEnglish, secondUrdu)
    }

    fun findDuplicateProduct(
        products: List<Product>,
        candidateUrdu: String,
        candidateEnglish: String,
        excludeId: String? = null
    ): Product? {
        val cleanUrdu = candidateUrdu.trim()
        val cleanEnglish = candidateEnglish.trim()
        if (cleanUrdu.isBlank() && cleanEnglish.isBlank()) return null

        val excludedIds = buildSet {
            if (!excludeId.isNullOrBlank()) {
                add(excludeId)
                ShopRepository.RATION_TO_PRODUCT_ID_ALIAS[excludeId]?.let { add(it) }
                ShopRepository.PRODUCT_TO_RATION_ID_ALIASES[excludeId]?.forEach { add(it) }
            }
        }

        return products.firstOrNull { prod ->
            if (prod.id in excludedIds) return@firstOrNull false
            val matchesUrdu = cleanUrdu.isNotBlank() && (
                namesRepresentSameItem(cleanUrdu, prod.nameUrdu) ||
                    namesRepresentSameItem(cleanUrdu, prod.nameEnglish)
                )
            val matchesEng = cleanEnglish.isNotBlank() && (
                namesRepresentSameItem(cleanEnglish, prod.nameEnglish) ||
                    namesRepresentSameItem(cleanEnglish, prod.nameUrdu)
                )
            matchesUrdu || matchesEng
        }
    }

    fun findDuplicateRationItem(
        items: List<RationCardItem>,
        candidateUrdu: String,
        candidateEnglish: String,
        excludeId: String? = null
    ): RationCardItem? {
        val cleanUrdu = candidateUrdu.trim()
        val cleanEnglish = candidateEnglish.trim()
        if (cleanUrdu.isBlank() && cleanEnglish.isBlank()) return null

        val excludedIds = buildSet {
            if (!excludeId.isNullOrBlank()) {
                add(excludeId)
                ShopRepository.RATION_TO_PRODUCT_ID_ALIAS[excludeId]?.let { add(it) }
                ShopRepository.PRODUCT_TO_RATION_ID_ALIASES[excludeId]?.forEach { add(it) }
            }
        }

        return items.firstOrNull { item ->
            if (item.id in excludedIds) return@firstOrNull false
            val matchesUrdu = cleanUrdu.isNotBlank() && (
                namesRepresentSameItem(cleanUrdu, item.nameUrdu) ||
                    namesRepresentSameItem(cleanUrdu, item.nameEnglish)
                )
            val matchesEng = cleanEnglish.isNotBlank() && (
                namesRepresentSameItem(cleanEnglish, item.nameEnglish) ||
                    namesRepresentSameItem(cleanEnglish, item.nameUrdu)
                )
            matchesUrdu || matchesEng
        }
    }
}
