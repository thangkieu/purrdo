@file:OptIn(ExperimentalMaterial3Api::class)

package com.thangkieu.tick.ui

import com.thangkieu.tick.platform.Device
import com.thangkieu.tick.platform.LocalAppContext
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.thangkieu.tick.data.AppSettings
import com.thangkieu.tick.data.PhotoChange
import com.thangkieu.tick.data.PhotoRef
import com.thangkieu.tick.data.Photos

/** Your header photos: pick which one shows, place or remove it, add more, and choose how often they change. */
@Composable
fun PhotoSheet(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onShow: (String) -> Unit,
    onPlace: () -> Unit,
    onRemove: (String) -> Unit,
    onChange: (PhotoChange) -> Unit,
) {
    val shown = settings.photo
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SheetTitle("Your photos")
            val room = settings.photos.size < Photos.MAX
            val tiles: List<PhotoRef?> = settings.photos + if (room) listOf(null) else emptyList()
            tiles.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { ref ->
                        if (ref == null) AddTile(Modifier.weight(1f), onAdd)
                        else PhotoTile(ref, settings.photos.indexOf(ref) + 1, ref.id == shown?.id, Modifier.weight(1f)) { onShow(ref.id) }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (shown != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = onPlace, modifier = Modifier.weight(1f)) { Text("Move or zoom") }
                    TextButton(onClick = { onRemove(shown.id) }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                }
            }
            if (settings.photos.size > 1) {
                Text("Change automatically", style = MaterialTheme.typography.titleMedium)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    PhotoChange.entries.forEachIndexed { i, mode ->
                        SegmentedButton(
                            selected = settings.photoChange == mode,
                            onClick = { onChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = i, count = PhotoChange.entries.size),
                            icon = {},
                        ) { Text(mode.label, maxLines = 1, softWrap = false) }
                    }
                }
            }
            Text(
                "Videos play without sound, up to ${COVER_SECONDS} seconds, and only while Purrdo is open. " +
                    if (settings.photos.size > 1) "Copies stay on your ${Device.name}, inside Purrdo."
                    else "Pick several and they can take turns. Copies stay on your ${Device.name}, inside Purrdo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
private fun PhotoTile(ref: PhotoRef, number: Int, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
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
            .semantics { selected = on; contentDescription = if (video) "Video $number" else "Photo $number" },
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
