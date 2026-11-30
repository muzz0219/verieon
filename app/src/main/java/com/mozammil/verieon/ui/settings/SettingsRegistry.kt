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

    const val GROUP_ACCOUNT = "Account"
    const val GROUP_PROFILE = "Profile"
    const val GROUP_ACCOUNT = "Account"
    const val GROUP_PLAYBACK = "Playback"
    const val GROUP_MUSIC_FLOW = "Music Flow"
    const val GROUP_AUDIO = "Audio & downloads"
    const val GROUP_PLAYER_AUDIO = "Player & audio"
    const val GROUP_PLAYER = "Player"
    const val GROUP_LYRICS = "Lyrics"
    const val GROUP_AI_STATS = "AI & stats"
    const val GROUP_APPEARANCE = "Appearance"
    const val GROUP_PRIVACY = "Privacy"
    const val GROUP_NETWORK = "Network"
    const val GROUP_SUPPORT = "Support"
    const val GROUP_ABOUT = "About"

    /** Section order on the Settings screen. */
    val groupOrder: List<String> = listOf(
        GROUP_ACCOUNT,
        GROUP_PROFILE,
        GROUP_ACCOUNT,
        GROUP_PLAYBACK,
        GROUP_MUSIC_FLOW,
        GROUP_AUDIO,
        GROUP_PLAYER_AUDIO,
        GROUP_PLAYER,
        GROUP_LYRICS,
        GROUP_AI_STATS,
        GROUP_APPEARANCE,
        GROUP_PRIVACY,
        GROUP_NETWORK,
        GROUP_SUPPORT,
        GROUP_ABOUT,
    )

    /** All shipped settings, in screen order. */
    val all: List<SettingEntry> = listOf(
        // --- Account (Simple, fix/account-system, Echo §9.2) -------
        SettingEntry(
            key = "account_sign_in",
            title = "Account",
            description = "Sign in with Google or a token; switch accounts; log out.",
            group = GROUP_ACCOUNT,
            simple = true,
            keywords = listOf("account", "sign in", "login", "log in", "google", "logout", "log out"),
        ),
        SettingEntry(
            key = "use_login_for_browse",
            title = "Use login for browse",
            description = "Home, charts and search use the signed-in account instead of the anonymous session.",
            group = GROUP_ACCOUNT,
            simple = true,
            keywords = listOf("login", "browse", "account", "signed in"),
        ),
        SettingEntry(
            key = "selected_ytm_playlists",
            title = "Your YouTube Music playlists",
            description = "Pick which of the account's playlists are synced into the library.",
            group = GROUP_ACCOUNT,
            simple = true,
            keywords = listOf("playlist", "library", "sync", "youtube music", "account"),
        ),
        // --- Profile (Simple) — choosable avatar, organisation pass ---
        SettingEntry(
            key = "avatar_id",
            title = "Avatar",
            description = "Choose the avatar shown in the bottom navigation.",
            group = GROUP_PROFILE,
            simple = true,
            keywords = listOf("avatar", "profile", "picture", "face"),
        ),
        // --- Account (Simple) — Integrations hub, 1 Dec 2026 ---
        SettingEntry(
            key = "account",
            title = "Account",
            description = "YouTube Music sync, Spotify connect and Last.fm — your music accounts in one place.",
            group = GROUP_ACCOUNT,
            simple = true,
            keywords = listOf("account", "spotify", "last.fm", "lastfm", "youtube music", "sync", "login", "sign in", "integrations"),
        ),
        SettingEntry(
            key = "ytm_sync",
            title = "YouTube Music sync",
            description = "Sync your liked songs and playlists from your YouTube Music account.",
            group = GROUP_ACCOUNT,
            simple = true,
            keywords = listOf("youtube", "sync", "liked", "playlists", "account", "cookie"),
        ),
        SettingEntry(
            key = "spotify_connect",
            title = "Connect Spotify",
            description = "Connect Spotify for recommendations and import your top tracks and playlists.",
            group = GROUP_ACCOUNT,
            simple = true,
            keywords = listOf("spotify", "connect", "recommendations", "import", "top tracks"),
        ),
        SettingEntry(
            key = "lastfm_scrobble",
            title = "Last.fm scrobbling",
            description = "Scrobble what you play to your Last.fm account.",
            group = GROUP_ACCOUNT,
            simple = true,
            keywords = listOf("last.fm", "lastfm", "scrobble", "scrobbling"),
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
        // --- Music Flow (Dec 2026, Echo §9.7) — the swipe reel ---
        SettingEntry(
            key = "music_flow_enabled",
            title = "Music Flow",
            description = "The full-screen swipe-through reel. Off hides it from the player and the App sheet.",
            group = GROUP_MUSIC_FLOW,
            simple = true,
            keywords = listOf("music flow", "flow", "reel", "swipe", "shorts"),
        ),
        SettingEntry(
            key = "music_flow_autoplay",
            title = "Music Flow autoplay",
            description = "Start playing as soon as Music Flow opens.",
            group = GROUP_MUSIC_FLOW,
            simple = true,
            keywords = listOf("music flow", "autoplay", "auto play"),
        ),
        SettingEntry(
            key = "music_flow_auto_next",
            title = "Music Flow auto-next",
            description = "Move to the next track automatically when one ends.",
            group = GROUP_MUSIC_FLOW,
            simple = true,
            keywords = listOf("music flow", "auto next", "advance"),
        ),
        SettingEntry(
            key = "music_flow_animated_bg",
            title = "Music Flow animated background",
            description = "Slowly zoom the artwork behind each reel track.",
            group = GROUP_MUSIC_FLOW,
            simple = true,
            keywords = listOf("music flow", "animated", "background", "zoom"),
        ),
        SettingEntry(
            key = "music_flow_lyrics",
            title = "Music Flow lyrics",
            description = "Show the synced lyrics inside the reel.",
            group = GROUP_MUSIC_FLOW,
            simple = true,
            keywords = listOf("music flow", "lyrics", "synced"),
        ),
        SettingEntry(
            key = "music_flow_cellular_prefetch",
            title = "Music Flow cellular prefetch",
            description = "Warm up the next reel track's stream on mobile data. Wi-Fi always prefetches.",
            group = GROUP_MUSIC_FLOW,
            simple = false,
            keywords = listOf("music flow", "prefetch", "cellular", "mobile data"),
        ),
        SettingEntry(
            key = "music_flow_hide_recent",
            title = "Music Flow hide recent",
            description = "Keep songs you played recently out of the reel.",
            group = GROUP_MUSIC_FLOW,
            simple = false,
            keywords = listOf("music flow", "hide recent", "recent", "history"),
        ),
        SettingEntry(
            key = "mini_player_style",
            title = "Mini player style",
            description = "Choose the mini-player design — follow your skin, " +
                "or pin one style for every skin.",
            group = GROUP_PLAYBACK,
            simple = true,
            keywords = listOf("mini player", "mini-player", "style", "design", "now playing bar"),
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
        // --- Player & audio (fix/player-audio, Echo §9.6 #130–178, Simple) ---
        SettingEntry(
            key = "wifi_quality_ceiling",
            title = "Audio quality on Wi-Fi",
            description = "Highest quality allowed on Wi-Fi — Lossless, High, Medium, or Low.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("quality", "wifi", "ceiling", "bitrate"),
        ),
        SettingEntry(
            key = "cellular_quality_ceiling",
            title = "Audio quality on mobile data",
            description = "Highest quality allowed on mobile data — Lossless, High, Medium, or Low.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("quality", "cellular", "mobile data", "ceiling", "bitrate"),
        ),
        SettingEntry(
            key = "crossfade_enabled",
            title = "Crossfade",
            description = "Fade the ending song out and the next one in instead of a hard cut.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("crossfade", "fade", "transition"),
        ),
        SettingEntry(
            key = "crossfade_duration_seconds",
            title = "Crossfade duration",
            description = "How long the crossfade lasts.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("crossfade", "duration", "fade", "seconds"),
        ),
        SettingEntry(
            key = "crossfade_gapless",
            title = "Gapless playback",
            description = "No silence between tracks. Off leaves a short gap.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("gapless", "gap", "seamless"),
        ),
        SettingEntry(
            key = "automix_enabled",
            title = "AutoMix",
            description = "DJ-style crossfades with an auto-picked length.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("automix", "dj", "mix", "crossfade"),
        ),
        SettingEntry(
            key = "remember_shuffle_repeat",
            title = "Remember shuffle & repeat",
            description = "Restore shuffle and repeat mode when the app restarts.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("remember", "shuffle", "repeat", "restore"),
        ),
        SettingEntry(
            key = "persistent_shuffle",
            title = "Persistent shuffle",
            description = "Keep shuffle on when you start a different queue.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("shuffle", "persistent", "queue"),
        ),
        SettingEntry(
            key = "audio_normalization",
            title = "Audio normalisation",
            description = "Even out the volume between tracks.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("normalisation", "normalization", "loudness", "volume", "level"),
        ),
        SettingEntry(
            key = "loudness_preset",
            title = "Loudness preset",
            description = "Target loudness for normalisation — Quiet, Normal, Loud, or Aggressive.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("loudness", "preset", "gain", "normalisation"),
        ),
        SettingEntry(
            key = "preload_next",
            title = "Preload next song",
            description = "Cache the next tracks so they start instantly.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("preload", "cache", "next", "gapless"),
        ),
        SettingEntry(
            key = "show_seek_buttons",
            title = "10-second seek buttons",
            description = "Rewind and forward 10 seconds in the player.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("seek", "10 seconds", "rewind", "forward", "buttons"),
        ),
        SettingEntry(
            key = "auto_download_on_like",
            title = "Auto-download on like",
            description = "Liking a song downloads it for offline listening.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("download", "like", "auto", "offline"),
        ),
        SettingEntry(
            key = "download_with_metadata",
            title = "Download with lyrics",
            description = "Save the lyrics next to each download as an .lrc file.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("download", "lyrics", "metadata", "lrc"),
        ),
        SettingEntry(
            key = "auto_skip_on_error",
            title = "Skip to next on error",
            description = "When a song fails to play, jump to the next one. Off pauses instead.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("skip", "error", "fail", "next", "auto-skip"),
        ),
        SettingEntry(
            key = "shuffle_playlist_first",
            title = "Shuffle playlist first",
            description = "Shuffle a playlist before it starts playing.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("shuffle", "playlist", "first"),
        ),
        SettingEntry(
            key = "stop_on_task_clear",
            title = "Stop music on task clear",
            description = "Stop playback when the app is swiped away from recents.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("stop", "task", "recents", "swipe", "clear"),
        ),
        SettingEntry(
            key = "pause_on_mute",
            title = "Pause on mute",
            description = "Pause automatically when the device is muted.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("pause", "mute", "volume", "silent"),
        ),
        SettingEntry(
            key = "keep_screen_on",
            title = "Keep screen on",
            description = "Prevent the screen sleeping while the full player is open.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("screen", "keep", "awake", "sleep"),
        ),
        SettingEntry(
            key = "history_retention",
            title = "History duration",
            description = "How long listening history is kept.",
            group = GROUP_PLAYER_AUDIO,
            simple = true,
            keywords = listOf("history", "duration", "retention", "keep"),
        ),
        // --- Player & audio (Advanced) ---
        SettingEntry(
            key = "automix_debug_overlay",
            title = "AutoMix debug overlay",
            description = "Show AutoMix analysis info on the player.",
            group = GROUP_PLAYER_AUDIO,
            simple = false,
            keywords = listOf("automix", "debug", "overlay", "analysis"),
        ),
        SettingEntry(
            key = "audio_offload",
            title = "Audio offload",
            description = "Hand decoding to hardware for better battery.",
            group = GROUP_PLAYER_AUDIO,
            simple = false,
            keywords = listOf("offload", "hardware", "battery", "decode"),
        ),
        SettingEntry(
            key = "usb_dac_bit_perfect",
            title = "Bit-perfect USB-DAC output",
            description = "When a USB DAC is connected, bypass all processing.",
            group = GROUP_PLAYER_AUDIO,
            simple = false,
            keywords = listOf("usb", "dac", "bit-perfect", "bitperfect", "audio"),
        ),
        SettingEntry(
            key = "usb_dac_volume_mode",
            title = "USB DAC volume mode",
            description = "How volume is handled on the DAC.",
            group = GROUP_PLAYER_AUDIO,
            simple = false,
            keywords = listOf("usb", "dac", "volume", "mode"),
        ),
        SettingEntry(
            key = "preload_limit",
            title = "Preload limit",
            description = "How many upcoming songs are preloaded.",
            group = GROUP_PLAYER_AUDIO,
            simple = false,
            keywords = listOf("preload", "limit", "count"),
        ),
        SettingEntry(
            key = "preload_lyrics",
            title = "Preload lyrics",
            description = "Also cache lyrics for preloaded songs.",
            group = GROUP_PLAYER_AUDIO,
            simple = false,
            keywords = listOf("preload", "lyrics", "cache"),
        ),
        SettingEntry(
            key = "seek_add_up",
            title = "Seek taps add up",
            description = "Quick repeated 10-second taps keep adding instead of resetting.",
            group = GROUP_PLAYER_AUDIO,
            simple = false,
            keywords = listOf("seek", "add", "add-up", "taps"),
        ),
        SettingEntry(
            key = "disable_load_more_repeat_all",
            title = "No load-more on Repeat All",
            description = "Stop loading more songs when Repeat All is on.",
            group = GROUP_PLAYER_AUDIO,
            simple = false,
            keywords = listOf("load more", "repeat", "repeat all", "radio"),
        ),
        SettingEntry(
            key = "autoplay_on_automotive",
            title = "Autoplay on car connect",
            description = "Resume the queue when Android Auto or car mode connects.",
            group = GROUP_PLAYER_AUDIO,
            simple = false,
            keywords = listOf("autoplay", "car", "automotive", "android auto"),
        ),
        SettingEntry(
            key = "audio_fallback_toast",
            title = "Audio-fallback toast",
            description = "Show a toast when playback falls back to a different stream source.",
            group = GROUP_PLAYER_AUDIO,
            simple = false,
            keywords = listOf("toast", "fallback", "stream", "source"),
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
        // --- AI & stats (Simple, navigation — AI Hub track) ---
        SettingEntry(
            key = "ai_hub",
            title = "AI Hub",
            description = "AI-powered lyrics and translations",
            group = GROUP_AI_STATS,
            simple = true,
            keywords = listOf("ai", "hub", "llm", "model", "translation"),
        ),
        SettingEntry(
            key = "listening_summary",
            title = "Listening Summary",
            description = "View your music listening stats",
            group = GROUP_AI_STATS,
            simple = true,
            keywords = listOf("stats", "summary", "listening", "top songs", "top artists"),
        ),
        SettingEntry(
            key = "verieon_wrapped",
            title = "Verieon Wrapped",
            description = "Your year in sound & personal music recap",
            group = GROUP_AI_STATS,
            simple = true,
            keywords = listOf("wrapped", "year", "recap", "year in sound"),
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
        // --- Appearance core (Echo §9.5, Dec 2026) ---
        SettingEntry(
            key = "theme_mode",
            title = "Theme mode",
            description = "Follow the system, or pick light or dark.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("theme", "mode", "light", "dark", "system"),
        ),
        SettingEntry(
            key = "follow_system_theme",
            title = "Follow system theme",
            description = "Automatically switch with the system theme.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("theme", "system", "follow", "dark", "light"),
        ),
        SettingEntry(
            key = "pure_black",
            title = "Pure black",
            description = "True black backgrounds (AMOLED). Dark theme only.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("black", "pure", "amoled", "dark"),
        ),
        SettingEntry(
            key = "pure_black_mini_player",
            title = "Pure-black mini-player",
            description = "A true black mini-player, even with pure black off.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("black", "mini", "player", "amoled"),
        ),
        SettingEntry(
            key = "dynamic_color",
            title = "Dynamic colour",
            description = "Accent colours from your wallpaper. Android 12+.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("dynamic", "colour", "color", "wallpaper", "material you"),
        ),
        SettingEntry(
            key = "monochrome_theme",
            title = "Monochrome theme",
            description = "Everything in shades of grey.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("monochrome", "grey", "gray", "theme"),
        ),
        SettingEntry(
            key = "app_font",
            title = "App font",
            description = "The typeface used across the app — Verieon, system, serif, or a custom font file.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("font", "typeface", "text"),
        ),
        SettingEntry(
            key = "custom_font_name",
            title = "Custom font",
            description = "The imported .ttf or .otf file used as the app font.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("font", "custom", "import", "ttf", "otf"),
        ),
        SettingEntry(
            key = "app_icon",
            title = "App icon",
            description = "The launcher icon — fifteen logo designs to pick from.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("icon", "launcher", "logo"),
        ),
        SettingEntry(
            key = "dynamic_icon",
            title = "Dynamic icon",
            description = "Change the icon with the skin — copper-gold for Aurora, Orbit and Deck, the original note for Cassette.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("icon", "dynamic", "skin"),
        ),
        SettingEntry(
            key = "slim_nav_bar",
            title = "Slim nav bar",
            description = "A shorter bottom navigation bar.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("nav", "bar", "slim", "navigation"),
        ),
        SettingEntry(
            key = "default_open_tab",
            title = "Default open tab",
            description = "Which tab opens when the app starts.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("default", "tab", "home", "search", "library", "start"),
        ),
        SettingEntry(
            key = "default_library_chip",
            title = "Default library chip",
            description = "Which Songs filter the Library opens on.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("library", "chip", "filter", "default", "liked", "downloaded", "played"),
        ),
        SettingEntry(
            key = "density_scale",
            title = "UI density",
            description = "How compact the interface is. Applies immediately.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("density", "size", "compact", "scale"),
        ),
        SettingEntry(
            key = "high_refresh_rate",
            title = "High refresh rate",
            description = "Use the display's fastest refresh rate when available.",
            group = GROUP_APPEARANCE,
            simple = true,
            keywords = listOf("refresh", "rate", "hz", "smooth"),
        ),
        // --- Appearance core: player look (Echo §9.5.4, Dec 2026) ---
        SettingEntry(
            key = "player_buttons_style",
            title = "Player buttons",
            description = "Colour treatment for the transport controls.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("player", "buttons", "style", "colour", "color"),
        ),
        SettingEntry(
            key = "player_slider_style",
            title = "Seek bar style",
            description = "How the seek bar in Now Playing is drawn.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("seek", "slider", "bar", "style", "wavy", "slim"),
        ),
        SettingEntry(
            key = "squiggly_slider",
            title = "Squiggly slider",
            description = "Wavy seek-bar track, whatever the style is.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("squiggly", "slider", "wavy", "seek"),
        ),
        SettingEntry(
            key = "wavy_play_pause",
            title = "Wavy play/pause button",
            description = "The play/pause icon gently bobs while playing.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("wavy", "play", "pause", "button"),
        ),
        SettingEntry(
            key = "hide_player_slider",
            title = "Hide player slider",
            description = "Removes the seek bar from the full player.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("hide", "slider", "seek", "player"),
        ),
        SettingEntry(
            key = "swipe_thumbnail",
            title = "Swipe artwork to skip",
            description = "Swipe the album art left or right to change songs.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("swipe", "artwork", "skip", "thumbnail"),
        ),
        SettingEntry(
            key = "swipe_sensitivity",
            title = "Swipe sensitivity",
            description = "How far to swipe the artwork before the song skips.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("swipe", "sensitivity", "artwork"),
        ),
        SettingEntry(
            key = "canvas_thumbnail",
            title = "Canvas thumbnail",
            description = "Animated equaliser bars at the bottom of the artwork.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("canvas", "thumbnail", "equaliser", "bars"),
        ),
        SettingEntry(
            key = "album_canvas",
            title = "Album canvas",
            description = "Animated canvas waves behind the cover on album pages.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("canvas", "album", "waves"),
        ),
        SettingEntry(
            key = "show_comment_button",
            title = "Show comments button",
            description = "Adds a Comments action that opens the song's YouTube comments.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("comments", "button", "youtube"),
        ),
        SettingEntry(
            key = "player_swipe",
            title = "Player swipe",
            description = "Swipe anywhere on the player screen to skip tracks.",
            group = GROUP_PLAYER,
            simple = true,
            keywords = listOf("player", "swipe", "gesture", "skip"),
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
        SettingEntry(
            key = "listen_together",
            title = "Listen Together",
            description = "Listen in sync with friends — rooms, chat, shared queue.",
            group = GROUP_SUPPORT,
            simple = true,
            keywords = listOf("listen together", "room", "sync", "friends", "jam"),
        ),
        SettingEntry(
            key = "echo_connect",
            title = "Echo Connect",
            description = "Pair with a desktop or another phone on this Wi-Fi — sync playlists and liked songs.",
            group = GROUP_SUPPORT,
            simple = true,
            keywords = listOf("echo connect", "connect", "desktop", "pair", "sync", "lan", "wifi", "code"),
        ),
        SettingEntry(
            key = "admin_panel",
            title = "Admin panel",
            description = "Stats, content and settings — owner sign-in.",
            group = GROUP_SUPPORT,
            simple = true,
            keywords = listOf("admin", "stats", "content", "dashboard"),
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
