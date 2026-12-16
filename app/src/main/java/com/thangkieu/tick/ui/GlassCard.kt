package com.thangkieu.tick.ui

import android.graphics.Bitmap
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The photo behind the app and how it is placed, so glass can show a blurred piece of it.
 * [frost] is a small, already blurred copy of the photo (null until it is ready). Null when there's no photo.
 */
data class PhotoBehind(
    val photo: ImageBitmap,
    val scale: Float,
    val x: Float,
    val y: Float,
    val dim: Float,
    val dark: Boolean,
    val frost: ImageBitmap? = null,
)

val LocalPhotoBehind = compositionLocalOf<PhotoBehind?> { null }

/** Makes the blurred copy of the photo once, off the main thread, so each piece of glass only has to draw it. */
@Composable
fun rememberFrost(photo: ImageBitmap?): State<ImageBitmap?> = produceState<ImageBitmap?>(null, photo) {
    value = if (photo == null) null else withContext(Dispatchers.Default) { runCatching { frost(photo) }.getOrNull() }
}

/** Shrinks the photo to about 120 px across and blurs it; drawn back at full size it reads as frosted glass. */
private fun frost(photo: ImageBitmap): ImageBitmap {
    val src = photo.asAndroidBitmap()
    val f = 120f / max(1, src.width)
    val w = (src.width * f).roundToInt().coerceAtLeast(8)
    val h = (src.height * f).roundToInt().coerceAtLeast(8)
    val soft = if (src.config == Bitmap.Config.HARDWARE) src.copy(Bitmap.Config.ARGB_8888, false) else src
    val small = Bitmap.createScaledBitmap(soft, w, h, true)
    val px = IntArray(w * h)
    small.getPixels(px, 0, w, 0, 0, w, h)
    repeat(3) {
        boxBlur(px, w, h, 3, horizontal = true)
        boxBlur(px, w, h, 3, horizontal = false)
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(px, 0, w, 0, 0, w, h)
    return out.asImageBitmap()
}

private fun boxBlur(px: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
    val lines = if (horizontal) h else w
    val len = if (horizontal) w else h
    val buf = IntArray(len)
    val n = 2 * r + 1
    for (line in 0 until lines) {
        fun at(i: Int): Int {
            val c = i.coerceIn(0, len - 1)
            return if (horizontal) px[line * w + c] else px[c * w + line]
        }
        var rs = 0
        var gs = 0
        var bs = 0
        for (i in -r..r) {
            val c = at(i)
            rs += (c shr 16) and 0xFF
            gs += (c shr 8) and 0xFF
            bs += c and 0xFF
        }
        for (i in 0 until len) {
            buf[i] = (0xFF shl 24) or ((rs / n) shl 16) or ((gs / n) shl 8) or (bs / n)
            val add = at(i + r + 1)
            val sub = at(i - r)
            rs += ((add shr 16) and 0xFF) - ((sub shr 16) and 0xFF)
            gs += ((add shr 8) and 0xFF) - ((sub shr 8) and 0xFF)
            bs += (add and 0xFF) - (sub and 0xFF)
        }
        for (i in 0 until len) {
            if (horizontal) px[line * w + i] = buf[i] else px[i * w + line] = buf[i]
        }
    }
}

/** How strong the tint is: Solid for task cards, Firm for buttons not picked, Airy for the see-through empty-list card. */
enum class GlassTint { Solid, Firm, Airy }

/** Android 12 and newer blur what is drawn live on the graphics chip; older phones use the small blurred copy. */
private val nativeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Android 13 and newer can run a small shader that bends the photo near the glass edge. */
private val nativeBend = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/**
 * Bends the (already blurred) photo near the edge of a rounded rectangle, like thick glass:
 * within [edge] px of the border it samples a little further out, more so the closer it is to the edge.
 */
private const val BEND_SHADER = """
uniform shader content;
uniform float2 origin;
uniform float2 size;
uniform float radius;
uniform float edge;
uniform float bend;

half4 main(float2 p) {
    float2 h = size * 0.5;
    float2 rel = p - (origin + h);
    float2 q = abs(rel) - (h - float2(radius, radius));
    float d = length(max(q, float2(0.0, 0.0))) + min(max(q.x, q.y), 0.0) - radius;
    float inside = -d;
    if (inside < 0.0 || inside > edge) {
        return content.eval(p);
    }
    float2 s = float2(rel.x >= 0.0 ? 1.0 : -1.0, rel.y >= 0.0 ? 1.0 : -1.0);
    float2 n = float2(0.0, s.y);
    if (q.x > 0.0 && q.y > 0.0) {
        n = normalize(q) * s;
    } else if (q.x > q.y) {
        n = float2(s.x, 0.0);
    }
    float t = 1.0 - inside / edge;
    return content.eval(p + n * (bend * t * t));
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun bendEffect(holder: Any?, pad: Float, w: Float, h: Float, radius: Float, edge: Float, bend: Float, blur: Float): androidx.compose.ui.graphics.RenderEffect {
    val shader = holder as RuntimeShader
    shader.setFloatUniform("origin", pad, pad)
    shader.setFloatUniform("size", w, h)
    shader.setFloatUniform("radius", radius)
    shader.setFloatUniform("edge", edge)
    shader.setFloatUniform("bend", bend)
    val blurred = RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP)
    return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "content"), blurred).asComposeRenderEffect()
}

/** One compiled bend shader per piece of glass (compiling is slow, so it is done once). Null below Android 13. */
@Composable
private fun rememberBender(): Any? = remember {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { RuntimeShader(BEND_SHADER) }.getOrNull() else null
}

/** Draws [img] where the photo sits on screen (same placement as PhotoView), for a spot whose top-left is at [pos], shifted by [shift]. */
private fun DrawScope.drawPhotoAt(behind: PhotoBehind, img: ImageBitmap, root: IntSize, pos: Offset, shift: Float) {
    val rw = root.width.toFloat()
    val rh = root.height.toFloat()
    val k = max(rw / behind.photo.width, rh / behind.photo.height) * behind.scale
    val dw = behind.photo.width * k
    val dh = behind.photo.height * k
    val left = rw / 2f + behind.x * rw - dw / 2f - pos.x + shift
    val top = rh / 2f + behind.y * rh - dh / 2f - pos.y + shift
    drawImage(
        img,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(img.width, img.height),
        dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
        dstSize = IntSize(dw.roundToInt(), dh.roundToInt()),
        filterQuality = FilterQuality.Medium,
    )
}

/**
 * Fills the current clip with the photo behind this spot, blurred: on Android 12+ the real photo blurred live
 * (and on 13+ bent at the edges), otherwise the small blurred copy. Returns false when nothing could be drawn yet.
 */
private fun DrawScope.drawBlurredBehind(
    behind: PhotoBehind,
    layer: GraphicsLayer,
    root: IntSize,
    pos: Offset,
    blurDp: Float,
    radiusPx: Float,
    bendDp: Float,
    bender: Any? = null,
): Boolean {
    if (root.width <= 0 || root.height <= 0) return false
    if (nativeBlur) {
        val blur = blurDp * density
        val bend = if (nativeBend && bender != null) bendDp * density else 0f
        val pad = (blur * 2f + bend + 2f).roundToInt()
        val w = size.width
        val h = size.height
        layer.record(IntSize(w.roundToInt() + 2 * pad, h.roundToInt() + 2 * pad)) {
            drawPhotoAt(behind, behind.photo, root, pos, pad.toFloat())
        }
        layer.topLeft = IntOffset(-pad, -pad)
        layer.renderEffect = if (bend > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            bendEffect(bender, pad.toFloat(), w, h, radiusPx.coerceIn(0f, minOf(w, h) / 2f), 16f * density, bend, blur)
        } else {
            BlurEffect(blur, blur, TileMode.Clamp)
        }
        drawLayer(layer)
        return true
    }
    val img = behind.frost ?: return false
    drawPhotoAt(behind, img, root, pos, 0f)
    return true
}

/**
 * Liquid glass behind anything: the photo exactly as it sits behind this spot, blurred, the screen's wash,
 * a white tint (deep purple-black in dark mode) and a thin rim that is brightest along the top-left edge.
 * Android 12+ blurs the real photo live; 13+ also bends it near the edges. Older phones use the small blurred copy.
 */
fun Modifier.glass(behind: PhotoBehind, shape: Shape, tint: GlassTint = GlassTint.Solid): Modifier = composed {
    var pos by remember { mutableStateOf(Offset.Zero) }
    var root by remember { mutableStateOf(IntSize.Zero) }
    val layer = rememberGraphicsLayer()
    val bender = rememberBender()
    val color = if (behind.dark) Color(0xFF14101C) else Color.White
    val ready = nativeBlur || behind.frost != null
    val alpha = when {
        !ready -> if (behind.dark) 0.62f else 0.7f
        tint == GlassTint.Airy -> if (behind.dark) 0.30f else 0.25f
        tint == GlassTint.Firm -> if (behind.dark) 0.62f else 0.66f
        behind.dark -> 0.42f
        else -> 0.5f
    }
    val rimTop = if (behind.dark) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.95f)
    val rimBottom = if (behind.dark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.3f)
    this
        .onGloballyPositioned { c ->
            pos = c.positionInRoot()
            var r = c
            while (r.parentLayoutCoordinates != null) r = r.parentLayoutCoordinates!!
            root = r.size
        }
        .drawBehind {
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = Path().apply { addOutline(outline) }
            val radius = (shape as? CornerBasedShape)?.topStart?.toPx(size, this) ?: 0f
            clipPath(path) {
                if (drawBlurredBehind(behind, layer, root, pos, blurDp = 14f, radiusPx = radius, bendDp = 9f, bender = bender)) {
                    // The screen's own wash, so the glass matches what is around it.
                    val wash = if (behind.dark) Color.Black else Color.White
                    drawRect(wash.copy(alpha = behind.dim.coerceIn(0f, 0.85f)))
                }
                drawRect(color.copy(alpha = alpha))
            }
            drawOutline(
                outline,
                Brush.linearGradient(listOf(rimTop, rimBottom, rimBottom), start = Offset.Zero, end = Offset(size.width * 0.6f, size.height * 1.4f)),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
}

/** A glass card, used for the empty-list message over your photo. */
@Composable
fun GlassCard(behind: PhotoBehind, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.glass(behind, RoundedCornerShape(28.dp), GlassTint.Airy), content = content)
}

/**
 * The blurred band behind the status bar and header: the photo as it sits there, blurred (live on Android 12+),
 * your Dim, then a light tint (or a dark one when [darkTop]). Fully there for the top half, then it fades out
 * by its bottom edge, just above the list buttons. It is drawn under the falling petals and snow.
 */
@Composable
fun TopBand(behind: PhotoBehind, darkTop: Boolean, modifier: Modifier = Modifier) {
    var pos by remember { mutableStateOf(Offset.Zero) }
    var root by remember { mutableStateOf(IntSize.Zero) }
    val layer = rememberGraphicsLayer()
    val ready = nativeBlur || behind.frost != null
    val tintAlpha by animateFloatAsState(if (!ready) 0.75f else if (darkTop) 0.45f else 0.5f, label = "bandTint")
    val tint by animateColorAsState(if (darkTop) Color(0xFF0C0A12) else Color.White, tween(400), label = "bandColor")
    Box(
        modifier
            .onGloballyPositioned { c ->
                pos = c.positionInRoot()
                var r = c
                while (r.parentLayoutCoordinates != null) r = r.parentLayoutCoordinates!!
                root = r.size
            }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawBehind {
                clipRect {
                    if (drawBlurredBehind(behind, layer, root, pos, blurDp = 18f, radiusPx = 0f, bendDp = 0f)) {
                        val wash = if (behind.dark) Color.Black else Color.White
                        drawRect(wash.copy(alpha = behind.dim.coerceIn(0f, 0.85f)))
                    }
                }
                drawRect(tint.copy(alpha = tintAlpha))
                // Keep it solid for the top half, then fade it out smoothly to nothing at the bottom.
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Black,
                        0.5f to Color.Black,
                        0.65f to Color.Black.copy(alpha = 0.84f),
                        0.8f to Color.Black.copy(alpha = 0.4f),
                        0.92f to Color.Black.copy(alpha = 0.1f),
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
    )
}
