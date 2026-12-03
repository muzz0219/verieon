package com.mozammil.verieon.ui.common

/**
 * Count + noun with correct singular/plural (Slice 2.3b — the phone
 * verdict caught "1 songs"). Pure — unit-tested on the JVM.
 *
 * `plural(0, "song")` -> "0 songs", `plural(1, "song")` -> "1 song",
 * `plural(2, "song")` -> "2 songs". Pass [plural] for irregular nouns.
 */
fun plural(count: Int, singular: String, plural: String = singular + "s"): String =
    "$count ${if (count == 1) singular else plural}"
