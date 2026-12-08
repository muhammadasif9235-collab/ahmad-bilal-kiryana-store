package com.example.data

import java.util.Locale

/**
 * Automatically converts Urdu Kiryana product names, brands, and customer/shop names
 * into accurate, readable Roman Urdu / standard English-loanword spellings in real time
 * without corrupting words via mid-word substring replacement.
 */
object UrduEnglishTransliterator {

    private val PHRASE_DICTIONARY: List<Pair<String, String>> = listOf(
        // Multi-word Kiryana & Grocery Phrases (matched longest-first on whole word boundaries)
        "گندم کا آٹا" to "Gandum Ka Atta",
        "کھلا چکی آٹا" to "Khula Chakki Atta",
        "چکی کا آٹا" to "Chakki Ka Atta",
        "چکی آٹا" to "Chakki Atta",
        "فائن آٹا" to "Fine Atta",
        "سفید آٹا" to "Safaid Atta",
        "سپر کرنل" to "Super Kernel",
        "کرنل باسمتی" to "Kernel Basmati",
        "باسمتی چاول" to "Basmati Chawal",
        "سیلا چاول" to "Sella Chawal",
        "ٹوٹا چاول" to "Tota Chawal",
        "ادواڑ چاول" to "Adwar Chawal",
        "دال چنا" to "Daal Chana",
        "دال مسور" to "Daal Masoor",
        "دال مونگ" to "Daal Moong",
        "دال ماش" to "Daal Mash",
        "دال ارہر" to "Daal Arhar",
        "سفید چنا" to "Safaid Chana",
        "کالا چنا" to "Kala Chana",
        "لال لوبیا" to "Lal Lobia",
        "سفید لوبیا" to "Safaid Lobia",
        "کوکنگ آئل" to "Cooking Oil",
        "بناسپتی گھی" to "Banaspati Ghee",
        "دیسی گھی" to "Desi Ghee",
        "دیسی گڑ" to "Desi Gur",
        "دیسی شکر" to "Desi Shakkar",
        "گرم مصالحہ" to "Garam Masala",
        "لال مرچ" to "Lal Mirch",
        "کالی مرچ" to "Kali Mirch",
        "ثابت دھنیا" to "Sabut Dhaniya",
        "پسا دھنیا" to "Pisa Dhaniya",
        "پیسا دھنیا" to "Pisa Dhaniya",
        "ثابت زیرہ" to "Sabut Zeera",
        "سفید زیرہ" to "Safaid Zeera",
        "کالا زیرہ" to "Kala Zeera",
        "کالا نمک" to "Kala Namak",
        "واشنگ پاؤڈر" to "Washing Powder",
        "روح افزا" to "Rooh Afza",
        "جام شیری" to "Jam-e-Shirin",
        "جام شیریں" to "Jam-e-Shirin",
        "مکس اچار" to "Mix Achar",
        "ٹوتھ پیسٹ" to "Toothpaste",
        "سوکھا دودھ" to "Sookha Doodh",
        "ٹی وائٹنر" to "Tea Whitener",
        "ڈبل روٹی" to "Double Roti",
        "موم بتی" to "Mom Batti",
        "آلو بخارا" to "Aloo Bukhara",
        "مونگ پھلی" to "Moong Phali",
        "ہول سیل" to "Wholesale",
        "سرف ایکسل" to "Surf Excel",
        "ہیڈ اینڈ شولڈرز" to "Head & Shoulders",
        "کلوز اپ" to "Close Up",
        "ایوری ڈے" to "Everyday",
        "ملک پیک" to "MilkPak",
        "کولا نیکسٹ" to "Cola Next",
        "کوکا کولا" to "Coca Cola",
        "ماؤنٹین ڈیو" to "Mountain Dew",
        "سیون اپ" to "7Up",
        "منرل واٹر" to "Mineral Water",
        "گلاب جامن" to "Gulab Jamun",
        "رس گلہ" to "Rasgulla",
        "دہی بھلے" to "Dahi Bhallay",
        "چائے پتی" to "Chai Patti",
        "چائے کی پتی" to "Chai Ki Patti"
    ).sortedByDescending { it.first.length }

    private val WORD_LEXICON: Map<String, String> = mapOf(
        // Brands & Loanwords
        "صوفی" to "Sufi",
        "میزان" to "Meezan",
        "ڈالڈا" to "Dalda",
        "حبیب" to "Habib",
        "کسان" to "Kisan",
        "کشمیر" to "Kashmir",
        "اولپرز" to "Olpers",
        "نیڈو" to "Nido",
        "نیسلے" to "Nestle",
        "ٹپال" to "Tapal",
        "دانیدار" to "Danedar",
        "لپٹن" to "Lipton",
        "سپریم" to "Supreme",
        "شان" to "Shan",
        "نیشنل" to "National",
        "مہران" to "Mehran",
        "کنور" to "Knorr",
        "میگی" to "Maggi",
        "رفحان" to "Rafhan",
        "گورمے" to "Gourmet",
        "پیپسی" to "Pepsi",
        "سپرائٹ" to "Sprite",
        "فانٹا" to "Fanta",
        "مرنڈا" to "Mirinda",
        "لکس" to "Lux",
        "سیف" to "Safe",
        "سیفگارڈ" to "Safeguard",
        "ڈیٹول" to "Dettol",
        "لائف بوائے" to "Lifebuoy",
        "سن سلک" to "Sunsilk",
        "کولگیٹ" to "Colgate",
        "ایریل" to "Ariel",
        "برائیٹ" to "Bright",
        "بونس" to "Bonus",
        "ٹائیڈ" to "Tide",
        "ہارپک" to "Harpic",
        "وم" to "Vim",
        "میکس" to "Max",

        // Common Kiryana Items in clean Roman Urdu / familiar English loanwords
        "آٹا" to "Atta",
        "گندم" to "Gandum",
        "میدہ" to "Maida",
        "سوجی" to "Suji",
        "چاول" to "Chawal",
        "چینی" to "Cheeni",
        "گڑ" to "Gur",
        "شکر" to "Shakkar",
        "دال" to "Daal",
        "دالیں" to "Daalen",
        "چنا" to "Chana",
        "مسور" to "Masoor",
        "مونگ" to "Moong",
        "ماش" to "Mash",
        "ارہر" to "Arhar",
        "لوبیا" to "Lobia",
        "بیسن" to "Besan",
        "گھی" to "Ghee",
        "آئل" to "Oil",
        "تیل" to "Tail",
        "سرسوں" to "Sarson",
        "چائے" to "Chai",
        "پتی" to "Patti",
        "دودھ" to "Doodh",
        "دہی" to "Dahi",
        "مکھن" to "Makhan",
        "پنیر" to "Paneer",
        "ملائی" to "Malai",
        "لسی" to "Lassi",
        "انڈے" to "Anday",
        "انڈا" to "Anda",
        "بریڈ" to "Bread",
        "روٹی" to "Roti",
        "رس" to "Rus",
        "پاپے" to "Papay",
        "بسکٹ" to "Biscuit",
        "کیک" to "Cake",
        "نمکو" to "Nimko",
        "چپس" to "Chips",
        "سلانٹی" to "Slanty",
        "پاپڑ" to "Papad",
        "ٹافی" to "Toffee",
        "چاکلیٹ" to "Chocolate",
        "جام" to "Jam",
        "شہد" to "Shahad",
        "کیچپ" to "Ketchup",
        "مایونیز" to "Mayonnaise",
        "سرکہ" to "Sirka",
        "اچار" to "Achar",
        "شربت" to "Sharbat",
        "میکرونی" to "Macaroni",
        "پاستا" to "Pasta",
        "نوڈلز" to "Noodles",
        "سویاں" to "Sawaiyan",
        "مرچ" to "Mirch",
        "مرچیں" to "Mirchen",
        "ہلدی" to "Haldi",
        "نمک" to "Namak",
        "دھنیا" to "Dhaniya",
        "زیرہ" to "Zeera",
        "لونگ" to "Laung",
        "دارچینی" to "Darchini",
        "الائچی" to "Elaichi",
        "اجوائن" to "Ajwain",
        "کلونجی" to "Kalonji",
        "سونف" to "Saunf",
        "میتھی" to "Methi",
        "املی" to "Imli",
        "بادام" to "Badam",
        "پستہ" to "Pista",
        "کاجو" to "Kaju",
        "اخروٹ" to "Akhrot",
        "کشمش" to "Kishmish",
        "کھجور" to "Khajoor",
        "صابن" to "Sabun",
        "شیمپو" to "Shampoo",
        "سرف" to "Surf",
        "فنائل" to "Phenyl",
        "ماچس" to "Machis",
        "سیل" to "Cell",
        "شاپر" to "Shopper",
        "تھیلا" to "Thaila",
        "پیکٹ" to "Packet",
        "ڈبہ" to "Dabba",
        "بوتل" to "Botal",
        "پانی" to "Pani",
        "برف" to "Baraf",
        "گوشت" to "Gosht",
        "مرغی" to "Murghi",
        "چکن" to "Chicken",
        "برائلر" to "Broiler",
        "مچھلی" to "Machli",
        "آلو" to "Aloo",
        "پیاز" to "Pyaz",
        "ٹماٹر" to "Tamatar",
        "لہسن" to "Lehsan",
        "ادرک" to "Adrak",
        "لیموں" to "Leemu",
        "سبزی" to "Sabzi",
        "فروٹ" to "Fruit",
        "کیلا" to "Kela",
        "سیب" to "Saib",
        "آم" to "Aam",
        "کھویا" to "Khoya",
        "برفی" to "Barfi",
        "جلیبی" to "Jalebi",
        "سموسہ" to "Samosa",
        "پکوڑا" to "Pakora",
        "بریانی" to "Biryani",
        "مصالحہ" to "Masala",
        "تیار" to "Taiyar",

        // Units & Descriptors
        "کلو" to "kg",
        "گرام" to "g",
        "لیٹر" to "Ltr",
        "درجن" to "Dozen",
        "عدد" to "Pcs",
        "چھوٹا" to "Chota",
        "چھوٹی" to "Choti",
        "بڑا" to "Bara",
        "بڑی" to "Bari",
        "درمیانہ" to "Darmiyana",
        "سفید" to "Safaid",
        "کالا" to "Kala",
        "کالی" to "Kali",
        "لال" to "Lal",
        "پیلا" to "Peela",
        "سبز" to "Sabz",
        "ہرا" to "Hara",
        "نیلا" to "Neela",
        "دیسی" to "Desi",
        "خالص" to "Khalis",
        "کھلا" to "Khula",
        "تازہ" to "Taza",
        "نیا" to "Naya",
        "پرانا" to "Purana",
        "پیک" to "Pack",
        "سپر" to "Super",
        "کرنل" to "Kernel",
        "باسمتی" to "Basmati",
        "کائنات" to "Kainat",
        "سیلا" to "Sella",
        "ٹوٹا" to "Tota",
        "ادواڑ" to "Adwar",
        "لوکل" to "Local",
        "فائن" to "Fine",
        "ثابت" to "Sabut",
        "پسا" to "Pisa",
        "پیسا" to "Pisa",
        "دھلی" to "Dhuli",
        "چھلکا" to "Chilka",
        "گرم" to "Garam",
        "میٹھا" to "Meetha",
        "نمکین" to "Namkeen",
        "اور" to "Aur",
        "کا" to "Ka",
        "کی" to "Ki",
        "کے" to "Ke",

        // Common Pakistani Proper & Shop Names
        "احمد" to "Ahmad",
        "محمد" to "Muhammad",
        "علی" to "Ali",
        "بلال" to "Bilal",
        "عمران" to "Imran",
        "عثمان" to "Usman",
        "عمر" to "Umar",
        "عابد" to "Abid",
        "عادل" to "Adil",
        "عامر" to "Amir",
        "طارق" to "Tariq",
        "خالد" to "Khalid",
        "طاہر" to "Tahir",
        "شاہد" to "Shahid",
        "ساجد" to "Sajid",
        "ماجد" to "Majid",
        "واجد" to "Wajid",
        "زاہد" to "Zahid",
        "ناصر" to "Nasir",
        "یاسر" to "Yasir",
        "اقبال" to "Iqbal",
        "اعجاز" to "Ijaz",
        "اکرام" to "Ikram",
        "عرفان" to "Irfan",
        "رضوان" to "Rizwan",
        "ذیشان" to "Zeeshan",
        "آصف" to "Asif",
        "یوسف" to "Yousaf",
        "یونس" to "Younas",
        "داؤد" to "Dawood",
        "داود" to "Dawood",
        "شعیب" to "Shoaib",
        "زوہیب" to "Zohaib",
        "بشیر" to "Basheer",
        "کریم" to "Kareem",
        "وسیم" to "Waseem",
        "کریانہ" to "Kiryana",
        "اسٹور" to "Store",
        "سٹور" to "Store",
        "بیکری" to "Bakery",
        "سویٹس" to "Sweets",
        "میڈیکل" to "Medical",
        "پارس" to "Paras"
    )

    private val DIACRITICS = setOf(
        '\u064E', // Zabar
        '\u064F', // Pesh
        '\u0650', // Zer
        '\u0651', // Tashdeed
        '\u0652', // Sukoon
        '\u0670', // Khari zabar
        '\u0654', '\u0655', '\u0656', '\u0657'
    )

    private val VOWEL_CHARS = setOf('ا', 'آ', 'و', 'ی', 'ے', 'ئ')

    private val ASPIRABLE_BASES: Map<Char, String> = mapOf(
        'ب' to "bh",
        'پ' to "ph",
        'ت' to "th",
        'ٹ' to "th",
        'ج' to "jh",
        'چ' to "ch",
        'د' to "dh",
        'ڈ' to "dh",
        'ڑ' to "rh",
        'ک' to "kh",
        'گ' to "gh",
        'ل' to "lh",
        'م' to "mh",
        'ن' to "nh",
        'س' to "sh",
        'ش' to "sh"
    )

    private val CONSONANT_BASE: Map<Char, String> = mapOf(
        'ب' to "b", 'پ' to "p", 'ت' to "t", 'ٹ' to "t", 'ث' to "s",
        'ج' to "j", 'چ' to "ch", 'ح' to "h", 'خ' to "kh",
        'د' to "d", 'ڈ' to "d", 'ذ' to "z", 'ر' to "r", 'ڑ' to "r",
        'ز' to "z", 'ژ' to "zh", 'س' to "s", 'ش' to "sh",
        'ص' to "s", 'ض' to "z", 'ط' to "t", 'ظ' to "z",
        'غ' to "gh", 'ف' to "f", 'ق' to "q", 'ک' to "k", 'گ' to "g",
        'ل' to "l", 'م' to "m", 'ن' to "n", 'ں' to "n", 'ھ' to "h"
    )

    private val URDU_DIGITS: Map<Char, Char> = mapOf(
        '۰' to '0', '۱' to '1', '۲' to '2', '۳' to '3', '۴' to '4',
        '۵' to '5', '۶' to '6', '۷' to '7', '۸' to '8', '۹' to '9',
        '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
        '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9'
    )

    private val UNIT_LOWER_WORDS = setOf("kg", "g", "ltr", "ml", "pcs", "pc")
    private val NON_CAP_JOINERS = setOf("of", "and", "or", "for")

    /**
     * Converts Urdu text into clean Title Case Roman-Urdu / familiar loanwords.
     * Never breaks words with partial mid-word dictionary replacements.
     */
    fun transliterateOrTranslate(urduText: String): String {
        val trimmed = urduText.trim()
        if (trimmed.isBlank()) return ""

        val hasUrdu = trimmed.any { it in '\u0600'..'\u06FF' }
        if (!hasUrdu) return trimmed

        var working = normalizeUrduInput(trimmed)

        // 1. Replace multi-word phrases ONLY on whole-word boundaries
        for ((phrase, roman) in PHRASE_DICTIONARY) {
            val regex = Regex("(?<![\\u0600-\\u06FF])${Regex.escape(phrase)}(?![\\u0600-\\u06FF])")
            if (regex.containsMatchIn(working)) {
                working = regex.replace(working) { " $roman " }
            }
        }

        // 2. Process whitespace-delimited tokens cleanly
        val tokens = working.split("\\s+".toRegex()).filter { it.isNotBlank() }
        val outWords = ArrayList<String>(tokens.size)

        for (token in tokens) {
            if (token.none { it in '\u0600'..'\u06FF' }) {
                outWords += token
                continue
            }

            val wordOnly = stripUrduDiacritics(token)
            val exactLexicon = WORD_LEXICON[wordOnly]
            if (exactLexicon != null) {
                outWords += exactLexicon
                continue
            }

            // Separate leading/trailing punctuation if attached to an Urdu word (e.g. "(بشیر)")
            val punctMatch = Regex("^([^\\u0600-\\u06FF0-9]*)([\\u0600-\\u06FF]+(?:[\\u064B-\\u065F\\u0670]*[\\u0600-\\u06FF]+)*)([^\\u0600-\\u06FF0-9]*)$").find(token)
            if (punctMatch != null) {
                val prefix = punctMatch.groupValues[1]
                val core = punctMatch.groupValues[2]
                val suffix = punctMatch.groupValues[3]
                val coreClean = stripUrduDiacritics(core)
                val coreMapped = WORD_LEXICON[coreClean] ?: transliterateSingleUrduWord(core)
                outWords += "$prefix$coreMapped$suffix"
            } else {
                outWords += transliterateSingleUrduWord(token)
            }
        }

        return outWords
            .joinToString(" ")
            .replace("\\s+".toRegex(), " ")
            .trim()
            .split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { w -> formatWordCase(w) }
    }

    private fun normalizeUrduInput(input: String): String {
        val sb = StringBuilder(input.length + 8)
        for (ch in input) {
            val mapped = when (ch) {
                in URDU_DIGITS -> URDU_DIGITS[ch]!!
                '\u0623', '\u0625', '\u0671' -> 'ا'
                '\u064A', '\u0649', '\u06CD' -> 'ی'
                '\u0643', '\u06AA' -> 'ک'
                '\u0629', '\u0647', '\u06C0', '\u06C2' -> 'ہ'
                '\u0624' -> 'و'
                '\u200C' -> ' ' // ZWNJ as boundary
                '\u200D', '\u200E', '\u200F', '\u061C', '\u0640' -> continue
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString()
            .replace(Regex("(\\d)([\\u0600-\\u06FF])"), "$1 $2")
            .replace(Regex("([\\u0600-\\u06FF])(\\d)"), "$1 $2")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun stripUrduDiacritics(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            if (ch !in DIACRITICS) sb.append(ch)
        }
        return sb.toString()
    }

    /**
     * Phonetic syllable-aware Urdu-to-Roman-Urdu converter for arbitrary words/names.
     */
    private fun transliterateSingleUrduWord(rawWord: String): String {
        val letters = rawWord.toList()
        val units = mutableListOf<Pair<String, Char?>>() // (baseChars, diacriticHint)

        // Collapse consonant + 'ھ' aspirate digraphs and attach optional diacritics
        var i = 0
        while (i < letters.size) {
            val ch = letters[i]
            if (ch in DIACRITICS) {
                i++
                continue
            }
            if (ch in ASPIRABLE_BASES && i + 1 < letters.size && letters[i + 1] == 'ھ') {
                val baseStr = ASPIRABLE_BASES[ch]!!
                i += 2
                var dia: Char? = null
                while (i < letters.size && letters[i] in DIACRITICS) {
                    if (letters[i] in setOf('\u064E', '\u064F', '\u0650', '\u0651')) dia = letters[i]
                    i++
                }
                units += (baseStr to dia)
            } else {
                i++
                var dia: Char? = null
                while (i < letters.size && letters[i] in DIACRITICS) {
                    if (letters[i] in setOf('\u064E', '\u064F', '\u0650', '\u0651')) dia = letters[i]
                    i++
                }
                units += (ch.toString() to dia)
            }
        }

        if (units.isEmpty()) return ""

        val out = StringBuilder()
        var justHadVowel = false

        for (idx in units.indices) {
            val (sym, dia) = units[idx]
            val isFirst = idx == 0
            val isLast = idx == units.lastIndex
            val nextSym = units.getOrNull(idx + 1)?.first
            val prevSym = units.getOrNull(idx - 1)?.first

            fun isExplicitVowelSym(s: String?): Boolean {
                if (s == null || s.length != 1) return false
                return s[0] in VOWEL_CHARS
            }

            when {
                sym.length == 2 -> {
                    // Aspirated digraph (kh, gh, ch, bh, ph, th, dh, sh, jh...)
                    out.append(sym)
                    val explicitDiaVowel = when (dia) {
                        '\u0650' -> "i"
                        '\u064F' -> "u"
                        '\u064E' -> "a"
                        else -> null
                    }
                    if (explicitDiaVowel != null) {
                        out.append(explicitDiaVowel)
                        justHadVowel = true
                    } else if (!justHadVowel && !isLast && !isExplicitVowelSym(nextSym) && nextSym != "ہ") {
                        out.append('a')
                        justHadVowel = true
                    } else {
                        justHadVowel = false
                    }
                }

                sym == "آ" -> {
                    out.append(if (isFirst) "aa" else "a")
                    justHadVowel = true
                }

                sym == "ا" -> {
                    val v = when (dia) {
                        '\u064F' -> "u"
                        '\u0650' -> "i"
                        else -> "a"
                    }
                    out.append(v)
                    justHadVowel = true
                }

                sym == "ع" -> {
                    when {
                        isFirst -> {
                            val v = when (dia) {
                                '\u0650' -> "i"
                                '\u064F' -> "u"
                                else -> "a"
                            }
                            out.append(v)
                            justHadVowel = true
                        }
                        isExplicitVowelSym(nextSym) -> {
                            // e.g. سعید -> Saeed, نعیم -> Naeem (avoid extra 'a')
                            justHadVowel = false
                        }
                        else -> {
                            out.append('a')
                            justHadVowel = true
                        }
                    }
                }

                sym == "و" -> {
                    val nextIsVowel = isExplicitVowelSym(nextSym)
                    when {
                        isFirst -> {
                            out.append('w')
                            if (!nextIsVowel && !isLast) {
                                val v = if (dia == '\u0650') 'i' else 'a'
                                out.append(v)
                                justHadVowel = true
                            } else {
                                justHadVowel = false
                            }
                        }
                        nextSym == "ا" || nextSym == "آ" || nextSym == "ے" -> {
                            out.append('w')
                            justHadVowel = false
                        }
                        isLast -> {
                            out.append('o')
                            justHadVowel = true
                        }
                        idx == units.lastIndex - 1 && nextSym in setOf("ر", "ل", "د", "ن", "س", "ف", "ت", "ک") -> {
                            out.append("oo")
                            justHadVowel = true
                        }
                        else -> {
                            out.append('o')
                            justHadVowel = true
                        }
                    }
                }

                sym == "ی" -> {
                    val nextIsVowel = isExplicitVowelSym(nextSym)
                    when {
                        isFirst -> {
                            out.append('y')
                            if (!nextIsVowel && !isLast) {
                                out.append('a')
                                justHadVowel = true
                            } else {
                                justHadVowel = false
                            }
                        }
                        nextSym == "ا" || nextSym == "آ" || nextSym == "و" || nextSym == "ے" -> {
                            out.append('y')
                            justHadVowel = false
                        }
                        isLast -> {
                            out.append('i')
                            justHadVowel = true
                        }
                        idx == units.lastIndex - 1 -> {
                            // Long medial 'ee' before final consonant: کریم -> Kareem, بشیر -> Basheer
                            out.append("ee")
                            justHadVowel = true
                        }
                        else -> {
                            out.append('i')
                            justHadVowel = true
                        }
                    }
                }

                sym == "ے" -> {
                    if (isLast) {
                        out.append(if (prevSym == "ئ") "ye" else "ay")
                    } else {
                        out.append("e")
                    }
                    justHadVowel = true
                }

                sym == "ئ" -> {
                    if (nextSym != "ی" && nextSym != "ے") {
                        out.append('i')
                        justHadVowel = true
                    }
                }

                sym == "ء" -> {
                    // Glottal stop usually silent in Roman Urdu
                }

                sym == "ہ" -> {
                    when {
                        isLast && prevSym != null && prevSym != "ا" && prevSym != "آ" && prevSym != "و" -> {
                            // Final gol-he after consonant -> 'a': تازہ -> Taza, حمزہ -> Hamza
                            out.append('a')
                            justHadVowel = true
                        }
                        else -> {
                            out.append('h')
                            if (!isFirst && !justHadVowel && !isLast && !isExplicitVowelSym(nextSym)) {
                                out.append('a')
                                justHadVowel = true
                            } else {
                                justHadVowel = false
                            }
                        }
                    }
                }

                else -> {
                    val ch = sym[0]
                    val roman = CONSONANT_BASE[ch]
                    if (roman != null) {
                        out.append(roman)
                        if (dia == '\u0651' && roman.length == 1) {
                            // Tashdeed doubles single consonant letter
                            out.append(roman)
                        }
                        val explicitDiaVowel = when (dia) {
                            '\u0650' -> "i"
                            '\u064F' -> "u"
                            '\u064E' -> "a"
                            else -> null
                        }
                        val finalHeAfterThisConsonant = nextSym == "ہ" && idx + 1 == units.lastIndex
                        if (explicitDiaVowel != null) {
                            out.append(explicitDiaVowel)
                            justHadVowel = true
                        } else if (!justHadVowel &&
                            !isLast &&
                            !isExplicitVowelSym(nextSym) &&
                            !finalHeAfterThisConsonant &&
                            ch != 'ں'
                        ) {
                            out.append('a')
                            justHadVowel = true
                        } else {
                            justHadVowel = false
                        }
                    } else if (ch.isLetterOrDigit() || ch in ".-/()[]&") {
                        out.append(ch)
                        justHadVowel = false
                    }
                }
            }
        }

        return out.toString()
    }

    private fun formatWordCase(word: String): String {
        val lower = word.lowercase(Locale.ROOT)
        if (lower in UNIT_LOWER_WORDS) {
            return when (lower) {
                "ltr" -> "Ltr"
                "pcs" -> "Pcs"
                else -> lower
            }
        }
        if (lower in NON_CAP_JOINERS) return lower
        if (word.any { it.isUpperCase() } && word.any { it.isLowerCase() }) {
            // Preserve intentional mixed/camel case like MilkPak, Jam-e-Shirin, 7Up
            return word
        }
        return word.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString()
        }
    }
}
