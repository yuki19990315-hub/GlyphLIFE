package dev.glyphlife.monsterquest.pixel

import kotlin.math.abs
import kotlin.math.pow

/**
 * Pure logic for the HD tile rendering (v3.2 sample, approved):
 * continuous world-coordinate textures for floor / terrain / wall,
 * one wall silhouette derived from the whole layout (blurred mask
 * thresholded with periodic-noise displacement, so convex and
 * concave corners both round off), generated props overlaid, and
 * radial distance darkening around the player.
 *
 * No Android types here so the math is unit-testable; the bitmap
 * work lives in [HdDungeonRenderer].
 */
object HdTilesLogic {

    /** Pre-rendered map resolution: pixels per dungeon cell. */
    const val CELL = 128

    /** Texture repeat period in map pixels (3 cells, as the mock). */
    const val TEX_PERIOD = 3 * CELL

    /** Normalised area key; unknown areas fall back to cave art. */
    fun areaKey(area: String): String = when (area) {
        "forest", "ocean", "volcano" -> area
        else -> "cave"
    }

    /** Stable seed for one floor's decoration (patches / props). */
    fun floorSeed(grid: List<String>, area: String, depth: Int): Int {
        var h = depth * 31 + areaKey(area).hashCode()
        for (row in grid) h = h * 31 + row.hashCode()
        return h
    }

    // ------------------------------------------------------ lighting

    /**
     * Brightness multiplier at [distTiles] from the player.
     * Normal floors follow the approved mock: ~1.18 at the player,
     * falling to 0.30 at 4.4 tiles and beyond. Dark floors
     * (B10F+) cap the bright zone at the light [radius] (torch
     * widens it): still bright at the player, ~0.62 at the radius
     * edge, then a quick fall to 0.16 so the dark stays dark
     * without hiding explored terrain entirely.
     */
    fun lightFactor(distTiles: Float, dark: Boolean, radius: Int): Float {
        val d = abs(distTiles)
        if (!dark) {
            val t = (d / 4.4f).pow(1.6f)
            return (1.18f - 0.88f * t).coerceIn(0.30f, 1.18f)
        }
        val r = radius.coerceAtLeast(1).toFloat()
        return when {
            d <= r -> 1.10f - 0.48f * (d / r).pow(1.4f)
            d <= r + 1f -> 0.62f - 0.28f * (d - r)
            d <= r + 2.5f -> 0.34f - 0.18f * ((d - r - 1f) / 1.5f)
            else -> 0.16f
        }
    }

    /** Outer radius (tiles) of the radial gradient for a floor. */
    fun lightGradientRadius(dark: Boolean, radius: Int): Float =
        if (dark) radius.coerceAtLeast(1) + 2.5f else 4.4f

    /**
     * Gradient stops (fraction of radius to brightness factor),
     * sampled from [lightFactor] so the overlay matches the math.
     */
    fun lightStops(dark: Boolean, radius: Int): List<Pair<Float, Float>> {
        val r = lightGradientRadius(dark, radius)
        val steps = 12
        return (0..steps).map { i ->
            val f = i / steps.toFloat()
            f to lightFactor(f * r, dark, radius)
        }
    }

    // -------------------------------------------------- wall silhouette

    /**
     * Periodic value noise in [-1, 1], period [NOISE_PERIOD] map
     * pixels, matching the mock's octaves. Periodic so the wall
     * outline displacement joins seamlessly everywhere.
     */
    const val NOISE_PERIOD = 256

    private val noiseTile: FloatArray by lazy { buildNoiseTile() }

    private fun hash2(x: Int, y: Int, seed: Int): Float {
        var h = seed + x * 374761393 + y * 668265263
        h = (h xor (h shr 13)) * 1274126177
        h = h xor (h shr 16)
        return (h and 0xFFFFFF) / 0xFFFFFF.toFloat()
    }

    private fun buildNoiseTile(): FloatArray {
        val p = NOISE_PERIOD
        val out = FloatArray(p * p)
        val octaves = listOf(2 to 1.2f, 4 to 1.0f, 8 to 0.5f, 16 to 0.25f)
        val ampSum = octaves.sumOf { it.second.toDouble() }.toFloat()
        for (y in 0 until p) for (x in 0 until p) {
            var v = 0f
            for ((cells, amp) in octaves) {
                val fx = x.toFloat() / p * cells
                val fy = y.toFloat() / p * cells
                val x0 = fx.toInt(); val y0 = fy.toInt()
                var tx = fx - x0; var ty = fy - y0
                tx = tx * tx * (3 - 2 * tx); ty = ty * ty * (3 - 2 * ty)
                val x1 = (x0 + 1) % cells; val y1 = (y0 + 1) % cells
                val a = hash2(x0 % cells, y0 % cells, 11 + cells)
                val b = hash2(x1, y0 % cells, 11 + cells)
                val c = hash2(x0 % cells, y1, 11 + cells)
                val d = hash2(x1, y1, 11 + cells)
                val s = a * (1 - tx) * (1 - ty) + b * tx * (1 - ty) +
                    c * (1 - tx) * ty + d * tx * ty
                v += (s - 0.5f) * 2 * amp
            }
            out[y * p + x] = v / ampSum
        }
        return out
    }

    /** Noise at map-pixel coordinates (wraps with the period). */
    fun noiseAt(x: Int, y: Int): Float {
        val p = NOISE_PERIOD
        return noiseTile[((y % p) + p) % p * p + ((x % p) + p) % p]
    }

    /**
     * Wall alpha (0..1) from the blurred wall mask value [field]
     * (0..1) at a point whose outline noise is [noise]. The
     * threshold sits above 0.5 for the mock's slight inset, the
     * noise displaces the outline, and the transition feathers
     * over a few pixels.
     */
    fun wallAlpha(field: Float, noise: Float): Float {
        val threshold = 0.63f - noise * 0.22f
        return (0.5f + (field - threshold) / 0.05f).coerceIn(0f, 1f)
    }

    /**
     * Bevel brightness (0..1) inside the wall: darker at the rim
     * (0.72), full brightness deep inside, with the mock's slight
     * top-dark / bottom-lit gradient from the field slope
     * [fieldSlopeY] (field change per half-res pixel, downward).
     */
    fun wallBevel(field: Float, noise: Float, fieldSlopeY: Float): Float {
        val threshold = 0.63f - noise * 0.22f
        // Blurred-mask slope near an edge is ~0.027 per half-res px,
        // so this recovers an approximate inside distance in px.
        val insidePx = (field - threshold) / 0.027f
        var shade = 0.72f + 0.28f * (insidePx / 12f).coerceIn(0f, 1f)
        shade -= (fieldSlopeY / 0.027f) * 0.01f
        return shade.coerceIn(0.42f, 1.10f)
    }

    // ---------------------------------------------------- decoration

    /** One soft floor-variant patch ellipse, in map pixels. */
    data class Patch(val cx: Float, val cy: Float, val rx: Float, val ry: Float)

    /** Deterministic floor1 patches for a map of [wCells]x[hCells]. */
    fun patches(seed: Int, wCells: Int, hCells: Int): List<Patch> {
        val rng = kotlin.random.Random(seed)
        val count = (wCells * hCells / 20).coerceIn(8, 28)
        return List(count) {
            val r = rng.nextFloat() * 110f + 90f
            Patch(
                cx = rng.nextFloat() * wCells * CELL,
                cy = rng.nextFloat() * hCells * CELL,
                rx = r, ry = r * 0.7f
            )
        }
    }

    enum class Decor { PROP, LIGHT }

    /**
     * Sparse deterministic decoration cells: room floor next to a
     * wall (so props read as set dressing, not obstacles), never
     * on stairs or terrain. Returns cell code (y * width + x) to
     * kind. Same grid + seed always gives the same layout.
     */
    fun decorCells(
        grid: List<String>, terrain: Set<Int>, seed: Int
    ): Map<Int, Decor> {
        val h = grid.size
        val w = if (h == 0) 0 else grid[0].length
        fun wall(x: Int, y: Int): Boolean =
            y !in 0 until h || x !in 0 until w || grid[y][x] == '#'
        val out = mutableMapOf<Int, Decor>()
        for (y in 0 until h) for (x in 0 until w) {
            if (grid[y][x] != '.') continue
            val code = y * w + x
            if (code in terrain) continue
            var walls = 0
            var floors = 0
            for (dy in -1..1) for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                if (wall(x + dx, y + dy)) walls++ else floors++
            }
            // Room floor hugging a wall; corridors stay clear.
            if (walls == 0 || floors < 5) continue
            val roll = hash2(x, y, seed) * 100f
            when {
                roll < 5f -> out[code] = Decor.PROP
                roll < 8.5f -> out[code] = Decor.LIGHT
            }
        }
        return out
    }
}
