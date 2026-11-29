package com.mozammil.octave.data.repository

import com.mozammil.octave.data.local.LyricsDao
import com.mozammil.octave.data.local.LyricsEntity
import com.mozammil.octave.data.lrclib.LrcLibClient
import com.mozammil.octave.domain.lyrics.Romanizer
import com.mozammil.octave.domain.lyrics.TranslationTone
import com.mozammil.octave.domain.lyrics.Translator
import com.mozammil.octave.data.local.PreferencesStore
import com.mozammil.octave.model.LrcParser
import com.mozammil.octave.model.LyricsData
import com.mozammil.octave.model.Track
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Result of loading lyrics for one track — the UI tells these three states apart. */
sealed interface LyricsLoadResult {
    data class Loaded(val entity: LyricsEntity, val data: LyricsData) : LyricsLoadResult
    /** LRCLib has no lyrics for this track. Honest empty state, never a fake. */
    data object NotFound : LyricsLoadResult
    /** The network failed — distinct from "no lyrics exist". */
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
     * Romanized lyrics for [track] (LRC text when the source was
     * synced, so timestamps survive; plain lines otherwise).
     * Computed offline on first use, then cached. Returns null
     * when the lyrics carry no Devanagari/Gurmukhi to romanize.
     */
    suspend fun ensureRomanized(track: Track): Result<String?>
}

/**
 * Lyrics repository (Slice 2.4, ARCHITECTURE.md §6.2/§7.4).
 * Fetch-once: a track's lyrics are fetched from LRCLib the first
 * time they are needed and cached in Room; translations and the
 * romanized copy are derived once and cached in the same row.
 */
@Singleton
class DefaultLyricsRepository @Inject constructor(
    private val lrcLibClient: LrcLibClient,
    private val lyricsDao: LyricsDao,
    private val translator: Translator,
    private val romanizer: Romanizer,
    private val preferencesStore: PreferencesStore,
) : LyricsRepository {

    override fun lyricsFlow(videoId: String): Flow<LyricsEntity?> =
        lyricsDao.getFlow(videoId)

    override suspend fun lyricsFor(track: Track): LyricsLoadResult {
        val cached = lyricsDao.get(track.videoId)
        if (cached != null) {
            return LyricsLoadResult.Loaded(cached, cached.toLyricsData())
        }
        val result = lrcLibClient.fetchLyrics(track.artist, track.title)
        val data = result.getOrElse { error ->
            return LyricsLoadResult.Error(
                error.message ?: "Could not reach the lyrics service.",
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
        val cached = if (targetLang == "hi") entity.translatedHi else entity.translatedEn
        if (cached != null) return Result.success(cached)
        val source = sourceLines(entity)
        if (source.isEmpty()) return Result.success(null)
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
        if (entity.romanized != null) return Result.success(entity.romanized)
        // Synced lyrics romanize as LRC (timestamps kept); plain
        // lyrics romanize as plain lines.
        val source = entity.syncedLrc ?: entity.plainText ?: return Result.success(null)
        val romanized = romanizer.romanize(source)?.text ?: return Result.success(null)
        lyricsDao.setRomanized(track.videoId, romanized)
        return Result.success(romanized)
    }

    /**
     * The lines a translation is built from: the synced line texts
     * when they exist, otherwise the plain-lyric lines.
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
    )
}
