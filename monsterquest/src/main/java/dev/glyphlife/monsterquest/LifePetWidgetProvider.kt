package dev.glyphlife.monsterquest

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews
import android.graphics.Bitmap
import dev.glyphlife.monsterquest.data.LifePetStorage
import dev.glyphlife.monsterquest.data.MonsterArtworkStore
import dev.glyphlife.monsterquest.data.QuestStorage
import dev.glyphlife.monsterquest.model.LifePetRules
import dev.glyphlife.monsterquest.model.WildMonster
import dev.glyphlife.monsterquest.model.gameArtFamily
import dev.glyphlife.monsterquest.pixel.PixelAssetPipeline

/**
 * Glanceable 2x2 home-screen companion. No background service or step polling.
 * Android's widget host controls periodic refresh; the app also nudges it
 * after meaningful LIFE changes (throttled to protect the UI/sensor path).
 */
class LifePetWidgetProvider:AppWidgetProvider() {
    override fun onUpdate(
        context:Context, manager:AppWidgetManager, appWidgetIds:IntArray
    ) {
        appWidgetIds.forEach{render(context,manager,it)}
    }

    companion object {
        @Volatile private var refreshedAt=0L

        fun refreshAll(context:Context) {
            val clock=SystemClock.elapsedRealtime()
            if(clock-refreshedAt<30_000L)return
            refreshedAt=clock
            val manager=AppWidgetManager.getInstance(context)
            val ids=manager.getAppWidgetIds(
                ComponentName(context,LifePetWidgetProvider::class.java))
            ids.forEach{render(context,manager,it)}
        }

        private fun render(context:Context,manager:AppWidgetManager,widgetId:Int) {
            val view=RemoteViews(context.packageName,R.layout.life_pet_widget)
            val now=System.currentTimeMillis()
            val life=LifePetRules.advance(LifePetStorage(context).load(now),now)
            view.setTextViewText(R.id.life_widget_level,
                "Lv.${life.level}　${life.mood}")
            view.setTextViewText(R.id.life_widget_care,
                "なかよし ${life.friendship}　 おなか ${life.fullness}")
            view.setTextViewText(R.id.life_widget_adventure,
                "${life.steps}歩　　冒険 ${life.expeditions}回")
            runCatching {
                val quest=QuestStorage(context).load()
                val monster=quest.captures.firstOrNull{
                    it.id==life.selectedMonsterId
                } ?: quest.captures.firstOrNull() ?: WildMonster(
                    id=quest.companion.id,
                    species=quest.companion.species,
                    element=quest.companion.element,
                    maxHp=100,attack=10,level=quest.companion.level,
                    artFamily=quest.companion.gameArtFamily())
                view.setTextViewText(R.id.life_widget_name,monster.species)
                val store=MonsterArtworkStore(context)
                val sprite=store.spriteFor(
                    monster.copy(stage=maxOf(monster.stage,life.growthStage).coerceIn(1,3)))
                val raw=PixelAssetPipeline.toBitmap(sprite)
                val bitmap=Bitmap.createScaledBitmap(raw,192,192,false)
                view.setImageViewBitmap(R.id.life_widget_monster,bitmap)
                if(raw!==bitmap)raw.recycle()
            }.onFailure {
                view.setTextViewText(R.id.life_widget_name,"モンスターと暮らそう")
                view.setImageViewResource(R.id.life_widget_monster,R.mipmap.ic_launcher)
            }
            val intent=Intent(context,MonsterQuestActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi=PendingIntent.getActivity(context,widgetId,intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            view.setOnClickPendingIntent(R.id.life_widget_root,pi)
            manager.updateAppWidget(widgetId,view)
        }
    }
}
