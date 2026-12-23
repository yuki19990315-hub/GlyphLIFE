package dev.glyphlife.monsterquest.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Phase 5: EP trial run, drop preview, charms, skill tree,
 *  exploration traits, auto-result summary. */
class Phase5Test {

    private fun openGrid(): List<String> =
        (0 until DungeonRules.MAP_H).map { y ->
            (0 until DungeonRules.MAP_W).map { x ->
                when {
                    x == 0 || y == 0 ||
                        x == DungeonRules.MAP_W - 1 ||
                        y == DungeonRules.MAP_H - 1 -> '#'
                    x == 17 && y == 23 -> '>'
                    else -> '.'
                }
            }.joinToString("")
        }

    private fun foe(id: String, species: String = "トラ",
        hp: Int = 10, atk: Int = 1, boss: Boolean = false) =
        WildMonster(
            id = id, species = species,
            element = SpeciesCatalog.all
                .firstOrNull { it.name == species }?.element
                ?: "火",
            maxHp = hp, attack = atk, bodyType = "BEAST",
            designSeed = "forge-v1", isBoss = boss)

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

    private fun runAt(symbols: List<EnemySymbol> = emptyList(),
        trialEp: Int = -1) = DungeonRun(
        active = true, area = "cave", depth = 3,
        grid = openGrid(), px = 5, py = 5,
        symbols = symbols, symbolCap = symbols.size,
        trialActive = trialEp >= 0,
        trialEp = maxOf(0, trialEp),
        trialEpMax = 20, trialDeepest = 3)

    private fun winBattle(stateIn: QuestState): QuestState {
        var state = stateIn
        var guard = 0
        while (state.dungeonRun.battle != null && guard++ < 40) {
            val battle = state.dungeonRun.battle!!
            val actor = CommandBattleRules.awaitingActor(battle)
                ?: break
            val target = battle.enemyActors.first { it.alive }
            state = CommandBattleRules.chooseCommand(
                state, actor.id,
                BattleCommand("ATTACK", target.id),
                Random(500 + guard))
        }
        return state
    }

    // ------------------------------------------------ trial run

    @Test
    fun trialEpMaxGrowsWithDepthAndBonuses() {
        assertEquals(20, Phase5Rules.trialEpMax(QuestState()))
        assertEquals(22, Phase5Rules.trialEpMax(
            QuestState(maxDepth = 10)))
        assertEquals(30, Phase5Rules.trialEpMax(
            QuestState(maxDepth = 999)))
        val withCharm = QuestState(
            ownedCharms = setOf("trial_emblem"),
            equippedCharm = "trial_emblem",
            skillTreeNodes = setOf("atk4"))
        assertEquals(25, Phase5Rules.trialEpMax(withCharm))
    }

    @Test
    fun trialEpCosts() {
        assertEquals(1, Phase5Rules.trialEpCost(false, false, "NORMAL"))
        assertEquals(1, Phase5Rules.trialEpCost(false, false, "CARRIER"))
        assertEquals(2, Phase5Rules.trialEpCost(false, false, "FOE"))
        assertEquals(2, Phase5Rules.trialEpCost(true, true, ""))
        assertEquals(3, Phase5Rules.trialEpCost(true, false, "BOSS"))
    }

    @Test
    fun trialScoreAndTiers() {
        assertEquals(30, Phase5Rules.trialScore(3, 0, 0))
        assertEquals(0, Phase5Rules.trialTier(29))
        assertEquals(1, Phase5Rules.trialTier(30))
        assertEquals(2, Phase5Rules.trialTier(80))
        assertEquals(3, Phase5Rules.trialTier(150))
        assertEquals(4, Phase5Rules.trialTier(250))
        assertEquals(5, Phase5Rules.trialTier(400))
    }

    @Test
    fun startExplorationTrialSetsEpNormalDoesNot() {
        val trial = CommandBattleRules.startExploration(
            QuestState(), Random(3), trial = true)
        assertTrue(trial.dungeonRun.active)
        assertTrue(trial.dungeonRun.trialActive)
        assertEquals(20, trial.dungeonRun.trialEp)
        val normal = CommandBattleRules.startExploration(
            QuestState(), Random(3))
        assertFalse(normal.dungeonRun.trialActive)
        assertEquals(0, normal.dungeonRun.trialEp)
    }

    @Test
    fun trialBattleChargesEpAndEndsAtZeroWithRewards() {
        val sym = EnemySymbol("s1", foe("e1"), 6, 5)
        val state = stateWith(runAt(listOf(sym), trialEp = 1))
        val battle = CommandBattleRules.startBattle(
            state, listOf(sym.foe), boss = false,
            rng = Random(1), symbolId = sym.id)
        assertNotNull(battle.dungeonRun.battle)
        assertEquals(0, battle.dungeonRun.trialEp)
        val goldBefore = battle.tapRun.gold
        val after = winBattle(battle)
        // EP exhausted: run ended back in town, rewards paid,
        // records updated, nothing lost.
        assertFalse(after.dungeonRun.active)
        assertFalse(after.dungeonRun.trialActive)
        assertEquals(1, after.trialRuns)
        assertTrue(after.trialBestScore >= 30)
        assertTrue(after.tapRun.gold > goldBefore)
        assertTrue(after.dungeonRun.lastBattleResult
            .contains("試練ラン"))
    }

    @Test
    fun trialDefeatKeepsEverythingAndPaysTierReward() {
        val strong = foe("e2", hp = 5000, atk = 500)
        val sym = EnemySymbol("s2", strong, 6, 5)
        val base = QuestState(
            heldParts = mapOf("tiger_claw" to 2), eggs = 1)
        val state = stateWith(runAt(listOf(sym), trialEp = 20),
            base)
        val goldBefore = state.tapRun.gold
        var after = CommandBattleRules.startSymbolBattle(
            state, sym, "", Random(2))
        var guard = 0
        while (after.dungeonRun.battle != null && guard++ < 40) {
            val battle = after.dungeonRun.battle!!
            val actor = CommandBattleRules.awaitingActor(battle)
                ?: break
            val target = battle.enemyActors.first { it.alive }
            after = CommandBattleRules.chooseCommand(
                after, actor.id,
                BattleCommand("ATTACK", target.id),
                Random(700 + guard))
        }
        assertFalse(after.dungeonRun.active)
        assertEquals(1, after.trialRuns)
        // Warehouse parts and eggs are never lost; gold only grew.
        assertEquals(2, after.heldParts["tiger_claw"])
        assertTrue(after.eggs >= 1)
        assertTrue(after.tapRun.gold >= goldBefore)
        assertTrue(after.ownBodies.isNotEmpty())
    }

    @Test
    fun trialGiveUpEndsWithRewardsNoStakes() {
        val state = stateWith(runAt(trialEp = 5).copy(
            diveGold = 100))
        val after = CommandBattleRules.giveUpExploration(
            state, Random(4))
        assertFalse(after.dungeonRun.active)
        assertEquals(1, after.trialRuns)
    }

    @Test
    fun finishTrialNoOpWhenNotTrial() {
        val state = stateWith(runAt())
        val after = Phase5Rules.finishTrial(state, "終了",
            Random(1))
        assertEquals(state.trialRuns, after.trialRuns)
        assertTrue(after.dungeonRun.active)
    }

    // ------------------------------------------------ drop preview

    @Test
    fun dropPreviewNormalShowsDonorAndChance() {
        val sym = EnemySymbol("s", foe("e", "トラ"), 6, 5)
        val preview = Phase5Rules.dropPreview(QuestState(), sym)
        assertEquals(1, preview.size)
        assertEquals("トラの爪", preview[0].label)
        assertEquals(PartCatalogue.DROP_PERCENT,
            preview[0].chancePercent)
        assertFalse(preview[0].guaranteed)
        assertEquals("◇" + PartCatalogue.DROP_PERCENT + "%",
            Phase5Rules.dropBadge(QuestState(), sym))
    }

    @Test
    fun dropPreviewCarrierFoeBossGuaranteed() {
        val carrier = EnemySymbol("c", foe("e", "トラ"), 6, 5,
            kind = "CARRIER")
        val cp = Phase5Rules.dropPreview(QuestState(), carrier)
        assertTrue(cp.all { it.guaranteed &&
            it.chancePercent == 100 })
        val foeSym = EnemySymbol("f", foe("e", "トラ"), 6, 5,
            kind = "FOE")
        val fp = Phase5Rules.dropPreview(QuestState(), foeSym)
        assertTrue(fp.all { it.guaranteed })
        assertTrue(fp[0].note.contains("接辞"))
        val boss = EnemySymbol("b", foe("e", "トラ", boss = true),
            6, 5, kind = "BOSS")
        val bp = Phase5Rules.dropPreview(QuestState(), boss)
        assertEquals(1, bp.size)
        assertTrue(bp[0].guaranteed)
    }

    @Test
    fun dropPreviewNoDonorSpeciesIsEmpty() {
        val noDonor = SpeciesCatalog.all.first {
            PartCatalogue.dropsFor(it.name).isEmpty()
        }
        val sym = EnemySymbol("s", foe("e", noDonor.name), 6, 5)
        assertTrue(Phase5Rules.dropPreview(
            QuestState(), sym).isEmpty())
        assertEquals("", Phase5Rules.dropBadge(QuestState(), sym))
        assertEquals("パーツドロップなし",
            Phase5Rules.dropPreviewText(QuestState(), sym))
    }

    @Test
    fun dropPreviewIncludesCharmAndTreeBonus() {
        val state = QuestState(
            ownedCharms = setOf("shiawase_koban"),
            equippedCharm = "shiawase_koban",
            skillTreeNodes = setOf("exp1"))
        val sym = EnemySymbol("s", foe("e", "トラ"), 6, 5)
        val preview = Phase5Rules.dropPreview(state, sym)
        assertEquals(PartCatalogue.DROP_PERCENT + 4 + 2,
            preview[0].chancePercent)
    }

    // ------------------------------------------------ charms

    @Test
    fun buyAndEquipCharm() {
        val rich = QuestState(tapRun = TapRun(gold = 5000))
        val bought = Phase5Rules.buyCharm(rich, "chikara_magatama")
        assertTrue("chikara_magatama" in bought.ownedCharms)
        assertEquals("chikara_magatama", bought.equippedCharm)
        assertEquals(4200, bought.tapRun.gold)
        // Already owned / not sold / too poor: no-ops.
        assertEquals(bought, Phase5Rules.buyCharm(
            bought, "chikara_magatama"))
        assertEquals(rich, Phase5Rules.buyCharm(
            rich, "trial_emblem"))
        val poor = QuestState()
        assertEquals(poor, Phase5Rules.buyCharm(
            poor, "chikara_magatama"))
    }

    @Test
    fun equipCharmFreeSwapTownOnly() {
        val state = QuestState(ownedCharms =
            setOf("chikara_magatama", "mamori_magatama"),
            equippedCharm = "chikara_magatama")
        val swapped = Phase5Rules.equipCharm(
            state, "mamori_magatama")
        assertEquals("mamori_magatama", swapped.equippedCharm)
        assertEquals("", Phase5Rules.equipCharm(
            swapped, "").equippedCharm)
        assertEquals(state, Phase5Rules.equipCharm(
            state, "ryu_scale"))
        val inDungeon = stateWith(runAt(), state)
        assertEquals(inDungeon, Phase5Rules.equipCharm(
            inDungeon, "mamori_magatama"))
    }

    @Test
    fun charmBonusesApplyToBattleActors() {
        val base = QuestState(
            ownedCharms = setOf("chikara_magatama"),
            equippedCharm = "chikara_magatama")
        val plain = CommandBattleRules.startBattle(
            stateWith(runAt()), listOf(foe("e")), boss = false,
            rng = Random(1))
        val charmed = CommandBattleRules.startBattle(
            stateWith(runAt(), base), listOf(foe("e")),
            boss = false, rng = Random(1))
        val plainAtk = plain.dungeonRun.battle!!.ownActors[0].attack
        val charmAtk =
            charmed.dungeonRun.battle!!.ownActors[0].attack
        assertTrue(charmAtk > plainAtk)
    }

    @Test
    fun grantRandomCharmExhausts() {
        var state = QuestState(ownedCharms =
            CharmCatalogue.all.map { it.id }.toSet() -
                "trial_emblem")
        val (next, charm) = Phase5Rules.grantRandomCharm(
            state, Random(1), preferTrialEmblem = true)
        assertEquals("trial_emblem", charm?.id)
        val (_, none) = Phase5Rules.grantRandomCharm(
            next, Random(1))
        assertNull(none)
    }

    // ------------------------------------------------ skill tree

    @Test
    fun skillPointsDerivedFromMilestones() {
        val state = QuestState(
            hallOfFameBodies = listOf(
                OwnMonsterRules.starter("a", "スライム"),
                OwnMonsterRules.starter("b", "スライム")),
            territories = listOf(Territory(
                "c1", 0.0, 0.0, "火", "トラ", 0, 0, 0)),
            achievements = setOf("depth5", "boss1"),
            trialBestScore = 150)
        // 2*2 + 1 + 2 + tier3 = 10
        assertEquals(10, Phase5Rules.earnedSkillPoints(state))
        assertEquals(10, Phase5Rules.availableSkillPoints(state))
    }

    @Test
    fun unlockRequiresPrerequisiteAndPoints() {
        val state = QuestState(achievements =
            setOf("a", "b", "c"))
        assertFalse(Phase5Rules.canUnlock(state, "atk2"))
        val one = Phase5Rules.unlockNode(state, "atk1")
        assertTrue("atk1" in one.skillTreeNodes)
        assertEquals(2, Phase5Rules.availableSkillPoints(one))
        assertTrue(Phase5Rules.canUnlock(one, "atk2"))
        val two = Phase5Rules.unlockNode(one, "atk2")
        assertEquals(0, Phase5Rules.availableSkillPoints(two))
        assertFalse(Phase5Rules.canUnlock(two, "atk3"))
        // Bonuses aggregate.
        val b = Phase5Rules.bonuses(two)
        assertEquals(8, b.attackPercent)
        assertEquals(1, b.startApBonus)
    }

    @Test
    fun respecRefundsForGold() {
        val state = QuestState(
            tapRun = TapRun(gold = 1500),
            achievements = setOf("a"),
            skillTreeNodes = setOf("atk1"))
        val after = Phase5Rules.respec(state)
        assertTrue(after.skillTreeNodes.isEmpty())
        assertEquals(500, after.tapRun.gold)
        assertEquals(1, Phase5Rules.availableSkillPoints(after))
        val poor = state.copy(tapRun = TapRun(gold = 10))
        assertEquals(poor, Phase5Rules.respec(poor))
    }

    // ------------------------------------------------ traits

    private fun bodyWith(vararg partIds: String): OwnMonster {
        val slots = partIds.mapNotNull { id ->
            PartCatalogue.byId(id)?.let { it.slot to id }
        }.toMap()
        return OwnMonsterRules.starter().copy(slots = slots)
    }

    @Test
    fun traitDetectionFromGraftedParts() {
        val winged = QuestState(ownBodies =
            listOf(bodyWith("bat_wing", "rabbit_legs",
                "lantern_eye")))
        assertTrue(Phase5Rules.hasWingTrait(winged))
        assertTrue(Phase5Rules.hasDashTrait(winged))
        assertEquals(1, Phase5Rules.sightBonus(winged))
        val plain = QuestState()
        assertFalse(Phase5Rules.hasWingTrait(plain))
        assertFalse(Phase5Rules.hasDashTrait(plain))
        assertEquals(0, Phase5Rules.sightBonus(plain))
    }

    @Test
    fun wingPassesThroughSymbolWithCooldown() {
        val base = QuestState(ownBodies =
            listOf(bodyWith("bat_wing")))
        val sym = EnemySymbol("s", foe("e"), 6, 5)
        val state = stateWith(runAt(listOf(sym)), base)
        val after = CommandBattleRules.exploreStep(
            state, 1, 0, Random(1))
        assertNull(after.dungeonRun.battle)
        assertEquals(7, after.dungeonRun.px)
        assertTrue(after.dungeonRun.wingCooldown > 0)
    }

    @Test
    fun wingDoesNotPassBossOrBlockedFarSide() {
        val base = QuestState(ownBodies =
            listOf(bodyWith("bat_wing")))
        val boss = EnemySymbol("b", foe("e", boss = true), 6, 5,
            kind = "BOSS")
        val state = stateWith(runAt(listOf(boss)), base)
        val after = CommandBattleRules.exploreStep(
            state, 1, 0, Random(1))
        assertNotNull(after.dungeonRun.battle)
    }

    @Test
    fun sightBonusWidensViewRadius() {
        val run = runAt().copy(sightBonus = 2)
        assertEquals(8, Phase4DungeonRules.viewRadius(run))
        assertEquals(6, Phase4DungeonRules.viewRadius(runAt()))
    }

    // ------------------------------------------------ auto result

    @Test
    fun victoryRecordsResultSummary() {
        val sym = EnemySymbol("s", foe("e"), 6, 5)
        val state = stateWith(runAt(listOf(sym)))
        val battle = CommandBattleRules.startBattle(
            state, listOf(sym.foe), boss = false,
            rng = Random(1), symbolId = sym.id)
        val after = winBattle(battle)
        assertTrue(after.dungeonRun.battleResultSeq > 0)
        assertTrue(after.dungeonRun.lastBattleResult
            .contains("勝利"))
        assertTrue(after.dungeonRun.lastBattleResult
            .contains("経験値"))
    }

    // ------------------------------------------------ save compat

    @Test
    fun phase5FieldsRoundTripAndOldSaveDefaults() {
        val state = QuestState(
            ownedCharms = setOf("chikara_magatama"),
            equippedCharm = "chikara_magatama",
            skillTreeNodes = setOf("atk1", "exp1"),
            trialBestScore = 123, trialBestDepth = 7,
            trialRuns = 4, autoResultMinimal = true)
        val encoded = JSONObject().put("redesign",
            RedesignSaveCodec.encode(
                OwnMonsterRules.ensure(state)))
        val decoded = RedesignSaveCodec.decode(
            encoded, Companion())
        assertEquals(setOf("chikara_magatama"),
            decoded.ownedCharms)
        assertEquals("chikara_magatama", decoded.equippedCharm)
        assertEquals(setOf("atk1", "exp1"),
            decoded.skillTreeNodes)
        assertEquals(123, decoded.trialBestScore)
        assertEquals(7, decoded.trialBestDepth)
        assertEquals(4, decoded.trialRuns)
        assertTrue(decoded.autoResultMinimal)

        // A Phase 4d save has no Phase 5 keys: defaults apply.
        val old = JSONObject().put("redesign",
            RedesignSaveCodec.encode(QuestState()))
        val redesign = old.getJSONObject("redesign")
        for (key in listOf("ownedCharms", "equippedCharm",
            "skillTreeNodes", "trialBestScore",
            "trialBestDepth", "trialRuns", "autoResultMinimal"))
            redesign.remove(key)
        val oldDecoded = RedesignSaveCodec.decode(
            old, Companion())
        assertTrue(oldDecoded.ownedCharms.isEmpty())
        assertEquals("", oldDecoded.equippedCharm)
        assertTrue(oldDecoded.skillTreeNodes.isEmpty())
        assertEquals(0, oldDecoded.trialBestScore)
        assertFalse(oldDecoded.autoResultMinimal)
    }

    @Test
    fun unknownCharmAndNodeIdsAreDroppedOnLoad() {
        val encoded = JSONObject().put("redesign",
            RedesignSaveCodec.encode(QuestState()))
        val redesign = encoded.getJSONObject("redesign")
        redesign.put("ownedCharms",
            org.json.JSONArray(listOf("bogus", "ryu_scale")))
        redesign.put("equippedCharm", "bogus")
        redesign.put("skillTreeNodes",
            org.json.JSONArray(listOf("bogus", "atk1")))
        val decoded = RedesignSaveCodec.decode(
            encoded, Companion())
        assertEquals(setOf("ryu_scale"), decoded.ownedCharms)
        assertEquals("", decoded.equippedCharm)
        assertEquals(setOf("atk1"), decoded.skillTreeNodes)
    }

    @Test
    fun huntQuestCanRewardCharm() {
        val quest = HuntQuest("q1", "BOSS", "", 1, 1, "CHARM", 1)
        assertTrue(quest.rewardLabel.contains("お守り"))
        val state = QuestState(huntQuests = listOf(quest))
        val after = HuntQuestRules.claim(state, "q1", Random(1))
        assertEquals(1, after.ownedCharms.size)
    }
}
