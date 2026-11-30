package dev.glyphlife.monsterquest.model

import dev.glyphlife.monsterquest.pixel.MonsterBodyType
import java.util.UUID
import kotlin.math.abs
import kotlin.random.Random

/** Mystery-dungeon style core (the game's main mode).
 * Grid movement, one tile per turn; after every player action all
 * enemies act once. Town functions are shortcut panels, not a place:
 * party editing, house storage, and shops that unlock as the deepest
 * dungeon floor grows. The run itself is session-only; bag, storage
 * and maxDepth persist. */
data class DungeonEnemy(
    val foe: WildMonster, val hp: Int, val x: Int, val y: Int
)

data class FloorItem(val kind: String, val x: Int, val y: Int)

data class DungeonRun(
    val active: Boolean = false,
    val depth: Int = 1,
    val grid: List<String> = emptyList(),
    val px: Int = 1,
    val py: Int = 1,
    val faceX: Int = 0,
    val faceY: Int = 1,
    val hp: Int = DungeonRules.MAX_HP,
    val attackBonus: Int = 0,
    val enemies: List<DungeonEnemy> = emptyList(),
    val items: List<FloorItem> = emptyList(),
    val message: String = "",
    val log: List<String> = emptyList()
)

object DungeonRules {
    const val MAX_HP = 100
    const val BAG_CAP = 12
    const val STORAGE_CAP = 40
    const val MAP_W = 19
    const val MAP_H = 25
    const val ITEM_SHOP_DEPTH = 2
    const val WEAPON_SHOP_DEPTH = 4

    val ITEM_KINDS = setOf("POTION", "POWER", "WARP")

    fun itemLabel(kind: String): String = when (kind) {
        "POTION" -> "回復薬"
        "POWER" -> "ちからのタネ"
        "WARP" -> "帰還のオーブ"
        else -> kind
    }

    fun itemPrice(kind: String): Int = when (kind) {
        "POTION" -> 30
        "POWER" -> 80
        "WARP" -> 50
        else -> 0
    }

    fun weaponPrice(state: QuestState): Int = 150 + state.attackUpgrade * 100

    fun playerAttack(state: QuestState): Int =
        5 + state.companion.level + state.attackUpgrade * 2 +
            state.dungeonRun.attackBonus

    // ------------------------------------------------------------ floors

    private val forms = listOf(
        Triple("モコ", "草", MonsterBodyType.BEAST),
        Triple("フレア", "火", MonsterBodyType.DRAGON),
        Triple("アクア", "水", MonsterBodyType.AQUATIC),
        Triple("ギア", "雷", MonsterBodyType.MECHA),
        Triple("ルーン", "闇", MonsterBodyType.SPIRIT),
        Triple("ライゼル", "雷", MonsterBodyType.BEAST)
    )

    private fun makeFoe(rng: Random, depth: Int): WildMonster {
        val form = forms[rng.nextInt(forms.size)]
        return WildMonster(
            id = UUID.randomUUID().toString(), species = form.first,
            element = form.second, bodyType = form.third.name,
            maxHp = 30 + depth * 7, attack = 5 + depth, stage = 1,
            originKind = MonsterOrigin.WILD,
            description = "ダンジョンの野生モンスター"
        )
    }

    private fun genFloor(depth: Int, rng: Random): DungeonRun {
        val g = Array(MAP_H) { CharArray(MAP_W) { '#' } }
        data class Room(val x: Int, val y: Int, val w: Int, val h: Int) {
            val cx get() = x + w / 2
            val cy get() = y + h / 2
        }
        val rooms = mutableListOf<Room>()
        var attempts = 0
        while (rooms.size < 6 && attempts < 60) {
            attempts++
            val w = rng.nextInt(4, 8); val h = rng.nextInt(4, 7)
            val x = rng.nextInt(1, MAP_W - w - 1)
            val y = rng.nextInt(1, MAP_H - h - 1)
            val r = Room(x, y, w, h)
            if (rooms.any {
                x < it.x + it.w + 1 && x + w + 1 > it.x &&
                    y < it.y + it.h + 1 && y + h + 1 > it.y
            }) continue
            rooms += r
        }
        if (rooms.size < 2) {
            rooms.clear(); rooms += Room(2, 2, 8, 8); rooms += Room(10, 15, 7, 7)
        }
        for (r in rooms) for (yy in r.y until r.y + r.h)
            for (xx in r.x until r.x + r.w) g[yy][xx] = '.'
        fun carveH(x0: Int, x1: Int, y: Int) {
            for (x in minOf(x0, x1)..maxOf(x0, x1)) g[y][x] = '.'
        }
        fun carveV(y0: Int, y1: Int, x: Int) {
            for (y in minOf(y0, y1)..maxOf(y0, y1)) g[y][x] = '.'
        }
        for (i in 1 until rooms.size) {
            val a = rooms[i - 1]; val b = rooms[i]
            if (rng.nextBoolean()) {
                carveH(a.cx, b.cx, a.cy); carveV(a.cy, b.cy, b.cx)
            } else {
                carveV(a.cy, b.cy, a.cx); carveH(a.cx, b.cx, b.cy)
            }
        }
        val start = rooms.first(); val goal = rooms.last()
        g[goal.cy][goal.cx] = '>'
        val grid = g.map { String(it) }
        fun freeCell(far: Boolean): Pair<Int, Int>? {
            repeat(40) {
                val x = rng.nextInt(1, MAP_W - 1)
                val y = rng.nextInt(1, MAP_H - 1)
                if (g[y][x] != '.') return@repeat
                val d = abs(x - start.cx) + abs(y - start.cy)
                if (far && d < 7) return@repeat
                return x to y
            }
            return null
        }
        val enemies = (0 until (3 + depth).coerceAtMost(8)).mapNotNull {
            val c = freeCell(true) ?: return@mapNotNull null
            val foe = makeFoe(rng, depth)
            DungeonEnemy(foe, foe.maxHp, c.first, c.second)
        }
        val kinds = listOf("POTION", "POTION", "POWER", "WARP")
        val items = (0 until rng.nextInt(2, 4)).mapNotNull {
            val c = freeCell(false) ?: return@mapNotNull null
            FloorItem(kinds[rng.nextInt(kinds.size)], c.first, c.second)
        }
        return DungeonRun(
            active = true, depth = depth, grid = grid,
            px = start.cx, py = start.cy,
            enemies = enemies, items = items,
            message = "B" + depth + "F に降りた",
            log = listOf("B" + depth + "F に降りた")
        )
    }

    fun walkable(run: DungeonRun, x: Int, y: Int): Boolean =
        y in run.grid.indices && x in 0 until MAP_W &&
            run.grid[y][x] != '#'

    fun start(state: QuestState, rng: Random = Random.Default): QuestState {
        val floor = genFloor(1, rng)
        return state.copy(
            dungeonRun = floor.copy(
                message = "ダンジョンに入った！ 階段（▼）を探そう",
                log = listOf("ダンジョンに入った！ 階段（▼）を探そう")
            ),
            maxDepth = maxOf(state.maxDepth, 1)
        )
    }

    // ------------------------------------------------------------ turns

    private fun say(run: DungeonRun, msg: String): DungeonRun = run.copy(
        message = msg, log = (run.log + msg).takeLast(4)
    )

    private fun enemiesAct(state: QuestState, runIn: DungeonRun,
        rng: Random): QuestState {
        var run = runIn
        val moved = mutableListOf<DungeonEnemy>()
        for (e in run.enemies) {
            if (e.hp <= 0) { moved += e; continue }
            val dx = run.px - e.x; val dy = run.py - e.y
            val dist = abs(dx) + abs(dy)
            if (dist == 1) {
                val hp = (run.hp - e.foe.attack).coerceAtLeast(0)
                run = say(run.copy(hp = hp),
                    e.foe.species + " の攻撃！ HP-" + e.foe.attack)
                moved += e
                if (hp <= 0) {
                    val dead = say(run.copy(active = false),
                        "やられた… 街に戻った")
                    return state.copy(dungeonRun = dead)
                }
                continue
            }
            var ne = e
            if (dist <= 7 || rng.nextInt(4) == 0) {
                val options = if (dist <= 7) {
                    if (abs(dx) >= abs(dy))
                        listOf(intArrayOf(sign(dx), 0), intArrayOf(0, sign(dy)))
                    else
                        listOf(intArrayOf(0, sign(dy)), intArrayOf(sign(dx), 0))
                } else {
                    listOf(
                        intArrayOf(1, 0), intArrayOf(-1, 0),
                        intArrayOf(0, 1), intArrayOf(0, -1)
                    ).shuffled(rng)
                }
                for (o in options) {
                    if (o[0] == 0 && o[1] == 0) continue
                    val nx = e.x + o[0]; val ny = e.y + o[1]
                    if (!walkable(run, nx, ny)) continue
                    if (nx == run.px && ny == run.py) continue
                    if (moved.any { it.hp > 0 && it.x == nx && it.y == ny })
                        continue
                    if (run.enemies.any {
                        it.hp > 0 && it !== e && it.x == nx && it.y == ny &&
                            it !in moved
                    }) continue
                    ne = e.copy(x = nx, y = ny); break
                }
            }
            moved += ne
        }
        return state.copy(dungeonRun = run.copy(enemies = moved))
    }

    private fun sign(v: Int): Int = when {
        v > 0 -> 1; v < 0 -> -1; else -> 0
    }

    private fun strike(state: QuestState, runIn: DungeonRun,
        target: DungeonEnemy, rng: Random): QuestState {
        val dmg = playerAttack(state)
        val hp = (target.hp - dmg).coerceAtLeast(0)
        var run = runIn.copy(enemies = runIn.enemies.map {
            if (it === target) it.copy(hp = hp) else it
        })
        run = if (hp <= 0) say(run, target.foe.species + " を倒した！ +30G")
            else say(run, target.foe.species + " に " + dmg + " ダメージ")
        var next = state.copy(dungeonRun = run)
        if (hp <= 0) next = next.copy(
            tapRun = next.tapRun.copy(
                gold = (next.tapRun.gold + 30).coerceAtMost(999999)
            )
        )
        return enemiesAct(next, next.dungeonRun, rng)
    }

    /** Move one tile (or attack the enemy standing there). One turn. */
    fun step(state: QuestState, dx: Int, dy: Int,
        rng: Random = Random.Default): QuestState {
        val run = state.dungeonRun
        if (!run.active || (dx == 0 && dy == 0)) return state
        val faced = run.copy(faceX = dx, faceY = dy)
        val tx = run.px + dx; val ty = run.py + dy
        val foe = faced.enemies.firstOrNull {
            it.hp > 0 && it.x == tx && it.y == ty
        }
        if (foe != null) return strike(state, faced, foe, rng)
        if (!walkable(faced, tx, ty)) {
            return state.copy(dungeonRun = say(faced, "壁がある"))
        }
        var moved = faced.copy(px = tx, py = ty)
        // Stairs: descend (no enemy turn on the new floor).
        if (moved.grid[ty][tx] == '>') {
            val floor = genFloor(moved.depth + 1, rng)
            val next = moved.copy(
                depth = moved.depth + 1, grid = floor.grid,
                px = floor.px, py = floor.py,
                enemies = floor.enemies, items = floor.items
            )
            return state.copy(
                dungeonRun = say(next, "B" + next.depth + "F に降りた"),
                maxDepth = maxOf(state.maxDepth, next.depth)
            )
        }
        // Item pickup.
        val item = moved.items.firstOrNull { it.x == tx && it.y == ty }
        var next = state.copy(dungeonRun = moved)
        if (item != null) {
            if (next.bagItems.size < BAG_CAP) {
                next = next.copy(
                    bagItems = next.bagItems + item.kind,
                    dungeonRun = say(
                        moved.copy(items = moved.items - item),
                        itemLabel(item.kind) + " を拾った")
                )
            } else {
                next = next.copy(dungeonRun = say(moved, "バッグがいっぱいだ"))
            }
        }
        return enemiesAct(next, next.dungeonRun, rng)
    }

    /** Attack the enemy in the faced cell. One turn. */
    fun attack(state: QuestState, rng: Random = Random.Default): QuestState {
        val run = state.dungeonRun
        if (!run.active) return state
        val target = run.enemies.firstOrNull {
            it.hp > 0 && it.x == run.px + run.faceX &&
                it.y == run.py + run.faceY
        } ?: run.enemies.firstOrNull {
            it.hp > 0 && abs(it.x - run.px) + abs(it.y - run.py) == 1
        } ?: return state.copy(dungeonRun = say(run, "近くに敵がいない"))
        return strike(state, run, target, rng)
    }

    fun waitTurn(state: QuestState, rng: Random = Random.Default): QuestState {
        if (!state.dungeonRun.active) return state
        return enemiesAct(state, state.dungeonRun, rng)
    }

    fun useItem(state: QuestState, kind: String,
        rng: Random = Random.Default): QuestState {
        val run = state.dungeonRun
        if (!run.active || kind !in state.bagItems) return state
        val bag = state.bagItems.toMutableList().apply { remove(kind) }
        val base = state.copy(bagItems = bag)
        return when (kind) {
            "WARP" -> base.copy(
                dungeonRun = say(run.copy(active = false),
                    "帰還のオーブ！ 街に戻った")
            )
            "POTION" -> {
                val healed = base.copy(
                    dungeonRun = say(
                        run.copy(hp = (run.hp + 50).coerceAtMost(MAX_HP)),
                        "回復薬！ HP+50")
                )
                enemiesAct(healed, healed.dungeonRun, rng)
            }
            "POWER" -> {
                val buffed = base.copy(
                    dungeonRun = say(
                        run.copy(attackBonus = run.attackBonus + 3),
                        "ちからのタネ！ この冒険中 攻撃+3")
                )
                enemiesAct(buffed, buffed.dungeonRun, rng)
            }
            else -> state
        }
    }

    fun giveUp(state: QuestState): QuestState {
        if (!state.dungeonRun.active) return state
        return state.copy(
            dungeonRun = say(state.dungeonRun.copy(active = false),
                "冒険をあきらめて街に戻った")
        )
    }

    // ------------------------------------------------------------ capture

    private fun adjacentEnemy(run: DungeonRun): DungeonEnemy? =
        run.enemies.filter { it.hp > 0 }.minByOrNull {
            abs(it.x - run.px) + abs(it.y - run.py)
        }?.takeIf { abs(it.x - run.px) + abs(it.y - run.py) == 1 }

    fun captureChance(state: QuestState): Int {
        val run = state.dungeonRun
        if (!run.active || state.captureOrbs <= 0 ||
            state.captures.size >= 100) return 0
        val target = adjacentEnemy(run) ?: return 0
        val weakened = (target.foe.maxHp - target.hp) * 100 /
            target.foe.maxHp.coerceAtLeast(1)
        if (weakened < 55) return 0
        return (30 + weakened / 2).coerceIn(30, 90)
    }

    fun capture(state: QuestState, rng: Random = Random.Default): QuestState {
        val run = state.dungeonRun
        val chance = captureChance(state)
        if (chance <= 0) return state.copy(
            dungeonRun = say(run, "隣の敵を弱らせてから（55%以上）捕獲しよう")
        )
        val target = adjacentEnemy(run)!!
        val spent = state.copy(captureOrbs = state.captureOrbs - 1)
        if (rng.nextInt(100) < chance) {
            val member = TalentRules.awaken(target.foe.copy(isBoss = false))
            val joined = spent.copy(
                captures = spent.captures + member,
                partyIds = if (spent.partyIds.size < 3)
                    spent.partyIds + member.id else spent.partyIds,
                dungeonRun = say(
                    run.copy(enemies = run.enemies.map {
                        if (it === target) it.copy(hp = 0) else it
                    }),
                    "捕獲成功！ " + target.foe.species + " が仲間になった")
            )
            return enemiesAct(joined, joined.dungeonRun, rng)
        }
        val failed = spent.copy(
            dungeonRun = say(run, "捕獲失敗（成功率" + chance + "%）")
        )
        return enemiesAct(failed, failed.dungeonRun, rng)
    }

    // ------------------------------------------------------------ town

    fun toggleParty(state: QuestState, monsterId: String): QuestState {
        if (state.captures.none { it.id == monsterId }) return state
        return if (monsterId in state.partyIds) {
            state.copy(partyIds = state.partyIds - monsterId)
        } else if (state.partyIds.size < 3) {
            state.copy(partyIds = state.partyIds + monsterId)
        } else state
    }

    fun moveToStorage(state: QuestState, kind: String): QuestState {
        if (kind !in state.bagItems ||
            state.storageItems.size >= STORAGE_CAP) return state
        return state.copy(
            bagItems = state.bagItems.toMutableList()
                .apply { remove(kind) },
            storageItems = state.storageItems + kind
        )
    }

    fun moveToBag(state: QuestState, kind: String): QuestState {
        if (kind !in state.storageItems ||
            state.bagItems.size >= BAG_CAP) return state
        return state.copy(
            storageItems = state.storageItems.toMutableList()
                .apply { remove(kind) },
            bagItems = state.bagItems + kind
        )
    }

    fun buyItem(state: QuestState, kind: String): QuestState {
        if (state.maxDepth < ITEM_SHOP_DEPTH) return state
        val price = itemPrice(kind)
        if (price <= 0 || state.tapRun.gold < price ||
            state.bagItems.size >= BAG_CAP) return state
        return state.copy(
            tapRun = state.tapRun.copy(gold = state.tapRun.gold - price),
            bagItems = state.bagItems + kind
        )
    }

    fun buyWeapon(state: QuestState): QuestState {
        if (state.maxDepth < WEAPON_SHOP_DEPTH) return state
        val price = weaponPrice(state)
        if (state.tapRun.gold < price ||
            state.attackUpgrade >= GrowthRules.UPGRADE_CAP) return state
        return state.copy(
            tapRun = state.tapRun.copy(gold = state.tapRun.gold - price),
            attackUpgrade = state.attackUpgrade + 1
        )
    }
}
