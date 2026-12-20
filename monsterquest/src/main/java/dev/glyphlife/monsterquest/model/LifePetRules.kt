package dev.glyphlife.monsterquest.model

import java.util.UUID

/**
 * LIFE owns its care progression; the existing QuestState roster remains
 * the source of truth for the captured monsters and their artwork.
 */
/** Each companion has its own care/growth values. Resources and adventure log are shared. */
data class LifeResident(
    val experience:Int=0,
    val elapsedTicks:Long=0L,
    val friendship:Int=30,
    val fullness:Int=75,
    val energy:Int=80,
    val lastPetMs:Long=0L,
    val lastPlayMs:Long=0L,
    val lastTripMs:Long=0L,
    val sleeping:Boolean=false
) {
    companion object {
        fun from(s:LifePetState):LifeResident = LifeResident(
            experience=s.experience,elapsedTicks=s.elapsedTicks,
            friendship=s.friendship,fullness=s.fullness,
            energy=s.energy,lastPetMs=s.lastPetMs,
            lastPlayMs=s.lastPlayMs,lastTripMs=s.lastTripMs,sleeping=s.sleeping)
    }
}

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
    val message: String = "新しい暮らしが始まった！",
    val selectedMonsterId: String = "",
    val residents: Map<String,LifeResident> = emptyMap(),
    val journal: List<String> = emptyList(),
    val lastPetMs: Long = 0L,
    val lastPlayMs: Long = 0L,
    val lastTripMs: Long = 0L,
    val lastRestMs: Long = 0L,
    val eggParentA: String = "",
    val eggParentB: String = "",
    val eggStartedMs: Long = 0L,
    val eggStartSteps: Long = 0L,
    val bornCount: Int = 0,
    val befriended: Int = 0,
    val claimedMeetings: Int = 0,
    val sleeping: Boolean = false
) {
    val level: Int get() = (1 + experience / 120).coerceAtMost(50)
    val growthStage: Int get() = when {
        level >= 24 -> 3
        level >= 8 -> 2
        else -> 1
    }
    val hasEgg: Boolean get() = eggParentA.isNotBlank() && eggParentB.isNotBlank()
    val mood: String get() = when {
        sleeping -> "おやすみ中"
        fullness<20 -> "おなかが空いた"
        energy<20 -> "ねむそう"
        friendship>=75 && fullness>=50 -> "ごきげん"
        else -> "のんびり"
    }
}

object LifePetRules {
    private const val TICK_MS = 600_000L
    private const val MAX_CATCHUP_MS = 86_400_000L
    private const val EGG_MS = 10_800_000L
    private const val EGG_STEPS = 800L

    fun start(nowMs: Long): LifePetState = LifePetState(lastUpdatedMs=nowMs.coerceAtLeast(1L))

    private fun logged(s:LifePetState, text:String): LifePetState =
        s.copy(message=text,journal=(listOf(text)+s.journal).take(12))

    fun advance(current:LifePetState,nowMs:Long):LifePetState {
        if(nowMs<=current.lastUpdatedMs) return current
        if(current.lastUpdatedMs<=0L) return current.copy(lastUpdatedMs=nowMs)
        val gap=nowMs-current.lastUpdatedMs
        val ticks=(gap.coerceAtMost(MAX_CATCHUP_MS)/TICK_MS).toInt()
        if(ticks==0) return current
        val before=current.elapsedTicks
        val after=(before+ticks).coerceAtMost(100_000_000L)
        val hours=((after/6)-(before/6)).toInt()
        val hunger=((after/3)-(before/3)).toInt()
        val events=((after/12)-(before/12)).toInt().coerceAtMost(12)
        val goodCare=current.fullness>=30 && current.friendship>=20
        val earned=ticks*(if(goodCare)3 else 2)
        val supplies=if(goodCare)events*2 else events
        val energyChange=if(current.sleeping)ticks*2 else ((after/2)-(before/2)).toInt()
        val nextTime=if(gap>MAX_CATCHUP_MS)nowMs else current.lastUpdatedMs+ticks*TICK_MS
        val result=current.copy(
            lastUpdatedMs=nextTime,elapsedTicks=after,
            experience=(current.experience+earned).coerceAtMost(6000),
            friendship=(current.friendship-hours).coerceAtLeast(0),
            fullness=(current.fullness-hunger).coerceAtLeast(0),
            energy=(current.energy+energyChange).coerceAtMost(100),
            expeditions=(current.expeditions+events).coerceAtMost(99_999),
            supplies=(current.supplies+supplies).coerceAtMost(9_999)
        )
        return if(events>0) {
            val themes=listOf("光るきのこ","古びた宝箱","珍しい木の実","小さな冒険道具")
            val event=themes[(result.expeditions-1).coerceAtLeast(0)%themes.size]
            logged(result,"ひとりでおでかけして、${event}を発見！素材+${supplies}")
        } else if(result.growthStage>current.growthStage) {
            logged(result,"成長段階が${result.growthStage}になった！")
        } else result
    }

    fun feed(s:LifePetState):LifePetState =
        if(s.supplies<=0) logged(s,"ごはんの材料がないよ")
        else logged(s.copy(supplies=s.supplies-1,
            fullness=(s.fullness+30).coerceAtMost(100),
            friendship=(s.friendship+3).coerceAtMost(100)),"おいしそうにごはんを食べた！")

    fun pet(s:LifePetState,nowMs:Long):LifePetState =
        if(nowMs-s.lastPetMs<120_000L) s.copy(message="いまはゆっくりしているよ")
        else logged(s.copy(lastPetMs=nowMs,
            friendship=(s.friendship+5).coerceAtMost(100)),"なでてもらってごきげん！")

    fun play(s:LifePetState,nowMs:Long):LifePetState = when {
        s.sleeping -> s.copy(message="今はおやすみ中")
        s.energy<15 -> s.copy(message="遊ぶ元気が足りないよ")
        nowMs-s.lastPlayMs<600_000L -> s.copy(message="遊んだばかりだよ")
        else -> logged(s.copy(lastPlayMs=nowMs,
            energy=(s.energy-15).coerceAtLeast(0),
            friendship=(s.friendship+6).coerceAtMost(100),
            experience=(s.experience+12).coerceAtMost(6000)),"いっしょに遊んで経験値+12！")
    }

    /** Brief optional outing makes the first minutes interactive, not a grind. */
    fun shortTrip(s:LifePetState,nowMs:Long):LifePetState = when {
        s.sleeping -> s.copy(message="いまはおやすみ中")
        s.energy<20 -> s.copy(message="おでかけする元気が足りない")
        s.fullness<10 -> s.copy(message="おでかけ前にごはんをあげよう")
        nowMs-s.lastTripMs<300_000L -> s.copy(message="おでかけは5分に1回だよ")
        else -> {
            val discoveries=listOf("森で木の実を拾った","池のそばで光る石を見つけた",
                "草むらで不思議な葉を見つけた","散歩中に古い道具を発見")
            val text=discoveries[s.expeditions%discoveries.size]
            logged(s.copy(lastTripMs=nowMs,
                energy=(s.energy-20).coerceAtLeast(0),
                fullness=(s.fullness-3).coerceAtLeast(0),
                friendship=(s.friendship+1).coerceAtMost(100),
                experience=(s.experience+20).coerceAtMost(6000),
                expeditions=(s.expeditions+1).coerceAtMost(99_999),
                supplies=(s.supplies+1).coerceAtMost(9_999)),
                "${text}！ 素材+1、経験値+20")
        }
    }

    fun toggleSleep(s:LifePetState):LifePetState =
        logged(s.copy(sleeping=!s.sleeping),
            if(s.sleeping)"目を覚まして動き始めた！" else "ベッドでおやすみ…")

    /**
     * Only the selected pet receives care/time XP. This prevents swapping pets
     * from multiplying idle rewards. Stashed creatures retain their progress.
     */
    fun choose(s:LifePetState,id:String):LifePetState {
        require(id.isNotBlank()){"モンスターIDがありません"}
        if(s.selectedMonsterId==id)return s
        if(s.selectedMonsterId.isBlank()) {
            return s.copy(selectedMonsterId=id,
                residents=s.residents+(id to LifeResident.from(s)))
        }
        val records=s.residents+(s.selectedMonsterId to LifeResident.from(s))
        val next=records[id] ?: LifeResident()
        return s.copy(
            selectedMonsterId=id,residents=records,
            experience=next.experience,elapsedTicks=next.elapsedTicks,
            friendship=next.friendship,fullness=next.fullness,
            energy=next.energy,lastPetMs=next.lastPetMs,
            lastPlayMs=next.lastPlayMs,lastTripMs=next.lastTripMs,sleeping=next.sleeping,
            message="新しい仲間と過ごそう！"
        )
    }

    /** TYPE_STEP_COUNTER is cumulative since reboot. The initial sample is a baseline. */
    fun stepCounter(s:LifePetState,raw:Long):LifePetState {
        if(raw<0L)return s
        if(s.lastStepCounter<0 || raw<s.lastStepCounter)
            return s.copy(lastStepCounter=raw)
        val delta=(raw-s.lastStepCounter).coerceAtMost(50_000L)
        if(delta==0L)return s
        val total=(s.steps+delta).coerceAtMost(10_000_000L)
        val xp=((total/20)-(s.steps/20)).toInt().coerceAtLeast(0)
        return s.copy(lastStepCounter=raw,steps=total,
            experience=(s.experience+xp).coerceAtMost(6000),
            energy=(s.energy+xp/5).coerceAtMost(100),
            message=if(xp>0)"一緒に歩いて経験値+${xp}！" else s.message)
    }

    /** Create an egg without consuming the parents; one egg at a time. */
    fun layEgg(s:LifePetState,a:WildMonster,b:WildMonster,nowMs:Long):LifePetState {
        require(a.id!=b.id && !a.isBoss && !b.isBoss){"異なる通常モンスターを2体選ぼう"}
        require(!s.hasEgg){"育てている卵があるよ"}
        require(s.supplies>=6){"卵を育てる素材が6個必要"}
        return logged(s.copy(supplies=s.supplies-6,
            eggParentA=a.id,eggParentB=b.id,eggStartedMs=nowMs,
            eggStartSteps=s.steps),"2体の特徴を受け継ぐ卵が生まれた！")
    }

    fun eggProgress(s:LifePetState,nowMs:Long):Float {
        if(!s.hasEgg)return 0f
        val time=(nowMs-s.eggStartedMs).coerceAtLeast(0L).toDouble()/EGG_MS
        val walk=(s.steps-s.eggStartSteps).coerceAtLeast(0L).toDouble()/EGG_STEPS
        return (time+walk).coerceIn(0.0,1.0).toFloat()
    }

    fun eggReady(s:LifePetState,nowMs:Long):Boolean =
        s.hasEgg && eggProgress(s,nowMs)>=1f

    fun hatchling(s:LifePetState,a:WildMonster,b:WildMonster):WildMonster {
        require(s.hasEgg && a.id==s.eggParentA && b.id==s.eggParentB)
        val base=FusionRules.preview(a,b)
        // Stable egg identity prevents duplicate births after a crash between saves.
        val childId=UUID.nameUUIDFromBytes(
            "life-egg-v1|${s.eggParentA}|${s.eggParentB}|${s.eggStartedMs}"
                .toByteArray(Charsets.UTF_8)).toString()
        return TalentRules.awaken(base.copy(
            id=childId,
            species="子・${a.species.take(4)}×${b.species.take(4)}",
            stage=1,level=1,xp=0,victories=0,
            designSeed="life-egg-${a.id}-${b.id}-${s.eggStartedMs}",
            originKind="LIFE_EGG",
            originConditions="LIFE 卵：親 ${a.species} / ${b.species}",
            description="2体の親から生まれた新しいモンスター。"
        ))
    }

    /** Every three outings/expeditions can reveal a new resident. */
    fun meetingAvailable(s:LifePetState):Boolean =
        s.expeditions/3 > s.claimedMeetings

    fun nextMeeting(s:LifePetState):Int =
        s.claimedMeetings+1

    fun befriend(s:LifePetState,visitor:WildMonster):LifePetState {
        require(meetingAvailable(s)){"まだ新しいモンスターとは出会っていない"}
        require(s.supplies>=3){"仲良くなるには素材が3つ必要"}
        require(!visitor.isBoss){"特別なボスは迎えられません"}
        val updated=s.copy(
            supplies=s.supplies-3,
            claimedMeetings=s.claimedMeetings+1,
            befriended=(s.befriended+1).coerceAtMost(9999)
        )
        return logged(choose(updated,visitor.id),
            "${visitor.species}が仲間になった！")
    }

    fun cancelMissingParents(s:LifePetState):LifePetState =
        if(!s.hasEgg)s else logged(s.copy(
            eggParentA="",eggParentB="",eggStartedMs=0L,eggStartSteps=0L,
            supplies=(s.supplies+3).coerceAtMost(9999)),
            "親がいなくなったため孵化を中止。素材を3個返却したよ")

    fun finishHatch(s:LifePetState,newborn:WildMonster):LifePetState {
        val done=s.copy(eggParentA="",eggParentB="",eggStartedMs=0L,
            eggStartSteps=0L,bornCount=(s.bornCount+1).coerceAtMost(9999))
        return logged(choose(done,newborn.id),
            "${newborn.species}が卵から生まれた！")
    }
}
