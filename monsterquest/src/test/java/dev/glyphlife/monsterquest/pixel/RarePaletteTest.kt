package dev.glyphlife.monsterquest.pixel

import org.junit.Assert.assertEquals
import org.junit.Test

class RarePaletteTest {

    private fun argb(r: Int, g: Int, b: Int, a: Int = 0xFF): Int =
        (a shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun primariesRotateBy120Degrees() {
        // Red -> green -> blue -> red under +120 degree steps.
        assertEquals(argb(0, 255, 0), RarePalette.rotateHue(argb(255, 0, 0)))
        assertEquals(argb(0, 0, 255), RarePalette.rotateHue(argb(0, 255, 0)))
        assertEquals(argb(255, 0, 0), RarePalette.rotateHue(argb(0, 0, 255)))
    }

    @Test
    fun greysAndTransparencyAreUntouched() {
        assertEquals(argb(128, 128, 128),
            RarePalette.rotateHue(argb(128, 128, 128)))
        assertEquals(argb(255, 255, 255),
            RarePalette.rotateHue(argb(255, 255, 255)))
        assertEquals(0, RarePalette.rotateHue(0))
    }

    @Test
    fun alphaIsPreserved() {
        val c = RarePalette.rotateHue(argb(255, 0, 0, a = 0x80))
        assertEquals(0x80, (c ushr 24) and 0xFF)
    }

    @Test
    fun threeRotationsAreIdentity() {
        val src = intArrayOf(
            argb(214, 96, 44), argb(60, 46, 96), argb(255, 198, 44))
        var cur = src
        repeat(3) { cur = RarePalette.rotatePixels(cur) }
        // Hue math in floats: allow a small drift per channel.
        for (i in src.indices) {
            for (shift in listOf(16, 8, 0)) {
                val a = (src[i] shr shift) and 0xFF
                val b = (cur[i] shr shift) and 0xFF
                assertEquals(a.toDouble(), b.toDouble(), 2.0)
            }
        }
    }
}
