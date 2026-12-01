package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DexRewardTest {

    private fun foeOf(name: String): WildMonster {
        val def = SpeciesCatalog.all.first { it.name == name }
        return WildMonster(
            id = "foe-" + name, species = name, element = def.element,
            maxHp = 20, attack = 3, bodyType = def.body.name,
            designSeed = "forge-v1")
    }

    @Test
    fun rewardTableEscalates() {
        assertEquals(500, DungeonRules.dexReward(1))
        assertEquals(1500, DungeonRules.dexReward(2))
        assertEquals(3000, DungeonRules.dexReward(3))
        assertEquals(6000, DungeonRules.dexReward(4))
        assertEquals(15000, DungeonRules.dexReward(5))
        assertEquals(0, DungeonRules.dexReward(6))
    }

    @Test
    fun tenthOwnedSpeciesPaysOut() {
        val names = SpeciesCatalog.all.map { it.name }
        val state = QuestState(
            dexOwned = names.take(9).toSet(),
            tapRun = TapRun(gold = 100))
        val run = DungeonRules.start(QuestState(), Random(1)).dungeonRun
        val after = DungeonRules.tryRecruit(
            state, run, foeOf(names[9]), Random(1), chancePct = 100)
        assertEquals(1, after.dexRewardsClaimed)
        assertEquals(600, after.tapRun.gold)
        assertTrue(after.dungeonRun.log.any { it.contains("ご褒美") })
    }

    @Test
    fun alreadyOwnedSpeciesDoesNotPayAgain() {
        val names = SpeciesCatalog.all.map { it.name }
        val state = QuestState(
            dexOwned = names.take(10).toSet(),
            dexRewardsClaimed = 1,
            tapRun = TapRun(gold = 600))
        val run = DungeonRules.start(QuestState(), Random(1)).dungeonRun
        val after = DungeonRules.tryRecruit(
            state, run, foeOf(names[0]), Random(1), chancePct = 100)
        assertEquals(1, after.dexRewardsClaimed)
        assertEquals(600, after.tapRun.gold)
    }

    @Test
    fun noMilestoneNoPayment() {
        val names = SpeciesCatalog.all.map { it.name }
        val state = QuestState(
            dexOwned = names.take(3).toSet(),
            tapRun = TapRun(gold = 0))
        val run = DungeonRules.start(QuestState(), Random(1)).dungeonRun
        val after = DungeonRules.tryRecruit(
            state, run, foeOf(names[3]), Random(1), chancePct = 100)
        assertEquals(0, after.dexRewardsClaimed)
        assertEquals(0, after.tapRun.gold)
    }
}
