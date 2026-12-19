package dev.glyphlife.monsterquest.model

import java.util.UUID
import kotlin.random.Random

/**
 * Phase-1 redesign core: the player's own original monsters.
 *
 * A base body has six fixed slots. Grafting is deliberately a
 * one-way operation: this file exposes no ungraft/replace API,
 * and [OwnMonsterRules.graft] rejects a filled slot. Ordinary
 * enemies remain coherent species from [SpeciesCatalog]; random
 * worn parts are a boss-only exception handled by battle setup.
 */
enum class BodySlot(val label: String, val icon: String) {
    HEAD("頭", "頭"),
    RIGHT_ARM("右腕", "右"),
    LEFT_ARM("左腕", "左"),
    BACK("背中", "背"),
    LEGS("脚", "脚"),
    TAIL("尻尾", "尾")
}

data class OwnMonster(
    val id: String,
    val name: String,
    /** Visual identity: a species name with dotomata art. */
    val baseSpecies: String,
    val level: Int = 1,
    val xp: Int = 0,
    /** Slot -> part id. A present entry is permanent. */
    val slots: Map<BodySlot, String> = emptyMap()
) {
    fun partAt(slot: BodySlot): PartDef? =
        slots[slot]?.let(PartCatalogue::byId)

    val graftedParts: List<PartDef>
        get() = BodySlot.entries.mapNotNull(::partAt)
}

enum class PartEffect { DAMAGE, DRAIN, SLEEP, HEAL, BUFF, POISON }
enum class SkillScope { ENEMY, ALL_ENEMIES, ALLY, ALL_ALLIES, SELF }

data class PartSkill(
    val name: String,
    val effect: PartEffect,
    val scope: SkillScope = SkillScope.ENEMY,
    /** Damage/heal multiplier against the actor's attack. */
    val multiplier: Double = 1.0,
    /** Flat power added after the multiplier. */
    val power: Int = 0,
    /** Fraction of damage returned as HP for DRAIN skills. */
    val drain: Double = 0.0,
    val sleepTurns: Int = 0,
    val poisonTurns: Int = 0
)

data class PartDef(
    val id: String,
    val slot: BodySlot,
    val name: String,
    val element: String,
    val skill: PartSkill,
    val hpMod: Int = 0,
    val atkMod: Int = 0,
    val speedMod: Int = 0,
    /** 1 common, 2 rare, 3 epic. Boss rolls weight rarer parts up. */
    val rarity: Int = 1,
    /** Coherent enemy species this part is harvested from. */
    val donorSpecies: String
) {
    val rarityLabel: String get() = when (rarity) {
        3 -> "★3"
        2 -> "★2"
        else -> "★1"
    }
}

object PartCatalogue {
    const val DROP_PERCENT = 8

    private fun dmg(
        name: String, mult: Double, power: Int = 0,
        scope: SkillScope = SkillScope.ENEMY
    ) = PartSkill(name, PartEffect.DAMAGE, scope, mult, power)

    val all: List<PartDef> = listOf(
        // ---- head (4)
        PartDef("unicorn_horn", BodySlot.HEAD, "ユニコーンの角", "光",
            dmg("せいなるつき", 1.7, 4), atkMod = 3, rarity = 3,
            donorSpecies = "ユニコーン"),
        PartDef("owl_eyes", BodySlot.HEAD, "フクロウの目", "闇",
            PartSkill("よるのまなざし", PartEffect.SLEEP,
                multiplier = 0.8, sleepTurns = 2),
            speedMod = 2, rarity = 2, donorSpecies = "フクロウ"),
        PartDef("pumpkin_crown", BodySlot.HEAD, "カボチャの冠", "火",
            dmg("ランタンフレア", 1.35, 3, SkillScope.ALL_ENEMIES),
            hpMod = 8, donorSpecies = "カボチャ"),
        PartDef("lantern_eye", BodySlot.HEAD, "ランタンの瞳", "火",
            dmg("ともしびビーム", 1.25, 2), atkMod = 1,
            donorSpecies = "ランタン"),

        // ---- right arm (4)
        PartDef("tiger_claw", BodySlot.RIGHT_ARM, "トラの爪", "火",
            dmg("かえんづめ", 1.55, 2), atkMod = 3,
            donorSpecies = "トラ"),
        PartDef("katana_blade", BodySlot.RIGHT_ARM, "カタナの刃腕", "雷",
            dmg("らいめいざん", 1.8, 3), atkMod = 4, speedMod = 2,
            rarity = 3, donorSpecies = "カタナ"),
        PartDef("octopus_arm", BodySlot.RIGHT_ARM, "タコの触腕", "水",
            PartSkill("すいつく触手", PartEffect.DRAIN,
                multiplier = 1.25, drain = 0.6),
            hpMod = 5, rarity = 2, donorSpecies = "タコ"),
        PartDef("hammer_fist", BodySlot.RIGHT_ARM, "ハンマーの拳", "雷",
            dmg("グランドハンマー", 1.45, 5), atkMod = 2,
            speedMod = -1, donorSpecies = "ハンマー"),

        // ---- left arm (4)
        PartDef("turtle_shield", BodySlot.LEFT_ARM, "カメの甲盾", "水",
            PartSkill("まもりの甲羅", PartEffect.BUFF,
                SkillScope.SELF, power = 3),
            hpMod = 14, speedMod = -1, donorSpecies = "カメ"),
        PartDef("holy_shield", BodySlot.LEFT_ARM, "たての聖盾", "光",
            PartSkill("ひかりの加護", PartEffect.HEAL,
                SkillScope.ALL_ALLIES, multiplier = 1.1, power = 8),
            hpMod = 12, rarity = 3, donorSpecies = "たて"),
        PartDef("cactus_arm", BodySlot.LEFT_ARM, "サボテンの腕", "草",
            PartSkill("どくのトゲ", PartEffect.POISON,
                multiplier = 1.1, poisonTurns = 3),
            hpMod = 7, donorSpecies = "サボテン"),
        PartDef("robot_arm", BodySlot.LEFT_ARM, "ロボットの腕", "雷",
            dmg("プラズマパンチ", 1.4, 3), atkMod = 2, hpMod = 4,
            rarity = 2, donorSpecies = "ロボット"),

        // ---- back (4)
        PartDef("bat_wing", BodySlot.BACK, "コウモリの翼", "闇",
            PartSkill("きゅうけつバイト", PartEffect.DRAIN,
                multiplier = 1.2, drain = 0.8),
            speedMod = 3, donorSpecies = "コウモリ"),
        PartDef("butterfly_wing", BodySlot.BACK, "チョウの羽", "草",
            PartSkill("ねむりごなの羽", PartEffect.SLEEP,
                SkillScope.ALL_ENEMIES, multiplier = 0.65,
                sleepTurns = 1),
            speedMod = 2, rarity = 2, donorSpecies = "チョウ"),
        PartDef("flame_mantle", BodySlot.BACK, "炎のマント", "火",
            dmg("フレイムバースト", 1.3, 4, SkillScope.ALL_ENEMIES),
            atkMod = 2, rarity = 3, donorSpecies = "チューリップ"),
        PartDef("golem_core", BodySlot.BACK, "岩の動力炉", "雷",
            PartSkill("ちからをためる", PartEffect.BUFF,
                SkillScope.SELF, power = 5),
            hpMod = 10, atkMod = 1, speedMod = -1, rarity = 2,
            donorSpecies = "ハンマー"),

        // ---- legs (4)
        PartDef("rabbit_legs", BodySlot.LEGS, "ウサギの脚", "草",
            dmg("とびげり", 1.3, 1), speedMod = 4,
            donorSpecies = "ウサギ"),
        PartDef("frog_legs", BodySlot.LEGS, "カエルの脚", "水",
            PartSkill("いやしの跳躍", PartEffect.HEAL,
                SkillScope.ALLY, multiplier = 1.3, power = 6),
            speedMod = 2, donorSpecies = "カエル"),
        PartDef("elephant_legs", BodySlot.LEGS, "ゾウの脚", "草",
            dmg("ふみつけ", 1.5, 4), hpMod = 12, speedMod = -2,
            rarity = 2, donorSpecies = "ゾウ"),
        PartDef("spider_legs", BodySlot.LEGS, "クモの脚", "闇",
            PartSkill("どく糸ステップ", PartEffect.POISON,
                multiplier = 1.0, poisonTurns = 2),
            speedMod = 3, rarity = 2, donorSpecies = "クモ"),

        // ---- tail (4)
        PartDef("snake_tail", BodySlot.TAIL, "ヘビの尻尾", "草",
            PartSkill("しめつける尾", PartEffect.SLEEP,
                multiplier = 1.15, sleepTurns = 1),
            atkMod = 1, donorSpecies = "ヘビ"),
        PartDef("scorpion_tail", BodySlot.TAIL, "サソリの尾針", "火",
            PartSkill("もうどくの針", PartEffect.POISON,
                multiplier = 1.35, poisonTurns = 3),
            atkMod = 3, rarity = 2, donorSpecies = "サソリ"),
        PartDef("fox_tail", BodySlot.TAIL, "キツネの尾", "火",
            dmg("きつねび", 1.45, 2), atkMod = 2, speedMod = 1,
            donorSpecies = "キツネ"),
        PartDef("shark_tail", BodySlot.TAIL, "サメの尾びれ", "水",
            dmg("テイルスラッシュ", 1.65, 3), atkMod = 3,
            speedMod = 2, rarity = 3, donorSpecies = "サメ")
    )

    private val byIdMap = all.associateBy { it.id }

    fun byId(id: String): PartDef? = byIdMap[id]
    fun forSlot(slot: BodySlot): List<PartDef> =
        all.filter { it.slot == slot }

    /** Exact donor table. Species without an authored part simply
     *  do not drop one; they are never assembled from parts. */
    fun dropsFor(species: String): List<PartDef> =
        all.filter { it.donorSpecies == species }

    /** One low-probability drop roll for a defeated enemy. */
    fun rollDrop(
        species: String, rng: Random,
        percent: Int = DROP_PERCENT
    ): PartDef? {
        val table = dropsFor(species)
        if (table.isEmpty() || rng.nextInt(100) >= percent) return null
        return table[rng.nextInt(table.size)]
    }

    /**
     * Boss-only worn parts: 2–4 distinct body slots, weighted
     * toward rare parts. This is the sole random-part assembly in
     * the redesign, and it applies only to a boss's large form.
     */
    fun rollBossParts(rng: Random): List<PartDef> {
        val count = rng.nextInt(2, 5)
        return BodySlot.entries.shuffled(rng).take(count).map { slot ->
            val options = forSlot(slot)
            val weights = options.map {
                when (it.rarity) { 3 -> 6; 2 -> 3; else -> 1 }
            }
            var roll = rng.nextInt(weights.sum())
            var picked = options.last()
            for ((part, weight) in options.zip(weights)) {
                if (roll < weight) { picked = part; break }
                roll -= weight
            }
            picked
        }
    }
}

data class OwnStats(
    val maxHp: Int,
    val attack: Int,
    val speed: Int,
    val element: String
)

object OwnMonsterRules {
    const val STARTER_ID = "own-starter"
    const val PARTY_MAX = 3
    const val EGG_PRICE = 300

    fun starter(name: String = "モコ", baseSpecies: String = "スライム"):
        OwnMonster = OwnMonster(
            id = STARTER_ID,
            name = name.ifBlank { "モコ" }.take(16),
            baseSpecies = baseSpecies.takeIf { species ->
                SpeciesCatalog.all.any { it.name == species }
            } ?: "スライム"
        )

    /** Normalises redesign fields, including old saves that have
     *  no bodies at all. Legacy captures/party data are left in
     *  place but no longer drive the playable loop. */
    fun ensure(state: QuestState): QuestState {
        val bodies = state.ownBodies
            .filter { it.id.isNotBlank() }
            .distinctBy { it.id }
            .map { body ->
                val species = body.baseSpecies.takeIf { name ->
                    SpeciesCatalog.all.any { it.name == name }
                } ?: "スライム"
                body.copy(
                    name = body.name.ifBlank { species }.take(16),
                    baseSpecies = species,
                    level = body.level.coerceIn(1, GrowthRules.LEVEL_CAP),
                    xp = body.xp.coerceAtLeast(0),
                    slots = body.slots.filter { (slot, partId) ->
                        PartCatalogue.byId(partId)?.slot == slot
                    }
                )
            }
            .ifEmpty {
                listOf(starter(state.companion.name,
                    state.companion.species))
            }
        val ids = bodies.map { it.id }.toSet()
        var party = state.ownPartyIds
            .filter { it in ids }.distinct().take(PARTY_MAX)
        if (party.isEmpty()) party = listOf(bodies.first().id)
        val held = state.heldParts
            .filterKeys { PartCatalogue.byId(it) != null }
            .mapValues { it.value.coerceIn(0, 999) }
            .filterValues { it > 0 }
        return state.copy(
            ownBodies = bodies,
            ownPartyIds = party,
            heldParts = held,
            eggs = state.eggs.coerceIn(0, 999)
        )
    }

    fun party(state: QuestState): List<OwnMonster> {
        val ready = ensure(state)
        val byId = ready.ownBodies.associateBy { it.id }
        return ready.ownPartyIds.mapNotNull(byId::get)
    }

    fun stats(body: OwnMonster): OwnStats {
        val def = SpeciesCatalog.all.firstOrNull {
            it.name == body.baseSpecies
        } ?: SpeciesCatalog.all.first { it.name == "スライム" }
        val parts = body.graftedParts
        return OwnStats(
            maxHp = (70 + body.level * 8 + def.hpMod * 2 +
                parts.sumOf { it.hpMod }).coerceAtLeast(20),
            attack = (12 + body.level * 2 + def.atkMod +
                parts.sumOf { it.atkMod }).coerceAtLeast(1),
            speed = (10 + body.level / 3 +
                parts.sumOf { it.speedMod }).coerceAtLeast(1),
            element = def.element
        )
    }

    /** Rendering/combat identity for an own monster. */
    fun wildFor(body: OwnMonster): WildMonster {
        val def = SpeciesCatalog.all.firstOrNull {
            it.name == body.baseSpecies
        }
        val stats = stats(body)
        return WildMonster(
            id = body.id,
            species = body.baseSpecies,
            element = stats.element,
            maxHp = stats.maxHp,
            attack = stats.attack,
            bodyType = def?.body?.name ?: "",
            level = body.level,
            designSeed = "forge-v1"
        )
    }

    /**
     * Permanently grafts one held part. Returns the unchanged
     * state when the part is not held or the slot is already
     * filled; there is intentionally no inverse operation.
     */
    fun graft(state: QuestState, bodyId: String, partId: String):
        QuestState {
        val ready = ensure(state)
        val part = PartCatalogue.byId(partId) ?: return ready
        if ((ready.heldParts[partId] ?: 0) <= 0) return ready
        val body = ready.ownBodies.firstOrNull { it.id == bodyId }
            ?: return ready
        if (body.slots.containsKey(part.slot)) return ready
        val left = (ready.heldParts[partId] ?: 0) - 1
        return ready.copy(
            ownBodies = ready.ownBodies.map {
                if (it.id == bodyId)
                    it.copy(slots = it.slots + (part.slot to partId))
                else it
            },
            heldParts = if (left > 0)
                ready.heldParts + (partId to left)
            else ready.heldParts - partId
        )
    }

    fun rename(state: QuestState, bodyId: String, name: String):
        QuestState {
        val clean = name.trim().take(16)
        if (clean.isEmpty()) return ensure(state)
        val ready = ensure(state)
        return ready.copy(ownBodies = ready.ownBodies.map {
            if (it.id == bodyId) it.copy(name = clean) else it
        })
    }

    fun toggleParty(state: QuestState, bodyId: String): QuestState {
        val ready = ensure(state)
        if (ready.ownBodies.none { it.id == bodyId }) return ready
        return when {
            bodyId in ready.ownPartyIds -> {
                if (ready.ownPartyIds.size <= 1) ready
                else ready.copy(
                    ownPartyIds = ready.ownPartyIds - bodyId)
            }
            ready.ownPartyIds.size < PARTY_MAX -> ready.copy(
                ownPartyIds = ready.ownPartyIds + bodyId)
            else -> ready
        }
    }

    fun buyEgg(state: QuestState): QuestState {
        val ready = ensure(state)
        if (ready.tapRun.gold < EGG_PRICE) return ready
        return ready.copy(
            eggs = (ready.eggs + 1).coerceAtMost(999),
            tapRun = ready.tapRun.copy(
                gold = ready.tapRun.gold - EGG_PRICE)
        )
    }

    /** Hatches one egg into a new, empty base body. */
    fun hatchEgg(
        state: QuestState, rng: Random = Random.Default
    ): QuestState {
        val ready = ensure(state)
        if (ready.eggs <= 0) return ready
        val def = SpeciesCatalog.random(rng)
        val sameSpecies = ready.ownBodies.count {
            it.baseSpecies == def.name
        }
        val body = OwnMonster(
            id = "own-" + UUID.randomUUID().toString(),
            name = if (sameSpecies == 0) def.name
                else def.name + (sameSpecies + 1),
            baseSpecies = def.name
        )
        return ready.copy(
            eggs = ready.eggs - 1,
            ownBodies = ready.ownBodies + body,
            ownPartyIds = if (ready.ownPartyIds.size < PARTY_MAX)
                ready.ownPartyIds + body.id else ready.ownPartyIds
        )
    }

    /** Adds XP and returns the grown body plus levels gained. */
    fun awardXp(body: OwnMonster, amount: Int): Pair<OwnMonster, Int> {
        var level = body.level.coerceIn(1, GrowthRules.LEVEL_CAP)
        var xp = body.xp.coerceAtLeast(0) + amount.coerceAtLeast(0)
        while (level < GrowthRules.LEVEL_CAP &&
            xp >= GrowthRules.xpNeeded(level)) {
            xp -= GrowthRules.xpNeeded(level)
            level++
        }
        if (level >= GrowthRules.LEVEL_CAP) xp = 0
        return body.copy(level = level, xp = xp) to
            (level - body.level).coerceAtLeast(0)
    }
}
