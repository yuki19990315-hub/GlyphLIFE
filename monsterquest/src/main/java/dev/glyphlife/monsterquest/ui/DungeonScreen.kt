package dev.glyphlife.monsterquest.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
private val DPanel = Color(0xFF111111)
private val DLine = Color(0xFF7A7A7A)
private val DText = Color(0xFFF5F5F5)
private val DMuted = Color(0xFF9A9A9A)

private enum class TownPanel { NONE, PARTY, STORAGE, ITEM_SHOP, WEAPON_SHOP }

/** Main mode: mystery-dungeon field plus town shortcut panels. */
@Composable
fun DungeonScreen(
    state: QuestState, store: MonsterArtworkStore, revision: Int,
    onState: (QuestState) -> Unit
) {
    if (state.dungeonRun.active) {
        DungeonField(state, store, revision, onState)
    } else {
        TownHome(state, onState)
    }
}

// ------------------------------------------------------------ town

@Composable
private fun TownHome(state: QuestState, onState: (QuestState) -> Unit) {
    var panel by remember { mutableStateOf(TownPanel.NONE) }
    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text("街 / ホームタウン", color = DText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold)
        Text(
            "最深 B" + state.maxDepth + "F / " + state.tapRun.gold +
                "G / 捕獲玉 " + state.captureOrbs,
            color = DMuted, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(8.dp))
        Button(onClick = { onState(DungeonRules.start(state)) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                containerColor = DRed, contentColor = Color.White)) {
            Text("ダンジョンへ出発", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            ShortcutButton("編成", "パーティ変更", Modifier.weight(1f)) {
                panel = TownPanel.PARTY
            }
            Spacer(Modifier.width(8.dp))
            ShortcutButton("預ける", "バッグ⇔家の箱", Modifier.weight(1f)) {
                panel = TownPanel.STORAGE
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            val itemOpen = state.maxDepth >= DungeonRules.ITEM_SHOP_DEPTH
            ShortcutButton("アイテム屋",
                if (itemOpen) "薬とオーブ" else "B2F到達で開店",
                Modifier.weight(1f)) { if (itemOpen) panel = TownPanel.ITEM_SHOP }
            Spacer(Modifier.width(8.dp))
            val weaponOpen = state.maxDepth >= DungeonRules.WEAPON_SHOP_DEPTH
            ShortcutButton("武器屋",
                if (weaponOpen) "攻撃強化" else "B4F到達で開店",
                Modifier.weight(1f)) {
                if (weaponOpen) panel = TownPanel.WEAPON_SHOP
            }
        }
        Spacer(Modifier.height(12.dp))
        when (panel) {
            TownPanel.NONE -> Text(
                "ダンジョンで深く潜るほど街が発展します。" +
                    "まずはB2Fを目指そう。",
                color = DMuted, style = MaterialTheme.typography.bodySmall)
            TownPanel.PARTY -> PartyPanel(state, onState)
            TownPanel.STORAGE -> StoragePanel(state, onState)
            TownPanel.ITEM_SHOP -> ItemShopPanel(state, onState)
            TownPanel.WEAPON_SHOP -> WeaponShopPanel(state, onState)
        }
    }
}

@Composable
private fun ShortcutButton(
    title: String, sub: String, modifier: Modifier, onClick: () -> Unit
) {
    Box(
        modifier.background(DPanel, RoundedCornerShape(10.dp))
            .border(1.dp, DLine, RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column {
            Text(title, color = DText, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall)
            Text(sub, color = DMuted,
                style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun PartyPanel(state: QuestState, onState: (QuestState) -> Unit) {
    Column {
        Text("パーティ編成（最大3体／リーダーは相棒固定）",
            color = DText, fontWeight = FontWeight.Bold)
        if (state.captures.isEmpty()) {
            Text("まだ仲間がいません。ダンジョンで捕獲しよう。",
                color = DMuted, style = MaterialTheme.typography.bodySmall)
        }
        for (m in state.captures) {
            val inParty = m.id in state.partyIds
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    m.species + "（" + m.element + "）Lv" + m.level,
                    color = DText, modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium)
                Button(
                    onClick = { onState(DungeonRules.toggleParty(state, m.id)) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (inParty) DRed
                        else Color(0xFF262626),
                        contentColor = Color.White)
                ) { Text(if (inParty) "編成中" else "編成する") }
            }
        }
        Text("編成した仲間の能力（粉砕・遊泳など）がダンジョンでも効きます。",
            color = DMuted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun StoragePanel(state: QuestState, onState: (QuestState) -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text("バッグ " + state.bagItems.size + "/" +
                DungeonRules.BAG_CAP, color = DText,
                fontWeight = FontWeight.Bold)
            for ((kind, list) in state.bagItems.groupBy { it }) {
                Text(
                    DungeonRules.itemLabel(kind) + " ×" + list.size +
                        " ▶預ける",
                    color = DText,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth()
                        .clickable {
                            onState(DungeonRules.moveToStorage(state, kind))
                        }
                        .padding(vertical = 5.dp))
            }
            if (state.bagItems.isEmpty())
                Text("（空）", color = DMuted)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("家の箱 " + state.storageItems.size + "/" +
                DungeonRules.STORAGE_CAP, color = DText,
                fontWeight = FontWeight.Bold)
            for ((kind, list) in state.storageItems.groupBy { it }) {
                Text(
                    "◀入れる " + DungeonRules.itemLabel(kind) +
                        " ×" + list.size,
                    color = DText,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.fillMaxWidth()
                        .clickable {
                            onState(DungeonRules.moveToBag(state, kind))
                        }
                        .padding(vertical = 5.dp))
            }
            if (state.storageItems.isEmpty())
                Text("（空）", color = DMuted)
        }
    }
}

@Composable
private fun ItemShopPanel(state: QuestState, onState: (QuestState) -> Unit) {
    Column {
        Text("アイテム屋", color = DText, fontWeight = FontWeight.Bold)
        for (kind in listOf("POTION", "WARP", "POWER")) {
            val price = DungeonRules.itemPrice(kind)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(DungeonRules.itemLabel(kind) + " " + price + "G",
                    color = DText, modifier = Modifier.weight(1f))
                Button(
                    onClick = { onState(DungeonRules.buyItem(state, kind)) },
                    enabled = state.tapRun.gold >= price &&
                        state.bagItems.size < DungeonRules.BAG_CAP,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF262626),
                        contentColor = Color.White)
                ) { Text("買う") }
            }
        }
        Text("買ったものはバッグに入ります。",
            color = DMuted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun WeaponShopPanel(state: QuestState, onState: (QuestState) -> Unit) {
    val price = DungeonRules.weaponPrice(state)
    Column {
        Text("武器屋", color = DText, fontWeight = FontWeight.Bold)
        Text("現在の攻撃強化 +" + state.attackUpgrade +
            "（攻撃力に +" + state.attackUpgrade * 2 + "）",
            color = DText, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(6.dp))
        Button(
            onClick = { onState(DungeonRules.buyWeapon(state)) },
            enabled = state.tapRun.gold >= price &&
                state.attackUpgrade < GrowthRules.UPGRADE_CAP,
            colors = ButtonDefaults.buttonColors(
                containerColor = DRed, contentColor = Color.White)
        ) { Text("強化する " + price + "G") }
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
    val captureChance = DungeonRules.captureChance(state)
    val playerWild = remember(state.companion) {
        WildMonster(
            state.companion.id, state.companion.name,
            state.companion.element, 100, 10 + state.companion.level,
            level = state.companion.level,
            bodyType = if (state.companion.element == "光") "SPIRIT" else ""
        )
    }
    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("B" + run.depth + "F", color = DText,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(10.dp))
            LinearProgressIndicator(
                progress = { run.hp / DungeonRules.MAX_HP.toFloat() },
                modifier = Modifier.weight(1f),
                color = DRed, trackColor = Color(0xFF2A2A2A))
            Spacer(Modifier.width(8.dp))
            Text("HP " + run.hp, color = DText,
                style = MaterialTheme.typography.labelMedium)
        }
        Text("バッグ " + state.bagItems.size + "/" + DungeonRules.BAG_CAP +
            " / " + state.tapRun.gold + "G / 捕獲玉 " + state.captureOrbs,
            color = DMuted, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(6.dp))

        BoxWithConstraints(
            Modifier.fillMaxWidth().height(392.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF050505))
                .border(1.dp, DLine, RoundedCornerShape(8.dp))
        ) {
            val density = LocalDensity.current
            val vw = 11; val vh = 13
            val tilePx = with(density) {
                minOf(maxWidth / vw.toFloat(), maxHeight / vh.toFloat()).toPx()
            }
            val camX = (run.px - vw / 2).coerceIn(0, DungeonRules.MAP_W - vw)
            val camY = (run.py - vh / 2).coerceIn(0, DungeonRules.MAP_H - vh)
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
                            drawRect(Color(0xFF1B1B1B),
                                topLeft = Offset(x0, y0),
                                size = Size(tilePx, tilePx))
                            drawRect(Color(0xFF333333),
                                topLeft = Offset(x0, y0),
                                size = Size(tilePx, 2f))
                        } else {
                            drawCircle(Color(0xFF2A2A2A), radius = 1.6f,
                                center = Offset(
                                    x0 + tilePx / 2, y0 + tilePx / 2))
                            if (c == '>') {
                                drawLine(DRed,
                                    Offset(x0 + tilePx * 0.25f,
                                        y0 + tilePx * 0.35f),
                                    Offset(x0 + tilePx * 0.5f,
                                        y0 + tilePx * 0.6f), strokeWidth = 3f)
                                drawLine(DRed,
                                    Offset(x0 + tilePx * 0.5f,
                                        y0 + tilePx * 0.6f),
                                    Offset(x0 + tilePx * 0.75f,
                                        y0 + tilePx * 0.35f), strokeWidth = 3f)
                                drawLine(DRed,
                                    Offset(x0 + tilePx * 0.25f,
                                        y0 + tilePx * 0.6f),
                                    Offset(x0 + tilePx * 0.5f,
                                        y0 + tilePx * 0.85f), strokeWidth = 3f)
                                drawLine(DRed,
                                    Offset(x0 + tilePx * 0.5f,
                                        y0 + tilePx * 0.85f),
                                    Offset(x0 + tilePx * 0.75f,
                                        y0 + tilePx * 0.6f), strokeWidth = 3f)
                            }
                        }
                    }
                }
                // Floor items.
                for (item in run.items) {
                    if (item.x !in camX until camX + vw ||
                        item.y !in camY until camY + vh) continue
                    val x0 = sx(item.x); val y0 = sy(item.y)
                    when (item.kind) {
                        "POTION" -> {
                            drawRect(Color(0xFFF5F5F5),
                                topLeft = Offset(
                                    x0 + tilePx * 0.3f, y0 + tilePx * 0.3f),
                                size = Size(tilePx * 0.4f, tilePx * 0.4f))
                            drawLine(DRed,
                                Offset(x0 + tilePx * 0.5f, y0 + tilePx * 0.35f),
                                Offset(x0 + tilePx * 0.5f, y0 + tilePx * 0.65f),
                                strokeWidth = 3f)
                            drawLine(DRed,
                                Offset(x0 + tilePx * 0.35f, y0 + tilePx * 0.5f),
                                Offset(x0 + tilePx * 0.65f, y0 + tilePx * 0.5f),
                                strokeWidth = 3f)
                        }
                        "POWER" -> drawRect(DRed,
                            topLeft = Offset(
                                x0 + tilePx * 0.32f, y0 + tilePx * 0.32f),
                            size = Size(tilePx * 0.36f, tilePx * 0.36f))
                        else -> drawCircle(Color(0xFFF5F5F5),
                            radius = tilePx * 0.2f,
                            center = Offset(
                                x0 + tilePx / 2, y0 + tilePx / 2),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                width = 3f))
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
                    }, store, revision)
            }
            MonsterStaticSprite(playerWild,
                Modifier.size(44.dp).offset {
                    IntOffset(sx(run.px).roundToInt(), sy(run.py).roundToInt())
                }, store, revision)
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
        Spacer(Modifier.height(4.dp))
        Column(Modifier.heightIn(min = 52.dp)) {
            for (line in run.log.takeLast(3)) {
                Text(line, color = DText,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                StepPad("▲") { onState(DungeonRules.step(state, 0, -1)) }
                Row {
                    StepPad("◀") { onState(DungeonRules.step(state, -1, 0)) }
                    Spacer(Modifier.width(52.dp))
                    StepPad("▶") { onState(DungeonRules.step(state, 1, 0)) }
                }
                StepPad("▼") { onState(DungeonRules.step(state, 0, 1)) }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row {
                    SmallAction("攻撃", true, DRed) {
                        onState(DungeonRules.attack(state))
                    }
                    Spacer(Modifier.width(8.dp))
                    SmallAction("待つ", true, Color(0xFF262626)) {
                        onState(DungeonRules.waitTurn(state))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row {
                    SmallAction("捕獲", captureChance > 0,
                        Color(0xFF262626)) {
                        onState(DungeonRules.capture(state))
                    }
                    Spacer(Modifier.width(8.dp))
                    SmallAction("バッグ", true, Color(0xFF262626)) {
                        bagOpen = true
                    }
                }
            }
        }
        if (captureChance > 0) {
            Text("捕獲チャンス！ 成功率 " + captureChance + "%",
                color = DRed, style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun BagPanel(
    state: QuestState, onUse: (String) -> Unit,
    onGiveUp: () -> Unit, onClose: () -> Unit
) {
    Box(Modifier.fillMaxSize().background(Color(0xDD000000))
        .padding(14.dp)) {
        Column {
            Text("バッグ", color = DText, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            if (state.bagItems.isEmpty())
                Text("（空っぽ）", color = DMuted)
            for ((kind, list) in state.bagItems.groupBy { it }) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(DungeonRules.itemLabel(kind) + " ×" + list.size,
                        color = DText, modifier = Modifier.weight(1f))
                    Button(onClick = { onUse(kind) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DRed,
                            contentColor = Color.White)) {
                        Text("使う")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row {
                Button(onClick = onGiveUp,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF262626),
                        contentColor = Color.White)) {
                    Text("冒険をあきらめる")
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onClose,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF262626),
                        contentColor = Color.White)) {
                    Text("閉じる")
                }
            }
            Text("回復薬：HP+50 / ちからのタネ：冒険中 攻撃+3 / " +
                "帰還のオーブ：街へ戻る（使うとターン消費）",
                color = DMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun StepPad(label: String, onStep: () -> Unit) {
    val latest = rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()
    var job by remember { mutableStateOf<Job?>(null) }
    Box(
        Modifier.size(52.dp)
            .background(DPanel, RoundedCornerShape(10.dp))
            .border(1.dp, DLine, RoundedCornerShape(10.dp))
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
private fun SmallAction(
    label: String, enabled: Boolean, color: Color, onClick: () -> Unit
) {
    Button(onClick = onClick, enabled = enabled,
        modifier = Modifier.size(width = 64.dp, height = 52.dp),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color, contentColor = Color.White,
            disabledContainerColor = Color(0xFF1C1C1C),
            disabledContentColor = Color(0xFF666666))) {
        Text(label, fontWeight = FontWeight.Bold)
    }
}
