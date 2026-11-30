package com.mozammil.verieon.domain.player

import org.json.JSONArray
import org.json.JSONObject

/**
 * Equalizer presets + the per-song EQ document (Slice 2.5,
 * ARCHITECTURE.md §7.2).
 *
 * This file is pure Kotlin — no Android audio APIs — so the preset
 * maths and the Room document codec are unit-tested in CI (§12.2).
 *
 * Bands are NEVER hard-coded to 5: the device reports its band count
 * via `Equalizer.getNumberOfBands()`, and every preset below is a
 * *shape* — a gain curve sampled at a normalised position
 * 0.0 (lowest band) … 1.0 (highest band) — which [gainsForBandCount]
 * resamples to whatever band count the device actually has. A
 * 3-band phone and a 7-band phone get the same curve, just sampled
 * at different resolutions.
 *
 * Gains are in millibels, in the same units the stock Equalizer
 * uses for `setBandLevel`. The caller clamps them to the device's
 * `getBandLevelRange()` — presets never assume a range.
 */
object EqPresets {

    /** Preset ids, in UI order. "custom" is whatever the sliders say. */
    val PRESET_IDS = listOf("flat", "bass", "treble", "vocal", "custom")

    fun displayName(presetId: String): String = when (presetId) {
        "bass" -> "Bass Boost"
        "treble" -> "Treble"
        "vocal" -> "Vocal"
        "custom" -> "Custom"
        else -> "Flat"
    }

    /**
     * The gain curve for a preset, as (normalised position → gain in
     * millibels) control points. Positions are band-centre positions
     * across the spectrum, not frequencies — the device's bands are
     * whatever they are, and the curve is sampled across them.
     */
    private fun controlPoints(presetId: String): List<Pair<Float, Int>> = when (presetId) {
        "bass" -> listOf(
            0.0f to 900,
            0.25f to 600,
            0.5f to 0,
            0.75f to -200,
            1.0f to -300,
        )
        "treble" -> listOf(
            0.0f to -300,
            0.25f to -200,
            0.5f to 0,
            0.75f to 500,
            1.0f to 800,
        )
        "vocal" -> listOf(
            0.0f to -400,
            0.25f to 0,
            0.5f to 500,
            0.75f to 600,
            1.0f to 100,
        )
        else -> listOf(0.0f to 0, 1.0f to 0) // flat (and custom: sliders own the levels)
    }

    /**
     * Sample a preset's curve at [bandCount] evenly spaced band
     * positions. Linear interpolation between control points.
     * Returns one millibel gain per band, index 0 = lowest band.
     */
    fun gainsForBandCount(presetId: String, bandCount: Int): List<Int> {
        require(bandCount > 0) { "bandCount must be > 0" }
        if (bandCount == 1) return listOf(0)
        val points = controlPoints(presetId)
        return (0 until bandCount).map { band ->
            val pos = band.toFloat() / (bandCount - 1)
            interpolate(points, pos)
        }
    }

    private fun interpolate(points: List<Pair<Float, Int>>, pos: Float): Int {
        if (pos <= points.first().first) return points.first().second
        if (pos >= points.last().first) return points.last().second
        for (i in 0 until points.size - 1) {
            val (x0, y0) = points[i]
            val (x1, y1) = points[i + 1]
            if (pos in x0..x1) {
                if (x1 == x0) return y0
                val t = (pos - x0) / (x1 - x0)
                return (y0 + t * (y1 - y0)).toInt()
            }
        }
        return points.last().second
    }

    /** Clamp a gain to the device's band-level range (millibels). */
    fun clampGain(gainMillibels: Int, minLevel: Short, maxLevel: Short): Short =
        gainMillibels.coerceIn(minLevel.toInt(), maxLevel.toInt()).toShort()
}

/**
 * The per-song EQ document stored in `track_eq.presetOrBands`
 * (ARCHITECTURE.md §6.3, Slice 2.5). JSON, versioned so a future
 * shape change can migrate instead of misreading old rows.
 *
 * - `preset`: preset id, or "custom" when the sliders were moved.
 * - `bands`: per-band levels in millibels, in device band order.
 *   They are re-applied only when the device reports the same band
 *   count — a different phone (or a different band count) falls
 *   back to the preset curve instead of mis-assigning levels.
 * - `bassBoost`: 0–1000 (the BassBoost strength scale).
 * - `speed`: per-song playback speed, 0.5–2.0 (beat-echo A3).
 */
data class EqState(
    val preset: String = "flat",
    val bands: List<Int> = emptyList(),
    val bassBoost: Int = 0,
    val speed: Float = 1.0f,
)

object EqStateJson {
    private const val VERSION = 1

    fun encode(state: EqState): String {
        val json = JSONObject()
        json.put("v", VERSION)
        json.put("preset", state.preset)
        val bands = JSONArray()
        state.bands.forEach { bands.put(it) }
        json.put("bands", bands)
        json.put("bassBoost", state.bassBoost.coerceIn(0, 1000))
        json.put("speed", state.speed.coerceIn(0.5f, 2.0f).toDouble())
        return json.toString()
    }

    /**
     * Decode a stored document. Returns null when the document is
     * missing, malformed or from a newer version we cannot read —
     * the caller then falls back to the global preset, never a crash.
     */
    fun decode(raw: String?): EqState? {
        if (raw.isNullOrBlank()) return null
        return try {
            val json = JSONObject(raw)
            if (json.optInt("v", 0) != VERSION) return null
            val bands = ArrayList<Int>()
            val bandsJson = json.optJSONArray("bands")
            if (bandsJson != null) {
                for (i in 0 until bandsJson.length()) bands.add(bandsJson.optInt(i))
            }
            EqState(
                preset = json.optString("preset", "flat").ifBlank { "flat" },
                bands = bands,
                bassBoost = json.optInt("bassBoost", 0).coerceIn(0, 1000),
                speed = json.optDouble("speed", 1.0).toFloat().coerceIn(0.5f, 2.0f),
            )
        } catch (_: Exception) {
            null
        }
    }
}
