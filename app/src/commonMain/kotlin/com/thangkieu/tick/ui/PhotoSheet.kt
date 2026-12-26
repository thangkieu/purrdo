@file:OptIn(ExperimentalMaterial3Api::class)

package com.thangkieu.tick.ui

import com.thangkieu.tick.platform.Device
import com.thangkieu.tick.platform.LocalAppContext
import com.thangkieu.tick.platform.canBlur
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.zIndex
import com.thangkieu.tick.data.AppSettings
import com.thangkieu.tick.data.PhotoChange
import com.thangkieu.tick.data.PhotoRef
import com.thangkieu.tick.data.PhotoTap
import com.thangkieu.tick.data.Photos
import com.thangkieu.tick.data.RemovedPhoto
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * Everything about the photos and videos at the top in one place: pick which one shows, put them in order, place or
 * remove one, add more, and choose how they behave and look. Holding the photo opens it.
 */
@Composable
fun PhotoSheet(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onShow: (String) -> Unit,
    onPlace: () -> Unit,
    onReorder: (List<String>) -> Unit,
    onRemove: (String) -> Unit,
    /** The photo just removed, while Undo can still bring it back. */
    removed: RemovedPhoto?,
    onUndoRemove: () -> Unit,
    onTap: (PhotoTap) -> Unit,
    onChange: (PhotoChange) -> Unit,
    onMatchPhoto: (Boolean) -> Unit,
    onDim: (Float) -> Unit,
    onBlur: (Float) -> Unit,
) {
    val shown = settings.photo
    val several = settings.photos.size > 1
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SheetTitle("Your photos")
            if (several) Hint("Tap one to show it. Hold and drag to change the order.")
            PhotoGrid(settings.photos, shown?.id, onAdd, onShow, onReorder)
            if (shown != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = onPlace, modifier = Modifier.weight(1f)) { Text("Move or zoom") }
                    TextButton(onClick = { onRemove(shown.id) }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                }
            }
            // Under the buttons, so they stay put when you remove several.
            if (removed != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(start = 16.dp, end = 4.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Removed", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = onUndoRemove) { Text("Undo") }
                }
            }
            if (shown != null) {
                Choice("Tapping the photo", PhotoTap.entries, settings.photoTap, { it.label }, onTap)
                if (settings.photoTap == PhotoTap.Next && !several) Hint("With only one photo, a tap opens Your photos so you can add more.")
                if (several) Choice("Change automatically", PhotoChange.entries, settings.photoChange, { it.label }, onChange)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Match my photo", style = MaterialTheme.typography.titleMedium)
                        Hint("Takes the app's colour from the photo at the top")
                    }
                    Switch(checked = settings.matchPhoto && !settings.matchWallpaper, onCheckedChange = onMatchPhoto)
                }
                var dim by remember(settings.dim) { mutableFloatStateOf(settings.dim) }
                DimControl(dim, onChange = { dim = it }, onDone = { onDim(dim) })
                if (canBlur) {
                    var blur by remember(settings.blur) { mutableFloatStateOf(settings.blur) }
                    BlurControl(blur, onChange = { blur = it }, onDone = { onBlur(blur) })
                }
            }
            Hint(
                "Videos play without sound, up to ${COVER_SECONDS} seconds, and only while Purrdo is open. " +
                    if (several) "Copies stay inside Purrdo and go into the backups you turn on or save."
                    else "Pick several and they can take turns. Copies stay inside Purrdo and go into the backups you turn on or save.",
            )
        }
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun <T> Choice(title: String, options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, option ->
                SegmentedButton(
                    selected = option == selected,
                    onClick = { onPick(option) },
                    shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                    icon = {},
                ) { Text(label(option), maxLines = 1, softWrap = false) }
            }
        }
    }
}

private const val COLUMNS = 3

/** Your photos three across, with Add at the end. Hold one and drag it to another place; the others make room. */
@Composable
private fun PhotoGrid(photos: List<PhotoRef>, shownId: String?, onAdd: () -> Unit, onShow: (String) -> Unit, onReorder: (List<String>) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // The order while you drag. It becomes the real one when you let go.
    var order by remember(photos) { mutableStateOf(photos) }
    var held by remember { mutableStateOf<String?>(null) }
    val current by rememberUpdatedState(photos)
    val save by rememberUpdatedState(onReorder)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 10.dp
        val side = (maxWidth - gap * (COLUMNS - 1)) / COLUMNS
        val step = with(density) { (side + gap).toPx() }
        val count = photos.size + if (photos.size < Photos.MAX) 1 else 0
        val rows = (count + COLUMNS - 1) / COLUMNS
        fun place(slot: Int): Offset {
            val column = slot % COLUMNS
            return Offset((if (rtl) COLUMNS - 1 - column else column) * step, slot / COLUMNS * step)
        }
        fun slotAt(at: Offset): Int {
            val column = (at.x / step).roundToInt().coerceIn(0, COLUMNS - 1)
            val row = (at.y / step).roundToInt().coerceIn(0, rows - 1)
            return (row * COLUMNS + if (rtl) COLUMNS - 1 - column else column).coerceIn(0, order.lastIndex)
        }
        fun move(id: String, to: Int): Boolean {
            val from = order.indexOfFirst { it.id == id }
            if (from < 0 || to == from || to !in order.indices) return false
            order = order.toMutableList().apply { add(to, removeAt(from)) }
            return true
        }
        Box(Modifier.fillMaxWidth().height(side * rows + gap * (rows - 1).coerceAtLeast(0))) {
            // Laid out in the saved order, so a tile being dragged keeps its touch while the others move.
            photos.forEach { ref ->
                key(ref.id) {
                    val slot = order.indexOfFirst { it.id == ref.id }.coerceAtLeast(0)
                    val lifted = held == ref.id
                    val at = remember(step) { Animatable(place(slot), Offset.VectorConverter) }
                    val scope = rememberCoroutineScope()
                    LaunchedEffect(slot, lifted, step) { if (!lifted) at.animateTo(place(slot)) }
                    val grown by animateFloatAsState(if (lifted) 1.08f else 1f, label = "lift")
                    val moves = buildList {
                        if (slot > 0) add(CustomAccessibilityAction("Move earlier") { move(ref.id, slot - 1).also { save(order.map { o -> o.id }) } })
                        if (slot < order.lastIndex) add(CustomAccessibilityAction("Move later") { move(ref.id, slot + 1).also { save(order.map { o -> o.id }) } })
                    }
                    PhotoTile(
                        ref, slot + 1, ref.id == shownId,
                        Modifier
                            .zIndex(if (lifted) 1f else 0f)
                            .absoluteOffset { at.value.round() }
                            .size(side)
                            .graphicsLayer { scaleX = grown; scaleY = grown }
                            .pointerInput(ref.id, photos, step) {
                                var finger = Offset.Zero
                                fun drop() {
                                    held = null
                                    if (order != current) save(order.map { it.id })
                                }
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        if (current.size > 1) {
                                            finger = at.value
                                            held = ref.id
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                    },
                                    onDragEnd = ::drop,
                                    onDragCancel = ::drop,
                                ) { change, by ->
                                    if (held != ref.id) return@detectDragGesturesAfterLongPress
                                    change.consume()
                                    finger += by
                                    scope.launch { at.snapTo(finger) }
                                    if (move(ref.id, slotAt(finger))) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                        moves,
                    ) { onShow(ref.id) }
                }
            }
            if (count > photos.size) AddTile(Modifier.absoluteOffset { place(photos.size).round() }.size(side), onAdd)
        }
    }
}

@Composable
private fun AddTile(modifier: Modifier, onAdd: () -> Unit) {
    Column(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onAdd),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Text(if (Device.canPlayVideo) "Add photo\nor video" else "Add photo", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PhotoTile(ref: PhotoRef, number: Int, on: Boolean, modifier: Modifier, moves: List<CustomAccessibilityAction>, onClick: () -> Unit) {
    val context = LocalAppContext.current
    val image by produceState<ImageBitmap?>(null, ref.id) { value = BackdropPhoto.load(BackdropPhoto.file(context, ref.id), small = true) }
    val video = remember(ref.id) { CoverVideo.file(context, ref.id).exists() }
    Box(
        modifier
            .aspectRatio(1f)
            .then(if (on) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp)).padding(5.dp) else Modifier)
            .clip(RoundedCornerShape(if (on) 13.dp else 18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .semantics { selected = on; contentDescription = if (video) "Video $number" else "Photo $number"; customActions = moves },
    ) {
        image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (video) Icon(
            Icons.Filled.PlayArrow,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(24.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(3.dp),
        )
    }
}
