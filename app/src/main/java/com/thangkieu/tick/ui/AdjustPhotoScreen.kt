package com.thangkieu.tick.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Reuse the banner proportions so adjusting the crop previews the home screen. */
@Composable
fun AdjustPhotoScreen(
    photo: ImageBitmap?,
    dark: Boolean,
    initialScale: Float,
    initialX: Float,
    initialY: Float,
    initialDim: Float,
    onChooseAnother: () -> Unit,
    onCancel: () -> Unit,
    onUse: (scale: Float, x: Float, y: Float, dim: Float) -> Unit,
) {
    BackHandler(onBack = onCancel)
    var scale by remember(photo) { mutableFloatStateOf(initialScale) }
    var x by remember(photo) { mutableFloatStateOf(initialX) }
    var y by remember(photo) { mutableFloatStateOf(initialY) }
    var dim by remember { mutableFloatStateOf(initialDim) }
    val config = LocalConfiguration.current
    val screenRatio = (config.screenWidthDp - 32).coerceAtLeast(1) / coverHeight().value

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface) }
            Text("Home cover", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            TextButton(onClick = onChooseAnother) { Text("Choose another", color = MaterialTheme.colorScheme.primary) }
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .aspectRatio(screenRatio, matchHeightConstraintsFirst = true)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 4f)
                            val limit = maxPhotoShift(scale)
                            x = (x + pan.x / size.width).coerceIn(-limit, limit)
                            y = (y + pan.y / size.height).coerceIn(-limit, limit)
                        }
                    },
            ) {
                if (photo != null) PhotoView(photo, scale, x, y)
                Scrim(dim, dark, topFade = false)
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier.padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 20.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DimControl(dim, onChange = { dim = it })
                Text("Pinch to zoom · drag to position", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = {
                        val limit = maxPhotoShift(scale)
                        onUse(scale, x.coerceIn(-limit, limit), y.coerceIn(-limit, limit), dim)
                    },
                    enabled = photo != null,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Use this cover") }
            }
        }
    }
}

@Composable
fun DimControl(dim: Float, onChange: (Float) -> Unit, onDone: () -> Unit = {}) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Dim", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("${(dim * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = dim, onValueChange = onChange, onValueChangeFinished = onDone, valueRange = 0f..0.7f)
    }
}
