package dev.glyphlife.monsterquest.data

import android.content.Context
import dev.glyphlife.monsterquest.model.LifePetState
import dev.glyphlife.monsterquest.model.LifeResident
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
            val savedProfiles=o.optJSONObject("residents")
            val records=mutableMapOf<String,LifeResident>()
            if(savedProfiles!=null) {
                val keys=savedProfiles.keys()
                while(keys.hasNext() && records.size<120) {
                    val id=keys.next()
                    val r=savedProfiles.optJSONObject(id) ?: continue
                    if(id.length !in 1..80)continue
                    records[id]=LifeResident(
                        experience=r.optInt("experience",0).coerceIn(0,6000),
                        elapsedTicks=r.optLong("elapsedTicks",0L).coerceIn(0L,100_000_000L),
                        friendship=r.optInt("friendship",30).coerceIn(0,100),
                        fullness=r.optInt("fullness",75).coerceIn(0,100),
                        energy=r.optInt("energy",80).coerceIn(0,100),
                        lastPetMs=r.optLong("lastPetMs",0L).coerceAtLeast(0L),
                        lastPlayMs=r.optLong("lastPlayMs",0L).coerceAtLeast(0L),
                        lastTripMs=r.optLong("lastTripMs",0L).coerceAtLeast(0L),
                        sleeping=r.optBoolean("sleeping",false)
                    )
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
                residents=records,
                journal=journal,
                lastPetMs=o.optLong("lastPetMs",0L).coerceAtLeast(0L),
                lastPlayMs=o.optLong("lastPlayMs",0L).coerceAtLeast(0L),
                lastTripMs=o.optLong("lastTripMs",0L).coerceAtLeast(0L),
                lastRestMs=o.optLong("lastRestMs",0L).coerceAtLeast(0L),
                eggParentA=o.optString("eggParentA","").take(80),
                eggParentB=o.optString("eggParentB","").take(80),
                eggStartedMs=o.optLong("eggStartedMs",0L).coerceAtLeast(0L),
                eggStartSteps=o.optLong("eggStartSteps",0L).coerceAtLeast(0L),
                bornCount=o.optInt("bornCount",0).coerceIn(0,9999),
                befriended=o.optInt("befriended",0).coerceIn(0,9999),
                claimedMeetings=o.optInt("claimedMeetings",0).coerceIn(0,999999),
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
            put("schemaVersion",5)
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
            val profiles=s.residents.toMutableMap()
            if(s.selectedMonsterId.isNotBlank())
                profiles[s.selectedMonsterId]=LifeResident.from(s)
            val records=JSONObject()
            profiles.entries.toList().takeLast(120).forEach { (id,r) ->
                records.put(id,JSONObject().apply {
                    put("experience",r.experience)
                    put("elapsedTicks",r.elapsedTicks)
                    put("friendship",r.friendship)
                    put("fullness",r.fullness)
                    put("energy",r.energy)
                    put("lastPetMs",r.lastPetMs)
                    put("lastPlayMs",r.lastPlayMs)
                    put("lastTripMs",r.lastTripMs)
                    put("sleeping",r.sleeping)
                })
            }
            put("residents",records)
            put("journal",JSONArray(s.journal.take(12)))
            put("lastPetMs",s.lastPetMs)
            put("lastPlayMs",s.lastPlayMs)
            put("lastTripMs",s.lastTripMs)
            put("lastRestMs",s.lastRestMs)
            put("eggParentA",s.eggParentA)
            put("eggParentB",s.eggParentB)
            put("eggStartedMs",s.eggStartedMs)
            put("eggStartSteps",s.eggStartSteps)
            put("bornCount",s.bornCount)
            put("befriended",s.befriended)
            put("claimedMeetings",s.claimedMeetings)
            put("sleeping",s.sleeping)
        }
        check(prefs.edit().putString("pet_state",o.toString()).commit()) {
            "生活データの保存に失敗しました"
        }
    }
}
