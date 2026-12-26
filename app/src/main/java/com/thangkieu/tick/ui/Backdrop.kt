package com.thangkieu.tick.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.thangkieu.tick.data.Backdrop
import com.thangkieu.tick.data.PhotoRef
import com.thangkieu.tick.data.Photos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/** Blur needs Android 12 or newer. */
val canBlur: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Where a photo is drawn inside a box: its top left corner and size, all in the box's own units. */
data class PhotoFrame(val left: Float, val top: Float, val width: Float, val height: Float)

/**
 * Fills a box with a photo, zoomed by [zoom], with the point ([x], [y]) of the photo as near to the
 * middle of the box as it can be without showing an edge.
 */
fun framePhoto(imageW: Int, imageH: Int, boxW: Float, boxH: Float, zoom: Float, x: Float, y: Float): PhotoFrame {
    val k = max(boxW / imageW, boxH / imageH) * zoom.coerceAtLeast(1f)
    val w = imageW * k
    val h = imageH * k
    return PhotoFrame(
        left = (boxW / 2f - x * w).coerceIn(min(0f, boxW - w), 0f),
        top = (boxH / 2f - y * h).coerceIn(min(0f, boxH - h), 0f),
        width = w,
        height = h,
    )
}

/** Moves a photo by a drag. Starts from what is really on show, so a drag never has slack to take up first. */
fun dragPhoto(ref: PhotoRef, imageW: Int, imageH: Int, boxW: Float, boxH: Float, panX: Float, panY: Float, zoomBy: Float): PhotoRef {
    val now = framePhoto(imageW, imageH, boxW, boxH, ref.zoom, ref.x, ref.y)
    val zoom = (ref.zoom * zoomBy).coerceIn(1f, 4f)
    val grown = zoom / ref.zoom
    val x = (boxW / 2f - now.left) / now.width - panX / (now.width * grown)
    val y = (boxH / 2f - now.top) / now.height - panY / (now.height * grown)
    val f = framePhoto(imageW, imageH, boxW, boxH, zoom, x, y)
    return ref.copy(zoom = zoom, x = (boxW / 2f - f.left) / f.width, y = (boxH / 2f - f.top) / f.height)
}

/** Your photos are copies kept inside Purrdo's own files, never uploaded. */
object BackdropPhoto {
    private const val LONGEST = 2048

    fun file(context: Context, id: String): File =
        if (id == Photos.FIRST_ID) File(context.filesDir, "backdrop.jpg") else File(File(context.filesDir, "photos"), "$id.jpg")

    /** Every photo file there is, by id. */
    fun all(context: Context): List<Pair<String, File>> =
        File(context.filesDir, "photos").listFiles().orEmpty().map { it.nameWithoutExtension to it } +
            listOf(Photos.FIRST_ID to file(context, Photos.FIRST_ID)).filter { it.second.exists() }

    fun pendingFile(context: Context) = File(context.filesDir, "backdrop_new.jpg")

    /** Copies a picked photo into Purrdo, smaller and upright. Returns false if it can't be read. */
    suspend fun importPending(context: Context, uri: Uri): Boolean = copyIn(context, uri, pendingFile(context)).also {
        // It takes the place of a video that was waiting.
        if (it) CoverVideo.pendingFile(context).delete()
    }

    /** Copies a picked photo straight in, for when several are picked at once. */
    suspend fun import(context: Context, uri: Uri, id: String): Boolean = copyIn(context, uri, file(context, id))

    private suspend fun copyIn(context: Context, uri: Uri, target: File): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = decode(context, uri) ?: return@runCatching false
            target.parentFile?.mkdirs()
            target.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bmp.recycle()
            true
        }.getOrDefault(false)
    }

    /** Keeps the photo that was waiting, as [id], with its video if it has one. */
    fun commitPending(context: Context, id: String): Boolean {
        val pending = pendingFile(context)
        if (!pending.exists()) return false
        val target = file(context, id)
        target.parentFile?.mkdirs()
        val video = CoverVideo.pendingFile(context)
        if (video.exists()) {
            val to = CoverVideo.file(context, id)
            to.parentFile?.mkdirs()
            if (!video.renameTo(to)) return false
        }
        return pending.renameTo(target)
    }

    /** Deletes a photo, with its video if it has one. */
    fun delete(context: Context, id: String) {
        file(context, id).delete()
        CoverVideo.file(context, id).delete()
    }

    fun dropPending(context: Context) {
        pendingFile(context).delete()
        CoverVideo.pendingFile(context).delete()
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

    /** Reads a photo. With [small], a much smaller copy for the row of your photos. */
    suspend fun load(file: File, small: Boolean = false): ImageBitmap? = withContext(Dispatchers.IO) {
        val opts = BitmapFactory.Options().apply { if (small) inSampleSize = 6 }
        if (!file.exists()) null else runCatching { BitmapFactory.decodeFile(file.path, opts)?.asImageBitmap() }.getOrNull()
    }
}

/**
 * The photo on show, with everything worked out from it once: a blurred copy, the app colour and the shade its title needs.
 * For a video, [image] is its still.
 */
class PhotoLook(val ref: PhotoRef, val image: ImageBitmap, val blurred: ImageBitmap, val seed: Int, val shade: Float, val video: File? = null)

/** [ready] is false only until the first photo has been read, so the app doesn't flash another look first. */
class PhotoLoad(val ready: Boolean, val look: PhotoLook?)

@Composable
fun rememberPhotoLook(ref: PhotoRef?, known: Boolean): State<PhotoLoad> {
    val context = LocalContext.current
    return produceState(PhotoLoad(false, null), ref, known) {
        if (!known) return@produceState
        val old = value.look
        value = PhotoLoad(
            true,
            ref?.let { r ->
                val same = old?.takeIf { it.ref.id == r.id }
                val image = same?.image ?: BackdropPhoto.load(BackdropPhoto.file(context, r.id)) ?: return@let null
                withContext(Dispatchers.Default) {
                    val blurred = same?.blurred ?: softCopy(image)
                    val px = shownPixels(image, r)
                    PhotoLook(r, image, blurred, seedFromPixels(px), shadeNeeded(px), CoverVideo.file(context, r.id).takeIf { it.exists() })
                }
            },
        )
    }
}

/** A 26 by 26 copy of the part of the photo the header shows. */
private fun shownPixels(image: ImageBitmap, ref: PhotoRef): IntArray {
    val n = 26
    val src = image.asAndroidBitmap()
    val f = framePhoto(src.width, src.height, n.toFloat(), n.toFloat(), ref.zoom, ref.x, ref.y)
    val k = src.width / f.width
    val side = (n * k).roundToInt().coerceIn(1, min(src.width, src.height))
    val left = (-f.left * k).roundToInt().coerceIn(0, src.width - side)
    val top = (-f.top * k).roundToInt().coerceIn(0, src.height - side)
    val part = Bitmap.createBitmap(src, left, top, side, side)
    // Halving on the way down averages the pixels, so a sharp photo isn't judged by a few of them.
    var small = part
    while (small.width > n * 2) small = Bitmap.createScaledBitmap(small, small.width / 2, small.height / 2, true)
    small = Bitmap.createScaledBitmap(small, n, n, true)
    return IntArray(n * n).also { small.getPixels(it, 0, n, 0, 0, n, n) }
}

/** A small, very soft copy of the photo. Stretched over the screen, it is the light the photo throws on the page. */
private fun softCopy(photo: ImageBitmap): ImageBitmap {
    var small = photo.asAndroidBitmap()
    while (small.width > 128 && small.height > 128) small = Bitmap.createScaledBitmap(small, small.width / 2, small.height / 2, true)
    val w = 64
    val h = 64
    small = Bitmap.createScaledBitmap(small, w, h, true)
    val px = IntArray(w * h)
    small.getPixels(px, 0, w, 0, 0, w, h)
    repeat(3) {
        boxBlur(px, w, h, 5, horizontal = true)
        boxBlur(px, w, h, 5, horizontal = false)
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

/** Draws a photo filling this area, placed as [ref] says. */
fun DrawScope.drawPhoto(image: ImageBitmap, ref: PhotoRef, alpha: Float = 1f) {
    val f = framePhoto(image.width, image.height, size.width, size.height, ref.zoom, ref.x, ref.y)
    drawImage(
        image,
        dstOffset = IntOffset(f.left.roundToInt(), f.top.roundToInt()),
        dstSize = IntSize(f.width.roundToInt(), f.height.roundToInt()),
        alpha = alpha,
        filterQuality = FilterQuality.Medium,
    )
}

/** The page behind the tasks: the app's own ground with the picture's light on it, far softer than the picture itself. */
@Composable
fun Ground(backdrop: Backdrop, look: PhotoLook?, dark: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    val strength = if (dark) 0.42f else 0.3f
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AnimatedContent(look, transitionSpec = { photoFade() }, contentKey = { it?.ref?.id }, label = "ground") { l ->
            Canvas(Modifier.fillMaxSize()) {
                when {
                    l != null -> drawImage(
                        l.blurred,
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                        alpha = strength,
                        filterQuality = FilterQuality.High,
                    )
                    backdrop == Backdrop.None || backdrop == Backdrop.Photo -> drawGlow(accent, dark, strength = 0.35f)
                    else -> drawBuiltIn(backdrop, dark)
                }
            }
        }
        // Purrdo's own drawings are quieted the same way as a photo.
        if (look == null && backdrop in Backdrop.builtIn) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 1f - strength)))
        }
    }
}

/** The new photo fades in over the old one, which stays put until it is covered, so nothing flashes in between. */
private fun photoFade(): ContentTransform =
    ContentTransform(fadeIn(tween(PHOTO_FADE)), fadeOut(tween(1, delayMillis = PHOTO_FADE)), targetContentZIndex = photoLayer++)

private const val PHOTO_FADE = 700

/** The new photo slides in from the right over the old one, which moves away more slowly underneath. */
private fun photoSlide(): ContentTransform = ContentTransform(
    slideInHorizontally(tween(PHOTO_SLIDE, easing = FastOutSlowInEasing)) { it },
    // It stays a little longer than the slide, so quick taps never show a gap.
    slideOutHorizontally(tween(PHOTO_SLIDE, easing = FastOutSlowInEasing)) { -it / 3 } + fadeOut(tween(1, delayMillis = PHOTO_SLIDE + 150)),
    targetContentZIndex = photoLayer++,
)

private const val PHOTO_SLIDE = 450

/** Each new photo goes above the ones before it, also when an earlier photo comes back mid-fade. */
private var photoLayer = 1f

/**
 * The picture at the top: your photo, one of Purrdo's drawings, or a glow in the app colour.
 * [slide] says whether a new photo slides in, because you asked for it with a tap, or fades in quietly by itself.
 * A video plays only while [play] is true, and once it has settled in place.
 */
@Composable
fun HeaderPicture(backdrop: Backdrop, look: PhotoLook?, blur: Float, modifier: Modifier = Modifier, play: Boolean = true, slide: () -> Boolean = { false }) {
    val accent = MaterialTheme.colorScheme.primary
    // Counts the changes, so a photo that comes back mid-slide arrives like a new one instead of from where it was.
    val id = look?.ref?.id
    val last = remember { arrayOf(id) }
    val turn = remember { intArrayOf(0) }
    if (last[0] != id) { last[0] = id; turn[0]++ }
    AnimatedContent(
        look to turn[0],
        transitionSpec = { if (slide()) photoSlide() else photoFade() },
        contentKey = { it.second },
        label = "headerPicture",
        modifier = modifier,
    ) { (l, _) ->
        val soft = if (l != null && blur > 0.01f && canBlur) Modifier.blur((36f * blur).dp) else Modifier
        if (l?.video != null) {
            val settled = transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible
            val player = remember(l.video) { CoverPlayer(l.video) }
            val still by animateFloatAsState(if (player.showing) 0f else 1f, tween(300), label = "coverStill")
            Box(Modifier.fillMaxSize().then(soft)) {
                CoverVideoLayer(player, l.ref, l.image.width, l.image.height, play && settled)
                Canvas(Modifier.fillMaxSize()) { if (still > 0f) drawPhoto(l.image, l.ref, still) }
            }
        } else Canvas(Modifier.fillMaxSize().then(soft)) {
            when {
                l != null -> drawPhoto(l.image, l.ref)
                backdrop == Backdrop.None || backdrop == Backdrop.Photo -> {
                    drawRect(shadeOf(accent))
                    drawGlow(accent, dark = true, strength = 1f)
                }
                // Always the deeper version, because the words on it are white in both themes.
                else -> drawBuiltIn(backdrop, dark = true)
            }
        }
    }
}

/** Soft lights in the app colour, for when there is no picture. */
fun DrawScope.drawGlow(accent: Color, dark: Boolean, strength: Float) {
    val glow = if (dark) glowOf(accent) else accent
    fun light(c: Color, x: Float, y: Float, r: Float, a: Float) {
        val at = Offset(size.width * x, size.height * y)
        val radius = size.maxDimension * r
        drawCircle(
            Brush.radialGradient(
                0f to c.copy(alpha = a * strength), 0.35f to c.copy(alpha = a * 0.6f * strength),
                0.7f to c.copy(alpha = a * 0.15f * strength), 1f to c.copy(alpha = 0f),
                center = at, radius = radius,
            ),
            radius, at,
        )
    }
    light(glow.deeper(), 0.95f, 0.05f, 0.75f, 0.8f)
    light(glow, 0.45f, -0.2f, 0.6f, 0.5f)
    light(glow.deeper().deeper(), -0.05f, 0.8f, 0.7f, 0.45f)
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
