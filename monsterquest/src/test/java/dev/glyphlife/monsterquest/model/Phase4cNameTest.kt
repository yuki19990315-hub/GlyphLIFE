package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class Phase4cNameTest {
    @Test
    fun hatchedBodyGetsPersonalNameNotSpeciesName() {
        val state = OwnMonsterRules.hatchEgg(
            QuestState(eggs = 1), Random(42))
        val hatched = state.ownBodies.last()
        assertFalse(OwnMonsterRules.isSpeciesDefaultName(
            hatched.name, hatched.baseSpecies))
        assertTrue(hatched.name.isNotBlank())
    }

    @Test
    fun ensureMigratesSpeciesAndBlankNamesButKeepsCustom() {
        val owl = OwnMonster(
            id = "owl", name = "フクロウ", baseSpecies = "フクロウ")
        val owl2 = OwnMonster(
            id = "owl2", name = "フクロウ2", baseSpecies = "フクロウ")
        val blank = OwnMonster(
            id = "blank", name = "", baseSpecies = "トラ")
        val custom = OwnMonster(
            id = "custom", name = "モコ", baseSpecies = "キツネ")
        val ready = OwnMonsterRules.ensure(QuestState(
            ownBodies = listOf(owl, owl2, blank, custom),
            ownPartyIds = listOf(owl.id)))
        val names = ready.ownBodies.map { it.name }
        assertEquals("モコ", ready.ownBodies.last().name)
        assertEquals(names.size, names.toSet().size)
        assertTrue(ready.ownBodies.none {
            OwnMonsterRules.isSpeciesDefaultName(
                it.name, it.baseSpecies)
        })
    }

    @Test
    fun battleActorAndEvolutionUsePersonalName() {
        val body = OwnMonster(
            id = "body", name = "フクロウ", baseSpecies = "フクロウ",
            evolved = true, evolutionName = "魔王フクロウ")
        var state = CommandBattleRules.startExploration(
            QuestState(ownBodies = listOf(body),
                ownPartyIds = listOf(body.id)), Random(7))
        val foe = WildMonster(
            id = "foe", species = "スライム", element = "水",
            maxHp = 30, attack = 1, bodyType = "SPIRIT",
            designSeed = "forge-v1")
        state = CommandBattleRules.startBattle(
            state, listOf(foe), boss = false, rng = Random(8))
        val actor = state.dungeonRun.battle!!.ownActors.single()
        assertEquals("モコ", actor.name)
        assertEquals("フクロウ", actor.species)
        assertTrue(state.ownBodies.single().evolutionName
            .endsWith("モコ"))
    }

    @Test
    fun sharedBuildSpeciesNameIsMigrated() {
        val body = OwnMonster(
            id = "shared", name = "フクロウ",
            baseSpecies = "フクロウ",
            aptitude = Aptitude("BALANCED", "闇", false))
        val decoded = BuildShare.decode(BuildShare.encode(body))!!
        assertEquals("モコ", decoded.name)
        assertEquals("フクロウ", decoded.baseSpecies)
    }
}
