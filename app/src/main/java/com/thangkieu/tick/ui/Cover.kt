package com.thangkieu.tick.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import com.thangkieu.tick.data.AppSettings
import com.thangkieu.tick.data.Backdrop

/** The cover runs edge to edge behind the title and the top of the quick-add card. */
val CoverHeight = 280.dp

/** True when your own photo is the cover, so words over it have to be white. */
fun photoCover(settings: AppSettings, photo: ImageBitmap?) = settings.backdrop == Backdrop.Photo && photo != null

@Composable
fun HomeCover(settings: AppSettings, photo: ImageBitmap?, dark: Boolean, onSettings: () -> Unit) {
    val page = MaterialTheme.colorScheme.background
    Box(
        Modifier.fillMaxWidth().height(CoverHeight)
            .clickable(onClickLabel = "Edit home cover", onClick = onSettings),
    ) {
        if (settings.backdrop == Backdrop.None || (settings.backdrop == Backdrop.Photo && photo == null)) {
            Canvas(Modifier.fillMaxSize()) {
                val sky = if (dark) listOf(Color(0xFF30354E), Color(0xFF66556C))
                    else listOf(Mood.Someday.light, Mood.Soon.light, Mood.Overdue.light)
                drawRect(Brush.verticalGradient(sky))
                drawCircle(Mood.Today.light, 26.dp.toPx(), Offset(size.width * .60f, size.height * .30f))
                drawCircle(if (dark) Color(0xFF434A60) else Color(0xFFEBE4E0),
                    size.width * .76f, Offset(size.width * .82f, size.height * .46f + size.width * .76f))
                drawCircle(if (dark) Color(0xFF284445) else Mood.Done.light,
                    size.width, Offset(size.width * .1f, size.height * .50f + size.width))
            }
        } else {
            BackdropLayer(settings, dark, photo)
        }
        Canvas(Modifier.fillMaxSize()) {
            // Shade behind the title, so white words read over any photo.
            if (photoCover(settings, photo)) {
                drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = .5f), .5f to Color.Black.copy(alpha = .3f), .75f to Color.Transparent))
            }
            // The bottom melts into the page.
            drawRect(Brush.verticalGradient(.55f to page.copy(alpha = 0f), 1f to page))
        }
    }
}
