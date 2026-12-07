package dev.glyphlife.monsterquest.model

/**
 * Opt-in passive companion loop. Independent of QuestState so existing saves,
 * fusion, captures and progression remain untouched.
 *
 * There is no background execution: all elapsed-time rewards are calculated
 * when the app is next opened. The catch-up window is capped at 24 hours.
 */
data class LifePetState(
    val lastUpdatedMs: Long = 0L,
    val experience: Int = 0,
    val elapsedTicks: Long = 0L,
    val friendship: Int = 30,
    val fullness: Int = 75,
    val energy: Int = 80,
    val steps: Long = 0L,
    val lastStepCounter: Long = -1L,
    val expeditions: Int = 0,
    val supplies: Int = 3,
    val message: String = "新しい暮らしが始まった！"
) {
    val level: Int get() = (1 + experience / 120).coerceAtMost(50)
    val growthStage: Int get() = when {
        level >= 24 -> 3
        level >= 8 -> 2
        else -> 1
    }
}

object LifePetRules {
    private const val TEN_MINUTES_MS = 600_000L
    private const val MAX_CATCHUP_MS = 86_400_000L

    fun start(nowMs: Long): LifePetState = LifePetState(lastUpdatedMs=nowMs.coerceAtLeast(1L))

    /** Offline catch-up. No assumed walking, exercise or sensor activity. */
    fun advance(current: LifePetState, nowMs: Long): LifePetState {
        if(nowMs <= current.lastUpdatedMs) return current
        if(current.lastUpdatedMs <= 0L) return current.copy(lastUpdatedMs=nowMs)
        val elapsed = (nowMs-current.lastUpdatedMs).coerceAtMost(MAX_CATCHUP_MS)
        val ticks = (elapsed/TEN_MINUTES_MS).toInt()
        if(ticks==0) return current
        val priorTicks=current.elapsedTicks
        val newTicks=(priorTicks+ticks).coerceAtMost(100_000_000L)
        val hours=(newTicks/6-priorTicks/6).toInt()
        val meals=(newTicks/3-priorTicks/3).toInt()
        val finds=(newTicks/12-priorTicks/12).toInt().coerceAtMost(12)
        val nextMs = if(nowMs-current.lastUpdatedMs > MAX_CATCHUP_MS) nowMs
            else current.lastUpdatedMs + ticks*TEN_MINUTES_MS
        return current.copy(
            lastUpdatedMs=nextMs,elapsedTicks=newTicks,
            experience=(current.experience + ticks*2).coerceAtMost(6000),
            friendship=(current.friendship - hours).coerceAtLeast(0),
            fullness=(current.fullness - meals).coerceAtLeast(0),
            energy=(current.energy + ticks/2).coerceAtMost(100),
            expeditions=(current.expeditions + finds).coerceAtMost(99999),
            supplies=(current.supplies + finds).coerceAtMost(9999),
            message=if(finds>0) "留守中に自分で冒険して、素材を${finds}個見つけた！"
                else "留守中も少しずつ成長した"
        )
    }

    fun feed(s:LifePetState):LifePetState =
        if(s.supplies<=0) s.copy(message="ごはんの素材がないよ")
        else s.copy(supplies=s.supplies-1,
            fullness=(s.fullness+25).coerceAtMost(100),
            friendship=(s.friendship+2).coerceAtMost(100),
            message="ごはんをおいしそうに食べた！")

    fun pet(s:LifePetState):LifePetState =
        s.copy(friendship=(s.friendship+4).coerceAtMost(100),
            message="なでてもらってうれしそう！")

    /** TYPE_STEP_COUNTER is cumulative since reboot; first reading is baseline. */
    fun stepCounter(s:LifePetState, raw:Long):LifePetState {
        if(raw<0L) return s
        if(s.lastStepCounter<0L || raw<s.lastStepCounter)
            return s.copy(lastStepCounter=raw, message="歩数センサーの基準値を設定した")
        val delta=(raw-s.lastStepCounter).coerceAtMost(50_000L)
        if(delta==0L) return s
        val nextTotal=(s.steps+delta).coerceAtMost(10_000_000L)
        val gained=((nextTotal/20)-(s.steps/20)).toInt().coerceAtLeast(0)
        return s.copy(lastStepCounter=raw,steps=nextTotal,
            experience=(s.experience+gained).coerceAtMost(6000),
            energy=(s.energy+gained/5).coerceAtMost(100),
            message=if(gained>0) "一緒に歩いて経験値+${gained}！" else s.message)
    }
}
