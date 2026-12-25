package com.thangkieu.tick.ui

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Where snow, leaves or petals can rest on a shape, and how much sits there.
 *
 * A shape is given as its skyline: for each pixel column, how far down from the top of its box
 * the first solid pixel is (NaN where the column is empty). Only flat-ish tops hold anything,
 * so the sides of letters and the steep part of rounded corners stay clear.
 *
 * Plain Kotlin with no Android in it, so it can be unit tested.
 */
object PileShape {

    /** Skyline of a rounded rectangle [w] x [h] px with corner radius [r] px. */
    fun roundedRectSkyline(w: Int, r: Float): FloatArray = FloatArray(w) { x ->
        val cx = x + 0.5f
        val d = when {
            cx < r -> r - cx
            cx > w - r -> cx - (w - r)
            else -> 0f
        }
        if (d <= 0f) 0f else r - sqrt(max(r * r - d * d, 0f))
    }

    /**
     * How thick the snow is in each column. [fill] runs 0..1 as the pile builds; [maxPx] is the
     * most it ever gets; [dp] is pixels per dp. [narrow] is for letters: a softer slope rule and
     * smaller bumps.
     */
    fun snowThickness(sky: FloatArray, fill: Float, maxPx: Float, dp: Float, seed: Int, narrow: Boolean): FloatArray {
        val n = sky.size
        val out = FloatArray(n)
        if (n == 0 || fill <= 0f) return out
        val hold = holding(sky, dp, narrow)
        val want = FloatArray(n)
        for (c in 0 until n) {
            if (hold[c] <= 0f) continue
            // Patchy start: each spot begins at its own moment.
            val onset = 0.55f * noise(c / (10f * dp), seed).pow(1.3f)
            val local = ((fill - onset) / (1f - onset + 1e-6f)).coerceIn(0f, 1f)
            if (local <= 0f) continue
            val lump = (0.5f + 0.5f * noise(c / ((if (narrow) 5.3f else 11.4f) * dp), seed + 1)) *
                (0.94f + 0.06f * noise(c / (5.3f * dp), seed + 3))
            want[c] = maxPx * local.pow(0.75f) * hold[c] * lump
        }
        // Each ledge gets one soft pillow: full in the middle, rounding off to nothing at its ends,
        // and never taller than about half the ledge is wide.
        var i = 0
        while (i < n) {
            if (!(hold[i] > 0.3f && want[i] > 0f)) { i++; continue }
            var j = i
            while (j < n && hold[j] > 0.3f && want[j] > 0f) j++
            val len = j - i
            for (c in i until j) {
                val w = min(want[c], 0.5f * len + 0.4f * dp)
                val d = min(c - i, j - 1 - c) + 0.5f
                val reach = max(min(len / 2f, w * 1.8f), 1f)
                out[c] = w * sqrt((d / reach).coerceIn(0f, 1f))
            }
            i = j
        }
        val smoothed = blur(out, max(1, (0.7f * dp).roundToInt()))
        val min = 0.42f * dp
        for (c in 0 until n) out[c] = if (sky[c].isNaN() || smoothed[c] < min) 0f else smoothed[c]
        return out
    }

    /** One thing lying on a shape: column, tilt in degrees, which picture it is. */
    data class Piece(val x: Int, val degrees: Float, val image: Int)

    /** The same tilt without being upside down, for things with a right way up such as a lion's head. */
    fun uprightTilt(degrees: Float): Float = when {
        degrees > 90f -> degrees - 180f
        degrees < -90f -> degrees + 180f
        else -> degrees
    }

    /**
     * Where up to [max] pieces lie, in the order they arrive. Spacing is loose and uneven, and each
     * one tilts to match the surface under it.
     */
    fun pieces(sky: FloatArray, max: Int, dp: Float, seed: Int, kinds: Int): List<Piece> {
        val k = max(1, (1.5f * dp).roundToInt())
        val flat = ArrayList<Int>()
        for (c in k until sky.size - k) {
            val a = sky[c - k]; val b = sky[c + k]
            if (sky[c].isNaN() || a.isNaN() || b.isNaN()) continue
            if (abs(b - a) < 2 * k * 0.35f) flat += c
        }
        if (flat.isEmpty() || max <= 0) return emptyList()
        val lo = flat.first(); val hi = flat.last()
        val rnd = Random(seed)
        return List(max) { i ->
            val frac = ((i + 0.5f) / max + (rnd.nextFloat() * 1.2f - 0.6f) / max).coerceIn(0.02f, 0.98f)
            val target = lo + ((hi - lo) * frac).roundToInt()
            val x = flat.minByOrNull { abs(it - target) }!!
            val slope = Math.toDegrees(atan2((sky[x + k] - sky[x - k]).toDouble(), (2 * k).toDouble())).toFloat()
            val tilt = slope + (rnd.nextFloat() * 32f - 16f) + if (rnd.nextBoolean()) 180f else 0f
            Piece(x, tilt, rnd.nextInt(kinds))
        }
    }

    /** 1 where a column's top is flat enough to hold snow, fading to 0 as it gets steep. */
    private fun holding(sky: FloatArray, dp: Float, narrow: Boolean): FloatArray {
        val n = sky.size
        val k = max(1, (1.15f * dp).roundToInt())
        val raw = FloatArray(n) { c ->
            if (c - k < 0 || c + k >= n) return@FloatArray 0f
            val a = sky[c - k]; val b = sky[c + k]
            if (sky[c].isNaN() || a.isNaN() || b.isNaN()) 0f
            else (1.3f - abs(b - a) / (2f * k) * (if (narrow) 1.5f else 2.2f)).coerceIn(0f, 1f)
        }
        val soft = blur(raw, max(1, (0.57f * dp).roundToInt()))
        for (c in 0 until n) if (sky[c].isNaN()) soft[c] = 0f
        return soft
    }

    /** A moving average of radius [r], twice over, which is close enough to a soft blur. */
    internal fun blur(a: FloatArray, r: Int): FloatArray {
        var src = a
        repeat(2) {
            val dst = FloatArray(src.size)
            var sum = 0f
            val n = src.size
            for (c in -r..r) sum += src[c.coerceIn(0, n - 1)]
            for (c in 0 until n) {
                dst[c] = sum / (2 * r + 1)
                sum += src[(c + r + 1).coerceIn(0, n - 1)] - src[(c - r).coerceIn(0, n - 1)]
            }
            src = dst
        }
        return src
    }

    private fun hash(i: Int, seed: Int): Float {
        var h = i * 374761393 + seed * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        return ((h xor (h ushr 16)) and 0xFFFFFF) / 16777215f
    }

    /** Smooth value noise in 0..1, the same every time for the same input. */
    internal fun noise(x: Float, seed: Int): Float {
        val i = floor(x).toInt()
        var t = x - i
        t = t * t * (3 - 2 * t)
        val a = hash(i, seed); val b = hash(i + 1, seed)
        return a + (b - a) * t
    }
}
