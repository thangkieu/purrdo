package com.thangkieu.tick.ui

import com.thangkieu.tick.platform.animationsRemoved
import com.thangkieu.tick.platform.ownPicture
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

/** Jay's cat playing with yarn, for an empty list. Floats gently unless animations are off. */
@Composable
fun PlayCat(modifier: Modifier = Modifier) {
    val still = animationsRemoved()
    val t = rememberInfiniteTransition(label = "playCat")
    val f by t.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "float",
    )
    val lift = if (still) 0f else f
    Image(
        painter = ownPicture("empty_cat"),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier.graphicsLayer {
            translationY = lift * 4.dp.toPx()
            rotationZ = lift * 0.8f
        },
    )
}
