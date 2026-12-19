package dev.glyphlife.monsterquest.model

import org.json.JSONArray
import org.json.JSONObject

/** JSON codec for redesign fields, separated from QuestStorage
 *  so round-trip and old-save behaviour are unit-testable
 *  without Android. All reads are opt-style: a save written
 *  before the redesign simply has no "redesign" object and
 *  loads with one starter body. Fields added by the eight
 *  extra ideas (aptitude, proficiency, history, hall of fame,
 *  part sources, source battle counts) all default cleanly. */
object RedesignSaveCodec {
    data class Fields(
        val ownBodies: List<OwnMonster>,
        val ownPartyIds: List<String>,
        val heldParts: Map<String, Int>,
        val eggs: Int,
        val hallOfFameBodies: List<OwnMonster> = emptyList(),
        val heldPartSources: Map<String, String> = emptyMap(),
        val sourceBattleCounts: Map<String, Int> = emptyMap()
    )

    private fun bodyJson(body: OwnMonster): JSONObject = JSONObject()
        .put("id", body.id)
        .put("name", body.name)
        .put("baseSpecies", body.baseSpecies)
        .put("level", body.level)
        .put("xp", body.xp)
        .put("slots", JSONObject().apply {
            body.slots.forEach { (slot, partId) -> put(slot.name, partId) }
        })
        .put("aptitude", JSONObject()
            .put("growthType", body.aptitude.growthType)
            .put("affinityElement", body.aptitude.affinityElement)
            .put("shiny", body.aptitude.shiny))
        .put("proficiency", JSONObject().apply {
            body.proficiency.forEach { (id, uses) -> put(id, uses) }
        })
        .put("history", JSONArray().apply {
            body.history.takeLast(100).forEach { event ->
                put(JSONObject()
                    .put("kind", event.kind)
                    .put("date", event.date)
                    .put("detail", event.detail)
                    .put("place", event.place))
            }
        })

    fun encode(state: QuestState): JSONObject {
        val ready = OwnMonsterRules.ensure(state)
        return JSONObject()
            .put("ownBodies", JSONArray().apply {
                ready.ownBodies.take(100).forEach { put(bodyJson(it)) }
            })
            .put("ownPartyIds", JSONArray().apply {
                ready.ownPartyIds.take(OwnMonsterRules.PARTY_MAX)
                    .forEach { put(it) }
            })
            .put("heldParts", JSONObject().apply {
                ready.heldParts.forEach { (id, count) -> put(id, count) }
            })
            .put("eggs", ready.eggs)
            .put("hallOfFameBodies", JSONArray().apply {
                ready.hallOfFameBodies.take(100)
                    .forEach { put(bodyJson(it)) }
            })
            .put("heldPartSources", JSONObject().apply {
                ready.heldPartSources.forEach { (id, source) ->
                    put(id, source)
                }
            })
            .put("sourceBattleCounts", JSONObject().apply {
                ready.sourceBattleCounts.forEach { (key, count) ->
                    put(key, count)
                }
            })
    }

    private fun bodiesFrom(array: JSONArray?): List<OwnMonster> =
        array?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                runCatching {
                    val o = arr.getJSONObject(i)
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
                        val apt = o.optJSONObject("aptitude")
                        val profObj = o.optJSONObject("proficiency")
                        val proficiency = profObj?.keys()?.asSequence()
                            ?.filter { PartCatalogue.byId(it) != null }
                            ?.associateWith {
                                profObj.optInt(it, 0).coerceIn(0, 9999)
                            } ?: emptyMap()
                        val history = o.optJSONArray("history")?.let { h ->
                            (0 until h.length()).mapNotNull { j ->
                                runCatching {
                                    val e = h.getJSONObject(j)
                                    BodyHistoryEvent(
                                        kind = e.optString("kind", "")
                                            .take(32),
                                        date = e.optString("date", "")
                                            .take(32),
                                        detail = e.optString("detail", "")
                                            .take(200),
                                        place = e.optString("place", "")
                                            .take(64))
                                }.getOrNull()
                            }.takeLast(100)
                        } ?: emptyList()
                        OwnMonster(
                            id = id.take(80),
                            name = o.optString("name", "")
                                .ifBlank { "モコ" }.take(16),
                            baseSpecies = o.optString(
                                "baseSpecies", "スライム"),
                            level = o.optInt("level", 1)
                                .coerceIn(1, GrowthRules.LEVEL_CAP),
                            xp = o.optInt("xp", 0).coerceAtLeast(0),
                            slots = slots,
                            aptitude = Aptitude(
                                growthType = apt?.optString(
                                    "growthType", "BALANCED")
                                    ?: "BALANCED",
                                affinityElement = apt?.optString(
                                    "affinityElement", "草") ?: "草",
                                shiny = apt?.optBoolean(
                                    "shiny", false) ?: false),
                            proficiency = proficiency,
                            history = history
                        )
                    }
                }.getOrNull()
            }.distinctBy { it.id }.take(100)
        } ?: emptyList()

    fun decode(root: JSONObject, companion: Companion): Fields {
        val obj = root.optJSONObject("redesign")
            ?: return starterFields(companion)
        val bodies = bodiesFrom(obj.optJSONArray("ownBodies"))
        val hall = bodiesFrom(obj.optJSONArray("hallOfFameBodies"))
        if (bodies.isEmpty() && hall.isEmpty())
            return starterFields(companion)
        val ids = bodies.map { it.id }.toSet()
        var party = obj.optJSONArray("ownPartyIds")?.let { array ->
            (0 until array.length())
                .map { array.optString(it) }
                .filter { it in ids }
                .distinct()
                .take(OwnMonsterRules.PARTY_MAX)
        } ?: emptyList()
        if (party.isEmpty() && bodies.isNotEmpty())
            party = listOf(bodies.first().id)
        val held = obj.optJSONObject("heldParts")?.let { parts ->
            parts.keys().asSequence()
                .filter { PartCatalogue.byId(it) != null }
                .associateWith {
                    parts.optInt(it, 0).coerceIn(0, 999)
                }
                .filterValues { it > 0 }
        } ?: emptyMap()
        val sources = obj.optJSONObject("heldPartSources")
            ?.let { src ->
                src.keys().asSequence()
                    .filter { it in held }
                    .associateWith { src.optString(it, "").take(120) }
                    .filterValues { it.isNotBlank() }
            } ?: emptyMap()
        val counts = obj.optJSONObject("sourceBattleCounts")
            ?.let { c ->
                c.keys().asSequence()
                    .associateWith {
                        c.optInt(it, 0).coerceIn(0, 999999)
                    }
                    .filterValues { it > 0 }
            } ?: emptyMap()
        return Fields(
            ownBodies = bodies,
            ownPartyIds = party,
            heldParts = held,
            eggs = obj.optInt("eggs", 0).coerceIn(0, 999),
            hallOfFameBodies = hall,
            heldPartSources = sources,
            sourceBattleCounts = counts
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
