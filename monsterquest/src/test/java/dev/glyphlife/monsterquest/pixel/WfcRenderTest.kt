package dev.glyphlife.monsterquest.pixel

import dev.glyphlife.monsterquest.model.DungeonRules
import dev.glyphlife.monsterquest.model.WfcFloor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WfcRenderTest {

    @Test
    fun wfcGridRendersWithAutotileEdges() {
        val r = WfcFloor.generate(Random(7), 50)
        assertNotNull(r)
        val rows = r!!.grid.map { String(it) }.toMutableList()
        // Mark a stairs cell like a real floor so the stairs
        // drawing path is exercised too.
        outer@ for (y in rows.indices) {
            for (x in rows[y].indices) {
                if (rows[y][x] == '.') {
                    rows[y] = rows[y].substring(0, x) + ">" +
                        rows[y].substring(x + 1)
                    break@outer
                }
            }
        }
        val px = DungeonTiles.renderMap(rows, 0f, 3, "cave")
        assertEquals(
            DungeonRules.MAP_W * DungeonTiles.CELL *
                DungeonRules.MAP_H * DungeonTiles.CELL,
            px.size)
        // The organic shapes exercise the blob-mask edge code:
        // the render must be a rich texture, not a flat fill,
        // and visibly different from an all-wall map.
        assertTrue("distinct colours ${px.distinct().size}",
            px.distinct().size > 50)
        val walls = List(DungeonRules.MAP_H) {
            "#".repeat(DungeonRules.MAP_W)
        }
        val wallPx = DungeonTiles.renderMap(walls, 0f, 3, "cave")
        assertTrue(!px.contentEquals(wallPx))
    }
}
