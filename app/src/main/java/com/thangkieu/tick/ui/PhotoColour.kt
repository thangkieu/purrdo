package com.thangkieu.tick.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/** A colour from lightness (0 to 1), strength (0 to about 0.3) and hue in degrees, even to the eye across hues. */
fun oklch(l: Float, c: Float, hue: Float): Color {
    val r = hue * PI.toFloat() / 180f
    return Color(l, c * cos(r), c * sin(r), 1f, ColorSpaces.Oklab).convert(ColorSpaces.Srgb)
}

private fun Color.hueAndChroma(): Pair<Float, Float> {
    val lab = convert(ColorSpaces.Oklab)
    val hue = (atan2(lab.blue, lab.green) * 180f / PI.toFloat() + 360f) % 360f
    return hue to hypot(lab.green, lab.blue)
}

/** The bright accent for a colour: same hue, light enough to stand out on a dark picture. */
fun glowOf(c: Color): Color {
    val (h, chroma) = c.hueAndChroma()
    return oklch(0.82f, (chroma * 1.25f).coerceIn(0.03f, 0.13f), h)
}

/** The warmer, deeper end of the gradient on the round New task button and the day bars. */
fun Color.deeper(): Color {
    val lab = convert(ColorSpaces.Oklab)
    val (h, chroma) = hueAndChroma()
    return oklch(lab.red - 0.1f, chroma * 1.2f, h - 28f)
}

/** Nearly black with a hint of the accent's hue, for the shade behind words on the picture. */
fun shadeOf(accent: Color): Color = oklch(0.15f, 0.022f, accent.hueAndChroma().first)

/** The app colour a photo asks for: its strongest hue, or a quiet grey when the photo has hardly any colour. */
fun seedFromPixels(px: IntArray): Int {
    if (px.isEmpty()) return oklch(0.5f, 0.02f, 250f).toArgb()
    val bins = FloatArray(24)
    var total = 0f
    for (p in px) {
        val (h, c) = Color(p).hueAndChroma()
        total += c
        bins[(h / 15f).toInt() % 24] += c.pow(1.5f)
    }
    val best = bins.indices.maxBy { bins[it] + 0.6f * (bins[(it + 1) % 24] + bins[(it + 23) % 24]) }
    val chroma = if (total / px.size < 0.012f) 0.02f else 0.11f
    return oklch(0.5f, chroma, best * 15f + 7f).toArgb()
}

/** How strong the shade behind the title has to be (0 to 1) so white words read on the photo's brightest part. */
fun shadeNeeded(px: IntArray): Float {
    fun lin(v: Float): Float = if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    fun lum(r: Float, g: Float, b: Float) = 0.2126f * lin(r) + 0.7152f * lin(g) + 0.0722f * lin(b)
    fun lum(p: Int, a: Float): Float {
        val k = 1f - a
        return lum(
            ((p shr 16) and 0xFF) / 255f * k + 0.04f * a,
            ((p shr 8) and 0xFF) / 255f * k + 0.07f * a,
            (p and 0xFF) / 255f * k + 0.09f * a,
        )
    }
    if (px.isEmpty()) return MIN_SHADE
    // The brightest 2% is left out, so one tiny sparkle doesn't darken the whole photo.
    val bright = px.sortedByDescending { lum(it, 0f) }[(px.size * 0.02f).toInt()]
    var a = MIN_SHADE
    while (a < 0.9f && lum(bright, a) > 0.115f) a += 0.01f
    return a
}

private const val MIN_SHADE = 0.5f
