package dev.glyphlife.monsterquest.model

import dev.glyphlife.monsterquest.pixel.DungeonLight
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/**
 * Phase 4b dungeon exploration overhaul: symbol encounters,
 * visibility + explored memory, tap auto-move pathfinding,
 * gimmicks (locked vault, breakable walls, lava/water terrain),
 * the wandering FOE, and dive-stakes defeat loss.
 *
 * Mechanics only, adapted to this game's core: no wild
 * recruitment, no transformation, permanent grafting intact, and
 * bodies / grafted parts / warehouse parts / eggs / territories
 * are NEVER lost on defeat — only half of this dive's gold and
 * half of the items picked up on this dive.
 */
object Phase4DungeonRules {
    /** Normal symbols per floor: 4 at B1F, +1 every 3 floors,
     *  capped at 7. A FOE or carrier replaces one normal slot;
     *  a boss symbol plus 2 minions replaces the set on boss
     *  floors. Respawn keeps the count at most at this cap. */
    fun symbolCount(depth: Int): Int =
        (4 + depth / 3).coerceIn(4, 7)

    /** Steps between symbol respawns while below the cap. */
    const val RESPAWN_STEPS = 12

    /** Manhattan sight radius for symbol chase (normal floors). */
    const val SIGHT = 5

    /** FOE: 30% of floors at depth >= 3 (never boss floors). */
    const val FOE_PERCENT = 30
    const val FOE_MIN_DEPTH = 3

    /** Locked vault chance on non-boss floors at depth >= 2. */
    const val VAULT_PERCENT = 45

    const val LAVA_DAMAGE = 6

    /** Parts that break cracked walls when grafted on a party
     *  body (claw / hammer / blade / robot arm / elephant legs). */
    val BREAK_PART_IDS = setOf(
        "tiger_claw", "hammer_fist", "katana_blade",
        "robot_arm", "elephant_legs")

    fun code(x: Int, y: Int): Int = y * DungeonRules.MAP_W + x
    fun codeX(c: Int): Int = c % DungeonRules.MAP_W
    fun codeY(c: Int): Int = c / DungeonRules.MAP_W

    private fun manh(x0: Int, y0: Int, x1: Int, y1: Int): Int =
        abs(x0 - x1) + abs(y0 - y1)

    private fun cheb(x0: Int, y0: Int, x1: Int, y1: Int): Int =
        max(abs(x0 - x1), abs(y0 - y1))

    fun walkable(run: DungeonRun, x: Int, y: Int): Boolean =
        y in run.grid.indices && x in 0 until DungeonRules.MAP_W &&
            run.grid[y][x] != '#'

    private fun stairsCell(run: DungeonRun): Pair<Int, Int>? {
        for (y in run.grid.indices) for (x in 0 until DungeonRules.MAP_W)
            if (run.grid[y][x] == '>') return x to y
        return null
    }

    // ------------------------------------------------------ visibility

    /** Sight radius for terrain visibility. Dark floors keep the
     *  existing tight radius (torch widens it). */
    fun viewRadius(run: DungeonRun): Int =
        (if (DungeonLight.isDark(run.depth))
            DungeonLight.radius(run.torchTurns) else 6) +
            run.sightBonus

    /** Bresenham line of sight: intermediate walls block. */
    fun los(run: DungeonRun, x0: Int, y0: Int,
        x1: Int, y1: Int): Boolean {
        var x = x0; var y = y0
        val dx = abs(x1 - x0); val dy = abs(y1 - y0)
        val sx = if (x0 < x1) 1 else -1
        val sy = if (y0 < y1) 1 else -1
        var err = dx - dy
        while (x != x1 || y != y1) {
            val e2 = 2 * err
            if (e2 > -dy) { err -= dy; x += sx }
            if (e2 < dx) { err += dx; y += sy }
            if (x == x1 && y == y1) break
            if (!walkable(run, x, y)) return false
        }
        return true
    }

    /** A "room cell" is room interior: all 8 neighbours are
     *  floor. Corridor and doorway cells are not, so the room
     *  flood stops at doors instead of leaking down corridors. */
    fun isRoomCell(run: DungeonRun, x: Int, y: Int): Boolean {
        if (!walkable(run, x, y)) return false
        for (dy in -1..1) for (dx in -1..1) {
            if (dx == 0 && dy == 0) continue
            if (!walkable(run, x + dx, y + dy)) return false
        }
        return true
    }

    /**
     * Currently visible cells: everything within the view radius
     * with line of sight, plus the whole room the player stands
     * in (flood through room cells, so entering a room reveals
     * it; corridors only reveal their surroundings). Dark floors
     * skip the room flood — the light radius is the limit.
     */
    fun visibleCells(run: DungeonRun): Set<Int> {
        val out = mutableSetOf<Int>()
        val r = viewRadius(run)
        for (y in (run.py - r)..(run.py + r))
            for (x in (run.px - r)..(run.px + r)) {
                if (y !in run.grid.indices ||
                    x !in 0 until DungeonRules.MAP_W) continue
                if (cheb(x, y, run.px, run.py) > r) continue
                if (los(run, run.px, run.py, x, y)) out += code(x, y)
            }
        val roomSeeds = (listOf(run.px to run.py) + DIRS.map {
            (dx, dy) -> run.px + dx to run.py + dy
        }).filter { isRoomCell(run, it.first, it.second) }
        if (!DungeonLight.isDark(run.depth) &&
            roomSeeds.isNotEmpty()) {
            val queue = roomSeeds.toMutableList()
            val seen = roomSeeds
                .map { code(it.first, it.second) }.toMutableSet()
            var head = 0
            while (head < queue.size) {
                val (cx, cy) = queue[head++]
                out += code(cx, cy)
                // Room walls are visible too.
                for (dy in -1..1) for (dx in -1..1) {
                    val nx = cx + dx; val ny = cy + dy
                    if (ny in run.grid.indices &&
                        nx in 0 until DungeonRules.MAP_W)
                        out += code(nx, ny)
                }
                for ((dx, dy) in DIRS) {
                    val nx = cx + dx; val ny = cy + dy
                    if (code(nx, ny) in seen) continue
                    if (!isRoomCell(run, nx, ny)) continue
                    seen += code(nx, ny)
                    queue += nx to ny
                }
            }
        }
        out += code(run.px, run.py)
        return out
    }

    fun isVisible(run: DungeonRun, x: Int, y: Int): Boolean =
        code(x, y) in visibleCells(run)

    /** Accumulates explored memory from the current position. */
    fun updateExplored(run: DungeonRun): DungeonRun =
        run.copy(explored = run.explored + visibleCells(run))

    /** Can this symbol see the player (chase range)? */
    fun symbolSeesPlayer(run: DungeonRun, sym: EnemySymbol): Boolean {
        val sight = if (DungeonLight.isDark(run.depth))
            DungeonLight.radius(run.torchTurns) else SIGHT
        return manh(sym.x, sym.y, run.px, run.py) <= sight &&
            los(run, sym.x, sym.y, run.px, run.py)
    }

    // ------------------------------------------------------ party parts

    /** Part ids grafted on party bodies (exploration abilities). */
    fun partyPartIds(state: QuestState): Set<String> =
        OwnMonsterRules.party(state)
            .flatMap { it.graftedParts }.map { it.id }.toSet()

    fun partyHasBreakPart(state: QuestState): Boolean =
        partyPartIds(state).any { it in BREAK_PART_IDS }

    fun partyHasElementPart(state: QuestState,
        element: String): Boolean =
        OwnMonsterRules.party(state)
            .flatMap { it.graftedParts }
            .any { it.element == element }

    /** Entry hints for special floor content. */
    fun floorNotes(run: DungeonRun): String {
        var note = ""
        if (run.symbols.any { it.kind == "FOE" })
            note += " ♛徘徊する強敵の気配がする…"
        if (run.vault != null && !run.vault.opened)
            note += " 鍵付き宝物庫があるようだ"
        if (run.floorKind == "house")
            note += " 敵が群れている！"
        return note
    }

    // ------------------------------------------------------ decoration

    private val DIRS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

    /**
     * Decorates a freshly generated floor with Phase 4b content:
     * symbols, vault + key, breakable walls, terrain, explored
     * memory. [legacyEnemies] is the legacy generator's enemy
     * list (its boss guards the stairs as a BOSS symbol).
     * Dive tracking (diveGold/diveItems) is preserved.
     */
    fun decorate(state: QuestState, runIn: DungeonRun,
        legacyEnemies: List<DungeonEnemy>,
        rng: Random): DungeonRun {
        var run = runIn.copy(
            symbols = emptyList(), terrain = emptyList(),
            vault = null, breakables = emptySet(),
            discoveredTraps = emptySet(), explored = emptySet(),
            floorSteps = 0, stepsSinceSpawn = 0, fields = emptyList())
        val stairs = stairsCell(run)
        val occupied = mutableSetOf<Pair<Int, Int>>()
        occupied += run.px to run.py
        stairs?.let { occupied += it }
        run.items.forEach { occupied += it.x to it.y }
        run.traps.forEach { occupied += it.x to it.y }
        run.event?.let { occupied += it.x to it.y }

        fun freeCell(minDist: Int): Pair<Int, Int>? {
            repeat(60) {
                val x = rng.nextInt(1, DungeonRules.MAP_W - 1)
                val y = rng.nextInt(1, DungeonRules.MAP_H - 1)
                if (run.grid[y][x] != '.') return@repeat
                if ((x to y) in occupied) return@repeat
                if (manh(x, y, run.px, run.py) < minDist)
                    return@repeat
                return x to y
            }
            return null
        }

        val bossFloor = run.depth % 5 == 0
        val symbols = mutableListOf<EnemySymbol>()
        var cap = symbolCount(run.depth)

        // Vault first so its cell stays clear of symbols.
        var vault: VaultState? = null
        var keyOnFloor = false
        var extraItems = run.items
        if (!bossFloor && run.depth >= 2 &&
            rng.nextInt(100) < VAULT_PERCENT) {
            val cell = freeCell(8)
            if (cell != null) {
                vault = VaultState(cell.first, cell.second)
                occupied += cell
                // Key: half on the floor, half carried by the
                // carrier symbol (guaranteed drop on victory).
                if (rng.nextBoolean()) {
                    val keyCell = freeCell(4)
                    if (keyCell != null) {
                        occupied += keyCell
                        extraItems = extraItems + FloorItem(
                            DungeonRules.VAULT_KEY_KIND,
                            keyCell.first, keyCell.second)
                        keyOnFloor = true
                    }
                }
            }
        }
        run = run.copy(items = extraItems, vault = vault)
        val carrierKey = vault != null && !keyOnFloor

        fun facing(): Pair<Int, Int> = DIRS[rng.nextInt(DIRS.size)]

        if (bossFloor) {
            val bossFoe = legacyEnemies.firstOrNull { it.foe.isBoss }
                ?.foe ?: CommandBattleRules.bossFoe(
                    run.area, run.depth, rng)
            val legacySpot = legacyEnemies
                .firstOrNull { it.foe.isBoss }
                ?.let { it.x to it.y }
                ?.takeIf { walkable(run, it.first, it.second) &&
                    it !in occupied }
            val spot = legacySpot ?: stairs?.let { st ->
                DIRS.map { (dx, dy) -> st.first + dx to st.second + dy }
                    .firstOrNull { walkable(run, it.first, it.second) &&
                        it !in occupied }
            } ?: freeCell(6)
            if (spot != null) {
                occupied += spot
                val f = facing()
                symbols += EnemySymbol(
                    id = "sym-boss-" + run.depth, foe = bossFoe,
                    x = spot.first, y = spot.second,
                    faceX = f.first, faceY = f.second, kind = "BOSS")
            }
            cap = 2
            repeat(2) {
                val cell = freeCell(6) ?: return@repeat
                occupied += cell
                val f = facing()
                symbols += EnemySymbol(
                    id = "sym-" + rng.nextInt(1_000_000_000),
                    foe = CommandBattleRules.symbolFoe(
                        state, run, rng),
                    x = cell.first, y = cell.second,
                    faceX = f.first, faceY = f.second)
            }
        } else {
            val foeHere = run.depth >= FOE_MIN_DEPTH &&
                rng.nextInt(100) < FOE_PERCENT
            // One carrier (donor species, guaranteed part), one
            // FOE when rolled; the rest are normal symbols.
            // Monster-house floors pack extra symbols in a cluster.
            if (run.floorKind == "house") cap += 2
            val kinds = mutableListOf<String>()
            kinds += "CARRIER"
            if (foeHere) kinds += "FOE"
            while (kinds.size < cap) kinds += "NORMAL"
            val houseAnchor = if (run.floorKind == "house")
                freeCell(8) else null
            for (kind in kinds) {
                val clustered = houseAnchor?.let { anchor ->
                    val spots = mutableListOf(anchor)
                    for (dy in -1..1) for (dx in -1..1)
                        spots += anchor.first + dx to anchor.second + dy
                    spots.shuffled(rng).firstOrNull { (x, y) ->
                        walkable(run, x, y) &&
                            run.grid[y][x] == '.' &&
                            (x to y) !in occupied &&
                            manh(x, y, run.px, run.py) >= 6
                    }
                }
                val cell = clustered ?: freeCell(6) ?: continue
                occupied += cell
                val f = facing()
                val foe = when (kind) {
                    "CARRIER" -> CommandBattleRules.symbolFoe(
                        state, run, rng, donorOnly = true)
                    "FOE" -> {
                        val base = CommandBattleRules.symbolFoe(
                            state, run, rng, donorOnly = true,
                            forceRare = true)
                        base.copy(
                            maxHp = (base.maxHp * 2.2).toInt()
                                .coerceAtLeast(1),
                            attack = (base.attack * 1.8).toInt()
                                .coerceAtLeast(1))
                    }
                    else -> CommandBattleRules.symbolFoe(
                        state, run, rng)
                }
                symbols += EnemySymbol(
                    id = "sym-" + rng.nextInt(1_000_000_000),
                    foe = foe, x = cell.first, y = cell.second,
                    faceX = f.first, faceY = f.second, kind = kind,
                    keyCarrier = kind == "CARRIER" && carrierKey)
            }
        }
        run = run.copy(symbols = symbols, symbolCap = cap)

        // Breakable walls: cracked shortcuts. A candidate wall
        // has floor on at least two sides, so breaking it only
        // ever adds a route — never required, never blocking.
        val breakables = mutableSetOf<Int>()
        val candidates = mutableListOf<Pair<Int, Int>>()
        for (y in 1 until DungeonRules.MAP_H - 1)
            for (x in 1 until DungeonRules.MAP_W - 1) {
                if (run.grid[y][x] != '#') continue
                if (manh(x, y, run.px, run.py) < 3) continue
                val floors = DIRS.count { (dx, dy) ->
                    walkable(run, x + dx, y + dy)
                }
                val opposite =
                    (walkable(run, x - 1, y) &&
                        walkable(run, x + 1, y)) ||
                    (walkable(run, x, y - 1) &&
                        walkable(run, x, y + 1))
                if (floors >= 2 && opposite) candidates += x to y
            }
        for (cell in candidates.shuffled(rng).take(2)) {
            if (rng.nextInt(100) < 75)
                breakables += code(cell.first, cell.second)
        }
        run = run.copy(breakables = breakables)

        // Terrain by area. Placement is connectivity-checked:
        // treating terrain as blocked, the stairs, items, event,
        // vault and key must all stay reachable from the start,
        // so the required route is always passable without parts.
        val terrainKind = when (run.area) {
            "volcano" -> "LAVA"
            "ocean", "forest" -> "WATER"
            else -> if (run.depth >= 8) "LAVA" else ""
        }
        val terrainTarget = when (run.area) {
            "volcano", "ocean" -> rng.nextInt(6, 11)
            "forest" -> if (rng.nextInt(100) < 50)
                rng.nextInt(2, 6) else 0
            else -> if (run.depth >= 8) rng.nextInt(0, 4) else 0
        }
        if (terrainKind.isNotEmpty() && terrainTarget > 0) {
            val terrain = mutableListOf<TerrainTile>()
            val mustReach = mutableListOf<Pair<Int, Int>>()
            stairs?.let { mustReach += it }
            run.items.forEach { mustReach += it.x to it.y }
            run.event?.let { if (!it.done) mustReach += it.x to it.y }
            vault?.let { mustReach += it.x to it.y }
            repeat(terrainTarget * 4) {
                if (terrain.size >= terrainTarget) return@repeat
                val cell = freeCell(3) ?: return@repeat
                if (terrain.any { it.x == cell.first &&
                        it.y == cell.second }) return@repeat
                val trial = terrain + TerrainTile(
                    terrainKind, cell.first, cell.second)
                if (reachableAvoiding(run, trial, mustReach)) {
                    terrain += trial.last()
                    occupied += cell
                }
            }
            run = run.copy(terrain = terrain)
        }

        return updateExplored(run)
    }

    /** BFS from the player avoiding [terrain]; true when every
     *  target stays reachable. Exposed for tests. */
    fun reachableAvoiding(run: DungeonRun,
        terrain: List<TerrainTile>,
        targets: List<Pair<Int, Int>>): Boolean {
        val blocked = terrain.map { code(it.x, it.y) }.toSet()
        val seen = mutableSetOf(code(run.px, run.py))
        val queue = mutableListOf(run.px to run.py)
        var head = 0
        while (head < queue.size) {
            val (cx, cy) = queue[head++]
            for ((dx, dy) in DIRS) {
                val nx = cx + dx; val ny = cy + dy
                if (!walkable(run, nx, ny)) continue
                if (code(nx, ny) in blocked) continue
                if (!seen.add(code(nx, ny))) continue
                queue += nx to ny
            }
        }
        return targets.all { code(it.first, it.second) in seen }
    }

    // ------------------------------------------------------ symbol movement

    data class SymbolMoveResult(
        val run: DungeonRun,
        /** Symbol that stepped onto the player, if any. */
        val contact: EnemySymbol? = null,
        /** Contact came from directly behind the player. */
        val fromBehind: Boolean = false
    )

    private fun symbolBlocked(run: DungeonRun, x: Int, y: Int,
        selfId: String, symbols: List<EnemySymbol>): Boolean {
        if (!walkable(run, x, y)) return true
        if (run.grid[y][x] == '>') return true
        if (run.vault?.let { !it.opened && it.x == x && it.y == y }
                == true) return true
        if (run.event?.let { !it.done && it.x == x && it.y == y }
                == true) return true
        return symbols.any { it.id != selfId && it.x == x && it.y == y }
    }

    /**
     * Moves every symbol one step: chase within sight (BFS
     * toward the player), otherwise wander. FOEs move every
     * other step so they stay avoidable. During encounter grace
     * symbols never chase or contact. Contact is reported, not
     * resolved — the caller starts the battle.
     */
    fun moveSymbols(runIn: DungeonRun, rng: Random): SymbolMoveResult {
        var run = runIn.copy(floorSteps = runIn.floorSteps + 1)
        val grace = run.encounterGrace > 0
        // BFS distance field from the player for chasing.
        val dist = mutableMapOf(code(run.px, run.py) to 0)
        val queue = mutableListOf(run.px to run.py)
        var head = 0
        while (head < queue.size) {
            val (cx, cy) = queue[head++]
            val d = dist.getValue(code(cx, cy))
            for ((dx, dy) in DIRS) {
                val nx = cx + dx; val ny = cy + dy
                if (!walkable(run, nx, ny)) continue
                if (code(nx, ny) in dist) continue
                dist[code(nx, ny)] = d + 1
                queue += nx to ny
            }
        }
        var symbols = run.symbols
        for (sym in run.symbols) {
            if (sym.kind == "FOE" && run.floorSteps % 2 == 1)
                continue
            val chase = !grace && symbolSeesPlayer(run, sym)
            var moved: EnemySymbol? = null
            if (chase) {
                val here = dist[code(sym.x, sym.y)]
                if (here != null && here > 0) {
                    val options = DIRS.map { (dx, dy) ->
                        sym.x + dx to sym.y + dy
                    }.filter { (nx, ny) ->
                        (dist[code(nx, ny)] ?: Int.MAX_VALUE) < here &&
                            !symbolBlocked(run, nx, ny, sym.id, symbols)
                    }
                    val target = options.minByOrNull {
                        dist[code(it.first, it.second)] ?: Int.MAX_VALUE
                    }
                    if (target != null) {
                        if (target.first == run.px &&
                            target.second == run.py) {
                            val behind = sym.x == run.px - run.faceX &&
                                sym.y == run.py - run.faceY
                            val contact = sym.copy(
                                x = target.first, y = target.second,
                                faceX = target.first - sym.x,
                                faceY = target.second - sym.y)
                            symbols = symbols.map {
                                if (it.id == sym.id) contact else it
                            }
                            return SymbolMoveResult(
                                run.copy(symbols = symbols),
                                contact, behind)
                        }
                        moved = sym.copy(
                            x = target.first, y = target.second,
                            faceX = target.first - sym.x,
                            faceY = target.second - sym.y)
                    }
                }
            }
            if (moved == null && rng.nextInt(100) < 60) {
                val options = DIRS.map { (dx, dy) ->
                    sym.x + dx to sym.y + dy
                }.filter { (nx, ny) ->
                    !(nx == run.px && ny == run.py) &&
                        !symbolBlocked(run, nx, ny, sym.id, symbols)
                }
                if (options.isNotEmpty()) {
                    val target = options[rng.nextInt(options.size)]
                    moved = sym.copy(
                        x = target.first, y = target.second,
                        faceX = target.first - sym.x,
                        faceY = target.second - sym.y)
                }
            }
            if (moved == null && rng.nextInt(100) < 30) {
                val f = DIRS[rng.nextInt(DIRS.size)]
                moved = sym.copy(faceX = f.first, faceY = f.second)
            }
            if (moved != null) {
                val m = moved
                symbols = symbols.map { if (it.id == sym.id) m else it }
            }
        }
        run = run.copy(symbols = symbols)
        return SymbolMoveResult(run)
    }

    /**
     * Respawn: while normal symbols are below the floor cap, a
     * new one appears every [RESPAWN_STEPS] steps, far from the
     * player and out of sight when possible.
     */
    fun maybeRespawn(state: QuestState, runIn: DungeonRun,
        rng: Random): DungeonRun {
        val normal = runIn.symbols.count { it.kind != "BOSS" }
        if (normal >= runIn.symbolCap) return runIn
        val steps = runIn.stepsSinceSpawn + 1
        if (steps < RESPAWN_STEPS)
            return runIn.copy(stepsSinceSpawn = steps)
        val occupied = runIn.symbols.map { it.x to it.y }.toSet()
        var cell: Pair<Int, Int>? = null
        repeat(60) {
            if (cell != null) return@repeat
            val x = rng.nextInt(1, DungeonRules.MAP_W - 1)
            val y = rng.nextInt(1, DungeonRules.MAP_H - 1)
            if (runIn.grid[y][x] != '.') return@repeat
            if ((x to y) in occupied) return@repeat
            if (manh(x, y, runIn.px, runIn.py) < 8) return@repeat
            if (isVisible(runIn, x, y)) return@repeat
            cell = x to y
        }
        // Fully-open floor with nowhere unseen: spawn at a far
        // cell anyway (visible pop-in beats no respawn).
        val spot = cell ?: run {
            var best: Pair<Int, Int>? = null
            var bestDist = 9
            for (y in 1 until DungeonRules.MAP_H - 1)
                for (x in 1 until DungeonRules.MAP_W - 1) {
                    if (runIn.grid[y][x] != '.') continue
                    if ((x to y) in occupied) continue
                    val d = manh(x, y, runIn.px, runIn.py)
                    if (d > bestDist) { bestDist = d; best = x to y }
                }
            best
        } ?: return runIn.copy(stepsSinceSpawn = steps)
        val f = DIRS[rng.nextInt(DIRS.size)]
        val sym = EnemySymbol(
            id = "sym-" + rng.nextInt(1_000_000_000),
            foe = CommandBattleRules.symbolFoe(state, runIn, rng),
            x = spot.first, y = spot.second,
            faceX = f.first, faceY = f.second)
        return runIn.copy(
            symbols = runIn.symbols + sym, stepsSinceSpawn = 0)
    }

    // ------------------------------------------------------ auto-move

    /**
     * BFS path from the player to (tx, ty), excluding the start
     * cell. Walls, breakable walls and a locked vault block;
     * symbols block except as the final target; terrain is
     * avoided when a dry route exists. Explored/visible cells
     * are preferred; a full-map path is the fallback when the
     * destination itself is explored.
     */
    fun findPath(run: DungeonRun, tx: Int, ty: Int):
            List<Pair<Int, Int>> {
        if (!walkable(run, tx, ty)) return emptyList()
        if (tx == run.px && ty == run.py) return emptyList()
        val visible = visibleCells(run)
        val known = run.explored + visible
        fun pass(knownOnly: Boolean, avoidTerrain: Boolean):
                List<Pair<Int, Int>> {
            val terrainCells = run.terrain
                .map { code(it.x, it.y) }.toSet()
            val symbolCells = run.symbols
                .map { code(it.x, it.y) }.toSet()
            val prev = mutableMapOf<Int, Int>()
            val seen = mutableSetOf(code(run.px, run.py))
            val queue = mutableListOf(run.px to run.py)
            var head = 0
            while (head < queue.size) {
                val (cx, cy) = queue[head++]
                if (cx == tx && cy == ty) break
                for ((dx, dy) in DIRS) {
                    val nx = cx + dx; val ny = cy + dy
                    val c = code(nx, ny)
                    if (c in seen) continue
                    if (!walkable(run, nx, ny)) continue
                    if (knownOnly && c !in known) continue
                    if (c in run.breakables) continue
                    val isTarget = nx == tx && ny == ty
                    if (!isTarget && c in symbolCells) continue
                    if (avoidTerrain && !isTarget &&
                        c in terrainCells) continue
                    val vault = run.vault
                    if (!isTarget && vault != null && !vault.opened &&
                        vault.x == nx && vault.y == ny) continue
                    seen += c
                    prev[c] = code(cx, cy)
                    queue += nx to ny
                }
            }
            if (code(tx, ty) !in seen) return emptyList()
            val path = mutableListOf<Pair<Int, Int>>()
            var cur = code(tx, ty)
            while (cur != code(run.px, run.py)) {
                path += codeX(cur) to codeY(cur)
                cur = prev[cur] ?: return emptyList()
            }
            return path.reversed()
        }
        return pass(true, true).ifEmpty { pass(true, false) }
            .ifEmpty {
                if (code(tx, ty) in known) pass(false, true)
                    .ifEmpty { pass(false, false) }
                else emptyList()
            }
    }

    /** Corridor junction: 3+ walkable neighbours, not a room. */
    fun isBranch(run: DungeonRun, x: Int, y: Int): Boolean {
        if (isRoomCell(run, x, y)) return false
        return DIRS.count { (dx, dy) ->
            walkable(run, x + dx, y + dy)
        } >= 3
    }

    /**
     * Why auto-move should stop after a step, or null to keep
     * walking: battle/contact, floor change, damage, a symbol
     * in sight, a newly discovered trap, item/stairs/event/
     * vault/breakable adjacency, or a corridor branch.
     */
    fun autoStopReason(before: DungeonRun, after: DungeonRun):
            String? {
        if (!after.active) return "帰還"
        if (after.battle != null) return "敵と接触"
        if (after.depth != before.depth) return "階段"
        val hpBefore = before.partyHp.values.sum()
        val hpAfter = after.partyHp.values.sum()
        if (hpAfter < hpBefore) return "ダメージ"
        val visible = visibleCells(after)
        if (after.symbols.any { code(it.x, it.y) in visible })
            return "敵が見えた"
        if ((after.discoveredTraps - before.discoveredTraps)
                .isNotEmpty()) return "ワナ発見"
        fun near(x: Int, y: Int) =
            manh(x, y, after.px, after.py) <= 1
        if (after.items.any { near(it.x, it.y) }) return "アイテム"
        stairsCell(after)?.let {
            if (near(it.first, it.second)) return "階段"
        }
        after.event?.let {
            if (!it.done && near(it.x, it.y)) return "イベント"
        }
        after.vault?.let {
            if (!it.opened && near(it.x, it.y)) return "宝物庫"
        }
        if (after.breakables.any {
                near(codeX(it), codeY(it)) }) return "壊せる壁"
        if (isBranch(after, after.px, after.py)) return "分岐"
        return null
    }

    // ------------------------------------------------------ stakes

    data class DefeatLoss(
        val state: QuestState, val goldLost: Int,
        val itemsLost: List<String>)

    /**
     * Defeat / give-up stakes: lose 50% of the gold gained on
     * this dive and a random half of the items picked up on
     * this dive (still in the bag). Bodies, grafted parts,
     * warehouse parts, eggs and territories are never touched.
     * The dive ledger is cleared either way.
     */
    fun applyDefeatLoss(state: QuestState,
        rng: Random): DefeatLoss {
        val run = state.dungeonRun
        val goldLost = minOf(run.diveGold / 2, state.tapRun.gold)
        val picks = run.diveItems.shuffled(rng)
        var loseCount = picks.size / 2
        if (picks.size % 2 == 1 && rng.nextBoolean()) loseCount++
        val bag = state.bagItems.toMutableList()
        val itemsLost = mutableListOf<String>()
        for (kind in picks.take(loseCount)) {
            if (bag.remove(kind)) itemsLost += kind
        }
        val next = state.copy(
            tapRun = state.tapRun.copy(
                gold = state.tapRun.gold - goldLost),
            bagItems = bag,
            dungeonRun = run.copy(diveGold = 0, diveItems = emptyList()))
        return DefeatLoss(next, goldLost, itemsLost)
    }

    fun lossNote(goldLost: Int, itemsLost: List<String>): String {
        if (goldLost <= 0 && itemsLost.isEmpty()) return ""
        val parts = mutableListOf<String>()
        if (goldLost > 0) parts += goldLost.toString() + "G"
        if (itemsLost.isNotEmpty()) parts += itemsLost
            .groupBy { it }.entries.joinToString("・") { (k, v) ->
                DungeonRules.itemLabel(k) +
                    if (v.size > 1) "x" + v.size else ""
            }
        return " この潜行の拾得物の半分を失った: " +
            parts.joinToString("、")
    }
}
