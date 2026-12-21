package dev.glyphlife.monsterquest.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RedesignPhase1Test {
    @Test
    fun catalogueHasFourPartsPerSlot() {
        assertEquals(24, PartCatalogue.all.size)
        for (slot in BodySlot.entries) {
            assertEquals(slot.name, 4,
                PartCatalogue.forSlot(slot).size)
        }
        assertTrue(PartCatalogue.all.all {
            SpeciesCatalog.all.any { def ->
                def.name == it.donorSpecies
            }
        })
    }

    @Test
    fun graftingIsPermanentAndStatsIncludePartMods() {
        val part = PartCatalogue.byId("tiger_claw")!!
        val other = PartCatalogue.byId("katana_blade")!!
        val base = QuestState(
            heldParts = mapOf(part.id to 1, other.id to 1))
        val body = base.ownBodies.first()
        val before = OwnMonsterRules.stats(body)
        val grafted = OwnMonsterRules.graft(base, body.id, part.id)
        val afterBody = grafted.ownBodies.first()
        val after = OwnMonsterRules.stats(afterBody)
        assertEquals(part.id, afterBody.slots[BodySlot.RIGHT_ARM])
        assertEquals(before.attack + part.atkMod, after.attack)
        assertFalse(grafted.heldParts.containsKey(part.id))

        // A filled slot rejects every later part; the held part
        // is not consumed by the failed graft.
        val rejected = OwnMonsterRules.graft(
            grafted, body.id, other.id)
        assertEquals(part.id,
            rejected.ownBodies.first().slots[BodySlot.RIGHT_ARM])
        assertEquals(1, rejected.heldParts[other.id])
    }

    @Test
    fun partDropIsDeterministicUnderSeed() {
        val a = (0 until 40).map {
            PartCatalogue.rollDrop("トラ", Random(1234L + it))?.id
        }
        val b = (0 until 40).map {
            PartCatalogue.rollDrop("トラ", Random(1234L + it))?.id
        }
        assertEquals(a, b)
        assertTrue(a.any { it == "tiger_claw" })
        // Ordinary enemies are coherent species; a species with
        // no authored donor part drops nothing.
        assertNull(PartCatalogue.rollDrop("ネコ", Random(1),
            percent = 100))
    }

    @Test
    fun commandBattleReachesVictoryAndAwardsXp() {
        var state = CommandBattleRules.startExploration(
            QuestState(), Random(7))
        val weak = WildMonster(
            id = "weak", species = "スライム", element = "水",
            maxHp = 5, attack = 1, bodyType = "SPIRIT",
            designSeed = "forge-v1")
        state = CommandBattleRules.startBattle(
            state, listOf(weak), boss = false, rng = Random(8))
        assertNotNull(state.dungeonRun.battle)
        var guard = 0
        while (state.dungeonRun.battle != null && guard++ < 20) {
            val battle = state.dungeonRun.battle!!
            val actor = CommandBattleRules.awaitingActor(battle)!!
            val target = battle.enemyActors.first { it.alive }
            state = CommandBattleRules.chooseCommand(
                state, actor.id,
                BattleCommand("ATTACK", target.id), Random(9 + guard))
        }
        assertNull(state.dungeonRun.battle)
        assertTrue(state.dungeonRun.active)
        assertTrue(state.ownBodies.first().xp > 0 ||
            state.ownBodies.first().level > 1)
        assertEquals(1, state.dexKills["スライム"])
    }

    @Test
    fun commandBattleDefeatReturnsToTown() {
        var state = CommandBattleRules.startExploration(
            QuestState(), Random(11))
        val body = state.ownBodies.first()
        state = state.copy(dungeonRun = state.dungeonRun.copy(
            partyHp = mapOf(body.id to 1), hp = 1))
        val strong = WildMonster(
            id = "strong", species = "サメ", element = "水",
            maxHp = 500, attack = 500, bodyType = "SPIRIT",
            designSeed = "forge-v1")
        state = CommandBattleRules.startBattle(
            state, listOf(strong), boss = false, rng = Random(12))
        val battle = state.dungeonRun.battle!!
        val actor = CommandBattleRules.awaitingActor(battle)!!
        val target = battle.enemyActors.first()
        state = CommandBattleRules.chooseCommand(
            state, actor.id, BattleCommand("ATTACK", target.id),
            Random(13))
        assertNull(state.dungeonRun.battle)
        assertFalse(state.dungeonRun.active)
    }

    @Test
    fun bossWearsRandomPartsAndDropsOneOfThem() {
        var state = CommandBattleRules.startExploration(
            QuestState(), Random(21))
        state = CommandBattleRules.startBossBattle(
            state, Random(22))
        val battle = state.dungeonRun.battle!!
        val boss = battle.enemyActors.first { it.isBoss }
        assertTrue(boss.wornPartIds.size in 2..4)
        assertEquals(boss.wornPartIds.size,
            boss.wornParts.map { it.slot }.distinct().size)
        val worn = boss.wornPartIds.toSet()

        // Weaken every enemy so one command round ends it; the
        // guaranteed drop must be one of the worn parts.
        val weakened = battle.copy(actors = battle.actors.map {
            if (it.side == "ENEMY") it.copy(hp = 1) else it
        })
        state = state.copy(dungeonRun =
            state.dungeonRun.copy(battle = weakened))
        var guard = 0
        while (state.dungeonRun.battle != null && guard++ < 20) {
            val current = state.dungeonRun.battle!!
            val actor = CommandBattleRules.awaitingActor(current)
                ?: break
            val target = current.enemyActors.firstOrNull { it.alive }
                ?: break
            state = CommandBattleRules.chooseCommand(
                state, actor.id,
                BattleCommand("ATTACK", target.id),
                Random(30 + guard))
        }
        assertNull(state.dungeonRun.battle)
        assertTrue(state.heldParts.keys.any { it in worn })
    }

    @Test
    fun redesignPersistenceRoundTripAndOldSave() {
        val part = PartCatalogue.byId("bat_wing")!!
        val body = OwnMonsterRules.starter("テスト", "ネコ").copy(
            level = 7, xp = 42,
            slots = mapOf(BodySlot.BACK to part.id))
        val state = QuestState(
            ownBodies = listOf(body),
            ownPartyIds = listOf(body.id),
            heldParts = mapOf("tiger_claw" to 2),
            eggs = 3
        )
        val root = JSONObject().put(
            "redesign", RedesignSaveCodec.encode(state))
        val decoded = RedesignSaveCodec.decode(
            root, Companion(name = "ルナ", species = "精霊"))
        assertEquals(listOf(body), decoded.ownBodies)
        assertEquals(listOf(body.id), decoded.ownPartyIds)
        assertEquals(mapOf("tiger_claw" to 2), decoded.heldParts)
        assertEquals(3, decoded.eggs)

        // A pre-redesign save has no redesign object at all.
        val old = RedesignSaveCodec.decode(
            JSONObject(), Companion(name = "ルナ", species = "精霊"))
        assertEquals(1, old.ownBodies.size)
        assertEquals("ルナ", old.ownBodies.first().name)
        assertEquals(old.ownBodies.first().id,
            old.ownPartyIds.first())
        assertTrue(old.heldParts.isEmpty())
        assertEquals(0, old.eggs)
    }

    @Test
    fun hatchEggAddsBodyAndPartyCapsAtThree() {
        var state = QuestState(eggs = 3)
        repeat(3) {
            state = OwnMonsterRules.hatchEgg(state, Random(100 + it))
        }
        assertEquals(4, state.ownBodies.size)
        assertEquals(3, state.ownPartyIds.size)
        assertEquals(0, state.eggs)
    }

    @Test
    fun aptitudeAffectsStatGrowth() {
        val element = SpeciesCatalog.all.first {
            it.name == "スライム"
        }.element
        val other = NamingMagic.ELEMENTS.first { it != element }
        fun body(growth: String, affinity: String) =
            OwnMonsterRules.starter().copy(
                level = 20,
                aptitude = Aptitude(growth, affinity, false))
        val balanced = OwnMonsterRules.stats(body("BALANCED", other))
        val power = OwnMonsterRules.stats(body("POWER", other))
        val vitality = OwnMonsterRules.stats(body("VITALITY", other))
        val swift = OwnMonsterRules.stats(body("SWIFT", other))
        assertTrue(power.attack > balanced.attack)
        assertTrue(vitality.maxHp > balanced.maxHp)
        assertTrue(swift.speed > balanced.speed)
        // Affinity matching the base element adds attack.
        assertEquals(balanced.attack + 2,
            OwnMonsterRules.stats(body("BALANCED", element)).attack)
        // Shiny bodies render through the rare-variant path.
        val shiny = body("BALANCED", other).copy(
            aptitude = Aptitude("BALANCED", other, true))
        assertTrue(OwnMonsterRules.wildFor(shiny).rare)
    }

    @Test
    fun synergyUnlocksFromPartCombination() {
        val partial = OwnMonsterRules.starter().copy(
            slots = mapOf(BodySlot.RIGHT_ARM to "tiger_claw"))
        assertTrue(SynergyCatalogue.unlocked(partial).isEmpty())
        val full = partial.copy(slots = partial.slots +
            (BodySlot.TAIL to "fox_tail"))
        assertEquals(listOf("flame_claw_tail"),
            SynergyCatalogue.unlocked(full).map { it.id })
        assertTrue(SynergyCatalogue.all.size >= 6)
        // Every synergy must be graftable: distinct slots.
        for (synergy in SynergyCatalogue.all) {
            val slots = synergy.partIds.map {
                PartCatalogue.byId(it)!!.slot
            }
            assertEquals(synergy.id, slots.size,
                slots.distinct().size)
        }

        // The unlocked synergy is a usable battle command.
        var state = CommandBattleRules.startExploration(
            QuestState(ownBodies = listOf(full),
                ownPartyIds = listOf(full.id)), Random(41))
        val weak = WildMonster(
            id = "weak2", species = "スライム", element = "水",
            maxHp = 40, attack = 1, bodyType = "SPIRIT",
            designSeed = "forge-v1")
        state = CommandBattleRules.startBattle(
            state, listOf(weak), boss = false, rng = Random(42))
        var battle = state.dungeonRun.battle!!
        var actor = CommandBattleRules.awaitingActor(battle)!!
        var target = battle.enemyActors.first()
        // Phase 4 AP: a synergy costs more than the starting
        // AP, so round 1 is a basic attack to save up.
        state = CommandBattleRules.chooseCommand(
            state, actor.id,
            BattleCommand("ATTACK", target.id), Random(43))
        battle = state.dungeonRun.battle!!
        actor = CommandBattleRules.awaitingActor(battle)!!
        target = battle.enemyActors.first()
        state = CommandBattleRules.chooseCommand(
            state, actor.id,
            BattleCommand("SYNERGY", target.id,
                synergyId = "flame_claw_tail"), Random(44))
        assertNull(state.dungeonRun.battle)
    }

    @Test
    fun partBreakingBoostsDropChance() {
        val strong = OwnMonsterRules.starter().copy(level = 30)
        fun trial(seed: Long): QuestState {
            var state = CommandBattleRules.startExploration(
                QuestState(ownBodies = listOf(strong),
                    ownPartyIds = listOf(strong.id)), Random(seed))
            val tiger = WildMonster(
                id = "tiger$seed", species = "トラ",
                element = SpeciesCatalog.all.first {
                    it.name == "トラ"
                }.element,
                maxHp = 40, attack = 1, bodyType = "BEAST",
                designSeed = "forge-v1")
            state = CommandBattleRules.startBattle(
                state, listOf(tiger), boss = false,
                rng = Random(seed + 1))
            val battle = state.dungeonRun.battle!!
            val enemy = battle.enemyActors.first()
            assertEquals(listOf("tiger_claw"),
                enemy.breakablePartIds)
            val actor = CommandBattleRules.awaitingActor(battle)!!
            return CommandBattleRules.chooseCommand(
                state, actor.id,
                BattleCommand("ATTACK", enemy.id,
                    breakPartId = "tiger_claw"),
                Random(seed + 2))
        }
        // Breaking is recorded while the enemy still stands.
        var state = CommandBattleRules.startExploration(
            QuestState(ownBodies = listOf(strong),
                ownPartyIds = listOf(strong.id)), Random(51))
        val tiger = WildMonster(
            id = "tigerx", species = "トラ",
            element = SpeciesCatalog.all.first {
                it.name == "トラ"
            }.element,
            maxHp = 200, attack = 1, bodyType = "BEAST",
            designSeed = "forge-v1")
        state = CommandBattleRules.startBattle(
            state, listOf(tiger), boss = false, rng = Random(52))
        var battle = state.dungeonRun.battle!!
        var actor = CommandBattleRules.awaitingActor(battle)!!
        state = CommandBattleRules.chooseCommand(
            state, actor.id,
            BattleCommand("ATTACK",
                battle.enemyActors.first().id,
                breakPartId = "tiger_claw"), Random(53))
        battle = state.dungeonRun.battle!!
        assertTrue("tiger_claw" in
            battle.enemyActors.first().brokenPartIds)
        assertTrue(battle.log.any { it.contains("部位破壊") })

        // Broken-part drops land far above the 8% base rate.
        val drops = (0 until 40).count { trial(1000L + it * 7)
            .heldParts.containsKey("tiger_claw") }
        assertTrue("broken drops=$drops/40", drops >= 12)
    }

    @Test
    fun proficiencyGrowsWithSkillUse() {
        assertEquals(1, OwnMonsterRules.proficiencyLevel(0))
        assertEquals(2, OwnMonsterRules.proficiencyLevel(5))
        assertEquals(3, OwnMonsterRules.proficiencyLevel(15))
        assertEquals(5, OwnMonsterRules.proficiencyLevel(50))
        val part = PartCatalogue.byId("tiger_claw")!!
        val novice = OwnMonsterRules.starter().copy(
            slots = mapOf(BodySlot.RIGHT_ARM to part.id))
        val veteran = novice.copy(
            proficiency = mapOf(part.id to 50))
        assertTrue(OwnMonsterRules.skillMultiplier(veteran, part) >
            OwnMonsterRules.skillMultiplier(novice, part))

        var state = CommandBattleRules.startExploration(
            QuestState(ownBodies = listOf(novice),
                ownPartyIds = listOf(novice.id)), Random(61))
        val foe = WildMonster(
            id = "foe61", species = "スライム", element = "水",
            maxHp = 500, attack = 1, bodyType = "SPIRIT",
            designSeed = "forge-v1")
        state = CommandBattleRules.startBattle(
            state, listOf(foe), boss = false, rng = Random(62))
        val battle = state.dungeonRun.battle!!
        val actor = CommandBattleRules.awaitingActor(battle)!!
        state = CommandBattleRules.chooseCommand(
            state, actor.id,
            BattleCommand("SKILL",
                battle.enemyActors.first().id, part.id),
            Random(63))
        assertEquals(1, state.ownBodies.first()
            .proficiency[part.id])
    }

    @Test
    fun historyRecordsHatchGraftAndBossDefeat() {
        var state = OwnMonsterRules.hatchEgg(
            QuestState(eggs = 1), Random(71), date = "2026-12-19")
        val hatched = state.ownBodies.last()
        assertTrue(hatched.history.any {
            it.kind == "HATCH" && it.date == "2026-12-19"
        })
        state = state.copy(
            heldParts = mapOf("tiger_claw" to 1),
            heldPartSources = mapOf(
                "tiger_claw" to "トラ（どうくつ B3F）"))
        state = OwnMonsterRules.graft(
            state, hatched.id, "tiger_claw", date = "2026-12-20")
        val grafted = state.ownBodies.first { it.id == hatched.id }
        assertTrue(grafted.history.any {
            it.kind == "GRAFT" && it.date == "2026-12-20" &&
                it.detail.contains("トラの爪") &&
                it.detail.contains("B3F")
        })
        assertFalse(state.heldPartSources
            .containsKey("tiger_claw"))

        // Boss defeats are written into party histories.
        var run = CommandBattleRules.startExploration(
            QuestState(), Random(72))
        run = CommandBattleRules.startBossBattle(run, Random(73))
        val battle = run.dungeonRun.battle!!
        run = run.copy(dungeonRun = run.dungeonRun.copy(
            battle = battle.copy(actors = battle.actors.map {
                if (it.side == "ENEMY") it.copy(hp = 1) else it
            })))
        var guard = 0
        while (run.dungeonRun.battle != null && guard++ < 20) {
            val current = run.dungeonRun.battle!!
            val actor = CommandBattleRules.awaitingActor(current)
                ?: break
            val target = current.enemyActors
                .firstOrNull { it.alive } ?: break
            run = CommandBattleRules.chooseCommand(
                run, actor.id, BattleCommand("ATTACK", target.id),
                Random(74 + guard))
        }
        assertNull(run.dungeonRun.battle)
        assertTrue(run.ownBodies.first().history.any {
            it.kind == "BOSS_DEFEAT"
        })
        // Place-lord hook: the win was counted per source.
        // Phase 2 keys are "src:<hash>" or "area:<area>".
        assertEquals(1, run.sourceBattleCounts["area:cave"])
    }

    @Test
    fun hallOfFameRetirementAndInheritance() {
        val slots = BodySlot.entries.associateWith { slot ->
            PartCatalogue.forSlot(slot).first().id
        }
        val complete = OwnMonsterRules.starter().copy(
            id = "complete", slots = slots,
            aptitude = Aptitude("SWIFT", "雷", true))
        val incomplete = OwnMonsterRules.starter().copy(
            id = "incomplete")
        var state = QuestState(
            ownBodies = listOf(complete, incomplete),
            ownPartyIds = listOf(complete.id, incomplete.id),
            eggs = 1)
        // Incomplete bodies cannot retire.
        assertTrue(OwnMonsterRules.retireToHallOfFame(
            state, incomplete.id).hallOfFameBodies.isEmpty())
        state = OwnMonsterRules.retireToHallOfFame(
            state, complete.id, date = "2026-12-21")
        assertEquals(1, state.hallOfFameBodies.size)
        assertEquals(listOf(incomplete.id),
            state.ownBodies.map { it.id })
        assertTrue(state.hallOfFameBodies.first().history.any {
            it.kind == "HALL_OF_FAME"
        })
        // The next hatch inherits the growth type for certain.
        state = OwnMonsterRules.hatchEgg(
            state, Random(81), date = "2026-12-22")
        val child = state.ownBodies.last()
        assertEquals("SWIFT", child.aptitude.growthType)
        assertTrue(child.history.any {
            it.detail.contains("継承")
        })
        // The last body cannot retire without an egg.
        val lastOnly = QuestState(
            ownBodies = listOf(complete),
            ownPartyIds = listOf(complete.id), eggs = 0)
        assertTrue(OwnMonsterRules.retireToHallOfFame(
            lastOnly, complete.id).hallOfFameBodies.isEmpty())
    }

    @Test
    fun buildShareCodeRoundTrip() {
        val body = OwnMonsterRules.starter("シェア", "キツネ").copy(
            aptitude = Aptitude("POWER", "火", true),
            slots = mapOf(
                BodySlot.RIGHT_ARM to "tiger_claw",
                BodySlot.TAIL to "fox_tail"))
        val code = BuildShare.encode(body)
        assertTrue(code.startsWith("MQB1."))
        val decoded = BuildShare.decode(code)!!
        assertEquals("シェア", decoded.name)
        assertEquals("キツネ", decoded.baseSpecies)
        assertEquals(body.aptitude, decoded.aptitude)
        assertEquals(body.slots, decoded.slots)
        assertEquals(listOf("flame_claw_tail"),
            decoded.synergies.map { it.id })
        assertNull(BuildShare.decode("not-a-code"))
        assertNull(BuildShare.decode("MQB1.!!!"))
        assertNull(BuildShare.decode(""))
    }

    @Test
    fun eightIdeasPersistenceRoundTrip() {
        val body = OwnMonsterRules.starter().copy(
            aptitude = Aptitude("VITALITY", "水", true),
            proficiency = mapOf("tiger_claw" to 17),
            history = listOf(BodyHistoryEvent(
                "GRAFT", "2026-12-19", "右腕に継ぎ足した", "町")))
        val hall = body.copy(id = "hall-1", name = "殿堂")
        val state = QuestState(
            ownBodies = listOf(body),
            ownPartyIds = listOf(body.id),
            heldParts = mapOf("fox_tail" to 1),
            eggs = 2,
            hallOfFameBodies = listOf(hall),
            heldPartSources = mapOf(
                "fox_tail" to "キツネ（もり B5F）"),
            sourceBattleCounts = mapOf("cave" to 7))
        val decoded = RedesignSaveCodec.decode(
            JSONObject().put("redesign",
                RedesignSaveCodec.encode(state)),
            Companion(name = "ルナ", species = "精霊"))
        assertEquals(listOf(body), decoded.ownBodies)
        assertEquals(listOf(hall), decoded.hallOfFameBodies)
        assertEquals(state.heldPartSources,
            decoded.heldPartSources)
        assertEquals(mapOf("cave" to 7),
            decoded.sourceBattleCounts)
        assertFalse(OwnMonsterRules.placeLordReady(state, "cave"))
        assertTrue(OwnMonsterRules.placeLordReady(
            state.copy(sourceBattleCounts = mapOf("cave" to 10)),
            "cave"))
    }
}
