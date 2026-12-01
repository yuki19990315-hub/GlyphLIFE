package dev.glyphlife.monsterquest.model

import dev.glyphlife.monsterquest.pixel.DungeonLight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TorchTest {

    private val grid = listOf(
        ".....", ".....", ".....", ".....", ".....")

    private fun litState(): QuestState {
        val run = DungeonRun(
            active = true, grid = grid, px = 2, py = 2, hp = 100)
        return QuestState(dungeonRun = run, bagItems = listOf("TORCH"))
    }

    @Test
    fun torchIsConsumedAndBurns() {
        val after = DungeonRules.useItem(litState(), "TORCH", Random(5))
        assertTrue(after.bagItems.none { it == "TORCH" })
        // Lit for the full span minus the lighting turn itself.
        assertEquals(DungeonLight.TORCH_TURNS - 1,
            after.dungeonRun.torchTurns)
        assertTrue(after.dungeonRun.log.any {
            it.contains("たいまつに火をつけた") })
        // While it burns, the light radius is the torch radius.
        assertEquals(DungeonLight.TORCH_RADIUS,
            DungeonLight.radius(after.dungeonRun.torchTurns))
    }

    @Test
    fun torchBurnsDownAndBurnsOut() {
        var s = litState()
        s = DungeonRules.useItem(s, "TORCH", Random(5))
        // Waiting in place burns one turn per action.
        repeat(3) { s = DungeonRules.waitTurn(s, Random(7)) }
        assertEquals(DungeonLight.TORCH_TURNS - 4,
            s.dungeonRun.torchTurns)
        // Burn it down to the last turn, then one more action
        // snuffs it and the log says so.
        s = s.copy(dungeonRun = s.dungeonRun.copy(torchTurns = 1))
        s = DungeonRules.waitTurn(s, Random(7))
        assertEquals(0, s.dungeonRun.torchTurns)
        assertTrue(s.dungeonRun.log.any { it.contains("燃え尽きた") })
        assertEquals(DungeonLight.BASE_RADIUS,
            DungeonLight.radius(s.dungeonRun.torchTurns))
    }

    @Test
    fun torchSellsInShopDataAndDrops() {
        assertEquals(80, DungeonRules.itemPrice("TORCH"))
        assertEquals("たいまつ", DungeonRules.itemLabel("TORCH"))
        assertTrue("TORCH" in DungeonRules.ITEM_KINDS)
        var dropped = false
        for (seed in 1..400) {
            val s = DungeonRules.start(QuestState(), Random(seed))
            if (s.dungeonRun.items.any { it.kind == "TORCH" })
                dropped = true
        }
        assertTrue("torches should appear as floor drops", dropped)
    }

    @Test
    fun torchSurvivesDescend() {
        // The counter lives on the run, so descending keeps it.
        val run = DungeonRun(
            active = true, depth = 9, grid = listOf(
                ".....", ".....", "..>..", ".....", "....."),
            px = 2, py = 1, hp = 100, torchTurns = 12)
        val state = QuestState(dungeonRun = run)
        val after = DungeonRules.step(state, 0, 1, Random(3))
        assertEquals(10, after.dungeonRun.depth)
        assertEquals(12, after.dungeonRun.torchTurns)
        // ...and the dark-floor warning is announced.
        assertTrue(after.dungeonRun.log.any {
            it.contains("暗闇フロア") })
        assertFalse(after.dungeonRun.log.any {
            it.contains("燃え尽きた") })
    }
}
