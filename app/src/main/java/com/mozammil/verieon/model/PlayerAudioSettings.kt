package com.mozammil.verieon.model

/**
 * Player & Audio settings (fix/player-audio, Echo §9.6 #130–178).
 *
 * Own enums for the new settings. Every value is a plain DataStore
 * key string; unknown stored values resolve to the documented
 * default, so a bad value can never leave the app without a setting.
 */

/**
 * Stream-quality ceiling (Echo #131 Wi-Fi / #132 cellular).
 *
 * A ceiling caps the bitrate the format picker may take — it never
 * raises quality above the base [AudioQuality] choice, it only
 * lowers it. LOSSLESS is no cap (the best YouTube serves, ~160 kbps
 * Opus for free accounts; there is no lossless stream — the label
 * is Echo's, kept for parity, and the Settings row says so).
 */
enum class QualityCeiling(val key: String, val maxBitrateBps: Long?) {
    LOW("low", 64_000L),
    MEDIUM("medium", 128_000L),
    HIGH("high", 192_000L),
    LOSSLESS("lossless", null);

    /** Estimated mobile data per hour at the ceiling's bitrate. */
    val dataPerHourLabel: String
        get() = when (this) {
            LOW -> "~30 MB/hr"
            MEDIUM -> "~60 MB/hr"
            HIGH -> "~75 MB/hr"
            LOSSLESS -> "up to ~115 MB/hr"
        }

    companion object {
        fun fromKey(key: String?): QualityCeiling =
            entries.firstOrNull { it.key == key } ?: LOSSLESS
    }
}

/**
 * Audio loudness preset (Echo #149). The values are
 * [android.media.audiofx.LoudnessEnhancer] target gains in
 * millibels — Quiet −600 mB, Normal 0 mB, Loud +300 mB,
 * Aggressive +700 mB — applied only while audio normalisation
 * (#148) is on.
 */
enum class LoudnessPreset(val key: String, val targetGainMb: Int) {
    QUIET("quiet", -600),
    NORMAL("normal", 0),
    LOUD("loud", 300),
    AGGRESSIVE("aggressive", 700);

    companion object {
        fun fromKey(key: String?): LoudnessPreset =
            entries.firstOrNull { it.key == key } ?: NORMAL
    }
}

/**
 * USB-DAC volume mode (Echo #153). Only meaningful while
 * bit-perfect USB-DAC output (#152) is on and a USB DAC is
 * connected.
 *
 * - PURE_BIT_PERFECT: the app volume is locked at 100% — volume
 *   comes from the DAC's own control only, no software gain stage.
 * - HARDWARE: the app volume follows the device music-stream
 *   volume (the volume keys), with all DSP bypassed.
 * - SOFTWARE: the in-player volume slider drives the app volume,
 *   with all DSP bypassed.
 */
enum class UsbDacVolumeMode(val key: String) {
    PURE_BIT_PERFECT("pure_bit_perfect"),
    HARDWARE("hardware"),
    SOFTWARE("software");

    companion object {
        fun fromKey(key: String?): UsbDacVolumeMode =
            entries.firstOrNull { it.key == key } ?: PURE_BIT_PERFECT
    }
}

/**
 * Listening-history retention (Echo #175). Echo's default is "1"
 * with the unit unverified; Verieon reads it as 30 days (one
 * month). FOREVER keeps everything.
 */
enum class HistoryRetention(val key: String, val days: Int?) {
    DAYS_7("7", 7),
    DAYS_30("30", 30),
    DAYS_90("90", 90),
    DAYS_365("365", 365),
    FOREVER("forever", null);

    companion object {
        fun fromKey(key: String?): HistoryRetention =
            entries.firstOrNull { it.key == key } ?: DAYS_30
    }
}
