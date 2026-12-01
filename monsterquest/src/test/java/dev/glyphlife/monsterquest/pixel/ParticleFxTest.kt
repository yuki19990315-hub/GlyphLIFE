package dev.glyphlife.monsterquest.pixel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Data sanity for the MagicPixel trial sprites: frame counts,
 *  palette size, row geometry and the pixel decoder. */
class ParticleFxTest {

    @Test
    fun frameCounts() {
        assertEquals(15, ParticleFx.frameCount("EXPLOSION"))
        assertEquals(16, ParticleFx.frameCount("POISON"))
        assertEquals(6, ParticleFx.frameCount("LIGHTNING"))
        assertEquals(10, ParticleFx.frameCount("FIRE"))
        assertEquals(16, ParticleFx.frameCount("BIG_EXPLOSION"))
        assertEquals(14, ParticleFx.frameCount("HEAL"))
        assertEquals(10, ParticleFx.frameCount("HOLY"))
        assertEquals(12, ParticleFx.frameCount("DRAIN"))
        assertEquals(10, ParticleFx.frameCount("TELEPORT"))
        assertEquals(14, ParticleFx.frameCount("COIN"))
        assertEquals(10, ParticleFx.frameCount("LEVELUP"))
        assertEquals(7, ParticleFx.frameCount("STAR"))
        assertEquals(12, ParticleFx.frameCount("SLEEPING"))
        assertEquals(8, ParticleFx.frameCount("ARC"))
        assertEquals(16, ParticleFx.frameCount("SUPERNOVA"))
        assertEquals(10, ParticleFx.frameCount("TORCH"))
        assertEquals(16, ParticleFx.SPRITES.size)
        assertEquals(0, ParticleFx.frameCount("NOPE"))
    }

    @Test
    fun spriteDataWellFormed() {
        for ((kind, sp) in ParticleFx.SPRITES) {
            assertTrue(kind + " palette <= 16",
                sp.colors.size <= 16)
            for (rows in sp.frames) {
                assertEquals(ParticleFx.SIZE, rows.size)
                for (row in rows) {
                    assertEquals(ParticleFx.SIZE, row.length)
                    for (ch in row) {
                        assertTrue("bad char $ch",
                            ch == '.' || ch in '0'..'9' ||
                                ch in 'a'..'f')
                        if (ch != '.') assertTrue(
                            "index within palette",
                            ch.digitToInt(16) < sp.colors.size)
                    }
                }
            }
        }
    }

    @Test
    fun pixelsDecodeAndDecay() {
        fun opaque(kind: String, frame: Int): Int =
            ParticleFx.pixels(kind, frame)!!
                .count { it != 0 }
        assertEquals(ParticleFx.SIZE * ParticleFx.SIZE,
            ParticleFx.pixels("EXPLOSION", 0)!!.size)
        assertTrue(opaque("EXPLOSION", 0) > 20)
        assertTrue("explosion burns down",
            opaque("EXPLOSION", 0) > opaque("EXPLOSION", 10))
        assertTrue(opaque("POISON", 0) > 5)
        assertTrue(opaque("LIGHTNING", 0) > 5)
        assertNull(ParticleFx.pixels("EXPLOSION", 99))
        assertNull(ParticleFx.pixels("NOPE", 0))
        assertNotNull(ParticleFx.pixels("POISON", 15))
    }
}
