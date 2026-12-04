package dev.glyphlife.monsterquest.pixel

import dev.glyphlife.monsterquest.model.SpeciesCatalog
import dev.glyphlife.monsterquest.model.WildMonster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Data-integrity and render-path checks for the Dotomonga-method
 * full roster: every catalogue species and boss regenerated through
 * dotomata (generate -> checkpoint -> convert -> parts -> assemble
 * -> build -> verify) and bridged into the game's palette format
 * with RLE-packed frames.
 */
class DotomataArtTest {

    private val roster: List<String> =
        SpeciesCatalog.all.map { it.name } +
            SpeciesCatalog.BOSSES.values.map { it.name } +
            listOf(SpeciesCatalog.FINAL_BOSS.name)
    private val motions = listOf("idle", "attack", "hit", "down")

    private fun monster(species: String) = WildMonster(
        id = "test-$species", species = species, element = "火",
        maxHp = 30, attack = 5, designSeed = "forge-v1")

    @Test
    fun everySpeciesAndBossPresent() {
        assertEquals(55, roster.toSet().size)
        assertEquals(55, DotomataArt.SPRITES.size)
        for (sp in roster) {
            assertTrue("$sp missing from DotomataArt",
                DotomataArt.has(sp))
            assertTrue("$sp missing from HandArt", HandArt.has(sp))
        }
        assertFalse(DotomataArt.has("ドラゴン"))
    }

    @Test
    fun frameCountsMatchDotomataTemplates() {
        for (sp in roster) {
            assertEquals("$sp idle", 4, DotomataArt.frameCount(sp, "idle"))
            assertEquals("$sp attack", 6,
                DotomataArt.frameCount(sp, "attack"))
            assertEquals("$sp hit", 2, DotomataArt.frameCount(sp, "hit"))
            assertEquals("$sp down", 1, DotomataArt.frameCount(sp, "down"))
        }
        assertEquals(0, DotomataArt.frameCount("ドラゴン", "idle"))
    }

    @Test
    fun palettesWithinCapAndFramesRectangular() {
        for (sp in roster) {
            val spr = DotomataArt.SPRITES.getValue(sp)
            assertTrue("$sp palette ${spr.colors.size} > 16",
                spr.colors.size <= 16)
            for ((motion, frames) in spr.motions) {
                assertTrue("$sp/$motion has no frames", frames.isNotEmpty())
                for (frame in frames) {
                    val rows = DotomataArt.decodeFrame(frame)
                    assertEquals("$sp/$motion rows", 64, rows.size)
                    for (row in rows) {
                        assertEquals("$sp/$motion row length",
                            64, row.length)
                        assertTrue("$sp/$motion bad char",
                            row.all { it == '.' || it in '0'..'9' ||
                                it in 'a'..'f' })
                    }
                }
            }
        }
    }

    @Test
    fun pixelsMatchManualDecode() {
        // The render path (pixels) must agree with an independent
        // decode of the stored RLE data for every species' idle 0.
        for (sp in roster) {
            val spr = DotomataArt.SPRITES.getValue(sp)
            val rows = DotomataArt.decodeFrame(
                spr.motions.getValue("idle")[0])
            val manual = IntArray(64 * 64)
            for (y in 0 until 64) for (x in 0 until 64) {
                val ch = rows[y][x]
                if (ch != '.') manual[y * 64 + x] =
                    spr.colors[Character.digit(ch, 16)]
            }
            assertTrue("$sp pixels != manual decode",
                manual.contentEquals(DotomataArt.pixels(sp, "idle", 0)))
        }
    }

    @Test
    fun everyFrameHasVisiblePixels() {
        for (sp in roster) for (motion in motions) {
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
        for (sp in roster) {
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
        val sample = listOf("スライム", "ネコ", "トラ", "イヌ",
            "つるぎ", "まほうのホウキ", "ゴーレムキング", "深淵の王")
        for (sp in sample) {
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
            // Motion-aware entry: the attack motion resolves too.
            val atk = HandArt.renderDotomataFrame(
                m, SpriteDir.DOWN, 3, "attack")
            assertTrue(atk != null)
            assertTrue(atk!!.pixels().contentEquals(
                DotomataArt.pixels(sp, "attack", 3)))
        }
        // Unknown species have no dotomata frames.
        assertTrue(HandArt.renderDotomataFrame(
            monster("ドラゴン"), SpriteDir.DOWN, 0) == null)
    }
}
