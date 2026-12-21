package dev.glyphlife.monsterquest.pixel

import dev.glyphlife.monsterquest.model.SpeciesCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnemyArtTest {
    @Test fun allSpeciesAndBossesHaveArt() {
        assertEquals(55, EnemyArt.SPECIES.size)
        for (sp in SpeciesCatalog.all)
            assertTrue("${sp.name} missing", EnemyArt.has(sp.name))
        for (boss in SpeciesCatalog.BOSSES.values)
            assertTrue("${boss.name} missing", EnemyArt.has(boss.name))
        assertTrue(EnemyArt.has(SpeciesCatalog.FINAL_BOSS.name))
        assertFalse(EnemyArt.has("ドラゴン"))
    }

    @Test fun framesDecodeAndMove() {
        for (sp in EnemyArt.SPECIES) {
            assertEquals(4, EnemyArt.frameCount(sp, "idle"))
            assertEquals(6, EnemyArt.frameCount(sp, "attack"))
            assertEquals(2, EnemyArt.frameCount(sp, "hit"))
            assertEquals(1, EnemyArt.frameCount(sp, "down"))
            val idle0 = EnemyArt.pixels(sp, "idle", 0)
            assertEquals(64 * 64, idle0.size)
            assertTrue("$sp blank", idle0.any { it != 0 })
            assertTrue("$sp idle static",
                (1..3).any { !EnemyArt.pixels(sp, "idle", it)
                    .contentEquals(idle0) })
            assertTrue("$sp attack static",
                !EnemyArt.pixels(sp, "attack", 3).contentEquals(idle0))
            assertTrue("$sp hit static",
                !EnemyArt.pixels(sp, "hit", 0).contentEquals(idle0))
            assertTrue("$sp down static",
                !EnemyArt.pixels(sp, "down", 0).contentEquals(idle0))
        }
    }
}
