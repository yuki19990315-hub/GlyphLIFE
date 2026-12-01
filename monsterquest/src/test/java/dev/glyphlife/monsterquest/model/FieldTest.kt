package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FieldTest {

    private fun run(): DungeonRun = DungeonRun(active = true)

    @Test
    fun waterPurifiesNearbyPoisonAndFire() {
        var r = run()
        r = DungeonRules.addField(r, "POISON", 5, 5)
        r = DungeonRules.addField(r, "FIRE", 6, 5)
        r = DungeonRules.addField(r, "POISON", 9, 9)
        r = DungeonRules.addField(r, "WATER", 5, 6)
        val kinds = r.fields.map { it.kind }
        assertEquals(listOf("POISON", "WATER"), kinds)
        assertTrue(r.fields.any { it.x == 9 && it.y == 9 })
    }

    @Test
    fun poisonOnWaterIsCleansed() {
        var r = run()
        r = DungeonRules.addField(r, "WATER", 3, 3)
        r = DungeonRules.addField(r, "POISON", 3, 3)
        assertEquals(1, r.fields.size)
        assertEquals("WATER", r.fields[0].kind)
    }

    @Test
    fun fieldDamageAndImmunities() {
        assertEquals(0, DungeonRules.fieldDamage("POISON", "草"))
        assertEquals(6, DungeonRules.fieldDamage("POISON", "火"))
        assertEquals(0, DungeonRules.fieldDamage("FIRE", "火"))
        assertEquals(10, DungeonRules.fieldDamage("FIRE", "草"))
        assertEquals(0, DungeonRules.fieldDamage("WATER", "火"))
    }

    @Test
    fun shootHitsAtRangeAndLaysPoison() {
        val grid = listOf(".....", ".....", ".....", ".....", ".....")
        val follower = WildMonster(
            id = "f1", species = "サボテン", element = "草",
            maxHp = 60, attack = 8, bodyType = "PLANT",
            designSeed = "forge-v1")
        val foe = WildMonster(
            id = "e1", species = "つるぎ", element = "火",
            maxHp = 200, attack = 5, bodyType = "BLADE",
            designSeed = "forge-v1")
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 2,
            faceX = 1, faceY = 0, hp = 100,
            enemies = listOf(DungeonEnemy(foe, 200, 3, 2)),
            followers = listOf(DungeonFollower(follower, 60, 0, 0)))
        val state = QuestState(dungeonRun = run)
        val after = DungeonRules.shoot(state, Random(5))
        val e = after.dungeonRun.enemies.first { it.foe.id == "e1" }
        assertTrue("enemy should be hurt, hp=" + e.hp, e.hp < 200)
        assertTrue("poison field at impact",
            after.dungeonRun.fields.any {
                it.kind == "POISON" && it.x == 3 && it.y == 2 })
    }

    @Test
    fun shootBlockedByWall() {
        val grid = listOf(".....", ".....", ".#...", ".....", ".....")
        val foe = WildMonster(
            id = "e1", species = "つるぎ", element = "火",
            maxHp = 200, attack = 5, bodyType = "BLADE",
            designSeed = "forge-v1")
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 2,
            faceX = 1, faceY = 0, hp = 100,
            enemies = listOf(DungeonEnemy(foe, 200, 3, 2)))
        val state = QuestState(dungeonRun = run)
        val after = DungeonRules.shoot(state, Random(5))
        val e = after.dungeonRun.enemies.first { it.foe.id == "e1" }
        assertEquals(200, e.hp)
        assertTrue(after.dungeonRun.fields.none {
            it.x == 3 && it.y == 2 })
    }
}
