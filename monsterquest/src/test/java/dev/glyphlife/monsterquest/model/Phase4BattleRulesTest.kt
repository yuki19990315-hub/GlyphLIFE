package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class Phase4BattleRulesTest {

    // ---------------------------------------------------------- reactions

    @Test
    fun reactionTableIsComplete36Pairs() {
        val table = Phase4BattleRules.reactionTable()
        assertEquals(36, table.size)
        for (atk in NamingMagic.ELEMENTS) {
            for (def in NamingMagic.ELEMENTS) {
                assertTrue("missing $atk->$def",
                    table.containsKey(atk to def))
                assertEquals(Phase4BattleRules.reaction(atk, def),
                    table[atk to def])
            }
        }
        // Only light<->lightning is neutral; the other 34 react.
        val neutral = table.filterValues { it == null }.keys
        assertEquals(setOf("光" to "雷", "雷" to "光"), neutral)
        assertEquals(34, table.values.count { it != null })
    }

    @Test
    fun specificReactionsMatchDesign() {
        fun r(atk: String, def: String) =
            Phase4BattleRules.reaction(atk, def)
        assertEquals(Reaction.DOUSE, r("水", "火"))
        assertEquals("消火", r("水", "火")!!.nameJa)
        assertEquals(Reaction.STEAM, r("火", "水"))
        assertEquals(Reaction.ELECTROCUTION, r("雷", "水"))
        assertEquals("感電", r("雷", "水")!!.nameJa)
        assertEquals(Reaction.BURNING, r("火", "草"))
        assertEquals(Reaction.ABSORB, r("草", "水"))
        assertEquals(Reaction.TANGLE, r("草", "雷"))
        assertEquals(Reaction.SCORCH, r("雷", "草"))
        assertEquals(Reaction.PURIFY, r("光", "闇"))
        assertEquals(Reaction.CORROSION, r("闇", "光"))
        // Same element always resonates.
        for (el in NamingMagic.ELEMENTS)
            assertEquals(Reaction.RESONANCE, r(el, el))
        // Unknown elements are neutral, never crash.
        assertNull(r("無", "火"))
        assertNull(r("火", ""))
    }

    @Test
    fun reactionEffectsCarryNumbers() {
        val burn = Reaction.BURNING.effects.single()
        assertEquals(ReactionEffectKind.DAMAGE_OVER_TIME, burn.kind)
        assertEquals(ReactionTarget.DEFENDER, burn.target)
        assertEquals(0.06, burn.magnitude, 0.0)
        assertEquals(3, burn.durationTurns)
        assertEquals(1.0, burn.chance, 0.0)

        val shock = Reaction.ELECTROCUTION.effects
        assertEquals(2, shock.size)
        assertEquals(ReactionEffectKind.PARALYZE, shock[0].kind)
        assertEquals(0.30, shock[0].chance, 0.0)

        val purify = Reaction.PURIFY.effects
        assertTrue(purify.any {
            it.kind == ReactionEffectKind.BONUS_DAMAGE &&
                it.magnitude == 0.25 })
        assertTrue(purify.any {
            it.kind == ReactionEffectKind.CLEANSE &&
                it.target == ReactionTarget.ATTACKER })

        val corrosion = Reaction.CORROSION.effects
        assertTrue(corrosion.any {
            it.kind == ReactionEffectKind.HEAL_BLOCK &&
                it.magnitude == 0.50 && it.durationTurns == 3 })

        // Every reaction is fully described for UI/log use.
        for (reaction in Reaction.entries) {
            assertTrue(reaction.nameJa.isNotBlank())
            assertTrue(reaction.descriptionJa.isNotBlank())
            assertTrue(reaction.effects.isNotEmpty())
            for (effect in reaction.effects) {
                assertTrue(effect.chance in 0.0..1.0)
                assertTrue(effect.durationTurns >= 0)
            }
        }
    }

    @Test
    fun reactionPreviewText() {
        val preview = Phase4BattleRules.reactionPreview("火", "草")
        assertTrue(preview.startsWith("火→草：燃焼"))
        assertEquals("光→雷：反応なし",
            Phase4BattleRules.reactionPreview("光", "雷"))
    }

    @Test
    fun weaknessMatchesExistingEffectiveness() {
        assertTrue(Phase4BattleRules.isWeakness("火", "草"))
        assertTrue(Phase4BattleRules.isWeakness("草", "水"))
        assertTrue(Phase4BattleRules.isWeakness("水", "火"))
        assertTrue(Phase4BattleRules.isWeakness("雷", "水"))
        assertTrue(Phase4BattleRules.isWeakness("草", "雷"))
        assertTrue(Phase4BattleRules.isWeakness("光", "闇"))
        assertTrue(Phase4BattleRules.isWeakness("闇", "光"))
        assertFalse(Phase4BattleRules.isWeakness("草", "火"))
        assertFalse(Phase4BattleRules.isWeakness("火", "火"))
        assertFalse(Phase4BattleRules.isWeakness("光", "雷"))
    }

    // ---------------------------------------------------------- AP economy

    @Test
    fun apConstantsAndGainCap() {
        assertEquals(3, Phase4BattleRules.START_AP)
        assertEquals(2, Phase4BattleRules.AP_PER_TURN)
        assertEquals(1, Phase4BattleRules.AP_WEAKNESS_BONUS)
        assertEquals(8, Phase4BattleRules.MAX_AP)
        assertEquals(5, Phase4BattleRules.gainAp(3, false))
        assertEquals(6, Phase4BattleRules.gainAp(3, true))
        // Capped at MAX_AP even with the weakness bonus.
        assertEquals(8, Phase4BattleRules.gainAp(7, true))
        assertEquals(8, Phase4BattleRules.gainAp(8, true))
        assertEquals(8, Phase4BattleRules.gainApImmediate(7, 5))
        assertEquals(0, Phase4BattleRules.gainApImmediate(1, -5))
    }

    @Test
    fun skillCostsByPowerScore() {
        // Basic attack is free.
        assertEquals(0, Phase4BattleRules.skillCost(0, false))
        assertEquals(0, Phase4BattleRules.BASIC_ATTACK_COST)
        // Normal part skills: 2-3.
        assertEquals(2, Phase4BattleRules.skillCost(1, false))
        assertEquals(2, Phase4BattleRules.skillCost(5, false))
        assertEquals(3, Phase4BattleRules.skillCost(6, false))
        assertEquals(3, Phase4BattleRules.skillCost(11, false))
        // Synergies: 4-5.
        assertEquals(4, Phase4BattleRules.skillCost(0, true))
        assertEquals(4, Phase4BattleRules.skillCost(5, true))
        assertEquals(5, Phase4BattleRules.skillCost(6, true))
        assertEquals(5, Phase4BattleRules.skillCost(17, true))
    }

    @Test
    fun skillCostsFromCatalogueSkills() {
        fun part(id: String) = PartCatalogue.byId(id)!!
        // せいなるつき: power 4, x1.7 -> score 11 -> cost 3.
        assertEquals(11, Phase4BattleRules.skillPowerScore(
            part("unicorn_horn").skill))
        assertEquals(3, Phase4BattleRules.skillCost(
            part("unicorn_horn").skill, false))
        // よるのまなざし: power 0, x0.8 -> score 1 -> cost 2.
        assertEquals(2, Phase4BattleRules.skillCost(
            part("owl_eyes").skill, false))
        // Every catalogue part skill costs 2 or 3, never free.
        for (def in PartCatalogue.all) {
            val cost = Phase4BattleRules.skillCost(def.skill, false)
            assertTrue(def.id + " cost " + cost, cost in 2..3)
        }
        // Every synergy costs 4 or 5.
        for (synergy in SynergyCatalogue.all) {
            val cost = Phase4BattleRules.skillCost(
                synergy.skill, true)
            assertTrue(synergy.id + " cost " + cost, cost in 4..5)
        }
        val holyShell = SynergyCatalogue.byId("holy_shell")!!
        assertEquals(5, Phase4BattleRules.skillCost(
            holyShell.skill, true))
        val dream = SynergyCatalogue.byId("dream_powder")!!
        assertEquals(4, Phase4BattleRules.skillCost(
            dream.skill, true))
    }

    @Test
    fun apSpendAndAfford() {
        assertTrue(Phase4BattleRules.canAfford(3, 3))
        assertFalse(Phase4BattleRules.canAfford(2, 3))
        assertEquals(1, Phase4BattleRules.spendAp(4, 3))
        assertEquals(0, Phase4BattleRules.spendAp(2, 5))
    }

    // ---------------------------------------------------------- intent

    @Test
    fun bossTelegraphsChargeThenBigMove() {
        val rng = Random(42L)
        val kinds = (1..8).map { turn ->
            Phase4BattleRules.decideIntent(
                isBoss = true, turn = turn, hpFraction = 1.0,
                hasWornParts = true, rng = rng).kind
        }
        // Turns 3 and 7 charge, 4 and 8 unleash; other turns
        // are ordinary attack/skill.
        assertEquals(IntentKind.CHARGE, kinds[2])
        assertEquals(IntentKind.BIG_MOVE, kinds[3])
        assertEquals(IntentKind.CHARGE, kinds[6])
        assertEquals(IntentKind.BIG_MOVE, kinds[7])
        for (i in listOf(0, 1, 4, 5)) {
            assertTrue(kinds[i] == IntentKind.ATTACK ||
                kinds[i] == IntentKind.SKILL)
        }
        // The cycle holds even at low HP: telegraphs are honest.
        val low = Phase4BattleRules.decideIntent(true, 3, 0.05,
            true, Random(1L))
        assertEquals(IntentKind.CHARGE, low.kind)
        val big = Phase4BattleRules.decideIntent(true, 4, 0.05,
            true, Random(1L))
        assertEquals(IntentKind.BIG_MOVE, big.kind)
        assertEquals(2.2, big.powerMultiplier, 0.0)
        assertEquals("全体", big.targetHint)
        assertTrue(big.label.isNotBlank())
    }

    @Test
    fun intentIsDeterministicGivenRng() {
        fun sequence(seed: Long) = (1..12).map { turn ->
            Phase4BattleRules.decideIntent(false, turn, 0.8,
                false, Random(seed + turn)).kind
        }
        assertEquals(sequence(7L), sequence(7L))
        // Ordinary enemies never charge or use a big move.
        val rng = Random(3L)
        repeat(200) { turn ->
            val intent = Phase4BattleRules.decideIntent(
                false, turn + 1, 0.1, false, rng)
            assertTrue(intent.kind != IntentKind.CHARGE &&
                intent.kind != IntentKind.BIG_MOVE)
            assertTrue(intent.label.isNotBlank())
            assertTrue(intent.targetHint.isNotBlank())
        }
    }

    @Test
    fun breakCancelsOrWeakensBigMove() {
        // Charged part broken: cancelled outright.
        assertEquals(0.0, Phase4BattleRules
            .bigMoveCancelledByBreak("tiger_claw",
                setOf("tiger_claw")), 0.0)
        assertEquals(0.0, Phase4BattleRules
            .bigMoveCancelledByBreak("tiger_claw",
                setOf("fox_tail", "tiger_claw")), 0.0)
        // Other part broken: half power.
        assertEquals(0.5, Phase4BattleRules
            .bigMoveCancelledByBreak("tiger_claw",
                setOf("fox_tail")), 0.0)
        // Nothing broken: full power.
        assertEquals(1.0, Phase4BattleRules
            .bigMoveCancelledByBreak("tiger_claw",
                emptySet()), 0.0)
        // No charged part: cannot cancel, only weaken.
        assertEquals(0.5, Phase4BattleRules
            .bigMoveCancelledByBreak("", setOf("fox_tail")), 0.0)
        assertEquals(1.0, Phase4BattleRules
            .bigMoveMultiplierAfterBreak("", emptySet()), 0.0)
    }

    // ---------------------------------------------------------- chain

    @Test
    fun chainBonusScalingAndCap() {
        assertEquals(0, Phase4BattleRules.chainBonus(0).extraAp)
        assertEquals(1.0, Phase4BattleRules.chainBonus(0)
            .nextDamageMultiplier, 0.0)
        assertEquals(0, Phase4BattleRules.chainBonus(1).extraAp)
        assertEquals(1.05, Phase4BattleRules.chainBonus(1)
            .nextDamageMultiplier, 1e-9)
        assertEquals(1, Phase4BattleRules.chainBonus(2).extraAp)
        assertEquals(1.10, Phase4BattleRules.chainBonus(2)
            .nextDamageMultiplier, 1e-9)
        assertEquals(1, Phase4BattleRules.chainBonus(3).extraAp)
        assertEquals(1.15, Phase4BattleRules.chainBonus(3)
            .nextDamageMultiplier, 1e-9)
        assertEquals(1, Phase4BattleRules.chainBonus(4).extraAp)
        assertEquals(1.20, Phase4BattleRules.chainBonus(4)
            .nextDamageMultiplier, 1e-9)
        // Past the cap: no more AP, multiplier stays x1.20.
        assertEquals(0, Phase4BattleRules.chainBonus(5).extraAp)
        assertEquals(1.20, Phase4BattleRules.chainBonus(99)
            .nextDamageMultiplier, 1e-9)
        assertEquals(4, Phase4BattleRules.MAX_CHAIN)
    }

    // ---------------------------------------------------------- strip

    @Test
    fun stripChanceStacksBrokenAndCap() {
        // Fresh normal part: the plain 8% base.
        assertEquals(0.08, Phase4BattleRules.stripDropChance(
            0.08, partBroken = false, stripStacks = 0), 1e-9)
        // Each failed attempt adds 12 points.
        assertEquals(0.20, Phase4BattleRules.stripDropChance(
            0.08, false, 1), 1e-9)
        assertEquals(0.44, Phase4BattleRules.stripDropChance(
            0.08, false, 3), 1e-9)
        // Stacks past the max are ignored.
        assertEquals(0.44, Phase4BattleRules.stripDropChance(
            0.08, false, 99), 1e-9)
        // Broken part adds 15 points on top of stacks.
        assertEquals(0.35, Phase4BattleRules.stripDropChance(
            0.08, true, 1), 1e-9)
        // Never a formality: capped at 0.95.
        assertEquals(0.95, Phase4BattleRules.stripDropChance(
            0.60, true, 3), 0.0)
        assertEquals(0.95, Phase4BattleRules.stripDropChance(
            1.0, true, 3), 0.0)
        assertEquals(0.0, Phase4BattleRules.stripDropChance(
            -1.0, false, 0), 0.0)
        // Documented risk constants.
        assertEquals(2, Phase4BattleRules.STRIP_AP_COST)
        assertEquals(1.5,
            Phase4BattleRules.DEFENSELESS_DAMAGE_MULTIPLIER, 0.0)
    }

    // ---------------------------------------------------------- tactics

    private fun skill(index: Int, element: String, cost: Int,
        score: Int, heal: Boolean = false) = TacticsSkillOption(
        index, element, cost, score, isHeal = heal)

    private fun enemy(index: Int, element: String, hp: Double,
        partId: String? = null, durability: Double? = null) =
        TacticsEnemyOption(index, element, hp, partId, durability)

    @Test
    fun carefulTacticsHealsWhenAllyLow() {
        val input = TacticsInput(
            tactics = Tactics.CAREFUL,
            actorElement = "水",
            actorHpFraction = 0.9,
            lowestAllyHpFraction = 0.30,
            ap = 5,
            skills = listOf(
                skill(0, "水", 3, 9),
                skill(1, "水", 3, 9, heal = true)),
            enemies = listOf(enemy(0, "火", 0.8)))
        val decision = Phase4BattleRules.decideTactics(input)
        assertEquals(TacticsActionKind.HEAL, decision.kind)
        assertEquals(1, decision.skillIndex)

        // Healthy party: no heal, fights instead (weakness).
        val healthy = Phase4BattleRules.decideTactics(
            input.copy(lowestAllyHpFraction = 0.9))
        assertEquals(TacticsActionKind.SKILL, healthy.kind)
        assertEquals(0, healthy.skillIndex)

        // Heal unaffordable: falls back to fighting.
        val broke = Phase4BattleRules.decideTactics(
            input.copy(ap = 2))
        assertTrue(broke.kind != TacticsActionKind.HEAL)
    }

    @Test
    fun partHunterTargetsAndStripsParts() {
        val base = TacticsInput(
            tactics = Tactics.PART_HUNTER,
            actorElement = "火",
            actorHpFraction = 1.0,
            lowestAllyHpFraction = 1.0,
            ap = 5,
            skills = listOf(skill(0, "火", 3, 8)),
            enemies = listOf(
                enemy(0, "草", 0.9, "fox_tail", 0.8),
                enemy(1, "水", 0.5, "shark_tail", 0.4)),
            canStrip = true)
        // Aims at the part closest to breaking (enemy 1).
        val aim = Phase4BattleRules.decideTactics(base)
        assertEquals(TacticsActionKind.SKILL, aim.kind)
        assertEquals(1, aim.enemyIndex)
        assertEquals("shark_tail", aim.targetPartId)

        // Durability at/under threshold: strip it instead.
        val strip = Phase4BattleRules.decideTactics(base.copy(
            enemies = listOf(
                enemy(0, "草", 0.9, "fox_tail", 0.8),
                enemy(1, "水", 0.5, "shark_tail", 0.20))))
        assertEquals(TacticsActionKind.STRIP, strip.kind)
        assertEquals(1, strip.enemyIndex)
        assertEquals("shark_tail", strip.targetPartId)

        // No AP for the strip cost: keeps hitting the part.
        val noAp = Phase4BattleRules.decideTactics(base.copy(
            ap = 1,
            enemies = listOf(
                enemy(1, "水", 0.5, "shark_tail", 0.20))))
        assertEquals(TacticsActionKind.ATTACK, noAp.kind)
        assertEquals("shark_tail", noAp.targetPartId)

        // No parts anywhere: weakest enemy, no part target.
        val noParts = Phase4BattleRules.decideTactics(base.copy(
            enemies = listOf(enemy(0, "草", 0.9),
                enemy(1, "水", 0.5))))
        assertEquals(1, noParts.enemyIndex)
        assertNull(noParts.targetPartId)
    }

    @Test
    fun aggressiveAndWeaknessTactics() {
        val skills = listOf(
            skill(0, "火", 2, 4),
            skill(1, "水", 3, 9),
            skill(2, "草", 2, 6, heal = true))
        // Fire is strong vs enemy 0 (grass); water is strong
        // against neither, so only the fire skill is a weakness.
        val enemies = listOf(enemy(0, "草", 0.9),
            enemy(1, "雷", 0.4))
        val aggressive = Phase4BattleRules.decideTactics(
            TacticsInput(Tactics.AGGRESSIVE, "火", 1.0, 1.0,
                ap = 5, skills = skills, enemies = enemies))
        // Strongest offensive skill (index 1) at weakest enemy.
        assertEquals(TacticsActionKind.SKILL, aggressive.kind)
        assertEquals(1, aggressive.skillIndex)
        assertEquals(1, aggressive.enemyIndex)

        // Weakness hunter prefers the fire skill vs grass even
        // though the water skill scores higher.
        val weakness = Phase4BattleRules.decideTactics(
            TacticsInput(Tactics.WEAKNESS_HUNTER, "雷", 1.0, 1.0,
                ap = 5, skills = skills, enemies = enemies))
        assertEquals(TacticsActionKind.SKILL, weakness.kind)
        assertEquals(0, weakness.skillIndex)
        assertEquals(0, weakness.enemyIndex)

        // Nothing affordable: basic attack, still weakness-led
        // (fire actor hits the grass enemy, not the weakest).
        val broke = Phase4BattleRules.decideTactics(
            TacticsInput(Tactics.WEAKNESS_HUNTER, "火", 1.0, 1.0,
                ap = 0, skills = skills, enemies = enemies))
        assertEquals(TacticsActionKind.ATTACK, broke.kind)
        assertEquals(0, broke.enemyIndex)

        // No enemies: harmless guard decision.
        val none = Phase4BattleRules.decideTactics(
            TacticsInput(Tactics.AGGRESSIVE, "火", 1.0, 1.0,
                ap = 5, skills = skills, enemies = emptyList()))
        assertEquals(TacticsActionKind.ATTACK, none.kind)
        assertEquals(-1, none.enemyIndex)
    }

    @Test
    fun tacticsLabelsAreJapanese() {
        assertEquals("がんがん", Tactics.AGGRESSIVE.labelJa)
        assertEquals("いのちだいじに", Tactics.CAREFUL.labelJa)
        assertEquals("パーツねらい", Tactics.PART_HUNTER.labelJa)
        assertEquals("弱点ねらい", Tactics.WEAKNESS_HUNTER.labelJa)
        for (tactics in Tactics.entries)
            assertTrue(tactics.descriptionJa.isNotBlank())
    }

    // ---------------------------------------------------------- shiny

    @Test
    fun shinyElementShiftRotation() {
        assertEquals("水", Phase4BattleRules
            .shiftedElement("火", shiny = true))
        assertEquals("草", Phase4BattleRules
            .shiftedElement("水", true))
        assertEquals("雷", Phase4BattleRules
            .shiftedElement("草", true))
        assertEquals("光", Phase4BattleRules
            .shiftedElement("雷", true))
        assertEquals("闇", Phase4BattleRules
            .shiftedElement("光", true))
        assertEquals("火", Phase4BattleRules
            .shiftedElement("闇", true))
        // Non-shiny and unknown pass through.
        for (el in NamingMagic.ELEMENTS)
            assertEquals(el, Phase4BattleRules
                .shiftedElement(el, shiny = false))
        assertEquals("無", Phase4BattleRules
            .shiftedElement("無", true))
        // Six shifts return to the start.
        var el = "火"
        repeat(6) {
            el = Phase4BattleRules.shiftedElement(el, true)
        }
        assertEquals("火", el)
    }

    @Test
    fun shinyAffixRateBonus() {
        assertEquals(0.20, Phase4BattleRules
            .affixRateBonus(shiny = true), 0.0)
        assertEquals(0.0, Phase4BattleRules
            .affixRateBonus(shiny = false), 0.0)
    }

    // ---------------------------------------------------------- graft mode

    @Test
    fun passiveEffectDerivationFromSkill() {
        fun passive(partId: String) = Phase4BattleRules
            .passiveEffectFor(PartCatalogue.byId(partId)!!)
        // Damage skill -> resist its own element 12%.
        val horn = passive("unicorn_horn")
        assertEquals(PassiveEffectKind.ELEMENT_RESIST, horn.kind)
        assertEquals("光", horn.element)
        assertEquals(0.12, horn.magnitude, 0.0)
        // Heal skill -> regen.
        assertEquals(PassiveEffectKind.REGEN,
            passive("holy_shield").kind)
        assertEquals(0.025, passive("holy_shield").magnitude, 0.0)
        // Buff skill -> always-on attack up.
        assertEquals(PassiveEffectKind.ATTACK_UP,
            passive("turtle_shield").kind)
        // Drain skill -> lifesteal on basic attacks.
        assertEquals(PassiveEffectKind.LIFESTEAL,
            passive("bat_wing").kind)
        // Sleep / poison skills -> status resistance.
        assertEquals(PassiveEffectKind.STATUS_RESIST,
            passive("owl_eyes").kind)
        assertEquals(PassiveEffectKind.DOT_RESIST,
            passive("cactus_arm").kind)
        // Every catalogue part has a described passive form.
        for (def in PartCatalogue.all) {
            val effect = Phase4BattleRules.passiveEffectFor(def)
            assertEquals(def.element, effect.element)
            assertTrue(effect.magnitude > 0.0)
            assertTrue(effect.descriptionJa.isNotBlank())
        }
        assertEquals("能動", GraftMode.ACTIVE.labelJa)
        assertEquals("受動", GraftMode.PASSIVE.labelJa)
        assertNotNull(GraftMode.entries)
    }
}
