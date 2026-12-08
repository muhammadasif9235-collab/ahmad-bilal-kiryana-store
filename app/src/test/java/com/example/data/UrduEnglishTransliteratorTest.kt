package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Test

class UrduEnglishTransliteratorTest {

    @Test
    fun avoidsMidWordSubstringCorruption() {
        assertEquals("Bilal", UrduEnglishTransliterator.transliterateOrTranslate("بلال"))
        assertEquals("Bilal Kiryana Store", UrduEnglishTransliterator.transliterateOrTranslate("بلال کریانہ اسٹور"))
        assertEquals("Paras Chawal", UrduEnglishTransliterator.transliterateOrTranslate("پارس چاول"))
        assertEquals("Sabzi", UrduEnglishTransliterator.transliterateOrTranslate("سبزی"))
        assertEquals("Patila", UrduEnglishTransliterator.transliterateOrTranslate("پتیلا"))
        assertEquals("Wholesale Oil", UrduEnglishTransliterator.transliterateOrTranslate("ہول سیل آئل"))
    }

    @Test
    fun translatesKnownPhrasesAndKiryanaWordsIntoCleanRomanOrBrandNames() {
        assertEquals("Chakki Atta", UrduEnglishTransliterator.transliterateOrTranslate("چکی آٹا"))
        assertEquals("Daal Chana", UrduEnglishTransliterator.transliterateOrTranslate("دال چنا"))
        assertEquals("Lal Mirch", UrduEnglishTransliterator.transliterateOrTranslate("لال مرچ"))
        assertEquals("Desi Ghee", UrduEnglishTransliterator.transliterateOrTranslate("دیسی گھی"))
        assertEquals("Sufi Cooking Oil", UrduEnglishTransliterator.transliterateOrTranslate("صوفی کوکنگ آئل"))
        assertEquals("Basmati Chawal 10 kg", UrduEnglishTransliterator.transliterateOrTranslate("باسمتی چاول 10کلو"))
        assertEquals("Cheeni", UrduEnglishTransliterator.transliterateOrTranslate("چینی"))
    }

    @Test
    fun transliteratesArbitraryUrduNamesAndWordsPhonetically() {
        assertEquals("Basheer", UrduEnglishTransliterator.transliterateOrTranslate("بشیر"))
        assertEquals("Kareem", UrduEnglishTransliterator.transliterateOrTranslate("کریم"))
        assertEquals("Waseem", UrduEnglishTransliterator.transliterateOrTranslate("وسیم"))
        assertEquals("Malai", UrduEnglishTransliterator.transliterateOrTranslate("ملائی"))
        assertEquals("Safai", UrduEnglishTransliterator.transliterateOrTranslate("صفائی"))
        assertEquals("Hamza", UrduEnglishTransliterator.transliterateOrTranslate("حمزہ"))
        assertEquals("Saeed", UrduEnglishTransliterator.transliterateOrTranslate("سعید"))
        assertEquals("Yaseen", UrduEnglishTransliterator.transliterateOrTranslate("یاسین"))
    }

    @Test
    fun preservesAsciiTextAsIs() {
        assertEquals("Nestle MilkPak 1L", UrduEnglishTransliterator.transliterateOrTranslate("Nestle MilkPak 1L"))
    }
}
