package dev.glyphlife.monsterquest.pixel

import kotlin.math.abs
import kotlin.math.max

/**
 * Palette-pure dungeon lighting, in the spirit of LutLight2D:
 * instead of blending colours toward grey with an alpha gradient,
 * every rendered colour is REPLACED by a fixed darker step of
 * itself (hue kept, blue slightly favoured so shade reads as
 * night). Light falls off in two discrete steps around the player:
 * level 0 inside the light radius, level 1 one tile beyond it,
 * level 2 everywhere else. Floors at depth [DARK_DEPTH]+ are dark;
 * a lit torch widens the radius for [TORCH_TURNS] turns.
 *
 * Pure ARGB math (no Android types) so it is unit-testable and can
 * shade whole pixel arrays — the floor map, item icons and monster
 * sprites are all palette art, so replacement stays crisp.
 */
object DungeonLight {
    /** First dark depth (B10F onwards). */
    const val DARK_DEPTH = 10

    /** Light radius without a torch. */
    const val BASE_RADIUS = 3

    /** Light radius while a torch burns. */
    const val TORCH_RADIUS = 5

    /** Turns one torch burns. */
    const val TORCH_TURNS = 30

    fun isDark(depth: Int): Boolean = depth >= DARK_DEPTH

    /** Current light radius for a run with [torchTurns] left. */
    fun radius(torchTurns: Int): Int =
        if (torchTurns > 0) TORCH_RADIUS else BASE_RADIUS

    /**
     * Light level of a cell [dx]/[dy] tiles away from the player
     * (Chebyshev distance, matching the square view): 0 inside the
     * radius, 1 on the first ring beyond it, 2 further out.
     */
    fun level(dx: Int, dy: Int, radius: Int): Int {
        val d = max(abs(dx), abs(dy))
        return when {
            d <= radius -> 0
            d == radius + 1 -> 1
            else -> 2
        }
    }

    // Per-channel scale per level; blue is scaled less so shaded
    // colours drift toward a dark night blue instead of grey.
    private val SCALE_R = floatArrayOf(1f, 0.52f, 0.24f)
    private val SCALE_G = floatArrayOf(1f, 0.52f, 0.24f)
    private val SCALE_B = floatArrayOf(1f, 0.68f, 0.42f)

    /**
     * The [level]-step replacement of an ARGB colour. Level 0 is
     * the identity; alpha is preserved and fully transparent
     * pixels pass through untouched.
     */
    fun shade(argb: Int, level: Int): Int {
        if (level <= 0) return argb
        val a = (argb ushr 24) and 0xFF
        if (a == 0) return argb
        val lv = minOf(level, 2)
        val r = (((argb shr 16) and 0xFF) * SCALE_R[lv]).toInt()
        val g = (((argb shr 8) and 0xFF) * SCALE_G[lv]).toInt()
        val b = ((argb and 0xFF) * SCALE_B[lv]).toInt()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** A copy of [pixels] with every colour replaced by its
     *  [level]-step shade. */
    fun shadePixels(pixels: IntArray, level: Int): IntArray {
        if (level <= 0) return pixels.copyOf()
        val out = IntArray(pixels.size)
        for (i in pixels.indices) out[i] = shade(pixels[i], level)
        return out
    }

    /**
     * Composites a lit view of a rendered floor map: each cell's
     * [cell]x[cell] block is copied from [base] (level 0),
     * [shaded1] or [shaded2] according to its light level around
     * the player at ([px], [py]). Stairs cells are capped at
     * level 1 so the way down stays findable in the dark.
     * [grid] rows are the map's character rows ('>' = stairs).
     */
    fun composite(base: IntArray, shaded1: IntArray, shaded2: IntArray,
        grid: List<String>, cell: Int, px: Int, py: Int,
        radius: Int): IntArray {
        val h = grid.size
        val w = if (h == 0) 0 else grid[0].length
        val outW = w * cell
        val out = IntArray(base.size)
        for (gy in 0 until h) {
            for (gx in 0 until w) {
                var lv = level(gx - px, gy - py, radius)
                if (grid[gy][gx] == '>' && lv > 1) lv = 1
                val src = when (lv) {
                    1 -> shaded1
                    2 -> shaded2
                    else -> base
                }
                for (row in 0 until cell) {
                    val off = (gy * cell + row) * outW + gx * cell
                    System.arraycopy(src, off, out, off, cell)
                }
            }
        }
        return out
    }
}
