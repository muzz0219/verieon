package com.mozammil.verieon.domain.ringtone

/**
 * Ringtone + trimmer (own code, REA method: Echo's ringtone
 * feature — "set any song as ringtone, with a trimmer dialog to
 * cut the segment" — studied from its public feature list only,
 * reimplemented here from the Android APIs, no Echo code).
 *
 * Pure rules in this file: no Android framework calls except
 * compile-time constants, so it is unit-testable on the JVM.
 * The MediaCodec trimmer lives in [AudioTrimmer], the system
 * install step in [RingtoneInstaller], the saved files in
 * [RingtoneStore].
 */
object RingtoneRules {

    /** Longest segment the trimmer lets the user keep (60 s). */
    const val MAX_TRIM_MS: Long = 60_000L

    /** Shortest segment worth setting (1 s). */
    const val MIN_TRIM_MS: Long = 1_000L

    /** Default segment: the first 30 s (or the whole song if shorter). */
    const val DEFAULT_TRIM_MS: Long = 30_000L

    /** Waveform bars drawn in the trimmer. */
    const val WAVEFORM_BUCKETS: Int = 120

    /** Where the trimmed file is saved inside the app first. */
    const val TRIMMED_EXTENSION: String = "m4a"

    /** The mime type of every trimmed file (AAC in an MP4 container). */
    const val TRIMMED_MIME_TYPE: String = "audio/mp4"

    /**
     * Clamp a [startMs] / [endMs] pair into a legal selection for a
     * song of [durationMs]: ordered, inside the song, at least
     * [MIN_TRIM_MS] long, at most [MAX_TRIM_MS] long. Never throws;
     * a song shorter than the minimum keeps its full length.
     */
    fun clampRange(startMs: Long, endMs: Long, durationMs: Long): Pair<Long, Long> {
        val duration = durationMs.coerceAtLeast(0L)
        var start = startMs.coerceIn(0L, duration)
        var end = endMs.coerceIn(0L, duration)
        if (end <= start) {
            end = (start + MIN_TRIM_MS).coerceAtMost(duration)
            if (end <= start) {
                start = (end - MIN_TRIM_MS).coerceAtLeast(0L)
            }
        }
        if (end - start > MAX_TRIM_MS) {
            end = start + MAX_TRIM_MS
            if (end > duration) {
                end = duration
                start = (end - MAX_TRIM_MS).coerceAtLeast(0L)
            }
        }
        return start to end
    }

    /** Default selection for a song of [durationMs]. */
    fun defaultRange(durationMs: Long): Pair<Long, Long> =
        clampRange(0L, DEFAULT_TRIM_MS, durationMs)

    /** "mm:ss" for a millisecond position (01:05, never negative). */
    fun formatTimeMs(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1_000L)
        return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
    }

    /**
     * Parse a user-typed time ("1:05", "65", "01:05") into
     * milliseconds. Returns null when the text is not a time at all
     * — the caller keeps the previous value and says so, instead of
     * guessing.
     */
    fun parseTimeMs(text: String): Long? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split(":")
        return try {
            when (parts.size) {
                1 -> {
                    val seconds = parts[0].toLong()
                    if (seconds < 0) null else seconds * 1_000L
                }
                2 -> {
                    val minutes = parts[0].toLong()
                    val seconds = parts[1].toLong()
                    if (minutes < 0 || seconds < 0 || seconds >= 60) null
                    else (minutes * 60 + seconds) * 1_000L
                }
                else -> null
            }
        } catch (_: NumberFormatException) {
            null
        }
    }

    /**
     * A safe file name for "<title> ringtone.m4a": filesystem-illegal
     * characters become "-", blank titles become "Verieon ringtone".
     * Never returns a blank name, never contains a path separator.
     */
    fun trimmedFileName(title: String): String {
        val clean = title.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "-")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(80)
            .ifBlank { "Verieon ringtone" }
        return "$clean ringtone.$TRIMMED_EXTENSION"
    }
}

/**
 * Which system sound a trimmed segment becomes. Each type maps to
 * its own RingtoneManager type, its own public folder, and its
 * own MediaStore flag — a notification sound must never land in
 * the ringtone list, and vice versa.
 *
 * The values below are LITERALS, not field references to the
 * Android constants, on purpose: Kotlin does not inline Java
 * `static final` constants, so under plain JVM unit tests the
 * stub android.jar hands back null for those fields and the enum
 * initialiser NPEs (CI run 46498510240, 1 of 632 tests). The
 * literals are the constants' documented values, stable since
 * API 1: RingtoneManager TYPE_RINGTONE = 1, TYPE_NOTIFICATION = 2,
 * TYPE_ALARM = 4; Environment DIRECTORY_RINGTONES = "Ringtones",
 * DIRECTORY_NOTIFICATIONS = "Notifications", DIRECTORY_ALARMS =
 * "Alarms"; MediaStore IS_RINGTONE = "is_ringtone",
 * IS_NOTIFICATION = "is_notification", IS_ALARM = "is_alarm".
 */
enum class SoundType(
    val label: String,
    val ringtoneManagerType: Int,
    val relativePath: String,
    val mediaStoreColumn: String,
) {
    RINGTONE(
        label = "Ringtone",
        ringtoneManagerType = 1,
        relativePath = "Ringtones",
        mediaStoreColumn = "is_ringtone",
    ),
    NOTIFICATION(
        label = "Notification",
        ringtoneManagerType = 2,
        relativePath = "Notifications",
        mediaStoreColumn = "is_notification",
    ),
    ALARM(
        label = "Alarm",
        ringtoneManagerType = 4,
        relativePath = "Alarms",
        mediaStoreColumn = "is_alarm",
    ),
}
