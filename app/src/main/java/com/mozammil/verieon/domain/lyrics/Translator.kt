package com.mozammil.verieon.domain.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lyric translation (Slice 2.4, ARCHITECTURE.md §7.4 / §6.5).
 *
 * Opt-in, default OFF (Rule 0.5): the lyric text of the song being
 * translated leaves the phone, and the UI shows the disclosure
 * "Lyrics text is sent to a translation service." the first time
 * the user enables it. Results are cached in the `lyrics` table
 * (translatedHi / translatedEn), so a track is translated once.
 *
 * Providers, in order (no keys — Rule 0.4):
 * 1. Google Translate web endpoint (`translate.googleapis.com`,
 *    the free `gtx` client) — translate a block of lines in one
 *    request, split back on newlines.
 * 2. LibreTranslate public instance — fallback when Google fails
 *    or returns an unusable result.
 *
 * [TranslationTone] (R-TONE): Neutral / Formal / Casual — one tone
 * for every provider. Neither provider takes a tone parameter, so
 * the tone is applied as small deterministic post-rules on the
 * translated text (English only for now; Hindi output is returned
 * as-is — a Hindi formality rewrite without a language model
 * would be guessing, and guessing is not a feature).
 */
enum class TranslationTone(val key: String) {
    NEUTRAL("neutral"),
    FORMAL("formal"),
    CASUAL("casual");

    companion object {
        fun fromKey(key: String?): TranslationTone =
            entries.firstOrNull { it.key == key } ?: NEUTRAL
    }
}

object ToneRules {

    /**
     * Apply [tone] to translated English text. Neutral returns the
     * text untouched. Casual contracts common phrases; Formal
     * expands contractions and tidies the sentence. Pure — unit-tested.
     * Non-English text is returned untouched.
     */
    fun apply(text: String, tone: TranslationTone, targetLang: String): String {
        if (tone == TranslationTone.NEUTRAL || targetLang != "en") return text
        var out = text
        if (tone == TranslationTone.CASUAL) {
            val contractions = listOf(
                Regex("\\bdo not\\b", RegexOption.IGNORE_CASE) to "don't",
                Regex("\\bdoes not\\b", RegexOption.IGNORE_CASE) to "doesn't",
                Regex("\\bdid not\\b", RegexOption.IGNORE_CASE) to "didn't",
                Regex("\\bcannot\\b", RegexOption.IGNORE_CASE) to "can't",
                Regex("\\bwill not\\b", RegexOption.IGNORE_CASE) to "won't",
                Regex("\\bI am\\b") to "I'm",
                Regex("\\byou are\\b", RegexOption.IGNORE_CASE) to "you're",
                Regex("\\bwe are\\b", RegexOption.IGNORE_CASE) to "we're",
                Regex("\\bthey are\\b", RegexOption.IGNORE_CASE) to "they're",
                Regex("\\bit is\\b", RegexOption.IGNORE_CASE) to "it's",
                Regex("\\bthat is\\b", RegexOption.IGNORE_CASE) to "that's",
                Regex("\\bgoing to\\b", RegexOption.IGNORE_CASE) to "gonna",
                Regex("\\bwant to\\b", RegexOption.IGNORE_CASE) to "wanna",
            )
            for ((pattern, replacement) in contractions) {
                out = pattern.replace(out, replacement)
            }
        } else {
            val expansions = listOf(
                Regex("\\bdon't\\b", RegexOption.IGNORE_CASE) to "do not",
                Regex("\\bdoesn't\\b", RegexOption.IGNORE_CASE) to "does not",
                Regex("\\bdidn't\\b", RegexOption.IGNORE_CASE) to "did not",
                Regex("\\bcan't\\b", RegexOption.IGNORE_CASE) to "cannot",
                Regex("\\bwon't\\b", RegexOption.IGNORE_CASE) to "will not",
                Regex("\\bI'm\\b") to "I am",
                Regex("\\byou're\\b", RegexOption.IGNORE_CASE) to "you are",
                Regex("\\bwe're\\b", RegexOption.IGNORE_CASE) to "we are",
                Regex("\\bthey're\\b", RegexOption.IGNORE_CASE) to "they are",
                Regex("\\bit's\\b", RegexOption.IGNORE_CASE) to "it is",
                Regex("\\bthat's\\b", RegexOption.IGNORE_CASE) to "that is",
                Regex("\\bgonna\\b", RegexOption.IGNORE_CASE) to "going to",
                Regex("\\bwanna\\b", RegexOption.IGNORE_CASE) to "want to",
            )
            for ((pattern, replacement) in expansions) {
                out = pattern.replace(out, replacement)
            }
        }
        return out
    }
}

/**
 * Lyric translation (Slice 2.4, ARCHITECTURE.md §7.4 / §6.5).
 * Providers, in order (no keys — Rule 0.4): the Google Translate
 * web endpoint first, LibreTranslate public instance as fallback.
 * Returns `Result.failure` only when both providers fail — the
 * caller shows the honest "Translation unavailable" state and
 * keeps the original lyrics.
 *
 * Bound in AppModule (the default base URLs are plain default
 * arguments, which Hilt cannot provide on its own).
 */
class Translator(
    private val okHttpClient: OkHttpClient,
    private val googleBaseUrl: String = "https://translate.googleapis.com",
    private val libreTranslateBaseUrl: String = "https://libretranslate.com",
) {

    companion object {
        /**
         * Parse a Google `gtx` response (`[[["translated","orig",…]],…]`)
         * into the translated text. Null when the shape is wrong —
         * a malformed translation is discarded, never shown.
         */
        fun parseGoogleResponse(body: String): String? {
            val root = runCatching { JSONArray(body) }.getOrNull() ?: return null
            val sentences = root.optJSONArray(0) ?: return null
            val out = StringBuilder()
            for (i in 0 until sentences.length()) {
                val sentence = sentences.optJSONArray(i) ?: continue
                out.append(sentence.optString(0))
            }
            return out.toString().takeIf { it.isNotBlank() }
        }

        /** Parse a LibreTranslate response (`{"translatedText": "…"}`). Null when unusable. */
        fun parseLibreResponse(body: String): String? {
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
            return json.optString("translatedText").takeIf { it.isNotBlank() }
        }
    }

    /**
     * Translate [text] (one or more lines, `\n`-separated) into
     * [targetLang] (`"hi"` or `"en"`), applying [tone] to the
     * result. Google first, LibreTranslate on any failure. Returns
     * `Result.failure` only when both providers fail — the caller
     * shows the honest "Translation unavailable" state and keeps
     * the original lyrics.
     */
    suspend fun translate(
        text: String,
        targetLang: String,
        tone: TranslationTone = TranslationTone.NEUTRAL,
    ): Result<String> = withContext(Dispatchers.IO) {
        val lines = text.lines()
        val translated = translateBlock(text, targetLang)
            ?.takeIf { it.lines().size == lines.size }
            ?: translateLineByLine(lines, targetLang)
            ?: return@withContext Result.failure(
                IllegalStateException("Translation unavailable — both providers failed."),
            )
        Result.success(ToneRules.apply(translated, tone, targetLang))
    }

    /** One request for the whole block. Null on any failure or empty result. */
    private fun translateBlock(text: String, targetLang: String): String? {
        return translateViaGoogle(text, targetLang)
            ?: translateViaLibre(text, targetLang)
    }

    /** Per-line requests, only when the block result cannot be split back into lines. */
    private fun translateLineByLine(lines: List<String>, targetLang: String): String? {
        val translated = mutableListOf<String>()
        for (line in lines) {
            if (line.isBlank()) {
                translated.add(line)
                continue
            }
            val one = translateViaGoogle(line, targetLang)
                ?: translateViaLibre(line, targetLang)
                ?: return null
            translated.add(one)
        }
        return translated.joinToString("\n")
    }

    private fun translateViaGoogle(text: String, targetLang: String): String? {
        val url = googleBaseUrl.toHttpUrl().newBuilder()
            .addPathSegment("translate_a")
            .addPathSegment("single")
            .addQueryParameter("client", "gtx")
            .addQueryParameter("sl", "auto")
            .addQueryParameter("tl", targetLang)
            .addQueryParameter("dt", "t")
            .addQueryParameter("q", text)
            .build()
        val request = Request.Builder().url(url).get().build()
        return runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                parseGoogleResponse(body)
            }
        }.getOrNull()
    }

    private fun translateViaLibre(text: String, targetLang: String): String? {
        val payload = JSONObject().apply {
            put("q", text)
            put("source", "auto")
            put("target", targetLang)
            put("format", "text")
        }.toString()
        val request = Request.Builder()
            .url("$libreTranslateBaseUrl/translate")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        return runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                parseLibreResponse(body)
            }
        }.getOrNull()
    }
}
