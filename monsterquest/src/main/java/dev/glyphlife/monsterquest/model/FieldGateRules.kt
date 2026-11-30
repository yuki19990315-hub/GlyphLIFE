package dev.glyphlife.monsterquest.model

import dev.glyphlife.monsterquest.pixel.MonsterDesign

/**
 * Field abilities and exploration gates (v6.0 trial, plan A).
 *
 * The one-road journey stays a portrait, one-finger game, but captured
 * monsters now change what the player can REACH: at fixed distances the
 * road is blocked by terrain that only a party carrying the matching
 * field ability can pass for a reward. Bypassing is always possible so
 * a missing capture can never soft-lock a run; it simply pays nothing.
 * This makes capture targets, party composition and fusion results feed
 * back into exploration instead of being separate stat screens.
 */
enum class FieldAbility(val label: String, val gateTitle: String) {
    SMASH("粉砕", "崩れた岩壁"),
    FLIGHT("飛行", "深い谷"),
    SWIM("遊泳", "大河"),
    GLOW("発光", "暗黒の洞窟"),
    BURROW("潜行", "厚い土壁")
}

object FieldGateRules {
    const val FIRST_GATE_POSITION = 100
    const val GATE_INTERVAL = 150

    /** Gate abilities repeat in this order along the road. */
    val rotation = listOf(
        FieldAbility.SMASH, FieldAbility.FLIGHT, FieldAbility.SWIM,
        FieldAbility.GLOW, FieldAbility.BURROW
    )

    /** The gate whose tile is exactly [position], or null on open road. */
    fun gateAt(position: Int): FieldAbility? {
        if (position < FIRST_GATE_POSITION) return null
        val offset = position - FIRST_GATE_POSITION
        if (offset % GATE_INTERVAL != 0) return null
        return rotation[(offset / GATE_INTERVAL) % rotation.size]
    }

    fun nextGateAfter(position: Int): Int {
        if (position < FIRST_GATE_POSITION) return FIRST_GATE_POSITION
        val offset = position - FIRST_GATE_POSITION
        return FIRST_GATE_POSITION +
            (offset / GATE_INTERVAL + 1) * GATE_INTERVAL
    }

    /** Abilities a single monster carries, from body plan and element. */
    fun abilitiesOf(monster: WildMonster): Set<FieldAbility> {
        val result = mutableSetOf<FieldAbility>()
        when (MonsterDesign.bodyType(monster).name) {
            "AVIAN", "DRAGON" -> result += FieldAbility.FLIGHT
            "GOLEM", "MECHA" -> result += FieldAbility.SMASH
            "AQUATIC" -> result += FieldAbility.SWIM
            "SPIRIT" -> result += FieldAbility.GLOW
            "INSECTOID", "BEAST" -> result += FieldAbility.BURROW
            "SERPENT" -> result +=
                if (monster.element == "水") FieldAbility.SWIM
                else FieldAbility.BURROW
        }
        when (monster.element) {
            "水" -> result += FieldAbility.SWIM
            "光", "雷" -> result += FieldAbility.GLOW
        }
        return result
    }

    /** The companion has no body plan; only its element grants an ability. */
    fun companionAbilities(companion: Companion): Set<FieldAbility> =
        when (companion.element) {
            "水" -> setOf(FieldAbility.SWIM)
            "光", "雷" -> setOf(FieldAbility.GLOW)
            else -> emptySet()
        }

    /** Companion plus the deployed party (partyIds), never the whole roster. */
    fun teamAbilities(state: QuestState): Set<FieldAbility> {
        val result = companionAbilities(state.companion).toMutableSet()
        state.partyIds.distinct().forEach { id ->
            state.captures.firstOrNull { it.id == id }
                ?.let { result += abilitiesOf(it) }
        }
        // The companion itself may also be listed among captures in legacy
        // saves; its body plan is unknown there, so element rules above are
        // the only safe source. No other roster member contributes.
        return result
    }

    fun canPass(state: QuestState, ability: FieldAbility): Boolean =
        ability in teamAbilities(state)

    /** Walking into a gate tile halts the journey until the player decides. */
    fun arrive(state: QuestState, gatePosition: Int): QuestState {
        val ability = gateAt(gatePosition) ?: return state
        if (state.journey.gatePending ||
            gatePosition <= state.journey.gateResolvedPosition) return state
        return state.copy(
            journey = state.journey.copy(
                gatePending = true, gatePosition = gatePosition, repeatMs = 0
            ),
            tapRun = state.tapRun.copy(
                message = "⚠ ${ability.gateTitle}が行く手を阻む！" +
                    "「${ability.label}」の能力を持つ仲間がいれば突破できる"
            )
        )
    }

    /**
     * Resolve the pending gate. [clear] requires the ability; a bypass
     * always works but pays nothing. Either way the traveller ends up on
     * the gate tile and the same gate never triggers twice.
     */
    fun resolve(state: QuestState, clear: Boolean): QuestState {
        val journey = state.journey
        if (!journey.gatePending) return state
        val ability = gateAt(journey.gatePosition) ?: return state.copy(
            journey = journey.copy(gatePending = false, gatePosition = -1)
        )
        if (clear && !canPass(state, ability)) return state
        val position = journey.gatePosition
        val cleared = journey.gatesCleared + if (clear) 1 else 0
        val crystal = clear && cleared % 3 == 0
        val gold = if (clear) 120 + MinuteRoadRules.area(position) * 15 else 0
        return state.copy(
            captureOrbs = (state.captureOrbs + if (clear) 1 else 0)
                .coerceAtMost(99),
            summonStones = (state.summonStones + if (crystal) 1 else 0)
                .coerceAtMost(999),
            tapRun = state.tapRun.copy(
                floor = MinuteRoadRules.area(position),
                steps = position % TapAdventure.STEPS_PER_FLOOR,
                gold = (state.tapRun.gold + gold).coerceAtMost(999999),
                message = if (clear)
                    "✦ ${ability.gateTitle}を${ability.label}で突破！" +
                        " 報酬 +${gold}G / 捕獲玉+1" +
                        (if (crystal) " / 召喚結晶+1" else "") +
                        "（突破 ${cleared} 回目）"
                else "迂回して${ability.gateTitle}を越えた…報酬はなし。" +
                    "「${ability.label}」を持つ仲間を捕まえると突破できる"
            ),
            journey = journey.copy(
                gatePending = false, gatePosition = -1,
                gateResolvedPosition = position,
                gatesCleared = cleared,
                roadPosition = position,
                roadBestPosition = maxOf(journey.roadBestPosition, position),
                repeatMs = 0
            )
        )
    }
}
