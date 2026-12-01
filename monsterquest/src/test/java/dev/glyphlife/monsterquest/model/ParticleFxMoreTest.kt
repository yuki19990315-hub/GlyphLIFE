package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.random.Random

/** Triggers for the extended MagicPixel set: field ticks
 *  (fire / dark / spring), skill procs, boss kills, level-ups,
 *  recruitment, gold pickup, warps, altar heals and torches.
 *  Each batch must appear exactly once in DungeonRun.fx. */
class ParticleFxMoreTest {

    private val grid = listOf(
        ".....", ".....", ".....", ".....", ".....")

    private fun foe(id: String, element: String, hp: Int,
        boss: Boolean = false) = WildMonster(
        id = id, species = "モンスター", element = element,
        maxHp = hp, attack = 5, isBoss = boss, bodyType = "BEAST",
        designSeed = "forge-v1")

    private fun fxAt(state: QuestState, kind: String,
        x: Int, y: Int): Boolean =
        state.dungeonRun.fx.any {
            it.kind == kind && it.x == x && it.y == y }

    // ---------------------------------------------------- field ticks

    @Test
    fun fireTickOnPlayerProducesFireFx() {
        val run = DungeonRun(
            active = true, grid = grid, px = 2, py = 2, hp = 100,
            fields = listOf(FieldTile("FIRE", 2, 2, 4)))
        val after = DungeonRules.waitTurn(
            QuestState(dungeonRun = run), Random(1))
        assertEquals(90, after.dungeonRun.hp)
        assertTrue(fxAt(after, DungeonRules.FX_FIRE, 2, 2))
    }

    @Test
    fun darkTickDamageAndHealProduceDrainFx() {
        val hurt = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 100,
            enemies = listOf(DungeonEnemy(
                foe("e1", "光", 100), 100, 3, 3, sleep = 10)),
            fields = listOf(FieldTile("DARK", 3, 3, 6)))
        val afterHurt = DungeonRules.waitTurn(
            QuestState(dungeonRun = hurt), Random(1))
        assertEquals(95,
            afterHurt.dungeonRun.enemies.first().hp)
        assertTrue(fxAt(afterHurt, DungeonRules.FX_DRAIN, 3, 3))

        val fed = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 100,
            enemies = listOf(DungeonEnemy(
                foe("e2", "闇", 100), 50, 3, 3, sleep = 10)),
            fields = listOf(FieldTile("DARK", 3, 3, 6)))
        val afterFed = DungeonRules.waitTurn(
            QuestState(dungeonRun = fed), Random(1))
        assertEquals(55, afterFed.dungeonRun.enemies.first().hp)
        assertTrue(fxAt(afterFed, DungeonRules.FX_DRAIN, 3, 3))
    }

    @Test
    fun springHealOnPlayerProducesHealFx() {
        val run = DungeonRun(
            active = true, grid = grid, px = 2, py = 2, hp = 50,
            fields = listOf(FieldTile("SPRING", 2, 2, 999)))
        val after = DungeonRules.waitTurn(
            QuestState(dungeonRun = run), Random(1))
        assertEquals(58, after.dungeonRun.hp)
        assertTrue(fxAt(after, DungeonRules.FX_HEAL, 2, 2))
    }

    // ---------------------------------------------------- skill procs

    /** Runs follower turns under successive seeds until the
     *  named skill procs, then checks its particle trigger. */
    private fun skillProcFx(element: String, skill: String,
        kind: String, atFollower: Boolean) {
        val follower = WildMonster(
            id = "f1", species = "仲間", element = element,
            maxHp = 60, attack = 8, bodyType = "SPIRIT",
            designSeed = "forge-v1")
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 100,
            enemies = listOf(
                DungeonEnemy(foe("e1", "火", 500), 500, 2, 2)),
            followers = listOf(DungeonFollower(follower, 60, 2, 1)))
        val state = QuestState(dungeonRun = run)
        for (seed in 1..500) {
            val after = DungeonRules.waitTurn(state, Random(seed))
            if (after.dungeonRun.log.any { it.contains(skill) }) {
                val x = if (atFollower) 2 else 2
                val y = if (atFollower) 1 else 2
                assertTrue("$skill proc produced $kind",
                    fxAt(after, kind, x, y))
                return
            }
        }
        fail("skill $skill never procced in 500 seeds")
    }

    @Test
    fun sleepPowderProducesSleepingFx() = skillProcFx(
        "草", "ねむりごな", DungeonRules.FX_SLEEPING, false)

    @Test
    fun paralysisProducesArcFx() = skillProcFx(
        "雷", "しびれ", DungeonRules.FX_ARC, false)

    @Test
    fun glimmerProducesHolyFx() = skillProcFx(
        "光", "きらめき", DungeonRules.FX_HOLY, false)

    @Test
    fun healingDropletProducesHealFxOnAttacker() = skillProcFx(
        "水", "いやしのしずく", DungeonRules.FX_HEAL, true)

    // ---------------------------------------------------- big moments

    @Test
    fun bossKillProducesSupernovaFx() {
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 0,
            faceX = 1, faceY = 0, hp = 100,
            enemies = listOf(DungeonEnemy(
                foe("b1", "水", 10, boss = true), 1, 1, 0)))
        val after = DungeonRules.attack(
            QuestState(dungeonRun = run), Random(1))
        assertTrue(after.dungeonRun.enemies.first().hp == 0)
        assertTrue(fxAt(after, DungeonRules.FX_SUPERNOVA, 1, 0))
    }

    @Test
    fun levelUpProducesLevelupFx() {
        val monster = WildMonster(
            id = "f1", species = "モモ", element = "水",
            maxHp = 60, attack = 8, level = 1, xp = 30,
            bodyType = "SPIRIT", designSeed = "forge-v1")
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 100,
            depth = 1,
            followers = listOf(DungeonFollower(monster, 60, 3, 3)))
        val state = QuestState(
            captures = listOf(monster), dungeonRun = run)
        val after = DungeonRules.awardKillXp(state, run)
        assertEquals(2,
            after.dungeonRun.followers.first().monster.level)
        assertTrue(fxAt(after, DungeonRules.FX_LEVELUP, 3, 3))
    }

    @Test
    fun recruitProducesStarFx() {
        val run = DungeonRun(
            active = true, grid = grid, px = 1, py = 1, hp = 100)
        val after = DungeonRules.tryRecruit(
            QuestState(dungeonRun = run), run, foe("e1", "水", 50),
            Random(1), chancePct = 100)
        assertEquals(1, after.dungeonRun.followers.size)
        assertTrue(fxAt(after, DungeonRules.FX_STAR, 1, 1))
    }

    // ---------------------------------------------------- floor moments

    @Test
    fun goldPickupProducesCoinFx() {
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 100,
            items = listOf(FloorItem("GOLD", 1, 0)))
        val before = QuestState(dungeonRun = run)
        val after = DungeonRules.step(before, 1, 0, Random(1))
        assertEquals(before.tapRun.gold + 80, after.tapRun.gold)
        assertTrue(fxAt(after, DungeonRules.FX_COIN, 1, 0))
    }

    @Test
    fun warpTrapProducesTeleportFxAtArrival() {
        // The warp trap scans the full MAP_W x MAP_H grid.
        val bigGrid = List(25) { ".".repeat(19) }
        val run = DungeonRun(
            active = true, grid = bigGrid, px = 0, py = 0, hp = 100,
            traps = listOf(FloorTrap("WARP", 1, 0)))
        val after = DungeonRules.step(
            QuestState(dungeonRun = run), 1, 0, Random(1))
        val ev = after.dungeonRun.fx.firstOrNull {
            it.kind == DungeonRules.FX_TELEPORT }
        assertTrue("teleport fx present", ev != null)
        assertEquals(after.dungeonRun.px, ev!!.x)
        assertEquals(after.dungeonRun.py, ev.y)
    }

    @Test
    fun warpOrbProducesTeleportFx() {
        val run = DungeonRun(
            active = true, grid = grid, px = 2, py = 2, hp = 100)
        val after = DungeonRules.useItem(
            QuestState(bagItems = listOf("WARP"),
                dungeonRun = run), "WARP", Random(1))
        assertFalse(after.dungeonRun.active)
        assertTrue(fxAt(after, DungeonRules.FX_TELEPORT, 2, 2))
    }

    @Test
    fun torchUseProducesTorchFx() {
        val run = DungeonRun(
            active = true, grid = grid, px = 2, py = 2, hp = 100)
        val after = DungeonRules.useItem(
            QuestState(bagItems = listOf("TORCH"),
                dungeonRun = run), "TORCH", Random(1))
        assertTrue(after.dungeonRun.torchTurns > 0)
        assertTrue(fxAt(after, DungeonRules.FX_TORCH, 2, 2))
    }

    @Test
    fun altarHealProducesHealFx() {
        val run = DungeonRun(
            active = true, grid = grid, px = 0, py = 0, hp = 50,
            traps = listOf(FloorTrap("ALTAR", 1, 0)))
        val state = QuestState(dungeonRun = run)
        for (seed in 1..100) {
            val after = DungeonRules.step(state, 1, 0, Random(seed))
            if (after.dungeonRun.hp > 50) {
                assertTrue(fxAt(after, DungeonRules.FX_HEAL, 1, 0))
                return
            }
        }
        fail("altar never healed in 100 seeds")
    }
}
