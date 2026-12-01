package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class OrbTest {

    private val grid = listOf(
        ".....", ".....", ".....", ".....", ".....")

    @Test
    fun grassOrbLaysPoisonAndIsConsumed() {
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 2,
            faceX = 1, faceY = 0, hp = 100)
        val state = QuestState(
            dungeonRun = run, bagItems = listOf("ORB_GRASS"))
        val after = DungeonRules.useItem(state, "ORB_GRASS", Random(5))
        assertTrue(after.bagItems.none { it == "ORB_GRASS" })
        assertTrue(after.dungeonRun.fields.any {
            it.kind == "POISON" && it.x == 4 && it.y == 2 })
    }

    @Test
    fun darkOrbCancelsField() {
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 2,
            faceX = 1, faceY = 0, hp = 100,
            fields = listOf(FieldTile("POISON", 4, 2, 6)))
        val state = QuestState(
            dungeonRun = run, bagItems = listOf("ORB_DARK"))
        val after = DungeonRules.useItem(state, "ORB_DARK", Random(5))
        assertTrue(after.dungeonRun.fields.none {
            it.kind == "POISON" || it.kind == "DARK" })
    }

    @Test
    fun orbNeedsBagAndActiveRun() {
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 2, hp = 100)
        val state = QuestState(dungeonRun = run, bagItems = listOf())
        val after = DungeonRules.useItem(state, "ORB_FIRE", Random(5))
        assertTrue(after.dungeonRun.fields.isEmpty())
    }

    @Test
    fun orbsDropOnFloorsAndSellInShopData() {
        var dropped = false
        for (seed in 1..200) {
            val s = DungeonRules.start(QuestState(), Random(seed))
            if (s.dungeonRun.items.any {
                it.kind in DungeonRules.ORB_KINDS
            }) dropped = true
        }
        assertTrue("orbs should appear as floor drops", dropped)
        for (kind in DungeonRules.ORB_KINDS) {
            assertEquals(60, DungeonRules.itemPrice(kind))
            assertTrue(DungeonRules.itemLabel(kind) != kind)
        }
    }
}
