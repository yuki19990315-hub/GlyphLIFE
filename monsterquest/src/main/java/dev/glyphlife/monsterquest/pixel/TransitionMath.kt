package dev.glyphlife.monsterquest.pixel

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Screen-transition patterns in the spirit of classic wipe shaders
 * (diamond, clock, fan blinds, iris), reduced to pure math so the
 * Compose overlay only has to compare a per-cell threshold against
 * the animation progress. Coordinates are normalized: nx, ny in
 * [-1, 1] with (0, 0) at the screen centre, ny growing downward.
 * Every threshold lands in (0, 1] so progress 0 fills nothing and
 * progress 1 fills everything.
 */
enum class TransitionPattern { DIAMOND, CLOCK, BLINDS, IRIS }

object TransitionMath {
    /** Fan sectors used by the BLINDS pattern. */
    const val SECTORS = 6

    private const val TAU = 6.2831855f

    fun threshold(pattern: TransitionPattern, nx: Float, ny: Float): Float {
        val raw = when (pattern) {
            // Manhattan distance: a diamond grows from the centre.
            TransitionPattern.DIAMOND ->
                (abs(nx) + abs(ny)) / 2f
            // Euclidean distance: a circle closes / opens.
            TransitionPattern.IRIS ->
                sqrt(nx * nx + ny * ny) / sqrt(2f)
            // One radial sweep starting at the top, going clockwise.
            TransitionPattern.CLOCK -> angle01(nx, ny)
            // Every fan sector sweeps at once (encounter blinds).
            TransitionPattern.BLINDS -> {
                val a = angle01(nx, ny) * SECTORS
                a - floor(a)
            }
        }
        return 0.02f + 0.96f * raw.coerceIn(0f, 1f)
    }

    /** A cell is covered while the cover progress reaches its threshold. */
    fun filled(pattern: TransitionPattern, nx: Float, ny: Float,
               progress: Float): Boolean =
        threshold(pattern, nx, ny) <= progress

    /** Angle as 0..1: 0 at the top, increasing clockwise. */
    private fun angle01(nx: Float, ny: Float): Float {
        var a = atan2(nx, -ny) / TAU
        if (a < 0f) a += 1f
        return a
    }
}
