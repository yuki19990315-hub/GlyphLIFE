package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class NamingMagicTest {

    // ------------------------------------------------ generation

    @Test
    fun representativeNamesAreDeterministic() {
        val names = listOf(
            "ファイアボール", "ワイドメガフリーズ", "ヒール",
            "ズキューン", "ア", "", "あいうえお", "12345")
        for (name in names) {
            assertEquals("name=$name",
                NamingMagic.generate(name), NamingMagic.generate(name))
        }
    }

    @Test
    fun fireballIsFireOrb() {
        val s = NamingMagic.generate("ファイアボール")
        assertEquals("火", s.element)
        assertEquals(NamingMagic.FORM_ORB, s.form)
        assertEquals(NamingMagic.DICT_VERSION, s.dictVersion)
        assertTrue(s.power > 0)
        assertTrue(s.range in 4..5)
    }

    @Test
    fun healIsLightHeal() {
        val s = NamingMagic.generate("ヒール")
        assertEquals("光", s.element)
        assertTrue(NamingMagic.EFFECT_HEAL in s.effects)
    }

    @Test
    fun wideMegaFreezeParsesAllLayers() {
        val s = NamingMagic.generate("ワイドメガフリーズ")
        assertEquals(NamingMagic.FORM_WIDE, s.form)
        assertTrue(NamingMagic.EFFECT_FREEZE in s.effects)
        assertTrue(NamingMagic.EFFECT_MEGA in s.effects)
        assertTrue(s.power >
            NamingMagic.generate("ワイドフリーズ").power)
    }

    @Test
    fun megaAndGigaScalePowerMonotonically() {
        val plain = NamingMagic.generate("ファイアボール")
        val mega = NamingMagic.generate("ファイアボールメガ")
        val giga = NamingMagic.generate("ファイアボールギガ")
        assertTrue(plain.power < mega.power)
        assertTrue(mega.power < giga.power)
    }

    @Test
    fun fallbackNeverFails() {
        val names = listOf("", " ", "ア", "ズキューン", "12345",
            "あいうえお", "🔥🔥", "x", "ファ", "ボ", "ーーー")
        for (name in names) {
            val s = NamingMagic.generate(name)
            assertTrue("element for '$name'",
                s.element in NamingMagic.ELEMENTS)
            assertTrue("form for '$name'",
                s.form in NamingMagic.FORMS)
            assertTrue("power for '$name'", s.power >= 1)
            assertTrue("range for '$name'", s.range >= 1)
            assertEquals(NamingMagic.DICT_VERSION, s.dictVersion)
        }
    }

    @Test
    fun explicitElementBeatsHealBias() {
        // An element keyword decides the element; ヒール only
        // biases when nothing else matched.
        val s = NamingMagic.generate("ダークヒール")
        assertEquals("闇", s.element)
        assertTrue(NamingMagic.EFFECT_HEAL in s.effects)
    }

    @Test
    fun earliestElementKeywordWins() {
        val s = NamingMagic.generate("アイスファイアボール")
        assertEquals("水", s.element)
        assertEquals(NamingMagic.FORM_ORB, s.form)
    }

    // ------------------------------------------------ stone data

    @Test
    fun stoneShopData() {
        assertEquals("無銘の魔石", DungeonRules.itemLabel("STONE"))
        assertEquals(500, DungeonRules.itemPrice("STONE"))
        assertTrue("STONE" in DungeonRules.MERCHANT_POOL)
    }

    @Test
    fun persistableItemFilterKeepsStones() {
        val ids = setOf("abc")
        assertTrue(DungeonRules.isPersistableItem("POTION", ids))
        assertTrue(DungeonRules.isPersistableItem("ORB_FIRE", ids))
        assertTrue(DungeonRules.isPersistableItem("TORCH", ids))
        assertTrue(DungeonRules.isPersistableItem("STONE", ids))
        assertTrue(DungeonRules.isPersistableItem(
            DungeonRules.namedKind("abc"), ids))
        // A named-stone entry whose record is gone must not load.
        assertFalse(DungeonRules.isPersistableItem(
            DungeonRules.namedKind("zzz"), ids))
        assertFalse(DungeonRules.isPersistableItem("JUNK", ids))
    }

    @Test
    fun stonesDropRarelyOnFloors() {
        var found = 0
        for (seed in 1..300) {
            val s = DungeonRules.start(QuestState(), Random(seed))
            if (s.dungeonRun.items.any { it.kind == "STONE" }) found++
        }
        assertTrue("stones should drop sometimes (found $found)",
            found >= 1)
        assertTrue("stones should stay rare (found $found)",
            found <= 45)
    }

    // ------------------------------------------------ naming

    @Test
    fun nameStoneNeedsNamelessStoneAndName() {
        val empty = QuestState(bagItems = listOf("POTION"))
        assertEquals(empty, DungeonRules.nameStone(empty, "ファイアボール"))
        val withStone = QuestState(bagItems = listOf("STONE"))
        assertEquals(withStone, DungeonRules.nameStone(withStone, " "))
        val named = DungeonRules.nameStone(withStone, "ファイアボール")
        assertEquals(1, named.namedStones.size)
        assertEquals("ファイアボール", named.namedStones[0].spell.name)
        assertTrue(named.bagItems.none { it == "STONE" })
        assertTrue(named.bagItems.any {
            it == DungeonRules.namedKind(named.namedStones[0].id) })
    }

    @Test
    fun twoDifferentStonesCoexist() {
        val run = DungeonRun(active = true,
            grid = listOf(".....", ".....", ".....", ".....", "....."),
            px = 0, py = 2, faceX = 1, faceY = 0, hp = 100)
        var s = QuestState(dungeonRun = run,
            bagItems = listOf("STONE", "STONE"))
        s = DungeonRules.nameStone(s, "ファイアボール")
        s = DungeonRules.nameStone(s, "アイスランス")
        assertEquals(2, s.namedStones.size)
        assertEquals(setOf("火", "水"),
            s.namedStones.map { it.spell.element }.toSet())
        assertEquals(2, s.bagItems.distinct().size)
        // Casting one leaves the other untouched.
        val first = s.namedStones[0]
        val after = DungeonRules.castNamedStone(s, first.id, Random(3))
        assertEquals(1, after.namedStones.size)
        assertFalse(after.namedStones.any { it.id == first.id })
        assertEquals(1, after.bagItems.size)
    }

    // ------------------------------------------------ casting

    private val grid = listOf(
        ".....", ".....", ".....", ".....", ".....")

    private fun foe(id: String, x: Int, y: Int, hp: Int = 999) =
        DungeonEnemy(
            WildMonster(id = id, species = "テスト", element = "雷",
                maxHp = hp, attack = 1),
            hp, x, y)

    private fun castSetup(bag: List<String>, run: DungeonRun) =
        QuestState(dungeonRun = run, bagItems = bag)

    @Test
    fun castFireballDamagesAndLaysFire() {
        val run = DungeonRun(active = true, grid = grid,
            px = 0, py = 2, faceX = 1, faceY = 0, hp = 100,
            enemies = listOf(foe("foe1", 3, 2)))
        var s = castSetup(listOf("STONE"), run)
        s = DungeonRules.nameStone(s, "ファイアボール")
        val id = s.namedStones[0].id
        val after = DungeonRules.castNamedStone(s, id, Random(5))
        assertTrue(after.bagItems.isEmpty())
        assertTrue(after.namedStones.isEmpty())
        val foeAfter = after.dungeonRun.enemies
            .first { it.foe.id == "foe1" }
        assertTrue(foeAfter.hp < 999)
        assertTrue(after.dungeonRun.fields.any { it.kind == "FIRE" })
    }

    @Test
    fun castFreezeBallSleepsTarget() {
        val run = DungeonRun(active = true, grid = grid,
            px = 0, py = 2, faceX = 1, faceY = 0, hp = 100,
            enemies = listOf(foe("foe1", 3, 2)))
        var s = castSetup(listOf("STONE"), run)
        s = DungeonRules.nameStone(s, "フリーズボール")
        val after = DungeonRules.castNamedStone(
            s, s.namedStones[0].id, Random(5))
        val foeAfter = after.dungeonRun.enemies
            .first { it.foe.id == "foe1" }
        assertTrue(foeAfter.hp < 999)
        assertTrue("sleep=${foeAfter.sleep}", foeAfter.sleep >= 1)
    }

    @Test
    fun castPoisonLaysPoisonField() {
        val run = DungeonRun(active = true, grid = grid,
            px = 0, py = 2, faceX = 1, faceY = 0, hp = 100,
            enemies = listOf(foe("foe1", 3, 2)))
        var s = castSetup(listOf("STONE"), run)
        s = DungeonRules.nameStone(s, "ポイズンボール")
        val after = DungeonRules.castNamedStone(
            s, s.namedStones[0].id, Random(5))
        assertTrue(after.dungeonRun.fields.any {
            it.kind == "POISON" && it.x == 3 && it.y == 2 })
    }

    @Test
    fun castHealMendsParty() {
        val followerMon = WildMonster(id = "f1", species = "ネコ",
            element = "草", maxHp = 50, attack = 5)
        val run = DungeonRun(active = true, grid = grid,
            px = 0, py = 2, faceX = 1, faceY = 0, hp = 40,
            followers = listOf(DungeonFollower(followerMon, 10, 0, 3)))
        var s = castSetup(listOf("STONE"), run)
        s = DungeonRules.nameStone(s, "ヒール")
        val after = DungeonRules.castNamedStone(
            s, s.namedStones[0].id, Random(5))
        assertTrue(after.dungeonRun.hp > 40)
        val f = after.dungeonRun.followers.first { it.monster.id == "f1" }
        assertTrue(f.hp > 10)
    }

    @Test
    fun castUnknownStoneDoesNothing() {
        val run = DungeonRun(active = true, grid = grid,
            px = 0, py = 2, faceX = 1, faceY = 0, hp = 100)
        val s = castSetup(listOf("STONE"), run)
        val after = DungeonRules.castNamedStone(s, "nope", Random(5))
        assertEquals(listOf("STONE"), after.bagItems)
    }

    @Test
    fun plainUseItemNeverConsumesStones() {
        val run = DungeonRun(active = true, grid = grid,
            px = 0, py = 2, faceX = 1, faceY = 0, hp = 100)
        var s = castSetup(listOf("STONE"), run)
        assertEquals(listOf("STONE"),
            DungeonRules.useItem(s, "STONE", Random(5)).bagItems)
        s = DungeonRules.nameStone(s, "ファイアボール")
        val kind = s.bagItems[0]
        assertEquals(listOf(kind),
            DungeonRules.useItem(s, kind, Random(5)).bagItems)
        assertEquals(1, s.namedStones.size)
    }
}
