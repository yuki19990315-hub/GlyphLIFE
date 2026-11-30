package dev.glyphlife.monsterquest.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.glyphlife.monsterquest.data.MonsterArtworkStore
import dev.glyphlife.monsterquest.model.*
import kotlin.math.hypot
import kotlin.math.roundToInt

private val ActRed = Color(0xFFD71921)
private val ActPanel = Color(0xFF111111)
private val ActLine = Color(0xFF7A7A7A)
private val ActText = Color(0xFFF5F5F5)
private val ActMuted = Color(0xFF9A9A9A)

/** Plan C improved screen: top-down portrait ARPG field.
 * D-pad hold controls, real-time attacks, capture, ability gates.
 * The run lives in local state at frame rate; captures, orbs and
 * gold sync back to the shared QuestState as soon as they change. */
@Composable
fun ActionFieldScreen(
    state: QuestState, store: MonsterArtworkStore, revision: Int,
    onState: (QuestState) -> Unit
) {
    var local by remember { mutableStateOf(state) }
    val run = local.actionRun
    var moveX by remember { mutableIntStateOf(0) }
    var moveY by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { }
            if (local.actionRun.started && !local.actionRun.cleared)
                local = ActionFieldRules.tick(local, moveX, moveY, 33)
        }
    }
    LaunchedEffect(local.captures.size, local.captureOrbs,
        local.tapRun.gold, local.actionRun.cleared) {
        if (local.captures.size != state.captures.size ||
            local.captureOrbs != state.captureOrbs ||
            local.tapRun.gold != state.tapRun.gold
        ) onState(local)
    }

    val playerWild = remember(state.companion) {
        WildMonster(
            state.companion.id, state.companion.name,
            state.companion.element, 100, 10 + state.companion.level,
            level = state.companion.level,
            bodyType = if (state.companion.element == "光") "SPIRIT" else ""
        )
    }
    val abilities = remember(local.captures, local.partyIds) {
        FieldGateRules.teamAbilities(local)
    }
    val captureChance = ActionFieldRules.captureChance(local)
    val nearFoe = run.enemies.filter { it.hp > 0 }.minByOrNull {
        hypot(run.x - it.x, run.y - it.y)
    }?.takeIf { hypot(run.x - it.x, run.y - it.y) < 5f }

    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text("ACTION FIELD / 見下ろしARPG 試作", color = ActText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("HP", color = ActMuted,
                style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.width(6.dp))
            LinearProgressIndicator(
                progress = { run.hp / ActionFieldRules.MAX_HP.toFloat() },
                modifier = Modifier.weight(1f),
                color = ActRed, trackColor = Color(0xFF2A2A2A))
            Spacer(Modifier.width(8.dp))
            Text(run.hp.toString(), color = ActText,
                style = MaterialTheme.typography.labelMedium)
        }
        if (nearFoe != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(nearFoe.foe.species, color = ActMuted,
                    style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.width(6.dp))
                LinearProgressIndicator(
                    progress = {
                        nearFoe.hp /
                            nearFoe.foe.maxHp.toFloat().coerceAtLeast(1f)
                    },
                    modifier = Modifier.weight(1f),
                    color = Color(0xFFEDEDED),
                    trackColor = Color(0xFF2A2A2A))
                Spacer(Modifier.width(8.dp))
                Text(nearFoe.hp.toString() + "/" + nearFoe.foe.maxHp,
                    color = ActText,
                    style = MaterialTheme.typography.labelMedium)
            }
        }
        Text(
            "能力: " + (if (abilities.isEmpty()) "なし"
                else abilities.joinToString(" ") { it.label }) +
                " / 捕獲玉 " + local.captureOrbs +
                " / " + local.tapRun.gold + "G",
            color = ActMuted, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(6.dp))

        // Map stage (13 x 16 tiles, top-down).
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(452.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF050505))
                .border(1.dp, ActLine, RoundedCornerShape(8.dp))
        ) {
            val density = LocalDensity.current
            val tilePx = with(density) {
                minOf(maxWidth / 13f, maxHeight / 16f).toPx()
            }
            val mapW = tilePx * ActionFieldRules.MAP_W
            val mapH = tilePx * ActionFieldRules.MAP_H
            val ox = (with(density) { maxWidth.toPx() } - mapW) / 2f
            val oy = (with(density) { maxHeight.toPx() } - mapH) / 2f
            fun sx(wx: Float) = ox + wx * tilePx
            fun sy(wy: Float) = oy + wy * tilePx

            Canvas(Modifier.fillMaxSize()) {
                // Dot grid.
                var gy = 0
                while (gy < ActionFieldRules.MAP_H.toInt()) {
                    var gx = 0
                    while (gx < ActionFieldRules.MAP_W.toInt()) {
                        drawCircle(Color(0xFF2E2E2E), radius = 1.6f,
                            center = Offset(
                                sx(gx + 0.5f), sy(gy + 0.5f)))
                        gx++
                    }
                    gy++
                }
                // River + bridge.
                drawRect(Color(0xFF12222E),
                    topLeft = Offset(sx(0f), sy(ActionFieldRules.RIVER_Y)),
                    size = Size(mapW, tilePx))
                drawRect(Color(0xFF2A2A2A),
                    topLeft = Offset(sx(9f), sy(ActionFieldRules.RIVER_Y)),
                    size = Size(tilePx * 2f, tilePx))
                drawLine(Color(0xFFEDEDED),
                    Offset(sx(9f), sy(ActionFieldRules.RIVER_Y)),
                    Offset(sx(11f), sy(ActionFieldRules.RIVER_Y)),
                    strokeWidth = 2f)
                // Chest on the river island.
                if (!run.chestTaken) {
                    drawRect(ActRed,
                        topLeft = Offset(
                            sx(ActionFieldRules.CHEST_X - 0.3f),
                            sy(ActionFieldRules.CHEST_Y - 0.3f)),
                        size = Size(tilePx * 0.6f, tilePx * 0.6f))
                }
                // Rock row with the breakable tile.
                var rx = 0
                while (rx < ActionFieldRules.MAP_W.toInt()) {
                    val isGate = rx.toFloat() == ActionFieldRules.ROCK_TILE_X
                    if (!isGate || !run.rockBroken) {
                        drawRect(
                            if (isGate) Color(0xFF3A0D10)
                            else Color(0xFF232323),
                            topLeft = Offset(
                                sx(rx.toFloat()),
                                sy(ActionFieldRules.ROCK_ROW_Y)),
                            size = Size(tilePx, tilePx))
                        drawRect(Color(0xFF4A4A4A),
                            topLeft = Offset(
                                sx(rx.toFloat()),
                                sy(ActionFieldRules.ROCK_ROW_Y)),
                            size = Size(tilePx, 2f))
                    }
                    rx++
                }
                if (!run.rockBroken) {
                    val cracks = 3 - run.rockHp
                    for (i in 0 until cracks) {
                        val cy = sy(ActionFieldRules.ROCK_ROW_Y + 0.3f +
                            i * 0.25f)
                        drawLine(Color(0xFFF5F5F5),
                            Offset(sx(ActionFieldRules.ROCK_TILE_X + 0.15f),
                                cy),
                            Offset(sx(ActionFieldRules.ROCK_TILE_X + 0.85f),
                                cy - tilePx * 0.2f),
                            strokeWidth = 2f)
                    }
                }
                // Solid decoration tiles (trees / boulders).
                for ((tx, ty) in ActionFieldRules.solids) {
                    drawCircle(Color(0xFF1D2B1D),
                        radius = tilePx * 0.42f,
                        center = Offset(sx(tx + 0.5f), sy(ty + 0.5f)))
                    drawCircle(Color(0xFF3F5A3F), radius = tilePx * 0.12f,
                        center = Offset(sx(tx + 0.5f), sy(ty + 0.5f)))
                }
                // Goal shrine.
                val gx = sx(ActionFieldRules.GOAL_X)
                val gyTop = sy(0.15f)
                drawLine(ActRed, Offset(gx - tilePx * 0.7f, gyTop),
                    Offset(gx + tilePx * 0.7f, gyTop), strokeWidth = 4f)
                drawLine(Color(0xFFF5F5F5),
                    Offset(gx - tilePx * 0.55f, gyTop),
                    Offset(gx - tilePx * 0.55f, gyTop + tilePx * 0.9f),
                    strokeWidth = 3f)
                drawLine(Color(0xFFF5F5F5),
                    Offset(gx + tilePx * 0.55f, gyTop),
                    Offset(gx + tilePx * 0.55f, gyTop + tilePx * 0.9f),
                    strokeWidth = 3f)
            }
            // Enemy sprites.
            for (e in run.enemies) {
                if (e.hp <= 0) continue
                MonsterStaticSprite(e.foe,
                    Modifier.size(46.dp).offset {
                        IntOffset(
                            (sx(e.x) - tilePx * 0.75f).roundToInt(),
                            (sy(e.y) - tilePx * 0.75f).roundToInt())
                    }, store, revision)
            }
            // Player sprite (hidden briefly right after taking a hit).
            if (run.hurtCooldownMs < 400) {
                MonsterStaticSprite(playerWild,
                    Modifier.size(50.dp).offset {
                        IntOffset(
                            (sx(run.x) - tilePx * 0.8f).roundToInt(),
                            (sy(run.y) - tilePx * 0.8f).roundToInt())
                    }, store, revision)
            }
            if (!run.started || run.cleared) {
                Box(Modifier.fillMaxSize().background(Color(0xAA000000)),
                    contentAlignment = Alignment.Center) {
                    Button(onClick = {
                        local = ActionFieldRules.start(local)
                    }, colors = ButtonDefaults.buttonColors(
                        containerColor = ActRed,
                        contentColor = Color.White)) {
                        Text(if (run.cleared) "もう一度出撃" else "出撃",
                            fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(run.message, color = ActText,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.heightIn(min = 34.dp))
        Spacer(Modifier.height(4.dp))

        // Controls: D-pad cross on the left, actions on the right.
        Row(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                HoldPad("▲") { if (it) moveY = -1 else if (moveY < 0) moveY = 0 }
                Row {
                    HoldPad("◀") { if (it) moveX = -1 else if (moveX < 0) moveX = 0 }
                    Spacer(Modifier.width(52.dp))
                    HoldPad("▶") { if (it) moveX = 1 else if (moveX > 0) moveX = 0 }
                }
                HoldPad("▼") { if (it) moveY = 1 else if (moveY > 0) moveY = 0 }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ActionButton("攻撃", true, ActRed) {
                    local = ActionFieldRules.attack(local)
                }
                Spacer(Modifier.height(10.dp))
                ActionButton("捕獲", captureChance > 0,
                    Color(0xFF262626)) {
                    local = ActionFieldRules.capture(local)
                }
            }
        }
        if (captureChance > 0) {
            Text("捕獲チャンス！ 成功率 " + captureChance + "%",
                color = ActRed, style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold)
        }
        Text("岩壁は粉砕持ちで叩いて壊す（南のギアを捕獲すると編成入り）。" +
            "川は橋か遊泳で渡る。北の祠がゴール。",
            color = ActMuted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun HoldPad(label: String, onHold: (Boolean) -> Unit) {
    Box(
        Modifier.size(52.dp)
            .background(ActPanel, RoundedCornerShape(10.dp))
            .border(1.dp, ActLine, RoundedCornerShape(10.dp))
            .pointerInput(label) {
                awaitEachGesture {
                    awaitFirstDown()
                    onHold(true)
                    waitForUpOrCancellation()
                    onHold(false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = ActText,
            style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun ActionButton(
    label: String, enabled: Boolean, color: Color, onClick: () -> Unit
) {
    Button(onClick = onClick, enabled = enabled,
        modifier = Modifier.size(68.dp),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color, contentColor = Color.White,
            disabledContainerColor = Color(0xFF1C1C1C),
            disabledContentColor = Color(0xFF666666))) {
        Text(label, fontWeight = FontWeight.Bold)
    }
}
