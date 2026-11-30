package com.mozammil.verieon.domain.listen

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Listen Together diagnostics log (Echo §9.8 #196, 1 Dec 2026).
 *
 * An in-memory ring buffer of what the room actually did — connects,
 * welcomes, sync decisions, join requests, approvals, blocks, volume
 * relays, buffering reports, errors, reconnects. Nothing leaves the
 * phone: it is only rendered in the Listen Together settings screen,
 * where the user can copy it or clear it. In-memory on purpose —
 * a room log is diagnostics, not history; it dies with the process
 * and never grows past [MAX_ENTRIES].
 */
@Singleton
class ListenTogetherLog @Inject constructor() {

    data class Entry(
        val atMs: Long,
        val tag: String,
        val message: String,
    ) {
        fun formatted(): String {
            val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(atMs))
            return "$time [$tag] $message"
        }
    }

    companion object {
        const val MAX_ENTRIES = 200
    }

    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    /** Thread-safe: logging happens from socket callbacks and UI alike. */
    @Synchronized
    fun add(tag: String, message: String) {
        _entries.value = (_entries.value + Entry(System.currentTimeMillis(), tag, message))
            .takeLast(MAX_ENTRIES)
    }

    @Synchronized
    fun clear() {
        _entries.value = emptyList()
    }

    /** The whole log as copyable text, newest last. */
    fun asText(): String = _entries.value.joinToString("\n") { it.formatted() }
}
