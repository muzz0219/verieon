package com.mozammil.verieon.domain.player

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mozammil.verieon.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

private val Context.queueDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "octave_queue",
)

/**
 * The saved queue for a resume (Slice 2.5, §7.2): queue + index +
 * position, restored on relaunch. Pure JSON codec in [QueueCodec]
 * (unit-tested in CI); this class is the thin DataStore wrapper.
 *
 * Only the track snapshot is stored — never a stream URL (§6.1:
 * resolved URLs expire in hours). On restore the track is
 * re-resolved like any fresh play.
 *
 * Position saves are throttled by the caller (every ~10 s while
 * playing + on pause); queue/index save immediately on change.
 */
data class SavedQueue(
    val tracks: List<Track>,
    val index: Int,
    val positionMs: Long,
    val savedAtMs: Long,
)

object QueueCodec {
    fun encode(queue: List<Track>, index: Int, positionMs: Long, savedAtMs: Long): String {
        val json = JSONObject()
        json.put("index", index)
        json.put("positionMs", positionMs)
        json.put("savedAtMs", savedAtMs)
        val tracks = JSONArray()
        queue.forEach { track ->
            val t = JSONObject()
            t.put("videoId", track.videoId)
            t.put("title", track.title)
            t.put("artist", track.artist)
            if (track.album != null) t.put("album", track.album)
            if (track.thumbnailUrl != null) t.put("thumbnailUrl", track.thumbnailUrl)
            if (track.durationSeconds != null) t.put("durationSeconds", track.durationSeconds)
            tracks.put(t)
        }
        json.put("tracks", tracks)
        return json.toString()
    }

    /** Returns null when the document is missing or malformed — resume is best-effort. */
    fun decode(raw: String?): SavedQueue? {
        if (raw.isNullOrBlank()) return null
        return try {
            val json = JSONObject(raw)
            val tracks = ArrayList<Track>()
            val tracksJson = json.optJSONArray("tracks") ?: return null
            for (i in 0 until tracksJson.length()) {
                val t = tracksJson.getJSONObject(i)
                tracks.add(
                    Track(
                        videoId = t.optString("videoId").ifBlank { return null },
                        title = t.optString("title"),
                        artist = t.optString("artist"),
                        album = t.optString("album", null),
                        durationSeconds = if (t.has("durationSeconds")) {
                            t.optLong("durationSeconds")
                        } else {
                            null
                        },
                        thumbnailUrl = t.optString("thumbnailUrl", null),
                    ),
                )
            }
            if (tracks.isEmpty()) return null
            SavedQueue(
                tracks = tracks,
                index = json.optInt("index", 0).coerceIn(0, tracks.lastIndex),
                positionMs = json.optLong("positionMs", 0L).coerceAtLeast(0L),
                savedAtMs = json.optLong("savedAtMs", 0L),
            )
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Hotfix 2.4 — clamp a restored queue index to a valid position.
 * [QueueCodec.decode] already clamps, but restore must never index
 * a list on trust: a stale index throws IndexOutOfBoundsException
 * on the Main dispatcher. Pure, unit-tested.
 */
internal fun clampRestoredIndex(index: Int, trackCount: Int): Int {
    if (trackCount <= 0) return 0
    return index.coerceIn(0, trackCount - 1)
}

@Singleton
class QueuePersistence @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val queueKey = stringPreferencesKey("queue_json")
    private val indexKey = intPreferencesKey("queue_index")
    private val positionKey = longPreferencesKey("queue_position_ms")

    suspend fun save(queue: List<Track>, index: Int, positionMs: Long) {
        if (queue.isEmpty()) return
        val encoded = QueueCodec.encode(queue, index, positionMs, System.currentTimeMillis())
        context.queueDataStore.edit { prefs ->
            prefs[queueKey] = encoded
            prefs[indexKey] = index
            prefs[positionKey] = positionMs
        }
    }

    /**
     * Only the position changed (throttled saves while playing).
     * Read-modify-write INSIDE the edit: a transition save that
     * moved the queue to a new index must never be overwritten by
     * a position save that read the old index first (boss bug,
     * 17 Dec 2026: reopening showed the playlist's 1st song
     * instead of the last played).
     */
    suspend fun savePosition(positionMs: Long) {
        context.queueDataStore.edit { prefs ->
            val saved = QueueCodec.decode(prefs[queueKey]) ?: return@edit
            prefs[queueKey] = QueueCodec.encode(
                saved.tracks, saved.index, positionMs, System.currentTimeMillis(),
            )
            prefs[positionKey] = positionMs
        }
    }

    suspend fun load(): SavedQueue? {
        val raw = context.queueDataStore.data.first()[queueKey]
        return QueueCodec.decode(raw)
    }

    suspend fun clear() {
        context.queueDataStore.edit { prefs ->
            prefs.remove(queueKey)
            prefs.remove(indexKey)
            prefs.remove(positionKey)
        }
    }
}
