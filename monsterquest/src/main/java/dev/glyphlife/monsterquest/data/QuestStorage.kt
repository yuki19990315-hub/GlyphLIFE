package dev.glyphlife.monsterquest.data

import android.content.Context
import dev.glyphlife.monsterquest.model.*
import org.json.JSONArray
import org.json.JSONObject

/** A small local JSON save for the standalone Monster Quest MVP. */
class QuestStorage(context: Context) {
    private val prefs = context.getSharedPreferences("monsterquest_v41_clean", Context.MODE_PRIVATE)

    private fun grantStarterCrystal(state: QuestState): QuestState {
        // This migration is persistent. Never refill the stone each time the
        // player reopens the game or spends their last crystal.
        if (prefs.getBoolean("starter_crystal_v1_granted", false) ||
            !StarterSummonGift.eligible(state)) return state
        val withGift = state.copy(summonStones = 1)
        save(withGift, synchronous = true)
        check(prefs.edit().putBoolean("starter_crystal_v1_granted", true).commit()) {
            "初回召喚結晶の付与記録を保存できません"
        }
        return withGift
    }

    fun load(): QuestState {
        val raw = prefs.getString("session", null)
        if (raw == null) return grantStarterCrystal(QuestRules.start(Companion()))
        return runCatching {
            val obj = JSONObject(raw)
            val p = obj.getJSONObject("companion")
            val pet = Companion(
                id = p.getString("id"), name = p.getString("name"),
                species = p.getString("species"), element = p.getString("element"),
                level = p.getInt("level"), glyph = p.getString("glyph"),
                importedFromGlyphLife = p.optBoolean("imported", false),
                extraSkillId = p.optString("extraSkillId",""),
                statSlots = readStatSlots(p.optJSONArray("statSlots")),
                skillChoice = p.optInt("skillChoice", 0).coerceIn(0, 1)
            ).let(TalentRules::awaken)
            val wallsArray = obj.getJSONArray("walls")
            val walls = (0 until wallsArray.length()).map { wallsArray.getInt(it) }.toSet()
            val capturesArray = obj.getJSONArray("captures")
            val captures = (0 until capturesArray.length()).map {
                TalentRules.awaken(wildFromJson(capturesArray.getJSONObject(it)))
            }
            val ownedGear=(obj.optJSONArray("roadGearOwned")?.let { arr ->
                (0 until arr.length()).mapNotNull { index ->
                    arr.optString(index).takeIf { RoadGearRules.spec(it)!=null }
                }.toSet()
            } ?: emptySet())+RoadGearRules.starterOwned
            // Named magic stones: spell records first — the bag
            // filter below only keeps "STONE_NAMED:<id>" entries
            // whose record exists, and records not referenced by
            // the bag or the box are pruned.
            val namedStonesRaw = obj.optJSONArray("namedStones")?.let { a ->
                (0 until a.length()).mapNotNull { i ->
                    runCatching {
                        val o = a.getJSONObject(i)
                        val id = o.optString("id", "")
                        val el = o.optString("element", "")
                        val form = o.optString("form", "")
                        if (id.isBlank() || el !in NamingMagic.ELEMENTS ||
                            form !in NamingMagic.FORMS) null
                        else NamedStone(id, SpellData(
                            name = o.optString("name", "").take(24),
                            dictVersion = o.optInt("dict",
                                NamingMagic.DICT_VERSION)
                                .coerceIn(1, 99),
                            element = el, form = form,
                            effects = o.optJSONArray("effects")
                                ?.let { e ->
                                    (0 until e.length())
                                        .map { e.optString(it) }
                                        .filter {
                                            it in NamingMagic.EFFECTS_ALL
                                        }.toSet()
                                } ?: emptySet(),
                            power = o.optInt("power", 1)
                                .coerceIn(1, 999),
                            range = o.optInt("range", 1)
                                .coerceIn(1, 9)))
                    }.getOrNull()
                }.distinctBy { it.id }.take(40)
            } ?: emptyList()
            val namedIds = namedStonesRaw.map { it.id }.toSet()
            val bagLoaded = obj.optJSONArray("bagItems")?.let { a ->
                (0 until a.length()).map { a.optString(it) }
                    .filter {
                        DungeonRules.isPersistableItem(it, namedIds)
                    }.take(40)
            } ?: listOf("POTION", "POTION")
            val storageLoaded = obj.optJSONArray("storageItems")?.let { a ->
                (0 until a.length()).map { a.optString(it) }
                    .filter {
                        DungeonRules.isPersistableItem(it, namedIds)
                    }.take(60)
            } ?: emptyList()
            val namedLoaded = namedStonesRaw.filter { ns ->
                (bagLoaded + storageLoaded).any {
                    it == DungeonRules.namedKind(ns.id) }
            }
            // Redesign Phase 1 fields; absent in old saves,
            // which load with one starter body.
            val redesign = RedesignSaveCodec.decode(obj, pet)
            QuestState(
                companion = pet,
                roadGearOwned = ownedGear,
                roadWeapon = obj.optString("roadWeapon",RoadGearRules.STARTER_WEAPON)
                    .takeIf { RoadGearRules.spec(it)?.slot==RoadGearSlot.WEAPON &&
                        it in ownedGear }
                    ?: RoadGearRules.STARTER_WEAPON,
                roadArmor = obj.optString("roadArmor",RoadGearRules.STARTER_ARMOR)
                    .takeIf { RoadGearRules.spec(it)?.slot==RoadGearSlot.ARMOR &&
                        it in ownedGear }
                    ?: RoadGearRules.STARTER_ARMOR,
                challenge = obj.optJSONObject("challenge")?.let(::readChallenge)
                    ?: ChallengeState(),
                bossRelics = obj.optJSONArray("bossRelics")?.let { arr ->
                    (0 until arr.length()).mapNotNull { index ->
                        runCatching {
                            val item=arr.getJSONObject(index)
                            val id=item.optString("id","")
                            val kind=item.optString("kind","")
                            if(id.isBlank() || RelicRules.spec(kind)==null) null
                            else BossRelic(id,kind,
                                item.optString("source","").take(80),
                                item.optInt("floor",1).coerceIn(1,999))
                        }.getOrNull()
                    }.distinctBy{it.id}.take(RelicRules.INVENTORY_LIMIT)
                } ?: emptyList(),
                relicEquipment = readRelicAssignments(obj),
                relicDryBosses = obj.optInt("relicDryBosses",0)
                    .coerceIn(0,RelicRules.PITY_LIMIT-1),
                companionXp = obj.optInt("companionXp",0).coerceIn(0,10000),
                attackUpgrade = obj.optInt("attackUpgrade",0).coerceIn(0,GrowthRules.UPGRADE_CAP),
                defenseUpgrade = obj.optInt("defenseUpgrade",0).coerceIn(0,GrowthRules.UPGRADE_CAP),
                bossWins = obj.optInt("bossWins",0).coerceIn(0,999999),
                achievementsClaimed = obj.optJSONArray("achievementsClaimed")?.let { array ->
                    (0 until array.length()).map { array.optString(it) }.toSet()
                        .intersect(GrowthRules.achievements.map { it.id }.toSet())
                } ?: emptySet(),
                room = obj.getInt("room").coerceIn(1, QuestRules.ROOM_COUNT),
                position = obj.getInt("position").coerceIn(0, 15),
                walls = walls,
                enemy = obj.optJSONObject("enemy")?.let(::wildFromJson),
                enemyHp = obj.optInt("enemyHp", 0).coerceAtLeast(0),
                playerHp = obj.getInt("playerHp").coerceIn(0, 200),
                potions = obj.optInt("potions", 2).coerceIn(0, 99),
                supportUsedInBattle = obj.optBoolean("supportUsedInBattle", false),
                inBattle = obj.optBoolean("inBattle", false),
                roomCleared = obj.optBoolean("roomCleared", false),
                completed = obj.optBoolean("completed", false),
                captures = captures.take(100),
                favoriteMonsterIds = obj.optJSONArray("favoriteMonsterIds")?.let{ a ->
                    (0 until minOf(a.length(),100)).mapNotNull{i->
                        a.optString(i).takeIf{id->captures.any{it.id==id}}
                    }.toSet()
                } ?: emptySet(),
                defeated = obj.optInt("defeated", 0).coerceIn(0, 999999),
                earnedXp = obj.optInt("earnedXp", 0).coerceIn(0, 100),
                earnedHappiness = obj.optInt("earnedHappiness", 0).coerceIn(0, 20),
                rewardEventId = obj.optString("rewardEventId").ifBlank { null },
                tapRun = obj.optJSONObject("tapRun")?.let(::readTapRun) ?: TapRun(),
                journey = obj.optJSONObject("journey")?.let(::readJourney)
                    ?: JourneyState(),
                summonStones = obj.optInt("summonStones", 0).coerceIn(0, 999),
                captureOrbs = obj.optInt("captureOrbs", 3).coerceIn(0, 99),
                bagItems = bagLoaded,
                storageItems = storageLoaded,
                maxDepth = obj.optInt("maxDepth", 0).coerceIn(0, 999),
                maxDepthByArea = obj.optJSONObject("maxDepthByArea")
                    ?.let { o ->
                        o.keys().asSequence()
                            .associateWith { o.optInt(it, 0) }
                            .filterValues { it > 0 }
                    } ?: emptyMap(),
                dexSeen = obj.optJSONArray("dexSeen")?.let { a ->
                    (0 until a.length()).map { a.optString(it) }.toSet()
                } ?: emptySet(),
                dexOwned = obj.optJSONArray("dexOwned")?.let { a ->
                    (0 until a.length()).map { a.optString(it) }.toSet()
                } ?: emptySet(),
                dexRewardsClaimed = obj.optInt("dexRewardsClaimed", 0),
                dexRare = obj.optJSONArray("dexRare")?.let { a ->
                    (0 until a.length()).map { a.optString(it) }.toSet()
                } ?: emptySet(),
                finalBossKills = obj.optInt("finalBossKills", 0)
                    .coerceIn(0, 999999),
                dexKills = obj.optJSONObject("dexKills")?.let { o ->
                    o.keys().asSequence()
                        .associateWith { o.optInt(it, 0) }
                        .filterValues { it > 0 }
                } ?: emptyMap(),
                achievements = obj.optJSONArray("achievements")?.let { a ->
                    (0 until a.length()).map { a.optString(it) }.toSet()
                } ?: emptySet(),
                comboCount = obj.optInt("comboCount", 0).coerceIn(0, 999999),
                namedStones = namedLoaded,
                ownBodies = redesign.ownBodies,
                ownPartyIds = redesign.ownPartyIds,
                heldParts = redesign.heldParts,
                eggs = redesign.eggs,
                hallOfFameBodies = redesign.hallOfFameBodies,
                heldPartSources = redesign.heldPartSources,
                sourceBattleCounts = redesign.sourceBattleCounts,
                heldPartInstances = redesign.heldPartInstances,
                enemySourceHash = redesign.enemySourceHash,
                enemySourceKind = redesign.enemySourceKind,
                enemySourceSinceDay = redesign.enemySourceSinceDay,
                enemySourceRandom = redesign.enemySourceRandom,
                huntQuests = redesign.huntQuests,
                questSeq = redesign.questSeq,
                eggStepProgress = redesign.eggStepProgress,
                territories = redesign.territories,
                wifiBases = redesign.wifiBases,
                rareSpawns = redesign.rareSpawns,
                weatherKind = redesign.weatherKind,
                weatherFetchedHour = redesign.weatherFetchedHour,
                conditionsHour = redesign.conditionsHour,
                hasLastPlace = redesign.hasLastPlace,
                lastPlaceLat = redesign.lastPlaceLat,
                lastPlaceLon = redesign.lastPlaceLon,
                discoveredWeaknesses =
                    redesign.discoveredWeaknesses,
                battleSpeed = redesign.battleSpeed,
                battleTactics = redesign.battleTactics,
                ownedCharms = redesign.ownedCharms,
                equippedCharm = redesign.equippedCharm,
                skillTreeNodes = redesign.skillTreeNodes,
                trialBestScore = redesign.trialBestScore,
                trialBestDepth = redesign.trialBestDepth,
                trialRuns = redesign.trialRuns,
                autoResultMinimal = redesign.autoResultMinimal,
                dungeonRun = DungeonRun(
                    torchTurns = obj.optInt("torchTurns", 0)
                        .coerceIn(0, 999)),
                catalog = obj.optJSONArray("catalog")?.let { known ->
                    (0 until known.length()).mapNotNull { index ->
                        runCatching { wildFromJson(known.getJSONObject(index)) }.getOrNull()
                    }.takeLast(150)
                } ?: emptyList(),
                huntTargetId = obj.optString("huntTargetId","").take(120),
                partyIds = obj.optJSONArray("partyIds")?.let { party ->
                    (0 until party.length()).map { party.getString(it) }.distinct().take(3)
                }?.filter { id -> captures.any { it.id == id } } ?: emptyList(),
                message = obj.optString("message", "冒険しよう").take(200)
            )
        }.getOrElse { QuestRules.start(Companion()) }.let(::grantStarterCrystal)
    }

    fun save(s: QuestState, synchronous:Boolean=false) {
        val data = JSONObject()
            .put("companion", JSONObject()
                .put("id", s.companion.id).put("name", s.companion.name)
                .put("species", s.companion.species).put("element", s.companion.element)
                .put("level", s.companion.level).put("glyph", s.companion.glyph)
                .put("imported", s.companion.importedFromGlyphLife)
                .put("extraSkillId",s.companion.extraSkillId)
                .put("statSlots",writeStatSlots(s.companion.statSlots))
                .put("skillChoice",s.companion.skillChoice))
            .put("challenge",writeChallenge(s.challenge))
            .put("roadGearOwned",JSONArray().apply {
                s.roadGearOwned.filter { RoadGearRules.spec(it)!=null }.sorted()
                    .forEach { put(it) }
            })
            .put("roadWeapon",s.roadWeapon)
            .put("roadArmor",s.roadArmor)
            .put("bossRelics",JSONArray().apply {
                s.bossRelics.take(RelicRules.INVENTORY_LIMIT).forEach {
                    put(JSONObject().put("id",it.id).put("kind",it.kind)
                        .put("source",it.source).put("floor",it.floor))
                }
            })
            .put("relicEquipment",JSONObject(s.relicEquipment))
            .put("relicDryBosses",s.relicDryBosses)
            .put("companionXp",s.companionXp)
            .put("attackUpgrade",s.attackUpgrade).put("defenseUpgrade",s.defenseUpgrade)
            .put("bossWins",s.bossWins)
            .put("achievementsClaimed",JSONArray().apply {
                s.achievementsClaimed.sorted().forEach { put(it) }
            })
            .put("room", s.room).put("position", s.position)
            .put("walls", JSONArray().apply { s.walls.forEach { put(it) } })
            .put("enemy", s.enemy?.let(::wildToJson))
            .put("enemyHp", s.enemyHp).put("playerHp", s.playerHp)
            .put("potions", s.potions)
            .put("supportUsedInBattle", s.supportUsedInBattle)
            .put("inBattle", s.inBattle).put("roomCleared", s.roomCleared)
            .put("completed", s.completed).put("defeated", s.defeated)
            .put("earnedXp", s.earnedXp).put("earnedHappiness", s.earnedHappiness)
            .put("rewardEventId", s.rewardEventId ?: "")
            .put("tapRun", writeTapRun(s.tapRun))
            .put("journey",writeJourney(s.journey))
            .put("summonStones", s.summonStones)
            .put("captureOrbs", s.captureOrbs)
            .put("bagItems", JSONArray().apply {
                s.bagItems.forEach { put(it) }
            })
            .put("storageItems", JSONArray().apply {
                s.storageItems.forEach { put(it) }
            })
            .put("torchTurns", s.dungeonRun.torchTurns)
            .put("maxDepth", s.maxDepth)
            .put("maxDepthByArea", JSONObject().apply {
                s.maxDepthByArea.forEach { (k, v) -> put(k, v) }
            })
            .put("dexSeen", JSONArray().apply {
                s.dexSeen.sorted().forEach { put(it) }
            })
            .put("dexRewardsClaimed", s.dexRewardsClaimed)
            .put("dexRare", JSONArray().apply {
                s.dexRare.sorted().forEach { put(it) }
            })
            .put("finalBossKills", s.finalBossKills)
            .put("dexKills", JSONObject().apply {
                s.dexKills.forEach { (k, v) -> put(k, v) }
            })
            .put("achievements", JSONArray().apply {
                s.achievements.sorted().forEach { put(it) }
            })
            .put("comboCount", s.comboCount)
            .put("namedStones", JSONArray().apply {
                s.namedStones.take(40).forEach { ns ->
                    put(JSONObject()
                        .put("id", ns.id)
                        .put("name", ns.spell.name)
                        .put("dict", ns.spell.dictVersion)
                        .put("element", ns.spell.element)
                        .put("form", ns.spell.form)
                        .put("effects", JSONArray().apply {
                            ns.spell.effects.forEach { put(it) }
                        })
                        .put("power", ns.spell.power)
                        .put("range", ns.spell.range))
                }
            })
            .put("redesign", RedesignSaveCodec.encode(s))
            .put("dexOwned", JSONArray().apply {
                s.dexOwned.sorted().forEach { put(it) }
            })
            .put("huntTargetId",s.huntTargetId)
            .put("catalog", JSONArray().apply {
                s.catalog.takeLast(150).forEach { put(wildToJson(it)) }
            })
            .put("partyIds", JSONArray().apply { s.partyIds.take(3).forEach { put(it) } })
            .put("message", s.message)
            .put("captures", JSONArray().apply { s.captures.takeLast(100).forEach { put(wildToJson(it)) } })
            .put("favoriteMonsterIds",JSONArray().apply {
                s.favoriteMonsterIds.sorted().take(100).forEach{put(it)}
            })
        // apply() makes the new state available immediately and writes it
        // asynchronously; synchronous commit on EVERY rapid combat tap caused
        // frame stalls and missed input on slower Android flash storage.
        val edit=prefs.edit().putString("session", data.toString())
        // One synchronous checkpoint on backgrounding prevents losing the
        // newest unsaved combat taps when Android later kills the process.
        if(synchronous)edit.commit() else edit.apply()
    }

    private fun readCooldowns(value:JSONObject?):Map<String,Int> {
        if(value==null)return emptyMap()
        return value.keys().asSequence().take(8)
            .mapNotNull { key ->
                if(key.isBlank() || key.length>90) null
                else key to value.optInt(key,0).coerceIn(0,30)
            }.filter { it.second>0 }.toMap()
    }

    /** Ignore orphaned or duplicate gear references; loading a damaged bag
     * must not grant copies of the same unique equipment. */
    private fun readRelicAssignments(obj:JSONObject):Map<String,String> {
        val items=obj.optJSONArray("bossRelics") ?: return emptyMap()
        val known=(0 until items.length()).mapNotNull {
            items.optJSONObject(it)?.let {entry ->
                if(RelicRules.spec(entry.optString("kind",""))!=null)
                    entry.optString("id","") else null
            }
        }.filter{it.isNotBlank()}.take(RelicRules.INVENTORY_LIMIT).toSet()
        val assignment=obj.optJSONObject("relicEquipment") ?: return emptyMap()
        val captures=obj.optJSONArray("captures")
        val petId=obj.optJSONObject("companion")?.optString("id","").orEmpty()
        val owners=mutableSetOf(petId)
        if(captures!=null) for(i in 0 until captures.length())
            owners.add(captures.optJSONObject(i)?.optString("id","").orEmpty())
        val found=mutableSetOf<String>()
        return assignment.keys().asSequence().take(130)
            .mapNotNull {owner ->
                val id=assignment.optString(owner,"")
                if(owner !in owners || id !in known || id in found) null
                else {found+=id;owner to id}
            }.toMap()
    }

    private fun writeChallenge(c:ChallengeState):JSONObject=JSONObject()
        .put("mode",c.mode.name)
        .put("towerFloor",c.towerFloor).put("towerBest",c.towerBest)
        .put("towerClears",c.towerClears)
        .put("towerMilestones",JSONArray().apply {
            c.towerMilestones.sorted().forEach{put(it)}
        })
        .put("arenaRating",c.arenaRating)
        .put("arenaBestRating",c.arenaBestRating)
        .put("arenaWins",c.arenaWins).put("arenaLosses",c.arenaLosses)
        .put("arenaStreak",c.arenaStreak).put("arenaWave",c.arenaWave)
        .put("opponent",c.opponent?.let(::wildToJson))
        .put("opponentHp",c.opponentHp).put("playerHp",c.playerHp)
        .put("attackTimerMs",c.attackTimerMs)
        .put("guardCooldownMs",c.guardCooldownMs)
        .put("guardActive",c.guardActive).put("combo",c.combo)
        .put("skillCooldowns",JSONObject(c.skillCooldowns))
        .put("guardHits",c.guardHits).put("venomCharges",c.venomCharges)
        .put("message",c.message)

    private fun readChallenge(o:JSONObject):ChallengeState {
        val mode=runCatching {
            ChallengeMode.valueOf(o.optString("mode","NONE"))
        }.getOrDefault(ChallengeMode.NONE)
        val enemy=o.optJSONObject("opponent")?.let {
            runCatching { wildFromJson(it) }.getOrNull()
        }
        val hp=o.optInt("playerHp",100).coerceIn(0,200)
        val enemyHp=o.optInt("opponentHp",0).coerceIn(0,100000)
        val safeMode=if(enemy==null || hp<=0 || enemyHp<=0)
            ChallengeMode.NONE else mode
        return ChallengeState(
            mode=safeMode,
            towerFloor=o.optInt("towerFloor",1)
                .coerceIn(1,ChallengeRules.TOWER_LAST_FLOOR),
            towerBest=o.optInt("towerBest",0)
                .coerceIn(0,ChallengeRules.TOWER_LAST_FLOOR),
            towerClears=o.optInt("towerClears",0).coerceIn(0,999999),
            towerMilestones=o.optJSONArray("towerMilestones")?.let { arr ->
                (0 until arr.length()).map { arr.optInt(it) }
                    .filter { it in listOf(5,10,15,20) }.toSet()
            } ?: emptySet(),
            arenaRating=o.optInt("arenaRating",1000).coerceIn(900,3000),
            arenaBestRating=o.optInt("arenaBestRating",1000)
                .coerceIn(1000,3000),
            arenaWins=o.optInt("arenaWins",0).coerceIn(0,999999),
            arenaLosses=o.optInt("arenaLosses",0).coerceIn(0,999999),
            arenaStreak=o.optInt("arenaStreak",0).coerceIn(0,999999),
            arenaWave=o.optInt("arenaWave",1)
                .coerceIn(1,ChallengeRules.ARENA_WAVES),
            opponent=if(safeMode!=ChallengeMode.NONE)enemy else null,
            opponentHp=if(safeMode!=ChallengeMode.NONE)enemyHp else 0,
            playerHp=if(hp>0)hp else 100,
            attackTimerMs=o.optInt("attackTimerMs",3000).coerceIn(1,5000),
            guardCooldownMs=o.optInt("guardCooldownMs",0)
                .coerceIn(0,ChallengeRules.GUARD_COOLDOWN_MS),
            guardActive=o.optBoolean("guardActive",false),
            skillCooldowns=readCooldowns(o.optJSONObject("skillCooldowns")),
            guardHits=o.optInt("guardHits",0).coerceIn(0,1),
            venomCharges=o.optInt("venomCharges",0).coerceIn(0,2),
            combo=o.optInt("combo",0).coerceIn(0,999999),
            message=o.optString("message","塔とアリーナに挑戦しよう！").take(180)
        )
    }

    private fun writeJourney(j:JourneyState):JSONObject=JSONObject()
        .put("classic",j.classic).put("chain",j.chain)
        .put("bestChain",j.bestChain)
        .put("totalEncounters",j.totalEncounters)
        .put("totalCaptures",j.totalCaptures)
        .put("autoCapture",j.autoCapture)
        .put("lastAutoCaptureId",j.lastAutoCaptureId)
        .put("travelMs",j.travelMs)
        .put("burstGauge",j.burstGauge)
        .put("burstUses",j.burstUses)
        .put("shrinePending",j.shrinePending)
        .put("lastShrineFloor",j.lastShrineFloor)
        .put("shrinesVisited",j.shrinesVisited)
        .put("roadPosition",j.roadPosition)
        .put("roadBestPosition",j.roadBestPosition)
        .put("roadEnemyPosition",j.roadEnemyPosition)
        .put("roadBossClearedPosition",j.roadBossClearedPosition)
        .put("roadFreeStats",j.roadFreeStats)
        .put("roadPower",j.roadPower)
        .put("roadVitality",j.roadVitality)
        .put("roadSpeed",j.roadSpeed)
        .put("roadWisdom",j.roadWisdom)
        .put("roadLuck",j.roadLuck)
        .put("gatePending",j.gatePending)
        .put("gatePosition",j.gatePosition)
        .put("gateResolvedPosition",j.gateResolvedPosition)
        .put("gatesCleared",j.gatesCleared)

    private fun readJourney(o:JSONObject):JourneyState=JourneyState(
        classic=o.optBoolean("classic",false),
        chain=o.optInt("chain",0).coerceIn(0,99999),
        bestChain=o.optInt("bestChain",0).coerceIn(0,99999),
        totalEncounters=o.optInt("totalEncounters",0).coerceIn(0,999999),
        totalCaptures=o.optInt("totalCaptures",0).coerceIn(0,999999),
        autoCapture=o.optBoolean("autoCapture",false),
        lastAutoCaptureId=o.optString("lastAutoCaptureId","").take(100),
        travelMs=o.optInt("travelMs",0).coerceIn(0,2_000_000_000),
        burstGauge=o.optInt("burstGauge",0).coerceIn(0,JourneyRules.BURST_COST),
        burstUses=o.optInt("burstUses",0).coerceIn(0,999999),
        shrinePending=o.optBoolean("shrinePending",false),
        lastShrineFloor=o.optInt("lastShrineFloor",0).coerceIn(0,999),
        shrinesVisited=o.optInt("shrinesVisited",0).coerceIn(0,999999),
        roadPosition=o.optInt("roadPosition",-1).coerceIn(-1,99999),
        roadBestPosition=o.optInt("roadBestPosition",0).coerceIn(0,99999),
        roadEnemyPosition=o.optInt("roadEnemyPosition",-1).coerceIn(-1,100000),
        roadBossClearedPosition=o.optInt("roadBossClearedPosition",0).coerceIn(0,99999),
        roadFreeStats=o.optInt("roadFreeStats",0).coerceIn(0,9999),
        roadPower=o.optInt("roadPower",0).coerceIn(0,9999),
        roadVitality=o.optInt("roadVitality",0).coerceIn(0,9999),
        roadSpeed=o.optInt("roadSpeed",0).coerceIn(0,9999),
        roadWisdom=o.optInt("roadWisdom",0).coerceIn(0,9999),
        roadLuck=o.optInt("roadLuck",0).coerceIn(0,9999),
        gatePending=o.optBoolean("gatePending",false),
        gatePosition=o.optInt("gatePosition",-1).coerceIn(-1,100000),
        gateResolvedPosition=o.optInt("gateResolvedPosition",-1).coerceIn(-1,99999),
        gatesCleared=o.optInt("gatesCleared",0).coerceIn(0,999999)
    )

    private fun writeTapRun(r:TapRun):JSONObject=JSONObject()
        .put("floor",r.floor).put("steps",r.steps).put("phase",r.phase.name)
        .put("enemy",r.enemy?.let(::wildToJson)).put("enemyHp",r.enemyHp)
        .put("combo",r.combo).put("bossCountdown",r.bossCountdown)
        .put("attackTimerMs",r.attackTimerMs)
        .put("skillCooldowns",JSONObject(r.skillCooldowns))
        .put("guardHits",r.guardHits).put("venomCharges",r.venomCharges)
        .put("bossTarget",r.bossTarget).put("lane",r.lane)
        .put("weakpointTaps",r.weakpointTaps)
        .put("bossPosition",r.bossPosition)
        .put("bossHopMs",r.bossHopMs)
        .put("bossWaveCooldownMs",r.bossWaveCooldownMs)
        .put("bossWaveIndex",r.bossWaveIndex)
        .put("bossWaveTouched",r.bossWaveTouched)
        .put("bossVolleysDodged",r.bossVolleysDodged)
        .put("bossBullets",JSONArray().apply {
            r.bossBullets.take(4).forEach { b ->
                put(JSONObject().put("targetX",b.targetX).put("ageMs",b.ageMs)
                    .put("flightMs",b.flightMs).put("style",b.style)
                    .put("airborne",b.airborne))
            }
        })
        .put("bestFloor",r.bestFloor).put("deaths",r.deaths)
        .put("distance",r.distance).put("gold",r.gold).put("message",r.message)

    private fun readTapRun(o:JSONObject):TapRun {
        val phase=runCatching { TapPhase.valueOf(o.optString("phase","WALK")) }
            .getOrDefault(TapPhase.WALK)
        val foe=o.optJSONObject("enemy")?.let { runCatching { wildFromJson(it) }.getOrNull() }
        val safePhase=if(phase in listOf(TapPhase.FIGHT,TapPhase.BOSS) && foe==null)
            TapPhase.WALK else phase
        return TapRun(
            floor=o.optInt("floor",1).coerceIn(1,TapAdventure.MAX_FLOOR),
            steps=o.optInt("steps",0).coerceIn(0,TapAdventure.STEPS_PER_FLOOR),
            phase=safePhase,enemy=foe,enemyHp=o.optInt("enemyHp",0).coerceIn(0,20000),
            combo=o.optInt("combo",0).coerceIn(0,100000),
            bossCountdown=o.optInt("bossCountdown",3).coerceIn(1,3),
            attackTimerMs=o.optInt("attackTimerMs",2800).coerceIn(1,5500),
            skillCooldowns=readCooldowns(o.optJSONObject("skillCooldowns")),
            guardHits=o.optInt("guardHits",0).coerceIn(0,1),
            venomCharges=o.optInt("venomCharges",0).coerceIn(0,2),
            bossTarget=if(o.optInt("bossTarget",-1)==1)1 else -1,
            lane=o.optInt("lane",0).coerceIn(-1,1),
            weakpointTaps=o.optInt("weakpointTaps",0).coerceIn(0,3),
            bossPosition=o.optInt("bossPosition",
                BossBarrageRules.START_X).coerceIn(
                    BossBarrageRules.MIN_X,BossBarrageRules.MAX_X),
            bossHopMs=o.optInt("bossHopMs",0).coerceIn(
                0,BossBarrageRules.HOP_DURATION_MS),
            bossWaveCooldownMs=o.optInt("bossWaveCooldownMs",
                BossBarrageRules.FIRST_WAVE_MS).coerceIn(0,5000),
            bossWaveIndex=o.optInt("bossWaveIndex",0).coerceIn(0,999999),
            bossWaveTouched=o.optBoolean("bossWaveTouched",false),
            bossVolleysDodged=o.optInt("bossVolleysDodged",0).coerceIn(0,999999),
            bossBullets=o.optJSONArray("bossBullets")?.let { bullets ->
                (0 until minOf(bullets.length(),4)).mapNotNull { index ->
                    val b=bullets.optJSONObject(index) ?: return@mapNotNull null
                    val target=b.optInt("targetX",-1)
                    val flight=b.optInt("flightMs",0)
                    if(target !in BossBarrageRules.MIN_X..BossBarrageRules.MAX_X ||
                        flight !in 400..2500)return@mapNotNull null
                    BossBarrageBullet(targetX=target,
                        ageMs=b.optInt("ageMs",0).coerceIn(-1000,flight),
                        flightMs=flight,
                        style=b.optInt("style",0).coerceIn(0,2),
                        airborne=b.optBoolean("airborne",false))
                }
            } ?: emptyList(),
            bestFloor=o.optInt("bestFloor",1).coerceIn(1,TapAdventure.MAX_FLOOR),
            deaths=o.optInt("deaths",0).coerceIn(0,99999),
            distance=o.optInt("distance",0).coerceIn(0,1_000_000),
            gold=o.optInt("gold",0).coerceIn(0,999999),
            message=o.optString("message","タップで前進！").take(180)
        )
    }

    private fun writeStatSlots(slots:List<StatSlot>):JSONArray=JSONArray().apply {
        slots.take(3).forEach {
            put(JSONObject().put("kind",it.kind).put("value",it.value)
                .put("rarity",it.rarity))
        }
    }
    private fun readStatSlots(items:JSONArray?):List<StatSlot> {
        if(items==null)return emptyList()
        return (0 until minOf(items.length(),3)).mapNotNull { index ->
            val slot=items.optJSONObject(index) ?: return@mapNotNull null
            val kind=slot.optString("kind","")
            val amount=slot.optInt("value",0)
            val rarity=slot.optInt("rarity",0)
            if(kind !in TalentRules.statKinds || amount !in 1..60 ||
                rarity !in 1..3)null
            else StatSlot(kind,amount,rarity)
        }
    }

    private fun wildToJson(w: WildMonster) = JSONObject()
        .put("id", w.id).put("species", w.species).put("element", w.element)
        .put("maxHp", w.maxHp).put("attack", w.attack)
        .put("description", w.description).put("pixels", w.pixels)
        .put("isBoss", w.isBoss)
        .put("rare", w.rare).put("skillChoice", w.skillChoice)
        .put("bodyType", w.bodyType).put("stage", w.stage)
        .put("level",w.level).put("xp",w.xp).put("victories",w.victories)
        .put("extraSkillId",w.extraSkillId)
        .put("statSlots",writeStatSlots(w.statSlots))
        .put("lineage", w.lineage)
        .put("motifPrimary", w.motifPrimary).put("motifSecondary", w.motifSecondary)
        .put("designSeed", w.designSeed)
        .put("artFamily", w.artFamily)
        .put("artSourceId", w.artSourceId)
        .put("originKind", w.originKind).put("originConditions", w.originConditions)
        .put("armorParts", JSONObject(w.armorParts))
        .put("customArmorParts", JSONObject(w.customArmorParts))
        .put("customArmorOffsets", JSONObject().apply {
            w.customArmorOffsets.forEach { (slot, offset) ->
                put(slot, JSONObject()
                    .put("dx", offset.dx).put("dy", offset.dy)
                    .put("scale", offset.scalePercent))
            }
        })

    private fun wildFromJson(o: JSONObject): WildMonster = WildMonster(
        id = o.getString("id"), species = o.getString("species"),
        element = o.getString("element"), maxHp = o.getInt("maxHp"),
        attack = o.getInt("attack"),
        description = o.optString("description", "").take(160),
        pixels = o.optString("pixels", "").take(169),
        isBoss = o.optBoolean("isBoss", false),
        rare = o.optBoolean("rare", false),
        skillChoice = o.optInt("skillChoice", 0).coerceIn(0, 1),
        bodyType = o.optString("bodyType", "").take(32),
        stage = o.optInt("stage", 1).coerceIn(1, 3),
        level = o.optInt("level",1).coerceIn(1,GrowthRules.LEVEL_CAP),
        xp = o.optInt("xp",0).coerceIn(0,10000),
        victories = o.optInt("victories",0).coerceIn(0,100000),
        extraSkillId = o.optString("extraSkillId","").take(32),
        statSlots = readStatSlots(o.optJSONArray("statSlots")),
        lineage = o.optString("lineage", "").take(130),
        motifPrimary = o.optString("motifPrimary", "").take(60),
        motifSecondary = o.optString("motifSecondary", "").take(60),
        designSeed = o.optString("designSeed", "").take(64),
        artFamily = o.optString("artFamily", "").take(32)
            .takeIf { it == MonsterArtFamilies.RAIZEL ||
                it == MonsterArtFamilies.LUNA }.orEmpty(),
        armorParts = readArmorParts(o.optJSONObject("armorParts")),
        customArmorParts = readCustomLayers(o.optJSONObject("customArmorParts")),
        customArmorOffsets = readCustomOffsets(o.optJSONObject("customArmorOffsets")),
        originKind = o.optString("originKind", "").take(24),
        originConditions = o.optString("originConditions", "").take(600),
        artSourceId = o.optString("artSourceId","").take(64)
            .takeIf { id -> id.isBlank() || runCatching {
                java.util.UUID.fromString(id)
            }.isSuccess }.orEmpty()
    )

    private fun readArmorParts(value: JSONObject?): Map<String, String> {
        if(value == null) return emptyMap()
        return runCatching {
            val allowed = dev.glyphlife.monsterquest.pixel.ArmorSlot.entries
            val names = value.keys().asSequence().toList()
            dev.glyphlife.monsterquest.pixel.MonsterArmor.validated(
                names.filter { name -> allowed.any { it.name == name } }
                    .associateWith { name -> value.getString(name) }
            )
        }.getOrDefault(emptyMap())
    }

    private fun readCustomLayers(value: JSONObject?): Map<String, String> {
        if(value == null) return emptyMap()
        return runCatching {
            val result = value.keys().asSequence()
                .filter { key -> dev.glyphlife.monsterquest.pixel.ArmorSlot.entries
                    .any { it.name == key } }
                .associateWith { key -> value.getString(key) }
            dev.glyphlife.monsterquest.pixel.CustomArmorLayers.validated(result)
        }.getOrDefault(emptyMap())
    }
    private fun readCustomOffsets(
        value: JSONObject?
    ): Map<String, dev.glyphlife.monsterquest.pixel.ArmorOffset> {
        if (value == null) return emptyMap()
        return dev.glyphlife.monsterquest.pixel.ArmorSlot.entries.mapNotNull { slot ->
            val pos = value.optJSONObject(slot.name) ?: return@mapNotNull null
            val offset = runCatching {
                dev.glyphlife.monsterquest.pixel.ArmorOffset(
                    pos.getInt("dx"), pos.getInt("dy"), pos.optInt("scale", 100))
            }.getOrNull() ?: return@mapNotNull null
            slot.name to offset
        }.toMap()
    }

}
