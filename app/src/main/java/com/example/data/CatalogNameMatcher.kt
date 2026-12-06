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

/**
 * Canonicalizes Kiryana & POS product names so word-order permutations
 * (e.g. "چاول ادواڑ" vs "ادواڑ چاول", "لوکل آئل" vs "آئل لوکل"),
 * Arabic/Urdu Unicode glyph variants, and extra spacing/joiners are recognized
 * as the same product, while preserving numeric quantities/sizes (e.g. "10" vs "20", "1.5" vs "1").
 */
object CatalogNameMatcher {

    private val URDU_ENGLISH_STOP_TOKENS = setOf(
        "کا", "کی", "کے", "کو", "والا", "والی", "والے", "خالص", "دیسی",
        "the", "of", "and", "or", "pure", "pack", "packet", "pouch", "bag"
    )

    private val DIACRITICS_REGEX = Regex("[\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
    private val PUNCTUATION_BETWEEN_NON_DIGITS = Regex("(?<!\\d)\\.(?!\\d)|[,،؛:!?()\\[\\]{}/\\\\\\-–—_+*\"'`~]+")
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
                '\u0679' -> '\u0679'                               // ٹ keep
                else -> ch
            }
            sb.append(mapped)
        }
        return DIACRITICS_REGEX.replace(sb.toString(), "")
            .let { PUNCTUATION_BETWEEN_NON_DIGITS.replace(it, " ") }
            .let { WHITESPACE_REGEX.replace(it, " ").trim() }
    }

    /**
     * Order-independent token list for comparison.
     * Example:
     *   "چاول ادواڑ" -> ["ادواڑ", "چاول"]
     *   "ادواڑ چاول" -> ["ادواڑ", "چاول"]
     *   "لوکل آئل"   -> ["ایل", "لوکل"]
     *   "آئل لوکل"   -> ["ایل", "لوکل"]
     */
    fun canonicalTokens(input: String): List<String> {
        val norm = normalizeRawText(input)
        if (norm.isBlank()) return emptyList()
        val rawTokens = norm.split(' ').filter { it.isNotBlank() }
        val filtered = rawTokens.filter { it !in URDU_ENGLISH_STOP_TOKENS }
        return (if (filtered.isNotEmpty()) filtered else rawTokens).sorted()
    }

    fun canonicalSignature(input: String): String {
        val tokens = canonicalTokens(input)
        return if (tokens.isEmpty()) "" else tokens.joinToString("|")
    }

    fun joinedSignature(input: String): String {
        val norm = normalizeRawText(input)
        return norm.replace(" ", "")
    }

    /**
     * Extracts numeric size tokens (e.g. "10", "20", "1.5", "250") so items of different sizes
     * never falsely collide (e.g. "10kg Atta" vs "20kg Atta").
     */
    private fun numericTokens(input: String): Set<String> =
        Regex("\\d+(?:\\.\\d+)?").findAll(input).map { it.value }.toSet()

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
