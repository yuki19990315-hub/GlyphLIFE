package dev.glyphlife.monsterquest.model

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/**
 * Phase 6: free (continuous) movement in the dungeon.
 *
 * The tile grid stays the world representation and every tile
 * rule (traps, items, stairs, terrain, vault, breakable walls,
 * explored memory, respawn, EP trial runs, drop preview) keeps
 * resolving through [CommandBattleRules.exploreStep] when the
 * player's logic tile changes. On top of that, the player and
 * the symbol enemies have continuous positions in tile units
 * (integer = tile centre), circle-vs-wall collision with wall
 * sliding, analog joystick input, steering-lite symbol movement
 * (wander / chase / boss leash) and distance-based contact with
 * approach-angle preemptive strikes.
 *
 * Core preserved: no recruitment, permanent grafting intact,
 * defeat never loses bodies or parts (unchanged tile rules).
 */
object Phase6Rules {
    /** Tiles per second at full joystick tilt. */
    const val PLAYER_SPEED = 3.5f
    /** Legs/tail dash trait (Phase 5) also speeds free movement. */
    const val DASH_SPEED = 4.4f
    const val RADIUS = 0.30f
    const val CONTACT_DIST = 0.62f
    const val BOSS_CONTACT_DIST = 0.78f
    const val JOYSTICK_DEADZONE = 0.12f
    /** Wing pass-through cooldown, in tiles of distance walked
     *  (Phase 5: 15 steps). */
    const val WING_COOLDOWN_DIST = 15f
    /** Repeat lava damage interval while standing on lava. */
    const val LAVA_REPEAT_SEC = 0.9f

    data class Vec(val x: Float, val y: Float) {
        val len: Float get() = hypot(x, y)
        fun norm(): Vec {
            val l = len
            return if (l < 1e-5f) Vec(0f, 0f) else Vec(x / l, y / l)
        }
        operator fun plus(o: Vec) = Vec(x + o.x, y + o.y)
        operator fun minus(o: Vec) = Vec(x - o.x, y - o.y)
        operator fun times(s: Float) = Vec(x * s, y * s)
        fun dot(o: Vec) = x * o.x + y * o.y
        fun rotate(rad: Float): Vec {
            val c = cos(rad); val s = sin(rad)
            return Vec(x * c - y * s, x * s + y * c)
        }
    }

    // ------------------------------------------------------ positions

    fun playerX(run: DungeonRun): Float =
        if (run.posX == EnemySymbol.UNSET_POS) run.px.toFloat()
        else run.posX

    fun playerY(run: DungeonRun): Float =
        if (run.posY == EnemySymbol.UNSET_POS) run.py.toFloat()
        else run.posY

    fun symbolX(sym: EnemySymbol): Float =
        if (sym.fx == EnemySymbol.UNSET_POS) sym.x.toFloat()
        else sym.fx

    fun symbolY(sym: EnemySymbol): Float =
        if (sym.fy == EnemySymbol.UNSET_POS) sym.y.toFloat()
        else sym.fy

    /** Logic tile of a continuous coordinate (centre = integer). */
    fun tileOf(v: Float): Int = v.roundToInt()

    /** Analog joystick vector from a drag offset in pixels.
     *  Magnitude is clamped to 1 (diagonals are not faster)
     *  and a deadzone keeps resting thumbs still. */
    fun joystick(dxPx: Float, dyPx: Float, radiusPx: Float): Vec {
        if (radiusPx <= 0f) return Vec(0f, 0f)
        var v = Vec(dxPx / radiusPx, dyPx / radiusPx)
        if (v.len > 1f) v = v.norm()
        if (v.len < JOYSTICK_DEADZONE) return Vec(0f, 0f)
        // Rescale so the edge of the deadzone starts near 0.
        val scaled = (v.len - JOYSTICK_DEADZONE) /
            (1f - JOYSTICK_DEADZONE)
        return v.norm() * scaled
    }

    /** Auto-move steering input toward a tile centre. */
    fun autoInput(run: DungeonRun, tx: Int, ty: Int): Vec {
        val d = Vec(tx - playerX(run), ty - playerY(run))
        return if (d.len < 0.08f) Vec(0f, 0f) else d.norm()
    }

    // ------------------------------------------------------ collision

    /** Circle (centre [x],[y], [radius]) vs solid tile squares.
     *  Tile (tx,ty) occupies [tx-0.5,tx+0.5] x [ty-0.5,ty+0.5]. */
    fun collides(solid: (Int, Int) -> Boolean,
        x: Float, y: Float, radius: Float = RADIUS): Boolean {
        val x0 = floor(x - radius - 0.5f).toInt()
        val x1 = ceil(x + radius + 0.5f).toInt()
        val y0 = floor(y - radius - 0.5f).toInt()
        val y1 = ceil(y + radius + 0.5f).toInt()
        for (ty in y0..y1) for (tx in x0..x1) {
            if (!solid(tx, ty)) continue
            val cx = x.coerceIn(tx - 0.5f, tx + 0.5f)
            val cy = y.coerceIn(ty - 0.5f, ty + 0.5f)
            if (hypot(x - cx, y - cy) < radius - 0.0001f) return true
        }
        return false
    }

    /**
     * Axis-separated movement: each axis advances as far as it
     * can (binary search to the contact point), so diagonal
     * input slides along walls instead of sticking.
     */
    fun moveAxis(solid: (Int, Int) -> Boolean,
        x: Float, y: Float, dx: Float, dy: Float,
        radius: Float = RADIUS): Vec {
        fun advance(from: Float, delta: Float,
            blocked: (Float) -> Boolean): Float {
            if (delta == 0f) return from
            if (!blocked(from + delta)) return from + delta
            var lo = 0f; var hi = 1f
            repeat(10) {
                val mid = (lo + hi) / 2f
                if (blocked(from + delta * mid)) hi = mid
                else lo = mid
            }
            return from + delta * lo
        }
        // Substep so a large delta can never tunnel through a
        // one-tile wall.
        var cx = x; var cy = y
        val chunks = maxOf(1,
            ceil(maxOf(abs(dx), abs(dy)) / 0.1f).toInt())
        repeat(chunks) {
            cx = advance(cx, dx / chunks) {
                collides(solid, it, cy, radius)
            }
            cy = advance(cy, dy / chunks) {
                collides(solid, cx, it, radius)
            }
        }
        return Vec(cx, cy)
    }

    private fun bossGuardsStairs(run: DungeonRun): Boolean =
        run.depth % 5 == 0 &&
            run.bossClearedDepth != run.depth &&
            run.symbols.any { it.kind == "BOSS" }

    /** Tiles the player body cannot enter. Breakable walls and
     *  a locked vault are solid until bumped open (tile rules);
     *  stairs are solid while a boss guards them. */
    fun playerSolid(run: DungeonRun): (Int, Int) -> Boolean =
        { x, y ->
            y !in run.grid.indices ||
                x !in 0 until DungeonRules.MAP_W ||
                run.grid[y][x] == '#' ||
                (run.vault?.let {
                    !it.opened && it.x == x && it.y == y
                } == true) ||
                (run.grid[y][x] == '>' && bossGuardsStairs(run))
        }

    /** Tiles symbols cannot enter: walls, stairs (the boss
     *  guards from beside them), locked vault, event NPC. */
    fun symbolSolid(run: DungeonRun): (Int, Int) -> Boolean =
        { x, y ->
            y !in run.grid.indices ||
                x !in 0 until DungeonRules.MAP_W ||
                run.grid[y][x] == '#' || run.grid[y][x] == '>' ||
                (run.vault?.let {
                    !it.opened && it.x == x && it.y == y
                } == true) ||
                (run.event?.let {
                    !it.done && it.x == x && it.y == y
                } == true)
        }

    // ------------------------------------------------------ contact

    /**
     * Preemptive strike by approach angle. The player striking
     * from behind the symbol's facing is a player preemptive;
     * a symbol catching the player from behind (player not
     * moving toward it) is an enemy preemptive. "" otherwise.
     */
    fun preemptive(playerPos: Vec, playerFace: Vec,
        symPos: Vec, symFace: Vec,
        playerMovingToward: Boolean): String {
        val toPlayer = (playerPos - symPos).norm()
        if (playerMovingToward &&
            toPlayer.dot(symFace.norm()) < -0.45f) return "PLAYER"
        val toSym = (symPos - playerPos).norm()
        if (!playerMovingToward &&
            toSym.dot(playerFace.norm()) < -0.45f) return "ENEMY"
        return ""
    }

    /** Symbol speeds (tiles/sec): FOEs are slower so they stay
     *  avoidable; the boss is deliberate; carriers hurry. */
    fun symbolSpeed(kind: String, chase: Boolean): Float =
        when (kind) {
            "FOE" -> if (chase) 1.7f else 0.8f
            "BOSS" -> if (chase) 1.9f else 0.7f
            "CARRIER" -> if (chase) 2.3f else 1.1f
            else -> if (chase) 2.2f else 1.1f
        }

    fun contactDist(kind: String): Float =
        if (kind == "BOSS") BOSS_CONTACT_DIST else CONTACT_DIST

    // ------------------------------------------------------ tick

    private fun say(run: DungeonRun, msg: String): DungeonRun =
        run.copy(message = msg, log = (run.log + msg).takeLast(4))

    private fun normalizeSymbols(run: DungeonRun): DungeonRun =
        run.copy(symbols = run.symbols.map { sym ->
            if (sym.fx != EnemySymbol.UNSET_POS) sym
            else sym.copy(
                fx = sym.x.toFloat(), fy = sym.y.toFloat(),
                faceFx = sym.faceX.toFloat(),
                faceFy = sym.faceY.toFloat())
        })

    /** Snaps the continuous position to the logic tile when it
     *  is unset (old save / fresh floor) or far away (warp trap,
     *  descend, vault step-in). */
    private fun normalizePlayer(run: DungeonRun): DungeonRun {
        val px = playerX(run); val py = playerY(run)
        return if (run.posX == EnemySymbol.UNSET_POS ||
            hypot(px - run.px, py - run.py) > 1.6f)
            run.copy(posX = run.px.toFloat(),
                posY = run.py.toFloat())
        else run
    }

    /**
     * One frame of free movement. [inputX]/[inputY] is the
     * analog joystick (or auto-move steering) vector, magnitude
     * <= 1. Paused by the caller during battle / dialogs; also
     * a no-op while a battle is running. Large [dtSec] values
     * are substepped so collision/contact cannot tunnel.
     */
    fun tick(state: QuestState, inputX: Float, inputY: Float,
        dtSec: Float, rng: Random = Random.Default,
        autoMove: Boolean = false): QuestState {
        if (!state.dungeonRun.active ||
            state.dungeonRun.battle != null) return state
        var dt = dtSec.coerceIn(0f, 0.25f)
        var cur = state
        while (dt > 0f) {
            val step = minOf(dt, 1f / 30f)
            cur = tickOnce(cur, inputX, inputY, step, rng, autoMove)
            dt -= step
            if (!cur.dungeonRun.active ||
                cur.dungeonRun.battle != null) break
        }
        return cur
    }

    private fun tickOnce(stateIn: QuestState,
        inputX: Float, inputY: Float, dt: Float,
        rng: Random, autoMove: Boolean): QuestState {
        val state = OwnMonsterRules.ensure(stateIn)
        var run = normalizeSymbols(normalizePlayer(state.dungeonRun))
        if (!run.active || run.battle != null) return state
        // Convert step-based encounter grace (floor entry, flee,
        // victory) to seconds.
        if (run.encounterGrace > 0) {
            run = run.copy(
                graceTimer = maxOf(run.graceTimer,
                    run.encounterGrace * 0.30f),
                encounterGrace = 0)
        }
        run = run.copy(
            graceTimer = maxOf(0f, run.graceTimer - dt),
            bumpCooldown = maxOf(0f, run.bumpCooldown - dt))
        var cur = state.copy(dungeonRun = run)

        var input = Vec(inputX, inputY)
        if (input.len > 1f) input = input.norm()
        val startPos = Vec(playerX(run), playerY(run))
        val startTile = run.px to run.py

        // ---- player movement
        val onWater = run.terrain.any {
            it.kind == "WATER" && it.x == run.px && it.y == run.py
        } && !Phase4DungeonRules.partyHasElementPart(cur, "水")
        val speed = (if (Phase5Rules.hasDashTrait(cur))
            DASH_SPEED else PLAYER_SPEED) *
            if (onWater) 0.55f else 1f
        val desired = input * (speed * dt)
        val movedPos = moveAxis(playerSolid(run),
            startPos.x, startPos.y, desired.x, desired.y)
        val displacement = (movedPos - startPos).len
        var face = Vec(run.faceFx, run.faceFy)
        if (input.len > 0.15f) face = input.norm()
        run = run.copy(
            posX = movedPos.x, posY = movedPos.y,
            faceFx = face.x, faceFy = face.y,
            faceX = if (abs(face.x) >= abs(face.y))
                sign(face.x).toInt() else 0,
            faceY = if (abs(face.x) >= abs(face.y)) 0
                else sign(face.y).toInt(),
            wingCooldownDist = maxOf(0f,
                run.wingCooldownDist - displacement),
            eggDist = run.eggDist + displacement)
        if (run.faceX == 0 && run.faceY == 0)
            run = run.copy(faceY = 1)
        cur = cur.copy(dungeonRun = run)

        // ---- bump interactions (breakable wall / vault / boss
        // stairs): pushing into the adjacent tile resolves the
        // existing tile rule, throttled so messages don't spam.
        if (input.len > 0.3f && run.bumpCooldown <= 0f &&
            displacement < desired.len * 0.45f) {
            val dx = if (abs(input.x) >= abs(input.y))
                sign(input.x).toInt() else 0
            val dy = if (dx == 0) sign(input.y).toInt() else 0
            val tx = run.px + dx; val ty = run.py + dy
            val bumpable = (dx != 0 || dy != 0) &&
                ty in run.grid.indices &&
                tx in 0 until DungeonRules.MAP_W && (
                    Phase4DungeonRules.code(tx, ty) in
                        run.breakables ||
                    (run.vault?.let {
                        !it.opened && it.x == tx && it.y == ty
                    } == true) ||
                    (run.grid[ty][tx] == '>' &&
                        bossGuardsStairs(run)))
            if (bumpable) {
                var next = CommandBattleRules.exploreStep(
                    cur, dx, dy, rng, continuous = true)
                var nr = normalizeSymbols(next.dungeonRun)
                // Vault opened: the tile rule steps the player
                // in; snap the body to that tile centre.
                if (nr.px != run.px || nr.py != run.py)
                    nr = nr.copy(posX = nr.px.toFloat(),
                        posY = nr.py.toFloat())
                else nr = nr.copy(posX = movedPos.x,
                    posY = movedPos.y, faceFx = face.x,
                    faceFy = face.y)
                nr = nr.copy(bumpCooldown = 0.8f)
                next = next.copy(dungeonRun = nr)
                if (!nr.active || nr.battle != null ||
                    nr.depth != run.depth) return next
                cur = next; run = nr
            }
        }

        // ---- logic-tile entry: existing tile rules resolve
        // (traps, items, stairs, events, terrain, explored,
        // respawn). One axis at a time, like legacy steps.
        var guard = 0
        while ((tileOf(playerX(run)) != run.px ||
                tileOf(playerY(run)) != run.py) && guard++ < 4) {
            val tx = tileOf(playerX(run))
            val ty = tileOf(playerY(run))
            val dx = if (tx != run.px) sign((tx - run.px).toFloat())
                .toInt() else 0
            val dy = if (dx == 0 && ty != run.py)
                sign((ty - run.py).toFloat()).toInt() else 0
            if (dx == 0 && dy == 0) break
            val target = (run.px + dx) to (run.py + dy)
            var next = CommandBattleRules.exploreStep(
                cur, dx, dy, rng, continuous = true)
            var nr = normalizeSymbols(next.dungeonRun)
            val teleported = nr.px != target.first ||
                nr.py != target.second
            nr = if (teleported || !nr.active ||
                nr.battle != null || nr.depth != run.depth)
                nr.copy(posX = nr.px.toFloat(),
                    posY = nr.py.toFloat())
            else nr.copy(
                posX = playerX(run), posY = playerY(run),
                faceFx = face.x, faceFy = face.y,
                faceX = run.faceX, faceY = run.faceY,
                eggDist = run.eggDist,
                wingCooldownDist = run.wingCooldownDist,
                graceTimer = run.graceTimer,
                bumpCooldown = run.bumpCooldown,
                wingPassId = run.wingPassId)
            next = next.copy(dungeonRun = nr)
            cur = next; run = nr
            if (!run.active || run.battle != null ||
                teleported) return cur
        }
        // Keep the logic tile in sync with the body.
        if (run.px != tileOf(playerX(run)) ||
            run.py != tileOf(playerY(run))) {
            val tx = tileOf(playerX(run))
            val ty = tileOf(playerY(run))
            run = if (Phase4DungeonRules.walkable(run, tx, ty))
                run.copy(px = tx, py = ty)
            else run.copy(posX = run.px.toFloat(),
                posY = run.py.toFloat())
            cur = cur.copy(dungeonRun = run)
        }

        // ---- egg hatching by distance walked
        if (run.eggDist >= 1f) {
            var eggDist = run.eggDist
            var next = cur
            while (eggDist >= 1f) {
                eggDist -= 1f
                if (next.eggs <= 0) continue
                val progress = next.eggStepProgress + 1
                next = if (progress >=
                        Phase2Rules.EGG_HATCH_STEPS) {
                    val hatched = OwnMonsterRules.hatchEgg(
                        next.copy(eggStepProgress = 0), rng)
                    hatched.copy(dungeonRun = say(
                        hatched.dungeonRun,
                        "歩いているうちに卵が孵化した！"))
                } else next.copy(eggStepProgress = progress)
            }
            run = next.dungeonRun.copy(eggDist = eggDist)
            cur = next.copy(dungeonRun = run)
        }

        // ---- repeat lava damage while standing on it (entry
        // damage already resolved by the tile rule).
        val onLava = run.terrain.any {
            it.kind == "LAVA" && it.x == run.px && it.y == run.py
        } && !Phase4DungeonRules.partyHasElementPart(cur, "火")
        if (onLava) {
            val timer = run.hazardTimer - dt
            if (timer <= 0f && (run.px to run.py) == startTile) {
                val hp = run.partyHp.mapValues { (_, v) ->
                    if (v > 0) (v - Phase4DungeonRules.LAVA_DAMAGE)
                        .coerceAtLeast(0) else v
                }
                val leaderId = OwnMonsterRules.party(cur)
                    .firstOrNull()?.id
                run = say(run.copy(
                    partyHp = hp,
                    hp = leaderId?.let { hp[it] } ?: run.hp,
                    followers = run.followers.map { f ->
                        hp[f.monster.id]?.let { f.copy(hp = it) }
                            ?: f
                    },
                    hazardTimer = LAVA_REPEAT_SEC),
                    "溶岩だ！ HP-" +
                        Phase4DungeonRules.LAVA_DAMAGE)
                cur = cur.copy(dungeonRun = run)
                if (hp.values.all { it <= 0 }) {
                    if (run.trialActive)
                        return Phase5Rules.finishTrial(
                            cur, "敗北", rng)
                    val loss = Phase4DungeonRules
                        .applyDefeatLoss(cur, rng)
                    return loss.state.copy(dungeonRun = say(
                        loss.state.dungeonRun.copy(active = false),
                        "溶岩に力尽きた… 街に戻った" +
                            Phase4DungeonRules.lossNote(
                                loss.goldLost, loss.itemsLost)))
                }
            } else {
                run = run.copy(hazardTimer =
                    if ((run.px to run.py) != startTile)
                        LAVA_REPEAT_SEC else timer)
                cur = cur.copy(dungeonRun = run)
            }
        } else if (run.hazardTimer != 0f) {
            run = run.copy(hazardTimer = 0f)
            cur = cur.copy(dungeonRun = run)
        }

        // ---- contact from the player's own movement
        contact(cur, input, autoMove, rng)?.let { return it }
        cur = clearWingPass(cur)
        run = cur.dungeonRun

        // ---- symbol steering
        val playerPos = Vec(playerX(run), playerY(run))
        val stairs = stairsCell(run)
        val solid = symbolSolid(run)
        var symbols = run.symbols
        for (sym in run.symbols) {
            val spos = Vec(symbolX(sym), symbolY(sym))
            val toPlayer = playerPos - spos
            val dist = toPlayer.len
            val sees = run.graceTimer <= 0f &&
                Phase4DungeonRules.symbolSeesPlayer(
                    run, sym.copy(x = tileOf(spos.x),
                        y = tileOf(spos.y))) &&
                dist <= Phase4DungeonRules.SIGHT + 1f
            var desiredDir = Vec(0f, 0f)
            var speed = symbolSpeed(sym.kind, false)
            var wanderX = sym.wanderX; var wanderY = sym.wanderY
            var wanderTimer = sym.wanderTimer - dt
            val bossLeash = sym.kind == "BOSS" && stairs != null &&
                (dist > 3.5f ||
                    hypot(spos.x - stairs.first,
                        spos.y - stairs.second) > 2.6f)
            when {
                bossLeash && stairs != null -> {
                    desiredDir = (Vec(stairs.first.toFloat(),
                        stairs.second.toFloat()) - spos).norm()
                    speed = symbolSpeed(sym.kind, true)
                }
                sees -> {
                    desiredDir = toPlayer.norm()
                    speed = symbolSpeed(sym.kind, true)
                }
                else -> {
                    if (wanderTimer <= 0f) {
                        if (rng.nextInt(100) < 35) {
                            wanderX = 0f; wanderY = 0f
                            wanderTimer = 0.8f +
                                rng.nextFloat() * 0.8f
                        } else {
                            val a = rng.nextFloat() *
                                (Math.PI * 2).toFloat()
                            wanderX = cos(a); wanderY = sin(a)
                            wanderTimer = 1.2f +
                                rng.nextFloat() * 1.4f
                        }
                    }
                    desiredDir = Vec(wanderX, wanderY)
                }
            }
            // Soft separation so symbols don't stack.
            var steer = desiredDir
            for (other in symbols) {
                if (other.id == sym.id) continue
                val opos = Vec(symbolX(other), symbolY(other))
                val away = spos - opos
                if (away.len in 0.001f..0.55f)
                    steer += away.norm() * 0.8f
            }
            if (steer.len > 1f) steer = steer.norm()
            val stepVec = steer * (speed * dt)
            var best = moveAxis(solid, spos.x, spos.y,
                stepVec.x, stepVec.y)
            var bestDisp = (best - spos).len
            if (stepVec.len > 0.001f &&
                bestDisp < stepVec.len * 0.6f) {
                // Steering-lite: try rotated headings around
                // the obstacle (corners, door frames).
                for (angle in listOf(0.6f, -0.6f, 1.2f, -1.2f)) {
                    val alt = stepVec.rotate(angle)
                    val cand = moveAxis(solid, spos.x, spos.y,
                        alt.x, alt.y)
                    val disp = (cand - spos).len
                    if (disp > bestDisp) {
                        best = cand; bestDisp = disp
                    }
                }
                if (bestDisp < stepVec.len * 0.2f)
                    wanderTimer = 0f // repick heading next frame
            }
            val actual = best - spos
            val prevFace = Vec(sym.faceFx, sym.faceFy).let {
                if (it.len < 0.1f)
                    Vec(sym.faceX.toFloat(),
                        sym.faceY.toFloat()).norm()
                else it.norm()
            }
            // Facing turns at a limited rate, so approaching a
            // symbol from behind still earns the preemptive
            // strike before it can turn around.
            val faceVec = if (actual.len > 0.001f)
                rotateTowards(prevFace, actual.norm(),
                    (if (sees) 2.8f else 2.0f) * dt)
            else prevFace
            val updated = sym.copy(
                fx = best.x, fy = best.y,
                x = tileOf(best.x), y = tileOf(best.y),
                faceFx = faceVec.x, faceFy = faceVec.y,
                faceX = if (abs(faceVec.x) >= abs(faceVec.y))
                    sign(faceVec.x).toInt() else 0,
                faceY = if (abs(faceVec.x) >= abs(faceVec.y)) 0
                    else sign(faceVec.y).toInt(),
                wanderX = wanderX, wanderY = wanderY,
                wanderTimer = wanderTimer)
            symbols = symbols.map {
                if (it.id == sym.id) updated else it
            }
        }
        run = run.copy(symbols = symbols)
        cur = cur.copy(dungeonRun = run)

        // ---- contact from symbol movement
        contact(cur, input, autoMove, rng)?.let { return it }
        return clearWingPass(cur)
    }

    private fun stairsCell(run: DungeonRun): Pair<Int, Int>? {
        for (y in run.grid.indices)
            for (x in 0 until DungeonRules.MAP_W)
                if (run.grid[y][x] == '>') return x to y
        return null
    }

    private fun clearWingPass(state: QuestState): QuestState {
        val run = state.dungeonRun
        if (run.wingPassId.isEmpty()) return state
        val sym = run.symbols.firstOrNull { it.id == run.wingPassId }
        val separated = sym == null ||
            hypot(playerX(run) - symbolX(sym),
                playerY(run) - symbolY(sym)) > 1.0f
        return if (separated)
            state.copy(dungeonRun = run.copy(wingPassId = ""))
        else state
    }

    /**
     * Distance contact check. Returns the battle (or wing
     * pass-through) state when contact resolves, null to keep
     * exploring. Wing trait: manual movement passes through a
     * non-boss symbol (cooldown by distance, suppression until
     * separation) — never during auto-move, matching Phase 5.
     */
    private fun contact(state: QuestState, input: Vec,
        autoMove: Boolean, rng: Random): QuestState? {
        val run = state.dungeonRun
        if (!run.active || run.battle != null) return null
        val playerPos = Vec(playerX(run), playerY(run))
        val playerFace = Vec(run.faceFx, run.faceFy)
        for (sym in run.symbols) {
            val spos = Vec(symbolX(sym), symbolY(sym))
            val dist = (spos - playerPos).len
            if (dist >= contactDist(sym.kind)) continue
            if (run.wingPassId == sym.id) continue
            val toSym = (spos - playerPos).norm()
            val movingToward = input.len > 0.15f &&
                input.norm().dot(toSym) > 0.35f
            if (run.graceTimer > 0f && !movingToward) continue
            if (!autoMove && sym.kind != "BOSS" &&
                movingToward && run.wingCooldownDist <= 0f &&
                Phase5Rules.hasWingTrait(state)) {
                val passed = run.copy(
                    wingCooldownDist = WING_COOLDOWN_DIST,
                    wingPassId = sym.id)
                return state.copy(dungeonRun =
                    say(passed, "翼ですり抜けた！"))
            }
            val pre = preemptive(playerPos, playerFace, spos,
                Vec(sym.faceFx, sym.faceFy), movingToward)
            val staged = state.copy(dungeonRun = run.copy(
                symbols = run.symbols.map {
                    if (it.id == sym.id) it.copy(
                        x = tileOf(spos.x), y = tileOf(spos.y))
                    else it
                }))
            val stagedSym = staged.dungeonRun.symbols
                .first { it.id == sym.id }
            return CommandBattleRules.startSymbolBattle(
                staged, stagedSym, pre, rng)
        }
        return null
    }

    /** Rotates [from] toward [to] by at most [maxRad]. */
    fun rotateTowards(from: Vec, to: Vec, maxRad: Float): Vec {
        val a0 = atan2(from.y, from.x)
        val a1 = atan2(to.y, to.x)
        var diff = a1 - a0
        while (diff > Math.PI) diff -= (Math.PI * 2).toFloat()
        while (diff < -Math.PI) diff += (Math.PI * 2).toFloat()
        val step = diff.coerceIn(-maxRad, maxRad)
        val a = a0 + step
        return Vec(cos(a), sin(a))
    }

    /** Heading angle helper for tests / UI facing. */
    fun headingDeg(v: Vec): Float =
        Math.toDegrees(atan2(v.y.toDouble(), v.x.toDouble()))
            .toFloat()
}
