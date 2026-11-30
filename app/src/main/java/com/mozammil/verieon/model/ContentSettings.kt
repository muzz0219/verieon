package com.mozammil.verieon.model

import java.util.Locale

/**
 * Content settings enums (fix/content-settings, 1 Dec 2026 — Echo §9
 * Content parity, own code).
 *
 * Every enum round-trips through its [key] string in DataStore, so an
 * unknown stored value always resolves to the default instead of
 * crashing (same pattern as [StreamSource] / [AudioQuality]).
 */

/**
 * App language (#197) and content language (#198) share one option
 * list: the UI itself is English-only, so #197 changes the OS
 * locale + locale-sensitive formatting and #198 changes the YouTube
 * Music `hl` parameter — the Settings row says so plainly. "system"
 * means the device locale, falling back to English.
 */
enum class ContentLanguage(val key: String, val displayName: String) {
    SYSTEM("system", "System default"),
    ENGLISH("en", "English"),
    HINDI("hi", "Hindi"),
    BENGALI("bn", "Bengali"),
    TAMIL("ta", "Tamil"),
    TELUGU("te", "Telugu"),
    MARATHI("mr", "Marathi"),
    URDU("ur", "Urdu"),
    SPANISH("es", "Spanish"),
    FRENCH("fr", "French"),
    GERMAN("de", "German"),
    PORTUGUESE("pt", "Portuguese"),
    RUSSIAN("ru", "Russian"),
    JAPANESE("ja", "Japanese"),
    KOREAN("ko", "Korean"),
    CHINESE("zh", "Chinese (Simplified)");

    companion object {
        fun fromKey(key: String?): ContentLanguage =
            entries.firstOrNull { it.key == key } ?: SYSTEM

        /** Effective BCP-47 code: the choice, or the device language. */
        fun effectiveCode(key: String?): String {
            val language = fromKey(key)
            if (language != SYSTEM) return language.key
            return Locale.getDefault().language.takeIf { it.isNotBlank() } ?: "en"
        }

        /** Effective [Locale] for the app language (#197). */
        fun effectiveLocale(key: String?): Locale {
            val language = fromKey(key)
            if (language != SYSTEM) return Locale(language.key)
            return Locale.getDefault()
        }
    }
}

/**
 * Content country (#199) and suggestions region (#200) share Echo's
 * region list. "system" means the device country, falling back to
 * "US" (the server's default). The country is a request hint, never
 * a catalogue filter: it asks for that country's shelves additively.
 */
enum class ContentRegion(val key: String, val displayName: String) {
    SYSTEM("system", "System default"),
    GLOBAL_US("US", "Global (USA)"),
    INDIA("IN", "India"),
    UNITED_KINGDOM("GB", "United Kingdom"),
    CANADA("CA", "Canada"),
    AUSTRALIA("AU", "Australia"),
    JAPAN("JP", "Japan"),
    SOUTH_KOREA("KR", "South Korea"),
    GERMANY("DE", "Germany"),
    FRANCE("FR", "France"),
    BRAZIL("BR", "Brazil"),
    MEXICO("MX", "Mexico"),
    RUSSIA("RU", "Russia"),
    ITALY("IT", "Italy"),
    SPAIN("ES", "Spain"),
    NETHERLANDS("NL", "Netherlands"),
    SWEDEN("SE", "Sweden"),
    NORWAY("NO", "Norway"),
    DENMARK("DK", "Denmark"),
    FINLAND("FI", "Finland"),
    POLAND("PL", "Poland"),
    TURKEY("TR", "Turkey"),
    SOUTH_AFRICA("ZA", "South Africa"),
    NIGERIA("NG", "Nigeria"),
    INDONESIA("ID", "Indonesia"),
    MALAYSIA("MY", "Malaysia"),
    PHILIPPINES("PH", "Philippines"),
    THAILAND("TH", "Thailand"),
    VIETNAM("VN", "Vietnam"),
    TAIWAN("TW", "Taiwan"),
    HONG_KONG("HK", "Hong Kong"),
    SINGAPORE("SG", "Singapore"),
    ARGENTINA("AR", "Argentina"),
    COLOMBIA("CO", "Colombia"),
    CHILE("CL", "Chile"),
    PERU("PE", "Peru"),
    EGYPT("EG", "Egypt"),
    SAUDI_ARABIA("SA", "Saudi Arabia"),
    UAE("AE", "UAE"),
    ISRAEL("IL", "Israel");

    companion object {
        fun fromKey(key: String?): ContentRegion =
            entries.firstOrNull { it.key == key } ?: SYSTEM

        /** Effective ISO country code: the choice, or the device country. */
        fun effectiveCode(key: String?): String {
            val region = fromKey(key)
            if (region != SYSTEM) return region.key
            return Locale.getDefault().country.takeIf { it.isNotBlank() } ?: "US"
        }
    }
}

/** Recommendation source (#201): YouTube (default) or Spotify. */
enum class RecommendationSource(val key: String, val displayName: String) {
    YOUTUBE("youtube", "YouTube"),
    SPOTIFY("spotify", "Spotify");

    companion object {
        fun fromKey(key: String?): RecommendationSource =
            entries.firstOrNull { it.key == key } ?: YOUTUBE
    }
}

/** Quick-picks source (#202): automatic picks, or most-recently-played first. */
enum class QuickPicksSource(val key: String, val displayName: String) {
    QUICK_PICKS("quick_picks", "Quick picks"),
    LAST_LISTEN("last_listen", "Last listen");

    companion object {
        fun fromKey(key: String?): QuickPicksSource =
            entries.firstOrNull { it.key == key } ?: QUICK_PICKS
    }
}

/** Local-songs folder filter mode (#258): how the folder lists apply. */
enum class LocalFolderFilterMode(val key: String, val displayName: String) {
    EXCLUDE("exclude", "Exclude listed folders"),
    INCLUDE("include", "Only included folders"),
    ALL("all", "Scan all folders");

    companion object {
        fun fromKey(key: String?): LocalFolderFilterMode =
            entries.firstOrNull { it.key == key } ?: EXCLUDE
    }
}

/**
 * Stats top-list length (#252): how many rows the Stats screen's
 * "Top tracks" / "Top artists" lists show. Default 10 (the old
 * hardcoded value).
 */
enum class StatsTopSize(val count: Int, val displayName: String) {
    FIVE(5, "5"),
    TEN(10, "10"),
    TWENTY(20, "20"),
    FIFTY(50, "50");

    companion object {
        fun fromCount(count: Int?): StatsTopSize =
            entries.firstOrNull { it.count == count } ?: TEN
    }
}
