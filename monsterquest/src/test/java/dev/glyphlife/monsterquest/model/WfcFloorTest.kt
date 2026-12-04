package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WfcFloorTest {

    private fun gridText(g: Array<CharArray>): String =
        g.joinToString("\n") { String(it) }

    private fun walkOf(grid: List<String>): Array<BooleanArray> =
        Array(grid.size) { y ->
            BooleanArray(grid[y].length) { x -> grid[y][x] != '#' }
        }

    /** Cells reachable from (sx, sy) over non-wall cells. */
    private fun reachable(grid: List<String>, sx: Int, sy: Int):
        Set<Pair<Int, Int>> {
        val seen = mutableSetOf(sx to sy)
        val queue = mutableListOf(sx to sy)
        var head = 0
        while (head < queue.size) {
            val (x, y) = queue[head++]
            for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                val nx = x + dx
                val ny = y + dy
                if (ny in grid.indices && nx in grid[ny].indices &&
                    grid[ny][nx] != '#' && (nx to ny) !in seen) {
                    seen += nx to ny
                    queue += nx to ny
                }
            }
        }
        return seen
    }

    @Test
    fun sameSeedSameTerrain() {
        val a = WfcFloor.generate(Random(123), 50)
        val b = WfcFloor.generate(Random(123), 50)
        assertNotNull(a)
        assertNotNull(b)
        assertEquals(gridText(a!!.grid), gridText(b!!.grid))
        assertEquals(a.restarts, b.restarts)
        // Different seeds explore different caves.
        val texts = (1L..6L).map { seed ->
            gridText(WfcFloor.generate(Random(seed), 50)!!.grid)
        }
        assertTrue(texts.distinct().size > 1)
    }

    @Test
    fun connectivityAfterRepairAcrossSeeds() {
        for (seed in 1L..60L) {
            val generated = WfcFloor.generate(Random(seed), 50)
            assertNotNull("seed $seed failed to generate", generated)
            val r = generated!!
            val walk = Array(DungeonRules.MAP_H) { y ->
                BooleanArray(DungeonRules.MAP_W) { x ->
                    r.grid[y][x] == '.'
                }
            }
            val comps = WfcFloor.components(walk)
            val total = comps.sumOf { it.size }
            // Post-repair guarantee: exactly one region, so the
            // main region is 100% of the floor (spec asks >= 95%)
            // and no isolated pockets survive.
            assertEquals("seed $seed components", 1, comps.size)
            assertTrue("seed $seed floor cells $total",
                total >= WfcFloor.MIN_FLOOR_CELLS)
            // The border ring stays solid wall.
            for (x in 0 until DungeonRules.MAP_W) {
                assertEquals('#', r.grid[0][x])
                assertEquals('#',
                    r.grid[DungeonRules.MAP_H - 1][x])
            }
            for (y in 0 until DungeonRules.MAP_H) {
                assertEquals('#', r.grid[y][0])
                assertEquals('#',
                    r.grid[y][DungeonRules.MAP_W - 1])
            }
        }
    }

    @Test
    fun repairFillsSmallPockets() {
        // 9x9: a 5x5 main block plus an isolated 3-cell pocket.
        val walk = Array(9) { BooleanArray(9) }
        for (y in 1..5) for (x in 1..5) walk[y][x] = true
        walk[7][6] = true
        walk[7][7] = true
        walk[8][7] = true
        val fixed = WfcFloor.repairConnectivity(walk)
        assertEquals(1, WfcFloor.components(fixed).size)
        assertFalse(fixed[7][6])
        assertFalse(fixed[7][7])
        assertFalse(fixed[8][7])
    }

    @Test
    fun repairTunnelsLargeRegions() {
        // 11x11: a 5x5 main block plus an isolated 4x3 block
        // (12 cells > SMALL_REGION_MAX) — it must be connected
        // by a tunnel, not filled in.
        val walk = Array(11) { BooleanArray(11) }
        for (y in 1..5) for (x in 1..5) walk[y][x] = true
        for (y in 7..9) for (x in 7..10) walk[y][x] = true
        val fixed = WfcFloor.repairConnectivity(walk)
        assertEquals(1, WfcFloor.components(fixed).size)
        for (y in 7..9) for (x in 7..10)
            assertTrue("cell $x,$y filled instead of tunnelled",
                fixed[y][x])
    }

    @Test
    fun negativeCapAttemptsNothing() {
        assertNull(WfcFloor.generate(Random(1), -1))
    }

    @Test
    fun wfcFloorsArePlayable() {
        var found = 0
        for (seed in 1L..400L) {
            val run = DungeonRules.genFloorForTest(
                3, Random(seed), "cave", 50)
            if (!run.wfc) continue
            found++
            assertEquals("normal", run.floorKind)
            // Stairs exist and are reachable from the spawn.
            var stairs: Pair<Int, Int>? = null
            for (y in run.grid.indices)
                for (x in run.grid[y].indices)
                    if (run.grid[y][x] == '>') stairs = x to y
            assertNotNull("seed $seed has no stairs", stairs)
            val reach = reachable(run.grid, run.px, run.py)
            assertTrue("seed $seed stairs unreachable",
                stairs!! in reach)
            // Single connected region: every open cell is
            // reachable from the spawn (no isolated pockets).
            for (y in run.grid.indices)
                for (x in run.grid[y].indices)
                    if (run.grid[y][x] != '#')
                        assertTrue("seed $seed pocket at $x,$y",
                            (x to y) in reach)
            // Everything placed stands on open floor.
            for (e in run.enemies)
                assertTrue(run.grid[e.y][e.x] != '#')
            for (i in run.items)
                assertTrue(run.grid[i.y][i.x] != '#')
            for (t in run.traps)
                assertTrue(run.grid[t.y][t.x] != '#')
            run.event?.let {
                assertTrue(run.grid[it.y][it.x] != '#')
            }
            // The flavour line is in the floor's entry message.
            assertTrue(run.message.contains("うねる岩肌"))
        }
        // With a 35% share of normal cave floors, a few hundred
        // seeds must produce a solid sample of WFC floors.
        assertTrue("only $found WFC floors in 400 seeds", found >= 20)
    }

    @Test
    fun forcedFailureFallsBackToRooms() {
        for (seed in 1L..30L) {
            val run = DungeonRules.genFloorForTest(
                3, Random(seed), "cave", -1)
            assertFalse("seed $seed used WFC despite the cap",
                run.wfc)
            var stairs: Pair<Int, Int>? = null
            for (y in run.grid.indices)
                for (x in run.grid[y].indices)
                    if (run.grid[y][x] == '>') stairs = x to y
            assertNotNull(stairs)
            assertTrue("seed $seed fallback stairs unreachable",
                stairs!! in reachable(run.grid, run.px, run.py))
        }
    }

    @Test
    fun wfcNeverAppliesOutsideScope() {
        for (seed in 1L..60L) {
            // Other areas keep their own generators.
            assertFalse(DungeonRules.genFloorForTest(
                3, Random(seed), "forest", 50).wfc)
            assertFalse(DungeonRules.genFloorForTest(
                3, Random(seed), "volcano", 50).wfc)
            // Boss floors are never WFC.
            assertFalse(DungeonRules.genFloorForTest(
                5, Random(seed), "cave", 50).wfc)
            assertFalse(DungeonRules.genFloorForTest(
                30, Random(seed), "cave", 50).wfc)
        }
    }

    @Test
    fun dungeonStartIsDeterministic() {
        val a = DungeonRules.start(QuestState(), Random(99))
        val b = DungeonRules.start(QuestState(), Random(99))
        assertEquals(a.dungeonRun.grid, b.dungeonRun.grid)
        assertEquals(a.dungeonRun.px, b.dungeonRun.px)
        assertEquals(a.dungeonRun.py, b.dungeonRun.py)
        assertEquals(a.dungeonRun.wfc, b.dungeonRun.wfc)
    }
}
