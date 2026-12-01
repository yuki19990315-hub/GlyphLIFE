package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CombatTest {

    @Test
    fun effectivenessChart() {
        assertEquals(1.5, DungeonRules.effectiveness("火", "草"), 0.001)
        assertEquals(0.67, DungeonRules.effectiveness("草", "火"), 0.001)
        assertEquals(1.5, DungeonRules.effectiveness("水", "火"), 0.001)
        assertEquals(1.5, DungeonRules.effectiveness("草", "水"), 0.001)
        assertEquals(1.5, DungeonRules.effectiveness("雷", "水"), 0.001)
        assertEquals(1.5, DungeonRules.effectiveness("草", "雷"), 0.001)
        assertEquals(0.67, DungeonRules.effectiveness("雷", "草"), 0.001)
        assertEquals(1.5, DungeonRules.effectiveness("光", "闇"), 0.001)
        assertEquals(1.5, DungeonRules.effectiveness("闇", "光"), 0.001)
        assertEquals(1.0, DungeonRules.effectiveness("火", "火"), 0.001)
        assertEquals(0.67, DungeonRules.effectiveness("水", "雷"), 0.001)
    }

    @Test
    fun effDamageScalesAndFloorsAtOne() {
        assertEquals(15, DungeonRules.effDamage(10, "火", "草"))
        assertEquals(6, DungeonRules.effDamage(10, "草", "火"))
        assertEquals(1, DungeonRules.effDamage(1, "草", "火"))
    }

    @Test
    fun fireSkillFiresSometimesAndBoosts() {
        val rng = Random(42)
        var fired = 0
        repeat(200) {
            val hit = DungeonRules.rollHit(10, "火", "火", rng, true)
            if (hit.skill != null) {
                fired++
                assertEquals("かえん", hit.skill)
                assertEquals(17, hit.dmg)
            } else {
                assertEquals(10, hit.dmg)
            }
        }
        assertTrue("fire skill should fire sometimes: " + fired,
            fired in 20..90)
    }

    @Test
    fun statusSkillsNeedCanStatus() {
        val rng = Random(7)
        repeat(200) {
            val hit = DungeonRules.rollHit(10, "草", "火", rng, false)
            assertEquals(0, hit.sleep)
        }
        val rng2 = Random(7)
        var slept = 0
        repeat(200) {
            val hit = DungeonRules.rollHit(10, "草", "火", rng2, true)
            if (hit.sleep > 0) {
                slept++
                assertEquals(2, hit.sleep)
                assertEquals("ねむりごな", hit.skill)
            }
        }
        assertTrue(slept > 10)
    }

    @Test
    fun waterSkillDrains() {
        val rng = Random(3)
        var drained = 0
        repeat(200) {
            val hit = DungeonRules.rollHit(10, "水", "水", rng, true)
            if (hit.skill != null) {
                drained++
                assertEquals(10, hit.drain)
            }
        }
        assertTrue(drained > 20)
    }

    @Test
    fun darknessSkillIsPassiveBelowHalfHp() {
        val hurt = DungeonRules.rollHit(10, "闇", "闇",
            Random(1), true, attackerHpFrac = 0.4)
        assertEquals("あんこく", hurt.skill)
        assertEquals(14, hurt.dmg)
        val healthy = DungeonRules.rollHit(10, "闇", "闇",
            Random(1), true, attackerHpFrac = 0.9)
        assertEquals(null, healthy.skill)
        assertEquals(10, healthy.dmg)
    }
}
