package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AreaPoolTest {

    @Test
    fun forestPoolHasOnlyForestSpecies() {
        val pool = SpeciesCatalog.pool("forest")
        assertTrue(pool.isNotEmpty())
        assertTrue(pool.all { it.name in FOREST })
        assertTrue(pool.any { it.name == "キノコ" })
        assertTrue(pool.none { it.name == "サメ" })
    }

    @Test
    fun oceanPoolHasOnlyWaterSpecies() {
        val pool = SpeciesCatalog.pool("ocean")
        assertEquals(
            setOf("ペンギン", "アザラシ", "カメ", "タコ", "サメ",
                "カエル", "スライム"),
            pool.map { it.name }.toSet())
    }

    @Test
    fun cavePoolIsFullCatalogue() {
        assertEquals(SpeciesCatalog.all.size,
            SpeciesCatalog.pool("cave").size)
    }

    @Test
    fun startSetsAreaAndSpawnsFromPool() {
        val st = DungeonRules.start(QuestState(), Random(7), "ocean")
        assertEquals("ocean", st.dungeonRun.area)
        assertTrue(st.dungeonRun.enemies.isNotEmpty())
        assertTrue(st.dungeonRun.enemies.all {
            it.foe.species.removePrefix("ボス") in
                SpeciesCatalog.pool("ocean").map { d -> d.name }
        })
    }

    companion object {
        private val FOREST = setOf(
            "サボテン", "ヒマワリ", "チューリップ", "キノコ", "バラ",
            "タケノコ", "カボチャ", "モモ",
            "チョウ", "ハチ", "カブトムシ", "クモ", "サソリ", "コウモリ",
            "ネコ", "イヌ", "ウサギ", "クマ", "トラ", "オオカミ",
            "キツネ", "パンダ", "コアラ", "ヘビ", "フクロウ", "カラス",
            "ワシ", "カエル")
    }
}
