package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** One-shot particle triggers (DungeonRun.fx) produced while a
 *  turn resolves: explosions from field reactions, poison field
 *  damage ticks and thunder-on-water shocks. The mailbox is
 *  cleared at the start of the next player action. */
class ParticleFxTriggerTest {

    private val grid = listOf(
        ".....", ".....", ".....", ".....", ".....")

    private fun foe(id: String, element: String, hp: Int) =
        WildMonster(
            id = id, species = "モンスター", element = element,
            maxHp = hp, attack = 5, bodyType = "BEAST",
            designSeed = "forge-v1")

    private fun fxAt(state: QuestState, kind: String,
        x: Int, y: Int): Boolean =
        state.dungeonRun.fx.any {
            it.kind == kind && it.x == x && it.y == y }

    @Test
    fun steamExplosionProducesExplosionFx() {
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 100,
            enemies = listOf(
                DungeonEnemy(foe("e1", "草", 100), 100, 2, 2)),
            fields = listOf(
                FieldTile("FIRE", 2, 2, 4),
                FieldTile("WATER", 3, 2, 6)))
        val after = DungeonRules.resolveReactions(
            QuestState(dungeonRun = run), Random(1))
        assertTrue(fxAt(after, DungeonRules.FX_EXPLOSION, 2, 2))
    }

    @Test
    fun gasExplosionProducesBigExplosionFx() {
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 100,
            fields = listOf(
                FieldTile("GAS", 1, 1, 5),
                FieldTile("FIRE", 2, 1, 4)))
        val after = DungeonRules.resolveReactions(
            QuestState(dungeonRun = run), Random(1))
        assertTrue(fxAt(after, DungeonRules.FX_BIG_EXPLOSION, 1, 1))
        assertTrue("the big burst replaces the standard one",
            after.dungeonRun.fx.none {
                it.kind == DungeonRules.FX_EXPLOSION })
    }

    @Test
    fun poisonTickOnPlayerProducesPoisonFx() {
        val run = DungeonRun(
            active = true, grid = grid, px = 2, py = 2, hp = 100,
            fields = listOf(FieldTile("POISON", 2, 2, 6)))
        val after = DungeonRules.waitTurn(
            QuestState(dungeonRun = run), Random(1))
        assertEquals(94, after.dungeonRun.hp)
        assertTrue(fxAt(after, DungeonRules.FX_POISON, 2, 2))
    }

    @Test
    fun poisonTickOnSleepingEnemyProducesPoisonFx() {
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 100,
            enemies = listOf(DungeonEnemy(
                foe("e1", "火", 100), 100, 3, 3, sleep = 10)),
            fields = listOf(FieldTile("POISON", 3, 3, 6)))
        val after = DungeonRules.waitTurn(
            QuestState(dungeonRun = run), Random(1))
        val e = after.dungeonRun.enemies.first { it.foe.id == "e1" }
        assertEquals(94, e.hp)
        assertTrue(fxAt(after, DungeonRules.FX_POISON, 3, 3))
    }

    @Test
    fun thunderOnWaterProducesLightningFx() {
        val follower = WildMonster(
            id = "f1", species = "デンキ", element = "雷",
            maxHp = 60, attack = 8, bodyType = "SPIRIT",
            designSeed = "forge-v1")
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 2,
            faceX = 1, faceY = 0, hp = 100,
            enemies = listOf(
                DungeonEnemy(foe("e1", "水", 500), 500, 3, 2)),
            followers = listOf(DungeonFollower(follower, 60, 0, 0)),
            fields = listOf(FieldTile("WATER", 3, 2, 6)))
        val after = DungeonRules.shoot(
            QuestState(dungeonRun = run), Random(5))
        assertTrue("shock fx at the soaked enemy",
            fxAt(after, DungeonRules.FX_LIGHTNING, 3, 2))
    }

    @Test
    fun fxMailboxClearedAtNextAction() {
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 100,
            enemies = listOf(
                DungeonEnemy(foe("e1", "草", 100), 100, 2, 2)),
            fields = listOf(
                FieldTile("FIRE", 2, 2, 4),
                FieldTile("WATER", 3, 2, 6)))
        val exploded = DungeonRules.resolveReactions(
            QuestState(dungeonRun = run), Random(1))
        assertTrue(exploded.dungeonRun.fx.isNotEmpty())
        val after = DungeonRules.waitTurn(exploded, Random(1))
        assertTrue("previous triggers drained, none re-produced",
            after.dungeonRun.fx.isEmpty())
    }
}
