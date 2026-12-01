package dev.glyphlife.monsterquest.model

import dev.glyphlife.monsterquest.pixel.GenArt
import dev.glyphlife.monsterquest.pixel.HandArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FinalBossRareSkillEventTest {

    private val openGrid = listOf(
        ".....", ".....", ".....", ".....", ".....")

    private fun stairsState(depth: Int): QuestState {
        val run = DungeonRun(
            active = true, depth = depth, grid = listOf(
                ".....", ".....", "..>..", ".....", "....."),
            px = 2, py = 1, hp = 100)
        return QuestState(dungeonRun = run)
    }

    // ---------------------------------------------------- final boss

    @Test
    fun finalBossGuardsDepth30WithExplicitStats() {
        val after = DungeonRules.step(stairsState(29), 0, 1, Random(3))
        assertEquals(30, after.dungeonRun.depth)
        val boss = after.dungeonRun.enemies
            .firstOrNull { it.foe.isBoss }
        assertNotNull(boss)
        assertEquals("深淵の王", boss!!.foe.species)
        assertEquals("闇", boss.foe.element)
        assertEquals(650, boss.foe.maxHp)
        assertEquals(650, boss.hp)
        assertEquals(44, boss.foe.attack)
        assertTrue(DungeonRules.isFinalBoss(boss.foe))
        assertTrue(after.dungeonRun.log.any {
            it.contains("深淵の王が現れた") })
    }

    @Test
    fun areaBossesGuard25And35NotTheFinalBoss() {
        for (from in listOf(24, 34)) {
            val after = DungeonRules.step(
                stairsState(from), 0, 1, Random(3))
            val boss = after.dungeonRun.enemies
                .first { it.foe.isBoss }
            assertEquals("ゴーレムキング", boss.foe.species)
            assertFalse(DungeonRules.isFinalBoss(boss.foe))
        }
        assertTrue(DungeonRules.isFinalBossDepth(30))
        assertTrue(DungeonRules.isFinalBossDepth(60))
        assertFalse(DungeonRules.isFinalBossDepth(25))
        assertFalse(DungeonRules.isFinalBossDepth(35))
        assertFalse(DungeonRules.isFinalBossDepth(0))
    }

    @Test
    fun finalBossHasArtAndIsNotInAnyPool() {
        assertNotNull(GenArt.SPRITES["深淵の王"])
        assertTrue(HandArt.has("深淵の王"))
        for (area in listOf("cave", "forest", "ocean")) {
            assertTrue(SpeciesCatalog.pool(area).none {
                it.name == "深淵の王" })
        }
    }

    @Test
    fun killingTheFinalBossPaysOutAndTheRunGoesOn() {
        val king = WildMonster(
            id = "king", species = "深淵の王", element = "闇",
            maxHp = 650, attack = 44, isBoss = true,
            bodyType = "GOLEM", designSeed = "forge-v1")
        val run = DungeonRun(
            active = true, depth = 30, grid = openGrid,
            px = 2, py = 2, hp = 100,
            enemies = listOf(DungeonEnemy(king, 1, 2, 3)))
        val after = DungeonRules.attack(
            QuestState(dungeonRun = run), Random(11))
        assertEquals(1, after.finalBossKills)
        assertTrue(after.dungeonRun.active) // no ending
        assertTrue("finalboss1" in after.achievements)
        // 3000G for the kill, +2000G achievement on top.
        assertTrue(after.tapRun.gold >= 5000)
        // A guaranteed prize dropped on the king's tile.
        assertTrue(after.dungeonRun.items.any {
            it.x == 2 && it.y == 3 &&
                (it.kind == "POWER" ||
                    it.kind in DungeonRules.ORB_KINDS) })
        assertTrue(after.captures.isEmpty()) // never recruitable
    }

    // --------------------------------------------------------- rare

    @Test
    fun rareSpawnsAreAboutTwoPercentAndStronger() {
        var total = 0
        var rareCount = 0
        var hpSum = 0L
        var rareHpSum = 0L
        for (seed in 1..1500) {
            val s = DungeonRules.start(QuestState(), Random(seed))
            for (e in s.dungeonRun.enemies) {
                if (e.foe.isBoss) continue
                total++
                if (e.foe.rare) {
                    rareCount++; rareHpSum += e.foe.maxHp
                } else hpSum += e.foe.maxHp
            }
        }
        val rate = rareCount.toDouble() / total
        assertTrue("rare rate $rate", rate in 0.008..0.04)
        // Rare specimens average x1.2 HP over the same depth/species
        // mix, so their mean clearly beats the normal mean.
        val mean = hpSum.toDouble() / (total - rareCount)
        val rareMean = rareHpSum.toDouble() / rareCount
        assertTrue("rare mean $rareMean vs $mean",
            rareMean > mean * 1.1)
    }

    @Test
    fun rareRecruitChanceIsTriple() {
        assertEquals(2, DungeonRules.RARE_PERCENT)
        assertEquals(45, DungeonRules.RARE_RECRUIT_PERCENT)
        // A roll in [15, 45) recruits only at the rare chance.
        val seed = (1..100000).first {
            Random(it).nextInt(100) in 15..44 }
        val foe = WildMonster(
            id = "r1", species = "ネコ", element = "草",
            maxHp = 40, attack = 6, rare = true)
        val run = DungeonRun(active = true)
        val base = QuestState()
        val rareTry = DungeonRules.tryRecruit(base, run, foe,
            Random(seed), DungeonRules.RARE_RECRUIT_PERCENT)
        assertTrue(rareTry.captures.any { it.species == "ネコ" })
        assertTrue(rareTry.captures.first().rare)
        // Owning a rare specimen marks the encyclopedia.
        assertTrue("ネコ" in rareTry.dexRare)
        val normalTry = DungeonRules.tryRecruit(base, run, foe,
            Random(seed), DungeonRules.RECRUIT_PERCENT)
        assertTrue(normalTry.captures.isEmpty())
    }

    @Test
    fun rareKillPaysTripleGold() {
        val foe = WildMonster(
            id = "r2", species = "トラ", element = "火",
            maxHp = 40, attack = 3, rare = true)
        val run = DungeonRun(
            active = true, depth = 1, grid = openGrid,
            px = 2, py = 2, hp = 100,
            enemies = listOf(DungeonEnemy(foe, 1, 2, 3)))
        val after = DungeonRules.attack(
            QuestState(dungeonRun = run), Random(4))
        assertEquals(90, after.tapRun.gold)
    }

    // -------------------------------------------------------- skills

    @Test
    fun everyElementHasTwoDistinctSkills() {
        val expected = mapOf(
            "火" to listOf("かえん", "ひのこ"),
            "水" to listOf("いやしのしずく", "つらら"),
            "草" to listOf("ねむりごな", "つるのムチ"),
            "雷" to listOf("しびれ", "でんげき"),
            "光" to listOf("きらめき", "せいなるひかり"),
            "闇" to listOf("あんこく", "シャドウバイト"))
        for ((el, names) in expected) {
            assertEquals(names, DungeonRules.skillNames(el))
            assertEquals(names[0], DungeonRules.skillName(el))
            assertEquals(names[0], DungeonRules.skillName(el, 0))
            assertEquals(names[1], DungeonRules.skillName(el, 1))
        }
    }

    @Test
    fun chosenSkillRollsInsteadOfTheClassic() {
        // A seed whose first roll procs the 25% skills.
        val seed = (1..10000).first { Random(it).nextInt(100) < 25 }
        val alt = DungeonRules.rollHit(100, "火", "水",
            Random(seed), canStatus = true, skillChoice = 1)
        assertEquals("ひのこ", alt.skill)
        assertEquals("FIRE", alt.layField)
        // 100 * 0.67 (weak) * 1.2 = 80
        assertEquals(80, alt.dmg)
        val classic = DungeonRules.rollHit(100, "火", "水",
            Random(seed), canStatus = true, skillChoice = 0)
        assertEquals("かえん", classic.skill)
        assertEquals(null, classic.layField)
        assertEquals(113, classic.dmg) // 67 * 1.7
        // The dark alternate drains.
        val seed30 = (1..10000).first { Random(it).nextInt(100) < 30 }
        val bite = DungeonRules.rollHit(50, "闇", "草",
            Random(seed30), canStatus = true, skillChoice = 1)
        assertEquals("シャドウバイト", bite.skill)
        assertEquals(bite.dmg, bite.drain)
    }

    @Test
    fun skillTogglesFlipTheChoice() {
        val m = WildMonster(
            id = "m1", species = "ネコ", element = "草",
            maxHp = 40, attack = 6)
        var s = QuestState(captures = listOf(m))
        s = DungeonRules.toggleSkill(s, "m1")
        assertEquals(1, s.captures.first().skillChoice)
        s = DungeonRules.toggleSkill(s, "m1")
        assertEquals(0, s.captures.first().skillChoice)
        // Unknown ids are ignored.
        assertEquals(s, DungeonRules.toggleSkill(s, "nope"))
        val c = DungeonRules.toggleCompanionSkill(s)
        assertEquals(1, c.companion.skillChoice)
        assertEquals(0,
            DungeonRules.toggleCompanionSkill(c).companion.skillChoice)
    }

    @Test
    fun followerUsesItsChosenSkill() {
        // The follower's fire alternate lays a FIRE field on the
        // foe's tile when it procs.
        val seed = (1..10000).first { Random(it).nextInt(100) < 25 }
        val follower = WildMonster(
            id = "f1", species = "トラ", element = "火",
            maxHp = 60, attack = 10, skillChoice = 1)
        val foe = WildMonster(
            id = "e1", species = "サメ", element = "水",
            maxHp = 500, attack = 1)
        val run = DungeonRun(
            active = true, depth = 1, grid = openGrid,
            px = 2, py = 1, hp = 100,
            followers = listOf(DungeonFollower(follower, 60, 2, 2)),
            enemies = listOf(DungeonEnemy(foe, 500, 2, 3)))
        val after = DungeonRules.waitTurn(
            QuestState(dungeonRun = run), Random(seed))
        assertTrue(after.dungeonRun.fields.any {
            it.kind == "FIRE" && it.x == 2 && it.y == 3 })
        assertTrue(after.dungeonRun.log.any {
            it.contains("ひのこ") })
    }

    // -------------------------------------------------------- events

    @Test
    fun merchantPricesAreOneAndAHalfTimes() {
        assertEquals(45, DungeonRules.merchantPrice("POTION"))
        assertEquals(120, DungeonRules.merchantPrice("POWER"))
        assertEquals(90, DungeonRules.merchantPrice("ORB_FIRE"))
        assertEquals(120, DungeonRules.merchantPrice("TORCH"))
        assertEquals(30, DungeonRules.merchantPrice("APPLE"))
    }

    @Test
    fun merchantStockIsThreeDistinctPricedKinds() {
        var merchants = 0
        var rescues = 0
        for (seed in 1..3000) {
            val ev = DungeonRules.rollEvent(
                3, Random(seed), "cave", 5 to 5) ?: continue
            when (ev.kind) {
                "MERCHANT" -> {
                    merchants++
                    assertEquals(3, ev.stock.size)
                    assertEquals(3, ev.stock.distinct().size)
                    assertTrue(ev.stock.all {
                        it in DungeonRules.MERCHANT_POOL })
                }
                "RESCUE" -> rescues++
                else -> throw AssertionError("kind " + ev.kind)
            }
        }
        assertTrue("merchants $merchants", merchants in 200..550)
        assertTrue("rescues $rescues", rescues in 150..500)
    }

    @Test
    fun noEventsOnFinalBossFloors() {
        for (seed in 1..200) {
            assertEquals(null, DungeonRules.rollEvent(
                30, Random(seed), "cave", 5 to 5))
            assertEquals(null, DungeonRules.rollEvent(
                3, Random(seed), "cave", null))
        }
    }

    @Test
    fun buyingFromTheMerchantWorksOnce() {
        val ev = FloorEvent(
            kind = "MERCHANT", x = 2, y = 2, species = "ランタン",
            stock = listOf("POTION", "POWER", "ORB_FIRE"))
        val run = DungeonRun(
            active = true, depth = 3, grid = openGrid,
            px = 2, py = 2, hp = 100, event = ev)
        val rich = QuestState(
            dungeonRun = run,
            tapRun = TapRun(gold = 1000), bagItems = emptyList())
        val bought = DungeonRules.buyFromMerchant(rich, "POTION")
        assertEquals(1000 - 45, bought.tapRun.gold)
        assertEquals(listOf("POTION"), bought.bagItems)
        assertTrue(bought.dungeonRun.event!!.done)
        // The merchant has left: no second purchase.
        assertEquals(bought,
            DungeonRules.buyFromMerchant(bought, "POWER"))
        // Kinds outside the stock cannot be bought.
        assertEquals(rich,
            DungeonRules.buyFromMerchant(rich, "WARP"))
        // Nor without the gold.
        val poor = rich.copy(tapRun = TapRun(gold = 10))
        assertEquals(poor, DungeonRules.buyFromMerchant(poor, "POTION"))
    }

    @Test
    fun steppingOnTheMerchantDoesNotResolveIt() {
        val ev = FloorEvent(
            kind = "MERCHANT", x = 2, y = 3, species = "ランタン",
            stock = listOf("POTION", "POWER", "ORB_FIRE"))
        val run = DungeonRun(
            active = true, depth = 3, grid = openGrid,
            px = 2, py = 2, hp = 100, event = ev)
        val after = DungeonRules.step(
            QuestState(dungeonRun = run), 0, 1, Random(9))
        assertEquals(2 to 3,
            after.dungeonRun.px to after.dungeonRun.py)
        assertFalse(after.dungeonRun.event!!.done)
        assertEquals(0, after.tapRun.gold)
    }

    @Test
    fun rescueRewardsAndSometimesRecruits() {
        var joins = 0
        var rewards = 0
        for (seed in 1..400) {
            val ev = FloorEvent(
                kind = "RESCUE", x = 2, y = 2, species = "ネコ")
            val run = DungeonRun(
                active = true, depth = 2, grid = openGrid,
                px = 2, py = 2, hp = 100, event = ev)
            val base = QuestState(dungeonRun = run)
            val after = DungeonRules.resolveRescue(base, Random(seed))
            assertTrue(after.dungeonRun.event!!.done)
            assertTrue(after.dungeonRun.log.any {
                it.contains("助けてくれてありがとう") })
            when {
                after.captures.isNotEmpty() -> {
                    joins++
                    assertEquals("ネコ",
                        after.captures.first().species)
                    assertTrue("ネコ" in after.dexOwned)
                }
                after.bagItems.size > base.bagItems.size ||
                    after.tapRun.gold > base.tapRun.gold -> rewards++
                else -> throw AssertionError("no reward, seed $seed")
            }
        }
        assertTrue("joins $joins", joins in 40..120)
        assertTrue(rewards > 200)
    }

    @Test
    fun steppingOnARescueResolvesIt() {
        val ev = FloorEvent(
            kind = "RESCUE", x = 2, y = 3, species = "イヌ")
        val run = DungeonRun(
            active = true, depth = 2, grid = openGrid,
            px = 2, py = 2, hp = 100, event = ev)
        val base = QuestState(dungeonRun = run)
        val after = DungeonRules.step(base, 0, 1, Random(9))
        assertTrue(after.dungeonRun.event!!.done)
        assertTrue(after.tapRun.gold > 0 ||
            after.bagItems.size > base.bagItems.size ||
            after.captures.isNotEmpty())
    }

    @Test
    fun atMostOneEventPerFloorAndItStandsOnFloor() {
        var withEvent = 0
        for (seed in 1..600) {
            val s = DungeonRules.start(QuestState(), Random(seed))
            val ev = s.dungeonRun.event ?: continue
            withEvent++
            assertTrue(ev.kind in listOf("MERCHANT", "RESCUE"))
            assertEquals('.', s.dungeonRun.grid[ev.y][ev.x])
            assertFalse(ev.x == s.dungeonRun.px &&
                ev.y == s.dungeonRun.py)
            if (ev.kind == "MERCHANT")
                assertEquals(3, ev.stock.size)
        }
        assertTrue("event floors $withEvent", withEvent in 60..220)
    }
}
