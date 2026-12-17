package com.thangkieu.tick.ui

import android.provider.Settings
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.thangkieu.tick.data.FallingEffect
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** One falling thing. Its place is worked out from the clock each frame, so nothing is stored per frame. */
private class Piece(
    val x: Float,        // 0..1 across the screen
    val start: Float,    // 0..1 down the screen at time 0
    val speed: Float,    // screens per second
    val size: Float,     // dp
    val sway: Float,     // dp side to side
    val swayHz: Float,
    val phase: Float,
    val spin: Float,     // degrees per second
    val color: Color,
    val alpha: Float,
)

internal val leafColors = listOf(Color(0xFFC2410C), Color(0xFFD9661F), Color(0xFFB45309), Color(0xFFC98A12), Color(0xFF9A3412))
internal val blossomColors = listOf(Color(0xFFF4A7B9), Color(0xFFF8C8D4), Color(0xFFEE8FA8), Color(0xFFF6C945), Color(0xFFF9DC7A))

private fun pieces(effect: FallingEffect): List<Piece> {
    val rnd = Random(effect.ordinal * 31 + 7)
    val count = when (effect) {
        FallingEffect.Snow -> 40
        FallingEffect.Leaves -> 20
        FallingEffect.Blossoms -> 26
        FallingEffect.Off -> 0
    }
    return List(count) {
        when (effect) {
            FallingEffect.Snow -> Piece(
                x = rnd.nextFloat(), start = rnd.nextFloat(), speed = 0.045f + rnd.nextFloat() * 0.05f,
                size = 1.6f + rnd.nextFloat() * 2.2f, sway = 6f + rnd.nextFloat() * 10f, swayHz = 0.08f + rnd.nextFloat() * 0.12f,
                phase = rnd.nextFloat() * 6.28f, spin = 0f, color = Color.White, alpha = 0.55f + rnd.nextFloat() * 0.4f,
            )
            else -> Piece(
                x = rnd.nextFloat(), start = rnd.nextFloat(), speed = 0.04f + rnd.nextFloat() * 0.035f,
                size = if (effect == FallingEffect.Leaves) 10f + rnd.nextFloat() * 5f else 7f + rnd.nextFloat() * 4f,
                sway = 14f + rnd.nextFloat() * 18f, swayHz = 0.1f + rnd.nextFloat() * 0.12f,
                phase = rnd.nextFloat() * 6.28f, spin = (if (rnd.nextBoolean()) 1 else -1) * (30f + rnd.nextFloat() * 60f),
                color = (if (effect == FallingEffect.Leaves) leafColors else blossomColors)[rnd.nextInt(5)],
                alpha = 0.9f,
            )
        }
    }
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
 * Snow, leaves or blossoms on one layer behind the tasks. It only redraws this one layer, runs only
 * while Purrdo is on screen, and draws nothing when the phone has animations turned off.
 */
@Composable
fun FallingLayer(effect: FallingEffect, dark: Boolean, modifier: Modifier = Modifier) {
    if (effect == FallingEffect.Off || animationsRemoved()) return
    val list = remember(effect) { pieces(effect) }
    val density = LocalDensity.current
    val shapes = remember(effect, density) {
        list.map { p ->
            val px = with(density) { p.size.dp.toPx() }
            when (effect) {
                FallingEffect.Leaves -> leafPath(px)
                FallingEffect.Blossoms -> petalPath(px)
                else -> null
            }
        }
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
            when (effect) {
                FallingEffect.Snow -> {
                    val r = p.size.dp.toPx()
                    // On light screens a faint outline keeps white flakes visible.
                    if (!dark) drawCircle(Color(0xFF10222B).copy(alpha = 0.22f * p.alpha), r + 0.8.dp.toPx(), at)
                    drawCircle(p.color.copy(alpha = p.alpha), r, at)
                }
                FallingEffect.Leaves, FallingEffect.Blossoms ->
                    shapes[i]?.let { drawShape(it, at, p.phase * 57f + t * p.spin, p.color.copy(alpha = p.alpha)) }
                FallingEffect.Off -> {}
            }
        }
    }
}

private fun DrawScope.drawShape(path: Path, at: Offset, degrees: Float, color: Color) = drawRotated(path, at, degrees, color)

/** Draws [path] (centred on 0,0) at [at], turned by [degrees]. */
internal fun DrawScope.drawRotated(path: Path, at: Offset, degrees: Float, color: Color) {
    translate(at.x, at.y) {
        rotate(degrees, pivot = Offset.Zero) { drawPath(path, color) }
    }
}

/** A simple pointed leaf, centred on 0,0. */
internal fun leafPath(len: Float): Path = Path().apply {
    val h = len / 2f
    val w = len * 0.32f
    moveTo(-h, 0f)
    quadraticTo(0f, -w * 1.6f, h, 0f)
    quadraticTo(0f, w * 1.6f, -h, 0f)
    close()
}

/** A rounded petal with a small notch, centred on 0,0. */
internal fun petalPath(len: Float): Path = Path().apply {
    val h = len / 2f
    val w = len * 0.42f
    moveTo(0f, h)
    cubicTo(-w * 1.3f, h * 0.3f, -w, -h, -w * 0.2f, -h)
    lineTo(0f, -h * 0.72f)
    lineTo(w * 0.2f, -h)
    cubicTo(w, -h, w * 1.3f, h * 0.3f, 0f, h)
    close()
}

/** A still picture of one effect for its button in Settings. */
@Composable
fun FallingIcon(effect: FallingEffect, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val c = center
        val u = size.minDimension
        when (effect) {
            FallingEffect.Off -> {
                val w = u * 0.09f
                drawCircle(tint, radius = u * 0.36f, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
                drawLine(tint, Offset(c.x - u * 0.25f, c.y + u * 0.25f), Offset(c.x + u * 0.25f, c.y - u * 0.25f), strokeWidth = w)
            }
            FallingEffect.Snow -> {
                val w = u * 0.08f
                for (a in 0 until 3) {
                    rotate(a * 60f, pivot = c) {
                        drawLine(tint, Offset(c.x, c.y - u * 0.4f), Offset(c.x, c.y + u * 0.4f), strokeWidth = w)
                    }
                }
            }
            FallingEffect.Leaves -> {
                drawShape(leafPath(u * 0.9f), c, -40f, leafColors[1])
            }
            FallingEffect.Blossoms -> {
                for (a in 0 until 5) {
                    rotate(a * 72f, pivot = c) {
                        drawShape(petalPath(u * 0.42f), Offset(c.x, c.y - u * 0.2f), 180f, blossomColors[0])
                    }
                }
                drawCircle(blossomColors[3], u * 0.1f, c)
            }
        }
    }
}
