package dev.glyphlife.monsterquest.model

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class FieldGateRulesTest {
    private val unlucky = object : Random() {
        override fun nextBits(bitCount: Int): Int =
            if (bitCount == 32) 199 else if (bitCount >= 7) 99
            else (1 shl bitCount) - 1
    }

    private fun monster(
        id: String, body: String, element: String = "無"
    ) = WildMonster(
        id = id, species = "テスト$id", element = element,
        maxHp = 50, attack = 8, bodyType = body
    )

    private fun roadState(
        position: Int, captures: List<WildMonster> = emptyList(),
        party: List<String> = emptyList()
    ) = QuestState(
        companion = Companion(id = "hero", element = "火", level = 5),
        captures = captures, partyIds = party,
        journey = JourneyState(roadPosition = position),
        tapRun = TapRun(phase = TapPhase.WALK)
    )

    @Test fun gateScheduleRotatesThroughAllAbilities() {
        assertNull(FieldGateRules.gateAt(0))
        assertNull(FieldGateRules.gateAt(99))
        assertEquals(FieldAbility.SMASH, FieldGateRules.gateAt(100))
        assertEquals(FieldAbility.FLIGHT, FieldGateRules.gateAt(250))
        assertEquals(FieldAbility.SWIM, FieldGateRules.gateAt(400))
        assertEquals(FieldAbility.GLOW, FieldGateRules.gateAt(550))
        assertEquals(FieldAbility.BURROW, FieldGateRules.gateAt(700))
        assertEquals(FieldAbility.SMASH, FieldGateRules.gateAt(850))
        assertEquals(100, FieldGateRules.nextGateAfter(0))
        assertEquals(250, FieldGateRules.nextGateAfter(100))
    }

    @Test fun abilitiesComeFromBodyPlanAndElement() {
        assertEquals(setOf(FieldAbility.FLIGHT),
            FieldGateRules.abilitiesOf(monster("a", "AVIAN")))
        assertEquals(setOf(FieldAbility.SMASH),
            FieldGateRules.abilitiesOf(monster("g", "GOLEM")))
        assertEquals(setOf(FieldAbility.SWIM),
            FieldGateRules.abilitiesOf(monster("q", "AQUATIC", "水")))
        assertEquals(setOf(FieldAbility.GLOW),
            FieldGateRules.abilitiesOf(monster("s", "SPIRIT")))
        assertEquals(setOf(FieldAbility.BURROW, FieldAbility.GLOW),
            FieldGateRules.abilitiesOf(monster("b", "BEAST", "雷")))
        assertEquals(setOf(FieldAbility.SWIM),
            FieldGateRules.abilitiesOf(monster("e", "BIPED", "水")))
    }

    @Test fun onlyDeployedPartyGrantsAbilities() {
        val avian = monster("avian", "AVIAN")
        val golem = monster("golem", "GOLEM")
        val state = roadState(0, listOf(avian, golem), listOf(avian.id))
        assertEquals(setOf(FieldAbility.FLIGHT),
            FieldGateRules.teamAbilities(state))
        assertTrue(FieldGateRules.canPass(state, FieldAbility.FLIGHT))
        assertFalse(FieldGateRules.canPass(state, FieldAbility.SMASH))
    }

    @Test fun walkingIntoGateHaltsUntilResolved() {
        val arrived = MinuteRoadRules.pressRight(roadState(99), unlucky)
        assertTrue(arrived.journey.gatePending)
        assertEquals(100, arrived.journey.gatePosition)
        assertEquals(99, arrived.journey.roadPosition)
        // Holding right while pending must not move or retrigger.
        val held = MinuteRoadRules.pressRight(arrived, unlucky)
        assertEquals(99, held.journey.roadPosition)
        assertTrue(held.journey.gatePending)
        // Backing off cancels the decision without resolving the gate.
        val backed = MinuteRoadRules.pressLeft(arrived)
        assertFalse(backed.journey.gatePending)
        assertEquals(-1, backed.journey.gateResolvedPosition)
    }

    @Test fun clearRequiresAbilityAndPaysReward() {
        val arrived = MinuteRoadRules.pressRight(roadState(99), unlucky)
        val denied = FieldGateRules.resolve(arrived, clear = true)
        assertTrue(denied.journey.gatePending)

        val golem = monster("golem", "GOLEM")
        val able = arrived.copy(
            captures = listOf(golem), partyIds = listOf(golem.id))
        val cleared = FieldGateRules.resolve(able, clear = true)
        assertFalse(cleared.journey.gatePending)
        assertEquals(100, cleared.journey.roadPosition)
        assertEquals(100, cleared.journey.gateResolvedPosition)
        assertEquals(1, cleared.journey.gatesCleared)
        assertTrue(cleared.tapRun.gold > arrived.tapRun.gold)
        assertEquals(arrived.captureOrbs + 1, cleared.captureOrbs)
    }

    @Test fun bypassPaysNothingAndGateNeverRetriggers() {
        val arrived = MinuteRoadRules.pressRight(roadState(99), unlucky)
        val bypassed = FieldGateRules.resolve(arrived, clear = false)
        assertEquals(100, bypassed.journey.roadPosition)
        assertEquals(0, bypassed.journey.gatesCleared)
        assertEquals(arrived.tapRun.gold, bypassed.tapRun.gold)
        assertEquals(arrived.captureOrbs, bypassed.captureOrbs)
        val walked = MinuteRoadRules.pressRight(bypassed, unlucky)
        assertFalse(walked.journey.gatePending)
        assertEquals(101, walked.journey.roadPosition)
    }
}
