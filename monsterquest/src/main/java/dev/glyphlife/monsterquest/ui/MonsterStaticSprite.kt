package dev.glyphlife.monsterquest.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import dev.glyphlife.monsterquest.data.MonsterArtworkStore
import dev.glyphlife.monsterquest.model.WildMonster
import dev.glyphlife.monsterquest.pixel.DotomataArt
import dev.glyphlife.monsterquest.pixel.EnemyArt
import dev.glyphlife.monsterquest.pixel.GbaMonsterArtStandard
import dev.glyphlife.monsterquest.pixel.MonsterDesign
import dev.glyphlife.monsterquest.pixel.HdEnemyArt
import dev.glyphlife.monsterquest.pixel.PixelAssetPipeline
import dev.glyphlife.monsterquest.pixel.SpriteDir
import kotlinx.coroutines.delay

/**
 * Low-memory, static 64x64 comparison thumbnail. No animation frames or
 * 256x256 image buffers are allocated for each candidate.
 */
@Composable
fun MonsterStaticSprite(
    monster: WildMonster, modifier: Modifier = Modifier,
    store: MonsterArtworkStore? = null, revision: Int = 0,
    direction: dev.glyphlife.monsterquest.pixel.SpriteDir =
        dev.glyphlife.monsterquest.pixel.SpriteDir.DOWN,
    /** Render desaturated (encyclopedia: seen but not yet befriended). */
    gray: Boolean = false,
    /** Palette shade step for dark floors (0 = full bright). */
    shadeLevel: Int = 0,
    /** Cycle the idle motion (Dotomonga-method species only). */
    animated: Boolean = false,
    /** One-shot combat motion ("attack" / "hit" / "down") that
     *  overrides the idle loop while it plays; [motionFrame] is
     *  the frame index within that motion. Ignored for species
     *  without dotomata art (falls back to the idle view). */
    motion: String? = null,
    motionFrame: Int = 0
) {
    // Idle-motion frame clock for dotomata species; stays at 0 for
    // everything else, so static usages are unaffected.
    var frameIdx by remember(monster.species) { mutableStateOf(0) }
    LaunchedEffect(animated, monster.species) {
        if (animated) {
            val n = maxOf(EnemyArt.frameCount(monster.species, "idle"),
                DotomataArt.frameCount(monster.species, "idle"))
            if (n > 1) while (true) {
                delay(250)
                frameIdx = (frameIdx + 1) % n
            }
        }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    // HD enemy art (256px generated sprites) wins over the 64x64
    // pipeline for catalogue species; EnemyArt stays as fallback.
    val hdSprite = remember(monster, direction, shadeLevel,
        frameIdx, motion, motionFrame) {
        if (monster.designSeed != "forge-v1" ||
            !HdEnemyArt.has(monster.species)) null
        else HdEnemyArt.bitmap(
            context, monster.species,
            motion ?: "idle",
            if (motion != null) motionFrame else frameIdx,
            mirror = direction == SpriteDir.RIGHT,
            rare = monster.rare,
            shadeLevel = shadeLevel)?.asImageBitmap()
    }
    if (hdSprite != null) {
        Image(
            bitmap = hdSprite,
            colorFilter = if (gray)
                androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                    androidx.compose.ui.graphics.ColorMatrix().apply {
                        setToSaturation(0f)
                    }) else null,
            contentDescription = "${monster.species}・属性" +
                "${monster.element}・進化${monster.stage}のHD絵",
            modifier = modifier.aspectRatio(1f),
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.Medium
        )
        return
    }
    val sprite = remember(monster, store, revision, direction,
        shadeLevel, frameIdx, motion, motionFrame) {
        val master = store?.spriteFor(monster) ?: MonsterDesign.sprite(monster)
        // Species with authored art use their own directional views:
        // the generic DirectionalSprite morph shifts face details
        // sideways and mangles generated faces in profile, so it is
        // only a fallback for non-authored (custom/store) art.
        val handDir = if (monster.designSeed == "forge-v1" &&
            dev.glyphlife.monsterquest.pixel.HandArt.has(monster.species))
            dev.glyphlife.monsterquest.pixel.HandArt
                .renderDir(monster, direction) else null
        // A one-shot combat motion wins over the idle loop while
        // it plays; it applies to any species with dotomata art,
        // even when the sprite itself is drawn statically.
        val motionFrameSprite = if (motion != null)
            dev.glyphlife.monsterquest.pixel.HandArt
                .renderDotomataFrame(monster, direction,
                    motionFrame, motion)
            else null
        // Dotomonga-method species: the (possibly animated) idle
        // frame replaces the static directional view.
        val dotFrame = motionFrameSprite ?:
            if (monster.designSeed == "forge-v1")
                dev.glyphlife.monsterquest.pixel.HandArt
                    .renderDotomataFrame(monster, direction, frameIdx)
            else null
        val directed = dotFrame ?: handDir
            ?: dev.glyphlife.monsterquest.pixel.DirectionalSprite
            .transform(master, direction)
        val fitted = GbaMonsterArtStandard.fitWithMargin(directed,9)
        // Rare specimens get the shiny treatment: the whole
        // palette hue-rotated by a fixed step.
        val recolored = if (!monster.rare) fitted else
            dev.glyphlife.monsterquest.pixel.PixelSprite.fromArgb(
                fitted.width, fitted.height,
                dev.glyphlife.monsterquest.pixel.RarePalette
                    .rotatePixels(fitted.pixels()))
        // Dark-floor lighting replaces every palette colour with
        // its fixed darker step (no alpha blending).
        val shaded = if (shadeLevel <= 0) recolored else
            dev.glyphlife.monsterquest.pixel.PixelSprite.fromArgb(
                recolored.width, recolored.height,
                dev.glyphlife.monsterquest.pixel.DungeonLight
                    .shadePixels(recolored.pixels(), shadeLevel))
        PixelAssetPipeline.toBitmap(shaded).asImageBitmap()
    }
    Image(
        bitmap = sprite,
        colorFilter = if (gray)
            androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                androidx.compose.ui.graphics.ColorMatrix().apply {
                    setToSaturation(0f)
                }) else null,
        contentDescription = "${monster.species}・属性${monster.element}・進化${monster.stage}の64×64ドット絵",
        modifier = modifier.aspectRatio(1f),
        contentScale = ContentScale.Fit,
        filterQuality = FilterQuality.None
    )
}
