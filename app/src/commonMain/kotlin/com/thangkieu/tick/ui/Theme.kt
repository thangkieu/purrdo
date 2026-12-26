package com.thangkieu.tick.ui

import com.thangkieu.tick.platform.Hanken
import com.thangkieu.tick.platform.trueWeight
import com.thangkieu.tick.platform.wallpaperColorScheme
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.thangkieu.tick.data.AppSettings

/** Builds the app's colours from one seed colour, matching the design. [glow] gives the dark theme the brighter accent used in the app itself. */
fun tickColorScheme(seedArgb: Int, dark: Boolean, glow: Boolean = false): ColorScheme {
    val seed = Color(seedArgb)
    val white = Color.White
    // In the app itself the darkest tone leans to the accent, so sheets match the page under them.
    val black = if (glow && dark) shadeOf(seed) else Color(0xFF0B1418)
    return if (!dark) {
        lightColorScheme(
            primary = seed,
            onPrimary = white,
            primaryContainer = lerp(seed, white, 0.80f),
            onPrimaryContainer = lerp(seed, black, 0.55f),
            secondary = lerp(seed, Color(0xFF50636C), 0.5f),
            onSecondary = white,
            secondaryContainer = lerp(seed, white, 0.86f),
            onSecondaryContainer = lerp(seed, black, 0.6f),
            tertiary = Color(0xFF3B7D4F),
            background = lerp(seed, white, 0.95f),
            onBackground = Color(0xFF10222B),
            surface = lerp(seed, white, 0.95f),
            onSurface = Color(0xFF10222B),
            surfaceVariant = lerp(seed, white, 0.88f),
            onSurfaceVariant = Color(0xFF50636C),
            surfaceContainerLowest = white,
            surfaceContainerLow = lerp(seed, white, 0.97f),
            surfaceContainer = lerp(seed, white, 0.92f),
            surfaceContainerHigh = lerp(seed, white, 0.89f),
            surfaceContainerHighest = lerp(seed, white, 0.85f),
            outline = Color(0xFF7A8A91),
            outlineVariant = lerp(seed, white, 0.78f),
            error = Color(0xFFC2410C),
            onError = white,
            inverseSurface = Color(0xFF1F2E35),
            inverseOnSurface = Color(0xFFEAF1F3),
            inversePrimary = lerp(seed, white, 0.55f),
        )
    } else {
        darkColorScheme(
            primary = if (glow) glowOf(seed) else lerp(seed, white, 0.50f),
            onPrimary = lerp(seed, black, 0.70f),
            primaryContainer = lerp(seed, black, 0.40f),
            onPrimaryContainer = lerp(seed, white, 0.85f),
            secondary = lerp(seed, white, 0.6f),
            onSecondary = lerp(seed, black, 0.7f),
            secondaryContainer = lerp(seed, black, 0.55f),
            onSecondaryContainer = lerp(seed, white, 0.85f),
            tertiary = Color(0xFF8FD3A2),
            background = lerp(seed, black, 0.88f),
            onBackground = Color(0xFFE6ECEE),
            surface = lerp(seed, black, 0.88f),
            onSurface = Color(0xFFE6ECEE),
            surfaceVariant = lerp(seed, black, 0.75f),
            onSurfaceVariant = Color(0xFFB4C2C8),
            surfaceContainerLowest = lerp(seed, black, 0.92f),
            surfaceContainerLow = lerp(seed, black, 0.84f),
            surfaceContainer = lerp(seed, black, 0.80f),
            surfaceContainerHigh = lerp(seed, black, 0.76f),
            surfaceContainerHighest = lerp(seed, black, 0.72f),
            outline = Color(0xFF8A9AA1),
            outlineVariant = lerp(seed, black, 0.6f),
            error = Color(0xFFFFB4A0),
            onError = Color(0xFF5A1A00),
            inverseSurface = Color(0xFFE6ECEE),
            inverseOnSurface = Color(0xFF1F2E35),
            inversePrimary = seed,
        )
    }
}

private fun Typography.inHanken() = copy(
    displayLarge = displayLarge.copy(fontFamily = Hanken).trueWeight(),
    displayMedium = displayMedium.copy(fontFamily = Hanken).trueWeight(),
    displaySmall = displaySmall.copy(fontFamily = Hanken).trueWeight(),
    headlineLarge = headlineLarge.copy(fontFamily = Hanken).trueWeight(),
    headlineMedium = headlineMedium.copy(fontFamily = Hanken).trueWeight(),
    headlineSmall = headlineSmall.copy(fontFamily = Hanken).trueWeight(),
    titleLarge = titleLarge.copy(fontFamily = Hanken).trueWeight(),
    titleMedium = titleMedium.copy(fontFamily = Hanken).trueWeight(),
    titleSmall = titleSmall.copy(fontFamily = Hanken).trueWeight(),
    bodyLarge = bodyLarge.copy(fontFamily = Hanken).trueWeight(),
    bodyMedium = bodyMedium.copy(fontFamily = Hanken).trueWeight(),
    bodySmall = bodySmall.copy(fontFamily = Hanken).trueWeight(),
    labelLarge = labelLarge.copy(fontFamily = Hanken).trueWeight(),
    labelMedium = labelMedium.copy(fontFamily = Hanken).trueWeight(),
    labelSmall = labelSmall.copy(fontFamily = Hanken).trueWeight(),
)

private val TickTypography = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.Medium),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    ).inHanken()
}

/** The colour change eases over about 400 ms instead of snapping. */
@Composable
private fun ColorScheme.animated(): ColorScheme {
    return copy(
        primary = a(primary),
        onBackground = a(onBackground),
        onSurface = a(onSurface),
        onSurfaceVariant = a(onSurfaceVariant),
        outline = a(outline),
        error = a(error),
        errorContainer = a(errorContainer),
        onPrimary = a(onPrimary),
        primaryContainer = a(primaryContainer),
        onPrimaryContainer = a(onPrimaryContainer),
        secondary = a(secondary),
        secondaryContainer = a(secondaryContainer),
        onSecondaryContainer = a(onSecondaryContainer),
        background = a(background),
        surface = a(surface),
        surfaceVariant = a(surfaceVariant),
        surfaceContainerLowest = a(surfaceContainerLowest),
        surfaceContainerLow = a(surfaceContainerLow),
        surfaceContainer = a(surfaceContainer),
        surfaceContainerHigh = a(surfaceContainerHigh),
        surfaceContainerHighest = a(surfaceContainerHighest),
        outlineVariant = a(outlineVariant),
        inversePrimary = a(inversePrimary),
    )
}

@Composable
private fun a(c: Color): Color = animateColorAsState(c, tween(420), label = "scheme").value

@Composable
fun TickTheme(settings: AppSettings, photoSeed: Int? = null, content: @Composable () -> Unit) {
    val dark = settings.isDark(isSystemInDarkTheme())
    val scheme = (if (settings.matchWallpaper) wallpaperColorScheme(dark) else null)
        ?: tickColorScheme(photoSeed?.takeIf { settings.matchPhoto } ?: settings.color.seed, dark, glow = true)
    MaterialTheme(colorScheme = scheme.animated(), typography = TickTypography, content = content)
}

/** The see-through panel tasks sit on: lighter than the ground in the dark theme, white glass in the light one. */
fun ColorScheme.panel(): Color = if (surface.luminance() < 0.4f) surfaceContainerHighest.copy(alpha = 0.62f) else Color.White.copy(alpha = 0.78f)

/** The thin bright edge of a panel. */
fun ColorScheme.panelEdge(): Color = Color.White.copy(alpha = if (surface.luminance() < 0.4f) 0.1f else 0.9f)
