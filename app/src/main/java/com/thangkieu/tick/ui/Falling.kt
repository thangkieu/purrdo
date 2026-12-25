package com.thangkieu.tick.ui

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.thangkieu.tick.R
import com.thangkieu.tick.data.FallingEffect
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * The pictures for one effect and how they move. [images] are 128 px, already cut out; [scale]
 * makes some of them smaller than the rest (a snowball next to a snowflake, a coin next to a packet).
 */
internal class FallingArt(
    val images: List<Int>,
    val icon: Int,
    val count: Int,
    val sizeDp: ClosedFloatingPointRange<Float>,
    val speed: ClosedFloatingPointRange<Float>,   // screens per second
    val swayDp: ClosedFloatingPointRange<Float>,
    val scale: List<Float> = listOf(1f, 1f, 1f, 1f, 1f),
    /** Things with a right way up rock from side to side instead of turning over. */
    val upright: Boolean = false,
    /** Size when settled on something, and how much of it sits above the edge it rests on (0.5 = all). */
    val restDp: Float = 0f,
    val restLift: Float = 0.3f,
)

internal val FallingEffect.art: FallingArt?
    get() = when (this) {
        FallingEffect.Off -> null
        FallingEffect.Snow -> snowArt
        FallingEffect.Leaves -> leafArt
        FallingEffect.Blossoms -> blossomArt
        FallingEffect.Mai -> maiArt
        FallingEffect.RedPackets -> packetArt
        FallingEffect.LionDance -> lionArt
    }

private val snowArt = FallingArt(
    listOf(R.drawable.fall_snow_1, R.drawable.fall_snow_2, R.drawable.fall_snow_3, R.drawable.fall_snow_4, R.drawable.fall_snow_5),
    R.drawable.fall_snow_icon, count = 40, sizeDp = 8f..14f, speed = 0.045f..0.095f, swayDp = 6f..16f,
    scale = listOf(1f, 1f, 1f, 1f, 0.55f),
)
private val leafArt = FallingArt(
    listOf(R.drawable.fall_leaf_1, R.drawable.fall_leaf_2, R.drawable.fall_leaf_3, R.drawable.fall_leaf_4, R.drawable.fall_leaf_5),
    R.drawable.fall_leaf_icon, count = 20, sizeDp = 14f..20f, speed = 0.04f..0.075f, swayDp = 14f..32f, restDp = 17f,
)
private val blossomArt = FallingArt(
    listOf(R.drawable.fall_blossom_1, R.drawable.fall_blossom_2, R.drawable.fall_blossom_3, R.drawable.fall_blossom_4, R.drawable.fall_blossom_5),
    R.drawable.fall_blossom_icon, count = 26, sizeDp = 11f..16f, speed = 0.04f..0.075f, swayDp = 14f..32f, restDp = 13f,
)
private val maiArt = FallingArt(
    listOf(R.drawable.fall_mai_1, R.drawable.fall_mai_2, R.drawable.fall_mai_3, R.drawable.fall_mai_4, R.drawable.fall_mai_5),
    R.drawable.fall_mai_icon, count = 26, sizeDp = 12f..17f, speed = 0.04f..0.075f, swayDp = 14f..32f, restDp = 14f,
    scale = listOf(0.8f, 0.85f, 1.1f, 1.1f, 0.75f),
)
private val packetArt = FallingArt(
    listOf(R.drawable.fall_packet_1, R.drawable.fall_packet_2, R.drawable.fall_packet_3, R.drawable.fall_packet_4, R.drawable.fall_packet_5),
    R.drawable.fall_packet_icon, count = 16, sizeDp = 17f..23f, speed = 0.04f..0.07f, swayDp = 12f..26f, restDp = 19f,
    scale = listOf(1f, 1f, 1.1f, 1.05f, 0.7f), upright = true, restLift = 0.42f,
)
private val lionArt = FallingArt(
    listOf(R.drawable.fall_lion_1, R.drawable.fall_lion_2, R.drawable.fall_lion_3, R.drawable.fall_lion_4, R.drawable.fall_lion_5),
    R.drawable.fall_lion_icon, count = 12, sizeDp = 20f..26f, speed = 0.035f..0.06f, swayDp = 12f..26f, restDp = 22f,
    scale = listOf(1f, 1f, 1.05f, 0.9f, 0.9f), upright = true, restLift = 0.4f,
)

/** One falling thing. Its place is worked out from the clock each frame, so nothing is stored per frame. */
internal class FallingPiece(
    val x: Float,        // 0..1 across the screen
    val start: Float,    // 0..1 down the screen at time 0
    val speed: Float,    // screens per second
    val size: Float,     // dp
    val image: Int,      // which of the effect's pictures
    val sway: Float,     // dp side to side
    val swayHz: Float,
    val phase: Float,
    val spin: Float,     // degrees per second, 0 for things that stay the right way up
    val alpha: Float,
) {
    fun degrees(t: Float, upright: Boolean): Float =
        if (upright) ROCK_DEGREES * sin(phase * 1.7f + t * swayHz * 2.6f * PI.toFloat()) else phase * 57f + t * spin
}

internal const val ROCK_DEGREES = 16f

private fun Random.within(r: ClosedFloatingPointRange<Float>) = r.start + nextFloat() * (r.endInclusive - r.start)

internal fun fallingPieces(effect: FallingEffect): List<FallingPiece> {
    val art = effect.art ?: return emptyList()
    val rnd = Random(effect.ordinal * 31 + 7)
    return List(art.count) { i ->
        val image = i % art.images.size
        FallingPiece(
            x = rnd.nextFloat(), start = rnd.nextFloat(), speed = rnd.within(art.speed),
            size = rnd.within(art.sizeDp) * art.scale[image], image = image,
            sway = rnd.within(art.swayDp), swayHz = 0.1f + rnd.nextFloat() * 0.12f,
            phase = rnd.nextFloat() * 6.28f,
            spin = if (art.upright) 0f else (if (rnd.nextBoolean()) 1 else -1) * (25f + rnd.nextFloat() * 50f),
            alpha = if (effect == FallingEffect.Snow) 0.75f + rnd.nextFloat() * 0.25f else 0.95f,
        )
    }
}

/** Reads a picture and shrinks it to [px] in halving steps, so small pieces stay smooth instead of jagged. */
internal fun fallingBitmap(res: Resources, id: Int, px: Int): ImageBitmap {
    var b = BitmapFactory.decodeResource(res, id)
    while (b.width >= px * 2) b = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
    val to = px.coerceAtLeast(1)
    return Bitmap.createScaledBitmap(b, to, to, true).asImageBitmap()
}

/** True when the phone's "Remove animations" (animator duration scale 0) is on. */
@Composable
internal fun animationsRemoved(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/**
 * The chosen effect on one layer behind the tasks. It only redraws this one layer, runs only
 * while Purrdo is on screen, and draws nothing when the phone has animations turned off.
 */
@Composable
fun FallingLayer(effect: FallingEffect, modifier: Modifier = Modifier) {
    val art = effect.art
    if (art == null || animationsRemoved()) return
    val list = remember(effect) { fallingPieces(effect) }
    val density = LocalDensity.current
    val res = LocalContext.current.resources
    val images = remember(effect, density) {
        list.map { p -> fallingBitmap(res, art.images[p.image], with(density) { p.size.dp.toPx() }.roundToInt()) }
    }
    var seconds by remember { mutableFloatStateOf(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(effect, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = -1L
            while (true) {
                withFrameNanos { now ->
                    if (last >= 0) seconds += ((now - last) / 1_000_000_000f).coerceAtMost(0.1f)
                    last = now
                }
            }
        }
    }
    Canvas(modifier.fillMaxSize()) {
        val t = seconds
        val margin = 24.dp.toPx()
        val span = size.height + margin * 2
        for ((i, p) in list.withIndex()) {
            val fall = ((p.start + p.speed * t) % 1f) * span - margin
            val x = p.x * size.width + sin(p.phase + t * p.swayHz * 2f * PI.toFloat()) * p.sway.dp.toPx()
            val at = Offset(x, fall)
            drawPicture(images[i], at, p.degrees(t, art.upright), p.alpha)
        }
    }
}

/** Draws [image] centred at [at], turned by [degrees]. */
internal fun DrawScope.drawPicture(image: ImageBitmap, at: Offset, degrees: Float, alpha: Float = 1f, filter: ColorFilter? = null) {
    translate(at.x, at.y) {
        rotate(degrees, pivot = Offset.Zero) {
            drawImage(image, Offset(-image.width / 2f, -image.height / 2f), alpha = alpha, colorFilter = filter)
        }
    }
}

/** A still picture of one effect for its button in Settings. [tint] is for Off, the others have their own colours. */
@Composable
fun FallingIcon(effect: FallingEffect, tint: Color, modifier: Modifier = Modifier) {
    val art = effect.art
    if (art != null) {
        Image(painterResource(art.icon), contentDescription = null, modifier = modifier)
        return
    }
    Canvas(modifier) {
        val c = center
        val u = size.minDimension
        val w = u * 0.09f
        drawCircle(tint, radius = u * 0.36f, center = c, style = Stroke(w))
        drawLine(tint, Offset(c.x - u * 0.25f, c.y + u * 0.25f), Offset(c.x + u * 0.25f, c.y - u * 0.25f), strokeWidth = w)
    }
}
