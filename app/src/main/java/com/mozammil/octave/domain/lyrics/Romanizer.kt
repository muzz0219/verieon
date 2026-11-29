package com.mozammil.octave.domain.lyrics

import android.icu.text.Transliterator

/**
 * Hinglish romanization (Slice 2.4, ARCHITECTURE.md §7.4).
 *
 * Pipeline, per word:
 * 1. **Script detection** — only Devanagari (and Gurmukhi, where
 *    ICU supports it) is transliterated. Urdu/Arabic-script words
 *    are left untouched: ICU produces garbage on Urdu script, and
 *    a wrong romanization is worse than none.
 * 2. **Platform ICU `Transliterator`** (`Devanagari-Latin`) —
 *    offline, no network, no dependency.
 * 3. **Our own post-rules** ([RomanizerPostRules]) — Hindi
 *    schwa-syncope (trailing + medial schwa deletion) and the
 *    common spellings (`pyaar`, `dil`, `tum`). ICU alone gives
 *    readable but stiff IAST (`tuma`, `dila`, `pyāra`); the
 *    post-rules are what make it feel like natural Hinglish.
 *
 * Deviation from §7.4, documented: the spec names the ID
 * `Devanagari-Latin; Latin-ASCII`, but the `Latin-ASCII` step
 * strips exactly the information the post-rules need — it folds
 * `ā`→`a` (so `pyaar` could never come out) and `ś`/`ṣ`→`s`
 * (so `sh` could never come out). The transliterator here is
 * `Devanagari-Latin` only, and the post-rules do the
 * ASCII conversion themselves with Hindi-aware values
 * (`ā`→`aa`, `ś`/`ṣ`→`sh`). Same result the spec wanted,
 * without losing the long vowels.
 *
 * Output is always labelled "approximate" in the UI — this is a
 * best-effort romanization, not a transliteration standard.
 * The [transliterate] function is injectable so the post-rules
 * and script detection are unit-testable on the JVM without
 * Android's ICU; the fixture test runs the real ICU path under
 * Robolectric.
 */
enum class LyricScript { DEVNAGARI, GURMUKHI, OTHER }

data class RomanizedText(
    val text: String,
    val script: LyricScript,
    /** Always true — shown in the UI as "Romanized (approximate)". */
    val approximate: Boolean = true,
)

object ScriptDetector {

    private fun Char.isDevanagari(): Boolean = this in '\u0900'..'\u097F'
    private fun Char.isGurmukhi(): Boolean = this in '\u0A00'..'\u0A7F'

    /** True when the text carries Arabic-script letters (Urdu) — never transliterated. */
    fun containsArabicScript(text: String): Boolean =
        text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\uFB50'..'\uFEFF' }

    fun containsDevanagari(text: String): Boolean = text.any { it.isDevanagari() }
    fun containsGurmukhi(text: String): Boolean = text.any { it.isGurmukhi() }

    fun scriptOf(word: String): LyricScript = when {
        word.any { it.isDevanagari() } -> LyricScript.DEVNAGARI
        word.any { it.isGurmukhi() } -> LyricScript.GURMUKHI
        else -> LyricScript.OTHER
    }
}

/** The platform ICU transliterator (Android, offline). One instance per script, cached. */
object PlatformTransliterator {

    private val devanagari: Transliterator by lazy {
        Transliterator.getInstance("Devanagari-Latin")
    }
    private val gurmukhi: Transliterator by lazy {
        Transliterator.getInstance("Gurmukhi-Latin")
    }

    fun transliterate(text: String, script: LyricScript): String {
        return when (script) {
            LyricScript.DEVNAGARI -> devanagari.transliterate(text)
            LyricScript.GURMUKHI -> gurmukhi.transliterate(text)
            LyricScript.OTHER -> text
        }
    }
}

/**
 * Our own post-rules over ICU's IAST output. Pure Kotlin, fully
 * unit-tested (see `RomanizerTest` + the 150–200-line fixture set).
 *
 * Order matters:
 * 1. Combining/precomposed marks → plain letters (`r̥`/`ṛ` → `ri`).
 * 2. Long vowels + consonant values (`ā`→`aa`, `ś`/`ṣ`→`sh`, `ñ`/`ṅ`/`ṇ`→`n` …).
 * 3. `c` → `ch` (च is `c` in IAST, `ch` in Hinglish), with the
 *    geminate fixes `cch`→`chh`, `cc`→`chch` first.
 * 4. Future-tense glide (`aae`→`aaye`) + the `aai`/`ie` fixes
 *    (`bhai`, `aayi`, `liye`) + final-`aao` shortening in 3+
 *    syllable words (`batao`, not `jaao`).
 * 5. Medial schwa deletion (open, non-final, non-first syllable).
 * 6. Trailing schwa deletion (one `a`, or one of a final `aa`).
 * 7. Whole-word spelling map for the lexical exceptions.
 */
object RomanizerPostRules {

    private val DIGRAPHS = setOf("kh", "gh", "ch", "jh", "th", "dh", "ph", "bh", "sh")

    /** Whole-word spellings the rules alone get wrong (post-rule form → expected). */
    private val WORD_MAP = mapOf(
        "raam" to "ram",
        "jnaan" to "gyaan",
        "aai" to "aayi",
        "chaahiye" to "chahiye",
        "divaali" to "diwali",
        "shaanti" to "shanti",
    )

    /** Apply the post-rules to one ICU-transliterated word (already lower-case IAST). */
    fun apply(roman: String): String {
        if (roman.isEmpty()) return roman
        var word = roman.lowercase()
        // 1. Combining ring below (ऋ) and precomposed vocalic r.
        //    ड़ (nukta) is "ṛa"/"ṛā" in IAST — a consonant, "da":
        //    सड़क "saṛaka" → "sadak", बड़ा "baṛā" → "bada".
        //    Bare ṛ is the vowel ऋ → "ri": कृष्ण "kṛṣṇa" → "krishna".
        word = word.replace("ṛā", "daa").replace("ṛa", "da")
        word = word.replace("r\u0325", "ri").replace("ṛ", "ri").replace("ṝ", "ri")
        word = word.replace("ḷ", "l").replace("ḹ", "li")
        // 2. Long vowels and consonant values. ī/ū are contextual:
        //    medial ī/ū stay long ("geet", "door"), word-final ī/ū
        //    shorten ("meri", "tu"). ē/ō are always single in
        //    Hinglish ("mera", "bolo"), ā is always "aa" ("pyaar",
        //    "kaam") — the famous exceptions live in WORD_MAP.
        word = expandLongVowels(word)
        word = word
            .replace("ā", "aa")
            .replace("ē", "e").replace("ō", "o")
            .replace("ṣ", "sh").replace("ś", "sh")
            .replace("ṅ", "n").replace("ñ", "n").replace("ṇ", "n")
            .replace("ṃ", "n").replace("ṁ", "n")
            .replace("ṭ", "t").replace("ḍ", "d").replace("ḥ", "h")
        // 2b. Two Hindi sound rules, before the c→ch step:
        //     - "aha" + consonant → "eh": रहना "rahanā" → "rehna",
        //       कहना → "kehna". The middle schwa is the one that
        //       syncopates, so it is consumed here. रहा "rahā"
        //       keeps its "a" (the "h" is followed by a vowel).
        //     - A long "aa" in a non-first syllable shortens before
        //       a heavy (long-vowel) syllable: हमारा → "hamara",
        //       सहारा → "sahara", बहाना → "bahana". First-syllable
        //       "aa" stays ("pyaar", "kaam", "salaam").
        word = word.replace(Regex("aha(?=[bcdfghjklmnpqrstvwxz])"), "eh")
        word = shortenNonFirstLongA(word)
        // 3. च is "c" in IAST, "ch" in Hinglish. Geminates first:
        //    अच्छा "acchā" → "achha", बच्चा "baccā" → "bachcha".
        word = word.replace("cch", "chh").replace("cc", "chch")
        word = word.replace(Regex("c(?!h)"), "ch")
        // 4. Future-tense glide + the "aie"/"aai" fixes:
        //    जाएगा "jaaegaa" → "jaayega"; लिए "lie" → "liye";
        //    भाई "bhaai" → "bhai" (whole-word "aai" is आई → "aayi", WORD_MAP).
        word = word.replace("aae", "aaye")
        if (word.endsWith("ie")) word = word.dropLast(2) + "iye"
        word = word.replace(Regex("(?<=[bcdfghjklmnpqrstvwxz])aai$"), "ai")
        // Word-final "aao" shortens in 3+ syllable words: बताओ
        // "bataao" → "batao", सुनाओ → "sunao". Two-syllable
        // "jaao" / "khaao" / "aao" keep the long vowel.
        if (word.endsWith("aao") && tokenize(word).count { it.isVowel } >= 3) {
            word = word.dropLast(3) + "ao"
        }
        // 5–6. Schwa syncope.
        word = deleteMedialSchwa(word)
        word = deleteTrailingSchwa(word)
        // 7. Lexical exceptions.
        return WORD_MAP[word] ?: word
    }

    /**
     * ī → "ee" when followed by a consonant, "i" when word-final;
     * ū → "oo" / "u" the same way. ("geet" vs "meri", "door" vs "tu".)
     */
    private fun expandLongVowels(word: String): String {
        val out = StringBuilder()
        for ((index, ch) in word.withIndex()) {
            val isLast = index == word.lastIndex
            when (ch) {
                'ī' -> out.append(if (isLast) "i" else "ee")
                'ū' -> out.append(if (isLast) "u" else "oo")
                else -> out.append(ch)
            }
        }
        return out.toString()
    }

    /**
     * Shorten a non-first-syllable "aa" before a heavy syllable:
     * the "aa" unit has a vowel before it, a consonant after it,
     * and a long vowel after that ("hamara", "sahara", "bahana").
     */
    private fun shortenNonFirstLongA(word: String): String {
        val units = tokenize(word)
        val vowelPositions = units.indices.filter { units[it].isVowel }
        if (vowelPositions.size < 2) return word
        val changed = units.mapIndexed { index, unit ->
            val isNonFirstLongA = unit.text == "aa" &&
                index > vowelPositions.first() &&
                units.getOrNull(index + 1)?.isConsonant == true &&
                units.getOrNull(index + 2)?.let { it.isVowel && it.text in LONG_VOWELS } == true
            if (isNonFirstLongA) unit.copy(text = "a") else unit
        }
        return changed.joinToString("") { it.text }
    }

    /**
     * Delete a medial `a` when it sits in an open, non-first,
     * non-final syllable whose following syllable is heavy (long
     * vowel): previous unit is a consonant, next unit is a
     * consonant, and the unit after that is a long vowel (`aa` /
     * `ee` / `oo`) — or a word-final `i`/`u`, which came from a
     * long ī/ū ("ladki", "chaandni"). A geminate (`bb` in
     * `mohabbat`) or a following consonant (`st` in `namaste`)
     * closes the syllable, so the schwa stays — and so does a
     * schwa before a light final syllable (`sooraja` stays
     * `sooraj`, `saraka` stays `sarak`).
     *
     * Units: digraphs (`kh`, `ch`, `sh` …) count as one consonant;
     * `aa` / `ee` / `oo` count as one (long) vowel.
     */
    private fun deleteMedialSchwa(word: String): String {
        val units = tokenize(word)
        val vowelPositions = units.indices.filter { units[it].isVowel }
        if (vowelPositions.size < 3) return word
        val lastVowelIndex = vowelPositions.last()
        val toDelete = mutableSetOf<Int>()
        for ((vowelOrder, unitIndex) in vowelPositions.withIndex()) {
            if (vowelOrder == 0) continue // first syllable never syncopates
            if (unitIndex == lastVowelIndex) continue // final syllable never syncopates
            val unit = units[unitIndex]
            if (unit.text != "a") continue
            val prev = units.getOrNull(unitIndex - 1)
            val next = units.getOrNull(unitIndex + 1)
            val afterNext = units.getOrNull(unitIndex + 2)
            val heavyFollowing = afterNext != null && afterNext.isVowel &&
                (afterNext.text in LONG_VOWELS ||
                    (unitIndex + 2 == units.lastIndex && afterNext.text in setOf("i", "u")))
            if (prev?.isConsonant == true && next?.isConsonant == true && heavyFollowing) {
                toDelete.add(unitIndex)
            }
        }
        if (toDelete.isEmpty()) return word
        return units.filterIndexed { index, _ -> index !in toDelete }
            .joinToString("") { it.text }
    }

    /**
     * Drop one trailing `a` (or one of a final `aa`).
     * - Final `aa` (long ā, e.g. `jaanaa` → `jaana`, `naa` → `na`)
     *   always loses one `a` — Hinglish writes a word-final long ā
     *   with a single `a`.
     * - A final single `a` after a consonant drops (`raama` →
     *   `raam`, `dila` → `dil`) — UNLESS the two chars before it
     *   are both consonants, which would leave a word-final
     *   cluster Hindi does not allow (`patra` stays `patra`,
     *   `mitra` stays `mitra`).
     */
    private fun deleteTrailingSchwa(word: String): String {
        if (word.length < 3) return word
        if (word.endsWith("aa")) return word.dropLast(1)
        if (!word.endsWith("a")) return word
        val before = word[word.length - 2]
        if (before.isVowelChar()) return word
        val beforeBefore = word.getOrNull(word.length - 3)
        if (beforeBefore != null && !beforeBefore.isVowelChar()) return word
        return word.dropLast(1)
    }

    private fun Char.isVowelChar(): Boolean = this in "aeiou"

    private data class Unit(val text: String, val isVowel: Boolean) {
        val isConsonant: Boolean get() = !isVowel
    }

    private val LONG_VOWELS = setOf("aa", "ee", "oo")

    /**
     * Split a roman word into vowel/consonant units (digraphs and
     * long vowels `aa`/`ee`/`oo` are single units).
     */
    private fun tokenize(word: String): List<Unit> {
        val units = mutableListOf<Unit>()
        var i = 0
        while (i < word.length) {
            val two = word.substring(i, minOf(i + 2, word.length))
            when {
                two in LONG_VOWELS -> {
                    units.add(Unit(two, true)); i += 2
                }
                two in DIGRAPHS -> {
                    units.add(Unit(two, false)); i += 2
                }
                word[i].isVowelChar() -> {
                    units.add(Unit(word[i].toString(), true)); i++
                }
                else -> {
                    units.add(Unit(word[i].toString(), false)); i++
                }
            }
        }
        return units
    }
}

class Romanizer(
    private val transliterate: (String, LyricScript) -> String =
        { text, script -> PlatformTransliterator.transliterate(text, script) },
) {

    /**
     * Romanize lyric text. Returns null when there is nothing to
     * romanize (no Devanagari/Gurmukhi anywhere). Urdu-script
     * words are left exactly as they are. Latin words in a mixed
     * line pass through untouched — the post-rules only ever run
     * on transliterated words.
     */
    fun romanize(text: String): RomanizedText? {
        if (!ScriptDetector.containsDevanagari(text) &&
            !ScriptDetector.containsGurmukhi(text)
        ) {
            return null
        }
        val script = if (ScriptDetector.containsDevanagari(text)) {
            LyricScript.DEVNAGARI
        } else {
            LyricScript.GURMUKHI
        }
        val romanizedLines = text.lines().map { line -> romanizeLine(line) }
        return RomanizedText(text = romanizedLines.joinToString("\n"), script = script)
    }

    private fun romanizeLine(line: String): String {
        // Split on whitespace but keep the separators, so spacing survives.
        val parts = line.split(Regex("(?<=\\s)|(?=\\s)"))
        return parts.joinToString("") { part ->
            if (part.isBlank()) {
                part
            } else {
                romanizeWord(part)
            }
        }
    }

    private fun romanizeWord(word: String): String {
        // Keep leading/trailing punctuation attached to the word, not in it.
        val leading = word.takeWhile { !it.isLetterOrDigit() }
        val trailing = word.takeLastWhile { !it.isLetterOrDigit() }
        val core = word.substring(leading.length, word.length - trailing.length)
        if (core.isEmpty()) return word
        return when (ScriptDetector.scriptOf(core)) {
            LyricScript.DEVNAGARI, LyricScript.GURMUKHI -> {
                val script = ScriptDetector.scriptOf(core)
                val transliterated = transliterate(core, script)
                leading + RomanizerPostRules.apply(transliterated) + trailing
            }
            LyricScript.OTHER -> word
        }
    }
}
