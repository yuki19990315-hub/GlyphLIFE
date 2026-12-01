package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AchievementTest {

    @Test
    fun unlockPaysOnce() {
        val state = QuestState(maxDepth = 5)
        val gold0 = state.tapRun.gold
        val after = DungeonRules.checkAchievements(state)
        assertTrue("depth5" in after.achievements)
        assertEquals(gold0 + 100, after.tapRun.gold)
        val again = DungeonRules.checkAchievements(after)
        assertEquals(after.tapRun.gold, again.tapRun.gold)
        assertEquals(after.achievements, again.achievements)
    }

    @Test
    fun lockedStaysLocked() {
        val after = DungeonRules.checkAchievements(
            QuestState(maxDepth = 3))
        assertTrue(after.achievements.isEmpty())
    }

    @Test
    fun comboIncrementsCounterAndUnlocks() {
        val grid = listOf(".....", ".....", ".....", ".....", ".....")
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 100,
            fields = listOf(
                FieldTile("FIRE", 2, 2, 4),
                FieldTile("WATER", 3, 2, 6)))
        val after = DungeonRules.resolveReactions(
            QuestState(dungeonRun = run), Random(1))
        assertEquals(1, after.comboCount)
        val checked = DungeonRules.checkAchievements(after)
        assertTrue("combo1" in checked.achievements)
    }

    @Test
    fun bossKillsCountedFromDex() {
        val boss = SpeciesCatalog.BOSSES.getValue("cave").name
        val state = QuestState(dexKills = mapOf(boss to 5))
        assertEquals(5, DungeonRules.bossKills(state))
        val after = DungeonRules.checkAchievements(state)
        assertTrue("boss1" in after.achievements)
        assertTrue("boss5" in after.achievements)
    }
}
