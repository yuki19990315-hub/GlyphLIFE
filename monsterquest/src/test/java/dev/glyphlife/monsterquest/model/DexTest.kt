package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DexTest {

    @Test
    fun startRecordsSeenSpecies() {
        val st = DungeonRules.start(QuestState(), Random(11), "forest")
        val spawned = st.dungeonRun.enemies
            .map { it.foe.species.removePrefix("ボス") }.toSet()
        assertTrue(spawned.isNotEmpty())
        assertEquals(spawned, st.dexSeen)
        assertTrue(st.dexOwned.isEmpty())
    }

    @Test
    fun recruitRecordsOwnedSpecies() {
        val run = DungeonRules.start(QuestState(), Random(3)).dungeonRun
        val foe = run.enemies.first().foe
        val after = DungeonRules.tryRecruit(
            QuestState(), run, foe, Random(5), chancePct = 100)
        assertTrue(foe.species in after.dexOwned)
        assertTrue(foe.species in after.dexSeen)
        assertEquals(1, after.captures.size)
    }

    @Test
    fun failedRecruitRecordsNothingOwned() {
        val run = DungeonRules.start(QuestState(), Random(3)).dungeonRun
        val foe = run.enemies.first().foe
        val after = DungeonRules.tryRecruit(
            QuestState(), run, foe, Random(5), chancePct = 0)
        assertTrue(after.dexOwned.isEmpty())
    }
}
