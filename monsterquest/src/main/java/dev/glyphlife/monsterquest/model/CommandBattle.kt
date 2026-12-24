package dev.glyphlife.monsterquest.model

import kotlin.random.Random

/**
 * Command-RPG battles and exploration glue for redesign Phase 1.
 *
 * Ordinary enemies are always coherent species drawn from the
 * existing area pools. They are never assembled from random
 * parts. The single exception is a boss: its large form wears
 * 2–4 randomly rolled catalogue parts, can use their skills,
 * and drops one of those worn parts when defeated.
 */
data class BattleActor(
    val id: String,
    /** Own-body id for party actors; null for enemies. */
    val bodyId: String? = null,
    val name: String,
    val species: String,
    val element: String,
    val hp: Int,
    val maxHp: Int,
    val attack: Int,
    val speed: Int,
    /** "OWN" or "ENEMY". */
    val side: String,
    val slotIndex: Int = 0,
    val isBoss: Boolean = false,
    val rare: Boolean = false,
    val sleep: Int = 0,
    val poisonTurns: Int = 0,
    val attackBonus: Int = 0,
    /** Boss-only: catalogue part ids visibly worn by the boss. */
    val wornPartIds: List<String> = emptyList(),
    /** Part breaking (idea 3): parts that can be targeted.
     *  Ordinary enemies expose their donor part; bosses expose
     *  the parts they wear. */
    val breakablePartIds: List<String> = emptyList(),
    val partDamage: Map<String, Int> = emptyMap(),
    val brokenPartIds: Set<String> = emptySet(),
    /** Phase 4 AP (own actors; enemies do not spend AP). */
    val ap: Int = 0,
    /** Phase 4 telegraphed enemy intent for this round. */
    val intentKind: String = "",
    val intentLabel: String = "",
    val intentPower: Double = 1.0,
    /** Worn part the boss is charging its big move through. */
    val chargedPartId: String = "",
    val defending: Boolean = false,
    /** Round through which はぎとる defenseless applies. */
    val defenselessUntilRound: Int = 0,
    /** はぎとる stacks per breakable part id (enemies). */
    val stripStacks: Map<String, Int> = emptyMap(),
    /** Reaction status: percent modifiers + remaining rounds. */
    val attackPercent: Int = 0,
    val attackPercentTurns: Int = 0,
    val speedPercent: Int = 0,
    val speedPercentTurns: Int = 0,
    val vulnerablePercent: Int = 0,
    val vulnerableTurns: Int = 0,
    val dotPercent: Int = 0,
    val dotTurns: Int = 0,
    val healBlockPercent: Int = 0,
    val healBlockTurns: Int = 0
) {
    val intent: EnemyIntent?
        get() = IntentKind.entries
            .firstOrNull { it.name == intentKind }?.let { kind ->
                EnemyIntent(kind, intentLabel,
                    if (kind == IntentKind.BIG_MOVE ||
                        kind == IntentKind.CHARGE) "全体"
                    else if (kind == IntentKind.DEFEND ||
                        kind == IntentKind.HEAL) "自分"
                    else "単体", intentPower)
            }
    val effectiveSpeed: Int
        get() = (speed * (100 + speedPercent) / 100)
            .coerceAtLeast(1)
    val alive: Boolean get() = hp > 0
    val wornParts: List<PartDef>
        get() = wornPartIds.mapNotNull(PartCatalogue::byId)
    val breakableParts: List<PartDef>
        get() = breakablePartIds.mapNotNull(PartCatalogue::byId)
    val brokenParts: List<PartDef>
        get() = brokenPartIds.mapNotNull(PartCatalogue::byId)
    fun partThreshold(partId: String): Int =
        if (isBoss) (maxHp * 0.20).toInt().coerceAtLeast(1)
        else (maxHp * 0.35).toInt().coerceAtLeast(1)
}

data class BattleCommand(
    /** ATTACK / SKILL / SYNERGY / ITEM / FLEE / STRIP. */
    val kind: String,
    val targetId: String = "",
    val partId: String = "",
    val itemKind: String = "",
    val synergyId: String = "",
    /** Part breaking: aim this attack at an enemy part. */
    val breakPartId: String = ""
)

data class CommandBattle(
    val actors: List<BattleActor>,
    val commands: Map<String, BattleCommand> = emptyMap(),
    val round: Int = 1,
    val boss: Boolean = false,
    val log: List<String> = emptyList(),
    /** Phase 2: place-lord battle (idea 6). */
    val lord: Boolean = false,
    /** Phase 2: enemy-source counter key for this battle. */
    val sourceKey: String = "",
    /** Phase 3 map battle kind: "" / CLAIM / DEFENSE / RARE.
     *  Map battles start from the town map (tappable lord /
     *  rare markers) and return to town when they end. */
    val mapKind: String = "",
    val territoryCellId: String = "",
    /** WiFi base hash to register on a claim victory. */
    val wifiBaseHash: String = "",
    val rareSpawnId: String = "",
    /** Ally stat bonus percent (own-territory battles). */
    val allyBonusPercent: Int = 0,
    /** Parts broken while a boss charged / unleashed its big
     *  move; decides cancellation (Phase 4 telegraph). */
    val chargeBrokenPartIds: Set<String> = emptySet(),
    /** Weakness chain count reached last round (display). */
    val lastChainCount: Int = 0,
    /** Phase 4b preemptive strike: "" / "PLAYER" / "ENEMY".
     *  The ambushed side skips round 1. */
    val preemptive: String = "",
    /** Phase 4b symbol this battle came from (removed on
     *  victory, kept on flee). */
    val symbolId: String = "",
    val symbolKind: String = "",
    /** Victory drops the vault key (carrier symbol). */
    val keyDrop: Boolean = false
) {
    val ownActors: List<BattleActor>
        get() = actors.filter { it.side == "OWN" }
    val enemyActors: List<BattleActor>
        get() = actors.filter { it.side == "ENEMY" }
    fun actor(id: String): BattleActor? =
        actors.firstOrNull { it.id == id }
}

object CommandBattleRules {
    /** Phase 4b: random encounters are gone — visible symbols
     *  are the encounter system. Kept at 0 for compatibility. */
    const val ENCOUNTER_PERCENT = 0
    const val FLEE_PERCENT = 65

    // ---------------------------------------------------------- party/run sync

    private fun fullPartyHp(state: QuestState): Map<String, Int> =
        OwnMonsterRules.party(state).associate {
            it.id to OwnMonsterRules.stats(it).maxHp
        }

    private fun partyHp(state: QuestState): Map<String, Int> {
        val ready = OwnMonsterRules.ensure(state)
        return OwnMonsterRules.party(ready).associate { body ->
            val maxHp = OwnMonsterRules.stats(body).maxHp
            body.id to (ready.dungeonRun.partyHp[body.id] ?: maxHp)
                .coerceIn(0, maxHp)
        }
    }

    private fun ownFollowers(
        state: QuestState, run: DungeonRun,
        hp: Map<String, Int> = partyHp(state)
    ): List<DungeonFollower> {
        val party = OwnMonsterRules.party(state)
        val old = run.followers.associateBy { it.monster.id }
        return party.drop(1).map { body ->
            val prev = old[body.id]
            DungeonFollower(
                OwnMonsterRules.wildFor(body),
                hp[body.id] ?: OwnMonsterRules.stats(body).maxHp,
                prev?.x ?: run.px,
                prev?.y ?: run.py
            )
        }
    }

    private fun syncParty(
        state: QuestState, run: DungeonRun,
        hp: Map<String, Int> = partyHp(state)
    ): DungeonRun {
        val party = OwnMonsterRules.party(state)
        return run.copy(
            hp = party.firstOrNull()?.let { hp[it.id] } ?: run.hp,
            partyHp = hp,
            followers = ownFollowers(state, run, hp)
        )
    }

    private fun say(run: DungeonRun, msg: String): DungeonRun =
        run.copy(message = msg, log = (run.log + msg).takeLast(4))

    // ---------------------------------------------------------- exploration

    /**
     * Starts a redesign run: own party of up to three, walking
     * exploration, random encounters, no elemental fields.
     * Legacy floor generation (rooms/WFC/events/items/traps) is
     * reused; legacy grid enemies are not shown or fought.
     */
    fun startExploration(
        state: QuestState, rng: Random = Random.Default,
        area: String = "cave", trial: Boolean = false
    ): QuestState {
        val ready = OwnMonsterRules.ensure(state)
        // After retiring the last body, an egg must hatch first.
        if (OwnMonsterRules.party(ready).isEmpty()) return ready
        val legacy = DungeonRules.start(ready, rng, area)
        val hp = fullPartyHp(ready)
        val decorated = Phase4DungeonRules.decorate(
            ready, legacy.dungeonRun.copy(
                diveGold = 0, diveItems = emptyList()),
            legacy.dungeonRun.enemies, rng)
        val epMax = if (trial) Phase5Rules.trialEpMax(ready)
            else 0
        val run = syncParty(ready, decorated.copy(
            enemies = emptyList(),
            fields = emptyList(),
            floorKind = normalizeFloorKind(legacy.dungeonRun.floorKind),
            battle = null,
            encounterGrace = 3,
            bossClearedDepth = 0,
            attackBonus = 0,
            trialActive = trial,
            trialEp = epMax,
            trialEpMax = epMax,
            trialDefeats = 0,
            trialBossDefeats = 0,
            trialDeepest = 1,
            sightBonus = Phase5Rules.sightBonus(ready),
            wingCooldown = 0
        ), hp)
        val entryNote = Phase4DungeonRules.floorNotes(run) +
            if (trial) " 試練ラン開始！ EP" + epMax +
                "（戦闘1回=1EP、ボス3EP、FOE/主2EP）" +
                " EPが尽きるか倒れたら終了、集めたものは持ち帰れる"
            else ""
        val cleanRun = run.copy(
            message = normalizeMessage(run.message) + entryNote,
            log = run.log.map(::normalizeMessage)
                .let { if (entryNote.isEmpty()) it
                    else it + (normalizeMessage(run.message) +
                        entryNote) })
        return legacy.copy(
            ownBodies = ready.ownBodies,
            ownPartyIds = ready.ownPartyIds,
            heldParts = ready.heldParts,
            eggs = ready.eggs,
            dexSeen = ready.dexSeen,
            dungeonRun = cleanRun
        )
    }

    private fun normalizeFloorKind(kind: String): String =
        if (kind == "spring" || kind == "poison") "normal" else kind

    private fun normalizeMessage(msg: String): String = msg
        .replace(" 溶岩が煮えたぎっている…", "")
        .replace("。溶岩が煮えたぎっている…", "")
        .replace(" 泉のフロアだ！", "")
        .replace("。泉のフロアだ！", "")
        .replace(" 毒沼フロアだ！", "")
        .replace("。毒沼フロアだ！", "")

    /**
     * One exploration step (Phase 4b symbol encounters).
     * Stepping onto a symbol starts its battle — from directly
     * behind it is a player preemptive strike. Otherwise legacy
     * floor logic resolves movement/stairs/traps/items/events,
     * then symbols move (chase in sight, wander otherwise) and
     * a symbol stepping onto the player starts a battle, an
     * enemy preemptive strike when it catches the player from
     * behind. No random encounters.
     */
    fun exploreStep(
        state: QuestState, dx: Int, dy: Int,
        rng: Random = Random.Default,
        /** Phase 6: called by the continuous-movement tick on
         *  logic-tile entry. Symbol contact / wing pass-through
         *  are distance-based there, and symbols move
         *  continuously, so both are skipped here. */
        continuous: Boolean = false
    ): QuestState {
        val before = OwnMonsterRules.ensure(state)
        val runBefore = before.dungeonRun
        if (!runBefore.active || runBefore.battle != null) return before
        if ((dx == 0 && dy == 0) || (dx != 0 && dy != 0)) return before
        val tx = runBefore.px + dx; val ty = runBefore.py + dy
        val faced = runBefore.copy(faceX = dx, faceY = dy)

        // Contact: player steps onto a symbol. (Continuous
        // movement resolves contact by distance instead.)
        val symbol = if (continuous) null
            else runBefore.symbols.firstOrNull {
                it.x == tx && it.y == ty
            }
        if (symbol != null) {
            // Phase 5 wing trait: pass through the symbol to
            // the tile beyond (never through a boss, never when
            // the far side is blocked — then it is a normal
            // contact battle, so there is no soft-lock).
            val bx = tx + dx; val by = ty + dy
            if (symbol.kind != "BOSS" &&
                runBefore.wingCooldown <= 0 &&
                Phase5Rules.hasWingTrait(before) &&
                Phase4DungeonRules.walkable(runBefore, bx, by) &&
                runBefore.grid[by][bx] != '>' &&
                runBefore.symbols.none { it.x == bx && it.y == by } &&
                runBefore.vault?.let {
                    !it.opened && it.x == bx && it.y == by
                } != true &&
                runBefore.event?.let {
                    !it.done && it.x == bx && it.y == by
                } != true) {
                val flown = faced.copy(px = bx, py = by,
                    // Brief grace so the passed symbol does not
                    // immediately step onto the player.
                    encounterGrace = maxOf(
                        runBefore.encounterGrace, 2),
                    wingCooldown =
                        Phase5Rules.WING_COOLDOWN_STEPS)
                var next = before.copy(dungeonRun = say(flown,
                    "翼ですり抜けた！"))
                next = afterPlayerTurn(before, next, rng,
                    moved = true, depthChanged = false,
                    continuous = continuous)
                return next
            }
            val behind = runBefore.px == symbol.x - symbol.faceX &&
                runBefore.py == symbol.y - symbol.faceY
            val staged = before.copy(dungeonRun = faced)
            return startSymbolBattle(staged, symbol,
                if (behind) "PLAYER" else "", rng)
        }

        // Breakable wall: claw/hammer-class part grafted on a
        // party body opens it (never a required route).
        if (Phase4DungeonRules.code(tx, ty) in runBefore.breakables &&
            runBefore.grid[ty][tx] == '#') {
            if (!Phase4DungeonRules.partyHasBreakPart(before)) {
                return before.copy(dungeonRun = say(faced,
                    "ひび割れた壁だ。爪やハンマーのパーツがあれば壊せそう…"))
            }
            val grid = runBefore.grid.mapIndexed { y, row ->
                if (y != ty) row else row.replaceRange(tx, tx + 1, ".")
            }
            val opened = faced.copy(
                grid = grid,
                breakables = runBefore.breakables -
                    Phase4DungeonRules.code(tx, ty))
            var next = before.copy(dungeonRun = say(opened,
                "壁を壊した！ 近道が開けた"))
            next = afterPlayerTurn(before, next, rng,
                moved = false, depthChanged = false,
                continuous = continuous)
            return next
        }

        // Locked vault: key opens it for good loot; without the
        // key the tile blocks. Opening then steps onto the tile
        // through the normal flow below.
        var vaultGold = 0
        var preState = before
        val vault = runBefore.vault
        if (vault != null && !vault.opened &&
            vault.x == tx && vault.y == ty) {
            if (DungeonRules.VAULT_KEY_KIND !in before.bagItems) {
                return before.copy(dungeonRun = say(faced,
                    "鍵付き宝物庫だ。宝物庫の鍵が要る"))
            }
            vaultGold = 120 + runBefore.depth * 25
            val partPool = PartCatalogue.all.filter { it.rarity >= 2 }
                .ifEmpty { PartCatalogue.all }
            val part = partPool[rng.nextInt(partPool.size)]
            val instance = PartInstance(
                id = "part-" + java.util.UUID.randomUUID(),
                partId = part.id,
                affixId = AffixCatalogue.roll(part.rarity, rng,
                    bonusPercent = 40).ifBlank {
                    AffixCatalogue.all[
                        rng.nextInt(AffixCatalogue.all.size)].id
                },
                source = "宝物庫（B" + runBefore.depth + "F）")
            val held = before.heldParts.toMutableMap()
            held[part.id] = (held[part.id] ?: 0) + 1
            val bag = before.bagItems.toMutableList()
                .apply { remove(DungeonRules.VAULT_KEY_KIND) }
            val lootItem = if (rng.nextBoolean()) "POWER"
                else DungeonRules.RETURN_KIND
            if (bag.size < DungeonRules.BAG_CAP) bag += lootItem
            preState = before.copy(
                bagItems = bag,
                heldParts = held,
                heldPartInstances = before.heldPartInstances + instance,
                heldPartSources = before.heldPartSources +
                    (part.id to instance.source),
                tapRun = before.tapRun.copy(gold =
                    (before.tapRun.gold + vaultGold)
                        .coerceAtMost(999999)),
                dungeonRun = faced.copy(
                    vault = vault.copy(opened = true)))
            preState = preState.copy(dungeonRun = say(
                preState.dungeonRun,
                "宝物庫を開けた！ +" + vaultGold + "G パーツ「" +
                    instance.displayName + "」"))
        }

        // Boss symbol guards the stairs.
        if (ty in runBefore.grid.indices &&
            tx in 0 until DungeonRules.MAP_W &&
            runBefore.grid[ty][tx] == '>' &&
            runBefore.depth % 5 == 0 &&
            runBefore.bossClearedDepth != runBefore.depth &&
            runBefore.symbols.any { it.kind == "BOSS" }) {
            return before.copy(dungeonRun = say(faced,
                "ボスが階段を守っている！ 倒さないと降りられない"))
        }

        val hpBefore = partyHp(before)
        val legacyRun = syncParty(preState, preState.dungeonRun.copy(
            enemies = emptyList(), fields = emptyList()
        ), hpBefore)
        var next = DungeonRules.step(
            preState.copy(dungeonRun = legacyRun), dx, dy, rng)

        // Rescue no longer recruits a wild monster. If the legacy
        // event would have added one, convert that outcome to an
        // egg; item/gold rescue rewards pass through unchanged.
        val rescueDone = runBefore.event?.kind == "RESCUE" &&
            runBefore.event?.done == false &&
            next.dungeonRun.event?.done == true
        if (rescueDone && next.captures.size > before.captures.size) {
            next = next.copy(
                eggs = (next.eggs + 1).coerceAtMost(999),
                dungeonRun = say(next.dungeonRun,
                    "お礼に素体の卵をもらった！"))
        }
        next = next.copy(
            captures = before.captures,
            partyIds = before.partyIds,
            dexOwned = before.dexOwned,
            dexRare = before.dexRare,
            ownBodies = before.ownBodies,
            ownPartyIds = before.ownPartyIds,
            heldParts = preState.heldParts,
            heldPartInstances = preState.heldPartInstances,
            hallOfFameBodies = before.hallOfFameBodies,
            heldPartSources = preState.heldPartSources,
            sourceBattleCounts = before.sourceBattleCounts,
            enemySourceHash = before.enemySourceHash,
            enemySourceKind = before.enemySourceKind,
            enemySourceSinceDay = before.enemySourceSinceDay,
            enemySourceRandom = before.enemySourceRandom,
            huntQuests = before.huntQuests,
            questSeq = before.questSeq,
            eggStepProgress = before.eggStepProgress
        )

        // Eggs picked up from the floor go to the egg count,
        // never into the bag.
        val eggCount = next.bagItems.count { it == DungeonRules.EGG_KIND }
        if (eggCount > 0) {
            next = next.copy(
                bagItems = next.bagItems.filter {
                    it != DungeonRules.EGG_KIND
                },
                eggs = (next.eggs + eggCount).coerceAtMost(999)
            )
        }

        // Dive ledger: gold and bag items gained this step.
        val goldDelta = next.tapRun.gold - before.tapRun.gold
        val bagBefore = before.bagItems.groupingBy { it }.eachCount()
        val gainedItems = mutableListOf<String>()
        val seenCounts = mutableMapOf<String, Int>()
        for (kind in next.bagItems) {
            val n = (seenCounts[kind] ?: 0) + 1
            seenCounts[kind] = n
            if (n > (bagBefore[kind] ?: 0) &&
                kind != DungeonRules.EGG_KIND) gainedItems += kind
        }
        // Vault loot was already in preState's bag/gold.
        val diveGold = runBefore.diveGold +
            maxOf(0, goldDelta)
        val diveItems = (runBefore.diveItems + gainedItems)
            .let { items ->
                if (vaultGold > 0) items.toMutableList()
                    .apply { remove(DungeonRules.VAULT_KEY_KIND) }
                else items
            }

        val party = OwnMonsterRules.party(next)
        val hp = party.associate { body ->
            val maxHp = OwnMonsterRules.stats(body).maxHp
            val fromRun = if (body.id == party.firstOrNull()?.id)
                next.dungeonRun.hp
            else next.dungeonRun.followers
                .firstOrNull { it.monster.id == body.id }?.hp
            body.id to (fromRun ?: hpBefore[body.id] ?: maxHp)
                .coerceIn(0, maxHp)
        }
        val depthChanged = next.dungeonRun.depth != runBefore.depth
        var run = syncParty(next, next.dungeonRun.copy(
            fields = emptyList(),
            floorKind = normalizeFloorKind(next.dungeonRun.floorKind),
            message = normalizeMessage(next.dungeonRun.message),
            log = next.dungeonRun.log.map(::normalizeMessage),
            diveGold = diveGold, diveItems = diveItems
        ), hp)
        next = next.copy(dungeonRun = run)

        if (!run.active) {
            // A trap can down the leader without ending the run
            // while another own monster still stands.
            if (hp.values.any { it > 0 } && run.hp <= 0) {
                run = say(run.copy(active = true),
                    "リーダーは倒れたが、仲間がまだ立っている！")
                next = next.copy(dungeonRun = run)
            } else if (next.dungeonRun.trialActive) {
                return Phase5Rules.finishTrial(
                    next, "敗北", rng)
            } else {
                // Whole party down (trap): dive stakes apply.
                val loss = Phase4DungeonRules
                    .applyDefeatLoss(next, rng)
                return loss.state.copy(dungeonRun = say(
                    loss.state.dungeonRun.copy(active = false),
                    "力尽きた… 街に戻った" +
                        Phase4DungeonRules.lossNote(
                            loss.goldLost, loss.itemsLost)))
            }
        }

        if (depthChanged) {
            val legacyEnemies = next.dungeonRun.enemies
            val decorated = Phase4DungeonRules.decorate(
                next, run.copy(encounterGrace = 3),
                legacyEnemies, rng)
            val note = Phase4DungeonRules.floorNotes(decorated)
            run = syncParty(next, decorated.copy(
                enemies = emptyList(),
                message = decorated.message + note,
                log = if (note.isEmpty()) decorated.log
                    else decorated.log +
                        (decorated.message + note)), hp)
            next = next.copy(
                dungeonRun = if (run.trialActive)
                    run.copy(trialDeepest = maxOf(
                        run.trialDeepest, run.depth))
                else run,
                dexSeen = next.dexSeen + run.symbols
                    .map { it.foe.species }.toSet())
            return next
        }

        val moved = run.px != runBefore.px || run.py != runBefore.py
        if (!moved) {
            return next.copy(dungeonRun =
                Phase4DungeonRules.updateExplored(
                    run.copy(enemies = emptyList())))
        }
        return afterPlayerTurn(before, next, rng,
            moved = true, depthChanged = false,
            continuous = continuous)
    }

    /**
     * Shared post-step resolution: terrain effects, trap
     * discovery, explored memory, egg hatching, encounter-grace
     * countdown, symbol movement + contact, respawn.
     */
    private fun afterPlayerTurn(before: QuestState,
        stateIn: QuestState, rng: Random, moved: Boolean,
        depthChanged: Boolean,
        continuous: Boolean = false): QuestState {
        var next = stateIn
        var run = next.dungeonRun.copy(enemies = emptyList())
        if (!continuous && run.wingCooldown > 0) {
            run = run.copy(wingCooldown = run.wingCooldown - 1)
            next = next.copy(dungeonRun = run)
        }

        // Terrain under the player's feet.
        var waterSlow = false
        if (moved) {
            val tile = run.terrain.firstOrNull {
                it.x == run.px && it.y == run.py
            }
            if (tile?.kind == "LAVA" &&
                !Phase4DungeonRules.partyHasElementPart(next, "火")) {
                val hp = run.partyHp.mapValues { (_, v) ->
                    if (v > 0) (v - Phase4DungeonRules.LAVA_DAMAGE)
                        .coerceAtLeast(0) else v
                }
                run = say(syncParty(next, run, hp),
                    "溶岩だ！ 炎のパーツがあれば無効化できる HP-" +
                        Phase4DungeonRules.LAVA_DAMAGE)
                next = next.copy(dungeonRun = run)
                if (hp.values.all { it <= 0 }) {
                    if (next.dungeonRun.trialActive)
                        return Phase5Rules.finishTrial(
                            next, "敗北", rng)
                    val loss = Phase4DungeonRules
                        .applyDefeatLoss(next, rng)
                    return loss.state.copy(dungeonRun = say(
                        loss.state.dungeonRun.copy(active = false),
                        "溶岩に力尽きた… 街に戻った" +
                            Phase4DungeonRules.lossNote(
                                loss.goldLost, loss.itemsLost)))
                }
            } else if (tile?.kind == "WATER" &&
                !Phase4DungeonRules.partyHasElementPart(next, "水")) {
                waterSlow = true
                run = say(run, "水場で足を取られた… 敵が近づく")
                next = next.copy(dungeonRun = run)
            }
        }

        // Trap discovery: adjacent traps are revealed.
        val discovered = run.discoveredTraps + run.traps
            .filter { kotlin.math.abs(it.x - run.px) +
                kotlin.math.abs(it.y - run.py) <= 1 }
            .map { Phase4DungeonRules.code(it.x, it.y) }
        run = Phase4DungeonRules.updateExplored(
            run.copy(discoveredTraps = discovered))
        next = next.copy(dungeonRun = run)

        // Eggs hatch by walking (Phase 2 stretch; Phase 6
        // credits by distance walked in the tick instead).
        if (!continuous && moved && next.eggs > 0) {
            val progress = next.eggStepProgress + 1
            next = if (progress >= Phase2Rules.EGG_HATCH_STEPS) {
                val hatched = OwnMonsterRules.hatchEgg(
                    next.copy(eggStepProgress = 0), rng)
                hatched.copy(dungeonRun = say(hatched.dungeonRun,
                    "歩いているうちに卵が孵化した！"))
            } else next.copy(eggStepProgress = progress)
            run = next.dungeonRun
        }

        if (!continuous && run.encounterGrace > 0) {
            run = run.copy(encounterGrace = run.encounterGrace - 1)
            next = next.copy(dungeonRun = run)
        }

        // Symbols move; contact starts a battle. Water without a
        // water part gives them a second move. (Phase 6:
        // symbols steer continuously in the tick, and water
        // slows the player instead.)
        val moves = if (continuous) 0 else if (waterSlow) 2 else 1
        repeat(moves) {
            val result = Phase4DungeonRules.moveSymbols(
                next.dungeonRun, rng)
            next = next.copy(dungeonRun = result.run)
            val contact = result.contact
            if (contact != null) {
                return startSymbolBattle(next, contact,
                    if (result.fromBehind) "ENEMY" else "", rng)
            }
        }
        run = Phase4DungeonRules.maybeRespawn(
            next, next.dungeonRun, rng)
        return next.copy(dungeonRun = run)
    }

    /**
     * Give up the dive: returns to town but the dive stakes
     * apply (half of this dive's gold/items are lost), exactly
     * like a defeat. Bodies/parts/eggs/territories are safe.
     */
    fun giveUpExploration(state: QuestState,
        rng: Random = Random.Default): QuestState {
        val ready = OwnMonsterRules.ensure(state)
        if (!ready.dungeonRun.active ||
            ready.dungeonRun.battle != null) return ready
        if (ready.dungeonRun.trialActive)
            return Phase5Rules.finishTrial(ready, "終了", rng)
        val loss = Phase4DungeonRules.applyDefeatLoss(ready, rng)
        return loss.state.copy(dungeonRun = say(
            loss.state.dungeonRun.copy(active = false),
            "冒険をあきらめて街に戻った" +
                Phase4DungeonRules.lossNote(
                    loss.goldLost, loss.itemsLost)))
    }

    /** Exploration item use (no enemy turn passes). */
    fun useExplorationItem(
        state: QuestState, kind: String,
        rng: Random = Random.Default
    ): QuestState {
        val ready = OwnMonsterRules.ensure(state)
        val run = ready.dungeonRun
        if (!run.active || run.battle != null ||
            kind !in ready.bagItems) return ready
        if (kind == DungeonRules.STONE_KIND) return ready
        val stoneId = DungeonRules.stoneIdOf(kind)
        if (stoneId != null) {
            val stone = ready.namedStones.firstOrNull {
                it.id == stoneId
            } ?: return ready
            if (NamingMagic.EFFECT_HEAL !in stone.spell.effects) {
                return ready.copy(dungeonRun = say(run,
                    "その魔石はバトルで使おう"))
            }
            val hp = partyHp(ready).mapValues { (id, value) ->
                val body = ready.ownBodies.first { it.id == id }
                (value + stone.spell.power).coerceAtMost(
                    OwnMonsterRules.stats(body).maxHp)
            }
            val consumed = ready.copy(
                bagItems = ready.bagItems.toMutableList()
                    .apply { remove(kind) },
                namedStones = ready.namedStones - stone
            )
            return consumed.copy(dungeonRun = say(
                syncParty(consumed, run, hp),
                "魔法「" + stone.spell.name + "」！ みんな回復した"))
        }
        if (DungeonRules.orbElement(kind) != null) {
            return ready.copy(dungeonRun = say(run,
                "属性玉はバトルで投げよう"))
        }
        if (kind == DungeonRules.VAULT_KEY_KIND) {
            return ready.copy(dungeonRun = say(run,
                "宝物庫の鍵。鍵付き宝物庫にぶつかると開けられる"))
        }
        val bag = ready.bagItems.toMutableList().apply { remove(kind) }
        val base = ready.copy(bagItems = bag)
        return when (kind) {
            DungeonRules.EGG_KIND -> OwnMonsterRules.hatchEgg(
                base.copy(eggs = base.eggs + 1), rng)
            "WARP" -> if (run.trialActive)
                Phase5Rules.finishTrial(base, "帰還", rng)
            else base.copy(dungeonRun = say(
                run.copy(active = false,
                    fx = run.fx + FxEvent(DungeonRules.FX_TELEPORT,
                        run.px, run.py)),
                "帰還のオーブ！ 街に戻った"))
            DungeonRules.RETURN_KIND -> if (run.trialActive)
                Phase5Rules.finishTrial(base, "帰還", rng)
            else base.copy(dungeonRun = say(
                run.copy(active = false, diveGold = 0,
                    diveItems = emptyList(),
                    fx = run.fx + FxEvent(DungeonRules.FX_TELEPORT,
                        run.px, run.py)),
                "帰還の羽！ 拾ったものを持って街に戻った"))
            "POTION", "APPLE" -> {
                val amount = if (kind == "POTION") 50 else 25
                val hp = partyHp(ready).toMutableMap()
                val target = OwnMonsterRules.party(ready)
                    .minByOrNull { body ->
                        (hp[body.id] ?: 0).toDouble() /
                            OwnMonsterRules.stats(body).maxHp
                    }
                if (target != null) {
                    hp[target.id] = ((hp[target.id] ?: 0) + amount)
                        .coerceAtMost(
                            OwnMonsterRules.stats(target).maxHp)
                }
                base.copy(dungeonRun = say(
                    syncParty(base, run, hp),
                    DungeonRules.itemLabel(kind) + "！ " +
                        (target?.name ?: "") + " HP+" + amount))
            }
            "POWER" -> base.copy(dungeonRun = say(
                run.copy(attackBonus = run.attackBonus + 3),
                "ちからのタネ！ この冒険中 攻撃+3"))
            "TORCH" -> base.copy(dungeonRun = say(
                run.copy(
                    torchTurns = dev.glyphlife.monsterquest.pixel
                        .DungeonLight.TORCH_TURNS,
                    fx = run.fx + FxEvent(DungeonRules.FX_TORCH,
                        run.px, run.py)),
                "たいまつに火をつけた！ 明るくなった"))
            else -> ready
        }
    }

    // ---------------------------------------------------------- enemy parties

    private fun makeEnemy(
        def: SpeciesDef, depth: Int, rng: Random,
        boss: Boolean = false, finalBoss: Boolean = false,
        strengthPercent: Int = 100, forceRare: Boolean = false
    ): WildMonster {
        val rare = forceRare ||
            (!boss && rng.nextInt(100) < DungeonRules.RARE_PERCENT)
        val hp = when {
            finalBoss -> DungeonRules.FINAL_BOSS_HP
            boss -> 90 + depth * 16 + def.hpMod
            else -> (30 + depth * 7 + def.hpMod).coerceAtLeast(8)
        }
        val atk = when {
            finalBoss -> DungeonRules.FINAL_BOSS_ATK
            boss -> (8 + depth + def.atkMod).coerceAtLeast(1)
            else -> (5 + depth + def.atkMod + rng.nextInt(0, 3))
                .coerceAtLeast(1)
        }
        return WildMonster(
            id = (if (boss) "boss" else "foe") +
                rng.nextInt(1_000_000_000).toString(),
            species = def.name,
            element = def.element,
            maxHp = ((if (rare) hp * 1.2 else hp.toDouble()) *
                strengthPercent / 100).toInt().coerceAtLeast(1),
            attack = ((if (rare) atk * 1.2 else atk.toDouble()) *
                strengthPercent / 100).toInt().coerceAtLeast(1),
            bodyType = def.body.name,
            designSeed = "forge-v1",
            isBoss = boss,
            rare = rare
        )
    }

    fun bossFoe(area: String, depth: Int, rng: Random): WildMonster {
        val final = DungeonRules.isFinalBossDepth(depth)
        val def = if (final) SpeciesCatalog.FINAL_BOSS
            else SpeciesCatalog.bossFor(area)
        return makeEnemy(def, depth, rng, boss = true,
            finalBoss = final)
    }

    /** Coherent species only — never random-part assemblies. */
    fun enemyParty(
        state: QuestState, rng: Random, boss: Boolean = false,
        bossOverride: WildMonster? = null
    ): List<WildMonster> {
        val run = state.dungeonRun
        if (boss) {
            val bossFoe = bossOverride ?: bossFoe(run.area, run.depth, rng)
            val minions = when {
                run.depth >= 20 -> 2
                run.depth >= 10 -> 1
                else -> rng.nextInt(0, 2)
            }
            return listOf(bossFoe) + (0 until minions).map {
                makeEnemy(SpeciesCatalog.random(rng, run.area),
                    run.depth, rng)
            }
        }
        val count = if (run.depth <= 2) {
            if (rng.nextInt(100) < 70) 1 else 2
        } else when (rng.nextInt(100)) {
            in 0..44 -> 1
            in 45..79 -> 2
            else -> 3
        }
        val today = java.time.LocalDate.now().toEpochDay()
        val info = EnemySourceRules.info(state, today)
        // Phase 3 time/weather: the favoured element's family
        // shows up more, favoured enemies are stronger and
        // opposed ones weaker, and a condition-limited rare
        // can slip into the party under its conditions.
        val favored = Phase3Rules.favoredElement(
            state.weatherKind, state.conditionsHour)
        val rarePool = Phase3Rules.conditionRarePool(
            state.weatherKind, state.conditionsHour)
        return (0 until count).map { index ->
            if (index == 0 && rarePool.isNotEmpty() &&
                rng.nextInt(100) < 6) {
                val def = rarePool[rng.nextInt(rarePool.size)]
                makeEnemy(def, run.depth + 2, rng,
                    strengthPercent = info.strengthPercent *
                        Phase3Rules.strengthPercentFor(
                            def.element, state.weatherKind,
                            state.conditionsHour) / 100,
                    forceRare = true)
            } else {
                val def = if (favored.isNotBlank() &&
                    rng.nextInt(100) < 30) {
                    val same = SpeciesCatalog.pool(run.area)
                        .filter { it.element == favored }
                        .ifEmpty {
                            SpeciesCatalog.all.filter {
                                it.element == favored
                            }
                        }
                    same[rng.nextInt(same.size)]
                } else EnemySourceRules.pickSpecies(
                    state, run.area, rng, today)
                makeEnemy(def, run.depth, rng,
                    strengthPercent = info.strengthPercent *
                        Phase3Rules.strengthPercentFor(
                            def.element, state.weatherKind,
                            state.conditionsHour) / 100)
            }
        }
    }

    fun startEncounter(
        state: QuestState, rng: Random = Random.Default
    ): QuestState = startBattle(state, enemyParty(state, rng),
        boss = false, rng = rng)

    /**
     * One foe for a floor symbol, using the same source/weather
     * generation as random encounters did. [donorOnly] restricts
     * to species with an authored donor part (carrier / FOE, so
     * their guaranteed part drop is meaningful).
     */
    fun symbolFoe(state: QuestState, run: DungeonRun,
        rng: Random, donorOnly: Boolean = false,
        forceRare: Boolean = false): WildMonster {
        if (donorOnly) {
            val donors = PartCatalogue.all
                .map { it.donorSpecies }.distinct()
            val pool = SpeciesCatalog.pool(run.area)
                .filter { it.name in donors }
                .ifEmpty {
                    SpeciesCatalog.all.filter { it.name in donors }
                }
            val def = pool[rng.nextInt(pool.size)]
            val today = java.time.LocalDate.now().toEpochDay()
            return makeEnemy(def, run.depth, rng,
                strengthPercent = EnemySourceRules
                    .info(state, today).strengthPercent *
                    Phase3Rules.strengthPercentFor(
                        def.element, state.weatherKind,
                        state.conditionsHour) / 100,
                forceRare = forceRare)
        }
        val staged = state.copy(dungeonRun = run)
        val foe = enemyParty(staged, rng).first()
        return if (forceRare && !foe.rare) foe.copy(
            rare = true,
            maxHp = (foe.maxHp * 1.2).toInt().coerceAtLeast(1),
            attack = (foe.attack * 1.2).toInt().coerceAtLeast(1))
        else foe
    }

    /**
     * Starts the battle for a contacted symbol. Normal/carrier
     * symbols bring depth-scaled companions; a FOE fights alone;
     * a boss symbol is the boss battle. When the place lord is
     * ready, a normal contact becomes the lord battle instead.
     */
    fun startSymbolBattle(state: QuestState, symbol: EnemySymbol,
        preemptive: String, rng: Random): QuestState {
        val run = state.dungeonRun
        val today = java.time.LocalDate.now().toEpochDay()
        if ((symbol.kind == "NORMAL" || symbol.kind == "CARRIER") &&
            EnemySourceRules.lordReady(state, today)) {
            val lordState = startLordBattle(state, rng)
            val battle = lordState.dungeonRun.battle ?: return lordState
            return lordState.copy(dungeonRun =
                lordState.dungeonRun.copy(battle = battle.copy(
                    preemptive = preemptive,
                    symbolId = symbol.id,
                    symbolKind = symbol.kind,
                    keyDrop = symbol.keyCarrier)))
        }
        if (symbol.kind == "BOSS") {
            val foes = enemyParty(state, rng, boss = true,
                bossOverride = symbol.foe)
            return startBattle(state, foes, boss = true, rng = rng,
                preemptive = preemptive, symbolId = symbol.id,
                symbolKind = symbol.kind)
        }
        val companions = if (symbol.kind == "FOE") 0
            else if (run.depth <= 2) {
                if (rng.nextInt(100) < 30) 1 else 0
            } else when (rng.nextInt(100)) {
                in 0..44 -> 0
                in 45..79 -> 1
                else -> 2
            }
        val foes = listOf(symbol.foe) + (0 until companions).map {
            symbolFoe(state, run, rng)
        }
        return startBattle(state, foes, boss = false, rng = rng,
            preemptive = preemptive, symbolId = symbol.id,
            symbolKind = symbol.kind, keyDrop = symbol.keyCarrier)
    }

    fun startBossBattle(
        state: QuestState, rng: Random = Random.Default,
        bossOverride: WildMonster? = null
    ): QuestState = startBattle(
        state, enemyParty(state, rng, boss = true,
            bossOverride = bossOverride),
        boss = true, rng = rng)

    /**
     * Place lord (idea 6): after [EnemySourceRules.LORD_WINS]
     * victories at one source, the next encounter is the
     * strengthened lord of that place — a named variant of a
     * coherent species wearing random parts like a boss.
     * Victory guarantees an egg plus a worn part and resets
     * the source counter.
     */
    fun startLordBattle(
        state: QuestState, rng: Random = Random.Default
    ): QuestState {
        val run = state.dungeonRun
        val today = java.time.LocalDate.now().toEpochDay()
        val def = EnemySourceRules.pickSpecies(
            state, run.area, rng, today)
        val base = makeEnemy(def, run.depth + 3, rng,
            boss = true,
            strengthPercent = EnemySourceRules
                .info(state, today).strengthPercent)
        val lord = base.copy(
            maxHp = (base.maxHp * 1.6).toInt(),
            attack = (base.attack * 1.3).toInt().coerceAtLeast(1))
        return startBattle(state, listOf(lord), boss = true,
            rng = rng, lord = true)
    }

    // ---------------------------------------------------------- map battles

    /** Foe depth for map battles, scaled to the player's
     *  deepest dungeon progress so lords stay meaningful. */
    private fun mapDepth(state: QuestState): Int =
        (state.maxDepth / 2 + 3).coerceIn(3, 18)

    private fun lordFoe(
        def: SpeciesDef, depth: Int, rng: Random,
        strengthPercent: Int = 100
    ): WildMonster {
        val base = makeEnemy(def, depth + 3, rng, boss = true,
            strengthPercent = strengthPercent)
        return base.copy(
            maxHp = (base.maxHp * 1.6).toInt(),
            attack = (base.attack * 1.3).toInt().coerceAtLeast(1))
    }

    /** Species for a cell's lord: the local family when the
     *  source is deterministic, else the cell's element. */
    private fun cellLordSpecies(
        state: QuestState, cellId: String, rng: Random
    ): SpeciesDef {
        val today = java.time.LocalDate.now().toEpochDay()
        if (EnemySourceRules.info(state, today).deterministic)
            return EnemySourceRules.pickSpecies(
                state, "cave", rng, today)
        val element = Phase3Rules.cellElement(cellId)
        val same = SpeciesCatalog.all
            .filter { it.element == element }
        return same[rng.nextInt(same.size)]
    }

    /**
     * Claim battle from the map's lord marker （陣取り）:
     * defeating the place lord claims the cell and registers
     * the WiFi base when one is connected. Party starts at
     * full HP (town healing spot).
     */
    fun startClaimBattle(
        state: QuestState, cellId: String,
        wifiBaseHash: String = "",
        rng: Random = Random.Default
    ): QuestState {
        val ready = OwnMonsterRules.ensure(state)
        if (ready.dungeonRun.active ||
            OwnMonsterRules.party(ready).isEmpty()) return ready
        val def = cellLordSpecies(ready, cellId, rng)
        val today = java.time.LocalDate.now().toEpochDay()
        val foe = lordFoe(def, mapDepth(ready), rng,
            strengthPercent = EnemySourceRules
                .info(ready, today).strengthPercent *
                Phase3Rules.strengthPercentFor(
                    def.element, ready.weatherKind,
                    ready.conditionsHour) / 100)
        val staged = startExploration(ready, rng)
        if (!staged.dungeonRun.active) return ready
        return startBattle(staged, listOf(foe), boss = true,
            rng = rng, lord = true, mapKind = "CLAIM",
            territoryCellId = cellId, wifiBaseHash = wifiBaseHash)
    }

    /**
     * Defense battle from the map's lord marker: losing (or
     * ignoring past the grace period) loses the territory.
     * Always started by the player's tap, never an ambush.
     */
    fun startDefenseBattle(
        state: QuestState, cellId: String,
        rng: Random = Random.Default
    ): QuestState {
        val ready = OwnMonsterRules.ensure(state)
        val territory = Phase3Rules.territoryOf(ready, cellId)
            ?: return ready
        if (ready.dungeonRun.active ||
            OwnMonsterRules.party(ready).isEmpty()) return ready
        val def = SpeciesCatalog.all
            .firstOrNull { it.name == territory.lordSpecies }
            ?: cellLordSpecies(ready, cellId, rng)
        val foe = lordFoe(def, mapDepth(ready) + 2, rng,
            strengthPercent = Phase3Rules.strengthPercentFor(
                def.element, ready.weatherKind,
                ready.conditionsHour))
        val staged = startExploration(ready, rng)
        if (!staged.dungeonRun.active) return ready
        return startBattle(staged, listOf(foe), boss = true,
            rng = rng, lord = true, mapKind = "DEFENSE",
            territoryCellId = cellId)
    }

    /**
     * Rare-spawn battle from the map marker. Proximity is
     * checked by the UI before this is called; the spawn is
     * consumed on victory and kept (until expiry) otherwise.
     */
    fun startRareBattle(
        state: QuestState, spawn: RareSpawn,
        rng: Random = Random.Default
    ): QuestState {
        val ready = OwnMonsterRules.ensure(state)
        if (ready.dungeonRun.active ||
            OwnMonsterRules.party(ready).isEmpty()) return ready
        val def = SpeciesCatalog.all
            .firstOrNull { it.name == spawn.species }
            ?: return ready
        val foe = makeEnemy(def, mapDepth(ready) + 2, rng,
            strengthPercent = Phase3Rules.strengthPercentFor(
                def.element, ready.weatherKind,
                ready.conditionsHour),
            forceRare = true)
        val staged = startExploration(ready, rng)
        if (!staged.dungeonRun.active) return ready
        return startBattle(staged, listOf(foe), boss = false,
            rng = rng, mapKind = "RARE",
            territoryCellId = Phase3Rules.cellId(
                spawn.lat, spawn.lon),
            rareSpawnId = spawn.id)
    }

    fun startBattle(
        state: QuestState, foes: List<WildMonster>, boss: Boolean,
        rng: Random = Random.Default, lord: Boolean = false,
        mapKind: String = "", territoryCellId: String = "",
        wifiBaseHash: String = "", rareSpawnId: String = "",
        preemptive: String = "", symbolId: String = "",
        symbolKind: String = "", keyDrop: Boolean = false
    ): QuestState {
        val ready = OwnMonsterRules.ensure(state)
        val run = ready.dungeonRun
        if (!run.active || foes.isEmpty() ||
            OwnMonsterRules.party(ready).isEmpty()) return ready
        val hp = partyHp(ready)
        val allyBonus = Phase3Rules.allyBonusPercent(
            ready, territoryCellId)
        val p5 = Phase5Rules.bonuses(ready)
        val own = OwnMonsterRules.party(ready).mapIndexed { i, body ->
            val stats = OwnMonsterRules.stats(body)
            val maxHp = stats.maxHp *
                (100 + allyBonus + p5.hpPercent) / 100
            val elementBonus = if (stats.element == p5.element)
                p5.elementAttackPercent else 0
            BattleActor(
                id = "own-" + body.id,
                bodyId = body.id,
                name = body.name,
                species = body.baseSpecies,
                element = stats.element,
                hp = (hp[body.id] ?: stats.maxHp)
                    .coerceAtMost(maxHp),
                maxHp = maxHp,
                attack = (stats.attack *
                    (100 + allyBonus + p5.attackPercent +
                        elementBonus) / 100)
                    .coerceAtLeast(1),
                speed = (stats.speed + p5.speedBonus)
                    .coerceAtLeast(1),
                side = "OWN",
                slotIndex = i,
                ap = Phase4BattleRules.START_AP +
                    p5.startApBonus
            )
        }
        val enemies = foes.mapIndexed { i, foe ->
            val def = SpeciesCatalog.all.firstOrNull {
                it.name == foe.species
            }
            val speed = (9 + (def?.atkMod ?: 0) -
                (def?.hpMod ?: 0) / 6 + rng.nextInt(0, 3) +
                if (foe.isBoss) 2 else 0).coerceAtLeast(1)
            BattleActor(
                id = "enemy-" + foe.id,
                name = if (lord && foe.isBoss)
                    foe.species + "の主" else foe.species,
                species = foe.species,
                element = foe.element,
                hp = foe.maxHp,
                maxHp = foe.maxHp,
                attack = foe.attack,
                speed = speed,
                side = "ENEMY",
                slotIndex = i,
                isBoss = foe.isBoss,
                rare = foe.rare,
                // Boss exception: large form, random worn parts.
                wornPartIds = if (boss && foe.isBoss)
                    PartCatalogue.rollBossParts(rng).map { it.id }
                else emptyList(),
                breakablePartIds = if (boss && foe.isBoss)
                    emptyList() // filled from worn parts below
                else PartCatalogue.dropsFor(foe.species)
                    .map { it.id }
            ).let { actor ->
                val withParts = if (actor.isBoss)
                    actor.copy(breakablePartIds = actor.wornPartIds)
                else actor
                withIntent(withParts, 1, rng)
            }
        }
        val bossActor = enemies.firstOrNull { it.isBoss }
        val intro = if (boss) {
            (bossActor?.name ?: "ボス") + "が現れた！" +
                if (bossActor != null &&
                    bossActor.wornParts.isNotEmpty())
                    " 体に" + bossActor.wornParts.joinToString("・") {
                        it.name
                    } + "を継ぎ足している！"
                else ""
        } else {
            enemies.joinToString("・") { it.name } + "が現れた！"
        }
        val preemptiveNote = when (preemptive) {
            "PLAYER" -> "背後から接触！ 先制攻撃だ！"
            "ENEMY" -> "背後から襲われた！ 不意打ちだ！"
            else -> ""
        }
        val battle = CommandBattle(
            actors = own + enemies,
            boss = boss,
            log = listOf(intro) +
                if (preemptiveNote.isNotEmpty())
                    listOf(preemptiveNote) else emptyList(),
            preemptive = preemptive,
            symbolId = symbolId,
            symbolKind = symbolKind,
            keyDrop = keyDrop,
            lord = lord,
            sourceKey = EnemySourceRules.sourceKey(
                ready, java.time.LocalDate.now().toEpochDay()),
            mapKind = mapKind,
            territoryCellId = territoryCellId,
            wifiBaseHash = wifiBaseHash,
            rareSpawnId = rareSpawnId,
            allyBonusPercent = allyBonus
        )
        // Phase 5 trial: charge EP at battle start. The
        // battle always happens even if the cost exceeds the
        // remaining EP (floored at 0); the run ends when the
        // battle resolves. Map battles never charge EP.
        val epCost = if (run.trialActive && mapKind.isBlank())
            Phase5Rules.trialEpCost(boss, lord, symbolKind)
        else 0
        val nextRun = syncParty(ready, run.copy(
            enemies = emptyList(),
            fields = emptyList(),
            battle = battle,
            trialEp = (run.trialEp - epCost).coerceAtLeast(0),
            fx = emptyList(),
            motions = emptyList()
        ), hp)
        return ready.copy(
            dexSeen = ready.dexSeen + foes.map { it.species },
            dungeonRun = say(nextRun, intro)
        )
    }

    /** Assigns the telegraphed intent for [round] to an enemy. */
    fun withIntent(actor: BattleActor, round: Int,
        rng: Random): BattleActor {
        if (actor.side != "ENEMY" || !actor.alive) return actor
        val intent = Phase4BattleRules.decideIntent(
            isBoss = actor.isBoss, turn = round,
            hpFraction = if (actor.maxHp <= 0) 0.0
                else actor.hp.toDouble() / actor.maxHp,
            hasWornParts = actor.wornParts.any {
                it.id !in actor.brokenPartIds
            }, rng = rng)
        val charged = if (intent.kind == IntentKind.CHARGE)
            actor.wornParts
                .filter { it.id !in actor.brokenPartIds }
                .let { pool ->
                    if (pool.isEmpty()) ""
                    else pool[rng.nextInt(pool.size)].id
                }
        else actor.chargedPartId
        return actor.copy(
            intentKind = intent.kind.name,
            intentLabel = intent.label,
            intentPower = intent.powerMultiplier,
            chargedPartId = charged,
            defending = intent.kind == IntentKind.DEFEND)
    }

    /** Displayed drop chance percent for one enemy part,
     *  including はぎとる stacks. Boss worn parts: one drops
     *  guaranteed at victory; a broken one is that part. */
    fun dropChancePercent(enemy: BattleActor,
        partId: String, dropBonusPercent: Int = 0): Int {
        val stacks = enemy.stripStacks[partId] ?: 0
        val broken = partId in enemy.brokenPartIds
        val base = if (broken) 0.45
            else (PartCatalogue.DROP_PERCENT +
                dropBonusPercent) / 100.0
        return (Phase4BattleRules.stripDropChance(
            base, broken, stacks) * 100).toInt()
    }

    /** Turn order: effective speed, own first. Round 1 of a
     *  preemptive battle puts the ambushing side first (the
     *  ambushed side skips the round entirely). */
    fun turnOrder(battle: CommandBattle): List<BattleActor> {
        val base = battle.actors.filter { it.alive }
            .sortedWith(compareByDescending<BattleActor> {
                it.effectiveSpeed
            }.thenBy { if (it.side == "OWN") 0 else 1 }
                .thenBy { it.slotIndex })
        if (battle.round != 1 || battle.preemptive.isEmpty())
            return base
        val firstSide = if (battle.preemptive == "PLAYER")
            "OWN" else "ENEMY"
        return base.filter { it.side == firstSide } +
            base.filter { it.side != firstSide }
    }

    /** AP cost of a command for [actor] (0 = free). */
    fun commandCost(state: QuestState, actor: BattleActor,
        command: BattleCommand): Int = when (command.kind) {
        "SKILL" -> PartCatalogue.byId(command.partId)?.let {
            Phase4BattleRules.skillCost(it.skill, false)
        } ?: 0
        "SYNERGY" -> SynergyCatalogue.byId(command.synergyId)
            ?.let { Phase4BattleRules.skillCost(it.skill, true) }
            ?: 0
        "STRIP" -> Phase4BattleRules.STRIP_AP_COST
        else -> 0
    }

    fun awaitingActor(battle: CommandBattle): BattleActor? =
        battle.ownActors.firstOrNull {
            it.alive && it.id !in battle.commands
        }

    // ---------------------------------------------------------- command entry

    fun chooseCommand(
        state: QuestState, actorId: String, command: BattleCommand,
        rng: Random = Random.Default
    ): QuestState {
        val ready = OwnMonsterRules.ensure(state)
        val battle = ready.dungeonRun.battle ?: return ready
        val actor = battle.actor(actorId) ?: return ready
        if (!actor.alive || actor.side != "OWN") return ready
        if (!validCommand(ready, battle, actor, command)) return ready
        val cost = commandCost(ready, actor, command)
        val nextBattle = battle.copy(
            actors = battle.actors.map {
                if (it.id == actorId)
                    it.copy(ap = Phase4BattleRules
                        .spendAp(it.ap, cost))
                else it
            },
            commands = battle.commands + (actorId to command))
        val next = ready.copy(dungeonRun =
            ready.dungeonRun.copy(battle = nextBattle))
        return if (awaitingActor(nextBattle) == null)
            resolveRound(next, rng)
        else next
    }

    private fun validCommand(
        state: QuestState, battle: CommandBattle,
        actor: BattleActor, command: BattleCommand
    ): Boolean = when (command.kind) {
        "ATTACK" -> battle.enemyActors.any {
            it.alive && it.id == command.targetId
        } && validBreakTarget(battle, command)
        "SKILL" -> {
            val body = state.ownBodies.firstOrNull {
                it.id == actor.bodyId
            }
            val part = PartCatalogue.byId(command.partId)
            body != null && part != null &&
                body.slots[part.slot] == part.id &&
                body.modeAt(part.slot) == GraftMode.ACTIVE &&
                actor.ap >= Phase4BattleRules
                    .skillCost(part.skill, false) &&
                validSkillTarget(battle, actor, part.skill,
                    command.targetId) &&
                validBreakTarget(battle, command, part.skill)
        }
        "SYNERGY" -> {
            val body = state.ownBodies.firstOrNull {
                it.id == actor.bodyId
            }
            val synergy = SynergyCatalogue.byId(command.synergyId)
            body != null && synergy != null &&
                actor.ap >= Phase4BattleRules
                    .skillCost(synergy.skill, true) &&
                synergy in SynergyCatalogue.unlocked(body) &&
                validSkillTarget(battle, actor, synergy.skill,
                    command.targetId) &&
                validBreakTarget(battle, command, synergy.skill)
        }
        "ITEM" -> validItemCommand(state, battle, command)
        "STRIP" -> actor.ap >= Phase4BattleRules.STRIP_AP_COST &&
            command.breakPartId.isNotBlank() &&
            validBreakTarget(battle, command)
        "FLEE" -> !battle.boss
        else -> false
    }

    private fun validBreakTarget(
        battle: CommandBattle, command: BattleCommand,
        skill: PartSkill? = null
    ): Boolean {
        if (command.breakPartId.isBlank()) return true
        if (skill != null && (skill.scope != SkillScope.ENEMY ||
                skill.effect == PartEffect.HEAL ||
                skill.effect == PartEffect.BUFF)) return false
        val target = battle.actor(command.targetId) ?: return false
        return target.alive && target.side == "ENEMY" &&
            command.breakPartId in target.breakablePartIds &&
            command.breakPartId !in target.brokenPartIds
    }

    private fun validSkillTarget(
        battle: CommandBattle, actor: BattleActor,
        skill: PartSkill, targetId: String
    ): Boolean = when (skill.scope) {
        SkillScope.ENEMY -> battle.enemyActors.any {
            it.alive && it.id == targetId
        }
        SkillScope.ALLY -> battle.ownActors.any {
            it.id == targetId
        }
        SkillScope.ALL_ENEMIES, SkillScope.ALL_ALLIES,
        SkillScope.SELF -> true
    }

    private fun validItemCommand(
        state: QuestState, battle: CommandBattle,
        command: BattleCommand
    ): Boolean {
        val kind = command.itemKind
        if (kind !in state.bagItems) return false
        if (kind == DungeonRules.STONE_KIND ||
            kind == "TORCH" || kind == DungeonRules.EGG_KIND ||
            kind == DungeonRules.VAULT_KEY_KIND)
            return false
        val stoneId = DungeonRules.stoneIdOf(kind)
        if (stoneId != null) {
            val stone = state.namedStones.firstOrNull {
                it.id == stoneId
            } ?: return false
            return if (NamingMagic.EFFECT_HEAL in stone.spell.effects &&
                stone.spell.form == NamingMagic.FORM_ORB)
                battle.ownActors.any { it.id == command.targetId }
            else true
        }
        return when {
            kind in listOf("POTION", "APPLE", "POWER") ->
                battle.ownActors.any { it.id == command.targetId }
            DungeonRules.orbElement(kind) != null ->
                battle.enemyActors.any {
                    it.alive && it.id == command.targetId
                }
            kind == "WARP" -> !battle.boss
            kind == DungeonRules.RETURN_KIND -> true
            else -> false
        }
    }

    /** さくせん auto-battle: one command for [actorId] under
     *  [tactics], via the pure Phase4 decision helper. */
    fun autoCommand(state: QuestState, actorId: String,
        tactics: Tactics): BattleCommand? {
        val battle = state.dungeonRun.battle ?: return null
        val actor = battle.actor(actorId) ?: return null
        val body = state.ownBodies.firstOrNull {
            it.id == actor.bodyId
        } ?: return null
        val enemies = battle.enemyActors.filter { it.alive }
        if (enemies.isEmpty()) return null
        // Skill menu: active part skills, then synergies.
        val menu = mutableListOf<Pair<String, PartSkill>>()
        val menuElement = mutableListOf<String>()
        val menuSynergy = mutableListOf<Boolean>()
        for (part in body.activeParts) {
            menu += part.id to part.skill
            menuElement += part.element
            menuSynergy += false
        }
        for (synergy in SynergyCatalogue.unlocked(body)) {
            menu += synergy.id to synergy.skill
            menuElement += synergy.element
            menuSynergy += true
        }
        val options = menu.mapIndexed { i, (_, skill) ->
            TacticsSkillOption(
                index = i, element = menuElement[i],
                cost = Phase4BattleRules.skillCost(
                    skill, menuSynergy[i]),
                powerScore = Phase4BattleRules
                    .skillPowerScore(skill),
                isHeal = skill.effect == PartEffect.HEAL,
                isSupport = skill.effect == PartEffect.BUFF,
                isSynergy = menuSynergy[i])
        }
        val enemyOptions = enemies.mapIndexed { i, enemy ->
            val part = enemy.breakableParts.firstOrNull {
                it.id !in enemy.brokenPartIds
            }
            TacticsEnemyOption(
                index = i, element = enemy.element,
                hpFraction = if (enemy.maxHp <= 0) 0.0
                    else enemy.hp.toDouble() / enemy.maxHp,
                wornPartId = part?.id,
                partDurabilityFraction = part?.let {
                    val threshold = enemy.partThreshold(it.id)
                    if (threshold <= 0) 0.0 else
                        1.0 - (enemy.partDamage[it.id] ?: 0)
                            .toDouble() / threshold
                })
        }
        val decision = Phase4BattleRules.decideTactics(
            TacticsInput(
                tactics = tactics,
                actorElement = actor.element,
                actorHpFraction = if (actor.maxHp <= 0) 0.0
                    else actor.hp.toDouble() / actor.maxHp,
                lowestAllyHpFraction = battle.ownActors
                    .filter { it.alive }
                    .minOfOrNull {
                        if (it.maxHp <= 0) 0.0
                        else it.hp.toDouble() / it.maxHp
                    } ?: 1.0,
                ap = actor.ap, skills = options,
                enemies = enemyOptions,
                canStrip = enemies.any {
                    it.breakableParts.any { part ->
                        part.id !in it.brokenPartIds
                    }
                }))
        val target = enemies.getOrNull(decision.enemyIndex)
            ?: enemies.first()
        fun skillCommand(): BattleCommand? {
            val i = decision.skillIndex
            if (i !in menu.indices) return null
            val (id, skill) = menu[i]
            val targetId = when (skill.scope) {
                SkillScope.ALLY -> battle.ownActors
                    .filter { it.alive }
                    .minByOrNull { it.hp }?.id ?: actor.id
                SkillScope.ALL_ALLIES, SkillScope.SELF -> actor.id
                else -> target.id
            }
            return if (menuSynergy[i])
                BattleCommand("SYNERGY", targetId, synergyId = id,
                    breakPartId = decision.targetPartId ?: "")
            else BattleCommand("SKILL", targetId, partId = id,
                breakPartId = decision.targetPartId ?: "")
        }
        return when (decision.kind) {
            TacticsActionKind.STRIP -> BattleCommand(
                "STRIP", target.id,
                breakPartId = decision.targetPartId ?: "")
            TacticsActionKind.SKILL, TacticsActionKind.HEAL ->
                skillCommand() ?: BattleCommand(
                    "ATTACK", target.id,
                    breakPartId = decision.targetPartId ?: "")
            TacticsActionKind.ATTACK -> BattleCommand(
                "ATTACK", target.id,
                breakPartId = decision.targetPartId ?: "")
        }
    }

    // ---------------------------------------------------------- resolution

    private fun coords(actor: BattleActor): Pair<Int, Int> =
        actor.slotIndex to if (actor.side == "OWN") 10 else 0

    private fun resolveRound(
        state: QuestState, rng: Random
    ): QuestState {
        var next = OwnMonsterRules.ensure(state)
        val battle0 = next.dungeonRun.battle ?: return next
        val actors = battle0.actors.toMutableList()
        val log = battle0.log.toMutableList()
        val motions = mutableListOf<MotionEvent>()
        val fx = mutableListOf<FxEvent>()
        var result = ""
        // Phase 4 round-local state.
        var chainCount = 0
        var pendingChainMultiplier = 1.0
        var chargeBroken = battle0.chargeBrokenPartIds
        fun bodyOf(actor: BattleActor): OwnMonster? =
            next.ownBodies.firstOrNull { it.id == actor.bodyId }
        fun passiveEffects(actor: BattleActor): List<PassiveEffect> =
            bodyOf(actor)?.passiveParts?.map {
                Phase4BattleRules.passiveEffectFor(it)
            } ?: emptyList()

        fun actor(id: String): BattleActor? =
            actors.firstOrNull { it.id == id }
        fun replace(updated: BattleActor) {
            val i = actors.indexOfFirst { it.id == updated.id }
            if (i >= 0) actors[i] = updated
        }
        fun alive(side: String): List<BattleActor> =
            actors.filter { it.side == side && it.alive }
        fun addLog(msg: String) { log += msg }
        fun motion(actor: BattleActor, kind: String) {
            val (x, y) = coords(actor)
            motions += MotionEvent(kind, x, y, actor.species)
        }
        fun damage(
            target: BattleActor, amount: Int,
            attacker: BattleActor?, breakPartId: String = ""
        ): Int {
            val current = actor(target.id) ?: return 0
            if (!current.alive) return 0
            val dealt = amount.coerceAtLeast(1)
            val hp = (current.hp - dealt).coerceAtLeast(0)
            var updated = current.copy(hp = hp)
            if (attacker?.side == "OWN" &&
                current.side == "ENEMY" &&
                breakPartId in current.breakablePartIds &&
                breakPartId !in current.brokenPartIds) {
                val total = (current.partDamage[breakPartId] ?: 0) +
                    dealt
                val threshold = current.partThreshold(breakPartId)
                updated = updated.copy(
                    partDamage = current.partDamage +
                        (breakPartId to total),
                    brokenPartIds = if (total >= threshold)
                        current.brokenPartIds + breakPartId
                    else current.brokenPartIds)
                if (total >= threshold) {
                    if (current.isBoss &&
                        (current.intentKind ==
                            IntentKind.CHARGE.name ||
                            current.intentKind ==
                            IntentKind.BIG_MOVE.name))
                        chargeBroken = chargeBroken + breakPartId
                    val part = PartCatalogue.byId(breakPartId)
                    addLog("部位破壊！ " + current.name + "の「" +
                        (part?.name ?: breakPartId) +
                        "」を壊した！ ドロップ率アップ！")
                    val (bx, by) = coords(current)
                    fx += FxEvent(DungeonRules.FX_EXPLOSION, bx, by)
                }
            }
            replace(updated)
            if (attacker != null) motion(attacker,
                DungeonRules.MOTION_ATTACK)
            motion(current, DungeonRules.MOTION_HIT)
            if (hp <= 0) {
                motion(current, DungeonRules.MOTION_DOWN)
                addLog(current.name + "を倒した！")
            }
            return dealt
        }
        fun heal(target: BattleActor, amount: Int): Int {
            val current = actor(target.id) ?: return 0
            val blocked = amount.coerceAtLeast(0) *
                (100 - current.healBlockPercent) / 100
            val healed = minOf(blocked,
                current.maxHp - current.hp)
            if (healed > 0) {
                replace(current.copy(hp = current.hp + healed))
                val (x, y) = coords(current)
                fx += FxEvent(DungeonRules.FX_HEAL, x, y)
            }
            return healed
        }
        fun checkEnd() {
            if (result.isNotEmpty()) return
            if (alive("ENEMY").isEmpty()) result = "VICTORY"
            else if (alive("OWN").isEmpty()) result = "DEFEAT"
        }
        fun retarget(
            command: BattleCommand, actor: BattleActor,
            scope: SkillScope
        ): List<BattleActor> = when (scope) {
            SkillScope.ENEMY -> listOfNotNull(
                actor(command.targetId)?.takeIf {
                    it.alive && it.side != actor.side
                } ?: alive(if (actor.side == "OWN") "ENEMY" else "OWN")
                    .firstOrNull())
            SkillScope.ALL_ENEMIES ->
                alive(if (actor.side == "OWN") "ENEMY" else "OWN")
            SkillScope.ALLY -> listOfNotNull(
                actor(command.targetId)?.takeIf {
                    it.side == actor.side
                } ?: alive(actor.side).firstOrNull())
            SkillScope.ALL_ALLIES ->
                actors.filter { it.side == actor.side }
            SkillScope.SELF -> listOfNotNull(actor(actor.id))
        }
        fun applyReaction(attacker: BattleActor,
            target: BattleActor, element: String, dealt: Int) {
            val reaction = Phase4BattleRules.reaction(
                element, target.element) ?: return
            var triggered = false
            for (effect in reaction.effects) {
                if (rng.nextDouble() >= effect.chance) continue
                val subject = actor(
                    if (effect.target == ReactionTarget.ATTACKER)
                        attacker.id else target.id) ?: continue
                if (!subject.alive) continue
                triggered = true
                val pct = (effect.magnitude * 100).toInt()
                when (effect.kind) {
                    ReactionEffectKind.ATTACK_UP,
                    ReactionEffectKind.ATTACK_DOWN -> {
                        val signed = if (effect.kind ==
                            ReactionEffectKind.ATTACK_UP) pct
                            else -pct
                        replace(subject.copy(
                            attackPercent = signed,
                            attackPercentTurns =
                                effect.durationTurns))
                    }
                    ReactionEffectKind.SPEED_DOWN ->
                        replace(subject.copy(
                            speedPercent = -pct,
                            speedPercentTurns =
                                effect.durationTurns))
                    ReactionEffectKind.VULNERABLE ->
                        replace(subject.copy(
                            vulnerablePercent = pct,
                            vulnerableTurns =
                                effect.durationTurns))
                    ReactionEffectKind.DAMAGE_OVER_TIME -> {
                        val resist = passiveEffects(subject).any {
                            it.kind == PassiveEffectKind.DOT_RESIST
                        } && rng.nextDouble() < 0.40
                        if (!resist) replace(subject.copy(
                            dotPercent = maxOf(
                                subject.dotPercent, pct),
                            dotTurns = maxOf(subject.dotTurns,
                                effect.durationTurns)))
                    }
                    ReactionEffectKind.DEFENDER_HEAL,
                    ReactionEffectKind.ATTACKER_HEAL ->
                        heal(subject,
                            (subject.maxHp * effect.magnitude)
                                .toInt().coerceAtLeast(1))
                    ReactionEffectKind.DRAIN ->
                        heal(subject,
                            (dealt * effect.magnitude).toInt())
                    ReactionEffectKind.PARALYZE -> {
                        val resist = passiveEffects(subject).any {
                            it.kind ==
                                PassiveEffectKind.STATUS_RESIST
                        } && rng.nextDouble() < 0.40
                        if (!resist) replace(subject.copy(
                            sleep = maxOf(subject.sleep,
                                effect.durationTurns)))
                    }
                    ReactionEffectKind.BONUS_DAMAGE ->
                        damage(subject,
                            (dealt * effect.magnitude).toInt()
                                .coerceAtLeast(1), attacker)
                    ReactionEffectKind.CLEANSE ->
                        replace(subject.copy(
                            attackPercent = 0,
                            attackPercentTurns = 0,
                            speedPercent = 0,
                            speedPercentTurns = 0,
                            vulnerablePercent = 0,
                            vulnerableTurns = 0,
                            dotPercent = 0, dotTurns = 0,
                            healBlockPercent = 0,
                            healBlockTurns = 0,
                            poisonTurns = 0))
                    ReactionEffectKind.HEAL_BLOCK ->
                        replace(subject.copy(
                            healBlockPercent = pct,
                            healBlockTurns =
                                effect.durationTurns))
                    ReactionEffectKind.AP_GAIN -> {
                        val a = actor(attacker.id)
                        if (a != null && a.side == "OWN")
                            replace(a.copy(ap =
                                Phase4BattleRules
                                    .gainApImmediate(a.ap,
                                        effect.magnitude.toInt())))
                    }
                }
            }
            if (triggered) addLog("属性反応「" + reaction.nameJa +
                "」！" + reaction.descriptionJa)
        }
        fun strike(
            attacker: BattleActor, target: BattleActor,
            base: Int, element: String, label: String,
            drainFraction: Double = 0.0, sleepTurns: Int = 0,
            poisonTurns: Int = 0, breakPartId: String = "",
            isBasic: Boolean = false
        ) {
            val currentAttacker = actor(attacker.id) ?: return
            val currentTarget = actor(target.id) ?: return
            if (!currentAttacker.alive || !currentTarget.alive) return
            // Phase 4 multipliers: reaction attack percent,
            // passive attack-up, weakness-chain pending bonus.
            var effectiveBase = base.toDouble() *
                (100 + currentAttacker.attackPercent) / 100.0
            val passiveAtk = passiveEffects(currentAttacker)
                .filter { it.kind == PassiveEffectKind.ATTACK_UP }
                .sumOf { it.magnitude }
            effectiveBase *= (1.0 + passiveAtk)
            if (currentAttacker.side == "OWN") {
                effectiveBase *= pendingChainMultiplier
                pendingChainMultiplier = 1.0
            }
            val hit = DungeonRules.rollHit(
                effectiveBase.toInt().coerceAtLeast(1), element,
                currentTarget.element,
                rng, canStatus = true,
                attackerHpFrac = currentAttacker.hp.toDouble() /
                    currentAttacker.maxHp)
            var resisted = hit.dmg.toDouble()
            if (currentTarget.side == "OWN") {
                val body = bodyOf(currentTarget)
                val hasResist = body?.slotAffixes?.values
                    ?.mapNotNull(AffixCatalogue::byId)
                    ?.any { it.resistElement == element } == true
                if (hasResist) resisted *= 0.8
                val passiveResist = passiveEffects(currentTarget)
                    .filter {
                        it.kind ==
                            PassiveEffectKind.ELEMENT_RESIST &&
                            it.element == element
                    }.sumOf { it.magnitude }
                resisted *= (1.0 - passiveResist)
            }
            resisted *= (100 + currentTarget.vulnerablePercent) /
                100.0
            if (currentTarget.defending)
                resisted *= Phase4BattleRules
                    .INTENT_DEFEND_MULTIPLIER
            if (battle0.round <=
                currentTarget.defenselessUntilRound)
                resisted *= Phase4BattleRules
                    .DEFENSELESS_DAMAGE_MULTIPLIER
            val dealt = damage(currentTarget,
                resisted.toInt().coerceAtLeast(1),
                currentAttacker, breakPartId)
            val after = actor(currentTarget.id)
            if (after != null && after.alive) {
                val statusResist = passiveEffects(after).any {
                    it.kind == PassiveEffectKind.STATUS_RESIST
                } && rng.nextDouble() < 0.40
                val dotResist = passiveEffects(after).any {
                    it.kind == PassiveEffectKind.DOT_RESIST
                } && rng.nextDouble() < 0.40
                replace(after.copy(
                    sleep = if (statusResist) after.sleep
                        else maxOf(after.sleep, hit.sleep,
                            sleepTurns),
                    poisonTurns = if (dotResist)
                        after.poisonTurns
                        else maxOf(after.poisonTurns,
                            poisonTurns)))
            }
            var drain = hit.drain +
                (dealt * drainFraction).toInt()
            if (isBasic) {
                val lifesteal = passiveEffects(currentAttacker)
                    .filter {
                        it.kind == PassiveEffectKind.LIFESTEAL
                    }.sumOf { it.magnitude }
                drain += (dealt * lifesteal).toInt()
            }
            if (drain > 0) heal(currentAttacker, drain)
            addLog(currentAttacker.name + "の" + label + "！" +
                currentTarget.name + "に" + dealt + "ダメージ" +
                DungeonRules.effNote(element, currentTarget.element) +
                DungeonRules.skillNote(hit.skill))
            // Phase 4: element reaction on top of effectiveness.
            if (actor(currentTarget.id)?.alive == true &&
                actor(currentAttacker.id)?.alive == true)
                applyReaction(currentAttacker, currentTarget,
                    element, dealt)
            // Phase 4: weakness chain + AP + discovery.
            if (currentAttacker.side == "OWN" &&
                currentTarget.side == "ENEMY" &&
                Phase4BattleRules.isWeakness(element,
                    currentTarget.element)) {
                chainCount++
                val bonus = Phase4BattleRules
                    .chainBonus(chainCount)
                pendingChainMultiplier =
                    bonus.nextDamageMultiplier
                val a = actor(currentAttacker.id)
                if (a != null && a.alive) replace(a.copy(ap =
                    Phase4BattleRules.gainApImmediate(a.ap,
                        Phase4BattleRules.AP_WEAKNESS_BONUS +
                            bonus.extraAp)))
                next = next.copy(discoveredWeaknesses =
                    next.discoveredWeaknesses +
                        (currentTarget.species + "|" + element))
                addLog("弱点連鎖 " + chainCount + "！ 次の味方の" +
                    "ダメージ" +
                    (bonus.nextDamageMultiplier * 100).toInt() +
                    "%・AP+" +
                    (Phase4BattleRules.AP_WEAKNESS_BONUS +
                        bonus.extraAp))
            }
            checkEnd()
        }
        fun applySkill(
            attacker: BattleActor, skill: PartSkill,
            element: String, label: String,
            command: BattleCommand, multiplier: Double,
            power: Int
        ) {
            val targets = retarget(command, attacker, skill.scope)
            when (skill.effect) {
                PartEffect.HEAL -> {
                    val amount = (attacker.attack * multiplier)
                        .toInt() + power
                    var total = 0
                    for (target in targets) total += heal(target, amount)
                    addLog(attacker.name + "の" + label +
                        "！ HP+" + total)
                }
                PartEffect.BUFF -> {
                    val bonus = power.coerceAtLeast(1)
                    for (target in targets) {
                        val current = actor(target.id) ?: continue
                        replace(current.copy(
                            attackBonus = current.attackBonus + bonus))
                    }
                    addLog(attacker.name + "の" + label +
                        "！ 攻撃+" + bonus)
                }
                else -> {
                    val base = (attacker.attack * multiplier)
                        .toInt() + power + attacker.attackBonus
                    for (target in targets) {
                        if (result.isNotEmpty()) break
                        strike(attacker, target, base, element,
                            label,
                            drainFraction = skill.drain,
                            sleepTurns = skill.sleepTurns,
                            poisonTurns = skill.poisonTurns,
                            breakPartId = command.breakPartId)
                    }
                }
            }
        }
        fun useSkill(
            attacker: BattleActor, part: PartDef,
            command: BattleCommand
        ) {
            val body = next.ownBodies.firstOrNull {
                it.id == attacker.bodyId
            }
            val multiplier = if (body != null)
                OwnMonsterRules.skillMultiplier(body, part)
            else part.skill.multiplier
            val profLevel = if (body != null)
                OwnMonsterRules.proficiencyLevel(
                    OwnMonsterRules.proficiencyUses(body, part.id))
            else 1
            if (body != null) {
                next = next.copy(ownBodies = next.ownBodies.map {
                    if (it.id == body.id)
                        OwnMonsterRules.recordSkillUse(it, part.id)
                    else it
                })
            }
            applySkill(attacker, part.skill, part.element,
                part.skill.name, command, multiplier,
                part.skill.power + (profLevel - 1) * 2)
        }
        fun useSynergy(
            attacker: BattleActor, synergy: SynergyDef,
            command: BattleCommand
        ) {
            applySkill(attacker, synergy.skill, synergy.element,
                "シナジー「" + synergy.name + "」", command,
                synergy.skill.multiplier, synergy.skill.power)
        }
        fun consumeItem(kind: String) {
            next = next.copy(
                bagItems = next.bagItems.toMutableList()
                    .apply { remove(kind) })
        }
        fun useItem(actor: BattleActor, command: BattleCommand) {
            val kind = command.itemKind
            if (kind !in next.bagItems) return
            val stoneId = DungeonRules.stoneIdOf(kind)
            if (stoneId != null) {
                val stone = next.namedStones.firstOrNull {
                    it.id == stoneId
                } ?: return
                consumeItem(kind)
                next = next.copy(
                    namedStones = next.namedStones - stone)
                val spell = stone.spell
                addLog(actor.name + "は魔石「" + spell.name +
                    "」を使った！ " + NamingMagic.describe(spell))
                if (NamingMagic.EFFECT_HEAL in spell.effects) {
                    for (ally in actors.filter {
                        it.side == actor.side
                    }) heal(ally, spell.power)
                }
                val targets = when (spell.form) {
                    NamingMagic.FORM_ORB, NamingMagic.FORM_LANCE ->
                        retarget(command, actor, SkillScope.ENEMY)
                    else -> alive("ENEMY")
                }
                var total = 0
                for (target in targets) {
                    if (result.isNotEmpty()) break
                    val before = actor(target.id)?.hp ?: 0
                    strike(actor, target, spell.power, spell.element,
                        "魔法「" + spell.name + "」",
                        sleepTurns = if (NamingMagic.EFFECT_FREEZE
                            in spell.effects) 2 else 0,
                        poisonTurns = if (NamingMagic.EFFECT_POISON
                            in spell.effects) 3 else 0,
                        breakPartId = command.breakPartId)
                    total += before - (actor(target.id)?.hp ?: 0)
                }
                if (NamingMagic.EFFECT_DRAIN in spell.effects &&
                    total > 0) heal(actor, total)
                return
            }
            consumeItem(kind)
            when (kind) {
                "POTION", "APPLE" -> {
                    val target = actor(command.targetId)
                        ?: alive("OWN").firstOrNull() ?: return
                    val amount = if (kind == "POTION") 50 else 25
                    val healed = heal(target, amount)
                    addLog(actor.name + "は" +
                        DungeonRules.itemLabel(kind) + "を使った！" +
                        target.name + " HP+" + healed)
                }
                "POWER" -> {
                    val target = actor(command.targetId) ?: actor
                    val current = actor(target.id) ?: return
                    replace(current.copy(
                        attackBonus = current.attackBonus + 3))
                    addLog(actor.name + "はちからのタネを使った！" +
                        current.name + " 攻撃+3")
                }
                "WARP" -> {
                    result = "FLED"
                    addLog("帰還のオーブ！ バトルから離脱した")
                }
                DungeonRules.RETURN_KIND -> {
                    result = "RETURNED"
                    addLog("帰還の羽！ 街へ戻った")
                }
                else -> {
                    val element = DungeonRules.orbElement(kind)
                        ?: return
                    val target = retarget(command, actor,
                        SkillScope.ENEMY).firstOrNull() ?: return
                    strike(actor, target, 16 + next.dungeonRun.depth,
                        element, DungeonRules.itemLabel(kind),
                        breakPartId = command.breakPartId)
                }
            }
        }
        fun enemyCommand(actor: BattleActor): BattleCommand {
            val targets = alive("OWN")
            if (targets.isEmpty()) return BattleCommand("ATTACK")
            val target = if (rng.nextInt(100) < 35)
                targets.minByOrNull { it.hp } ?: targets.first()
            else targets[rng.nextInt(targets.size)]
            // Phase 4: enemies act on their telegraphed intent.
            when (actor.intentKind) {
                IntentKind.CHARGE.name ->
                    return BattleCommand("CHARGE", actor.id)
                IntentKind.BIG_MOVE.name ->
                    return BattleCommand("BIG_MOVE", target.id)
                IntentKind.DEFEND.name ->
                    return BattleCommand("DEFEND", actor.id)
                IntentKind.HEAL.name ->
                    return BattleCommand("HEAL_INTENT", actor.id)
                IntentKind.SKILL.name -> {
                    if (actor.isBoss) {
                        val synergies = SynergyCatalogue.unlocked(
                            actor.wornPartIds.filter {
                                it !in actor.brokenPartIds
                            }.toSet())
                        if (synergies.isNotEmpty() &&
                            rng.nextInt(100) < 40) {
                            val synergy = synergies[
                                rng.nextInt(synergies.size)]
                            val targetId = when (
                                synergy.skill.scope) {
                                SkillScope.ALLY,
                                SkillScope.ALL_ALLIES,
                                SkillScope.SELF -> actor.id
                                else -> target.id
                            }
                            return BattleCommand("SYNERGY",
                                targetId, synergyId = synergy.id)
                        }
                        val pool = actor.wornParts.filter {
                            it.id !in actor.brokenPartIds
                        }
                        if (pool.isNotEmpty()) {
                            val part = pool[
                                rng.nextInt(pool.size)]
                            val targetId = when (part.skill.scope) {
                                SkillScope.ALLY,
                                SkillScope.ALL_ALLIES,
                                SkillScope.SELF -> actor.id
                                else -> target.id
                            }
                            return BattleCommand("SKILL",
                                targetId, part.id)
                        }
                    }
                    // Ordinary enemy species skill: element
                    // strike at intent power.
                    return BattleCommand("ENEMY_SKILL", target.id)
                }
                else -> return BattleCommand("ATTACK", target.id)
            }
        }

        val order = turnOrder(battle0.copy(actors = actors))
        var ambushLogged = false
        for (snapshot in order) {
            if (result.isNotEmpty()) break
            var actor = actor(snapshot.id) ?: continue
            if (!actor.alive) continue
            // Phase 4b preemptive strike: the ambushed side
            // skips round 1.
            if (battle0.round == 1 &&
                battle0.preemptive.isNotEmpty()) {
                val ambushedSide =
                    if (battle0.preemptive == "PLAYER")
                        "ENEMY" else "OWN"
                if (actor.side == ambushedSide) {
                    if (!ambushLogged) {
                        ambushLogged = true
                        addLog(if (ambushedSide == "ENEMY")
                            "先制攻撃！ 敵は動けない！"
                        else "不意打ち！ 味方は動けない！")
                    }
                    continue
                }
            }
            // Phase 4 turn-start: passive regen, reaction DoT.
            val regen = passiveEffects(actor)
                .filter { it.kind == PassiveEffectKind.REGEN }
                .sumOf { it.magnitude }
            if (regen > 0 && actor.hp < actor.maxHp) {
                heal(actor, (actor.maxHp * regen).toInt()
                    .coerceAtLeast(1))
                actor = actor(snapshot.id) ?: continue
            }
            if (actor.dotTurns > 0 && actor.dotPercent > 0) {
                replace(actor.copy(
                    dotTurns = actor.dotTurns - 1))
                addLog(actor.name + "は継続ダメージを受けている！")
                damage(actor, (actor.maxHp * actor.dotPercent /
                    100).coerceAtLeast(1), null)
                checkEnd()
                actor = actor(snapshot.id) ?: continue
                if (!actor.alive || result.isNotEmpty()) continue
            }
            if (actor.poisonTurns > 0) {
                replace(actor.copy(
                    poisonTurns = actor.poisonTurns - 1))
                addLog(actor.name + "は毒に蝕まれている！")
                damage(actor, 6, null)
                checkEnd()
                actor = actor(snapshot.id) ?: continue
                if (!actor.alive || result.isNotEmpty()) continue
            }
            if (actor.sleep > 0) {
                replace(actor.copy(sleep = actor.sleep - 1))
                addLog(actor.name + "は眠っている…")
                continue
            }
            val command = if (actor.side == "OWN")
                battle0.commands[actor.id]
                    ?: BattleCommand("ATTACK",
                        alive("ENEMY").firstOrNull()?.id ?: "")
            else enemyCommand(actor)
            when (command.kind) {
                "FLEE" -> {
                    val fastestEnemy = alive("ENEMY")
                        .maxOfOrNull { it.speed } ?: 0
                    val chance = (FLEE_PERCENT + actor.speed -
                        fastestEnemy).coerceIn(25, 90)
                    if (rng.nextInt(100) < chance) {
                        result = "FLED"
                        addLog("うまく逃げ切れた！")
                    } else {
                        addLog("逃げられなかった！")
                    }
                }
                "SKILL" -> {
                    val part = PartCatalogue.byId(command.partId)
                    if (part != null) useSkill(actor, part, command)
                }
                "SYNERGY" -> {
                    val synergy = SynergyCatalogue.byId(
                        command.synergyId)
                    if (synergy != null)
                        useSynergy(actor, synergy, command)
                }
                "STRIP" -> {
                    val target = actor(command.targetId)
                    if (target != null && target.alive &&
                        command.breakPartId in
                            target.breakablePartIds) {
                        val stacks = ((target.stripStacks[
                            command.breakPartId] ?: 0) + 1)
                            .coerceAtMost(Phase4BattleRules
                                .MAX_STRIP_STACKS)
                        replace(target.copy(stripStacks =
                            target.stripStacks +
                                (command.breakPartId to stacks)))
                        replace(actor.copy(
                            defenselessUntilRound =
                                battle0.round + 1))
                        val part = PartCatalogue.byId(
                            command.breakPartId)
                        val updated = actor(target.id) ?: target
                        addLog(actor.name + "は「" +
                            (part?.name ?: command.breakPartId) +
                            "」をはぎとろうとした！ ドロップ率" +
                            dropChancePercent(updated,
                                command.breakPartId) +
                            "%（無防備になった）")
                        motion(actor, DungeonRules.MOTION_ATTACK)
                    }
                }
                "CHARGE" -> {
                    val part = PartCatalogue.byId(
                        actor.chargedPartId)
                    addLog(actor.name + "は大技を溜めている！" +
                        if (part != null)
                            "「" + part.name +
                                "」を壊せば止められる！"
                        else "")
                }
                "BIG_MOVE" -> {
                    val mult = Phase4BattleRules
                        .bigMoveMultiplierAfterBreak(
                            actor.chargedPartId, chargeBroken)
                    if (mult <= 0.0) {
                        addLog(actor.name +
                            "の大技は部位破壊で止まった！")
                    } else {
                        if (mult < 1.0) addLog(actor.name +
                            "の大技は部位破壊で弱まった！")
                        for (target in alive("OWN")) {
                            if (result.isNotEmpty()) break
                            strike(actor, target,
                                (actor.attack *
                                    actor.intentPower * mult)
                                    .toInt().coerceAtLeast(1),
                                actor.element, "大技")
                        }
                    }
                    chargeBroken = emptySet()
                    val a = actor(actor.id)
                    if (a != null) replace(a.copy(
                        chargedPartId = ""))
                }
                "DEFEND" -> addLog(actor.name +
                    "は身を守っている")
                "HEAL_INTENT" -> {
                    val healed = heal(actor,
                        (actor.maxHp * Phase4BattleRules
                            .INTENT_HEAL_FRACTION).toInt()
                            .coerceAtLeast(1))
                    addLog(actor.name + "は回復した！ HP+" + healed)
                }
                "ENEMY_SKILL" -> {
                    val target = retarget(command, actor,
                        SkillScope.ENEMY).firstOrNull()
                    if (target != null) strike(actor, target,
                        (actor.attack * actor.intentPower)
                            .toInt().coerceAtLeast(1),
                        actor.element,
                        DungeonRules.skillName(actor.element))
                }
                "ITEM" -> useItem(actor, command)
                else -> {
                    val target = retarget(command, actor,
                        SkillScope.ENEMY).firstOrNull()
                    if (target != null) {
                        val bonus = actor.attackBonus +
                            if (actor.side == "OWN")
                                next.dungeonRun.attackBonus +
                                    next.attackUpgrade * 2
                            else 0
                        strike(actor, target, actor.attack + bonus,
                            actor.element, "こうげき",
                            breakPartId = command.breakPartId,
                            isBasic = true)
                    }
                }
            }
            checkEnd()
        }

        val hp = actors.filter { it.side == "OWN" }
            .associate { (it.bodyId ?: it.id) to it.hp }
        val run = next.dungeonRun
        return when (result) {
            "VICTORY" -> victory(next, battle0, actors, hp,
                log, motions, fx, rng)
            "DEFEAT" -> {
                // Losing a defense battle loses the territory
                // (user choice B). Other map battles just end.
                // A dungeon defeat loses half of this dive's
                // gold/items — never bodies, parts, eggs or
                // territories (Phase 4b stakes).
                val after = if (battle0.mapKind == "DEFENSE")
                    Phase3Rules.loseTerritory(
                        next, battle0.territoryCellId)
                else next
                val staged = after.copy(
                    message = if (battle0.mapKind == "DEFENSE")
                        "【マップ】防衛に失敗し、領地を失った…"
                    else after.message,
                    dungeonRun = syncParty(after, run.copy(
                        active = false, battle = null,
                        lastBattleResult = "敗北… 街に戻った",
                        battleResultSeq =
                            run.battleResultSeq + 1,
                        fx = fx, motions = motions), hp))
                if (staged.dungeonRun.trialActive) {
                    // Trial defeat: run ends, everything kept,
                    // tier rewards still paid. No dive stakes.
                    Phase5Rules.finishTrial(
                        staged, "敗北", rng)
                } else if (battle0.mapKind.isNotBlank()) {
                    staged.copy(dungeonRun = say(
                        staged.dungeonRun,
                        "全員倒れてしまった… 街に戻った"))
                } else {
                    val loss = Phase4DungeonRules
                        .applyDefeatLoss(staged, rng)
                    loss.state.copy(dungeonRun = say(
                        loss.state.dungeonRun,
                        "全員倒れてしまった… 街に戻った" +
                            Phase4DungeonRules.lossNote(
                                loss.goldLost, loss.itemsLost)))
                }
            }
            "RETURNED" -> {
                val staged = next.copy(dungeonRun = say(
                    syncParty(next, run.copy(
                        active = false, battle = null,
                        diveGold = 0, diveItems = emptyList(),
                        fx = fx, motions = motions), hp),
                    "帰還の羽！ 拾ったものを持って街に戻った"))
                if (staged.dungeonRun.trialActive)
                    Phase5Rules.finishTrial(
                        staged, "帰還", rng)
                else staged.copy(dungeonRun =
                    staged.dungeonRun.copy(
                        lastBattleResult = "帰還の羽で街に戻った",
                        battleResultSeq =
                            staged.dungeonRun.battleResultSeq + 1))
            }
            "FLED" -> {
                val staged = next.copy(dungeonRun = say(
                    syncParty(next, run.copy(
                        // Map battles return to town; a fled
                        // defense stays due until its deadline.
                        active = battle0.mapKind.isBlank(),
                        battle = null, encounterGrace = 5,
                        fx = fx, motions = motions), hp),
                    "バトルから離脱した"))
                val noted = staged.copy(dungeonRun =
                    staged.dungeonRun.copy(
                        lastBattleResult = "バトルから離脱した",
                        battleResultSeq =
                            staged.dungeonRun.battleResultSeq + 1))
                if (noted.dungeonRun.trialActive &&
                    noted.dungeonRun.trialEp <= 0)
                    Phase5Rules.finishTrial(
                        noted, "終了（EP切れ）", rng)
                else noted
            }
            else -> {
                val nextRound = battle0.round + 1
                val refreshed = actors.map { a ->
                    var b = a
                    if (b.side == "OWN" && b.alive)
                        b = b.copy(ap = Phase4BattleRules
                            .gainAp(b.ap, false))
                    fun tick(turns: Int) =
                        (turns - 1).coerceAtLeast(0)
                    b = b.copy(
                        attackPercentTurns =
                            tick(b.attackPercentTurns),
                        attackPercent = if (
                            b.attackPercentTurns <= 1) 0
                            else b.attackPercent,
                        speedPercentTurns =
                            tick(b.speedPercentTurns),
                        speedPercent = if (
                            b.speedPercentTurns <= 1) 0
                            else b.speedPercent,
                        vulnerableTurns = tick(b.vulnerableTurns),
                        vulnerablePercent = if (
                            b.vulnerableTurns <= 1) 0
                            else b.vulnerablePercent,
                        dotPercent = if (b.dotTurns <= 0) 0
                            else b.dotPercent,
                        healBlockTurns = tick(b.healBlockTurns),
                        healBlockPercent = if (
                            b.healBlockTurns <= 1) 0
                            else b.healBlockPercent)
                    if (b.side == "ENEMY" && b.alive)
                        withIntent(b, nextRound, rng)
                    else b
                }
                val battle = battle0.copy(
                    actors = refreshed,
                    commands = emptyMap(),
                    round = nextRound,
                    log = log.takeLast(8),
                    chargeBrokenPartIds = chargeBroken,
                    lastChainCount = chainCount
                )
                next.copy(dungeonRun = say(
                    syncParty(next, run.copy(
                        battle = battle, fx = fx, motions = motions),
                        hp),
                    log.lastOrNull() ?: ""))
            }
        }
    }

    private fun victory(
        state: QuestState, battle: CommandBattle,
        actors: List<BattleActor>, hpIn: Map<String, Int>,
        log: MutableList<String>, motions: List<MotionEvent>,
        fx: List<FxEvent>, rng: Random
    ): QuestState {
        var next = state
        val enemies = actors.filter { it.side == "ENEMY" }
        val p5 = Phase5Rules.bonuses(next)
        val gold = enemies.sumOf {
            when {
                it.species == SpeciesCatalog.FINAL_BOSS.name ->
                    DungeonRules.FINAL_BOSS_GOLD
                it.isBoss -> 150
                it.rare -> 90
                else -> 30
            }
        } * (100 + p5.goldPercent) / 100
        val xp = enemies.sumOf {
            if (it.isBoss) 150 + next.dungeonRun.depth * 5
            else 20 + next.dungeonRun.depth * 5
        } * (100 + p5.xpPercent) / 100
        val drops = mutableListOf<PartDef>()
        val dropSources = mutableMapOf<String, String>()
        // Fortune affixes + place drop bonus (Phase 2), plus
        // Phase 5 charm / skill-tree drop bonus.
        val today = java.time.LocalDate.now().toEpochDay()
        val dropBonus = Phase5Rules.totalDropBonusPercent(next)
        val areaLabel = when (next.dungeonRun.area) {
            "forest" -> "もり"
            "ocean" -> "うみ"
            "volcano" -> "かざん"
            else -> "どうくつ"
        }
        fun recordDrop(part: PartDef, enemy: BattleActor) {
            drops += part
            dropSources[part.id] = enemy.name + "（" + areaLabel +
                " B" + next.dungeonRun.depth + "F）"
        }
        var eggGain = 0
        for (enemy in enemies) {
            if (enemy.isBoss) {
                // Guaranteed: one of the parts the boss wore;
                // a broken worn part is the one you get.
                val broken = enemy.brokenParts
                val worn = enemy.wornParts
                recordDrop(when {
                    broken.isNotEmpty() ->
                        broken[rng.nextInt(broken.size)]
                    worn.isNotEmpty() ->
                        worn[rng.nextInt(worn.size)]
                    else -> PartCatalogue.rollBossParts(rng).first()
                }, enemy)
                if (battle.lord ||
                    enemy.species ==
                    SpeciesCatalog.FINAL_BOSS.name ||
                    rng.nextInt(100) < 35) eggGain++
            } else {
                val broken = enemy.brokenParts
                // Phase 4: はぎとる stacks raise the displayed
                // chance; roll each worked-loose part with it.
                val stripped = enemy.stripStacks.keys
                    .mapNotNull(PartCatalogue::byId)
                if (stripped.isNotEmpty()) {
                    for (part in stripped) {
                        if (rng.nextInt(100) <
                            dropChancePercent(enemy, part.id,
                                dropBonus))
                            recordDrop(part, enemy)
                    }
                } else if (broken.isNotEmpty()) {
                    // Part breaking: 8% -> 60% for broken parts.
                    for (part in broken) {
                        if (rng.nextInt(100) <
                            PartCatalogue.BROKEN_DROP_PERCENT)
                            recordDrop(part, enemy)
                    }
                } else {
                    PartCatalogue.rollDrop(enemy.species, rng,
                        percent = PartCatalogue.DROP_PERCENT +
                            dropBonus)
                        ?.let { recordDrop(it, enemy) }
                }
                if (rng.nextInt(100) < 1) eggGain++
            }
        }

        // Phase 4b guarantees: a carrier symbol always drops a
        // part; a FOE always drops an affixed part.
        var guaranteedAffixPartId = ""
        if (battle.symbolKind == "FOE" ||
            (battle.symbolKind == "CARRIER" && drops.isEmpty())) {
            val main = enemies.firstOrNull()
            if (main != null) {
                val donor = PartCatalogue.dropsFor(main.species)
                val part = when {
                    donor.isNotEmpty() ->
                        donor[rng.nextInt(donor.size)]
                    battle.symbolKind == "FOE" -> PartCatalogue.all
                        .filter { it.rarity >= 2 }
                        .let { it[rng.nextInt(it.size)] }
                    else -> PartCatalogue.all[
                        rng.nextInt(PartCatalogue.all.size)]
                }
                recordDrop(part, main)
                if (battle.symbolKind == "FOE")
                    guaranteedAffixPartId = part.id
                log += if (battle.symbolKind == "FOE")
                    "徘徊する強敵を倒した！ 良いパーツを落とした！"
                else "パーツ持ちを倒した！ パーツ確定ドロップ！"
            }
        }
        val partyIds = OwnMonsterRules.party(next)
            .map { it.id }.toSet()
        val hp = hpIn.toMutableMap()
        val bossNames = enemies.filter { it.isBoss }
            .map { it.name }
        val grownBodies = next.ownBodies.map { body ->
            if (body.id !in partyIds) body
            else {
                val oldMax = OwnMonsterRules.stats(body).maxHp
                val (grown, levels) =
                    OwnMonsterRules.awardXp(body, xp)
                if (levels > 0) {
                    log += body.name + " が Lv" + grown.level +
                        " になった！"
                    val gain = OwnMonsterRules.stats(grown).maxHp -
                        oldMax
                    if ((hp[body.id] ?: 0) > 0) {
                        hp[body.id] = ((hp[body.id] ?: 0) + gain)
                            .coerceAtMost(
                                OwnMonsterRules.stats(grown).maxHp)
                    }
                }
                if (bossNames.isEmpty()) grown
                else grown.copy(history = grown.history +
                    bossNames.map { bossName ->
                        BodyHistoryEvent("BOSS_DEFEAT",
                            OwnMonsterRules.today(),
                            bossName + "を倒した（" + areaLabel +
                                " B" + next.dungeonRun.depth +
                                "F）",
                            areaLabel)
                    })
            }
        }
        val held = next.heldParts.toMutableMap()
        for (drop in drops) {
            held[drop.id] = (held[drop.id] ?: 0) + 1
        }
        // Phase 4: a shiny party member raises affix rates.
        val shinyBonus = if (OwnMonsterRules.party(next)
                .any { it.aptitude.shiny })
            (Phase4BattleRules.affixRateBonus(true) * 100)
                .toInt() else 0
        val dropInstances = drops.map { drop ->
            PartInstance(
                id = "part-" + java.util.UUID.randomUUID(),
                partId = drop.id,
                affixId = AffixCatalogue.roll(drop.rarity, rng,
                    bonusPercent = shinyBonus).ifBlank {
                    if (drop.id == guaranteedAffixPartId)
                        AffixCatalogue.all[
                            rng.nextInt(AffixCatalogue.all.size)].id
                    else ""
                },
                source = dropSources[drop.id] ?: "")
        }
        val affixNote = dropInstances
            .filter { it.affix != null }
            .joinToString("・") { it.displayName }
        var dexKills = next.dexKills
        for (enemy in enemies) {
            dexKills = dexKills + (enemy.species to
                (dexKills[enemy.species] ?: 0) + 1)
        }
        val rewardText = "勝利！ +" + gold + "G 経験値+" + xp +
            if (drops.isNotEmpty())
                " パーツ「" + drops.joinToString("・") { it.name } +
                    "」を手に入れた！" +
                    if (affixNote.isNotBlank())
                        " 接辞付き: " + affixNote else ""
            else ""
        log += rewardText
        if (eggGain > 0) log += "素体の卵を手に入れた！"
        val bossFx = if (battle.boss)
            fx + FxEvent(DungeonRules.FX_SUPERNOVA, 1, 0) else fx
        // Phase 4b item drops: vault key from a carrier symbol,
        // occasional 帰還の羽. Both join the dive ledger.
        var bagAfter = next.bagItems
        var floorItemsAfter = next.dungeonRun.items
        val diveItemsAfter = next.dungeonRun.diveItems
            .toMutableList()
        if (battle.keyDrop) {
            if (bagAfter.size < DungeonRules.BAG_CAP) {
                bagAfter = bagAfter + DungeonRules.VAULT_KEY_KIND
                diveItemsAfter += DungeonRules.VAULT_KEY_KIND
                log += "宝物庫の鍵を落とした！"
            } else {
                floorItemsAfter = floorItemsAfter + FloorItem(
                    DungeonRules.VAULT_KEY_KIND,
                    next.dungeonRun.px, next.dungeonRun.py)
                log += "宝物庫の鍵を落とした！（バッグがいっぱい）"
            }
        }
        if (battle.mapKind.isBlank() && rng.nextInt(100) < 8 &&
            bagAfter.size < DungeonRules.BAG_CAP) {
            bagAfter = bagAfter + DungeonRules.RETURN_KIND
            diveItemsAfter += DungeonRules.RETURN_KIND
            log += "帰還の羽を落とした！"
        }
        val run = syncParty(next.copy(ownBodies = grownBodies),
            next.dungeonRun.copy(
                // Map battles end back in town.
                active = battle.mapKind.isBlank(),
                battle = null,
                enemies = emptyList(),
                fields = emptyList(),
                items = floorItemsAfter,
                symbols = next.dungeonRun.symbols.filter {
                    it.id != battle.symbolId
                },
                diveGold = if (battle.mapKind.isBlank())
                    next.dungeonRun.diveGold + gold
                else next.dungeonRun.diveGold,
                diveItems = diveItemsAfter,
                encounterGrace = 5,
                bossClearedDepth = if (battle.boss)
                    next.dungeonRun.depth
                else next.dungeonRun.bossClearedDepth,
                fx = bossFx,
                motions = motions
            ), hp)
        val sourceKey = battle.sourceKey.ifBlank {
            EnemySourceRules.sourceKey(next, today)
        }
        next = next.copy(
            ownBodies = grownBodies,
            bagItems = bagAfter,
            heldParts = held,
            heldPartInstances = next.heldPartInstances +
                dropInstances,
            heldPartSources = next.heldPartSources + dropSources,
            sourceBattleCounts = if (battle.lord)
                next.sourceBattleCounts + (sourceKey to 0)
            else next.sourceBattleCounts +
                (sourceKey to
                    (next.sourceBattleCounts[sourceKey] ?: 0) + 1),
            eggs = (next.eggs + eggGain).coerceAtMost(999),
            dexKills = dexKills,
            finalBossKills = next.finalBossKills + enemies.count {
                it.species == SpeciesCatalog.FINAL_BOSS.name
            },
            tapRun = next.tapRun.copy(
                gold = (next.tapRun.gold + gold).coerceAtMost(999999)),
            dungeonRun = say(run, rewardText)
        )
        next = HuntQuestRules.recordVictory(
            next,
            speciesKilled = enemies.map { it.species },
            bossKills = enemies.count { it.isBoss },
            partBreaks = enemies.sumOf { it.brokenPartIds.size })
        if (battle.lord) {
            next = next.copy(dungeonRun = say(next.dungeonRun,
                "場所の主を倒した！ 素体の卵を手に入れた！"))
        }
        // Phase 3 map outcomes.
        val nowHour = System.currentTimeMillis() / 3600000L
        when (battle.mapKind) {
            "CLAIM" -> {
                val lord = enemies.firstOrNull { it.isBoss }
                val center = Phase3Rules.cellCenter(
                    battle.territoryCellId)
                next = Phase3Rules.claimTerritory(
                    next, battle.territoryCellId,
                    center?.first ?: next.lastPlaceLat,
                    center?.second ?: next.lastPlaceLon,
                    lord?.element ?: "",
                    lord?.species ?: "", today, nowHour)
                if (battle.wifiBaseHash.isNotBlank()) {
                    next = Phase3Rules.registerWifiBase(
                        next, battle.wifiBaseHash,
                        battle.territoryCellId,
                        next.lastPlaceLat, next.lastPlaceLon,
                        today)
                }
                next = next.copy(message =
                    "【マップ】場所の主を倒して領地を手に入れた！")
            }
            "DEFENSE" -> {
                next = Phase3Rules.defenseVictory(
                    next, battle.territoryCellId, today)
                next = next.copy(message =
                    "【マップ】防衛成功！ 領地を守り切った")
            }
            "RARE" -> {
                next = next.copy(
                    rareSpawns = next.rareSpawns
                        .filter { it.id != battle.rareSpawnId },
                    message =
                        "【マップ】限定レアを倒した！")
            }
        }
        // Phase 5 charm drops: boss 12%, lord 25%, FOE 8%.
        val charmChance = when {
            battle.lord -> 25
            battle.boss -> 12
            battle.symbolKind == "FOE" -> 8
            else -> 0
        }
        if (charmChance > 0 &&
            rng.nextInt(100) < charmChance) {
            val (granted, charm) =
                Phase5Rules.grantRandomCharm(next, rng)
            next = granted
            if (charm != null) {
                next = next.copy(dungeonRun = say(
                    next.dungeonRun,
                    "お守り「" + charm.name + "」を手に入れた！"))
            }
        }
        next = next.copy(dungeonRun = next.dungeonRun.copy(
            lastBattleResult = rewardText +
                if (eggGain > 0) " 素体の卵+1" else "",
            battleResultSeq =
                next.dungeonRun.battleResultSeq + 1,
            trialDefeats = next.dungeonRun.trialDefeats +
                if (next.dungeonRun.trialActive)
                    enemies.size else 0,
            trialBossDefeats =
                next.dungeonRun.trialBossDefeats +
                    if (next.dungeonRun.trialActive)
                        enemies.count { it.isBoss } else 0))
        next = DungeonRules.checkAchievements(next)
        // Phase 5 trial: EP exhausted ends the run after the
        // battle resolves, with tier rewards.
        if (next.dungeonRun.trialActive &&
            next.dungeonRun.trialEp <= 0) {
            return Phase5Rules.finishTrial(
                next, "終了（EP切れ）", rng)
        }
        return next
    }
}
