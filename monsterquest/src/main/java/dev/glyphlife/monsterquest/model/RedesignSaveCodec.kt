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
        val sourceBattleCounts: Map<String, Int> = emptyMap(),
        val heldPartInstances: List<PartInstance> = emptyList(),
        val enemySourceHash: String = "",
        val enemySourceKind: String = "",
        val enemySourceSinceDay: Long = 0L,
        val enemySourceRandom: Boolean = false,
        val huntQuests: List<HuntQuest> = emptyList(),
        val questSeq: Int = 0,
        val eggStepProgress: Int = 0,
        val territories: List<Territory> = emptyList(),
        val wifiBases: List<WifiBase> = emptyList(),
        val rareSpawns: List<RareSpawn> = emptyList(),
        val weatherKind: String = "",
        val weatherFetchedHour: Long = 0L,
        val conditionsHour: Int = -1,
        val hasLastPlace: Boolean = false,
        val lastPlaceLat: Double = 0.0,
        val lastPlaceLon: Double = 0.0,
        val discoveredWeaknesses: Set<String> = emptySet(),
        val battleSpeed: Int = 0,
        val battleTactics: String = "",
        val ownedCharms: Set<String> = emptySet(),
        val equippedCharm: String = "",
        val skillTreeNodes: Set<String> = emptySet(),
        val trialBestScore: Int = 0,
        val trialBestDepth: Int = 0,
        val trialRuns: Int = 0,
        val autoResultMinimal: Boolean = false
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
        .put("slotAffixes", JSONObject().apply {
            body.slotAffixes.forEach { (slot, affixId) ->
                put(slot.name, affixId)
            }
        })
        .put("evolved", body.evolved)
        .put("evolutionName", body.evolutionName)
        .put("slotModes", JSONObject().apply {
            body.slotModes.forEach { (slot, mode) ->
                put(slot.name, mode)
            }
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
            .put("heldPartInstances", JSONArray().apply {
                ready.heldPartInstances.take(500).forEach { inst ->
                    put(JSONObject()
                        .put("id", inst.id)
                        .put("partId", inst.partId)
                        .put("affixId", inst.affixId)
                        .put("source", inst.source))
                }
            })
            .put("enemySourceHash", ready.enemySourceHash)
            .put("enemySourceKind", ready.enemySourceKind)
            .put("enemySourceSinceDay", ready.enemySourceSinceDay)
            .put("enemySourceRandom", ready.enemySourceRandom)
            .put("huntQuests", JSONArray().apply {
                ready.huntQuests.take(HuntQuestRules.BOARD_SIZE)
                    .forEach { q ->
                        put(JSONObject()
                            .put("id", q.id)
                            .put("kind", q.kind)
                            .put("target", q.target)
                            .put("goal", q.goal)
                            .put("progress", q.progress)
                            .put("rewardKind", q.rewardKind)
                            .put("rewardAmount", q.rewardAmount)
                            .put("rewardPartId", q.rewardPartId))
                    }
            })
            .put("questSeq", ready.questSeq)
            .put("eggStepProgress", ready.eggStepProgress)
            .put("territories", JSONArray().apply {
                ready.territories.take(200).forEach { t ->
                    put(JSONObject()
                        .put("cellId", t.cellId)
                        .put("centerLat", t.centerLat)
                        .put("centerLon", t.centerLon)
                        .put("element", t.element)
                        .put("lordSpecies", t.lordSpecies)
                        .put("claimedDay", t.claimedDay)
                        .put("lastClaimHour", t.lastClaimHour)
                        .put("defenseDueDay", t.defenseDueDay))
                }
            })
            .put("wifiBases", JSONArray().apply {
                ready.wifiBases.take(100).forEach { b ->
                    put(JSONObject()
                        .put("hash", b.hash)
                        .put("cellId", b.cellId)
                        .put("lat", b.lat)
                        .put("lon", b.lon)
                        .put("registeredDay", b.registeredDay))
                }
            })
            .put("rareSpawns", JSONArray().apply {
                ready.rareSpawns.take(20).forEach { s ->
                    put(JSONObject()
                        .put("id", s.id)
                        .put("species", s.species)
                        .put("element", s.element)
                        .put("lat", s.lat)
                        .put("lon", s.lon)
                        .put("expiresHour", s.expiresHour)
                        .put("conditionLabel", s.conditionLabel))
                }
            })
            .put("weatherKind", ready.weatherKind)
            .put("weatherFetchedHour", ready.weatherFetchedHour)
            .put("conditionsHour", ready.conditionsHour)
            .put("hasLastPlace", ready.hasLastPlace)
            .put("lastPlaceLat", ready.lastPlaceLat)
            .put("lastPlaceLon", ready.lastPlaceLon)
            .put("discoveredWeaknesses", JSONArray().apply {
                ready.discoveredWeaknesses.take(500)
                    .forEach { put(it) }
            })
            .put("battleSpeed", ready.battleSpeed)
            .put("battleTactics", ready.battleTactics)
            .put("ownedCharms", JSONArray().apply {
                ready.ownedCharms.sorted().forEach { put(it) }
            })
            .put("equippedCharm", ready.equippedCharm)
            .put("skillTreeNodes", JSONArray().apply {
                ready.skillTreeNodes.sorted().forEach { put(it) }
            })
            .put("trialBestScore", ready.trialBestScore)
            .put("trialBestDepth", ready.trialBestDepth)
            .put("trialRuns", ready.trialRuns)
            .put("autoResultMinimal", ready.autoResultMinimal)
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
                        val affixObj = o.optJSONObject("slotAffixes")
                        val slotAffixes = BodySlot.entries
                            .mapNotNull { slot ->
                                val affixId = affixObj
                                    ?.optString(slot.name, "") ?: ""
                                if (slots.containsKey(slot) &&
                                    AffixCatalogue.byId(affixId)
                                        != null)
                                    slot to affixId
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
                            history = history,
                            slotAffixes = slotAffixes,
                            evolved = o.optBoolean("evolved", false),
                            evolutionName = o.optString(
                                "evolutionName", "").take(40),
                            slotModes = BodySlot.entries
                                .mapNotNull { slot ->
                                    val mode = o.optJSONObject(
                                        "slotModes")?.optString(
                                        slot.name, "") ?: ""
                                    if (slots.containsKey(slot) &&
                                        mode == GraftMode.PASSIVE.name)
                                        slot to mode else null
                                }.toMap()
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
        val instances = obj.optJSONArray("heldPartInstances")
            ?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    runCatching {
                        val o = arr.getJSONObject(i)
                        val partId = o.optString("partId", "")
                        if (PartCatalogue.byId(partId) == null) null
                        else PartInstance(
                            id = o.optString("id", "")
                                .ifBlank { "part-loaded-" + i }
                                .take(80),
                            partId = partId,
                            affixId = o.optString("affixId", "")
                                .takeIf {
                                    AffixCatalogue.byId(it) != null
                                } ?: "",
                            source = o.optString("source", "")
                                .take(120))
                    }.getOrNull()
                }.distinctBy { it.id }.take(500)
            } ?: emptyList()
        val quests = obj.optJSONArray("huntQuests")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                runCatching {
                    val o = arr.getJSONObject(i)
                    val kind = o.optString("kind", "")
                    if (kind !in setOf("SPECIES", "BOSS", "BREAK"))
                        null
                    else HuntQuest(
                        id = o.optString("id", "quest-" + i)
                            .take(40),
                        kind = kind,
                        target = o.optString("target", "")
                            .take(40),
                        goal = o.optInt("goal", 1)
                            .coerceIn(1, 999),
                        progress = o.optInt("progress", 0)
                            .coerceIn(0, 999),
                        rewardKind = o.optString(
                            "rewardKind", "GOLD").take(16),
                        rewardAmount = o.optInt(
                            "rewardAmount", 0).coerceIn(0, 999999),
                        rewardPartId = o.optString(
                            "rewardPartId", "").take(40))
                }.getOrNull()
            }.take(HuntQuestRules.BOARD_SIZE)
        } ?: emptyList()
        return Fields(
            ownBodies = bodies,
            ownPartyIds = party,
            heldParts = held,
            eggs = obj.optInt("eggs", 0).coerceIn(0, 999),
            hallOfFameBodies = hall,
            heldPartSources = sources,
            sourceBattleCounts = counts,
            heldPartInstances = instances,
            enemySourceHash = obj.optString(
                "enemySourceHash", "").take(64),
            enemySourceKind = obj.optString(
                "enemySourceKind", "").take(16),
            enemySourceSinceDay = obj.optLong(
                "enemySourceSinceDay", 0L),
            enemySourceRandom = obj.optBoolean(
                "enemySourceRandom", false),
            huntQuests = quests,
            questSeq = obj.optInt("questSeq", 0)
                .coerceIn(0, 999999),
            eggStepProgress = obj.optInt("eggStepProgress", 0)
                .coerceIn(0, Phase2Rules.EGG_HATCH_STEPS),
            territories = obj.optJSONArray("territories")
                ?.let { arr ->
                    (0 until arr.length()).mapNotNull { i ->
                        runCatching {
                            val o = arr.getJSONObject(i)
                            val cellId = o.optString("cellId", "")
                            if (Phase3Rules.cellCenter(cellId)
                                == null) null
                            else Territory(
                                cellId = cellId.take(40),
                                centerLat = o.optDouble(
                                    "centerLat", 0.0)
                                    .coerceIn(-90.0, 90.0),
                                centerLon = o.optDouble(
                                    "centerLon", 0.0)
                                    .coerceIn(-180.0, 180.0),
                                element = o.optString(
                                    "element", "").take(8),
                                lordSpecies = o.optString(
                                    "lordSpecies", "").take(40),
                                claimedDay = o.optLong(
                                    "claimedDay", 0L),
                                lastClaimHour = o.optLong(
                                    "lastClaimHour", 0L),
                                defenseDueDay = o.optLong(
                                    "defenseDueDay", 0L))
                        }.getOrNull()
                    }.distinctBy { it.cellId }.take(200)
                } ?: emptyList(),
            wifiBases = obj.optJSONArray("wifiBases")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    runCatching {
                        val o = arr.getJSONObject(i)
                        val hash = o.optString("hash", "")
                        if (hash.isBlank()) null
                        else WifiBase(
                            hash = hash.take(64),
                            cellId = o.optString("cellId", "")
                                .take(40),
                            lat = o.optDouble("lat", 0.0)
                                .coerceIn(-90.0, 90.0),
                            lon = o.optDouble("lon", 0.0)
                                .coerceIn(-180.0, 180.0),
                            registeredDay = o.optLong(
                                "registeredDay", 0L))
                    }.getOrNull()
                }.distinctBy { it.hash }.take(100)
            } ?: emptyList(),
            rareSpawns = obj.optJSONArray("rareSpawns")
                ?.let { arr ->
                    (0 until arr.length()).mapNotNull { i ->
                        runCatching {
                            val o = arr.getJSONObject(i)
                            val species = o.optString(
                                "species", "")
                            if (SpeciesCatalog.all.none {
                                    it.name == species }) null
                            else RareSpawn(
                                id = o.optString("id", "")
                                    .ifBlank { "rare-loaded-" + i }
                                    .take(80),
                                species = species.take(40),
                                element = o.optString(
                                    "element", "").take(8),
                                lat = o.optDouble("lat", 0.0)
                                    .coerceIn(-90.0, 90.0),
                                lon = o.optDouble("lon", 0.0)
                                    .coerceIn(-180.0, 180.0),
                                expiresHour = o.optLong(
                                    "expiresHour", 0L),
                                conditionLabel = o.optString(
                                    "conditionLabel", "").take(16))
                        }.getOrNull()
                    }.distinctBy { it.id }.take(20)
                } ?: emptyList(),
            weatherKind = obj.optString("weatherKind", "")
                .take(16),
            weatherFetchedHour = obj.optLong(
                "weatherFetchedHour", 0L),
            conditionsHour = obj.optInt("conditionsHour", -1)
                .coerceIn(-1, 23),
            hasLastPlace = obj.optBoolean("hasLastPlace", false),
            lastPlaceLat = obj.optDouble("lastPlaceLat", 0.0)
                .coerceIn(-90.0, 90.0),
            lastPlaceLon = obj.optDouble("lastPlaceLon", 0.0)
                .coerceIn(-180.0, 180.0),
            discoveredWeaknesses =
                obj.optJSONArray("discoveredWeaknesses")
                    ?.let { arr ->
                        (0 until arr.length())
                            .map { arr.optString(it, "").take(64) }
                            .filter { it.contains("|") }
                            .toSet()
                    } ?: emptySet(),
            battleSpeed = obj.optInt("battleSpeed", 0)
                .coerceIn(0, 2),
            battleTactics = obj.optString("battleTactics", "")
                .take(16),
            ownedCharms = obj.optJSONArray("ownedCharms")
                ?.let { arr ->
                    (0 until arr.length())
                        .map { arr.optString(it, "") }
                        .filter {
                            CharmCatalogue.byId(it) != null
                        }.toSet()
                } ?: emptySet(),
            equippedCharm = obj.optString("equippedCharm", "")
                .takeIf { CharmCatalogue.byId(it) != null }
                ?: "",
            skillTreeNodes = obj.optJSONArray("skillTreeNodes")
                ?.let { arr ->
                    (0 until arr.length())
                        .map { arr.optString(it, "") }
                        .filter {
                            SkillTreeCatalogue.byId(it) != null
                        }.toSet()
                } ?: emptySet(),
            trialBestScore = obj.optInt("trialBestScore", 0)
                .coerceIn(0, 999999),
            trialBestDepth = obj.optInt("trialBestDepth", 0)
                .coerceIn(0, 999),
            trialRuns = obj.optInt("trialRuns", 0)
                .coerceIn(0, 999999),
            autoResultMinimal = obj.optBoolean(
                "autoResultMinimal", false)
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
