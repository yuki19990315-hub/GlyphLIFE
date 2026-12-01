package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.random.Random

class AreaDepthTest {

    @Test
    fun recordDepthTracksPerAreaAndGlobal() {
        var st = QuestState()
        st = DungeonRules.recordDepth(st, "cave", 7)
        st = DungeonRules.recordDepth(st, "forest", 3)
        assertEquals(7, st.maxDepthByArea["cave"])
        assertEquals(3, st.maxDepthByArea["forest"])
        assertNull(st.maxDepthByArea["ocean"])
        assertEquals(7, st.maxDepth)
    }

    @Test
    fun recordDepthNeverLowers() {
        var st = DungeonRules.recordDepth(QuestState(), "cave", 9)
        st = DungeonRules.recordDepth(st, "cave", 4)
        assertEquals(9, st.maxDepthByArea["cave"])
        assertEquals(9, st.maxDepth)
    }

    @Test
    fun enteringAnAreaRecordsDepthOne() {
        val cave = DungeonRules.start(QuestState(), Random(1))
        assertEquals(1, cave.maxDepthByArea["cave"])
        val forest = DungeonRules.start(
            QuestState(), Random(1), area = "forest")
        assertEquals(1, forest.maxDepthByArea["forest"])
        assertNull(forest.maxDepthByArea["cave"])
    }
}
