package dev.glyphlife.monsterquest.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import dev.glyphlife.monsterquest.pixel.DotomataArt
import dev.glyphlife.monsterquest.pixel.EnemyArt
import dev.glyphlife.monsterquest.pixel.DungeonLight
import dev.glyphlife.monsterquest.pixel.HdDungeonRenderer
import dev.glyphlife.monsterquest.pixel.HdTilesLogic
import dev.glyphlife.monsterquest.pixel.ItemArt
import dev.glyphlife.monsterquest.pixel.ParticleFx
import dev.glyphlife.monsterquest.pixel.TransitionMath
import dev.glyphlife.monsterquest.pixel.TransitionPattern
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glyphlife.monsterquest.data.MonsterArtworkStore
import dev.glyphlife.monsterquest.model.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

internal val DRed = Color(0xFFD71921)
internal val DPanel = Color(0xFF101010)
internal val DLine = Color(0xFF3A3A3A)
internal val DText = Color(0xFFF5F5F5)
internal val DMuted = Color(0xFF8A8A8A)

private enum class TownPanel {
    NONE, PARTY, STORAGE, ITEM_SHOP, WEAPON_SHOP, DEX, RECORDS, HOWTO,
    QUESTS, MAP, TRIAL, GROWTH
}

/** A one-shot particle effect playing over a dungeon cell. */
private data class ActiveFx(
    val kind: String, val x: Int, val y: Int, val startMs: Long
)

private fun fxFrameMs(kind: String): Long =
    if (kind == DungeonRules.FX_LIGHTNING) 50L else 30L

private fun fxDurationMs(kind: String, speed: Int = 0): Long =
    ParticleFx.frameCount(kind) * fxFrameMs(kind) /
        if (speed == 1) 2 else 1

/** A one-shot combat motion playing over a dungeon cell. */
private data class ActiveMotion(
    val motion: String, val x: Int, val y: Int,
    val species: String, val startMs: Long
)

/** One combat-motion frame every 100ms; the down pose is a
 *  single frame held long enough to read. */
private fun motionFrameMs(speed: Int = 0): Long =
    if (speed == 1) 50L else 100L

private fun motionDurationMs(m: ActiveMotion, speed: Int = 0): Long {
    val frames = maxOf(EnemyArt.frameCount(m.species, m.motion),
        DotomataArt.frameCount(m.species, m.motion))
    return maxOf(frames * motionFrameMs(speed),
        if (m.motion == DungeonRules.MOTION_DOWN) 500L else 300L) /
        if (speed == 1) 2 else 1
}

/** Main mode: mystery-dungeon field plus town shortcut panels. */
@Composable
fun DungeonScreen(
    state: QuestState, store: MonsterArtworkStore, revision: Int,
    onState: (QuestState) -> Unit,
    onNavigate: (QuestTab) -> Unit = {}
) {
    var transition by remember {
        mutableStateOf<Pair<TransitionPattern, QuestState>?>(null)
    }
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    // Big screen changes get a dot-matrix wipe: entering a dungeon,
    // moving to the next floor, and returning to town. The state swap
    // happens at full cover so the seam is never visible, and input
    // is dropped while the wipe runs.
    fun handleState(next: QuestState) {
        if (transition != null) return
        val now = state.dungeonRun
        val dest = next.dungeonRun
        val pattern = when {
            !now.active && dest.active -> TransitionPattern.DIAMOND
            now.active && !dest.active -> TransitionPattern.IRIS
            now.active && dest.depth > now.depth ->
                if (dest.depth % 5 == 0) TransitionPattern.BLINDS
                else TransitionPattern.CLOCK
            else -> null
        }
        if (pattern == null) {
            onState(next)
            return
        }
        transition = pattern to next
        scope.launch {
            progress.snapTo(0f)
            progress.animateTo(1f,
                tween(400, easing = FastOutSlowInEasing))
            onState(next)
            progress.animateTo(0f,
                tween(400, easing = FastOutSlowInEasing))
            transition = null
        }
    }
    // The naming dialog is shared: it opens from the dungeon
    // bag and from the town storage panel alike.
    var namingOpen by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        if (state.dungeonRun.active) {
            DungeonField(state, store, revision,
                { handleState(it) }, onNameStone = { namingOpen = true },
                paused = namingOpen || transition != null)
        } else {
            TownHome(state, store, revision,
                { handleState(it) }, onNavigate,
                onNameStone = { namingOpen = true })
        }
        transition?.let { (pattern, _) ->
            TransitionOverlay(pattern, progress.value)
        }
        if (namingOpen) {
            NamingDialog(state,
                onState = { handleState(it) },
                onClose = { namingOpen = false })
        }
    }
}

/**
 * Names a nameless magic stone. Generation is deterministic, so
 * the spell is previewed live as the player types; confirming
 * stores exactly the previewed spell.
 */
@Composable
private fun NamingDialog(
    state: QuestState, onState: (QuestState) -> Unit,
    onClose: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    val spell = remember(text) { NamingMagic.generate(text) }
    Box(Modifier.fillMaxSize().background(Color(0xE6000000))
        .padding(14.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DotText("NAME", dot = 2.6.dp)
                Spacer(Modifier.width(10.dp))
                Text("無銘の魔石", color = DText,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(4.dp))
            RedRule()
            Spacer(Modifier.height(8.dp))
            Text("魔石に名前をつけると、その名前から魔法が生まれる。" +
                "同じ名前はいつも同じ魔法になる。",
                color = DText,
                style = MaterialTheme.typography.bodyMedium)
            Text("カタカナのキーワードが効く: 属性（ファイア/アイス/" +
                "サンダー/ダーク…）、形（ボール/ランス/ワイド/レイン/" +
                "ノヴァ）、効果（フリーズ/ポイズン/ヒール/ドレイン/" +
                "メガ/ギガ）。他の文字でも必ず何かの魔法になる。",
                color = DMuted,
                style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(24) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("名前（24文字まで）") })
            Spacer(Modifier.height(10.dp))
            if (text.isNotBlank()) {
                Text("生まれる魔法: " + NamingMagic.describe(spell),
                    color = Color(0xFFFFC107),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium)
                Text("属性 " + spell.element + " / " +
                    NamingMagic.formLabel(spell.form) +
                    " / 射程・範囲 " + spell.range +
                    " / 辞書v" + spell.dictVersion,
                    color = DMuted,
                    style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.height(12.dp))
            Row {
                Button(
                    onClick = {
                        onState(DungeonRules.nameStone(state, text))
                        onClose()
                    },
                    enabled = text.isNotBlank(),
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DRed,
                        contentColor = Color.White)) {
                    Text("この名前で命名する")
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onClose,
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF262626),
                        contentColor = Color.White)) {
                    Text("やめる")
                }
            }
        }
    }
}

/**
 * Full-screen dot wipe. The canvas is split into coarse cells; each
 * cell fills once the animation progress reaches the threshold its
 * pattern assigns to its position. Drawn on top of everything and
 * consumes all touches, so input is ignored during a transition.
 */
@Composable
private fun TransitionOverlay(
    pattern: TransitionPattern, progress: Float
) {
    Canvas(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
        }
    ) {
        val cell = 14.dp.toPx()
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        val half = maxOf(size.width, size.height) / 2f
        val cx = size.width / 2f
        val cy = size.height / 2f
        val inset = cell * 0.12f
        val dotSize = Size(cell - inset * 2, cell - inset * 2)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val nx = (c * cell + cell / 2f - cx) / half
                val ny = (r * cell + cell / 2f - cy) / half
                if (!TransitionMath.filled(pattern, nx, ny, progress))
                    continue
                drawRect(Color(0xFF0A0A0A),
                    topLeft = Offset(c * cell + inset, r * cell + inset),
                    size = dotSize)
            }
        }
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
    onNavigate: (QuestTab) -> Unit = {},
    onNameStone: () -> Unit = {}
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
        Spacer(Modifier.height(8.dp))
        val townBitmap = remember {
            android.graphics.Bitmap.createBitmap(
                dev.glyphlife.monsterquest.pixel.TownArt.pixels(),
                dev.glyphlife.monsterquest.pixel.TownArt.W,
                dev.glyphlife.monsterquest.pixel.TownArt.H,
                android.graphics.Bitmap.Config.ARGB_8888
            ).asImageBitmap()
        }
        androidx.compose.foundation.Image(
            bitmap = townBitmap, contentDescription = null,
            modifier = Modifier.fillMaxWidth().height(104.dp)
                .clip(RoundedCornerShape(6.dp)),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        Spacer(Modifier.height(6.dp))
        RedRule()
        Spacer(Modifier.height(8.dp))
        Row {
            DotText("G " + state.tapRun.gold, dot = 2.dp)
            Spacer(Modifier.width(16.dp))
            DotText("PARTY x" + state.ownPartyIds.size, dot = 2.dp)
            Spacer(Modifier.width(16.dp))
            DotText("BAG " + state.bagItems.size + "/" +
                DungeonRules.BAG_CAP, dot = 2.dp)
        }
        Spacer(Modifier.height(14.dp))
        Button(onClick = { onState(CommandBattleRules.startExploration(state)) },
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
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            Button(onClick = {
                onState(CommandBattleRules.startExploration(state, area = "forest"))
            }, modifier = Modifier.weight(1f).height(50.dp),
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF2E7D32),
                    contentColor = Color.White)) {
                Text("もりへ出発", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                onState(CommandBattleRules.startExploration(state, area = "ocean"))
            }, modifier = Modifier.weight(1f).height(50.dp),
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1565C0),
                    contentColor = Color.White)) {
                Text("うみへ出発", fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = {
            onState(CommandBattleRules.startExploration(state, area = "volcano"))
        }, modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(6.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFFE65100),
                contentColor = Color.White)) {
            Text("かざんへ出発", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        Text("最深記録　どうくつ B" +
            (state.maxDepthByArea["cave"] ?: 0) + "F　もり B" +
            (state.maxDepthByArea["forest"] ?: 0) + "F　うみ B" +
            (state.maxDepthByArea["ocean"] ?: 0) + "F　かざん B" +
            (state.maxDepthByArea["volcano"] ?: 0) + "F",
            color = DMuted, style = MaterialTheme.typography.labelMedium)
        // Phase 2: local enemy family from WiFi hash. Only the
        // family label is shown; raw SSID is never displayed.
        val enemySource = rememberEnemySource(state, onState)
        Spacer(Modifier.height(4.dp))
        Text("この場所の敵系統: " + enemySource.info.label +
            if (enemySource.info.deterministic)
                "（" + enemySource.info.familySpecies
                    .joinToString("・") + "）" +
                    "　場所の主まで " + enemySource.lordProgress +
                    "/" + EnemySourceRules.LORD_WINS + "勝"
            else "（場所で系統が決まらない状態）",
            color = Color(0xFFFFC107),
            style = MaterialTheme.typography.labelMedium)
        if (!enemySource.permissionGranted) {
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = enemySource.requestPermission,
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF262626),
                    contentColor = Color.White)
            ) {
                Text("WiFiで敵系統を決める（位置情報の許可）")
            }
            Text("SSIDは端末内でハッシュ化するだけで、保存も送信もしない。許可しなくても遊べる。",
                color = DMuted,
                style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.height(14.dp))
        if (panel != TownPanel.NONE) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { panel = TownPanel.NONE },
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF23232E),
                        contentColor = DText)) {
                    Text("← 町に戻る", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Text(when (panel) {
                    TownPanel.PARTY -> "自モンスター"
                    TownPanel.STORAGE -> "預ける"
                    TownPanel.ITEM_SHOP -> "アイテム屋"
                    TownPanel.WEAPON_SHOP -> "武器屋"
                    TownPanel.DEX -> "図鑑"
                    TownPanel.RECORDS -> "記録"
                    TownPanel.HOWTO -> "遊び方"
                    TownPanel.QUESTS -> "狩猟依頼"
                    TownPanel.MAP -> "マップ"
                    TownPanel.TRIAL -> "試練ラン"
                    TownPanel.GROWTH -> "お守り・スキル"
                    TownPanel.NONE -> ""
                }, color = DText,
                    style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(10.dp))
        }
        if (panel == TownPanel.NONE) {
        Row(Modifier.fillMaxWidth()) {
            ShortcutCard("01", "自モンスター", "編成・継ぎ足し・卵", false,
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
            ShortcutCard("05", "記録", "最深・ボス討伐・図鑑", false,
                Modifier.weight(1f)) { panel = TownPanel.RECORDS }
            Spacer(Modifier.width(10.dp))
            ShortcutCard("06", "遊び方", "ルールとヒント", false,
                Modifier.weight(1f)) { panel = TownPanel.HOWTO }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            ShortcutCard("07", "図鑑", "発見・仲間リスト", false,
                Modifier.weight(1f)) { panel = TownPanel.DEX }
            Spacer(Modifier.width(10.dp))
            ShortcutCard("08", "狩猟依頼", "クエストボード", false,
                Modifier.weight(1f)) { panel = TownPanel.QUESTS }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            ShortcutCard("09", "マップ", "陣取り・天気・主とレア", false,
                Modifier.weight(1f)) { panel = TownPanel.MAP }
            Spacer(Modifier.width(10.dp))
            ShortcutCard("10", "試練ラン",
                "EP制・スコア報酬 EP" +
                    Phase5Rules.trialEpMax(state), false,
                Modifier.weight(1f)) { panel = TownPanel.TRIAL }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            ShortcutCard("11", "お守り・スキル",
                "付け替え自由の枠と永続ツリー", false,
                Modifier.weight(1f)) { panel = TownPanel.GROWTH }
            Spacer(Modifier.width(10.dp))
            Spacer(Modifier.weight(1f))
        }
        }
        Spacer(Modifier.height(16.dp))
        when (panel) {
            TownPanel.NONE -> Text(
                "自分のモンスター3体で潜り、敵のパーツを集めて継ぎ足そう。" +
                    "継ぎ足したパーツは二度と外せない。",
                color = DMuted, style = MaterialTheme.typography.bodySmall)
            TownPanel.PARTY -> OwnMonsterPanel(state, store, revision, onState)
            TownPanel.STORAGE -> StoragePanel(state, onState,
                onNameStone)
            TownPanel.ITEM_SHOP -> ItemShopPanel(state, onState)
            TownPanel.WEAPON_SHOP -> WeaponShopPanel(state, onState)
            TownPanel.DEX -> DexPanel(state, store, revision)
            TownPanel.RECORDS -> RecordsPanel(state)
            TownPanel.HOWTO -> HowToPanel()
            TownPanel.QUESTS -> QuestBoardPanel(state, onState)
            TownPanel.MAP -> MapPanel(state, onState)
            TownPanel.TRIAL -> TrialPanel(state, onState)
            TownPanel.GROWTH -> GrowthPanel(state, onState)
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
internal fun PanelHeader(index: String, title: String) {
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
private fun DexPanel(
    state: QuestState, store: MonsterArtworkStore, revision: Int
) {
    Column {
        PanelHeader("07", "モンスター図鑑")
        Text("発見 " +
            SpeciesCatalog.all.count { it.name in state.dexSeen } +
            "/50　仲間 " +
            SpeciesCatalog.all.count { it.name in state.dexOwned } +
            "/50",
            color = DText, style = MaterialTheme.typography.titleSmall)
        Text("レア個体 仲間 " + state.dexRare.size + "種（★）",
            color = Color(0xFFFFC107),
            style = MaterialTheme.typography.bodyMedium)
        val ownedCount =
            SpeciesCatalog.all.count { it.name in state.dexOwned }
        val nextTier = state.dexRewardsClaimed + 1
        if (nextTier <= 5) {
            Text("次のご褒美: " + nextTier * 10 + "種で +" +
                DungeonRules.dexReward(nextTier) + "G（あと" +
                (nextTier * 10 - ownedCount) + "種）",
                color = Color(0xFFFFC107),
                style = MaterialTheme.typography.bodyMedium)
        } else {
            Text("ご褒美は全部受け取り済み！",
                color = Color(0xFFFFC107),
                style = MaterialTheme.typography.bodyMedium)
        }
        Text("全エリアを回ってコンプリートを目指そう",
            color = DMuted, style = MaterialTheme.typography.labelSmall)
        for ((area, label) in listOf(
            "cave" to "どうくつ", "forest" to "もり", "ocean" to "うみ",
            "volcano" to "かざん")) {
            val pool = SpeciesCatalog.pool(area)
            Spacer(Modifier.height(10.dp))
            Text(label + "　" +
                pool.count { it.name in state.dexOwned } + "/" +
                pool.size + " 仲間",
                color = DText, style = MaterialTheme.typography.titleSmall)
            for (def in pool) {
                val owned = def.name in state.dexOwned
                val seen = owned || def.name in state.dexSeen
                Row(
                    Modifier.fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (seen) {
                        val dummy = remember(def.name) {
                            WildMonster(
                                id = "dex-" + def.name,
                                species = def.name,
                                element = def.element,
                                maxHp = 10, attack = 1,
                                bodyType = def.body.name,
                                designSeed = "forge-v1")
                        }
                        MonsterStaticSprite(dummy, Modifier.size(40.dp),
                            store, revision, gray = !owned)
                    } else {
                        Box(Modifier.size(40.dp),
                            contentAlignment = Alignment.Center) {
                            Text("？", color = DMuted,
                                style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(if (seen) def.name +
                                (if (def.name in state.dexRare)
                                    " ★" else "")
                            else "？？？",
                            color = DText,
                            style = MaterialTheme.typography.bodyMedium)
                        Text(
                            when {
                                owned -> def.element + "属性　HP" +
                                    (37 + def.hpMod) + " ATK" +
                                    (6 + def.atkMod) + "　討伐" +
                                    (state.dexKills[def.name] ?: 0) +
                                    "体　スキル:" +
                                    DungeonRules.skillName(def.element,
                                        state.captures.firstOrNull {
                                            it.species == def.name
                                        }?.skillChoice ?: 0)
                                seen -> "発見済み・詳細は仲間にすると見える"
                                else -> "まだ見ていない"
                            },
                            color = DMuted,
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordsPanel(state: QuestState) {
    Column {
        Text("エリア別 最深記録", color = DText,
            style = MaterialTheme.typography.titleSmall)
        for ((area, label) in listOf(
            "cave" to "どうくつ", "forest" to "もり", "ocean" to "うみ",
            "volcano" to "かざん")) {
            Text(label + "　B" + (state.maxDepthByArea[area] ?: 0) + "F",
                color = DText, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(10.dp))
        Text("ボス討伐", color = DText,
            style = MaterialTheme.typography.titleSmall)
        for ((_, def) in SpeciesCatalog.BOSSES) {
            Text(def.name + "　" + (state.dexKills[def.name] ?: 0) + "体",
                color = DText, style = MaterialTheme.typography.bodyMedium)
        }
        Text(SpeciesCatalog.FINAL_BOSS.name + "　" +
            state.finalBossKills + "体",
            color = Color(0xFFFFC107),
            style = MaterialTheme.typography.bodyMedium)
        Text("レア個体 仲間 " + state.dexRare.size + "種",
            color = DText, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(10.dp))
        Text("総討伐数 " + state.dexKills.values.sum() + "体", color = DText,
            style = MaterialTheme.typography.bodyMedium)
        Text("図鑑　発見 " +
            SpeciesCatalog.all.count { it.name in state.dexSeen } +
            "/50　仲間 " +
            SpeciesCatalog.all.count { it.name in state.dexOwned } + "/50",
            color = DText, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(10.dp))
        Text("実績 " + state.achievements.size + "/" +
            DungeonRules.ACHIEVEMENTS.size, color = DText,
            style = MaterialTheme.typography.titleSmall)
        for (a in DungeonRules.ACHIEVEMENTS) {
            val unlocked = a.id in state.achievements
            val prog = minOf(a.progress(state), a.goal)
            Text(
                (if (unlocked) "★ " else "☆ ") + a.name + "　" +
                    a.desc +
                    (if (unlocked) "　+" + a.reward + "G"
                    else "　" + prog + "/" + a.goal),
                color = if (unlocked) Color(0xFFFFC107) else DMuted,
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun HowToPanel() {
    Column {
        val lines = listOf(
            "自分のモンスター最大3体でダンジョンを歩く。左のスティックで全方向に自由移動（斜めもOK、倒し具合で速度が変わる）。敵はフロア上にシンボルで動き回っていて、触れるとバトル。5階ごとにボスが階段を守る",
            "シンボルは視界に入ると追いかけてくる（♛FOEは少し遅い）。背後から触れると先制攻撃（敵は1ラウンド動けない）、背後から襲われると不意打ち（味方が1ラウンド動けない）。敵の向きが変わる前に背後を取ろう",
            "◆はパーツ確定持ち、♛は徘徊する強敵（FOE）。FOEは強いが倒すと接辞付きパーツ確定。避けて通るのも正解",
            "敵の数: フロアに4〜7体。倒しても歩いていると新しい敵が湧く（上限まで）。溶岩の上に立ち続けるとダメージを受け続ける。水場では足が遅くなる",
            "視界: 入った部屋と周囲が見え、探索済みは薄く残る。敵は視界内だけ見える。右上のミニマップに探索済み地形・階段・アイテム・宝物庫が出る",
            "マスをタップすると自動で歩く。敵が見えた／ワナ発見／アイテム／階段／分岐などで自動停止する。スティックを倒すと自動移動は止まる",
            "鍵付き宝物庫: 鍵はフロアに落ちているか◆の敵が落とす。開けると金と接辞付きパーツ",
            "ひび割れた壁は爪・ハンマー等のパーツを継いだ体がいると壊せる（近道。必須経路ではない）",
            "溶岩は炎パーツ、水場は水パーツを継いだ体がいると無効化できる。なくても必須経路は通れる",
            "帰還の羽: ダンジョンのどこでも（バトル中・ボス戦でも）使えて、拾ったものを持って街に戻れる。店とドロップで入手",
            "敗北・あきらめる: この潜行で得た金の半分と、拾ったアイテムの半分を失う。素体・継ぎ足しパーツ・倉庫のパーツ・卵・領地は絶対に失わない",
            "バトルはコマンド選択式RPG。たたかう／パーツの固有スキル／アイテム／にげる（ボスからは逃げられない）",
            "敵を倒すと低確率で、その敵の部位パーツが落ちる",
            "パーツは頭・右腕・左腕・背中・脚・尻尾の6スロットに継ぎ足せる。継ぎ足したら永久固定で、二度と外せない",
            "パーツごとに固有スキルがある。体の構成がそのままコマンド表になる",
            "素体は卵で増やせる。卵は店・ボス・イベントで手に入り、町で孵化させて編成を付け替えられる",
            "ボスは大型の体にランダムなパーツを継ぎ足して現れる。そのスキルを使ってくるが、倒すと着けていたパーツを1つ落とす",
            "通常の敵は種として成立したモンスターで、ランダムパーツの寄せ集めではない",
            "属性相性: 火→草→水→火、雷は水と草、光と闇はお互い弱点。効果ばつぐんで1.5倍",
            "エリアごとに出る種が違う。どうくつ・もり・うみ・かざんを回ってパーツを集めよう",
            "フロアは毎回違う: 宝物、モンスターハウス、迷路、大広間など。金のダイヤは祭壇で、踏むと祝福が受けられる",
            "行商人と迷子のイベントがある。迷子を助けるとお礼や素体の卵がもらえることがある",
            "B2F到達でアイテム屋が開く。素体の卵も買える。帰還のオーブ／帰還の羽でいつでも町に戻れる",
            "属性玉と命名済み魔石はバトルで使う。無銘の魔石はバッグで名前をつけると、その名前から魔法が生まれる",
            "B10Fからは暗闇フロア。たいまつを使うと視界が広がる。B30Fごとにラスボス「深淵の王」が待つ",
            "レア個体は色違いで能力と報酬が高い",
            "素体ごとに個体差がある: 成長タイプ（バランス/ちから/たいりょく/すばやさ）、属性適性、まれに色違い",
            "特定のパーツの組み合わせでシナジースキルが解禁される。バトルコマンドに金色で出る",
            "部位破壊: コマンドで「部位破壊を狙う」をONにして敵のパーツを狙い、壊すとドロップ率が8%から60%に上がる。ボスの着けているパーツを壊すとそれが確定で落ちる",
            "パーツスキルを使うほど熟練度が上がり、威力が伸びる",
            "自モンスター画面で履歴書（孵化・継ぎ足し・ボス撃破）が見られる",
            "6スロット全部埋まった体は殿堂入りできる。次の卵はその素質（成長タイプなど）を継承する",
            "構成コードで自分の体の構成を共有できる。コードを貼ると他人の構成を見られる（閲覧のみ）",
            "敵系統: 接続中のWiFiで、この場所に出やすい敵の系統が決まる。SSIDは端末内でハッシュ化するだけで保存も送信もしない。同じWiFiに1週間い続けるとランダム生成に切り替わる。許可がなくても遊べる",
            "場所の主: 同じ場所で10勝すると、次のシンボル接触で強化された「場所の主」が現れる。倒すと素体の卵と着けているパーツが手に入る",
            "接辞: ドロップしたパーツには「剛力の」「幸運の」などの接辞が付くことがある。継ぎ足すとその効果も永久に付く",
            "パーツ合成: 自モンスター画面で所持パーツ2つを選んで合成すると、新しいパーツになる。レア度が上がることも、接辞を引き継ぐこともある",
            "狩猟依頼: 町のクエストボードの依頼（指定種討伐・ボス討伐・部位破壊）を達成すると、金・卵・パーツがもらえる",
            "卵はダンジョンを歩くことでも孵化が進む。町で即孵化もできる",
            "6スロット全部埋まった体は「進化」して称号と能力ボーナスを得る",
            "マップ: 実地図に自分の領地が色で出る。王冠（場所の主）と星（限定レア）だけが敵マーカーで、タップすると「たたかう」が出る。普通の敵は地図に出ない",
            "陣取り: 同じ場所で10勝すると場所の主が出る。地図の王冠をタップして倒すと、その区画（約500m）が領地になり、接続中のWiFiは拠点として登録される",
            "領地の得: 時間で収入が貯まる（受け取り式）、自分の領地では味方+10%、たまに卵、領地で休むと全回復",
            "防衛戦: 5日ごとに主が戻ってくる。地図かリストで自分でタップした時だけ始まる。負けるか、期限+3日を過ぎて放置すると領地を失う",
            "時間と天気: 夜は闇、雨は水、雷雨は雷みたいに有利な属性が変わり、その属性の敵が出やすく強くなる。夜限定・雨限定などのレアが地図に星で出ることがある（300m以内に近づいてタップ）",
            "プライバシー: 座標と領地は端末内だけに保存。天気取得にだけ粗い座標（約1km単位）を送る。SSIDは保存も送信もしない。地図タイルと天気は通信が要り、オフラインではキャッシュ表示になる",
            "キメラ姿: 自モンスターは白い素体に継ぎ足したパーツがそのまま重なって見える。素体の色は孵化時の属性適性で決まり、色違いはさらに色相がずれる",
            "AP: パーツスキルとシナジーはAPを消費する（はぎとるもAP2）。毎ラウンド+2、弱点を突くと+1。たたかうとアイテムはAP不要",
            "属性反応: 属性の組み合わせで反応が起きる（水→火は消火で攻撃低下、火→水は蒸気で相手が回復、雷→水は感電など）。対象選択で起きる反応が予告表示され、バトル中の「相性表」で全表が見られる",
            "敵の意図: 敵の頭上に次の行動（攻撃／スキル／大技溜めなど）が表示される。ボスの大技は1ラウンド前に予告され、溜めている間に着けているパーツを壊すと大技が止まる・弱まる",
            "弱点連鎖: 弱点を突くと連鎖が伸び、APと次の味方のダメージが増える",
            "はぎとる: そのラウンド無防備になる代わりに、狙った敵のパーツドロップ率が上がる。ドロップ率は敵と部位バッジに%表示される",
            "さくせん: バトル画面でオート方針（がんがん／いのちだいじに／パーツねらい／弱点ねらい）を選ぶと、コマンド入力を任せられる。演出速度（等速／倍速／スキップ）も切り替えられる",
            "色違い素体は属性が1つずれて（火→水→草→雷→光→闇→火）、ドロップパーツに接辞が付きやすくなる",
            "継ぎ足し時の能動／受動: 能動はスキルがコマンドになる。受動はコマンドにならない代わりに常時効果（属性耐性・自動回復など）が付く。どちらも永久固定",
            "試練ラン: 町の「試練ラン」から入るEP制の別モード。戦闘1回=1EP（FOE・主2EP、ボス3EP）、EPが尽きるか倒れたら終了で街に戻り、集めたものは全部持ち帰れる。スコア（最深階×10＋撃破×3＋ボス×15）のティアで金・接辞付きパーツ・卵・お守りがもらえる。通常探索にEP制限はない",
            "ドロップ予告: 敵シンボルに◇%バッジが出て、画面下に近い敵の落とすパーツ候補と確率が出る。戦う相手を選んでから触れよう。ボスは着けているパーツから1つ確定",
            "お守り: 継ぎ足し6スロットとは別に、パーティ全体で1枠だけ付け替え自由の一時効果。町のお守り・スキル画面で装備・購入できる。ボス・主・FOE・依頼・試練でも手に入る",
            "スキルツリー: 攻撃／防御／探索の永続パッシブ。ポイントは殿堂入り・領地・実績・試練ベスト・ボス討伐で増える。振り直しは1000G",
            "探索特性: 翼パーツで敵シンボルをすり抜け（距離15マス分クールダウン、ボスは不可）、脚・尻尾パーツで移動が速く、ランタンの瞳・フクロウの目で視界が広がる。どれも必須ではない",
            "オート結果の最小表示: お守り・スキル画面でONにすると、さくせんオートの演出を飛ばして勝敗・ドロップ・経験値の結果だけが1タップで閉じられる形で出る"
        )
        for (line in lines) {
            Text("・" + line, color = DText,
                style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
        }
    }
}


@Composable
private fun QuestBoardPanel(
    state: QuestState, onState: (QuestState) -> Unit
) {
    val ready = remember(state) { OwnMonsterRules.ensure(state) }
    Column {
        PanelHeader("08", "狩猟依頼")
        Text("依頼を達成したら報酬を受け取ろう。受け取ると新しい依頼が貼られる。",
            color = DMuted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        for (quest in ready.huntQuests) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(quest.title, color = DText,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium)
                    Text("進捗 " + quest.progress + "/" + quest.goal +
                        "　報酬: " + quest.rewardLabel,
                        color = if (quest.complete)
                            Color(0xFFFFC107) else DMuted,
                        style = MaterialTheme.typography.labelSmall)
                }
                Button(
                    onClick = {
                        onState(HuntQuestRules.claim(
                            ready, quest.id, kotlin.random.Random))
                    },
                    enabled = quest.complete,
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DRed,
                        contentColor = Color.White)
                ) { Text("受け取る") }
            }
        }
    }
}

@Composable
private fun OwnMonsterPanel(
    state: QuestState, store: MonsterArtworkStore, revision: Int,
    onState: (QuestState) -> Unit
) {
    val ready = remember(state) { OwnMonsterRules.ensure(state) }
    var selectedId by remember(ready.ownBodies.firstOrNull()?.id) {
        mutableStateOf(ready.ownPartyIds.firstOrNull()
            ?: ready.ownBodies.firstOrNull()?.id ?: "")
    }
    val selected = ready.ownBodies.firstOrNull { it.id == selectedId }
        ?: ready.ownBodies.firstOrNull()
    var renameText by remember(selected?.id, selected?.name) {
        mutableStateOf(selected?.name ?: "")
    }
    var pendingGraft by remember {
        mutableStateOf<Pair<String, String>?>(null)
    }
    var pendingRetire by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importedBuild by remember {
        mutableStateOf<SharedBuild?>(null)
    }
    var importFailed by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    Column {
        PanelHeader("01", "自モンスター")
        Text("編成 " + ready.ownPartyIds.size + "/3　素体の卵 x" +
            ready.eggs + "　所持パーツ " +
            ready.heldParts.values.sum() + "個　殿堂入り " +
            ready.hallOfFameBodies.size + "体",
            color = DText, style = MaterialTheme.typography.bodyMedium)
        Text("パーツを継ぎ足すと永久固定。外すことも付け替えることもできない。",
            color = Color(0xFFFFC107),
            style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { onState(OwnMonsterRules.hatchEgg(ready)) },
            enabled = ready.eggs > 0,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(6.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = DRed, contentColor = Color.White)
        ) { Text("卵を孵化させる（残り" + ready.eggs + "個）") }
        if (ready.eggs > 0) {
            Text("歩行孵化: " + ready.eggStepProgress + "/" +
                Phase2Rules.EGG_HATCH_STEPS + "歩（ダンジョンを歩くと進む）",
                color = DMuted,
                style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.height(12.dp))
        Text("素体一覧", color = DText, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleSmall)
        if (ready.ownBodies.isEmpty()) {
            Text("素体がいない。卵を孵化させよう。殿堂入りの素質を継承する。",
                color = Color(0xFFFFC107),
                style = MaterialTheme.typography.bodySmall)
        }
        for (body in ready.ownBodies) {
            val stats = OwnMonsterRules.stats(body)
            val inParty = body.id in ready.ownPartyIds
            Row(
                Modifier.fillMaxWidth()
                    .background(
                        if (body.id == selected?.id)
                            Color(0xFF1A0508) else Color.Transparent,
                        RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChimeraSprite(body, Modifier.size(64.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(body.name + " Lv" +
                        body.level +
                        if (body.evolved)
                            " ★進化「" + body.evolutionName + "」"
                        else "", color = DText,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium)
                    Text(stats.element + "属性 HP" + stats.maxHp +
                        " 攻撃" + stats.attack + " 素早さ" + stats.speed +
                        "　スロット " + body.slots.size + "/6",
                        color = DMuted,
                        style = MaterialTheme.typography.labelSmall)
                    Text(body.aptitude.growthLabel + "・" +
                        body.aptitude.affinityElement + "適性" +
                        if (body.aptitude.shiny) "・★色違い" else "",
                        color = Color(0xFFFFC107),
                        style = MaterialTheme.typography.labelSmall)
                    Text(BodySlot.entries.joinToString(" ") { slot ->
                        "[" + slot.icon + ":" +
                            (body.partAt(slot)?.name ?: "空き") + "]"
                    }, color = DMuted,
                        style = MaterialTheme.typography.labelSmall)
                    val synergies = SynergyCatalogue.unlocked(body)
                    if (synergies.isNotEmpty()) {
                        Text("シナジー: " +
                            synergies.joinToString("・") { it.name },
                            color = Color(0xFFFFC107),
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
                Column {
                    Button(
                        onClick = { selectedId = body.id },
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF262626),
                            contentColor = Color.White)
                    ) {
                        Text(if (body.id == selected?.id) "選択中"
                            else "選ぶ")
                    }
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = {
                            onState(OwnMonsterRules.toggleParty(
                                ready, body.id))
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
        if (selected != null) {
            Spacer(Modifier.height(12.dp))
            Text(selected.name + "の体", color = DText,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall)
            Box(Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center) {
                ChimeraSprite(selected, Modifier.size(168.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it.take(16) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("名前") })
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        onState(OwnMonsterRules.rename(
                            ready, selected.id, renameText))
                    },
                    enabled = renameText.isNotBlank(),
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF262626),
                        contentColor = Color.White)
                ) { Text("改名") }
            }
            Spacer(Modifier.height(6.dp))
            Text("個体差: " + selected.aptitude.growthLabel +
                "・" + selected.aptitude.affinityElement + "適性" +
                if (selected.aptitude.shiny) "・★色違い" else "",
                color = Color(0xFFFFC107),
                style = MaterialTheme.typography.bodyMedium)
            for (slot in BodySlot.entries) {
                val part = selected.partAt(slot)
                val affix = selected.slotAffixes[slot]
                    ?.let(AffixCatalogue::byId)
                Text("[" + slot.icon + "] " + slot.label + ": " +
                    if (part == null) "空き"
                    else (affix?.prefix ?: "") + part.name +
                        "（" + selected.modeAt(slot).labelJa + "） " +
                        part.rarityLabel + "（" +
                        part.element + "・" + part.skill.name +
                        (affix?.let { "・接辞:" + it.desc } ?: "") +
                        "・熟練Lv" + OwnMonsterRules
                            .proficiencyLevel(OwnMonsterRules
                                .proficiencyUses(selected, part.id)) +
                        "）",
                    color = if (part == null) DMuted else DText,
                    style = MaterialTheme.typography.bodyMedium)
            }
            val selectedSynergies =
                SynergyCatalogue.unlocked(selected)
            if (selectedSynergies.isNotEmpty()) {
                Text("解禁シナジー: " + selectedSynergies
                    .joinToString("・") {
                        it.name + "（" + it.element + "）"
                    }, color = Color(0xFFFFC107),
                    style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
            Text("履歴書", color = DText,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall)
            if (selected.history.isEmpty()) {
                Text("まだ記録がない。", color = DMuted,
                    style = MaterialTheme.typography.bodySmall)
            }
            for (event in selected.history.takeLast(12)) {
                Text(event.date + " " + event.detail,
                    color = DMuted,
                    style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(8.dp))
            if (OwnMonsterRules.isComplete(selected)) {
                val canRetire = ready.ownBodies.size > 1 ||
                    ready.eggs > 0
                Button(
                    onClick = { pendingRetire = true },
                    enabled = canRetire,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF8A6D00),
                        contentColor = Color.White)
                ) {
                    Text(if (canRetire)
                        "殿堂入りさせる（次の卵が素質を継承）"
                    else "殿堂入りには卵か別の素体が必要")
                }
                Spacer(Modifier.height(8.dp))
            }
            Text("構成コード（共有用）", color = DText,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall)
            val shareCode = BuildShare.encode(selected)
            Text(shareCode, color = DMuted,
                style = MaterialTheme.typography.labelSmall)
            Button(
                onClick = {
                    clipboard.setText(AnnotatedString(shareCode))
                },
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF262626),
                    contentColor = Color.White)
            ) { Text("コードをコピー") }
        }
        Spacer(Modifier.height(12.dp))
        Text("所持パーツ", color = DText, fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleSmall)
        Text("合成素材を2つ選ぶとパーツ合成ができる（素材は消費される）。",
            color = DMuted, style = MaterialTheme.typography.labelSmall)
        var synthSelection by remember {
            mutableStateOf<Set<String>>(emptySet())
        }
        var synthMessage by remember { mutableStateOf("") }
        if (ready.heldPartInstances.isEmpty()) {
            Text("まだない。バトルで敵を倒すと低確率で落ちる。ボスは着けているパーツを1つ落とす。",
                color = DMuted,
                style = MaterialTheme.typography.bodySmall)
        }
        for (instance in ready.heldPartInstances) {
            val part = instance.part ?: continue
            val chosen = instance.id in synthSelection
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("[" + part.slot.icon + "] " +
                        instance.displayName + " " + part.rarityLabel,
                        color = if (instance.affix != null)
                            Color(0xFFFFC107) else DText,
                        style = MaterialTheme.typography.bodyMedium)
                    Text(part.slot.label + "・" + part.element +
                        "属性・スキル「" + part.skill.name + "」" +
                        (instance.affix?.let {
                            "・接辞:" + it.desc
                        } ?: "") + "・" +
                        instance.source.ifBlank {
                            part.donorSpecies + "から"
                        },
                        color = DMuted,
                        style = MaterialTheme.typography.labelSmall)
                }
                Button(
                    onClick = {
                        synthSelection = if (chosen)
                            synthSelection - instance.id
                        else if (synthSelection.size < 2)
                            synthSelection + instance.id
                        else synthSelection
                    },
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (chosen)
                            Color(0xFF8A6D00) else Color(0xFF262626),
                        contentColor = Color.White)
                ) { Text(if (chosen) "素材✓" else "素材") }
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = {
                        if (selected != null)
                            pendingGraft = selected.id to instance.id
                    },
                    enabled = selected != null &&
                        selected.partAt(part.slot) == null,
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DRed,
                        contentColor = Color.White)
                ) {
                    Text(if (selected?.partAt(part.slot) == null)
                        "継ぎ足す" else "固定済み")
                }
            }
        }
        if (synthSelection.size == 2) {
            val ids = synthSelection.toList()
            Button(
                onClick = {
                    val (next, created) = Phase2Rules.synthesize(
                        ready, ids[0], ids[1], kotlin.random.Random)
                    synthMessage = if (created != null)
                        "合成成功！ 「" + created.displayName +
                            "」ができた" else "合成できなかった"
                    synthSelection = emptySet()
                    onState(next)
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF8A6D00),
                    contentColor = Color.White)
            ) { Text("選んだ2つを合成する") }
        }
        if (synthMessage.isNotBlank()) {
            Text(synthMessage, color = Color(0xFFFFC107),
                style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(12.dp))
        Text("殿堂入り", color = DText,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleSmall)
        if (ready.hallOfFameBodies.isEmpty()) {
            Text("まだいない。6スロット全部埋まった体を殿堂入りさせると、次の卵がその素質を継承する。",
                color = DMuted,
                style = MaterialTheme.typography.bodySmall)
        }
        for (body in ready.hallOfFameBodies) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChimeraSprite(body, Modifier.size(72.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("★ " + body.name +
                        " Lv" + body.level + " " +
                        body.aptitude.growthLabel + "・" +
                        body.aptitude.affinityElement + "適性" +
                        if (body.aptitude.shiny) "・色違い" else "",
                        color = Color(0xFFFFC107),
                        style = MaterialTheme.typography.bodyMedium)
                    Text(BodySlot.entries.joinToString(" ") { slot ->
                        "[" + slot.icon + ":" +
                            (body.partAt(slot)?.name ?: "空き") + "]"
                    }, color = DMuted,
                        style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("構成コードを見る", color = DText,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = importText,
                onValueChange = { importText = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("MQB1.コード") })
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    importedBuild = BuildShare.decode(importText)
                    importFailed = importedBuild == null
                },
                enabled = importText.isNotBlank(),
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF262626),
                    contentColor = Color.White)
            ) { Text("見る") }
        }
        if (importFailed) {
            Text("コードが正しくない。", color = DRed,
                style = MaterialTheme.typography.bodySmall)
        }
        importedBuild?.let { build ->
            Box(Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center) {
                ChimeraSprite(build, Modifier.size(144.dp))
            }
            Text(build.name + " " +
                build.aptitude.growthLabel + "・" +
                build.aptitude.affinityElement + "適性" +
                if (build.aptitude.shiny) "・★色違い" else "",
                color = DText, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium)
            for (slot in BodySlot.entries) {
                val part = build.slots[slot]?.let {
                    PartCatalogue.byId(it)
                }
                Text("[" + slot.icon + "] " + slot.label + ": " +
                    (part?.let {
                        it.name + "（" + it.element + "・" +
                            it.skill.name + "）"
                    } ?: "空き"),
                    color = DMuted,
                    style = MaterialTheme.typography.bodySmall)
            }
            if (build.synergies.isNotEmpty()) {
                Text("シナジー: " + build.synergies
                    .joinToString("・") { it.name },
                    color = Color(0xFFFFC107),
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    pendingGraft?.let { (bodyId, instanceId) ->
        val body = ready.ownBodies.firstOrNull { it.id == bodyId }
        val instance = ready.heldPartInstances
            .firstOrNull { it.id == instanceId }
        val part = instance?.part
        if (body != null && part != null && instance != null) {
            AlertDialog(
                onDismissRequest = { pendingGraft = null },
                title = { Text("永久に継ぎ足しますか？") },
                text = {
                    Text(body.name + "の" + part.slot.label + "に「" +
                        instance.displayName + "」を継ぎ足します。" +
                        "能動ならスキル「" + part.skill.name +
                        "」がコマンドに、受動なら常時効果「" +
                        Phase4BattleRules.passiveEffectFor(part)
                            .descriptionJa + "」になります" +
                        (instance.affix?.let {
                            "。接辞効果（" + it.desc + "）も付きます"
                        } ?: "") +
                        "。二度と外したり付け替えたり、" +
                        "能動と受動を変えたりできません。")
                },
                confirmButton = {
                    Row {
                        Button(onClick = {
                            onState(OwnMonsterRules.graftInstance(
                                ready, bodyId, instanceId,
                                mode = GraftMode.ACTIVE))
                            pendingGraft = null
                        }) { Text("能動で継ぎ足す") }
                        Spacer(Modifier.width(6.dp))
                        Button(onClick = {
                            onState(OwnMonsterRules.graftInstance(
                                ready, bodyId, instanceId,
                                mode = GraftMode.PASSIVE))
                            pendingGraft = null
                        }) { Text("受動で継ぎ足す") }
                    }
                },
                dismissButton = {
                    Button(onClick = { pendingGraft = null }) {
                        Text("やめる")
                    }
                }
            )
        }
    }
    if (pendingRetire && selected != null) {
        AlertDialog(
            onDismissRequest = { pendingRetire = false },
            title = { Text("殿堂入りさせますか？") },
            text = {
                Text(selected.name + "は殿堂入りして編成から外れます。" +
                    "次に孵化する卵は、成長タイプ「" +
                    selected.aptitude.growthLabel +
                    "」を確実に、属性適性と色違いも確率で継承します。")
            },
            confirmButton = {
                Button(onClick = {
                    onState(OwnMonsterRules.retireToHallOfFame(
                        ready, selected.id))
                    pendingRetire = false
                }) { Text("殿堂入り") }
            },
            dismissButton = {
                Button(onClick = { pendingRetire = false }) {
                    Text("やめる")
                }
            }
        )
    }
}

@Composable
private fun StoragePanel(
    state: QuestState, onState: (QuestState) -> Unit,
    onNameStone: () -> Unit = {}
) {
    Column {
        PanelHeader("02", "あずかりボックス")
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                DotText("BAG " + state.bagItems.size + "/" +
                    DungeonRules.BAG_CAP, dot = 1.8.dp)
                Spacer(Modifier.height(6.dp))
                for ((kind, list) in state.bagItems.groupBy { it }) {
                    val isStone = kind == DungeonRules.STONE_KIND
                    Text(
                        DungeonRules.bagLabel(state, kind) +
                            " x" + list.size +
                            (if (isStone) "（タップで命名）" else " >>"),
                        color = DText,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth()
                            .clickable {
                                if (isStone) onNameStone()
                                else onState(DungeonRules
                                    .moveToStorage(state, kind))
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
                        "<< " + DungeonRules.bagLabel(state, kind) +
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
        Text("タップで移動します。無銘の魔石はバッグ側でタップすると命名できます。",
            color = DMuted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun ItemShopPanel(state: QuestState, onState: (QuestState) -> Unit) {
    Column {
        PanelHeader("03", "アイテム屋")
        // The nameless stone is an occasional arrival: whether
        // it is stocked shifts with the player's progress.
        val stoneStocked = (state.maxDepth + state.dexOwned.size +
            state.finalBossKills) % 3 == 0
        for (kind in listOf("APPLE", "POTION", "WARP", DungeonRules.RETURN_KIND, "POWER", "TORCH", DungeonRules.EGG_KIND) +
            DungeonRules.ORB_KINDS +
            (if (stoneStocked) listOf(DungeonRules.STONE_KIND)
            else emptyList())) {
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
                        (kind == DungeonRules.EGG_KIND ||
                            state.bagItems.size < DungeonRules.BAG_CAP),
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF262626),
                        contentColor = Color.White)
                ) { Text("買う") }
            }
            Box(Modifier.fillMaxWidth().height(1.dp)
                .background(Color(0xFF1E1E1E)))
        }
        Text("買ったものはバッグに入ります。素体の卵は卵の所持数に加わります。" +
            "無銘の魔石（500G）はたまに入荷します。",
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
    onState: (QuestState) -> Unit,
    onNameStone: () -> Unit = {},
    /** Naming dialog / screen transition: freeze the world. */
    paused: Boolean = false
) {
    val run = state.dungeonRun
    var bagOpen by remember { mutableStateOf(false) }
    // Phase 6 free movement: analog joystick (left) plus tap
    // auto-move as the secondary control. The frame loop ticks
    // Phase6Rules; it pauses in battle, dialogs and transitions.
    var autoPath by remember {
        mutableStateOf<List<Pair<Int, Int>>>(emptyList())
    }
    var joyX by remember { mutableFloatStateOf(0f) }
    var joyY by remember { mutableFloatStateOf(0f) }
    var merchantDismissed by remember(run.depth) {
        mutableStateOf(false)
    }
    var shownResultSeq by remember {
        mutableStateOf(run.battleResultSeq)
    }
    // Follower trail: recent player positions, newest first.
    val trail = remember { mutableListOf<Pair<Float, Float>>() }
    var trailDepth by remember { mutableIntStateOf(-1) }
    val latestState by rememberUpdatedState(state)
    val pausedNow by rememberUpdatedState(paused || bagOpen)
    LaunchedEffect(Unit) {
        var lastMs = withFrameMillis { it }
        var accum = 0f
        while (true) {
            val frameMs = withFrameMillis { it }
            val dt = ((frameMs - lastMs) / 1000f)
                .coerceIn(0f, 0.1f)
            lastMs = frameMs
            val cur = latestState
            val r = cur.dungeonRun
            if (!r.active || r.battle != null || pausedNow) {
                accum = 0f; continue
            }
            val ev = r.event
            val merchantOpen = ev != null &&
                ev.kind == "MERCHANT" && !ev.done &&
                r.px == ev.x && r.py == ev.y && !merchantDismissed
            val resultOpen = cur.autoResultMinimal &&
                cur.battleTactics.isNotEmpty() &&
                r.battleResultSeq != shownResultSeq &&
                r.lastBattleResult.isNotBlank()
            if (merchantOpen || resultOpen) {
                accum = 0f; continue
            }
            var ix = joyX; var iy = joyY
            var auto = false
            if (ix == 0f && iy == 0f && autoPath.isNotEmpty()) {
                auto = true
                while (autoPath.isNotEmpty()) {
                    val t = autoPath.first()
                    val d = hypot(
                        t.first - Phase6Rules.playerX(r),
                        t.second - Phase6Rules.playerY(r))
                    if (d < 0.12f) autoPath = autoPath.drop(1)
                    else break
                }
                if (autoPath.isNotEmpty()) {
                    val t = autoPath.first()
                    val v = Phase6Rules.autoInput(r, t.first, t.second)
                    ix = v.x; iy = v.y
                }
            }
            // Idle with no symbol near: tick at 10 Hz (wander
            // still moves) instead of every frame.
            val nearSymbol = r.symbols.any {
                hypot(Phase6Rules.symbolX(it) -
                        Phase6Rules.playerX(r),
                    Phase6Rules.symbolY(it) -
                        Phase6Rules.playerY(r)) < 8f
            }
            accum += dt
            if (ix == 0f && iy == 0f && !nearSymbol &&
                accum < 0.1f) continue
            val stepDt = accum; accum = 0f
            val beforeRun = r
            val next = Phase6Rules.tick(cur, ix, iy, stepDt,
                autoMove = auto)
            val nr = next.dungeonRun
            if (trailDepth != nr.depth) {
                trail.clear(); trailDepth = nr.depth
            }
            trail.add(0, Phase6Rules.playerX(nr) to
                Phase6Rules.playerY(nr))
            while (trail.size > 90)
                trail.removeAt(trail.lastIndex)
            onState(next)
            if (auto) {
                when {
                    !nr.active || nr.battle != null ||
                        nr.depth != beforeRun.depth ->
                        autoPath = emptyList()
                    nr.px != beforeRun.px || nr.py != beforeRun.py -> {
                        val stop = Phase4DungeonRules
                            .autoStopReason(beforeRun, nr)
                        if (stop != null) autoPath = emptyList()
                        else while (autoPath.isNotEmpty() &&
                            autoPath.first() == (nr.px to nr.py))
                            autoPath = autoPath.drop(1)
                    }
                }
            }
        }
    }
    // The merchant dialog opens while the leader stands on the
    // merchant's tile; leaving the tile re-arms it for next time.
    LaunchedEffect(run.px, run.py, run.event?.done) {
        val e = run.event
        if (e == null || run.px != e.x || run.py != e.y)
            merchantDismissed = false
    }
    // One-shot particle effects: the model leaves triggers in
    // run.fx; each new list (by identity) is captured once and
    // played over the field, then pruned when its frames end.
    var activeFx by remember { mutableStateOf<List<ActiveFx>>(emptyList()) }
    var lastFx by remember { mutableStateOf<List<FxEvent>>(emptyList()) }
    if (run.fx !== lastFx) {
        lastFx = run.fx
        if (run.fx.isNotEmpty() && state.battleSpeed != 2) {
            val now = System.currentTimeMillis()
            activeFx = activeFx + run.fx.map {
                ActiveFx(it.kind, it.x, it.y, now)
            }
        }
    }
    var fxNow by remember { mutableStateOf(0L) }
    LaunchedEffect(activeFx.isNotEmpty()) {
        while (activeFx.isNotEmpty()) {
            fxNow = System.currentTimeMillis()
            activeFx = activeFx.filter {
                fxNow - it.startMs <
                    fxDurationMs(it.kind, state.battleSpeed)
            }
            if (activeFx.isEmpty()) break
            delay(30)
        }
    }
    // One-shot combat motions: the same mailbox pattern as the
    // particle effects. Each new list (by identity) is captured
    // once and played over the actors, then pruned when its
    // frames end. Playback is purely visual — the turn has
    // already resolved and the player may act again at once.
    var activeMotions by remember {
        mutableStateOf<List<ActiveMotion>>(emptyList())
    }
    var lastMotions by remember {
        mutableStateOf<List<MotionEvent>>(emptyList())
    }
    if (run.motions !== lastMotions) {
        lastMotions = run.motions
        if (run.motions.isNotEmpty() && state.battleSpeed != 2) {
            val now = System.currentTimeMillis()
            activeMotions = activeMotions + run.motions.map {
                ActiveMotion(it.motion, it.x, it.y, it.species, now)
            }
        }
    }
    var motionNow by remember { mutableStateOf(0L) }
    LaunchedEffect(activeMotions.isNotEmpty()) {
        while (activeMotions.isNotEmpty()) {
            motionNow = System.currentTimeMillis()
            activeMotions = activeMotions.filter {
                motionNow - it.startMs <
                    motionDurationMs(it, state.battleSpeed)
            }
            if (activeMotions.isEmpty()) break
            delay(50)
        }
    }
    // The motion playing on one tile, if any (the latest event
    // wins); species without that dotomata motion are ignored so
    // their idle view shows instead.
    fun motionAt(x: Int, y: Int): ActiveMotion? =
        activeMotions.lastOrNull { it.x == x && it.y == y &&
            (y == 10 ||
                (EnemyArt.frameCount(it.species, it.motion) > 0 ||
                DotomataArt.frameCount(it.species, it.motion) > 0)) }
    fun motionFrame(m: ActiveMotion): Int {
        val n = maxOf(EnemyArt.frameCount(m.species, m.motion),
            DotomataArt.frameCount(m.species, m.motion))
        if (n <= 0) return 0
        return ((motionNow - m.startMs) /
            motionFrameMs(state.battleSpeed))
            .toInt().coerceIn(0, n - 1)
    }
    val fxBitmaps = remember {
        ParticleFx.SPRITES.keys.associateWith { kind ->
            (0 until ParticleFx.frameCount(kind)).mapNotNull { fr ->
                ParticleFx.pixels(kind, fr)?.let { px ->
                    android.graphics.Bitmap.createBitmap(
                        px, ParticleFx.SIZE, ParticleFx.SIZE,
                        android.graphics.Bitmap.Config.ARGB_8888
                    ).asImageBitmap()
                }
            }
        }
    }
    val ownParty = OwnMonsterRules.party(state)
    val leaderBody = ownParty.firstOrNull()
    val playerWild = remember(leaderBody) {
        leaderBody?.let { OwnMonsterRules.wildFor(it) }
            ?: WildMonster(state.companion.id, state.companion.name,
                state.companion.element, 100, 10,
                designSeed = "forge-v1")
    }
    val pulse = rememberInfiniteTransition(label = "stairs")
        .animateFloat(0.35f, 1f,
            infiniteRepeatable(tween(700), RepeatMode.Reverse),
            label = "pulse").value
    // Floors at B10F+ are dark: the radial distance darkening
    // tightens to the light radius, widened while a torch burns.
    val dark = DungeonLight.isDark(run.depth)
    val lightRadius = DungeonLight.radius(run.torchTurns)
    // Phase 5 drop badges, cached per symbol set / loadout so
    // the pulse animation does not recompute drop bonuses.
    val dropBadges = remember(run.symbols, state.equippedCharm,
        state.skillTreeNodes, state.ownedCharms) {
        run.symbols.associate {
            it.id to Phase5Rules.dropBadge(state, it)
        }
    }

    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            DotText("B" + run.depth + "F", dot = 3.4.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                val leaderMax = leaderBody?.let {
                    OwnMonsterRules.stats(it).maxHp
                } ?: DungeonRules.MAX_HP
                SegmentedBar(
                    run.hp / leaderMax.toFloat(),
                    modifier = Modifier.fillMaxWidth(),
                    fill = if (run.hp <= leaderMax / 4) DRed
                        else Color(0xFFF5F5F5),
                    height = 9.dp)
                Spacer(Modifier.height(4.dp))
                Text(ownParty.joinToString("　") { body ->
                    body.name + " HP" +
                        (run.partyHp[body.id]
                            ?: OwnMonsterRules.stats(body).maxHp) +
                        "/" + OwnMonsterRules.stats(body).maxHp
                }, color = DMuted,
                    style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.width(14.dp))
            Column(horizontalAlignment = Alignment.End) {
                if (run.trialActive) {
                    DotText("EP " + run.trialEp + "/" +
                        run.trialEpMax, dot = 2.2.dp,
                        color = Color(0xFFB388FF))
                    Spacer(Modifier.height(4.dp))
                }
                DotText("G " + state.tapRun.gold, dot = 1.9.dp)
                Spacer(Modifier.height(4.dp))
                DotText("BAG " + state.bagItems.size + "/" +
                    DungeonRules.BAG_CAP, dot = 1.9.dp, color = DMuted)
                if (run.torchTurns > 0) {
                    Spacer(Modifier.height(4.dp))
                    DotText("TORCH " + run.torchTurns, dot = 1.9.dp,
                        color = Color(0xFFFFB300))
                } else if (dark) {
                    Spacer(Modifier.height(4.dp))
                    DotText("DARK", dot = 1.9.dp, color = DMuted)
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        BoxWithConstraints(
            Modifier.fillMaxWidth().height(400.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF040404))
                .border(1.dp, DLine, RoundedCornerShape(6.dp))
        ) {
            val density = LocalDensity.current
            val vw = 8; val vh = 10
            val tilePx = with(density) {
                minOf(maxWidth / vw.toFloat(),
                    maxHeight / vh.toFloat()).toPx()
            }
            val tileDp = minOf(maxWidth / vw, maxHeight / vh)
            // Phase 6 smooth camera following the continuous
            // player position; sx/sy give a tile's top-left,
            // sfx/sfy a continuous position's centre.
            val playerFx = Phase6Rules.playerX(run)
            val playerFy = Phase6Rules.playerY(run)
            val camFx = (playerFx - vw / 2)
                .coerceIn(0f, (DungeonRules.MAP_W - vw).toFloat())
            val camFy = (playerFy - vh / 2)
                .coerceIn(0f, (DungeonRules.MAP_H - vh).toFloat())
            val camX = floor(camFx).toInt()
            val camY = floor(camFy).toInt()
            fun sx(cx: Int) = (cx - camFx) * tilePx
            fun sy(cy: Int) = (cy - camFy) * tilePx
            fun sfx(fx: Float) = (fx - camFx + 0.5f) * tilePx
            fun sfy(fy: Float) = (fy - camFy + 0.5f) * tilePx
            val visibleCells = remember(run.grid, run.px, run.py,
                run.torchTurns, run.depth) {
                Phase4DungeonRules.visibleCells(run)
            }
            fun cellVisible(x: Int, y: Int): Boolean =
                Phase4DungeonRules.code(x, y) in visibleCells
            val itemBitmaps = remember {
                (DungeonRules.ITEM_KINDS +
                    DungeonRules.ORB_KINDS +
                    DungeonRules.STONE_KIND +
                    DungeonRules.VAULT_KEY_KIND).mapNotNull { kind ->
                    ItemArt.pixels(kind)?.let { px ->
                        kind to android.graphics.Bitmap.createBitmap(
                            px, 64, 64,
                            android.graphics.Bitmap.Config.ARGB_8888
                        ).asImageBitmap()
                    }
                }.toMap()
            }
            // Palette-shaded icon variants for dark floors.
            fun shadedItemBitmaps(level: Int) =
                (DungeonRules.ITEM_KINDS +
                    DungeonRules.ORB_KINDS +
                    DungeonRules.STONE_KIND +
                    DungeonRules.VAULT_KEY_KIND).mapNotNull { kind ->
                    ItemArt.pixels(kind)?.let { px ->
                        kind to android.graphics.Bitmap.createBitmap(
                            DungeonLight.shadePixels(px, level), 64, 64,
                            android.graphics.Bitmap.Config.ARGB_8888
                        ).asImageBitmap()
                    }
                }.toMap()
            val itemBitmapsL1 = remember(dark) {
                if (dark) shadedItemBitmaps(1) else emptyMap()
            }
            val itemBitmapsL2 = remember(dark) {
                if (dark) shadedItemBitmaps(2) else emptyMap()
            }
            // HD tile map: pre-rendered once per floor (continuous
            // textures + wall silhouette + props), cropped per
            // frame. Dark floors no longer re-shade the map; the
            // radial lighting overlay below handles it.
            val hdContext = LocalContext.current
            val terrainCodes = remember(run.terrain) {
                run.terrain.map {
                    Phase4DungeonRules.code(it.x, it.y)
                }.toSet()
            }
            val mapBitmapRaw = remember(run.grid, run.depth, run.area,
                terrainCodes) {
                HdDungeonRenderer.renderMap(hdContext, run.grid,
                    run.area, run.depth, terrainCodes)
            }
            DisposableEffect(mapBitmapRaw) {
                onDispose { mapBitmapRaw.recycle() }
            }
            val mapBitmap = remember(mapBitmapRaw) {
                mapBitmapRaw.asImageBitmap()
            }
            // Generated overlay art for dynamic cells, decoded
            // once through the renderer's cache.
            val vaultBitmap = remember {
                HdDungeonRenderer.tileBitmap(hdContext,
                    HdDungeonRenderer.vaultRes).asImageBitmap()
            }
            val chestBitmap = remember {
                HdDungeonRenderer.tileBitmap(hdContext,
                    HdDungeonRenderer.chestRes).asImageBitmap()
            }
            val trapBitmap = remember {
                HdDungeonRenderer.tileBitmap(hdContext,
                    HdDungeonRenderer.trapRes).asImageBitmap()
            }
            val breakableBitmap = remember {
                HdDungeonRenderer.tileBitmap(hdContext,
                    HdDungeonRenderer.breakableRes).asImageBitmap()
            }
            val altarBitmap = remember(run.area) {
                HdDungeonRenderer.tileBitmap(hdContext,
                    HdDungeonRenderer.areaRes(run.area, "light"))
                    .asImageBitmap()
            }
            Canvas(Modifier.fillMaxSize()) {
                val cell = HdDungeonRenderer.CELL
                val srcX = (camFx * cell).toInt()
                val srcY = (camFy * cell).toInt()
                val srcW = minOf((vw + 1) * cell,
                    DungeonRules.MAP_W * cell - srcX)
                val srcH = minOf((vh + 1) * cell,
                    DungeonRules.MAP_H * cell - srcY)
                drawImage(
                    image = mapBitmap,
                    srcOffset = IntOffset(srcX, srcY),
                    srcSize = IntSize(srcW, srcH),
                    dstOffset = IntOffset(
                        (-(camFx * cell - srcX) / cell * tilePx)
                            .roundToInt(),
                        (-(camFy * cell - srcY) / cell * tilePx)
                            .roundToInt()),
                    dstSize = IntSize(
                        (srcW.toFloat() / cell * tilePx).roundToInt(),
                        (srcH.toFloat() / cell * tilePx).roundToInt()),
                    filterQuality = FilterQuality.Low)
                // Generated overlay art on one cell, bottom-anchored.
                fun drawCellImage(
                    bmp: androidx.compose.ui.graphics.ImageBitmap,
                    cx: Int, cy: Int, frac: Float, alpha: Float = 1f
                ) {
                    val s = tilePx * frac
                    drawImage(
                        image = bmp,
                        dstOffset = IntOffset(
                            (sx(cx) + (tilePx - s) / 2).roundToInt(),
                            (sy(cy) + tilePx - s).roundToInt()),
                        dstSize = IntSize(s.roundToInt(), s.roundToInt()),
                        alpha = alpha,
                        filterQuality = FilterQuality.Low)
                }
                for (gy in camY - 1..camY + vh) {
                    if (gy !in run.grid.indices) continue
                    val row = run.grid[gy]
                    for (gx in camX - 1..camX + vw) {
                        if (gx !in row.indices) continue
                        if (row[gx] != '>') continue
                        if (!cellVisible(gx, gy)) continue
                        val x0 = sx(gx); val y0 = sy(gy)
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
                for (f in run.fields) {
                    if (f.x !in camX - 1..camX + vw ||
                        f.y !in camY - 1..camY + vh) continue
                    if (!cellVisible(f.x, f.y)) continue
                    val x0 = sx(f.x); val y0 = sy(f.y)
                    val baseCol = when (f.kind) {
                        "POISON" -> Color(0x997C4DFF)
                        "FIRE" -> Color(0x99FF6D00)
                        "GAS" -> Color(0x999CB86B)
                        "THORN" -> Color(0x99E0407A)
                        "DARK" -> Color(0xAA3A2060)
                        "SPRING" -> Color(0x9966FFC2)
                        else -> Color(0x9940C4FF)
                    }
                    // Dark floors shade the field colour by its
                    // light level (hue kept, just darker).
                    val col = if (dark) Color(DungeonLight.shade(
                        baseCol.toArgb(), DungeonLight.level(
                            f.x - run.px, f.y - run.py, lightRadius)))
                        else baseCol
                    drawRoundRect(col,
                        topLeft = Offset(x0 + 3f, y0 + 3f),
                        size = Size(tilePx - 6f, tilePx - 6f),
                        cornerRadius = CornerRadius(tilePx * 0.18f))
                }
                // Altar: the area's generated light prop marks it.
                for (t in run.traps) {
                    if (t.kind != "ALTAR") continue
                    if (t.x !in camX - 1..camX + vw ||
                        t.y !in camY - 1..camY + vh) continue
                    if (!cellVisible(t.x, t.y)) continue
                    drawCellImage(altarBitmap, t.x, t.y, 0.9f)
                }
                for (item in run.items) {
                    if (item.x !in camX - 1..camX + vw ||
                        item.y !in camY - 1..camY + vh) continue
                    if (!cellVisible(item.x, item.y)) continue
                    val x0 = sx(item.x); val y0 = sy(item.y)
                    val ilv = if (dark) DungeonLight.level(
                        item.x - run.px, item.y - run.py, lightRadius)
                        else 0
                    drawCircle(
                        if (ilv == 0) Color(0x22FFFFFF)
                        else Color(DungeonLight.shade(0x22FFFFFF, ilv)),
                        radius = tilePx * 0.48f,
                        center = Offset(
                            x0 + tilePx / 2, y0 + tilePx / 2))
                    val bmp = when (ilv) {
                        1 -> itemBitmapsL1[item.kind]
                        2 -> itemBitmapsL2[item.kind]
                        else -> itemBitmaps[item.kind]
                    }
                    if (bmp != null) {
                        val s = tilePx * 0.66f
                        drawImage(
                            image = bmp,
                            dstOffset = IntOffset(
                                (x0 + (tilePx - s) / 2).roundToInt(),
                                (y0 + (tilePx - s) / 2).roundToInt()),
                            dstSize = IntSize(s.toInt(), s.toInt()),
                            filterQuality = FilterQuality.None)
                    } else if (item.kind == "GOLD") {
                        drawCircle(
                            if (ilv == 0) Color(0xFFFFC107)
                            else Color(DungeonLight.shade(
                                0xFFFFC107.toInt(), ilv)),
                            radius = tilePx * 0.22f,
                            center = Offset(
                                x0 + tilePx / 2, y0 + tilePx / 2))
                    } else {
                        drawCircle(
                            if (ilv == 0) Color(0xFFF5F5F5)
                            else Color(DungeonLight.shade(
                                0xFFF5F5F5.toInt(), ilv)),
                            radius = tilePx * 0.2f,
                            center = Offset(
                                x0 + tilePx / 2, y0 + tilePx / 2),
                            style = Stroke(width = 3f))
                    }
                }
                // Terrain (lava / water) is baked into the HD map
                // bitmap as continuous texture; nothing to draw here.
                // Phase 4b locked vault: generated vault door art,
                // opened vault shows the chest, dimmed.
                run.vault?.let { v ->
                    if (v.x in camX - 1..camX + vw &&
                        v.y in camY - 1..camY + vh &&
                        (cellVisible(v.x, v.y) ||
                            Phase4DungeonRules.code(v.x, v.y)
                                in run.explored)) {
                        if (v.opened) {
                            drawCellImage(chestBitmap, v.x, v.y, 1.15f,
                                alpha = 0.55f)
                        } else {
                            drawCellImage(vaultBitmap, v.x, v.y, 1.35f)
                        }
                    }
                }
                // Phase 4b breakable (cracked) walls: generated art.
                for (c in run.breakables) {
                    val bx = Phase4DungeonRules.codeX(c)
                    val by = Phase4DungeonRules.codeY(c)
                    if (bx !in camX - 1..camX + vw ||
                        by !in camY - 1..camY + vh) continue
                    if (!cellVisible(bx, by) && c !in run.explored)
                        continue
                    drawCellImage(breakableBitmap, bx, by, 1.25f)
                }
                // Discovered traps: generated spike-trap art.
                for (c in run.discoveredTraps) {
                    val tx2 = Phase4DungeonRules.codeX(c)
                    val ty2 = Phase4DungeonRules.codeY(c)
                    if (tx2 !in camX - 1..camX + vw ||
                        ty2 !in camY - 1..camY + vh) continue
                    if (!cellVisible(tx2, ty2)) continue
                    drawCellImage(trapBitmap, tx2, ty2, 1.15f)
                }
                // Phase 4b visibility: unexplored is black,
                // explored-but-not-visible is dimmed memory.
                for (gy in camY - 1..camY + vh) {
                    if (gy !in run.grid.indices) continue
                    for (gx in camX - 1..camX + vw) {
                        if (gx !in 0 until DungeonRules.MAP_W)
                            continue
                        val c = Phase4DungeonRules.code(gx, gy)
                        if (c in visibleCells) continue
                        drawRect(
                            if (c in run.explored)
                                Color(0x8C000000)
                            else Color(0xF7000000),
                            topLeft = Offset(sx(gx), sy(gy)),
                            size = Size(tilePx, tilePx))
                    }
                }
            }
            // Phase 4b symbol encounters: visible enemies only.
            for (sym in run.symbols) {
                if (sym.x !in camX - 1..camX + vw ||
                    sym.y !in camY - 1..camY + vh) continue
                if (!cellVisible(sym.x, sym.y)) continue
                val escale = when {
                    DungeonRules.isFinalBoss(sym.foe) -> 2.2f
                    sym.kind == "FOE" -> 1.9f
                    sym.kind == "BOSS" -> 1.75f
                    else -> 1.3f
                }
                val symFx = Phase6Rules.symbolX(sym)
                val symFy = Phase6Rules.symbolY(sym)
                MonsterStaticSprite(sym.foe,
                    Modifier.size(tileDp * escale).offset {
                        IntOffset(
                            (sfx(symFx) - tilePx * escale / 2)
                                .roundToInt(),
                            (sfy(symFy) - tilePx * escale / 2)
                                .roundToInt())
                    }, store, revision,
                    direction = dirOf(sym.faceX, sym.faceY),
                    shadeLevel = if (dark) DungeonLight.level(
                        sym.x - run.px, sym.y - run.py,
                        lightRadius) else 0,
                    animated = true)
                // Markers: FOE/boss crown, carrier badge, name.
                val marker = when (sym.kind) {
                    "FOE", "BOSS" -> "♛"
                    "CARRIER" -> "◆"
                    else -> ""
                }
                if (marker.isNotEmpty()) {
                    Text(marker,
                        color = if (sym.kind == "CARRIER")
                            Color(0xFFFFC107) else DRed,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.offset {
                            IntOffset(
                                (sfx(symFx) - tilePx * 0.14f)
                                    .roundToInt(),
                                (sfy(symFy) - tilePx * 0.84f)
                                    .roundToInt())
                        })
                }
                Text(sym.foe.species +
                    if (sym.foe.rare) "★" else "",
                    color = Color(0xFFF5F5F5),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.offset {
                        IntOffset(
                            (sfx(symFx) - tilePx * 0.6f).roundToInt(),
                            (sfy(symFy) + tilePx * 0.36f)
                                .roundToInt())
                    })
                // Phase 5 drop preview badge.
                val badge = dropBadges[sym.id] ?: ""
                if (badge.isNotEmpty()) {
                    Text(badge,
                        color = Color(0xFF69F0AE),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography
                            .labelSmall,
                        modifier = Modifier
                            .background(Color(0xB3000000),
                                RoundedCornerShape(3.dp))
                            .offset {
                                IntOffset(
                                    (sfx(symFx) - tilePx * 0.84f)
                                        .roundToInt(),
                                    (sfy(symFy) - tilePx * 0.84f)
                                        .roundToInt())
                            }
                            .padding(horizontal = 2.dp))
                }
            }
            for ((fi, f) in run.followers.withIndex()) {
                if (f.hp <= 0) continue
                // Trail-following: each follower stands where
                // the leader was a moment ago.
                val tPos = trail.getOrNull((fi + 1) * 20)
                    ?: (playerFx to playerFy)
                if (tPos.first < camFx - 1.5f ||
                    tPos.first > camFx + vw + 0.5f ||
                    tPos.second < camFy - 1.5f ||
                    tPos.second > camFy + vh + 0.5f) continue
                val fMotion = motionAt(f.x, f.y)
                MonsterStaticSprite(f.monster,
                    Modifier.size(tileDp * 1.3f).offset {
                        IntOffset(
                            (sfx(tPos.first) - tilePx * 0.65f)
                                .roundToInt(),
                            (sfy(tPos.second) - tilePx * 0.65f)
                                .roundToInt())
                    }, store, revision,
                    direction = dirOf(
                        (playerFx - tPos.first).roundToInt(),
                        (playerFy - tPos.second).roundToInt()),
                    shadeLevel = if (dark) DungeonLight.level(
                        f.x - run.px, f.y - run.py, lightRadius) else 0,
                    animated = true,
                    motion = fMotion?.motion,
                    motionFrame = fMotion?.let { motionFrame(it) } ?: 0)
            }
            // A fallen follower is removed from the party at once,
            // so its down pose is drawn from the motion event
            // itself (it carries the species).
            for (a in activeMotions) {
                if (a.motion != DungeonRules.MOTION_DOWN) continue
                if (a.x !in camX - 1..camX + vw ||
                    a.y !in camY - 1..camY + vh) continue
                if (run.enemies.any { it.x == a.x && it.y == a.y })
                    continue
                if (run.followers.any {
                        it.hp > 0 && it.x == a.x && it.y == a.y
                    }) continue
                if (a.x == run.px && a.y == run.py) continue
                val ghost = WildMonster(
                    id = "motion-" + a.x + "-" + a.y,
                    species = a.species, element = "無",
                    maxHp = 1, attack = 1,
                    designSeed = "forge-v1")
                MonsterStaticSprite(ghost,
                    Modifier.size(tileDp * 1.3f).offset {
                        IntOffset((sx(a.x) - tilePx * 0.15f).roundToInt(),
                            (sy(a.y) - tilePx * 0.15f).roundToInt())
                    }, store, revision,
                    direction = dirOf(run.px - a.x, run.py - a.y),
                    shadeLevel = if (dark) DungeonLight.level(
                        a.x - run.px, a.y - run.py, lightRadius) else 0,
                    motion = a.motion, motionFrame = 0)
            }
            // The floor's event NPC (merchant / lost monster):
            // a friendly sprite that never moves or fights.
            run.event?.let { ev ->
                if (!ev.done && ev.x in camX - 1..camX + vw &&
                    ev.y in camY - 1..camY + vh &&
                    cellVisible(ev.x, ev.y)) {
                    val def = SpeciesCatalog.all
                        .firstOrNull { it.name == ev.species }
                    val npc = WildMonster(
                        id = "npc-" + ev.kind, species = ev.species,
                        element = def?.element ?: "草",
                        maxHp = 10, attack = 1,
                        bodyType = def?.body?.name ?: "",
                        designSeed = "forge-v1")
                    MonsterStaticSprite(npc,
                        Modifier.size(tileDp * 1.3f).offset {
                            IntOffset(
                                (sx(ev.x) - tilePx * 0.15f)
                                    .roundToInt(),
                                (sy(ev.y) - tilePx * 0.15f)
                                    .roundToInt())
                        }, store, revision,
                        shadeLevel = if (dark) DungeonLight.level(
                            ev.x - run.px, ev.y - run.py,
                            lightRadius) else 0,
                        animated = true)
                    if (ev.kind == "RESCUE") {
                        Text("？",
                            color = Color(0xFFFFC107),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.offset {
                                IntOffset(
                                    (sx(ev.x) + tilePx * 0.38f)
                                        .roundToInt(),
                                    (sy(ev.y) - tilePx * 0.42f)
                                        .roundToInt())
                            })
                    }
                }
            }
            val pMotion = motionAt(run.px, run.py)
            MonsterStaticSprite(playerWild,
                Modifier.size(tileDp * 1.45f).offset {
                    IntOffset(
                        (sfx(playerFx) - tilePx * 0.725f)
                            .roundToInt(),
                        (sfy(playerFy) - tilePx * 0.725f)
                            .roundToInt())
                }, store, revision,
                direction = dirOf(run.faceX, run.faceY),
                motion = pMotion?.motion,
                motionFrame = pMotion?.let { motionFrame(it) } ?: 0)
            // Distance darkening (approved v3.2 mock): radial
            // multiply around the player (black overlay alpha =
            // 1 - factor is exactly multiply), ~1.18x near (warm
            // lift) to 0.30x at the edges. Dark floors tighten the
            // bright zone to the light radius (torch / sight bonus
            // widen it). Drawn over map + actors, under HP bars,
            // markers overlay and the minimap.
            val lightStops = remember(dark, lightRadius,
                run.sightBonus) {
                HdTilesLogic.lightStops(dark,
                    lightRadius + run.sightBonus)
            }
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(sfx(playerFx), sfy(playerFy))
                val radiusPx = HdTilesLogic.lightGradientRadius(
                    dark, lightRadius + run.sightBonus) * tilePx
                val multiplyStops = lightStops.map { (f, factor) ->
                    val a = 1f - factor.coerceIn(0f, 1f)
                    f to Color(0f, 0f, 0f, a)
                }.toTypedArray()
                drawRect(
                    brush = Brush.radialGradient(
                        colorStops = multiplyStops,
                        center = center, radius = radiusPx))
                val liftStops = lightStops.map { (f, factor) ->
                    val a = ((factor - 1f).coerceAtLeast(0f) * 0.9f)
                        .coerceIn(0f, 0.2f)
                    f to Color(1f, 0.94f, 0.84f, a)
                }.toTypedArray()
                if (liftStops.any { it.second.alpha > 0f }) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = liftStops,
                            center = center, radius = radiusPx))
                }
            }
            // Overlay: enemy HP bars, player ring + facing, frame corners.
            Canvas(Modifier.fillMaxSize()) {
                for (e in run.enemies) {
                    if (e.hp <= 0 || e.hp >= e.foe.maxHp) continue
                    if (e.x !in camX - 1..camX + vw ||
                        e.y !in camY - 1..camY + vh) continue
                    val x0 = sx(e.x); val y0 = sy(e.y)
                    val frac = e.hp / e.foe.maxHp.toFloat()
                    drawRect(Color(0xFF262626),
                        topLeft = Offset(x0 + 3f, y0 - 2f),
                        size = Size(tilePx - 6f, 4f))
                    drawRect(DRed,
                        topLeft = Offset(x0 + 3f, y0 - 2f),
                        size = Size((tilePx - 6f) * frac, 4f))
                }
                // Rare specimens sparkle: a gold diamond overhead.
                for (e in run.symbols) {
                    if (!e.foe.rare) continue
                    if (e.x !in camX - 1..camX + vw ||
                        e.y !in camY - 1..camY + vh) continue
                    if (!cellVisible(e.x, e.y)) continue
                    val cx0 = sfx(Phase6Rules.symbolX(e))
                    val cy0 = sfy(Phase6Rules.symbolY(e)) -
                        tilePx * 0.66f
                    val r = tilePx * 0.13f
                    val path = Path()
                    path.moveTo(cx0, cy0 - r)
                    path.lineTo(cx0 + r, cy0)
                    path.lineTo(cx0, cy0 + r)
                    path.lineTo(cx0 - r, cy0)
                    path.close()
                    drawPath(path, Color(0xFFFFC107))
                }
                // The merchant wears a gold ring so it never
                // reads as an enemy.
                run.event?.let { ev ->
                    if (!ev.done && ev.kind == "MERCHANT" &&
                        ev.x in camX - 1..camX + vw &&
                        ev.y in camY - 1..camY + vh) {
                        drawCircle(Color(0xFFFFC107),
                            radius = tilePx * 0.47f,
                            center = Offset(
                                sfx(ev.x.toFloat()),
                                sfy(ev.y.toFloat())),
                            style = Stroke(width = 3f))
                    }
                }
                val pcx = sfx(playerFx); val pcy = sfy(playerFy)
                drawCircle(Color(0xFFF5F5F5), radius = tilePx * 0.34f,
                    center = Offset(pcx, pcy + tilePx * 0.32f),
                    style = Stroke(width = 2f))
                val fx = pcx + run.faceFx * tilePx * 0.62f
                val fy = pcy + run.faceFy * tilePx * 0.62f
                val path = Path().apply {
                    moveTo(fx, fy)
                    lineTo(fx - run.faceFx * tilePx * 0.2f -
                            run.faceFy * tilePx * 0.12f,
                        fy - run.faceFy * tilePx * 0.2f +
                            run.faceFx * tilePx * 0.12f)
                    lineTo(fx - run.faceFx * tilePx * 0.2f +
                            run.faceFy * tilePx * 0.12f,
                        fy - run.faceFy * tilePx * 0.2f -
                            run.faceFx * tilePx * 0.12f)
                    close()
                }
                drawPath(path, DRed)
                // One-shot particle effects play over the actors:
                // explosions, poison ticks and shocks, drawn at
                // twice tile size around the trigger cell.
                for (a in activeFx) {
                    if (a.x !in camX - 1..camX + vw ||
                        a.y !in camY - 1..camY + vh) continue
                    val frames = fxBitmaps[a.kind] ?: continue
                    if (frames.isEmpty()) continue
                    val idx = ((fxNow - a.startMs) /
                        fxFrameMs(a.kind)).toInt()
                    if (idx !in frames.indices) continue
                    val s = tilePx * 2f
                    drawImage(
                        image = frames[idx],
                        dstOffset = IntOffset(
                            (sx(a.x) + tilePx / 2 - s / 2)
                                .roundToInt(),
                            (sy(a.y) + tilePx / 2 - s / 2)
                                .roundToInt()),
                        dstSize = IntSize(s.toInt(), s.toInt()),
                        filterQuality = FilterQuality.None)
                }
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
            // Phase 4b tap auto-move + minimap.
            val latestRun by rememberUpdatedState(run)
            val latestCamFx by rememberUpdatedState(camFx)
            val latestCamFy by rememberUpdatedState(camFy)
            Box(Modifier.fillMaxSize()
                .pointerInput(tilePx) {
                    detectTapGestures { offset ->
                        val r = latestRun
                        if (r.battle == null && r.active) {
                            val gx = floor(latestCamFx +
                                offset.x / tilePx).toInt()
                            val gy = floor(latestCamFy +
                                offset.y / tilePx).toInt()
                            autoPath = Phase4DungeonRules
                                .findPath(r, gx, gy)
                        }
                    }
                })
            Canvas(Modifier.size(76.dp, 100.dp)
                .align(Alignment.TopEnd)
                .padding(6.dp)
                // Consume taps so they do not fall through to
                // the auto-move tap layer underneath.
                .pointerInput(Unit) {
                    detectTapGestures { }
                }
                .background(Color(0xB3000000),
                    RoundedCornerShape(4.dp))
                .border(1.dp, DLine, RoundedCornerShape(4.dp))) {
                val cw = size.width / DungeonRules.MAP_W
                val ch = size.height / DungeonRules.MAP_H
                for (gy in run.grid.indices) {
                    for (gx in 0 until DungeonRules.MAP_W) {
                        val c = Phase4DungeonRules.code(gx, gy)
                        if (c !in run.explored &&
                            c !in visibleCells) continue
                        val cell = run.grid[gy][gx]
                        drawRect(
                            when {
                                cell == '>' -> Color(0xFF00E676)
                                cell == '#' -> Color(0xFF333333)
                                else -> Color(0xFF9E9E9E)
                            },
                            topLeft = Offset(gx * cw, gy * ch),
                            size = Size(cw, ch))
                    }
                }
                for (t in run.terrain) {
                    if (Phase4DungeonRules.code(t.x, t.y)
                            !in run.explored) continue
                    drawRect(
                        if (t.kind == "LAVA") Color(0xFFFF5722)
                        else Color(0xFF2196F3),
                        topLeft = Offset(t.x * cw, t.y * ch),
                        size = Size(cw, ch))
                }
                for (item in run.items) {
                    if (Phase4DungeonRules.code(item.x, item.y)
                            !in run.explored) continue
                    drawCircle(Color(0xFFFFC107),
                        radius = cw * 0.45f,
                        center = Offset(item.x * cw + cw / 2,
                            item.y * ch + ch / 2))
                }
                run.vault?.let { v ->
                    if (Phase4DungeonRules.code(v.x, v.y)
                            in run.explored) {
                        drawRect(
                            if (v.opened) Color(0xFF616161)
                            else Color(0xFFAB47BC),
                            topLeft = Offset(v.x * cw, v.y * ch),
                            size = Size(cw, ch))
                    }
                }
                for (sym in run.symbols) {
                    if (!cellVisible(sym.x, sym.y)) continue
                    drawCircle(
                        when (sym.kind) {
                            "FOE", "BOSS" -> Color(0xFFFF1744)
                            "CARRIER" -> Color(0xFFFFC107)
                            else -> Color(0xFFD71921)
                        },
                        radius = if (sym.kind == "FOE" ||
                            sym.kind == "BOSS") cw * 0.8f
                        else cw * 0.55f,
                        center = Offset(
                            (Phase6Rules.symbolX(sym) + 0.5f) * cw,
                            (Phase6Rules.symbolY(sym) + 0.5f) * ch))
                }
                drawCircle(Color.White, radius = cw * 0.7f,
                    center = Offset((playerFx + 0.5f) * cw,
                        (playerFy + 0.5f) * ch))
            }
            if (bagOpen) {
                BagPanel(state,
                    onUse = { kind ->
                        when {
                            kind == DungeonRules.STONE_KIND -> {
                                bagOpen = false
                                onNameStone()
                            }
                            else -> {
                                onState(CommandBattleRules
                                    .useExplorationItem(state, kind))
                                bagOpen = false
                            }
                        }
                    },
                    onGiveUp = {
                        autoPath = emptyList()
                        onState(CommandBattleRules
                            .giveUpExploration(state)); bagOpen = false
                    },
                    onClose = { bagOpen = false })
            }
            val evNow = run.event
            if (evNow != null && evNow.kind == "MERCHANT" &&
                !evNow.done && run.px == evNow.x &&
                run.py == evNow.y && !merchantDismissed) {
                MerchantPanel(state, evNow,
                    onBuy = { kind ->
                        onState(DungeonRules.buyFromMerchant(state, kind))
                    },
                    onClose = { merchantDismissed = true })
            }
            if (run.battle != null) {
                BattlePanel(state, store, revision, onState,
                    motionAt = { x, y -> motionAt(x, y) },
                    motionFrame = { m -> motionFrame(m) })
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
        // Phase 5 drop preview: nearest visible symbols and
        // what they can drop, before contact.
        if (run.battle == null) {
            val visible = remember(run.grid, run.px, run.py,
                run.torchTurns, run.depth, run.sightBonus) {
                Phase4DungeonRules.visibleCells(run)
            }
            val near = run.symbols
                .filter {
                    Phase4DungeonRules.code(it.x, it.y) in visible
                }
                .sortedBy {
                    kotlin.math.abs(it.x - run.px) +
                        kotlin.math.abs(it.y - run.py)
                }
                .take(3)
            if (near.isNotEmpty()) {
                Column(
                    Modifier.fillMaxWidth()
                        .background(DPanel, RoundedCornerShape(6.dp))
                        .border(1.dp, DLine, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    for (sym in near) {
                        Text(
                            (when (sym.kind) {
                                "FOE" -> "♛FOE "
                                "BOSS" -> "♛ボス "
                                "CARRIER" -> "◆ "
                                else -> ""
                            }) + sym.foe.species +
                                (if (sym.foe.rare) "★" else "") +
                                "  ◇ " +
                                Phase5Rules.dropPreviewText(
                                    state, sym),
                            color = DText,
                            style = MaterialTheme.typography
                                .labelMedium)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
        // Phase 5 auto-result minimal: one-tap summary after a
        // tactics-auto battle finishes.
        if (state.autoResultMinimal &&
            state.battleTactics.isNotEmpty() &&
            run.battle == null &&
            run.battleResultSeq != shownResultSeq &&
            run.lastBattleResult.isNotBlank()) {
            AlertDialog(
                onDismissRequest = {
                    shownResultSeq = run.battleResultSeq
                },
                title = { Text("バトル結果") },
                text = { Text(run.lastBattleResult) },
                confirmButton = {
                    Button(onClick = {
                        shownResultSeq = run.battleResultSeq
                    }) { Text("OK") }
                })
        }
        Row(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            // Phase 6 virtual joystick: drag in any direction
            // (analog speed, diagonals included).
            Box(
                Modifier.size(156.dp)
                    .background(Color(0xFF161616), CircleShape)
                    .border(1.dp, DLine, CircleShape)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            autoPath = emptyList()
                            val center = Offset(size.width / 2f,
                                size.height / 2f)
                            fun update(pos: Offset) {
                                val v = Phase6Rules.joystick(
                                    pos.x - center.x,
                                    pos.y - center.y,
                                    size.width / 2f)
                                joyX = v.x; joyY = v.y
                            }
                            update(down.position)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes
                                    .firstOrNull { it.id == down.id }
                                    ?: break
                                if (!change.pressed) break
                                update(change.position)
                                change.consume()
                            }
                            joyX = 0f; joyY = 0f
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.offset {
                        IntOffset(
                            (joyX * 44.dp.toPx()).roundToInt(),
                            (joyY * 44.dp.toPx()).roundToInt())
                    }.size(56.dp)
                        .background(DRed, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.size(7.dp)
                        .background(Color.White, CircleShape))
                }
                Text("移動", color = DMuted,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row {
                    ActionCircle("バッグ", run.battle == null, DRed) {
                        bagOpen = true
                    }
                    Spacer(Modifier.width(10.dp))
                    ActionSquare("あきらめる", run.battle == null) {
                        autoPath = emptyList()
                        onState(CommandBattleRules
                            .giveUpExploration(state))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(if (run.battle != null) "バトル中"
                    else if (autoPath.isNotEmpty()) "自動移動中…"
                    else "スティックで自由移動／マスタップで自動移動",
                    color = DMuted,
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}


@Composable
private fun BattlePanel(
    state: QuestState, store: MonsterArtworkStore, revision: Int,
    onState: (QuestState) -> Unit,
    motionAt: (Int, Int) -> ActiveMotion?,
    motionFrame: (ActiveMotion) -> Int
) {
    val battle = state.dungeonRun.battle ?: return
    val awaiting = CommandBattleRules.awaitingActor(battle)
    var pendingKind by remember(awaiting?.id) {
        mutableStateOf<String?>(null)
    }
    var pendingPartId by remember(awaiting?.id) {
        mutableStateOf("")
    }
    var pendingItemKind by remember(awaiting?.id) {
        mutableStateOf("")
    }
    var itemMode by remember(awaiting?.id) { mutableStateOf(false) }
    var pendingSynergyId by remember(awaiting?.id) {
        mutableStateOf("")
    }
    var breakPartId by remember(awaiting?.id) { mutableStateOf("") }
    var chartOpen by remember { mutableStateOf(false) }
    val tactics = Tactics.entries.firstOrNull {
        it.name == state.battleTactics
    }
    val dropBonus = Phase5Rules.totalDropBonusPercent(state)

    fun choose(command: BattleCommand) {
        val actor = awaiting ?: return
        pendingKind = null
        pendingPartId = ""
        pendingItemKind = ""
        pendingSynergyId = ""
        breakPartId = ""
        itemMode = false
        onState(CommandBattleRules.chooseCommand(
            state, actor.id, command))
    }

    // さくせん auto-battle: fill each awaiting command.
    LaunchedEffect(awaiting?.id, battle.round,
        battle.commands.size, state.battleTactics) {
        val actor = awaiting ?: return@LaunchedEffect
        val policy = tactics ?: return@LaunchedEffect
        delay(if (state.autoResultMinimal) 30L
            else when (state.battleSpeed) {
                1 -> 180L; 2 -> 60L; else -> 420L
            })
        val command = CommandBattleRules.autoCommand(
            state, actor.id, policy) ?: return@LaunchedEffect
        onState(CommandBattleRules.chooseCommand(
            state, actor.id, command))
    }

    fun pendingElement(): String? = when (pendingKind) {
        "ATTACK" -> awaiting?.element
        "SKILL" -> PartCatalogue.byId(pendingPartId)?.element
        "SYNERGY" -> SynergyCatalogue.byId(pendingSynergyId)
            ?.element
        else -> null
    }

    fun chooseOnTarget(target: BattleActor,
        partId: String = breakPartId) {
        val kind = pendingKind ?: return
        val aim = if (kind == "STRIP" && partId.isBlank())
            target.breakableParts.firstOrNull {
                it.id !in target.brokenPartIds
            }?.id ?: "" else partId
        if (kind == "STRIP" && aim.isBlank()) return
        choose(BattleCommand(
            kind = kind, targetId = target.id,
            partId = pendingPartId, itemKind = pendingItemKind,
            synergyId = pendingSynergyId, breakPartId = aim))
    }

    @Composable
    fun CompactButton(
        label: String, modifier: Modifier = Modifier,
        enabled: Boolean = true,
        color: Color = Color(0xFF262626),
        fontSize: Int = 12,
        onClick: () -> Unit
    ) {
        Button(onClick = onClick, enabled = enabled,
            modifier = modifier,
            shape = RoundedCornerShape(6.dp),
            contentPadding = PaddingValues(
                horizontal = 2.dp, vertical = 0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = color,
                contentColor = Color.White,
                disabledContainerColor = Color(0xFF1C1C1C),
                disabledContentColor = Color(0xFF666666))) {
            Text(label, fontSize = fontSize.sp,
                lineHeight = (fontSize + 2).sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    @Composable
    fun EnemyView(actor: BattleActor, modifier: Modifier) {
        val wild = remember(actor.id, actor.species) {
            WildMonster(
                id = actor.id, species = actor.species,
                element = actor.element, maxHp = actor.maxHp,
                attack = actor.attack, isBoss = actor.isBoss,
                designSeed = "forge-v1", rare = actor.rare)
        }
        val motion = motionAt(actor.slotIndex, 0)
        val element = pendingElement()
        val discovered = Phase4BattleRules.ELEMENTS.filter {
            (actor.species + "|" + it) in
                state.discoveredWeaknesses
        }
        Column(modifier.fillMaxHeight()
            .border(1.dp,
                if (pendingKind != null && actor.alive)
                    Color(0xFFFFC107) else Color.Transparent,
                RoundedCornerShape(6.dp))
            .clickable(enabled = pendingKind != null &&
                actor.alive) { chooseOnTarget(actor) }
            .padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            actor.intent?.let { intent ->
                Text("意図: " + intent.label +
                    "（" + intent.targetHint + "）",
                    color = if (intent.kind ==
                        IntentKind.CHARGE ||
                        intent.kind == IntentKind.BIG_MOVE)
                        DRed else Color(0xFFFFC107),
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp, lineHeight = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            } ?: Spacer(Modifier.height(12.dp))
            MonsterStaticSprite(
                wild,
                Modifier.size(when {
                    actor.breakableParts.size >= 4 -> 36.dp
                    actor.isBoss -> 58.dp
                    actor.breakableParts.size == 3 -> 42.dp
                    else -> 50.dp
                }),
                store, revision,
                direction =
                    dev.glyphlife.monsterquest.pixel.SpriteDir.LEFT,
                animated = actor.alive,
                motion = motion?.motion,
                motionFrame = motion?.let { motionFrame(it) } ?: 0)
            Text(actor.name + if (actor.rare) " ★" else "",
                color = if (actor.alive) DText else DMuted,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp, lineHeight = 14.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            SegmentedBar(
                if (actor.maxHp <= 0) 0f
                else actor.hp / actor.maxHp.toFloat(),
                modifier = Modifier.fillMaxWidth(),
                fill = if (actor.hp <= actor.maxHp / 4) DRed
                    else Color(0xFFF5F5F5),
                height = 5.dp)
            Text("HP " + actor.hp + "/" + actor.maxHp + " " +
                actor.element + "属性" +
                if (actor.isBoss) "・部位確定" else "",
                color = DMuted, fontSize = 10.sp,
                lineHeight = 12.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            val reactionText = if (element != null &&
                    actor.alive)
                Phase4BattleRules.reactionPreview(
                    element, actor.element) +
                    if ((actor.species + "|" + element) in
                        state.discoveredWeaknesses)
                        " 弱点！" else ""
            else ""
            val weakText = if (discovered.isNotEmpty())
                "弱点:" + discovered.joinToString("・") else ""
            if (reactionText.isNotBlank() ||
                    weakText.isNotBlank()) {
                Text(listOf(reactionText, weakText)
                        .filter { it.isNotBlank() }
                        .joinToString(" "),
                    color = Color(0xFF8FE3FF),
                    fontSize = 9.sp, lineHeight = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            for (part in actor.breakableParts) {
                val broken = part.id in actor.brokenPartIds
                val remaining = (actor.partThreshold(part.id) -
                    (actor.partDamage[part.id] ?: 0))
                    .coerceAtLeast(0)
                val charged = part.id == actor.chargedPartId &&
                    actor.intentKind == IntentKind.CHARGE.name
                Box(Modifier.fillMaxWidth().height(19.dp)
                    .padding(vertical = 1.dp)
                    .background(
                        when {
                            broken -> Color(0xFF262626)
                            charged -> DRed
                            breakPartId == part.id ->
                                Color(0xFF8A6D00)
                            else -> Color(0xFF1C1C1C)
                        }, RoundedCornerShape(6.dp))
                    .clickable(enabled = !broken &&
                        actor.alive) {
                        breakPartId = part.id
                        if (pendingKind != null)
                            chooseOnTarget(actor, part.id)
                    }
                    .padding(horizontal = 3.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center) {
                    Text((if (charged) "核!" else "") +
                        "[" + part.slot.icon + "]" + part.name +
                        if (broken) " 破壊"
                        else " " + remaining + "/" +
                            actor.partThreshold(part.id) +
                            "・" + CommandBattleRules
                                .dropChancePercent(actor, part.id,
                                    dropBonus) + "%",
                        color = Color.White, fontSize = 9.sp,
                        lineHeight = 11.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
            }
            val status = listOfNotNull(
                if (actor.sleep > 0) "眠り/麻痺" else null,
                if (actor.poisonTurns > 0) "毒" else null,
                if (actor.dotTurns > 0) "継続ダメ" else null,
                if (actor.attackPercent != 0)
                    "攻撃" + actor.attackPercent + "%" else null,
                if (actor.speedPercent != 0)
                    "素早さ" + actor.speedPercent + "%" else null,
                if (actor.vulnerablePercent > 0)
                    "被ダメ+" + actor.vulnerablePercent + "%"
                    else null,
                if (actor.defending) "防御中" else null)
            if (status.isNotEmpty()) Text(
                status.joinToString(" "),
                color = DMuted, fontSize = 9.sp,
                lineHeight = 11.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
    }

    @Composable
    fun OwnView(actor: BattleActor, modifier: Modifier) {
        val body = state.ownBodies.firstOrNull {
            it.id == actor.bodyId
        }
        val motion = motionAt(actor.slotIndex, 10)
        Column(modifier.fillMaxHeight()
            .border(1.dp,
                if (actor.id == awaiting?.id) DRed
                else Color.Transparent,
                RoundedCornerShape(6.dp))
            .padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            if (body != null) {
                ChimeraSprite(body, Modifier.size(62.dp),
                    animated = actor.alive,
                    lunge = if (motion?.motion ==
                        DungeonRules.MOTION_ATTACK) 1f else 0f,
                    shake = if (motion?.motion ==
                        DungeonRules.MOTION_HIT) 1f else 0f)
            }
            Text(actor.name,
                color = if (actor.alive) DText else DMuted,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp, lineHeight = 14.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            SegmentedBar(
                if (actor.maxHp <= 0) 0f
                else actor.hp / actor.maxHp.toFloat(),
                modifier = Modifier.fillMaxWidth(),
                fill = if (actor.hp <= actor.maxHp / 4) DRed
                    else Color(0xFF7DFF9A),
                height = 5.dp)
            Text("HP " + actor.hp + "/" + actor.maxHp + " " +
                actor.element + "属性",
                color = DMuted, fontSize = 10.sp,
                lineHeight = 12.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Text("AP " + "●".repeat(actor.ap) +
                "○".repeat((Phase4BattleRules.MAX_AP -
                    actor.ap).coerceAtLeast(0)) + " " + actor.ap +
                if (battle.round <=
                        actor.defenselessUntilRound)
                    " 無防備!" else "",
                color = if (battle.round <=
                        actor.defenselessUntilRound) DRed
                    else Color(0xFF8FE3FF),
                fontSize = 10.sp, lineHeight = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    // One-screen battle layout (user feedback 2026-12-21):
    // no scroll container anywhere in the selection flow.
    // Height is budgeted by weight — enemies / party / command
    // region — so a 360x640dp portrait screen still fits the
    // header, turn order, both rows, two log lines and the
    // full command grid; taller phones just get more air.
    Box(Modifier.fillMaxSize().background(Color(0xF2000000))
        .padding(6.dp)) {
        Column(Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth().height(24.dp),
                verticalAlignment = Alignment.CenterVertically) {
                DotText(if (battle.boss) "BOSS" else "BATTLE",
                    dot = 2.2.dp, color = DRed)
                Spacer(Modifier.width(8.dp))
                Text(buildString {
                        append("ラウンド" + battle.round)
                        if (battle.lastChainCount > 0)
                            append("　弱点連鎖" +
                                battle.lastChainCount)
                        Phase5Rules.equippedCharm(state)?.let {
                            append("　お守り:" + it.icon + it.name)
                        }
                        if (state.dungeonRun.trialActive)
                            append("　EP" +
                                state.dungeonRun.trialEp + "/" +
                                state.dungeonRun.trialEpMax)
                    },
                    color = DMuted, fontSize = 11.sp,
                    lineHeight = 13.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            Text("行動順: " + CommandBattleRules
                .turnOrder(battle).joinToString(" → ") {
                    it.name + if (it.side == "OWN") "" else "（敵）"
                }, color = DMuted, fontSize = 10.sp,
                lineHeight = 12.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().height(14.dp))
            Row(Modifier.fillMaxWidth().weight(1.05f)) {
                for (actor in battle.enemyActors) {
                    EnemyView(actor, Modifier.weight(1f))
                }
            }
            RedRule()
            Row(Modifier.fillMaxWidth().weight(0.68f)) {
                for (actor in battle.ownActors) {
                    OwnView(actor, Modifier.weight(1f))
                }
            }
            Column(Modifier.fillMaxWidth().height(28.dp)) {
                for (line in battle.log.takeLast(2)) {
                    Text("> " + line, color = DText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp, lineHeight = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.height(14.dp))
                }
            }
            Column(Modifier.fillMaxWidth().weight(1.3f),
                verticalArrangement =
                    Arrangement.spacedBy(3.dp)) {
                // Command title + presentation controls in one
                // compact row: speed and tactics cycle on tap,
                // the element chart replaces the command area
                // instead of pushing it off-screen.
                Row(Modifier.fillMaxWidth().height(30.dp),
                    verticalAlignment =
                        Alignment.CenterVertically,
                    horizontalArrangement =
                        Arrangement.spacedBy(4.dp)) {
                    Text(awaiting?.let {
                            it.name + "のコマンド AP" + it.ap
                        } ?: "バトル",
                        color = DText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp, lineHeight = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f))
                    CompactButton(
                        listOf("等速", "倍速", "スキップ")[
                            state.battleSpeed.coerceIn(0, 2)],
                        Modifier.width(54.dp).fillMaxHeight(),
                        color = if (state.battleSpeed == 0)
                            Color(0xFF262626) else DRed,
                        fontSize = 11) {
                        onState(state.copy(battleSpeed =
                            (state.battleSpeed + 1) % 3))
                    }
                    CompactButton(
                        "作戦:" + when (tactics) {
                            null -> "手動"
                            Tactics.AGGRESSIVE -> "がんがん"
                            Tactics.CAREFUL -> "いのち"
                            Tactics.PART_HUNTER -> "パーツ"
                            Tactics.WEAKNESS_HUNTER -> "弱点"
                        },
                        Modifier.width(92.dp).fillMaxHeight(),
                        color = if (tactics == null)
                            Color(0xFF262626) else DRed,
                        fontSize = 11) {
                        val options = listOf("") +
                            Tactics.entries.map { it.name }
                        val next = options[
                            (options.indexOf(state.battleTactics)
                                .coerceAtLeast(0) + 1) %
                                options.size]
                        onState(state.copy(battleTactics = next))
                    }
                    CompactButton("相性表",
                        Modifier.width(52.dp).fillMaxHeight(),
                        color = if (chartOpen)
                            Color(0xFF8A6D00)
                        else Color(0xFF262626),
                        fontSize = 11) {
                        chartOpen = !chartOpen
                    }
                }
                when {
                    chartOpen -> {
                        Text("属性反応表（行=攻撃側、列=防御側）",
                            color = DText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp, lineHeight = 14.sp,
                            maxLines = 1)
                        val elements =
                            Phase4BattleRules.ELEMENTS
                        Text("　　" +
                            elements.joinToString("　　"),
                            color = DMuted, fontSize = 9.sp,
                            lineHeight = 11.sp, maxLines = 1)
                        for (atk in elements) {
                            Text(atk + " " +
                                elements.joinToString(" ") { def ->
                                    val reaction =
                                        Phase4BattleRules
                                            .reaction(atk, def)
                                    val mark = when (
                                        DungeonRules
                                            .effectiveness(
                                                atk, def)) {
                                        1.5 -> "◎"
                                        0.67 -> "△"
                                        else -> "・"
                                    }
                                    mark + (reaction?.nameJa
                                        ?: "なし")
                                }, color = DText, fontSize = 9.sp,
                                lineHeight = 11.sp, maxLines = 1,
                                overflow =
                                    TextOverflow.Ellipsis)
                        }
                        Text("◎効果ばつぐん1.5倍　△いまひとつ0.67倍",
                            color = DMuted, fontSize = 9.sp,
                            lineHeight = 11.sp, maxLines = 1)
                        Spacer(Modifier.weight(1f))
                    }
                    awaiting == null -> {
                        Text("…", color = DMuted,
                            fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                    }
                    tactics != null -> {
                        Text(awaiting.name +
                            "はさくせんで行動中…",
                            color = DText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp, lineHeight = 14.sp,
                            maxLines = 1)
                        Text("さくせん「" + tactics.labelJa +
                            "」: " + tactics.descriptionJa,
                            color = DMuted, fontSize = 10.sp,
                            lineHeight = 12.sp, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                        CompactButton(
                            "結果のみ表示:" +
                                if (state.autoResultMinimal)
                                    "ON" else "OFF",
                            Modifier.width(110.dp).height(28.dp),
                            color = if (state.autoResultMinimal)
                                DRed else Color(0xFF262626),
                            fontSize = 11) {
                            onState(state.copy(
                                autoResultMinimal =
                                    !state.autoResultMinimal))
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    pendingKind != null -> {
                        val part =
                            PartCatalogue.byId(pendingPartId)
                        val allyTargets =
                            pendingKind == "ITEM" &&
                                pendingItemKind in listOf(
                                    "POTION", "APPLE",
                                    "POWER") ||
                            pendingKind == "SKILL" &&
                                part?.skill?.scope ==
                                    SkillScope.ALLY ||
                            pendingKind == "SYNERGY" &&
                                SynergyCatalogue
                                    .byId(pendingSynergyId)
                                    ?.skill?.scope ==
                                    SkillScope.ALLY
                        Text(awaiting.name + "の対象を選ぶ" +
                            if (pendingKind == "STRIP")
                                "（部位バッジをタップ）"
                            else "（敵か部位バッジをタップ）",
                            color = DText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp, lineHeight = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        val targets = if (allyTargets)
                            battle.ownActors
                        else battle.enemyActors
                            .filter { it.alive }
                        Row(Modifier.fillMaxWidth()
                            .height(46.dp),
                            horizontalArrangement =
                                Arrangement.spacedBy(4.dp)) {
                            for (target in targets) {
                                Button(
                                    onClick = {
                                        chooseOnTarget(target)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    shape =
                                        RoundedCornerShape(6.dp),
                                    contentPadding =
                                        PaddingValues(
                                            horizontal = 2.dp,
                                            vertical = 0.dp),
                                    colors = ButtonDefaults
                                        .buttonColors(
                                            containerColor = DRed,
                                            contentColor =
                                                Color.White)
                                ) {
                                    Column(
                                        horizontalAlignment =
                                            Alignment
                                                .CenterHorizontally) {
                                        Text(target.name,
                                            fontSize = 12.sp,
                                            lineHeight = 14.sp,
                                            maxLines = 1,
                                            overflow =
                                                TextOverflow
                                                    .Ellipsis)
                                        val element =
                                            pendingElement()
                                        if (element != null &&
                                                target.side ==
                                                    "ENEMY") {
                                            Text(Phase4BattleRules
                                                .reactionPreview(
                                                    element,
                                                    target.element),
                                                color = Color(
                                                    0xFF8FE3FF),
                                                fontSize = 9.sp,
                                                lineHeight = 11.sp,
                                                maxLines = 1,
                                                overflow =
                                                    TextOverflow
                                                        .Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                        CompactButton("戻る",
                            Modifier.width(96.dp).height(30.dp)) {
                            pendingKind = null
                            pendingPartId = ""
                            pendingItemKind = ""
                            pendingSynergyId = ""
                            breakPartId = ""
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    itemMode -> {
                        Text(awaiting.name +
                            "：アイテムを選ぶ",
                            color = DText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp, lineHeight = 14.sp,
                            maxLines = 1)
                        val kinds = state.bagItems
                            .groupBy { it }
                            .filterKeys { kind ->
                                kind !=
                                    DungeonRules.STONE_KIND &&
                                kind != "TORCH" &&
                                kind !=
                                    DungeonRules.EGG_KIND &&
                                kind != DungeonRules
                                    .VAULT_KEY_KIND
                            }
                        if (kinds.isEmpty()) {
                            Text("使えるアイテムがない",
                                color = DMuted,
                                fontSize = 11.sp)
                        }
                        // Bag cap is 12, so a 3-column grid
                        // needs at most 4 rows and always fits.
                        for (row in kinds.entries
                                .chunked(3)) {
                            Row(Modifier.fillMaxWidth()
                                .height(34.dp),
                                horizontalArrangement =
                                    Arrangement.spacedBy(4.dp)) {
                                for ((kind, list) in row) {
                                    CompactButton(
                                        "x" + list.size + " " +
                                            DungeonRules
                                                .bagLabel(
                                                    state, kind),
                                        Modifier.weight(1f)
                                            .fillMaxHeight(),
                                        fontSize = 11) {
                                        val stoneId =
                                            DungeonRules
                                                .stoneIdOf(kind)
                                        val stone = stoneId
                                            ?.let { id ->
                                                state.namedStones
                                                    .firstOrNull {
                                                        it.id == id
                                                    }
                                            }
                                        when {
                                            kind == "WARP" ||
                                                kind ==
                                                    DungeonRules
                                                        .RETURN_KIND ->
                                                choose(BattleCommand(
                                                    "ITEM",
                                                    itemKind = kind))
                                            stone != null &&
                                                NamingMagic
                                                    .EFFECT_HEAL in
                                                    stone.spell
                                                        .effects &&
                                                stone.spell.form !=
                                                    NamingMagic
                                                        .FORM_ORB ->
                                                choose(BattleCommand(
                                                    "ITEM",
                                                    targetId =
                                                        awaiting.id,
                                                    itemKind = kind))
                                            else -> {
                                                pendingKind = "ITEM"
                                                pendingItemKind =
                                                    kind
                                                itemMode = false
                                            }
                                        }
                                    }
                                }
                                repeat(3 - row.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                        CompactButton("戻る",
                            Modifier.width(96.dp).height(30.dp)) {
                            itemMode = false
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    else -> {
                        val body = state.ownBodies
                            .firstOrNull {
                                it.id == awaiting.bodyId
                            }
                        Row(Modifier.fillMaxWidth()
                            .height(34.dp),
                            horizontalArrangement =
                                Arrangement.spacedBy(4.dp)) {
                            CompactButton("たたかう",
                                Modifier.weight(1f)
                                    .fillMaxHeight(),
                                color = DRed) {
                                pendingKind = "ATTACK"
                            }
                            CompactButton(
                                "はぎとる AP" +
                                    Phase4BattleRules
                                        .STRIP_AP_COST,
                                Modifier.weight(1f)
                                    .fillMaxHeight(),
                                enabled = awaiting.ap >=
                                    Phase4BattleRules
                                        .STRIP_AP_COST,
                                color = Color(0xFF8A6D00),
                                fontSize = 11) {
                                pendingKind = "STRIP"
                            }
                            CompactButton("アイテム",
                                Modifier.weight(1f)
                                    .fillMaxHeight()) {
                                itemMode = true
                            }
                            CompactButton(
                                if (battle.boss) "逃げ不可"
                                else "にげる",
                                Modifier.weight(1f)
                                    .fillMaxHeight(),
                                enabled = !battle.boss) {
                                choose(BattleCommand("FLEE"))
                            }
                        }
                        if (body != null) {
                            // Skills and synergies share one
                            // 2-column chip grid: at most
                            // 6 active parts + synergies,
                            // five 29dp rows worst case.
                            val chips = mutableListOf<
                                @Composable (Modifier) -> Unit>()
                            for (part in body.activeParts) {
                                val cost = Phase4BattleRules
                                    .skillCost(part.skill, false)
                                chips += { modifier ->
                                    Button(
                                        onClick = {
                                            when (part.skill
                                                    .scope) {
                                                SkillScope.ENEMY,
                                                SkillScope.ALLY -> {
                                                    pendingKind =
                                                        "SKILL"
                                                    pendingPartId =
                                                        part.id
                                                }
                                                else -> choose(
                                                    BattleCommand(
                                                        "SKILL",
                                                        targetId =
                                                            awaiting.id,
                                                        partId =
                                                            part.id))
                                            }
                                        },
                                        enabled =
                                            awaiting.ap >= cost,
                                        modifier = modifier,
                                        shape =
                                            RoundedCornerShape(
                                                6.dp),
                                        contentPadding =
                                            PaddingValues(
                                                horizontal = 3.dp,
                                                vertical = 0.dp),
                                        colors = ButtonDefaults
                                            .buttonColors(
                                                containerColor =
                                                    Color(0xFF1C1C1C),
                                                contentColor =
                                                    Color.White,
                                                disabledContainerColor =
                                                    Color(
                                                        0xFF141414),
                                                disabledContentColor =
                                                    Color(
                                                        0xFF666666))
                                    ) {
                                        Column(
                                            horizontalAlignment =
                                                Alignment
                                                    .CenterHorizontally) {
                                            Text("[" +
                                                part.slot.icon +
                                                "]" +
                                                part.skill.name,
                                                fontSize = 12.sp,
                                                lineHeight = 14.sp,
                                                maxLines = 1,
                                                overflow =
                                                    TextOverflow
                                                        .Ellipsis)
                                            Text(part.name + "・" +
                                                part.element +
                                                " 威力" +
                                                Phase4BattleRules
                                                    .skillPowerScore(
                                                        part.skill) +
                                                " AP" + cost +
                                                " 熟Lv" +
                                                OwnMonsterRules
                                                    .proficiencyLevel(
                                                        OwnMonsterRules
                                                            .proficiencyUses(
                                                                body,
                                                                part.id)),
                                                color = Color(
                                                    0xFFBDBDBD),
                                                fontSize = 9.sp,
                                                lineHeight = 11.sp,
                                                maxLines = 1,
                                                overflow =
                                                    TextOverflow
                                                        .Ellipsis)
                                        }
                                    }
                                }
                            }
                            for (synergy in SynergyCatalogue
                                    .unlocked(body)) {
                                val cost = Phase4BattleRules
                                    .skillCost(
                                        synergy.skill, true)
                                chips += { modifier ->
                                    Button(
                                        onClick = {
                                            when (synergy.skill
                                                    .scope) {
                                                SkillScope.ENEMY,
                                                SkillScope.ALLY -> {
                                                    pendingKind =
                                                        "SYNERGY"
                                                    pendingSynergyId =
                                                        synergy.id
                                                }
                                                else -> choose(
                                                    BattleCommand(
                                                        "SYNERGY",
                                                        targetId =
                                                            awaiting.id,
                                                        synergyId =
                                                            synergy.id))
                                            }
                                        },
                                        enabled =
                                            awaiting.ap >= cost,
                                        modifier = modifier,
                                        shape =
                                            RoundedCornerShape(
                                                6.dp),
                                        contentPadding =
                                            PaddingValues(
                                                horizontal = 3.dp,
                                                vertical = 0.dp),
                                        colors = ButtonDefaults
                                            .buttonColors(
                                                containerColor =
                                                    Color(0xFF8A6D00),
                                                contentColor =
                                                    Color.White,
                                                disabledContainerColor =
                                                    Color(
                                                        0xFF141414),
                                                disabledContentColor =
                                                    Color(
                                                        0xFF666666))
                                    ) {
                                        Column(
                                            horizontalAlignment =
                                                Alignment
                                                    .CenterHorizontally) {
                                            Text("シナジー「" +
                                                synergy.name + "」",
                                                fontSize = 12.sp,
                                                lineHeight = 14.sp,
                                                maxLines = 1,
                                                overflow =
                                                    TextOverflow
                                                        .Ellipsis)
                                            Text(synergy.element +
                                                "・" +
                                                synergy.skill.name +
                                                " 威力" +
                                                Phase4BattleRules
                                                    .skillPowerScore(
                                                        synergy.skill) +
                                                " AP" + cost,
                                                color = Color(
                                                    0xFFFFE082),
                                                fontSize = 9.sp,
                                                lineHeight = 11.sp,
                                                maxLines = 1,
                                                overflow =
                                                    TextOverflow
                                                        .Ellipsis)
                                        }
                                    }
                                }
                            }
                            for (row in chips.chunked(2)) {
                                Row(Modifier.fillMaxWidth()
                                    .height(29.dp),
                                    horizontalArrangement =
                                        Arrangement
                                            .spacedBy(4.dp)) {
                                    for (chip in row) {
                                        chip(Modifier.weight(1f)
                                            .fillMaxHeight())
                                    }
                                    if (row.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                            if (body.passiveParts.isNotEmpty()) {
                                Text(body.passiveParts
                                    .joinToString(" ") { part ->
                                        "[受動]" + part.name +
                                            ":" +
                                            Phase4BattleRules
                                                .passiveEffectFor(
                                                    part)
                                                .descriptionJa
                                    },
                                    color = DMuted,
                                    fontSize = 9.sp,
                                    lineHeight = 11.sp,
                                    maxLines = 1,
                                    overflow =
                                        TextOverflow.Ellipsis)
                            }
                            if (body.graftedParts.isEmpty()) {
                                Text(
                                    "まだパーツがない。" +
                                        "敵を倒して集めよう。",
                                    color = DMuted,
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    maxLines = 1)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                    }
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
                    Text(DungeonRules.bagLabel(state, kind) +
                        " x" + list.size,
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
            Text("リンゴ：HP+25 / 回復薬：HP+50 / " +
                "ちからのタネ：冒険中 攻撃+3 / 帰還のオーブ：街へ戻る / " +
                "属性玉と命名済み魔石はバトルで使う / 無銘の魔石：「使う」で命名",
                color = DMuted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun MerchantPanel(
    state: QuestState, ev: FloorEvent,
    onBuy: (String) -> Unit, onClose: () -> Unit
) {
    Box(Modifier.fillMaxSize().background(Color(0xE6000000))
        .padding(14.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DotText("SHOP", dot = 2.6.dp)
                Spacer(Modifier.width(10.dp))
                Text("行商人", color = DText,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(4.dp))
            RedRule()
            Spacer(Modifier.height(8.dp))
            Text("「いらっしゃい！ めずらしい品があるよ」",
                color = DText,
                style = MaterialTheme.typography.bodyMedium)
            Text("所持金 " + state.tapRun.gold + "G　" +
                "バッグ " + state.bagItems.size + "/" +
                DungeonRules.BAG_CAP,
                color = Color(0xFFFFC107),
                style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            for (kind in ev.stock) {
                val price = DungeonRules.merchantPrice(kind)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(DungeonRules.itemLabel(kind), color = DText,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium)
                    DotText(price.toString() + "G", dot = 1.8.dp,
                        color = DMuted)
                    Spacer(Modifier.width(10.dp))
                    Button(onClick = { onBuy(kind) },
                        enabled = state.tapRun.gold >= price &&
                            (kind == DungeonRules.EGG_KIND ||
                                state.bagItems.size <
                                    DungeonRules.BAG_CAP),
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DRed,
                            contentColor = Color.White)) {
                        Text("買う")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Button(onClick = onClose,
                shape = RoundedCornerShape(6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF262626),
                    contentColor = Color.White)) {
                Text("やめる")
            }
            Spacer(Modifier.height(6.dp))
            Text("店より割高（1.5倍）。1つ買うと行商人は去ってしまう",
                color = DMuted,
                style = MaterialTheme.typography.labelSmall)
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
