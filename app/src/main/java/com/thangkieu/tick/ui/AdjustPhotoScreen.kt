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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Fit your photo: drag to move, pinch to zoom, then set how washed out and soft it is.
 * The preview has the screen's own shape, so what you see is what the task list gets.
 */
@Composable
fun AdjustPhotoScreen(
    photo: ImageBitmap?,
    dark: Boolean,
    initialScale: Float,
    initialX: Float,
    initialY: Float,
    initialDim: Float,
    initialBlur: Float,
    onChooseAnother: () -> Unit,
    onCancel: () -> Unit,
    onUse: (scale: Float, x: Float, y: Float, dim: Float, blur: Float) -> Unit,
) {
    BackHandler(onBack = onCancel)
    var scale by remember(photo) { mutableFloatStateOf(initialScale) }
    var x by remember(photo) { mutableFloatStateOf(initialX) }
    var y by remember(photo) { mutableFloatStateOf(initialY) }
    var dim by remember { mutableFloatStateOf(initialDim) }
    var blur by remember { mutableFloatStateOf(initialBlur) }
    val config = LocalConfiguration.current
    val screenRatio = config.screenWidthDp.toFloat() / config.screenHeightDp.coerceAtLeast(1)

    Column(Modifier.fillMaxSize().background(Color(0xFF0E1A20))) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White) }
            Text("Your photo", style = MaterialTheme.typography.titleLarge, color = Color.White, modifier = Modifier.weight(1f))
            TextButton(onClick = onChooseAnother) { Text("Choose another", color = Color(0xFFBFE3EF)) }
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
                if (photo != null) PhotoView(photo, scale, x, y, blur)
                Scrim(dim, dark)
                PreviewTasks()
                Surface(
                    color = Color(0x8C10222B),
                    contentColor = Color.White,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
                ) {
                    Text("Drag to move · pinch to zoom", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier.padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 20.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DimControl(dim, onChange = { dim = it })
                if (canBlur) {
                    BlurControl(blur, onChange = { blur = it })
                }
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = {
                        val limit = maxPhotoShift(scale)
                        onUse(scale, x.coerceIn(-limit, limit), y.coerceIn(-limit, limit), dim, blur)
                    },
                    enabled = photo != null,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Use this background") }
            }
        }
    }
}

/** A few made-up tasks so you can judge how readable the photo is. */
@Composable
private fun PreviewTasks() {
    Column(Modifier.fillMaxWidth().padding(16.dp).padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Today", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
        listOf("Call the plumber" to "8:30 AM", "Send the slides" to "2:00 PM", "Pick up dry cleaning" to "5:30 PM").forEach { (t, m) ->
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f), shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(18.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)))
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(t, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(m, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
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

/** Names for the four blur steps. */
fun blurName(level: Float): String = when ((level * 3f).roundToInt()) {
    0 -> "Off"
    1 -> "Light"
    2 -> "Medium"
    else -> "Strong"
}

@Composable
fun BlurControl(blur: Float, onChange: (Float) -> Unit, onDone: () -> Unit = {}) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Blur", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(blurName(blur), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = blur, onValueChange = onChange, onValueChangeFinished = onDone, valueRange = 0f..1f, steps = 2)
    }
}
