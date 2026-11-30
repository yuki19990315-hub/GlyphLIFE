package dev.glyphlife.monsterquest.pixel

/** Four-direction standing sprites derived from the front-facing
 * master art. The generator art has no native direction variants, so
 * directions are synthesized from the pixel data itself:
 * - DOWN: the master art as-is (front).
 * - UP (back view): facial detail pixels (dark eyes / bright
 *   highlights inside the face region) are repainted with the
 *   dominant body colour, so the face disappears.
 * - RIGHT (profile turn): the same detail pixels shift toward the
 *   facing edge and the vacated side is repainted with body colour.
 * - LEFT: the RIGHT variant mirrored.
 * Detail detection is colour-based only, so it works for curated,
 * featured and procedural art alike. */
enum class SpriteDir { DOWN, UP, LEFT, RIGHT }

object DirectionalSprite {
    fun transform(src: PixelSprite, dir: SpriteDir): PixelSprite =
        when (dir) {
            SpriteDir.DOWN -> src
            SpriteDir.UP -> backView(src)
            SpriteDir.RIGHT -> profile(src)
            SpriteDir.LEFT -> flipHorizontal(profile(src))
        }

    private fun bounds(src: PixelSprite): IntArray {
        var x0 = src.width; var y0 = src.height; var x1 = -1; var y1 = -1
        for (y in 0 until src.height) for (x in 0 until src.width) {
            if ((src.pixel(x, y) ushr 24) != 0) {
                if (x < x0) x0 = x; if (x > x1) x1 = x
                if (y < y0) y0 = y; if (y > y1) y1 = y
            }
        }
        return intArrayOf(x0, y0, x1, y1)
    }

    private fun luminance(argb: Int): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (r * 30 + g * 59 + b * 11) / 100
    }

    private class FaceInfo(
        val fx0: Int, val fy0: Int, val fx1: Int, val fy1: Int,
        val bodyColor: Int, val details: List<Triple<Int, Int, Int>>
    )

    private fun faceInfo(src: PixelSprite): FaceInfo? {
        val (x0, y0, x1, y1) = bounds(src)
        if (x1 < 0) return null
        val bw = x1 - x0 + 1; val bh = y1 - y0 + 1
        val fx0 = x0 + bw * 22 / 100; val fx1 = x0 + bw * 78 / 100
        val fy0 = y0 + bh * 12 / 100; val fy1 = y0 + bh * 58 / 100
        val counts = HashMap<Int, Int>()
        val details = mutableListOf<Triple<Int, Int, Int>>()
        for (y in fy0..fy1) for (x in fx0..fx1) {
            val c = src.pixel(x, y)
            if ((c ushr 24) == 0) continue
            val lum = luminance(c)
            if (lum < 55 || lum > 235) {
                details += Triple(x, y, c)
            } else {
                counts[c] = (counts[c] ?: 0) + 1
            }
        }
        val body = counts.maxByOrNull { it.value }?.key ?: return null
        return FaceInfo(fx0, fy0, fx1, fy1, body, details)
    }

    private fun backView(src: PixelSprite): PixelSprite {
        val info = faceInfo(src) ?: return src
        val data = src.pixels()
        for ((x, y, _) in info.details) data[y * src.width + x] = info.bodyColor
        return PixelSprite.fromArgb(src.width, src.height, data)
    }

    private fun profile(src: PixelSprite): PixelSprite {
        val info = faceInfo(src) ?: return src
        val (x0, _, x1, _) = bounds(src)
        val shift = ((x1 - x0 + 1) * 0.16f).toInt().coerceAtLeast(2)
        val data = src.pixels()
        // Clear the face details first, then stamp them shifted right.
        for ((x, y, _) in info.details) data[y * src.width + x] = info.bodyColor
        for ((x, y, c) in info.details) {
            val nx = x + shift
            if (nx <= x1 && (src.pixel(nx, y) ushr 24) != 0)
                data[y * src.width + nx] = c
        }
        return PixelSprite.fromArgb(src.width, src.height, data)
    }

    private fun flipHorizontal(src: PixelSprite): PixelSprite {
        val data = IntArray(src.width * src.height)
        for (y in 0 until src.height) for (x in 0 until src.width)
            data[y * src.width + (src.width - 1 - x)] = src.pixel(x, y)
        return PixelSprite.fromArgb(src.width, src.height, data)
    }
}
