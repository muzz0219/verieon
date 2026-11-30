package com.mozammil.verieon.ui.settings

/**
 * Typed Settings registry (redesign Stage 1, fix #1 — ARCHITECTURE.md §9).
 *
 * Every shipped setting is one row: key, title, one-line
 * plain-English description, group (the Settings section it lives
 * in), Simple/Advanced level, and search keywords. The Settings UI
 * search is generated from this registry — searching jumps straight
 * to the matching setting's section and highlights it.
 *
 * Stage 1 scope, stated honestly: this registry covers the settings
 * that actually ship today (~40 keys: every row on the Settings
 * screen plus the Advanced rows this stage adds for real
 * PreferencesStore keys that had no Settings UI yet — EQ, Night
 * mode, skip silence, persistent queue, fade-out, shake-to-extend,
 * resume on Bluetooth, spatial audio, cache size, cache alerts,
 * remote client config, IP version). The full ~200-key registry is
 * Stage 3.2 work (ARCHITECTURE.md §9) — the registry mechanism and
 * the Simple/Advanced split land here so that stage only adds rows.
 *
 * A setting is in this registry only if Verieon has working
 * behaviour behind it — no dead switches (the §9.3 rule).
 */
data class SettingEntry(
    /** DataStore key (or a stable id for a navigation row). */
    val key: String,
    /** Row title, as shown in Settings. */
    val title: String,
    /** One plain-English line saying what it does. */
    val description: String,
    /** Settings section — must match a section title on the screen. */
    val group: String,
    /** True = shown in the Simple view (~45 essentials, the default). */
    val simple: Boolean,
    /** Extra search words beyond the title + description. */
    val keywords: List<String> = emptyList(),
)

object SettingsRegistry {

    const val GROUP_PROFILE = "Profile"
    const val GROUP_PLAYBACK = "Playback"
    const val GROUP_AUDIO = "Audio & downloads"
    const val GROUP_PLAYER = "Player"
    const val GROUP_LYRICS = "Lyrics"
    const val GROUP_APPEARANCE = "Appearance"
    const val GROUP_PRIVACY = "Privacy"
    const val GROUP_NETWORK = "Network"
    const val GROUP_SUPPORT = "Support"
    const val GROUP_ABOUT = "About"

    /** Section order on the Settings screen. */
    val groupOrder: List<String> = listOf(
        GROUP_PROFILE,
        GROUP_PLAYBACK,
        GROUP_AUDIO,
        GROUP_PLAYER,
        GROUP_LYRICS,
        GROUP_APPEARANCE,
        GROUP_PRIVACY,
        GROUP_NETWORK,
        GROUP_SUPPORT,
        GROUP_ABOUT,
    )

    /** All shipped settings, in screen order. */
    val all: List<SettingEntry> = listOf(
        // --- Profile (Simple) — choosable avatar, organisation pass ---
        SettingEntry(
            key = "avatar_id",
            title = "Avatar",
            description = "Choose the avatar shown in the bottom navigation.",
            group = GROUP_PROFILE,
            simple = true,
            keywords = listOf("avatar", "profile", "picture", "face"),
        ),
        // --- Playback (Simple) ---
        SettingEntry(
            key = "data_saver",
            title = "Data saver",
            description = "Lower stream quality to save mobile data.",
            group = GROUP_PLAYBACK,
            simple = true,
            keywords = listOf("data", "mobile data", "quality", "save"),
        ),
        // --- Playback (Advanced — real PreferencesStore keys) ---
        SettingEntry(
            key = "eq_enabled",
            title = "Equalizer",
            description = "Turn the equalizer on or off. Bands and presets live in the player.",
            group = GROUP_PLAYBACK,
            simple = false,
            keywords = listOf("eq", "equalizer", "bass", "sound"),
        ),
        SettingEntry(
            key = "night_mode",
            title = "Night mode",
            description = "Gentle compression so quiet parts stay audible late at night.",
            group = GROUP_PLAYBACK,
            simple = false,
            keywords = listOf("night", "compress", "loudness", "quiet"),
        ),
        SettingEntry(
            key = "skip_silence",
            title = "Skip silence",
            description = "Skip the silent gaps at the start and end of songs.",
            group = GROUP_PLAYBACK,
            simple = false,
            keywords = listOf("silence", "gap", "skip"),
        ),
        SettingEntry(
            key = "persistent_queue",
            title = "Remember queue",
            description = "Keep your queue and position when the app restarts.",
            group = GROUP_PLAYBACK,
            simple = false,
            keywords = listOf("queue", "resume", "remember", "restart"),
        ),
        SettingEntry(
            key = "smart_queue",
            title = "Smart Queue",
            description = "When your queue ends, keep playing songs that match " +
                "the mood and your taste. Your own queue order never changes.",
            group = GROUP_PLAYBACK,
            simple = true,
            keywords = listOf("smart queue", "autoplay", "up next", "suggestions", "mood"),
        ),
        SettingEntry(
            key = "fade_out_seconds",
            title = "Sleep timer fade-out",
            description = "How long the music fades out when the sleep timer ends.",
            group = GROUP_PLAYBACK,
            simple = false,
            keywords = listOf("sleep timer", "fade", "fade out"),
        ),
        SettingEntry(
            key = "shake_to_extend_timer",
            title = "Shake to extend timer",
            description = "Shake the phone to add more time to the sleep timer.",
            group = GROUP_PLAYBACK,
            simple = false,
            keywords = listOf("shake", "sleep timer", "extend"),
        ),
        SettingEntry(
            key = "resume_on_bluetooth",
            title = "Resume on Bluetooth",
            description = "Start playing again when a Bluetooth device connects.",
            group = GROUP_PLAYBACK,
            simple = false,
            keywords = listOf("bluetooth", "resume", "headphones"),
        ),
        SettingEntry(
            key = "spatial_audio",
            title = "Spatial audio",
            description = "Widen the stereo image for a more spacious sound.",
            group = GROUP_PLAYBACK,
            simple = false,
            keywords = listOf("spatial", "stereo", "wide", "sound"),
        ),
        // --- Audio & downloads (Simple) ---
        SettingEntry(
            key = "show_codec",
            title = "Show stream info",
            description = "Show the stream under the seek bar in Now Playing.",
            group = GROUP_AUDIO,
            simple = true,
            keywords = listOf("codec", "stream info", "bitrate", "opus"),
        ),
        SettingEntry(
            key = "audio_quality",
            title = "Audio quality",
            description = "High plays the best quality YouTube serves, up to ~160 kbps Opus.",
            group = GROUP_AUDIO,
            simple = true,
            keywords = listOf("quality", "high", "auto", "bitrate"),
        ),
        SettingEntry(
            key = "stream_source",
            title = "Stream source",
            description = "Which stream the player takes — Auto, best quality, or compatibility.",
            group = GROUP_AUDIO,
            simple = true,
            keywords = listOf("stream", "source", "opus", "compatibility"),
        ),
        SettingEntry(
            key = "downloads",
            title = "Downloads",
            description = "Offline songs, download queue and storage.",
            group = GROUP_AUDIO,
            simple = true,
            keywords = listOf("download", "offline", "storage"),
        ),
        SettingEntry(
            key = "download_on_wifi_only",
            title = "Download on Wi-Fi only",
            description = "Downloads wait for Wi-Fi instead of using mobile data.",
            group = GROUP_AUDIO,
            simple = true,
            keywords = listOf("download", "wifi", "mobile data"),
        ),
        SettingEntry(
            key = "smart_downloads",
            title = "Smart downloads",
            description = "Songs you finish 3+ times download themselves on Wi-Fi.",
            group = GROUP_AUDIO,
            simple = true,
            keywords = listOf("download", "smart", "auto"),
        ),
        // --- Audio & downloads (Advanced) ---
        SettingEntry(
            key = "cache_size_mb",
            title = "Cache size",
            description = "How much space the stream cache may use.",
            group = GROUP_AUDIO,
            simple = false,
            keywords = listOf("cache", "storage", "size"),
        ),
        SettingEntry(
            key = "cache_alert_enabled",
            title = "Cache alerts",
            description = "Tell me when the stream cache grows past its limit.",
            group = GROUP_AUDIO,
            simple = false,
            keywords = listOf("cache", "alert", "storage", "notify"),
        ),
        // --- Player (Simple) ---
        SettingEntry(
            key = "player_style",
            title = "Player style",
            description = "Three Now Playing layouts: Full-art, Material, or Apple-style.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("player", "style", "layout", "full-art", "material", "apple"),
        ),
        SettingEntry(
            key = "player_background",
            title = "Player background",
            description = "Blurred artwork, gradient, or minimal behind the player.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("background", "blur", "gradient", "minimal"),
        ),
        SettingEntry(
            key = "artwork_size",
            title = "Artwork size",
            description = "Large near-full-width card, or a compact one.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("artwork", "size", "large", "small", "cover"),
        ),
        SettingEntry(
            key = "hide_thumbnail",
            title = "Hide thumbnail",
            description = "Text and controls only — no artwork. Full-art still shows it.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("thumbnail", "hide", "artwork"),
        ),
        SettingEntry(
            key = "crop_artwork",
            title = "Crop artwork to fill",
            description = "Off fits the whole image inside the card.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("crop", "artwork", "fill", "fit"),
        ),
        SettingEntry(
            key = "artwork_corner_radius",
            title = "Artwork corner radius",
            description = "How rounded the artwork card corners are.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("corner", "radius", "rounded", "artwork"),
        ),
        SettingEntry(
            key = "show_volume_slider",
            title = "Show volume slider",
            description = "In-player volume. Apple-style never shows one.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("volume", "slider"),
        ),
        // --- Lyrics (Simple) ---
        SettingEntry(
            key = "lyrics_auto_scroll",
            title = "Auto-scroll lyrics",
            description = "Follow the song — the active line stays in view.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("lyrics", "scroll", "follow"),
        ),
        SettingEntry(
            key = "lyrics_tap_to_seek",
            title = "Tap a line to seek",
            description = "Tap any synced line to jump to that part of the song.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("lyrics", "tap", "seek", "jump"),
        ),
        SettingEntry(
            key = "lyrics_text_size",
            title = "Lyrics text size",
            description = "Small, default, or large lyric text.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("lyrics", "text size", "font"),
        ),
        SettingEntry(
            key = "lyrics_translation",
            title = "Translate lyrics",
            description = "Show translations under the original. Lyrics text is sent to a translation service.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("lyrics", "translate", "translation", "hindi", "english"),
        ),
        SettingEntry(
            key = "translation_tone",
            title = "Translation tone",
            description = "One tone for every translation — Neutral, Formal, or Casual.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("translation", "tone", "formal", "casual"),
        ),
        // --- Lyrics providers + romanization (Echo §9.9 #228–251) ---
        SettingEntry(
            key = "lyrics_provider_order",
            title = "Lyrics provider priority",
            description = "The order providers are tried in — the first one with lyrics wins.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("lyrics", "provider", "priority", "order", "kugou", "betterlyrics", "paxsenix", "simpmusic", "unison", "youlyplus", "subtitles"),
        ),
        SettingEntry(
            key = "lyrics_fetch_faster",
            title = "Fetch faster lyrics",
            description = "Ask all providers at once and take whichever answers first, ignoring priority.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("lyrics", "fetch", "faster", "parallel"),
        ),
        SettingEntry(
            key = "better_lyrics_api_key",
            title = "BetterLyrics API key",
            description = "Optional key for BetterLyrics cache misses. Cached lyrics need no key.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("lyrics", "betterlyrics", "api", "key"),
        ),
        SettingEntry(
            key = "romanize_master",
            title = "Romanize lyrics",
            description = "Master switch for showing lyrics in Latin letters.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("lyrics", "romanize", "romanization", "latin"),
        ),
        SettingEntry(
            key = "romanize_japanese",
            title = "Romanize: Japanese",
            description = "Romanize Japanese lyrics when the master switch is on.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("romanize", "japanese"),
        ),
        SettingEntry(
            key = "romanize_korean",
            title = "Romanize: Korean",
            description = "Romanize Korean lyrics when the master switch is on.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("romanize", "korean"),
        ),
        SettingEntry(
            key = "romanize_chinese",
            title = "Romanize: Chinese",
            description = "Romanize Chinese lyrics when the master switch is on.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("romanize", "chinese", "pinyin"),
        ),
        SettingEntry(
            key = "romanize_hindi",
            title = "Romanize: Hindi",
            description = "Romanize Hindi lyrics when the master switch is on.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("romanize", "hindi"),
        ),
        SettingEntry(
            key = "romanize_punjabi",
            title = "Romanize: Punjabi",
            description = "Romanize Punjabi lyrics when the master switch is on.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("romanize", "punjabi"),
        ),
        SettingEntry(
            key = "romanize_russian",
            title = "Romanize: Russian",
            description = "Romanize Russian lyrics when the master switch is on.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("romanize", "russian", "cyrillic"),
        ),
        SettingEntry(
            key = "romanize_ukrainian",
            title = "Romanize: Ukrainian",
            description = "Romanize Ukrainian lyrics when the master switch is on.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("romanize", "ukrainian", "cyrillic"),
        ),
        SettingEntry(
            key = "romanize_serbian",
            title = "Romanize: Serbian",
            description = "Romanize Serbian lyrics when the master switch is on.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("romanize", "serbian", "cyrillic"),
        ),
        SettingEntry(
            key = "romanize_bulgarian",
            title = "Romanize: Bulgarian",
            description = "Romanize Bulgarian lyrics when the master switch is on.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("romanize", "bulgarian", "cyrillic"),
        ),
        SettingEntry(
            key = "romanize_belarusian",
            title = "Romanize: Belarusian",
            description = "Romanize Belarusian lyrics when the master switch is on.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("romanize", "belarusian", "cyrillic"),
        ),
        SettingEntry(
            key = "romanize_kyrgyz",
            title = "Romanize: Kyrgyz",
            description = "Romanize Kyrgyz lyrics when the master switch is on.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("romanize", "kyrgyz", "cyrillic"),
        ),
        SettingEntry(
            key = "romanize_macedonian",
            title = "Romanize: Macedonian",
            description = "Romanize Macedonian lyrics when the master switch is on.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("romanize", "macedonian", "cyrillic"),
        ),
        SettingEntry(
            key = "romanize_as_main",
            title = "Romanize as main",
            description = "Show the romanized lyrics as the main text instead of the original script.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("romanize", "main", "primary"),
        ),
        SettingEntry(
            key = "romanize_cyrillic_by_line",
            title = "Romanize Cyrillic by line",
            description = "Transliterate each Cyrillic line on its own instead of the whole block at once.",
            group = GROUP_LYRICS,
            simple = true,
            keywords = listOf("romanize", "cyrillic", "line"),
        ),
        // --- Appearance (Simple) ---
        SettingEntry(
            key = "skin",
            title = "Skin",
            description = "The look of the whole app — Aurora, Orbit, Vinyl Flow, Deck and more.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("skin", "theme", "look", "appearance", "aurora", "orbit", "deck"),
        ),
        SettingEntry(
            key = "liquid_glass",
            title = "Liquid Glass",
            description = "Glassy player background with real blur from the album art.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("glass", "liquid glass", "blur"),
        ),
        SettingEntry(
            key = "liquid_glass_intensity",
            title = "Glass intensity",
            description = "Low is a soft blur, High is the strongest.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("glass", "intensity", "blur"),
        ),
        SettingEntry(
            key = "liquid_glass_tint_from_artwork",
            title = "Tint glass from artwork",
            description = "Colour the glass from the album art. Off means neutral dark glass.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("glass", "tint", "artwork", "colour", "color"),
        ),
        SettingEntry(
            key = "accent_color",
            title = "Accent colour",
            description = "Applies across the whole app, immediately.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("accent", "colour", "color", "theme"),
        ),
        // --- Privacy (Simple) ---
        SettingEntry(
            key = "pause_listen_history",
            title = "Pause listen history",
            description = "Stop recording songs you play.",
            group = GROUP_PRIVACY,
            simple = true,
            keywords = listOf("history", "listen", "pause", "privacy", "record"),
        ),
        SettingEntry(
            key = "pause_search_history",
            title = "Pause search history",
            description = "Stop saving your searches.",
            group = GROUP_PRIVACY,
            simple = true,
            keywords = listOf("history", "search", "pause", "privacy"),
        ),
        // --- Network (Advanced) ---
        SettingEntry(
            key = "proxy",
            title = "Use a proxy",
            description = "Route all Verieon traffic through a proxy.",
            group = GROUP_NETWORK,
            simple = false,
            keywords = listOf("proxy", "network", "http", "socks"),
        ),
        SettingEntry(
            key = "ip_version",
            title = "IP version",
            description = "Force IPv4 when a broken IPv6 network blocks playback, or leave on Auto.",
            group = GROUP_NETWORK,
            simple = false,
            keywords = listOf("ip", "ipv4", "ipv6", "network", "dns"),
        ),
        SettingEntry(
            key = "remote_client_config",
            title = "Remote client config",
            description = "Let Verieon fetch updated player settings when the apps break.",
            group = GROUP_NETWORK,
            simple = false,
            keywords = listOf("remote", "config", "update", "client"),
        ),
        // --- Support (Simple, navigation) ---
        SettingEntry(
            key = "diagnostics",
            title = "Diagnostics",
            description = "Crash log and app info — service status, resolutions, signing key.",
            group = GROUP_SUPPORT,
            simple = true,
            keywords = listOf("diagnostics", "crash", "log", "info", "debug"),
        ),
        SettingEntry(
            key = "updates",
            title = "Updates",
            description = "Check for a new build, and what is coming next.",
            group = GROUP_SUPPORT,
            simple = true,
            keywords = listOf("update", "version", "new build"),
        ),
        // --- About ---
        SettingEntry(
            key = "about",
            title = "About Verieon",
            description = "Version, build, and credits — including Tuned by Mozammil Siddiqui.",
            group = GROUP_ABOUT,
            simple = true,
            keywords = listOf("about", "version", "credits", "logo"),
        ),
    )

    /** Simple view entries (the default view). */
    val simpleEntries: List<SettingEntry> get() = all.filter { it.simple }

    /** Advanced-only entries (shown when Advanced is on). */
    val advancedEntries: List<SettingEntry> get() = all.filter { !it.simple }

    /**
     * Search across ALL shipped settings (both views). Title matches
     * rank first, then description / keyword matches. Results come
     * back in screen order (group, then row order), so a search
     * result always names a real section to jump to.
     */
    fun search(query: String): List<SettingEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val groupRank = groupOrder.withIndex().associate { it.value to it.index }
        val titleHits = mutableListOf<SettingEntry>()
        val otherHits = mutableListOf<SettingEntry>()
        for (entry in all) {
            val title = entry.title.lowercase()
            val haystack = (entry.description.lowercase() + " " +
                entry.keywords.joinToString(" ").lowercase())
            when {
                title.contains(q) -> titleHits += entry
                haystack.contains(q) || entry.group.lowercase().contains(q) -> otherHits += entry
            }
        }
        val byPosition: (SettingEntry) -> Int = { groupRank[it.group] ?: Int.MAX_VALUE }
        return (titleHits.sortedBy(byPosition) + otherHits.sortedBy(byPosition))
    }
}
