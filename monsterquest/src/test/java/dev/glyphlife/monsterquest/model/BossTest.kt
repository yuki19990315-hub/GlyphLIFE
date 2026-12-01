package dev.glyphlife.monsterquest.model

import dev.glyphlife.monsterquest.pixel.GenArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BossTest {

    @Test
    fun eachAreaHasADedicatedBoss() {
        assertEquals("ゴーレムキング", SpeciesCatalog.bossFor("cave").name)
        assertEquals("マンドラキング", SpeciesCatalog.bossFor("forest").name)
        assertEquals("クラーケン", SpeciesCatalog.bossFor("ocean").name)
        // Unknown areas fall back to the cave boss.
        assertEquals("ゴーレムキング", SpeciesCatalog.bossFor("???").name)
    }

    @Test
    fun bossesAreNotInPoolsAndHaveArt() {
        for ((_, def) in SpeciesCatalog.BOSSES) {
            assertTrue(SpeciesCatalog.pool("cave").none {
                it.name == def.name })
            assertTrue(SpeciesCatalog.pool("forest").none {
                it.name == def.name })
            assertTrue(SpeciesCatalog.pool("ocean").none {
                it.name == def.name })
            assertNotNull("no art for " + def.name,
                GenArt.SPRITES[def.name])
        }
    }

    @Test
    fun bossKillXpIsTriple() {
        val m = WildMonster(
            id = "m1", species = "ネコ", element = "草",
            maxHp = 40, attack = 6, bodyType = "BEAST",
            designSeed = "forge-v1")
        val base = QuestState(
            captures = listOf(m), partyIds = listOf("m1"))
        val st = DungeonRules.start(base, Random(2))
        val after = DungeonRules.awardKillXp(st, st.dungeonRun, 3)
        val grown = after.captures.first { it.id == "m1" }
        // 45 XP crosses the Lv1 threshold (37): level 2, 8 XP left.
        assertEquals(2, grown.level)
        assertEquals(DungeonRules.killXp(1) * 3 -
            GrowthRules.xpNeeded(1), grown.xp)
        assertEquals(44, grown.maxHp)
    }
}
