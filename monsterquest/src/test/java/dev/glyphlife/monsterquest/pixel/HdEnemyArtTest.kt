package dev.glyphlife.monsterquest.pixel

import dev.glyphlife.monsterquest.model.SpeciesCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HdEnemyArtTest {
    @Test fun allSpeciesAndBossesHaveHdArt() {
        assertEquals(55, HdEnemyArt.SPECIES_EN.size)
        assertEquals(EnemyArt.SPECIES, HdEnemyArt.SPECIES_EN.keys)
        for (sp in SpeciesCatalog.all)
            assertTrue("${sp.name} missing", HdEnemyArt.has(sp.name))
        for (boss in SpeciesCatalog.BOSSES.values)
            assertTrue("${boss.name} missing", HdEnemyArt.has(boss.name))
        assertTrue(HdEnemyArt.has(SpeciesCatalog.FINAL_BOSS.name))
        assertTrue(HdEnemyArt.has("ボススライム"))
        assertFalse(HdEnemyArt.has("ドラゴン"))
        // Asset stems are unique (one drawable per species).
        assertEquals(55, HdEnemyArt.SPECIES_EN.values.toSet().size)
    }

    @Test fun motionTransformsMove() {
        assertEquals(4, HdEnemyArt.frameCount("スライム", "idle"))
        assertEquals(6, HdEnemyArt.frameCount("スライム", "attack"))
        assertEquals(0, HdEnemyArt.frameCount("ドラゴン", "idle"))
        val idle0 = HdEnemyArt.motionTransform("idle", 0)
        assertTrue((1..3).any {
            !HdEnemyArt.motionTransform("idle", it)
                .contentEquals(idle0) })
        assertTrue(HdEnemyArt.motionTransform("attack", 3)[0] < 0f)
        assertTrue(HdEnemyArt.motionTransform("hit", 0)[3] > 0f)
        assertTrue(HdEnemyArt.motionTransform("down", 0)[4] > 0f)
    }
}
