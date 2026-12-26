package com.thangkieu.tick.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.FontHinting
import androidx.compose.ui.text.FontRasterizationSettings
import androidx.compose.ui.text.FontSmoothing
import androidx.compose.ui.text.PlatformParagraphStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlin.math.max

actual val Hanken = FontFamily(
    Font("font/hanken_grotesk_regular.ttf", FontWeight.Normal),
    Font("font/hanken_grotesk_medium.ttf", FontWeight.Medium),
    Font("font/hanken_grotesk_semibold.ttf", FontWeight.SemiBold),
    Font("font/hanken_grotesk_bold.ttf", FontWeight.Bold),
)

// With any hinting on, macOS draws every letter about one weight heavier.
@OptIn(ExperimentalTextApi::class)
private val asDrawn = PlatformTextStyle(
    spanStyle = null,
    paragraphStyle = PlatformParagraphStyle(
        FontRasterizationSettings(FontSmoothing.AntiAlias, FontHinting.None, subpixelPositioning = true, autoHintingForced = false),
    ),
)

actual fun TextStyle.trueWeight(): TextStyle = copy(platformStyle = asDrawn)

@Composable
actual fun wallpaperColorScheme(dark: Boolean): ColorScheme? = null

actual val canBlur: Boolean get() = true

private fun read(name: String): ImageBitmap {
    val bytes = checkNotNull(AppContext::class.java.getResourceAsStream("/pictures/$name.webp")) { "No picture $name" }.use { it.readBytes() }
    return Image.makeFromEncoded(bytes).toComposeImageBitmap()
}

@Composable
actual fun ownPicture(name: String): Painter = remember(name) { BitmapPainter(read(name), filterQuality = FilterQuality.Medium) }

actual fun loadOwnPicture(context: AppContext, name: String): ImageBitmap = read(name)

actual fun copyPhoto(context: AppContext, place: String, longest: Int, target: File): Boolean = runCatching {
    target.parentFile?.mkdirs()
    val picture = runCatching { Image.makeFromEncoded(File(place).readBytes()).toComposeImageBitmap() }.getOrNull()
        ?: return convertWithMac(place, longest, target)
    val f = longest.toFloat() / max(picture.width, picture.height)
    var small = picture
    if (f < 1f) {
        val w = (picture.width * f).toInt().coerceAtLeast(1)
        val h = (picture.height * f).toInt().coerceAtLeast(1)
        while (small.width >= w * 2 && small.height >= h * 2) small = small.scaledTo(small.width / 2, small.height / 2)
        small = small.scaledTo(w, h)
    }
    val jpeg = Image.makeFromBitmap(small.asSkiaBitmap()).encodeToData(EncodedImageFormat.JPEG, 90) ?: return false
    target.writeBytes(jpeg.bytes)
    true
}.getOrDefault(false)

/** Photos Purrdo can't read itself, such as an iPhone's HEIC ones, go through the Mac's own converter. */
private fun convertWithMac(place: String, longest: Int, target: File): Boolean {
    if (!onMac) return false
    val p = ProcessBuilder("/usr/bin/sips", "-s", "format", "jpeg", "-Z", "$longest", place, "--out", target.path)
        .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    return p.waitFor(30, TimeUnit.SECONDS) && p.exitValue() == 0 && target.exists()
}

actual fun readPhoto(file: File, shrink: Int): ImageBitmap? {
    if (!file.exists()) return null
    return runCatching {
        val whole = Image.makeFromEncoded(file.readBytes()).toComposeImageBitmap()
        if (shrink <= 1) whole else whole.scaledTo((whole.width / shrink).coerceAtLeast(1), (whole.height / shrink).coerceAtLeast(1))
    }.getOrNull()
}

private val smooth = Paint().apply { filterQuality = FilterQuality.Low }

private fun ImageBitmap.redrawn(from: IntOffset, size: IntSize, to: IntSize): ImageBitmap =
    ImageBitmap(to.width, to.height).also { Canvas(it).drawImageRect(this, from, size, IntOffset.Zero, to, smooth) }

actual fun ImageBitmap.scaledTo(width: Int, height: Int): ImageBitmap = redrawn(IntOffset.Zero, IntSize(this.width, this.height), IntSize(width, height))

actual fun ImageBitmap.part(left: Int, top: Int, width: Int, height: Int): ImageBitmap = redrawn(IntOffset(left, top), IntSize(width, height), IntSize(width, height))

actual fun pictureOf(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    val bytes = ByteBuffer.allocate(pixels.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply { asIntBuffer().put(pixels) }.array()
    val bitmap = Bitmap()
    bitmap.installPixels(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL), bytes, width * 4)
    return bitmap.apply { setImmutable() }.asComposeImageBitmap()
}
