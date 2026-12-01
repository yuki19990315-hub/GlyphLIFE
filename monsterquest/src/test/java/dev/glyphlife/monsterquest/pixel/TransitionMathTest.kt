package dev.glyphlife.monsterquest.pixel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransitionMathTest {

    @Test
    fun thresholdsStayInsideUnitRange() {
        for (pattern in TransitionPattern.entries) {
            var ny = -1f
            while (ny <= 1f) {
                var nx = -1f
                while (nx <= 1f) {
                    val t = TransitionMath.threshold(pattern, nx, ny)
                    assertTrue("$pattern at $nx,$ny: $t",
                        t > 0f && t <= 1f)
                    nx += 0.1f
                }
                ny += 0.1f
            }
        }
    }

    @Test
    fun nothingFilledAtZeroEverythingFilledAtOne() {
        for (pattern in TransitionPattern.entries) {
            assertFalse(pattern.name,
                TransitionMath.filled(pattern, 0f, 0f, 0f))
            assertFalse(pattern.name,
                TransitionMath.filled(pattern, 1f, 1f, 0f))
            assertTrue(pattern.name,
                TransitionMath.filled(pattern, 0f, 0f, 1f))
            assertTrue(pattern.name,
                TransitionMath.filled(pattern, 1f, -1f, 1f))
        }
    }

    @Test
    fun diamondGrowsFromCentre() {
        val centre = TransitionMath.threshold(
            TransitionPattern.DIAMOND, 0f, 0f)
        val edge = TransitionMath.threshold(
            TransitionPattern.DIAMOND, 0f, -1f)
        val corner = TransitionMath.threshold(
            TransitionPattern.DIAMOND, 1f, 1f)
        assertTrue(centre < edge)
        assertTrue(edge < corner)
        assertEquals(0.98f, corner, 0.001f)
    }

    @Test
    fun irisDependsOnRadiusOnly() {
        val a = TransitionMath.threshold(TransitionPattern.IRIS, 0.5f, 0f)
        val b = TransitionMath.threshold(TransitionPattern.IRIS, 0f, 0.5f)
        assertEquals(a, b, 0.001f)
        assertTrue(TransitionMath.threshold(
            TransitionPattern.IRIS, 0.2f, 0f) < a)
    }

    @Test
    fun clockStartsAtTopAndSweepsClockwise() {
        val top = TransitionMath.threshold(TransitionPattern.CLOCK, 0f, -1f)
        val right = TransitionMath.threshold(
            TransitionPattern.CLOCK, 1f, 0f)
        val bottom = TransitionMath.threshold(
            TransitionPattern.CLOCK, 0f, 1f)
        val left = TransitionMath.threshold(
            TransitionPattern.CLOCK, -1f, 0f)
        assertTrue(top < right)
        assertTrue(right < bottom)
        assertTrue(bottom < left)
    }

    @Test
    fun blindsRepeatPerSector() {
        // Opposite points sit in different sectors but at the same
        // in-sector angle, so their thresholds match.
        val a = TransitionMath.threshold(TransitionPattern.BLINDS, 1f, 0f)
        val b = TransitionMath.threshold(TransitionPattern.BLINDS, -1f, 0f)
        assertEquals(a, b, 0.001f)
        // Within one sector the sweep still runs top-to-side.
        val near = TransitionMath.threshold(
            TransitionPattern.BLINDS, 0.1f, -1f)
        val far = TransitionMath.threshold(
            TransitionPattern.BLINDS, 0.9f, -0.2f)
        assertTrue(near < far)
    }
}
