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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import dev.glyphlife.monsterquest.data.LifePetStorage
import dev.glyphlife.monsterquest.data.MonsterArtworkStore
import dev.glyphlife.monsterquest.model.*
import kotlinx.coroutines.delay

/**
 * Low-pressure, idle monster life preview.
 * Opening the app catches up elapsed time. No fake background process.
 */
@Composable
fun LifePetScreen(
    quest: QuestState,
    artwork: MonsterArtworkStore,
    revision: Int,
    visible: Boolean,
    onOpenOldGame: () -> Unit
) {
    val context=LocalContext.current
    val storage=remember {LifePetStorage(context)}
    var pet by remember {mutableStateOf(storage.load(System.currentTimeMillis()))}
    var selectedId by remember {mutableStateOf<String?>(null)}
    val available=quest.captures
    val chosen=available.firstOrNull{it.id==selectedId} ?: available.firstOrNull()
    val subject=chosen ?: remember(quest.companion) {
        WildMonster(id=quest.companion.id,species=quest.companion.species,
            element=quest.companion.element,maxHp=100,attack=10,
            level=quest.companion.level,artFamily=quest.companion.gameArtFamily())
    }
    fun commit(next:LifePetState) {pet=next;storage.save(next)}
    LaunchedEffect(visible) {
        if(visible) {
            commit(LifePetRules.advance(pet,System.currentTimeMillis()))
            while(true) {
                delay(30_000)
                commit(LifePetRules.advance(pet,System.currentTimeMillis()))
            }
        }
    }
    val manager=remember {context.getSystemService(Context.SENSOR_SERVICE) as SensorManager}
    val stepSensor=remember(manager) {manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)}
    var permission by remember {
        mutableStateOf(Build.VERSION.SDK_INT<29 ||
            ContextCompat.checkSelfPermission(context,Manifest.permission.ACTIVITY_RECOGNITION)
                ==PackageManager.PERMISSION_GRANTED)
    }
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permission=it
    }
    DisposableEffect(visible,permission,stepSensor) {
        if(!visible || !permission || stepSensor==null) {
            onDispose {}
        } else {
            val listener=object:SensorEventListener {
                override fun onSensorChanged(event:SensorEvent) {
                    val raw=event.values.firstOrNull()?.toLong() ?: return
                    if(raw>=0) {
                        val next=LifePetRules.stepCounter(pet,raw)
                        if(next!=pet) commit(next)
                    }
                }
                override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int) {}
            }
            manager.registerListener(listener,stepSensor,SensorManager.SENSOR_DELAY_NORMAL)
            onDispose {manager.unregisterListener(listener)}
        }
    }
    Column(Modifier.fillMaxSize().background(Color(0xFF142529))
        .verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text("MONSTER QUEST · LIFE",color=Color(0xFFF0DCA7),
            style=MaterialTheme.typography.titleLarge)
        Text("暮らして、育って、たまに冒険する。",color=Color(0xFFCBDBD7))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Text("Lv.${pet.level}  /  成長期 ${pet.growthStage}",
                color=Color.White)
            Text("素材 ${pet.supplies}",color=Color(0xFFE9C989))
        }
        Box(Modifier.fillMaxWidth().height(260.dp)
            .background(Color(0xFF386452),RoundedCornerShape(15.dp)),
            contentAlignment=Alignment.Center) {
            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                MonsterArtworkView(subject,artwork,revision,Modifier.size(190.dp))
                Text(subject.species,color=Color.White)
            }
        }
        Text(pet.message,color=Color(0xFFFFE4A6),fontSize=13.sp)
        LinearProgressIndicator(progress={pet.fullness/100f},modifier=Modifier.fillMaxWidth())
        Text("おなか ${pet.fullness}%　なかよし ${pet.friendship}%　元気 ${pet.energy}%",
            color=Color.White,fontSize=12.sp)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button(onClick={ commit(LifePetRules.feed(pet)) }){Text("ごはん")}
            Button(onClick={ commit(LifePetRules.pet(pet)) }){Text("なでる")}
        }
        Text("自動冒険 ${pet.expeditions}回　 歩数 ${pet.steps}歩",
            color=Color.White)
        if(stepSensor==null) {
            Text("この端末では歩数センサーが見つかりません。時間育成は使用可能。",
                color=Color(0xFFD2D3D3),fontSize=12.sp)
        } else if(!permission) {
            OutlinedButton(onClick={launcher.launch(Manifest.permission.ACTIVITY_RECOGNITION)}) {
                Text("歩数連携を許可する（任意）")
            }
        } else {
            Text("歩数連携中：許可後のセンサー増分を記録。過去の歩数は取得しません。",
                color=Color(0xFFBED8CC),fontSize=11.sp)
        }
        if(available.isNotEmpty()){
            Text("一緒に暮らすモンスターを選ぶ",color=Color.White)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                available.take(3).forEach {m ->
                    OutlinedButton(onClick={selectedId=m.id}) {
                        Text(m.species.take(7),fontSize=11.sp)
                    }
                }
            }
        }
        Text("オフライン経過時間は次回起動時に反映（上限24時間）。歩数の権限は任意。",
            color=Color(0xFFBEC9C8),fontSize=11.sp)
        Text("試作：育成・素材はLIFE専用保存。進化・遺伝・Glyph同期は未接続。",
            color=Color(0xFFBEC9C8),fontSize=11.sp)
        OutlinedButton(onClick=onOpenOldGame,modifier=Modifier.fillMaxWidth()) {
            Text("従来のゲーム・モンスター工房を開く")
        }
    }
}
