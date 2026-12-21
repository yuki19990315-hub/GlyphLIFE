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
    val brokenPartIds: Set<String> = emptySet()
) {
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
    /** ATTACK / SKILL / SYNERGY / ITEM / FLEE. */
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
    val allyBonusPercent: Int = 0
) {
    val ownActors: List<BattleActor>
        get() = actors.filter { it.side == "OWN" }
    val enemyActors: List<BattleActor>
        get() = actors.filter { it.side == "ENEMY" }
    fun actor(id: String): BattleActor? =
        actors.firstOrNull { it.id == id }
}

object CommandBattleRules {
    const val ENCOUNTER_PERCENT = 12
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
        area: String = "cave"
    ): QuestState {
        val ready = OwnMonsterRules.ensure(state)
        // After retiring the last body, an egg must hatch first.
        if (OwnMonsterRules.party(ready).isEmpty()) return ready
        val legacy = DungeonRules.start(ready, rng, area)
        val hp = fullPartyHp(ready)
        val run = syncParty(ready, legacy.dungeonRun.copy(
            enemies = emptyList(),
            fields = emptyList(),
            floorKind = normalizeFloorKind(legacy.dungeonRun.floorKind),
            battle = null,
            encounterGrace = 3,
            bossClearedDepth = 0,
            attackBonus = 0
        ), hp)
        val cleanRun = run.copy(
            message = normalizeMessage(run.message),
            log = run.log.map(::normalizeMessage))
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
     * One exploration step. Movement, stairs, traps, altars,
     * items and events reuse the existing floor logic, but no
     * enemy acts on the grid: battles happen only through
     * random encounters and boss-floor entry.
     */
    fun exploreStep(
        state: QuestState, dx: Int, dy: Int,
        rng: Random = Random.Default
    ): QuestState {
        val before = OwnMonsterRules.ensure(state)
        val runBefore = before.dungeonRun
        if (!runBefore.active || runBefore.battle != null) return before
        val hpBefore = partyHp(before)
        val legacyRun = syncParty(before, runBefore.copy(
            enemies = emptyList(), fields = emptyList()
        ), hpBefore)
        var next = DungeonRules.step(
            before.copy(dungeonRun = legacyRun), dx, dy, rng)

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
            heldParts = before.heldParts,
            heldPartInstances = before.heldPartInstances,
            hallOfFameBodies = before.hallOfFameBodies,
            heldPartSources = before.heldPartSources,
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
        var run = syncParty(next, next.dungeonRun.copy(
            fields = emptyList(),
            floorKind = normalizeFloorKind(next.dungeonRun.floorKind),
            message = normalizeMessage(next.dungeonRun.message),
            log = next.dungeonRun.log.map(::normalizeMessage)
        ), hp)
        next = next.copy(dungeonRun = run)

        if (!run.active) {
            // A trap can down the leader without ending the run
            // while another own monster still stands.
            if (hp.values.any { it > 0 } && run.hp <= 0) {
                run = say(run.copy(active = true),
                    "リーダーは倒れたが、仲間がまだ立っている！")
                next = next.copy(dungeonRun = run)
            } else {
                return next
            }
        }

        if (run.depth != runBefore.depth) {
            run = run.copy(encounterGrace = 3, enemies = emptyList())
            next = next.copy(dungeonRun = run)
            if (run.depth % 5 == 0 &&
                run.bossClearedDepth != run.depth) {
                val boss = next.dungeonRun.enemies
                    .firstOrNull { it.foe.isBoss }?.foe
                return startBossBattle(next, rng, boss)
            }
            return next
        }

        run = run.copy(enemies = emptyList())
        next = next.copy(dungeonRun = run)
        val moved = run.px != runBefore.px || run.py != runBefore.py
        if (!moved) return next
        if (run.encounterGrace > 0) {
            return next.copy(dungeonRun = run.copy(
                encounterGrace = run.encounterGrace - 1))
        }
        // Eggs hatch by walking (Phase 2 stretch): every
        // dungeon step warms the egg; at the threshold one
        // egg hatches on the spot. Instant town hatching
        // remains available too.
        if (next.eggs > 0) {
            val progress = next.eggStepProgress + 1
            next = if (progress >= Phase2Rules.EGG_HATCH_STEPS) {
                val hatched = OwnMonsterRules.hatchEgg(
                    next.copy(eggStepProgress = 0), rng)
                hatched.copy(dungeonRun = say(hatched.dungeonRun,
                    "歩いているうちに卵が孵化した！"))
            } else next.copy(eggStepProgress = progress)
            run = next.dungeonRun
        }
        val onEvent = run.event?.let {
            !it.done && it.x == run.px && it.y == run.py
        } == true
        if (!onEvent && rng.nextInt(100) < ENCOUNTER_PERCENT) {
            val today = java.time.LocalDate.now().toEpochDay()
            return if (EnemySourceRules.lordReady(next, today))
                startLordBattle(next, rng)
            else startEncounter(next, rng)
        }
        return next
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
        val bag = ready.bagItems.toMutableList().apply { remove(kind) }
        val base = ready.copy(bagItems = bag)
        return when (kind) {
            DungeonRules.EGG_KIND -> OwnMonsterRules.hatchEgg(
                base.copy(eggs = base.eggs + 1), rng)
            "WARP" -> base.copy(dungeonRun = say(
                run.copy(active = false,
                    fx = run.fx + FxEvent(DungeonRules.FX_TELEPORT,
                        run.px, run.py)),
                "帰還のオーブ！ 街に戻った"))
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
        wifiBaseHash: String = "", rareSpawnId: String = ""
    ): QuestState {
        val ready = OwnMonsterRules.ensure(state)
        val run = ready.dungeonRun
        if (!run.active || foes.isEmpty() ||
            OwnMonsterRules.party(ready).isEmpty()) return ready
        val hp = partyHp(ready)
        val allyBonus = Phase3Rules.allyBonusPercent(
            ready, territoryCellId)
        val own = OwnMonsterRules.party(ready).mapIndexed { i, body ->
            val stats = OwnMonsterRules.stats(body)
            val maxHp = stats.maxHp * (100 + allyBonus) / 100
            BattleActor(
                id = "own-" + body.id,
                bodyId = body.id,
                name = body.name,
                species = body.baseSpecies,
                element = stats.element,
                hp = (hp[body.id] ?: stats.maxHp)
                    .coerceAtMost(maxHp),
                maxHp = maxHp,
                attack = (stats.attack * (100 + allyBonus) / 100)
                    .coerceAtLeast(1),
                speed = stats.speed,
                side = "OWN",
                slotIndex = i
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
                if (actor.isBoss)
                    actor.copy(breakablePartIds = actor.wornPartIds)
                else actor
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
        val battle = CommandBattle(
            actors = own + enemies,
            boss = boss,
            log = listOf(intro),
            lord = lord,
            sourceKey = EnemySourceRules.sourceKey(
                ready, java.time.LocalDate.now().toEpochDay()),
            mapKind = mapKind,
            territoryCellId = territoryCellId,
            wifiBaseHash = wifiBaseHash,
            rareSpawnId = rareSpawnId,
            allyBonusPercent = allyBonus
        )
        val nextRun = syncParty(ready, run.copy(
            enemies = emptyList(),
            fields = emptyList(),
            battle = battle,
            fx = emptyList(),
            motions = emptyList()
        ), hp)
        return ready.copy(
            dexSeen = ready.dexSeen + foes.map { it.species },
            dungeonRun = say(nextRun, intro)
        )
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
        val nextBattle = battle.copy(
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
                synergy in SynergyCatalogue.unlocked(body) &&
                validSkillTarget(battle, actor, synergy.skill,
                    command.targetId) &&
                validBreakTarget(battle, command, synergy.skill)
        }
        "ITEM" -> validItemCommand(state, battle, command)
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
            kind == "TORCH" || kind == DungeonRules.EGG_KIND)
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
            else -> false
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
            val healed = minOf(amount.coerceAtLeast(0),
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
        fun strike(
            attacker: BattleActor, target: BattleActor,
            base: Int, element: String, label: String,
            drainFraction: Double = 0.0, sleepTurns: Int = 0,
            poisonTurns: Int = 0, breakPartId: String = ""
        ) {
            val currentAttacker = actor(attacker.id) ?: return
            val currentTarget = actor(target.id) ?: return
            if (!currentAttacker.alive || !currentTarget.alive) return
            val hit = DungeonRules.rollHit(
                base.coerceAtLeast(1), element, currentTarget.element,
                rng, canStatus = true,
                attackerHpFrac = currentAttacker.hp.toDouble() /
                    currentAttacker.maxHp)
            // Resist affix: -20% from the matching element.
            val resisted = if (currentTarget.side == "OWN") {
                val body = next.ownBodies.firstOrNull {
                    it.id == currentTarget.bodyId
                }
                val hasResist = body?.slotAffixes?.values
                    ?.mapNotNull(AffixCatalogue::byId)
                    ?.any { it.resistElement == element } == true
                if (hasResist) (hit.dmg * 0.8).toInt()
                    .coerceAtLeast(1) else hit.dmg
            } else hit.dmg
            val dealt = damage(currentTarget, resisted,
                currentAttacker, breakPartId)
            val after = actor(currentTarget.id)
            if (after != null && after.alive) {
                replace(after.copy(
                    sleep = maxOf(after.sleep, hit.sleep, sleepTurns),
                    poisonTurns = maxOf(after.poisonTurns,
                        poisonTurns)))
            }
            val drain = hit.drain +
                (dealt * drainFraction).toInt()
            if (drain > 0) heal(currentAttacker, drain)
            addLog(currentAttacker.name + "の" + label + "！" +
                currentTarget.name + "に" + dealt + "ダメージ" +
                DungeonRules.effNote(element, currentTarget.element) +
                DungeonRules.skillNote(hit.skill))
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
            // Bosses may trigger synergies of their worn parts.
            if (actor.isBoss) {
                val synergies = SynergyCatalogue.unlocked(
                    actor.wornPartIds.toSet())
                if (synergies.isNotEmpty() &&
                    rng.nextInt(100) < 35) {
                    val synergy = synergies[
                        rng.nextInt(synergies.size)]
                    val targetId = when (synergy.skill.scope) {
                        SkillScope.ALLY, SkillScope.ALL_ALLIES,
                        SkillScope.SELF -> actor.id
                        else -> target.id
                    }
                    return BattleCommand("SYNERGY", targetId,
                        synergyId = synergy.id)
                }
            }
            // Bosses use the skills of the parts they wear.
            if (actor.isBoss && actor.wornParts.isNotEmpty() &&
                rng.nextInt(100) < 55) {
                val part = actor.wornParts[
                    rng.nextInt(actor.wornParts.size)]
                val targetId = when (part.skill.scope) {
                    SkillScope.ALLY, SkillScope.ALL_ALLIES,
                    SkillScope.SELF -> actor.id
                    else -> target.id
                }
                return BattleCommand("SKILL", targetId, part.id)
            }
            return BattleCommand("ATTACK", target.id)
        }

        val order = actors.filter { it.alive }
            .sortedWith(compareByDescending<BattleActor> { it.speed }
                .thenBy { if (it.side == "OWN") 0 else 1 }
                .thenBy { it.slotIndex })
        for (snapshot in order) {
            if (result.isNotEmpty()) break
            var actor = actor(snapshot.id) ?: continue
            if (!actor.alive) continue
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
                            breakPartId = command.breakPartId)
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
                val after = if (battle0.mapKind == "DEFENSE")
                    Phase3Rules.loseTerritory(
                        next, battle0.territoryCellId)
                else next
                after.copy(
                    message = if (battle0.mapKind == "DEFENSE")
                        "【マップ】防衛に失敗し、領地を失った…"
                    else after.message,
                    dungeonRun = say(
                        syncParty(after, run.copy(
                            active = false, battle = null,
                            fx = fx, motions = motions), hp),
                        "全員倒れてしまった… 街に戻った"))
            }
            "FLED" -> next.copy(dungeonRun = say(
                syncParty(next, run.copy(
                    // Map battles return to town; a fled
                    // defense stays due until its deadline.
                    active = battle0.mapKind.isBlank(),
                    battle = null, encounterGrace = 5,
                    fx = fx, motions = motions), hp),
                "バトルから離脱した"))
            else -> {
                val battle = battle0.copy(
                    actors = actors,
                    commands = emptyMap(),
                    round = battle0.round + 1,
                    log = log.takeLast(8)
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
        val gold = enemies.sumOf {
            when {
                it.species == SpeciesCatalog.FINAL_BOSS.name ->
                    DungeonRules.FINAL_BOSS_GOLD
                it.isBoss -> 150
                it.rare -> 90
                else -> 30
            }
        }
        val xp = enemies.sumOf {
            if (it.isBoss) 150 + next.dungeonRun.depth * 5
            else 20 + next.dungeonRun.depth * 5
        }
        val drops = mutableListOf<PartDef>()
        val dropSources = mutableMapOf<String, String>()
        // Fortune affixes + place drop bonus (Phase 2).
        val today = java.time.LocalDate.now().toEpochDay()
        val dropBonus = (OwnMonsterRules.party(next)
            .flatMap { it.slotAffixes.values }
            .mapNotNull(AffixCatalogue::byId)
            .sumOf { it.dropBonusPercent } +
            EnemySourceRules.info(next, today)
                .dropBonusPercent).coerceAtMost(20)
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
                if (broken.isNotEmpty()) {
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
        val dropInstances = drops.map { drop ->
            PartInstance(
                id = "part-" + java.util.UUID.randomUUID(),
                partId = drop.id,
                affixId = AffixCatalogue.roll(drop.rarity, rng),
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
        val run = syncParty(next.copy(ownBodies = grownBodies),
            next.dungeonRun.copy(
                // Map battles end back in town.
                active = battle.mapKind.isBlank(),
                battle = null,
                enemies = emptyList(),
                fields = emptyList(),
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
        return DungeonRules.checkAchievements(next)
    }
}
