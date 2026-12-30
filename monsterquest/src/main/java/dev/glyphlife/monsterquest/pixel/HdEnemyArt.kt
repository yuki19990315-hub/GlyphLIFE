package dev.glyphlife.monsterquest.pixel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import dev.glyphlife.monsterquest.R
import kotlin.math.cos
import kotlin.math.sin

/**
 * HD enemy sprites (2026-12-30): generated painterly pixel art at
 * 256px matching the HD dungeon tiles, replacing the 48px
 * [EnemyArt] display. EnemyArt/DotomataArt remain as fallback for
 * species without HD art. Idle/attack/hit/down are runtime
 * transforms of the single base sprite, as before.
 */
object HdEnemyArt {
    const val SIZE = 256

    /** Species name -> asset stem (drawable mq_hd_enemy_<stem>). */
    val SPECIES_EN: Map<String, String> = mapOf(
        "ネコ" to "cat", "イヌ" to "dog", "ウサギ" to "rabbit",
        "クマ" to "bear", "トラ" to "tiger", "オオカミ" to "wolf",
        "キツネ" to "fox", "ゾウ" to "elephant", "パンダ" to "panda",
        "コアラ" to "koala", "ペンギン" to "penguin",
        "アザラシ" to "seal", "カメ" to "turtle", "タコ" to "octopus",
        "サメ" to "shark", "フクロウ" to "owl", "カラス" to "crow",
        "ワシ" to "eagle", "ヘビ" to "snake", "カエル" to "frog",
        "チョウ" to "butterfly", "ハチ" to "bee",
        "カブトムシ" to "beetle", "クモ" to "spider",
        "サソリ" to "scorpion", "コウモリ" to "bat",
        "つるぎ" to "sword", "カタナ" to "katana",
        "ダガー" to "dagger", "やり" to "spear", "おの" to "axe",
        "ハンマー" to "hammer", "たて" to "shield", "ゆみ" to "bow",
        "ブーメラン" to "boomerang", "まほうのホウキ" to "broom",
        "ランタン" to "lantern", "まどうしょ" to "grimoire",
        "サボテン" to "cactus", "ヒマワリ" to "sunflower",
        "チューリップ" to "tulip", "キノコ" to "mushroom",
        "バラ" to "rose", "タケノコ" to "bamboo",
        "カボチャ" to "pumpkin", "モモ" to "peach",
        "スライム" to "slime", "ゆうれい" to "ghost",
        "ロボット" to "robot", "ユニコーン" to "unicorn",
        "ゴーレムキング" to "golem_king",
        "マンドラキング" to "mandrake_king", "クラーケン" to "kraken",
        "マグマキング" to "magma_king", "深淵の王" to "abyss_king"
    )

    fun has(species: String): Boolean =
        SPECIES_EN.containsKey(species.removePrefix("ボス"))

    fun frameCount(species: String, motion: String): Int =
        if (has(species)) EnemyArt.frameCount(species, motion) else 0

    private fun resId(en: String): Int = when (en) {
        "cat" -> R.drawable.mq_hd_enemy_cat
        "dog" -> R.drawable.mq_hd_enemy_dog
        "rabbit" -> R.drawable.mq_hd_enemy_rabbit
        "bear" -> R.drawable.mq_hd_enemy_bear
        "tiger" -> R.drawable.mq_hd_enemy_tiger
        "wolf" -> R.drawable.mq_hd_enemy_wolf
        "fox" -> R.drawable.mq_hd_enemy_fox
        "elephant" -> R.drawable.mq_hd_enemy_elephant
        "panda" -> R.drawable.mq_hd_enemy_panda
        "koala" -> R.drawable.mq_hd_enemy_koala
        "penguin" -> R.drawable.mq_hd_enemy_penguin
        "seal" -> R.drawable.mq_hd_enemy_seal
        "turtle" -> R.drawable.mq_hd_enemy_turtle
        "octopus" -> R.drawable.mq_hd_enemy_octopus
        "shark" -> R.drawable.mq_hd_enemy_shark
        "owl" -> R.drawable.mq_hd_enemy_owl
        "crow" -> R.drawable.mq_hd_enemy_crow
        "eagle" -> R.drawable.mq_hd_enemy_eagle
        "snake" -> R.drawable.mq_hd_enemy_snake
        "frog" -> R.drawable.mq_hd_enemy_frog
        "butterfly" -> R.drawable.mq_hd_enemy_butterfly
        "bee" -> R.drawable.mq_hd_enemy_bee
        "beetle" -> R.drawable.mq_hd_enemy_beetle
        "spider" -> R.drawable.mq_hd_enemy_spider
        "scorpion" -> R.drawable.mq_hd_enemy_scorpion
        "bat" -> R.drawable.mq_hd_enemy_bat
        "sword" -> R.drawable.mq_hd_enemy_sword
        "katana" -> R.drawable.mq_hd_enemy_katana
        "dagger" -> R.drawable.mq_hd_enemy_dagger
        "spear" -> R.drawable.mq_hd_enemy_spear
        "axe" -> R.drawable.mq_hd_enemy_axe
        "hammer" -> R.drawable.mq_hd_enemy_hammer
        "shield" -> R.drawable.mq_hd_enemy_shield
        "bow" -> R.drawable.mq_hd_enemy_bow
        "boomerang" -> R.drawable.mq_hd_enemy_boomerang
        "broom" -> R.drawable.mq_hd_enemy_broom
        "lantern" -> R.drawable.mq_hd_enemy_lantern
        "grimoire" -> R.drawable.mq_hd_enemy_grimoire
        "cactus" -> R.drawable.mq_hd_enemy_cactus
        "sunflower" -> R.drawable.mq_hd_enemy_sunflower
        "tulip" -> R.drawable.mq_hd_enemy_tulip
        "mushroom" -> R.drawable.mq_hd_enemy_mushroom
        "rose" -> R.drawable.mq_hd_enemy_rose
        "bamboo" -> R.drawable.mq_hd_enemy_bamboo
        "pumpkin" -> R.drawable.mq_hd_enemy_pumpkin
        "peach" -> R.drawable.mq_hd_enemy_peach
        "slime" -> R.drawable.mq_hd_enemy_slime
        "ghost" -> R.drawable.mq_hd_enemy_ghost
        "robot" -> R.drawable.mq_hd_enemy_robot
        "unicorn" -> R.drawable.mq_hd_enemy_unicorn
        "golem_king" -> R.drawable.mq_hd_enemy_golem_king
        "mandrake_king" -> R.drawable.mq_hd_enemy_mandrake_king
        "kraken" -> R.drawable.mq_hd_enemy_kraken
        "magma_king" -> R.drawable.mq_hd_enemy_magma_king
        "abyss_king" -> R.drawable.mq_hd_enemy_abyss_king
        else -> 0
    }

    private val cache = mutableMapOf<String, Bitmap>()

    private fun base(context: Context, en: String): Bitmap? =
        cache.getOrPut(en) {
            val opts = BitmapFactory.Options().apply { inScaled = false }
            BitmapFactory.decodeResource(
                context.resources, resId(en), opts)
                ?: return null
        }

    /** Motion offsets in 256px space, mirroring EnemyArt. */
    fun motionTransform(motion: String, frame: Int):
        FloatArray {
        val f = frame.coerceAtLeast(0)
        var dx = 0f; var dy = 0f; var scaleY = 1f
        var flash = 0f; var darken = 0f
        when (motion) {
            "idle" -> {
                dy = floatArrayOf(0f, -3f, -6f, -3f)[f % 4]
                if (f % 4 == 2) scaleY = 0.98f
            }
            "attack" -> dx =
                floatArrayOf(0f, -6f, -16f, -26f, -10f, 0f)[f % 6]
            "hit" -> {
                dx = if (f % 2 == 0) 10f else 4f
                flash = if (f % 2 == 0) 0.65f else 0.3f
            }
            "down" -> { dy = 22f; scaleY = 0.78f; darken = 0.55f }
        }
        return floatArrayOf(dx, dy, scaleY, flash, darken)
    }

    private fun hueRotateMatrix(degrees: Float): ColorMatrix {
        val rad = Math.toRadians(degrees.toDouble())
        val c = cos(rad).toFloat(); val s = sin(rad).toFloat()
        // Standard hue-rotation matrix (luminance weights).
        return ColorMatrix(floatArrayOf(
            0.213f + c * 0.787f - s * 0.213f,
            0.715f - c * 0.715f - s * 0.715f,
            0.072f - c * 0.072f + s * 0.928f, 0f, 0f,
            0.213f - c * 0.213f + s * 0.143f,
            0.715f + c * 0.285f + s * 0.140f,
            0.072f - c * 0.072f - s * 0.283f, 0f, 0f,
            0.213f - c * 0.213f - s * 0.787f,
            0.715f - c * 0.715f + s * 0.715f,
            0.072f + c * 0.928f + s * 0.072f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        ))
    }

    /**
     * One HD frame as a 256x256 bitmap, or null without HD art.
     * [mirror] flips horizontally (RIGHT direction); [rare] applies
     * the +120 degree shiny hue rotation; [shadeLevel] darkens for
     * dark floors (1 = 0.72x, 2 = 0.48x).
     */
    fun bitmap(
        context: Context, species: String, motion: String,
        frame: Int, mirror: Boolean, rare: Boolean,
        shadeLevel: Int
    ): Bitmap? {
        val en = SPECIES_EN[species.removePrefix("ボス")] ?: return null
        val src = base(context, en) ?: return null
        val (dx, dy, scaleY, flash, darken) =
            motionTransform(motion, frame)
        val out = Bitmap.createBitmap(SIZE, SIZE,
            Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val m = Matrix()
        if (mirror) {
            m.postScale(-1f, 1f)
            m.postTranslate(SIZE.toFloat(), 0f)
        }
        m.postScale(1f, scaleY, SIZE / 2f, SIZE.toFloat())
        m.postTranslate(if (mirror) -dx else dx, dy)
        val paint = Paint().apply {
            isFilterBitmap = true
            isAntiAlias = true
            val cm = ColorMatrix()
            if (rare) cm.postConcat(hueRotateMatrix(120f))
            val shade = when {
                darken > 0f -> 1f - darken
                shadeLevel >= 2 -> 0.48f
                shadeLevel == 1 -> 0.72f
                else -> 1f
            }
            if (shade != 1f) cm.postConcat(ColorMatrix(floatArrayOf(
                shade, 0f, 0f, 0f, 0f,
                0f, shade, 0f, 0f, 0f,
                0f, 0f, shade, 0f, 0f,
                0f, 0f, 0f, 1f, 0f)))
            if (flash > 0f) {
                val k = 1f - flash; val add = 255f * flash
                cm.postConcat(ColorMatrix(floatArrayOf(
                    k, 0f, 0f, 0f, add,
                    0f, k, 0f, 0f, add,
                    0f, 0f, k, 0f, add,
                    0f, 0f, 0f, 1f, 0f)))
            }
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(src, m, paint)
        return out
    }
}
