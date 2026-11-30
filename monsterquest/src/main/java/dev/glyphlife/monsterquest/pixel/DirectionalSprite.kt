package dev.glyphlife.monsterquest.pixel

/** Four-direction standing sprites derived from the master art.
 * v2 works from the actual pixel evidence:
 * - "Detail" pixels are interior (fully surrounded) dark or bright
 *   pixels in the upper body — eyes, mouth, highlights. Outline
 *   pixels are never touched, so silhouettes survive.
 * - Erased details are refilled from the mirrored side of the body
 *   (faces are near-symmetric), falling back to the dominant body
 *   colour, so no ghost patches remain.
 * - Front-facing masters: UP erases the details (back view), RIGHT
 *   stamps them shifted toward the facing edge (profile turn),
 *   LEFT mirrors RIGHT.
 * - Profile masters (detail centroid far off-centre, e.g. the
 *   quadruped art): the master already IS a side view — it serves
 *   as the facing side, its mirror as the other side, and UP is
 *   the detail-erased back view. */
enum class SpriteDir { DOWN, UP, LEFT, RIGHT }

object DirectionalSprite {
    fun transform(src: PixelSprite, dir: SpriteDir): PixelSprite {
        if (dir == SpriteDir.DOWN) return src
        val info = analyse(src) ?: return src
        return if (info.profile) {
            val right = if (info.centroidRight) src else flip(src)
            when (dir) {
                SpriteDir.RIGHT -> right
                SpriteDir.LEFT -> flip(right)
                SpriteDir.UP -> backView(src, info)
                SpriteDir.DOWN -> src
            }
        } else when (dir) {
            SpriteDir.UP -> backView(src, info)
            SpriteDir.RIGHT -> profileTurn(src, info)
            SpriteDir.LEFT -> flip(profileTurn(src, info))
            SpriteDir.DOWN -> src
        }
    }

    private class Info(
        val x0: Int, val x1: Int,
        val details: List<Triple<Int, Int, Int>>,
        val bodyColor: Int,
        val profile: Boolean,
        val centroidRight: Boolean
    )

    private fun luminance(argb: Int): Int {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (r * 30 + g * 59 + b * 11) / 100
    }

    private fun analyse(src: PixelSprite): Info? {
        var x0 = src.width; var y0 = src.height; var x1 = -1; var y1 = -1
        for (y in 0 until src.height) for (x in 0 until src.width) {
            if ((src.pixel(x, y) ushr 24) != 0) {
                if (x < x0) x0 = x; if (x > x1) x1 = x
                if (y < y0) y0 = y; if (y > y1) y1 = y
            }
        }
        if (x1 < 0) return null
        val bh = y1 - y0 + 1
        val faceBottom = y0 + bh * 68 / 100
        fun interior(x: Int, y: Int): Boolean =
            x > 0 && y > 0 && x < src.width - 1 && y < src.height - 1 &&
                (src.pixel(x - 1, y) ushr 24) != 0 &&
                (src.pixel(x + 1, y) ushr 24) != 0 &&
                (src.pixel(x, y - 1) ushr 24) != 0 &&
                (src.pixel(x, y + 1) ushr 24) != 0
        fun isDetail(x: Int, y: Int): Boolean {
            val c = src.pixel(x, y)
            if ((c ushr 24) == 0 || !interior(x, y)) return false
            val lum = luminance(c)
            return lum < 85 || lum > 225
        }
        val details = mutableListOf<Triple<Int, Int, Int>>()
        val counts = HashMap<Int, Int>()
        for (y in y0..faceBottom) for (x in x0..x1) {
            val c = src.pixel(x, y)
            if ((c ushr 24) == 0) continue
            if (isDetail(x, y)) details += Triple(x, y, c)
            else counts[c] = (counts[c] ?: 0) + 1
        }
        if (details.isEmpty()) return null
        val body = counts.maxByOrNull { it.value }?.key ?: return null
        val cx = details.sumOf { it.first } / details.size
        val centre = (x0 + x1) / 2
        val bw = x1 - x0 + 1
        val profile = kotlin.math.abs(cx - centre) > bw * 18 / 100
        return Info(x0, x1, details, body, profile, cx > centre)
    }

    /** Colour to repaint an erased detail pixel with: the mirrored
     * pixel across the body centre when it is plain body, else the
     * dominant body colour. */
    private fun fillFor(src: PixelSprite, info: Info, x: Int, y: Int): Int {
        val mx = info.x0 + info.x1 - x
        if (mx in 0 until src.width) {
            val c = src.pixel(mx, y)
            if ((c ushr 24) != 0) {
                val lum = luminance(c)
                if (lum in 85..225) return c
            }
        }
        return info.bodyColor
    }

    private fun backView(src: PixelSprite, info: Info): PixelSprite {
        val data = src.pixels()
        for ((x, y, _) in info.details)
            data[y * src.width + x] = fillFor(src, info, x, y)
        return PixelSprite.fromArgb(src.width, src.height, data)
    }

    private fun profileTurn(src: PixelSprite, info: Info): PixelSprite {
        val shift = ((info.x1 - info.x0 + 1) * 0.20f).toInt()
            .coerceAtLeast(2)
        val data = src.pixels()
        for ((x, y, _) in info.details)
            data[y * src.width + x] = fillFor(src, info, x, y)
        for ((x, y, c) in info.details) {
            val nx = x + shift
            if (nx <= info.x1 && (src.pixel(nx, y) ushr 24) != 0)
                data[y * src.width + nx] = c
        }
        return PixelSprite.fromArgb(src.width, src.height, data)
    }

    private fun flip(src: PixelSprite): PixelSprite {
        val data = IntArray(src.width * src.height)
        for (y in 0 until src.height) for (x in 0 until src.width)
            data[y * src.width + (src.width - 1 - x)] = src.pixel(x, y)
        return PixelSprite.fromArgb(src.width, src.height, data)
    }
}
