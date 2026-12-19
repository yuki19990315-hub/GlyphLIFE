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
}
