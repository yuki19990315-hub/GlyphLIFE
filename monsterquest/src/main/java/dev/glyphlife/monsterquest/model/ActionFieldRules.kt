package dev.glyphlife.monsterquest.model

import dev.glyphlife.monsterquest.pixel.MonsterBodyType
import java.util.UUID
import kotlin.math.abs
import kotlin.random.Random

/** Plan C trial: portrait real-time action exploration.
 * World units are tiles, y grows down, positions are the feet point.
 * Session-only state (not persisted); rewards and captures write into
 * the shared QuestState so the rest of the game sees them. */
data class ActionRun(
    val started: Boolean = false,
    val x: Float = 2f,
    val y: Float = ActionFieldRules.FLOOR,
    val vy: Float = 0f,
    val grounded: Boolean = true,
    val usedAirJump: Boolean = false,
    val facing: Int = 1,
    val hp: Int = ActionFieldRules.MAX_HP,
    val enemy: WildMonster? = null,
    val enemyHp: Int = 0,
    val enemyX: Float = 15f,
    val enemyDir: Int = -1,
    val attackCooldownMs: Int = 0,
    val hurtCooldownMs: Int = 0,
    val wallHp: Int = 3,
    val wallBroken: Boolean = false,
    val chestTaken: Boolean = false,
    val cleared: Boolean = false,
    val deaths: Int = 0,
    val message: String = "「出撃」でアクション探索開始！ 壊せる壁の先にゴールがある。"
)

data class ActionPlatform(val start: Float, val end: Float, val y: Float)

object ActionFieldRules {
    const val WORLD_W = 30f
    const val FLOOR = 10f
    const val MAX_HP = 100
    const val WALL_X = 26f
    const val GOAL_X = 29f
    const val CHEST_X = 12.5f
    private const val SPEED = 4.4f
    private const val GRAVITY = 20f
    private const val JUMP_V = -8.4f
    private const val ENEMY_PATROL_MIN = 8f
    private const val ENEMY_PATROL_MAX = 21f

    val platforms = listOf(
        ActionPlatform(5f, 9f, 8.4f),
        ActionPlatform(11f, 14f, 6.8f),
        ActionPlatform(19f, 23f, 8.4f)
    )

    private val forms = listOf(
        Triple("モコ", "草", MonsterBodyType.BEAST),
        Triple("フレア", "火", MonsterBodyType.DRAGON),
        Triple("アクア", "水", MonsterBodyType.AQUATIC),
        Triple("ギア", "雷", MonsterBodyType.MECHA),
        Triple("ルーン", "闇", MonsterBodyType.SPIRIT)
    )

    fun playerAttack(state: QuestState): Int =
        5 + state.companion.level + state.attackUpgrade * 2

    fun start(state: QuestState, rng: Random = Random.Default): QuestState {
        val form = forms[rng.nextInt(forms.size)]
        val foe = WildMonster(
            id = UUID.randomUUID().toString(), species = form.first,
            element = form.second, bodyType = form.third.name,
            maxHp = 42, attack = 6, stage = 1,
            originKind = MonsterOrigin.WILD,
            description = "アクション探索の野生モンスター"
        )
        return state.copy(
            actionRun = ActionRun(
                started = true, enemy = foe, enemyHp = foe.maxHp,
                message = form.first + " が現れた！ 弱らせて捕獲もできる。"
            )
        )
    }

    fun jump(state: QuestState): QuestState {
        val r = state.actionRun
        if (!r.started || r.cleared) return state
        if (r.grounded) return state.copy(
            actionRun = r.copy(vy = JUMP_V, grounded = false)
        )
        if (!r.usedAirJump &&
            FieldAbility.FLIGHT in FieldGateRules.teamAbilities(state)
        ) return state.copy(
            actionRun = r.copy(
                vy = JUMP_V * 0.92f, usedAirJump = true,
                message = "空中ジャンプ！（飛行能力）"
            )
        )
        return state
    }

    /** One physics/combat step. move is -1, 0 or 1. */
    fun tick(state: QuestState, move: Int, dtMs: Int): QuestState {
        val r = state.actionRun
        if (!r.started || r.cleared || dtMs <= 0) return state
        val dt = dtMs.coerceAtMost(50) / 1000f
        var run = r.copy(
            attackCooldownMs = (r.attackCooldownMs - dtMs).coerceAtLeast(0),
            hurtCooldownMs = (r.hurtCooldownMs - dtMs).coerceAtLeast(0)
        )
        // Horizontal movement; the smash wall blocks until broken.
        var x = (run.x + move * SPEED * dt).coerceIn(0.5f, WORLD_W - 0.5f)
        if (!run.wallBroken && run.x < WALL_X && x >= WALL_X - 0.4f)
            x = WALL_X - 0.4f
        if (move != 0) run = run.copy(facing = move)
        // Gravity and landing on floor / platforms (falling only).
        var vy = run.vy + GRAVITY * dt
        var y = run.y + vy * dt
        var grounded = false
        if (vy >= 0f) {
            var landing = FLOOR
            for (p in platforms) {
                if (x in p.start..p.end && run.y <= p.y + 0.01f &&
                    y >= p.y
                ) landing = minOf(landing, p.y)
            }
            if (y >= landing) {
                y = landing; vy = 0f; grounded = true
            }
        }
        if (y >= FLOOR) { y = FLOOR; vy = 0f; grounded = true }
        run = run.copy(
            x = x, y = y, vy = vy, grounded = grounded,
            usedAirJump = if (grounded) false else run.usedAirJump
        )
        // Chest on the high platform.
        if (!run.chestTaken && abs(run.x - CHEST_X) < 0.8f &&
            abs(run.y - 6.8f) < 0.3f
        ) {
            run = run.copy(chestTaken = true, message = "宝箱！ +80G")
            return state.copy(
                actionRun = run,
                tapRun = state.tapRun.copy(
                    gold = (state.tapRun.gold + 80).coerceAtMost(999999)
                )
            ).let { tickEnemy(it, run, dt) }
        }
        // Goal.
        if (run.wallBroken && run.x >= GOAL_X) {
            val done = run.copy(cleared = true, message = "ゴール！ 探索クリア +150G / 捕獲玉+1")
            return state.copy(
                actionRun = done,
                captureOrbs = state.captureOrbs + 1,
                tapRun = state.tapRun.copy(
                    gold = (state.tapRun.gold + 150).coerceAtMost(999999)
                )
            )
        }
        return tickEnemy(state, run, dt)
    }

    private fun tickEnemy(state: QuestState, run: ActionRun, dt: Float): QuestState {
        val foe = run.enemy ?: return state.copy(actionRun = run)
        if (run.enemyHp <= 0) return state.copy(actionRun = run)
        var ex = run.enemyX
        var dir = run.enemyDir
        val dx = run.x - ex
        val chasing = abs(dx) < 5.5f && run.y >= FLOOR - 0.5f
        val speed = if (chasing) 2.3f else 1.1f
        if (chasing) dir = if (dx > 0) 1 else -1
        ex += dir * speed * dt
        if (!chasing) {
            if (ex < ENEMY_PATROL_MIN) { ex = ENEMY_PATROL_MIN; dir = 1 }
            if (ex > ENEMY_PATROL_MAX) { ex = ENEMY_PATROL_MAX; dir = -1 }
        }
        ex = ex.coerceIn(1f, WALL_X - 1f)
        var next = run.copy(enemyX = ex, enemyDir = dir)
        // Contact damage.
        if (abs(run.x - ex) < 0.8f && abs(run.y - FLOOR) < 0.6f &&
            next.hurtCooldownMs <= 0
        ) {
            val hp = (next.hp - foe.attack).coerceAtLeast(0)
            next = next.copy(
                hp = hp, hurtCooldownMs = 700,
                message = foe.species + " の体当たり！ HP-" + foe.attack
            )
            if (hp <= 0) {
                next = next.copy(
                    x = 2f, y = FLOOR, vy = 0f, hp = MAX_HP,
                    deaths = next.deaths + 1,
                    message = "やられた… 入口に戻された（HP全回復）"
                )
            }
        }
        return state.copy(actionRun = next)
    }

    fun attack(state: QuestState): QuestState {
        val r = state.actionRun
        if (!r.started || r.cleared || r.attackCooldownMs > 0) return state
        var run = r.copy(attackCooldownMs = 260)
        // Smash wall first when adjacent.
        if (!run.wallBroken && abs(run.x - (WALL_X - 0.4f)) < 1.1f &&
            run.facing > 0
        ) {
            if (FieldAbility.SMASH !in FieldGateRules.teamAbilities(state)) {
                return state.copy(
                    actionRun = run.copy(
                        message = "硬い壁だ。粉砕（岩型・機械型）持ちの仲間が要る"
                    )
                )
            }
            val hp = run.wallHp - 1
            run = if (hp <= 0) run.copy(
                wallHp = 0, wallBroken = true,
                message = "壁を粉砕した！ ゴールはすぐ先だ"
            ) else run.copy(wallHp = hp, message = "壁にヒビ！ あと" + hp + "回")
            return state.copy(actionRun = run)
        }
        val foe = run.enemy ?: return state.copy(actionRun = run)
        if (run.enemyHp <= 0) return state.copy(actionRun = run)
        val inRange = (run.enemyX - run.x) * run.facing in -0.4f..1.7f &&
            abs(run.y - FLOOR) < 1.2f
        if (!inRange) return state.copy(actionRun = run)
        val dmg = playerAttack(state)
        val hp = (run.enemyHp - dmg).coerceAtLeast(0)
        run = run.copy(
            enemyHp = hp,
            enemyX = (run.enemyX + run.facing * 0.5f)
                .coerceIn(1f, WALL_X - 1f),
            message = if (hp <= 0) foe.species + " を倒した！ +40G"
                else foe.species + " に " + dmg + " ダメージ"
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
        val foe = r.enemy ?: return 0
        if (!r.started || r.enemyHp <= 0 || state.captureOrbs <= 0 ||
            state.captures.size >= 100
        ) return 0
        val weakened = (foe.maxHp - r.enemyHp) * 100 / foe.maxHp.coerceAtLeast(1)
        if (weakened < 55) return 0
        return (30 + weakened / 2).coerceIn(30, 90)
    }

    fun capture(state: QuestState, rng: Random = Random.Default): QuestState {
        val r = state.actionRun
        val foe = r.enemy ?: return state
        val chance = captureChance(state)
        if (chance <= 0) return state.copy(
            actionRun = r.copy(message = "もっと弱らせてから捕獲しよう（HP55%以上削る）")
        )
        val spent = state.copy(captureOrbs = state.captureOrbs - 1)
        if (rng.nextInt(100) < chance) {
            val member = TalentRules.awaken(foe.copy(isBoss = false))
            return spent.copy(
                captures = spent.captures + member,
                partyIds = if (spent.partyIds.size < 3)
                    spent.partyIds + member.id else spent.partyIds,
                actionRun = r.copy(
                    enemyHp = 0,
                    message = "捕獲成功！ " + foe.species + " が仲間になった"
                )
            )
        }
        return spent.copy(
            actionRun = r.copy(message = "捕獲失敗（成功率" + chance + "%）")
        )
    }
}
