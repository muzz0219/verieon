package com.mozammil.verieon.domain.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Romanization (pure): script detection, fallback tables, display gating. */
class RomanizerTest {

    private val romanizer = FallbackRomanizer()

    // ------------------------------------------------------------------
    // Cyrillic
    // ------------------------------------------------------------------

    @Test
    fun russianHelloWorld() {
        assertEquals(
            "Privet, mir!",
            romanizer.transliterate("Привет, мир!", RomanScript.CYRILLIC),
        )
    }

    @Test
    fun russianHardAndSoftSigns() {
        assertEquals("Moskva", romanizer.transliterate("Москва", RomanScript.CYRILLIC))
        assertEquals("Schastye", romanizer.transliterate("Счастье", RomanScript.CYRILLIC))
        assertEquals("Yolka", romanizer.transliterate("Ёлка", RomanScript.CYRILLIC))
    }

    @Test
    fun ukrainianUsesItsOwnSpelling() {
        // Ukrainian и → "y" (Russian и → "i"), ї → "yi", є → "ye".
        assertEquals("Kyiv", romanizer.transliterate("Київ", RomanScript.CYRILLIC))
        assertEquals("Lviv", romanizer.transliterate("Львів", RomanScript.CYRILLIC))
    }

    @Test
    fun bulgarianHardSignIsA() {
        assertEquals("Balgarski", romanizer.transliterate("Български", RomanScript.CYRILLIC))
    }

    // ------------------------------------------------------------------
    // Devanagari + Gurmukhi
    // ------------------------------------------------------------------

    @Test
    fun hindiNamaste() {
        assertEquals("namaste", romanizer.transliterate("नमस्ते", RomanScript.DEVANAGARI))
    }

    @Test
    fun hindiConjunctAndNukta() {
        assertEquals("pyaar", romanizer.transliterate("प्यार", RomanScript.DEVANAGARI))
        assertEquals("zindagi", romanizer.transliterate("ज़िंदगी", RomanScript.DEVANAGARI))
        assertEquals("gyaan", romanizer.transliterate("ज्ञान", RomanScript.DEVANAGARI))
    }

    @Test
    fun punjabiSatSriAkaal() {
        assertEquals(
            "sat sri akaal",
            romanizer.transliterate("ਸਤ ਸ੍ਰੀ ਅਕਾਲ", RomanScript.GURMUKHI),
        )
    }

    // ------------------------------------------------------------------
    // Japanese + Korean
    // ------------------------------------------------------------------

    @Test
    fun hiraganaHepburn() {
        assertEquals("konnichiha", romanizer.transliterate("こんにちは", RomanScript.HIRAGANA))
        assertEquals("sakura", romanizer.transliterate("さくら", RomanScript.HIRAGANA))
        assertEquals("kyouto", romanizer.transliterate("きょうと", RomanScript.HIRAGANA))
    }

    @Test
    fun katakanaLongVowelAndSokuon() {
        assertEquals("koohii", romanizer.transliterate("コーヒー", RomanScript.KATAKANA))
        assertEquals("gakkou", romanizer.transliterate("ガッコウ", RomanScript.KATAKANA))
    }

    @Test
    fun hangulRevisedRomanization() {
        assertEquals("annyeonghaseyo", romanizer.transliterate("안녕하세요", RomanScript.HANGUL))
        assertEquals("hanguk", romanizer.transliterate("한국", RomanScript.HANGUL))
        assertEquals("sarang", romanizer.transliterate("사랑", RomanScript.HANGUL))
    }

    @Test
    fun chineseFallbackLeavesTextUnchanged() {
        // No offline dictionary: the fallback never invents pinyin.
        assertEquals("你好", romanizer.transliterate("你好", RomanScript.HAN))
    }

    // ------------------------------------------------------------------
    // Detection + gating
    // ------------------------------------------------------------------

    @Test
    fun detectScriptFindsDominantScript() {
        assertEquals(RomanScript.CYRILLIC, Romanization.detectScript("Привет world"))
        assertEquals(RomanScript.DEVANAGARI, Romanization.detectScript("नमस्ते hello"))
        assertEquals(RomanScript.HANGUL, Romanization.detectScript("안녕하세요"))
        assertEquals(null, Romanization.detectScript("Hello world"))
        assertEquals(null, Romanization.detectScript("123 !!!"))
    }

    @Test
    fun detectCyrillicLanguageFromDistinctiveLetters() {
        assertEquals(
            CyrillicLanguage.UKRAINIAN,
            Romanization.detectCyrillicLanguage("Київ"),
        )
        assertEquals(
            CyrillicLanguage.BELARUSIAN,
            Romanization.detectCyrillicLanguage("Мінск ў"),
        )
        assertEquals(
            CyrillicLanguage.RUSSIAN,
            Romanization.detectCyrillicLanguage("Москва"),
        )
    }

    @Test
    fun gatingRespectsMasterAndPerLanguageToggles() {
        val settings = RomanizationSettings(masterEnabled = true, russian = false)
        assertFalse(Romanization.shouldRomanizeLine(settings, "Привет"))
        val on = settings.copy(russian = true)
        assertTrue(Romanization.shouldRomanizeLine(on, "Привет"))
        val masterOff = on.copy(masterEnabled = false)
        assertFalse(Romanization.shouldRomanizeLine(masterOff, "Привет"))
        // Per-track override forces romanization even with master off.
        assertTrue(Romanization.shouldRomanizeLine(masterOff, "Привет", perTrackOverride = true))
        assertFalse(Romanization.shouldRomanizeLine(on, "Привет", perTrackOverride = false))
        // Latin lines never romanize.
        assertFalse(Romanization.shouldRomanizeLine(on, "Hello world"))
    }

    @Test
    fun romanizeLinesGroupsCyrillicBlockWhenFlagOff() {
        val lines = listOf("Привет", "мир", "Hello")
        val grouped = romanizeLines(lines, romanizer, cyrillicByLine = false)
        assertEquals(listOf("Privet", "mir", "Hello"), grouped)
        val perLine = romanizeLines(lines, romanizer, cyrillicByLine = true)
        assertEquals(listOf("Privet", "mir", "Hello"), perLine)
    }
}
