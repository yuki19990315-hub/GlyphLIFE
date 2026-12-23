package dev.glyphlife.monsterquest.model

import java.security.MessageDigest
import java.util.UUID
import kotlin.random.Random

/**
 * Redesign Phase 2: mechanics borrowed (as ideas only, never
 * code or assets) from other games the user named:
 *  - location-based encounters (WiFi hash decides the local
 *    enemy family; enemies stay coherent species),
 *  - Diablo-style affixes on dropped parts,
 *  - Monster-Hunter-style part synthesis and hunt quests,
 *  - Pokemon-style eggs that hatch by walking,
 *  - Digimon-style evolution when all six slots are filled,
 *  - the place lord (adopted idea 6) appearing for real.
 *
 * Privacy: raw SSID/BSSID/location are hashed on-device by the
 * UI layer and only the hash + first-seen day are persisted.
 * Nothing here transmits anything anywhere.
 */

// ------------------------------------------------------------- affixes

/** One held part instance. Phase 1 held parts as counts by
 *  part id; Phase 2 instances carry an optional affix and a
 *  source label. Counts are kept in sync for older UI/save. */
data class PartInstance(
    val id: String,
    val partId: String,
    /** Affix id from [AffixCatalogue], "" for none. */
    val affixId: String = "",
    val source: String = ""
) {
    val part: PartDef? get() = PartCatalogue.byId(partId)
    val affix: AffixDef? get() = AffixCatalogue.byId(affixId)
    val displayName: String
        get() = (affix?.prefix ?: "") + (part?.name ?: partId)
}

data class AffixDef(
    val id: String,
    /** Name prefix, e.g. 「剛力の」. */
    val prefix: String,
    val desc: String,
    val hpMod: Int = 0,
    val atkMod: Int = 0,
    val speedMod: Int = 0,
    val skillMultiplier: Double = 1.0,
    /** Element whose damage is reduced when grafted. */
    val resistElement: String = "",
    /** Extra proficiency uses per skill use. */
    val proficiencyBonus: Int = 0,
    /** Extra part-drop percentage points while in the party. */
    val dropBonusPercent: Int = 0
)

object AffixCatalogue {
    val all: List<AffixDef> = listOf(
        AffixDef("power", "剛力の", "攻撃+3", atkMod = 3),
        AffixDef("sturdy", "頑強の", "HP+15", hpMod = 15),
        AffixDef("swift", "疾風の", "素早さ+2", speedMod = 2),
        AffixDef("technique", "技巧の", "スキル威力+15%",
            skillMultiplier = 1.15),
        AffixDef("learning", "学びの", "熟練度の伸び2倍",
            proficiencyBonus = 1),
        AffixDef("fortune", "幸運の", "パーツドロップ率+3%",
            dropBonusPercent = 3)
    ) + NamingMagic.ELEMENTS.map { element ->
        AffixDef(
            id = "resist_" + element,
            prefix = element + "耐性の",
            desc = element + "属性ダメージ-20%",
            resistElement = element
        )
    }

    private val byIdMap = all.associateBy { it.id }
    fun byId(id: String): AffixDef? = byIdMap[id]

    /** Drop-time affix roll. Rarer parts roll affixes more. */
    fun roll(rarity: Int, rng: Random,
        bonusPercent: Int = 0): String {
        val chance = (when (rarity) {
            3 -> 60
            2 -> 45
            else -> 30
        } + bonusPercent).coerceAtMost(95)
        if (rng.nextInt(100) >= chance) return ""
        return all[rng.nextInt(all.size)].id
    }
}

// ------------------------------------------------------------- enemy source

/** What the current place does to enemy generation. */
data class EnemySourceInfo(
    /** "WIFI" / "LOCATION" / "RANDOM". */
    val kind: String,
    /** True when generation is place-determined. */
    val deterministic: Boolean,
    /** Dominant element of the local family ("" when random). */
    val familyElement: String = "",
    /** Species forming the local family (empty when random). */
    val familySpecies: List<String> = emptyList(),
    /** Enemy stat scaling, percent. */
    val strengthPercent: Int = 100,
    /** Extra part-drop percentage points at this place. */
    val dropBonusPercent: Int = 0,
    /** UI label; never contains a raw SSID/BSSID/location. */
    val label: String = "ランダム"
)

object EnemySourceRules {
    /** Same source this many days -> random generation. */
    const val STALE_DAYS = 7L
    const val LORD_WINS = 10

    /** SHA-256 of a raw identity, truncated. The raw value is
     *  never stored; only this hash reaches QuestState. */
    fun hashIdentity(raw: String): String {
        if (raw.isBlank()) return ""
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
            .take(24)
    }

    /** Deterministic family for a source hash. */
    fun familyFor(hash: String): EnemySourceInfo {
        if (hash.isBlank()) return randomInfo()
        val rng = Random(hash.fold(1125899906842597L) { acc, c ->
            acc * 31 + c.code
        })
        val element = NamingMagic.ELEMENTS[
            rng.nextInt(NamingMagic.ELEMENTS.size)]
        val sameElement = SpeciesCatalog.all
            .filter { it.element == element }.shuffled(rng)
        val others = SpeciesCatalog.all
            .filter { it.element != element }.shuffled(rng)
        val family = (sameElement.take(3) + others.take(1))
            .map { it.name }
        return EnemySourceInfo(
            kind = "WIFI",
            deterministic = true,
            familyElement = element,
            familySpecies = family,
            strengthPercent = 90 + rng.nextInt(31),
            dropBonusPercent = rng.nextInt(0, 11),
            label = element + "の系統"
        )
    }

    fun randomInfo(): EnemySourceInfo = EnemySourceInfo(
        kind = "RANDOM", deterministic = false, label = "ランダム")

    /**
     * Records an observation from the UI layer. [observedHash]
     * is already hashed; blank means unavailable/denied, which
     * switches generation to random until a source is seen.
     * A new source resets the first-seen day; the same source
     * keeps its original day so the one-week rule can fire.
     */
    fun observe(
        state: QuestState, observedHash: String,
        observedKind: String, todayEpochDay: Long
    ): QuestState {
        if (observedHash.isBlank()) {
            return if (state.enemySourceRandom) state
            else state.copy(enemySourceRandom = true)
        }
        if (observedHash == state.enemySourceHash) {
            return if (state.enemySourceRandom &&
                todayEpochDay - state.enemySourceSinceDay < STALE_DAYS
            ) state.copy(enemySourceRandom = false)
            else state
        }
        return state.copy(
            enemySourceHash = observedHash,
            enemySourceKind = observedKind.ifBlank { "WIFI" },
            enemySourceSinceDay = todayEpochDay,
            enemySourceRandom = false
        )
    }

    /** Current generation mode. The one-week rule: the same
     *  source continuously for >= [STALE_DAYS] days switches
     *  to random until the source changes. */
    fun info(state: QuestState, todayEpochDay: Long): EnemySourceInfo {
        if (state.enemySourceHash.isBlank() ||
            state.enemySourceRandom) return randomInfo()
        if (todayEpochDay - state.enemySourceSinceDay >= STALE_DAYS)
            return randomInfo()
        return familyFor(state.enemySourceHash)
            .copy(kind = state.enemySourceKind.ifBlank { "WIFI" })
    }

    /** Counter key for victories / the place lord. Falls back
     *  to the dungeon area when generation is random. */
    fun sourceKey(state: QuestState, todayEpochDay: Long): String =
        if (info(state, todayEpochDay).deterministic)
            "src:" + state.enemySourceHash
        else "area:" + state.dungeonRun.area

    fun lordReady(state: QuestState, todayEpochDay: Long): Boolean =
        (state.sourceBattleCounts[sourceKey(state, todayEpochDay)]
            ?: 0) >= LORD_WINS

    fun lordProgress(state: QuestState, todayEpochDay: Long): Int =
        (state.sourceBattleCounts[sourceKey(state, todayEpochDay)]
            ?: 0).coerceAtMost(LORD_WINS)

    /** Picks an encounter species: mostly the local family
     *  when deterministic, otherwise the area pool. Enemies
     *  are always coherent catalogue species. */
    fun pickSpecies(
        state: QuestState, area: String, rng: Random,
        todayEpochDay: Long
    ): SpeciesDef {
        val info = info(state, todayEpochDay)
        if (info.deterministic && info.familySpecies.isNotEmpty() &&
            rng.nextInt(100) < 70) {
            val name = info.familySpecies[
                rng.nextInt(info.familySpecies.size)]
            SpeciesCatalog.all.firstOrNull { it.name == name }
                ?.let { return it }
        }
        return SpeciesCatalog.random(rng, area)
    }
}

// ------------------------------------------------------------- hunt quests

/** One hunt-board request. kind: SPECIES / BOSS / BREAK. */
data class HuntQuest(
    val id: String,
    val kind: String,
    /** Species name for SPECIES quests, else "". */
    val target: String = "",
    val goal: Int,
    val progress: Int = 0,
    /** GOLD / EGG / PART / CHARM (Phase 5). */
    val rewardKind: String,
    val rewardAmount: Int = 0,
    val rewardPartId: String = ""
) {
    val complete: Boolean get() = progress >= goal
    val title: String get() = when (kind) {
        "SPECIES" -> target + "を" + goal + "体倒す"
        "BOSS" -> "ボスを" + goal + "体倒す"
        "BREAK" -> "部位破壊を" + goal + "回する"
        else -> "依頼"
    }
    val rewardLabel: String get() = when (rewardKind) {
        "CHARM" -> "お守り（ランダム）"
        "EGG" -> "素体の卵 x" + rewardAmount
        "PART" -> "パーツ「" +
            (PartCatalogue.byId(rewardPartId)?.name ?: "?") + "」"
        else -> rewardAmount.toString() + "G"
    }
}

object HuntQuestRules {
    const val BOARD_SIZE = 3

    fun generate(seq: Int, rng: Random): HuntQuest {
        val kind = when (rng.nextInt(3)) {
            0 -> "SPECIES"
            1 -> "BOSS"
            else -> "BREAK"
        }
        val goal = when (kind) {
            "SPECIES" -> 3 + rng.nextInt(4)
            "BOSS" -> 1 + rng.nextInt(2)
            else -> 2 + rng.nextInt(3)
        }
        val rewardRoll = rng.nextInt(100)
        return HuntQuest(
            id = "quest-" + seq,
            kind = kind,
            target = if (kind == "SPECIES")
                SpeciesCatalog.all[rng.nextInt(
                    SpeciesCatalog.all.size)].name else "",
            goal = goal,
            rewardKind = when {
                rewardRoll < 45 -> "GOLD"
                rewardRoll < 65 -> "EGG"
                rewardRoll < 90 -> "PART"
                else -> "CHARM"
            },
            rewardAmount = when {
                rewardRoll < 45 -> 150 + goal * 60
                else -> 1
            },
            rewardPartId = if (rewardRoll in 65 until 90)
                PartCatalogue.all[rng.nextInt(
                    PartCatalogue.all.size)].id else ""
        )
    }

    /** Fills the board to [BOARD_SIZE]; never rerolls
     *  existing requests, so progress is stable. */
    fun ensure(state: QuestState, rng: Random): QuestState {
        if (state.huntQuests.size >= BOARD_SIZE) return state
        var seq = state.questSeq
        val quests = state.huntQuests.toMutableList()
        while (quests.size < BOARD_SIZE) {
            quests += generate(seq, rng)
            seq++
        }
        return state.copy(huntQuests = quests, questSeq = seq)
    }

    /** Advances progress from one battle victory. */
    fun recordVictory(
        state: QuestState, speciesKilled: List<String>,
        bossKills: Int, partBreaks: Int
    ): QuestState {
        if (state.huntQuests.isEmpty()) return state
        return state.copy(huntQuests = state.huntQuests.map { q ->
            val gained = when (q.kind) {
                "SPECIES" -> speciesKilled.count { it == q.target }
                "BOSS" -> bossKills
                "BREAK" -> partBreaks
                else -> 0
            }
            if (gained <= 0) q
            else q.copy(progress =
                (q.progress + gained).coerceAtMost(q.goal))
        })
    }

    /** Claims a completed quest, pays the reward, and puts a
     *  fresh request on the board. No-op when incomplete. */
    fun claim(
        state: QuestState, questId: String, rng: Random
    ): QuestState {
        val ready = OwnMonsterRules.ensure(state)
        val quest = ready.huntQuests.firstOrNull { it.id == questId }
            ?: return ready
        if (!quest.complete) return ready
        var next = ready.copy(
            huntQuests = ready.huntQuests - quest)
        next = when (quest.rewardKind) {
            "CHARM" -> Phase5Rules.grantRandomCharm(
                next, rng).first
            "EGG" -> next.copy(eggs =
                (next.eggs + quest.rewardAmount).coerceAtMost(999))
            "PART" -> {
                val part = PartCatalogue.byId(quest.rewardPartId)
                if (part == null) next else next.copy(
                    heldPartInstances = next.heldPartInstances +
                        PartInstance(
                            id = "part-" + UUID.randomUUID(),
                            partId = part.id,
                            affixId = AffixCatalogue.roll(
                                part.rarity, rng),
                            source = "狩猟依頼の報酬"))
            }
            else -> next.copy(tapRun = next.tapRun.copy(
                gold = (next.tapRun.gold + quest.rewardAmount)
                    .coerceAtMost(999999)))
        }
        return OwnMonsterRules.ensure(ensure(next, rng))
    }
}

// ------------------------------------------------------------- synthesis / evolution

object Phase2Rules {
    /** Dungeon steps to walk one egg to hatching. */
    const val EGG_HATCH_STEPS = 200

    /**
     * Monster-Hunter-style synthesis: two held part instances
     * become one new part. The result slot is one of the
     * inputs' slots; rarity can rise by one; an input affix
     * can be inherited, otherwise a fresh affix may roll.
     * Returns the new state and the created instance (null
     * when the inputs are invalid and nothing was consumed).
     */
    fun synthesize(
        state: QuestState, instanceIdA: String,
        instanceIdB: String, rng: Random
    ): Pair<QuestState, PartInstance?> {
        val ready = OwnMonsterRules.ensure(state)
        if (instanceIdA == instanceIdB) return ready to null
        val a = ready.heldPartInstances
            .firstOrNull { it.id == instanceIdA } ?: return ready to null
        val b = ready.heldPartInstances
            .firstOrNull { it.id == instanceIdB } ?: return ready to null
        val partA = a.part ?: return ready to null
        val partB = b.part ?: return ready to null
        val slot = if (rng.nextBoolean()) partA.slot else partB.slot
        val baseRarity = maxOf(partA.rarity, partB.rarity)
        val targetRarity = if (rng.nextInt(100) < 25)
            minOf(3, baseRarity + 1) else baseRarity
        val candidates = PartCatalogue.forSlot(slot)
            .filter { it.rarity == targetRarity }
            .ifEmpty {
                PartCatalogue.forSlot(slot)
                    .sortedBy { kotlin.math.abs(it.rarity - targetRarity) }
                    .take(1)
            }
        val resultPart = candidates[rng.nextInt(candidates.size)]
        val inherited = listOf(a.affixId, b.affixId)
            .filter { it.isNotBlank() }
        val affixId = when {
            inherited.isNotEmpty() && rng.nextInt(100) < 50 ->
                inherited[rng.nextInt(inherited.size)]
            else -> AffixCatalogue.roll(resultPart.rarity, rng)
        }
        val created = PartInstance(
            id = "part-" + UUID.randomUUID(),
            partId = resultPart.id,
            affixId = affixId,
            source = "パーツ合成")
        val next = ready.copy(
            heldPartInstances = ready.heldPartInstances
                .filter { it.id != a.id && it.id != b.id } + created)
        return OwnMonsterRules.ensure(next) to created
    }

    /** Evolution title from the dominant grafted element. */
    fun evolutionName(body: OwnMonster): String {
        val dominant = body.graftedParts
            .groupingBy { it.element }.eachCount()
            .maxByOrNull { it.value }?.key
            ?: OwnMonsterRules.stats(body).element
        val title = when (dominant) {
            "火" -> "炎帝"
            "水" -> "海皇"
            "草" -> "森羅"
            "雷" -> "雷帝"
            "光" -> "聖王"
            "闇" -> "魔王"
            else -> "覇王"
        }
        return title + body.name
    }
}
