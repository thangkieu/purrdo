@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.thangkieu.tick.ui

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.thangkieu.tick.data.AppColor
import com.thangkieu.tick.data.AppSettings
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.TaskEntity
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun SheetTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
fun chipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
)

/** The New task sheet. It slides up from the bottom with a spring. */
@Composable
fun NewTaskSheet(
    lists: List<ListEntity>,
    initialDate: LocalDate?,
    initialListId: Long?,
    onDismiss: () -> Unit,
    onAdd: (TaskEntity) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val today = LocalDate.now()
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(initialDate) }
    var minute by remember { mutableStateOf<Int?>(null) }
    var listId by remember { mutableStateOf(initialListId) }
    var remind by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun submit() {
        if (title.isBlank()) return
        onAdd(
            TaskEntity(
                title = title.trim(),
                dueDate = date?.toEpochDay(),
                dueMinute = if (date != null) minute else null,
                remind = remind && date != null,
                listId = listId,
            ),
        )
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SheetTitle("New task")
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = { Text("What needs doing?") },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                singleLine = true,
            )
            Label("When")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val isCustom = date != null && date != today && date != today.plusDays(1)
                FilterChip(date == today, { date = today }, { Text("Today") }, colors = chipColors())
                FilterChip(date == today.plusDays(1), { date = today.plusDays(1) }, { Text("Tomorrow") }, colors = chipColors())
                FilterChip(
                    isCustom,
                    { pickDate = true },
                    { Text(if (isCustom) formatDay(date!!, today) else "Pick a date") },
                    leadingIcon = { Icon(Icons.Filled.DateRange, null, Modifier.size(18.dp)) },
                    colors = chipColors(),
                )
                FilterChip(date == null, { date = null; remind = false }, { Text("No date") }, colors = chipColors())
            }
            if (date != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (minute == null) {
                        FilterChip(false, { pickTime = true }, { Text("Add a time") }, leadingIcon = { Icon(TickIcons.Clock, null, Modifier.size(18.dp)) }, colors = chipColors())
                    } else {
                        InputChip(
                            selected = true,
                            onClick = { pickTime = true },
                            label = { Text(formatMinute(minute!!)) },
                            leadingIcon = { Icon(TickIcons.Clock, null, Modifier.size(18.dp)) },
                            trailingIcon = { Icon(Icons.Filled.Close, "Remove time", Modifier.size(18.dp).clickable { minute = null }) },
                        )
                    }
                }
            }
            if (lists.isNotEmpty()) {
                Label("List")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(listId == null, { listId = null }, { Text("None") }, colors = chipColors())
                    lists.forEach { l ->
                        FilterChip(listId == l.id, { listId = l.id }, { Text(l.name) }, leadingIcon = { ListDot(l.color, size = 10.dp) }, colors = chipColors())
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Remind me", style = MaterialTheme.typography.titleMedium)
                    Text(
                        when {
                            date == null -> "Pick a day first"
                            minute == null -> "At 9:00 AM that day"
                            else -> "At ${formatMinute(minute!!)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = remind && date != null, onCheckedChange = { remind = it }, enabled = date != null)
            }
            Button(
                onClick = { submit() },
                enabled = title.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Add task", style = MaterialTheme.typography.titleMedium) }
        }
    }

    if (pickDate) DateDialog(date ?: today, onDismiss = { pickDate = false }) { date = it; pickDate = false }
    if (pickTime) TimeDialog(minute ?: (9 * 60), onDismiss = { pickTime = false }) { minute = it; pickTime = false }
}

@Composable
fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun DateDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val ms = state.selectedDateMillis
                if (ms != null) onPick(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()) else onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) { DatePicker(state) }
}

@Composable
fun TimeDialog(initialMinute: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(
        initialHour = initialMinute / 60,
        initialMinute = initialMinute % 60,
        is24Hour = android.text.format.DateFormat.is24HourFormat(context),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(state.hour * 60 + state.minute) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        text = { TimePicker(state) },
    )
}

/** Pick the app colour. The whole app eases into the new colour. */
@Composable
fun ColourSheet(settings: AppSettings, onDismiss: () -> Unit, onPick: (AppColor) -> Unit, onWallpaper: (Boolean) -> Unit) {
    val canMatch = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            SheetTitle("App colour")
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                maxItemsInEachRow = 3,
            ) {
                AppColor.entries.forEach { c ->
                    val selected = !settings.matchWallpaper && settings.color == c
                    Swatch(c, selected, dimmed = settings.matchWallpaper) { onPick(c); if (settings.matchWallpaper) onWallpaper(false) }
                }
            }
            if (canMatch) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Match my wallpaper", style = MaterialTheme.typography.titleMedium)
                        Text("Uses your phone's colours instead", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = settings.matchWallpaper, onCheckedChange = onWallpaper)
                }
            }
        }
    }
}

@Composable
private fun Swatch(c: AppColor, selected: Boolean, dimmed: Boolean, onClick: () -> Unit) {
    val checkScale by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium), label = "swatch")
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(horizontal = 8.dp)) {
        Box(
            Modifier
                .size(64.dp)
                .border(if (selected) 3.dp else 0.dp, if (selected) Color(c.seed) else Color.Transparent, CircleShape)
                .padding(5.dp)
                .background(Color(c.seed).copy(alpha = if (dimmed) 0.45f else 1f), CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.scale(checkScale))
        }
        Text(c.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Make a new list with a name and a dot colour. */
@Composable
fun NewListSheet(onDismiss: () -> Unit, onCreate: (String, Int) -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(ListColors[2]) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun create() {
        if (name.isBlank()) return
        onCreate(name.trim(), color)
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SheetTitle("New list")
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(30) },
                placeholder = { Text("List name, like Home repairs") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { create() }),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ListColors.forEach { c ->
                    val sel = c == color
                    val s by animateFloatAsState(if (sel) 1.15f else 1f, spring(dampingRatio = 0.5f), label = "dot")
                    Box(
                        Modifier
                            .size(36.dp)
                            .scale(s)
                            .border(if (sel) 2.dp else 0.dp, if (sel) Color(c) else Color.Transparent, CircleShape)
                            .padding(4.dp)
                            .background(Color(c), CircleShape)
                            .clickable { color = c },
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Button(onClick = { create() }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp)) {
                Text("Create list", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
