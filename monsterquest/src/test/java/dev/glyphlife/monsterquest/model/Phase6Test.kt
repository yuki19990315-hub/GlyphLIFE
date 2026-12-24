package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/** Phase 6: free (continuous) dungeon movement. */
class Phase6Test {

    private fun openGrid(walls: Set<Pair<Int, Int>> = emptySet()):
        List<String> =
        (0 until DungeonRules.MAP_H).map { y ->
            (0 until DungeonRules.MAP_W).map { x ->
                when {
                    x == 0 || y == 0 ||
                        x == DungeonRules.MAP_W - 1 ||
                        y == DungeonRules.MAP_H - 1 -> '#'
                    (x to y) in walls -> '#'
                    x == 17 && y == 23 -> '>'
                    else -> '.'
                }
            }.joinToString("")
        }

    private fun foe(id: String, boss: Boolean = false) =
        WildMonster(
            id = id, species = "トラ", element = "火",
            maxHp = 30, attack = 3, bodyType = "BEAST",
            designSeed = "forge-v1", isBoss = boss)

    private fun symbol(id: String, x: Int, y: Int,
        kind: String = "NORMAL",
        faceX: Int = 0, faceY: Int = 1) = EnemySymbol(
        id = id, foe = foe(id, kind == "BOSS"), x = x, y = y,
        faceX = faceX, faceY = faceY, kind = kind)

    private fun stateWith(run: DungeonRun,
        base: QuestState = QuestState()): QuestState {
        val ready = OwnMonsterRules.ensure(base)
        val hp = OwnMonsterRules.party(ready).associate {
            it.id to OwnMonsterRules.stats(it).maxHp
        }
        return ready.copy(dungeonRun = run.copy(
            active = true, partyHp = hp,
            hp = hp.values.firstOrNull() ?: DungeonRules.MAX_HP))
    }

    private fun runAt(px: Int = 5, py: Int = 5,
        symbols: List<EnemySymbol> = emptyList(),
        grid: List<String> = openGrid(),
        depth: Int = 3) = DungeonRun(
        active = true, area = "cave", depth = depth,
        grid = grid, px = px, py = py,
        symbols = symbols, symbolCap = symbols.size)

    private fun tickSeconds(state: QuestState,
        ix: Float, iy: Float, seconds: Float,
        rng: Random = Random(7)): QuestState {
        var cur = state
        var left = seconds
        while (left > 0f) {
            val dt = minOf(left, 1f / 60f)
            cur = Phase6Rules.tick(cur, ix, iy, dt, rng)
            left -= dt
            if (cur.dungeonRun.battle != null ||
                !cur.dungeonRun.active) break
        }
        return cur
    }

    // ------------------------------------------------ pure movement

    @Test
    fun joystickDeadzoneClampAndAnalog() {
        assertEquals(0f,
            Phase6Rules.joystick(3f, 0f, 100f).len, 0.001f)
        val full = Phase6Rules.joystick(200f, 200f, 100f)
        assertEquals(1f, full.len, 0.001f)
        val half = Phase6Rules.joystick(56f, 0f, 100f)
        assertTrue(half.len in 0.4f..0.6f)
        assertTrue(half.x > 0f && abs(half.y) < 0.001f)
    }

    @Test
    fun diagonalSpeedIsNormalized() {
        val state = stateWith(runAt())
        val straight = tickSeconds(state, 1f, 0f, 0.5f)
        val diagonal = tickSeconds(state,
            0.7071f, 0.7071f, 0.5f)
        val dStraight = hypot(
            Phase6Rules.playerX(straight.dungeonRun) - 5f,
            Phase6Rules.playerY(straight.dungeonRun) - 5f)
        val dDiagonal = hypot(
            Phase6Rules.playerX(diagonal.dungeonRun) - 5f,
            Phase6Rules.playerY(diagonal.dungeonRun) - 5f)
        assertEquals(Phase6Rules.PLAYER_SPEED * 0.5f,
            dStraight, 0.05f)
        assertEquals(dStraight, dDiagonal, 0.05f)
    }

    @Test
    fun wallBlocksAndSlides() {
        // Vertical wall column at x=7.
        val walls = (1..23).map { 7 to it }.toSet()
        val solid: (Int, Int) -> Boolean = { x, y ->
            x == 0 || y == 0 || x == 18 || y == 24 ||
                (x to y) in walls
        }
        val into = Phase6Rules.moveAxis(solid, 6f, 5f, 2f, 0f)
        assertTrue(into.x < 6.5f)
        assertFalse(Phase6Rules.collides(solid, into.x, into.y))
        // Diagonal into the wall slides along it.
        val slide = Phase6Rules.moveAxis(solid,
            6.2f, 5f, 0.5f, 0.5f)
        assertTrue(slide.y > 5.4f)
        assertTrue(slide.x < 6.5f)
    }

    @Test
    fun playerCannotEnterWallTileInTick() {
        val walls = (1..23).map { 7 to it }.toSet()
        val state = stateWith(runAt(grid = openGrid(walls)))
        val after = tickSeconds(state, 1f, 0f, 2f)
        assertTrue(Phase6Rules.playerX(after.dungeonRun) < 6.5f)
        assertEquals(6, after.dungeonRun.px)
    }

    @Test
    fun unsetPositionSpawnsAtTileCentre() {
        val run = runAt(px = 9, py = 11)
        assertEquals(9f, Phase6Rules.playerX(run), 0.001f)
        assertEquals(11f, Phase6Rules.playerY(run), 0.001f)
        val sym = symbol("s", 3, 4)
        assertEquals(3f, Phase6Rules.symbolX(sym), 0.001f)
        // A fresh exploration run starts centred, old-save style.
        val started = CommandBattleRules.startExploration(
            QuestState(), Random(11))
        val sr = started.dungeonRun
        val ticked = Phase6Rules.tick(started, 0f, 0f,
            1f / 60f, Random(1))
        assertEquals(sr.px.toFloat(),
            Phase6Rules.playerX(ticked.dungeonRun), 0.001f)
        assertEquals(sr.py.toFloat(),
            Phase6Rules.playerY(ticked.dungeonRun), 0.001f)
    }

    // ------------------------------------------------ contact angle

    @Test
    fun preemptiveByApproachAngle() {
        val sym = Phase6Rules.Vec(5f, 5f)
        val symFaceDown = Phase6Rules.Vec(0f, 1f)
        // Player above the symbol (behind its downward facing),
        // moving toward it: player preemptive.
        assertEquals("PLAYER", Phase6Rules.preemptive(
            Phase6Rules.Vec(5f, 4.4f), Phase6Rules.Vec(0f, 1f),
            sym, symFaceDown, playerMovingToward = true))
        // Head-on: no preemptive.
        assertEquals("", Phase6Rules.preemptive(
            Phase6Rules.Vec(5f, 5.6f), Phase6Rules.Vec(0f, -1f),
            sym, symFaceDown, playerMovingToward = true))
        // Symbol behind the player's facing, player not moving
        // toward it: enemy preemptive.
        assertEquals("ENEMY", Phase6Rules.preemptive(
            Phase6Rules.Vec(5f, 5f), Phase6Rules.Vec(0f, -1f),
            Phase6Rules.Vec(5f, 5.6f), Phase6Rules.Vec(0f, -1f),
            playerMovingToward = false))
        // Side approach: neutral.
        assertEquals("", Phase6Rules.preemptive(
            Phase6Rules.Vec(4.4f, 5f), Phase6Rules.Vec(1f, 0f),
            sym, symFaceDown, playerMovingToward = true))
    }

    @Test
    fun contactStartsBattleWithPreemptiveFromBehind() {
        // Symbol faces down; player approaches from above.
        val state = stateWith(runAt(px = 5, py = 3,
            symbols = listOf(symbol("s1", 5, 5))))
        val after = tickSeconds(state, 0f, 1f, 1f)
        assertNotNull(after.dungeonRun.battle)
        assertEquals("PLAYER",
            after.dungeonRun.battle!!.preemptive)
        assertEquals("s1", after.dungeonRun.battle!!.symbolId)
    }

    @Test
    fun symbolChasesAndCatchesIdlePlayer() {
        val state = stateWith(runAt(px = 5, py = 5,
            symbols = listOf(symbol("s1", 5, 8,
                faceX = 0, faceY = -1))))
        val after = tickSeconds(state, 0f, 0f, 3f)
        assertNotNull(after.dungeonRun.battle)
    }

    @Test
    fun foeIsSlowerThanNormalSymbol() {
        assertTrue(Phase6Rules.symbolSpeed("FOE", true) <
            Phase6Rules.symbolSpeed("NORMAL", true))
        assertTrue(Phase6Rules.symbolSpeed("FOE", false) <
            Phase6Rules.symbolSpeed("NORMAL", false))
    }

    @Test
    fun graceSuppressesSymbolContact() {
        val run = runAt(symbols = listOf(symbol("s1", 5, 6)))
            .copy(encounterGrace = 5)
        val state = stateWith(run)
        // Idle during grace: no battle even when it wanders in.
        val after = tickSeconds(state, 0f, 0f, 0.5f)
        assertNull(after.dungeonRun.battle)
    }

    // ------------------------------------------------ traits / tiles

    @Test
    fun wingPassesThroughSymbolWithCooldown() {
        // Give the leader a wing part.
        val ready = OwnMonsterRules.ensure(QuestState())
        val body = OwnMonsterRules.party(ready).first()
        val wing = PartCatalogue.all.first {
            it.id in Phase5Rules.WING_PARTS
        }
        val grafted = body.copy(
            slots = body.slots + (wing.slot to wing.id))
        val base = ready.copy(ownBodies = ready.ownBodies.map {
            if (it.id == body.id) grafted else it
        })
        assertTrue(Phase5Rules.hasWingTrait(base))
        val state = stateWith(runAt(px = 5, py = 3,
            symbols = listOf(symbol("s1", 5, 5))), base)
        val after = tickSeconds(state, 0f, 1f, 1.2f)
        assertNull(after.dungeonRun.battle)
        assertTrue(Phase6Rules.playerY(after.dungeonRun) > 5.5f)
        assertTrue(after.dungeonRun.wingCooldownDist > 0f)
    }

    @Test
    fun bossGuardsStairsTile() {
        // Boss floor: stairs at (17,23) in the open grid.
        val run = runAt(px = 16, py = 23, depth = 5,
            symbols = listOf(symbol("boss", 15, 20,
                kind = "BOSS")))
        val state = stateWith(run)
        val after = tickSeconds(state, 1f, 0f, 1f)
        assertEquals(5, after.dungeonRun.depth)
        assertTrue(Phase6Rules.playerX(after.dungeonRun) < 16.5f)
    }

    @Test
    fun tileEntryPicksUpItemAndExplores() {
        val run = runAt().copy(
            items = listOf(FloorItem("POTION", 7, 5)))
        val state = stateWith(run)
        val after = tickSeconds(state, 1f, 0f, 1f)
        assertTrue("POTION" in after.bagItems)
        assertTrue(after.dungeonRun.explored.isNotEmpty())
    }

    @Test
    fun eggProgressByDistanceWalked() {
        val state = stateWith(runAt(), QuestState(eggs = 1))
        // ~1.75 tiles in 0.5s: exactly one hatch step credited.
        val after = tickSeconds(state, 1f, 0f, 0.5f)
        assertEquals(1, after.eggStepProgress)
        // Wiggling across a tile boundary does not farm steps.
        var cur = stateWith(runAt().copy(
            posX = 5.49f, posY = 5f), QuestState(eggs = 1))
        repeat(20) { i ->
            cur = Phase6Rules.tick(cur,
                if (i % 2 == 0) 1f else -1f, 0f,
                1f / 60f, Random(i))
        }
        // 20 boundary crossings walked ~1.17 tiles in total:
        // one distance step, not twenty tile-entry steps.
        assertEquals(1, cur.eggStepProgress)
    }

    @Test
    fun lavaRepeatDamageWhileStanding() {
        val run = runAt().copy(
            terrain = listOf(TerrainTile("LAVA", 5, 5)))
        val state = stateWith(run)
        val hpBefore = state.dungeonRun.partyHp.values.sum()
        val after = tickSeconds(state, 0f, 0f, 2f)
        assertTrue(after.dungeonRun.partyHp.values.sum() <
            hpBefore)
    }

    @Test
    fun breakableWallBumpOpensWithPart() {
        val walls = setOf(7 to 5)
        val ready = OwnMonsterRules.ensure(QuestState())
        val body = OwnMonsterRules.party(ready).first()
        val claw = PartCatalogue.all.first {
            it.id in Phase4DungeonRules.BREAK_PART_IDS
        }
        val base = ready.copy(ownBodies = ready.ownBodies.map {
            if (it.id == body.id)
                it.copy(slots = it.slots + (claw.slot to claw.id))
            else it
        })
        val run = runAt(px = 6, py = 5,
            grid = openGrid(walls)).copy(
            breakables = setOf(Phase4DungeonRules.code(7, 5)))
        val state = stateWith(run, base)
        val after = tickSeconds(state, 1f, 0f, 1.5f)
        assertTrue(after.dungeonRun.breakables.isEmpty())
        assertTrue(Phase6Rules.playerX(after.dungeonRun) > 6.5f)
    }

    @Test
    fun autoInputSteersToTileCentre() {
        val run = runAt().copy(posX = 5.4f, posY = 5.3f)
        val input = Phase6Rules.autoInput(run, 6, 5)
        assertTrue(input.x > 0f)
        assertEquals(1f, input.len, 0.001f)
        val centred = runAt()
        assertEquals(0f,
            Phase6Rules.autoInput(centred, 5, 5).len, 0.001f)
    }

    @Test
    fun tickPausesDuringBattle() {
        val state = stateWith(runAt(px = 5, py = 3,
            symbols = listOf(symbol("s1", 5, 5))))
        val battle = tickSeconds(state, 0f, 1f, 1f)
        assertNotNull(battle.dungeonRun.battle)
        val posBefore = Phase6Rules.playerY(battle.dungeonRun)
        val after = Phase6Rules.tick(battle, 0f, 1f, 0.1f,
            Random(3))
        assertEquals(posBefore,
            Phase6Rules.playerY(after.dungeonRun), 0.001f)
    }
}
