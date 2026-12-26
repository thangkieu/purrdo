package com.thangkieu.tick.ui

import com.thangkieu.tick.platform.animationsRemoved
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Fades in and rises a little the first time it shows, each [step] a moment after the one before. */
@Composable
fun Modifier.riseIn(step: Int = 0, play: Boolean = true): Modifier {
    // Compose skips its own animations when the phone's are off, but not the wait before them.
    val off = animationsRemoved()
    val shown = remember { Animatable(if (play && !off) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (shown.value < 1f) {
            delay(40L * step)
            shown.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    return graphicsLayer {
        alpha = shown.value.coerceIn(0f, 1f)
        translationY = (1f - shown.value) * 24.dp.toPx()
    }
}

/** Gives a little under the finger. */
@Composable
fun Modifier.pressScale(source: InteractionSource, to: Float): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) to else 1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** A count that rolls up when it grows and down when it shrinks. */
@Composable
fun RollingCount(count: Int, style: TextStyle, color: Color = Color.Unspecified) {
    AnimatedContent(
        count,
        transitionSpec = {
            val way = if (targetState > initialState) 1 else -1
            (slideInVertically(tween(260)) { way * it / 2 } + fadeIn(tween(260))) togetherWith
                (slideOutVertically(tween(260)) { -way * it / 2 } + fadeOut(tween(160))) using SizeTransform(clip = false)
        },
        label = "count",
    ) { Text("$it", style = style, color = color) }
}
