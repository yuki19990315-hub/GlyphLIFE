package dev.glyphlife.monsterquest.pixel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** HD tile logic: lighting falloff, wall silhouette math,
 *  periodic noise, deterministic decoration. */
class HdTilesTest {

    @Test fun areaKeysNormaliseWithCaveFallback() {
        assertEquals("cave", HdTilesLogic.areaKey("cave"))
        assertEquals("forest", HdTilesLogic.areaKey("forest"))
        assertEquals("ocean", HdTilesLogic.areaKey("ocean"))
        assertEquals("volcano", HdTilesLogic.areaKey("volcano"))
        assertEquals("cave", HdTilesLogic.areaKey("unknown"))
        assertEquals("cave", HdTilesLogic.areaKey(""))
    }

    @Test fun normalLightMatchesApprovedMock() {
        // ~1.18x at the player, 0.30x at 4.4 tiles and beyond.
        assertEquals(1.18f, HdTilesLogic.lightFactor(0f, false, 3), 0.001f)
        assertEquals(0.30f, HdTilesLogic.lightFactor(4.4f, false, 3), 0.001f)
        assertEquals(0.30f, HdTilesLogic.lightFactor(9f, false, 3), 0.001f)
        // Monotonic falloff in between.
        var prev = Float.MAX_VALUE
        for (i in 0..20) {
            val f = HdTilesLogic.lightFactor(i * 0.3f, false, 3)
            assertTrue("not monotonic at $i", f <= prev + 0.0001f)
            prev = f
        }
    }

    @Test fun darkLightTightensToRadiusAndTorchWidens() {
        val noTorch = HdTilesLogic.lightFactor(4f, true, 3)
        val torch = HdTilesLogic.lightFactor(4f, true, 5)
        assertTrue("torch must brighten", torch > noTorch)
        assertEquals(1.10f, HdTilesLogic.lightFactor(0f, true, 3), 0.001f)
        assertEquals(0.62f, HdTilesLogic.lightFactor(3f, true, 3), 0.001f)
        assertEquals(0.62f, HdTilesLogic.lightFactor(5f, true, 5), 0.001f)
        assertEquals(0.16f, HdTilesLogic.lightFactor(12f, true, 3), 0.001f)
        // Dark edge is darker than a normal floor's edge.
        assertTrue(HdTilesLogic.lightFactor(8f, true, 3) <
            HdTilesLogic.lightFactor(8f, false, 3))
    }

    @Test fun lightStopsSpanRadiusAndMatchFactor() {
        for (dark in listOf(false, true)) {
            val stops = HdTilesLogic.lightStops(dark, 3)
            assertEquals(0f, stops.first().first, 0.0001f)
            assertEquals(1f, stops.last().first, 0.0001f)
            val r = HdTilesLogic.lightGradientRadius(dark, 3)
            for ((frac, factor) in stops) {
                assertEquals(HdTilesLogic.lightFactor(frac * r, dark, 3),
                    factor, 0.0001f)
            }
        }
    }

    @Test fun noiseIsPeriodicAndBounded() {
        val p = HdTilesLogic.NOISE_PERIOD
        for (y in listOf(0, 37, 200)) for (x in listOf(0, 91, 255)) {
            val v = HdTilesLogic.noiseAt(x, y)
            assertTrue(abs(v) <= 1f)
            assertEquals(v, HdTilesLogic.noiseAt(x + p, y), 0.0001f)
            assertEquals(v, HdTilesLogic.noiseAt(x, y + p), 0.0001f)
            assertEquals(v, HdTilesLogic.noiseAt(x - p, y - p), 0.0001f)
        }
        // Actually varies (not a flat field).
        val values = (0 until 64).map { HdTilesLogic.noiseAt(it * 4, it * 3) }
        assertTrue(values.distinct().size > 20)
    }

    @Test fun wallAlphaThresholdInsetAndFeather() {
        // Deep inside a wall mass: fully opaque. Far outside: clear.
        assertEquals(1f, HdTilesLogic.wallAlpha(1f, 0f), 0.0001f)
        assertEquals(0f, HdTilesLogic.wallAlpha(0f, 0f), 0.0001f)
        // At the geometric edge (field 0.5) the inset keeps alpha
        // below half, so walls sit slightly inside their cells.
        assertTrue(HdTilesLogic.wallAlpha(0.5f, 0f) < 0.5f)
        // Noise displaces the outline both ways.
        assertTrue(HdTilesLogic.wallAlpha(0.63f, 1f) >
            HdTilesLogic.wallAlpha(0.63f, -1f))
        // Monotonic in field.
        var prev = -1f
        for (i in 0..20) {
            val a = HdTilesLogic.wallAlpha(i / 20f, 0.3f)
            assertTrue(a >= prev)
            prev = a
        }
    }

    @Test fun wallBevelDarkensRimOnly() {
        val rim = HdTilesLogic.wallBevel(0.63f, 0f, 0f)
        val deep = HdTilesLogic.wallBevel(1f, 0f, 0f)
        assertEquals(0.72f, rim, 0.01f)
        assertEquals(1.0f, deep, 0.01f)
        // Bottom-lit gradient: field falling downward brightens.
        assertTrue(HdTilesLogic.wallBevel(0.8f, 0f, -0.027f) >
            HdTilesLogic.wallBevel(0.8f, 0f, 0.027f))
    }

    @Test fun decorIsDeterministicSparseAndRoomOnly() {
        val grid = listOf(
            "###########",
            "#.........#",
            "#.........#",
            "#....>....#",
            "#.........#",
            "###########"
        )
        val terrain = setOf(2 * 11 + 5)
        val a = HdTilesLogic.decorCells(grid, terrain, 42)
        val b = HdTilesLogic.decorCells(grid, terrain, 42)
        assertEquals(a, b)
        for ((code, _) in a) {
            val x = code % 11; val y = code / 11
            assertEquals('.', grid[y][x])
            assertTrue(code !in terrain)
            // Hugs a wall: at least one wall neighbour.
            var walls = 0
            for (dy in -1..1) for (dx in -1..1) {
                if (grid[y + dy][x + dx] == '#') walls++
            }
            assertTrue(walls > 0)
        }
        // Sparse: well under a quarter of the room floor.
        assertTrue(a.size <= 8)
    }

    @Test fun patchesDeterministicAndInsideMap() {
        val a = HdTilesLogic.patches(7, 19, 25)
        val b = HdTilesLogic.patches(7, 19, 25)
        assertEquals(a, b)
        assertTrue(a.isNotEmpty())
        for (p in a) {
            assertTrue(p.cx in 0f..(19 * HdTilesLogic.CELL).toFloat())
            assertTrue(p.cy in 0f..(25 * HdTilesLogic.CELL).toFloat())
            assertTrue(p.rx > 0f && p.ry > 0f)
        }
        assertTrue(HdTilesLogic.patches(8, 19, 25) != a)
    }

    @Test fun floorSeedStableAndAreaSensitive() {
        val grid = listOf("###", "#.#", "###")
        assertEquals(HdTilesLogic.floorSeed(grid, "cave", 1),
            HdTilesLogic.floorSeed(grid, "cave", 1))
        assertTrue(HdTilesLogic.floorSeed(grid, "cave", 1) !=
            HdTilesLogic.floorSeed(grid, "forest", 1))
        assertTrue(HdTilesLogic.floorSeed(grid, "cave", 1) !=
            HdTilesLogic.floorSeed(grid, "cave", 2))
    }
}
