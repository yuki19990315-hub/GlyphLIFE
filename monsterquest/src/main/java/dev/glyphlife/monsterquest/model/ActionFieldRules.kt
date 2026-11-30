package dev.glyphlife.monsterquest.model

import dev.glyphlife.monsterquest.pixel.MonsterBodyType
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/** Plan C improved, top-down ARPG trial (v2 of the action field).
 * Portrait map moved with a D-pad, real-time tap attacks, capture and
 * physical ability gates (smash rock / swim river). World units are
 * tiles on a 13x16 map, y grows down (north is up). Session-only. */
data class ActionEnemy(
    val foe: WildMonster,
    val hp: Int,
    val x: Float,
    val y: Float,
    val dirX: Float = 0f,
    val dirY: Float = 1f,
    val zoneTop: Float,
    val zoneBottom: Float
)

data class ActionRun(
    val started: Boolean = false,
    val x: Float = ActionFieldRules.START_X,
    val y: Float = ActionFieldRules.START_Y,
    val faceX: Float = 0f,
    val faceY: Float = -1f,
    val hp: Int = ActionFieldRules.MAX_HP,
    val enemies: List<ActionEnemy> = emptyList(),
    val attackCooldownMs: Int = 0,
    val hurtCooldownMs: Int = 0,
    val rockHp: Int = 3,
    val rockBroken: Boolean = false,
    val chestTaken: Boolean = false,
    val cleared: Boolean = false,
    val deaths: Int = 0,
    val elapsedMs: Int = 0,
    val message: String = "「出撃」で冒険開始！ 北の祠を目指そう。"
)

object ActionFieldRules {
    const val MAP_W = 13f
    const val MAP_H = 16f
    const val MAX_HP = 100
    const val START_X = 6.5f
    const val START_Y = 14.5f
    const val ROCK_ROW_Y = 8f
    const val ROCK_TILE_X = 6f
    const val RIVER_Y = 4f
    const val GOAL_X = 6.5f
    const val GOAL_Y = 0.8f
    const val CHEST_X = 3.5f
    const val CHEST_Y = 4.5f
    private const val SPEED = 4.2f
    private const val BRIDGE_X0 = 9f
    private const val BRIDGE_X1 = 11f

    /** Decorative solid tiles (trees / boulders): x, y of tile corner. */
    val solids = listOf(
        1f to 12f, 3f to 10f, 10f to 12f, 11f to 10f,
        2f to 6f, 11f to 6f, 4f to 2f, 9f to 2f
    )

    private val forms = listOf(
        Triple("モコ", "草", MonsterBodyType.BEAST),
        Triple("ギア", "雷", MonsterBodyType.MECHA),
        Triple("アクア", "水", MonsterBodyType.AQUATIC),
        Triple("フレア", "火", MonsterBodyType.DRAGON),
        Triple("ルーン", "闇", MonsterBodyType.SPIRIT)
    )

    fun playerAttack(state: QuestState): Int =
        5 + state.companion.level + state.attackUpgrade * 2

    private fun makeFoe(rng: Random, hp: Float, atk: Int): WildMonster {
        val form = forms[rng.nextInt(forms.size)]
        return WildMonster(
            id = UUID.randomUUID().toString(), species = form.first,
            element = form.second, bodyType = form.third.name,
            maxHp = hp.toInt(), attack = atk, stage = 1,
            originKind = MonsterOrigin.WILD,
            description = "フィールドの野生モンスター"
        )
    }

    fun start(state: QuestState, rng: Random = Random.Default): QuestState {
        val south = makeFoe(rng, 42f, 6)
        val mid = makeFoe(rng, 58f, 8)
        return state.copy(
            actionRun = ActionRun(
                started = true,
                enemies = listOf(
                    ActionEnemy(south, south.maxHp, 4f, 12f,
                        zoneTop = 9.5f, zoneBottom = 15.5f),
                    ActionEnemy(mid, mid.maxHp, 8f, 6.5f,
                        zoneTop = 5.4f, zoneBottom = 7.6f)
                ),
                message = "野生モンスターがうろついている。弱らせて捕獲もできる！"
            )
        )
    }

    private fun blocked(
        state: QuestState, run: ActionRun, x: Float, y: Float
    ): Boolean {
        if (x < 0.4f || x > MAP_W - 0.4f || y < 0.4f || y > MAP_H - 0.4f)
            return true
        for ((sx, sy) in solids)
            if (x >= sx && x < sx + 1f && y >= sy && y < sy + 1f) return true
        // Rock row: solid across, one breakable tile.
        if (y >= ROCK_ROW_Y && y < ROCK_ROW_Y + 1f) {
            val isRockTile = x >= ROCK_TILE_X && x < ROCK_TILE_X + 1f
            if (!isRockTile || !run.rockBroken) return true
        }
        // River: solid unless on the bridge or able to swim.
        if (y >= RIVER_Y && y < RIVER_Y + 1f) {
            val onBridge = x >= BRIDGE_X0 && x < BRIDGE_X1
            val chestTile = x >= CHEST_X - 0.5f && x < CHEST_X + 0.5f
            if (!onBridge && !chestTile) {
                if (FieldAbility.SWIM !in
                    FieldGateRules.teamAbilities(state)) return true
            }
            if (chestTile && FieldAbility.SWIM !in
                FieldGateRules.teamAbilities(state)) return true
        }
        return false
    }

    /** One step. mx, my are D-pad input in -1..1. */
    fun tick(state: QuestState, mx: Int, my: Int, dtMs: Int): QuestState {
        val r = state.actionRun
        if (!r.started || r.cleared || dtMs <= 0) return state
        val dt = dtMs.coerceAtMost(50) / 1000f
        var run = r.copy(
            elapsedMs = r.elapsedMs + dtMs,
            attackCooldownMs = (r.attackCooldownMs - dtMs).coerceAtLeast(0),
            hurtCooldownMs = (r.hurtCooldownMs - dtMs).coerceAtLeast(0)
        )
        if (mx != 0 || my != 0) {
            val len = hypot(mx.toFloat(), my.toFloat())
            val dx = mx / len; val dy = my / len
            run = run.copy(faceX = dx, faceY = dy)
            val nx = run.x + dx * SPEED * dt
            val ny = run.y + dy * SPEED * dt
            // Axis-separated collision so walls slide naturally.
            var x = run.x; var y = run.y
            if (!blocked(state, run, nx, y)) x = nx
            if (!blocked(state, run, x, ny)) y = ny
            run = run.copy(x = x, y = y)
        }
        // Chest on the river island (needs SWIM to stand here).
        if (!run.chestTaken &&
            abs(run.x - CHEST_X) < 0.7f && abs(run.y - CHEST_Y) < 0.7f
        ) {
            run = run.copy(chestTaken = true, message = "川の中の宝箱！ +80G")
            return finishTick(state, run, gold = 80)
        }
        // Goal shrine.
        if (abs(run.x - GOAL_X) < 1.1f && run.y < GOAL_Y + 0.9f) {
            val done = run.copy(
                cleared = true, message = "祠に到着！ 探索クリア +150G / 捕獲玉+1"
            )
            return state.copy(
                actionRun = done,
                captureOrbs = state.captureOrbs + 1,
                tapRun = state.tapRun.copy(
                    gold = (state.tapRun.gold + 150).coerceAtMost(999999)
                )
            )
        }
        return finishTick(state, run, gold = 0)
    }

    private fun finishTick(
        state: QuestState, runIn: ActionRun, gold: Int
    ): QuestState {
        var run = runIn
        val dt = 0.033f
        val moved = run.enemies.map { e ->
            if (e.hp <= 0) return@map e
            val dx = run.x - e.x; val dy = run.y - e.y
            val dist = hypot(dx, dy)
            var dirX = e.dirX; var dirY = e.dirY
            val chasing = dist < 4.5f
            if (chasing && dist > 0.01f) { dirX = dx / dist; dirY = dy / dist }
            else if (run.elapsedMs % 2000 < 33) {
                // Pick a new wander heading roughly every 2 seconds.
                val headings = listOf(1f to 0f, -1f to 0f, 0f to 1f, 0f to -1f)
                val h = headings[Math.floorMod(
                    run.elapsedMs / 2000 + e.foe.id.hashCode(), 4)]
                dirX = h.first; dirY = h.second
            }
            val speed = if (chasing) 2.5f else 1.0f
            var nx = e.x + dirX * speed * dt
            var ny = e.y + dirY * speed * dt
            nx = nx.coerceIn(0.6f, MAP_W - 0.6f)
            ny = ny.coerceIn(e.zoneTop, e.zoneBottom)
            if (nx != e.x + dirX * speed * dt) dirX = -dirX
            e.copy(x = nx, y = ny, dirX = dirX, dirY = dirY)
        }
        run = run.copy(enemies = moved)
        // Contact damage from any live enemy.
        val touching = moved.firstOrNull {
            it.hp > 0 && hypot(run.x - it.x, run.y - it.y) < 0.85f
        }
        if (touching != null && run.hurtCooldownMs <= 0) {
            val hp = (run.hp - touching.foe.attack).coerceAtLeast(0)
            run = run.copy(
                hp = hp, hurtCooldownMs = 700,
                message = touching.foe.species + " の体当たり！ HP-" +
                    touching.foe.attack
            )
            if (hp <= 0) {
                run = run.copy(
                    x = START_X, y = START_Y, hp = MAX_HP,
                    deaths = run.deaths + 1,
                    message = "やられた… 南の入口に戻された（HP全回復）"
                )
            }
        }
        var next = state.copy(actionRun = run)
        if (gold > 0) next = next.copy(
            tapRun = next.tapRun.copy(
                gold = (next.tapRun.gold + gold).coerceAtMost(999999)
            )
        )
        return next
    }

    private fun targetEnemy(run: ActionRun): ActionEnemy? =
        run.enemies.filter { it.hp > 0 }.minByOrNull {
            hypot(run.x - it.x, run.y - it.y)
        }?.takeIf { hypot(run.x - it.x, run.y - it.y) < 1.7f }

    fun attack(state: QuestState): QuestState {
        val r = state.actionRun
        if (!r.started || r.cleared || r.attackCooldownMs > 0) return state
        var run = r.copy(attackCooldownMs = 240)
        // Smash rock when facing it from either side.
        val nearRock = abs(run.x - (ROCK_TILE_X + 0.5f)) < 1.2f &&
            abs(run.y - (ROCK_ROW_Y + 0.5f)) < 1.4f
        if (!run.rockBroken && nearRock) {
            if (FieldAbility.SMASH !in FieldGateRules.teamAbilities(state)) {
                return state.copy(
                    actionRun = run.copy(
                        message = "ヒビの入った岩だ。粉砕（岩型・機械型）持ちが要る。" +
                            "南のギアを捕獲すると編成に入る"
                    )
                )
            }
            val hp = run.rockHp - 1
            run = if (hp <= 0) run.copy(
                rockHp = 0, rockBroken = true,
                message = "岩を粉砕した！ 北へ進める"
            ) else run.copy(rockHp = hp, message = "岩にヒビ！ あと" + hp + "回")
            return state.copy(actionRun = run)
        }
        val target = targetEnemy(run) ?: return state.copy(actionRun = run)
        val dmg = playerAttack(state)
        val hp = (target.hp - dmg).coerceAtLeast(0)
        val kx = (target.x + run.faceX * 0.5f).coerceIn(0.6f, MAP_W - 0.6f)
        val ky = (target.y + run.faceY * 0.5f)
            .coerceIn(target.zoneTop, target.zoneBottom)
        val updated = target.copy(hp = hp, x = kx, y = ky)
        run = run.copy(
            enemies = run.enemies.map { if (it === target) updated else it },
            message = if (hp <= 0) target.foe.species + " を倒した！ +40G"
                else target.foe.species + " に " + dmg + " ダメージ"
        )
        var next = state.copy(actionRun = run)
        if (hp <= 0) next = next.copy(
            tapRun = next.tapRun.copy(
                gold = (next.tapRun.gold + 40).coerceAtMost(999999)
            )
        )
        return next
    }

    fun captureChance(state: QuestState): Int {
        val r = state.actionRun
        if (!r.started || state.captureOrbs <= 0 ||
            state.captures.size >= 100) return 0
        val target = targetEnemy(r) ?: return 0
        val weakened = (target.foe.maxHp - target.hp) * 100 /
            target.foe.maxHp.coerceAtLeast(1)
        if (weakened < 55) return 0
        return (30 + weakened / 2).coerceIn(30, 90)
    }

    fun capture(state: QuestState, rng: Random = Random.Default): QuestState {
        val r = state.actionRun
        val chance = captureChance(state)
        if (chance <= 0) return state.copy(
            actionRun = r.copy(
                message = "近くの敵を弱らせてから（HP55%以上削る）捕獲しよう"
            )
        )
        val target = targetEnemy(r)!!
        val spent = state.copy(captureOrbs = state.captureOrbs - 1)
        if (rng.nextInt(100) < chance) {
            val member = TalentRules.awaken(target.foe.copy(isBoss = false))
            return spent.copy(
                captures = spent.captures + member,
                partyIds = if (spent.partyIds.size < 3)
                    spent.partyIds + member.id else spent.partyIds,
                actionRun = r.copy(
                    enemies = r.enemies.map {
                        if (it === target) it.copy(hp = 0) else it
                    },
                    message = "捕獲成功！ " + target.foe.species +
                        " が仲間になった"
                )
            )
        }
        return spent.copy(
            actionRun = r.copy(message = "捕獲失敗（成功率" + chance + "%）")
        )
    }
}
