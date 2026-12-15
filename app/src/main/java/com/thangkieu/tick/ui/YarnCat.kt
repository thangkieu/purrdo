package com.thangkieu.tick.ui

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics

/**
 * The empty-list cat: lying down and patting a ball of yarn whose loose thread forms a tick.
 * Drawn on a 200 by 200 grid in the app's own colours, so it follows the app colour and dark mode.
 * The paw and the ball move a little; they keep still when the phone's animations are off.
 */
@Composable
fun YarnCat(modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val fill = MaterialTheme.colorScheme.surfaceContainerLowest
    val soft = MaterialTheme.colorScheme.primaryContainer
    val context = LocalContext.current
    val still = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val play = rememberInfiniteTransition(label = "yarn")
    val pat by play.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pat",
    )
    val t = if (still) 0f else pat
    val paths = remember { YarnPaths() }
    Canvas(modifier.clearAndSetSemantics { }) {
        val k = size.minDimension / 200f
        translate((size.width - 200f * k) / 2f, (size.height - 200f * k) / 2f) {
            scale(k, pivot = Offset.Zero) {
                drawCat(paths, t, accent, fill, soft)
            }
        }
    }
}

private class YarnPaths {
    private fun p(d: String): Path = PathParser().parsePathString(d).toPath()
    val body = p("M30 160c-4-28 14-50 44-50h40c20 0 30 16 28 34-1 10-6 16-16 16z")
    val tail = p("M36 156c-14 0-22-10-18-22")
    val ears = p("M92 80l-2-24 18 14M124 70l14-16 2 24")
    val innerEars = p("M94 72l-1-10 8 6zM128 66l6-8 1 10z")
    val mouth = p("M110 110q4 3 8 0")
    val arm = p("M134 138c8-2 14 0 18 4")
    val yarnLines = p("M154 138q12 4 22 18M156 152q8-12 22-12M162 131q-2 14 8 30")
    val thread = p("M176 156l6 8 12-34")
}

private fun DrawScope.drawCat(p: YarnPaths, t: Float, a: Color, f: Color, c: Color) {
    fun line(w: Float) = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)
    // Shadow under the cat.
    drawOval(c, topLeft = Offset(16f, 150f), size = Size(168f, 28f))
    // Body and tail.
    drawPath(p.body, f)
    drawPath(p.body, a, style = line(4f))
    drawPath(p.tail, a, style = line(5f))
    // Ears, then the head over them.
    drawPath(p.ears, f)
    drawPath(p.ears, a, style = line(4f))
    drawPath(p.innerEars, c)
    drawCircle(f, 28f, Offset(114f, 100f))
    drawCircle(a, 28f, Offset(114f, 100f), style = line(4f))
    drawCircle(a, 3.5f, Offset(104f, 100f))
    drawCircle(a, 3.5f, Offset(126f, 100f))
    drawPath(p.mouth, a, style = line(3f))
    // The ball rocks while the paw pats it.
    rotate(degrees = t * 10f, pivot = Offset(166f, 146f)) {
        drawCircle(c, 16f, Offset(166f, 146f))
        drawCircle(a, 16f, Offset(166f, 146f), style = line(4f))
        drawPath(p.yarnLines, a, style = line(2.5f))
    }
    drawPath(p.thread, a, style = line(5f))
    translate(left = t * 2.5f) {
        drawPath(p.arm, a, style = line(4f))
        drawOval(f, topLeft = Offset(129f, 133f), size = Size(18f, 14f))
        drawOval(a, topLeft = Offset(129f, 133f), size = Size(18f, 14f), style = line(4f))
    }
}
