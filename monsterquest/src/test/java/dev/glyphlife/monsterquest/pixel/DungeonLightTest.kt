package dev.glyphlife.monsterquest.pixel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DungeonLightTest {

    private fun lum(argb: Int): Double {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return 0.299 * r + 0.587 * g + 0.114 * b
    }

    @Test
    fun darkStartsAtDepth10() {
        assertFalse(DungeonLight.isDark(1))
        assertFalse(DungeonLight.isDark(9))
        assertTrue(DungeonLight.isDark(10))
        assertTrue(DungeonLight.isDark(25))
    }

    @Test
    fun levelBoundariesAtBaseRadius() {
        val r = DungeonLight.BASE_RADIUS
        assertEquals(3, r)
        // Inside the radius: full bright, corners included
        // (Chebyshev distance).
        assertEquals(0, DungeonLight.level(0, 0, r))
        assertEquals(0, DungeonLight.level(r, 0, r))
        assertEquals(0, DungeonLight.level(r, r, r))
        assertEquals(0, DungeonLight.level(-r, r, r))
        // First ring beyond: one step down.
        assertEquals(1, DungeonLight.level(r + 1, 0, r))
        assertEquals(1, DungeonLight.level(r + 1, r + 1, r))
        assertEquals(1, DungeonLight.level(0, -(r + 1), r))
        // Further out: two steps down.
        assertEquals(2, DungeonLight.level(r + 2, 0, r))
        assertEquals(2, DungeonLight.level(r + 2, r + 2, r))
        assertEquals(2, DungeonLight.level(18, 24, r))
    }

    @Test
    fun torchWidensRadius() {
        assertEquals(DungeonLight.BASE_RADIUS, DungeonLight.radius(0))
        assertEquals(DungeonLight.TORCH_RADIUS,
            DungeonLight.radius(1))
        assertEquals(DungeonLight.TORCH_RADIUS,
            DungeonLight.radius(DungeonLight.TORCH_TURNS))
        assertEquals(5, DungeonLight.TORCH_RADIUS)
        val r = DungeonLight.radius(10)
        // Cells dark without a torch are lit with one.
        assertEquals(2, DungeonLight.level(5, 0, DungeonLight.radius(0)))
        assertEquals(0, DungeonLight.level(5, 0, r))
        assertEquals(0, DungeonLight.level(5, 5, r))
        assertEquals(1, DungeonLight.level(6, 0, r))
        assertEquals(2, DungeonLight.level(7, 0, r))
    }

    @Test
    fun shadeLevelZeroIsIdentity() {
        val colors = intArrayOf(
            0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt(),
            0xFF804020.toInt(), 0xFF123456.toInt(), 0x80FFCC00.toInt())
        for (c in colors) {
            assertEquals(c, DungeonLight.shade(c, 0))
        }
    }

    @Test
    fun shadeStepsAreStrictlyDarker() {
        val colors = intArrayOf(
            0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt(),
            0xFFFFCC00.toInt(), 0xFF88AAFF.toInt(), 0xFFEEEEEE.toInt())
        for (c in colors) {
            val l1 = DungeonLight.shade(c, 1)
            val l2 = DungeonLight.shade(c, 2)
            assertTrue("level1 darker: $c", lum(l1) < lum(c))
            assertTrue("level2 darker: $c", lum(l2) < lum(l1))
        }
    }

    @Test
    fun shadeKeepsDominantChannel() {
        // Hue is roughly preserved: the dominant channel of a
        // pure colour stays dominant at both shade steps.
        val cases = listOf(
            0xFFFF0000.toInt() to 16, // red
            0xFF00FF00.toInt() to 8,  // green
            0xFF0000FF.toInt() to 0,  // blue
            0xFFFFFF00.toInt() to -1  // yellow: red == green on top
        )
        for ((c, shift) in cases) {
            for (lv in 1..2) {
                val s = DungeonLight.shade(c, lv)
                val r = (s shr 16) and 0xFF
                val g = (s shr 8) and 0xFF
                val b = s and 0xFF
                if (shift >= 0) {
                    val dom = (s shr shift) and 0xFF
                    val others = listOf(r, g, b) - dom
                    assertTrue("dominant kept for $c lv$lv",
                        others.all { it <= dom })
                } else {
                    assertTrue("yellow stays yellow lv$lv",
                        r == g && r > b)
                }
            }
        }
    }

    @Test
    fun shadeIsDeterministicAndKeepsAlpha() {
        val c = 0x80FF8040.toInt()
        assertEquals(DungeonLight.shade(c, 1), DungeonLight.shade(c, 1))
        assertEquals(DungeonLight.shade(c, 2), DungeonLight.shade(c, 2))
        assertEquals(0x80, (DungeonLight.shade(c, 1) ushr 24))
        assertEquals(0x80, (DungeonLight.shade(c, 2) ushr 24))
        // Fully transparent pixels pass through untouched.
        assertEquals(0, DungeonLight.shade(0, 1))
        assertEquals(0, DungeonLight.shade(0, 2))
    }

    @Test
    fun shadePixelsMapsEveryPixel() {
        val px = intArrayOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0)
        val out = DungeonLight.shadePixels(px, 2)
        assertEquals(px.size, out.size)
        for (i in px.indices) {
            assertEquals(DungeonLight.shade(px[i], 2), out[i])
        }
        // Level 0 is an equal copy.
        val copy = DungeonLight.shadePixels(px, 0)
        assertTrue(px.contentEquals(copy))
    }

    @Test
    fun compositePicksShadePerCellAndCapsStairs() {
        // 7x7 cells of 1px; player centre, radius 1:
        // d<=1 base, d=2 level1, d>=3 level2 -- except stairs,
        // which are capped at level 1.
        val grid = (0 until 7).map { y ->
            (0 until 7).map { x ->
                if (x == 6 && y == 3) '>' else '.'
            }.joinToString("")
        }
        val base = IntArray(49) { 0xFFAAAAAA.toInt() }
        val s1 = IntArray(49) { 0xFF555555.toInt() }
        val s2 = IntArray(49) { 0xFF111111.toInt() }
        val out = DungeonLight.composite(base, s1, s2, grid, 1, 3, 3, 1)
        fun at(x: Int, y: Int) = out[y * 7 + x]
        assertEquals(0xFFAAAAAA.toInt(), at(3, 3)) // player cell
        assertEquals(0xFFAAAAAA.toInt(), at(4, 4)) // d=1
        assertEquals(0xFF555555.toInt(), at(5, 3)) // d=2
        assertEquals(0xFF111111.toInt(), at(0, 0)) // d=3
        assertEquals(0xFF111111.toInt(), at(6, 6)) // d=3
        assertEquals(0xFF555555.toInt(), at(6, 3)) // stairs capped
    }
}
