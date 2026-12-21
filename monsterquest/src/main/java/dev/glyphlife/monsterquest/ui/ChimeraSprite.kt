package dev.glyphlife.monsterquest.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import dev.glyphlife.monsterquest.model.OwnMonster
import dev.glyphlife.monsterquest.model.SharedBuild
import dev.glyphlife.monsterquest.pixel.ChimeraArt
import dev.glyphlife.monsterquest.pixel.PixelAssetPipeline
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Phase 4 chimera art: the approved v8 doll (attribute tint by
 * hatch affinity, shiny as a separate hue axis) with grafted
 * part layers composited by [ChimeraArt]. Whole-body bob while
 * idle; [lunge] (0..1) pushes the body toward the enemy row
 * during an attack motion, [shake] offsets sideways on a hit.
 */
@Composable
fun ChimeraSprite(
    element: String,
    shiny: Boolean,
    partIds: Collection<String>,
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    lunge: Float = 0f,
    shake: Float = 0f,
    contentDescription: String? = null
) {
    val bitmap = remember(element, shiny, partIds) {
        PixelAssetPipeline.toBitmap(
            ChimeraArt.sprite(element, shiny, partIds)
        ).asImageBitmap()
    }
    val transition = rememberInfiniteTransition(label = "chimera-bob")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1600),
            repeatMode = RepeatMode.Restart
        ),
        label = "chimera-bob-phase"
    )
    val bob = if (animated) sin(phase) * 3f else 0f
    Image(
        bitmap = bitmap,
        contentDescription = contentDescription,
        modifier = modifier
            .aspectRatio(1f)
            .offset {
                IntOffset(
                    (shake * 6f).roundToInt(),
                    (bob - lunge * 18f).roundToInt()
                )
            },
        contentScale = ContentScale.Fit,
        filterQuality = FilterQuality.None
    )
}

/** Own body: tint follows hatch affinity, parts from its slots. */
@Composable
fun ChimeraSprite(
    body: OwnMonster,
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    lunge: Float = 0f,
    shake: Float = 0f
) {
    ChimeraSprite(
        element = body.aptitude.affinityElement,
        shiny = body.aptitude.shiny,
        partIds = body.slots.values,
        modifier = modifier,
        animated = animated,
        lunge = lunge,
        shake = shake,
        contentDescription = body.name + "のキメラ姿"
    )
}

/** Imported build-share view (read-only chimera). */
@Composable
fun ChimeraSprite(
    build: SharedBuild,
    modifier: Modifier = Modifier,
    animated: Boolean = true
) {
    ChimeraSprite(
        element = build.aptitude.affinityElement,
        shiny = build.aptitude.shiny,
        partIds = build.slots.values,
        modifier = modifier,
        animated = animated,
        contentDescription = build.name + "のキメラ姿"
    )
}
