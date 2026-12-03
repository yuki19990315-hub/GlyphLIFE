package dev.glyphlife.monsterquest.pixel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VolcanoThemeTest {

    @Test
    fun volcanoThemeAtEveryDepth() {
        for (depth in listOf(1, 4, 5, 9, 10, 20, 30)) {
            assertEquals("depth $depth", 5,
                DungeonTiles.themeFor(depth, "volcano"))
        }
        // The older areas keep their themes.
        assertEquals(3, DungeonTiles.themeFor(1, "forest"))
        assertEquals(4, DungeonTiles.themeFor(1, "ocean"))
        assertEquals(2, DungeonTiles.themeFor(10, "cave"))
    }

    @Test
    fun volcanoMapRendersDarkBasalt() {
        val grid = listOf("###", "#>#", "###")
        val px = DungeonTiles.renderMap(grid, 0f, 1, "volcano")
        assertEquals(3 * DungeonTiles.CELL * 3 * DungeonTiles.CELL,
            px.size)
        // A real texture, not a flat fill.
        assertTrue(px.distinct().size > 10)
        // Distinct from the cave rendering of the same grid.
        val cave = DungeonTiles.renderMap(grid, 0f, 1, "cave")
        assertTrue(!px.contentEquals(cave))
    }
}
