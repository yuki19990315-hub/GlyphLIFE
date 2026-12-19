package dev.glyphlife.monsterquest.model

import org.json.JSONArray
import org.json.JSONObject

/** JSON codec for redesign Phase-1 fields, separated from
 *  QuestStorage so round-trip and old-save behaviour are
 *  unit-testable without Android. All reads are opt-style:
 *  a save written before the redesign simply has no
 *  "redesign" object and loads with one starter body. */
object RedesignSaveCodec {
    data class Fields(
        val ownBodies: List<OwnMonster>,
        val ownPartyIds: List<String>,
        val heldParts: Map<String, Int>,
        val eggs: Int
    )

    fun encode(state: QuestState): JSONObject {
        val ready = OwnMonsterRules.ensure(state)
        return JSONObject()
            .put("ownBodies", JSONArray().apply {
                ready.ownBodies.take(100).forEach { body ->
                    put(JSONObject()
                        .put("id", body.id)
                        .put("name", body.name)
                        .put("baseSpecies", body.baseSpecies)
                        .put("level", body.level)
                        .put("xp", body.xp)
                        .put("slots", JSONObject().apply {
                            body.slots.forEach { (slot, partId) ->
                                put(slot.name, partId)
                            }
                        }))
                }
            })
            .put("ownPartyIds", JSONArray().apply {
                ready.ownPartyIds.take(OwnMonsterRules.PARTY_MAX)
                    .forEach { put(it) }
            })
            .put("heldParts", JSONObject().apply {
                ready.heldParts.forEach { (id, count) ->
                    put(id, count)
                }
            })
            .put("eggs", ready.eggs)
    }

    fun decode(root: JSONObject, companion: Companion): Fields {
        val obj = root.optJSONObject("redesign")
            ?: return starterFields(companion)
        val bodies = obj.optJSONArray("ownBodies")?.let { array ->
            (0 until array.length()).mapNotNull { i ->
                runCatching {
                    val o = array.getJSONObject(i)
                    val id = o.optString("id", "")
                    if (id.isBlank()) null
                    else {
                        val slotsObj = o.optJSONObject("slots")
                        val slots = BodySlot.entries.mapNotNull { slot ->
                            val partId = slotsObj
                                ?.optString(slot.name, "") ?: ""
                            if (PartCatalogue.byId(partId)?.slot == slot)
                                slot to partId
                            else null
                        }.toMap()
                        OwnMonster(
                            id = id.take(80),
                            name = o.optString("name", "")
                                .ifBlank { "モコ" }.take(16),
                            baseSpecies = o.optString(
                                "baseSpecies", "スライム"),
                            level = o.optInt("level", 1)
                                .coerceIn(1, GrowthRules.LEVEL_CAP),
                            xp = o.optInt("xp", 0).coerceAtLeast(0),
                            slots = slots
                        )
                    }
                }.getOrNull()
            }.distinctBy { it.id }.take(100)
        } ?: emptyList()
        if (bodies.isEmpty()) return starterFields(companion)
        val ids = bodies.map { it.id }.toSet()
        var party = obj.optJSONArray("ownPartyIds")?.let { array ->
            (0 until array.length())
                .map { array.optString(it) }
                .filter { it in ids }
                .distinct()
                .take(OwnMonsterRules.PARTY_MAX)
        } ?: emptyList()
        if (party.isEmpty()) party = listOf(bodies.first().id)
        val held = obj.optJSONObject("heldParts")?.let { parts ->
            parts.keys().asSequence()
                .filter { PartCatalogue.byId(it) != null }
                .associateWith {
                    parts.optInt(it, 0).coerceIn(0, 999)
                }
                .filterValues { it > 0 }
        } ?: emptyMap()
        return Fields(
            ownBodies = bodies,
            ownPartyIds = party,
            heldParts = held,
            eggs = obj.optInt("eggs", 0).coerceIn(0, 999)
        )
    }

    private fun starterFields(companion: Companion): Fields {
        val starter = OwnMonsterRules.starter(
            companion.name, companion.species)
        return Fields(
            ownBodies = listOf(starter),
            ownPartyIds = listOf(starter.id),
            heldParts = emptyMap(),
            eggs = 0
        )
    }
}
