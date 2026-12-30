package dev.glyphlife.monsterquest.pixel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LightingColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import dev.glyphlife.monsterquest.R

/**
 * Renders one dungeon floor to a single bitmap with the approved
 * HD tile art (v3.2): floor / terrain / wall textures sampled in
 * continuous world coordinates (no per-tile pasting, so no grid
 * seams), the wall mass as one silhouette from the whole layout
 * (blurred mask + periodic-noise threshold: convex and concave
 * corners round off alike, 1-tile walls stay readable), soft wall
 * shadow and bevel, generated stairs / prop / light overlays.
 *
 * Rendered once per floor and cached by the caller; each frame
 * only crops the visible window out of the bitmap. Decoded tile
 * bitmaps are cached process-wide and never decoded per frame.
 * Lighting (distance darkening) is a separate radial overlay in
 * the UI so it can follow the player.
 */
object HdDungeonRenderer {

    const val CELL = HdTilesLogic.CELL

    private val bitmapCache = mutableMapOf<Int, Bitmap>()

    /** Cached decoded tile bitmap for a drawable resource. */
    fun tileBitmap(context: Context, resId: Int): Bitmap =
        bitmapCache.getOrPut(resId) {
            val opts = BitmapFactory.Options().apply { inScaled = false }
            BitmapFactory.decodeResource(context.resources, resId, opts)
        }

    /** Drawable for an area tile kind ("floor0", "wall", ...). */
    fun areaRes(area: String, kind: String): Int =
        when (HdTilesLogic.areaKey(area) to kind) {
            "cave" to "floor0" -> R.drawable.mq_hd_cave_floor0
            "cave" to "floor1" -> R.drawable.mq_hd_cave_floor1
            "cave" to "terrain" -> R.drawable.mq_hd_cave_terrain
            "cave" to "stairs" -> R.drawable.mq_hd_cave_stairs
            "cave" to "wall" -> R.drawable.mq_hd_cave_wall
            "cave" to "prop" -> R.drawable.mq_hd_cave_prop
            "cave" to "light" -> R.drawable.mq_hd_cave_light
            "forest" to "floor0" -> R.drawable.mq_hd_forest_floor0
            "forest" to "floor1" -> R.drawable.mq_hd_forest_floor1
            "forest" to "terrain" -> R.drawable.mq_hd_forest_terrain
            "forest" to "stairs" -> R.drawable.mq_hd_forest_stairs
            "forest" to "wall" -> R.drawable.mq_hd_forest_wall
            "forest" to "prop" -> R.drawable.mq_hd_forest_prop
            "forest" to "light" -> R.drawable.mq_hd_forest_light
            "ocean" to "floor0" -> R.drawable.mq_hd_ocean_floor0
            "ocean" to "floor1" -> R.drawable.mq_hd_ocean_floor1
            "ocean" to "terrain" -> R.drawable.mq_hd_ocean_terrain
            "ocean" to "stairs" -> R.drawable.mq_hd_ocean_stairs
            "ocean" to "wall" -> R.drawable.mq_hd_ocean_wall
            "ocean" to "prop" -> R.drawable.mq_hd_ocean_prop
            "ocean" to "light" -> R.drawable.mq_hd_ocean_light
            "volcano" to "floor0" -> R.drawable.mq_hd_volcano_floor0
            "volcano" to "floor1" -> R.drawable.mq_hd_volcano_floor1
            "volcano" to "terrain" -> R.drawable.mq_hd_volcano_terrain
            "volcano" to "stairs" -> R.drawable.mq_hd_volcano_stairs
            "volcano" to "wall" -> R.drawable.mq_hd_volcano_wall
            "volcano" to "prop" -> R.drawable.mq_hd_volcano_prop
            "volcano" to "light" -> R.drawable.mq_hd_volcano_light
            else -> R.drawable.mq_hd_cave_floor0
        }

    val vaultRes: Int get() = R.drawable.mq_hd_vault
    val trapRes: Int get() = R.drawable.mq_hd_trap
    val breakableRes: Int get() = R.drawable.mq_hd_breakable
    val chestRes: Int get() = R.drawable.mq_hd_chest

    private fun shaderPaint(
        bmp: Bitmap, mirror: Boolean, offsetX: Float, offsetY: Float
    ): Paint {
        val mode = if (mirror) Shader.TileMode.MIRROR
            else Shader.TileMode.REPEAT
        val shader = BitmapShader(bmp, mode, mode)
        val scale = HdTilesLogic.TEX_PERIOD.toFloat() / bmp.width
        val m = Matrix()
        m.setScale(scale, scale)
        m.postTranslate(-offsetX, -offsetY)
        shader.setLocalMatrix(m)
        return Paint().apply {
            this.shader = shader
            isFilterBitmap = true
            isAntiAlias = true
        }
    }

    /**
     * Whole-floor bitmap, (grid width x height) * [CELL] pixels.
     * [terrain] holds terrain cell codes (y * width + x); its art
     * is the area terrain texture (lava / water), feather-blended
     * into the floor like the mock.
     */
    fun renderMap(
        context: Context, grid: List<String>, area: String,
        depth: Int, terrain: Set<Int>
    ): Bitmap {
        val h = grid.size
        val w = if (h == 0) 0 else grid[0].length
        val outW = w * CELL
        val outH = h * CELL
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val seed = HdTilesLogic.floorSeed(grid, area, depth)
        fun tex(kind: String) = tileBitmap(context, areaRes(area, kind))

        // Floor: continuous mirror-repeat texture, then soft
        // floor-variant patches (also continuous) over it.
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(),
            shaderPaint(tex("floor0"), mirror = true, 0f, 0f))
        run {
            val layer = canvas.saveLayer(0f, 0f, outW.toFloat(),
                outH.toFloat(), null)
            canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(),
                shaderPaint(tex("floor1"), mirror = true, 91f, 37f))
            val mask = Paint().apply {
                color = Color.WHITE
                alpha = 110
                maskFilter = BlurMaskFilter(46f, BlurMaskFilter.Blur.NORMAL)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            for (p in HdTilesLogic.patches(seed, w, h)) {
                canvas.drawOval(RectF(p.cx - p.rx, p.cy - p.ry,
                    p.cx + p.rx, p.cy + p.ry), mask)
            }
            canvas.restoreToCount(layer)
        }

        // Terrain: continuous texture clipped to feathered
        // rounded cell blobs.
        if (terrain.isNotEmpty()) {
            val layer = canvas.saveLayer(0f, 0f, outW.toFloat(),
                outH.toFloat(), null)
            canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(),
                shaderPaint(tex("terrain"), mirror = true, 53f, 29f))
            val mask = Paint().apply {
                color = Color.WHITE
                maskFilter = BlurMaskFilter(13f, BlurMaskFilter.Blur.NORMAL)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            for (code in terrain) {
                val x = code % w; val y = code / w
                canvas.drawRoundRect(
                    RectF(x * CELL - 6f, y * CELL - 6f,
                        (x + 1) * CELL + 6f, (y + 1) * CELL + 6f),
                    44f, 44f, mask)
            }
            canvas.restoreToCount(layer)
        }

        // Wall silhouette + bevel at half resolution.
        val half = CELL / 2
        val maskBmp = Bitmap.createBitmap(w * half, h * half,
            Bitmap.Config.ARGB_8888)
        run {
            val mc = Canvas(maskBmp)
            val white = Paint().apply { color = Color.WHITE }
            for (y in 0 until h) for (x in 0 until w) {
                if (grid[y][x] == '#') {
                    mc.drawRect(x * half.toFloat(), y * half.toFloat(),
                        (x + 1) * half.toFloat(), (y + 1) * half.toFloat(),
                        white)
                }
            }
        }
        val blurred = Bitmap.createBitmap(w * half, h * half,
            Bitmap.Config.ARGB_8888)
        Canvas(blurred).drawBitmap(maskBmp, 0f, 0f, Paint().apply {
            maskFilter = BlurMaskFilter(15f, BlurMaskFilter.Blur.NORMAL)
        })
        maskBmp.recycle()
        val mw = w * half; val mh = h * half
        val field = IntArray(mw * mh)
        blurred.getPixels(field, 0, mw, 0, 0, mw, mh)
        blurred.recycle()
        val wallPx = IntArray(mw * mh)
        for (y in 0 until mh) {
            for (x in 0 until mw) {
                val i = y * mw + x
                val f = (field[i] ushr 24) / 255f
                if (f <= 0.01f) continue
                val noise = HdTilesLogic.noiseAt(x * 2, y * 2)
                val alpha = HdTilesLogic.wallAlpha(f, noise)
                if (alpha <= 0f) continue
                val fUp = if (y > 0) (field[i - mw] ushr 24) / 255f else f
                val fDown = if (y < mh - 1)
                    (field[i + mw] ushr 24) / 255f else f
                val bevel = HdTilesLogic.wallBevel(
                    f, noise, (fDown - fUp) / 2f)
                val g = (bevel * 255f).toInt().coerceIn(0, 255)
                val a = (alpha * 255f).toInt().coerceIn(0, 255)
                wallPx[i] = (a shl 24) or (g shl 16) or (g shl 8) or g
            }
        }
        val wallMask = Bitmap.createBitmap(wallPx, mw, mh,
            Bitmap.Config.ARGB_8888)
        val fullRect = Rect(0, 0, outW, outH)

        // Soft shadow the wall mass casts onto the floor.
        canvas.drawBitmap(wallMask, null,
            Rect(0, 12, outW, outH + 12), Paint().apply {
                alpha = 97
                colorFilter = PorterDuffColorFilter(
                    Color.BLACK, PorterDuff.Mode.SRC_IN)
                maskFilter = BlurMaskFilter(9f, BlurMaskFilter.Blur.NORMAL)
                isFilterBitmap = true
            })

        // Wall fill: continuous plain-repeat texture (no mirror,
        // so no kaleidoscope axes), clipped to the silhouette.
        // Cave walls stain toward dark red with depth, as before.
        run {
            val layer = canvas.saveLayer(0f, 0f, outW.toFloat(),
                outH.toFloat(), null)
            val paint = shaderPaint(tex("wall"), mirror = false, 37f, 91f)
            if (HdTilesLogic.areaKey(area) == "cave" && depth > 1) {
                val t = ((depth - 1) / 9f).coerceIn(0f, 1f)
                val mul = Color.rgb(
                    (255 * (1f - 0.30f * t)).toInt(),
                    (255 * (1f - 0.55f * t)).toInt(),
                    (255 * (1f - 0.55f * t)).toInt())
                paint.colorFilter = LightingColorFilter(mul, 0)
            }
            canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), paint)
            canvas.drawBitmap(wallMask, null, fullRect, Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                isFilterBitmap = true
            })
            canvas.restoreToCount(layer)
        }
        // Bevel shading multiplied over the wall (and feathering
        // slightly onto the floor edge as an outline).
        canvas.drawBitmap(wallMask, null, fullRect, Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
            isFilterBitmap = true
        })
        wallMask.recycle()

        // Stairs and sparse generated props / lights.
        val decor = HdTilesLogic.decorCells(grid, terrain, seed)
        val propBmp = tex("prop")
        val lightBmp = tex("light")
        val stairsBmp = tex("stairs")
        val imgPaint = Paint().apply {
            isFilterBitmap = true
            isAntiAlias = true
        }
        fun drawCell(bmp: Bitmap, x: Int, y: Int, sizeFrac: Float) {
            val s = CELL * sizeFrac
            val left = x * CELL + (CELL - s) / 2f
            val top = y * CELL + CELL - s
            canvas.drawBitmap(bmp, null,
                RectF(left, top, left + s, top + s), imgPaint)
        }
        for (y in 0 until h) for (x in 0 until w) {
            if (grid[y][x] == '>') drawCell(stairsBmp, x, y, 1f)
        }
        for ((code, kind) in decor) {
            val x = code % w; val y = code / w
            when (kind) {
                HdTilesLogic.Decor.PROP -> drawCell(propBmp, x, y, 0.92f)
                HdTilesLogic.Decor.LIGHT -> drawCell(lightBmp, x, y, 0.80f)
            }
        }
        return out
    }
}
