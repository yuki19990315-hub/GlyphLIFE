package dev.glyphlife.monsterquest.model

import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Phase 4a battle rules: pure, engine-agnostic building blocks
 * for [CommandBattleRules] to call. Nothing here mutates battle
 * state; every function returns data (reaction effects, AP
 * numbers, enemy intent, tactics decisions) that the battle
 * engine applies, so UI previews and tests can share the exact
 * same numbers as resolution.
 *
 * Elements are the existing strings of [NamingMagic.ELEMENTS]
 * (火・水・草・雷・光・闇) and effectiveness is unchanged:
 * [DungeonRules.effectiveness] stays strong x1.5 / weak x0.67
 * (火→草→水→火, 雷 beats 水 and loses to 草, 光⇄闇 mutual
 * weakness). Reactions layer *on top* of that multiplier; they
 * never replace it.
 */

// ------------------------------------------------------------- reactions

/** Who a [ReactionEffect] lands on. */
enum class ReactionTarget { ATTACKER, DEFENDER }

/**
 * Kinds of reaction effect the engine must know how to apply.
 * [magnitude] semantics per kind (see [ReactionEffect]):
 * - ATTACK_UP / ATTACK_DOWN: fraction of attack gained/lost
 *   (0.10 = +10%), non-stacking, refreshes duration.
 * - SPEED_DOWN: fraction of speed lost (0.25 = -25%).
 * - VULNERABLE: extra fraction of damage taken (0.15 = +15%).
 * - DAMAGE_OVER_TIME: fraction of the target's max HP lost at
 *   the start of each of its turns.
 * - DEFENDER_HEAL / ATTACKER_HEAL: fraction of that actor's
 *   max HP restored immediately.
 * - DRAIN: fraction of the damage dealt returned as HP.
 * - PARALYZE: the target may lose its action (like sleep);
 *   magnitude is unused (0.0), [ReactionEffect.chance] rules.
 * - BONUS_DAMAGE: extra damage equal to this fraction of the
 *   damage just dealt.
 * - CLEANSE: removes the target's debuffs (attack/speed down,
 *   vulnerable, heal block, DoT); magnitude unused (0.0).
 * - HEAL_BLOCK: fraction by which healing received is cut.
 * - AP_GAIN: whole AP granted to the attacker's side
 *   (magnitude 1.0 = +1 AP, still capped by [Phase4BattleRules.MAX_AP]).
 */
enum class ReactionEffectKind(val labelJa: String) {
    ATTACK_UP("攻撃アップ"),
    ATTACK_DOWN("攻撃ダウン"),
    SPEED_DOWN("素早さダウン"),
    VULNERABLE("被ダメージアップ"),
    DAMAGE_OVER_TIME("継続ダメージ"),
    DEFENDER_HEAL("防御側回復"),
    ATTACKER_HEAL("攻撃側回復"),
    DRAIN("吸収回復"),
    PARALYZE("麻痺"),
    BONUS_DAMAGE("追加ダメージ"),
    CLEANSE("デバフ解除"),
    HEAL_BLOCK("回復阻害"),
    AP_GAIN("AP獲得")
}

/**
 * One atomic reaction effect. [durationTurns] 0 means instant.
 * [chance] is rolled by the engine with its battle RNG; a
 * reaction whose every effect fails its roll simply does not
 * trigger (the log line should follow the roll, not precede it).
 */
data class ReactionEffect(
    val kind: ReactionEffectKind,
    val target: ReactionTarget,
    val magnitude: Double,
    val durationTurns: Int = 0,
    val chance: Double = 1.0
)

/**
 * Element reactions: what happens *in addition* to the plain
 * effectiveness multiplier when an attack of one element hits
 * a defender of another. The full 6x6 table is defined in
 * [Phase4BattleRules.reaction]; only 光⇄雷 is neutral (both are
 * light phenomena and cancel out), every other ordered pair
 * reacts. Same-element hits resonate instead of clashing.
 *
 * Design notes: strong matchups (x1.5) get offensive reactions
 * (burn, absorb, purify...), weak matchups (x0.67) get
 * defender-favouring or consolation reactions (steam heals the
 * defender, watering grass heals it), so picking a resisted
 * element is a real trade-off rather than merely less damage.
 */
enum class Reaction(
    val nameJa: String,
    val descriptionJa: String,
    val effects: List<ReactionEffect>
) {
    /** Same element: 火→火, 水→水, ... Attack +8% for 2 turns. */
    RESONANCE("共鳴", "同じ属性同士で共鳴し、攻撃側の攻撃が2ターン8%上がる",
        listOf(ReactionEffect(ReactionEffectKind.ATTACK_UP,
            ReactionTarget.ATTACKER, 0.08, durationTurns = 2))),

    // ---- fire attacking
    /** 火→水 (weak): steam soothes the defender. */
    STEAM("蒸気", "水が蒸気になり、防御側のHPが最大HPの5%回復する",
        listOf(ReactionEffect(ReactionEffectKind.DEFENDER_HEAL,
            ReactionTarget.DEFENDER, 0.05))),
    /** 火→草 (strong): burning DoT, 6% max HP x 3 turns. */
    BURNING("燃焼", "草が燃え続け、3ターン毎ターン最大HPの6%のダメージ",
        listOf(ReactionEffect(ReactionEffectKind.DAMAGE_OVER_TIME,
            ReactionTarget.DEFENDER, 0.06, durationTurns = 3))),
    /** 火→雷: overheated conductor takes +15% damage, 2 turns. */
    OVERHEAT("過熱", "熱で膨らみ、2ターン受けるダメージが15%増える",
        listOf(ReactionEffect(ReactionEffectKind.VULNERABLE,
            ReactionTarget.DEFENDER, 0.15, durationTurns = 2))),
    /** 火→光: heat haze, attacker attack +10% for 2 turns. */
    MIRAGE("陽炎", "陽炎が揺らめき、攻撃側の攻撃が2ターン10%上がる",
        listOf(ReactionEffect(ReactionEffectKind.ATTACK_UP,
            ReactionTarget.ATTACKER, 0.10, durationTurns = 2))),
    /** 火→闇: shadow burns away slowly, 4% x 2 turns. */
    SHADOW_BURN("焼き払い", "闇が焼かれ、2ターン毎ターン最大HPの4%のダメージ",
        listOf(ReactionEffect(ReactionEffectKind.DAMAGE_OVER_TIME,
            ReactionTarget.DEFENDER, 0.04, durationTurns = 2))),

    // ---- water attacking
    /** 水→火 (strong): doused flames, attack -20% for 2 turns. */
    DOUSE("消火", "炎が消えかけ、防御側の攻撃が2ターン20%下がる",
        listOf(ReactionEffect(ReactionEffectKind.ATTACK_DOWN,
            ReactionTarget.DEFENDER, 0.20, durationTurns = 2))),
    /** 水→草 (weak): watering the plant heals it 5%. */
    WATERING("潤い", "草が水を吸って育ち、防御側のHPが最大HPの5%回復する",
        listOf(ReactionEffect(ReactionEffectKind.DEFENDER_HEAL,
            ReactionTarget.DEFENDER, 0.05))),
    /** 水→雷: wet conductor, 20% chance to paralyze 1 turn. */
    CONDUCTION("通電", "濡れた体に電気が走り、20%の確率で1ターン麻痺する",
        listOf(ReactionEffect(ReactionEffectKind.PARALYZE,
            ReactionTarget.DEFENDER, 0.0, durationTurns = 1,
            chance = 0.20))),
    /** 水→闇: washing away curses cleanses the attacker. */
    WASH_AWAY("洗い流し", "闇の呪いが洗い流され、攻撃側のデバフが解除される",
        listOf(ReactionEffect(ReactionEffectKind.CLEANSE,
            ReactionTarget.ATTACKER, 0.0))),

    // ---- grass attacking
    /** 草→火 (weak): the attacker catches fire, 4% x 2 turns. */
    CATCH_FIRE("延焼", "草に火が移り、攻撃側が2ターン毎ターン最大HPの4%のダメージ",
        listOf(ReactionEffect(ReactionEffectKind.DAMAGE_OVER_TIME,
            ReactionTarget.ATTACKER, 0.04, durationTurns = 2))),
    /** 草→水 (strong): roots drink, drain 30% of damage dealt. */
    ABSORB("吸収", "根が水を吸い、与えたダメージの30%だけ攻撃側が回復する",
        listOf(ReactionEffect(ReactionEffectKind.DRAIN,
            ReactionTarget.ATTACKER, 0.30))),
    /** 草→雷 (strong): vines tangle, speed -25% for 2 turns. */
    TANGLE("絡まる", "蔓が絡みつき、防御側の素早さが2ターン25%下がる",
        listOf(ReactionEffect(ReactionEffectKind.SPEED_DOWN,
            ReactionTarget.DEFENDER, 0.25, durationTurns = 2))),
    /** 草→光: photosynthesis heals the attacker 5%. */
    PHOTOSYNTHESIS("光合成", "光を浴びて光合成し、攻撃側のHPが最大HPの5%回復する",
        listOf(ReactionEffect(ReactionEffectKind.ATTACKER_HEAL,
            ReactionTarget.ATTACKER, 0.05))),
    /** 草→闇: roots pin the shadow, attack -15% for 2 turns. */
    ROOT_BIND("根絡み", "根が影を縫い止め、防御側の攻撃が2ターン15%下がる",
        listOf(ReactionEffect(ReactionEffectKind.ATTACK_DOWN,
            ReactionTarget.DEFENDER, 0.15, durationTurns = 2))),

    // ---- lightning attacking
    /** 雷→火: burst flames, +15% damage taken for 2 turns. */
    BURST("爆ぜる", "炎が爆ぜ、2ターン受けるダメージが15%増える",
        listOf(ReactionEffect(ReactionEffectKind.VULNERABLE,
            ReactionTarget.DEFENDER, 0.15, durationTurns = 2))),
    /** 雷→水 (strong): shock — 30% paralyze + 3% DoT x 2. */
    ELECTROCUTION("感電", "水に電気が走り、30%の確率で1ターン麻痺、さらに2ターン最大HPの3%の継続ダメージ",
        listOf(
            ReactionEffect(ReactionEffectKind.PARALYZE,
                ReactionTarget.DEFENDER, 0.0, durationTurns = 1,
                chance = 0.30),
            ReactionEffect(ReactionEffectKind.DAMAGE_OVER_TIME,
                ReactionTarget.DEFENDER, 0.03, durationTurns = 2))),
    /** 雷→草 (weak): scorched leaves still smoulder, 4% x 2. */
    SCORCH("焦げ", "葉が焦げ、2ターン毎ターン最大HPの4%のダメージ",
        listOf(ReactionEffect(ReactionEffectKind.DAMAGE_OVER_TIME,
            ReactionTarget.DEFENDER, 0.04, durationTurns = 2))),
    /** 雷→闇: lightning splits the dark, +15% taken, 2 turns. */
    DARK_SPLIT("闇裂き", "雷光が闇を裂き、2ターン受けるダメージが15%増える",
        listOf(ReactionEffect(ReactionEffectKind.VULNERABLE,
            ReactionTarget.DEFENDER, 0.15, durationTurns = 2))),

    // ---- light attacking
    /** 光→火: glare dazzles, attack -15% for 2 turns. */
    DAZZLE("眩惑", "強い光に目が眩み、防御側の攻撃が2ターン15%下がる",
        listOf(ReactionEffect(ReactionEffectKind.ATTACK_DOWN,
            ReactionTarget.DEFENDER, 0.15, durationTurns = 2))),
    /** 光→水: a rainbow blessing heals the attacker 5%. */
    RAINBOW("虹の加護", "虹がかかり、攻撃側のHPが最大HPの5%回復する",
        listOf(ReactionEffect(ReactionEffectKind.ATTACKER_HEAL,
            ReactionTarget.ATTACKER, 0.05))),
    /** 光→草: light grows the plant, defender heals 5%. */
    NURTURE("育成", "光で草が育ち、防御側のHPが最大HPの5%回復する",
        listOf(ReactionEffect(ReactionEffectKind.DEFENDER_HEAL,
            ReactionTarget.DEFENDER, 0.05))),
    /** 光→闇 (strong): +25% bonus damage and attacker cleansed. */
    PURIFY("浄化", "闇が浄化され、与えたダメージの25%の追加ダメージ＋攻撃側のデバフ解除",
        listOf(
            ReactionEffect(ReactionEffectKind.BONUS_DAMAGE,
                ReactionTarget.DEFENDER, 0.25),
            ReactionEffect(ReactionEffectKind.CLEANSE,
                ReactionTarget.ATTACKER, 0.0))),

    // ---- darkness attacking
    /** 闇→火: shadow-flame DoT, 4% x 2 turns. */
    SHADOW_FLAME("影炎", "黒い炎が燃え、2ターン毎ターン最大HPの4%のダメージ",
        listOf(ReactionEffect(ReactionEffectKind.DAMAGE_OVER_TIME,
            ReactionTarget.DEFENDER, 0.04, durationTurns = 2))),
    /** 闇→水: murky water, attack -15% for 2 turns. */
    MURK("濁り", "水が濁り、防御側の攻撃が2ターン15%下がる",
        listOf(ReactionEffect(ReactionEffectKind.ATTACK_DOWN,
            ReactionTarget.DEFENDER, 0.15, durationTurns = 2))),
    /** 闇→草: withering DoT, 4% x 2 turns. */
    WITHER("枯死", "草が枯れ、2ターン毎ターン最大HPの4%のダメージ",
        listOf(ReactionEffect(ReactionEffectKind.DAMAGE_OVER_TIME,
            ReactionTarget.DEFENDER, 0.04, durationTurns = 2))),
    /** 闇→雷: darkness drinks the charge, 50% chance +1 AP. */
    ABSORB_CHARGE("吸電", "闇が電気を吸い、50%の確率で味方全体のAPが1増える",
        listOf(ReactionEffect(ReactionEffectKind.AP_GAIN,
            ReactionTarget.ATTACKER, 1.0, chance = 0.50))),
    /** 闇→光 (strong): corrosion DoT 5% x 3 + heal cut 50%. */
    CORROSION("侵食", "光が侵食され、3ターン毎ターン最大HPの5%のダメージ＋回復量50%ダウン",
        listOf(
            ReactionEffect(ReactionEffectKind.DAMAGE_OVER_TIME,
                ReactionTarget.DEFENDER, 0.05, durationTurns = 3),
            ReactionEffect(ReactionEffectKind.HEAL_BLOCK,
                ReactionTarget.DEFENDER, 0.50, durationTurns = 3)))
}

// ------------------------------------------------------------- enemy intent

/** What an enemy telegraphs it will do this turn. */
enum class IntentKind(val labelJa: String) {
    ATTACK("攻撃"),
    SKILL("スキル"),
    CHARGE("大技溜め"),
    BIG_MOVE("大技"),
    DEFEND("防御"),
    HEAL("回復")
}

/**
 * One enemy's declared intent, shown to the player before
 * commands are chosen (the "予告" that makes part-breaking and
 * defending meaningful decisions).
 *
 * [powerMultiplier] is relative to a normal attack: attack
 * 1.0, skill 1.4, big move 2.2, charge/defend/heal 0.0 (heal
 * instead restores [Phase4BattleRules.INTENT_HEAL_FRACTION] of
 * max HP; defend halves damage taken that turn). [targetHint]
 * is a Japanese display hint ("単体", "全体", "自分"), not a
 * locked target — the engine still picks the actual target at
 * resolution, so the hint never lies about a specific ally.
 */
data class EnemyIntent(
    val kind: IntentKind,
    val label: String,
    val targetHint: String,
    val powerMultiplier: Double = 1.0
)

// ------------------------------------------------------------- weakness chain

/**
 * Reward for the [chainCount]-th consecutive weakness hit by
 * the party within one round (chain resets each round, and a
 * non-weakness hit does not break it — only the round ending
 * does; that keeps 3-actor parties able to reach the cap).
 *
 * [extraAp] is granted immediately when this chain count is
 * reached (not cumulative): hits 2..4 grant +1 AP each, hit 1
 * and hits past the cap grant 0. [nextDamageMultiplier]
 * applies to the party's next damaging hit this round:
 * x1.05 / x1.10 / x1.15 / x1.20 at chain 1 / 2 / 3 / 4+.
 */
data class ChainBonus(
    val chainCount: Int,
    val extraAp: Int,
    val nextDamageMultiplier: Double
)

// ------------------------------------------------------------- auto-tactics

/** さくせん (auto-battle policy) chosen per ally. */
enum class Tactics(val labelJa: String, val descriptionJa: String) {
    AGGRESSIVE("がんがん", "一番強い技で一番弱った敵を攻める"),
    CAREFUL("いのちだいじに", "味方のHPが減ったら回復を優先する"),
    PART_HUNTER("パーツねらい", "敵のパーツを狙い、壊れかけたらはぎとる"),
    WEAKNESS_HUNTER("弱点ねらい", "敵の弱点属性の技を優先する")
}

enum class TacticsActionKind { ATTACK, SKILL, HEAL, STRIP }

/**
 * One skill the acting ally could use, flattened for the
 * decision helper. [index] is the caller's own identifier
 * (e.g. position in the command menu) and is echoed back in
 * [TacticsDecision.skillIndex]. [powerScore] is
 * [Phase4BattleRules.skillPowerScore] of the skill.
 */
data class TacticsSkillOption(
    val index: Int,
    val element: String,
    val cost: Int,
    val powerScore: Int,
    val isHeal: Boolean = false,
    val isSupport: Boolean = false,
    val isSynergy: Boolean = false
)

/**
 * One enemy as the decision helper sees it. [wornPartId] is the
 * breakable/worn part worth aiming at (null when none or
 * already broken); [partDurabilityFraction] is the part's
 * remaining durability as a fraction of its break threshold
 * (1.0 = untouched, 0.0 = about to break).
 */
data class TacticsEnemyOption(
    val index: Int,
    val element: String,
    val hpFraction: Double,
    val wornPartId: String? = null,
    val partDurabilityFraction: Double? = null
)

/** Everything [Phase4BattleRules.decideTactics] may look at. */
data class TacticsInput(
    val tactics: Tactics,
    val actorElement: String,
    val actorHpFraction: Double,
    /** Lowest HP fraction among living allies (actor included). */
    val lowestAllyHpFraction: Double,
    val ap: Int,
    val skills: List<TacticsSkillOption> = emptyList(),
    val enemies: List<TacticsEnemyOption> = emptyList(),
    /** True when はぎとる is currently legal for this actor. */
    val canStrip: Boolean = false
)

/**
 * The chosen action. [skillIndex] / [enemyIndex] echo the
 * [TacticsSkillOption.index] / [TacticsEnemyOption.index] of
 * the choice (-1 when not applicable); [targetPartId] is set
 * when the action aims at a part (part-targeted attack/skill
 * or はぎとる). [reasonJa] is a short log/preview explanation.
 */
data class TacticsDecision(
    val kind: TacticsActionKind,
    val skillIndex: Int = -1,
    val enemyIndex: Int = -1,
    val targetPartId: String? = null,
    val reasonJa: String = ""
)

// ------------------------------------------------------------- graft mode

/**
 * How a grafted part is used: 能動 (active — its skill is a
 * command, as today) or 受動 (passive — no command, instead a
 * small always-on effect derived from the skill, see
 * [Phase4BattleRules.passiveEffectFor]).
 *
 * Feasibility: this is a clean additive model. Persistence
 * only needs one new per-slot map on the body (slot -> mode
 * name) whose absence means ACTIVE, so every existing save
 * loads unchanged and `ensure()` just filters unknown values.
 * The choice is made at graft time and, like the graft itself,
 * is permanent. Passive parts should not gain proficiency
 * (their skill is never "used") and still count for synergy
 * unlocks (the part is physically there) — both are engine
 * policy decisions documented here, not data-model changes.
 */
enum class GraftMode(val labelJa: String) {
    ACTIVE("能動"),
    PASSIVE("受動")
}

enum class PassiveEffectKind(val labelJa: String) {
    /** Resist the part's own element: damage taken x(1-magnitude). */
    ELEMENT_RESIST("属性耐性"),
    /** Restore magnitude fraction of max HP each turn. */
    REGEN("自動回復"),
    /** Attack up by magnitude fraction, always on. */
    ATTACK_UP("攻撃アップ"),
    /** Basic attacks drain magnitude fraction of damage dealt. */
    LIFESTEAL("吸収"),
    /** Magnitude chance to shrug off sleep/paralysis. */
    STATUS_RESIST("状態異常耐性"),
    /** Magnitude chance to shrug off poison/DoT application. */
    DOT_RESIST("継続ダメージ耐性")
}

/** Always-on effect of a passively grafted part. */
data class PassiveEffect(
    val kind: PassiveEffectKind,
    val element: String,
    val magnitude: Double,
    val descriptionJa: String
)

// ------------------------------------------------------------- rules

object Phase4BattleRules {

    /** The six elements, in canonical order. */
    val ELEMENTS: List<String> = NamingMagic.ELEMENTS

    // ---------------------------------------------------------- reactions

    /**
     * The reaction for an ordered element pair, or null when
     * neutral (only 光⇄雷). Unknown element strings are neutral.
     * Same-element pairs resonate. See [Reaction] for numbers.
     */
    fun reaction(attackElement: String, defendElement: String):
        Reaction? {
        if (attackElement !in ELEMENTS ||
            defendElement !in ELEMENTS) return null
        if (attackElement == defendElement) return Reaction.RESONANCE
        return when (attackElement to defendElement) {
            "火" to "水" -> Reaction.STEAM
            "火" to "草" -> Reaction.BURNING
            "火" to "雷" -> Reaction.OVERHEAT
            "火" to "光" -> Reaction.MIRAGE
            "火" to "闇" -> Reaction.SHADOW_BURN
            "水" to "火" -> Reaction.DOUSE
            "水" to "草" -> Reaction.WATERING
            "水" to "雷" -> Reaction.CONDUCTION
            "水" to "光" -> Reaction.RAINBOW
            "水" to "闇" -> Reaction.WASH_AWAY
            "草" to "火" -> Reaction.CATCH_FIRE
            "草" to "水" -> Reaction.ABSORB
            "草" to "雷" -> Reaction.TANGLE
            "草" to "光" -> Reaction.PHOTOSYNTHESIS
            "草" to "闇" -> Reaction.ROOT_BIND
            "雷" to "火" -> Reaction.BURST
            "雷" to "水" -> Reaction.ELECTROCUTION
            "雷" to "草" -> Reaction.SCORCH
            "雷" to "闇" -> Reaction.DARK_SPLIT
            "光" to "火" -> Reaction.DAZZLE
            "光" to "水" -> Reaction.RAINBOW
            "光" to "草" -> Reaction.NURTURE
            "光" to "闇" -> Reaction.PURIFY
            "闇" to "火" -> Reaction.SHADOW_FLAME
            "闇" to "水" -> Reaction.MURK
            "闇" to "草" -> Reaction.WITHER
            "闇" to "雷" -> Reaction.ABSORB_CHARGE
            "闇" to "光" -> Reaction.CORROSION
            // 光→雷 and 雷→光: light phenomena cancel out.
            else -> null
        }
    }

    /** All 36 ordered pairs; null value = explicitly neutral. */
    fun reactionTable(): Map<Pair<String, String>, Reaction?> =
        ELEMENTS.flatMap { atk ->
            ELEMENTS.map { def -> (atk to def) to reaction(atk, def) }
        }.toMap()

    /** One-line preview for command menus, e.g.
     *  "火→草：燃焼（草が燃え続け、…）" or "光→雷：反応なし". */
    fun reactionPreview(attackElement: String,
        defendElement: String): String {
        val found = reaction(attackElement, defendElement)
            ?: return "$attackElement→$defendElement：反応なし"
        return "$attackElement→$defendElement：${found.nameJa}" +
            "（${found.descriptionJa}）"
    }

    /** True when the attack element hits a weakness (x1.5). */
    fun isWeakness(attackElement: String,
        defendElement: String): Boolean =
        DungeonRules.effectiveness(attackElement, defendElement) > 1.0

    // ---------------------------------------------------------- AP economy

    /**
     * AP is per monster: each own actor starts at [START_AP],
     * gains [AP_PER_TURN] at each round start and
     * +[AP_WEAKNESS_BONUS] immediately when it hits a weakness,
     * capped at [MAX_AP]. A normal skill costs 2-3 and a
     * synergy 4-5, so a synergy every other round is
     * sustainable, every round is not.
     */
    const val START_AP = 3
    const val AP_PER_TURN = 2
    const val AP_WEAKNESS_BONUS = 1
    const val MAX_AP = 8
    const val BASIC_ATTACK_COST = 0

    /**
     * A skill's power score: flat power plus multiplier headroom
     * ((multiplier - 1.0) x 10, rounded), at least 1 for a real
     * skill. Examples from the catalogue: せいなるつき 11,
     * よるのまなざし 1, 聖なる甲羅 (synergy) 17, 夢幻の粉 1.
     */
    fun skillPowerScore(skill: PartSkill): Int =
        (skill.power + ((skill.multiplier - 1.0) * 10).roundToInt())
            .coerceAtLeast(1)

    /**
     * AP cost by power score ([skillPowerScore]; the basic
     * attack passes 0). Basic attack 0; normal part skill 2
     * (score 1-5) or 3 (score 6+); synergy 4 (score 0-5) or 5
     * (score 6+).
     */
    fun skillCost(power: Int, isSynergy: Boolean): Int = when {
        isSynergy -> if (power >= 6) 5 else 4
        power <= 0 -> BASIC_ATTACK_COST
        power <= 5 -> 2
        else -> 3
    }

    /** AP cost of a catalogue skill / synergy skill. */
    fun skillCost(skill: PartSkill, isSynergy: Boolean): Int =
        skillCost(skillPowerScore(skill), isSynergy)

    fun canAfford(currentAp: Int, cost: Int): Boolean =
        currentAp >= cost

    /** AP after paying [cost]; never below 0. Callers should
     *  gate on [canAfford] — this only clamps arithmetic. */
    fun spendAp(currentAp: Int, cost: Int): Int =
        (currentAp - cost).coerceAtLeast(0)

    /**
     * AP gain: +[AP_PER_TURN], plus [AP_WEAKNESS_BONUS] when
     * [weaknessHit], capped at [MAX_AP]. The engine grants the
     * weakness bonus immediately via [gainApImmediate] and the
     * per-turn gain at round end.
     * Immediate in-round gains (chain, 吸電) are added by the
     * engine through [gainApImmediate] instead.
     */
    fun gainAp(current: Int, weaknessHit: Boolean): Int =
        (current + AP_PER_TURN +
            if (weaknessHit) AP_WEAKNESS_BONUS else 0)
            .coerceIn(0, MAX_AP)

    /** Immediate AP gain (chain bonus, reaction), capped. */
    fun gainApImmediate(current: Int, amount: Int): Int =
        (current + amount).coerceIn(0, MAX_AP)

    // ---------------------------------------------------------- enemy intent

    /** Fraction of max HP an INTENT HEAL restores. */
    const val INTENT_HEAL_FRACTION = 0.15
    /** Damage-taken multiplier while an enemy defends. */
    const val INTENT_DEFEND_MULTIPLIER = 0.5
    /** Boss charge/big-move cycle length in turns. */
    const val BOSS_BIG_MOVE_CYCLE = 4

    /**
     * Decides one enemy's telegraphed intent. Deterministic
     * given [rng]; [turn] is the 1-based battle round.
     *
     * Bosses run a fixed telegraph cycle that nothing
     * overrides: turns 3, 7, 11, ... charge （大技溜め） and
     * turns 4, 8, 12, ... unleash （大技， x2.2, whole party).
     * The charge turn is the player's window to break the
     * charged worn part (see [bigMoveCancelledByBreak]).
     * Outside the cycle a boss uses a worn-part skill 45% of
     * the time when it has worn parts, else attacks; below 30%
     * HP it may instead heal (25%) or defend (15%).
     *
     * Ordinary enemies attack mostly, use their species skill
     * 25% of the time, defend 10%, and below 25% HP heal 35%
     * of the time instead of attacking.
     */
    fun decideIntent(
        isBoss: Boolean,
        turn: Int,
        hpFraction: Double,
        hasWornParts: Boolean,
        rng: Random
    ): EnemyIntent {
        val hp = hpFraction.coerceIn(0.0, 1.0)
        if (isBoss) {
            when (turn.coerceAtLeast(1) % BOSS_BIG_MOVE_CYCLE) {
                3 -> return EnemyIntent(IntentKind.CHARGE,
                    "大技を溜めている！", "全体", 0.0)
                0 -> return EnemyIntent(IntentKind.BIG_MOVE,
                    "大技が来る！", "全体", 2.2)
            }
            if (hp < 0.30) {
                val roll = rng.nextInt(100)
                if (roll < 25) return healIntent()
                if (roll < 40) return defendIntent()
            }
            if (hasWornParts && rng.nextInt(100) < 45)
                return skillIntent()
            return attackIntent()
        }
        if (hp < 0.25 && rng.nextInt(100) < 35) return healIntent()
        return when (rng.nextInt(100)) {
            in 0..24 -> skillIntent()
            in 25..34 -> defendIntent()
            else -> attackIntent()
        }
    }

    private fun attackIntent() =
        EnemyIntent(IntentKind.ATTACK, "攻撃してくる", "単体", 1.0)
    private fun skillIntent() =
        EnemyIntent(IntentKind.SKILL, "スキルを使う", "単体", 1.4)
    private fun defendIntent() =
        EnemyIntent(IntentKind.DEFEND, "身を守っている", "自分", 0.0)
    private fun healIntent() =
        EnemyIntent(IntentKind.HEAL, "回復しようとしている", "自分", 0.0)

    /**
     * Big-move damage multiplier after part breaks during the
     * charge turn. The engine records which worn part the boss
     * is charging through ([chargedPartId], chosen at charge
     * time, typically a random unbroken worn part) and which
     * parts broke before the big move resolves:
     * - charged part broken: 0.0 — the big move is cancelled
     *   outright ("大技が止まった！"), the reward for reading
     *   the telegraph;
     * - some other part broken: 0.5 — the move still fires
     *   but at half power;
     * - nothing broken: 1.0.
     * A blank [chargedPartId] (boss has no worn parts) can
     * never be cancelled, only weakened by other breaks.
     */
    fun bigMoveCancelledByBreak(
        chargedPartId: String,
        brokenPartIdsDuringCharge: Set<String>
    ): Double = when {
        chargedPartId.isNotBlank() &&
            chargedPartId in brokenPartIdsDuringCharge -> 0.0
        brokenPartIdsDuringCharge.isNotEmpty() -> 0.5
        else -> 1.0
    }

    /** Alias reading as a multiplier rather than a cancellation. */
    fun bigMoveMultiplierAfterBreak(
        chargedPartId: String,
        brokenPartIdsDuringCharge: Set<String>
    ): Double = bigMoveCancelledByBreak(
        chargedPartId, brokenPartIdsDuringCharge)

    // ---------------------------------------------------------- weakness chain

    /** Chain counts past this grant no further bonus. */
    const val MAX_CHAIN = 4

    /** Bonus for reaching [chainCount] weakness hits this round. */
    fun chainBonus(chainCount: Int): ChainBonus {
        val count = chainCount.coerceAtLeast(0)
        val capped = count.coerceAtMost(MAX_CHAIN)
        return ChainBonus(
            chainCount = count,
            extraAp = if (count in 2..MAX_CHAIN) 1 else 0,
            nextDamageMultiplier = 1.0 + 0.05 * capped
        )
    }

    // ---------------------------------------------------------- strip （はぎとる)

    /**
     * はぎとる: spend the actor's action (and [STRIP_AP_COST]
     * AP) working a breakable/worn part loose. Each use adds
     * one strip stack to that part (max [MAX_STRIP_STACKS]),
     * raising its drop chance at victory (see
     * [stripDropChance]); the stripper is defenseless until
     * its next turn, taking [DEFENSELESS_DAMAGE_MULTIPLIER]x
     * damage — the risk that prices the shortcut. No capture:
     * the part still only drops when the enemy is defeated.
     */
    const val STRIP_AP_COST = 2
    const val MAX_STRIP_STACKS = 3
    const val STRIP_STACK_BONUS = 0.12
    const val STRIP_BROKEN_BONUS = 0.15
    const val STRIP_CHANCE_CAP = 0.95
    const val DEFENSELESS_DAMAGE_MULTIPLIER = 1.5

    /**
     * Drop chance of a part worked loose by はぎとる.
     * [baseChance] is
     * the part's unmodified drop chance as a fraction (normal
     * enemy 0.08 = [PartCatalogue.DROP_PERCENT]%, boss worn
     * part: pass a similar base, the guaranteed boss drop is
     * a defeat rule, not a strip rule). A broken part adds
     * [STRIP_BROKEN_BONUS]; each previous failed attempt on
     * the same part adds [STRIP_STACK_BONUS] up to
     * [MAX_STRIP_STACKS] stacks. Capped at [STRIP_CHANCE_CAP]
     * so a strip is never a formality. Examples: fresh normal
     * part 0.08, after 2 failures 0.32, broken part after 1
     * failure 0.08+0.15+0.12 = 0.35, broken boss part with
     * base 0.60 and 3 stacks caps at 0.95.
     */
    fun stripDropChance(
        baseChance: Double,
        partBroken: Boolean,
        stripStacks: Int
    ): Double {
        val stacks = stripStacks.coerceIn(0, MAX_STRIP_STACKS)
        return (baseChance.coerceIn(0.0, 1.0) +
            (if (partBroken) STRIP_BROKEN_BONUS else 0.0) +
            stacks * STRIP_STACK_BONUS)
            .coerceIn(0.0, STRIP_CHANCE_CAP)
    }

    // ---------------------------------------------------------- auto-tactics

    /** いのちだいじに heals when the lowest ally is under this. */
    const val CAREFUL_HEAL_THRESHOLD = 0.45
    /** パーツねらい strips when part durability is at/under this. */
    const val PART_STRIP_DURABILITY_THRESHOLD = 0.25

    /**
     * Picks one ally action under its さくせん. Pure and
     * deterministic; ties break toward the lowest index so
     * auto-battle is reproducible. With no enemies it returns
     * a harmless ATTACK with enemyIndex -1 (engine ends the
     * battle before asking, this is only a guard).
     *
     * - がんがん: strongest affordable offensive skill
     *   (synergies included by power score) at the weakest
     *   enemy; basic attack when nothing is affordable.
     * - いのちだいじに: heal first when the lowest ally is
     *   under [CAREFUL_HEAL_THRESHOLD] and a heal is
     *   affordable; otherwise fight like 弱点ねらい but never
     *   strip (no defenseless risk).
     * - パーツねらい: aim at the enemy whose part is closest
     *   to breaking; strip it when durability is at/under
     *   [PART_STRIP_DURABILITY_THRESHOLD], stripping is legal
     *   and AP covers [STRIP_AP_COST]; otherwise hit the part
     *   with the best affordable skill (weakness first), or a
     *   part-targeted basic attack. No parts: weakest enemy.
     * - 弱点ねらい: affordable offensive skill whose element
     *   is strong against some enemy, highest power score
     *   first; else basic attack on an enemy weak to the
     *   actor's own element, else the weakest enemy.
     */
    fun decideTactics(input: TacticsInput): TacticsDecision {
        if (input.enemies.isEmpty()) return TacticsDecision(
            TacticsActionKind.ATTACK, reasonJa = "敵がいない")
        val offensive = input.skills.filter {
            !it.isHeal && !it.isSupport && it.cost <= input.ap
        }
        fun weakestEnemy(): TacticsEnemyOption =
            input.enemies.minWithOrNull(
                compareBy({ it.hpFraction }, { it.index }))!!
        fun basicAttack(enemy: TacticsEnemyOption,
            partId: String? = null, reason: String) =
            TacticsDecision(TacticsActionKind.ATTACK,
                enemyIndex = enemy.index, targetPartId = partId,
                reasonJa = reason)
        fun useSkill(skill: TacticsSkillOption,
            enemy: TacticsEnemyOption, partId: String? = null,
            reason: String) = TacticsDecision(
            TacticsActionKind.SKILL, skillIndex = skill.index,
            enemyIndex = enemy.index, targetPartId = partId,
            reasonJa = reason)
        fun strongestSkill(): TacticsSkillOption? = offensive
            .maxWithOrNull(compareBy({ it.powerScore },
                { -it.index }))
        fun weaknessPlay(reasonPrefix: String): TacticsDecision {
            val weakSkill = offensive
                .filter { skill -> input.enemies.any {
                    isWeakness(skill.element, it.element) } }
                .maxWithOrNull(compareBy({ it.powerScore },
                    { -it.index }))
            if (weakSkill != null) {
                val target = input.enemies
                    .filter { isWeakness(weakSkill.element,
                        it.element) }
                    .minWithOrNull(compareBy({ it.hpFraction },
                        { it.index }))!!
                return useSkill(weakSkill, target,
                    reason = reasonPrefix + "弱点を突く")
            }
            val weakEnemy = input.enemies
                .filter { isWeakness(input.actorElement,
                    it.element) }
                .minWithOrNull(compareBy({ it.hpFraction },
                    { it.index }))
            if (weakEnemy != null) return basicAttack(weakEnemy,
                reason = reasonPrefix + "通常攻撃で弱点を突く")
            val skill = strongestSkill()
            return if (skill != null) useSkill(skill,
                weakestEnemy(), reason = reasonPrefix + "最強の技")
            else basicAttack(weakestEnemy(),
                reason = reasonPrefix + "通常攻撃")
        }

        return when (input.tactics) {
            Tactics.AGGRESSIVE -> {
                val skill = strongestSkill()
                if (skill != null) useSkill(skill, weakestEnemy(),
                    reason = "がんがん：最強の技")
                else basicAttack(weakestEnemy(),
                    reason = "がんがん：通常攻撃")
            }
            Tactics.CAREFUL -> {
                val heal = input.skills
                    .filter { it.isHeal && it.cost <= input.ap }
                    .maxWithOrNull(compareBy({ it.powerScore },
                        { -it.index }))
                if (input.lowestAllyHpFraction <
                        CAREFUL_HEAL_THRESHOLD && heal != null)
                    TacticsDecision(TacticsActionKind.HEAL,
                        skillIndex = heal.index,
                        reasonJa = "いのちだいじに：回復優先")
                else weaknessPlay("いのちだいじに：")
            }
            Tactics.PART_HUNTER -> {
                val partEnemy = input.enemies
                    .filter { it.wornPartId != null }
                    .minWithOrNull(compareBy(
                        { it.partDurabilityFraction ?: 1.0 },
                        { it.hpFraction }, { it.index }))
                if (partEnemy == null) {
                    val skill = strongestSkill()
                    if (skill != null) useSkill(skill,
                        weakestEnemy(),
                        reason = "パーツねらい：パーツなし、最強の技")
                    else basicAttack(weakestEnemy(),
                        reason = "パーツねらい：パーツなし、通常攻撃")
                } else {
                    val durability =
                        partEnemy.partDurabilityFraction ?: 1.0
                    if (input.canStrip &&
                        input.ap >= STRIP_AP_COST &&
                        durability <=
                            PART_STRIP_DURABILITY_THRESHOLD)
                        TacticsDecision(TacticsActionKind.STRIP,
                            enemyIndex = partEnemy.index,
                            targetPartId = partEnemy.wornPartId,
                            reasonJa = "パーツねらい：壊れかけをはぎとる")
                    else {
                        val weakSkill = offensive
                            .filter { isWeakness(it.element,
                                partEnemy.element) }
                            .maxWithOrNull(compareBy(
                                { it.powerScore }, { -it.index }))
                        val skill = weakSkill ?: strongestSkill()
                        if (skill != null) useSkill(skill,
                            partEnemy,
                            partId = partEnemy.wornPartId,
                            reason = "パーツねらい：パーツを狙う")
                        else basicAttack(partEnemy,
                            partId = partEnemy.wornPartId,
                            reason = "パーツねらい：パーツを通常攻撃")
                    }
                }
            }
            Tactics.WEAKNESS_HUNTER -> weaknessPlay("弱点ねらい：")
        }
    }

    // ---------------------------------------------------------- shiny shift

    /**
     * Shiny （色違い） element shift: a shiny body's element
     * rotates one step 火→水→草→雷→光→闇→火, so its weakness
     * profile differs from the species norm. Non-shiny and
     * unknown elements pass through unchanged. The engine
     * applies this where it builds the actor element; the
     * species catalogue itself is untouched.
     */
    fun shiftedElement(element: String, shiny: Boolean): String {
        if (!shiny) return element
        val i = ELEMENTS.indexOf(element)
        if (i < 0) return element
        return ELEMENTS[(i + 1) % ELEMENTS.size]
    }

    /**
     * Affix-rate bonus for parts dropped by / for a shiny:
     * +20 percentage points as a fraction (0.20), added to the
     * [AffixCatalogue.roll] chance (30/45/60% by rarity) and
     * capped by the caller at 0.95. Non-shiny: 0.0.
     */
    fun affixRateBonus(shiny: Boolean): Double =
        if (shiny) 0.20 else 0.0

    // ---------------------------------------------------------- graft mode

    /**
     * The always-on effect a part grants when grafted
     * passively （受動）, derived from its skill so no new
     * per-part authoring is needed. Magnitudes are deliberately
     * small — passive trades the whole command (and its
     * proficiency growth) for reliability:
     * - DAMAGE skill -> resist its element by 12%
     * - HEAL skill -> regen 2.5% max HP per turn
     * - BUFF skill -> attack +6% always on
     * - DRAIN skill -> basic attacks drain 12% of damage
     * - SLEEP skill -> 40% chance to shrug off sleep/paralysis
     * - POISON skill -> 40% chance to shrug off poison/DoT
     * The part's stat mods (hp/atk/speed) apply in both modes,
     * exactly as today.
     */
    fun passiveEffectFor(part: PartDef): PassiveEffect =
        passiveEffectForSkill(part.skill, part.element)

    fun passiveEffectForSkill(skill: PartSkill,
        element: String): PassiveEffect = when (skill.effect) {
        PartEffect.DAMAGE -> PassiveEffect(
            PassiveEffectKind.ELEMENT_RESIST, element, 0.12,
            element + "属性のダメージを12%軽減")
        PartEffect.HEAL -> PassiveEffect(
            PassiveEffectKind.REGEN, element, 0.025,
            "毎ターン最大HPの2.5%回復")
        PartEffect.BUFF -> PassiveEffect(
            PassiveEffectKind.ATTACK_UP, element, 0.06,
            "攻撃が常に6%アップ")
        PartEffect.DRAIN -> PassiveEffect(
            PassiveEffectKind.LIFESTEAL, element, 0.12,
            "通常攻撃で与えたダメージの12%を吸収")
        PartEffect.SLEEP -> PassiveEffect(
            PassiveEffectKind.STATUS_RESIST, element, 0.40,
            "睡眠・麻痺を40%の確率で無効化")
        PartEffect.POISON -> PassiveEffect(
            PassiveEffectKind.DOT_RESIST, element, 0.40,
            "毒・継続ダメージを40%の確率で無効化")
    }
}
