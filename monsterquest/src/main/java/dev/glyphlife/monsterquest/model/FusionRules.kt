package dev.glyphlife.monsterquest.model

import java.util.UUID
import dev.glyphlife.monsterquest.pixel.MonsterDesign
import dev.glyphlife.monsterquest.pixel.GlyphProjector

/**
 * Offline monster synthesis. Two captured monster instances are consumed and
 * one hybrid instance is created; GlyphLIFE's canonical companion is untouched.
 * No network or AI is required.
 */
object FusionRules {
    fun resultName(first: WildMonster, second: WildMonster): String =
        "融合・${first.species.take(5)}×${second.species.take(5)}"

    /** A named unique-species recipe for a body-plan pair (order-free). */
    data class Recipe(
        val species: String, val bonusHp: Int, val bonusAttack: Int
    )

    private val recipes: Map<Set<String>, Recipe> = mapOf(
        setOf("DRAGON", "AVIAN") to Recipe("幻種・天嵐竜", 16, 4),
        setOf("AQUATIC", "SPIRIT") to Recipe("幻種・渦潮霊", 14, 3),
        setOf("GOLEM", "MECHA") to Recipe("幻種・鋼鉄巨兵", 20, 2),
        setOf("INSECTOID", "BEAST") to Recipe("幻種・牙殻獣", 10, 5),
        setOf("SERPENT", "DRAGON") to Recipe("幻種・淵双竜", 15, 4),
        setOf("AVIAN", "SPIRIT") to Recipe("幻種・暁光翼", 12, 3)
    )

    /** The unique-species recipe this pair matches, if any. */
    fun recipeFor(first: WildMonster, second: WildMonster): Recipe? {
        val pair = setOf(
            MonsterDesign.bodyType(first).name,
            MonsterDesign.bodyType(second).name
        )
        if (pair.size < 2) return null
        return recipes[pair]
    }

    fun resultElement(first: WildMonster, second: WildMonster): String {
        val pair = setOf(first.element, second.element)
        return when {
            first.element == second.element -> first.element
            pair == setOf("火", "水") -> "無"
            pair == setOf("光", "闇") -> "無"
            pair.contains("光") -> "光"
            pair.contains("雷") -> "雷"
            pair.contains("火") -> "火"
            pair.contains("草") -> "草"
            pair.contains("水") -> "水"
            else -> first.element
        }
    }

    /**
     * Pure preview: same visual identity, stats, stage and Glyph output as
     * the actual fusion. It does not consume either parent or randomize art.
     */
    fun preview(a: WildMonster, b: WildMonster): WildMonster {
        require(a.id != b.id) { "異なる2匹を選んでください" }
        require(!a.isBoss && !b.isBoss) { "ボスは合成素材にできません" }
        val visualId = UUID.nameUUIDFromBytes(
            ("monsterquest-fusion-v2|" + a.id + "|" + b.id).toByteArray(Charsets.UTF_8)
        ).toString()
        val recipe = recipeFor(a, b)
        val fusion = WildMonster(
            id = visualId,
            species = recipe?.species ?: resultName(a, b),
            element = resultElement(a, b),
            maxHp = (maxOf(a.maxHp, b.maxHp) + 12 +
                (recipe?.bonusHp ?: 0)).coerceIn(1, 180),
            attack = (maxOf(a.attack, b.attack) + 3 +
                (recipe?.bonusAttack ?: 0)).coerceIn(1, 40),
            description = if (recipe != null)
                "固有種レシピで誕生した幻種。${a.species}と${b.species}の合体。"
            else "${a.species}と${b.species}が合体して生まれた新種。",
            isBoss = false,
            bodyType = MonsterDesign.bodyType(a).name,
            stage = maxOf(a.stage, b.stage).coerceIn(1, 3),
            lineage = listOf(a.species, b.species).joinToString(" × "),
            originKind = MonsterOrigin.FUSION,
            originConditions = MonsterOrigin.fusion(a, b),
            motifPrimary = a.motifPrimary.ifBlank { a.species },
            motifSecondary = b.motifPrimary.ifBlank { b.species },
            designSeed = "fusion-" + visualId,
            armorParts = dev.glyphlife.monsterquest.pixel.MonsterArmor.inherit(
                a.armorParts, b.armorParts),
            customArmorParts = dev.glyphlife.monsterquest.pixel.CustomArmorLayers.inherit(
                a.customArmorParts, b.customArmorParts),
            customArmorOffsets = dev.glyphlife.monsterquest.pixel.CustomArmorLayers.inheritOffsets(
                a.customArmorOffsets, b.customArmorOffsets)
        )
        return fusion.copy(pixels = GlyphProjector.projectFor(fusion, MonsterDesign.sprite(fusion)))
    }

    fun fuse(state: QuestState, firstId: String, secondId: String): QuestState {
        require(!RelicRules.isBattle(state)) { "戦闘中には合成できません" }
        require(firstId != secondId) { "異なる2匹を選んでください" }
        val a = state.captures.firstOrNull { it.id == firstId }
            ?: throw IllegalArgumentException("素材Aが見つかりません")
        val b = state.captures.firstOrNull { it.id == secondId }
            ?: throw IllegalArgumentException("素材Bが見つかりません")
        val preview = preview(a, b)
        // Inheritance (v6.0): raising parents before fusing now matters.
        // The child keeps the higher parent's level, inherits one parent's
        // extra skill when it does not duplicate the child's innate skill,
        // and inherits the single rarest talent slot either parent rolled.
        // TalentRules.awaken preserves both when they are valid for the
        // child, and rolls normally otherwise.
        val childInnate = SkillRules.forMonster(preview).id
        val inheritedSkill = listOf(a.extraSkillId, b.extraSkillId)
            .firstOrNull { it in TalentRules.skillPool && it != childInnate }
            ?: ""
        val inheritedSlot = (a.statSlots + b.statSlots)
            .maxWithOrNull(compareBy<StatSlot> { it.rarity }
                .thenBy { it.value })
        val fused = TalentRules.awaken(preview.copy(
            id = UUID.randomUUID().toString(),
            level = maxOf(a.level, b.level).coerceIn(1, 80),
            extraSkillId = inheritedSkill,
            statSlots = listOfNotNull(inheritedSlot)))
        val remaining = state.captures.filterNot { it.id == firstId || it.id == secondId }
        val catalog = if (state.catalog.any {
            it.species == fused.species && it.element == fused.element
        }) state.catalog else (state.catalog + fused).takeLast(150)
        return state.copy(
            captures = remaining + fused,
            catalog = catalog,
            // Relics stay in inventory, but consumed parents lose ownership.
            relicEquipment = state.relicEquipment.filterKeys {
                it != firstId && it != secondId
            },
            message = "${a.species}と${b.species}を合成！ ${fused.species}が誕生した"
        )
    }
}
