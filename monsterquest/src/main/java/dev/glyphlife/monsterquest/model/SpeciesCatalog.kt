package dev.glyphlife.monsterquest.model

import dev.glyphlife.monsterquest.pixel.MonsterBodyType

/** Field species catalogue: 50 species modelled on real animals,
 * weapons/tools and plants. Art resolves through the curated family
 * system by body plan (and name keywords for slime/bat/archer), so
 * every species renders with its family silhouette, element palette
 * and personalised variation. hpMod / atkMod flavour each species
 * on top of the depth scaling in DungeonRules. */
data class SpeciesDef(
    val name: String,
    val element: String,
    val body: MonsterBodyType,
    val hpMod: Int = 0,
    val atkMod: Int = 0
)

object SpeciesCatalog {
    val all: List<SpeciesDef> = listOf(
        // ---- real animals (20)
        SpeciesDef("ネコ", "草", MonsterBodyType.BEAST, 0, 1),
        SpeciesDef("イヌ", "雷", MonsterBodyType.BEAST, 2, 0),
        SpeciesDef("ウサギ", "草", MonsterBodyType.BEAST, -3, 1),
        SpeciesDef("クマ", "草", MonsterBodyType.BEAST, 9, 0),
        SpeciesDef("トラ", "火", MonsterBodyType.BEAST, 3, 3),
        SpeciesDef("オオカミ", "闇", MonsterBodyType.BEAST, 2, 2),
        SpeciesDef("キツネ", "火", MonsterBodyType.BEAST, 0, 2),
        SpeciesDef("ゾウ", "草", MonsterBodyType.BEAST, 13, -2),
        SpeciesDef("パンダ", "草", MonsterBodyType.BEAST, 5, 0),
        SpeciesDef("コアラ", "草", MonsterBodyType.BEAST, 3, -1),
        SpeciesDef("ペンギン", "水", MonsterBodyType.AVIAN, 2, 0),
        SpeciesDef("アザラシ", "水", MonsterBodyType.SPIRIT, 4, -1),
        SpeciesDef("カメ", "水", MonsterBodyType.GOLEM, 11, -2),
        SpeciesDef("タコ", "水", MonsterBodyType.SPIRIT, 2, 2),
        SpeciesDef("サメ", "水", MonsterBodyType.SPIRIT, 4, 4),
        SpeciesDef("フクロウ", "闇", MonsterBodyType.AVIAN, 0, 2),
        SpeciesDef("カラス", "闇", MonsterBodyType.AVIAN, 0, 3),
        SpeciesDef("ワシ", "雷", MonsterBodyType.AVIAN, 3, 3),
        SpeciesDef("ヘビ", "草", MonsterBodyType.SERPENT, 0, 3),
        SpeciesDef("カエル", "水", MonsterBodyType.SPIRIT, -2, 1),
        // ---- insects & small creatures (6)
        SpeciesDef("チョウ", "草", MonsterBodyType.INSECTOID, -4, 1),
        SpeciesDef("ハチ", "雷", MonsterBodyType.INSECTOID, -3, 4),
        SpeciesDef("カブトムシ", "草", MonsterBodyType.INSECTOID, 6, 1),
        SpeciesDef("クモ", "闇", MonsterBodyType.INSECTOID, 0, 3),
        SpeciesDef("サソリ", "火", MonsterBodyType.INSECTOID, 2, 4),
        SpeciesDef("コウモリ", "闇", MonsterBodyType.AVIAN, -2, 2),
        // ---- weapons & tools, given life (12)
        SpeciesDef("つるぎ", "光", MonsterBodyType.BIPED, 0, 4),
        SpeciesDef("カタナ", "雷", MonsterBodyType.BIPED, -2, 5),
        SpeciesDef("ダガー", "闇", MonsterBodyType.BIPED, -3, 4),
        SpeciesDef("やり", "雷", MonsterBodyType.BIPED, 0, 3),
        SpeciesDef("おの", "火", MonsterBodyType.GOLEM, 4, 3),
        SpeciesDef("ハンマー", "雷", MonsterBodyType.GOLEM, 5, 2),
        SpeciesDef("たて", "光", MonsterBodyType.GOLEM, 12, -3),
        SpeciesDef("ゆみ", "草", MonsterBodyType.BIPED, -2, 4),
        SpeciesDef("ブーメラン", "雷", MonsterBodyType.MECHA, -2, 3),
        SpeciesDef("まほうのホウキ", "闇", MonsterBodyType.SPIRIT, -2, 2),
        SpeciesDef("ランタン", "火", MonsterBodyType.SPIRIT, 0, 1),
        SpeciesDef("まどうしょ", "闇", MonsterBodyType.SPIRIT, 2, 3),
        // ---- plants (8)
        SpeciesDef("サボテン", "草", MonsterBodyType.GOLEM, 6, 1),
        SpeciesDef("ヒマワリ", "光", MonsterBodyType.BIPED, 0, 1),
        SpeciesDef("チューリップ", "火", MonsterBodyType.BIPED, -2, 1),
        SpeciesDef("キノコ", "草", MonsterBodyType.BIPED, 2, 0),
        SpeciesDef("バラ", "草", MonsterBodyType.BIPED, -1, 3),
        SpeciesDef("タケノコ", "草", MonsterBodyType.BIPED, 3, 0),
        SpeciesDef("カボチャ", "火", MonsterBodyType.GOLEM, 7, 0),
        SpeciesDef("モモ", "光", MonsterBodyType.BIPED, 0, 0),
        // ---- fantasy & others (4)
        SpeciesDef("スライム", "水", MonsterBodyType.SPIRIT, 2, -1),
        SpeciesDef("ゆうれい", "闇", MonsterBodyType.SPIRIT, -2, 2),
        SpeciesDef("ロボット", "雷", MonsterBodyType.MECHA, 6, 2),
        SpeciesDef("ユニコーン", "光", MonsterBodyType.BEAST, 3, 3)
    )

    fun random(rng: kotlin.random.Random): SpeciesDef =
        all[rng.nextInt(all.size)]

    /** Dedicated boss per area, guarding every 5th floor. Bosses
     *  are not part of the catalogue pools and cannot be recruited. */
    val BOSSES: Map<String, SpeciesDef> = mapOf(
        "cave" to SpeciesDef("ゴーレムキング", "光",
            MonsterBodyType.GOLEM, 60, 6),
        "forest" to SpeciesDef("マンドラキング", "草",
            MonsterBodyType.GOLEM, 55, 7),
        "ocean" to SpeciesDef("クラーケン", "水",
            MonsterBodyType.SPIRIT, 58, 8),
        "volcano" to SpeciesDef("マグマキング", "火",
            MonsterBodyType.GOLEM, 62, 7))

    fun bossFor(area: String): SpeciesDef =
        BOSSES[area] ?: BOSSES.getValue("cave")

    /** The one true final boss, waiting on every 30th floor in
     *  place of the area boss. Stats are set explicitly in
     *  DungeonRules (HP 650 / ATK 44); the hpMod/atkMod here are
     *  unused flavour. Never in any pool, never recruitable. */
    val FINAL_BOSS = SpeciesDef("深淵の王", "闇",
        MonsterBodyType.GOLEM, 0, 0)

    /** Species living in the forest area: plants, insects and
     *  woodland animals. */
    private val FOREST_NAMES = setOf(
        "サボテン", "ヒマワリ", "チューリップ", "キノコ", "バラ",
        "タケノコ", "カボチャ", "モモ",
        "チョウ", "ハチ", "カブトムシ", "クモ", "サソリ", "コウモリ",
        "ネコ", "イヌ", "ウサギ", "クマ", "トラ", "オオカミ",
        "キツネ", "パンダ", "コアラ", "ヘビ", "フクロウ", "カラス",
        "ワシ", "カエル")

    /** Species living in the ocean area: water creatures. */
    private val OCEAN_NAMES = setOf(
        "ペンギン", "アザラシ", "カメ", "タコ", "サメ", "カエル",
        "スライム")

    /** Species living in the volcano area: every fire species,
     *  plus rock-bodied golems, the desert cactus, the cave bat
     *  and the serpent. Unlike the first three areas the volcano
     *  pool overlaps its neighbours — heat draws a mixed fauna. */
    private val VOLCANO_NAMES = setOf(
        "トラ", "キツネ", "サソリ", "おの", "ランタン",
        "チューリップ", "カボチャ",
        "ハンマー", "たて", "サボテン", "コウモリ", "ヘビ")

    /** Species living only in the cave area: the living weapons
     *  and tools, plus the ruins' strange residents. */
    private val CAVE_NAMES = setOf(
        "つるぎ", "カタナ", "ダガー", "やり", "おの", "ハンマー",
        "たて", "ゆみ", "ブーメラン", "まほうのホウキ", "ランタン",
        "まどうしょ",
        "ゆうれい", "ロボット", "ユニコーン", "ゾウ")

    /** The species pool for an exploration area. The cave,
     *  forest and ocean pools are exclusive (only the frog lives
     *  in both forest and ocean), so completing the catalogue
     *  means visiting every area; the volcano pool overlaps. */
    fun pool(area: String): List<SpeciesDef> = when (area) {
        "forest" -> all.filter { it.name in FOREST_NAMES }
        "ocean" -> all.filter { it.name in OCEAN_NAMES }
        "volcano" -> all.filter { it.name in VOLCANO_NAMES }
        else -> all.filter { it.name in CAVE_NAMES }
    }

    fun random(rng: kotlin.random.Random, area: String): SpeciesDef {
        val p = pool(area)
        return p[rng.nextInt(p.size)]
    }
}
