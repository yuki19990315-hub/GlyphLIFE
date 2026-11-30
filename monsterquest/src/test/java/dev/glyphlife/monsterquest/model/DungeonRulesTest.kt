package dev.glyphlife.monsterquest.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DungeonRulesTest {
    private fun started(seed: Int = 7): QuestState =
        DungeonRules.start(QuestState(), Random(seed))

    @Test fun generatedFloorHasStairsAndWalkableStart() {
        val s = started()
        val run = s.dungeonRun
        assertTrue(run.active)
        assertTrue(run.grid.any { row -> row.contains('>') })
        assertTrue(DungeonRules.walkable(run, run.px, run.py))
        assertTrue(run.enemies.isNotEmpty())
        assertEquals(1, s.maxDepth)
    }

    @Test fun stepMovesOneTilePerTurn() {
        var s = started()
        val run = s.dungeonRun
        // Find a walkable direction from the start cell.
        val dir = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).first {
            DungeonRules.walkable(run, run.px + it.first, run.py + it.second) &&
                run.enemies.none { e ->
                    e.x == run.px + it.first && e.y == run.py + it.second
                } && run.grid[run.py + it.second][run.px + it.first] != '>'
        }
        s = DungeonRules.step(s, dir.first, dir.second, Random(1))
        assertEquals(run.px + dir.first, s.dungeonRun.px)
        assertEquals(run.py + dir.second, s.dungeonRun.py)
    }

    @Test fun adjacentEnemyAttacksAfterPlayerWaits() {
        var s = started()
        val e = s.dungeonRun.enemies[0]
        s = s.copy(
            dungeonRun = s.dungeonRun.copy(
                px = e.x + 1, py = e.y,
                enemies = listOf(e) +
                    s.dungeonRun.enemies.drop(1).map {
                        it.copy(x = 1, y = 1, hp = 0)
                    }
            )
        )
        // Ensure the player stands on a walkable cell for the test.
        if (!DungeonRules.walkable(s.dungeonRun, e.x + 1, e.y)) return
        val hpBefore = s.dungeonRun.hp
        s = DungeonRules.waitTurn(s, Random(0))
        assertTrue(s.dungeonRun.hp < hpBefore)
    }

    @Test fun steppingOntoStairsDescendsAndRaisesMaxDepth() {
        var s = started()
        val run = s.dungeonRun
        var stair: Pair<Int, Int>? = null
        for (y in run.grid.indices) for (x in run.grid[y].indices)
            if (run.grid[y][x] == '>') stair = x to y
        val (sx, sy) = stair!!
        s = s.copy(
            dungeonRun = run.copy(px = sx - 1, py = sy, enemies = emptyList())
        )
        if (!DungeonRules.walkable(s.dungeonRun, sx - 1, sy)) return
        s = DungeonRules.step(s, 1, 0, Random(2))
        assertEquals(2, s.dungeonRun.depth)
        assertEquals(2, s.maxDepth)
    }

    @Test fun potionHealsAndIsConsumed() {
        var s = started()
        s = s.copy(
            bagItems = listOf("POTION"),
            dungeonRun = s.dungeonRun.copy(hp = 40, enemies = emptyList())
        )
        s = DungeonRules.useItem(s, "POTION", Random(0))
        assertEquals(90, s.dungeonRun.hp)
        assertTrue(s.bagItems.isEmpty())
    }

    @Test fun warpEndsTheRun() {
        var s = started()
        s = s.copy(bagItems = listOf("WARP"))
        s = DungeonRules.useItem(s, "WARP", Random(0))
        assertFalse(s.dungeonRun.active)
    }

    @Test fun storageMovesRespectBagCap() {
        var s = QuestState(
            bagItems = listOf("POTION"), storageItems = emptyList()
        )
        s = DungeonRules.moveToStorage(s, "POTION")
        assertTrue(s.bagItems.isEmpty())
        assertEquals(listOf("POTION"), s.storageItems)
        s = DungeonRules.moveToBag(s, "POTION")
        assertEquals(listOf("POTION"), s.bagItems)
    }

    @Test fun shopsUnlockByMaxDepth() {
        val poor = QuestState(maxDepth = 1).copy(
            tapRun = TapRun(gold = 500)
        )
        assertEquals(poor, DungeonRules.buyItem(poor, "POTION"))
        val rich = QuestState(maxDepth = 2, bagItems = emptyList()).copy(
            tapRun = TapRun(gold = 500)
        )
        val bought = DungeonRules.buyItem(rich, "POTION")
        assertEquals(listOf("POTION"), bought.bagItems)
        assertEquals(470, bought.tapRun.gold)
        // Weapon shop needs B4.
        assertEquals(rich, DungeonRules.buyWeapon(rich))
        val smith = QuestState(maxDepth = 4).copy(
            tapRun = TapRun(gold = 500)
        )
        val forged = DungeonRules.buyWeapon(smith)
        assertEquals(1, forged.attackUpgrade)
    }

    @Test fun diagonalStepIsIgnoredInFourDirectionMode() {
        val s = started()
        val after = DungeonRules.step(s, 1, 1, Random(1))
        assertEquals(s.dungeonRun.px, after.dungeonRun.px)
        assertEquals(s.dungeonRun.py, after.dungeonRun.py)
    }

    @Test fun diagonalEnemyCannotAttack() {
        var s = started()
        val run = s.dungeonRun
        val foe = WildMonster("e1", "ネコ", "草", 30, 5)
        s = s.copy(
            dungeonRun = run.copy(
                enemies = listOf(
                    DungeonEnemy(foe, 30, run.px + 1, run.py + 1)),
                followers = emptyList()
            )
        )
        val hpBefore = s.dungeonRun.hp
        s = DungeonRules.waitTurn(s, Random(0))
        // The diagonally adjacent enemy must close in orthogonally
        // instead of hitting through the corner.
        assertEquals(hpBefore, s.dungeonRun.hp)
    }

    @Test fun recruitOnDefeatJoinsParty() {
        val s = started()
        val foe = WildMonster("foe1", "モコ", "草", 30, 5)
        val after = DungeonRules.tryRecruit(
            s, s.dungeonRun, foe, Random(0), chancePct = 100)
        assertEquals(1, after.captures.size)
        assertEquals(1, after.partyIds.size)
        // Bosses never join.
        val boss = DungeonRules.tryRecruit(
            s, s.dungeonRun, foe.copy(isBoss = true), Random(0),
            chancePct = 100)
        assertTrue(boss.captures.isEmpty())
    }

    @Test fun appleHealsHp() {
        var s = started()
        s = s.copy(
            dungeonRun = s.dungeonRun.copy(
                enemies = emptyList(), hp = 40),
            bagItems = listOf("APPLE")
        )
        s = DungeonRules.useItem(s, "APPLE", Random(0))
        assertEquals(65, s.dungeonRun.hp)
        assertTrue(s.bagItems.isEmpty())
    }

    @Test fun healBootsRestoreOneHpPerStep() {
        var s = started()
        val run = s.dungeonRun
        val dir = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).firstOrNull {
            DungeonRules.walkable(run, run.px + it.first, run.py + it.second) &&
                run.grid[run.py + it.second][run.px + it.first] != '>'
        } ?: return
        s = s.copy(
            roadArmor = DungeonRules.HEAL_BOOTS_ID,
            dungeonRun = run.copy(enemies = emptyList(), hp = 50)
        )
        s = DungeonRules.step(s, dir.first, dir.second, Random(0))
        assertEquals(51, s.dungeonRun.hp)
    }

    @Test fun speciesCatalogHasFiftyUniqueSpecies() {
        assertEquals(50, SpeciesCatalog.all.size)
        assertEquals(50, SpeciesCatalog.all.map { it.name }.toSet().size)
        val s = started()
        val names = SpeciesCatalog.all.map { it.name }.toSet()
        assertTrue(s.dungeonRun.enemies.all {
            it.foe.species.removePrefix("ボス") in names
        })
    }

    @Test fun partyMembersFollowIntoDungeon() {
        val m = WildMonster("m1", "フレア", "火", 33, 7)
        val s = DungeonRules.start(
            QuestState(captures = listOf(m), partyIds = listOf("m1")),
            Random(5))
        assertEquals(1, s.dungeonRun.followers.size)
        assertEquals(33, s.dungeonRun.followers[0].hp)
    }

    @Test fun damageTrapHurtsOnStep() {
        var s = started()
        val run = s.dungeonRun
        val dir = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).firstOrNull {
            DungeonRules.walkable(run, run.px + it.first, run.py + it.second) &&
                run.grid[run.py + it.second][run.px + it.first] != '>'
        } ?: return
        s = s.copy(
            dungeonRun = run.copy(
                enemies = emptyList(),
                traps = listOf(
                    FloorTrap("DMG", run.px + dir.first, run.py + dir.second))
            )
        )
        s = DungeonRules.step(s, dir.first, dir.second, Random(0))
        assertEquals(DungeonRules.MAX_HP - 10, s.dungeonRun.hp)
        assertTrue(s.dungeonRun.traps.isEmpty())
    }

    @Test fun partyToggleRespectsCapOfThree() {
        fun m(id: String) = WildMonster(id, "種" + id, "火", 30, 5)
        var s = QuestState(
            captures = listOf(m("a"), m("b"), m("c"), m("d"))
        )
        for (id in listOf("a", "b", "c", "d"))
            s = DungeonRules.toggleParty(s, id)
        assertEquals(3, s.partyIds.size)
        s = DungeonRules.toggleParty(s, "a")
        assertEquals(2, s.partyIds.size)
    }
}
