package dev.glyphlife.monsterquest.model

import dev.glyphlife.monsterquest.pixel.DungeonLight
import dev.glyphlife.monsterquest.pixel.MonsterBodyType
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/** Mystery-dungeon core, modelled on the Pokemon Mystery Dungeon
 * loop: 8-direction grid movement, one action per turn for everyone,
 * party members follow and fight beside the leader, hunger drains
 * as you walk, hidden traps, a boss floor every 5 floors, and
 * defeated monsters sometimes ask to join (recruitment replaces
 * both summoning and capture). Town functions stay shortcut panels.
 * The run is session-only; bag, storage and maxDepth persist. */
data class DungeonEnemy(
    val foe: WildMonster, val hp: Int, val x: Int, val y: Int,
    /** Turns left unable to act (grass/thunder skills). */
    val sleep: Int = 0,
    /** Turns until this foe can spit a ranged field orb again. */
    val cool: Int = 0
)

/** A lingering elemental field on one floor tile. */
data class FieldTile(
    val kind: String, val x: Int, val y: Int, val turns: Int
)

data class DungeonFollower(
    val monster: WildMonster, val hp: Int, val x: Int, val y: Int
)

data class FloorItem(val kind: String, val x: Int, val y: Int)

data class FloorTrap(val kind: String, val x: Int, val y: Int)

/** At most one in-dungeon event per floor: a wandering merchant
 *  ("MERCHANT", with a rolled [stock] of 3 item kinds) or a lost
 *  monster waiting for rescue ("RESCUE"). NPCs never move, never
 *  fight and are never attacked; stepping onto the tile triggers
 *  the event. [done] retires it. */
data class FloorEvent(
    val kind: String, val x: Int, val y: Int,
    val species: String = "",
    val stock: List<String> = emptyList(),
    val done: Boolean = false
)

/** A one-shot particle-effect trigger for the UI, produced while
 *  a turn resolves (explosions, poison ticks, shocks). The UI
 *  drains the list by identity each time it changes; the model
 *  clears it at the start of the next player action. [kind] is a
 *  ParticleFx sprite key. */
data class FxEvent(val kind: String, val x: Int, val y: Int)

/** A one-shot combat-motion trigger for the UI, produced while
 *  a turn resolves. Mirrors the [FxEvent] mailbox: the UI drains
 *  the list by identity each time it changes, and the model
 *  clears it at the start of the next player action. [motion] is
 *  a DotomataArt motion key ("attack" / "hit" / "down") and
 *  (x, y) is the actor's tile; [species] names the actor so the
 *  UI can draw its motion frame even after the actor left the
 *  field (a fallen follower is removed from the party at once).
 *  Motion playback is purely visual — it never delays a turn. */
data class MotionEvent(val motion: String, val x: Int, val y: Int,
    val species: String = "")

/** Phase 4b symbol encounter: a visible enemy wandering the
 *  floor. Contact starts a command battle. [kind] is NORMAL,
 *  CARRIER (guaranteed part drop), FOE (wandering strong enemy,
 *  guaranteed affixed part) or BOSS (guards the stairs). Facing
 *  decides preemptive strikes: touching from behind. */
data class EnemySymbol(
    val id: String, val foe: WildMonster, val x: Int, val y: Int,
    val faceX: Int = 0, val faceY: Int = 1,
    val kind: String = "NORMAL",
    /** Victory drops the vault key (when no key lies on the floor). */
    val keyCarrier: Boolean = false,
    /** Phase 6 continuous position in tile units (integer =
     *  tile centre). [UNSET_POS] means "spawn at tile centre"
     *  so old constructions / saves need no migration. */
    val fx: Float = UNSET_POS, val fy: Float = UNSET_POS,
    /** Continuous facing (unit vector). */
    val faceFx: Float = 0f, val faceFy: Float = 1f,
    /** Wander steering state (Phase 6). */
    val wanderX: Float = 0f, val wanderY: Float = 0f,
    val wanderTimer: Float = 0f
) {
    companion object { const val UNSET_POS = -999f }
}

/** Phase 4b terrain tile: LAVA (damage unless a fire part is in
 *  the party) or WATER (symbols move twice unless a water part
 *  is in the party). Never blocks the only route. */
data class TerrainTile(val kind: String, val x: Int, val y: Int)

/** Phase 4b locked vault （鍵付き宝物庫） on one floor tile. */
data class VaultState(val x: Int, val y: Int,
    val opened: Boolean = false)

data class DungeonRun(
    val active: Boolean = false,
    /** Exploration area: "cave", "forest", "ocean" or "volcano". */
    val area: String = "cave",
    val depth: Int = 1,
    val grid: List<String> = emptyList(),
    val px: Int = 1,
    val py: Int = 1,
    val faceX: Int = 0,
    val faceY: Int = 1,
    val hp: Int = DungeonRules.MAX_HP,
    val attackBonus: Int = 0,
    /** Turns of torchlight left (widens the light radius on
     *  dark floors). */
    val torchTurns: Int = 0,
    val enemies: List<DungeonEnemy> = emptyList(),
    val followers: List<DungeonFollower> = emptyList(),
    val items: List<FloorItem> = emptyList(),
    val fields: List<FieldTile> = emptyList(),
    /** Floor flavour: normal/treasure/spring/poison/house/maze/open. */
    val floorKind: String = "normal",
    /** True when this floor's terrain came from the WFC cave
     *  generator instead of the room-based one. */
    val wfc: Boolean = false,
    val traps: List<FloorTrap> = emptyList(),
    /** The floor's single event NPC, if one was rolled. */
    val event: FloorEvent? = null,
    /** One-shot effect triggers from the latest action. */
    val fx: List<FxEvent> = emptyList(),
    /** One-shot combat-motion triggers from the latest action. */
    val motions: List<MotionEvent> = emptyList(),
    /** Command-RPG battle in progress (redesign Phase 1);
     *  exploration is paused while this is non-null. */
    val battle: CommandBattle? = null,
    /** Current HP per own-body id during this run. */
    val partyHp: Map<String, Int> = emptyMap(),
    /** Steps before another random encounter can trigger. */
    val encounterGrace: Int = 0,
    /** Boss depth already cleared on this run, so re-entering
     *  the floor state never retriggers its boss battle. */
    val bossClearedDepth: Int = 0,
    /** Phase 4b symbol encounters on this floor. */
    val symbols: List<EnemySymbol> = emptyList(),
    /** Explored cells (y * MAP_W + x) for visibility/minimap. */
    val explored: Set<Int> = emptySet(),
    val terrain: List<TerrainTile> = emptyList(),
    val vault: VaultState? = null,
    /** Breakable wall cells (encoded), opened by claw/hammer
     *  parts grafted on party bodies. Never a required route. */
    val breakables: Set<Int> = emptySet(),
    /** Trap cells the player has come adjacent to (revealed). */
    val discoveredTraps: Set<Int> = emptySet(),
    /** Terrain shape: "wfc" / "rooms" / "open". */
    val floorShape: String = "rooms",
    /** Gold/items gained on this dive; defeat loses half of
     *  each. Bodies, grafted parts, warehouse parts, eggs and
     *  territories are never lost. Session-only. */
    val diveGold: Int = 0,
    val diveItems: List<String> = emptyList(),
    /** Steps taken on this floor / since the last symbol spawn. */
    val floorSteps: Int = 0,
    val stepsSinceSpawn: Int = 0,
    /** Normal-symbol cap for this floor (respawn ceiling). */
    val symbolCap: Int = 0,
    val message: String = "",
    val log: List<String> = emptyList(),
    /** Phase 5 trial run （試練ラン）: EP battle budget for this
     *  dive only. Session-only like the rest of the run; normal
     *  exploration never has trialActive set. */
    val trialActive: Boolean = false,
    val trialEp: Int = 0,
    val trialEpMax: Int = 0,
    val trialDefeats: Int = 0,
    val trialBossDefeats: Int = 0,
    val trialDeepest: Int = 1,
    /** Phase 5 exploration traits, fixed at dive start. */
    val sightBonus: Int = 0,
    val wingCooldown: Int = 0,
    /** Phase 5 auto-result summary of the last finished battle. */
    val lastBattleResult: String = "",
    val battleResultSeq: Int = 0,
    /** Phase 6 continuous player position in tile units
     *  (integer = tile centre); [EnemySymbol.UNSET_POS] spawns
     *  at the (px, py) tile centre. px/py stay the logic tile
     *  (round of the continuous position) so every tile rule
     *  keeps working unchanged. Session-only like the run. */
    val posX: Float = EnemySymbol.UNSET_POS,
    val posY: Float = EnemySymbol.UNSET_POS,
    /** Continuous facing (unit vector); faceX/faceY keep the
     *  dominant-axis version for legacy rules / sprite dirs. */
    val faceFx: Float = 0f, val faceFy: Float = 1f,
    /** Distance walked toward the next egg-hatch step. */
    val eggDist: Float = 0f,
    /** Seconds of contact grace left (floor entry / flee /
     *  victory / wing pass), converted from encounterGrace. */
    val graceTimer: Float = 0f,
    /** Wing pass-through cooldown in tiles of distance. */
    val wingCooldownDist: Float = 0f,
    /** Symbol currently being passed through with wings;
     *  contact with it is suppressed until separation. */
    val wingPassId: String = "",
    /** Repeat-hazard (lava) tick timer while standing on it. */
    val hazardTimer: Float = 0f,
    /** Throttle for bump messages (vault / breakable / boss). */
    val bumpCooldown: Float = 0f
)

object DungeonRules {
    // One-shot effect kinds (ParticleFx sprite keys).
    const val FX_EXPLOSION = "EXPLOSION"
    const val FX_POISON = "POISON"
    const val FX_LIGHTNING = "LIGHTNING"
    const val FX_FIRE = "FIRE"
    const val FX_BIG_EXPLOSION = "BIG_EXPLOSION"
    const val FX_HEAL = "HEAL"
    const val FX_HOLY = "HOLY"
    const val FX_DRAIN = "DRAIN"
    const val FX_TELEPORT = "TELEPORT"
    const val FX_COIN = "COIN"
    const val FX_LEVELUP = "LEVELUP"
    const val FX_STAR = "STAR"
    const val FX_SLEEPING = "SLEEPING"
    const val FX_ARC = "ARC"
    const val FX_SUPERNOVA = "SUPERNOVA"
    const val FX_TORCH = "TORCH"

    // One-shot combat motions (DotomataArt motion keys).
    const val MOTION_ATTACK = "attack"
    const val MOTION_HIT = "hit"
    const val MOTION_DOWN = "down"

    /** Empties the one-shot effect and motion mailboxes; called
     *  at the start of every turn-advancing player action so each
     *  batch of triggers is delivered to the UI exactly once. */
    private fun drainFx(state: QuestState): QuestState =
        if (state.dungeonRun.fx.isEmpty() &&
            state.dungeonRun.motions.isEmpty()) state
        else state.copy(dungeonRun =
            state.dungeonRun.copy(fx = emptyList(),
                motions = emptyList()))

    /** Particle trigger for a rolled signature skill: status
     *  skills play over the defender at (tx, ty); drain skills
     *  play over the attacker at (ax, ay), who is healed by them.
     *  Other skills have no dedicated effect (yet). */
    private fun skillFx(run: DungeonRun, hit: HitResult,
        tx: Int, ty: Int, ax: Int, ay: Int): DungeonRun {
        val ev = when (hit.skill) {
            "ねむりごな" -> FxEvent(FX_SLEEPING, tx, ty)
            "しびれ" -> FxEvent(FX_ARC, tx, ty)
            "きらめき" -> FxEvent(FX_HOLY, tx, ty)
            "いやしのしずく" -> FxEvent(FX_HEAL, ax, ay)
            "シャドウバイト" -> FxEvent(FX_DRAIN, ax, ay)
            else -> return run
        }
        return run.copy(fx = run.fx + ev)
    }

    /** Motion triggers for one damage application: the attacker
     *  lunges ([attacker] is the attacker's tile, null for area
     *  or standing damage, which has no lunging actor), the
     *  defender flinches, and a lethal hit plays the defender's
     *  down pose. Purely visual — no numbers change here. */
    private fun hitMotions(run: DungeonRun,
        attacker: Pair<Int, Int>?, attackerSpecies: String,
        tx: Int, ty: Int, species: String,
        lethal: Boolean): DungeonRun {
        var out = run
        if (attacker != null) out = out.copy(motions = out.motions +
            MotionEvent(MOTION_ATTACK, attacker.first,
                attacker.second, attackerSpecies))
        out = out.copy(motions = out.motions +
            MotionEvent(MOTION_HIT, tx, ty, species))
        if (lethal) out = out.copy(motions = out.motions +
            MotionEvent(MOTION_DOWN, tx, ty, species))
        return out
    }

    const val MAX_HP = 100
    const val BAG_CAP = 12
    const val STORAGE_CAP = 40
    const val MAP_W = 19
    const val MAP_H = 25

    /** Phase 4b floor-shape mix, per area (normal non-boss
     *  floors): cave is WFC-heavy, ocean mixes WFC tidal pools
     *  with rooms, forest favours open rooms, volcano keeps
     *  rooms divided by lava terrain. Boss and special floors
     *  stay templated room floors. */
    const val WFC_CAVE_PERCENT = 70
    const val WFC_OCEAN_PERCENT = 40
    const val FOREST_OPEN_PERCENT = 60
    /** Contradiction restarts allowed per WFC floor before the
     *  room-based generator takes over as fallback. */
    const val WFC_MAX_RESTARTS = 50
    const val ITEM_SHOP_DEPTH = 2
    const val WEAPON_SHOP_DEPTH = 4
    const val RECRUIT_PERCENT = 15

    // ------------------------------------------------ final boss / rare

    /** Every 30th floor hosts the final boss instead of an area
     *  boss. Defeating it pays out big but never ends the run. */
    const val FINAL_BOSS_DEPTH = 30
    const val FINAL_BOSS_HP = 650
    /** Boss formula evaluated for the final boss: 8 + 30 + 6. */
    const val FINAL_BOSS_ATK = 44
    const val FINAL_BOSS_GOLD = 3000

    fun isFinalBossDepth(depth: Int): Boolean =
        depth > 0 && depth % FINAL_BOSS_DEPTH == 0

    fun isFinalBoss(foe: WildMonster): Boolean =
        foe.isBoss && foe.species == SpeciesCatalog.FINAL_BOSS.name

    /** Chance (%) that a wild spawn is a rare (shiny) variant:
     *  stats x1.2, kill gold x3, recruit chance x3. Bosses and
     *  event NPCs are never rare. */
    const val RARE_PERCENT = 2
    const val RARE_RECRUIT_PERCENT = RECRUIT_PERCENT * 3

    /** The merchant's markup: 1.5x the town shop price. */
    fun merchantPrice(kind: String): Int = itemPrice(kind) * 3 / 2

    val ITEM_KINDS = setOf("POTION", "POWER", "WARP", "APPLE",
        "TORCH", RETURN_KIND)

    /** Phase 4b escape item: usable anywhere in the dungeon
     *  (exploration or battle, boss included), returns to town
     *  keeping everything gained on the dive. */
    const val RETURN_KIND = "RETURN"

    /** Phase 4b vault key: floor pickup or carrier-symbol drop.
     *  Persistable in bag/storage, never sold. */
    const val VAULT_KEY_KIND = "VAULT_KEY"

    /** Throwable elemental orbs: they lay fields where they land. */
    val ORB_KINDS = listOf("ORB_FIRE", "ORB_WATER", "ORB_GRASS",
        "ORB_THUNDER", "ORB_LIGHT", "ORB_DARK")

    /** Item kinds the wandering merchant can stock (shop items,
     *  orbs and the torch). */
    val MERCHANT_POOL: List<String> = ITEM_KINDS.toList() +
        ORB_KINDS + STONE_KIND + EGG_KIND

    fun orbElement(kind: String): String? = when (kind) {
        "ORB_FIRE" -> "火"; "ORB_WATER" -> "水"; "ORB_GRASS" -> "草"
        "ORB_THUNDER" -> "雷"; "ORB_LIGHT" -> "光"; "ORB_DARK" -> "闇"
        else -> null
    }

    // ------------------------------------------------ naming magic

    /** The nameless magic stone: name it to fix its spell. */
    const val STONE_KIND = "STONE"

    /** A base-body egg; buying/picking one up increments
     *  QuestState.eggs instead of occupying the bag. */
    const val EGG_KIND = "EGG"

    /** Bag kind prefix for a named stone; the full kind is
     *  "STONE_NAMED:<id>" and the spell data lives in
     *  QuestState.namedStones under the same id. */
    const val NAMED_PREFIX = "STONE_NAMED:"

    fun namedKind(id: String): String = NAMED_PREFIX + id

    fun stoneIdOf(kind: String): String? =
        if (kind.startsWith(NAMED_PREFIX))
            kind.removePrefix(NAMED_PREFIX) else null

    /**
     * Save/load acceptance for bag and storage entries — the
     * filter that once silently wiped orb items. Named stones
     * survive only while their spell record exists in
     * [namedIds]. Exposed for tests.
     */
    fun isPersistableItem(kind: String, namedIds: Set<String>): Boolean =
        kind in ITEM_KINDS || kind in ORB_KINDS ||
            kind == STONE_KIND || kind == EGG_KIND ||
            kind == VAULT_KEY_KIND ||
            (stoneIdOf(kind)?.let { it in namedIds } == true)

    /** Bag/storage row label; named stones show their spell. */
    fun bagLabel(state: QuestState, kind: String): String {
        val id = stoneIdOf(kind)
        if (id != null) {
            val stone = state.namedStones.firstOrNull { it.id == id }
            if (stone != null) return "魔石「" + stone.spell.name +
                "」" + NamingMagic.describe(stone.spell)
        }
        return itemLabel(kind)
    }

    fun itemLabel(kind: String): String = when (kind) {
        "POTION" -> "回復薬"
        "POWER" -> "ちからのタネ"
        "WARP" -> "帰還のオーブ"
        "APPLE" -> "リンゴ"
        "TORCH" -> "たいまつ"
        "ORB_FIRE" -> "ほのおの玉"
        "ORB_WATER" -> "みずの玉"
        "ORB_GRASS" -> "くさの玉"
        "ORB_THUNDER" -> "かみなりの玉"
        "ORB_LIGHT" -> "ひかりの玉"
        "ORB_DARK" -> "やみの玉"
        "STONE" -> "無銘の魔石"
        "EGG" -> "素体の卵"
        RETURN_KIND -> "帰還の羽"
        VAULT_KEY_KIND -> "宝物庫の鍵"
        else -> if (kind.startsWith(NAMED_PREFIX)) "命名済み魔石"
            else kind
    }

    fun itemPrice(kind: String): Int = when (kind) {
        in ORB_KINDS -> 60
        "POTION" -> 30
        "POWER" -> 80
        "WARP" -> 50
        "APPLE" -> 20
        "TORCH" -> 80
        RETURN_KIND -> 120
        "STONE" -> 500
        "EGG" -> OwnMonsterRules.EGG_PRICE
        else -> 0
    }

    fun weaponPrice(state: QuestState): Int = 150 + state.attackUpgrade * 100

    fun playerAttack(state: QuestState): Int =
        5 + state.companion.level + state.attackUpgrade * 2 +
            state.dungeonRun.attackBonus

    // ------------------------------------------------------------ floors

    private val forms = listOf(
        Triple("モコ", "草", MonsterBodyType.BEAST),
        Triple("フレア", "火", MonsterBodyType.DRAGON),
        Triple("アクア", "水", MonsterBodyType.AQUATIC),
        Triple("ギア", "雷", MonsterBodyType.MECHA),
        Triple("ルーン", "闇", MonsterBodyType.SPIRIT),
        Triple("ライゼル", "雷", MonsterBodyType.BEAST)
    )

    /** Armour that heals 1 HP per tile walked. */
    const val HEAL_BOOTS_ID = "step_heal_boots"

    /** Builds one wild monster from a species definition. Rare
     *  specimens get x1.2 HP and ATK (and keep the flag so the
     *  render path can hue-rotate their palette). */
    private fun foeOf(def: SpeciesDef, depth: Int, rng: Random,
        rare: Boolean): WildMonster {
        val hp = (30 + depth * 7 + def.hpMod).coerceAtLeast(8)
        val atk = (5 + depth + def.atkMod + rng.nextInt(0, 3))
            .coerceAtLeast(1)
        return WildMonster(
            id = "dun" + rng.nextInt(1_000_000_000).toString(),
            species = def.name,
            element = def.element,
            maxHp = if (rare) (hp * 1.2).toInt() else hp,
            attack = if (rare) (atk * 1.2).toInt().coerceAtLeast(1)
                else atk,
            bodyType = def.body.name,
            designSeed = "forge-v1",
            rare = rare
        )
    }

    private fun makeFoe(rng: Random, depth: Int, area: String = "cave"): WildMonster {
        val def = SpeciesCatalog.random(rng, area)
        val rare = rng.nextInt(100) < RARE_PERCENT
        return foeOf(def, depth, rng, rare)
    }

    private fun genFloor(depth: Int, rng: Random,
        area: String = "cave"): DungeonRun =
        genFloor(depth, rng, area, WFC_MAX_RESTARTS)

    /** Test hook: one floor with an explicit WFC restart cap
     *  (a negative cap forces the room-based fallback). */
    fun genFloorForTest(depth: Int, rng: Random, area: String,
        wfcMaxRestarts: Int): DungeonRun =
        genFloor(depth, rng, area, wfcMaxRestarts)

    private fun genFloor(depth: Int, rng: Random, area: String,
        wfcMaxRestarts: Int): DungeonRun {
        val kind = if (depth % 5 == 0) "normal"
            else when (rng.nextInt(100)) {
                in 0..11 -> "treasure"
                in 12..21 -> "spring"
                in 22..31 -> "poison"
                in 32..41 -> "house"
                in 42..47 -> "maze"
                in 48..53 -> "open"
                else -> "normal"
            }
        // Phase 4b floor-shape mix by area (normal floors only;
        // boss and floor-variety floors stay templated rooms):
        // cave WFC 70%, ocean WFC 40% (tidal pools), forest open
        // rooms 60%, volcano rooms (lava terrain divides them,
        // placed by the Phase 4b decorator). The shape decision
        // runs on a dedicated Random seeded by one draw from the
        // run's stream, so room floors keep their RNG behaviour
        // and a WFC failure falls back to rooms below.
        var wfcUsed = false
        var wfcTerrain: Array<CharArray>? = null
        var shape = "rooms"
        if (kind == "normal" && depth % 5 != 0) {
            val shapeRng = Random(rng.nextInt())
            val wfcPercent = when (area) {
                "cave" -> WFC_CAVE_PERCENT
                "ocean" -> WFC_OCEAN_PERCENT
                else -> 0
            }
            if (wfcPercent > 0 &&
                shapeRng.nextInt(100) < wfcPercent) {
                wfcTerrain = WfcFloor.generate(shapeRng,
                    wfcMaxRestarts)?.grid
                wfcUsed = wfcTerrain != null
                if (wfcUsed) shape = "wfc"
            } else if (area == "forest" &&
                shapeRng.nextInt(100) < FOREST_OPEN_PERCENT) {
                shape = "open"
            }
        }
        val g: Array<CharArray>
        val sx: Int
        val sy: Int
        val gx: Int
        val gy: Int
        if (wfcTerrain != null) {
            // WFC branch: the repaired terrain is one connected
            // region. Spawn on a random floor cell; the stairs go
            // to the cell with the greatest walking distance from
            // the spawn, so they are always reachable and far.
            g = wfcTerrain
            val floors = mutableListOf<Pair<Int, Int>>()
            for (y in 0 until MAP_H) for (x in 0 until MAP_W)
                if (g[y][x] == '.') floors += x to y
            val spawn = floors[rng.nextInt(floors.size)]
            sx = spawn.first
            sy = spawn.second
            val dist = IntArray(MAP_W * MAP_H) { -1 }
            val queue = mutableListOf(spawn)
            dist[sy * MAP_W + sx] = 0
            var head = 0
            var far = spawn
            while (head < queue.size) {
                val (cx, cy) = queue[head++]
                val d = dist[cy * MAP_W + cx]
                if (d > dist[far.second * MAP_W + far.first])
                    far = cx to cy
                for ((dx, dy) in listOf(
                    1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                    val nx = cx + dx
                    val ny = cy + dy
                    if (nx in 0 until MAP_W && ny in 0 until MAP_H &&
                        g[ny][nx] == '.' &&
                        dist[ny * MAP_W + nx] < 0) {
                        dist[ny * MAP_W + nx] = d + 1
                        queue += nx to ny
                    }
                }
            }
            gx = far.first
            gy = far.second
        } else {
            g = Array(MAP_H) { CharArray(MAP_W) { '#' } }
            data class Room(val x: Int, val y: Int, val w: Int,
                val h: Int) {
                val cx get() = x + w / 2
                val cy get() = y + h / 2
            }
            val rooms = mutableListOf<Room>()
            var attempts = 0
            val roomTarget = when {
                kind == "maze" -> 8
                shape == "open" -> 5
                else -> 6
            }
            while (rooms.size < roomTarget && attempts < 80) {
                attempts++
                val w = when {
                    kind == "maze" -> rng.nextInt(3, 6)
                    shape == "open" -> rng.nextInt(5, 10)
                    else -> rng.nextInt(4, 8)
                }
                val h = when {
                    kind == "maze" -> rng.nextInt(3, 6)
                    shape == "open" -> rng.nextInt(4, 8)
                    else -> rng.nextInt(4, 7)
                }
                val x = rng.nextInt(1, MAP_W - w - 1)
                val y = rng.nextInt(1, MAP_H - h - 1)
                val r = Room(x, y, w, h)
                if (rooms.any {
                    x < it.x + it.w + 1 && x + w + 1 > it.x &&
                        y < it.y + it.h + 1 && y + h + 1 > it.y
                }) continue
                rooms += r
            }
            if (rooms.size < 2) {
                rooms.clear()
                rooms += Room(2, 2, 8, 8)
                rooms += Room(10, 15, 7, 7)
            }
            for (r in rooms) for (yy in r.y until r.y + r.h)
                for (xx in r.x until r.x + r.w) g[yy][xx] = '.'
            fun carveH(x0: Int, x1: Int, y: Int) {
                for (x in minOf(x0, x1)..maxOf(x0, x1))
                    g[y][x] = '.'
            }
            fun carveV(y0: Int, y1: Int, x: Int) {
                for (y in minOf(y0, y1)..maxOf(y0, y1))
                    g[y][x] = '.'
            }
            for (i in 1 until rooms.size) {
                val a = rooms[i - 1]; val b = rooms[i]
                if (rng.nextBoolean()) {
                    carveH(a.cx, b.cx, a.cy)
                    carveV(a.cy, b.cy, b.cx)
                } else {
                    carveV(a.cy, b.cy, a.cx)
                    carveH(a.cx, b.cx, b.cy)
                }
            }
            if (kind == "open" || shape == "open") {
                // Knock down walls with floor on at least 3
                // sides, opening the floor into one big hall.
                for (y in 1 until MAP_H - 1)
                    for (x in 1 until MAP_W - 1) {
                    if (g[y][x] != '#') continue
                    var n = 0
                    if (g[y][x - 1] == '.') n++
                    if (g[y][x + 1] == '.') n++
                    if (g[y - 1][x] == '.') n++
                    if (g[y + 1][x] == '.') n++
                    if (n >= 3) g[y][x] = '.'
                }
            }
            sx = rooms.first().cx
            sy = rooms.first().cy
            gx = rooms.last().cx
            gy = rooms.last().cy
        }
        g[gy][gx] = '>'
        val grid = g.map { String(it) }
        fun freeCell(far: Boolean, avoid: List<Pair<Int, Int>>): Pair<Int, Int>? {
            repeat(40) {
                val x = rng.nextInt(1, MAP_W - 1)
                val y = rng.nextInt(1, MAP_H - 1)
                if (g[y][x] != '.') return@repeat
                if ((x to y) in avoid) return@repeat
                val d = abs(x - sx) + abs(y - sy)
                if (far && d < 7) return@repeat
                return x to y
            }
            return null
        }
        val taken = mutableListOf<Pair<Int, Int>>()
        val enemies = (0 until (3 + depth).coerceAtMost(8)).mapNotNull {
            val c = freeCell(true, taken) ?: return@mapNotNull null
            taken += c
            val foe = makeFoe(rng, depth, area)
            DungeonEnemy(foe, foe.maxHp, c.first, c.second)
        }.toMutableList()
        if (kind == "house") {
            // A monster house: a packed cluster in one spot.
            val c = freeCell(true, taken)
            if (c != null) {
                taken += c
                val spots = mutableListOf(c)
                for (dx in -1..1) for (dy in -1..1) {
                    val nx = c.first + dx; val ny = c.second + dy
                    if (nx in 0 until MAP_W && ny in 0 until MAP_H &&
                        g[ny][nx] == '.' && (nx to ny) !in taken)
                        spots += nx to ny
                }
                for (s in spots.take(6)) {
                    taken += s
                    val foe = makeFoe(rng, depth, area)
                    enemies += DungeonEnemy(foe, foe.maxHp,
                        s.first, s.second)
                }
            }
        }
        // Boss floor every 5 floors: the area's dedicated boss
        // guards the stairs room. Every 30th floor the final boss
        // 深淵の王 takes its place instead, with explicit stats.
        if (depth % 5 == 0) {
            val isFinal = isFinalBossDepth(depth)
            val def = if (isFinal) SpeciesCatalog.FINAL_BOSS
                else SpeciesCatalog.bossFor(area)
            val boss = WildMonster(
                id = "boss" + rng.nextInt(1_000_000_000).toString(),
                species = def.name,
                element = def.element,
                maxHp = if (isFinal) FINAL_BOSS_HP
                    else 90 + depth * 16 + def.hpMod,
                attack = if (isFinal) FINAL_BOSS_ATK
                    else (8 + depth + def.atkMod).coerceAtLeast(1),
                bodyType = def.body.name,
                designSeed = "forge-v1",
                isBoss = true
            )
            val spots = listOf(
                gx + 1 to gy, gx - 1 to gy,
                gx to gy + 1, gx to gy - 1
            )
            val spot = spots.firstOrNull {
                it.first in 0 until MAP_W && it.second in 0 until MAP_H &&
                    g[it.second][it.first] == '.'
            } ?: (gx to gy)
            enemies += DungeonEnemy(boss, boss.maxHp, spot.first, spot.second)
        }
        // At most one event per floor, rolled before items and
        // traps so its cell stays clear. Final-boss floors host
        // no events; ordinary boss floors may.
        val event = rollEvent(depth, rng, area, freeCell(true, taken))
        if (event != null) taken += event.x to event.y
        val kinds = listOf("POTION", "APPLE", "APPLE", "POWER", "WARP",
            "TORCH", "ORB_GRASS", "ORB_FIRE", "ORB_WATER",
            RETURN_KIND)
        val itemCount = if (kind == "treasure") rng.nextInt(6, 8)
            else rng.nextInt(2, 4)
        val items = (0 until itemCount).mapNotNull {
            val c = freeCell(false, taken) ?: return@mapNotNull null
            taken += c
            FloorItem(kinds[rng.nextInt(kinds.size)], c.first, c.second)
        }.toMutableList()
        if (kind == "treasure") {
            repeat(3) {
                val c = freeCell(false, taken) ?: return@repeat
                taken += c
                items += FloorItem("GOLD", c.first, c.second)
            }
        }
        val traps = (0 until rng.nextInt(2, 4)).mapNotNull {
            val c = freeCell(false, taken) ?: return@mapNotNull null
            taken += c
            FloorTrap(if (rng.nextBoolean()) "DMG" else "WARP",
                c.first, c.second)
        }.toMutableList()
        // A blessing altar hides on about a third of floors.
        if (rng.nextInt(100) < 35) {
            val c = freeCell(false, taken)
            if (c != null) {
                taken += c
                traps += FloorTrap("ALTAR", c.first, c.second)
            }
        }
        val fields = mutableListOf<FieldTile>()
        if (kind == "spring") repeat(3) {
            val c = freeCell(false, taken) ?: return@repeat
            taken += c
            fields += FieldTile("SPRING", c.first, c.second, 999)
        }
        if (kind == "poison") repeat(8) {
            val c = freeCell(false, taken) ?: return@repeat
            taken += c
            fields += FieldTile("POISON", c.first, c.second, 999)
        }
        // Volcano floors are dotted with lava pools: permanent
        // fire fields (fire actors are immune by the field
        // rules). They keep clear of the stairs and the start.
        if (area == "volcano") {
            val avoid = taken + (sx to sy) + (gx to gy)
            repeat(rng.nextInt(4, 7)) {
                val c = freeCell(false, avoid) ?: return@repeat
                taken += c
                fields += FieldTile("FIRE", c.first, c.second, 999)
            }
        }
        // A nameless magic stone is a rare find (~5% of floors).
        // Rolled last so the streams above stay untouched.
        if (rng.nextInt(100) < 5) {
            val c = freeCell(false, taken)
            if (c != null) {
                taken += c
                items += FloorItem(STONE_KIND, c.first, c.second)
            }
        }
        var entry = "B" + depth + "F に降りた" +
            if (kind != "normal") "。" + floorKindName(kind) + "だ！"
            else ""
        if (wfcUsed) entry += if (area == "ocean")
            "。潮だまりの入り組んだ地形だ…" else "。うねる岩肌の洞窟だ…"
        if (shape == "open") entry += "。開けた森だ…"
        if (area == "volcano") entry += "。溶岩が煮えたぎっている…"
        if (isFinalBossDepth(depth)) entry += "。深淵の王が現れた…！"
        if (enemies.any { it.foe.rare })
            entry += " レアな個体だ！キラキラしている"
        return DungeonRun(
            active = true, area = area, depth = depth, grid = grid,
            px = sx, py = sy,
            enemies = enemies, items = items, traps = traps,
            fields = fields, floorKind = kind, wfc = wfcUsed,
            floorShape = shape,
            event = event,
            message = entry,
            log = listOf(entry)
        )
    }

    /**
     * Rolls the floor's single event (merchant ~12%, rescue
     * ~10%, otherwise none) at [cell]; null when the roll misses,
     * no far cell is free, or the floor hosts the final boss.
     * Exposed for tests.
     */
    fun rollEvent(depth: Int, rng: Random, area: String,
        cell: Pair<Int, Int>?): FloorEvent? {
        if (isFinalBossDepth(depth) || cell == null) return null
        return when (rng.nextInt(100)) {
            in 0..11 -> FloorEvent(
                kind = "MERCHANT", x = cell.first, y = cell.second,
                species = SpeciesCatalog.random(rng, area).name,
                stock = MERCHANT_POOL.shuffled(rng).take(3))
            in 12..21 -> FloorEvent(
                kind = "RESCUE", x = cell.first, y = cell.second,
                species = SpeciesCatalog.random(rng, area).name)
            else -> null
        }
    }

    /** Log note appended when a floor holds a rare specimen. */
    fun rareNote(run: DungeonRun): String =
        if (run.enemies.any { it.foe.rare })
            " レアな個体だ！キラキラしている" else ""

    fun walkable(run: DungeonRun, x: Int, y: Int): Boolean =
        y in run.grid.indices && x in 0 until MAP_W &&
            run.grid[y][x] != '#'

    private fun cheb(x0: Int, y0: Int, x1: Int, y1: Int): Int =
        max(abs(x0 - x1), abs(y0 - y1))

    /** Orthogonal distance: movement and attacks are 4-direction. */
    private fun manh(x0: Int, y0: Int, x1: Int, y1: Int): Int =
        abs(x0 - x1) + abs(y0 - y1)

    fun start(state: QuestState, rng: Random = Random.Default, area: String = "cave"): QuestState {
        val floor = genFloor(1, rng, area)
        // Party members follow the leader onto the field.
        val spots = listOf(
            floor.px - 1 to floor.py, floor.px + 1 to floor.py,
            floor.px to floor.py + 1
        )
        val followers = state.partyIds.mapNotNull {
            state.captures.firstOrNull { m -> m.id == it }
        }.mapIndexedNotNull { i, m ->
            val spot = spots.getOrNull(i)?.takeIf {
                walkable(floor, it.first, it.second)
            } ?: (floor.px to floor.py + 1)
            DungeonFollower(m, m.maxHp, spot.first, spot.second)
        }
        val base = recordDepth(state, area, 1)
        val entry = entryMessage(area) +
            (if (floor.floorKind != "normal")
                " " + floorKindName(floor.floorKind) + "だ！"
            else "") +
            (if (floor.wfc) " うねる岩肌の洞窟だ…" else "") +
            rareNote(floor)
        return base.copy(
            dungeonRun = floor.copy(
                followers = followers,
                message = entry,
                log = listOf(entry)
            ),
            dexSeen = base.dexSeen + seenOf(floor)
        ).let { checkAchievements(it) }
    }

    private fun entryMessage(area: String): String = when (area) {
        "forest" -> "もりに入った！ 階段（▼）を探そう"
        "ocean" -> "うみに入った！ 階段（▼）を探そう"
        "volcano" -> "かざんに入った！ 溶岩に気をつけろ。階段（▼）を探そう"
        else -> "ダンジョンに入った！ 階段（▼）を探そう"
    }

    // ------------------------------------------------------------ turns

    /** Species visible on a floor, boss prefixes stripped. */
    private fun seenOf(run: DungeonRun): Set<String> =
        run.enemies.map { it.foe.species.removePrefix("ボス") }.toSet()

    private fun say(run: DungeonRun, msg: String): DungeonRun = run.copy(
        message = msg, log = (run.log + msg).takeLast(4)
    )

    private fun sign(v: Int): Int = when {
        v > 0 -> 1; v < 0 -> -1; else -> 0
    }

    /** Recruitment roll after a foe falls. Exposed for tests. */
    fun tryRecruit(state: QuestState, runIn: DungeonRun, foe: WildMonster,
        rng: Random, chancePct: Int = RECRUIT_PERCENT): QuestState {
        if (foe.isBoss || state.captures.size >= 100) return state
        if (rng.nextInt(100) >= chancePct) return state
        val member = TalentRules.awaken(foe.copy(isBoss = false))
        val run = say(runIn,
            foe.species + " が仲間になりたがっている！ 仲間になった")
        return addMember(state, run, member)
    }

    /**
     * Adds [member] to the roster: encyclopedia seen/owned (and
     * the rare-species record), milestone payouts, and a party /
     * follower slot when there is room. Shared by recruitment and
     * rescue events. [runIn] already carries any log lines.
     */
    fun addMember(state: QuestState, runIn: DungeonRun,
        member: WildMonster): QuestState {
        val followersBefore = runIn.followers.size
        var run = runIn
        var next = state.copy(
            captures = state.captures + member,
            dungeonRun = run,
            dexSeen = state.dexSeen + member.species,
            dexOwned = state.dexOwned + member.species,
            dexRare = if (member.rare)
                state.dexRare + member.species else state.dexRare
        )
        // Encyclopedia milestone: every 10 newly owned species
        // pays out the tiers crossed.
        val tiers = next.dexOwned.size / 10
        if (tiers > next.dexRewardsClaimed) {
            var reward = 0
            for (t in next.dexRewardsClaimed + 1..tiers) {
                reward += dexReward(t)
            }
            run = say(run, "図鑑 " + tiers * 10 +
                "種達成！ ご褒美 +" + reward + "G")
            next = next.copy(
                tapRun = next.tapRun.copy(gold =
                    (next.tapRun.gold + reward).coerceAtMost(999999)),
                dexRewardsClaimed = tiers,
                dungeonRun = run
            )
        }
        if (next.partyIds.size < 3) {
            next = next.copy(partyIds = next.partyIds + member.id)
            if (run.followers.size < 3) {
                run = run.copy(
                    followers = run.followers + DungeonFollower(
                        member, member.maxHp, run.px, run.py)
                )
                next = next.copy(dungeonRun = run)
            }
        }
        // A new face joining the line-up gets a star burst where
        // it appears (the leader's tile).
        if (run.followers.size > followersBefore) {
            run = run.copy(fx = run.fx +
                FxEvent(FX_STAR, run.px, run.py))
            next = next.copy(dungeonRun = run)
        }
        return next
    }

    /** Gold paid when the owned-encyclopedia count crosses a
     *  milestone tier (tier 1 = 10 species, ..., tier 5 = all 50). */
    fun dexReward(tier: Int): Int = when (tier) {
        1 -> 500; 2 -> 1500; 3 -> 3000; 4 -> 6000; 5 -> 15000
        else -> 0
    }

    /** Records a reached depth globally and per area.
     *  Exposed for tests. */
    fun recordDepth(state: QuestState, area: String,
        depth: Int): QuestState {
        val per = state.maxDepthByArea[area] ?: 0
        return state.copy(
            maxDepth = maxOf(state.maxDepth, depth),
            maxDepthByArea = if (depth > per)
                state.maxDepthByArea + (area to depth)
            else state.maxDepthByArea
        )
    }

    // ------------------------------------------------------------ combat

    /** Attacker elements that beat the defender element. */
    private val STRONG = setOf(
        "火" to "草", "草" to "水", "水" to "火",
        "雷" to "水", "草" to "雷", "光" to "闇", "闇" to "光")

    /** Damage multiplier of an attack element against a defender. */
    fun effectiveness(atkEl: String, defEl: String): Double = when {
        (atkEl to defEl) in STRONG -> 1.5
        (defEl to atkEl) in STRONG -> 0.67
        else -> 1.0
    }

    fun effDamage(base: Int, atkEl: String, defEl: String): Int =
        (base * effectiveness(atkEl, defEl)).toInt().coerceAtLeast(1)

    fun effNote(atkEl: String, defEl: String): String =
        when (effectiveness(atkEl, defEl)) {
            1.5 -> " 効果ばつぐん！"
            0.67 -> " いまひとつ…"
            else -> ""
        }

    /** The two signature skills every monster of an element can
     *  carry: index 0 is the classic skill, index 1 the alternate.
     *  Each befriended monster picks one (WildMonster.skillChoice);
     *  wild enemies always use index 0. */
    fun skillNames(element: String): List<String> = when (element) {
        "火" -> listOf("かえん", "ひのこ")
        "水" -> listOf("いやしのしずく", "つらら")
        "草" -> listOf("ねむりごな", "つるのムチ")
        "雷" -> listOf("しびれ", "でんげき")
        "光" -> listOf("きらめき", "せいなるひかり")
        "闇" -> listOf("あんこく", "シャドウバイト")
        else -> listOf("なし")
    }

    fun skillName(element: String, choice: Int = 0): String =
        skillNames(element).getOrElse(choice) {
            skillNames(element).first()
        }

    fun skillNote(skill: String?): String =
        if (skill != null) " スキル「" + skill + "」！" else ""

    /** Outcome of one attack roll. [layField] asks the caller to
     *  lay that field kind on the defender's tile (ひのこ). */
    class HitResult(val dmg: Int, val skill: String?,
        val sleep: Int, val drain: Int,
        val layField: String? = null)

    /**
     * Rolls one attack: element effectiveness, then the attacker's
     * element skill. Status skills (sleep) only apply when the
     * defender is a dungeon enemy ([canStatus]); [attackerHpFrac]
     * drives the darkness skill (stronger while hurt).
     * [skillChoice] selects which of the element's two signature
     * skills can roll (0 = classic, 1 = alternate).
     */
    fun rollHit(base: Int, atkEl: String, defEl: String,
        rng: Random, canStatus: Boolean,
        attackerHpFrac: Double = 1.0,
        skillChoice: Int = 0): HitResult {
        var dmg = effDamage(base, atkEl, defEl)
        var skill: String? = null
        var sleep = 0
        var drain = 0
        var layField: String? = null
        if (skillChoice == 1) {
            when (atkEl) {
                "火" -> if (rng.nextInt(100) < 25) {
                    dmg = (dmg * 1.2).toInt(); skill = "ひのこ"
                    layField = "FIRE"
                }
                "水" -> if (rng.nextInt(100) < 30) {
                    dmg = (dmg * 1.5).toInt(); skill = "つらら"
                }
                "草" -> if (rng.nextInt(100) < 25) {
                    dmg = (dmg * 1.4).toInt(); skill = "つるのムチ"
                }
                "雷" -> if (rng.nextInt(100) < 25) {
                    dmg = (dmg * 1.6).toInt(); skill = "でんげき"
                }
                "光" -> if (rng.nextInt(100) < 25) {
                    dmg = (dmg * 1.5).toInt(); skill = "せいなるひかり"
                }
                "闇" -> if (rng.nextInt(100) < 30) {
                    dmg = (dmg * 1.1).toInt(); drain = dmg
                    skill = "シャドウバイト"
                }
            }
            return HitResult(dmg.coerceAtLeast(1), skill, sleep,
                drain, layField)
        }
        when (atkEl) {
            "火" -> if (rng.nextInt(100) < 25) {
                dmg = (dmg * 1.7).toInt(); skill = "かえん"
            }
            "水" -> if (rng.nextInt(100) < 30) {
                drain = dmg; skill = "いやしのしずく"
            }
            "草" -> if (canStatus && rng.nextInt(100) < 25) {
                sleep = 2; skill = "ねむりごな"
            }
            "雷" -> if (canStatus && rng.nextInt(100) < 25) {
                sleep = 1; skill = "しびれ"
            }
            "光" -> if (rng.nextInt(100) < 25) {
                dmg = (dmg * 1.2).toInt(); drain = dmg / 2
                skill = "きらめき"
            }
            "闇" -> if (attackerHpFrac < 0.5) {
                dmg = (dmg * 1.4).toInt(); skill = "あんこく"
            }
        }
        return HitResult(dmg.coerceAtLeast(1), skill, sleep, drain)
    }

    // ------------------------------------------------------------ fields

    /** Display name of a floor flavour ("" for normal floors). */
    fun floorKindName(kind: String): String = when (kind) {
        "treasure" -> "宝物フロア"
        "spring" -> "泉のフロア"
        "poison" -> "毒沼フロア"
        "house" -> "モンスターハウス"
        "maze" -> "迷路フロア"
        "open" -> "大広間フロア"
        else -> ""
    }

    /** The field a ranged orb of this element lays, if any. */
    fun fieldKindFor(element: String): String? = when (element) {
        "草" -> "POISON"; "火" -> "FIRE"; "水" -> "WATER"; else -> null
    }

    fun fieldName(kind: String): String = when (kind) {
        "POISON" -> "毒"; "FIRE" -> "炎"; "GAS" -> "ガス"
        "THORN" -> "バラのトゲ"; "DARK" -> "闇"
        "SPRING" -> "泉"; else -> "水"
    }

    /** Damage for standing on a field; some elements are immune
     *  to their own field. */
    /** Standing damage; a negative value heals (darkness feeds
     *  darkness). Gas ignores water and hurts everyone; thorns
     *  spare grass. */
    fun fieldDamage(kind: String, element: String): Int = when (kind) {
        "POISON" -> if (element == "草") 0 else 6
        "FIRE" -> if (element == "火") 0 else 10
        "GAS" -> 5
        "THORN" -> if (element == "草") 0 else 8
        "DARK" -> if (element == "闇") -5 else 5
        "SPRING" -> -8
        else -> 0
    }

    /**
     * Lays a field tile, applying the cleansing rules: water
     * purifies poison and fire around it, and poison/fire landing
     * on water is cleansed away instead. Exposed for tests.
     */
    fun addField(run: DungeonRun, kind: String, x: Int,
        y: Int): DungeonRun {
        // Poison stacked on poison spreads to the ring around it.
        if (kind == "POISON" && run.fields.any {
            it.kind == "POISON" && it.x == x && it.y == y
        }) {
            var out = run.fields
            for (dx in -1..1) for (dy in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nx = x + dx; val ny = y + dy
                if (!walkable(run, nx, ny)) continue
                if (out.any { it.x == nx && it.y == ny }) continue
                out = out + FieldTile("POISON", nx, ny, 6)
            }
            return run.copy(fields = out)
        }
        var fields = run.fields
        if (kind == "WATER") {
            fields = fields.filterNot {
                (it.kind == "POISON" || it.kind == "FIRE") &&
                    cheb(it.x, it.y, x, y) <= 1
            }
        } else {
            if (fields.any {
                it.kind == "WATER" && it.x == x && it.y == y
            }) return run
            fields = fields.filterNot { it.x == x && it.y == y }
        }
        val turns = when (kind) {
            "FIRE" -> 4; "GAS" -> 5; else -> 6
        }
        return run.copy(fields = fields + FieldTile(kind, x, y, turns))
    }

    /** Lays the shooter's element field; light purifies instead. */
    private fun layField(run: DungeonRun, element: String, x: Int,
        y: Int): DungeonRun {
        // Darkness and any other element cancel each other out.
        if (element == "闇") {
            val touched = run.fields.filter {
                cheb(it.x, it.y, x, y) <= 1 }
            if (touched.isNotEmpty()) {
                return run.copy(fields = run.fields - touched.toSet())
            }
            return addField(run, "DARK", x, y)
        }
        if (run.fields.any {
            it.kind == "DARK" && cheb(it.x, it.y, x, y) <= 1
        }) {
            return run.copy(fields = run.fields.filterNot {
                it.kind == "DARK" && cheb(it.x, it.y, x, y) <= 1 })
        }
        if (element == "光") {
            return run.copy(fields = run.fields.filterNot {
                cheb(it.x, it.y, x, y) <= 1 })
        }
        // A grass orb landing on fire erupts into a fire pillar.
        if (element == "草") {
            val fire = run.fields.firstOrNull {
                it.kind == "FIRE" && cheb(it.x, it.y, x, y) <= 1 }
            if (fire != null) {
                var r = run.copy(fields = run.fields - fire)
                for (dx in -1..1) for (dy in -1..1) {
                    val fx = x + dx; val fy = y + dy
                    if (walkable(r, fx, fy)) {
                        r = addField(r, "FIRE", fx, fy)
                    }
                }
                return r
            }
        }
        val kind = fieldKindFor(element) ?: return run
        return addField(run, kind, x, y)
    }

    /**
     * Ranged attack in the facing direction (up to 4 tiles, walls
     * block). The orb carries the first follower's element, or the
     * companion's when solo, and lays that element's field where
     * it lands.
     */
    fun shoot(stateIn: QuestState,
        rng: Random = Random.Default): QuestState {
        val state = drainFx(stateIn)
        val run = state.dungeonRun
        if (!run.active) return state
        val shooter = run.followers.firstOrNull()?.monster
        val el = shooter?.element ?: state.companion.element
        val choice = shooter?.skillChoice
            ?: state.companion.skillChoice
        var endX = run.px; var endY = run.py
        var target: DungeonEnemy? = null
        for (s in 1..4) {
            val nx = run.px + run.faceX * s
            val ny = run.py + run.faceY * s
            if (!walkable(run, nx, ny)) break
            endX = nx; endY = ny
            target = run.enemies.firstOrNull {
                it.hp > 0 && it.x == nx && it.y == ny
            }
            if (target != null) break
        }
        var next = state
        var r = run
        if (target != null) {
            val hit = rollHit((playerAttack(state) * 0.9).toInt(),
                el, target.foe.element, rng, canStatus = true,
                skillChoice = choice)
            val hp = (target.hp - hit.dmg).coerceAtLeast(0)
            r = r.copy(
                enemies = r.enemies.map {
                    if (it === target) it.copy(hp = hp,
                        sleep = maxOf(it.sleep, hit.sleep)) else it
                },
                hp = (r.hp + hit.drain).coerceAtMost(MAX_HP))
            r = say(r, "遠距離攻撃！ " + target.foe.species + " に " +
                hit.dmg + effNote(el, target.foe.element) +
                skillNote(hit.skill))
            r = skillFx(r, hit, target.x, target.y, run.px, run.py)
            r = hitMotions(r, run.px to run.py,
                state.companion.name, target.x, target.y,
                target.foe.species, hp <= 0)
            next = next.copy(dungeonRun = r)
            if (hp <= 0) {
                next = killReward(next, r, target, rng)
                r = next.dungeonRun
            }
            r = layField(r, el, target.x, target.y)
        } else if (endX != run.px || endY != run.py) {
            r = layField(say(r, "遠距離攻撃！"), el, endX, endY)
        } else {
            r = say(r, "遠距離攻撃！ 壁に阻まれた")
        }
        next = next.copy(dungeonRun = r)
        // Thunder landing near water shocks everything on it.
        if (el == "雷" && r.fields.any {
            it.kind == "WATER" && cheb(it.x, it.y, endX, endY) <= 1
        }) {
            next = next.copy(dungeonRun = say(next.dungeonRun,
                "感電！"))
            next = applyShock(next, endX, endY, rng)
            if (!next.dungeonRun.active) return next
        }
        next = resolveReactions(next, rng)
        if (!next.dungeonRun.active) return next
        return endTurn(next, rng, run.px to run.py)
    }

    /** Area damage hitting every actor around a centre tile.
     *  [fxKind] picks the particle burst: the gas explosion
     *  (30 dmg) gets the big one, the rest the standard one. */
    private fun applyExplosion(state: QuestState, cx: Int, cy: Int,
        radius: Int, dmg: Int, rng: Random,
        fxKind: String = FX_EXPLOSION): QuestState {
        var next = state.copy(dungeonRun = state.dungeonRun.copy(
            fx = state.dungeonRun.fx + FxEvent(fxKind, cx, cy)))
        var run = next.dungeonRun
        for (e in run.enemies.toList()) {
            if (e.hp <= 0 || cheb(e.x, e.y, cx, cy) > radius) continue
            val hp = (e.hp - dmg).coerceAtLeast(0)
            run = run.copy(enemies = run.enemies.map {
                if (it === e) it.copy(hp = hp) else it })
            run = hitMotions(run, null, "", e.x, e.y,
                e.foe.species, hp <= 0)
            next = next.copy(dungeonRun = run)
            if (hp <= 0) {
                next = killReward(next, run, e, rng)
                run = next.dungeonRun
            }
        }
        for (f in run.followers.toList()) {
            if (cheb(f.x, f.y, cx, cy) > radius) continue
            val hp = (f.hp - dmg).coerceAtLeast(0)
            run = if (hp <= 0) {
                say(run.copy(followers = run.followers - f),
                    f.monster.species + " は倒れた… 街で休んでいる")
            } else {
                run.copy(followers = run.followers.map {
                    if (it === f) it.copy(hp = hp) else it })
            }
            run = hitMotions(run, null, "", f.x, f.y,
                f.monster.species, hp <= 0)
            next = next.copy(dungeonRun = run)
        }
        if (cheb(run.px, run.py, cx, cy) <= radius) {
            val hp = (run.hp - dmg).coerceAtLeast(0)
            run = run.copy(hp = hp)
            run = hitMotions(run, null, "", run.px, run.py,
                state.companion.name, hp <= 0)
            next = next.copy(dungeonRun = run)
            if (hp <= 0) {
                return next.copy(dungeonRun = say(
                    run.copy(active = false), "やられた… 街に戻った"))
            }
        }
        return next
    }

    /** Thunder on water: everything standing on water nearby is
     *  shocked (and enemies are stunned). */
    private fun applyShock(state: QuestState, cx: Int, cy: Int,
        rng: Random): QuestState {
        var next = state
        var run = next.dungeonRun
        fun onWater(x: Int, y: Int) = run.fields.any {
            it.kind == "WATER" && it.x == x && it.y == y }
        for (e in run.enemies.toList()) {
            if (e.hp <= 0 || cheb(e.x, e.y, cx, cy) > 2 ||
                !onWater(e.x, e.y)) continue
            val hp = (e.hp - 15).coerceAtLeast(0)
            run = run.copy(
                fx = run.fx + FxEvent(FX_LIGHTNING, e.x, e.y),
                enemies = run.enemies.map {
                if (it === e) it.copy(hp = hp,
                    sleep = maxOf(it.sleep, 1)) else it })
            run = hitMotions(run, null, "", e.x, e.y,
                e.foe.species, hp <= 0)
            next = next.copy(dungeonRun = run)
            if (hp <= 0) {
                next = killReward(next, run, e, rng)
                run = next.dungeonRun
            }
        }
        for (f in run.followers.toList()) {
            if (cheb(f.x, f.y, cx, cy) > 2 ||
                !onWater(f.x, f.y)) continue
            val hp = (f.hp - 15).coerceAtLeast(0)
            run = run.copy(fx = run.fx +
                FxEvent(FX_LIGHTNING, f.x, f.y))
            run = if (hp <= 0) {
                say(run.copy(followers = run.followers - f),
                    f.monster.species + " は倒れた… 街で休んでいる")
            } else {
                run.copy(followers = run.followers.map {
                    if (it === f) it.copy(hp = hp) else it })
            }
            run = hitMotions(run, null, "", f.x, f.y,
                f.monster.species, hp <= 0)
            next = next.copy(dungeonRun = run)
        }
        if (cheb(run.px, run.py, cx, cy) <= 2 &&
            onWater(run.px, run.py)) {
            val hp = (run.hp - 15).coerceAtLeast(0)
            run = run.copy(hp = hp, fx = run.fx +
                FxEvent(FX_LIGHTNING, run.px, run.py))
            run = hitMotions(run, null, "", run.px, run.py,
                state.companion.name, hp <= 0)
            next = next.copy(dungeonRun = run)
            if (hp <= 0) {
                return next.copy(dungeonRun = say(
                    run.copy(active = false), "やられた… 街に戻った"))
            }
        }
        return next
    }

    /**
     * Resolves reactions between neighbouring field tiles:
     * fire+water = steam explosion, poison+fire = gas (water
     * cannot clear it), poison+water = rose thorns, thorn+fire =
     * burning burst, gas+fire = big explosion, darkness cancels
     * anything it touches. Exposed for tests.
     */
    fun resolveReactions(state: QuestState,
        rng: Random): QuestState {
        var next = state
        var guard = 0
        while (guard++ < 4 && next.dungeonRun.active) {
            val run = next.dungeonRun
            var reacted = false
            outer@ for (i in run.fields.indices) {
                for (j in i + 1 until run.fields.size) {
                    val a = run.fields[i]; val b = run.fields[j]
                    if (cheb(a.x, a.y, b.x, b.y) > 1) continue
                    val kinds = setOf(a.kind, b.kind)
                    fun swap(kind: String, turns: Int): DungeonRun =
                        run.copy(fields = run.fields.map {
                            if (it === a || it === b)
                                it.copy(kind = kind, turns = turns)
                            else it })
                    when {
                        a.kind == "DARK" || b.kind == "DARK" -> {
                            next = next.copy(dungeonRun = say(
                                run.copy(fields =
                                    run.fields - a - b),
                                "闇と相殺した！"))
                            reacted = true
                        }
                        kinds == setOf("FIRE", "WATER") -> {
                            val f = if (a.kind == "FIRE") a else b
                            next = next.copy(dungeonRun = say(
                                run.copy(fields =
                                    run.fields - a - b),
                                "水蒸気爆発！"))
                            next = applyExplosion(next, f.x, f.y,
                                1, 25, rng)
                            reacted = true
                        }
                        kinds == setOf("GAS", "FIRE") -> {
                            val g = if (a.kind == "GAS") a else b
                            next = next.copy(dungeonRun = say(
                                run.copy(fields =
                                    run.fields - a - b),
                                "ガス爆発！"))
                            next = applyExplosion(next, g.x, g.y,
                                1, 30, rng, FX_BIG_EXPLOSION)
                            reacted = true
                        }
                        kinds == setOf("POISON", "FIRE") -> {
                            next = next.copy(dungeonRun = say(
                                swap("GAS", 5), "ガスが発生した！"))
                            reacted = true
                        }
                        kinds == setOf("POISON", "WATER") -> {
                            next = next.copy(dungeonRun = say(
                                swap("THORN", 6),
                                "バラのトゲが生えた！"))
                            reacted = true
                        }
                        kinds == setOf("THORN", "FIRE") -> {
                            val t = if (a.kind == "THORN") a else b
                            next = next.copy(dungeonRun = say(
                                swap("FIRE", 4), "トゲが燃えた！"))
                            next = applyExplosion(next, t.x, t.y,
                                1, 15, rng)
                            reacted = true
                        }
                    }
                    if (reacted) break@outer
                }
            }
            if (reacted) {
                next = next.copy(comboCount = next.comboCount + 1)
            } else {
                break
            }
        }
        return next
    }

    /** End-of-turn field effects: standing damage, expiry, and
     *  enemy ranged cooldowns. */
    private fun fieldsTick(state: QuestState,
        rng: Random): QuestState {
        // Fast path only when the incoming state has nothing to
        // resolve; checking after resolveReactions instead would
        // discard a reaction that consumed the last fields.
        if (state.dungeonRun.fields.isEmpty() &&
            state.dungeonRun.enemies.all { it.cool == 0 })
            return state
        var next = resolveReactions(state, rng)
        if (!next.dungeonRun.active) return next
        var run = next.dungeonRun
        fun fieldAt(x: Int, y: Int) =
            run.fields.firstOrNull { it.x == x && it.y == y }
        for (e in run.enemies.toList()) {
            if (e.hp <= 0) continue
            val f = fieldAt(e.x, e.y) ?: continue
            val dmg = fieldDamage(f.kind, e.foe.element)
            if (dmg == 0) continue
            if (dmg < 0) {
                val healKind = when (f.kind) {
                    "SPRING" -> FX_HEAL; "DARK" -> FX_DRAIN
                    else -> null
                }
                if (healKind != null)
                    run = run.copy(fx = run.fx +
                        FxEvent(healKind, e.x, e.y))
                run = run.copy(enemies = run.enemies.map {
                    if (it === e) it.copy(hp =
                        (it.hp - dmg).coerceAtMost(it.foe.maxHp))
                    else it })
                next = next.copy(dungeonRun = run)
                continue
            }
            val hp = (e.hp - dmg).coerceAtLeast(0)
            val tickKind = when (f.kind) {
                "POISON", "GAS" -> FX_POISON
                "FIRE" -> FX_FIRE
                "DARK" -> FX_DRAIN
                else -> null
            }
            if (tickKind != null)
                run = run.copy(fx = run.fx +
                    FxEvent(tickKind, e.x, e.y))
            run = run.copy(enemies = run.enemies.map {
                if (it === e) it.copy(hp = hp) else it })
            run = hitMotions(run, null, "", e.x, e.y,
                e.foe.species, hp <= 0)
            next = next.copy(dungeonRun = run)
            if (hp <= 0) {
                next = killReward(next, run, e, rng)
                run = next.dungeonRun
            }
        }
        for (f in run.followers.toList()) {
            val fld = fieldAt(f.x, f.y) ?: continue
            val dmg = fieldDamage(fld.kind, f.monster.element)
            if (dmg == 0) continue
            if (dmg < 0) {
                val healKind = when (fld.kind) {
                    "SPRING" -> FX_HEAL; "DARK" -> FX_DRAIN
                    else -> null
                }
                if (healKind != null)
                    run = run.copy(fx = run.fx +
                        FxEvent(healKind, f.x, f.y))
                run = run.copy(followers = run.followers.map {
                    if (it === f) it.copy(hp =
                        (it.hp - dmg).coerceAtMost(it.monster.maxHp))
                    else it })
                next = next.copy(dungeonRun = run)
                continue
            }
            val hp = (f.hp - dmg).coerceAtLeast(0)
            val tickKind = when (fld.kind) {
                "POISON", "GAS" -> FX_POISON
                "FIRE" -> FX_FIRE
                "DARK" -> FX_DRAIN
                else -> null
            }
            if (tickKind != null)
                run = run.copy(fx = run.fx +
                    FxEvent(tickKind, f.x, f.y))
            run = if (hp <= 0) {
                say(run.copy(followers = run.followers - f),
                    f.monster.species + " は " + fieldName(fld.kind) +
                        " で倒れた…")
            } else {
                run.copy(followers = run.followers.map {
                    if (it === f) it.copy(hp = hp) else it })
            }
            run = hitMotions(run, null, "", f.x, f.y,
                f.monster.species, hp <= 0)
            next = next.copy(dungeonRun = run)
        }
        val pf = fieldAt(run.px, run.py)
        if (pf != null && run.active) {
            val dmg = fieldDamage(pf.kind, state.companion.element)
            if (dmg < 0) {
                val healKind = when (pf.kind) {
                    "SPRING" -> FX_HEAL; "DARK" -> FX_DRAIN
                    else -> null
                }
                if (healKind != null)
                    run = run.copy(fx = run.fx +
                        FxEvent(healKind, run.px, run.py))
                run = run.copy(hp =
                    (run.hp - dmg).coerceAtMost(MAX_HP))
                next = next.copy(dungeonRun = run)
            } else if (dmg > 0) {
                val hp = (run.hp - dmg).coerceAtLeast(0)
                val tickKind = when (pf.kind) {
                    "POISON", "GAS" -> FX_POISON
                    "FIRE" -> FX_FIRE
                    "DARK" -> FX_DRAIN
                    else -> null
                }
                if (tickKind != null)
                    run = run.copy(fx = run.fx +
                        FxEvent(tickKind, run.px, run.py))
                run = say(run.copy(hp = hp),
                    fieldName(pf.kind) + " のダメージ！ HP-" + dmg)
                run = hitMotions(run, null, "", run.px, run.py,
                    state.companion.name, hp <= 0)
                next = next.copy(dungeonRun = run)
                if (hp <= 0) {
                    return next.copy(dungeonRun = say(
                        run.copy(active = false), "やられた… 街に戻った"))
                }
            }
        }
        run = run.copy(
            fields = run.fields.map { it.copy(turns = it.turns - 1) }
                .filter { it.turns > 0 },
            enemies = run.enemies.map {
                it.copy(cool = maxOf(0, it.cool - 1)) })
        return next.copy(dungeonRun = run)
    }

    // ------------------------------------------------------- achievements

    data class Achievement(
        val id: String, val name: String, val desc: String,
        val reward: Int, val goal: Int,
        val progress: (QuestState) -> Int
    )

    fun bossKills(state: QuestState): Int =
        SpeciesCatalog.BOSSES.values.sumOf {
            state.dexKills[it.name] ?: 0
        }

    val ACHIEVEMENTS: List<Achievement> = listOf(
        Achievement("depth5", "深淵への一歩", "B5Fに到達", 100, 5) {
            it.maxDepth },
        Achievement("depth10", "深層到達者", "B10Fに到達", 300, 10) {
            it.maxDepth },
        Achievement("depth20", "最深部を目指す者", "B20Fに到達",
            1000, 20) { it.maxDepth },
        Achievement("boss1", "ボスハンター", "ボスを1体倒す", 200, 1) {
            bossKills(it) },
        Achievement("boss5", "ボススレイヤー", "ボスを5体倒す", 800, 5) {
            bossKills(it) },
        Achievement("finalboss1", "深淵の王を倒した", "深淵の王を撃破",
            2000, 1) { it.finalBossKills },
        Achievement("dex20", "図鑑コレクター", "図鑑20種を仲間に",
            300, 20) { it.dexOwned.size },
        Achievement("dex50", "図鑑マスター", "図鑑50種コンプリート",
            2000, 50) { it.dexOwned.size },
        Achievement("kills100", "討伐者", "モンスターを100体倒す",
            300, 100) { it.dexKills.values.sum() },
        Achievement("kills500", "殲滅者", "モンスターを500体倒す",
            1000, 500) { it.dexKills.values.sum() },
        Achievement("combo1", "属性使い", "フィールドコンボを起こす",
            150, 1) { it.comboCount },
        Achievement("combo10", "コンボ職人", "フィールドコンボ10回",
            600, 10) { it.comboCount },
        Achievement("rich", "富豪", "所持金5000G", 500, 5000) {
            it.tapRun.gold }
    )

    /**
     * Unlocks any achievements the state now satisfies, paying
     * their gold rewards and announcing them in the run log.
     */
    fun checkAchievements(state: QuestState): QuestState {
        var next = state
        for (a in ACHIEVEMENTS) {
            if (a.id in next.achievements) continue
            if (a.progress(next) < a.goal) continue
            next = next.copy(
                achievements = next.achievements + a.id,
                tapRun = next.tapRun.copy(
                    gold = next.tapRun.gold + a.reward))
            if (next.dungeonRun.active) {
                next = next.copy(dungeonRun = say(next.dungeonRun,
                    "実績解除！「" + a.name + "」 +" + a.reward + "G"))
            }
        }
        return next
    }

    /** Adds one to the encyclopedia defeat count. Exposed for tests. */
    fun recordKill(state: QuestState, species: String): QuestState =
        state.copy(dexKills = state.dexKills +
            (species to (state.dexKills[species] ?: 0) + 1))

    /** XP each follower on the floor earns per kill. */
    fun killXp(depth: Int): Int = 12 + depth * 3

    /** Grants kill XP to the run's followers. Level-ups are
     *  permanent: HP +4 and ATK +1 per level (cap 50), applied to
     *  the stored monster and to its follower copy on the floor
     *  (which also heals by the HP gained). Exposed for tests. */
    fun awardKillXp(state: QuestState, runIn: DungeonRun,
        mult: Int = 1): QuestState {
        if (runIn.followers.isEmpty()) return state
        val amount = killXp(runIn.depth) * mult
        val ids = runIn.followers.map { it.monster.id }.toSet()
        val ups = mutableListOf<String>()
        val leveledIds = mutableSetOf<String>()
        fun grown(m: WildMonster): WildMonster {
            var lv = m.level.coerceIn(1, GrowthRules.LEVEL_CAP)
            var xp = m.xp + amount
            var hp = m.maxHp
            var atk = m.attack
            while (lv < GrowthRules.LEVEL_CAP &&
                xp >= GrowthRules.xpNeeded(lv)) {
                xp -= GrowthRules.xpNeeded(lv)
                lv++; hp += 4; atk += 1
            }
            if (lv >= GrowthRules.LEVEL_CAP) xp = 0
            if (lv > m.level) {
                ups += m.species + " が Lv" + lv + " になった！"
                leveledIds += m.id
            }
            return m.copy(level = lv, xp = xp, maxHp = hp, attack = atk)
        }
        val newCaps = state.captures.map {
            if (it.id in ids) grown(it) else it
        }
        val byId = newCaps.associateBy { it.id }
        var run = runIn.copy(followers = runIn.followers.map { f ->
            val g = byId[f.monster.id] ?: f.monster
            val gain = g.maxHp - f.monster.maxHp
            f.copy(monster = g,
                hp = (f.hp + gain).coerceAtMost(g.maxHp))
        })
        // Level-up sparkle over each follower that grew.
        val lvFx = run.followers
            .filter { it.monster.id in leveledIds }
            .map { FxEvent(FX_LEVELUP, it.x, it.y) }
        if (lvFx.isNotEmpty()) run = run.copy(fx = run.fx + lvFx)
        for (u in ups) run = say(run, u)
        return state.copy(captures = newCaps, dungeonRun = run)
    }

    private fun killReward(state: QuestState, runIn: DungeonRun,
        target: DungeonEnemy, rng: Random): QuestState {
        val final = isFinalBoss(target.foe)
        val goldGain = when {
            final -> FINAL_BOSS_GOLD
            target.foe.isBoss -> 150
            target.foe.rare -> 90 // rare specimens pay triple
            else -> 30
        }
        var runK = runIn
        // A boss going down gets the supernova burst.
        if (target.foe.isBoss) {
            runK = runK.copy(fx = runK.fx +
                FxEvent(FX_SUPERNOVA, target.x, target.y))
        }
        // The final boss always drops a prize on its tile.
        if (final) {
            val drop = if (rng.nextBoolean()) "POWER"
                else ORB_KINDS[rng.nextInt(ORB_KINDS.size)]
            runK = runK.copy(items = runK.items +
                FloorItem(drop, target.x, target.y))
        }
        var next = state.copy(
            dungeonRun = say(runK,
                target.foe.species + " を倒した！ +" + goldGain + "G"),
            tapRun = state.tapRun.copy(
                gold = (state.tapRun.gold + goldGain)
                    .coerceAtMost(999999)
            ),
            finalBossKills = if (final) state.finalBossKills + 1
                else state.finalBossKills
        )
        if (final) {
            next = next.copy(dungeonRun = say(next.dungeonRun,
                "深淵の王を打ち倒した！ 冒険はまだ続く"))
        }
        next = recordKill(next, target.foe.species)
        next = awardKillXp(next, next.dungeonRun,
            if (target.foe.isBoss) 3 else 1)
        next = tryRecruit(next, next.dungeonRun, target.foe, rng,
            if (target.foe.rare) RARE_RECRUIT_PERCENT
            else RECRUIT_PERCENT)
        return next
    }

    private fun followersAct(state: QuestState, runIn: DungeonRun,
        rng: Random, leaderPrev: Pair<Int, Int>): QuestState {
        var next = state
        var run = runIn
        val prevs = run.followers.map { it.x to it.y }
        val updated = mutableListOf<DungeonFollower>()
        for ((i, f) in run.followers.withIndex()) {
            if (f.hp <= 0) { updated += f; continue }
            var cur = f
            val foe = run.enemies.filter { it.hp > 0 }
                .minByOrNull { manh(f.x, f.y, it.x, it.y) }
                ?.takeIf { manh(f.x, f.y, it.x, it.y) == 1 }
            if (foe != null) {
                val hit = rollHit(f.monster.attack, f.monster.element,
                    foe.foe.element, rng, canStatus = true,
                    if (f.monster.maxHp > 0)
                        f.hp.toDouble() / f.monster.maxHp else 1.0,
                    skillChoice = f.monster.skillChoice)
                val hp = (foe.hp - hit.dmg).coerceAtLeast(0)
                run = run.copy(
                    enemies = run.enemies.map {
                        if (it === foe) it.copy(hp = hp,
                            sleep = maxOf(it.sleep, hit.sleep)) else it
                    },
                    followers = run.followers.map {
                        if (it.monster.id == f.monster.id) it.copy(hp =
                            (it.hp + hit.drain)
                                .coerceAtMost(it.monster.maxHp))
                        else it
                    })
                cur = run.followers.firstOrNull {
                    it.monster.id == f.monster.id } ?: cur
                run = say(run, f.monster.species + " の攻撃！ " +
                    foe.foe.species + " に " + hit.dmg +
                    effNote(f.monster.element, foe.foe.element) +
                    skillNote(hit.skill))
                if (hit.layField != null)
                    run = addField(run, hit.layField, foe.x, foe.y)
                run = skillFx(run, hit, foe.x, foe.y, f.x, f.y)
                run = hitMotions(run, f.x to f.y,
                    f.monster.species, foe.x, foe.y,
                    foe.foe.species, hp <= 0)
                next = next.copy(dungeonRun = run)
                if (hp <= 0) {
                    next = killReward(next, run, foe, rng)
                    run = next.dungeonRun
                }
            } else {
                val anchor = if (i == 0) leaderPrev else prevs[i - 1]
                val far = cheb(f.x, f.y, run.px, run.py) > 8
                if (far) {
                    cur = f.copy(x = anchor.first, y = anchor.second)
                } else if (cheb(f.x, f.y, anchor.first, anchor.second) > 1 ||
                    (f.x == anchor.first && f.y == anchor.second)) {
                    val dx = sign(anchor.first - f.x)
                    val dy = sign(anchor.second - f.y)
                    val options = listOf(
                        dx to 0, 0 to dy, -dy to dx, dy to -dx
                    )
                    for ((ox, oy) in options) {
                        if (ox == 0 && oy == 0) continue
                        val nx = f.x + ox; val ny = f.y + oy
                        if (!walkable(run, nx, ny)) continue
                        if (nx == run.px && ny == run.py) continue
                        if (run.enemies.any {
                            it.hp > 0 && it.x == nx && it.y == ny
                        }) continue
                        if (updated.any { it.x == nx && it.y == ny }) continue
                        cur = f.copy(x = nx, y = ny); break
                    }
                }
            }
            updated += cur
            run = run.copy(followers = updated + run.followers.drop(i + 1))
            next = next.copy(dungeonRun = run)
        }
        return next
    }

    private fun enemiesAct(state: QuestState, runIn: DungeonRun,
        rng: Random): QuestState {
        var run = runIn
        val moved = mutableListOf<DungeonEnemy>()
        for (e in run.enemies) {
            if (e.hp <= 0) { moved += e; continue }
            if (e.sleep > 0) {
                moved += e.copy(sleep = e.sleep - 1); continue
            }
            // Nearest target: leader (index -1) or a follower index.
            data class T(val idx: Int, val x: Int, val y: Int, val d: Int)
            val targets = mutableListOf(T(-1, run.px, run.py,
                manh(e.x, e.y, run.px, run.py)))
            run.followers.forEachIndexed { i, f ->
                if (f.hp > 0) targets += T(i, f.x, f.y,
                    manh(e.x, e.y, f.x, f.y))
            }
            val t = targets.minByOrNull { it.d }!!
            if (t.d == 1) {
                if (t.idx == -1) {
                    val hit = rollHit(e.foe.attack, e.foe.element,
                        state.companion.element, rng, canStatus = false,
                        if (e.foe.maxHp > 0)
                            e.hp.toDouble() / e.foe.maxHp else 1.0)
                    val hp = (run.hp - hit.dmg).coerceAtLeast(0)
                    run = say(run.copy(hp = hp),
                        e.foe.species + " の攻撃！ HP-" + hit.dmg +
                        effNote(e.foe.element, state.companion.element) +
                        skillNote(hit.skill))
                    run = skillFx(run, hit, run.px, run.py,
                        e.x, e.y)
                    run = hitMotions(run, e.x to e.y,
                        e.foe.species, run.px, run.py,
                        state.companion.name, hp <= 0)
                    moved += if (hit.drain > 0) e.copy(hp =
                        (e.hp + hit.drain).coerceAtMost(e.foe.maxHp))
                        else e
                    if (hp <= 0) {
                        return state.copy(dungeonRun = say(
                            run.copy(active = false, enemies = moved +
                                run.enemies.drop(moved.size)),
                            "やられた… 街に戻った"))
                    }
                } else {
                    val f = run.followers[t.idx]
                    val hit = rollHit(e.foe.attack, e.foe.element,
                        f.monster.element, rng, canStatus = false,
                        if (e.foe.maxHp > 0)
                            e.hp.toDouble() / e.foe.maxHp else 1.0)
                    val hp = (f.hp - hit.dmg).coerceAtLeast(0)
                    run = if (hp <= 0) {
                        say(run.copy(followers = run.followers - f),
                            f.monster.species + " は倒れた… 街で休んでいる")
                    } else {
                        say(run.copy(followers = run.followers.map {
                            if (it === f) it.copy(hp = hp) else it
                        }), e.foe.species + " の攻撃！ " +
                            f.monster.species + " に " + hit.dmg +
                            effNote(e.foe.element, f.monster.element) +
                            skillNote(hit.skill))
                    }
                    run = skillFx(run, hit, f.x, f.y, e.x, e.y)
                    run = hitMotions(run, e.x to e.y,
                        e.foe.species, f.x, f.y,
                        f.monster.species, hp <= 0)
                    moved += if (hit.drain > 0) e.copy(hp =
                        (e.hp + hit.drain).coerceAtMost(e.foe.maxHp))
                        else e
                }
                continue
            }
            // Ranged spit: grass/fire/water foes fire a field orb
            // at a target 2-3 tiles away in a straight clear line.
            val orbKind = fieldKindFor(e.foe.element)
            if (orbKind != null && e.cool == 0 && t.d in 2..3 &&
                (e.x == t.x || e.y == t.y)) {
                val clear = (1 until t.d).none { s ->
                    !walkable(run, e.x + sign(t.x - e.x) * s,
                        e.y + sign(t.y - e.y) * s)
                }
                if (clear) {
                    val defEl = if (t.idx == -1)
                        state.companion.element
                    else run.followers[t.idx].monster.element
                    val hit = rollHit((e.foe.attack * 0.9).toInt(),
                        e.foe.element, defEl, rng, canStatus = false,
                        if (e.foe.maxHp > 0)
                            e.hp.toDouble() / e.foe.maxHp else 1.0)
                    val defSpecies = if (t.idx == -1)
                        state.companion.name
                    else run.followers[t.idx].monster.species
                    var hp = 0
                    if (t.idx == -1) {
                        hp = (run.hp - hit.dmg).coerceAtLeast(0)
                        run = say(run.copy(hp = hp),
                            e.foe.species + " の遠距離攻撃！ HP-" +
                                hit.dmg + skillNote(hit.skill))
                        moved += e.copy(cool = 3)
                        if (hp <= 0) {
                            return state.copy(dungeonRun = say(
                                run.copy(active = false,
                                    enemies = moved + run.enemies
                                        .drop(moved.size)),
                                "やられた… 街に戻った"))
                        }
                    } else {
                        val f = run.followers[t.idx]
                        hp = (f.hp - hit.dmg).coerceAtLeast(0)
                        run = if (hp <= 0) {
                            say(run.copy(
                                followers = run.followers - f),
                                f.monster.species +
                                    " は倒れた… 街で休んでいる")
                        } else {
                            say(run.copy(followers =
                                run.followers.map {
                                    if (it === f) it.copy(hp = hp)
                                    else it
                                }), e.foe.species + " の遠距離攻撃！ " +
                                f.monster.species + " に " + hit.dmg +
                                skillNote(hit.skill))
                        }
                        moved += e.copy(cool = 3)
                    }
                    run = skillFx(run, hit, t.x, t.y, e.x, e.y)
                    run = addField(run, orbKind, t.x, t.y)
                    run = hitMotions(run, e.x to e.y,
                        e.foe.species, t.x, t.y,
                        defSpecies, hp <= 0)
                    continue
                }
            }
            var ne = e
            if (t.d <= 7 || rng.nextInt(4) == 0) {
                val dirs = if (t.d <= 7) {
                    val dx = sign(t.x - e.x); val dy = sign(t.y - e.y)
                    listOf(dx to 0, 0 to dy, -dy to dx, dy to -dx)
                } else {
                    listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
                        .shuffled(rng)
                }
                for ((ox, oy) in dirs) {
                    if (ox == 0 && oy == 0) continue
                    val nx = e.x + ox; val ny = e.y + oy
                    if (!walkable(run, nx, ny)) continue
                    if (nx == run.px && ny == run.py) continue
                    if (run.followers.any {
                        it.hp > 0 && it.x == nx && it.y == ny
                    }) continue
                    if (moved.any { it.hp > 0 && it.x == nx && it.y == ny })
                        continue
                    if (run.enemies.any {
                        it.hp > 0 && it !== e && it.x == nx && it.y == ny &&
                            it !in moved
                    }) continue
                    ne = e.copy(x = nx, y = ny); break
                }
            }
            moved += ne
        }
        return state.copy(dungeonRun = run.copy(enemies = moved))
    }

    /** followers -> enemies, once per player action. */
    private fun endTurn(state: QuestState, rng: Random,
        leaderPrev: Pair<Int, Int>): QuestState {
        if (!state.dungeonRun.active) return state
        var next = followersAct(state, state.dungeonRun, rng, leaderPrev)
        if (!next.dungeonRun.active) return next
        next = enemiesAct(next, next.dungeonRun, rng)
        if (!next.dungeonRun.active) return next
        var out = checkAchievements(fieldsTick(next, rng))
        // A lit torch burns down one turn per action.
        if (out.dungeonRun.active && out.dungeonRun.torchTurns > 0) {
            val left = out.dungeonRun.torchTurns - 1
            out = out.copy(dungeonRun =
                out.dungeonRun.copy(torchTurns = left))
            if (left == 0) {
                out = out.copy(dungeonRun = say(out.dungeonRun,
                    "たいまつが燃え尽きた…"))
            }
        }
        return out
    }

    private fun strike(state: QuestState, runIn: DungeonRun,
        target: DungeonEnemy, rng: Random): QuestState {
        // The leader strikes with the companion's chosen skill.
        val hit = rollHit(playerAttack(state), state.companion.element,
            target.foe.element, rng, canStatus = true,
            skillChoice = state.companion.skillChoice)
        val hp = (target.hp - hit.dmg).coerceAtLeast(0)
        var run = runIn.copy(
            enemies = runIn.enemies.map {
                if (it === target) it.copy(hp = hp,
                    sleep = maxOf(it.sleep, hit.sleep)) else it
            },
            hp = (runIn.hp + hit.drain).coerceAtMost(MAX_HP))
        if (hit.layField != null)
            run = addField(run, hit.layField, target.x, target.y)
        run = skillFx(run, hit, target.x, target.y,
            runIn.px, runIn.py)
        run = hitMotions(run, runIn.px to runIn.py,
            state.companion.name, target.x, target.y,
            target.foe.species, hp <= 0)
        run = if (hp <= 0) run
            else say(run, target.foe.species + " に " + hit.dmg +
                " ダメージ" +
                effNote(state.companion.element, target.foe.element) +
                skillNote(hit.skill))
        var next = state.copy(dungeonRun = run)
        if (hp <= 0) next = killReward(next, run, target, rng)
        return endTurn(next, rng, runIn.px to runIn.py)
    }

    /** Move one tile (8 directions) or attack the enemy there. */
    fun step(stateIn: QuestState, dx: Int, dy: Int,
        rng: Random = Random.Default): QuestState {
        val state = drainFx(stateIn)
        val run = state.dungeonRun
        if (!run.active || (dx == 0 && dy == 0)) return state
        if (dx != 0 && dy != 0) return state // 4-direction movement only
        val prev = run.px to run.py
        val faced = run.copy(faceX = dx, faceY = dy)
        val tx = run.px + dx; val ty = run.py + dy
        val foe = faced.enemies.firstOrNull {
            it.hp > 0 && it.x == tx && it.y == ty
        }
        if (foe != null) return strike(state, faced, foe, rng)
        if (!walkable(faced, tx, ty))
            return state.copy(dungeonRun = say(faced, "壁がある"))
        var moved = faced.copy(px = tx, py = ty)
        if (state.roadArmor == HEAL_BOOTS_ID &&
            moved.hp in 1 until MAX_HP)
            moved = moved.copy(hp = moved.hp + 1)
        var next = state.copy(dungeonRun = moved)
        // Traps trigger under the leader's feet.
        val trap = moved.traps.firstOrNull { it.x == tx && it.y == ty }
        if (trap != null) {
            moved = moved.copy(traps = moved.traps - trap)
            when (trap.kind) {
                "DMG" -> {
                    val hp = (moved.hp - 10).coerceAtLeast(0)
                    moved = say(moved.copy(hp = hp),
                        "ダメージのワナ！ HP-10")
                    if (hp <= 0) return state.copy(
                        dungeonRun = say(moved.copy(active = false),
                            "力尽きた… 街に戻った"))
                }
                "ALTAR" -> {
                    when (rng.nextInt(3)) {
                        0 -> {
                            moved = moved.copy(
                                hp = (moved.hp + 40)
                                    .coerceAtMost(MAX_HP),
                                followers = moved.followers.map {
                                    it.copy(hp = (it.hp + 25)
                                        .coerceAtMost(it.monster.maxHp))
                                },
                                fx = moved.fx +
                                    FxEvent(FX_HEAL, tx, ty))
                            moved = say(moved, "祭壇の祝福！ みんな回復した")
                        }
                        1 -> {
                            moved = moved.copy(
                                attackBonus = moved.attackBonus + 2)
                            moved = say(moved,
                                "祭壇の祝福！ このフロア攻撃+2")
                        }
                        else -> {
                            moved = moved.copy(hp = MAX_HP,
                                fx = moved.fx +
                                    FxEvent(FX_HEAL, tx, ty))
                            moved = say(moved,
                                "祭壇の祝福！ HP全回復")
                        }
                    }
                }
                "WARP" -> {
                    val cells = mutableListOf<Pair<Int, Int>>()
                    for (y in moved.grid.indices)
                        for (x in 0 until MAP_W)
                            if (moved.grid[y][x] == '.') cells += x to y
                    val cell = cells[rng.nextInt(cells.size)]
                    moved = say(moved.copy(
                        px = cell.first, py = cell.second,
                        fx = moved.fx + FxEvent(FX_TELEPORT,
                            cell.first, cell.second)),
                        "ワープのワナ！ どこかへ飛ばされた")
                }
            }
            next = state.copy(dungeonRun = moved)
        }
        // Stairs: descend (no enemy turn on the new floor).
        if (moved.grid[ty][tx] == '>') {
            val floor = genFloor(moved.depth + 1, rng, moved.area)
            val descended = moved.copy(
                depth = moved.depth + 1, grid = floor.grid,
                px = floor.px, py = floor.py,
                enemies = floor.enemies, items = floor.items,
                traps = floor.traps, fields = floor.fields,
                floorKind = floor.floorKind, wfc = floor.wfc,
                event = floor.event,
                followers = moved.followers.map {
                    it.copy(x = floor.px, y = floor.py)
                }
            )
            var msg = "B" + descended.depth + "F に降りた"
            if (floor.floorKind != "normal")
                msg += "。" + floorKindName(floor.floorKind) + "だ！"
            if (floor.wfc) msg += "。うねる岩肌の洞窟だ…"
            if (descended.area == "volcano")
                msg += "。溶岩が煮えたぎっている…"
            if (descended.depth % 5 == 0) msg += "。強い気配がする…"
            if (isFinalBossDepth(descended.depth))
                msg += "。深淵の王が現れた…！"
            msg += rareNote(descended)
            if (DungeonLight.isDark(descended.depth))
                msg += "。暗闇フロアだ…！周りがよく見えない"
            val base = recordDepth(state, descended.area,
                descended.depth)
            return checkAchievements(base.copy(
                dungeonRun = say(descended, msg),
                dexSeen = base.dexSeen + seenOf(descended)
            ))
        }
        // A rescue event resolves the moment the leader arrives.
        val evNow = next.dungeonRun.event
        if (evNow != null && !evNow.done && evNow.x == tx &&
            evNow.y == ty && evNow.kind == "RESCUE") {
            next = resolveRescue(next, rng)
            return endTurn(next, rng, prev)
        }
        // Item pickup.
        val item = moved.items.firstOrNull { it.x == tx && it.y == ty }
        if (item != null && item.kind == "GOLD") {
            next = next.copy(
                tapRun = next.tapRun.copy(
                    gold = next.tapRun.gold + 80),
                dungeonRun = say(
                    moved.copy(items = moved.items - item,
                        fx = moved.fx + FxEvent(FX_COIN, tx, ty)),
                    "金塊を拾った！ +80G"))
        } else if (item != null) {
            if (next.bagItems.size < BAG_CAP) {
                next = next.copy(
                    bagItems = next.bagItems + item.kind,
                    dungeonRun = say(
                        moved.copy(items = moved.items - item),
                        itemLabel(item.kind) + " を拾った")
                )
            } else {
                next = next.copy(
                    dungeonRun = say(moved, "バッグがいっぱいだ"))
            }
        }
        return endTurn(next, rng, prev)
    }

    /** Attack the enemy in the faced cell (or any adjacent). One turn. */
    fun attack(stateIn: QuestState, rng: Random = Random.Default): QuestState {
        val state = drainFx(stateIn)
        val run = state.dungeonRun
        if (!run.active) return state
        val target = run.enemies.firstOrNull {
            it.hp > 0 && it.x == run.px + run.faceX &&
                it.y == run.py + run.faceY
        } ?: run.enemies.firstOrNull {
            it.hp > 0 && cheb(it.x, it.y, run.px, run.py) == 1
        } ?: return state.copy(dungeonRun = say(run, "近くに敵がいない"))
        return strike(state, run, target, rng)
    }

    fun waitTurn(stateIn: QuestState, rng: Random = Random.Default): QuestState {
        val state = drainFx(stateIn)
        val run = state.dungeonRun
        if (!run.active) return state
        return endTurn(state, rng, run.px to run.py)
    }

    fun useItem(stateIn: QuestState, kind: String,
        rng: Random = Random.Default): QuestState {
        val state = drainFx(stateIn)
        val run = state.dungeonRun
        if (!run.active || kind !in state.bagItems) return state
        // Magic stones are not plain items: the UI routes the
        // nameless stone to the naming dialog and named stones
        // to castNamedStone. Never consume one here.
        if (kind == STONE_KIND || stoneIdOf(kind) != null) return state
        val bag = state.bagItems.toMutableList().apply { remove(kind) }
        val base = state.copy(bagItems = bag)
        return when (kind) {
            "WARP" -> base.copy(
                dungeonRun = say(run.copy(active = false,
                    fx = run.fx + FxEvent(FX_TELEPORT,
                        run.px, run.py)),
                    "帰還のオーブ！ 街に戻った")
            )
            "POTION" -> {
                val healed = base.copy(
                    dungeonRun = say(
                        run.copy(hp = (run.hp + 50).coerceAtMost(MAX_HP)),
                        "回復薬！ HP+50")
                )
                endTurn(healed, rng, run.px to run.py)
            }
            "APPLE" -> {
                val fed = base.copy(
                    dungeonRun = say(
                        run.copy(
                            hp = (run.hp + 25).coerceAtMost(MAX_HP)),
                        "リンゴを食べた！ HP+25")
                )
                endTurn(fed, rng, run.px to run.py)
            }
            "POWER" -> {
                val buffed = base.copy(
                    dungeonRun = say(
                        run.copy(attackBonus = run.attackBonus + 3),
                        "ちからのタネ！ この冒険中 攻撃+3")
                )
                endTurn(buffed, rng, run.px to run.py)
            }
            "TORCH" -> {
                val lit = base.copy(
                    dungeonRun = say(
                        run.copy(
                            torchTurns = DungeonLight.TORCH_TURNS,
                            fx = run.fx + FxEvent(FX_TORCH,
                                run.px, run.py)),
                        "たいまつに火をつけた！ 明るくなった")
                )
                endTurn(lit, rng, run.px to run.py)
            }
            else -> {
                val el = orbElement(kind)
                if (el == null) state
                else throwOrb(base, kind, el, rng)
            }
        }
    }

    /**
     * Throws an elemental orb item: it flies like a ranged shot
     * (4 tiles, walls block) with a small burst, and lays the
     * element's field where it lands. The item is already removed
     * from the bag by [useItem]. One turn.
     */
    private fun throwOrb(state: QuestState, kind: String,
        element: String, rng: Random): QuestState {
        val run = state.dungeonRun
        var endX = run.px; var endY = run.py
        var target: DungeonEnemy? = null
        for (s in 1..4) {
            val nx = run.px + run.faceX * s
            val ny = run.py + run.faceY * s
            if (!walkable(run, nx, ny)) break
            endX = nx; endY = ny
            target = run.enemies.firstOrNull {
                it.hp > 0 && it.x == nx && it.y == ny
            }
            if (target != null) break
        }
        var next = state
        var r = say(run, itemLabel(kind) + "を投げた！")
        if (target != null) {
            val hit = rollHit(8, element, target.foe.element, rng,
                canStatus = true)
            val hp = (target.hp - hit.dmg).coerceAtLeast(0)
            r = r.copy(
                enemies = r.enemies.map {
                    if (it === target) it.copy(hp = hp,
                        sleep = maxOf(it.sleep, hit.sleep)) else it
                },
                hp = (r.hp + hit.drain).coerceAtMost(MAX_HP))
            r = skillFx(r, hit, target.x, target.y, run.px, run.py)
            r = hitMotions(r, run.px to run.py,
                state.companion.name, target.x, target.y,
                target.foe.species, hp <= 0)
            next = next.copy(dungeonRun = r)
            if (hp <= 0) {
                next = killReward(next, r, target, rng)
                r = next.dungeonRun
            }
            r = layField(r, element, target.x, target.y)
        } else if (endX != run.px || endY != run.py) {
            r = layField(r, element, endX, endY)
        }
        next = next.copy(dungeonRun = r)
        if (element == "雷" && r.fields.any {
            it.kind == "WATER" && cheb(it.x, it.y, endX, endY) <= 1
        }) {
            next = next.copy(dungeonRun = say(next.dungeonRun,
                "感電！"))
            next = applyShock(next, endX, endY, rng)
            if (!next.dungeonRun.active) return next
        }
        next = resolveReactions(next, rng)
        if (!next.dungeonRun.active) return next
        return endTurn(next, rng, run.px to run.py)
    }

    /**
     * Names one nameless stone in the bag: the spell is
     * generated deterministically from [givenName] (see
     * NamingMagic) and stored as a NamedStone record; the bag
     * entry becomes "STONE_NAMED:<id>". A free action — it works
     * in town and in the dungeon and passes no turn.
     */
    fun nameStone(state: QuestState, givenName: String): QuestState {
        if (givenName.isBlank() || STONE_KIND !in state.bagItems)
            return state
        val spell = NamingMagic.generate(givenName)
        val id = UUID.randomUUID().toString()
        val bag = state.bagItems.toMutableList()
        bag[bag.indexOf(STONE_KIND)] = namedKind(id)
        return state.copy(
            bagItems = bag,
            namedStones = state.namedStones + NamedStone(id, spell)
        )
    }

    /**
     * Casts the named stone [stoneId]: the stone is consumed and
     * its stored spell goes off (one turn). The spell parameters
     * come from the stored record — never regenerated — so a
     * dictionary change cannot rewrite an existing stone.
     */
    fun castNamedStone(stateIn: QuestState, stoneId: String,
        rng: Random = Random.Default): QuestState {
        val state = drainFx(stateIn)
        val run = state.dungeonRun
        val kind = namedKind(stoneId)
        if (!run.active || kind !in state.bagItems) return state
        val stone = state.namedStones.firstOrNull { it.id == stoneId }
            ?: return state
        val consumed = state.copy(
            bagItems = state.bagItems.toMutableList()
                .apply { remove(kind) },
            namedStones = state.namedStones - stone
        )
        return castSpell(consumed, stone.spell, rng)
    }

    /**
     * Resolves one stored spell against the current floor.
     * Damage flows through [rollHit] (element effectiveness and
     * signature-skill rolls included); the ORB form reuses the
     * field machinery ([layField], thunder-on-water shock and
     * [resolveReactions]) so combos chain exactly like thrown
     * orbs. POISON lays poison fields on the tiles it hit,
     * FREEZE puts survivors to sleep, DRAIN returns the damage
     * dealt as leader HP, HEAL mends the whole party.
     */
    private fun castSpell(state: QuestState, spell: SpellData,
        rng: Random): QuestState {
        val run0 = state.dungeonRun
        var next = state.copy(dungeonRun = say(run0,
            "魔法「" + spell.name + "」！" +
                NamingMagic.describe(spell)))
        var totalDamage = 0
        val poisonTiles = mutableListOf<Pair<Int, Int>>()

        fun hit(foe: DungeonEnemy) {
            val cur = next.dungeonRun.enemies.firstOrNull {
                it.foe.id == foe.foe.id && it.hp > 0 } ?: return
            val hit = rollHit(spell.power, spell.element,
                cur.foe.element, rng, canStatus = true)
            val hp = (cur.hp - hit.dmg).coerceAtLeast(0)
            val freeze = NamingMagic.EFFECT_FREEZE in spell.effects
            var r = next.dungeonRun.copy(
                enemies = next.dungeonRun.enemies.map {
                    if (it.foe.id == cur.foe.id) it.copy(
                        hp = hp,
                        sleep = maxOf(it.sleep, hit.sleep,
                            if (freeze) 2 else 0))
                    else it
                },
                hp = (next.dungeonRun.hp + hit.drain)
                    .coerceAtMost(MAX_HP))
            if (freeze && hp > 0) r = r.copy(fx = r.fx +
                FxEvent(FX_SLEEPING, cur.x, cur.y))
            r = skillFx(r, hit, cur.x, cur.y, r.px, r.py)
            r = hitMotions(r, r.px to r.py,
                state.companion.name, cur.x, cur.y,
                cur.foe.species, hp <= 0)
            if (hp > 0) r = say(r, cur.foe.species + " に " +
                hit.dmg + effNote(spell.element, cur.foe.element) +
                skillNote(hit.skill))
            totalDamage += hit.dmg
            poisonTiles += cur.x to cur.y
            next = next.copy(dungeonRun = r)
            if (hp <= 0) next = killReward(next, r, cur, rng)
        }

        when (spell.form) {
            NamingMagic.FORM_ORB -> {
                // Flies like a thrown orb (walls block), hits
                // the first foe on the line, lays its field.
                var endX = run0.px; var endY = run0.py
                var target: DungeonEnemy? = null
                for (s in 1..spell.range) {
                    val nx = run0.px + run0.faceX * s
                    val ny = run0.py + run0.faceY * s
                    if (!walkable(run0, nx, ny)) break
                    endX = nx; endY = ny
                    target = run0.enemies.firstOrNull {
                        it.hp > 0 && it.x == nx && it.y == ny }
                    if (target != null) break
                }
                if (target != null) {
                    hit(target)
                    next = next.copy(dungeonRun = layField(
                        next.dungeonRun, spell.element,
                        target.x, target.y))
                } else if (endX != run0.px || endY != run0.py) {
                    next = next.copy(dungeonRun = layField(
                        next.dungeonRun, spell.element, endX, endY))
                }
                val rNow = next.dungeonRun
                if (spell.element == "雷" && rNow.fields.any {
                    it.kind == "WATER" &&
                        cheb(it.x, it.y, endX, endY) <= 1
                }) {
                    next = next.copy(dungeonRun = say(rNow, "感電！"))
                    next = applyShock(next, endX, endY, rng)
                }
                if (next.dungeonRun.active)
                    next = resolveReactions(next, rng)
            }
            NamingMagic.FORM_LANCE -> {
                // Pierces: every foe on the facing line, up to
                // the first wall.
                val targets = mutableListOf<DungeonEnemy>()
                for (s in 1..spell.range) {
                    val nx = run0.px + run0.faceX * s
                    val ny = run0.py + run0.faceY * s
                    if (!walkable(run0, nx, ny)) break
                    targets += run0.enemies.filter {
                        it.hp > 0 && it.x == nx && it.y == ny }
                }
                targets.forEach { hit(it) }
            }
            NamingMagic.FORM_WIDE -> {
                // The 3x3 block centred two tiles ahead.
                val cx = run0.px + run0.faceX * 2
                val cy = run0.py + run0.faceY * 2
                next = next.copy(dungeonRun =
                    next.dungeonRun.copy(fx = next.dungeonRun.fx +
                        FxEvent(FX_EXPLOSION, cx, cy)))
                run0.enemies.filter {
                    it.hp > 0 && cheb(it.x, it.y, cx, cy) <= 1
                }.forEach { hit(it) }
            }
            NamingMagic.FORM_RAIN -> {
                // Everything within two tiles of the leader.
                run0.enemies.filter {
                    it.hp > 0 &&
                        cheb(it.x, it.y, run0.px, run0.py) <= 2
                }.forEach { hit(it) }
            }
            else -> { // FORM_NOVA: a big blast two tiles ahead.
                var cx = run0.px + run0.faceX * 2
                var cy = run0.py + run0.faceY * 2
                if (!walkable(run0, cx, cy)) {
                    cx = run0.px; cy = run0.py
                }
                next = next.copy(dungeonRun =
                    next.dungeonRun.copy(fx = next.dungeonRun.fx +
                        FxEvent(FX_BIG_EXPLOSION, cx, cy)))
                run0.enemies.filter {
                    it.hp > 0 && cheb(it.x, it.y, cx, cy) <= 2
                }.forEach { hit(it) }
            }
        }

        if (next.dungeonRun.active &&
            NamingMagic.EFFECT_POISON in spell.effects &&
            poisonTiles.isNotEmpty()) {
            var r = next.dungeonRun
            for ((x, y) in poisonTiles) {
                if (walkable(r, x, y)) r = addField(r, "POISON", x, y)
            }
            next = next.copy(dungeonRun = r)
            // Poison laid on fire (or beside it) can still combo.
            next = resolveReactions(next, rng)
        }
        if (next.dungeonRun.active &&
            NamingMagic.EFFECT_DRAIN in spell.effects &&
            totalDamage > 0) {
            val r = next.dungeonRun
            next = next.copy(dungeonRun = say(r.copy(
                hp = (r.hp + totalDamage).coerceAtMost(MAX_HP)),
                "ドレイン！ HP+" +
                    minOf(totalDamage, MAX_HP - r.hp)))
        }
        if (next.dungeonRun.active &&
            NamingMagic.EFFECT_HEAL in spell.effects) {
            val r = next.dungeonRun
            next = next.copy(dungeonRun = say(r.copy(
                hp = (r.hp + spell.power).coerceAtMost(MAX_HP),
                followers = r.followers.map {
                    it.copy(hp = (it.hp + spell.power)
                        .coerceAtMost(it.monster.maxHp)) },
                fx = r.fx + FxEvent(FX_HEAL, r.px, r.py)),
                "回復の光！ みんな HP+" + spell.power))
        }
        if (!next.dungeonRun.active) return next
        return endTurn(next, rng, run0.px to run0.py)
    }

    fun giveUp(state: QuestState): QuestState {
        if (!state.dungeonRun.active) return state
        return state.copy(
            dungeonRun = say(state.dungeonRun.copy(active = false),
                "冒険をあきらめて街に戻った")
        )
    }

    // ------------------------------------------------------------ events

    /**
     * Resolves the floor's rescue event: the lost monster thanks
     * the leader, then — 20% of the time, roster permitting —
     * joins the party on the spot; otherwise it hands over an
     * item (bag permitting) or 100-200G, fifty-fifty. Exposed
     * for tests.
     */
    fun resolveRescue(state: QuestState,
        rng: Random = Random.Default): QuestState {
        val run = state.dungeonRun
        val ev = run.event ?: return state
        if (!run.active || ev.kind != "RESCUE" || ev.done) return state
        var r = say(run.copy(event = ev.copy(done = true)),
            ev.species + "「助けてくれてありがとう！」")
        if (rng.nextInt(100) < 20 && state.captures.size < 100) {
            val def = SpeciesCatalog.all.firstOrNull {
                it.name == ev.species }
            if (def != null) {
                val member = TalentRules.awaken(
                    foeOf(def, run.depth, rng, rare = false))
                r = say(r, ev.species + " が仲間になった！")
                return addMember(state.copy(dungeonRun = r), r, member)
            }
        }
        if (rng.nextBoolean() && state.bagItems.size < BAG_CAP) {
            val kinds = listOf("POTION", "APPLE", "POWER", "WARP",
                "TORCH", "ORB_GRASS", "ORB_FIRE", "ORB_WATER")
            val kind = kinds[rng.nextInt(kinds.size)]
            return state.copy(
                bagItems = state.bagItems + kind,
                dungeonRun = say(r, "お礼に " + itemLabel(kind) +
                    " をもらった！"))
        }
        val gold = 100 + rng.nextInt(101)
        return state.copy(
            tapRun = state.tapRun.copy(gold =
                (state.tapRun.gold + gold).coerceAtMost(999999)),
            dungeonRun = say(r, "お礼に " + gold + "G をもらった！"))
    }

    /**
     * Buys one item from the wandering merchant at 1.5x the shop
     * price. One purchase per merchant: it then packs up and
     * leaves (the event is done). Free actions — no turn passes.
     */
    fun buyFromMerchant(state: QuestState, kind: String): QuestState {
        val run = state.dungeonRun
        val ev = run.event ?: return state
        if (!run.active || ev.kind != "MERCHANT" || ev.done)
            return state
        if (kind !in ev.stock) return state
        val price = merchantPrice(kind)
        if (state.tapRun.gold < price ||
            (kind != EGG_KIND && state.bagItems.size >= BAG_CAP))
            return state
        return state.copy(
            tapRun = state.tapRun.copy(
                gold = state.tapRun.gold - price),
            bagItems = if (kind == EGG_KIND) state.bagItems
                else state.bagItems + kind,
            eggs = if (kind == EGG_KIND)
                (state.eggs + 1).coerceAtMost(999) else state.eggs,
            dungeonRun = say(run.copy(event = ev.copy(done = true)),
                "行商人「まいどあり！」 " + itemLabel(kind) + " を買った"))
    }

    // ------------------------------------------------------------ town

    fun toggleParty(state: QuestState, monsterId: String): QuestState {
        if (state.captures.none { it.id == monsterId }) return state
        return if (monsterId in state.partyIds) {
            state.copy(partyIds = state.partyIds - monsterId)
        } else if (state.partyIds.size < 3) {
            state.copy(partyIds = state.partyIds + monsterId)
        } else state
    }

    /** Switches a befriended monster's chosen signature skill
     *  (0 <-> 1). The follower on the floor picks the change up
     *  on the next run, since followers snapshot the roster. */
    fun toggleSkill(state: QuestState, monsterId: String): QuestState {
        if (state.captures.none { it.id == monsterId }) return state
        return state.copy(captures = state.captures.map {
            if (it.id == monsterId)
                it.copy(skillChoice = (it.skillChoice + 1) % 2)
            else it
        })
    }

    /** Switches the companion leader's chosen signature skill. */
    fun toggleCompanionSkill(state: QuestState): QuestState =
        state.copy(companion = state.companion.copy(
            skillChoice = (state.companion.skillChoice + 1) % 2))

    fun moveToStorage(state: QuestState, kind: String): QuestState {
        if (kind !in state.bagItems ||
            state.storageItems.size >= STORAGE_CAP) return state
        return state.copy(
            bagItems = state.bagItems.toMutableList()
                .apply { remove(kind) },
            storageItems = state.storageItems + kind
        )
    }

    fun moveToBag(state: QuestState, kind: String): QuestState {
        if (kind !in state.storageItems ||
            state.bagItems.size >= BAG_CAP) return state
        return state.copy(
            storageItems = state.storageItems.toMutableList()
                .apply { remove(kind) },
            bagItems = state.bagItems + kind
        )
    }

    fun buyItem(state: QuestState, kind: String): QuestState {
        if (state.maxDepth < ITEM_SHOP_DEPTH) return state
        val price = itemPrice(kind)
        if (price <= 0 || state.tapRun.gold < price ||
            (kind != EGG_KIND && state.bagItems.size >= BAG_CAP))
            return state
        return state.copy(
            tapRun = state.tapRun.copy(gold = state.tapRun.gold - price),
            bagItems = if (kind == EGG_KIND) state.bagItems
                else state.bagItems + kind,
            eggs = if (kind == EGG_KIND)
                (state.eggs + 1).coerceAtMost(999) else state.eggs
        )
    }

    fun buyWeapon(state: QuestState): QuestState {
        if (state.maxDepth < WEAPON_SHOP_DEPTH) return state
        val price = weaponPrice(state)
        if (state.tapRun.gold < price ||
            state.attackUpgrade >= GrowthRules.UPGRADE_CAP) return state
        return state.copy(
            tapRun = state.tapRun.copy(gold = state.tapRun.gold - price),
            attackUpgrade = state.attackUpgrade + 1
        )
    }
}
