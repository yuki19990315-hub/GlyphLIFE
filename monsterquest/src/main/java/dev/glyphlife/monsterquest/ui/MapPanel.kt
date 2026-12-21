package dev.glyphlife.monsterquest.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.glyphlife.monsterquest.model.CommandBattleRules
import dev.glyphlife.monsterquest.model.EnemySourceRules
import dev.glyphlife.monsterquest.model.OwnMonsterRules
import dev.glyphlife.monsterquest.model.Phase3Rules
import dev.glyphlife.monsterquest.model.QuestState
import dev.glyphlife.monsterquest.model.RareSpawn
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
* Phase 3 map: dark-theme OpenStreetMap tiles rendered
* manually (no map SDK dependency), pixel-style markers and
* dotted territory borders overlaid, pan/zoom, attribution
* shown. Only place lords and rare spawns appear as enemy
* markers; BOTH are tappable into battle with a pulsing
* ring and a 「たたかう」 prompt. Rare markers are
* proximity-gated and refuse politely with the distance.
* Normal enemies never appear here (dungeon encounters).
*
* Privacy: coordinates stay in the local save. Network use
* is map tiles plus a coarse-coordinate Open-Meteo weather
* query. Offline, cached tiles are used and the panel says
* so; without location permission a territory list fallback
* keeps income/defense usable.
*/

private val MRed = Color(0xFFD71921)
private val MPanel = Color(0xFF101018)
private val MLine = Color(0xFF3A3A4A)
private val MText = Color(0xFFF5F5F5)
private val MMuted = Color(0xFF9A9AA8)
private val MGold = Color(0xFFFFC107)

private fun elementColor(element: String): Color = when (element) {
"火" -> Color(0xFFE65100)
"水" -> Color(0xFF1565C0)
"草" -> Color(0xFF2E7D32)
"雷" -> Color(0xFFF9A825)
"光" -> Color(0xFFBDB76B)
"闇" -> Color(0xFF6A1B9A)
else -> Color(0xFF607D8B)
}

private class MapMarker(
val kind: String, // CLAIM / DEFENSE / RARE / BASE
val cellId: String = "",
val spawn: RareSpawn? = null,
val lat: Double,
val lon: Double,
val title: String,
val subtitle: String
)

// ---------------------------------------------------------- tile math

private fun worldPx(lat: Double, lon: Double, zoom: Int): Offset {
val scale = 256.0 * 2.0.pow(zoom)
val x = (lon + 180.0) / 360.0 * scale
val latRad = Math.toRadians(lat.coerceIn(-85.0, 85.0))
val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) /
2.0 * scale
return Offset(x.toFloat(), y.toFloat())
}

private suspend fun loadTile(
context: android.content.Context, zoom: Int, tx: Int, ty: Int
): ImageBitmap? = withContext(Dispatchers.IO) {
val maxTile = 1 shl zoom
if (tx!in 0 until maxTile || ty!in 0 until maxTile)
return@withContext null
val dir = File(context.cacheDir, "osm_tiles")
val file = File(dir, "${zoom}_${tx}_${ty}.png")
try {
if (file.exists() && file.length() > 0) {
BitmapFactory.decodeFile(file.absolutePath)
?.asImageBitmap()?.let { return@withContext it}
}
val url = URL(
"https://tile.openstreetmap.org/$zoom/$tx/$ty.png")
val conn = url.openConnection() as HttpURLConnection
conn.setRequestProperty(
"User-Agent", "MonsterQuest/1.0 (personal game)")
conn.connectTimeout = 8000
conn.readTimeout = 8000
val bytes = conn.inputStream.use { it.readBytes()}
if (bytes.isEmpty()) return@withContext null
dir.mkdirs()
file.writeBytes(bytes)
BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
?.asImageBitmap()
} catch (e: Exception) {
null
}
}

private suspend fun fetchWeather(lat: Double, lon: Double): String =
withContext(Dispatchers.IO) {
try {
val coarseLat = floor(lat * 100) / 100
val coarseLon = floor(lon * 100) / 100
val url = URL(
"https://api.open-meteo.com/v1/forecast" +
"?latitude=$coarseLat&longitude=$coarseLon" +
"&current=weather_code")
val conn = url.openConnection() as HttpURLConnection
conn.connectTimeout = 8000
conn.readTimeout = 8000
val text = conn.inputStream.bufferedReader()
.use { it.readText()}
val code = JSONObject(text)
.optJSONObject("current")
?.optInt("weather_code", -1)?: -1
if (code < 0) "" else Phase3Rules.weatherFromCode(code)
} catch (e: Exception) {
""
}
}

// ---------------------------------------------------------- panel

@Composable
fun MapPanel(state: QuestState, onState: (QuestState) -> Unit) {
val context = LocalContext.current
val enemySource = rememberEnemySource(state, onState)
var refreshTick by remember { mutableStateOf(0)}
val place = remember(
enemySource.permissionGranted, refreshTick) {
readPlace(context, enemySource.permissionGranted)
}
val latestState by rememberUpdatedState(state)
val today = LocalDate.now().toEpochDay()
val nowHour = System.currentTimeMillis() / 3600000L
val hour = LocalTime.now().hour

// Observe place/conditions, expire ignored defenses, and
// refresh rare spawns whenever the map is (re)opened.
LaunchedEffect(place.hasLocation, refreshTick) {
var next = latestState
if (next.conditionsHour!= hour)
next = next.copy(conditionsHour = hour)
if (place.hasLocation) {
next = next.copy(
hasLastPlace = true,
lastPlaceLat = place.lat,
lastPlaceLon = place.lon)
next = Phase3Rules.refreshRareSpawns(
next, place.lat, place.lon,
next.weatherKind, hour, nowHour)
}
val (afterExpiry, lost) =
Phase3Rules.applyDefenseExpiry(next, today)
next = afterExpiry
if (lost.isNotEmpty()) {
next = next.copy(message =
"防衛を放置した領地を" +
lost.size + "つ失った…")
}
if (next!= latestState) onState(next)
// Weather: coarse coordinates only, cached an hour.
if (place.hasLocation &&
(latestState.weatherKind.isBlank() ||
nowHour - latestState.weatherFetchedHour >= 1)) {
val weather = fetchWeather(place.lat, place.lon)
if (weather.isNotBlank()) {
var updated = latestState.copy(
weatherKind = weather,
weatherFetchedHour = nowHour,
conditionsHour = hour)
updated = Phase3Rules.refreshRareSpawns(
updated, place.lat, place.lon,
weather, hour, nowHour)
onState(updated)
}
}
}

val hasCenter = place.hasLocation || state.hasLastPlace ||
state.territories.isNotEmpty()
val centerLat = when {
place.hasLocation -> place.lat
state.hasLastPlace -> state.lastPlaceLat
state.territories.isNotEmpty() ->
state.territories.first().centerLat
else -> 0.0
}
val centerLon = when {
place.hasLocation -> place.lon
state.hasLastPlace -> state.lastPlaceLon
state.territories.isNotEmpty() ->
state.territories.first().centerLon
else -> 0.0
}
val currentCell = if (place.hasLocation)
Phase3Rules.cellId(place.lat, place.lon) else ""
val currentTerritory = if (currentCell.isNotBlank())
Phase3Rules.territoryOf(state, currentCell) else null
val lordReady = EnemySourceRules.lordReady(state, today)

// Markers: lords (claim/defense) and rares only.
val markers = remember(
state.territories, state.rareSpawns, state.wifiBases,
currentCell, lordReady, today) {
val list = mutableListOf<MapMarker>()
if (currentCell.isNotBlank() && currentTerritory == null &&
lordReady) {
val center = Phase3Rules.cellCenter(currentCell)
if (center!= null) list += MapMarker(
kind = "CLAIM", cellId = currentCell,
lat = center.first, lon = center.second,
title = "場所の主",
subtitle = "倒すとこの区画が領地になる")
}
for (territory in state.territories) {
if (Phase3Rules.defenseStatus(territory, today) ==
"DUE") {
list += MapMarker(
kind = "DEFENSE", cellId = territory.cellId,
lat = territory.centerLat,
lon = territory.centerLon,
title = "防衛戦：" +
territory.lordSpecies + "の主",
subtitle = "負けると領地を失う（期限あと" +
(territory.defenseDueDay +
Phase3Rules.DEFENSE_GRACE_DAYS -
today) + "日）")
}
}
for (spawn in state.rareSpawns) {
if (spawn.expiresHour > nowHour) list += MapMarker(
kind = "RARE", spawn = spawn,
lat = spawn.lat, lon = spawn.lon,
title = spawn.conditionLabel + "レア：" +
spawn.species,
subtitle = spawn.element +
"属性　あと約" +
(spawn.expiresHour - nowHour) + "時間で消える")
}
for (base in state.wifiBases) {
list += MapMarker(
kind = "BASE", cellId = base.cellId,
lat = base.lat, lon = base.lon,
title = "WiFi拠点",
subtitle = "登録済みの拠点")
}
list
}

var selected by remember { mutableStateOf<MapMarker?>(null)}
var zoom by remember { mutableStateOf(15)}
var pan by remember { mutableStateOf(Offset.Zero)}
var canvasSize by remember { mutableStateOf(IntSize.Zero)}
val tiles = remember { mutableStateMapOf<String, ImageBitmap>()}
val density = LocalDensity.current
val textMeasurer = rememberTextMeasurer()
val pulse by rememberInfiniteTransition(label = "pulse")
.animateFloat(
initialValue = 0f, targetValue = 1f,
animationSpec = infiniteRepeatable(
tween(1100, easing = LinearEasing),
RepeatMode.Restart),
label = "pulseValue")

fun toScreen(lat: Double, lon: Double): Offset {
val world = worldPx(lat, lon, zoom)
val center = worldPx(centerLat, centerLon, zoom)
return Offset(
world.x - center.x + canvasSize.width / 2f + pan.x,
world.y - center.y + canvasSize.height / 2f + pan.y)
}

// Fetch visible tiles (cache-first; offline keeps cache).
LaunchedEffect(zoom, pan, canvasSize, centerLat, centerLon) {
if (!hasCenter || canvasSize == IntSize.Zero)
return@LaunchedEffect
val center = worldPx(centerLat, centerLon, zoom)
val left = center.x - canvasSize.width / 2f - pan.x
val top = center.y - canvasSize.height / 2f - pan.y
val tx0 = floor(left / 256f).toInt() - 1
val ty0 = floor(top / 256f).toInt() - 1
val tx1 = floor((left + canvasSize.width) / 256f).toInt() + 1
val ty1 = floor((top + canvasSize.height) / 256f).toInt() + 1
for (ty in ty0..ty1) for (tx in tx0..tx1) {
val key = "$zoom/$tx/$ty"
if (key!in tiles) {
launch {
loadTile(context, zoom, tx, ty)?.let {
tiles[key] = it
}
}
}
}
}

Column {
Row(verticalAlignment = Alignment.CenterVertically) {
Text("09", color = MRed, fontWeight = FontWeight.Bold)
Spacer(Modifier.width(10.dp))
Text("マップ（陣取り）", color = MText,
fontWeight = FontWeight.Bold,
style = MaterialTheme.typography.titleMedium)
Spacer(Modifier.weight(1f))
Button(onClick = { refreshTick++},
shape = RoundedCornerShape(6.dp),
colors = ButtonDefaults.buttonColors(
containerColor = Color(0xFF26262E),
contentColor = MText)) {
Text("現在地を更新")
}
}
Spacer(Modifier.height(4.dp))
Box(Modifier.fillMaxWidth().height(1.dp)
.background(MLine))
Spacer(Modifier.height(8.dp))

val favored = Phase3Rules.favoredElement(
state.weatherKind, hour)
Text(
Phase3Rules.timeBandLabel(hour) + "・" +
Phase3Rules.weatherLabel(state.weatherKind) +
if (favored.isNotBlank())
"　有利な属性: " + favored else "",
color = MGold,
style = MaterialTheme.typography.bodyMedium)
Text("この場所の敵系統: " + enemySource.info.label +
"　場所の主まで " + enemySource.lordProgress + "/" +
EnemySourceRules.LORD_WINS + "勝",
color = MMuted,
style = MaterialTheme.typography.labelMedium)
if (state.message.startsWith("")) {
Text(state.message, color = MGold,
style = MaterialTheme.typography.bodyMedium)
}
Spacer(Modifier.height(8.dp))

if (!hasCenter) {
Text("位置情報がないと地図の中心が決まらない。" +
"許可すると現在地・領地・主とレアのマーカーが見える。" +
"許可しなくても下の領地リストから収入と防衛はできる。",
color = MText,
style = MaterialTheme.typography.bodyMedium)
Spacer(Modifier.height(6.dp))
Button(onClick = enemySource.requestPermission,
shape = RoundedCornerShape(6.dp),
colors = ButtonDefaults.buttonColors(
containerColor = MRed,
contentColor = Color.White)) {
Text("位置情報を許可する")
}
Text("座標は端末内だけに保存。天気取得にだけ粗い座標" +
"（約1km単位）を送る。SSIDは保存も送信もしない。",
color = MMuted,
style = MaterialTheme.typography.labelSmall)
} else {
Box(
Modifier.fillMaxWidth().height(420.dp)
.clip(RoundedCornerShape(6.dp))
.border(1.dp, MLine, RoundedCornerShape(6.dp))
.background(Color(0xFF0A0F1E))
) {
var lastDragEndMs by remember {
mutableStateOf(0L)
}
Canvas(
Modifier.fillMaxWidth().height(420.dp)
.onSizeChanged { canvasSize = it}
.pointerInput(Unit) {
detectDragGestures(
onDragEnd = {
lastDragEndMs =
System.currentTimeMillis()
}) { change, drag ->
change.consume()
pan += drag
}
}
.pointerInput(markers, zoom, pan,
canvasSize) {
detectTapGestures { tap ->
if (System.currentTimeMillis() -
lastDragEndMs < 250) {
return@detectTapGestures
}
val radius = with(density) {
44.dp.toPx()
}
selected = markers
.map { marker ->
marker to (toScreen(
marker.lat,
marker.lon) - tap)
.getDistance()
}
.filter { it.second <= radius}
.minByOrNull { it.second}
?.first
}
}
) {
val center = worldPx(
centerLat, centerLon, zoom)
val left = center.x - size.width / 2f - pan.x
val top = center.y - size.height / 2f - pan.y
val tx0 = floor(left / 256f).toInt() - 1
val ty0 = floor(top / 256f).toInt() - 1
val tx1 = floor(
(left + size.width) / 256f).toInt() + 1
val ty1 = floor(
(top + size.height) / 256f).toInt() + 1
for (ty in ty0..ty1) for (tx in tx0..tx1) {
val tile = tiles["$zoom/$tx/$ty"]
val dst = Offset(
tx * 256f - left, ty * 256f - top)
if (tile!= null) {
drawImage(
tile,
dstOffset = IntOffset(
dst.x.toInt(), dst.y.toInt()),
dstSize = IntSize(256, 256))
} else {
drawRect(
Color(0xFF101828),
topLeft = dst,
size = Size(256f, 256f))
drawRect(
Color(0xFF1C2A44),
topLeft = dst,
size = Size(256f, 256f),
style = Stroke(1f))
}
}
// Dark-theme tint over the real map.
drawRect(Color(0x8C060B1C), size = size)
// Territory cells: coloured fill + dotted
// pixel border.
for (territory in state.territories) {
val cell = Phase3Rules.cellCenter(
territory.cellId)?: continue
val half = Phase3Rules.CELL_DEGREES / 2
val nw = toScreen(
cell.first + half, cell.second - half)
val se = toScreen(
cell.first - half, cell.second + half)
val color = elementColor(territory.element)
drawRect(
color.copy(alpha = 0.30f),
topLeft = nw,
size = Size(se.x - nw.x, se.y - nw.y))
drawRect(
color,
topLeft = nw,
size = Size(se.x - nw.x, se.y - nw.y),
style = Stroke(
width = 3f,
pathEffect = PathEffect
.dashPathEffect(
floatArrayOf(10f, 8f))))
}
// Current cell outline.
if (currentCell.isNotBlank()) {
val cell = Phase3Rules.cellCenter(
currentCell)
if (cell!= null) {
val half =
Phase3Rules.CELL_DEGREES / 2
val nw = toScreen(
cell.first + half,
cell.second - half)
val se = toScreen(
cell.first - half,
cell.second + half)
drawRect(
MGold.copy(alpha = 0.8f),
topLeft = nw,
size = Size(
se.x - nw.x, se.y - nw.y),
style = Stroke(2f))
}
}
// Markers.
for (marker in markers) {
val pos = toScreen(marker.lat, marker.lon)
val tappable = marker.kind!= "BASE"
if (tappable) {
drawCircle(
MGold.copy(
alpha = 0.55f * (1f - pulse)),
radius = 18f + 26f * pulse,
center = pos,
style = Stroke(3f))
}
when (marker.kind) {
"CLAIM", "DEFENSE" -> {
// Crown.
val crown = Path().apply {
moveTo(pos.x - 16f, pos.y + 10f)
lineTo(pos.x - 16f, pos.y - 8f)
lineTo(pos.x - 6f, pos.y + 1f)
lineTo(pos.x, pos.y - 14f)
lineTo(pos.x + 6f, pos.y + 1f)
lineTo(pos.x + 16f, pos.y - 8f)
lineTo(pos.x + 16f, pos.y + 10f)
close()
}
drawPath(crown, MGold)
drawPath(crown, Color.Black,
style = Stroke(2f))
drawText(
textMeasurer, "!",
topLeft = Offset(
pos.x + 12f, pos.y - 26f),
style = TextStyle(
color = MRed,
fontSize = 18.sp,
fontWeight =
FontWeight.Bold))
}
"RARE" -> {
// Four-point sparkle star.
val star = Path().apply {
moveTo(pos.x, pos.y - 18f)
lineTo(pos.x + 5f, pos.y - 5f)
lineTo(pos.x + 18f, pos.y)
lineTo(pos.x + 5f, pos.y + 5f)
lineTo(pos.x, pos.y + 18f)
lineTo(pos.x - 5f, pos.y + 5f)
lineTo(pos.x - 18f, pos.y)
lineTo(pos.x - 5f, pos.y - 5f)
close()
}
drawPath(star, Color(0xFF7DE8FF))
drawPath(star, Color.Black,
style = Stroke(2f))
}
else -> {
// House (WiFi base).
drawRect(
Color.White,
topLeft = Offset(
pos.x - 9f, pos.y - 2f),
size = Size(18f, 14f))
val roof = Path().apply {
moveTo(pos.x - 12f, pos.y - 2f)
lineTo(pos.x, pos.y - 14f)
lineTo(pos.x + 12f, pos.y - 2f)
close()
}
drawPath(roof, MRed)
}
}
if (selected == marker) {
drawCircle(
Color.White, radius = 24f,
center = pos, style = Stroke(3f))
}
}
// Player position.
if (place.hasLocation) {
val pos = toScreen(place.lat, place.lon)
drawCircle(Color.White, 11f, pos)
drawCircle(Color(0xFF2E9BFF), 8f, pos)
}
}
Row(
Modifier.align(Alignment.TopEnd)
.padding(8.dp)) {
Button(
onClick = {
zoom = (zoom + 1).coerceAtMost(17)
},
shape = RoundedCornerShape(6.dp),
colors = ButtonDefaults.buttonColors(
containerColor = Color(0xCC26262E),
contentColor = MText)) { Text("+")}
Spacer(Modifier.width(6.dp))
Button(
onClick = {
zoom = (zoom - 1).coerceAtLeast(13)
},
shape = RoundedCornerShape(6.dp),
colors = ButtonDefaults.buttonColors(
containerColor = Color(0xCC26262E),
contentColor = MText)) { Text("-")}
}
Text(
"© OpenStreetMap contributors" +
if (!place.hasLocation)
"　現在地なし（前回の場所）" else "",
color = Color(0xCCFFFFFF),
style = MaterialTheme.typography.labelSmall,
modifier = Modifier.align(
Alignment.BottomStart)
.background(Color(0x66000000))
.padding(horizontal = 6.dp, vertical = 2.dp))
}
Text("王冠＝場所の主、星＝限定レア。タップすると" +
"「たたかう」が出る。普通の敵は地図に出ない。" +
"オフライン時はキャッシュ済みタイルだけ表示。",
color = MMuted,
style = MaterialTheme.typography.labelSmall)
}

// Selected marker: obvious battle prompt.
selected?.let { marker ->
Spacer(Modifier.height(8.dp))
Column(
Modifier.fillMaxWidth()
.background(MPanel, RoundedCornerShape(6.dp))
.border(1.dp, MGold, RoundedCornerShape(6.dp))
.padding(12.dp)) {
Text(marker.title, color = MText,
fontWeight = FontWeight.Bold,
style = MaterialTheme.typography.titleMedium)
Text(marker.subtitle, color = MMuted,
style = MaterialTheme.typography.bodySmall)
Spacer(Modifier.height(8.dp))
when (marker.kind) {
"CLAIM" -> Button(
onClick = {
onState(CommandBattleRules
.startClaimBattle(
state, marker.cellId,
wifiBaseHash =
place.wifiHash))
},
modifier = Modifier.fillMaxWidth()
.height(52.dp),
shape = RoundedCornerShape(6.dp),
colors = ButtonDefaults.buttonColors(
containerColor = MRed,
contentColor = Color.White)) {
Text("たたかう（領地を賭けて主と戦う）",
fontWeight = FontWeight.Bold)
}
"DEFENSE" -> Button(
onClick = {
onState(CommandBattleRules
.startDefenseBattle(
state, marker.cellId))
},
modifier = Modifier.fillMaxWidth()
.height(52.dp),
shape = RoundedCornerShape(6.dp),
colors = ButtonDefaults.buttonColors(
containerColor = MRed,
contentColor = Color.White)) {
Text("たたかう（防衛戦）",
fontWeight = FontWeight.Bold)
}
"RARE" -> {
val spawn = marker.spawn
if (spawn!= null) {
val distance = if (place.hasLocation)
Phase3Rules.rareDistanceMeters(
spawn, place.lat, place.lon)
else -1.0
val close = place.hasLocation &&
Phase3Rules.canChallengeRare(
spawn, place.lat, place.lon)
if (!close) {
Text(
if (distance < 0)
"現在地が分からないので" +
"近づけない。位置情報を" +
"許可してね"
else "あと約" +
(distance -
Phase3Rules
.RARE_CHALLENGE_METERS)
.toInt()
.coerceAtLeast(1) +
"m近づいて（現在 約" +
distance.toInt() + "m）",
color = MGold,
style = MaterialTheme
.typography.bodyMedium)
Spacer(Modifier.height(6.dp))
}
Button(
onClick = {
onState(CommandBattleRules
.startRareBattle(
state, spawn))
},
enabled = close,
modifier = Modifier.fillMaxWidth()
.height(52.dp),
shape = RoundedCornerShape(6.dp),
colors = ButtonDefaults
.buttonColors(
containerColor = MRed,
contentColor =
Color.White)) {
Text("たたかう（限定レア）",
fontWeight = FontWeight.Bold)
}
}
}
else -> Text("拠点は領地の目印。" +
"収入と防衛は下のリストから。",
color = MMuted,
style = MaterialTheme.typography.bodySmall)
}
}
}

Spacer(Modifier.height(12.dp))
// Income / healing / territory list (also the
// no-location fallback).
val income = Phase3Rules.incomeDue(state, nowHour)
Row(verticalAlignment = Alignment.CenterVertically) {
Text("領地 " + state.territories.size +
"　拠点 " + state.wifiBases.size +
"　収入 " + income + "G",
color = MText,
style = MaterialTheme.typography.titleSmall)
Spacer(Modifier.weight(1f))
Button(
onClick = {
val (next, result) = Phase3Rules.claimIncome(
state, nowHour, kotlin.random.Random.Default)
onState(next.copy(message =
"領地収入 " + result.gold + "G" +
if (result.eggs > 0)
" と素体の卵を手に入れた！"
else " を受け取った"))
},
enabled = income > 0,
shape = RoundedCornerShape(6.dp),
colors = ButtonDefaults.buttonColors(
containerColor = MRed,
contentColor = Color.White)) {
Text("収入を受け取る")
}
}
if (currentTerritory!= null) {
Spacer(Modifier.height(6.dp))
Button(
onClick = {
val full = OwnMonsterRules.party(state)
.associate {
it.id to OwnMonsterRules
.stats(it).maxHp
}
onState(state.copy(
dungeonRun = state.dungeonRun.copy(
partyHp = full),
message = "領地で休んで" +
"全員回復した"))
},
shape = RoundedCornerShape(6.dp),
colors = ButtonDefaults.buttonColors(
containerColor = Color(0xFF2E7D32),
contentColor = Color.White)) {
Text("領地で休む（全回復）")
}
Text("自分の領地では味方の能力+10%で戦える。",
color = MMuted,
style = MaterialTheme.typography.labelSmall)
}
if (state.territories.isEmpty()) {
Text("まだ領地がない。同じ場所で" +
EnemySourceRules.LORD_WINS +
"勝して場所の主を出し、地図の王冠をタップして" +
"倒すと領地になる。",
color = MMuted,
style = MaterialTheme.typography.bodySmall)
}
for (territory in state.territories) {
val status = Phase3Rules.defenseStatus(
territory, today)
Spacer(Modifier.height(6.dp))
Row(
Modifier.fillMaxWidth()
.background(MPanel, RoundedCornerShape(6.dp))
.border(1.dp,
if (status == "DUE") MRed else MLine,
RoundedCornerShape(6.dp))
.padding(10.dp),
verticalAlignment = Alignment.CenterVertically) {
Column(Modifier.weight(1f)) {
Text(territory.element + "の領地（" +
territory.lordSpecies + "の主）",
color = MText,
fontWeight = FontWeight.Bold)
Text(
when (status) {
"DUE" -> "防衛戦が来ている！ " +
"期限あと" +
(territory.defenseDueDay +
Phase3Rules
.DEFENSE_GRACE_DAYS -
today) +
"日。負けるか放置すると失う"
else -> "次の防衛まであと" +
(territory.defenseDueDay - today) +
"日"
},
color = if (status == "DUE") MGold
else MMuted,
style = MaterialTheme.typography
.labelMedium)
}
if (status == "DUE") {
Button(
onClick = {
onState(CommandBattleRules
.startDefenseBattle(
state, territory.cellId))
},
shape = RoundedCornerShape(6.dp),
colors = ButtonDefaults.buttonColors(
containerColor = MRed,
contentColor = Color.White)) {
Text("たたかう")
}
}
}
}
Spacer(Modifier.height(8.dp))
Text("防衛戦は" + Phase3Rules.DEFENSE_INTERVAL_DAYS +
"日ごとに来る。自分でタップした時だけ始まり、" +
"期限（+" + Phase3Rules.DEFENSE_GRACE_DAYS +
"日）を過ぎると領地を失う。",
color = MMuted,
style = MaterialTheme.typography.labelSmall)
}
}
