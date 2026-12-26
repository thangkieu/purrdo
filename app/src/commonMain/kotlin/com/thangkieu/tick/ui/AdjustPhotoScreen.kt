package com.thangkieu.tick.ui

import com.thangkieu.tick.platform.Device
import com.thangkieu.tick.platform.canBlur
import com.thangkieu.tick.platform.BackHandler
import com.thangkieu.tick.platform.screenSize
import com.thangkieu.tick.platform.topStrip
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thangkieu.tick.data.PhotoRef
import kotlin.math.roundToInt

/**
 * Fit your photo: drag to move, pinch to zoom, then set how dark and soft it is.
 * The preview has the header's own shape, with the slim bar you get after scrolling under it.
 */
@Composable
fun AdjustPhotoScreen(
    photo: ImageBitmap?,
    initial: PhotoRef,
    initialDim: Float,
    initialBlur: Float,
    onChooseAnother: () -> Unit,
    onCancel: () -> Unit,
    onUse: (PhotoRef, dim: Float, blur: Float) -> Unit,
    /** True when [photo] is the still of a video. */
    video: Boolean = false,
) {
    BackHandler(onBack = onCancel)
    var ref by remember(photo) { mutableStateOf(initial) }
    var dim by remember { mutableFloatStateOf(initialDim) }
    var blur by remember { mutableFloatStateOf(initialBlur) }
    val config = screenSize()
    val density = LocalDensity.current
    val screenH = config.height.value.coerceIn(500f, 900f)
    val shade = shadeOf(MaterialTheme.colorScheme.primary)

    Column(Modifier.fillMaxSize().background(shade)) {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(topStrip).padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White) }
            Text(if (video) "Place your video" else "Place your photo", style = MaterialTheme.typography.titleLarge, color = Color.White, modifier = Modifier.weight(1f))
            TextButton(onClick = onChooseAnother) { Text("Choose another", color = glowOf(MaterialTheme.colorScheme.primary)) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (Device.isPhone) "Drag to move, pinch to zoom" else "Drag to move, scroll to zoom", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // The real header, scaled to the width left inside the margins.
                val scale = maxWidth / config.width
                val tall = with(density) { (screenH * 0.44f * scale).dp.toPx() }
                val bar = with(density) { (slimBarHeight() + 24.dp).toPx() * scale }
                val w = with(density) { maxWidth.toPx() }
                val picture: @Composable () -> Unit = {
                    if (photo != null) Canvas(Modifier.fillMaxSize().then(if (blur > 0.01f && canBlur) Modifier.blur((36f * blur * scale).dp) else Modifier)) { drawPhoto(photo, ref) }
                }
                val title: @Composable (Int, Modifier) -> Unit = { size, m ->
                    Text("Today", style = MaterialTheme.typography.displaySmall.copy(fontSize = size.sp), color = Color.White, modifier = m.padding(horizontal = 20.dp, vertical = 12.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .semantics { contentDescription = "Photo preview" }
                            .pointerInput(photo) {
                                if (photo != null) detectTransformGestures { _, pan, zoom, _ ->
                                    ref = dragPhoto(ref, photo.width, photo.height, w, tall, pan.x, pan.y, zoom)
                                }
                            }
                            .pointerInput(photo) {
                                if (photo != null && !Device.isPhone) awaitPointerEventScope {
                                    while (true) {
                                        // Before the page gets it, so zooming doesn't also scroll.
                                        val e = awaitPointerEvent(PointerEventPass.Initial)
                                        if (e.type != PointerEventType.Scroll) continue
                                        val by = e.changes.fold(0f) { sum, c -> sum + c.scrollDelta.y }
                                        ref = dragPhoto(ref, photo.width, photo.height, w, tall, 0f, 0f, (1f - by * 0.05f).coerceIn(0.5f, 2f))
                                        e.changes.forEach { it.consume() }
                                    }
                                }
                            },
                    ) {
                        PictureWithShade(tall, { 0f }, { 0f }, 0.5f, dim, shade, picture)
                        title(46, Modifier.align(Alignment.BottomStart))
                    }
                    Text("After you scroll", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
                    Box(Modifier.fillMaxWidth().height(with(density) { bar.toDp() }).clip(RoundedCornerShape(16.dp))) {
                        Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true)) { PictureWithShade(tall, { tall - bar }, { 1f }, 0.5f, dim, shade, picture) }
                        title(26, Modifier.align(Alignment.BottomStart))
                    }
                }
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        ) {
            Column(
                Modifier.padding(horizontal = 20.dp).padding(top = 18.dp, bottom = 20.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DimControl(dim, onChange = { dim = it })
                if (canBlur) {
                    BlurControl(blur, onChange = { blur = it })
                }
                Button(
                    onClick = { onUse(ref, dim, blur) },
                    enabled = photo != null,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text(if (video) "Use this video" else "Use this photo") }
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
