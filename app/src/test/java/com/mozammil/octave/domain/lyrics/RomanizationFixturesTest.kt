package com.mozammil.octave.domain.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Slice 2.4: the 150–200-line romanization fixture set (§7.4)
 * through the REAL platform ICU Transliterator + our post-rules.
 * Robolectric provides the Android ICU implementation on the JVM;
 * the post-rules alone are covered by the plain-JVM [RomanizerTest].
 * If a line fails, the fixture expectation and the post-rules are
 * fixed together — never by weakening the test to "close enough".
 */
@RunWith(RobolectricTestRunner::class)
class RomanizationFixturesTest {

    private val romanizer = Romanizer()

    @Test
    fun allFixturesRomanizeAsExpected() {
        val lines = javaClass.classLoader
            ?.getResourceAsStream("fixtures/romanization-fixtures.txt")
            ?.bufferedReader()?.readLines()
            ?: error("missing romanization-fixtures.txt")
        val cases = lines
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { line ->
                val parts = line.split("\t")
                assertEquals("fixture line must be <input>\\t<expected>: $line", 2, parts.size)
                parts[0] to parts[1]
            }
        // The brief requires a 150–200-line fixture set.
        assertTrue("expected 150–200 fixtures, got ${cases.size}", cases.size in 150..200)
        val failures = mutableListOf<String>()
        for ((input, expected) in cases) {
            val actual = romanizer.romanize(input)?.text
            if (actual != expected) {
                failures.add("'$input': expected '$expected', got '$actual'")
            }
        }
        assertTrue(
            "romanization mismatches:\n" + failures.joinToString("\n"),
            failures.isEmpty(),
        )
    }
}
