package com.mozammil.verieon.domain.lyrics

/**
 * Romanization (Echo §7.3 / §9.9 items 100 + 238–251: one master
 * switch, one toggle per language, "romanize as main", and
 * "romanize Cyrillic by line").
 *
 * How it works in Verieon:
 * - The repository caches a FULL romanization of the track (every
 *   script) in the `romanized` Room column the first time it is
 *   needed; the per-language toggles and the master switch are
 *   applied at *display* time, per line, so changing a toggle
 *   never needs a re-fetch or a cache rebuild.
 * - On the phone the transliteration engine is Android's ICU
 *   (`android.icu.text.Transliterator`, API 24+ — minSdk is 26),
 *   which romanizes every script including Chinese (Han → Pinyin).
 *   [FallbackRomanizer] is the pure-Kotlin engine used when ICU
 *   is unavailable (and in unit tests): real tables for Cyrillic,
 *   Devanagari, Gurmukhi, Hiragana, Katakana and Hangul.
 *   Chinese has no offline table — without ICU a Chinese line
 *   stays as-is (documented, never faked).
 */
enum class RomanScript {
    CYRILLIC,
    DEVANAGARI,
    GURMUKHI,
    HIRAGANA,
    KATAKANA,
    HANGUL,
    HAN,
}

/** The six Cyrillic languages Echo has toggles for. */
enum class CyrillicLanguage {
    RUSSIAN,
    UKRAINIAN,
    SERBIAN,
    BULGARIAN,
    BELARUSIAN,
    KYRGYZ,
    MACEDONIAN,
}

/**
 * All 15 romanization settings (Echo #100 master + #238–249 the
 * twelve languages + #250 as-main + #251 Cyrillic-by-line).
 * Defaults mirror Echo: every language ON, as-main OFF.
 */
data class RomanizationSettings(
    val masterEnabled: Boolean = false,
    val japanese: Boolean = true,
    val korean: Boolean = true,
    val chinese: Boolean = true,
    val hindi: Boolean = true,
    val punjabi: Boolean = true,
    val russian: Boolean = true,
    val ukrainian: Boolean = true,
    val serbian: Boolean = true,
    val bulgarian: Boolean = true,
    val belarusian: Boolean = true,
    val kyrgyz: Boolean = true,
    val macedonian: Boolean = true,
    /** Show the romanized text as the primary line (Echo #250). */
    val asMain: Boolean = false,
    /** Transliterate Cyrillic lines one by one (Echo #251). */
    val cyrillicByLine: Boolean = false,
) {
    fun enabledFor(script: RomanScript, cyrillicLanguage: CyrillicLanguage): Boolean =
        when (script) {
            RomanScript.CYRILLIC -> when (cyrillicLanguage) {
                CyrillicLanguage.RUSSIAN -> russian
                CyrillicLanguage.UKRAINIAN -> ukrainian
                CyrillicLanguage.SERBIAN -> serbian
                CyrillicLanguage.BULGARIAN -> bulgarian
                CyrillicLanguage.BELARUSIAN -> belarusian
                CyrillicLanguage.KYRGYZ -> kyrgyz
                CyrillicLanguage.MACEDONIAN -> macedonian
            }
            RomanScript.DEVANAGARI -> hindi
            RomanScript.GURMUKHI -> punjabi
            RomanScript.HIRAGANA, RomanScript.KATAKANA -> japanese
            RomanScript.HANGUL -> korean
            RomanScript.HAN -> chinese
        }
}

object Romanization {

    /**
     * The dominant non-Latin script in [line], or null for a
     * Latin-only (or script-free) line. Pure — unit tested.
     */
    fun detectScript(line: String): RomanScript? {
        val counts = mutableMapOf<RomanScript, Int>()
        for (ch in line) {
            val script = when (ch.code) {
                in 0x0400..0x04FF -> RomanScript.CYRILLIC
                in 0x0900..0x097F -> RomanScript.DEVANAGARI
                in 0x0A00..0x0A7F -> RomanScript.GURMUKHI
                in 0x3040..0x309F -> RomanScript.HIRAGANA
                in 0x30A0..0x30FF -> RomanScript.KATAKANA
                in 0xAC00..0xD7A3, in 0x1100..0x11FF -> RomanScript.HANGUL
                in 0x4E00..0x9FFF -> RomanScript.HAN
                else -> null
            }
            if (script != null) counts[script] = (counts[script] ?: 0) + 1
        }
        return counts.maxByOrNull { it.value }?.key
    }

    /**
     * Which Cyrillic language a line is, from its distinctive
     * letters; Russian when nothing distinctive is present (the
     * shared letters are identical across the family, so the
     * Russian toggle is the fallback). Pure — unit tested.
     */
    fun detectCyrillicLanguage(line: String): CyrillicLanguage {
        // Priority scan, not first-letter-wins: 'і' is shared by
        // Ukrainian and Belarusian, so the Belarusian-only 'ў'
        // is checked first ("Мінск ў" is Belarusian, not
        // Ukrainian, even though it contains 'і').
        if (line.any { it == 'ў' || it == 'Ў' }) return CyrillicLanguage.BELARUSIAN
        if (line.any { it == 'ї' || it == 'є' || it == 'ґ' ||
                it == 'Ї' || it == 'Є' || it == 'Ґ' }) return CyrillicLanguage.UKRAINIAN
        if (line.any { it == 'і' || it == 'І' }) return CyrillicLanguage.UKRAINIAN
        if (line.any { it == 'ѓ' || it == 'ќ' || it == 'ѕ' ||
                it == 'Ѓ' || it == 'Ќ' || it == 'Ѕ' }) return CyrillicLanguage.MACEDONIAN
        if (line.any { it == 'ң' || it == 'ө' || it == 'ү' ||
                it == 'Ң' || it == 'Ө' || it == 'Ү' }) return CyrillicLanguage.KYRGYZ
        if (line.any { it == 'ј' || it == 'љ' || it == 'њ' || it == 'ћ' || it == 'ђ' ||
                it == 'Ј' || it == 'Љ' || it == 'Њ' || it == 'Ћ' || it == 'Ђ' }) {
            return CyrillicLanguage.SERBIAN
        }
        // Bulgarian ъ = "a" (Russian ъ is a silent hard sign) — a
        // line with ъ and no other distinctive letter is likelier
        // Bulgarian; щ as "sht" is also Bulgarian-specific, but
        // щ alone is shared with Russian, so only ъ decides here.
        if ('ъ' in line || 'Ъ' in line) return CyrillicLanguage.BULGARIAN
        return CyrillicLanguage.RUSSIAN
    }

    /**
     * Whether [line] should show romanized (master ON — or the
     * per-track override forcing it — and the line's script
     * toggle ON). Pure — unit tested.
     */
    fun shouldRomanizeLine(
        settings: RomanizationSettings,
        line: String,
        perTrackOverride: Boolean? = null,
    ): Boolean {
        val masterOn = perTrackOverride ?: settings.masterEnabled
        if (!masterOn) return false
        val script = detectScript(line) ?: return false
        return settings.enabledFor(script, detectCyrillicLanguage(line))
    }
}

/** Transliterate [text] written in [script] to Latin letters. */
interface Romanizer {
    fun transliterate(text: String, script: RomanScript): String
}

/**
 * Romanize whole lines. Every line is transliterated in its own
 * script; a line with no non-Latin script is returned unchanged.
 * The one exception is Cyrillic with `cyrillicByLine` OFF: a run
 * of consecutive Cyrillic lines is transliterated as one block
 * (newlines preserved, split back afterwards), so the
 * transliterator sees line boundaries as context; with the flag
 * ON each Cyrillic line is transliterated independently. That is
 * the real behavioural difference behind Echo #251.
 * Pure (works with any [Romanizer]) — unit tested.
 */
fun romanizeLines(
    lines: List<String>,
    romanizer: Romanizer,
    cyrillicByLine: Boolean,
): List<String> {
    val out = ArrayList<String>(lines.size)
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val script = Romanization.detectScript(line)
        if (script == RomanScript.CYRILLIC && !cyrillicByLine) {
            var j = i
            while (j < lines.size && Romanization.detectScript(lines[j]) == RomanScript.CYRILLIC) j++
            val block = lines.subList(i, j).joinToString("\n")
            val romanized = romanizer.transliterate(block, RomanScript.CYRILLIC)
            val split = romanized.split("\n")
            for (k in i until j) out.add(split.getOrNull(k - i) ?: lines[k])
            i = j
        } else if (script != null) {
            out.add(romanizer.transliterate(line, script))
            i++
        } else {
            out.add(line)
            i++
        }
    }
    return out
}

/**
 * Android ICU transliterator (the on-device engine). Each script
 * maps to ICU's own transform (`Cyrillic-Latin`, `Devanagari-Latin`,
 * `Gurmukhi-Latin`, `Hiragana-Latin`, `Katakana-Latin`,
 * `Hangul-Latin`, `Han-Latin` for Pinyin). Any failure — a missing
 * transform, an ICU quirk — falls back to [FallbackRomanizer]
 * for that call, never a crash and never an empty line.
 */
class IcuRomanizer(
    private val fallback: Romanizer = FallbackRomanizer(),
) : Romanizer {
    private val transforms = mapOf(
        RomanScript.CYRILLIC to "Cyrillic-Latin",
        RomanScript.DEVANAGARI to "Devanagari-Latin",
        RomanScript.GURMUKHI to "Gurmukhi-Latin",
        RomanScript.HIRAGANA to "Hiragana-Latin",
        RomanScript.KATAKANA to "Katakana-Latin",
        RomanScript.HANGUL to "Hangul-Latin",
        RomanScript.HAN to "Han-Latin",
    )

    override fun transliterate(text: String, script: RomanScript): String {
        val transformId = transforms[script] ?: return fallback.transliterate(text, script)
        return runCatching {
            android.icu.text.Transliterator.getInstance(transformId).transliterate(text)
        }.getOrElse { fallback.transliterate(text, script) }
    }
}
