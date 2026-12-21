package dev.glyphlife.monsterquest.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Phase 4a engine integration: AP, intent, reactions, chain,
 *  strip, tactics, passive grafts, shiny shift, save fields. */
class Phase4IntegrationTest {

    private fun battleState(
        body: OwnMonster = OwnMonsterRules.starter()
            .copy(level = 30),
        foe: WildMonster = WildMonster(
            id = "foe", species = "トラ", element = "火",
            maxHp = 400, attack = 1, designSeed = "forge-v1"),
        boss: Boolean = false,
        seed: Long = 11
    ): QuestState {
        var state = CommandBattleRules.startExploration(
            QuestState(ownBodies = listOf(body),
                ownPartyIds = listOf(body.id)), Random(seed))
        state = CommandBattleRules.startBattle(
            state, listOf(foe), boss = boss, rng = Random(seed + 1))
        assertNotNull(state.dungeonRun.battle)
        return state
    }

    private fun act(state: QuestState,
        command: BattleCommand, seed: Long = 99): QuestState {
        val battle = state.dungeonRun.battle!!
        val actor = CommandBattleRules.awaitingActor(battle)!!
        return CommandBattleRules.chooseCommand(
            state, actor.id, command, Random(seed))
    }

    @Test
    fun apStartsSpendsAndRegains() {
        val body = OwnMonsterRules.starter().copy(
            level = 30,
            slots = mapOf(BodySlot.RIGHT_ARM to "tiger_claw"))
        var state = battleState(body)
        var battle = state.dungeonRun.battle!!
        assertEquals(Phase4BattleRules.START_AP,
            battle.ownActors.first().ap)
        val target = battle.enemyActors.first()
        state = act(state, BattleCommand("SKILL", target.id,
            partId = "tiger_claw"))
        battle = state.dungeonRun.battle!!
        val cost = Phase4BattleRules.skillCost(
            PartCatalogue.byId("tiger_claw")!!.skill, false)
        // Spent, then +2 at round end (weakness may add more).
        assertTrue(battle.ownActors.first().ap >=
            Phase4BattleRules.START_AP - cost +
                Phase4BattleRules.AP_PER_TURN)
        assertTrue(battle.ownActors.first().ap <=
            Phase4BattleRules.MAX_AP)
    }

    @Test
    fun skillRejectedWithoutAp() {
        val body = OwnMonsterRules.starter().copy(
            level = 30,
            slots = mapOf(BodySlot.HEAD to "unicorn_horn",
                BodySlot.TAIL to "fox_tail"))
        var state = battleState(body)
        val battle = state.dungeonRun.battle!!
        val actor = CommandBattleRules.awaitingActor(battle)!!
        val target = battle.enemyActors.first()
        // Synergy costs 4-5 > starting AP 3: rejected, still
        // awaiting the same actor.
        state = CommandBattleRules.chooseCommand(state, actor.id,
            BattleCommand("SYNERGY", target.id,
                synergyId = "flame_claw_tail"), Random(5))
        val after = state.dungeonRun.battle!!
        assertEquals(actor.id,
            CommandBattleRules.awaitingActor(after)?.id)
        assertEquals(Phase4BattleRules.START_AP,
            after.ownActors.first().ap)
    }

    @Test
    fun enemyIntentIsTelegraphedAndBossCycles() {
        val bossFoe = WildMonster(
            id = "boss", species = "ゴーレムキング", element = "光",
            maxHp = 2000, attack = 1, isBoss = true,
            designSeed = "forge-v1")
        var state = battleState(foe = bossFoe, boss = true)
        val intents = mutableListOf<String>()
        var guard = 0
        while (state.dungeonRun.battle != null && guard++ < 6) {
            val battle = state.dungeonRun.battle!!
            intents += battle.enemyActors.first().intentKind
            val target = battle.enemyActors.first()
            state = act(state,
                BattleCommand("ATTACK", target.id), 100L + guard)
        }
        // Round 3 charges, round 4 unleashes (fixed cycle).
        assertEquals(IntentKind.CHARGE.name, intents[2])
        assertEquals(IntentKind.BIG_MOVE.name, intents[3])
    }

    @Test
    fun reactionAppliesAndWeaknessIsDiscovered() {
        // Water skill into a fire enemy: 消火 (attack down),
        // weakness chain + discovery recorded.
        val waterPart = PartCatalogue.all.first {
            it.element == "水" &&
                it.skill.scope == SkillScope.ENEMY &&
                it.skill.effect == PartEffect.DAMAGE
        }
        val body = OwnMonsterRules.starter().copy(
            level = 30,
            slots = mapOf(waterPart.slot to waterPart.id))
        var state = battleState(body)
        val target = state.dungeonRun.battle!!
            .enemyActors.first()
        state = act(state, BattleCommand("SKILL", target.id,
            partId = waterPart.id))
        val battle = state.dungeonRun.battle!!
        val enemy = battle.enemyActors.first()
        assertTrue(enemy.attackPercent < 0)
        assertTrue("トラ|水" in state.discoveredWeaknesses)
        assertTrue(battle.lastChainCount >= 1)
        assertTrue(battle.log.any { it.contains("属性反応") })
    }

    @Test
    fun stripStacksRaiseDropChanceAndDefenseless() {
        var state = battleState()
        var battle = state.dungeonRun.battle!!
        var enemy = battle.enemyActors.first()
        assertTrue(enemy.breakablePartIds.isNotEmpty())
        val partId = enemy.breakablePartIds.first()
        val before = CommandBattleRules
            .dropChancePercent(enemy, partId)
        state = act(state, BattleCommand("STRIP", enemy.id,
            breakPartId = partId))
        battle = state.dungeonRun.battle!!
        enemy = battle.enemyActors.first()
        assertEquals(1, enemy.stripStacks[partId])
        assertTrue(CommandBattleRules
            .dropChancePercent(enemy, partId) > before)
        assertTrue(battle.ownActors.first()
            .defenselessUntilRound >= battle.round)
    }

    @Test
    fun autoCommandProducesLegalCommand() {
        val body = OwnMonsterRules.starter().copy(
            level = 30,
            slots = mapOf(BodySlot.RIGHT_ARM to "tiger_claw"))
        val state = battleState(body)
        val battle = state.dungeonRun.battle!!
        val actor = CommandBattleRules.awaitingActor(battle)!!
        for (tactics in Tactics.entries) {
            val command = CommandBattleRules.autoCommand(
                state, actor.id, tactics)
            assertNotNull(tactics.name, command)
            val next = CommandBattleRules.chooseCommand(
                state, actor.id, command!!, Random(7))
            // Accepted: round resolved or next actor awaited.
            assertTrue(next.dungeonRun.battle == null ||
                CommandBattleRules.awaitingActor(
                    next.dungeonRun.battle!!)?.id != actor.id ||
                next.dungeonRun.battle!!.round > battle.round)
        }
    }

    @Test
    fun passiveGraftHasNoCommandButPersists() {
        val part = PartCatalogue.byId("tiger_claw")!!
        val base = QuestState(
            heldParts = mapOf(part.id to 1))
        val body = base.ownBodies.first()
        val instance = OwnMonsterRules.ensure(base)
            .heldPartInstances.first()
        val grafted = OwnMonsterRules.graftInstance(
            base, body.id, instance.id,
            mode = GraftMode.PASSIVE)
        val after = grafted.ownBodies.first()
        assertEquals(GraftMode.PASSIVE,
            after.modeAt(BodySlot.RIGHT_ARM))
        assertTrue(after.activeParts.isEmpty())
        assertEquals(listOf(part.id),
            after.passiveParts.map { it.id })
        // Codec round-trip keeps the mode; old saves (no
        // slotModes key) default to ACTIVE.
        val encoded = JSONObject().put("redesign",
            RedesignSaveCodec.encode(grafted))
        val decoded = RedesignSaveCodec.decode(
            encoded, grafted.companion)
        assertEquals(GraftMode.PASSIVE,
            decoded.ownBodies.first()
                .modeAt(BodySlot.RIGHT_ARM))
        // Passive skill is not a legal battle command.
        var state = battleState(after.copy(level = 30))
        val battle = state.dungeonRun.battle!!
        val actor = CommandBattleRules.awaitingActor(battle)!!
        val target = battle.enemyActors.first()
        state = CommandBattleRules.chooseCommand(state, actor.id,
            BattleCommand("SKILL", target.id,
                partId = "tiger_claw"), Random(3))
        assertEquals(actor.id, CommandBattleRules
            .awaitingActor(state.dungeonRun.battle!!)?.id)
    }

    @Test
    fun shinyShiftsElementAndSaveFieldsRoundTrip() {
        val normal = OwnMonsterRules.starter("モコ", "スライム")
        val shiny = normal.copy(aptitude = normal.aptitude
            .copy(shiny = true))
        val normalElement = OwnMonsterRules.stats(normal).element
        val shinyElement = OwnMonsterRules.stats(shiny).element
        assertEquals(Phase4BattleRules.shiftedElement(
            normalElement, true), shinyElement)
        assertFalse(normalElement == shinyElement)

        val state = QuestState(
            discoveredWeaknesses = setOf("トラ|水"),
            battleSpeed = 2, battleTactics = "AGGRESSIVE")
        val encoded = JSONObject().put("redesign",
            RedesignSaveCodec.encode(state))
        val decoded = RedesignSaveCodec.decode(
            encoded, state.companion)
        assertEquals(setOf("トラ|水"),
            decoded.discoveredWeaknesses)
        assertEquals(2, decoded.battleSpeed)
        assertEquals("AGGRESSIVE", decoded.battleTactics)
        // Phase 3 save (no phase-4 keys) defaults cleanly.
        val old = RedesignSaveCodec.decode(
            JSONObject().put("redesign", JSONObject()),
            state.companion)
        assertTrue(old.discoveredWeaknesses.isEmpty())
        assertEquals(0, old.battleSpeed)
        assertEquals("", old.battleTactics)
    }
}
