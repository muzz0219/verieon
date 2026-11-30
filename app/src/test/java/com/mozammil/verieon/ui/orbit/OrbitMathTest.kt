package com.mozammil.verieon.ui.orbit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Redesign Stage 3 — Orbit ring math.
 *
 * Pure JVM tests: angle ↔ progress, queue-dot positions,
 * reorder-by-angle, scrub haptic ticks, disc rotation.
 */
class OrbitMathTest {

    @Test
    fun `progress zero is the top of the ring`() {
        assertEquals(0f, progressToAngle(0f), 0.001f)
    }

    @Test
    fun `progress maps clockwise from the top`() {
        assertEquals(90f, progressToAngle(0.25f), 0.001f)
        assertEquals(180f, progressToAngle(0.5f), 0.001f)
        assertEquals(270f, progressToAngle(0.75f), 0.001f)
    }

    @Test
    fun `progress clamps outside zero to one`() {
        assertEquals(0f, progressToAngle(-0.5f), 0.001f)
        assertEquals(0f, progressToAngle(1.5f), 0.001f)
    }

    @Test
    fun `angle and progress round-trip`() {
        for (progress in listOf(0f, 0.1f, 0.33f, 0.5f, 0.77f, 0.99f)) {
            assertEquals(progress, angleToProgress(progressToAngle(progress)), 0.001f)
        }
    }

    @Test
    fun `angle from centre uses clock positions`() {
        assertEquals(0f, angleFromCenter(0f, -10f), 0.001f)
        assertEquals(90f, angleFromCenter(10f, 0f), 0.001f)
        assertEquals(180f, angleFromCenter(0f, 10f), 0.001f)
        assertEquals(270f, angleFromCenter(-10f, 0f), 0.001f)
    }

    @Test
    fun `queue dots spread evenly from the top`() {
        assertEquals(0f, queueDotAngle(0, 4), 0.001f)
        assertEquals(90f, queueDotAngle(1, 4), 0.001f)
        assertEquals(180f, queueDotAngle(2, 4), 0.001f)
        assertEquals(270f, queueDotAngle(3, 4), 0.001f)
    }

    @Test
    fun `single queue dot sits at the top`() {
        assertEquals(0f, queueDotAngle(0, 1), 0.001f)
    }

    @Test
    fun `dot index follows the angle and wraps`() {
        assertEquals(0, dotIndexForAngle(0f, 4))
        assertEquals(1, dotIndexForAngle(90f, 4))
        assertEquals(2, dotIndexForAngle(180f, 4))
        assertEquals(0, dotIndexForAngle(350f, 4))
        assertEquals(0, dotIndexForAngle(359f, 4))
    }

    @Test
    fun `reorder by angle moves the dot to the nearest slot`() {
        val queue = listOf("a", "b", "c", "d")
        // Dragging "a" (slot 0) to 90° lands on slot 1.
        assertEquals(listOf("b", "a", "c", "d"), reorderByAngle(queue, 0, 90f))
        // Dragging "d" (slot 3) to 0° lands on slot 0.
        assertEquals(listOf("d", "a", "b", "c"), reorderByAngle(queue, 3, 0f))
    }

    @Test
    fun `reorder by angle is a no-op in the same slot`() {
        val queue = listOf("a", "b", "c", "d")
        assertEquals(queue, reorderByAngle(queue, 1, 100f))
        assertEquals(queue, reorderByAngle(queue, 0, 400f))
        // Reordering an empty list is a no-op (returns the empty list).
        assertEquals(emptyList<String>(), reorderByAngle(emptyList<String>(), 0, 90f))
    }

    @Test
    fun `scrub ticks every ten seconds crossed`() {
        // 200 s track: 0% -> 15% crosses 10, 20 and 30 s.
        assertEquals(listOf(10L, 20L, 30L), tickSecondsCrossed(0f, 0.15f, 200_000L))
        // Backwards scrub ticks the same boundaries.
        assertEquals(listOf(10L, 20L, 30L), tickSecondsCrossed(0.15f, 0f, 200_000L))
        // No boundary crossed, no tick.
        assertTrue(tickSecondsCrossed(0f, 0.04f, 200_000L).isEmpty())
        // Unknown duration never ticks.
        assertTrue(tickSecondsCrossed(0f, 1f, 0L).isEmpty())
    }

    @Test
    fun `disc rotation is exactly progress times 360`() {
        assertEquals(0f, discRotationDegrees(0f), 0.001f)
        assertEquals(180f, discRotationDegrees(0.5f), 0.001f)
        assertEquals(360f, discRotationDegrees(1f), 0.001f)
    }

    // ---- Verdict fix (30 Nov 2026): dots clamped inside the disc box ----

    @Test
    fun `dot centre inside the box is unchanged`() {
        assertEquals(100f, clampDotCoordinate(100f, 400f, 18f), 0.001f)
    }

    @Test
    fun `dot centre past the bottom edge clamps to the edge`() {
        assertEquals(382f, clampDotCoordinate(500f, 400f, 18f), 0.001f)
    }

    @Test
    fun `dot centre past the top edge clamps to the radius`() {
        assertEquals(18f, clampDotCoordinate(-50f, 400f, 18f), 0.001f)
    }
}
