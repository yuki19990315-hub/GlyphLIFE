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
import kotlin.math.roundToInt

private val ActRed = Color(0xFFD71921)
private val ActPanel = Color(0xFF111111)
private val ActLine = Color(0xFF7A7A7A)
private val ActText = Color(0xFFF5F5F5)
private val ActMuted = Color(0xFF9A9A9A)

/** Plan C trial screen: portrait real-time action exploration.
 * Left/right hold pads, jump, attack and capture buttons.
 * The run lives in local state at frame rate; captures, orbs and gold
 * are synced back to the shared QuestState as soon as they change. */
@Composable
fun ActionFieldScreen(
    state: QuestState, store: MonsterArtworkStore, revision: Int,
    onState: (QuestState) -> Unit
) {
    var local by remember { mutableStateOf(state) }
    val run = local.actionRun
    var moveDir by remember { mutableIntStateOf(0) }

    // Frame loop.
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { }
            if (local.actionRun.started && !local.actionRun.cleared)
                local = ActionFieldRules.tick(local, moveDir, 33)
        }
    }
    // Sync durable outcomes to the parent state.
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

    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text("ACTION FIELD / 試作", color = ActText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        // HUD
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
        val foe = run.enemy
        if (foe != null && run.enemyHp > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(foe.species, color = ActMuted,
                    style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.width(6.dp))
                LinearProgressIndicator(
                    progress = {
                        run.enemyHp / foe.maxHp.toFloat().coerceAtLeast(1f)
                    },
                    modifier = Modifier.weight(1f),
                    color = Color(0xFFEDEDED),
                    trackColor = Color(0xFF2A2A2A))
                Spacer(Modifier.width(8.dp))
                Text(run.enemyHp.toString() + "/" + foe.maxHp,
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

        // Stage
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(330.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF050505))
                .border(1.dp, ActLine, RoundedCornerShape(8.dp))
        ) {
            val tilePx = with(LocalDensity.current) {
                (maxWidth / 13f).toPx()
            }
            val stageH = with(LocalDensity.current) { maxHeight.toPx() }
            val floorY = stageH - tilePx * 1.1f
            val camX = (run.x - 6f).coerceIn(
                0f, ActionFieldRules.WORLD_W - 13f)
            fun sx(wx: Float) = (wx - camX) * tilePx
            fun sy(wy: Float) = floorY - (ActionFieldRules.FLOOR - wy) * tilePx

            PixelParallaxStage(
                area = PixelBiome.MEADOW, position = run.x * 10f,
                foreground = false, modifier = Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                // Floor line.
                drawRect(Color(0xFF161616),
                    topLeft = Offset(0f, floorY),
                    size = Size(size.width, size.height - floorY))
                drawLine(Color(0xFFEDEDED), Offset(0f, floorY),
                    Offset(size.width, floorY), strokeWidth = 2f)
                // Platforms.
                for (p in ActionFieldRules.platforms) {
                    val x0 = sx(p.start); val x1 = sx(p.end)
                    if (x1 < 0f || x0 > size.width) continue
                    drawRect(Color(0xFF1C1C1C),
                        topLeft = Offset(x0, sy(p.y)),
                        size = Size(x1 - x0, tilePx * 0.35f))
                    drawLine(Color(0xFFEDEDED), Offset(x0, sy(p.y)),
                        Offset(x1, sy(p.y)), strokeWidth = 2f)
                }
                // Chest.
                if (!run.chestTaken) {
                    val cx = sx(ActionFieldRules.CHEST_X)
                    drawRect(ActRed,
                        topLeft = Offset(cx - tilePx * 0.3f,
                            sy(6.8f) - tilePx * 0.55f),
                        size = Size(tilePx * 0.6f, tilePx * 0.55f))
                }
                // Smash wall.
                if (!run.wallBroken) {
                    val wx = sx(ActionFieldRules.WALL_X)
                    drawRect(Color(0xFF3A0D10),
                        topLeft = Offset(wx, floorY - tilePx * 3f),
                        size = Size(tilePx, tilePx * 3f))
                    drawRect(ActRed,
                        topLeft = Offset(wx, floorY - tilePx * 3f),
                        size = Size(tilePx, 3f))
                    val cracks = 3 - run.wallHp
                    for (i in 0 until cracks) {
                        val cy = floorY - tilePx * (0.7f + i * 0.8f)
                        drawLine(Color(0xFFF5F5F5),
                            Offset(wx + tilePx * 0.15f, cy),
                            Offset(wx + tilePx * 0.8f, cy - tilePx * 0.3f),
                            strokeWidth = 2f)
                    }
                }
                // Goal door.
                val gx = sx(ActionFieldRules.GOAL_X)
                drawRect(Color.Transparent,
                    topLeft = Offset(gx, floorY - tilePx * 2.2f),
                    size = Size(tilePx * 0.9f, tilePx * 2.2f))
                drawLine(Color(0xFFF5F5F5),
                    Offset(gx, floorY - tilePx * 2.2f),
                    Offset(gx, floorY), strokeWidth = 3f)
                drawLine(Color(0xFFF5F5F5),
                    Offset(gx + tilePx * 0.9f, floorY - tilePx * 2.2f),
                    Offset(gx + tilePx * 0.9f, floorY), strokeWidth = 3f)
                drawLine(Color(0xFFF5F5F5),
                    Offset(gx, floorY - tilePx * 2.2f),
                    Offset(gx + tilePx * 0.9f, floorY - tilePx * 2.2f),
                    strokeWidth = 3f)
            }
            // Enemy sprite.
            if (foe != null && run.enemyHp > 0) {
                MonsterStaticSprite(foe,
                    Modifier.size(54.dp).offset {
                        IntOffset(
                            (sx(run.enemyX) - tilePx * 0.75f).roundToInt(),
                            (sy(ActionFieldRules.FLOOR) - tilePx * 1.5f)
                                .roundToInt())
                    }, store, revision)
            }
            // Player sprite (flashes while hurt cooldown is active).
            if (run.hurtCooldownMs < 400) {
                MonsterStaticSprite(playerWild,
                    Modifier.size(58.dp).offset {
                        IntOffset(
                            (sx(run.x) - tilePx * 0.8f).roundToInt(),
                            (sy(run.y) - tilePx * 1.55f).roundToInt())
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

        // Controls: hold pads left, action buttons right.
        Row(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Row {
                HoldPad("◀") { moveDir = it }
                Spacer(Modifier.width(10.dp))
                HoldPad("▶") { moveDir = if (it != 0) 1 else 0 }
            }
            Row {
                ActionButton("捕獲", captureChance > 0,
                    Color(0xFF262626)) {
                    local = ActionFieldRules.capture(local)
                }
                Spacer(Modifier.width(8.dp))
                ActionButton("跳", true, Color(0xFF262626)) {
                    local = ActionFieldRules.jump(local)
                }
                Spacer(Modifier.width(8.dp))
                ActionButton("攻撃", true, ActRed) {
                    local = ActionFieldRules.attack(local)
                }
            }
        }
        if (captureChance > 0) {
            Text("捕獲チャンス！ 成功率 " + captureChance + "%",
                color = ActRed, style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold)
        }
        Text("壁は粉砕持ち（岩型・機械型を編成）で叩くと壊れる。" +
            "高台の宝箱は飛行持ちの空中ジャンプが届く。",
            color = ActMuted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun HoldPad(label: String, onHold: (Int) -> Unit) {
    val dir = if (label == "◀") -1 else 1
    Box(
        Modifier.size(74.dp)
            .background(ActPanel, RoundedCornerShape(10.dp))
            .border(1.dp, ActLine, RoundedCornerShape(10.dp))
            .pointerInput(label) {
                awaitEachGesture {
                    awaitFirstDown()
                    onHold(dir)
                    waitForUpOrCancellation()
                    onHold(0)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = ActText,
            style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
private fun ActionButton(
    label: String, enabled: Boolean, color: Color, onClick: () -> Unit
) {
    Button(onClick = onClick, enabled = enabled,
        modifier = Modifier.size(64.dp),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color, contentColor = Color.White,
            disabledContainerColor = Color(0xFF1C1C1C),
            disabledContentColor = Color(0xFF666666))) {
        Text(label, fontWeight = FontWeight.Bold)
    }
}
