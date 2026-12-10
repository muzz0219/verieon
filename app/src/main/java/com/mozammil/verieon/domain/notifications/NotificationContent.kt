package com.mozammil.verieon.domain.notifications

import java.time.LocalDate
import java.time.MonthDay

/**
 * Verieon push notification copy (10 Dec 2026, boss order).
 *
 * Wording is taken verbatim from `verieon-promotion/push-notifications.md`
 * (Zomato/Swiggy style, English only). The body of every notification
 * is the exact line from that file, emojis kept. The title is "Verieon"
 * for all of them — the wit lives in the body, exactly as written.
 *
 * BOSS RULE (10 Dec 2026): notifications must NEVER all be the same
 * kind. The kinds below keep growing — seasonal / festival, mood,
 * playlist, and whatever we invent next. When adding a new kind:
 * 1) add its lines here, 2) add a `Kind` entry, 3) wire it into
 * [NotificationDecision.decide] as a candidate, 4) add a test.
 * A kind that can never be invented is a kind the user will get
 * bored of — so keep inventing.
 *
 * Three lines from that file are NOT scheduled in v1, and are marked
 * below so nobody wires them up by accident:
 * - "It's 2 AM..." — quiet hours (23:00–07:00); a late-night line can
 *   only fire as an in-session nudge while the user is listening.
 * - "You listened for 3 hours today..." — no listen-duration source
 *   exists (history stores play counts, not minutes listened).
 * - "Your top song this week..." — needs an ai_event_rollups query;
 *   a v2 addition.
 */
object NotificationContent {

    /** Notification kinds, one per trigger. Keep growing this list. */
    enum class Kind {
        MORNING,
        EVENING,
        COMEBACK,
        WEEKEND,
        STREAK,
        DISCOVERY,
        SEASONAL,
        MOOD,
        PLAYLIST,
    }

    data class Message(val title: String, val body: String, val kind: Kind)

    private const val TITLE = "Verieon"

    /** "Come back, we miss you" — sent when the last listen was 2+ days ago. */
    val comeback: List<String> = listOf(
        "Your headphones are feeling lonely. Come say hi? 🎧",
        "It's been a while. Your playlist misses you. 🎵",
        "We saved your spot. The music's still warm. 🔥",
        "Your playlist called. It said you're ignoring it. 📱",
    )

    /** Mood-based lines — a dedicated kind, not just morning filler. */
    val mood: List<String> = listOf(
        "Feeling low? We have just the song for that. 💙",
        "That 'main character' moment needs a soundtrack. 🎬",
        "Sad? Happy? Somewhere in between? We've got a playlist for every you. 🎭",
        "Stressed? One song. That's all it takes. 🧘",
    )

    /** Morning line — the 09:00 greeting. */
    const val GOOD_MORNING =
        "Good morning! Your coffee called — it wants a song with it. ☕🎵"

    /** Friday night line — Friday 19:00 only. */
    const val FRIDAY_NIGHT =
        "Friday night is here. Your weekend playlist is ready. 🎉"

    /** Sunday line — Sunday 09:00 only. */
    const val SUNDAY_SLOW =
        "Sunday slow-down mode: on. Press play. 🛋️"

    /** Discovery lines — only when a liked track went unplayed 30+ days. */
    val discovery: List<String> = listOf(
        "You haven't heard this one yet. Trust us. 🎧",
        "New music just dropped. Your ears deserve first listen. ✨",
        "We found a song that sounds like it was made for you. 👀",
        "Your next favourite song is one tap away. Go on. 👆",
    )

    /** Playful lines — evening rotation. */
    val playful: List<String> = listOf(
        "We won't tell anyone you played that song 47 times. 🤫",
        "Warning: this song may cause spontaneous dancing. 💃",
        "Your ears called. They want a raise. Give them this. 🎧",
        "That song you love? It's even better the second time. 🔁",
    )

    /** Streak milestone body — [days] is 7, 14 or 30. */
    fun streakBody(days: Int): String =
        "$days days in a row! You're on a roll. Keep the streak alive. 🔥"

    /**
     * Seasonal / festival windows. Checked in order — the first window
     * containing [today] wins, so Christmas beats generic winter and
     * New Year beats generic winter too. Windows are approximate
     * (Holi and Diwali move every year); widen them rather than
     * missing the festival. Add new festivals here as they come up.
     */
    private data class SeasonalWindow(
        val start: MonthDay,
        val end: MonthDay,
        val body: String,
    )

    private val seasonalWindows: List<SeasonalWindow> = listOf(
        SeasonalWindow(
            MonthDay.of(12, 20), MonthDay.of(12, 26),
            "Merry Christmas! Your holiday playlist is waiting. 🎄",
        ),
        SeasonalWindow(
            MonthDay.of(12, 28), MonthDay.of(1, 3),
            "Happy New Year! Start it with a song you love. 🎆",
        ),
        SeasonalWindow(
            MonthDay.of(3, 10), MonthDay.of(3, 31),
            "Happy Holi! Add some colour to your playlist. 🎨",
        ),
        SeasonalWindow(
            MonthDay.of(10, 25), MonthDay.of(11, 10),
            "Happy Diwali! Light up your evening with music. 🪔",
        ),
        SeasonalWindow(
            MonthDay.of(6, 15), MonthDay.of(9, 15),
            "Rainy day? The perfect weather for your favourite songs. 🌧️",
        ),
        SeasonalWindow(
            MonthDay.of(4, 1), MonthDay.of(6, 14),
            "Summer heat? Cool down with a fresh playlist. ☀️",
        ),
        SeasonalWindow(
            MonthDay.of(12, 1), MonthDay.of(2, 28),
            "Winter evenings were made for slow songs. ❄️",
        ),
    )

    /**
     * The seasonal body for [today], or null when no festival/season
     * window covers it. Handles windows that cross New Year (start
     * month-day after end month-day).
     */
    fun seasonalBody(today: LocalDate): String? {
        val md = MonthDay.from(today)
        for (window in seasonalWindows) {
            val inWindow = if (window.start <= window.end) {
                md >= window.start && md <= window.end
            } else {
                md >= window.start || md <= window.end
            }
            if (inWindow) return window.body
        }
        return null
    }

    /**
     * Playlist lines — the playlist's own name goes in, so it never
     * reads generic. Fires only when a real playlist went unplayed
     * for 14+ days (see [NotificationDecision.PLAYLIST_UNPLAYED_DAYS]).
     */
    fun playlistBody(name: String): String = when (
        (name.hashCode() and Int.MAX_VALUE) % 3
    ) {
        0 -> "Your playlist \"$name\" misses you. Give it a spin? 🎶"
        1 -> "\"$name\" hasn't played in a while — perfect time to revisit it. 🔁"
        else -> "In the mood for \"$name\"? It's been waiting for you. 🎧"
    }

    /** Morning pool: the greeting + the mood lines. */
    val morningPool: List<String> get() = listOf(GOOD_MORNING) + mood

    /** Evening pool: the playful lines. */
    val eveningPool: List<String> get() = playful

    fun message(body: String, kind: Kind): Message = Message(TITLE, body, kind)
}
