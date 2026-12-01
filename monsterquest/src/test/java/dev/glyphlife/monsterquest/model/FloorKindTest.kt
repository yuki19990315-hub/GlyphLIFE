package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FloorKindTest {

    private val known = setOf(
        "normal", "treasure", "spring", "poison", "house",
        "maze", "open")

    @Test
    fun floorKindsVaryAcrossSeeds() {
        val seen = mutableSetOf<String>()
        for (seed in 1..60) {
            val s = DungeonRules.start(QuestState(), Random(seed))
            assertTrue(s.dungeonRun.floorKind in known)
            seen += s.dungeonRun.floorKind
        }
        assertTrue("expected variety, got " + seen, seen.size >= 4)
        assertTrue(seen.any { it != "normal" })
    }

    @Test
    fun springHealsWhoeverStands() {
        val grid = listOf(".....", ".....", ".....", ".....", ".....")
        val run = DungeonRun(
            active = true, grid = grid, px = 2, py = 2, hp = 50,
            fields = listOf(FieldTile("SPRING", 2, 2, 999)))
        val after = DungeonRules.waitTurn(
            QuestState(dungeonRun = run), Random(1))
        assertEquals(58, after.dungeonRun.hp)
    }

    @Test
    fun goldNuggetPaysOutAndIsNotBagged() {
        val grid = listOf(".....", ".....", ".....", ".....", ".....")
        val run = DungeonRun(
            active = true, grid = grid, px = 1, py = 2, hp = 100,
            items = listOf(FloorItem("GOLD", 2, 2)))
        val state = QuestState(dungeonRun = run)
        val before = state.tapRun.gold
        val bagBefore = state.bagItems.size
        val after = DungeonRules.step(state, 1, 0, Random(1))
        assertEquals(before + 80, after.tapRun.gold)
        assertEquals(bagBefore, after.bagItems.size)
        assertTrue(after.dungeonRun.items.isEmpty())
    }

    @Test
    fun altarGrantsABlessingAndIsConsumed() {
        val grid = listOf(".....", ".....", ".....", ".....", ".....")
        val run = DungeonRun(
            active = true, grid = grid, px = 1, py = 2, hp = 50,
            traps = listOf(FloorTrap("ALTAR", 2, 2)))
        val after = DungeonRules.step(
            QuestState(dungeonRun = run), 1, 0, Random(1))
        assertTrue(after.dungeonRun.traps.isEmpty())
        assertTrue(after.dungeonRun.log.any { "祭壇" in it })
        val blessed = after.dungeonRun.hp > 50 ||
            after.dungeonRun.attackBonus > 0
        assertTrue("a blessing should land", blessed)
    }

    @Test
    fun specialFloorsCarryTheirFeatures() {
        var springSeen = false
        var poisonSeen = false
        var treasureSeen = false
        for (seed in 1..120) {
            val s = DungeonRules.start(QuestState(), Random(seed))
            val r = s.dungeonRun
            when (r.floorKind) {
                "spring" -> {
                    springSeen = true
                    assertTrue(r.fields.any {
                        it.kind == "SPRING" })
                }
                "poison" -> {
                    poisonSeen = true
                    assertTrue(r.fields.count {
                        it.kind == "POISON" } >= 5)
                }
                "treasure" -> {
                    treasureSeen = true
                    assertTrue(r.items.any { it.kind == "GOLD" })
                }
            }
        }
        assertTrue(springSeen && poisonSeen && treasureSeen)
    }
}
