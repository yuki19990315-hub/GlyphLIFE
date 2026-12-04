package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** One-shot combat motions (DungeonRun.motions) produced while a
 *  turn resolves: the attacker lunges, the defender flinches, a
 *  lethal hit plays the defender's down pose. The mailbox is
 *  cleared at the start of the next player action, like fx.
 *  Damage numbers are unchanged — these tests also pin the hp
 *  outcomes so a motion change can never hide a balance change. */
class CombatMotionTest {

    private val grid = listOf(
        ".....", ".....", ".....", ".....", ".....")

    private fun foe(id: String, element: String, hp: Int,
        attack: Int = 5) =
        WildMonster(
            id = id, species = "モンスター", element = element,
            maxHp = hp, attack = attack, bodyType = "BEAST",
            designSeed = "forge-v1")

    private fun motionAt(state: QuestState, motion: String,
        x: Int, y: Int): Boolean =
        state.dungeonRun.motions.any {
            it.motion == motion && it.x == x && it.y == y }

    private fun anyMotion(state: QuestState, motion: String): Boolean =
        state.dungeonRun.motions.any { it.motion == motion }

    @Test
    fun leaderStrikeEmitsAttackAndHit() {
        val run = DungeonRun(
            active = true, grid = grid, px = 1, py = 1, hp = 100,
            faceX = 1, faceY = 0,
            enemies = listOf(
                DungeonEnemy(foe("e1", "火", 100), 100, 2, 1)))
        val after = DungeonRules.step(
            QuestState(dungeonRun = run), 1, 0, Random(1))
        assertTrue("leader lunges from its tile",
            motionAt(after, DungeonRules.MOTION_ATTACK, 1, 1))
        assertTrue("struck foe flinches on its tile",
            motionAt(after, DungeonRules.MOTION_HIT, 2, 1))
        assertFalse("a surviving foe does not play down",
            motionAt(after, DungeonRules.MOTION_DOWN, 2, 1))
        val e = after.dungeonRun.enemies.first { it.foe.id == "e1" }
        assertTrue("strike still deals damage", e.hp in 1 until 100)
    }

    @Test
    fun lethalStrikeEmitsDown() {
        val run = DungeonRun(
            active = true, grid = grid, px = 1, py = 1, hp = 100,
            faceX = 1, faceY = 0,
            enemies = listOf(
                DungeonEnemy(foe("e1", "火", 1), 1, 2, 1)))
        val after = DungeonRules.step(
            QuestState(dungeonRun = run), 1, 0, Random(1))
        assertTrue(motionAt(after, DungeonRules.MOTION_ATTACK, 1, 1))
        assertTrue(motionAt(after, DungeonRules.MOTION_HIT, 2, 1))
        assertTrue("a lethal hit plays the down pose",
            motionAt(after, DungeonRules.MOTION_DOWN, 2, 1))
        val e = after.dungeonRun.enemies.first { it.foe.id == "e1" }
        assertEquals(0, e.hp)
    }

    @Test
    fun enemyMeleeAttackEmitsAttackAndHitOnLeader() {
        val run = DungeonRun(
            active = true, grid = grid, px = 1, py = 1, hp = 100,
            enemies = listOf(
                DungeonEnemy(foe("e1", "火", 100), 100, 2, 1)))
        val after = DungeonRules.waitTurn(
            QuestState(dungeonRun = run), Random(1))
        assertTrue("enemy lunges from its tile",
            motionAt(after, DungeonRules.MOTION_ATTACK, 2, 1))
        assertTrue("leader flinches on its tile",
            motionAt(after, DungeonRules.MOTION_HIT, 1, 1))
        assertFalse("a surviving leader does not play down",
            motionAt(after, DungeonRules.MOTION_DOWN, 1, 1))
        assertTrue("enemy attack still deals damage",
            after.dungeonRun.hp in 1 until 100)
    }

    @Test
    fun followerAttackEmitsAttackAndHit() {
        val follower = WildMonster(
            id = "f1", species = "デンキ", element = "雷",
            maxHp = 60, attack = 8, bodyType = "SPIRIT",
            designSeed = "forge-v1")
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 100,
            enemies = listOf(
                DungeonEnemy(foe("e1", "水", 100), 100, 2, 1)),
            followers = listOf(DungeonFollower(follower, 60, 1, 1)))
        val after = DungeonRules.waitTurn(
            QuestState(dungeonRun = run), Random(1))
        assertTrue("follower lunges from its tile",
            motionAt(after, DungeonRules.MOTION_ATTACK, 1, 1))
        assertTrue("struck foe flinches on its tile",
            motionAt(after, DungeonRules.MOTION_HIT, 2, 1))
        val e = after.dungeonRun.enemies.first { it.foe.id == "e1" }
        assertTrue("follower attack still deals damage",
            e.hp in 1 until 100)
    }

    @Test
    fun rangedShootEmitsAttackAndHit() {
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 2,
            faceX = 1, faceY = 0, hp = 100,
            enemies = listOf(
                DungeonEnemy(foe("e1", "光", 500), 500, 3, 2)))
        val after = DungeonRules.shoot(
            QuestState(dungeonRun = run), Random(5))
        assertTrue("shooter lunges from its tile",
            motionAt(after, DungeonRules.MOTION_ATTACK, 0, 2))
        assertTrue("shot foe flinches on its tile",
            motionAt(after, DungeonRules.MOTION_HIT, 3, 2))
        assertFalse("a surviving foe does not play down",
            motionAt(after, DungeonRules.MOTION_DOWN, 3, 2))
        val e = after.dungeonRun.enemies.first { it.foe.id == "e1" }
        assertTrue("ranged shot still deals damage",
            e.hp in 1 until 500)
    }

    @Test
    fun motionsDrainedAtNextAction() {
        val run = DungeonRun(
            active = true, grid = grid, px = 1, py = 1, hp = 100,
            faceX = 1, faceY = 0,
            enemies = listOf(
                DungeonEnemy(foe("e1", "火", 1), 1, 2, 1)))
        val struck = DungeonRules.step(
            QuestState(dungeonRun = run), 1, 0, Random(1))
        assertTrue(struck.dungeonRun.motions.isNotEmpty())
        val after = DungeonRules.waitTurn(struck, Random(1))
        assertTrue("previous triggers drained, none re-produced",
            after.dungeonRun.motions.isEmpty())
    }

    @Test
    fun poisonTickKillEmitsHitAndDownWithoutAttack() {
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 100,
            enemies = listOf(DungeonEnemy(
                foe("e1", "火", 6), 6, 3, 3, sleep = 10)),
            fields = listOf(FieldTile("POISON", 3, 3, 6)))
        val after = DungeonRules.waitTurn(
            QuestState(dungeonRun = run), Random(1))
        val e = after.dungeonRun.enemies.first { it.foe.id == "e1" }
        assertEquals(0, e.hp)
        assertTrue("standing damage flinches the foe",
            motionAt(after, DungeonRules.MOTION_HIT, 3, 3))
        assertTrue("a lethal tick plays the down pose",
            motionAt(after, DungeonRules.MOTION_DOWN, 3, 3))
        assertFalse("standing damage has no lunging attacker",
            anyMotion(after, DungeonRules.MOTION_ATTACK))
    }

    @Test
    fun steamExplosionEmitsHitWithoutAttack() {
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 100,
            enemies = listOf(
                DungeonEnemy(foe("e1", "草", 100), 100, 2, 2)),
            fields = listOf(
                FieldTile("FIRE", 2, 2, 4),
                FieldTile("WATER", 3, 2, 6)))
        val after = DungeonRules.resolveReactions(
            QuestState(dungeonRun = run), Random(1))
        assertTrue("explosion flinches the foe at its centre",
            motionAt(after, DungeonRules.MOTION_HIT, 2, 2))
        assertFalse("area damage has no lunging attacker",
            anyMotion(after, DungeonRules.MOTION_ATTACK))
        val e = after.dungeonRun.enemies.first { it.foe.id == "e1" }
        assertEquals("steam explosion still deals 25",
            75, e.hp)
    }
}
