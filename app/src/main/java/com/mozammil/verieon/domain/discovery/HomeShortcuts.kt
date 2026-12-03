package com.mozammil.verieon.domain.discovery

import com.mozammil.verieon.model.HomeShortcut
import com.mozammil.verieon.model.ShortcutKind
import org.json.JSONArray
import org.json.JSONObject

/**
 * Home shortcuts (R-SHORTCUTS, Slice 2.6): the customisable row of
 * up to 6 shortcuts on Home. Stored in DataStore as one JSON array
 * string; the encode/decode and the cap/dedupe rules are pure and
 * unit-tested ([HomeShortcutsTest]) so the stored list can never
 * grow past the cap or hold the same destination twice.
 *
 * A shortcut points at a real destination only: one of the user's
 * own playlists, a browse page with a stable browseId (charts, new
 * releases), the moods & genres screen, or a mood/genre category
 * page resolved live by name (its server params are never stored —
 * they are opaque and may rotate).
 */
object HomeShortcuts {

    const val MAX_SHORTCUTS = 6

    /** Built-in browse destinations offered in the config screen. */
    val BUILT_IN_DESTINATIONS: List<HomeShortcut> = listOf(
        HomeShortcut(ShortcutKind.BROWSE, "FEmusic_charts", "Charts"),
        HomeShortcut(ShortcutKind.BROWSE, "FEmusic_new_releases", "New releases"),
        HomeShortcut(ShortcutKind.MOODS, "", "Moods & genres"),
        HomeShortcut(ShortcutKind.CATEGORY, "Bollywood & Indian", "Bollywood & Indian"),
    )

    fun encode(shortcuts: List<HomeShortcut>): String {
        val array = JSONArray()
        for (shortcut in shortcuts) {
            array.put(
                JSONObject()
                    .put("kind", shortcut.kind.name)
                    .put("id", shortcut.id)
                    .put("title", shortcut.title),
            )
        }
        return array.toString()
    }

    /** Lenient decode: a malformed entry is skipped, never a crash. */
    fun decode(raw: String?): List<HomeShortcut> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                runCatching {
                    val obj = array.getJSONObject(i)
                    val kind = ShortcutKind.valueOf(obj.getString("kind"))
                    val id = obj.optString("id", "")
                    val title = obj.optString("title", "").trim()
                    if (title.isEmpty()) null else HomeShortcut(kind, id, title)
                }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Add a shortcut: ignored when the destination is already there
     * (same kind + id) or the row is full. Returns the new list.
     */
    fun add(shortcuts: List<HomeShortcut>, shortcut: HomeShortcut): List<HomeShortcut> {
        if (shortcuts.any { it.kind == shortcut.kind && it.id == shortcut.id }) {
            return shortcuts
        }
        if (shortcuts.size >= MAX_SHORTCUTS) return shortcuts
        return shortcuts + shortcut
    }

    fun remove(shortcuts: List<HomeShortcut>, shortcut: HomeShortcut): List<HomeShortcut> =
        shortcuts.filterNot { it.kind == shortcut.kind && it.id == shortcut.id }
}
