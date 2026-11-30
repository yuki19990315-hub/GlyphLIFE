package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ActionFieldRulesTest {
    private fun started(): QuestState =
        ActionFieldRules.start(QuestState(), Random(3))

    @Test fun startSpawnsEnemyAtFullHp() {
        val s = started()
        assertTrue(s.actionRun.started)
        assertEquals(s.actionRun.enemy!!.maxHp, s.actionRun.enemyHp)
    }

    @Test fun tickMovesPlayerAndAppliesGravity() {
        var s = started()
        repeat(10) { s = ActionFieldRules.tick(s, 1, 50) }
        assertTrue(s.actionRun.x > 3f)
        assertEquals(ActionFieldRules.FLOOR, s.actionRun.y, 0.001f)
        assertTrue(s.actionRun.grounded)
    }

    @Test fun jumpLeavesGroundThenLands() {
        var s = ActionFieldRules.jump(started())
        s = ActionFieldRules.tick(s, 0, 50)
        assertTrue(s.actionRun.y < ActionFieldRules.FLOOR)
        repeat(30) { s = ActionFieldRules.tick(s, 0, 50) }
        assertEquals(ActionFieldRules.FLOOR, s.actionRun.y, 0.001f)
        assertTrue(s.actionRun.grounded)
    }

    @Test fun wallBlocksMovementUntilBroken() {
        var s = started().let {
            it.copy(actionRun = it.actionRun.copy(x = 24f))
        }
        repeat(20) { s = ActionFieldRules.tick(s, 1, 50) }
        assertTrue(s.actionRun.x <= ActionFieldRules.WALL_X - 0.4f + 0.01f)
        assertFalse(s.actionRun.wallBroken)
    }

    @Test fun attackDamagesEnemyInRange() {
        var s = started().let {
            it.copy(actionRun = it.actionRun.copy(x = 14f, enemyX = 15f))
        }
        val before = s.actionRun.enemyHp
        s = ActionFieldRules.attack(s)
        assertEquals(before - ActionFieldRules.playerAttack(s),
            s.actionRun.enemyHp)
    }

    @Test fun captureRequiresWeakenedEnemy() {
        val s = started()
        assertEquals(0, ActionFieldRules.captureChance(s))
        val weak = s.copy(
            actionRun = s.actionRun.copy(
                enemyHp = (s.actionRun.enemy!!.maxHp * 0.3f).toInt()
            )
        )
        assertTrue(ActionFieldRules.captureChance(weak) > 0)
        val caught = ActionFieldRules.capture(weak, Random(0))
        // Either success (member added) or failure (orb spent) is valid;
        // in both cases exactly one orb is consumed.
        assertEquals(weak.captureOrbs - 1, caught.captureOrbs)
    }

    @Test fun contactWithEnemyHurtsPlayer() {
        var s = started().let {
            it.copy(actionRun = it.actionRun.copy(x = 15f, enemyX = 15.2f))
        }
        s = ActionFieldRules.tick(s, 0, 50)
        assertTrue(s.actionRun.hp < ActionFieldRules.MAX_HP)
    }
}
