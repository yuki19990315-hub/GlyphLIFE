package dev.glyphlife.monsterquest.model

import kotlin.random.Random

/**
 * WaveFunctionCollapse (simple tiled model) cave terrain,
 * hand-written for Monster Quest. The algorithm follows the
 * published description of mxgmn/WaveFunctionCollapse, but the
 * implementation and every tile definition here are original to
 * this project — none of the upstream sample tiles (which are
 * not cleared for commercial use) are used. Ported from the
 * project's own Python trial in ~/workspace/procgen-trial.
 *
 * A tile is a bitmask of which of its 4 edges are wall:
 * 1 = top, 2 = right, 4 = bottom, 8 = left. Two tiles may sit
 * side by side when the touching edges agree (both wall or both
 * open). A cell is walkable floor when its tile has at most two
 * wall edges (open, edge, corner and corridor tiles); three-wall
 * pocket tiles and the solid tile are wall. The border ring is
 * forced to the solid tile so every floor is enclosed.
 *
 * Generation is collapse by minimum entropy with weighted random
 * choice and constraint propagation; a contradiction restarts
 * the attempt, up to a cap. After a successful solve the binary
 * grid goes through connectivity repair (small pockets filled,
 * large side regions tunnel-connected), so the returned terrain
 * is always a single connected floor region.
 */
object WfcFloor {

    /** Tile edge masks in index order, with their choice weights. */
    private val MASKS = intArrayOf(
        0,              // open floor
        15,             // solid wall
        1, 2, 4, 8,     // one wall edge
        3, 6, 12, 9,    // two adjacent wall edges (corners)
        5, 10,          // two opposite wall edges (corridors)
        7, 11, 13, 14   // three wall edges (pockets)
    )
    private val WEIGHTS = doubleArrayOf(
        6.0,
        6.0,
        2.0, 2.0, 2.0, 2.0,
        1.5, 1.5, 1.5, 1.5,
        0.7, 0.7,
        1.0, 1.0, 1.0, 1.0
    )
    private val TILE_COUNT = MASKS.size
    private val WALL_TILE = MASKS.indexOf(15)
    private val ALL_TILES = (1 shl TILE_COUNT) - 1

    /** Regions at most this many cells are filled in as wall
     *  during repair; larger ones are tunnel-connected instead. */
    const val SMALL_REGION_MAX = 8

    /** Floors with fewer walkable cells than this after repair
     *  are rejected, so placement always has room to work. */
    const val MIN_FLOOR_CELLS = 100

    // Direction order: top, right, bottom, left.
    private val DX = intArrayOf(0, 1, 0, -1)
    private val DY = intArrayOf(-1, 0, 1, 0)
    private val OPP = intArrayOf(2, 3, 0, 1)

    /** COMPAT[a][d] = bitmask of tiles allowed next to tile a in
     *  direction d (touching edges agree). */
    private val COMPAT: Array<IntArray> = Array(TILE_COUNT) { a ->
        IntArray(4) { d ->
            var bits = 0
            for (b in 0 until TILE_COUNT) {
                val ea = MASKS[a] and (1 shl d) != 0
                val eb = MASKS[b] and (1 shl OPP[d]) != 0
                if (ea == eb) bits = bits or (1 shl b)
            }
            bits
        }
    }

    /** A generated terrain: '#' wall / '.' floor cells plus the
     *  number of contradiction restarts the solve needed. */
    class Result(val grid: Array<CharArray>, val restarts: Int)

    /** True when a tile mask leaves the cell centre open. */
    fun walkable(mask: Int): Boolean =
        Integer.bitCount(mask) <= 2

    /**
     * Generates one repaired terrain of [w] x [h] cells, or null
     * when the restart cap is exhausted (or [maxRestarts] < 0,
     * which attempts nothing — the deterministic failure hook).
     * Callers must fall back to another generator on null; a WFC
     * failure never propagates as an error.
     */
    fun generate(rng: Random, maxRestarts: Int,
        w: Int = DungeonRules.MAP_W,
        h: Int = DungeonRules.MAP_H): Result? {
        if (maxRestarts < 0) return null
        var restarts = 0
        while (true) {
            val masks = attempt(rng, w, h)
            if (masks != null) {
                val walk = Array(h) { y ->
                    BooleanArray(w) { x -> walkable(MASKS[masks[y][x]]) }
                }
                val repaired = repairConnectivity(walk)
                var cells = 0
                for (row in repaired) for (c in row) if (c) cells++
                if (cells < MIN_FLOOR_CELLS) return null
                val grid = Array(h) { y ->
                    CharArray(w) { x -> if (repaired[y][x]) '.' else '#' }
                }
                return Result(grid, restarts)
            }
            restarts++
            if (restarts > maxRestarts) return null
        }
    }

    /** One solve attempt; returns the tile index grid, or null
     *  on contradiction. */
    private fun attempt(rng: Random, w: Int, h: Int): Array<IntArray>? {
        val opts = Array(h) { IntArray(w) { ALL_TILES } }
        val wallOnly = 1 shl WALL_TILE
        for (x in 0 until w) {
            opts[0][x] = wallOnly
            opts[h - 1][x] = wallOnly
        }
        for (y in 0 until h) {
            opts[y][0] = wallOnly
            opts[y][w - 1] = wallOnly
        }
        val seedStack = mutableListOf<Pair<Int, Int>>()
        for (y in 0 until h) for (x in 0 until w) seedStack += x to y
        if (!propagate(opts, seedStack, w, h)) return null
        while (true) {
            // Minimum-entropy cell: fewest remaining options > 1,
            // first in row-major scan on ties (deterministic).
            var bx = -1
            var by = -1
            var best = Int.MAX_VALUE
            for (y in 0 until h) for (x in 0 until w) {
                val n = Integer.bitCount(opts[y][x])
                if (n in 2 until best) {
                    best = n
                    bx = x
                    by = y
                }
            }
            if (bx < 0) {
                return Array(h) { y ->
                    IntArray(w) { x ->
                        Integer.numberOfTrailingZeros(opts[y][x])
                    }
                }
            }
            val options = opts[by][bx]
            var total = 0.0
            for (t in 0 until TILE_COUNT)
                if (options and (1 shl t) != 0) total += WEIGHTS[t]
            var r = rng.nextDouble() * total
            var choice = Integer.numberOfTrailingZeros(options)
            for (t in 0 until TILE_COUNT) {
                if (options and (1 shl t) == 0) continue
                choice = t
                r -= WEIGHTS[t]
                if (r < 0) break
            }
            opts[by][bx] = 1 shl choice
            if (!propagate(opts, mutableListOf(bx to by), w, h))
                return null
        }
    }

    /** Arc-consistency propagation from the stacked cells.
     *  Returns false when some cell loses all its options. */
    private fun propagate(opts: Array<IntArray>,
        stack: MutableList<Pair<Int, Int>>, w: Int, h: Int): Boolean {
        while (stack.isNotEmpty()) {
            val (x, y) = stack.removeAt(stack.size - 1)
            for (d in 0..3) {
                val nx = x + DX[d]
                val ny = y + DY[d]
                if (nx !in 0 until w || ny !in 0 until h) continue
                var allowed = 0
                var rest = opts[y][x]
                while (rest != 0) {
                    val t = Integer.numberOfTrailingZeros(rest)
                    rest = rest and (rest - 1)
                    allowed = allowed or COMPAT[t][d]
                }
                val next = opts[ny][nx] and allowed
                if (next == 0) return false
                if (next != opts[ny][nx]) {
                    opts[ny][nx] = next
                    stack += nx to ny
                }
            }
        }
        return true
    }

    /**
     * Makes the walkable cells a single connected region: the
     * largest region is the main body; regions of at most
     * [SMALL_REGION_MAX] cells are filled back to wall, and any
     * larger side region is joined to the main body by an
     * L-shaped tunnel between their closest cells. Repeats until
     * one region remains, so the result has no isolated pockets.
     */
    fun repairConnectivity(walk: Array<BooleanArray>): Array<BooleanArray> {
        val h = walk.size
        val w = if (h == 0) 0 else walk[0].size
        val out = Array(h) { y -> walk[y].copyOf() }
        while (true) {
            val comp = components(out, w, h)
            if (comp.size <= 1) return out
            var main = comp[0]
            for (c in comp) if (c.size > main.size) main = c
            var merged = false
            for (c in comp) {
                if (c === main) continue
                if (c.size <= SMALL_REGION_MAX) {
                    for ((x, y) in c) out[y][x] = false
                } else {
                    var bestA: Pair<Int, Int>? = null
                    var bestB: Pair<Int, Int>? = null
                    var bestD = Int.MAX_VALUE
                    for (a in c) for (b in main) {
                        val d = kotlin.math.abs(a.first - b.first) +
                            kotlin.math.abs(a.second - b.second)
                        if (d < bestD) {
                            bestD = d
                            bestA = a
                            bestB = b
                        }
                    }
                    val a = bestA!!
                    val b = bestB!!
                    var x = a.first
                    while (x != b.first) {
                        out[a.second][x] = true
                        x += if (b.first > x) 1 else -1
                    }
                    var y = a.second
                    while (y != b.second) {
                        out[y][b.first] = true
                        y += if (b.second > y) 1 else -1
                    }
                    out[b.second][b.first] = true
                }
                merged = true
            }
            if (!merged) return out
        }
    }

    /** 4-direction connected components of the walkable cells,
     *  in row-major discovery order. */
    fun components(walk: Array<BooleanArray>):
        List<List<Pair<Int, Int>>> {
        val h = walk.size
        val w = if (h == 0) 0 else walk[0].size
        return components(walk, w, h)
    }

    private fun components(walk: Array<BooleanArray>, w: Int,
        h: Int): List<List<Pair<Int, Int>>> {
        val seen = Array(h) { BooleanArray(w) }
        val comps = mutableListOf<List<Pair<Int, Int>>>()
        for (y in 0 until h) for (x in 0 until w) {
            if (!walk[y][x] || seen[y][x]) continue
            val cells = mutableListOf<Pair<Int, Int>>()
            val stack = mutableListOf(x to y)
            seen[y][x] = true
            while (stack.isNotEmpty()) {
                val (cx, cy) = stack.removeAt(stack.size - 1)
                cells += cx to cy
                for (d in 0..3) {
                    val nx = cx + DX[d]
                    val ny = cy + DY[d]
                    if (nx in 0 until w && ny in 0 until h &&
                        walk[ny][nx] && !seen[ny][nx]) {
                        seen[ny][nx] = true
                        stack += nx to ny
                    }
                }
            }
            comps += cells
        }
        return comps
    }
}
