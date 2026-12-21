package dev.glyphlife.monsterquest.model

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Redesign Phase 3: real map + territory （陣取り） +
 * time/weather (user decisions 2026-12-21).
 *
 *  - WiFi spots are bases （拠点）; ~500m map grid cells are
 *    territories （領地）. Defeating a place lord claims the
 *    cell. Benefits are modest: time-based income, an ally
 *    bonus when battling in your own territory, an occasional
 *    egg, and a healing spot.
 *  - Maintenance is user choice B: a lord reappears for a
 *    defense battle after some days; losing that battle (or
 *    ignoring it past a grace period) loses the territory.
 *    Defense is always opt-in timing from the map, never an
 *    ambush.
 *  - Only place lords and rare spawns are visible on the map;
 *    normal enemies stay in dungeon encounters. Both marker
 *    types are tappable into battle (rare spawns are
 *    proximity-gated).
 *  - Time of day (device clock) and weather (Open-Meteo,
 *    coarse coordinates only) shift the spawn family, modify
 *    stats, and gate condition-limited rare species.
 *
 * Privacy: territory/base coordinates live only in the local
 * save. Raw SSID/BSSID are never persisted (hashes only, as
 * in Phase 2). The only network sends are map-tile requests
 * and a coarse-coordinate weather query.
 */

/** One claimed map cell. Coordinates are the cell centre. */
data class Territory(
    val cellId: String,
    val centerLat: Double,
    val centerLon: Double,
    /** Dominant element of the cell's enemy family. */
    val element: String,
    val lordSpecies: String = "",
    val claimedDay: Long = 0L,
    /** Epoch hour of the last income claim. */
    val lastClaimHour: Long = 0L,
    /** Epoch day the next defense battle falls due. */
    val defenseDueDay: Long = 0L
)

/** A registered WiFi base （拠点）. Hash only, never raw SSID. */
data class WifiBase(
    val hash: String,
    val cellId: String,
    val lat: Double,
    val lon: Double,
    val registeredDay: Long = 0L
)

/** A condition-limited rare spawn shown on the map. */
data class RareSpawn(
    val id: String,
    val species: String,
    val element: String,
    val lat: Double,
    val lon: Double,
    /** Epoch hour after which the spawn is gone. */
    val expiresHour: Long,
    /** Why it appeared, e.g. 「夜限定」. */
    val conditionLabel: String = ""
)

object Phase3Rules {
    /** Grid cell size in degrees (~550m of latitude). */
    const val CELL_DEGREES = 0.005
    /** Days from claim/defense-win until the next defense. */
    const val DEFENSE_INTERVAL_DAYS = 5L
    /** Grace days after the due day before the cell is lost. */
    const val DEFENSE_GRACE_DAYS = 3L
    /** Income: gold per territory per hour, accrual capped. */
    const val INCOME_GOLD_PER_HOUR = 1
    const val INCOME_CAP_HOURS = 48L
    /** Ally stat bonus percent inside your own territory. */
    const val ALLY_BONUS_PERCENT = 10
    /** Rare markers can be challenged within this distance. */
    const val RARE_CHALLENGE_METERS = 300.0
    const val RARE_SPAWN_LIFETIME_HOURS = 2L

    // ---------------------------------------------------------- cells

    fun cellId(lat: Double, lon: Double): String {
        val cy = floor(lat / CELL_DEGREES).toLong()
        val cx = floor(lon / CELL_DEGREES).toLong()
        return "c:$cy:$cx"
    }

    /** Centre coordinates of a cell, or null for a bad id. */
    fun cellCenter(cellId: String): Pair<Double, Double>? {
        val parts = cellId.split(":")
        if (parts.size != 3 || parts[0] != "c") return null
        val cy = parts[1].toLongOrNull() ?: return null
        val cx = parts[2].toLongOrNull() ?: return null
        return (cy + 0.5) * CELL_DEGREES to
            (cx + 0.5) * CELL_DEGREES
    }

    /** Deterministic dominant element for a cell. */
    fun cellElement(cellId: String): String {
        val seed = cellId.fold(1469598103934665603L) { acc, c ->
            (acc xor c.code.toLong()) * 1099511628211L
        }
        return NamingMagic.ELEMENTS[
            ((seed ushr 8) % NamingMagic.ELEMENTS.size).toInt()
                .let { if (it < 0) -it else it }]
    }

    fun distanceMeters(
        lat1: Double, lon1: Double, lat2: Double, lon2: Double
    ): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    // ---------------------------------------------------------- time / weather

    /** DAWN / DAY / DUSK / NIGHT from a local hour 0-23. */
    fun timeBand(hour: Int): String = when (hour) {
        in 5..7 -> "DAWN"
        in 8..16 -> "DAY"
        in 17..18 -> "DUSK"
        else -> "NIGHT"
    }

    fun timeBandLabel(hour: Int): String = when (timeBand(hour)) {
        "DAWN" -> "朝"
        "DAY" -> "昼"
        "DUSK" -> "夕方"
        else -> "夜"
    }

    /** Open-Meteo WMO weather code -> coarse kind. */
    fun weatherFromCode(code: Int): String = when (code) {
        0, 1 -> "CLEAR"
        2, 3 -> "CLOUD"
        45, 48 -> "FOG"
        in 51..67, in 80..82 -> "RAIN"
        in 71..77, 85, 86 -> "SNOW"
        in 95..99 -> "THUNDER"
        else -> "CLOUD"
    }

    fun weatherLabel(weather: String): String = when (weather) {
        "CLEAR" -> "晴れ"
        "CLOUD" -> "くもり"
        "FOG" -> "霧"
        "RAIN" -> "雨"
        "SNOW" -> "雪"
        "THUNDER" -> "雷雨"
        else -> "天気不明"
    }

    /**
     * Element favoured by the current conditions: weather
     * first (rain -> water, thunder -> lightning, snow/fog
     * -> dark/light), then time of day (night -> dark,
     * dawn -> light, dusk -> fire, day -> grass).
     * [hour] < 0 means the clock was not observed.
     */
    fun favoredElement(weather: String, hour: Int): String =
        when (weather) {
            "RAIN" -> "水"
            "THUNDER" -> "雷"
            "SNOW" -> "光"
            "FOG" -> "闇"
            else -> when {
                hour < 0 -> ""
                timeBand(hour) == "NIGHT" -> "闇"
                timeBand(hour) == "DAWN" -> "光"
                timeBand(hour) == "DUSK" -> "火"
                else -> "草"
            }
        }

    private val OPPOSED = mapOf(
        "火" to "水", "水" to "火", "草" to "雷",
        "雷" to "草", "光" to "闇", "闇" to "光")

    /** Stat modifier percent for an enemy of [element] under
     *  the current conditions: favoured +15, opposed -10. */
    fun strengthPercentFor(
        element: String, weather: String, hour: Int
    ): Int {
        val favored = favoredElement(weather, hour)
        return when {
            favored.isBlank() -> 100
            element == favored -> 115
            OPPOSED[favored] == element -> 90
            else -> 100
        }
    }

    /** Condition-limited rares only appear at night/dawn/dusk
     *  or in notable weather — not on a plain clear day. */
    fun rareEligible(weather: String, hour: Int): Boolean =
        weather in setOf("RAIN", "THUNDER", "SNOW", "FOG") ||
            (hour >= 0 && timeBand(hour) != "DAY")

    fun conditionLabel(weather: String, hour: Int): String =
        when {
            weather == "RAIN" -> "雨限定"
            weather == "THUNDER" -> "雷雨限定"
            weather == "SNOW" -> "雪限定"
            weather == "FOG" -> "霧限定"
            hour >= 0 && timeBand(hour) == "NIGHT" -> "夜限定"
            hour >= 0 && timeBand(hour) == "DAWN" -> "朝限定"
            hour >= 0 && timeBand(hour) == "DUSK" -> "夕限定"
            else -> "限定"
        }

    /** Species that can appear as the condition-limited rare:
     *  the sturdier half of the favoured element's species. */
    fun conditionRarePool(weather: String, hour: Int)
        : List<SpeciesDef> {
        if (!rareEligible(weather, hour)) return emptyList()
        val favored = favoredElement(weather, hour)
        if (favored.isBlank()) return emptyList()
        val same = SpeciesCatalog.all
            .filter { it.element == favored }
            .sortedByDescending { it.hpMod + it.atkMod }
        return same.take(maxOf(1, same.size / 2))
    }

    // ---------------------------------------------------------- territory

    fun territoryOf(state: QuestState, cellId: String): Territory? =
        state.territories.firstOrNull { it.cellId == cellId }

    fun claimTerritory(
        state: QuestState, cellId: String,
        lat: Double, lon: Double, element: String,
        lordSpecies: String, today: Long, nowHour: Long
    ): QuestState {
        val center = cellCenter(cellId)
        val territory = Territory(
            cellId = cellId,
            centerLat = center?.first ?: lat,
            centerLon = center?.second ?: lon,
            element = element.ifBlank { cellElement(cellId) },
            lordSpecies = lordSpecies,
            claimedDay = today,
            lastClaimHour = nowHour,
            defenseDueDay = today + DEFENSE_INTERVAL_DAYS)
        return state.copy(
            territories = state.territories
                .filter { it.cellId != cellId } + territory)
    }

    fun registerWifiBase(
        state: QuestState, hash: String, cellId: String,
        lat: Double, lon: Double, today: Long
    ): QuestState {
        if (hash.isBlank()) return state
        if (state.wifiBases.any { it.hash == hash }) return state
        return state.copy(wifiBases = state.wifiBases + WifiBase(
            hash = hash, cellId = cellId, lat = lat, lon = lon,
            registeredDay = today))
    }

    /** "NONE" / "DUE" (defense available) / "LOST" (grace over). */
    fun defenseStatus(territory: Territory, today: Long): String =
        when {
            today < territory.defenseDueDay -> "NONE"
            today <= territory.defenseDueDay +
                DEFENSE_GRACE_DAYS -> "DUE"
            else -> "LOST"
        }

    /**
     * Removes territories whose defense was ignored past the
     * grace period. Returns the new state and the lost cells.
     * Called when the map/town is observed — never mid-battle.
     */
    fun applyDefenseExpiry(
        state: QuestState, today: Long
    ): Pair<QuestState, List<Territory>> {
        val lost = state.territories
            .filter { defenseStatus(it, today) == "LOST" }
        if (lost.isEmpty()) return state to emptyList()
        val lostIds = lost.map { it.cellId }.toSet()
        return state.copy(
            territories = state.territories
                .filter { it.cellId !in lostIds }) to lost
    }

    fun defenseVictory(
        state: QuestState, cellId: String, today: Long
    ): QuestState = state.copy(
        territories = state.territories.map {
            if (it.cellId == cellId) it.copy(
                defenseDueDay = today + DEFENSE_INTERVAL_DAYS)
            else it
        })

    fun loseTerritory(state: QuestState, cellId: String): QuestState =
        state.copy(territories = state.territories
            .filter { it.cellId != cellId })

    fun allyBonusPercent(state: QuestState, cellId: String): Int =
        if (cellId.isNotBlank() &&
            territoryOf(state, cellId) != null)
            ALLY_BONUS_PERCENT else 0

    // ---------------------------------------------------------- income

    /** Gold currently accrued across all territories. */
    fun incomeDue(state: QuestState, nowHour: Long): Int =
        state.territories.sumOf { territory ->
            val hours = (nowHour - territory.lastClaimHour)
                .coerceIn(0L, INCOME_CAP_HOURS)
            (hours * INCOME_GOLD_PER_HOUR).toInt()
        }

    data class IncomeResult(val gold: Int, val eggs: Int)

    /**
     * Claims accrued income: modest gold, plus a small egg
     * chance per territory left unclaimed for a day or more.
     */
    fun claimIncome(
        state: QuestState, nowHour: Long, rng: Random
    ): Pair<QuestState, IncomeResult> {
        val gold = incomeDue(state, nowHour)
        if (gold <= 0 && state.territories.isEmpty())
            return state to IncomeResult(0, 0)
        var eggs = 0
        for (territory in state.territories) {
            if (nowHour - territory.lastClaimHour >= 24 &&
                eggs == 0 && rng.nextInt(100) < 20) eggs++
        }
        val next = state.copy(
            territories = state.territories.map {
                it.copy(lastClaimHour = nowHour)
            },
            eggs = (state.eggs + eggs).coerceAtMost(999),
            tapRun = state.tapRun.copy(
                gold = (state.tapRun.gold + gold)
                    .coerceAtMost(999999)))
        return next to IncomeResult(gold, eggs)
    }

    // ---------------------------------------------------------- rare spawns

    /**
     * Refreshes rare spawns around the player. Deterministic
     * per cell + epoch hour, so reopening the map within the
     * same hour never rerolls or farms a new spawn. Expired
     * spawns are pruned. No spawn when conditions are plain.
     */
    fun refreshRareSpawns(
        state: QuestState, lat: Double, lon: Double,
        weather: String, hour: Int, nowHour: Long
    ): QuestState {
        val alive = state.rareSpawns
            .filter { it.expiresHour > nowHour }
        val pool = conditionRarePool(weather, hour)
        if (pool.isEmpty())
            return if (alive.size == state.rareSpawns.size) state
            else state.copy(rareSpawns = alive)
        val cell = cellId(lat, lon)
        // One live spawn near the player at a time (the spawn
        // offset can cross a cell border, so gate by distance).
        if (alive.any {
                distanceMeters(lat, lon, it.lat, it.lon) < 700.0
            })
            return state.copy(rareSpawns = alive)
        val seed = (cell + "|" + nowHour + "|" + weather)
            .fold(1125899906842597L) { acc, c -> acc * 31 + c.code }
        val rng = Random(seed)
        if (rng.nextInt(100) >= 45)
            return state.copy(rareSpawns = alive)
        val def = pool[rng.nextInt(pool.size)]
        // Offset up to ~250m so the player walks a little.
        val dLat = (rng.nextDouble() - 0.5) * 0.0045
        val dLon = (rng.nextDouble() - 0.5) * 0.0045
        val spawn = RareSpawn(
            id = "rare-" + cell + "-" + nowHour,
            species = def.name,
            element = def.element,
            lat = lat + dLat,
            lon = lon + dLon,
            expiresHour = nowHour + RARE_SPAWN_LIFETIME_HOURS,
            conditionLabel = conditionLabel(weather, hour))
        return state.copy(rareSpawns = alive + spawn)
    }

    /** Distance gate for challenging a rare marker. */
    fun rareDistanceMeters(
        spawn: RareSpawn, lat: Double, lon: Double
    ): Double = distanceMeters(lat, lon, spawn.lat, spawn.lon)

    fun canChallengeRare(
        spawn: RareSpawn, lat: Double, lon: Double
    ): Boolean =
        rareDistanceMeters(spawn, lat, lon) <=
            RARE_CHALLENGE_METERS
}
