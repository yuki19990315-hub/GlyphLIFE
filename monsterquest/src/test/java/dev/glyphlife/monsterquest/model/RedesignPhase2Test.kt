package dev.glyphlife.monsterquest.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RedesignPhase2Test {

    @Test
    fun oneWeekSameSourceSwitchesToRandom() {
        val hash = EnemySourceRules.hashIdentity("wifi:home|aa:bb")
        var state = EnemySourceRules.observe(
            QuestState(), hash, "WIFI", todayEpochDay = 100L)
        assertTrue(EnemySourceRules.info(state, 100L).deterministic)
        assertTrue(EnemySourceRules.info(state, 106L).deterministic)
        // Day 107 = seven days on the same source: random.
        assertFalse(EnemySourceRules.info(state, 107L).deterministic)
        // Observing the same source again does not reset the clock.
        state = EnemySourceRules.observe(state, hash, "WIFI", 107L)
        assertFalse(EnemySourceRules.info(state, 107L).deterministic)
        // A new source restores deterministic generation.
        val other = EnemySourceRules.hashIdentity("wifi:cafe|cc:dd")
        state = EnemySourceRules.observe(state, other, "WIFI", 107L)
        assertTrue(EnemySourceRules.info(state, 107L).deterministic)
        // Denied/unavailable falls back to random, never crashes.
        state = EnemySourceRules.observe(state, "", "RANDOM", 108L)
        assertFalse(EnemySourceRules.info(state, 108L).deterministic)
    }

    @Test
    fun hashFamilyIsDeterministicAndCoherent() {
        val hash = EnemySourceRules.hashIdentity("wifi:home|aa:bb")
        val a = EnemySourceRules.familyFor(hash)
        val b = EnemySourceRules.familyFor(hash)
        assertEquals(a, b)
        assertTrue(a.familySpecies.isNotEmpty())
        assertTrue(a.familySpecies.all { name ->
            SpeciesCatalog.all.any { it.name == name }
        })
        // Raw identity is never what gets stored.
        assertFalse(hash.contains("home"))
        assertEquals(24, hash.length)
    }

    @Test
    fun affixRollAndApply() {
        // Roll is seed-deterministic and sometimes empty.
        val rolls = (0 until 60).map {
            AffixCatalogue.roll(3, Random(500L + it))
        }
        val again = (0 until 60).map {
            AffixCatalogue.roll(3, Random(500L + it))
        }
        assertEquals(rolls, again)
        assertTrue(rolls.any { it.isNotBlank() })
        assertTrue(rolls.all {
            it.isBlank() || AffixCatalogue.byId(it) != null
        })
        // Grafting an affixed instance applies its stat bonus.
        val instance = PartInstance(
            id = "inst-1", partId = "tiger_claw",
            affixId = "power", source = "test")
        val base = QuestState(heldPartInstances = listOf(instance))
        val body = base.ownBodies.first()
        val before = OwnMonsterRules.stats(body)
        val grafted = OwnMonsterRules.graftInstance(
            base, body.id, instance.id)
        val afterBody = grafted.ownBodies.first()
        val after = OwnMonsterRules.stats(afterBody)
        val part = PartCatalogue.byId("tiger_claw")!!
        assertEquals(
            before.attack + part.atkMod + 3, after.attack)
        assertEquals("power",
            afterBody.slotAffixes[BodySlot.RIGHT_ARM])
        assertTrue(grafted.heldPartInstances.isEmpty())
        assertFalse(grafted.heldParts.containsKey("tiger_claw"))
    }

    @Test
    fun phase1CountsMigrateToInstances() {
        val state = OwnMonsterRules.ensure(
            QuestState(heldParts = mapOf("tiger_claw" to 2)))
        assertEquals(2, state.heldPartInstances.size)
        assertEquals(2, state.heldParts["tiger_claw"])
        assertTrue(state.heldPartInstances.all {
            it.affixId.isBlank()
        })
    }

    @Test
    fun synthesisConsumesInputsAndCreatesPart() {
        val a = PartInstance("a", "tiger_claw", "power", "test")
        val b = PartInstance("b", "fox_tail", "", "test")
        val base = QuestState(heldPartInstances = listOf(a, b))
        val (next, created) = Phase2Rules.synthesize(
            base, "a", "b", Random(42))
        assertNotNull(created)
        assertEquals(1, next.heldPartInstances.size)
        assertEquals(created!!.id,
            next.heldPartInstances.first().id)
        assertTrue(created.part!!.slot in
            setOf(BodySlot.RIGHT_ARM, BodySlot.TAIL))
        // Invalid inputs consume nothing.
        val (same, none) = Phase2Rules.synthesize(
            base, "a", "a", Random(42))
        assertEquals(null, none)
        assertEquals(2,
            OwnMonsterRules.ensure(same).heldPartInstances.size)
        // Seed determinism of the outcome part.
        val (_, created2) = Phase2Rules.synthesize(
            base, "a", "b", Random(42))
        assertEquals(created.partId, created2!!.partId)
        assertEquals(created.affixId, created2.affixId)
    }

    @Test
    fun questProgressAndClaim() {
        var state = OwnMonsterRules.ensure(QuestState())
        assertEquals(HuntQuestRules.BOARD_SIZE,
            state.huntQuests.size)
        val quest = state.huntQuests.first()
        // Incomplete claim is a no-op.
        val goldBefore = state.tapRun.gold
        state = HuntQuestRules.claim(state, quest.id, Random(1))
        assertEquals(goldBefore, state.tapRun.gold)
        // Drive progress to completion by kind.
        state = HuntQuestRules.recordVictory(
            state,
            speciesKilled = List(quest.goal) { quest.target },
            bossKills = quest.goal,
            partBreaks = quest.goal)
        assertTrue(state.huntQuests.first { it.id == quest.id }
            .complete)
        val eggsBefore = state.eggs
        val partsBefore = state.heldPartInstances.size
        state = HuntQuestRules.claim(state, quest.id, Random(2))
        // Board refills and exactly one reward landed.
        assertEquals(HuntQuestRules.BOARD_SIZE,
            state.huntQuests.size)
        assertTrue(state.huntQuests.none { it.id == quest.id })
        assertTrue(
            state.tapRun.gold > goldBefore ||
                state.eggs > eggsBefore ||
                state.heldPartInstances.size > partsBefore)
    }

    @Test
    fun lordThresholdAndBattle() {
        var state = CommandBattleRules.startExploration(
            QuestState(), Random(7))
        val today = java.time.LocalDate.now().toEpochDay()
        val key = EnemySourceRules.sourceKey(state, today)
        assertFalse(EnemySourceRules.lordReady(state, today))
        state = state.copy(sourceBattleCounts =
            mapOf(key to EnemySourceRules.LORD_WINS))
        assertTrue(EnemySourceRules.lordReady(state, today))
        val lordState = CommandBattleRules.startLordBattle(
            state, Random(9))
        val battle = lordState.dungeonRun.battle
        assertNotNull(battle)
        assertTrue(battle!!.lord)
        val lord = battle.enemyActors.first()
        assertTrue(lord.isBoss)
        assertTrue(lord.name.endsWith("の主"))
        assertTrue(lord.wornParts.isNotEmpty())
        // Enemies are coherent species even for the lord.
        assertTrue(SpeciesCatalog.all.any {
            it.name == lord.species
        })
    }

    @Test
    fun evolutionOnCompleteBody() {
        val slots = BodySlot.entries.associateWith { slot ->
            PartCatalogue.forSlot(slot).first().id
        }
        val body = OwnMonsterRules.starter().copy(slots = slots)
        val state = OwnMonsterRules.ensure(
            QuestState(ownBodies = listOf(body),
                ownPartyIds = listOf(body.id)))
        val evolved = state.ownBodies.first()
        assertTrue(evolved.evolved)
        assertTrue(evolved.evolutionName.isNotBlank())
        assertTrue(evolved.history.any { it.kind == "EVOLUTION" })
        // Evolution grants a stat bonus over the same body
        // without the flag.
        val plain = OwnMonsterRules.stats(
            evolved.copy(evolved = false))
        val boosted = OwnMonsterRules.stats(evolved)
        assertTrue(boosted.maxHp > plain.maxHp)
        assertTrue(boosted.attack > plain.attack)
    }

    @Test
    fun phase2SaveRoundTripAndOldSaveLoads() {
        val instance = PartInstance(
            "inst-9", "fox_tail", "fortune", "どうくつ B3F")
        val hash = EnemySourceRules.hashIdentity("wifi:x|y")
        val state = OwnMonsterRules.ensure(QuestState(
            heldPartInstances = listOf(instance),
            enemySourceHash = hash,
            enemySourceKind = "WIFI",
            enemySourceSinceDay = 123L,
            eggStepProgress = 42))
        val json = JSONObject().put(
            "redesign", RedesignSaveCodec.encode(state))
        val decoded = RedesignSaveCodec.decode(
            json, state.companion)
        assertEquals(1, decoded.heldPartInstances.size)
        assertEquals("fortune",
            decoded.heldPartInstances.first().affixId)
        assertEquals(hash, decoded.enemySourceHash)
        assertEquals(123L, decoded.enemySourceSinceDay)
        assertEquals(42, decoded.eggStepProgress)
        assertEquals(HuntQuestRules.BOARD_SIZE,
            decoded.huntQuests.size)
        // Phase-1 save (counts only, no instances) still loads.
        val oldJson = JSONObject().put("redesign", JSONObject()
            .put("ownBodies", org.json.JSONArray().put(
                JSONObject()
                    .put("id", "own-starter")
                    .put("name", "モコ")
                    .put("baseSpecies", "スライム")
                    .put("level", 3)
                    .put("xp", 0)
                    .put("slots", JSONObject())))
            .put("ownPartyIds",
                org.json.JSONArray().put("own-starter"))
            .put("heldParts",
                JSONObject().put("tiger_claw", 1))
            .put("eggs", 1))
        val old = RedesignSaveCodec.decode(
            oldJson, state.companion)
        assertEquals(1, old.ownBodies.size)
        assertEquals(1, old.eggs)
        val migrated = OwnMonsterRules.ensure(QuestState(
            ownBodies = old.ownBodies,
            ownPartyIds = old.ownPartyIds,
            heldParts = old.heldParts,
            heldPartInstances = old.heldPartInstances,
            eggs = old.eggs))
        assertEquals(1, migrated.heldPartInstances.size)
        assertEquals("tiger_claw",
            migrated.heldPartInstances.first().partId)
    }
}
