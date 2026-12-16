package com.thangkieu.tick.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.thangkieu.tick.data.AppSettings
import com.thangkieu.tick.data.Backdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.pow
import kotlin.random.Random

/** True when something is drawn behind the task list, so cards and chips turn see-through. */
val LocalHasBackdrop = compositionLocalOf { false }

/** True when something is drawn behind the screens (a background or a falling effect), so the list lets it show. */
val LocalSeeThrough = compositionLocalOf { false }

/**
 * Colours for the date, title and icons at the top, picked from the photo behind them.
 * [darkTop] means the photo is dark there, so the blurred band at the top is dark and the
 * text, icons and the phone's status bar icons are white.
 */
data class HeaderInk(val main: Color, val soft: Color, val halo: Color, val darkTop: Boolean)

/** Null means the header uses the theme's own colours (no photo, or not measured yet). */
val LocalHeaderInk = compositionLocalOf<HeaderInk?> { null }

// The blurred band does the work a glow used to, so there is no halo.
private val DarkInk = HeaderInk(Color(0xFF141218), Color(0xFF34313A), Color.Transparent, darkTop = false)
private val LightInk = HeaderInk(Color.White, Color(0xFFF1EEF5), Color.Transparent, darkTop = true)

/** White text on a dark band when the photo is dark behind the header, dark text on a light band otherwise. */
@Composable
fun rememberHeaderInk(settings: AppSettings, dark: Boolean, photo: ImageBitmap?): HeaderInk? {
    if (settings.backdrop != Backdrop.Photo || photo == null) return null
    val conf = LocalConfiguration.current
    val aspect = if (conf.screenHeightDp > 0) conf.screenWidthDp.toFloat() / conf.screenHeightDp else 0.5f
    val lum by produceState<Float?>(null, photo, settings.photoScale, settings.photoX, settings.photoY, settings.dim, dark, aspect) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                headerLuminance(photo.asAndroidBitmap(), aspect, settings.photoScale, settings.photoX, settings.photoY, settings.dim, dark)
            }.getOrNull()
        }
    }
    val l = lum ?: return null
    return if (l < HEADER_SWITCH) LightInk else DarkInk
}

/** Below this, even the brightest part behind the header is dark, so the band goes dark. */
const val HEADER_SWITCH = 0.2f

/** Parts of the screen (left, top, right, bottom as parts of its width and height) where the header's things sit. */
private val HeaderSpots = listOf(
    floatArrayOf(0.04f, 0.00f, 0.96f, 0.045f), // status bar icons
    floatArrayOf(0.04f, 0.045f, 0.72f, 0.10f), // date
    floatArrayOf(0.82f, 0.045f, 0.98f, 0.10f), // settings icon
    floatArrayOf(0.04f, 0.10f, 0.62f, 0.165f), // title
)

/**
 * How bright the photo is (0 dark to 1 light) right behind the status bar, date, settings icon and title,
 * as it is drawn: cropped to the screen, zoomed, moved, then washed by your Dim. Each spot is averaged
 * on its own (the band blurs it) and the brightest spot counts, so a photo that is dark on one side
 * and bright on the other keeps the light band, where dark text reads on both.
 */
fun headerLuminance(bmp: Bitmap, screenAspect: Float, scale: Float, x: Float, y: Float, dim: Float, dark: Boolean): Float {
    val iw = bmp.width.toFloat()
    val ih = bmp.height.toFloat()
    if (iw < 1f || ih < 1f) return 0.5f
    val sw = screenAspect.coerceIn(0.2f, 5f)
    val sh = 1f
    val k = max(sw / iw, sh / ih)
    val s = scale.coerceAtLeast(0.1f)
    val tint = if (dark) 0f else 1f
    val wash = dim.coerceIn(0f, 0.85f)
    fun ch(raw: Int): Float {
        var f = raw / 255f
        f = f * (1f - wash) + tint * wash
        return if (f <= 0.04045f) f / 12.92f else ((f + 0.055f) / 1.055f).pow(2.4f)
    }
    var brightest = 0f
    for (spot in HeaderSpots) {
        var sum = 0.0
        var n = 0
        val cols = 10
        val rows = 4
        for (j in 0 until rows) for (i in 0 until cols) {
            val sx = spot[0] + (i + 0.5f) / cols * (spot[2] - spot[0])
            val sy = spot[1] + (j + 0.5f) / rows * (spot[3] - spot[1])
            val u = 0.5f + (sx - 0.5f - x) / s
            val v = 0.5f + (sy - 0.5f - y) / s
            val px = (iw / 2f + (u - 0.5f) * sw / k).toInt().coerceIn(0, bmp.width - 1)
            val py = (ih / 2f + (v - 0.5f) * sh / k).toInt().coerceIn(0, bmp.height - 1)
            val c = bmp.getPixel(px, py)
            sum += 0.2126f * ch((c shr 16) and 0xFF) + 0.7152f * ch((c shr 8) and 0xFF) + 0.0722f * ch(c and 0xFF)
            n++
        }
        brightest = max(brightest, (sum / n).toFloat())
    }
    return brightest
}

/** Blur needs Android 12 or newer. */
val canBlur: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** How far a photo zoomed to [scale] can move each way, as a part of the screen, before an edge shows. */
fun maxPhotoShift(scale: Float): Float = ((scale - 1f) / 2f).coerceAtLeast(0f)

/** Your background photo is a copy kept inside Purrdo's own files, never uploaded. */
object BackdropPhoto {
    private const val LONGEST = 2048

    fun file(context: Context) = File(context.filesDir, "backdrop.jpg")
    fun pendingFile(context: Context) = File(context.filesDir, "backdrop_new.jpg")

    /** Copies a picked photo into Purrdo, smaller and upright. Returns false if it can't be read. */
    suspend fun importPending(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = decode(context, uri) ?: return@runCatching false
            pendingFile(context).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bmp.recycle()
            true
        }.getOrDefault(false)
    }

    /** Makes the picked photo the one in use. */
    fun commitPending(context: Context): Boolean {
        val pending = pendingFile(context)
        if (!pending.exists()) return false
        val target = file(context)
        target.delete()
        return pending.renameTo(target)
    }

    fun dropPending(context: Context) {
        pendingFile(context).delete()
    }

    private fun decode(context: Context, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = max(info.size.width, info.size.height)
                if (longest > LONGEST) {
                    val f = LONGEST.toFloat() / longest
                    decoder.setTargetSize((info.size.width * f).toInt().coerceAtLeast(1), (info.size.height * f).toInt().coerceAtLeast(1))
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > LONGEST) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    suspend fun load(file: File): ImageBitmap? = withContext(Dispatchers.IO) {
        if (!file.exists()) null else runCatching { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull()
    }
}

/** Loads the saved photo again whenever a new one is saved. */
@Composable
fun rememberBackdropPhoto(stamp: Long): State<ImageBitmap?> {
    val context = LocalContext.current
    return produceState<ImageBitmap?>(null, stamp) { value = BackdropPhoto.load(BackdropPhoto.file(context)) }
}

/** Everything drawn behind the app: the picture, then a wash so tasks stay easy to read. */
@Composable
fun BackdropLayer(settings: AppSettings, dark: Boolean, photo: ImageBitmap?, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().clipToBounds()) {
        when (settings.backdrop) {
            Backdrop.None -> return@Box
            Backdrop.Photo -> {
                if (photo == null) return@Box
                PhotoView(photo, settings.photoScale, settings.photoX, settings.photoY, settings.blur)
            }
            else -> Canvas(Modifier.fillMaxSize()) { drawBuiltIn(settings.backdrop, dark) }
        }
        Scrim(settings.dim, dark, topFade = settings.backdrop != Backdrop.Photo)
    }
}

@Composable
fun PhotoView(photo: ImageBitmap, scale: Float, x: Float, y: Float, blur: Float, modifier: Modifier = Modifier) {
    Image(
        bitmap = photo,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .fillMaxSize()
            .then(if (blur > 0.01f && canBlur) Modifier.blur((36f * blur).dp) else Modifier)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = x * size.width
                translationY = y * size.height
            },
    )
}

/** A wash over the picture: [dim] all over, a little more at the top behind the title. */
@Composable
fun Scrim(dim: Float, dark: Boolean, modifier: Modifier = Modifier, topFade: Boolean = true) {
    val tint = if (dark) Color.Black else Color.White
    Canvas(modifier.fillMaxSize()) {
        drawRect(tint.copy(alpha = dim.coerceIn(0f, 0.85f)))
        if (topFade) drawRect(
            Brush.verticalGradient(0f to tint.copy(alpha = if (dark) 0.35f else 0.5f), 1f to Color.Transparent, endY = size.height * 0.32f),
            size = Size(size.width, size.height * 0.32f),
        )
    }
}

/** Purrdo's own backgrounds, drawn in code so there are no pictures to download. */
fun DrawScope.drawBuiltIn(b: Backdrop, dark: Boolean) {
    val w = size.width
    val h = size.height
    when (b) {
        Backdrop.Dawn -> drawRect(
            Brush.linearGradient(
                colors = if (dark) listOf(Color(0xFF3B2A2E), Color(0xFF28262E), Color(0xFF172A33), Color(0xFF0F2A36))
                else listOf(Color(0xFFFCE3D2), Color(0xFFF6EDE4), Color(0xFFD9ECEF), Color(0xFFBFDCE6)),
                start = Offset(w * 0.2f, 0f),
                end = Offset(w * 0.8f, h),
            ),
        )
        Backdrop.Waves -> {
            drawRect(if (dark) Color(0xFF0E1F22) else Color(0xFFEEF6F4))
            val (a, bb, c) = if (dark) Triple(Color(0xFF16363A), Color(0xFF13303A), Color(0xFF1B4242))
            else Triple(Color(0xFFBFE0D6), Color(0xFFD3E9F0), Color(0xFFA9D3C9))
            drawOval(bb, topLeft = Offset(w * 0.15f, h * 0.48f), size = Size(w * 1.6f, h * 0.7f))
            drawOval(a, topLeft = Offset(-w * 0.65f, h * 0.62f), size = Size(w * 1.6f, h * 0.8f))
            drawOval(c, topLeft = Offset(-w * 0.2f, h * 0.82f), size = Size(w * 1.4f, h * 0.6f))
        }
        Backdrop.Paper -> {
            drawRect(if (dark) Color(0xFF1C1A17) else Color(0xFFF7F3EC))
            val dot = if (dark) Color(0xFF3A352D) else Color(0xFFD7CFC2)
            val step = 16.dp.toPx()
            val r = 1.3.dp.toPx()
            var y = step / 2
            while (y < h) {
                var x = step / 2
                while (x < w) { drawCircle(dot, r, Offset(x, y)); x += step }
                y += step
            }
        }
        Backdrop.Night -> {
            drawRect(
                Brush.verticalGradient(
                    if (dark) listOf(Color(0xFF0B1F2E), Color(0xFF123247), Color(0xFF1C4459))
                    else listOf(Color(0xFF7E95B8), Color(0xFFB7C3DA), Color(0xFFE6E3EE)),
                ),
            )
            val rnd = Random(7)
            repeat(70) {
                val sx = rnd.nextFloat() * w
                val sy = rnd.nextFloat() * h * (if (dark) 0.85f else 0.45f)
                val sr = (0.6f + rnd.nextFloat() * 1.2f).dp.toPx()
                drawCircle(Color.White.copy(alpha = 0.35f + rnd.nextFloat() * 0.5f), sr, Offset(sx, sy))
            }
        }
        else -> {}
    }
}
