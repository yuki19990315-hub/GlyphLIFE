package dev.glyphlife.monsterquest.model

import java.time.LocalDate
import java.util.Base64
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

/** Individual aptitude rolled at hatch (idea 1). */
data class Aptitude(
    /** BALANCED / POWER / VITALITY / SWIFT. */
    val growthType: String = "BALANCED",
    /** Element this body is especially attuned to. */
    val affinityElement: String = "",
    /** Shiny colour variant. */
    val shiny: Boolean = false
) {
    val growthLabel: String get() = when (growthType) {
        "POWER" -> "ちから型"
        "VITALITY" -> "たいりょく型"
        "SWIFT" -> "すばやさ型"
        else -> "バランス型"
    }
}

/** One entry in a body's history book (idea 5). [place] is a
 *  placeholder label until Phase-2 WiFi source names exist. */
data class BodyHistoryEvent(
    val kind: String,
    val date: String,
    val detail: String,
    val place: String = ""
)

data class OwnMonster(
    val id: String,
    val name: String,
    /** Visual identity: a species name with dotomata art. */
    val baseSpecies: String,
    val level: Int = 1,
    val xp: Int = 0,
    /** Slot -> part id. A present entry is permanent. */
    val slots: Map<BodySlot, String> = emptyMap(),
    val aptitude: Aptitude = Aptitude(),
    /** Part id -> times its skill has been used (idea 4). */
    val proficiency: Map<String, Int> = emptyMap(),
    val history: List<BodyHistoryEvent> = emptyList(),
    /** Phase 2: affix id per grafted slot ("" entries absent). */
    val slotAffixes: Map<BodySlot, String> = emptyMap(),
    /** Phase 2: all six slots filled -> evolved form. */
    val evolved: Boolean = false,
    val evolutionName: String = "",
    /** Phase 4: graft mode per slot ("ACTIVE"/"PASSIVE");
     *  absence means ACTIVE, so old saves load unchanged.
     *  Chosen at graft time and permanent like the graft. */
    val slotModes: Map<BodySlot, String> = emptyMap()
) {
    fun modeAt(slot: BodySlot): GraftMode =
        if (slotModes[slot] == GraftMode.PASSIVE.name)
            GraftMode.PASSIVE else GraftMode.ACTIVE
    val activeParts: List<PartDef>
        get() = BodySlot.entries
            .filter { modeAt(it) == GraftMode.ACTIVE }
            .mapNotNull(::partAt)
    val passiveParts: List<PartDef>
        get() = BodySlot.entries
            .filter { modeAt(it) == GraftMode.PASSIVE }
            .mapNotNull(::partAt)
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
    /** Drop chance after breaking the part (idea 3). */
    const val BROKEN_DROP_PERCENT = 60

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


/** Part synergy (idea 2): specific grafted combinations unlock
 *  a special command. Bosses can trigger these too when their
 *  worn parts happen to match. */
data class SynergyDef(
    val id: String,
    val name: String,
    val partIds: Set<String>,
    val element: String,
    val skill: PartSkill
)

object SynergyCatalogue {
    val all: List<SynergyDef> = listOf(
        SynergyDef("flame_claw_tail", "かえん連爪",
            setOf("tiger_claw", "fox_tail"), "火",
            PartSkill("かえん連爪", PartEffect.DAMAGE,
                SkillScope.ENEMY, 1.95, 4)),
        SynergyDef("night_poison", "夜毒乱舞",
            setOf("bat_wing", "scorpion_tail"), "闇",
            PartSkill("夜毒乱舞", PartEffect.POISON,
                SkillScope.ALL_ENEMIES, 1.15, 2, poisonTurns = 3)),
        SynergyDef("holy_shell", "聖なる甲羅",
            setOf("turtle_shield", "lantern_eye"), "光",
            PartSkill("聖なる甲羅", PartEffect.HEAL,
                SkillScope.ALL_ALLIES, 1.5, 12)),
        SynergyDef("storm_blade", "疾風雷斬",
            setOf("katana_blade", "rabbit_legs"), "雷",
            PartSkill("疾風雷斬", PartEffect.DAMAGE,
                SkillScope.ENEMY, 2.15, 4)),
        SynergyDef("dream_powder", "夢幻の粉",
            setOf("butterfly_wing", "snake_tail"), "草",
            PartSkill("夢幻の粉", PartEffect.SLEEP,
                SkillScope.ALL_ENEMIES, 0.8, 0, sleepTurns = 2)),
        SynergyDef("solar_horn", "陽炎の聖角",
            setOf("unicorn_horn", "flame_mantle"), "光",
            PartSkill("陽炎の聖角", PartEffect.DAMAGE,
                SkillScope.ALL_ENEMIES, 1.55, 6)),
        SynergyDef("deep_whirlpool", "深海渦",
            setOf("octopus_arm", "shark_tail"), "水",
            PartSkill("深海渦", PartEffect.DRAIN,
                SkillScope.ALL_ENEMIES, 1.25, 3, drain = 0.5))
    )

    fun byId(id: String): SynergyDef? =
        all.firstOrNull { it.id == id }

    fun unlocked(partIds: Collection<String>): List<SynergyDef> {
        val owned = partIds.toSet()
        return all.filter { owned.containsAll(it.partIds) }
    }

    fun unlocked(body: OwnMonster): List<SynergyDef> =
        unlocked(body.slots.values)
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

    /** Default personal names for blank base bodies. These are
     *  deliberately not species names: baseSpecies is an
     *  internal stat/art identity, never the body's own name. */
    private val DEFAULT_BODY_NAMES = listOf(
        "モコ", "ポコ", "チビ", "コロ",
        "ピコ", "ムク", "テト", "ルル")

    fun isSpeciesDefaultName(name: String, species: String):
        Boolean {
        val clean = name.trim()
        return clean.isBlank() || clean == species ||
            clean.matches(Regex(
                Regex.escape(species) + "[0-9]+"))
    }

    fun defaultBodyName(usedNames: Collection<String>): String {
        val used = usedNames.map { it.trim() }.toSet()
        DEFAULT_BODY_NAMES.firstOrNull { it !in used }
            ?.let { return it }
        var suffix = 2
        while (true) {
            for (base in DEFAULT_BODY_NAMES) {
                val candidate = base + suffix
                if (candidate !in used) return candidate
            }
            suffix++
        }
    }

    fun today(): String = LocalDate.now().toString()

    /** Rolls individual aptitude. A hall-of-fame parent passes
     *  its growth type down for certain, affinity often, and a
     *  shiny parent raises the shiny chance (idea 7). */
    fun rollAptitude(
        rng: Random, baseElement: String,
        parent: OwnMonster? = null
    ): Aptitude {
        val growth = parent?.aptitude?.growthType ?: when (
            rng.nextInt(100)) {
            in 0..39 -> "BALANCED"
            in 40..64 -> "POWER"
            in 65..86 -> "VITALITY"
            else -> "SWIFT"
        }
        val affinity = when {
            parent != null && rng.nextInt(100) < 50 ->
                parent.aptitude.affinityElement
            rng.nextInt(100) < 50 -> baseElement
            else -> NamingMagic.ELEMENTS[
                rng.nextInt(NamingMagic.ELEMENTS.size)]
        }
        val shinyChance = if (parent?.aptitude?.shiny == true) 12 else 2
        return Aptitude(growth, affinity,
            rng.nextInt(100) < shinyChance)
    }

    fun starter(name: String = "モコ", baseSpecies: String = "スライム"):
        OwnMonster {
        val species = baseSpecies.takeIf { candidate ->
            SpeciesCatalog.all.any { it.name == candidate }
        } ?: "スライム"
        val element = SpeciesCatalog.all.first {
            it.name == species
        }.element
        return OwnMonster(
            id = STARTER_ID,
            name = if (isSpeciesDefaultName(name, species))
                defaultBodyName(emptyList())
            else name.trim().take(16),
            baseSpecies = species,
            aptitude = Aptitude("BALANCED", element, false),
            history = listOf(BodyHistoryEvent(
                "HATCH", today(), "最初の素体として出会った", "町"))
        )
    }

    /** Normalises redesign fields, including old saves that have
     *  no bodies at all. Legacy captures/party data are left in
     *  place but no longer drive the playable loop. */
    fun ensure(state: QuestState): QuestState {
        // Reserve real personal names first so a migrated
        // default never collides with a later custom name.
        val usedNames = (state.hallOfFameBodies +
            state.ownBodies).mapNotNull { body ->
            val species = body.baseSpecies.takeIf { name ->
                SpeciesCatalog.all.any { it.name == name }
            } ?: "スライム"
            body.name.trim().take(16).takeUnless {
                isSpeciesDefaultName(it, species)
            }
        }.toMutableSet()
        fun clean(body: OwnMonster): OwnMonster {
            val species = body.baseSpecies.takeIf { name ->
                SpeciesCatalog.all.any { it.name == name }
            } ?: "スライム"
            val element = SpeciesCatalog.all.first {
                it.name == species
            }.element
            val personalName = if (isSpeciesDefaultName(
                    body.name, species))
                defaultBodyName(usedNames)
            else body.name.trim().take(16)
            usedNames += personalName
            val cleaned = body.copy(
                name = personalName,
                baseSpecies = species,
                level = body.level.coerceIn(1, GrowthRules.LEVEL_CAP),
                xp = body.xp.coerceAtLeast(0),
                slots = body.slots.filter { (slot, partId) ->
                    PartCatalogue.byId(partId)?.slot == slot
                },
                aptitude = body.aptitude.copy(
                    growthType = body.aptitude.growthType.takeIf {
                        it in setOf("BALANCED", "POWER",
                            "VITALITY", "SWIFT")
                    } ?: "BALANCED",
                    affinityElement = body.aptitude.affinityElement
                        .takeIf { it in NamingMagic.ELEMENTS }
                        ?: element),
                proficiency = body.proficiency
                    .filterKeys { PartCatalogue.byId(it) != null }
                    .mapValues { it.value.coerceIn(0, 9999) },
                slotAffixes = body.slotAffixes.filter { (slot, affixId) ->
                    body.slots.containsKey(slot) &&
                        AffixCatalogue.byId(affixId) != null
                },
                slotModes = body.slotModes.filter { (slot, mode) ->
                    body.slots.containsKey(slot) &&
                        mode == GraftMode.PASSIVE.name
                },
                history = body.history.takeLast(100)
            )
            return if (cleaned.evolved) cleaned.copy(
                evolutionName =
                    Phase2Rules.evolutionName(cleaned))
            else cleaned
        }
        val hall = state.hallOfFameBodies
            .filter { it.id.isNotBlank() }
            .distinctBy { it.id }.map(::clean).take(100)
        var bodies = state.ownBodies
            .filter { it.id.isNotBlank() }
            .distinctBy { it.id }.map(::clean)
        if (bodies.isEmpty() && hall.isEmpty()) {
            bodies = listOf(starter(state.companion.name,
                state.companion.species))
        }
        val ids = bodies.map { it.id }.toSet()
        var party = state.ownPartyIds
            .filter { it in ids }.distinct().take(PARTY_MAX)
        if (party.isEmpty() && bodies.isNotEmpty())
            party = listOf(bodies.first().id)
        // Phase 2: held parts are instances (affixes). Phase-1
        // saves only have counts; migrate them to plain
        // instances. Counts stay in sync for older UI code.
        var instances = state.heldPartInstances
            .filter { it.part != null }
            .map { inst ->
                inst.copy(affixId =
                    if (AffixCatalogue.byId(inst.affixId) != null)
                        inst.affixId else "")
            }
            .distinctBy { it.id }
        if (instances.isEmpty() && state.heldParts.isNotEmpty()) {
            instances = state.heldParts.flatMap { (partId, count) ->
                if (PartCatalogue.byId(partId) == null) emptyList()
                else (0 until count.coerceIn(0, 999)).map { i ->
                    PartInstance(
                        id = "part-migrated-" + partId + "-" + i,
                        partId = partId,
                        source = state.heldPartSources[partId] ?: "")
                }
            }
        }
        val held = instances.groupingBy { it.partId }
            .eachCount()
        // Evolution transition for already-complete bodies.
        fun evolve(body: OwnMonster): OwnMonster =
            if (!body.evolved && isComplete(body)) {
                val name = Phase2Rules.evolutionName(body)
                body.copy(
                    evolved = true,
                    evolutionName = name,
                    history = body.history + BodyHistoryEvent(
                        "EVOLUTION", today(),
                        "全スロット完成。「" + name + "」に進化した",
                        "町"))
            } else body
        val evolvedBodies = bodies.map(::evolve)
        val withQuests = HuntQuestRules.ensure(
            state.copy(huntQuests = state.huntQuests
                .filter { it.goal > 0 }.take(HuntQuestRules.BOARD_SIZE)),
            Random(state.questSeq * 7919L + 17L))
        return state.copy(
            ownBodies = evolvedBodies,
            ownPartyIds = party,
            heldParts = held,
            heldPartInstances = instances,
            eggs = state.eggs.coerceIn(0, 999),
            eggStepProgress = state.eggStepProgress
                .coerceIn(0, Phase2Rules.EGG_HATCH_STEPS),
            hallOfFameBodies = hall,
            heldPartSources = state.heldPartSources
                .filterKeys { it in held },
            sourceBattleCounts = state.sourceBattleCounts
                .mapValues { it.value.coerceIn(0, 999999) }
                .filterValues { it > 0 },
            huntQuests = withQuests.huntQuests,
            questSeq = withQuests.questSeq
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
        val hpGrowth = when (body.aptitude.growthType) {
            "VITALITY" -> body.level * 3
            "BALANCED" -> body.level
            else -> 0
        }
        val atkGrowth = when (body.aptitude.growthType) {
            "POWER" -> body.level / 2
            "BALANCED" -> body.level / 3
            else -> 0
        } + if (body.aptitude.affinityElement == def.element) 2 else 0
        val speedGrowth = if (body.aptitude.growthType == "SWIFT")
            1 + body.level / 4 else 0
        val affixes = body.slotAffixes.values
            .mapNotNull(AffixCatalogue::byId)
        val evoHp = if (body.evolved) 25 else 0
        val evoAtk = if (body.evolved) 4 else 0
        val evoSpeed = if (body.evolved) 2 else 0
        return OwnStats(
            maxHp = (70 + body.level * 8 + def.hpMod * 2 + hpGrowth +
                parts.sumOf { it.hpMod } +
                affixes.sumOf { it.hpMod } + evoHp)
                .coerceAtLeast(20),
            attack = (12 + body.level * 2 + def.atkMod + atkGrowth +
                parts.sumOf { it.atkMod } +
                affixes.sumOf { it.atkMod } + evoAtk)
                .coerceAtLeast(1),
            speed = (10 + body.level / 3 + speedGrowth +
                parts.sumOf { it.speedMod } +
                affixes.sumOf { it.speedMod } + evoSpeed)
                .coerceAtLeast(1),
            // Phase 4: shiny bodies shift element one step
            // (bootleg-style), changing their weakness profile.
            element = Phase4BattleRules.shiftedElement(
                def.element, body.aptitude.shiny)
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
            designSeed = "forge-v1",
            rare = body.aptitude.shiny
        )
    }

    /**
     * Permanently grafts one held part. Returns the unchanged
     * state when the part is not held or the slot is already
     * filled; there is intentionally no inverse operation.
     */
    fun graft(
        state: QuestState, bodyId: String, partId: String,
        date: String = today()
    ): QuestState {
        val ready = ensure(state)
        val instance = ready.heldPartInstances
            .firstOrNull { it.partId == partId } ?: return ready
        return graftInstance(ready, bodyId, instance.id, date)
    }

    /** Grafts one specific held instance (its affix comes
     *  with it). Same permanence rule as [graft]. */
    fun graftInstance(
        state: QuestState, bodyId: String, instanceId: String,
        date: String = today(),
        mode: GraftMode = GraftMode.ACTIVE
    ): QuestState {
        val ready = ensure(state)
        val instance = ready.heldPartInstances
            .firstOrNull { it.id == instanceId } ?: return ready
        val part = instance.part ?: return ready
        val body = ready.ownBodies.firstOrNull { it.id == bodyId }
            ?: return ready
        if (body.slots.containsKey(part.slot)) return ready
        val source = instance.source.ifBlank {
            ready.heldPartSources[part.id] ?: "入手元不明"
        }
        val affixLabel = instance.affix?.let {
            "（接辞「" + it.prefix.removeSuffix("の") + "」）"
        } ?: ""
        val graftedBody = body.copy(
            slots = body.slots + (part.slot to part.id),
            slotModes = if (mode == GraftMode.PASSIVE)
                body.slotModes + (part.slot to mode.name)
            else body.slotModes,
            slotAffixes = if (instance.affixId.isBlank())
                body.slotAffixes
            else body.slotAffixes + (part.slot to instance.affixId),
            history = body.history + BodyHistoryEvent(
                "GRAFT", date,
                part.slot.label + "に「" + instance.displayName +
                    "」を" + mode.labelJa + "で継ぎ足した" +
                    affixLabel +
                    "（" + source + "）",
                "町"))
        val finalBody = if (isComplete(graftedBody) &&
            !graftedBody.evolved) {
            val name = Phase2Rules.evolutionName(graftedBody)
            graftedBody.copy(
                evolved = true,
                evolutionName = name,
                history = graftedBody.history + BodyHistoryEvent(
                    "EVOLUTION", date,
                    "全スロット完成。「" + name + "」に進化した",
                    "町"))
        } else graftedBody
        val remaining = ready.heldPartInstances
            .filter { it.id != instance.id }
        return ensure(ready.copy(
            ownBodies = ready.ownBodies.map {
                if (it.id == bodyId) finalBody else it
            },
            heldPartInstances = remaining,
            // Keep counts in sync so ensure() does not
            // "migrate" the grafted part back into existence.
            heldParts = remaining.groupingBy { it.partId }
                .eachCount()
        ))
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
        state: QuestState, rng: Random = Random.Default,
        date: String = today()
    ): QuestState {
        val ready = ensure(state)
        if (ready.eggs <= 0) return ready
        val def = SpeciesCatalog.random(rng)
        val parent = ready.hallOfFameBodies.lastOrNull()
        val aptitude = rollAptitude(rng, def.element, parent)
        val body = OwnMonster(
            id = "own-" + UUID.randomUUID().toString(),
            name = defaultBodyName(
                (ready.ownBodies +
                    ready.hallOfFameBodies).map { it.name }),
            baseSpecies = def.name,
            aptitude = aptitude,
            history = listOf(BodyHistoryEvent(
                "HATCH", date,
                "素体として孵化した" +
                    if (parent != null)
                        "（殿堂入り「" + parent.name +
                            "」の素質を継承）"
                    else "",
                "町"))
        )
        return ready.copy(
            eggs = ready.eggs - 1,
            ownBodies = ready.ownBodies + body,
            ownPartyIds = if (ready.ownPartyIds.size < PARTY_MAX)
                ready.ownPartyIds + body.id else ready.ownPartyIds
        )
    }


    /** Proficiency level from a part-skill use count (idea 4). */
    fun proficiencyLevel(uses: Int): Int = when {
        uses >= 50 -> 5
        uses >= 30 -> 4
        uses >= 15 -> 3
        uses >= 5 -> 2
        else -> 1
    }

    fun proficiencyUses(body: OwnMonster, partId: String): Int =
        body.proficiency[partId] ?: 0

    /** Skill multiplier including proficiency and affinity. */
    fun skillMultiplier(body: OwnMonster, part: PartDef): Double {
        val level = proficiencyLevel(
            proficiencyUses(body, part.id))
        val affinity = if (body.aptitude.affinityElement ==
            part.element) 1.15 else 1.0
        val affixMult = body.slotAffixes[part.slot]
            ?.let(AffixCatalogue::byId)?.skillMultiplier ?: 1.0
        return part.skill.multiplier *
            (1.0 + (level - 1) * 0.05) * affinity * affixMult
    }

    fun recordSkillUse(body: OwnMonster, partId: String): OwnMonster {
        val slot = PartCatalogue.byId(partId)?.slot
        val bonus = slot?.let { body.slotAffixes[it] }
            ?.let(AffixCatalogue::byId)?.proficiencyBonus ?: 0
        return body.copy(proficiency = body.proficiency +
            (partId to (proficiencyUses(body, partId) + 1 + bonus)
                .coerceAtMost(9999)))
    }

    fun isComplete(body: OwnMonster): Boolean =
        BodySlot.entries.all { body.slots.containsKey(it) }

    /**
     * Retires a completed body to the hall of fame (idea 7).
     * The next hatch inherits part of its aptitude. Rejected
     * when the body is incomplete, or when it is the last body
     * and no egg remains to continue with.
     */
    fun retireToHallOfFame(
        state: QuestState, bodyId: String,
        date: String = today()
    ): QuestState {
        val ready = ensure(state)
        val body = ready.ownBodies.firstOrNull { it.id == bodyId }
            ?: return ready
        if (!isComplete(body)) return ready
        if (ready.ownBodies.size <= 1 && ready.eggs <= 0) return ready
        val retired = body.copy(history = body.history +
            BodyHistoryEvent("HALL_OF_FAME", date,
                "全スロット完成。殿堂入りした", "町"))
        val bodies = ready.ownBodies - body
        var party = ready.ownPartyIds - bodyId
        if (party.isEmpty() && bodies.isNotEmpty())
            party = listOf(bodies.first().id)
        return ready.copy(
            ownBodies = bodies,
            ownPartyIds = party,
            hallOfFameBodies = ready.hallOfFameBodies + retired
        )
    }

    /** Phase-2 place-lord hook (idea 6): wins recorded per
     *  source key; a lord can be offered once this is true. */
    fun placeLordReady(state: QuestState, sourceKey: String): Boolean =
        (state.sourceBattleCounts[sourceKey] ?: 0) >= 10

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

/**
 * Build sharing (idea 8): a compact, view-only code carrying a
 * body's base species, aptitude, grafted parts, and name.
 * Format: MQB1.<base64url of pipe-joined fields>. Decoding
 * validates species, parts, and slot compatibility; an invalid
 * code decodes to null. No QR library exists in the project, so
 * the code string itself is the sharing medium in Phase 1.
 */
data class SharedBuild(
    val name: String,
    val baseSpecies: String,
    val aptitude: Aptitude,
    val slots: Map<BodySlot, String>
) {
    val parts: List<PartDef> get() = slots.values.mapNotNull {
        PartCatalogue.byId(it)
    }
    val synergies: List<SynergyDef> get() =
        SynergyCatalogue.unlocked(slots.values.toSet())
}

object BuildShare {
    private const val PREFIX = "MQB1."

    fun encode(body: OwnMonster): String {
        val fields = listOf(
            body.name.replace("|", "／").take(16),
            body.baseSpecies,
            body.aptitude.growthType,
            body.aptitude.affinityElement,
            if (body.aptitude.shiny) "1" else "0"
        ) + BodySlot.entries.map { body.slots[it] ?: "-" }
        val raw = fields.joinToString("|").toByteArray(
            Charsets.UTF_8)
        return PREFIX + Base64.getUrlEncoder().withoutPadding()
            .encodeToString(raw)
    }

    fun decode(code: String): SharedBuild? {
        val trimmed = code.trim()
        if (!trimmed.startsWith(PREFIX)) return null
        val raw = try {
            Base64.getUrlDecoder().decode(
                trimmed.removePrefix(PREFIX))
        } catch (e: IllegalArgumentException) {
            return null
        }
        val fields = String(raw, Charsets.UTF_8).split("|")
        if (fields.size != 5 + BodySlot.entries.size) return null
        val species = fields[1]
        if (SpeciesCatalog.all.none { it.name == species })
            return null
        if (fields[2] !in setOf("BALANCED", "POWER",
                "VITALITY", "SWIFT")) return null
        if (fields[3] !in NamingMagic.ELEMENTS) return null
        val slots = mutableMapOf<BodySlot, String>()
        BodySlot.entries.forEachIndexed { index, slot ->
            val partId = fields[5 + index]
            if (partId != "-") {
                val part = PartCatalogue.byId(partId)
                    ?: return null
                if (part.slot != slot) return null
                slots[slot] = partId
            }
        }
        return SharedBuild(
            name = if (OwnMonsterRules.isSpeciesDefaultName(
                    fields[0], species))
                OwnMonsterRules.defaultBodyName(emptyList())
            else fields[0].trim().take(16),
            baseSpecies = species,
            aptitude = Aptitude(fields[2], fields[3],
                fields[4] == "1"),
            slots = slots
        )
    }
}
