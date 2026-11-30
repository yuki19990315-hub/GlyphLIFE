package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ActionFieldRulesTest {
    private fun started(): QuestState =
        ActionFieldRules.start(QuestState(), Random(3))

    @Test fun startSpawnsTwoEnemiesAtFullHp() {
        val s = started()
        assertTrue(s.actionRun.started)
        assertEquals(2, s.actionRun.enemies.size)
        assertTrue(s.actionRun.enemies.all { it.hp == it.foe.maxHp })
    }

    @Test fun tickMovesPlayerOnMap() {
        var s = started()
        val x0 = s.actionRun.x
        repeat(10) { s = ActionFieldRules.tick(s, -1, 0, 50) }
        assertTrue(s.actionRun.x < x0)
    }

    @Test fun rockRowBlocksWithoutSmash() {
        var s = started().let {
            it.copy(actionRun = it.actionRun.copy(x = 3f, y = 9.2f))
        }
        repeat(20) { s = ActionFieldRules.tick(s, 0, -1, 50) }
        assertTrue(s.actionRun.y >= ActionFieldRules.ROCK_ROW_Y + 0.9f)
        assertFalse(s.actionRun.rockBroken)
    }

    @Test fun riverBlocksWithoutSwimExceptBridge() {
        var s = started().let {
            it.copy(actionRun = it.actionRun.copy(x = 3f, y = 5.2f))
        }
        repeat(20) { s = ActionFieldRules.tick(s, 0, -1, 50) }
        assertTrue(s.actionRun.y >= ActionFieldRules.RIVER_Y + 0.9f)
        // The bridge at x 9..11 is walkable.
        var b = started().let {
            it.copy(actionRun = it.actionRun.copy(x = 10f, y = 5.2f))
        }
        repeat(20) { b = ActionFieldRules.tick(b, 0, -1, 50) }
        assertTrue(b.actionRun.y < ActionFieldRules.RIVER_Y)
    }

    @Test fun attackDamagesNearestEnemy() {
        var s = started()
        val foe = s.actionRun.enemies[0]
        s = s.copy(
            actionRun = s.actionRun.copy(
                x = foe.x, y = foe.y + 1f, faceX = 0f, faceY = -1f
            )
        )
        val before = s.actionRun.enemies[0].hp
        s = ActionFieldRules.attack(s)
        assertEquals(before - ActionFieldRules.playerAttack(s),
            s.actionRun.enemies[0].hp)
    }

    @Test fun captureRequiresWeakenedEnemy() {
        val s = started()
        assertEquals(0, ActionFieldRules.captureChance(s))
        val foe = s.actionRun.enemies[0]
        val weak = s.copy(
            actionRun = s.actionRun.copy(
                x = foe.x, y = foe.y + 1f,
                enemies = s.actionRun.enemies.mapIndexed { i, e ->
                    if (i == 0) e.copy(
                        hp = (e.foe.maxHp * 0.3f).toInt()
                    ) else e
                }
            )
        )
        assertTrue(ActionFieldRules.captureChance(weak) > 0)
        val after = ActionFieldRules.capture(weak, Random(0))
        assertEquals(weak.captureOrbs - 1, after.captureOrbs)
    }

    @Test fun contactWithEnemyHurtsPlayer() {
        var s = started()
        val foe = s.actionRun.enemies[0]
        s = s.copy(
            actionRun = s.actionRun.copy(x = foe.x, y = foe.y)
        )
        s = ActionFieldRules.tick(s, 0, 0, 50)
        assertTrue(s.actionRun.hp < ActionFieldRules.MAX_HP)
    }

    @Test fun goalClearsWhenReachingShrine() {
        var s = started().let {
            it.copy(
                actionRun = it.actionRun.copy(
                    x = ActionFieldRules.GOAL_X, y = 1.2f,
                    rockBroken = true
                )
            )
        }
        s = ActionFieldRules.tick(s, 0, -1, 50)
        assertTrue(s.actionRun.cleared)
    }
}
