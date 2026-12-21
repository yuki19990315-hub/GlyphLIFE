package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Phase 4b dungeon exploration overhaul. */
class Phase4DungeonTest {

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

    private fun foe(id: String, species: String = "トラ",
        hp: Int = 40, atk: Int = 3, rare: Boolean = false,
        boss: Boolean = false) = WildMonster(
        id = id, species = species,
        element = SpeciesCatalog.all
            .firstOrNull { it.name == species }?.element ?: "火",
        maxHp = hp, attack = atk, bodyType = "BEAST",
        designSeed = "forge-v1", rare = rare, isBoss = boss)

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
        walls: Set<Pair<Int, Int>> = emptySet(),
        depth: Int = 3, area: String = "cave") = DungeonRun(
        active = true, area = area, depth = depth,
        grid = openGrid(walls), px = px, py = py,
        symbols = symbols, symbolCap = symbols.size)

    private fun winBattle(stateIn: QuestState): QuestState {
        var state = stateIn
        var guard = 0
        while (state.dungeonRun.battle != null && guard++ < 30) {
            val battle = state.dungeonRun.battle!!
            val actor = CommandBattleRules.awaitingActor(battle)
                ?: break
            val target = battle.enemyActors.first { it.alive }
            state = CommandBattleRules.chooseCommand(
                state, actor.id,
                BattleCommand("ATTACK", target.id), Random(900 + guard))
        }
        return state
    }

    // ------------------------------------------------ symbols

    @Test
    fun symbolCountsScaleAndCap() {
        assertEquals(4, Phase4DungeonRules.symbolCount(1))
        assertEquals(5, Phase4DungeonRules.symbolCount(3))
        assertEquals(6, Phase4DungeonRules.symbolCount(6))
        assertEquals(7, Phase4DungeonRules.symbolCount(9))
        assertEquals(7, Phase4DungeonRules.symbolCount(30))
        assertEquals(12, Phase4DungeonRules.RESPAWN_STEPS)
    }

    @Test
    fun decoratePlacesSymbolsCarrierAndExplored() {
        val state = CommandBattleRules.startExploration(
            QuestState(), Random(42))
        val run = state.dungeonRun
        assertTrue(run.active)
        assertEquals(
            Phase4DungeonRules.symbolCount(1) +
                if (run.floorKind == "house") 2 else 0,
            run.symbols.size)
        assertEquals(1, run.symbols.count { it.kind == "CARRIER" })
        assertTrue(run.symbols.all {
            kotlin.math.abs(it.x - run.px) +
                kotlin.math.abs(it.y - run.py) >= 6
        })
        assertTrue(Phase4DungeonRules.code(run.px, run.py)
            in run.explored)
        // Carrier species always has a donor part.
        val carrier = run.symbols.first { it.kind == "CARRIER" }
        assertTrue(PartCatalogue.dropsFor(carrier.foe.species)
            .isNotEmpty())
    }

    @Test
    fun symbolChasesInSightAndGracePreventsContact() {
        val sym = EnemySymbol("s1", foe("f1"), 8, 5,
            faceX = -1, faceY = 0)
        val run = runAt(symbols = listOf(sym))
        val moved = Phase4DungeonRules.moveSymbols(run, Random(1))
        val after = moved.run.symbols.first()
        assertTrue("chase closes distance",
            kotlin.math.abs(after.x - 5) +
                kotlin.math.abs(after.y - 5) < 3)
        assertNull(moved.contact)

        // Adjacent symbol during grace never contacts.
        val adjacent = EnemySymbol("s2", foe("f2"), 6, 5,
            faceX = -1, faceY = 0)
        val graceRun = runAt(symbols = listOf(adjacent))
            .copy(encounterGrace = 3)
        repeat(10) { seed ->
            val r = Phase4DungeonRules.moveSymbols(
                graceRun, Random(seed.toLong()))
            assertNull(r.contact)
            assertFalse(r.run.symbols.first().let {
                it.x == 5 && it.y == 5
            })
        }
    }

    @Test
    fun enemyContactFromBehindIsPreemptive() {
        val sym = EnemySymbol("s1", foe("f1"), 4, 5,
            faceX = 1, faceY = 0)
        val run = runAt(symbols = listOf(sym))
            .copy(faceX = 1, faceY = 0)
        val result = Phase4DungeonRules.moveSymbols(run, Random(2))
        assertNotNull(result.contact)
        assertTrue(result.fromBehind)

        // From the front: contact but no preemptive.
        val front = EnemySymbol("s2", foe("f2"), 6, 5,
            faceX = -1, faceY = 0)
        val run2 = runAt(symbols = listOf(front))
            .copy(faceX = 1, faceY = 0)
        val result2 = Phase4DungeonRules.moveSymbols(run2, Random(3))
        assertNotNull(result2.contact)
        assertFalse(result2.fromBehind)
    }

    @Test
    fun playerContactFromBehindIsPreemptive() {
        // Symbol faces east; player west of it steps east onto it.
        val sym = EnemySymbol("s1", foe("f1"), 6, 5,
            faceX = 1, faceY = 0)
        val state = stateWith(runAt(symbols = listOf(sym)))
        val next = CommandBattleRules.exploreStep(
            state, 1, 0, Random(4))
        assertNotNull(next.dungeonRun.battle)
        assertEquals("PLAYER", next.dungeonRun.battle!!.preemptive)
        assertEquals("s1", next.dungeonRun.battle!!.symbolId)

        // Symbol faces the player: neutral contact.
        val facing = EnemySymbol("s2", foe("f2"), 6, 5,
            faceX = -1, faceY = 0)
        val state2 = stateWith(runAt(symbols = listOf(facing)))
        val next2 = CommandBattleRules.exploreStep(
            state2, 1, 0, Random(5))
        assertEquals("", next2.dungeonRun.battle!!.preemptive)
    }

    @Test
    fun preemptiveSideSkipsRoundOne() {
        // Player preemptive: enemy cannot act in round 1.
        var state = stateWith(runAt())
        state = CommandBattleRules.startBattle(
            state, listOf(foe("strong", hp = 500, atk = 50)),
            boss = false, rng = Random(6), preemptive = "PLAYER")
        val battle = state.dungeonRun.battle!!
        val actor = CommandBattleRules.awaitingActor(battle)!!
        val hpBefore = battle.ownActors.first().hp
        state = CommandBattleRules.chooseCommand(
            state, actor.id,
            BattleCommand("ATTACK", battle.enemyActors.first().id),
            Random(7))
        val after = state.dungeonRun.battle!!
        assertEquals(2, after.round)
        assertEquals(hpBefore, after.ownActors.first().hp)
        assertTrue(after.enemyActors.first().hp < 500)

        // Enemy preemptive: own command is skipped in round 1.
        var state2 = stateWith(runAt())
        state2 = CommandBattleRules.startBattle(
            state2, listOf(foe("strong2", hp = 500, atk = 50)),
            boss = false, rng = Random(8), preemptive = "ENEMY")
        // Force a plain attack intent for determinism.
        state2 = state2.copy(dungeonRun = state2.dungeonRun.copy(
            battle = state2.dungeonRun.battle!!.copy(
                actors = state2.dungeonRun.battle!!.actors.map {
                    if (it.side == "ENEMY")
                        it.copy(intentKind = "ATTACK") else it
                })))
        val battle2 = state2.dungeonRun.battle!!
        val actor2 = CommandBattleRules.awaitingActor(battle2)!!
        state2 = CommandBattleRules.chooseCommand(
            state2, actor2.id,
            BattleCommand("ATTACK", battle2.enemyActors.first().id),
            Random(9))
        val after2 = state2.dungeonRun.battle!!
        assertEquals(500, after2.enemyActors.first().hp)
        assertTrue(after2.ownActors.first().hp <
            after2.ownActors.first().maxHp)
    }

    @Test
    fun noRandomEncountersWithoutSymbols() {
        var state = stateWith(runAt().copy(symbolCap = 0))
        repeat(15) { i ->
            state = CommandBattleRules.exploreStep(
                state, if (i % 2 == 0) 1 else -1, 0, Random(100 + i))
            assertNull(state.dungeonRun.battle)
        }
        assertEquals(0, CommandBattleRules.ENCOUNTER_PERCENT)
    }

    @Test
    fun respawnBelowCapFarFromPlayer() {
        val sym = EnemySymbol("s1", foe("f1"), 15, 20)
        val run = runAt(symbols = listOf(sym)).copy(
            symbolCap = 4, stepsSinceSpawn = 11)
        val state = stateWith(run)
        val after = Phase4DungeonRules.maybeRespawn(
            state, run, Random(11))
        assertEquals(2, after.symbols.size)
        val spawned = after.symbols.last()
        assertTrue(kotlin.math.abs(spawned.x - run.px) +
            kotlin.math.abs(spawned.y - run.py) >= 8)
        assertEquals(0, after.stepsSinceSpawn)

        // At cap: nothing spawns.
        val full = run.copy(symbolCap = 1, stepsSinceSpawn = 99)
        assertEquals(1, Phase4DungeonRules.maybeRespawn(
            state, full, Random(12)).symbols.size)
    }

    @Test
    fun foeAppearsAndGuaranteesAffixedPart() {
        var foeSeen = 0
        for (seed in 0 until 60) {
            val base = DungeonRules.genFloorForTest(
                3, Random(seed.toLong()), "cave", 50)
            val decorated = Phase4DungeonRules.decorate(
                QuestState(), base, base.enemies, Random(seed + 500L))
            if (decorated.symbols.any { it.kind == "FOE" }) foeSeen++
        }
        assertTrue("FOE on some floors: $foeSeen/60", foeSeen in 5..40)

        // Victory over a FOE guarantees an affixed part.
        var state = stateWith(runAt())
        state = CommandBattleRules.startBattle(
            state, listOf(foe("foe1", hp = 5, atk = 1)),
            boss = false, rng = Random(13),
            symbolId = "sym-foe", symbolKind = "FOE")
        state = winBattle(state)
        assertNull(state.dungeonRun.battle)
        assertTrue(state.heldPartInstances.any {
            it.affixId.isNotBlank()
        })
    }

    @Test
    fun carrierGuaranteesPartAndKeyDrop() {
        var state = stateWith(runAt())
        state = CommandBattleRules.startBattle(
            state, listOf(foe("carrier1", hp = 5, atk = 1)),
            boss = false, rng = Random(14),
            symbolId = "sym-c", symbolKind = "CARRIER",
            keyDrop = true)
        state = winBattle(state)
        assertTrue(state.heldParts.isNotEmpty())
        assertTrue(DungeonRules.VAULT_KEY_KIND in state.bagItems)
        assertTrue(DungeonRules.VAULT_KEY_KIND in
            state.dungeonRun.diveItems)
    }

    @Test
    fun bossSymbolGuardsStairs() {
        val boss = foe("boss1", species = "ゴーレムキング",
            hp = 300, atk = 10, boss = true)
        val base = DungeonRules.genFloorForTest(
            5, Random(21), "cave", 50)
        val decorated = Phase4DungeonRules.decorate(
            QuestState(), base, base.enemies, Random(22))
        assertEquals(1, decorated.symbols.count { it.kind == "BOSS" })
        assertEquals(2, decorated.symbols.count {
            it.kind == "NORMAL"
        })

        // Stepping onto the stairs is blocked while boss stands.
        val stairs = (0 until DungeonRules.MAP_H).firstNotNullOf { y ->
            (0 until DungeonRules.MAP_W).firstOrNull { x ->
                decorated.grid[y][x] == '>'
            }?.let { it to y }
        }
        val beside = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
            .map { (dx, dy) -> stairs.first + dx to stairs.second + dy }
            .first { (x, y) -> decorated.grid[y][x] == '.' &&
                decorated.symbols.none { it.x == x && it.y == y } }
        val run = decorated.copy(
            px = beside.first, py = beside.second,
            symbols = decorated.symbols.filter {
                !(it.x == stairs.first && it.y == stairs.second)
            })
        val state = stateWith(run)
        val next = CommandBattleRules.exploreStep(
            state, stairs.first - beside.first,
            stairs.second - beside.second, Random(23))
        assertEquals(5, next.dungeonRun.depth)
        assertNull(next.dungeonRun.battle)
        assertTrue(next.dungeonRun.message.contains("ボス"))
    }

    // ------------------------------------------------ visibility / path

    @Test
    fun visibilityWallsBlockAndDarkIsTight() {
        val walls = (1..23).map { 8 to it }.toSet()
        val run = runAt(walls = walls)
        val visible = Phase4DungeonRules.visibleCells(run)
        assertTrue(Phase4DungeonRules.code(5, 5) in visible)
        assertFalse(Phase4DungeonRules.code(12, 5) in visible)

        val dark = runAt(depth = 10)
        val darkVisible = Phase4DungeonRules.visibleCells(dark)
        assertTrue(darkVisible.all {
            maxOf(kotlin.math.abs(
                Phase4DungeonRules.codeX(it) - 5),
                kotlin.math.abs(Phase4DungeonRules.codeY(it) - 5)) <= 3
        })
        val torch = dark.copy(torchTurns = 10)
        assertTrue(Phase4DungeonRules.visibleCells(torch).size >
            darkVisible.size)
    }

    @Test
    fun pathfindingAvoidsWallsTerrainAndSymbols() {
        val walls = (1..20).map { 8 to it }.toSet()
        val run = Phase4DungeonRules.updateExplored(
            runAt(walls = walls))
        val path = Phase4DungeonRules.findPath(run, 12, 5)
        assertTrue(path.isNotEmpty())
        assertEquals(12 to 5, path.last())
        assertTrue(path.none { it in walls })
        // Adjacent steps only.
        var prev = 5 to 5
        for (step in path) {
            assertEquals(1, kotlin.math.abs(step.first - prev.first) +
                kotlin.math.abs(step.second - prev.second))
            prev = step
        }

        // Terrain avoided when a dry route exists.
        val lava = (1..10).map { TerrainTile("LAVA", 7, it) }
        val run2 = Phase4DungeonRules.updateExplored(
            runAt().copy(terrain = lava))
        val path2 = Phase4DungeonRules.findPath(run2, 10, 5)
        assertTrue(path2.none { (x, y) ->
            lava.any { it.x == x && it.y == y }
        })

        // Unreachable / wall target: empty.
        assertTrue(Phase4DungeonRules.findPath(run, 8, 5).isEmpty())
    }

    @Test
    fun autoStopReasons() {
        val before = Phase4DungeonRules.updateExplored(runAt())
        // Symbol in sight.
        val sym = EnemySymbol("s1", foe("f1"), 8, 5)
        assertEquals("敵が見えた", Phase4DungeonRules.autoStopReason(
            before, before.copy(symbols = listOf(sym))))
        // Item adjacency.
        assertEquals("アイテム", Phase4DungeonRules.autoStopReason(
            before, before.copy(items = listOf(
                FloorItem("POTION", 6, 5)))))
        // Trap discovered.
        assertEquals("ワナ発見", Phase4DungeonRules.autoStopReason(
            before, before.copy(discoveredTraps = setOf(
                Phase4DungeonRules.code(6, 5)))))
        // Battle.
        val battleRun = before.copy(battle = CommandBattle(
            actors = emptyList()))
        assertEquals("敵と接触", Phase4DungeonRules.autoStopReason(
            before, battleRun))
        // Quiet open floor: keep walking (room cell, no branch).
        assertNull(Phase4DungeonRules.autoStopReason(before, before))
    }

    // ------------------------------------------------ gimmicks

    @Test
    fun vaultNeedsKeyAndPaysOut() {
        val run = runAt().copy(vault = VaultState(6, 5))
        // No key: blocked.
        val noKey = CommandBattleRules.exploreStep(
            stateWith(run), 1, 0, Random(31))
        assertEquals(5, noKey.dungeonRun.px)
        assertFalse(noKey.dungeonRun.vault!!.opened)

        // With key: opens, gold + affixed part, key consumed.
        val base = QuestState(
            bagItems = listOf(DungeonRules.VAULT_KEY_KIND),
            tapRun = TapRun(gold = 100))
        val opened = CommandBattleRules.exploreStep(
            stateWith(run, base), 1, 0, Random(32))
        assertTrue(opened.dungeonRun.vault!!.opened)
        assertEquals(6, opened.dungeonRun.px)
        assertTrue(opened.tapRun.gold > 100)
        assertTrue(opened.heldPartInstances.any {
            it.affixId.isNotBlank()
        })
        assertFalse(DungeonRules.VAULT_KEY_KIND in opened.bagItems)
        assertTrue(opened.dungeonRun.diveGold > 0)
    }

    @Test
    fun vaultKeySourceIsFloorOrCarrier() {
        var vaults = 0
        for (seed in 0 until 80) {
            val base = DungeonRules.genFloorForTest(
                4, Random(seed.toLong()), "forest", 50)
            val decorated = Phase4DungeonRules.decorate(
                QuestState(), base, base.enemies, Random(seed + 900L))
            if (decorated.vault != null) {
                vaults++
                val keyOnFloor = decorated.items.any {
                    it.kind == DungeonRules.VAULT_KEY_KIND
                }
                val keyCarrier = decorated.symbols.any {
                    it.keyCarrier
                }
                assertTrue("key source seed=$seed",
                    keyOnFloor || keyCarrier)
            }
        }
        assertTrue("vaults appear: $vaults/80", vaults > 10)
    }

    @Test
    fun breakableWallNeedsPartyPart() {
        val walls = setOf(6 to 5)
        val run = runAt(walls = walls).copy(
            breakables = setOf(Phase4DungeonRules.code(6, 5)))
        // No break part: blocked with a hint.
        val blocked = CommandBattleRules.exploreStep(
            stateWith(run), 1, 0, Random(41))
        assertEquals(5, blocked.dungeonRun.px)
        assertEquals('#', blocked.dungeonRun.grid[5][6])

        // Tiger claw grafted on the party body: opens.
        val body = OwnMonsterRules.starter().copy(
            slots = mapOf(BodySlot.RIGHT_ARM to "tiger_claw"))
        val base = QuestState(ownBodies = listOf(body),
            ownPartyIds = listOf(body.id))
        val opened = CommandBattleRules.exploreStep(
            stateWith(run, base), 1, 0, Random(42))
        assertEquals('.', opened.dungeonRun.grid[5][6])
        assertTrue(opened.dungeonRun.breakables.isEmpty())
    }

    @Test
    fun lavaDamagesUnlessFirePartAndWaterSlows() {
        val lavaRun = runAt().copy(
            terrain = listOf(TerrainTile("LAVA", 6, 5)))
        val hurt = CommandBattleRules.exploreStep(
            stateWith(lavaRun), 1, 0, Random(51))
        val maxHp = OwnMonsterRules.stats(
            hurt.ownBodies.first()).maxHp
        assertEquals(maxHp - Phase4DungeonRules.LAVA_DAMAGE,
            hurt.dungeonRun.partyHp.values.first())

        val fireBody = OwnMonsterRules.starter().copy(
            slots = mapOf(BodySlot.BACK to "flame_mantle"))
        val fireBase = QuestState(ownBodies = listOf(fireBody),
            ownPartyIds = listOf(fireBody.id))
        val safe = CommandBattleRules.exploreStep(
            stateWith(lavaRun, fireBase), 1, 0, Random(52))
        assertEquals(OwnMonsterRules.stats(fireBody).maxHp,
            safe.dungeonRun.partyHp.values.first())

        // Water without a water part: symbol moves twice and
        // makes contact from 2 tiles away.
        val sym = EnemySymbol("s1", foe("f1"), 8, 5,
            faceX = -1, faceY = 0)
        val waterRun = runAt(symbols = listOf(sym)).copy(
            terrain = listOf(TerrainTile("WATER", 6, 5)))
        val slowed = CommandBattleRules.exploreStep(
            stateWith(waterRun), 1, 0, Random(53))
        assertNotNull(slowed.dungeonRun.battle)

        // With a water part: one symbol move, no contact yet.
        val waterBody = OwnMonsterRules.starter().copy(
            slots = mapOf(BodySlot.TAIL to "shark_tail"))
        val waterBase = QuestState(ownBodies = listOf(waterBody),
            ownPartyIds = listOf(waterBody.id))
        val fine = CommandBattleRules.exploreStep(
            stateWith(waterRun, waterBase), 1, 0, Random(54))
        assertNull(fine.dungeonRun.battle)
    }

    @Test
    fun terrainNeverBlocksRequiredRoute() {
        for (area in listOf("volcano", "ocean", "forest", "cave")) {
            for (seed in 0 until 40) {
                val base = DungeonRules.genFloorForTest(
                    6, Random(seed * 7L + area.length), area, 50)
                val decorated = Phase4DungeonRules.decorate(
                    QuestState(), base, base.enemies,
                    Random(seed + 3000L))
                val targets = mutableListOf<Pair<Int, Int>>()
                for (y in decorated.grid.indices)
                    for (x in 0 until DungeonRules.MAP_W)
                        if (decorated.grid[y][x] == '>')
                            targets += x to y
                decorated.items.forEach { targets += it.x to it.y }
                decorated.vault?.let { targets += it.x to it.y }
                assertTrue("$area seed=$seed terrain blocks route",
                    Phase4DungeonRules.reachableAvoiding(
                        decorated, decorated.terrain, targets))
                // Stairs reachable on the raw grid too.
                assertTrue(Phase4DungeonRules.reachableAvoiding(
                    decorated, emptyList(), targets))
            }
        }
    }

    // ------------------------------------------------ stakes / return

    @Test
    fun defeatLossHalvesDiveGoldAndItemsOnly() {
        val base = QuestState(
            bagItems = listOf("POTION", "APPLE", "POWER", "TORCH",
                "WARP"),
            storageItems = listOf("POTION"),
            heldParts = mapOf("tiger_claw" to 2),
            eggs = 3,
            tapRun = TapRun(gold = 1000))
        val run = runAt().copy(
            diveGold = 201,
            diveItems = listOf("APPLE", "POWER", "TORCH", "WARP"))
        val state = stateWith(run, base)
        val loss = Phase4DungeonRules.applyDefeatLoss(
            state, Random(61))
        assertEquals(100, loss.goldLost)
        assertEquals(900, loss.state.tapRun.gold)
        assertEquals(2, loss.itemsLost.size)
        assertEquals(3, loss.state.bagItems.size)
        assertTrue("POTION" in loss.state.bagItems)
        // Never lost: bodies, parts, warehouse, eggs.
        assertEquals(state.ownBodies, loss.state.ownBodies)
        assertEquals(mapOf("tiger_claw" to 2),
            loss.state.heldParts)
        assertEquals(listOf("POTION"), loss.state.storageItems)
        assertEquals(3, loss.state.eggs)
        assertEquals(0, loss.state.dungeonRun.diveGold)
    }

    @Test
    fun battleDefeatAppliesDiveLoss() {
        val base = QuestState(
            bagItems = listOf("APPLE", "POWER"),
            tapRun = TapRun(gold = 500))
        var state = stateWith(runAt().copy(
            diveGold = 200, diveItems = listOf("APPLE", "POWER")),
            base)
        val body = state.ownBodies.first()
        state = state.copy(dungeonRun = state.dungeonRun.copy(
            partyHp = mapOf(body.id to 1), hp = 1))
        state = CommandBattleRules.startBattle(
            state, listOf(foe("killer", hp = 500, atk = 500)),
            boss = false, rng = Random(62))
        val battle = state.dungeonRun.battle!!
        val actor = CommandBattleRules.awaitingActor(battle)!!
        state = CommandBattleRules.chooseCommand(
            state, actor.id,
            BattleCommand("ATTACK", battle.enemyActors.first().id),
            Random(63))
        assertFalse(state.dungeonRun.active)
        assertEquals(400, state.tapRun.gold)
        assertEquals(1, state.bagItems.size)
        assertTrue(state.dungeonRun.message.contains("失った"))
    }

    @Test
    fun returnFeatherWorksAnywhereAndKeepsEverything() {
        // Exploration use.
        val base = QuestState(
            bagItems = listOf(DungeonRules.RETURN_KIND, "APPLE"),
            tapRun = TapRun(gold = 777))
        val state = stateWith(runAt().copy(
            diveGold = 300, diveItems = listOf("APPLE")), base)
        val returned = CommandBattleRules.useExplorationItem(
            state, DungeonRules.RETURN_KIND, Random(71))
        assertFalse(returned.dungeonRun.active)
        assertEquals(777, returned.tapRun.gold)
        assertEquals(listOf("APPLE"), returned.bagItems)

        // Battle use, even against a boss.
        var bossState = stateWith(runAt(depth = 5), base)
        bossState = CommandBattleRules.startBossBattle(
            bossState, Random(72))
        val battle = bossState.dungeonRun.battle!!
        val actor = CommandBattleRules.awaitingActor(battle)!!
        bossState = CommandBattleRules.chooseCommand(
            bossState, actor.id,
            BattleCommand("ITEM",
                itemKind = DungeonRules.RETURN_KIND), Random(73))
        assertNull(bossState.dungeonRun.battle)
        assertFalse(bossState.dungeonRun.active)
        assertEquals(777, bossState.tapRun.gold)
    }

    @Test
    fun newItemKindsPersistAndShopRules() {
        val named = emptySet<String>()
        assertTrue(DungeonRules.isPersistableItem(
            DungeonRules.RETURN_KIND, named))
        assertTrue(DungeonRules.isPersistableItem(
            DungeonRules.VAULT_KEY_KIND, named))
        assertEquals("帰還の羽",
            DungeonRules.itemLabel(DungeonRules.RETURN_KIND))
        assertEquals("宝物庫の鍵",
            DungeonRules.itemLabel(DungeonRules.VAULT_KEY_KIND))
        assertTrue(DungeonRules.itemPrice(
            DungeonRules.RETURN_KIND) > 0)
        assertEquals(0, DungeonRules.itemPrice(
            DungeonRules.VAULT_KEY_KIND))
        // Old saves: defaults for every new run field.
        val fresh = DungeonRun()
        assertTrue(fresh.symbols.isEmpty())
        assertEquals(0, fresh.diveGold)
        assertNull(fresh.vault)
    }

    // ------------------------------------------------ floor shapes

    @Test
    fun floorShapeMixByArea() {
        fun ratio(area: String, depth: Int, shape: String): Double {
            var hit = 0; var total = 0
            for (seed in 0 until 200) {
                val run = DungeonRules.genFloorForTest(
                    depth, Random(seed * 13L + 7), area, 50)
                if (run.floorKind != "normal") continue
                total++
                if (run.floorShape == shape) hit++
            }
            return if (total == 0) 0.0 else hit.toDouble() / total
        }
        assertTrue("cave WFC-heavy",
            ratio("cave", 3, "wfc") > 0.5)
        assertTrue("ocean WFC mix",
            ratio("ocean", 3, "wfc") in 0.2..0.65)
        assertTrue("forest open rooms",
            ratio("forest", 3, "open") > 0.4)
        assertEquals(0.0, ratio("forest", 3, "wfc"), 0.001)
        assertEquals(0.0, ratio("volcano", 3, "wfc"), 0.001)
        // Boss floors are templated rooms in every area.
        for (area in listOf("cave", "forest", "ocean", "volcano")) {
            for (seed in 0 until 20) {
                val run = DungeonRules.genFloorForTest(
                    5, Random(seed.toLong()), area, 50)
                assertEquals("rooms", run.floorShape)
                assertFalse(run.wfc)
            }
        }
    }

    @Test
    fun giveUpAppliesSameStakesAsDefeat() {
        val base = QuestState(
            bagItems = listOf("APPLE", "POWER"),
            tapRun = TapRun(gold = 400))
        val state = stateWith(runAt().copy(
            diveGold = 100, diveItems = listOf("APPLE", "POWER")),
            base)
        val next = CommandBattleRules.giveUpExploration(
            state, Random(81))
        assertFalse(next.dungeonRun.active)
        assertEquals(350, next.tapRun.gold)
        assertEquals(1, next.bagItems.size)
    }
}
