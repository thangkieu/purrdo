package com.thangkieu.tick.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.thangkieu.tick.R
import com.thangkieu.tick.data.AppSettings
import com.thangkieu.tick.data.Backdrop

private object Pastels {
    val sage = Color(0xFFD8E6D6)
    val butter = Color(0xFFF7E1A0)
    val peach = Color(0xFFF8D3C0)
    val lavender = Color(0xFFDDD7F0)
    val sky = Color(0xFFCDDEEE)
    val neutral = Color(0xFFEBE4E0)
}

@Composable
fun coverHeight() = (LocalConfiguration.current.screenHeightDp * .22f).dp.coerceIn(84.dp, 240.dp)

@Composable
fun JournalCat(modifier: Modifier, peeking: Boolean = false) {
    Image(
        painterResource(if (peeking) R.drawable.ic_cat_calm_peek else R.drawable.ic_cat_happy),
        contentDescription = null,
        modifier = modifier,
        alignment = Alignment.BottomCenter,
    )
}

@Composable
fun HomeCover(settings: AppSettings, photo: ImageBitmap?, dark: Boolean, onSettings: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(coverHeight()).clip(MaterialTheme.shapes.large)
            .clickable(onClickLabel = "Edit home cover", onClick = onSettings),
    ) {
        if (settings.backdrop == Backdrop.None || (settings.backdrop == Backdrop.Photo && photo == null)) {
            Canvas(Modifier.fillMaxSize()) {
                val sky = if (dark) listOf(Color(0xFF30354E), Color(0xFF66556C))
                    else listOf(Pastels.sky, Pastels.lavender, Pastels.peach)
                drawRect(Brush.verticalGradient(sky))
                drawCircle(Pastels.butter, size.height * .16f, Offset(size.width * .74f, size.height * .29f))
                drawCircle(if (dark) Color(0xFF434A60) else Pastels.neutral,
                    size.width * .76f, Offset(size.width * .82f, size.height * .59f + size.width * .76f))
                drawCircle(if (dark) Color(0xFF284445) else Pastels.sage,
                    size.width, Offset(size.width * .1f, size.height * .63f + size.width))
            }
            JournalCat(Modifier.align(Alignment.BottomCenter).fillMaxHeight(.71f), peeking = true)
        } else {
            BackdropLayer(settings, dark, photo)
        }
    }
}
