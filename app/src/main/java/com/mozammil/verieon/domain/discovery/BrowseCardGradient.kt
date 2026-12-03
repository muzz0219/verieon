package com.mozammil.verieon.domain.discovery

/**
 * Browse-card gradients (Search browse grid, Echo-style).
 *
 * The moods & genres API returns names only — no artwork — so each
 * category card gets a colourful gradient picked DETERMINISTICALLY
 * from its name. Same name → same gradient on every launch and every
 * device; no category is ever given a photo it does not have, and no
 * category is hardcoded (the names come from the live
 * `browseMoodsAndGenres()` response).
 *
 * Pure JVM (ARGB Longs, like [com.mozammil.verieon.ui.skin.Skin]);
 * the UI converts with `Color(argb)` at the call site.
 */
object BrowseCardGradient {

    /** (start, end) ARGB pairs — bright, Echo-card-like. */
    val palette: List<Pair<Long, Long>> = listOf(
        0xFFF97316L to 0xFFDC2626L, // orange → red
        0xFFEC4899L to 0xFF8B5CF6L, // pink → purple
        0xFF22C55EL to 0xFF0D9488L, // green → teal
        0xFF3B82F6L to 0xFF6366F1L, // blue → indigo
        0xFFF59E0BL to 0xFFEA580CL, // amber → orange
        0xFF8B5CF6L to 0xFFD946EFL, // violet → fuchsia
        0xFF14B8A6L to 0xFF06B6D4L, // teal → cyan
        0xFFF43F5EL to 0xFFEF4444L, // rose → red
    )

    /** Deterministic gradient for a category name. */
    fun gradientFor(name: String): Pair<Long, Long> {
        val index = (name.hashCode() and Int.MAX_VALUE) % palette.size
        return palette[index]
    }

    /** Gradient from YouTube's own stripe colour when the server
     *  sent one (1 Dec 2026, live probe): the stripe is the card's
     *  top colour, darkened to 65% at the bottom — the authentic
     *  per-category colour instead of a name hash. Falls back to
     *  the name-derived palette when the server sent no colour. */
    fun gradientFor(name: String, stripeColor: Int?): Pair<Long, Long> {
        val stripe = stripeColor ?: return gradientFor(name)
        val argb = stripe.toLong() and 0xFFFFFFFFL
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        val dark = 0xFF000000L or
            ((r * 65 / 100) shl 16) or
            ((g * 65 / 100) shl 8) or
            (b * 65 / 100)
        return argb to dark
    }
}
