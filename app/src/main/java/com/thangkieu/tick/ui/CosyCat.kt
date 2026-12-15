package com.thangkieu.tick.ui

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlin.math.PI
import kotlin.math.sin

private val Ink = Color(0xFF1D0F33)
private val Pink = Color(0xFFFF5C9A)
private val Yellow = Color(0xFFFFE15A)
private val Lavender = Color(0xFFA086F7)
private val White = Color(0xFFFFFFFF)

/**
 * The empty-list cat: curled up asleep beside a pink ball of yarn whose loose end makes a tick.
 * Flat colours with dark outlines, in fixed pink, yellow and lavender (Jay's chosen style), drawn on
 * a 200 by 200 grid. It breathes slowly, a "z" drifts up and the sparkles twinkle; all of it keeps
 * still when the phone's animations are off.
 */
@Composable
fun CosyCat(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val still = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val loop = rememberInfiniteTransition(label = "cosy")
    val phase by loop.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    val t = if (still) 0.25f else phase
    val paths = remember { CosyPaths() }
    Canvas(modifier.clearAndSetSemantics { }) {
        val k = size.minDimension / 200f
        translate((size.width - 200f * k) / 2f, (size.height - 200f * k) / 2f) {
            scale(k, pivot = Offset.Zero) { drawCosy(paths, t, still) }
        }
    }
}

private class CosyPaths {
    private fun p(d: String): Path = PathParser().parsePathString(d).toPath()
    val body = p("M28 160c-4-36 24-62 62-62 40 0 72 26 70 56-1 10-8 16-20 16H44c-10 0-15-4-16-10z")
    val ears = p("M44 104l-2-28 20 14M74 90l14-20 4 26")
    val innerEars = p("M47 96l-1-10 7 5zM78 84l6-8 2 10z")
    val eyes = p("M52 118q5 5 10 0M70 118q5 5 10 0")
    val nose = p("M63 126h6l-3 4z")
    val tail = p("M150 160c18-2 22-22 10-32")
    val yarnLines = p("M103 123q16 2 27 21M99 134q18-1 30 13M111 114q2 18 19 33")
    val tick = p("M134 146l9 12 22-36")
    val zed = p("M0 0h11l-11 13h11")
}

private fun sparkle(cx: Float, cy: Float, r: Float): Path {
    val q = r * 0.28f
    return Path().apply {
        moveTo(cx, cy - r)
        quadraticTo(cx + q, cy - q, cx + r, cy)
        quadraticTo(cx + q, cy + q, cx, cy + r)
        quadraticTo(cx - q, cy + q, cx - r, cy)
        quadraticTo(cx - q, cy - q, cx, cy - r)
        close()
    }
}

private fun DrawScope.drawCosy(p: CosyPaths, t: Float, still: Boolean) {
    fun line(w: Float) = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun shape(path: Path, fill: Color, w: Float = 3f) {
        drawPath(path, fill)
        drawPath(path, Ink, style = line(w))
    }
    fun tube(path: Path, w: Float, col: Color) {
        drawPath(path, Ink, style = line(w + 6f))
        drawPath(path, col, style = line(w))
    }
    val wave = sin(2f * PI.toFloat() * t)

    // Yellow pill behind the cat.
    drawRoundRect(Yellow, Offset(30f, 58f), Size(140f, 110f), CornerRadius(55f))
    drawRoundRect(Ink, Offset(30f, 58f), Size(140f, 110f), CornerRadius(55f), style = line(3f))

    // Sparkles twinkle one after another.
    listOf(Triple(Offset(166f, 44f), 10f to White, 0f), Triple(Offset(34f, 64f), 7f to Pink, 0.33f), Triple(Offset(150f, 186f), 5f to Lavender, 0.66f))
        .forEach { (c, rc, off) ->
            val s = if (still) 1f else 0.85f + 0.2f * sin(2f * PI.toFloat() * (t + off))
            scale(s, pivot = c) { shape(sparkle(c.x, c.y, rc.first), rc.second, 2.4f) }
        }

    // The cat breathes: body and head rise a touch from the floor.
    scale(scaleX = 1f, scaleY = 1f + 0.018f * wave, pivot = Offset(94f, 170f)) {
        shape(p.body, Lavender)
        shape(p.ears, Lavender)
        drawPath(p.innerEars, Pink)
        drawCircle(Lavender, 28f, Offset(66f, 118f))
        drawCircle(Ink, 28f, Offset(66f, 118f), style = line(3f))
        drawPath(p.eyes, Ink, style = line(3f))
        shape(p.nose, Pink, 2f)
        drawCircle(Pink.copy(alpha = 0.7f), 4f, Offset(52f, 128f))
        drawCircle(Pink.copy(alpha = 0.7f), 4f, Offset(80f, 128f))
    }

    tube(p.tail, 7f, Lavender)
    drawCircle(Pink, 20f, Offset(118f, 132f))
    drawCircle(Ink, 20f, Offset(118f, 132f), style = line(3f))
    drawPath(p.yarnLines, Ink, style = line(2.2f))
    tube(p.tick, 5f, Pink)

    // A "z" drifts up and fades, then starts again.
    val rise = if (still) 0f else t
    val alpha = if (still) 1f else (1f - rise) * minOf(1f, rise * 4f)
    translate(104f + 4f * rise, 68f - 14f * rise) {
        drawPath(p.zed, Ink.copy(alpha = alpha), style = line(3f))
    }
}
