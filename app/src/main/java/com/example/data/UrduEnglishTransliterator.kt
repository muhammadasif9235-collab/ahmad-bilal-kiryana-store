package com.example.data

import java.util.Locale

/**
 * Automatically translates or transliterates Urdu Kiryana & general grocery item names
 * into clean English/Roman-Urdu names in real time as the user types.
 */
object UrduEnglishTransliterator {

    private val DICTIONARY: List<Pair<String, String>> = listOf(
        // Common Multi-word & Compound Kiryana Items
        "گندم کا آٹا" to "Wheat Flour",
        "کھلا چکی آٹا" to "Chakki Atta",
        "چکی کا آٹا" to "Chakki Atta",
        "چکی آٹا" to "Chakki Atta",
        "فائن آٹا" to "Fine Flour",
        "سفید آٹا" to "White Atta",
        "سپر کرنل" to "Super Kernel",
        "کرنل باسمتی" to "Kernel Basmati",
        "باسمتی چاول" to "Basmati Rice",
        "سیلا چاول" to "Sella Rice",
        "ٹوٹا چاول" to "Broken Rice",
        "ادواڑ چاول" to "Adwar Rice",
        "دال چنا" to "Daal Chana",
        "دال مسور" to "Daal Masoor",
        "دال مونگ" to "Daal Moong",
        "دال ماش" to "Daal Mash",
        "دال ارہر" to "Daal Arhar",
        "سفید چنا" to "White Chana",
        "کالا چنا" to "Black Chana",
        "لال لوبیا" to "Red Lobia",
        "سفید لوبیا" to "White Lobia",
        "کوکنگ آئل" to "Cooking Oil",
        "بناسپتی گھی" to "Banaspati Ghee",
        "دیسی گھی" to "Desi Ghee",
        "دیسی گڑ" to "Desi Gur",
        "دیسی شکر" to "Desi Shakkar",
        "گرم مصالحہ" to "Garam Masala",
        "لال مرچ" to "Red Chili",
        "کالی مرچ" to "Black Pepper",
        "ثابت دھنیا" to "Whole Coriander",
        "پیسا دھنیا" to "Coriander Powder",
        "ثابت زیرہ" to "Whole Cumin",
        "سفید زیرہ" to "White Cumin",
        "کالا زیرہ" to "Black Cumin",
        "واشنگ پاؤڈر" to "Washing Powder",
        "روح افزا" to "Rooh Afza",
        "جام شیری" to "Jam-e-Shirin",
        "مکس اچار" to "Mixed Pickle",
        "ٹوتھ پیسٹ" to "Toothpaste",
        "سوکھا دودھ" to "Dry Milk",
        "ٹی وائٹنر" to "Tea Whitener",

        // Brands common in Gujrat / Pakistan
        "صوفی" to "Sufi",
        "میزان" to "Meezan",
        "ڈالڈا" to "Dalda",
        "حبیب" to "Habib",
        "کسان" to "Kisan",
        "کشمیر" to "Kashmir",
        "اولپرز" to "Olpers",
        "ملک پیک" to "MilkPak",
        "نیڈو" to "Nido",
        "ایوری ڈے" to "Everyday",
        "ٹپال" to "Tapal",
        "دانیدار" to "Danedar",
        "لپٹن" to "Lipton",
        "سپریم" to "Supreme",
        "شان" to "Shan",
        "نیشنل" to "National",
        "احمد" to "Ahmed",
        "لکس" to "Lux",
        "سیف گارڈ" to "Safeguard",
        "ڈیٹول" to "Dettol",
        "لائف بوائے" to "Lifebuoy",
        "سن سلک" to "Sunsilk",
        "ہیڈ اینڈ شولڈرز" to "Head & Shoulders",
        "کولگیٹ" to "Colgate",
        "کلوز اپ" to "Close Up",
        "سرف ایکسل" to "Surf Excel",
        "ایریل" to "Ariel",
        "برائیٹ" to "Bright",
        "بونس" to "Bonus",
        "ٹائیڈ" to "Tide",
        "ہارپک" to "Harpic",
        "وِم" to "Vim",
        "میکس" to "Max",

        // Single Words
        "آٹا" to "Atta",
        "گندم" to "Wheat",
        "میدہ" to "Maida",
        "سوجی" to "Suji",
        "چاول" to "Rice",
        "چینی" to "Sugar",
        "گڑ" to "Gur",
        "شکر" to "Shakkar",
        "دال" to "Daal",
        "چنا" to "Chana",
        "مسور" to "Masoor",
        "مونگ" to "Moong",
        "ماش" to "Mash",
        "لوبیا" to "Lobia",
        "بیسن" to "Besan",
        "گھی" to "Ghee",
        "آئل" to "Oil",
        "تیل" to "Oil",
        "سرسوں" to "Mustard",
        "چائے" to "Tea",
        "پتی" to "Patti",
        "دودھ" to "Milk",
        "دہی" to "Yogurt",
        "مکھن" to "Butter",
        "پنیر" to "Cheese",
        "انڈے" to "Eggs",
        "انڈا" to "Egg",
        "بریڈ" to "Bread",
        "ڈبل روٹی" to "Bread",
        "رس" to "Rusk",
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
        "شہد" to "Honey",
        "کیچپ" to "Ketchup",
        "مایونیز" to "Mayonnaise",
        "سرکہ" to "Vinegar",
        "اچار" to "Pickle",
        "شربت" to "Sharbat",
        "میکرونی" to "Macaroni",
        "پاستا" to "Pasta",
        "نوڈلز" to "Noodles",
        "سویاں" to "Vermicelli",
        "مرچ" to "Chili",
        "ہلدی" to "Turmeric",
        "نمک" to "Salt",
        "دھنیا" to "Coriander",
        "زیرہ" to "Cumin",
        "لونگ" to "Cloves",
        "دارچینی" to "Cinnamon",
        "الائچی" to "Cardamom",
        "اجوائن" to "Ajwain",
        "کلونجی" to "Kalonji",
        "سونف" to "Fennel",
        "میتھی" to "Fenugreek",
        "املی" to "Tamarind",
        "آلو بخارا" to "Dried Plum",
        "بادام" to "Almond",
        "پستہ" to "Pistachio",
        "کاجو" to "Cashew",
        "اخروٹ" to "Walnut",
        "کشمش" to "Raisins",
        "کھجور" to "Dates",
        "صابن" to "Soap",
        "شیمپو" to "Shampoo",
        "سرف" to "Surf",
        "فنائل" to "Phenyl",
        "ماچس" to "Matchbox",
        "موم بتی" to "Candle",
        "سیل" to "Battery Cell",
        "شاپر" to "Shopper",
        "تھیلا" to "Bag",
        "پیکٹ" to "Packet",
        "ڈبہ" to "Box",
        "بوتل" to "Bottle",
        "کلو" to "kg",
        "گرام" to "g",
        "لیٹر" to "Ltr",
        "درجن" to "Dozen",
        "عدد" to "Pcs",
        "چھوٹا" to "Small",
        "بڑا" to "Large",
        "درمیانہ" to "Medium",
        "سفید" to "White",
        "کالا" to "Black",
        "لال" to "Red",
        "پیلا" to "Yellow",
        "سبز" to "Green",
        "دیسی" to "Desi",
        "خالص" to "Pure",
        "کھلا" to "Loose",
        "پیک" to "Pack"
    )

    private val CHAR_MAP: Map<Char, String> = mapOf(
        'ا' to "a", 'آ' to "aa", 'ب' to "b", 'پ' to "p", 'ت' to "t", 'ٹ' to "t",
        'ث' to "s", 'ج' to "j", 'چ' to "ch", 'ح' to "h", 'خ' to "kh", 'د' to "d",
        'ڈ' to "d", 'ذ' to "z", 'ر' to "r", 'ڑ' to "r", 'ز' to "z", 'ژ' to "zh",
        'س' to "s", 'ش' to "sh", 'ص' to "s", 'ض' to "z", 'ط' to "t", 'ظ' to "z",
        'ع' to "a", 'غ' to "gh", 'ف' to "f", 'ق' to "q", 'ک' to "k", 'گ' to "g",
        'ل' to "l", 'م' to "m", 'ن' to "n", 'ں' to "n", 'و' to "o", 'ہ' to "h",
        'ھ' to "h", 'ء' to "", 'ی' to "i", 'ے' to "e",
        '۰' to "0", '۱' to "1", '۲' to "2", '۳' to "3", '۴' to "4",
        '۵' to "5", '۶' to "6", '۷' to "7", '۸' to "8", '۹' to "9"
    )

    /**
     * Converts Urdu text into clean Title Case English / Roman-Urdu text.
     */
    fun transliterateOrTranslate(urduText: String): String {
        val trimmed = urduText.trim()
        if (trimmed.isBlank()) return ""

        // If it's already mostly English/ASCII, return as-is
        val hasUrdu = trimmed.any { it in '\u0600'..'\u06FF' }
        if (!hasUrdu) return trimmed

        var working = trimmed

        // Replace known dictionary phrases/words
        for ((ur, en) in DICTIONARY) {
            if (working.contains(ur)) {
                working = working.replace(ur, " $en ")
            }
        }

        // Transliterate remaining Urdu characters token by token
        val tokens = working.split("\\s+".toRegex()).filter { it.isNotBlank() }
        val sb = StringBuilder()

        for (token in tokens) {
            val tokenHasUrdu = token.any { it in '\u0600'..'\u06FF' }
            if (!tokenHasUrdu) {
                sb.append(token).append(" ")
            } else {
                val transliterated = StringBuilder()
                for (ch in token) {
                    val roman = CHAR_MAP[ch]
                    if (roman != null) {
                        transliterated.append(roman)
                    } else if (ch.isLetterOrDigit() || ch in ".-/()[]") {
                        transliterated.append(ch)
                    }
                }
                val word = transliterated.toString().trim()
                if (word.isNotBlank()) {
                    sb.append(word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() })
                        .append(" ")
                }
            }
        }

        val result = sb.toString().trim()
            .replace("\\s+".toRegex(), " ")
            .split(" ")
            .joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
            }

        return result
    }
}
