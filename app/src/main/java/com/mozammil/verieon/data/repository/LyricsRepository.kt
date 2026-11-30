package com.mozammil.verieon.data.repository

import com.mozammil.verieon.data.local.LyricsDao
import com.mozammil.verieon.data.local.LyricsEntity
import com.mozammil.verieon.data.lrclib.LrcLibClient
import com.mozammil.verieon.domain.ai.AiConfigResolver
import com.mozammil.verieon.domain.ai.AiLlmClient
import com.mozammil.verieon.domain.lyrics.TranslationTone
import com.mozammil.verieon.domain.lyrics.Translator
import com.mozammil.verieon.data.local.PreferencesStore
import com.mozammil.verieon.data.lyrics.LyricsProviderChain
import com.mozammil.verieon.data.lyrics.LyricsRequest
import com.mozammil.verieon.domain.lyrics.Romanizer
import com.mozammil.verieon.domain.lyrics.Translator
import com.mozammil.verieon.domain.lyrics.romanizeLines
import com.mozammil.verieon.model.LrcParser
import com.mozammil.verieon.model.LyricsData
import com.mozammil.verieon.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Result of loading lyrics for one track — the UI tells these three states apart. */
sealed interface LyricsLoadResult {
    data class Loaded(val entity: LyricsEntity, val data: LyricsData) : LyricsLoadResult
    /** No provider has lyrics for this track. Honest empty state, never a fake. */
    data object NotFound : LyricsLoadResult
    /** Every enabled provider failed — distinct from "no lyrics exist". */
    data class Error(val message: String) : LyricsLoadResult
}

interface LyricsRepository {
    fun lyricsFlow(videoId: String): Flow<LyricsEntity?>
    suspend fun lyricsFor(track: Track): LyricsLoadResult

    /**
     * Translated lines for [track] in [targetLang] (`"hi"` or `"en"`),
     * newline-joined and aligned with the source lines. Fetches from
     * the translation service on first use, then reads the cache.
     * Returns null when the track has no lyrics to translate.
     */
    suspend fun ensureTranslation(track: Track, targetLang: String): Result<String?>

    /**
     * The FULL romanization of [track]'s lyrics (every script,
     * newline-joined and aligned with the source lines), cached in
     * the `romanized` column on first use. The per-language
     * toggles and the master switch are applied at display time,
     * so this is computed regardless of them. Returns null when
     * the track has no lyrics to romanize.
     */
    suspend fun ensureRomanized(track: Track): Result<String?>
}

/**
 * Lyrics repository (Slice 2.4, ARCHITECTURE.md §6.2/§7.4).
 * Fetch-once: a track's lyrics are fetched from the provider
 * chain the first time they are needed and cached in Room;
 * translations and the romanization are derived once and cached
 * in the same row. The chain order, the enabled providers and
 * fetch-faster all come from the user's settings and are honoured
 * on every fetch (a cached row is never re-fetched).
 */
@Singleton
class DefaultLyricsRepository @Inject constructor(
    private val providerChain: LyricsProviderChain,
    private val lyricsDao: LyricsDao,
    private val translator: Translator,
    private val preferencesStore: PreferencesStore,
    private val aiLlmClient: AiLlmClient,
    private val romanizer: Romanizer,
) : LyricsRepository {

    override fun lyricsFlow(videoId: String): Flow<LyricsEntity?> =
        lyricsDao.getFlow(videoId)

    override suspend fun lyricsFor(track: Track): LyricsLoadResult {
        val cached = lyricsDao.get(track.videoId)
        if (cached != null) {
            return LyricsLoadResult.Loaded(cached, cached.toLyricsData())
        }
        val request = LyricsRequest(
            artist = track.artist,
            title = track.title,
            album = track.album,
            durationSeconds = track.durationSeconds,
            videoId = track.videoId,
        )
        val result = providerChain.fetch(request)
        val data = result.getOrElse { error ->
            return LyricsLoadResult.Error(
                error.message ?: "Could not reach the lyrics services.",
            )
        } ?: return LyricsLoadResult.NotFound
        val entity = LyricsEntity(
            videoId = track.videoId,
            syncedLrc = data.syncedLines?.let { LrcParser.render(it) },
            plainText = data.plainText,
            translatedHi = null,
            translatedEn = null,
            romanized = null,
            provider = data.provider,
            attribution = data.attribution,
            fetchedAt = System.currentTimeMillis(),
        )
        lyricsDao.insert(entity)
        return LyricsLoadResult.Loaded(entity, data)
    }

    override suspend fun ensureTranslation(
        track: Track,
        targetLang: String,
    ): Result<String?> {
        val load = lyricsFor(track)
        val entity = when (load) {
            is LyricsLoadResult.Loaded -> load.entity
            LyricsLoadResult.NotFound -> return Result.success(null)
            is LyricsLoadResult.Error -> return Result.failure(
                IllegalStateException(load.message),
            )
        }
        // Cache lookup is hi/en only — other languages are never
        // read from (or written to) those columns.
        val cached = when (targetLang) {
            "hi" -> entity.translatedHi
            "en" -> entity.translatedEn
            else -> null
        }
        if (cached != null) return Result.success(cached)
        val source = sourceLines(entity)
        if (source.isEmpty()) return Result.success(null)
        // AI Hub route first: the Verieon backend translates, in the
        // chosen model and mode — no key on the phone, the key lives
        // on the server. The result is cached in the existing hi/en
        // columns only — other languages are translated fresh each
        // time (no schema change for a cache column per language).
        // On any LLM failure, hi/en fall back to the free providers;
        // other languages report the honest LLM error instead of a fake.
        val aiConfig = AiConfigResolver.resolve(preferencesStore, targetLang)
        run {
            val llm = aiLlmClient.translateLyrics(source.joinToString("\n"), aiConfig)
            val translated = llm.getOrNull()
            if (translated != null) {
                if (targetLang == "hi") {
                    lyricsDao.setTranslatedHi(track.videoId, translated)
                } else if (targetLang == "en") {
                    lyricsDao.setTranslatedEn(track.videoId, translated)
                }
                return Result.success(translated)
            }
            if (targetLang != "hi" && targetLang != "en") {
                return Result.failure(
                    llm.exceptionOrNull()
                        ?: IllegalStateException("AI translation failed."),
                )
            }
            // hi/en: fall through to the free providers below.
        }
        val tone = TranslationTone.fromKey(
            runCatching { preferencesStore.translationTone.first() }.getOrNull(),
        )
        val translated = translator.translate(
            text = source.joinToString("\n"),
            targetLang = targetLang,
            tone = tone,
        ).getOrElse { error ->
            return Result.failure(error)
        }
        if (targetLang == "hi") {
            lyricsDao.setTranslatedHi(track.videoId, translated)
        } else {
            lyricsDao.setTranslatedEn(track.videoId, translated)
        }
        return Result.success(translated)
    }

    override suspend fun ensureRomanized(track: Track): Result<String?> {
        val load = lyricsFor(track)
        val entity = when (load) {
            is LyricsLoadResult.Loaded -> load.entity
            LyricsLoadResult.NotFound -> return Result.success(null)
            is LyricsLoadResult.Error -> return Result.failure(
                IllegalStateException(load.message),
            )
        }
        entity.romanized?.let { return Result.success(it) }
        val source = sourceLines(entity)
        if (source.isEmpty()) return Result.success(null)
        val settings = runCatching { preferencesStore.romanizationSettings.first() }
            .getOrNull()
            ?: com.mozammil.verieon.domain.lyrics.RomanizationSettings()
        val romanized = romanizeLines(
            lines = source,
            romanizer = romanizer,
            cyrillicByLine = settings.cyrillicByLine,
        ).joinToString("\n")
        lyricsDao.setRomanized(track.videoId, romanized)
        return Result.success(romanized)
    }

    /**
     * The lines a translation/romanization is built from: the
     * synced line texts when they exist, otherwise the plain-lyric
     * lines.
     */
    private fun sourceLines(entity: LyricsEntity): List<String> {
        val synced = entity.syncedLrc?.let { LrcParser.parse(it) }
        if (!synced.isNullOrEmpty()) return synced.map { it.text }
        return entity.plainText?.lines().orEmpty().filter { it.isNotBlank() }
    }
}

/** Rebuild the parsed [LyricsData] from a cached row. */
fun LyricsEntity.toLyricsData(): LyricsData {
    val synced = syncedLrc?.let { LrcParser.parse(it) }?.takeIf { it.isNotEmpty() }
    return LyricsData(
        syncedLines = synced,
        plainText = plainText,
        provider = provider,
        attribution = attribution,
    )
}
