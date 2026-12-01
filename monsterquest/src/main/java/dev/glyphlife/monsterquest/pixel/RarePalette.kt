package dev.glyphlife.monsterquest.pixel

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Rare (shiny) variant colouring: every opaque colour of a sprite
 * is hue-rotated by a fixed +120 degrees, so a rare specimen reads
 * instantly as "the same monster, different colours" — the classic
 * shiny treatment. Saturation and value are preserved; fully
 * transparent pixels pass through untouched. Pure ARGB math (no
 * Android types) so it is unit-testable.
 */
object RarePalette {
    /** Hue rotation applied to rare specimens, in degrees. */
    const val HUE_SHIFT = 120f

    fun rotateHue(argb: Int): Int {
        val a = (argb ushr 24) and 0xFF
        if (a == 0) return argb
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val d = mx - mn
        if (d == 0f) return argb // greys have no hue to rotate
        var h = when (mx) {
            r -> 60f * (((g - b) / d) % 6f)
            g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }
        if (h < 0f) h += 360f
        h = (h + HUE_SHIFT) % 360f
        val s = if (mx == 0f) 0f else d / mx
        val c = mx * s
        val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
        val m = mx - c
        val (rr, gg, bb) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val ri = ((rr + m) * 255f).roundToInt().coerceIn(0, 255)
        val gi = ((gg + m) * 255f).roundToInt().coerceIn(0, 255)
        val bi = ((bb + m) * 255f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    /** A copy of [pixels] with every colour hue-rotated. */
    fun rotatePixels(pixels: IntArray): IntArray {
        val out = IntArray(pixels.size)
        for (i in pixels.indices) out[i] = rotateHue(pixels[i])
        return out
    }
}
