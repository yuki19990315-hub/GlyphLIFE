package dev.glyphlife.monsterquest.data

import android.content.Context
import dev.glyphlife.monsterquest.model.LifePetState
import org.json.JSONObject

/** Dedicated save to avoid destructive changes to existing QuestStorage JSON. */
class LifePetStorage(context:Context) {
    private val prefs=context.getSharedPreferences("monsterquest_life_v1",Context.MODE_PRIVATE)
    fun load(nowMs:Long):LifePetState {
        val raw=prefs.getString("pet_state",null) ?: return LifePetState(lastUpdatedMs=nowMs)
        return runCatching {
            val o=JSONObject(raw)
            LifePetState(
                lastUpdatedMs=o.optLong("lastUpdatedMs",nowMs).coerceAtLeast(1L),
                experience=o.optInt("experience",0).coerceIn(0,6000),
                elapsedTicks=o.optLong("elapsedTicks",0L).coerceIn(0L,100_000_000L),
                friendship=o.optInt("friendship",30).coerceIn(0,100),
                fullness=o.optInt("fullness",75).coerceIn(0,100),
                energy=o.optInt("energy",80).coerceIn(0,100),
                steps=o.optLong("steps",0).coerceIn(0,10_000_000),
                lastStepCounter=o.optLong("lastStepCounter",-1L),
                expeditions=o.optInt("expeditions",0).coerceIn(0,99999),
                supplies=o.optInt("supplies",3).coerceIn(0,9999),
                message=o.optString("message","おかえり！").take(120)
            )
        }.getOrElse { LifePetState(lastUpdatedMs=nowMs,message="新しい生活を始めよう！") }
    }
    fun save(s:LifePetState) {
        val o=JSONObject().apply {
            put("lastUpdatedMs",s.lastUpdatedMs);put("experience",s.experience);put("elapsedTicks",s.elapsedTicks)
            put("friendship",s.friendship);put("fullness",s.fullness)
            put("energy",s.energy);put("steps",s.steps)
            put("lastStepCounter",s.lastStepCounter)
            put("expeditions",s.expeditions);put("supplies",s.supplies)
            put("message",s.message)
        }
        check(prefs.edit().putString("pet_state",o.toString()).commit()) {
            "生活データを保存できませんでした"
        }
    }
}
