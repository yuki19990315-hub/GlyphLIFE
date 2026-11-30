package dev.glyphlife.monsterquest.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.glyphlife.monsterquest.data.MonsterArtworkStore
import dev.glyphlife.monsterquest.model.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val DRed = Color(0xFFD71921)
private val DPanel = Color(0xFF101010)
private val DLine = Color(0xFF3A3A3A)
private val DText = Color(0xFFF5F5F5)
private val DMuted = Color(0xFF8A8A8A)

private enum class TownPanel { NONE, PARTY, STORAGE, ITEM_SHOP, WEAPON_SHOP }

/** Main mode: mystery-dungeon field plus town shortcut panels. */
@Composable
fun DungeonScreen(
    state: QuestState, store: MonsterArtworkStore, revision: Int,
    onState: (QuestState) -> Unit,
    onNavigate: (QuestTab) -> Unit = {}
) {
    if (state.dungeonRun.active) {
        DungeonField(state, store, revision, onState)
    } else {
        TownHome(state, store, revision, onState, onNavigate)
    }
}

@Composable
private fun RedRule() {
    Box(Modifier.fillMaxWidth().height(2.dp).background(DRed))
}

// ------------------------------------------------------------ town

@Composable
private fun TownHome(
    state: QuestState, store: MonsterArtworkStore, revision: Int,
    onState: (QuestState) -> Unit,
    onNavigate: (QuestTab) -> Unit = {}
) {
    var panel by remember { mutableStateOf(TownPanel.NONE) }
    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            DotText("TOWN", dot = 3.6.dp)
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text("最深記録", color = DMuted,
                    style = MaterialTheme.typography.labelSmall)
                DotText("B" + state.maxDepth + "F",
                    dot = 2.6.dp, color = DRed)
            }
        }
        Spacer(Modifier.height(6.dp))
        RedRule()
        Spacer(Modifier.height(8.dp))
        Row {
            DotText("G " + state.tapRun.gold, dot = 2.dp)
            Spacer(Modifier.width(16.dp))
            DotText("PARTY x" + (state.partyIds.size + 1), dot = 2.dp)
            Spacer(Modifier.width(16.dp))
            DotText("BAG " + state.bagItems.size + "/" +
                DungeonRules.BAG_CAP, dot = 2.dp)
        }
        Spacer(Modifier.height(14.dp))
        Button(onClick = { onState(DungeonRules.start(state)) },
            modifier = Modifier.fillMaxWidth().height(58.dp),
            shape = RoundedCornerShape(6.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = DRed, contentColor = Color.White)) {
            Text("ダンジョンへ出発", fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(10.dp))
            DotText("B1F", dot = 2.2.dp, color = Color.White,
                dimColor = Color(0x55FFFFFF))
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            ShortcutCard("01", "編成", "パーティ変更", false,
                Modifier.weight(1f)) { panel = TownPanel.PARTY }
            Spacer(Modifier.width(10.dp))
            ShortcutCard("02", "預ける", "バッグ⇔家の箱", false,
                Modifier.weight(1f)) { panel = TownPanel.STORAGE }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            val itemOpen = state.maxDepth >= DungeonRules.ITEM_SHOP_DEPTH
            ShortcutCard("03", "アイテム屋",
                if (itemOpen) "薬とオーブ" else "B2F到達で開店",
                !itemOpen, Modifier.weight(1f)) {
                if (itemOpen) panel = TownPanel.ITEM_SHOP
            }
            Spacer(Modifier.width(10.dp))
            val weaponOpen =
                state.maxDepth >= DungeonRules.WEAPON_SHOP_DEPTH
            ShortcutCard("04", "武器屋",
                if (weaponOpen) "攻撃強化" else "B4F到達で開店",
                !weaponOpen, Modifier.weight(1f)) {
                if (weaponOpen) panel = TownPanel.WEAPON_SHOP
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            ShortcutCard("05", "挑戦", "塔とアリーナ", false,
                Modifier.weight(1f)) { onNavigate(QuestTab.CHALLENGE) }
            Spacer(Modifier.width(10.dp))
            ShortcutCard("06", "相棒ホーム", "相棒と図鑑・合成", false,
                Modifier.weight(1f)) { onNavigate(QuestTab.HOME) }
        }
        Spacer(Modifier.height(16.dp))
        when (panel) {
            TownPanel.NONE -> Text(
                "深く潜るほど街が発展します。まずはB2Fを目指そう。" +
                    "敵は弱らせると捕獲できて、編成すると能力が効きます。",
                color = DMuted, style = MaterialTheme.typography.bodySmall)
            TownPanel.PARTY -> PartyPanel(state, store, revision, onState)
            TownPanel.STORAGE -> StoragePanel(state, onState)
            TownPanel.ITEM_SHOP -> ItemShopPanel(state, onState)
            TownPanel.WEAPON_SHOP -> WeaponShopPanel(state, onState)
        }
    }
}

@Composable
private fun ShortcutCard(
    index: String, title: String, sub: String, locked: Boolean,
    modifier: Modifier, onClick: () -> Unit
) {
    Box(
        modifier.background(DPanel, RoundedCornerShape(6.dp))
            .border(1.dp, if (locked) Color(0xFF262626) else DLine,
                RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Column {
            DotText(index, dot = 1.8.dp,
                color = if (locked) Color(0xFF555555) else DRed)
            Spacer(Modifier.height(6.dp))
            Text(title,
                color = if (locked) Color(0xFF666666) else DText,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium)
            Text(sub, color = DMuted,
                style = MaterialTheme.typography.labelSmall)
            if (locked) {
                Spacer(Modifier.height(4.dp))
                DotText("LOCK", dot = 1.6.dp, color = DRed)
            }
        }
    }
}

@Composable
private fun PanelHeader(index: String, title: String) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DotText(index, dot = 2.dp, color = DRed)
            Spacer(Modifier.width(10.dp))
            Text(title, color = DText, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(DLine))
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PartyPanel(
    state: QuestState, store: MonsterArtworkStore, revision: Int,
    onState: (QuestState) -> Unit
) {
    Column {
        PanelHeader("01", "パーティ編成")
        Text("最大3体／リーダーは相棒固定。能力（粉砕・遊泳など）は編成で効く",
            color = DMuted, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(6.dp))
        if (state.captures.isEmpty()) {
            Text("まだ仲間がいません。ダンジョンで捕獲しよう。",
                color = DMuted, style = MaterialTheme.typography.bodySmall)
        }
        for (m in state.captures) {
            val inParty = m.id in state.partyIds
            Row(
                Modifier.fillMaxWidth()
                    .background(if (inParty) Color(0xFF1A0508)
                        else Color.Transparent, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MonsterStaticSprite(m, Modifier.size(46.dp), store, revision)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.species, color = DText,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium)
                    DotText("LV" + m.level, dot = 1.6.dp, color = DMuted)
                }
                Text(m.element, color = DMuted,
                    style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        onState(DungeonRules.toggleParty(state, m.id))
                    },
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (inParty) DRed
                        else Color(0xFF262626),
                        contentColor = Color.White)
                ) { Text(if (inParty) "編成中" else "編成する") }
            }
        }
    }
}

@Composable
private fun StoragePanel(state: QuestState, onState: (QuestState) -> Unit) {
    Column {
        PanelHeader("02", "あずかりボックス")
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                DotText("BAG " + state.bagItems.size + "/" +
                    DungeonRules.BAG_CAP, dot = 1.8.dp)
                Spacer(Modifier.height(6.dp))
                for ((kind, list) in state.bagItems.groupBy { it }) {
                    Text(
                        DungeonRules.itemLabel(kind) + " x" + list.size +
                            " >>",
                        color = DText,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth()
                            .clickable {
                                onState(
                                    DungeonRules.moveToStorage(state, kind))
                            }
                            .padding(vertical = 6.dp))
                }
                if (state.bagItems.isEmpty())
                    Text("（空）", color = DMuted)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                DotText("BOX " + state.storageItems.size + "/" +
                    DungeonRules.STORAGE_CAP, dot = 1.8.dp)
                Spacer(Modifier.height(6.dp))
                for ((kind, list) in state.storageItems.groupBy { it }) {
                    Text(
                        "<< " + DungeonRules.itemLabel(kind) +
                            " x" + list.size,
                        color = DText,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth()
                            .clickable {
                                onState(DungeonRules.moveToBag(state, kind))
                            }
                            .padding(vertical = 6.dp))
                }
                if (state.storageItems.isEmpty())
                    Text("（空）", color = DMuted)
            }
        }
        Text("タップで移動します。", color = DMuted,
            style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun ItemShopPanel(state: QuestState, onState: (QuestState) -> Unit) {
    Column {
        PanelHeader("03", "アイテム屋")
        for (kind in listOf("APPLE", "POTION", "WARP", "POWER")) {
            val price = DungeonRules.itemPrice(kind)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(DungeonRules.itemLabel(kind), color = DText,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium)
                DotText(price.toString() + "G", dot = 1.8.dp, color = DMuted)
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = { onState(DungeonRules.buyItem(state, kind)) },
                    enabled = state.tapRun.gold >= price &&
                        state.bagItems.size < DungeonRules.BAG_CAP,
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF262626),
                        contentColor = Color.White)
                ) { Text("買う") }
            }
            Box(Modifier.fillMaxWidth().height(1.dp)
                .background(Color(0xFF1E1E1E)))
        }
        Text("買ったものはバッグに入ります。",
            color = DMuted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun WeaponShopPanel(state: QuestState, onState: (QuestState) -> Unit) {
    val price = DungeonRules.weaponPrice(state)
    Column {
        PanelHeader("04", "武器屋")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("攻撃強化", color = DText,
                style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(10.dp))
            DotText("+" + state.attackUpgrade, dot = 2.2.dp, color = DRed)
        }
        Text("全ての攻撃に +" + state.attackUpgrade * 2 + " の補正",
            color = DMuted, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { onState(DungeonRules.buyWeapon(state)) },
            enabled = state.tapRun.gold >= price &&
                state.attackUpgrade < GrowthRules.UPGRADE_CAP,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(6.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = DRed, contentColor = Color.White)
        ) {
            Text("強化する", fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))
            DotText(price.toString() + "G", dot = 2.dp,
                color = Color.White, dimColor = Color(0x55FFFFFF))
        }
    }
}

// ------------------------------------------------------------ dungeon

@Composable
private fun DungeonField(
    state: QuestState, store: MonsterArtworkStore, revision: Int,
    onState: (QuestState) -> Unit
) {
    val run = state.dungeonRun
    var bagOpen by remember { mutableStateOf(false) }
    val playerWild = remember(state.companion) {
        WildMonster(
            state.companion.id, state.companion.name,
            state.companion.element, 100, 10 + state.companion.level,
            level = state.companion.level,
            bodyType = if (state.companion.element == "光") "SPIRIT" else ""
        )
    }
    val pulse = rememberInfiniteTransition(label = "stairs")
        .animateFloat(0.35f, 1f,
            infiniteRepeatable(tween(700), RepeatMode.Reverse),
            label = "pulse").value
    // Deeper floors stain the walls toward dark red.
    val depthT = ((run.depth - 1) / 9f).coerceIn(0f, 1f)
    val wallColor = lerp(Color(0xFF232323), Color(0xFF3D0E13), depthT)
    val wallTop = lerp(Color(0xFF454545), Color(0xFF6E1A21), depthT)

    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            DotText("B" + run.depth + "F", dot = 3.4.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                SegmentedBar(
                    run.hp / DungeonRules.MAX_HP.toFloat(),
                    modifier = Modifier.fillMaxWidth(),
                    fill = if (run.hp <= 25) DRed else Color(0xFFF5F5F5),
                    height = 9.dp)
                Spacer(Modifier.height(4.dp))
                DotText("HP " + run.hp, dot = 1.7.dp, color = DMuted)
            }
            Spacer(Modifier.width(14.dp))
            Column(horizontalAlignment = Alignment.End) {
                DotText("G " + state.tapRun.gold, dot = 1.9.dp)
                Spacer(Modifier.height(4.dp))
                DotText("BAG " + state.bagItems.size + "/" +
                    DungeonRules.BAG_CAP, dot = 1.9.dp, color = DMuted)
            }
        }
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("おなか", color = DMuted,
                style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.width(8.dp))
            SegmentedBar(
                run.belly / DungeonRules.MAX_BELLY.toFloat(),
                modifier = Modifier.weight(1f), segments = 10,
                fill = if (run.belly <= 20) DRed else Color(0xFFB8B8B8),
                height = 6.dp)
            Spacer(Modifier.width(8.dp))
            DotText(run.belly.toString(), dot = 1.6.dp, color = DMuted)
        }
        Spacer(Modifier.height(8.dp))

        BoxWithConstraints(
            Modifier.fillMaxWidth().height(400.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF040404))
                .border(1.dp, DLine, RoundedCornerShape(6.dp))
        ) {
            val density = LocalDensity.current
            val vw = 11; val vh = 13
            val tilePx = with(density) {
                minOf(maxWidth / vw.toFloat(),
                    maxHeight / vh.toFloat()).toPx()
            }
            val camX = (run.px - vw / 2)
                .coerceIn(0, DungeonRules.MAP_W - vw)
            val camY = (run.py - vh / 2)
                .coerceIn(0, DungeonRules.MAP_H - vh)
            fun sx(cx: Int) = (cx - camX) * tilePx
            fun sy(cy: Int) = (cy - camY) * tilePx
            Canvas(Modifier.fillMaxSize()) {
                for (gy in camY until camY + vh) {
                    if (gy !in run.grid.indices) continue
                    val row = run.grid[gy]
                    for (gx in camX until camX + vw) {
                        if (gx !in row.indices) continue
                        val c = row[gx]
                        val x0 = sx(gx); val y0 = sy(gy)
                        if (c == '#') {
                            drawRect(wallColor,
                                topLeft = Offset(x0, y0),
                                size = Size(tilePx, tilePx))
                            drawRect(wallTop,
                                topLeft = Offset(x0, y0),
                                size = Size(tilePx, 3f))
                            drawRect(Color(0xFF0A0A0A),
                                topLeft = Offset(x0, y0 + tilePx - 3f),
                                size = Size(tilePx, 3f))
                            drawCircle(Color(0xFF101010), radius = 1.8f,
                                center = Offset(
                                    x0 + tilePx / 2, y0 + tilePx / 2))
                        } else {
                            drawRect(
                                if ((gx + gy) % 2 == 0) Color(0xFF0A0A0A)
                                else Color(0xFF060606),
                                topLeft = Offset(x0, y0),
                                size = Size(tilePx, tilePx))
                            drawCircle(Color(0xFF2E2E2E), radius = 1.5f,
                                center = Offset(
                                    x0 + tilePx / 2, y0 + tilePx / 2))
                            if (c == '>') {
                                val a = pulse
                                val col = DRed.copy(alpha = a)
                                drawLine(col,
                                    Offset(x0 + tilePx * 0.28f,
                                        y0 + tilePx * 0.3f),
                                    Offset(x0 + tilePx * 0.5f,
                                        y0 + tilePx * 0.52f), strokeWidth = 3.5f)
                                drawLine(col,
                                    Offset(x0 + tilePx * 0.5f,
                                        y0 + tilePx * 0.52f),
                                    Offset(x0 + tilePx * 0.72f,
                                        y0 + tilePx * 0.3f), strokeWidth = 3.5f)
                                drawLine(col,
                                    Offset(x0 + tilePx * 0.28f,
                                        y0 + tilePx * 0.55f),
                                    Offset(x0 + tilePx * 0.5f,
                                        y0 + tilePx * 0.77f), strokeWidth = 3.5f)
                                drawLine(col,
                                    Offset(x0 + tilePx * 0.5f,
                                        y0 + tilePx * 0.77f),
                                    Offset(x0 + tilePx * 0.72f,
                                        y0 + tilePx * 0.55f), strokeWidth = 3.5f)
                            }
                        }
                    }
                }
                for (item in run.items) {
                    if (item.x !in camX until camX + vw ||
                        item.y !in camY until camY + vh) continue
                    val x0 = sx(item.x); val y0 = sy(item.y)
                    drawCircle(Color(0x22FFFFFF), radius = tilePx * 0.48f,
                        center = Offset(
                            x0 + tilePx / 2, y0 + tilePx / 2))
                    when (item.kind) {
                        "POTION" -> {
                            drawRect(Color(0xFFF5F5F5),
                                topLeft = Offset(
                                    x0 + tilePx * 0.3f, y0 + tilePx * 0.3f),
                                size = Size(tilePx * 0.4f, tilePx * 0.4f))
                            drawLine(DRed,
                                Offset(x0 + tilePx * 0.5f,
                                    y0 + tilePx * 0.35f),
                                Offset(x0 + tilePx * 0.5f,
                                    y0 + tilePx * 0.65f), strokeWidth = 3f)
                            drawLine(DRed,
                                Offset(x0 + tilePx * 0.35f,
                                    y0 + tilePx * 0.5f),
                                Offset(x0 + tilePx * 0.65f,
                                    y0 + tilePx * 0.5f), strokeWidth = 3f)
                        }
                        "APPLE" -> {
                            drawCircle(DRed, radius = tilePx * 0.22f,
                                center = Offset(
                                    x0 + tilePx / 2, y0 + tilePx * 0.55f))
                            drawCircle(Color(0xFF3F7A3F),
                                radius = tilePx * 0.09f,
                                center = Offset(
                                    x0 + tilePx * 0.58f, y0 + tilePx * 0.3f))
                        }
                        "POWER" -> drawRect(DRed,
                            topLeft = Offset(
                                x0 + tilePx * 0.32f, y0 + tilePx * 0.32f),
                            size = Size(tilePx * 0.36f, tilePx * 0.36f))
                        else -> drawCircle(Color(0xFFF5F5F5),
                            radius = tilePx * 0.2f,
                            center = Offset(
                                x0 + tilePx / 2, y0 + tilePx / 2),
                            style = Stroke(width = 3f))
                    }
                }
            }
            for (e in run.enemies) {
                if (e.hp <= 0) continue
                if (e.x !in camX until camX + vw ||
                    e.y !in camY until camY + vh) continue
                MonsterStaticSprite(e.foe,
                    Modifier.size(40.dp).offset {
                        IntOffset(sx(e.x).roundToInt(), sy(e.y).roundToInt())
                    }, store, revision,
                    direction = dirOf(run.px - e.x, run.py - e.y))
            }
            for (f in run.followers) {
                if (f.hp <= 0) continue
                if (f.x !in camX until camX + vw ||
                    f.y !in camY until camY + vh) continue
                MonsterStaticSprite(f.monster,
                    Modifier.size(40.dp).offset {
                        IntOffset(sx(f.x).roundToInt(), sy(f.y).roundToInt())
                    }, store, revision,
                    direction = dirOf(run.px - f.x, run.py - f.y))
            }
            MonsterStaticSprite(playerWild,
                Modifier.size(44.dp).offset {
                    IntOffset(sx(run.px).roundToInt(), sy(run.py).roundToInt())
                }, store, revision,
                direction = dirOf(run.faceX, run.faceY))
            // Overlay: enemy HP bars, player ring + facing, frame corners.
            Canvas(Modifier.fillMaxSize()) {
                for (e in run.enemies) {
                    if (e.hp <= 0 || e.hp >= e.foe.maxHp) continue
                    if (e.x !in camX until camX + vw ||
                        e.y !in camY until camY + vh) continue
                    val x0 = sx(e.x); val y0 = sy(e.y)
                    val frac = e.hp / e.foe.maxHp.toFloat()
                    drawRect(Color(0xFF262626),
                        topLeft = Offset(x0 + 3f, y0 - 2f),
                        size = Size(tilePx - 6f, 4f))
                    drawRect(DRed,
                        topLeft = Offset(x0 + 3f, y0 - 2f),
                        size = Size((tilePx - 6f) * frac, 4f))
                }
                val px0 = sx(run.px); val py0 = sy(run.py)
                drawCircle(Color(0xFFF5F5F5), radius = tilePx * 0.34f,
                    center = Offset(px0 + tilePx / 2, py0 + tilePx * 0.82f),
                    style = Stroke(width = 2f))
                val fx = px0 + tilePx / 2 + run.faceX * tilePx * 0.62f
                val fy = py0 + tilePx / 2 + run.faceY * tilePx * 0.62f
                val path = Path().apply {
                    moveTo(fx, fy)
                    lineTo(fx - tilePx * 0.14f - run.faceY * tilePx * 0.1f,
                        fy - tilePx * 0.14f - run.faceX * tilePx * 0.1f)
                    lineTo(fx + tilePx * 0.14f - run.faceY * tilePx * 0.1f,
                        fy + tilePx * 0.14f - run.faceX * tilePx * 0.1f)
                    close()
                }
                drawPath(path, DRed)
                // Corner brackets.
                val m = 10f; val l = 22f; val w2 = size.width; val h2 = size.height
                listOf(
                    Offset(m, m) to (1 to 1),
                    Offset(w2 - m, m) to (-1 to 1),
                    Offset(m, h2 - m) to (1 to -1),
                    Offset(w2 - m, h2 - m) to (-1 to -1)
                ).forEach { (o, d) ->
                    drawLine(Color(0xFFF5F5F5), o,
                        Offset(o.x + l * d.first, o.y), strokeWidth = 2.5f)
                    drawLine(Color(0xFFF5F5F5), o,
                        Offset(o.x, o.y + l * d.second), strokeWidth = 2.5f)
                }
            }
            if (bagOpen) {
                BagPanel(state,
                    onUse = { kind ->
                        onState(DungeonRules.useItem(state, kind))
                        bagOpen = false
                    },
                    onGiveUp = {
                        onState(DungeonRules.giveUp(state)); bagOpen = false
                    },
                    onClose = { bagOpen = false })
            }
        }
        Spacer(Modifier.height(6.dp))
        Column(Modifier.heightIn(min = 54.dp)) {
            val lines = run.log.takeLast(3)
            lines.forEachIndexed { i, line ->
                Text("> " + line,
                    color = if (i == lines.lastIndex) DText else DMuted,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row {
                    StepPad("↖", 46) { onState(DungeonRules.step(state, -1, -1)) }
                    StepPad("▲", 46) { onState(DungeonRules.step(state, 0, -1)) }
                    StepPad("↗", 46) { onState(DungeonRules.step(state, 1, -1)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StepPad("◀", 46) { onState(DungeonRules.step(state, -1, 0)) }
                    Box(Modifier.size(46.dp),
                        contentAlignment = Alignment.Center) {
                        Box(Modifier.size(7.dp)
                            .background(DRed, CircleShape))
                    }
                    StepPad("▶", 46) { onState(DungeonRules.step(state, 1, 0)) }
                }
                Row {
                    StepPad("↙", 46) { onState(DungeonRules.step(state, -1, 1)) }
                    StepPad("▼", 46) { onState(DungeonRules.step(state, 0, 1)) }
                    StepPad("↘", 46) { onState(DungeonRules.step(state, 1, 1)) }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row {
                    ActionCircle("攻撃", true, DRed) {
                        onState(DungeonRules.attack(state))
                    }
                    Spacer(Modifier.width(10.dp))
                    ActionSquare("待つ", true) {
                        onState(DungeonRules.waitTurn(state))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row {
                    ActionSquare("バッグ", true) { bagOpen = true }
                }
            }
        }
    }
}

@Composable
private fun BagPanel(
    state: QuestState, onUse: (String) -> Unit,
    onGiveUp: () -> Unit, onClose: () -> Unit
) {
    Box(Modifier.fillMaxSize().background(Color(0xE6000000))
        .padding(14.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DotText("BAG", dot = 2.6.dp)
                Spacer(Modifier.width(10.dp))
                DotText(state.bagItems.size.toString() + "/" +
                    DungeonRules.BAG_CAP, dot = 2.dp, color = DMuted)
            }
            Spacer(Modifier.height(4.dp))
            RedRule()
            Spacer(Modifier.height(8.dp))
            if (state.bagItems.isEmpty())
                Text("（空っぽ）", color = DMuted)
            for ((kind, list) in state.bagItems.groupBy { it }) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(DungeonRules.itemLabel(kind) + " x" + list.size,
                        color = DText, modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { onUse(kind) },
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DRed,
                            contentColor = Color.White)) {
                        Text("使う")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row {
                Button(onClick = onGiveUp,
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF262626),
                        contentColor = Color.White)) {
                    Text("冒険をあきらめる")
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onClose,
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF262626),
                        contentColor = Color.White)) {
                    Text("閉じる")
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("リンゴ：おなか+50 / 回復薬：HP+50 / " +
                "ちからのタネ：冒険中 攻撃+3 / 帰還のオーブ：街へ戻る",
                color = DMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

private fun dirOf(dx: Int, dy: Int):
    dev.glyphlife.monsterquest.pixel.SpriteDir = when {
    dy < 0 -> dev.glyphlife.monsterquest.pixel.SpriteDir.UP
    dy > 0 -> dev.glyphlife.monsterquest.pixel.SpriteDir.DOWN
    dx < 0 -> dev.glyphlife.monsterquest.pixel.SpriteDir.LEFT
    else -> dev.glyphlife.monsterquest.pixel.SpriteDir.RIGHT
}

@Composable
private fun StepPad(label: String, sizeDp: Int = 52, onStep: () -> Unit) {
    val latest = rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    Box(
        Modifier.size(sizeDp.dp)
            .background(Color(0xFF161616), RoundedCornerShape(8.dp))
            .pointerInput(label) {
                awaitEachGesture {
                    awaitFirstDown()
                    latest.value()
                    job = scope.launch {
                        delay(300)
                        while (true) {
                            latest.value()
                            delay(220)
                        }
                    }
                    waitForUpOrCancellation()
                    job?.cancel()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = DText,
            style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun ActionCircle(
    label: String, enabled: Boolean, color: Color, onClick: () -> Unit
) {
    Button(onClick = onClick, enabled = enabled,
        modifier = Modifier.size(66.dp),
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color, contentColor = Color.White,
            disabledContainerColor = Color(0xFF1C1C1C),
            disabledContentColor = Color(0xFF666666))) {
        Text(label, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ActionSquare(
    label: String, enabled: Boolean, onClick: () -> Unit
) {
    Button(onClick = onClick, enabled = enabled,
        modifier = Modifier.size(width = 66.dp, height = 52.dp),
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFF1C1C1C), contentColor = Color.White,
            disabledContainerColor = Color(0xFF141414),
            disabledContentColor = Color(0xFF666666))) {
        Text(label, fontWeight = FontWeight.Bold)
    }
}
