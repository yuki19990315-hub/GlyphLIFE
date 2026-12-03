package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class VolcanoAreaTest {

    @Test
    fun volcanoPoolIsFireAndRockFauna() {
        val pool = SpeciesCatalog.pool("volcano")
        assertEquals(12, pool.size)
        val names = pool.map { it.name }.toSet()
        // Every fire species in the catalogue lives here.
        val fire = SpeciesCatalog.all.filter { it.element == "火" }
            .map { it.name }.toSet()
        assertTrue(names.containsAll(fire))
        // Plus rock bodies, the bat and the serpent.
        assertTrue(names.containsAll(
            setOf("ハンマー", "たて", "サボテン", "コウモリ", "ヘビ")))
        // All pool names are real catalogue species, and the
        // volcano boss is not part of the pool.
        assertTrue(names.all { n ->
            SpeciesCatalog.all.any { it.name == n } })
        assertTrue("マグマキング" !in names)
    }

    @Test
    fun volcanoBossIsTheMagmaKing() {
        val boss = SpeciesCatalog.bossFor("volcano")
        assertEquals("マグマキング", boss.name)
        assertEquals("火", boss.element)
        assertEquals("GOLEM", boss.body.name)
    }

    @Test
    fun startSetsVolcanoAndSpawnsFromPool() {
        val st = DungeonRules.start(QuestState(), Random(7), "volcano")
        assertEquals("volcano", st.dungeonRun.area)
        assertEquals(1, st.maxDepthByArea["volcano"])
        assertTrue(st.dungeonRun.enemies.isNotEmpty())
        val poolNames = SpeciesCatalog.pool("volcano")
            .map { it.name }.toSet()
        assertTrue(st.dungeonRun.enemies.all {
            it.foe.species.removePrefix("ボス") in poolNames })
    }

    @Test
    fun volcanoFloorsHavePermanentLavaPools() {
        for (seed in 1..40) {
            val run = DungeonRules.start(
                QuestState(), Random(seed), "volcano").dungeonRun
            val lava = run.fields.filter { it.kind == "FIRE" }
            assertTrue("seed $seed: lava count ${lava.size}",
                lava.size in 4..6)
            assertTrue(lava.all { it.turns == 999 })
            // Never on the player's start cell or the stairs.
            assertTrue(lava.none { it.x == run.px && it.y == run.py })
            var sx = -1; var sy = -1
            for (y in run.grid.indices) for (x in run.grid[y].indices)
                if (run.grid[y][x] == '>') { sx = x; sy = y }
            assertTrue(sx >= 0)
            assertTrue(lava.none { it.x == sx && it.y == sy })
            // The entry log warns about the lava.
            assertTrue(run.log.any { it.contains("溶岩") })
        }
    }

    @Test
    fun fireActorsAreImmuneToLava() {
        assertEquals(0, DungeonRules.fieldDamage("FIRE", "火"))
        assertEquals(10, DungeonRules.fieldDamage("FIRE", "水"))
    }

    @Test
    fun areaIsPreservedAcrossDescend() {
        val run = DungeonRun(
            active = true, depth = 1, area = "volcano",
            grid = listOf(
                ".....", ".....", "..>..", ".....", "....."),
            px = 2, py = 1, hp = 100)
        val after = DungeonRules.step(
            QuestState(dungeonRun = run), 0, 1, Random(3))
        assertEquals(2, after.dungeonRun.depth)
        assertEquals("volcano", after.dungeonRun.area)
        assertEquals(2, after.maxDepthByArea["volcano"])
        // The new floor is a volcano floor too: lava included.
        val lava = after.dungeonRun.fields.count { it.kind == "FIRE" }
        assertTrue(lava in 4..6)
        assertTrue(after.dungeonRun.log.any { it.contains("溶岩") })
    }
}
