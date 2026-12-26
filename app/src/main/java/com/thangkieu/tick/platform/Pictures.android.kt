package com.thangkieu.tick.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.thangkieu.tick.R
import java.io.File
import kotlin.math.max

actual val Hanken = FontFamily(
    Font(R.font.hanken_grotesk_regular, FontWeight.Normal),
    Font(R.font.hanken_grotesk_medium, FontWeight.Medium),
    Font(R.font.hanken_grotesk_semibold, FontWeight.SemiBold),
    Font(R.font.hanken_grotesk_bold, FontWeight.Bold),
)

actual fun TextStyle.trueWeight(): TextStyle = this

@Composable
actual fun wallpaperColorScheme(dark: Boolean): ColorScheme? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val context = LocalContext.current
    return if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
}

/** Blur needs Android 12 or newer. */
actual val canBlur: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

private val ownPictures = mapOf(
    "empty_cat" to R.drawable.empty_cat,
    "fall_blossom_1" to R.drawable.fall_blossom_1,
    "fall_blossom_2" to R.drawable.fall_blossom_2,
    "fall_blossom_3" to R.drawable.fall_blossom_3,
    "fall_blossom_4" to R.drawable.fall_blossom_4,
    "fall_blossom_5" to R.drawable.fall_blossom_5,
    "fall_blossom_icon" to R.drawable.fall_blossom_icon,
    "fall_leaf_1" to R.drawable.fall_leaf_1,
    "fall_leaf_2" to R.drawable.fall_leaf_2,
    "fall_leaf_3" to R.drawable.fall_leaf_3,
    "fall_leaf_4" to R.drawable.fall_leaf_4,
    "fall_leaf_5" to R.drawable.fall_leaf_5,
    "fall_leaf_icon" to R.drawable.fall_leaf_icon,
    "fall_lion_1" to R.drawable.fall_lion_1,
    "fall_lion_2" to R.drawable.fall_lion_2,
    "fall_lion_3" to R.drawable.fall_lion_3,
    "fall_lion_4" to R.drawable.fall_lion_4,
    "fall_lion_5" to R.drawable.fall_lion_5,
    "fall_lion_icon" to R.drawable.fall_lion_icon,
    "fall_mai_1" to R.drawable.fall_mai_1,
    "fall_mai_2" to R.drawable.fall_mai_2,
    "fall_mai_3" to R.drawable.fall_mai_3,
    "fall_mai_4" to R.drawable.fall_mai_4,
    "fall_mai_5" to R.drawable.fall_mai_5,
    "fall_mai_icon" to R.drawable.fall_mai_icon,
    "fall_packet_1" to R.drawable.fall_packet_1,
    "fall_packet_2" to R.drawable.fall_packet_2,
    "fall_packet_3" to R.drawable.fall_packet_3,
    "fall_packet_4" to R.drawable.fall_packet_4,
    "fall_packet_5" to R.drawable.fall_packet_5,
    "fall_packet_icon" to R.drawable.fall_packet_icon,
    "fall_snow_1" to R.drawable.fall_snow_1,
    "fall_snow_2" to R.drawable.fall_snow_2,
    "fall_snow_3" to R.drawable.fall_snow_3,
    "fall_snow_4" to R.drawable.fall_snow_4,
    "fall_snow_5" to R.drawable.fall_snow_5,
    "fall_snow_icon" to R.drawable.fall_snow_icon,
)

@Composable
actual fun ownPicture(name: String): Painter = painterResource(ownPictures.getValue(name))

actual fun loadOwnPicture(context: Context, name: String): ImageBitmap =
    BitmapFactory.decodeResource(context.resources, ownPictures.getValue(name)).asImageBitmap()

actual fun copyPhoto(context: Context, place: String, longest: Int, target: File): Boolean = runCatching {
    val bmp = decode(context, Uri.parse(place), longest) ?: return false
    target.parentFile?.mkdirs()
    target.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    bmp.recycle()
    true
}.getOrDefault(false)

private fun decode(context: Context, uri: Uri, longest: Int): Bitmap? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val long = max(info.size.width, info.size.height)
            if (long > longest) {
                val f = longest.toFloat() / long
                decoder.setTargetSize((info.size.width * f).toInt().coerceAtLeast(1), (info.size.height * f).toInt().coerceAtLeast(1))
            }
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / sample > longest) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}

actual fun readPhoto(file: File, shrink: Int): ImageBitmap? {
    if (!file.exists()) return null
    val opts = BitmapFactory.Options().apply { inSampleSize = shrink }
    return runCatching { BitmapFactory.decodeFile(file.path, opts)?.asImageBitmap() }.getOrNull()
}

actual fun ImageBitmap.scaledTo(width: Int, height: Int): ImageBitmap =
    Bitmap.createScaledBitmap(asAndroidBitmap(), width, height, true).asImageBitmap()

actual fun ImageBitmap.part(left: Int, top: Int, width: Int, height: Int): ImageBitmap =
    Bitmap.createBitmap(asAndroidBitmap(), left, top, width, height).asImageBitmap()

actual fun pictureOf(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    bmp.setPixels(pixels, 0, width, 0, 0, width, height)
    return bmp.asImageBitmap()
}
