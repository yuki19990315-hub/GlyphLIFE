package dev.glyphlife.monsterquest.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RedesignPhase3Test {

    private fun strongState(): QuestState {
        val bodies = (1..3).map { i ->
            OwnMonsterRules.starter("つよい$i", "トラ")
                .copy(id = "body-$i", level = 50)
        }
        return QuestState(
            ownBodies = bodies,
            ownPartyIds = bodies.map { it.id },
            maxDepth = 10)
    }

    private fun fightToEnd(state: QuestState, seed: Long): QuestState {
        var next = state
        val rng = Random(seed)
        var guard = 0
        while (next.dungeonRun.battle != null && guard < 300) {
            val battle = next.dungeonRun.battle!!
            val actor = CommandBattleRules.awaitingActor(battle)
                ?: break
            val target = battle.enemyActors
                .firstOrNull { it.alive } ?: break
            next = CommandBattleRules.chooseCommand(
                next, actor.id,
                BattleCommand("ATTACK", targetId = target.id), rng)
            guard++
        }
        return next
    }

    @Test
    fun cellIdDerivationAndCenter() {
        val cell = Phase3Rules.cellId(26.2124, 127.6792)
        // Same ~500m cell for nearby points, different far away.
        assertEquals(cell, Phase3Rules.cellId(26.2130, 127.6799))
        assertFalse(cell == Phase3Rules.cellId(26.30, 127.80))
        val center = Phase3Rules.cellCenter(cell)
        assertNotNull(center)
        assertEquals(cell,
            Phase3Rules.cellId(center!!.first, center.second))
        assertEquals(null, Phase3Rules.cellCenter("bogus"))
        // Deterministic element per cell.
        assertEquals(Phase3Rules.cellElement(cell),
            Phase3Rules.cellElement(cell))
        assertTrue(Phase3Rules.cellElement(cell) in
            NamingMagic.ELEMENTS)
        // Distance sanity: ~1.1km for 0.01 degrees latitude.
        val d = Phase3Rules.distanceMeters(
            26.21, 127.68, 26.22, 127.68)
        assertTrue(d in 1000.0..1250.0)
    }

    @Test
    fun claimIncomeAccrualAndCap() {
        val cell = Phase3Rules.cellId(26.21, 127.68)
        var state = Phase3Rules.claimTerritory(
            QuestState(), cell, 26.21, 127.68, "水", "カメ",
            today = 100L, nowHour = 1000L)
        assertEquals(1, state.territories.size)
        assertEquals(105L, state.territories[0].defenseDueDay)
        assertEquals(0, Phase3Rules.incomeDue(state, 1000L))
        assertEquals(10, Phase3Rules.incomeDue(state, 1010L))
        // Accrual caps at INCOME_CAP_HOURS per territory.
        assertEquals(
            Phase3Rules.INCOME_CAP_HOURS.toInt(),
            Phase3Rules.incomeDue(state, 1000L + 500L))
        val (claimed, result) = Phase3Rules.claimIncome(
            state, 1010L, Random(1L))
        assertEquals(10, result.gold)
        assertEquals(10, claimed.tapRun.gold)
        assertEquals(0, Phase3Rules.incomeDue(claimed, 1010L))
        // Ally bonus only inside your own territory.
        assertEquals(Phase3Rules.ALLY_BONUS_PERCENT,
            Phase3Rules.allyBonusPercent(claimed, cell))
        assertEquals(0, Phase3Rules.allyBonusPercent(
            claimed, Phase3Rules.cellId(35.0, 139.0)))
        state = claimed
        assertEquals(1, state.territories.size)
    }

    @Test
    fun defenseSchedulingGraceAndLoss() {
        val cell = Phase3Rules.cellId(26.21, 127.68)
        var state = Phase3Rules.claimTerritory(
            QuestState(), cell, 26.21, 127.68, "闇", "オオカミ",
            today = 100L, nowHour = 0L)
        val territory = state.territories[0]
        assertEquals("NONE",
            Phase3Rules.defenseStatus(territory, 104L))
        assertEquals("DUE",
            Phase3Rules.defenseStatus(territory, 105L))
        assertEquals("DUE",
            Phase3Rules.defenseStatus(territory, 108L))
        assertEquals("LOST",
            Phase3Rules.defenseStatus(territory, 109L))
        // Ignoring past the grace period loses the cell.
        val (expired, lost) =
            Phase3Rules.applyDefenseExpiry(state, 109L)
        assertEquals(1, lost.size)
        assertTrue(expired.territories.isEmpty())
        // Winning a defense reschedules it.
        state = Phase3Rules.defenseVictory(state, cell, 106L)
        assertEquals(111L, state.territories[0].defenseDueDay)
        // Losing removes it outright.
        state = Phase3Rules.loseTerritory(state, cell)
        assertTrue(state.territories.isEmpty())
    }

    @Test
    fun weatherAndTimeModifiers() {
        assertEquals("RAIN", Phase3Rules.weatherFromCode(63))
        assertEquals("THUNDER", Phase3Rules.weatherFromCode(95))
        assertEquals("CLEAR", Phase3Rules.weatherFromCode(0))
        assertEquals("水", Phase3Rules.favoredElement("RAIN", 12))
        assertEquals("雷",
            Phase3Rules.favoredElement("THUNDER", 12))
        assertEquals("闇", Phase3Rules.favoredElement("CLEAR", 23))
        assertEquals("光", Phase3Rules.favoredElement("CLEAR", 6))
        // Favoured stronger, opposed weaker, others neutral.
        assertEquals(115, Phase3Rules.strengthPercentFor(
            "水", "RAIN", 12))
        assertEquals(90, Phase3Rules.strengthPercentFor(
            "火", "RAIN", 12))
        assertEquals(100, Phase3Rules.strengthPercentFor(
            "草", "RAIN", 12))
        assertEquals(100, Phase3Rules.strengthPercentFor(
            "水", "", -1))
    }

    @Test
    fun rareConditionGatingAndProximity() {
        // Plain clear day: no condition rares.
        assertFalse(Phase3Rules.rareEligible("CLEAR", 12))
        assertTrue(Phase3Rules.conditionRarePool("CLEAR", 12)
            .isEmpty())
        // Night and rain gate rares of the favoured element.
        assertTrue(Phase3Rules.rareEligible("CLEAR", 23))
        val nightPool = Phase3Rules.conditionRarePool("CLEAR", 23)
        assertTrue(nightPool.isNotEmpty())
        assertTrue(nightPool.all { it.element == "闇" })
        val rainPool = Phase3Rules.conditionRarePool("RAIN", 12)
        assertTrue(rainPool.all { it.element == "水" })
        assertEquals("夜限定",
            Phase3Rules.conditionLabel("CLEAR", 23))
        assertEquals("雨限定",
            Phase3Rules.conditionLabel("RAIN", 12))
        // Proximity gate: near yes, ~1km away no.
        val spawn = RareSpawn(
            id = "r1", species = nightPool[0].name,
            element = "闇", lat = 26.21, lon = 127.68,
            expiresHour = 10L)
        assertTrue(Phase3Rules.canChallengeRare(
            spawn, 26.211, 127.681))
        assertFalse(Phase3Rules.canChallengeRare(
            spawn, 26.22, 127.68))
    }

    @Test
    fun rareSpawnRefreshIsDeterministicAndExpires() {
        var spawned: QuestState? = null
        // Find an hour that spawns, then verify determinism.
        for (hour in 0L until 48L) {
            val candidate = Phase3Rules.refreshRareSpawns(
                QuestState(), 26.21, 127.68, "RAIN", 12, hour)
            if (candidate.rareSpawns.isNotEmpty()) {
                spawned = candidate
                val again = Phase3Rules.refreshRareSpawns(
                    QuestState(), 26.21, 127.68, "RAIN", 12, hour)
                assertEquals(candidate.rareSpawns,
                    again.rareSpawns)
                // Reopening with the spawn present never adds
                // a second one in the same cell.
                val reopened = Phase3Rules.refreshRareSpawns(
                    candidate, 26.21, 127.68, "RAIN", 12, hour)
                assertEquals(1, reopened.rareSpawns.size)
                // After expiry it is pruned.
                val later = Phase3Rules.refreshRareSpawns(
                    candidate, 26.21, 127.68, "CLEAR", 12,
                    hour + Phase3Rules.RARE_SPAWN_LIFETIME_HOURS)
                assertTrue(later.rareSpawns.isEmpty())
                break
            }
        }
        assertNotNull(spawned)
        // Plain conditions never spawn.
        val plain = Phase3Rules.refreshRareSpawns(
            QuestState(), 26.21, 127.68, "CLEAR", 12, 5L)
        assertTrue(plain.rareSpawns.isEmpty())
    }

    @Test
    fun claimBattleVictoryClaimsTerritoryAndBase() {
        val cell = Phase3Rules.cellId(26.21, 127.68)
        val hash = EnemySourceRules.hashIdentity("wifi:home|aa")
        var state = strongState().copy(
            hasLastPlace = true,
            lastPlaceLat = 26.21, lastPlaceLon = 127.68)
        state = CommandBattleRules.startClaimBattle(
            state, cell, wifiBaseHash = hash, rng = Random(7L))
        val battle = state.dungeonRun.battle
        assertNotNull(battle)
        assertEquals("CLAIM", battle!!.mapKind)
        assertTrue(battle.lord)
        state = fightToEnd(state, 7L)
        assertEquals(null, state.dungeonRun.battle)
        assertFalse(state.dungeonRun.active)
        assertEquals(1, state.territories.size)
        assertEquals(cell, state.territories[0].cellId)
        assertEquals(1, state.wifiBases.size)
        assertEquals(hash, state.wifiBases[0].hash)
        // Lord victory still guarantees an egg.
        assertTrue(state.eggs >= 1)
    }

    @Test
    fun defenseBattleVictoryKeepsTerritory() {
        val cell = Phase3Rules.cellId(26.21, 127.68)
        var state = Phase3Rules.claimTerritory(
            strongState(), cell, 26.21, 127.68, "闇",
            "オオカミ", today = 100L, nowHour = 0L)
        state = CommandBattleRules.startDefenseBattle(
            state, cell, rng = Random(11L))
        val battle = state.dungeonRun.battle
        assertNotNull(battle)
        assertEquals("DEFENSE", battle!!.mapKind)
        // Ally bonus applies inside your own territory.
        assertEquals(Phase3Rules.ALLY_BONUS_PERCENT,
            battle.allyBonusPercent)
        state = fightToEnd(state, 11L)
        assertEquals(1, state.territories.size)
        assertTrue(state.territories[0].defenseDueDay > 100L)
    }

    @Test
    fun rareBattleConsumesSpawnOnVictory() {
        val spawn = RareSpawn(
            id = "rare-1", species = "オオカミ", element = "闇",
            lat = 26.21, lon = 127.68, expiresHour = 999999L,
            conditionLabel = "夜限定")
        var state = strongState().copy(
            rareSpawns = listOf(spawn),
            weatherKind = "CLEAR", conditionsHour = 23)
        state = CommandBattleRules.startRareBattle(
            state, spawn, rng = Random(13L))
        val battle = state.dungeonRun.battle
        assertNotNull(battle)
        assertEquals("RARE", battle!!.mapKind)
        assertTrue(battle.enemyActors[0].rare)
        state = fightToEnd(state, 13L)
        assertTrue(state.rareSpawns.isEmpty())
        assertFalse(state.dungeonRun.active)
    }

    @Test
    fun phase3SaveRoundTripAndPhase2SaveLoads() {
        val cell = Phase3Rules.cellId(26.21, 127.68)
        var state = Phase3Rules.claimTerritory(
            strongState(), cell, 26.21, 127.68, "水", "カメ",
            today = 100L, nowHour = 1000L)
        state = Phase3Rules.registerWifiBase(
            state, "hash123", cell, 26.21, 127.68, 100L)
        state = state.copy(
            rareSpawns = listOf(RareSpawn(
                "r1", "カメ", "水", 26.21, 127.68, 2000L, "雨限定")),
            weatherKind = "RAIN", weatherFetchedHour = 999L,
            conditionsHour = 12, hasLastPlace = true,
            lastPlaceLat = 26.21, lastPlaceLon = 127.68)
        val root = JSONObject().put(
            "redesign", RedesignSaveCodec.encode(state))
        val fields = RedesignSaveCodec.decode(
            root, state.companion)
        assertEquals(state.territories, fields.territories)
        assertEquals(state.wifiBases, fields.wifiBases)
        assertEquals(state.rareSpawns, fields.rareSpawns)
        assertEquals("RAIN", fields.weatherKind)
        assertEquals(12, fields.conditionsHour)
        assertTrue(fields.hasLastPlace)
        // A Phase 2 save (no phase-3 keys) loads with defaults.
        val old = JSONObject(root.toString())
        val redesign = old.getJSONObject("redesign")
        listOf("territories", "wifiBases", "rareSpawns",
            "weatherKind", "weatherFetchedHour",
            "conditionsHour", "hasLastPlace", "lastPlaceLat",
            "lastPlaceLon").forEach { redesign.remove(it) }
        val oldFields = RedesignSaveCodec.decode(
            old, state.companion)
        assertTrue(oldFields.territories.isEmpty())
        assertTrue(oldFields.wifiBases.isEmpty())
        assertTrue(oldFields.rareSpawns.isEmpty())
        assertEquals("", oldFields.weatherKind)
        assertEquals(-1, oldFields.conditionsHour)
        assertFalse(oldFields.hasLastPlace)
        assertEquals(3, oldFields.ownBodies.size)
    }
}
