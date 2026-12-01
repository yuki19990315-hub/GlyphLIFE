package dev.glyphlife.monsterquest.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import dev.glyphlife.monsterquest.data.MonsterArtworkStore
import dev.glyphlife.monsterquest.model.WildMonster
import dev.glyphlife.monsterquest.pixel.GbaMonsterArtStandard
import dev.glyphlife.monsterquest.pixel.MonsterDesign
import dev.glyphlife.monsterquest.pixel.PixelAssetPipeline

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
    shadeLevel: Int = 0
) {
    val sprite = remember(monster, store, revision, direction, shadeLevel) {
        val master = store?.spriteFor(monster) ?: MonsterDesign.sprite(monster)
        // Species with authored art use their own directional views:
        // the generic DirectionalSprite morph shifts face details
        // sideways and mangles generated faces in profile, so it is
        // only a fallback for non-authored (custom/store) art.
        val handDir = if (monster.designSeed == "forge-v1" &&
            dev.glyphlife.monsterquest.pixel.HandArt.has(monster.species))
            dev.glyphlife.monsterquest.pixel.HandArt
                .renderDir(monster, direction) else null
        val directed = handDir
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
