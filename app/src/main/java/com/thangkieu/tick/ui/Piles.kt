package com.thangkieu.tick.ui

import android.content.Context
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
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
 * "Let it pile up": snow, leaves or petals settle on three spots only (the list title, New task and
 * the voice button) and a shake knocks them off. Nothing here runs unless the switch is on.
 */

/** Where each spot sits on screen, and how far below its top edge the pile rests (the title's letters start a little lower). */
@Stable
class PileAnchors {
    internal class Spot(val owner: Any, val rect: Rect, val inset: Dp, val corner: Dp)
    internal val spots = mutableStateMapOf<String, Spot>()
}

val LocalPileAnchors = staticCompositionLocalOf<PileAnchors?> { null }

/** Marks this element as a place things can pile up. Does nothing while the switch is off. */
fun Modifier.pileAnchor(key: String, inset: Dp = 0.dp, corner: Dp = 0.dp): Modifier = composed {
    val anchors = LocalPileAnchors.current ?: return@composed this
    val owner = remember { Any() }
    DisposableEffect(anchors, key) {
        onDispose { if (anchors.spots[key]?.owner === owner) anchors.spots.remove(key) }
    }
    this.onGloballyPositioned { anchors.spots[key] = PileAnchors.Spot(owner, it.boundsInRoot(), inset, corner) }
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

/** How full the piles get, and the most leaves or petals on a spot. */
private const val SECONDS_TO_FULL = 120f
private fun maxPieces(effect: FallingEffect, key: String): Int = when (effect) {
    FallingEffect.Leaves -> when (key) { "title" -> 3; "voice" -> 1; else -> 4 }
    FallingEffect.Blossoms -> when (key) { "title" -> 4; "voice" -> 2; else -> 6 }
    else -> 0
}
private fun snowHeight(key: String): Dp = when (key) { "title" -> 8.dp; "voice" -> 7.dp; else -> 9.dp }

/** What was on the spots at the moment of a shake, so it can tumble off. */
private class Drop(val fill: Float, val spots: Map<String, Rect>)

/**
 * Draws the piles over the screen. Between shakes it only redraws twice a second, as the piles grow;
 * after a shake it runs for about a second while the clumps fall, then goes quiet again.
 */
@Composable
fun PileLayer(effect: FallingEffect, anchors: PileAnchors, dark: Boolean, modifier: Modifier = Modifier) {
    if (effect == FallingEffect.Off || animationsRemoved()) return
    var fill by rememberSaveable(effect) { mutableFloatStateOf(0f) }
    var drop by remember { mutableStateOf<Drop?>(null) }
    var dropT by remember { mutableFloatStateOf(0f) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val view = LocalView.current
    val density = LocalDensity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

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
            drop = Drop(fill, anchors.spots.mapValues { (_, s) -> s.rect.deflateTop(with(density) { s.inset.toPx() }) })
            fill = 0f
            dropT = 0f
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

    val outline = if (dark) Color(0xFFCFE3EE) else Color(0xFF8FAAB8)
    Canvas(modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        val d = drop
        if (d != null) {
            for ((key, r) in d.spots) drawFalling(effect, key, r.translate(-origin), d.fill, dropT, outline)
            return@Canvas
        }
        if (fill <= 0f) return@Canvas
        for ((key, s) in anchors.spots) {
            val r = s.rect.translate(-origin).deflateTop(s.inset.toPx())
            val side = s.corner.toPx() * 0.45f
            val area = Rect(r.left + side, r.top, r.right - side, r.bottom)
            if (area.width <= 0f) continue
            when (effect) {
                FallingEffect.Snow -> drawSnowPile(area, snowHeight(key).toPx() * fill, key.hashCode(), outline)
                FallingEffect.Leaves, FallingEffect.Blossoms -> drawSettled(effect, key, area, (fill * maxPieces(effect, key) + 0.15f).toInt())
                FallingEffect.Off -> {}
            }
        }
    }
}

private fun Rect.deflateTop(by: Float) = Rect(left, top + by, right, bottom)

/** A soft mound of snow sitting on the top edge of [area]. */
private fun DrawScope.drawSnowPile(area: Rect, height: Float, seed: Int, outline: Color) {
    if (height < 0.6f) return
    val rnd = Random(seed)
    val n = 7
    val tops = FloatArray(n + 1) { i ->
        val edge = minOf(i, n - i)
        val h = if (edge == 0) 0.15f else (0.35f + 0.65f * rnd.nextFloat()) * if (edge == 1) 0.75f else 1f
        area.top - height * h
    }
    val path = Path().apply {
        moveTo(area.left, area.top + 1f)
        lineTo(area.left, tops[0])
        for (i in 1..n) {
            val x0 = area.left + area.width * (i - 1) / n
            val x1 = area.left + area.width * i / n
            val cx = (x0 + x1) / 2f
            cubicTo(cx, tops[i - 1], cx, tops[i], x1, tops[i])
        }
        lineTo(area.right, area.top + 1f)
        close()
    }
    drawPath(path, Color.White.copy(alpha = 0.96f))
    drawPath(path, outline.copy(alpha = 0.8f), style = Stroke(1f))
}

/** Leaves or petals lying along the top edge of [area]. */
private fun DrawScope.drawSettled(effect: FallingEffect, key: String, area: Rect, count: Int) {
    if (count <= 0) return
    val max = maxPieces(effect, key)
    val rnd = Random(key.hashCode() * 7 + effect.ordinal)
    val leaf = effect == FallingEffect.Leaves
    val len = (if (leaf) 12.dp else 9.dp).toPx()
    val shape = if (leaf) leafPath(len) else petalPath(len)
    val colors = if (leaf) leafColors else blossomColors
    for (i in 0 until max) {
        // Same places every time, so a pile only adds pieces as it grows.
        val x = area.left + area.width * ((i + 0.15f + rnd.nextFloat() * 0.7f) / max)
        val rot = (rnd.nextFloat() - 0.5f) * 50f + if (!leaf && rnd.nextBoolean()) 90f else 0f
        val lift = rnd.nextFloat() * 2f
        val color = colors[rnd.nextInt(colors.size)]
        if (i >= count) continue
        drawRotated(shape, Offset(x, area.top - len * 0.22f - lift), rot, color)
    }
}

/** What falls off a spot after a shake, [t] seconds in. */
private fun DrawScope.drawFalling(effect: FallingEffect, key: String, area: Rect, fill: Float, t: Float, outline: Color) {
    val rnd = Random(key.hashCode() * 13 + 5)
    val gravity = 1400.dp.toPx()
    val fade = (1f - ((t - 0.8f) / 0.5f).coerceIn(0f, 1f))
    if (fade <= 0f) return
    when (effect) {
        FallingEffect.Snow -> {
            val count = (4 + area.width / 28.dp.toPx()).toInt().coerceAtMost(14)
            repeat(count) {
                val x0 = area.left + area.width * rnd.nextFloat()
                val vx = (rnd.nextFloat() - 0.5f) * 90.dp.toPx()
                val vy = -rnd.nextFloat() * 120.dp.toPx()
                val delayS = rnd.nextFloat() * 0.12f
                val tt = (t - delayS).coerceAtLeast(0f)
                val r = (2.5f + rnd.nextFloat() * 3f).dp.toPx() * (0.5f + fill * 0.5f)
                val at = Offset(x0 + vx * tt, area.top - r + vy * tt + 0.5f * gravity * tt * tt)
                drawCircle(Color.White.copy(alpha = 0.95f * fade), r, at)
                drawCircle(outline.copy(alpha = 0.6f * fade), r, at, style = Stroke(1f))
            }
        }
        FallingEffect.Leaves, FallingEffect.Blossoms -> {
            val leaf = effect == FallingEffect.Leaves
            val count = (fill * maxPieces(effect, key) + 0.15f).toInt()
            val len = (if (leaf) 12.dp else 9.dp).toPx()
            val shape = if (leaf) leafPath(len) else petalPath(len)
            val colors = if (leaf) leafColors else blossomColors
            repeat(count) { i ->
                val x0 = area.left + area.width * ((i + 0.5f) / count.coerceAtLeast(1))
                // Blown sideways and up a little, then they drift down slower than snow.
                val vx = (if (rnd.nextBoolean()) 1 else -1) * (80f + rnd.nextFloat() * 140f).dp.toPx()
                val vy = -(60f + rnd.nextFloat() * 120f).dp.toPx()
                val at = Offset(x0 + vx * t, area.top + vy * t + 0.5f * gravity * 0.45f * t * t)
                drawRotated(shape, at, t * (300f + rnd.nextFloat() * 300f), colors[rnd.nextInt(colors.size)].copy(alpha = fade))
            }
        }
        FallingEffect.Off -> {}
    }
}
