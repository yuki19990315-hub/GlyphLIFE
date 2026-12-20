package dev.glyphlife.monsterquest.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import dev.glyphlife.monsterquest.LifePetWidgetProvider
import dev.glyphlife.monsterquest.data.LifePetStorage
import dev.glyphlife.monsterquest.data.MonsterArtworkStore
import dev.glyphlife.monsterquest.model.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.util.UUID

private val SkyInk=Color(0xFF0D1B24)
private val Panel=Color(0xFF1D3037)
private val Cream=Color(0xFFF3E5BE)
private val Mint=Color(0xFFA4D9B7)
private val Gold=Color(0xFFF4C77C)

@Composable
private fun LifeMeter(title:String,value:Int,tint:Color,modifier:Modifier=Modifier) {
    Column(modifier,verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Text(title,color=Cream,fontSize=11.sp)
            Text("$value",color=tint,fontSize=11.sp,fontWeight=FontWeight.Bold)
        }
        LinearProgressIndicator(progress={value.coerceIn(0,100)/100f},
            modifier=Modifier.fillMaxWidth().height(7.dp),
            color=tint,trackColor=Color(0xFF344851))
    }
}

@Composable
private fun LifeHabitat(
    subject:WildMonster,artwork:MonsterArtworkStore,revision:Int,
    pet:LifePetState,timeHour:Int
) {
    val isNight=timeHour<6 || timeHour>=19
    val evening=timeHour in 16..18
    val sky=when {
        isNight->Color(0xFF233453)
        evening->Color(0xFFB97772)
        else->Color(0xFF85B5AE)
    }
    val transition=rememberInfiniteTransition(label="habitat_life")
    val wander by transition.animateFloat(initialValue=-1f,targetValue=1f,
        animationSpec=infiniteRepeatable(tween(6400),RepeatMode.Reverse),label="wander")
    val floatY by transition.animateFloat(initialValue=-1f,targetValue=1f,
        animationSpec=infiniteRepeatable(tween(1150),RepeatMode.Reverse),label="breathe")
    Box(Modifier.fillMaxWidth().height(286.dp)
        .background(sky,RoundedCornerShape(15.dp))) {
        Canvas(Modifier.fillMaxSize()) {
            val w=size.width
            val h=size.height
            val horizon=h*0.62f
            val ground=if(isNight)Color(0xFF23464B) else Color(0xFF477B66)
            val tree=if(isNight)Color(0xFF2C5452) else Color(0xFF4E8A70)
            val leaf=if(isNight)Color(0xFF375F5D) else Color(0xFF6E9D77)
            val cell=w/32f
            // Discrete blocks rather than gradients to respect the pixel-art world.
            drawRect(ground,topLeft=Offset(0f,horizon),size=Size(w,h-horizon))
            for(i in 0..8) {
                val x=i*w/8f-cell
                val top=horizon-(2+(i*7%4))*cell
                drawRect(tree,Offset(x,top),Size(4*cell,horizon-top+cell))
                drawRect(leaf,Offset(x+cell,top-cell*2),Size(cell*3,cell*3))
            }
            for(i in 0..25){
                val x=(i*47%31)*cell
                val y=horizon+cell*((i*7)%10)/3f
                drawRect(if(i%3==0)Color(0xFFB5BD81) else Color(0xFF66936C),
                    Offset(x,y),Size(cell/2f,cell))
            }
            // Home on the left, lake on the right, both static landmarks.
            drawRect(Color(0xFF765D50),Offset(cell*3,horizon-cell*2),
                Size(cell*6,cell*4))
            drawRect(Color(0xFFBB9D6F),Offset(cell*4,horizon-cell*4),
                Size(cell*4,cell*2))
            drawRect(Color(0xFFDECB9F),Offset(cell*5,horizon),
                Size(cell*2,cell*2))
            drawRect(if(isNight)Color(0xFF466A8C) else Color(0xFF65A5AA),
                Offset(w-cell*9,horizon+cell*3),Size(cell*7,cell*3))
            drawRect(if(isNight)Color(0xFFE2E7BF) else Color(0xFFFFE5AB),
                Offset(w-cell*5,cell*3),Size(cell*2,cell*2))
            if(isNight) {
                for(i in 0..9) {
                    val x=(2+i*13%29)*cell
                    drawRect(Cream,Offset(x,(1+i*5%10)*cell),
                        Size(cell/4,cell/4))
                }
            }
        }
        Column(Modifier.align(Alignment.TopStart).padding(12.dp)) {
            Text(if(isNight)"星降るすみか" else if(evening)"夕暮れのすみか" else "緑のすみか",
                color=Color.White,fontWeight=FontWeight.Bold,fontSize=13.sp)
            Text(pet.mood,color=Color(0xFFF4EBC6),fontSize=11.sp)
        }
        if(pet.hasEgg){
            Column(Modifier.align(Alignment.BottomEnd).padding(12.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                Text("🥚",fontSize=28.sp)
                Text("たまご",color=Color.White,fontSize=11.sp)
            }
        }
        val preview=remember(subject,pet.growthStage) {
            // A LIFE preview of growth; the permanent roster stays intact.
            subject.copy(stage=maxOf(subject.stage,pet.growthStage).coerceIn(1,3))
        }
        Column(Modifier.align(Alignment.BottomCenter)
            .offset(x=(if(pet.sleeping)0f else wander*27f).dp,
                y=(if(pet.sleeping)0f else floatY*4f).dp)
            .padding(bottom=22.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            MonsterArtworkView(preview,artwork,revision,Modifier.size(174.dp))
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom=8.dp)
            .background(Color(0xBB0A2429),RoundedCornerShape(12.dp))
            .padding(horizontal=12.dp,vertical=4.dp)) {
            Text(subject.species,color=Color.White,fontSize=12.sp)
        }
    }
}

@Composable
fun LifePetScreen(
    quest:QuestState,
    artwork:MonsterArtworkStore,
    revision:Int,
    visible:Boolean,
    onHatch:(WildMonster)->Boolean,
    onBefriend:(WildMonster)->Boolean,
    onSendGlyph:(WildMonster)->Unit,
    onOpenOldGame:()->Unit
) {
    val context=LocalContext.current
    val storage=remember {LifePetStorage(context)}
    var pet by remember {mutableStateOf(storage.load(System.currentTimeMillis()))}
    var now by remember {mutableLongStateOf(System.currentTimeMillis())}
    var parentA by remember {mutableStateOf("")}
    var parentB by remember {mutableStateOf("")}
    var showJournal by remember {mutableStateOf(false)}
    val roster=quest.captures.filterNot {it.isBoss}
    val selected=roster.firstOrNull{it.id==pet.selectedMonsterId} ?: roster.firstOrNull()
    val subject=selected ?: remember(quest.companion) {
        WildMonster(
            id=quest.companion.id,species=quest.companion.species,
            element=quest.companion.element,maxHp=100,attack=10,
            level=quest.companion.level,artFamily=quest.companion.gameArtFamily()
        )
    }
    fun commit(next:LifePetState) {
        if(next!=pet){storage.save(next);pet=next}
    }

    // Migration from v6.1: attach existing LIFE progress to the first pet.
    // If a captured pet is later deleted, safely return to a visible resident.
    LaunchedEffect(subject.id) {
        if(pet.selectedMonsterId!=subject.id) {
            commit(LifePetRules.choose(pet,subject.id))
        }
    }

    LaunchedEffect(visible) {
        if(visible) {
            val current=System.currentTimeMillis()
            now=current
            commit(LifePetRules.advance(pet,current))
            while(true) {
                delay(15_000L)
                val next=System.currentTimeMillis()
                now=next
                commit(LifePetRules.advance(pet,next))
            }
        }
    }

    // Refresh widgets from the already-saved state off the UI thread.
    // A short debounce prevents a pedometer event from triggering a redraw on
    // every single sensor callback.
    LaunchedEffect(pet.steps,pet.experience,pet.friendship,pet.fullness,
        pet.supplies,pet.selectedMonsterId,visible) {
        if(visible) {
            delay(2500L)
            withContext(Dispatchers.IO) {
                LifePetWidgetProvider.refreshAll(context.applicationContext)
            }
        }
    }

    val sensorManager=remember {
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }
    val counter=remember(sensorManager) {
        sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    }
    var permission by remember {
        mutableStateOf(Build.VERSION.SDK_INT<29 ||
            ContextCompat.checkSelfPermission(context,
                Manifest.permission.ACTIVITY_RECOGNITION)==PackageManager.PERMISSION_GRANTED)
    }
    val request=rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permission=it }
    DisposableEffect(visible,permission,counter) {
        if(!visible || !permission || counter==null) onDispose {}
        else {
            val listener=object:SensorEventListener {
                override fun onSensorChanged(event:SensorEvent) {
                    val sample=event.values.firstOrNull()?.toLong() ?: return
                    commit(LifePetRules.stepCounter(pet,sample))
                }
                override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int) {}
            }
            sensorManager.registerListener(listener,counter,SensorManager.SENSOR_DELAY_NORMAL)
            onDispose {sensorManager.unregisterListener(listener)}
        }
    }

    val visitNumber=if(LifePetRules.meetingAvailable(pet))
        LifePetRules.nextMeeting(pet) else 0
    val visitor=remember(visitNumber) {
        if(visitNumber<=0) null else {
            val concepts=listOf(
                "小さな火の狼 立派な尾", "青い水の竜 角", "草の精霊 花",
                "雷の鳥 大きな翼", "白い光の獣", "闇の猫 長い尾"
            )
            val wild=OfflineMonsterForge.design(
                concepts[(visitNumber-1)%concepts.size],
                "life-visit-${visitNumber}"
            )
            wild.copy(
                id=UUID.nameUUIDFromBytes(
                    "life-visitor-v1|${visitNumber}".toByteArray(Charsets.UTF_8)).toString(),
                level=1,stage=1,xp=0,victories=0,isBoss=false,
                originKind="LIFE_VISIT",
                originConditions="おでかけで出会った野生のモンスター（${visitNumber}回目）"
            )
        }
    }
    val eggA=roster.firstOrNull{it.id==pet.eggParentA}
    val eggB=roster.firstOrNull{it.id==pet.eggParentB}
    val incubating=LifePetRules.eggProgress(pet,now)
    Column(Modifier.fillMaxSize().background(SkyInk)
        .navigationBarsPadding().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,
            verticalAlignment=Alignment.CenterVertically) {
            Column {
                Text("MONSTER QUEST",color=Gold,fontFamily=FontFamily.Monospace,
                    fontWeight=FontWeight.Bold,fontSize=15.sp)
                Text("L I F E  /  モンスターと暮らす",
                    color=Mint,fontSize=11.sp)
            }
            Surface(color=Panel,shape=RoundedCornerShape(12.dp)) {
                Text("Lv.${pet.level}  進化${pet.growthStage}",
                    modifier=Modifier.padding(10.dp),color=Cream,fontSize=12.sp)
            }
        }
        LifeHabitat(subject,artwork,revision,pet,LocalTime.now().hour)
        OutlinedButton(onClick={onSendGlyph(subject)},
            modifier=Modifier.fillMaxWidth()) {
            Text("このモンスターをGlyphLIFEへ送る",fontSize=12.sp)
        }
        Card(colors=CardDefaults.cardColors(containerColor=Panel),
            shape=RoundedCornerShape(14.dp)) {
            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(pet.message,color=Gold,fontSize=13.sp)
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    LifeMeter("おなか",pet.fullness,Gold,Modifier.weight(1f))
                    LifeMeter("なかよし",pet.friendship,Mint,Modifier.weight(1f))
                    LifeMeter("元気",pet.energy,Color(0xFF92C8EB),Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Button(onClick={commit(LifePetRules.feed(pet))},
                        enabled=pet.supplies>0,modifier=Modifier.weight(1f),
                        contentPadding=PaddingValues(horizontal=2.dp)) {
                        Text("ごはん",fontSize=12.sp)
                    }
                    Button(onClick={commit(LifePetRules.pet(pet,now))},
                        modifier=Modifier.weight(1f),
                        contentPadding=PaddingValues(horizontal=2.dp)) {
                        Text("なでる",fontSize=12.sp)
                    }
                    Button(onClick={commit(LifePetRules.play(pet,now))},
                        enabled=pet.energy>=15 && !pet.sleeping,
                        modifier=Modifier.weight(1f),
                        contentPadding=PaddingValues(horizontal=2.dp)) {
                        Text("あそぶ",fontSize=12.sp)
                    }
                }
                OutlinedButton(onClick={commit(LifePetRules.toggleSleep(pet))},
                    modifier=Modifier.fillMaxWidth()) {
                    Text(if(pet.sleeping)"起こす" else "おやすみさせる")
                }
            }
        }
        Card(colors=CardDefaults.cardColors(containerColor=Panel),
            shape=RoundedCornerShape(14.dp)) {
            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                Text("今日の冒険と成長",color=Cream,fontWeight=FontWeight.Bold)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Text("🐾 ${pet.steps} 歩",color=Mint)
                    Text("🎒 素材 ${pet.supplies}",color=Gold)
                    Text("🧭 ${pet.expeditions} 回",color=Cream)
                }
                OutlinedButton(
                    onClick={commit(LifePetRules.shortTrip(pet,now))},
                    modifier=Modifier.fillMaxWidth()) {
                    Text("🌿 ちょっとおでかけ（元気20 / 5分に1回）")
                }
                if(visitor!=null) {
                    HorizontalDivider(color=Color(0xFF496067))
                    Text("野生のモンスターが遊びに来た！",
                        color=Gold,fontWeight=FontWeight.Bold,fontSize=13.sp)
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        MonsterArtworkView(visitor,artwork,revision,Modifier.size(92.dp))
                        Column(Modifier.weight(1f),
                            verticalArrangement=Arrangement.spacedBy(4.dp)) {
                            Text("${visitor.species} / ${visitor.element}",
                                color=Cream,fontSize=12.sp,maxLines=2)
                            Button(
                                onClick={
                                    if(onBefriend(visitor)) {
                                        commit(LifePetRules.befriend(pet,visitor))
                                    }
                                },
                                enabled=pet.supplies>=3,
                                contentPadding=PaddingValues(horizontal=6.dp)
                            ) { Text("素材3個で仲間に",fontSize=11.sp) }
                        }
                    }
                }
                if(counter==null) Text("歩数センサーなし：時間での育成は利用できます",
                    color=Color.LightGray,fontSize=11.sp)
                else if(!permission) OutlinedButton(
                    onClick={request.launch(Manifest.permission.ACTIVITY_RECOGNITION)}) {
                    Text("歩数連携を許可（任意）")
                }
                else Text("歩数連携中：アプリを開いて取得したセンサー増分を計上",
                    color=Mint,fontSize=11.sp)
                HorizontalDivider(color=Color(0xFF496067))
                Text("2時間ごとに自動冒険。寝ている間やアプリを閉じている間も、" +
                    "次回起動時にまとめて報酬を計算します。",
                    color=Color(0xFFCEDAD7),fontSize=11.sp)
                TextButton(onClick={showJournal=!showJournal}) {
                    Text(if(showJournal)"冒険日記を閉じる" else "冒険日記を見る")
                }
                if(showJournal) {
                    if(pet.journal.isEmpty()) Text("日記はまだありません",color=Cream)
                    pet.journal.take(8).forEach { entry ->
                        Text("・$entry",color=Color(0xFFE2E7DD),fontSize=12.sp)
                    }
                }
            }
        }
        Card(colors=CardDefaults.cardColors(containerColor=Panel),
            shape=RoundedCornerShape(14.dp)) {
            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                Text("たまご・世代をつなぐ",color=Cream,fontWeight=FontWeight.Bold)
                if(pet.hasEgg) {
                    Text("🥚 ${eggA?.species ?: "親が見つからない"} × " +
                        (eggB?.species ?: "親が見つからない"),
                        color=Gold,fontSize=12.sp)
                    LinearProgressIndicator(progress={incubating},
                        modifier=Modifier.fillMaxWidth(),color=Mint)
                    Text("孵化まで ${(incubating*100).toInt()}%  " +
                        "（時間と歩数で進行）",color=Cream,fontSize=11.sp)
                    Button(onClick={
                        if(eggA!=null && eggB!=null) {
                            val baby=LifePetRules.hatchling(pet,eggA,eggB)
                            if(onHatch(baby))commit(LifePetRules.finishHatch(pet,baby))
                        }
                    },enabled=incubating>=1f && eggA!=null && eggB!=null,
                        modifier=Modifier.fillMaxWidth()) {
                        Text(if(incubating>=1f)"たまごを孵す" else "孵化を見守る")
                    }
                    if(eggA==null || eggB==null) {
                        Text("親のデータがなくなったため孵化できません",
                            color=Color(0xFFFFC7B7),fontSize=11.sp)
                        OutlinedButton(onClick={
                            commit(LifePetRules.cancelMissingParents(pet))
                        }) { Text("卵を整理して素材を3つ戻す") }
                    }
                } else if(roster.size>=2) {
                    Text("親を2体選ぶ（親のモンスターは失われません）",
                        color=Color(0xFFCDD9D4),fontSize=11.sp)
                    Text("親 A",color=Mint,fontSize=11.sp)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        roster.forEach {m ->
                            FilterChip(selected=parentA==m.id,onClick={parentA=m.id},
                                label={Text(m.species.take(7),maxLines=1)})
                        }
                    }
                    Text("親 B",color=Mint,fontSize=11.sp)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        roster.forEach {m ->
                            FilterChip(selected=parentB==m.id,onClick={parentB=m.id},
                                label={Text(m.species.take(7),maxLines=1)})
                        }
                    }
                    Button(onClick={
                        val a=roster.firstOrNull{it.id==parentA}
                        val b=roster.firstOrNull{it.id==parentB}
                        if(a!=null && b!=null){
                            commit(LifePetRules.layEgg(pet,a,b,now))
                        }
                    },enabled=parentA.isNotBlank() && parentB.isNotBlank() &&
                        parentA!=parentB && pet.supplies>=6,
                        modifier=Modifier.fillMaxWidth()) {
                        Text("素材6個でたまごを育てる")
                    }
                } else {
                    Text("所持モンスターが2体になると、特徴を受け継ぐ卵を育てられる。",
                        color=Color(0xFFCED9D5),fontSize=12.sp)
                }
                Text("誕生したモンスターは従来の所持一覧・図鑑にも登録。",
                    color=Mint,fontSize=11.sp)
                Text("生まれた数：${pet.bornCount}",color=Cream,fontSize=11.sp)
            }
        }
        if(roster.isNotEmpty()) {
            Text("いっしょに暮らすモンスター",color=Cream,fontWeight=FontWeight.Bold)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                roster.forEach {m ->
                    FilterChip(selected=m.id==selected?.id,
                        onClick={commit(LifePetRules.choose(pet,m.id))},
                        label={Text(m.species.take(9))})
                }
            }
        }
        Text("LIFEの成長値は選んだ個体ごとに保存。成長段階は外見プレビュー、正式進化は別管理。" +
            "歩数は取得可能な期間のみ集計、報酬の遡及は最大24時間。",
            color=Color(0xFFBECBCB),fontSize=11.sp)
        OutlinedButton(onClick=onOpenOldGame,modifier=Modifier.fillMaxWidth()) {
            Text("従来のゲーム・モンスター工房")
        }
        Spacer(Modifier.height(12.dp))
    }
}
