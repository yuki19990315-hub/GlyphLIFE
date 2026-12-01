package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Test

class DexKillTest {

    @Test
    fun killsAccumulatePerSpecies() {
        var st = QuestState()
        st = DungeonRules.recordKill(st, "ネコ")
        st = DungeonRules.recordKill(st, "ネコ")
        st = DungeonRules.recordKill(st, "トラ")
        assertEquals(2, st.dexKills["ネコ"])
        assertEquals(1, st.dexKills["トラ"])
        assertEquals(2, st.dexKills.size)
    }

    @Test
    fun recordKillLeavesOtherFieldsAlone() {
        val st = QuestState(dexSeen = setOf("ネコ"))
        val after = DungeonRules.recordKill(st, "ネコ")
        assertEquals(st.dexSeen, after.dexSeen)
        assertEquals(st.captures, after.captures)
    }
}
