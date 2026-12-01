package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GrowthTest {

    private fun stateWithFollower(): QuestState {
        val m = WildMonster(
            id = "m1", species = "ネコ", element = "草",
            maxHp = 40, attack = 6, bodyType = "BEAST",
            designSeed = "forge-v1")
        val base = QuestState(
            captures = listOf(m), partyIds = listOf("m1"))
        return DungeonRules.start(base, Random(2))
    }

    @Test
    fun killXpScalesWithDepth() {
        assertEquals(15, DungeonRules.killXp(1))
        assertEquals(42, DungeonRules.killXp(10))
    }

    @Test
    fun followersGainXpPerKill() {
        val st = stateWithFollower()
        assertEquals(1, st.dungeonRun.followers.size)
        val after = DungeonRules.awardKillXp(st, st.dungeonRun)
        val m = after.captures.first { it.id == "m1" }
        assertEquals(DungeonRules.killXp(1), m.xp)
        assertEquals(1, m.level)
    }

    @Test
    fun repeatedKillsLevelUpPermanently() {
        var st = stateWithFollower()
        val before = st.captures.first { it.id == "m1" }
        repeat(20) { st = DungeonRules.awardKillXp(st, st.dungeonRun) }
        val m = st.captures.first { it.id == "m1" }
        assertTrue("level should rise, was " + m.level, m.level >= 3)
        assertEquals(before.maxHp + 4 * (m.level - 1), m.maxHp)
        assertEquals(before.attack + (m.level - 1), m.attack)
        // The follower copy on the floor carries the grown stats.
        val f = st.dungeonRun.followers.first { it.monster.id == "m1" }
        assertEquals(m.maxHp, f.monster.maxHp)
        assertEquals(m.level, f.monster.level)
    }

    @Test
    fun noFollowersNoChange() {
        val st = DungeonRules.start(QuestState(), Random(2))
        val after = DungeonRules.awardKillXp(st, st.dungeonRun)
        assertEquals(st.captures, after.captures)
    }
}
