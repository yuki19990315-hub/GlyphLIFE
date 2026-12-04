package dev.glyphlife.monsterquest.pixel

import dev.glyphlife.monsterquest.model.WildMonster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Data-integrity and render-path checks for the Dotomonga-method
 * pilot species (スライム / ネコ / トラ): dotomata-built animated
 * sprites bridged into the game's palette format.
 */
class DotomataArtTest {

    private val pilot = listOf("スライム", "ネコ", "トラ")
    private val motions = listOf("idle", "attack", "hit", "down")

    private fun monster(species: String) = WildMonster(
        id = "test-$species", species = species, element = "火",
        maxHp = 30, attack = 5, designSeed = "forge-v1")

    @Test
    fun pilotSpeciesPresentOthersAbsent() {
        for (sp in pilot) assertTrue("$sp missing", DotomataArt.has(sp))
        assertFalse(DotomataArt.has("イヌ"))
        assertFalse(DotomataArt.has("ゴーレムキング"))
        assertTrue(HandArt.has("スライム"))
    }

    @Test
    fun frameCountsMatchDotomataTemplates() {
        for (sp in pilot) {
            assertEquals("$sp idle", 4, DotomataArt.frameCount(sp, "idle"))
            assertEquals("$sp attack", 6, DotomataArt.frameCount(sp, "attack"))
            assertEquals("$sp hit", 2, DotomataArt.frameCount(sp, "hit"))
            assertEquals("$sp down", 1, DotomataArt.frameCount(sp, "down"))
        }
        assertEquals(0, DotomataArt.frameCount("イヌ", "idle"))
    }

    @Test
    fun palettesWithinCapAndRowsRectangular() {
        for (sp in pilot) {
            val spr = DotomataArt.SPRITES.getValue(sp)
            assertTrue("$sp palette ${spr.colors.size} > 16",
                spr.colors.size <= 16)
            for ((motion, frames) in spr.motions) {
                assertTrue("$sp/$motion has no frames", frames.isNotEmpty())
                for (rows in frames) {
                    assertEquals("$sp/$motion rows", 64, rows.size)
                    for (row in rows) assertEquals(64, row.length)
                }
            }
        }
    }

    @Test
    fun everyFrameHasVisiblePixels() {
        for (sp in pilot) for (motion in motions) {
            val n = DotomataArt.frameCount(sp, motion)
            for (f in 0 until n) {
                val px = DotomataArt.pixels(sp, motion, f)
                assertEquals(64 * 64, px.size)
                assertTrue("$sp/$motion/$f is empty",
                    px.count { it != 0 } > 100)
            }
        }
    }

    @Test
    fun idleActuallyAnimates() {
        for (sp in pilot) {
            val first = DotomataArt.pixels(sp, "idle", 0)
            val moved = (1 until DotomataArt.frameCount(sp, "idle"))
                .any { !first.contentEquals(
                    DotomataArt.pixels(sp, "idle", it)) }
            assertTrue("$sp idle frames are all identical", moved)
            // The attack's strike frames differ from the idle pose.
            val strike = DotomataArt.pixels(sp, "attack", 3)
            assertFalse("$sp attack looks like idle",
                first.contentEquals(strike))
        }
    }

    @Test
    fun renderPathUsesDotomataAndMirrors() {
        for (sp in pilot) {
            val m = monster(sp)
            val left = HandArt.renderDir(m, SpriteDir.LEFT)
            val right = HandArt.renderDir(m, SpriteDir.RIGHT)
            assertTrue("$sp renders empty", left.opaqueCount() > 100)
            // RIGHT is the horizontal mirror of the side view.
            assertEquals(left.opaqueCount(), right.opaqueCount())
            assertFalse("$sp LEFT/RIGHT identical",
                left.pixels().contentEquals(right.pixels()))
            // UP keeps the side view (face never blanked).
            val up = HandArt.renderDir(m, SpriteDir.UP)
            assertTrue(up.pixels().contentEquals(left.pixels()))
            // Frame-aware entry: frame 0 matches the static view,
            // a later idle frame differs (the animation is real).
            val f0 = HandArt.renderDotomataFrame(m, SpriteDir.DOWN, 0)
            assertTrue(f0 != null)
            assertTrue(f0!!.pixels().contentEquals(
                DotomataArt.pixels(sp, "idle", 0)))
            val f1 = HandArt.renderDotomataFrame(m, SpriteDir.DOWN, 1)
            assertTrue(f1 != null)
            assertNotEquals(f0.pixels().toList(), f1!!.pixels().toList())
        }
        // Non-pilot species have no dotomata frames.
        assertTrue(HandArt.renderDotomataFrame(
            monster("イヌ"), SpriteDir.DOWN, 0) == null)
    }
}
