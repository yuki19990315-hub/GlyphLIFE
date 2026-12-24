package dev.glyphlife.monsterquest.model

import kotlin.random.Random

/**
 * Redesign Phase 5: six Hero's Quest-inspired systems, adapted
 * to this game's core (mechanics only; nothing copied).
 *
 * Core conflicts deliberately avoided: no wild recruitment, no
 * free part swapping (grafting stays permanent), no
 * transformation, no losing bodies/grafted parts/warehouse on
 * defeat, no ads/monetization, and EP never limits normal
 * exploration — it only bounds the separate trial-run mode.
 *
 * 1. EP trial run （試練ラン）: separate dungeon mode with a
 *    battle-count budget. Normal exploration is unchanged.
 * 2. Drop preview: symbol enemies show their part-drop
 *    candidates and chance before contact.
 * 3. Charm slot （お守り）: ONE party-wide charm, freely
 *    swappable in town, distinct from the six permanent graft
 *    slots. Party-wide (not per-body) so it reads as a
 *    run-preparation choice rather than a seventh graft slot.
 * 4. Passive skill tree: player-wide permanent bonuses in
 *    three branches （攻撃/防御/探索）.
 * 5. Exploration traits: grafted parts grant traversal perks
 *    (wings pass through symbols, legs/tail dash, lantern/owl
 *    eyes widen sight). Never required, never a soft-lock.
 * 6. Auto result minimal: tactics-auto battles can skip to a
 *    one-tap result summary.
 */

// ---------------------------------------------------------------- charms

data class CharmDef(
    val id: String,
    val name: String,
    val icon: String,
    val description: String,
    /** Shop price; 0 = not sold (drop/trial only). */
    val price: Int,
    val attackPercent: Int = 0,
    val hpPercent: Int = 0,
    val speedBonus: Int = 0,
    val dropBonusPercent: Int = 0,
    val xpPercent: Int = 0,
    val goldPercent: Int = 0,
    val startApBonus: Int = 0,
    val epBonus: Int = 0,
    /** Bodies of this element get [elementAttackPercent]. */
    val element: String = "",
    val elementAttackPercent: Int = 0
)

object CharmCatalogue {
    val all: List<CharmDef> = listOf(
        CharmDef("chikara_magatama", "力の勾玉", "◆",
            "パーティ全員の攻撃+8%", 800, attackPercent = 8),
        CharmDef("mamori_magatama", "守りの勾玉", "◇",
            "パーティ全員の最大HP+10%", 800, hpPercent = 10),
        CharmDef("hayate_hane", "疾風の羽根", "≋",
            "速度+3、バトル開始AP+1", 1200,
            speedBonus = 3, startApBonus = 1),
        CharmDef("shiawase_koban", "幸運の小判", "○",
            "パーツドロップ率+4%", 1500, dropBonusPercent = 4),
        CharmDef("keiken_shiori", "経験の栞", "▤",
            "経験値+20%", 1000, xpPercent = 20),
        CharmDef("ougon_bell", "黄金の鈴", "♪",
            "獲得ゴールド+25%", 1000, goldPercent = 25),
        CharmDef("honoo_orb", "炎の宝珠", "●",
            "火属性の体の攻撃+15%", 1400,
            element = "火", elementAttackPercent = 15),
        CharmDef("mizu_orb", "水の宝珠", "●",
            "水属性の体の攻撃+15%", 1400,
            element = "水", elementAttackPercent = 15),
        CharmDef("hikari_orb", "光の宝珠", "✦",
            "光属性の体の攻撃+15%、開始AP+1", 1800,
            startApBonus = 1,
            element = "光", elementAttackPercent = 15),
        CharmDef("yami_orb", "闇の宝珠", "✦",
            "闇属性の体の攻撃+15%、ドロップ率+2%", 1800,
            dropBonusPercent = 2,
            element = "闇", elementAttackPercent = 15),
        CharmDef("ryu_scale", "竜の鱗", "▲",
            "攻撃+8%、最大HP+8%、ドロップ率+2%", 4000,
            attackPercent = 8, hpPercent = 8,
            dropBonusPercent = 2),
        CharmDef("trial_emblem", "試練の証", "♛",
            "試練ランのEP+3、攻撃+5%（試練報酬のみ）", 0,
            attackPercent = 5, epBonus = 3)
    )

    private val byIdMap = all.associateBy { it.id }
    fun byId(id: String): CharmDef? = byIdMap[id]
}

// ------------------------------------------------------------ skill tree

data class SkillNodeDef(
    val id: String,
    /** ATK / DEF / EXP. */
    val branch: String,
    val tier: Int,
    val name: String,
    val description: String,
    val cost: Int,
    val attackPercent: Int = 0,
    val hpPercent: Int = 0,
    val speedBonus: Int = 0,
    val dropBonusPercent: Int = 0,
    val xpPercent: Int = 0,
    val goldPercent: Int = 0,
    val startApBonus: Int = 0,
    val epBonus: Int = 0,
    val sightBonus: Int = 0,
    val dash: Boolean = false
)

object SkillTreeCatalogue {
    val branches: List<Pair<String, String>> = listOf(
        "ATK" to "攻撃", "DEF" to "防御", "EXP" to "探索")

    /** Four sequential tiers per branch; tier N needs tier N-1
     *  of the same branch. Total cost of everything: 24. */
    val all: List<SkillNodeDef> = listOf(
        SkillNodeDef("atk1", "ATK", 1, "鋭い爪牙",
            "攻撃+4%", 1, attackPercent = 4),
        SkillNodeDef("atk2", "ATK", 2, "先手の呼吸",
            "攻撃+4%、バトル開始AP+1", 2,
            attackPercent = 4, startApBonus = 1),
        SkillNodeDef("atk3", "ATK", 3, "弱点看破",
            "攻撃+6%", 2, attackPercent = 6),
        SkillNodeDef("atk4", "ATK", 4, "試練の覇気",
            "攻撃+8%、試練EP+2", 3,
            attackPercent = 8, epBonus = 2),
        SkillNodeDef("def1", "DEF", 1, "丈夫な体躯",
            "最大HP+6%", 1, hpPercent = 6),
        SkillNodeDef("def2", "DEF", 2, "身のこなし",
            "最大HP+6%、速度+1", 2, hpPercent = 6,
            speedBonus = 1),
        SkillNodeDef("def3", "DEF", 3, "不屈の心",
            "最大HP+8%", 2, hpPercent = 8),
        SkillNodeDef("def4", "DEF", 4, "試練の守り",
            "最大HP+10%、試練EP+2", 3,
            hpPercent = 10, epBonus = 2),
        SkillNodeDef("exp1", "EXP", 1, "目利き",
            "パーツドロップ率+2%", 1, dropBonusPercent = 2),
        SkillNodeDef("exp2", "EXP", 2, "遠見の目",
            "視界+1", 2, sightBonus = 1),
        SkillNodeDef("exp3", "EXP", 3, "商才と学才",
            "経験値+10%、ゴールド+10%", 2,
            xpPercent = 10, goldPercent = 10),
        SkillNodeDef("exp4", "EXP", 4, "疾走の極意",
            "ドロップ率+3%、試練EP+3、移動が速い", 3,
            dropBonusPercent = 3, epBonus = 3, dash = true)
    )

    private val byIdMap = all.associateBy { it.id }
    fun byId(id: String): SkillNodeDef? = byIdMap[id]
    fun branchNodes(branch: String): List<SkillNodeDef> =
        all.filter { it.branch == branch }.sortedBy { it.tier }
    fun prerequisite(node: SkillNodeDef): SkillNodeDef? =
        all.firstOrNull {
            it.branch == node.branch && it.tier == node.tier - 1
        }
}

/** Aggregated permanent bonuses from charm + skill tree. */
data class Phase5Bonuses(
    val attackPercent: Int = 0,
    val hpPercent: Int = 0,
    val speedBonus: Int = 0,
    val dropBonusPercent: Int = 0,
    val xpPercent: Int = 0,
    val goldPercent: Int = 0,
    val startApBonus: Int = 0,
    val epBonus: Int = 0,
    val sightBonus: Int = 0,
    val dash: Boolean = false,
    val element: String = "",
    val elementAttackPercent: Int = 0
)

// ------------------------------------------------------------- drop preview

data class DropPreview(
    val label: String,
    val chancePercent: Int,
    val guaranteed: Boolean,
    val note: String = ""
)

object Phase5Rules {
    const val RESPEC_GOLD = 1000
    const val WING_COOLDOWN_STEPS = 15

    // ------------------------------------------------------ bonuses

    fun equippedCharm(state: QuestState): CharmDef? =
        CharmCatalogue.byId(state.equippedCharm)
            ?.takeIf { it.id in state.ownedCharms }

    fun bonuses(state: QuestState): Phase5Bonuses {
        val charm = equippedCharm(state)
        val nodes = state.skillTreeNodes
            .mapNotNull(SkillTreeCatalogue::byId)
        return Phase5Bonuses(
            attackPercent = (charm?.attackPercent ?: 0) +
                nodes.sumOf { it.attackPercent },
            hpPercent = (charm?.hpPercent ?: 0) +
                nodes.sumOf { it.hpPercent },
            speedBonus = (charm?.speedBonus ?: 0) +
                nodes.sumOf { it.speedBonus },
            dropBonusPercent = (charm?.dropBonusPercent ?: 0) +
                nodes.sumOf { it.dropBonusPercent },
            xpPercent = (charm?.xpPercent ?: 0) +
                nodes.sumOf { it.xpPercent },
            goldPercent = (charm?.goldPercent ?: 0) +
                nodes.sumOf { it.goldPercent },
            startApBonus = (charm?.startApBonus ?: 0) +
                nodes.sumOf { it.startApBonus },
            epBonus = (charm?.epBonus ?: 0) +
                nodes.sumOf { it.epBonus },
            sightBonus = nodes.sumOf { it.sightBonus },
            dash = nodes.any { it.dash },
            element = charm?.element ?: "",
            elementAttackPercent =
                charm?.elementAttackPercent ?: 0
        )
    }

    /** Total part-drop bonus percent: fortune affixes + place
     *  bonus (capped at 20, as before) + charm + skill tree.
     *  Overall cap 30 so the 8% base stays meaningful. */
    fun totalDropBonusPercent(state: QuestState): Int {
        val today = java.time.LocalDate.now().toEpochDay()
        val legacy = (OwnMonsterRules.party(state)
            .flatMap { it.slotAffixes.values }
            .mapNotNull(AffixCatalogue::byId)
            .sumOf { it.dropBonusPercent } +
            EnemySourceRules.info(state, today)
                .dropBonusPercent).coerceAtMost(20)
        return (legacy + bonuses(state).dropBonusPercent)
            .coerceAtMost(30)
    }

    // ------------------------------------------------------ charms

    fun buyCharm(state: QuestState, charmId: String): QuestState {
        val charm = CharmCatalogue.byId(charmId) ?: return state
        if (charm.price <= 0 || charmId in state.ownedCharms ||
            state.tapRun.gold < charm.price) return state
        return state.copy(
            tapRun = state.tapRun.copy(
                gold = state.tapRun.gold - charm.price),
            ownedCharms = state.ownedCharms + charmId,
            equippedCharm = if (state.equippedCharm.isBlank())
                charmId else state.equippedCharm,
            message = "お守り「" + charm.name + "」を買った！")
    }

    /** Freely swappable in town (never mid-dungeon: the UI only
     *  exposes this in town, and the model refuses while a run
     *  is active so a charm is a preparation choice). */
    fun equipCharm(state: QuestState, charmId: String): QuestState {
        if (state.dungeonRun.active) return state
        if (charmId.isNotEmpty() && charmId !in state.ownedCharms)
            return state
        return state.copy(equippedCharm = charmId)
    }

    /** Grants a random unowned charm; returns state + charm
     *  (null when every charm is already owned). */
    fun grantRandomCharm(
        state: QuestState, rng: Random,
        preferTrialEmblem: Boolean = false
    ): Pair<QuestState, CharmDef?> {
        val unowned = CharmCatalogue.all
            .filter { it.id !in state.ownedCharms }
        if (unowned.isEmpty()) return state to null
        val charm = if (preferTrialEmblem)
            unowned.firstOrNull { it.id == "trial_emblem" }
                ?: unowned[rng.nextInt(unowned.size)]
        else unowned[rng.nextInt(unowned.size)]
        return state.copy(
            ownedCharms = state.ownedCharms + charm.id) to charm
    }

    // ------------------------------------------------------ skill tree

    /**
     * Skill points earned, derived from permanent milestones so
     * they can never be double-counted or lost:
     * - hall of fame: 2 per retired body
     * - territories: 1 per claimed cell
     * - achievements: 1 each (12 total)
     * - trial: 1 per tier of the best trial score (max 5)
     * - boss kills: 1 per 5, capped at 4
     */
    fun earnedSkillPoints(state: QuestState): Int {
        val bossKills = SpeciesCatalog.BOSSES.values.sumOf {
            state.dexKills[it.name] ?: 0
        }
        return state.hallOfFameBodies.size * 2 +
            state.territories.size +
            state.achievements.size +
            trialTier(state.trialBestScore) +
            (bossKills / 5).coerceAtMost(4)
    }

    fun spentSkillPoints(state: QuestState): Int =
        state.skillTreeNodes
            .mapNotNull(SkillTreeCatalogue::byId)
            .sumOf { it.cost }

    fun availableSkillPoints(state: QuestState): Int =
        (earnedSkillPoints(state) - spentSkillPoints(state))
            .coerceAtLeast(0)

    fun canUnlock(state: QuestState, nodeId: String): Boolean {
        val node = SkillTreeCatalogue.byId(nodeId) ?: return false
        if (nodeId in state.skillTreeNodes) return false
        val pre = SkillTreeCatalogue.prerequisite(node)
        if (pre != null && pre.id !in state.skillTreeNodes)
            return false
        return availableSkillPoints(state) >= node.cost
    }

    fun unlockNode(state: QuestState, nodeId: String): QuestState {
        if (!canUnlock(state, nodeId)) return state
        val node = SkillTreeCatalogue.byId(nodeId) ?: return state
        return state.copy(
            skillTreeNodes = state.skillTreeNodes + nodeId,
            message = "スキル「" + node.name + "」を習得した！")
    }

    /** Full respec for gold; points are refunded because earned
     *  points are derived from milestones, not consumed. */
    fun respec(state: QuestState): QuestState {
        if (state.skillTreeNodes.isEmpty() ||
            state.tapRun.gold < RESPEC_GOLD) return state
        return state.copy(
            tapRun = state.tapRun.copy(
                gold = state.tapRun.gold - RESPEC_GOLD),
            skillTreeNodes = emptySet(),
            message = "スキルを振り直した")
    }

    // ------------------------------------------------------ trial run

    /** EP budget: 20 base, +1 per boss-depth milestone reached
     *  (maxDepth/5, cap +10), + charm/tree EP bonuses. */
    fun trialEpMax(state: QuestState): Int =
        20 + (state.maxDepth / 5).coerceAtMost(10) +
            bonuses(state).epBonus

    /** EP cost of one battle in a trial run. */
    fun trialEpCost(boss: Boolean, lord: Boolean,
        symbolKind: String): Int = when {
        boss && !lord -> 3
        lord || symbolKind == "FOE" -> 2
        else -> 1
    }

    fun trialScore(deepest: Int, defeats: Int,
        bossDefeats: Int): Int =
        deepest * 10 + defeats * 3 + bossDefeats * 15

    /** Reward tier 0..5 from a trial score. */
    fun trialTier(score: Int): Int = when {
        score >= 400 -> 5
        score >= 250 -> 4
        score >= 150 -> 3
        score >= 80 -> 2
        score >= 30 -> 1
        else -> 0
    }

    data class TrialReward(
        val tier: Int,
        val score: Int,
        val gold: Int,
        val eggs: Int,
        val part: PartDef?,
        val charm: CharmDef?,
        val summary: String
    )

    /**
     * Ends a trial run: back to town, everything collected on
     * the run (parts, gold, items, eggs) is kept — the dive
     * stakes never apply in a trial — and tier rewards are
     * paid. [reason] is shown to the player （終了/敗北/帰還）.
     * No-op when no trial is active.
     */
    fun finishTrial(state: QuestState, reason: String,
        rng: Random = Random.Default): QuestState {
        val run = state.dungeonRun
        if (!run.trialActive) return state
        val score = trialScore(run.trialDeepest,
            run.trialDefeats, run.trialBossDefeats)
        val tier = trialTier(score)
        var next = state
        val gold = tier * 200 + score * 2
        val eggs = when {
            tier >= 5 -> 2
            tier >= 3 -> 1
            else -> 0
        }
        var partNote = ""
        if (tier >= 2) {
            val pool = PartCatalogue.all.filter {
                it.rarity >= if (tier >= 5) 3 else 2
            }.ifEmpty { PartCatalogue.all }
            val part = pool[rng.nextInt(pool.size)]
            val instance = PartInstance(
                id = "part-" + java.util.UUID.randomUUID(),
                partId = part.id,
                affixId = AffixCatalogue.roll(part.rarity, rng,
                    bonusPercent = 100).ifBlank {
                    AffixCatalogue.all[
                        rng.nextInt(AffixCatalogue.all.size)].id
                },
                source = "試練ラン報酬（ティア" + tier + "）")
            val held = next.heldParts.toMutableMap()
            held[part.id] = (held[part.id] ?: 0) + 1
            next = next.copy(
                heldParts = held,
                heldPartInstances =
                    next.heldPartInstances + instance,
                heldPartSources = next.heldPartSources +
                    (part.id to instance.source))
            partNote = " パーツ「" + instance.displayName + "」"
        }
        var charmNote = ""
        if (tier >= 4 && rng.nextInt(100) < 60) {
            val (granted, charm) = grantRandomCharm(
                next, rng, preferTrialEmblem = true)
            next = granted
            if (charm != null)
                charmNote = " お守り「" + charm.name + "」"
        }
        val summary = "試練ラン" + reason + "！ スコア" + score +
            "（最深B" + run.trialDeepest + "F・撃破" +
            run.trialDefeats + "）ティア" + tier + " 報酬 +" +
            gold + "G" +
            (if (eggs > 0) " 卵x" + eggs else "") +
            partNote + charmNote +
            " 集めたものは全部持ち帰った"
        next = next.copy(
            tapRun = next.tapRun.copy(
                gold = (next.tapRun.gold + gold)
                    .coerceAtMost(999999)),
            eggs = (next.eggs + eggs).coerceAtMost(999),
            trialBestScore = maxOf(next.trialBestScore, score),
            trialBestDepth = maxOf(next.trialBestDepth,
                run.trialDeepest),
            trialRuns = next.trialRuns + 1,
            message = summary,
            dungeonRun = run.copy(
                active = false, battle = null,
                trialActive = false, trialEp = 0,
                diveGold = 0, diveItems = emptyList(),
                lastBattleResult = summary,
                battleResultSeq = run.battleResultSeq + 1,
                message = summary,
                log = (run.log + summary).takeLast(4))
        )
        return next
    }

    // ------------------------------------------------------ drop preview

    /**
     * What a symbol enemy can drop, shown before contact.
     * Boss worn parts are rolled at battle start, so a boss
     * preview honestly says "one of the worn parts, guaranteed"
     * without naming it; lord/FOE/carrier guarantees are named
     * where the donor table allows.
     */
    fun dropPreview(state: QuestState,
        symbol: EnemySymbol): List<DropPreview> {
        val bonus = totalDropBonusPercent(state)
        val donor = PartCatalogue.dropsFor(symbol.foe.species)
        return when (symbol.kind) {
            "BOSS" -> listOf(DropPreview(
                "着けているパーツから1つ", 100, true,
                "ボス確定ドロップ"))
            "FOE" -> if (donor.isNotEmpty())
                donor.map {
                    DropPreview(it.name, 100, true,
                        "接辞付き確定")
                }
            else listOf(DropPreview(
                "レア度2以上のパーツ", 100, true,
                "接辞付き確定"))
            "CARRIER" -> if (donor.isNotEmpty())
                donor.map {
                    DropPreview(it.name, 100, true, "確定")
                }
            else listOf(DropPreview(
                "ランダムなパーツ", 100, true, "確定"))
            else -> donor.map {
                DropPreview(it.name,
                    (PartCatalogue.DROP_PERCENT + bonus)
                        .coerceAtMost(95), false)
            }
        }
    }

    fun dropPreviewText(state: QuestState,
        symbol: EnemySymbol): String {
        val preview = dropPreview(state, symbol)
        if (preview.isEmpty()) return "パーツドロップなし"
        return preview.joinToString("・") {
            it.label + " " + it.chancePercent + "%" +
                if (it.note.isNotEmpty())
                    "（" + it.note + "）" else ""
        }
    }

    /** Short badge shown on the symbol itself, e.g. "◇8%" or
     *  "◇100%". Empty when the species drops no part. */
    fun dropBadge(state: QuestState, symbol: EnemySymbol): String {
        val preview = dropPreview(state, symbol)
        if (preview.isEmpty()) return ""
        val best = preview.maxOf { it.chancePercent }
        return "◇" + best + "%"
    }

    // ------------------------------------------------------ exploration traits

    val WING_PARTS = setOf("bat_wing", "butterfly_wing")
    val DASH_PARTS = setOf("rabbit_legs", "spider_legs",
        "fox_tail", "shark_tail")
    val SIGHT_PARTS = setOf("lantern_eye", "owl_eyes")

    fun partyPartIds(state: QuestState): Set<String> =
        OwnMonsterRules.party(state)
            .flatMap { it.slots.values }.toSet()

    fun hasWingTrait(state: QuestState): Boolean =
        partyPartIds(state).any { it in WING_PARTS }

    fun hasDashTrait(state: QuestState): Boolean =
        partyPartIds(state).any { it in DASH_PARTS } ||
            bonuses(state).dash

    /** Sight bonus from lantern/owl parts (cap +2) plus the
     *  exploration tree. Stored on the run at dive start. */
    fun sightBonus(state: QuestState): Int =
        (partyPartIds(state).count { it in SIGHT_PARTS }
            .coerceAtMost(2) + bonuses(state).sightBonus)
            .coerceAtMost(3)

    fun traitLabels(state: QuestState): List<String> {
        val out = mutableListOf<String>()
        if (hasWingTrait(state))
            out += "翼: 敵シンボルをすり抜けられる" +
                "（クールダウン距離" + WING_COOLDOWN_STEPS + "マス分）"
        if (hasDashTrait(state))
            out += "脚・尻尾: 移動が速い"
        val sight = sightBonus(state)
        if (sight > 0)
            out += "ランタン・フクロウの目: 視界+" + sight
        return out
    }
}
