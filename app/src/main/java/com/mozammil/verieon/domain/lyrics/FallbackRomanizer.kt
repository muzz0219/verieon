package com.mozammil.verieon.domain.lyrics

/**
 * Pure-Kotlin fallback transliterator (no ICU, no network — used
 * when `android.icu` is unavailable and in unit tests). Real
 * tables, not stubs:
 * - Cyrillic: a shared base map plus per-language overrides
 *   (Ukrainian/Belarusian/Serbian/Bulgarian/Macedonian/Kyrgyz
 *   letters; Bulgarian ъ → "a", Ukrainian и → "y"). The language
 *   is picked per call from [Romanization.detectCyrillicLanguage]
 *   on the text, so a mixed block still romanizes each line in
 *   its own language's spelling.
 * - Devanagari + Gurmukhi: one Indic engine — consonants carry
 *   the inherent "a", vowel signs replace it, virama kills it,
 *   nukta re-spells the consonant (क़ → q, ज़ → z, फ़ → f),
 *   anusvara/chandrabindu → "n", and word-final schwa is
 *   dropped (राम → "ram"). Long ī/ū collapse to i/u — the
 *   casual Hinglish style ("zindagi", "sri"), not IAST
 *   ("zindagee"); आ stays "aa" ("gyaan"). Medial schwa
 *   deletion (लड़का → "ladka") is NOT applied — only the
 *   final schwa is; ICU handles the full rules on-device.
 * - Hiragana/Katakana: Hepburn with dakuten, small-tsu doubling,
 *   small-ya/yu/yo palatalisation (きゃ → kya, しゃ → sha) and
 *   the long-vowel mark (ー → doubled vowel).
 * - Hangul: syllable decomposition to Revised Romanization
 *   (choseong/jungseong/jongseong tables; contextual
 *   assimilation rules are NOT applied — documented simplification).
 * - Han (Chinese): no offline dictionary exists here, so the text
 *   is returned unchanged. On the phone ICU's Han-Latin (Pinyin)
 *   handles it; the fallback never invents pinyin.
 */
class FallbackRomanizer : Romanizer {

    override fun transliterate(text: String, script: RomanScript): String =
        when (script) {
            RomanScript.CYRILLIC -> transliterateCyrillic(text)
            RomanScript.DEVANAGARI -> transliterateIndic(text, DEVANAGARI)
            RomanScript.GURMUKHI -> transliterateIndic(text, GURMUKHI)
            RomanScript.HIRAGANA -> transliterateKana(text, RomanScript.HIRAGANA)
            RomanScript.KATAKANA -> transliterateKana(text, RomanScript.KATAKANA)
            RomanScript.HANGUL -> transliterateHangul(text)
            RomanScript.HAN -> text
        }

    // ------------------------------------------------------------------
    // Cyrillic
    // ------------------------------------------------------------------

    private val cyrillicBase: Map<Char, String> = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d",
        'е' to "e", 'ё' to "yo", 'ж' to "zh", 'з' to "z", 'и' to "i",
        'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n",
        'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
        'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch",
        'ш' to "sh", 'щ' to "shch", 'ъ' to "", 'ы' to "y", 'ь' to "",
        'э' to "e", 'ю' to "yu", 'я' to "ya",
    )

    /** Letters that exist only in one Cyrillic language. */
    private val cyrillicOverrides: Map<Char, String> = mapOf(
        // Ukrainian
        'і' to "i", 'ї' to "yi", 'є' to "ye", 'ґ' to "g",
        // Belarusian
        'ў' to "u",
        // Serbian
        'ј' to "j", 'љ' to "lj", 'њ' to "nj", 'ћ' to "c", 'ђ' to "d",
        // Macedonian
        'ѓ' to "gj", 'ќ' to "kj", 'ѕ' to "dz",
        // Kyrgyz
        'ң' to "ng", 'ө' to "o", 'ү' to "u",
        // Shared: џ is "dzh" in Serbian and Macedonian
        'џ' to "dzh",
    )

    private fun transliterateCyrillic(text: String): String {
        val language = Romanization.detectCyrillicLanguage(text)
        val ukrainianVowels = setOf('а', 'е', 'є', 'и', 'і', 'ї', 'о', 'у', 'ю', 'я')
        val out = StringBuilder()
        for ((index, ch) in text.withIndex()) {
            val lower = ch.lowercaseChar()
            // Ukrainian ї is "yi" at a word start but "i" after a
            // vowel (Київ → "Kyiv", Їжа → "Yizha").
            val roman: String? = when {
                lower == 'ї' && language == CyrillicLanguage.UKRAINIAN &&
                    index > 0 && text[index - 1].lowercaseChar() in ukrainianVowels -> "i"
                cyrillicOverrides.containsKey(lower) -> cyrillicOverrides[lower]
                // Ukrainian и is "y" (Russian и is "i"); Bulgarian
                // ъ is "a" (Russian ъ is silent).
                lower == 'и' && language == CyrillicLanguage.UKRAINIAN -> "y"
                lower == 'ъ' && language == CyrillicLanguage.BULGARIAN -> "a"
                lower == 'щ' && language == CyrillicLanguage.BULGARIAN -> "sht"
                lower == 'ю' && language == CyrillicLanguage.BULGARIAN -> "yu"
                lower == 'я' && language == CyrillicLanguage.BULGARIAN -> "ya"
                // A soft/hard sign before е turns it into "ye"
                // (Счастье → "Schastye", not "Schaste"; подъезд →
                // "podjezd"). ю/я/ё already start with "y", so
                // only е needs the prefix.
                lower == 'е' && index > 0 &&
                    text[index - 1].lowercaseChar() in setOf('ь', 'ъ') -> "ye"
                lower == 'ө' -> "o"
                lower == 'ү' -> "u"
                else -> cyrillicBase[lower]
            }
            if (roman == null) {
                // Not a Cyrillic letter at all (space, punctuation,
                // Latin) — keep it as-is.
                out.append(ch)
                continue
            }
            out.append(
                if (ch.isUpperCase() && roman.isNotEmpty()) {
                    roman.replaceFirstChar { it.uppercaseChar() }
                } else {
                    roman
                },
            )
        }
        return out.toString()
    }

    // ------------------------------------------------------------------
    // Indic (Devanagari + Gurmukhi) — one engine, two tables
    // ------------------------------------------------------------------

    private data class IndicTables(
        val independentVowels: Map<Char, String>,
        val consonants: Map<Char, String>,
        val vowelSigns: Map<Char, String>,
        val virama: Char,
        val anusvara: Char,
        val chandrabindu: Char,
        val nukta: Char,
        /** consonant → nukta respelling, e.g. 'क' to "q". */
        val nuktaCombos: Map<Char, String>,
        /** Special conjunct sequences, e.g. "ज्ञ" to "gya". */
        val specials: Map<String, String>,
    )

    private val DEVANAGARI = IndicTables(
        independentVowels = mapOf(
            'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "i",
            'उ' to "u", 'ऊ' to "u", 'ऋ' to "ri", 'ॠ' to "ree",
            'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au",
            'ऑ' to "o", 'ऍ' to "e",
        ),
        consonants = mapOf(
            'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
            'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
            'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
            'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
            'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
            'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v",
            'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h", 'ळ' to "l",
        ),
        vowelSigns = mapOf(
            'ा' to "aa", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u",
            'ृ' to "ri", 'ॄ' to "ree", 'े' to "e", 'ै' to "ai",
            'ो' to "o", 'ौ' to "au", 'ॉ' to "o", 'ॅ' to "e",
        ),
        virama = '्',
        anusvara = 'ं',
        chandrabindu = 'ँ',
        nukta = '़',
        nuktaCombos = mapOf(
            'क' to "q", 'ख' to "kh", 'ग' to "gh", 'ज' to "z",
            'फ' to "f", 'ड' to "r", 'ढ' to "rh",
        ),
        specials = mapOf("ज्ञ" to "gya"),
    )

    private val GURMUKHI = IndicTables(
        independentVowels = mapOf(
            'ਅ' to "a", 'ਆ' to "aa", 'ਇ' to "i", 'ਈ' to "i",
            'ਉ' to "u", 'ਊ' to "u", 'ਏ' to "e", 'ਐ' to "ai",
            'ਓ' to "o", 'ਔ' to "au",
        ),
        consonants = mapOf(
            'ਕ' to "k", 'ਖ' to "kh", 'ਗ' to "g", 'ਘ' to "gh", 'ਙ' to "ng",
            'ਚ' to "ch", 'ਛ' to "chh", 'ਜ' to "j", 'ਝ' to "jh", 'ਞ' to "ny",
            'ਟ' to "t", 'ਠ' to "th", 'ਡ' to "d", 'ਢ' to "dh", 'ਣ' to "n",
            'ਤ' to "t", 'ਥ' to "th", 'ਦ' to "d", 'ਧ' to "dh", 'ਨ' to "n",
            'ਪ' to "p", 'ਫ' to "ph", 'ਬ' to "b", 'ਭ' to "bh", 'ਮ' to "m",
            'ਯ' to "y", 'ਰ' to "r", 'ਲ' to "l", 'ਵ' to "v",
            'ਸ਼' to "sh", 'ਸ' to "s", 'ਹ' to "h",
        ),
        vowelSigns = mapOf(
            'ਾ' to "aa", 'ਿ' to "i", 'ੀ' to "i", 'ੁ' to "u", 'ੂ' to "u",
            'ੇ' to "e", 'ੈ' to "ai", 'ੋ' to "o", 'ੌ' to "au",
        ),
        virama = '੍',
        anusvara = 'ੰ',
        chandrabindu = 'ਁ',
        nukta = '਼',
        nuktaCombos = mapOf(
            'ਕ' to "q", 'ਖ' to "kh", 'ਗ' to "gh", 'ਜ' to "z", 'ਫ' to "f",
        ),
        specials = emptyMap(),
    )

    private fun transliterateIndic(text: String, tables: IndicTables): String {
        val out = StringBuilder()
        var pending: String? = null // consonant roman, inherent "a" not yet written
        var pendingChar: Char? = null
        fun flush(withInherentA: Boolean) {
            val p = pending ?: return
            out.append(p)
            if (withInherentA) out.append("a")
            pending = null
            pendingChar = null
        }
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            // Special conjunct (e.g. ज्ञ → "gya"): the sequence is
            // one syllable. It becomes the pending consonant with
            // its inherent "a" still owed, so a following vowel
            // sign replaces it (ज्ञा → "gyaa", not "gyaaa") and a
            // following consonant flushes it with the "a" (ज्ञ् → "gya").
            val special = tables.specials.entries.firstOrNull { (seq, _) ->
                text.startsWith(seq, i)
            }
            if (special != null) {
                flush(withInherentA = true)
                pending = special.value.dropLast(1)
                pendingChar = null
                i += special.key.length
                continue
            }
            when {
                tables.independentVowels.containsKey(ch) -> {
                    flush(withInherentA = true)
                    out.append(tables.independentVowels[ch])
                    i++
                }
                tables.consonants.containsKey(ch) -> {
                    flush(withInherentA = true)
                    pending = tables.consonants[ch]
                    pendingChar = ch
                    i++
                }
                tables.vowelSigns.containsKey(ch) -> {
                    if (pending != null) {
                        out.append(pending)
                        out.append(tables.vowelSigns[ch])
                        pending = null
                        pendingChar = null
                    } else {
                        out.append(tables.vowelSigns[ch])
                    }
                    i++
                }
                ch == tables.virama -> {
                    // Kill the inherent "a" — the consonant joins
                    // the next one. Nothing is written yet.
                    pending?.let { out.append(it) }
                    pending = null
                    pendingChar = null
                    i++
                }
                ch == tables.nukta -> {
                    // Re-spell the pending consonant (क + nukta → q).
                    val base = pendingChar
                    if (base != null) {
                        pending = tables.nuktaCombos[base] ?: pending
                    }
                    i++
                }
                ch == tables.anusvara || ch == tables.chandrabindu -> {
                    flush(withInherentA = true)
                    out.append("n")
                    i++
                }
                else -> {
                    // Word boundary (space, punctuation, Latin
                    // text): a pending consonant loses its final
                    // inherent "a" — Hindi/Punjabi schwa deletion
                    // (राम → "ram", not "raama").
                    flush(withInherentA = false)
                    out.append(ch)
                    i++
                }
            }
        }
        // End of text is also a word boundary: drop the final "a".
        flush(withInherentA = false)
        return out.toString()
    }

    // ------------------------------------------------------------------
    // Kana (Hepburn)
    // ------------------------------------------------------------------

    private val HIRAGANA = mapOf(
        'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
        'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
        'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so",
        'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
        'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
        'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho",
        'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo",
        'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
        'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro",
        'わ' to "wa", 'を' to "wo", 'ん' to "n",
        'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go",
        'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
        'だ' to "da", 'ぢ' to "ji", 'づ' to "zu", 'で' to "de", 'ど' to "do",
        'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
        'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po",
        'ゔ' to "vu",
    )
    private val KATAKANA = mapOf(
        'ア' to "a", 'イ' to "i", 'ウ' to "u", 'エ' to "e", 'オ' to "o",
        'カ' to "ka", 'キ' to "ki", 'ク' to "ku", 'ケ' to "ke", 'コ' to "ko",
        'サ' to "sa", 'シ' to "shi", 'ス' to "su", 'セ' to "se", 'ソ' to "so",
        'タ' to "ta", 'チ' to "chi", 'ツ' to "tsu", 'テ' to "te", 'ト' to "to",
        'ナ' to "na", 'ニ' to "ni", 'ヌ' to "nu", 'ネ' to "ne", 'ノ' to "no",
        'ハ' to "ha", 'ヒ' to "hi", 'フ' to "fu", 'ヘ' to "he", 'ホ' to "ho",
        'マ' to "ma", 'ミ' to "mi", 'ム' to "mu", 'メ' to "me", 'モ' to "mo",
        'ヤ' to "ya", 'ユ' to "yu", 'ヨ' to "yo",
        'ラ' to "ra", 'リ' to "ri", 'ル' to "ru", 'レ' to "re", 'ロ' to "ro",
        'ワ' to "wa", 'ヲ' to "wo", 'ン' to "n",
        'ガ' to "ga", 'ギ' to "gi", 'グ' to "gu", 'ゲ' to "ge", 'ゴ' to "go",
        'ザ' to "za", 'ジ' to "ji", 'ズ' to "zu", 'ゼ' to "ze", 'ゾ' to "zo",
        'ダ' to "da", 'ヂ' to "ji", 'ヅ' to "zu", 'デ' to "de", 'ド' to "do",
        'バ' to "ba", 'ビ' to "bi", 'ブ' to "bu", 'ベ' to "be", 'ボ' to "bo",
        'パ' to "pa", 'ピ' to "pi", 'プ' to "pu", 'ペ' to "pe", 'ポ' to "po",
        'ヴ' to "vu",
    )
    private val SMALL_YA = mapOf('ゃ' to "ya", 'ゅ' to "yu", 'ょ' to "yo", 'ャ' to "ya", 'ュ' to "yu", 'ョ' to "yo")
    private val SMALL_VOWEL = mapOf('ぁ' to "a", 'ぃ' to "i", 'ぅ' to "u", 'ぇ' to "e", 'ぉ' to "o", 'ァ' to "a", 'ィ' to "i", 'ゥ' to "u", 'ェ' to "e", 'ォ' to "o")
    private val SOKUON = setOf('っ', 'ッ')
    private val CHOONPU = setOf('ー')

    private fun transliterateKana(text: String, script: RomanScript): String {
        val table = if (script == RomanScript.HIRAGANA) HIRAGANA else KATAKANA
        val out = StringBuilder()
        var doubleNext = false
        for (ch in text) {
            when {
                SOKUON.contains(ch) -> {
                    doubleNext = true
                }
                CHOONPU.contains(ch) -> {
                    // Long-vowel mark: repeat the last vowel.
                    val lastVowel = out.toString().lastOrNull { it in "aeiou" }
                    if (lastVowel != null) out.append(lastVowel)
                }
                SMALL_YA.containsKey(ch) -> {
                    // Palatalise the previous syllable: きゃ → kya,
                    // しゃ → sha, ちゃ → cha, じゃ → ja.
                    val prev = out.toString()
                    val base = when {
                        prev.endsWith("shi") -> prev.dropLast(3) + "sh"
                        prev.endsWith("chi") -> prev.dropLast(3) + "ch"
                        prev.endsWith("ji") -> prev.dropLast(2) + "j"
                        prev.endsWith("i") -> prev.dropLast(1)
                        else -> prev
                    }
                    out.clear()
                    out.append(base)
                    out.append("y")
                    out.append(SMALL_YA[ch]!!.drop(1))
                }
                SMALL_VOWEL.containsKey(ch) -> {
                    // ファ → fa: replace the previous vowel.
                    val prev = out.toString()
                    val base = if (prev.isNotEmpty() && prev.last() in "aeiou") prev.dropLast(1) else prev
                    out.clear()
                    out.append(base)
                    out.append(SMALL_VOWEL[ch])
                }
                table.containsKey(ch) -> {
                    val roman = table[ch]!!
                    if (doubleNext) {
                        doubleNext = false
                        out.append(roman.first())
                    }
                    out.append(roman)
                }
                else -> {
                    doubleNext = false
                    out.append(ch)
                }
            }
        }
        return out.toString()
    }

    // ------------------------------------------------------------------
    // Hangul (Revised Romanization, simplified — no assimilation)
    // ------------------------------------------------------------------

    private val CHOSEONG = listOf(
        "g", "kk", "n", "d", "tt", "r", "m", "b", "pp",
        "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h",
    )
    private val JUNGSEONG = listOf(
        "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa",
        "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i",
    )
    private val JONGSEONG = listOf(
        "", "k", "kk", "ks", "n", "nj", "nh", "t", "l", "lk",
        "lm", "lb", "ls", "lt", "lp", "lh", "m", "p", "ps", "s",
        "ss", "ng", "j", "ch", "k", "t", "p", "h",
    )

    private fun transliterateHangul(text: String): String {
        val out = StringBuilder()
        for (ch in text) {
            val code = ch.code - 0xAC00
            if (code !in 0 until 11172) {
                out.append(ch)
                continue
            }
            val jong = code % 28
            val jung = (code / 28) % 21
            val cho = code / (28 * 21)
            out.append(CHOSEONG[cho])
            out.append(JUNGSEONG[jung])
            out.append(JONGSEONG[jong])
        }
        return out.toString()
    }
}
