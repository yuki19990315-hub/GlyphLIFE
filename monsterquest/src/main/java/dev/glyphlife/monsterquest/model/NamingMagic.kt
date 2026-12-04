package dev.glyphlife.monsterquest.model

/**
 * Naming magic (命名魔法), modelled on 『魔法の女子高生』: a
 * nameless magic stone (無銘の魔石) takes the name the player
 * gives it, and the name alone deterministically generates the
 * spell the stone will cast. Generation is a pure function of
 * the name — the same name ALWAYS yields the same spell — built
 * in two layers:
 *
 *  1. Keyword dictionary: substrings of the name pick an
 *     element, a delivery form and extra effects. Only katakana
 *     keywords match, so other scripts simply fall through.
 *  2. Hash variance: the unmatched remainder is hashed (FNV-1a)
 *     to fine-tune power/range, and to choose a fallback element
 *     and form when nothing matched — any string, even gibberish
 *     or a single character, becomes some spell.
 *
 * The dictionary carries a [DICT_VERSION]; every generated spell
 * stores the version it was created with, so a future dictionary
 * edit can never silently rewrite an existing stone (the stored
 * parameters, not the name, are what casting uses).
 */
data class SpellData(
    /** The name the player gave the stone. */
    val name: String,
    /** Dictionary version this spell was generated with. */
    val dictVersion: Int,
    /** One of 火・水・草・雷・光・闇. */
    val element: String,
    /** One of ORB / LANCE / WIDE / RAIN / NOVA. */
    val form: String,
    /** Subset of FREEZE / POISON / HEAL / DRAIN / MEGA / GIGA. */
    val effects: Set<String>,
    /** Base damage (or heal amount) before effectiveness. */
    val power: Int,
    /** Tiles of reach for ORB/LANCE; radius for RAIN/NOVA;
     *  diameter for WIDE. */
    val range: Int
)

/** One named stone instance. The bag holds a kind string
 *  ("STONE_NAMED:<id>"); the spell data lives here, keyed by id,
 *  so several differently-named stones can coexist. */
data class NamedStone(val id: String, val spell: SpellData)

object NamingMagic {
    /** Bump when the dictionary below changes meaning. */
    const val DICT_VERSION = 1

    const val FORM_ORB = "ORB"
    const val FORM_LANCE = "LANCE"
    const val FORM_WIDE = "WIDE"
    const val FORM_RAIN = "RAIN"
    const val FORM_NOVA = "NOVA"

    const val EFFECT_FREEZE = "FREEZE"
    const val EFFECT_POISON = "POISON"
    const val EFFECT_HEAL = "HEAL"
    const val EFFECT_DRAIN = "DRAIN"
    const val EFFECT_MEGA = "MEGA"
    const val EFFECT_GIGA = "GIGA"

    val ELEMENTS = listOf("火", "水", "草", "雷", "光", "闇")
    val FORMS = listOf(FORM_ORB, FORM_LANCE, FORM_WIDE,
        FORM_RAIN, FORM_NOVA)
    val EFFECTS_ALL = setOf(EFFECT_FREEZE, EFFECT_POISON,
        EFFECT_HEAL, EFFECT_DRAIN, EFFECT_MEGA, EFFECT_GIGA)

    /** Element keywords. When several match, the one occurring
     *  earliest in the name wins (ties: list order). */
    private val ELEMENT_WORDS = listOf(
        "ファイア" to "火", "フレイム" to "火", "バーン" to "火",
        "アイス" to "水", "フローズン" to "水", "アクア" to "水",
        "ウェーブ" to "水",
        "リーフ" to "草", "ウィンド" to "草", "ソーン" to "草",
        "サンダー" to "雷", "ボルト" to "雷", "スパーク" to "雷",
        "シャイン" to "光", "ホーリー" to "光", "ライト" to "光",
        "ダーク" to "闇", "シャドウ" to "闇", "カース" to "闇"
    )

    /** Form keywords (same earliest-wins rule). */
    private val FORM_WORDS = listOf(
        "ボール" to FORM_ORB, "ショット" to FORM_ORB,
        "ランス" to FORM_LANCE, "ワイド" to FORM_WIDE,
        "レイン" to FORM_RAIN, "ノヴァ" to FORM_NOVA
    )

    /** Effect keywords: every match applies. */
    private val EFFECT_WORDS = listOf(
        "フリーズ" to EFFECT_FREEZE, "ポイズン" to EFFECT_POISON,
        "ヒール" to EFFECT_HEAL, "ドレイン" to EFFECT_DRAIN
    )

    private const val MEGA_WORD = "メガ"
    private const val GIGA_WORD = "ギガ"

    private fun basePower(form: String): Int = when (form) {
        FORM_NOVA -> 26
        FORM_ORB -> 14
        FORM_LANCE -> 12
        FORM_WIDE -> 12
        else -> 11 // RAIN
    }

    private fun baseRange(form: String, hash: Int): Int = when (form) {
        FORM_ORB -> 4 + ((hash ushr 3) and 1)
        FORM_LANCE -> 5
        FORM_WIDE -> 3
        else -> 2 // RAIN / NOVA radius
    }

    /** FNV-1a over UTF-16 code units: identical on every
     *  platform and Kotlin version, unlike a runtime hash. */
    private fun hash(s: String): Int {
        var h = -375076303 // 0x811C9DC5 (FNV offset basis)
        for (c in s) {
            h = h xor c.code
            h *= 16777619 // FNV prime; Int overflow is the design
        }
        return h
    }

    /**
     * Generates the spell for [rawName]. Pure and deterministic:
     * no randomness, no clock, no dictionary mutation.
     */
    fun generate(rawName: String): SpellData {
        val name = rawName.trim().take(24)
        fun pick(words: List<Pair<String, String>>):
            Pair<String, String>? {
            var best: Pair<String, String>? = null
            var bestIdx = Int.MAX_VALUE
            for (w in words) {
                val i = name.indexOf(w.first)
                if (i >= 0 && i < bestIdx) {
                    bestIdx = i; best = w
                }
            }
            return best
        }
        val elHit = pick(ELEMENT_WORDS)
        val formHit = pick(FORM_WORDS)
        val effects = linkedSetOf<String>()
        for ((w, e) in EFFECT_WORDS) if (w in name) effects += e
        val mega = MEGA_WORD in name
        val giga = GIGA_WORD in name
        if (mega) effects += EFFECT_MEGA
        if (giga) effects += EFFECT_GIGA
        // Layer 2 works on what the dictionary did not consume.
        var rest = name
        if (elHit != null) rest = rest.replace(elHit.first, "")
        if (formHit != null) rest = rest.replace(formHit.first, "")
        for ((w, _) in EFFECT_WORDS) rest = rest.replace(w, "")
        rest = rest.replace(MEGA_WORD, "").replace(GIGA_WORD, "")
            .trim()
        val h = hash(rest)
        // ヒール biases the element toward light when no element
        // keyword decided it.
        val element = elHit?.second
            ?: if (EFFECT_HEAL in effects) "光"
            else ELEMENTS[(h ushr 5) % ELEMENTS.size]
        val form = formHit?.second ?: FORMS[(h ushr 9) % FORMS.size]
        var power = basePower(form) +
            (Math.floorMod(h, 7) - 2) // hash wobble: -2..+4
        if (mega) power = power * 3 / 2
        if (giga) power = power * 9 / 4
        return SpellData(
            name = name,
            dictVersion = DICT_VERSION,
            element = element,
            form = form,
            effects = effects,
            power = power.coerceAtLeast(1),
            range = baseRange(form, h)
        )
    }

    fun formLabel(form: String): String = when (form) {
        FORM_ORB -> "オーブ型"
        FORM_LANCE -> "ランス型"
        FORM_WIDE -> "ワイド型"
        FORM_RAIN -> "レイン型"
        FORM_NOVA -> "ノヴァ型"
        else -> form
    }

    fun effectLabel(effect: String): String = when (effect) {
        EFFECT_FREEZE -> "凍結"
        EFFECT_POISON -> "毒"
        EFFECT_HEAL -> "回復"
        EFFECT_DRAIN -> "吸収"
        EFFECT_MEGA -> "メガ"
        EFFECT_GIGA -> "ギガ"
        else -> effect
    }

    /** One-line summary used in the bag list and the cast log,
     *  e.g. 「火・オーブ型 威力15 ＋毒」. */
    fun describe(spell: SpellData): String {
        val base = spell.element + "・" + formLabel(spell.form) +
            " 威力" + spell.power
        if (spell.effects.isEmpty()) return base
        return base + " ＋" + spell.effects.joinToString("・") {
            effectLabel(it) }
    }
}
