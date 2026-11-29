package com.mozammil.octave.domain.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Slice 2.4: Hinglish post-rules (§7.4) — schwa syncope + common
 * spellings over ICU's IAST output. The post-rules are pure Kotlin,
 * so these tests run on the JVM with a fake transliterator; the
 * 150–200-line fixture set runs the real ICU path under Robolectric
 * ([RomanizationFixturesTest]).
 */
class RomanizerTest {

    // --- Post-rules over IAST (what ICU's Devanagari-Latin gives) ---

    @Test
    fun specExamples() {
        assertEquals("ram", RomanizerPostRules.apply("rāma"))
        assertEquals("dil", RomanizerPostRules.apply("dila"))
        assertEquals("tum", RomanizerPostRules.apply("tuma"))
        assertEquals("pyaar", RomanizerPostRules.apply("pyāra"))
    }

    @Test
    fun trailingSchwaDropsAfterConsonant() {
        assertEquals("ghar", RomanizerPostRules.apply("ghara"))
        assertEquals("dost", RomanizerPostRules.apply("dōsta"))
        assertEquals("kal", RomanizerPostRules.apply("kala"))
        assertEquals("jaana", RomanizerPostRules.apply("jānā"))
        assertEquals("na", RomanizerPostRules.apply("nā"))
    }

    @Test
    fun trailingSchwaKeptBeforeFinalCluster() {
        assertEquals("patra", RomanizerPostRules.apply("patra"))
        assertEquals("mitra", RomanizerPostRules.apply("mitra"))
    }

    @Test
    fun medialSchwaDeletesBeforeHeavySyllable() {
        assertEquals("samjha", RomanizerPostRules.apply("samajhā"))
        assertEquals("karta", RomanizerPostRules.apply("karatā"))
        assertEquals("chalta", RomanizerPostRules.apply("calatā"))
        assertEquals("apna", RomanizerPostRules.apply("apanā"))
        assertEquals("sapna", RomanizerPostRules.apply("sapanā"))
        assertEquals("ladka", RomanizerPostRules.apply("laṛakā"))
        assertEquals("nakli", RomanizerPostRules.apply("nakalī"))
        assertEquals("chaandni", RomanizerPostRules.apply("cāndanī"))
    }

    @Test
    fun medialSchwaKeptBeforeLightSyllable() {
        assertEquals("sooraj", RomanizerPostRules.apply("sūraja"))
        assertEquals("sarak", RomanizerPostRules.apply("saraka"))
        assertEquals("namaste", RomanizerPostRules.apply("namastē"))
        assertEquals("mohabbat", RomanizerPostRules.apply("mohabbata"))
        assertEquals("asal", RomanizerPostRules.apply("asala"))
    }

    @Test
    fun longVowels() {
        assertEquals("geet", RomanizerPostRules.apply("gīta"))
        assertEquals("meri", RomanizerPostRules.apply("mērī"))
        assertEquals("door", RomanizerPostRules.apply("dūra"))
        assertEquals("tu", RomanizerPostRules.apply("tū"))
        assertEquals("phool", RomanizerPostRules.apply("phūla"))
        assertEquals("jeena", RomanizerPostRules.apply("jīnā"))
        assertEquals("mera", RomanizerPostRules.apply("mērā"))
        assertEquals("bolo", RomanizerPostRules.apply("bōlō"))
    }

    @Test
    fun chaBecomesCh() {
        assertEquals("chalo", RomanizerPostRules.apply("calō"))
        assertEquals("sach", RomanizerPostRules.apply("saca"))
        assertEquals("achha", RomanizerPostRules.apply("acchā"))
        assertEquals("bachcha", RomanizerPostRules.apply("baccā"))
        assertEquals("cheez", RomanizerPostRules.apply("cīza"))
    }

    @Test
    fun ehRuleAndLongAShortening() {
        assertEquals("rehna", RomanizerPostRules.apply("rahanā"))
        assertEquals("kehna", RomanizerPostRules.apply("kahanā"))
        assertEquals("raha", RomanizerPostRules.apply("rahā"))
        assertEquals("hamara", RomanizerPostRules.apply("hamārā"))
        assertEquals("tumhara", RomanizerPostRules.apply("tumhārā"))
        assertEquals("sahara", RomanizerPostRules.apply("sahārā"))
        assertEquals("bahana", RomanizerPostRules.apply("bahānā"))
        assertEquals("salaam", RomanizerPostRules.apply("salāma"))
        assertEquals("kahaani", RomanizerPostRules.apply("kahānī"))
    }

    @Test
    fun futureTenseAndAai() {
        assertEquals("jaayega", RomanizerPostRules.apply("jāēgā"))
        assertEquals("aayega", RomanizerPostRules.apply("āēgā"))
        assertEquals("aayegi", RomanizerPostRules.apply("āēgī"))
        assertEquals("bhai", RomanizerPostRules.apply("bhāī"))
        assertEquals("aayi", RomanizerPostRules.apply("āī"))
        assertEquals("aaiye", RomanizerPostRules.apply("āiē"))
        assertEquals("chahiye", RomanizerPostRules.apply("cāhiē"))
        assertEquals("liye", RomanizerPostRules.apply("liē"))
        assertEquals("batao", RomanizerPostRules.apply("batāō"))
        assertEquals("jaao", RomanizerPostRules.apply("jāō"))
    }

    @Test
    fun nuktaAndVocalicR() {
        assertEquals("sadak", RomanizerPostRules.apply("saṛaka"))
        assertEquals("bada", RomanizerPostRules.apply("baṛā"))
        assertEquals("krishna", RomanizerPostRules.apply("kṛṣṇa"))
        assertEquals("thoda", RomanizerPostRules.apply("thōṛā"))
    }

    @Test
    fun nasalEndings() {
        assertEquals("kahan", RomanizerPostRules.apply("kahāṁ"))
        assertEquals("yahan", RomanizerPostRules.apply("yahāṁ"))
        assertEquals("haan", RomanizerPostRules.apply("hāṁ"))
        assertEquals("main", RomanizerPostRules.apply("maim"))
        assertEquals("chaand", RomanizerPostRules.apply("cānda"))
    }

    // --- Script detection + end-to-end romanize (fake transliterator) ---

    private val fakeIast = mapOf(
        "राम" to "rāma",
        "दिल" to "dila",
        "तुम" to "tuma",
        "प्यार" to "pyāra",
        "मेरा" to "mērā",
        "है" to "hai",
    )

    private val romanizer = Romanizer(
        transliterate = { text, _ -> fakeIast[text] ?: text },
    )

    @Test
    fun romanizesDevanagariLine() {
        val result = romanizer.romanize("राम दिल")
        assertEquals("ram dil", result?.text)
        assertEquals(LyricScript.DEVNAGARI, result?.script)
        assertTrue(result?.approximate == true)
    }

    @Test
    fun keepsPunctuationAndLatinWords() {
        val result = romanizer.romanize("मेरा दिल, I love you!")
        assertEquals("mera dil, I love you!", result?.text)
    }

    @Test
    fun latinOnlyReturnsNull() {
        assertNull(romanizer.romanize("I love you"))
        assertNull(romanizer.romanize(""))
    }

    @Test
    fun urduScriptIsLeftAlone() {
        // Urdu (Arabic script) is never transliterated — ICU
        // produces garbage on it, so the line passes through.
        val urdu = "میرا دل"
        assertNull(romanizer.romanize(urdu))
        assertTrue(ScriptDetector.containsArabicScript(urdu))
    }

    @Test
    fun scriptDetection() {
        assertEquals(LyricScript.DEVNAGARI, ScriptDetector.scriptOf("दिल"))
        assertEquals(LyricScript.GURMUKHI, ScriptDetector.scriptOf("ਦਿਲ"))
        assertEquals(LyricScript.OTHER, ScriptDetector.scriptOf("dil"))
    }
}
