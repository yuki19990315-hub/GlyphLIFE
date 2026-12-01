package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ComboTest {

    private val grid = listOf(
        ".....", ".....", ".....", ".....", ".....")

    private fun foe(id: String, element: String, hp: Int) =
        WildMonster(
            id = id, species = "モンスター", element = element,
            maxHp = hp, attack = 5, bodyType = "BEAST",
            designSeed = "forge-v1")

    @Test
    fun steamExplosion() {
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 100,
            enemies = listOf(
                DungeonEnemy(foe("e1", "草", 100), 100, 2, 2)),
            fields = listOf(
                FieldTile("FIRE", 2, 2, 4),
                FieldTile("WATER", 3, 2, 6)))
        val after = DungeonRules.resolveReactions(
            QuestState(dungeonRun = run), Random(1))
        assertTrue(after.dungeonRun.fields.isEmpty())
        val e = after.dungeonRun.enemies.first { it.foe.id == "e1" }
        assertEquals(75, e.hp)
    }

    @Test
    fun poisonPlusFireBecomesGasWaterCannotClear() {
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 100,
            fields = listOf(
                FieldTile("POISON", 2, 2, 6),
                FieldTile("FIRE", 3, 2, 4)))
        val after = DungeonRules.resolveReactions(
            QuestState(dungeonRun = run), Random(1))
        assertEquals(2, after.dungeonRun.fields.size)
        assertTrue(after.dungeonRun.fields.all { it.kind == "GAS" })
        val watered = DungeonRules.addField(
            after.dungeonRun, "WATER", 2, 3)
        assertTrue(watered.fields.any { it.kind == "GAS" })
    }

    @Test
    fun poisonPlusWaterBecomesThorns() {
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 100,
            fields = listOf(
                FieldTile("POISON", 2, 2, 6),
                FieldTile("WATER", 2, 3, 6)))
        val after = DungeonRules.resolveReactions(
            QuestState(dungeonRun = run), Random(1))
        assertTrue(after.dungeonRun.fields.all {
            it.kind == "THORN" })
        assertEquals(0, DungeonRules.fieldDamage("THORN", "草"))
        assertEquals(8, DungeonRules.fieldDamage("THORN", "火"))
    }

    @Test
    fun darknessCancelsAndDarkFieldAlone() {
        val follower = WildMonster(
            id = "f1", species = "ヨル", element = "闇",
            maxHp = 60, attack = 8, bodyType = "SPIRIT",
            designSeed = "forge-v1")
        // Orb onto an enemy standing on poison: cancel, no dark.
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 2,
            faceX = 1, faceY = 0, hp = 100,
            enemies = listOf(
                DungeonEnemy(foe("e1", "火", 200), 200, 2, 2)),
            followers = listOf(DungeonFollower(follower, 60, 0, 0)),
            fields = listOf(FieldTile("POISON", 2, 2, 6)))
        val after = DungeonRules.shoot(
            QuestState(dungeonRun = run), Random(5))
        assertTrue("poison cancelled, no dark laid",
            after.dungeonRun.fields.none {
                it.kind == "POISON" || it.kind == "DARK" })
        // Alone: a dark field remains at the landing tile.
        val run2 = DungeonRun(
            active = true, grid = grid, px = 0, py = 2,
            faceX = 1, faceY = 0, hp = 100,
            followers = listOf(DungeonFollower(follower, 60, 0, 0)))
        val after2 = DungeonRules.shoot(
            QuestState(dungeonRun = run2), Random(5))
        assertTrue(after2.dungeonRun.fields.any {
            it.kind == "DARK" && it.x == 4 && it.y == 2 })
    }

    @Test
    fun grassOrbOnFireMakesPillar() {
        val follower = WildMonster(
            id = "f1", species = "サボテン", element = "草",
            maxHp = 60, attack = 8, bodyType = "PLANT",
            designSeed = "forge-v1")
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 2,
            faceX = 1, faceY = 0, hp = 100,
            enemies = listOf(
                DungeonEnemy(foe("e1", "水", 500), 500, 2, 2)),
            followers = listOf(DungeonFollower(follower, 60, 0, 0)),
            fields = listOf(FieldTile("FIRE", 2, 2, 4)))
        val after = DungeonRules.shoot(
            QuestState(dungeonRun = run), Random(5))
        val fires = after.dungeonRun.fields.count {
            it.kind == "FIRE" }
        assertTrue("pillar should spread fire, got " + fires,
            fires >= 5)
        assertTrue(after.dungeonRun.fields.none {
            it.kind == "POISON" })
    }

    @Test
    fun poisonStackingSpreads() {
        var r = DungeonRun(active = true, grid = grid)
        r = DungeonRules.addField(r, "POISON", 2, 2)
        assertEquals(1, r.fields.size)
        r = DungeonRules.addField(r, "POISON", 2, 2)
        assertTrue("spread ring, got " + r.fields.size,
            r.fields.size >= 6)
        assertTrue(r.fields.all { it.kind == "POISON" })
    }

    @Test
    fun gasHurtsPlayerOverTime() {
        val run = DungeonRun(
            active = true, grid = grid, px = 2, py = 2, hp = 100,
            fields = listOf(FieldTile("GAS", 2, 2, 5)))
        val after = DungeonRules.waitTurn(
            QuestState(dungeonRun = run), Random(1))
        assertEquals(95, after.dungeonRun.hp)
    }
}
