package dev.glyphlife.monsterquest.data

import android.content.Context
import dev.glyphlife.monsterquest.model.LifePetState
import org.json.JSONArray
import org.json.JSONObject

/**
 * Version-tolerant LIFE save. Existing QuestStorage is never modified by this
 * class. Legacy v6.1 properties are loaded without resetting elapsed progress.
 */
class LifePetStorage(context:Context) {
    private val prefs=context.getSharedPreferences("monsterquest_life_v1",Context.MODE_PRIVATE)

    fun load(nowMs:Long):LifePetState {
        val raw=prefs.getString("pet_state",null)
            ?: return LifePetState(lastUpdatedMs=nowMs)
        return runCatching {
            val o=JSONObject(raw)
            val events=o.optJSONArray("journal") ?: JSONArray()
            val journal=buildList {
                for(i in 0 until minOf(events.length(),12)) {
                    val text=events.optString(i,"").take(160)
                    if(text.isNotBlank())add(text)
                }
            }
            LifePetState(
                lastUpdatedMs=o.optLong("lastUpdatedMs",nowMs).coerceAtLeast(1L),
                experience=o.optInt("experience",0).coerceIn(0,6000),
                elapsedTicks=o.optLong("elapsedTicks",0L).coerceIn(0L,100_000_000L),
                friendship=o.optInt("friendship",30).coerceIn(0,100),
                fullness=o.optInt("fullness",75).coerceIn(0,100),
                energy=o.optInt("energy",80).coerceIn(0,100),
                steps=o.optLong("steps",0L).coerceIn(0L,10_000_000L),
                lastStepCounter=o.optLong("lastStepCounter",-1L),
                expeditions=o.optInt("expeditions",0).coerceIn(0,99999),
                supplies=o.optInt("supplies",3).coerceIn(0,9999),
                message=o.optString("message","おかえり！").take(160),
                selectedMonsterId=o.optString("selectedMonsterId","").take(80),
                journal=journal,
                lastPetMs=o.optLong("lastPetMs",0L).coerceAtLeast(0L),
                lastPlayMs=o.optLong("lastPlayMs",0L).coerceAtLeast(0L),
                lastRestMs=o.optLong("lastRestMs",0L).coerceAtLeast(0L),
                eggParentA=o.optString("eggParentA","").take(80),
                eggParentB=o.optString("eggParentB","").take(80),
                eggStartedMs=o.optLong("eggStartedMs",0L).coerceAtLeast(0L),
                eggStartSteps=o.optLong("eggStartSteps",0L).coerceAtLeast(0L),
                bornCount=o.optInt("bornCount",0).coerceIn(0,9999),
                sleeping=o.optBoolean("sleeping",false)
            )
        }.getOrElse {
            // Invalid/partial records must not crash startup; leave the
            // corrupt original untouched to allow external diagnostics.
            LifePetState(lastUpdatedMs=nowMs,message="育成記録の一部を読み取れませんでした")
        }
    }

    fun save(s:LifePetState) {
        val o=JSONObject().apply {
            put("schemaVersion",2)
            put("lastUpdatedMs",s.lastUpdatedMs)
            put("experience",s.experience)
            put("elapsedTicks",s.elapsedTicks)
            put("friendship",s.friendship)
            put("fullness",s.fullness)
            put("energy",s.energy)
            put("steps",s.steps)
            put("lastStepCounter",s.lastStepCounter)
            put("expeditions",s.expeditions)
            put("supplies",s.supplies)
            put("message",s.message.take(160))
            put("selectedMonsterId",s.selectedMonsterId)
            put("journal",JSONArray(s.journal.take(12)))
            put("lastPetMs",s.lastPetMs)
            put("lastPlayMs",s.lastPlayMs)
            put("lastRestMs",s.lastRestMs)
            put("eggParentA",s.eggParentA)
            put("eggParentB",s.eggParentB)
            put("eggStartedMs",s.eggStartedMs)
            put("eggStartSteps",s.eggStartSteps)
            put("bornCount",s.bornCount)
            put("sleeping",s.sleeping)
        }
        check(prefs.edit().putString("pet_state",o.toString()).commit()) {
            "生活データの保存に失敗しました"
        }
    }
}
