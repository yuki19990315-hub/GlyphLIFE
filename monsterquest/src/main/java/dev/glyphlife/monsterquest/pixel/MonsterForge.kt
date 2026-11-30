package dev.glyphlife.monsterquest.pixel

import dev.glyphlife.monsterquest.model.SpeciesCatalog
import dev.glyphlife.monsterquest.model.WildMonster
import kotlin.math.abs
import kotlin.random.Random

/** Original sprite forge for the 50-species catalogue. Every
 * species gets its OWN 64x64 art: a body-plan silhouette drawn
 * from its model (animal / weapon / plant), then monster-ified —
 * horns, extra eyes, fangs, crystals, flame tails, back spikes,
 * patterns — with an element palette, two-tone shading and a dark
 * outline pass. Deterministic per species name, so a species
 * always looks like itself. No existing art assets are used. */
object MonsterForge {
    private const val W = 64

    private class Pal(
        val base: Int, val dark: Int, val light: Int,
        val accent: Int, val belly: Int
    )

    private fun pal(element: String): Pal = when (element) {
        "火" -> Pal(0xFFD96C33.toInt(), 0xFF8F3B1D.toInt(),
            0xFFF2A65A.toInt(), 0xFFFFD23F.toInt(), 0xFFF7DCAE.toInt())
        "水" -> Pal(0xFF4A90C2.toInt(), 0xFF2C5F86.toInt(),
            0xFF8FC7E8.toInt(), 0xFF7FE7D2.toInt(), 0xFFD8F0F7.toInt())
        "雷" -> Pal(0xFFE3B93B.toInt(), 0xFF9A7B1E.toInt(),
            0xFFF7DE6B.toInt(), 0xFFFFF6C9.toInt(), 0xFFFBF3C0.toInt())
        "闇" -> Pal(0xFF6E5A9E.toInt(), 0xFF40335F.toInt(),
            0xFF9D8AC7.toInt(), 0xFFE05A8A.toInt(), 0xFFCFC4E8.toInt())
        "光" -> Pal(0xFFE8DCC0.toInt(), 0xFFA89878.toInt(),
            0xFFFFF6DC.toInt(), 0xFFF2B33D.toInt(), 0xFFFFFFFF.toInt())
        else -> Pal(0xFF58A34C.toInt(), 0xFF2F6B33.toInt(),
            0xFF9BD17C.toInt(), 0xFFE86A8A.toInt(), 0xFFDDE8B0.toInt())
    }

    private val OBJECT_SPECIES = setOf("つるぎ", "カタナ", "ダガー",
        "たて", "ゆみ", "まどうしょ", "ランタン", "まほうのホウキ",
        "おの", "ハンマー", "ブーメラン", "やり")
    private val OUTLINE = 0xFF1E1A24.toInt()
    private val WHITE = 0xFFFFFFFF.toInt()
    private val EYE = 0xFF14100E.toInt()

    private class Canvas {
        val data = IntArray(W * W)
        fun set(x: Int, y: Int, c: Int) {
            if (x in 0 until W && y in 0 until W) data[y * W + x] = c
        }
        fun get(x: Int, y: Int): Int =
            if (x in 0 until W && y in 0 until W) data[y * W + x] else 0
        fun ellipse(cx: Int, cy: Int, rx: Int, ry: Int, c: Int) {
            if (rx < 1 || ry < 1) return
            for (y in cy - ry..cy + ry) for (x in cx - rx..cx + rx) {
                val dx = x - cx; val dy = y - cy
                if (dx * dx * ry * ry + dy * dy * rx * rx <= rx * rx * ry * ry)
                    set(x, y, c)
            }
        }
        fun rect(x0: Int, y0: Int, x1: Int, y1: Int, c: Int) {
            for (y in y0..y1) for (x in x0..x1) set(x, y, c)
        }
        fun tri(x0: Int, y0: Int, x1: Int, y1: Int, x2: Int, y2: Int,
            c: Int) {
            val minX = minOf(x0, x1, x2); val maxX = maxOf(x0, x1, x2)
            val minY = minOf(y0, y1, y2); val maxY = maxOf(y0, y1, y2)
            fun sign(px: Int, py: Int, ax: Int, ay: Int, bx: Int,
                by: Int) = (px - bx) * (ay - by) - (ax - bx) * (py - by)
            for (y in minY..maxY) for (x in minX..maxX) {
                val d1 = sign(x, y, x0, y0, x1, y1)
                val d2 = sign(x, y, x1, y1, x2, y2)
                val d3 = sign(x, y, x2, y2, x0, y0)
                val neg = d1 < 0 || d2 < 0 || d3 < 0
                val pos = d1 > 0 || d2 > 0 || d3 > 0
                if (!(neg && pos)) set(x, y, c)
            }
        }
        fun thickLine(x0: Int, y0: Int, x1: Int, y1: Int, r: Int,
            c: Int) {
            val steps = maxOf(abs(x1 - x0), abs(y1 - y0), 1)
            for (i in 0..steps) {
                val x = x0 + (x1 - x0) * i / steps
                val y = y0 + (y1 - y0) * i / steps
                ellipse(x, y, r, r, c)
            }
        }
        /** Positional shading (light from above: base pixels near
         * the top of the silhouette lighten, near the bottom they
         * darken), then a dark outline around every opaque region. */
        fun finish(p: Pal) {
            var yMin = W; var yMax = -1
            for (y in 0 until W) for (x in 0 until W)
                if (data[y * W + x] != 0) {
                    if (y < yMin) yMin = y; if (y > yMax) yMax = y
                }
            if (yMax > yMin) {
                val span = (yMax - yMin).toFloat()
                for (y in yMin..yMax) for (x in 0 until W) {
                    val i = y * W + x
                    if (data[i] != p.base) continue
                    val t = (y - yMin) / span
                    data[i] = when {
                        t < 0.30f -> p.light
                        t > 0.74f -> p.dark
                        else -> p.base
                    }
                }
            }
            val src = data.copyOf()
            for (y in 0 until W) for (x in 0 until W) {
                if (src[y * W + x] != 0) continue
                val near = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
                    .any { (dx, dy) ->
                        val nx = x + dx; val ny = y + dy
                        nx in 0 until W && ny in 0 until W &&
                            src[ny * W + nx] != 0
                    }
                if (near) data[y * W + x] = OUTLINE
            }
        }
    }

    fun generate(monster: WildMonster): PixelSprite {
        val def = SpeciesCatalog.all.firstOrNull {
            it.name == monster.species.removePrefix("ボス")
        }
        val p = pal(monster.element)
        val rng = Random(monster.species.hashCode() * 31 +
            monster.element.hashCode())
        val cv = Canvas()
        val plainName = monster.species.removePrefix("ボス")
        if (plainName in OBJECT_SPECIES) {
            // Living weapons/tools: the object itself is the monster.
            speciesExtras(cv, p, plainName, rng)
            cv.finish(p)
            return PixelSprite.fromArgb(W, W, cv.data)
        }
        val body = def?.body ?: MonsterBodyType.BIPED
        when (body) {
            MonsterBodyType.BEAST -> quadruped(cv, p, rng)
            MonsterBodyType.AVIAN -> avian(cv, p, rng)
            MonsterBodyType.AQUATIC -> aquatic(cv, p, rng)
            MonsterBodyType.SERPENT -> serpent(cv, p, rng)
            MonsterBodyType.INSECTOID -> insect(cv, p, rng)
            MonsterBodyType.DRAGON -> dragon(cv, p, rng)
            MonsterBodyType.GOLEM -> golem(cv, p, rng)
            MonsterBodyType.MECHA -> mecha(cv, p, rng)
            MonsterBodyType.SPIRIT -> spirit(cv, p, rng)
            MonsterBodyType.BIPED -> biped(cv, p, rng)
        }
        speciesExtras(cv, p, monster.species.removePrefix("ボス"), rng)
        monsterTraits(cv, p, monster, rng)
        cv.finish(p)
        return PixelSprite.fromArgb(W, W, cv.data)
    }

    // ---------- body plans ----------
    private fun quadruped(cv: Canvas, p: Pal, rng: Random) {
        // tail (behind body)
        cv.thickLine(17, 34, 10, 24, 3, p.dark)
        cv.ellipse(9, 22, 4, 5, p.accent)
        // legs
        cv.rect(22, 44, 26, 54, p.dark); cv.rect(38, 44, 42, 54, p.dark)
        cv.rect(27, 44, 30, 52, p.base); cv.rect(43, 44, 46, 52, p.base)
        // body + head
        cv.ellipse(32, 38, 17, 11, p.base)
        cv.ellipse(30, 43, 13, 6, p.belly)
        cv.ellipse(48, 28, 12, 10, p.base)
        cv.ellipse(53, 33, 7, 5, p.belly) // muzzle
        // ears
        cv.tri(42, 22, 46, 12, 49, 21, p.base)
        cv.tri(50, 21, 55, 12, 57, 22, p.base)
        eyes(cv, 46, 26, 54, 26, big = true)
        cv.set(58, 32, EYE); cv.set(59, 32, EYE) // nose
        fang(cv, 54, 37)
    }

    private fun avian(cv: Canvas, p: Pal, rng: Random) {
        cv.tri(24, 52, 32, 44, 40, 52, p.dark) // tail feathers
        cv.tri(26, 54, 32, 46, 38, 54, p.accent)
        cv.ellipse(17, 36, 7, 12, p.dark) // wings
        cv.ellipse(47, 36, 7, 12, p.dark)
        cv.ellipse(32, 40, 13, 12, p.base)
        cv.ellipse(32, 44, 8, 7, p.belly)
        cv.ellipse(32, 22, 11, 10, p.base)
        cv.tri(28, 16, 32, 8, 36, 16, p.accent) // crest
        cv.tri(28, 30, 36, 30, 32, 35, p.accent) // beak
        eyes(cv, 27, 21, 37, 21, big = true)
        cv.rect(28, 52, 30, 56, p.accent); cv.rect(34, 52, 36, 56, p.accent)
    }

    private fun aquatic(cv: Canvas, p: Pal, rng: Random) {
        cv.tri(14, 34, 4, 24, 4, 44, p.dark) // tail fin
        cv.tri(30, 24, 38, 14, 42, 25, p.accent) // dorsal fin
        cv.ellipse(34, 35, 19, 11, p.base)
        cv.ellipse(36, 39, 13, 6, p.belly)
        cv.tri(34, 42, 42, 48, 30, 47, p.dark) // side fin
        for (i in 0..2) cv.thickLine(44 - i * 3, 28, 44 - i * 3, 42, 1, p.dark)
        eyes(cv, 46, 32, 46, 32, big = true)
        fang(cv, 50, 40); fang(cv, 46, 41)
    }

    private fun serpent(cv: Canvas, p: Pal, rng: Random) {
        var x = 14; var y = 50
        val pts = listOf(14 to 50, 26 to 44, 20 to 36, 32 to 30, 40 to 24)
        for (i in 0 until pts.size - 1)
            cv.thickLine(pts[i].first, pts[i].second,
                pts[i + 1].first, pts[i + 1].second, 5, p.base)
        cv.thickLine(pts[0].first, pts[0].second,
            pts[1].first, pts[1].second, 5, p.base)
        cv.ellipse(43, 21, 9, 8, p.base)
        cv.ellipse(45, 25, 6, 4, p.belly)
        cv.tri(38, 15, 41, 7, 44, 14, p.dark) // horn
        cv.thickLine(51, 26, 57, 29, 1, p.accent) // tongue
        cv.thickLine(51, 26, 57, 23, 1, p.accent)
        eyes(cv, 41, 19, 48, 19, big = false)
        // belly bands
        for ((bx, by) in listOf(18 to 46, 24 to 38, 30 to 31))
            cv.ellipse(bx, by, 4, 3, p.belly)
        x = 0; y = 0
    }

    private fun insect(cv: Canvas, p: Pal, rng: Random) {
        for (leg in 0..2) {
            cv.thickLine(24, 40 + leg * 4, 12, 46 + leg * 5, 1, p.dark)
            cv.thickLine(40, 40 + leg * 4, 52, 46 + leg * 5, 1, p.dark)
        }
        cv.ellipse(32, 30, 12, 10, p.light) // wings
        cv.ellipse(32, 44, 11, 10, p.dark) // abdomen
        cv.ellipse(32, 44, 8, 7, p.base)
        cv.ellipse(32, 31, 9, 8, p.base) // thorax/head
        cv.thickLine(27, 24, 20, 14, 1, p.dark) // antennae
        cv.thickLine(37, 24, 44, 14, 1, p.dark)
        cv.ellipse(20, 13, 2, 2, p.accent); cv.ellipse(44, 13, 2, 2, p.accent)
        eyes(cv, 28, 30, 36, 30, big = true)
        cv.tri(30, 52, 34, 52, 32, 58, p.accent) // stinger
    }

    private fun dragon(cv: Canvas, p: Pal, rng: Random) {
        cv.thickLine(16, 42, 7, 50, 3, p.dark) // tail
        cv.tri(7, 50, 3, 43, 12, 45, p.accent)
        cv.ellipse(20, 26, 8, 11, p.dark) // wing
        cv.tri(14, 16, 24, 10, 26, 24, p.dark)
        cv.rect(24, 42, 28, 52, p.dark); cv.rect(38, 42, 42, 52, p.dark)
        cv.ellipse(33, 37, 15, 11, p.base)
        cv.ellipse(32, 42, 10, 6, p.belly)
        cv.ellipse(46, 27, 9, 8, p.base)
        cv.ellipse(50, 31, 5, 4, p.belly)
        cv.tri(41, 21, 43, 12, 47, 20, p.accent) // horns
        cv.tri(48, 20, 52, 12, 54, 21, p.accent)
        for (i in 0..2) cv.ellipse(28 + i * 5, 27, 2, 3, p.dark) // back spikes
        eyes(cv, 45, 25, 51, 25, big = false)
        fang(cv, 51, 34)
        cv.set(54, 30, EYE)
    }

    private fun golem(cv: Canvas, p: Pal, rng: Random) {
        cv.rect(14, 30, 21, 46, p.dark) // arms
        cv.rect(43, 30, 50, 46, p.dark)
        cv.ellipse(17, 48, 5, 4, p.dark); cv.ellipse(47, 48, 5, 4, p.dark)
        cv.rect(24, 46, 30, 55, p.dark); cv.rect(34, 46, 40, 55, p.dark)
        cv.ellipse(32, 37, 14, 13, p.base)
        cv.ellipse(32, 41, 9, 7, p.belly)
        cv.ellipse(32, 20, 10, 8, p.base)
        // cracks
        cv.thickLine(26, 34, 30, 40, 1, p.dark)
        cv.thickLine(38, 30, 35, 37, 1, p.dark)
        cv.ellipse(32, 13, 3, 3, p.accent) // core gem on head
        eyes(cv, 28, 20, 36, 20, big = false, glow = true)
        cv.rect(27, 26, 37, 27, p.dark) // mouth seam
    }

    private fun mecha(cv: Canvas, p: Pal, rng: Random) {
        cv.rect(22, 46, 29, 55, p.dark); cv.rect(35, 46, 42, 55, p.dark)
        cv.rect(13, 28, 19, 44, p.dark); cv.rect(45, 28, 51, 44, p.dark)
        cv.rect(20, 26, 44, 47, p.base)
        cv.rect(20, 26, 44, 30, p.dark)
        cv.ellipse(32, 38, 5, 5, p.accent) // core
        cv.rect(23, 12, 41, 26, p.base)
        cv.thickLine(32, 12, 32, 5, 1, p.dark)
        cv.ellipse(32, 4, 2, 2, p.accent)
        cv.rect(26, 18, 38, 21, EYE) // visor
        cv.rect(28, 19, 30, 20, p.accent); cv.rect(34, 19, 36, 20, p.accent)
        for (i in 0..2) cv.set(24 + i * 8, 33, p.dark) // vents
    }

    private fun spirit(cv: Canvas, p: Pal, rng: Random) {
        cv.ellipse(32, 36, 15, 16, p.base)
        cv.ellipse(27, 28, 8, 8, p.light)
        // wavy bottom
        for (i in 0..4) cv.ellipse(20 + i * 6, 51, 3, 3, p.base)
        cv.tri(28, 21, 32, 10, 37, 20, p.accent) // flame tuft
        cv.ellipse(32, 42, 8, 6, p.belly)
        eyes(cv, 27, 34, 37, 34, big = true)
        cv.ellipse(32, 42, 3, 2, EYE) // small mouth
        cv.ellipse(21, 39, 3, 2, p.accent) // blush marks
        cv.ellipse(43, 39, 3, 2, p.accent)
    }

    private fun biped(cv: Canvas, p: Pal, rng: Random) {
        cv.thickLine(22, 38, 13, 46, 3, p.dark) // arms
        cv.thickLine(42, 38, 51, 46, 3, p.dark)
        cv.ellipse(25, 54, 5, 3, p.dark); cv.ellipse(39, 54, 5, 3, p.dark)
        cv.ellipse(32, 40, 11, 12, p.base)
        cv.ellipse(32, 44, 7, 7, p.belly)
        cv.ellipse(32, 21, 12, 10, p.base)
        cv.tri(24, 17, 27, 8, 31, 15, p.base) // ear/horn left
        cv.tri(33, 15, 37, 8, 40, 17, p.base)
        eyes(cv, 27, 20, 37, 20, big = true)
        fang(cv, 29, 28)
        cv.thickLine(43, 44, 52, 50, 2, p.dark) // tail
    }

    // ---------- shared face helpers ----------
    private fun eyes(cv: Canvas, x0: Int, y0: Int, x1: Int, y1: Int,
        big: Boolean, glow: Boolean = false) {
        for ((ex, ey) in listOf(x0 to y0, x1 to y1)) {
            if (glow) {
                cv.ellipse(ex, ey, 2, 3, 0xFFFFD23F.toInt())
                cv.set(ex, ey - 1, WHITE)
            } else if (big) {
                cv.ellipse(ex, ey, 3, 4, WHITE)
                cv.ellipse(ex, ey + 1, 2, 3, EYE)
                cv.set(ex - 1, ey, WHITE)
            } else {
                cv.ellipse(ex, ey, 2, 3, EYE)
                cv.set(ex - 1, ey - 1, WHITE)
            }
        }
    }

    private fun fang(cv: Canvas, x: Int, y: Int) {
        cv.tri(x, y, x + 3, y, x + 1, y + 3, WHITE)
    }

    // ---------- species-specific monster touches ----------
    private fun speciesExtras(cv: Canvas, p: Pal, name: String,
        rng: Random) {
        when (name) {
            "トラ" -> { // stripes
                for (i in 0..3) cv.thickLine(22 + i * 6, 30, 24 + i * 6, 38, 1, p.dark)
            }
            "サメ" -> for (i in 0..2) fang(cv, 44 + i * 3, 41)
            "フクロウ" -> { // ear tufts + huge eyes already big
                cv.tri(24, 16, 25, 7, 29, 14, p.base)
                cv.tri(35, 14, 39, 7, 40, 16, p.base)
            }
            "サボテン" -> {
                for (i in 0..6) cv.set(24 + rng.nextInt(16), 30 + rng.nextInt(18), WHITE)
                cv.ellipse(32, 24, 4, 3, p.accent) // flower
                cv.ellipse(32, 24, 2, 2, 0xFFFFD23F.toInt())
            }
            "キノコ" -> { // cap spots
                cv.ellipse(26, 18, 3, 2, WHITE); cv.ellipse(37, 15, 2, 2, WHITE)
                cv.ellipse(33, 21, 2, 1, WHITE)
            }
            "タコ" -> { // suction dots on the wavy skirt
                for (i in 0..3)
                    cv.ellipse(23 + i * 6, 47, 1, 1, p.belly)
            }
            "カメ" -> { // shell hexes
                cv.thickLine(22, 34, 42, 34, 1, p.dark)
                cv.thickLine(32, 28, 32, 46, 1, p.dark)
                cv.thickLine(24, 42, 40, 42, 1, p.dark)
            }
            "ハチ" -> { // stripes on abdomen
                cv.thickLine(24, 42, 40, 42, 1, EYE)
                cv.thickLine(25, 47, 39, 47, 1, EYE)
            }
            "チョウ" -> { // big patterned wings
                cv.ellipse(16, 30, 8, 12, p.accent)
                cv.ellipse(48, 30, 8, 12, p.accent)
                cv.ellipse(16, 30, 4, 6, p.light); cv.ellipse(48, 30, 4, 6, p.light)
            }
            "つるぎ", "カタナ", "ダガー" -> possessedBlade(cv, p, name)
            "たて" -> {
                cv.rect(20, 12, 44, 38, p.base)
                cv.tri(20, 38, 44, 38, 32, 54, p.base) // pointed bottom
                cv.rect(24, 16, 40, 36, p.light)
                cv.tri(24, 36, 40, 36, 32, 48, p.light)
                cv.ellipse(32, 28, 5, 5, p.accent)
                eyes(cv, 28, 23, 36, 23, big = false)
            }
            "ゆみ" -> {
                cv.thickLine(20, 10, 14, 32, 2, p.dark)
                cv.thickLine(14, 32, 20, 54, 2, p.dark)
                cv.thickLine(20, 10, 20, 54, 1, WHITE)
                cv.thickLine(20, 32, 46, 32, 1, p.accent)
                cv.tri(46, 32, 40, 28, 40, 36, p.accent)
                eyes(cv, 24, 24, 24, 24, big = false)
            }
            "やり" -> {
                cv.thickLine(30, 58, 38, 22, 2, p.dark)
                cv.tri(38, 22, 44, 6, 33, 16, p.light)
                cv.tri(38, 22, 44, 6, 33, 16, p.base)
                eyes(cv, 39, 15, 39, 15, big = false)
                cv.ellipse(16, 14, 1, 1, p.accent)
                cv.ellipse(52, 30, 1, 1, p.accent)
            }
            "まどうしょ" -> {
                cv.rect(18, 16, 46, 48, p.dark)
                cv.rect(21, 19, 43, 45, p.belly)
                cv.thickLine(32, 19, 32, 45, 1, p.dark)
                for (r in 0..2) {
                    cv.thickLine(24, 34 + r * 4, 29, 34 + r * 4, 1, p.dark)
                    cv.thickLine(35, 34 + r * 4, 40, 34 + r * 4, 1, p.dark)
                }
                cv.tri(36, 45, 40, 45, 38, 52, 0xFFE05A5A.toInt())
                eyes(cv, 27, 27, 37, 27, big = false)
                cv.ellipse(32, 24, 2, 2, p.accent)
            }
            "ランタン" -> {
                cv.rect(24, 16, 40, 44, p.dark)
                cv.rect(27, 20, 37, 40, 0xFFFFD23F.toInt())
                cv.ellipse(32, 30, 4, 6, 0xFFFFF6C9.toInt())
                cv.thickLine(32, 16, 32, 10, 1, p.dark)
                eyes(cv, 30, 27, 34, 27, big = false)
            }
            "まほうのホウキ" -> {
                cv.thickLine(36, 6, 28, 38, 2, p.dark)
                cv.tri(28, 38, 18, 56, 34, 52, p.accent)
                cv.tri(28, 38, 26, 58, 38, 50, p.accent)
                eyes(cv, 31, 22, 31, 22, big = false)
            }
            "おの" -> {
                cv.thickLine(34, 20, 26, 54, 3, p.dark)
                cv.tri(34, 8, 48, 16, 36, 28, p.light)
                cv.tri(34, 8, 48, 16, 36, 28, p.base)
                eyes(cv, 40, 17, 40, 17, big = false)
            }
            "ハンマー" -> {
                cv.thickLine(32, 26, 32, 56, 3, p.dark)
                cv.rect(18, 10, 46, 26, p.base)
                cv.rect(18, 10, 46, 14, p.light)
                eyes(cv, 28, 18, 36, 18, big = false)
            }
            "ブーメラン" -> {
                cv.thickLine(14, 20, 32, 34, 4, p.base)
                cv.thickLine(32, 34, 50, 20, 4, p.base)
                cv.thickLine(14, 20, 32, 34, 2, p.light)
                eyes(cv, 32, 32, 32, 32, big = false)
            }
            "ヒマワリ" -> {
                for (a in 0..7) {
                    val px = 32 + (kotlin.math.cos(a * 0.785) * 11).toInt()
                    val py = 22 + (kotlin.math.sin(a * 0.785) * 10).toInt()
                    cv.ellipse(px, py, 3, 3, 0xFFFFD23F.toInt())
                }
                cv.ellipse(32, 22, 7, 7, p.dark)
                eyes(cv, 29, 21, 35, 21, big = false)
            }
            "ユニコーン" -> {
                cv.tri(46, 20, 50, 6, 53, 19, 0xFFFFD23F.toInt())
            }
            "ドラゴン" -> Unit
        }
    }

    private fun possessedBlade(cv: Canvas, p: Pal, name: String) {
        // A floating blade with eyes on the flat: monster-ified weapon.
        cv.tri(28, 6, 36, 6, 34, 38, p.light) // blade
        cv.tri(28, 6, 36, 6, 30, 38, p.base)
        cv.rect(24, 38, 40, 41, p.accent) // guard
        cv.rect(30, 41, 34, 52, p.dark) // grip
        cv.ellipse(32, 55, 3, 3, p.accent) // pommel
        eyes(cv, 31, 20, 34, 20, big = false)
        cv.ellipse(14, 14, 1, 1, p.accent) // aura sparks
        cv.ellipse(50, 10, 1, 1, p.accent)
        cv.ellipse(52, 26, 1, 1, p.accent)
    }

    /** Two generic monster traits per species, from element + seed. */
    private fun monsterTraits(cv: Canvas, p: Pal, monster: WildMonster,
        rng: Random) {
        val name = monster.species.removePrefix("ボス")
        if (name in OBJECT_SPECIES) return // objects drawn standalone
        val pool = mutableListOf("horns", "thirdEye", "spikes", "crystal",
            "spots", "aura")
        if (monster.element == "火") pool += "flameTip"
        if (monster.element == "闇") pool += "horns"
        val first = pool[rng.nextInt(pool.size)]
        var second = pool[rng.nextInt(pool.size)]
        if (second == first) second = "spots"
        for (trait in listOf(first, second)) when (trait) {
            "horns" -> {
                cv.tri(24, 18, 26, 8, 30, 16, p.dark)
                cv.tri(34, 16, 38, 8, 40, 18, p.dark)
            }
            "thirdEye" -> cv.ellipse(32, 16, 2, 3, p.accent)
            "spikes" -> for (i in 0..2)
                cv.tri(24 + i * 7, 30 - i % 2 * 2, 27 + i * 7,
                    22 - i % 2 * 2, 30 + i * 7, 30 - i % 2 * 2, p.dark)
            "crystal" -> {
                cv.tri(46, 30, 50, 18, 54, 30, p.accent)
                cv.tri(48, 30, 50, 22, 52, 30, p.light)
            }
            "spots" -> for (i in 0..4)
                cv.ellipse(20 + rng.nextInt(24), 32 + rng.nextInt(14),
                    2, 2, p.dark)
            "aura" -> {
                cv.ellipse(10, 12, 1, 1, p.accent)
                cv.ellipse(54, 16, 1, 1, p.accent)
                cv.ellipse(50, 50, 1, 1, p.accent)
                cv.ellipse(12, 46, 1, 1, p.accent)
            }
            "flameTip" -> {
                cv.tri(8, 26, 12, 16, 15, 25, 0xFFFFD23F.toInt())
                cv.tri(9, 25, 11, 20, 13, 25, 0xFFF2A65A.toInt())
            }
        }
        if (monster.isBoss) { // crown for bosses
            cv.rect(24, 6, 40, 10, 0xFFFFD23F.toInt())
            cv.tri(24, 6, 27, 1, 30, 6, 0xFFFFD23F.toInt())
            cv.tri(30, 6, 33, 1, 36, 6, 0xFFFFD23F.toInt())
            cv.tri(34, 6, 37, 1, 40, 6, 0xFFFFD23F.toInt())
        }
    }
}
