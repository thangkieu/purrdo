package com.thangkieu.tick.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** The photo behind the app and how it is placed, so a card can show a blurred piece of it. Null when there's no photo. */
data class PhotoBehind(val photo: ImageBitmap, val scale: Float, val x: Float, val y: Float, val dim: Float, val dark: Boolean)

val LocalPhotoBehind = compositionLocalOf<PhotoBehind?> { null }

/**
 * Frosted glass: a light tint over a blurred copy of the photo that sits exactly behind the card,
 * with a thin edge. On phones older than Android 12 there is no blur, so the tint is stronger instead.
 */
@Composable
fun GlassCard(behind: PhotoBehind, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    var pos by remember { mutableStateOf(Offset.Zero) }
    var root by remember { mutableStateOf(IntSize.Zero) }
    val tint = if (behind.dark) Color(0xFF14101C) else Color.White
    val tintAlpha = when {
        !canBlur -> 0.62f
        behind.dark -> 0.30f
        else -> 0.25f
    }
    val edge = if (behind.dark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.55f)
    Box(
        modifier
            .onGloballyPositioned { c ->
                pos = c.positionInRoot()
                var r = c
                while (r.parentLayoutCoordinates != null) r = r.parentLayoutCoordinates!!
                root = r.size
            }
            .clip(shape),
    ) {
        if (canBlur && root.width > 0 && root.height > 0) {
            Box(
                Modifier
                    .matchParentSize()
                    .layout { m, c ->
                        val p = m.measure(Constraints.fixed(root.width, root.height))
                        layout(c.maxWidth, c.maxHeight) { p.place(-pos.x.roundToInt(), -pos.y.roundToInt()) }
                    }
                    .blur(18.dp),
            ) {
                PhotoView(behind.photo, behind.scale, behind.x, behind.y, blur = false)
                Scrim(behind.dim, behind.dark)
            }
        }
        Box(Modifier.matchParentSize().background(tint.copy(alpha = tintAlpha)).border(1.dp, edge, shape))
        content()
    }
}
