package com.thangkieu.tick.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextLayoutResult
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.thangkieu.tick.data.FallingEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * "Let it pile up": snow, petals, packets and the rest settle on three spots only (the list title, New task and
 * the voice button) and a shake knocks them off. Nothing here runs unless the switch is on.
 */

/** Where each spot sits on screen and the shape of its top edge. */
@Stable
class PileAnchors {
    /** [sky]: for each pixel column of [rect], how far down its first solid pixel is (NaN = empty). */
    internal class Spot(val owner: Any, val rect: Rect, val sky: FloatArray, val narrow: Boolean, val light: Boolean)
    internal val spots = mutableStateMapOf<String, Spot>()
}

val LocalPileAnchors = staticCompositionLocalOf<PileAnchors?> { null }

/**
 * Marks this element as a place things can pile up. Does nothing while the switch is off.
 * Give [text] for a Text, so things rest on the tops of its letters; otherwise the element is
 * taken as a rounded rectangle with [corner]. [light] is for a pale surface, where snow needs a
 * little more shading to stand out.
 */
fun Modifier.pileAnchor(key: String, corner: Dp = 0.dp, light: Boolean = false, text: TextLayoutResult? = null): Modifier = composed {
    val anchors = LocalPileAnchors.current ?: return@composed this
    val owner = remember { Any() }
    var at by remember { mutableStateOf<Rect?>(null) }
    val density = LocalDensity.current
    val w = at?.width?.roundToInt() ?: 0
    val sky = remember(text, w, corner) {
        when {
            w <= 0 -> null
            text != null -> textSkyline(text)
            else -> PileShape.roundedRectSkyline(w, with(density) { corner.toPx() })
        }
    }
    DisposableEffect(anchors, key) {
        onDispose { if (anchors.spots[key]?.owner === owner) anchors.spots.remove(key) }
    }
    val rect = at
    SideEffect {
        if (rect != null && sky != null) anchors.spots[key] = PileAnchors.Spot(owner, rect, sky, narrow = text != null, light = light)
    }
    this.onGloballyPositioned {
        val r = Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat()))
        if (r != at) at = r
    }
}

/**
 * The tops of the letters: the glyphs painted once (no shadow) into a small offscreen image, read
 * column by column. (getPathForRange can't be used here: it gives the selection boxes, not the letters.)
 */
internal fun textSkyline(layout: TextLayoutResult): FloatArray? {
    val w = layout.size.width
    val h = layout.size.height
    if (layout.layoutInput.text.isEmpty() || w <= 0 || h <= 0) return null
    val img = ImageBitmap(w, h, ImageBitmapConfig.Argb8888)
    layout.multiParagraph.paint(androidx.compose.ui.graphics.Canvas(img), color = Color.Black, shadow = Shadow.None)
    val px = IntArray(w * h)
    img.readPixels(px)
    return FloatArray(w) { x ->
        var top = Float.NaN
        for (y in 0 until h) if ((px[y * w + x] ushr 24) > 127) { top = y.toFloat(); break }
        top
    }
}

/**
 * Spots a shake: two strong jolts within 0.6 s, at least 0.1 s apart, then a 1 s rest.
 * The threshold is a guess until it's tried on a real phone.
 */
class ShakeDetector(private val thresholdG: Float = 2.5f, private val cooldownMs: Long = 1000L) {
    private var lastPeak = Long.MIN_VALUE / 2
    private var lastShake = Long.MIN_VALUE / 2
    private var peaks = 0

    fun onSample(x: Float, y: Float, z: Float, nowMs: Long): Boolean {
        val g = sqrt(x * x + y * y + z * z) / 9.80665f
        if (g < thresholdG || nowMs - lastShake < cooldownMs) return false
        val gap = nowMs - lastPeak
        if (gap < 100L) return false
        if (gap > 600L) peaks = 0
        peaks++
        lastPeak = nowMs
        if (peaks >= 2) {
            peaks = 0
            lastShake = nowMs
            return true
        }
        return false
    }
}

/** Listens to the motion sensor only while Purrdo is on screen, and stops the moment it isn't. */
@Composable
private fun OnShake(onShake: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val shake by rememberUpdatedState(onShake)
    LaunchedEffect(lifecycle) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return@LaunchedEffect
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val detector = ShakeDetector()
            val listener = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    if (detector.onSample(e.values[0], e.values[1], e.values[2], e.timestamp / 1_000_000L)) shake()
                }
                override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {}
            }
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
            try {
                suspendCancellableCoroutine<Unit> { }
            } finally {
                sm.unregisterListener(listener)
            }
        }
    }
}

/** How full the piles get, and the most pieces on a spot (snow is a layer, not pieces). */
private const val SECONDS_TO_FULL = 120f
private fun maxPieces(effect: FallingEffect, key: String): Int = when (effect) {
    FallingEffect.Leaves -> when (key) { "title" -> 3; "voice" -> 1; else -> 4 }
    FallingEffect.Blossoms, FallingEffect.Mai -> when (key) { "title" -> 4; "voice" -> 2; else -> 6 }
    FallingEffect.RedPackets -> when (key) { "title" -> 3; "voice" -> 1; else -> 3 }
    FallingEffect.LionDance -> when (key) { "title" -> 2; "voice" -> 1; else -> 2 }
    FallingEffect.Snow, FallingEffect.Off -> 0
}
private fun snowMax(key: String): Dp = when (key) { "title" -> 6.5.dp; "voice" -> 10.dp; else -> 12.dp }

/** What a spot looks like at one fill level, kept until the fill or the spot changes. */
private class Drawn(
    val spot: PileAnchors.Spot,
    val step: Int,
    val thick: FloatArray?,
    val image: ImageBitmap?,
    val imageTop: Float,
    val pieces: List<PileShape.Piece>,
)

/** One thing knocked off by a shake: where it started, in root pixels. */
private class Loose(val at: Offset, val size: Float, val image: Int)

/** What was on the spots at the moment of a shake, so it can tumble off. */
private class Drop(val loose: List<Loose>)

/**
 * Draws the piles over the screen. Between shakes it only redraws twice a second, as the piles grow,
 * and only rebuilds a pile's picture when it has visibly grown; after a shake it runs for about a
 * second while things fall, then goes quiet again.
 */
@Composable
fun PileLayer(effect: FallingEffect, anchors: PileAnchors, dark: Boolean, modifier: Modifier = Modifier) {
    if (effect == FallingEffect.Off || animationsRemoved()) return
    var fill by rememberSaveable(effect) { mutableFloatStateOf(0f) }
    var drop by remember { mutableStateOf<Drop?>(null) }
    var dropT by remember { mutableFloatStateOf(0f) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val drawn = remember(effect) { HashMap<String, Drawn>() }
    val view = LocalView.current
    val density = LocalDensity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val res = LocalContext.current.resources
    // Pictures at their resting size. Snow has none: it's painted as a layer.
    val images = remember(effect, density) {
        val art = effect.art
        if (art == null || art.restDp == 0f) emptyList()
        else art.images.mapIndexed { i, id -> fallingBitmap(res, id, with(density) { (art.restDp * art.scale[i]).dp.toPx() }.roundToInt()) }
    }

    LaunchedEffect(effect, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(500)
                if (drop == null && fill < 1f) fill = (fill + 0.5f / SECONDS_TO_FULL).coerceAtMost(1f)
            }
        }
    }
    OnShake {
        if (fill > 0.03f && drop == null) {
            drop = Drop(loosen(effect, drawn, density.density))
            fill = 0f
            dropT = 0f
            drawn.clear()
            Haptics.release(view)
        }
    }
    LaunchedEffect(drop) {
        if (drop == null) return@LaunchedEffect
        var start = -1L
        while (dropT < 1.3f) {
            withFrameNanos { now ->
                if (start < 0) start = now
                dropT = (now - start) / 1_000_000_000f
            }
        }
        drop = null
    }

    Canvas(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        val d = drop
        if (d != null) {
            drawFalling(effect, images, d, dropT, origin)
            return@Canvas
        }
        if (fill <= 0f) return@Canvas
        // Rebuild a pile's picture about every 1% of growth, not on every frame.
        val step = (fill * 100).toInt()
        for ((key, spot) in anchors.spots) {
            val old = drawn[key]
            val p = if (old == null || old.spot !== spot || old.step != step) build(effect, key, spot, fill, step, dark).also { drawn[key] = it } else old
            val at = spot.rect.topLeft - origin
            val img = p.image
            if (img != null) drawImage(img, Offset(at.x, at.y + p.imageTop))
            if (p.pieces.isNotEmpty()) drawPieces(effect, images, at, spot.sky, p.pieces, (fill * maxPieces(effect, key) + 0.15f).toInt())
        }
    }
}

private fun DrawScope.build(effect: FallingEffect, key: String, spot: PileAnchors.Spot, fill: Float, step: Int, dark: Boolean): Drawn {
    val dp = density
    return when (effect) {
        FallingEffect.Snow -> {
            val thick = PileShape.snowThickness(spot.sky, fill, snowMax(key).toPx(), dp, key.hashCode(), spot.narrow)
            val (img, top) = snowImage(spot.sky, thick, dp, strong = spot.light || spot.narrow, rim = !dark) ?: (null to 0f)
            Drawn(spot, step, thick, img, top, emptyList())
        }
        FallingEffect.Off -> Drawn(spot, step, null, null, 0f, emptyList())
        else -> {
            val kinds = effect.art?.images?.size ?: 0
            Drawn(spot, step, null, null, 0f, PileShape.pieces(spot.sky, maxPieces(effect, key), dp, key.hashCode() * 7 + effect.ordinal, kinds))
        }
    }
}

/**
 * Paints the snow into a small picture: white on top, a little blue underneath where it's in its own
 * shade, a soft top edge, and a faint shadow on the surface just under it. No outline.
 */
private fun snowImage(sky: FloatArray, thick: FloatArray, dp: Float, strong: Boolean, rim: Boolean): Pair<ImageBitmap, Float>? {
    var minY = Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    var first = -1
    var last = -1
    for (c in sky.indices) {
        if (thick[c] <= 0f) continue
        if (first < 0) first = c
        last = c
        minY = minOf(minY, sky[c] - thick[c])
        maxY = maxOf(maxY, sky[c])
    }
    if (first < 0) return null
    val shadowEnd = 1.7f * dp
    val top = floor(minY).toInt() - 1
    val h = (ceil(maxY + shadowEnd).toInt() + 1 - top).coerceAtLeast(1)
    val w = sky.size
    val px = IntArray(w * h)
    val shadeMax = if (strong) 0.75f else 0.42f
    val shadowMax = if (strong) 0.12f else 0.2f
    val contact = 0.45f * dp
    for (c in first..last) {
        val th = thick[c]
        if (th <= 0f) continue
        val s = sky[c]
        val y0 = s - th
        for (row in 0 until h) {
            val y = (top + row).toFloat()
            var argb = 0
            if (y <= s + contact) {
                val a = (y + 1f - y0).coerceIn(0f, 1f)
                if (a > 0f) {
                    val depth = ((y - y0) / th).coerceIn(0f, 1f)
                    var shade = depth.pow(1.4f) * shadeMax
                    // On a light background, a faint rim along the top so the snow doesn't vanish.
                    if (rim && y - y0 < dp) shade = maxOf(shade, 0.5f)
                    val r = 255 - ((255 - 178) * shade).toInt()
                    val g = 255 - ((255 - 202) * shade).toInt()
                    val b = 255 - ((255 - 224) * shade).toInt()
                    argb = ((a * 255).toInt() shl 24) or (r shl 16) or (g shl 8) or b
                }
            } else if (y < s + shadowEnd) {
                val a = shadowMax * ((s + shadowEnd - y) / (shadowEnd - contact)).coerceIn(0f, 1f)
                argb = ((a * 255).toInt() shl 24) or (0x14 shl 16) or (0x28 shl 8) or 0x46
            }
            if (argb != 0) px[row * w + c] = argb
        }
    }
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(px, 0, w, 0, 0, w, h)
    return bmp.asImageBitmap() to top.toFloat()
}

private val shadowTint = ColorFilter.tint(Color.Black)

/** Pieces lying on a spot, each with a soft shadow, tilted to the surface under it. */
private fun DrawScope.drawPieces(effect: FallingEffect, images: List<ImageBitmap>, at: Offset, sky: FloatArray, pieces: List<PileShape.Piece>, count: Int) {
    val art = effect.art ?: return
    if (images.isEmpty()) return
    val shadow = Offset(0.8.dp.toPx(), 1.1.dp.toPx())
    for (p in pieces.take(count)) {
        val img = images[p.image % images.size]
        val turn = if (art.upright) PileShape.uprightTilt(p.degrees) else p.degrees
        val pos = Offset(at.x + p.x, at.y + sky[p.x] - img.height * art.restLift)
        drawPicture(img, pos + shadow, turn, alpha = 0.27f, filter = shadowTint)
        drawPicture(img, pos, turn)
    }
}

/** At a shake: what's on each spot becomes loose bits that can fall. */
private fun loosen(effect: FallingEffect, drawn: Map<String, Drawn>, dp: Float): List<Loose> {
    val out = ArrayList<Loose>()
    for ((key, p) in drawn) {
        val r = p.spot.rect
        val sky = p.spot.sky
        when (effect) {
            FallingEffect.Snow -> {
                val thick = p.thick ?: continue
                val cols = sky.indices.filter { thick[it] > 0.8f * dp }
                if (cols.isEmpty()) continue
                // About one clump for every 9 dp of snow, at most 16 a spot.
                val n = (cols.size / (9f * dp)).toInt().coerceIn(1, 16)
                val rnd = Random(key.hashCode() * 13 + 5)
                repeat(n) {
                    val c = cols[rnd.nextInt(cols.size)]
                    out += Loose(Offset(r.left + c, r.top + sky[c] - thick[c] / 2f), thick[c].coerceAtLeast(2f * dp), 0)
                }
            }
            FallingEffect.Off -> {}
            else -> {
                val count = p.step / 100f * maxPieces(effect, key) + 0.15f
                for (piece in p.pieces.take(count.toInt())) out += Loose(Offset(r.left + piece.x, r.top + sky[piece.x]), 0f, piece.image)
            }
        }
    }
    return out
}

/** What falls off after a shake, [t] seconds in. */
private fun DrawScope.drawFalling(effect: FallingEffect, images: List<ImageBitmap>, d: Drop, t: Float, origin: Offset) {
    val gravity = 1400.dp.toPx()
    val fade = 1f - ((t - 0.8f) / 0.5f).coerceIn(0f, 1f)
    if (fade <= 0f) return
    val rnd = Random(5)
    when (effect) {
        FallingEffect.Snow -> for (l in d.loose) {
            val vx = (rnd.nextFloat() - 0.5f) * 90.dp.toPx()
            val vy = -rnd.nextFloat() * 120.dp.toPx()
            val tt = (t - rnd.nextFloat() * 0.12f).coerceAtLeast(0f)
            val r = l.size * (0.45f + rnd.nextFloat() * 0.35f)
            val at = l.at - origin + Offset(vx * tt, vy * tt + 0.5f * gravity * tt * tt)
            drawCircle(Color(0xFFDCE8F0).copy(alpha = 0.95f * fade), r, at + Offset(0f, r * 0.25f))
            drawCircle(Color.White.copy(alpha = 0.97f * fade), r * 0.9f, at)
        }
        FallingEffect.Off -> {}
        else -> {
            if (images.isEmpty()) return
            for (l in d.loose) {
                // Blown sideways and up a little, then they drift down slower than snow.
                val vx = (if (rnd.nextBoolean()) 1 else -1) * (80f + rnd.nextFloat() * 140f).dp.toPx()
                val vy = -(60f + rnd.nextFloat() * 120f).dp.toPx()
                val at = l.at - origin + Offset(vx * t, vy * t + 0.5f * gravity * 0.45f * t * t)
                drawPicture(images[l.image % images.size], at, t * (300f + rnd.nextFloat() * 300f), alpha = fade)
            }
        }
    }
}
