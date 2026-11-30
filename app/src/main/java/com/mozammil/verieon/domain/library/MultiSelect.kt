package com.mozammil.verieon.domain.library

/**
 * Multi-select state (Library slice, after 2.6).
 *
 * Immutable value — every op returns a new [MultiSelect], so the
 * state is trivially unit-testable and the UI just holds one instance
 * in `remember`. Selection is by videoId for songs, and by playlist
 * id (as a string) for playlists; the two never mix on one screen.
 */
data class MultiSelect(
    val selected: Set<String> = emptySet(),
) {
    val count: Int get() = selected.size
    val isEmpty: Boolean get() = selected.isEmpty()

    fun isSelected(id: String): Boolean = id in selected

    fun toggle(id: String): MultiSelect =
        if (id in selected) copy(selected = selected - id)
        else copy(selected = selected + id)

    fun selectAll(ids: Collection<String>): MultiSelect =
        copy(selected = selected + ids)

    fun clear(): MultiSelect = copy(selected = emptySet())
}
