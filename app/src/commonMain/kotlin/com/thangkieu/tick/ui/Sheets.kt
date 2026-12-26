@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.thangkieu.tick.ui

import com.thangkieu.tick.platform.Device
import com.thangkieu.tick.platform.LocalAppContext
import com.thangkieu.tick.platform.uses24Hours
import com.thangkieu.tick.platform.canBlur
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Add
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.thangkieu.tick.data.Backdrop
import com.thangkieu.tick.data.FallingEffect
import com.thangkieu.tick.ai.RambleParser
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.thangkieu.tick.data.AppColor
import com.thangkieu.tick.data.AppSettings
import com.thangkieu.tick.data.PhotoTap
import com.thangkieu.tick.data.ThemeMode
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.TaskEntity
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.contentDescription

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
/**
 * New task is one box. Type "call mum tomorrow 6pm" and the day, time and list are picked out as you type,
 * or set them with the icons under the box. Picking or typing a day turns the reminder on
 * (at the time, or 9 AM when there's no time).
 */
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
    var text by remember { mutableStateOf("") }
    // What the user set with the icons. Null "touched" means: go by what the words say.
    var dateTouched by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }
    var timeTouched by remember { mutableStateOf(false) }
    var pickedMinute by remember { mutableStateOf<Int?>(null) }
    var listTouched by remember { mutableStateOf(false) }
    var pickedList by remember { mutableStateOf<Long?>(null) }
    var dateMenu by remember { mutableStateOf(false) }
    var listMenu by remember { mutableStateOf(false) }
    var prioMenu by remember { mutableStateOf(false) }
    var prioTouched by remember { mutableStateOf(false) }
    var pickedPrio by remember { mutableStateOf(0) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    val names = remember(lists) { lists.map { it.name } }
    val parsed = remember(text, names) { RambleParser.parseOne(text, today, names) }
    val parsedListId = parsed?.listName?.let { n -> lists.firstOrNull { it.name.equals(n, true) }?.id }

    val minute = if (timeTouched) pickedMinute else parsed?.dueMinute
    val date = when {
        dateTouched -> pickedDate ?: if (timeTouched && pickedMinute != null) today else null
        parsed?.dueDate != null -> parsed.dueDate
        timeTouched && pickedMinute != null -> today
        else -> initialDate
    }
    val listId = if (listTouched) pickedList else parsedListId ?: initialListId
    // A day you picked or typed turns the reminder on. The Today screen's default day doesn't.
    val remind = date != null && (dateTouched || timeTouched || parsed?.dueDate != null || parsed?.dueMinute != null)
    val title = parsed?.title ?: text.trim()
    var repeatOff by remember { mutableStateOf(false) }
    val repeat = parsed?.repeat?.takeIf { !repeatOff && date != null }
    val priority = if (prioTouched) pickedPrio else parsed?.priority ?: 0

    fun submit() {
        if (text.isBlank()) return
        onAdd(
            TaskEntity(
                title = title.ifBlank { text.trim() }.replaceFirstChar { it.uppercase() },
                dueDate = date?.toEpochDay(),
                dueMinute = if (date != null) minute else null,
                remind = remind,
                listId = listId,
                repeatRule = repeat?.encode(),
                priority = priority,
            ),
        )
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("Call mum tomorrow 6pm") },
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                shape = RoundedCornerShape(18.dp),
                textStyle = MaterialTheme.typography.titleMedium,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                singleLine = true,
                trailingIcon = {
                    val ready = text.isNotBlank()
                    val sendScale by animateFloatAsState(if (ready) 1f else 0.8f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "send")
                    FilledIconButton(onClick = { submit() }, enabled = ready, modifier = Modifier.padding(end = 6.dp).size(44.dp).scale(sendScale)) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Add task", modifier = Modifier.size(20.dp))
                    }
                },
            )
            FlowRow(modifier = Modifier.riseIn(3), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    PickChip(
                        icon = { Icon(Icons.Filled.DateRange, contentDescription = "Date", Modifier.size(18.dp)) },
                        label = date?.let { formatDay(it, today) },
                        auto = !dateTouched && parsed?.dueDate != null,
                        onClick = { dateMenu = true },
                    )
                    TickMenu(dateMenu, { dateMenu = false }) {
                        MenuRow("Today", selected = date == today, leading = { TodayIcon(size = 18.dp) }, onClick = { dateTouched = true; pickedDate = today; dateMenu = false })
                        MenuRow("Tomorrow", selected = date == today.plusDays(1), leading = { Icon(TickIcons.CalendarBlank, null, Modifier.size(18.dp)) }, onClick = { dateTouched = true; pickedDate = today.plusDays(1); dateMenu = false })
                        MenuRow("Pick a date", selected = date != null && date != today && date != today.plusDays(1), leading = { Icon(TickIcons.CalendarDots, null, Modifier.size(18.dp)) }, onClick = { dateMenu = false; pickDate = true })
                        MenuDivider()
                        MenuRow("No date", selected = date == null, leading = { EmptyDot() }, onClick = {
                            dateTouched = true; pickedDate = null; timeTouched = true; pickedMinute = null; dateMenu = false
                        })
                    }
                }
                PickChip(
                    icon = { Icon(TickIcons.Clock, contentDescription = "Time", Modifier.size(18.dp)) },
                    label = if (date != null) minute?.let { formatMinute(it) } else null,
                    auto = !timeTouched && parsed?.dueMinute != null,
                    onClick = { pickTime = true },
                )
                if (repeat != null) {
                    // Set by words like "every Monday". A tap drops it.
                    PickChip(
                        icon = { Icon(TickIcons.Repeat, contentDescription = "Repeats, tap to stop", Modifier.size(18.dp)) },
                        label = repeat.short(),
                        auto = true,
                        onClick = { repeatOff = true },
                    )
                }
                if (lists.isNotEmpty()) {
                    Box {
                        val l = lists.firstOrNull { it.id == listId }
                        PickChip(
                            icon = {
                                if (l != null) ListMark(l, size = 10.dp)
                                else Icon(TickIcons.ListIcon, contentDescription = "List", Modifier.size(18.dp))
                            },
                            label = l?.name,
                            auto = !listTouched && parsedListId != null,
                            onClick = { listMenu = true },
                        )
                        TickMenu(listMenu, { listMenu = false }) {
                            MenuRow("No list", selected = listId == null, leading = { EmptyDot() }, onClick = { listTouched = true; pickedList = null; listMenu = false })
                            MenuDivider()
                            lists.forEach { item ->
                                MenuRow(
                                    item.name,
                                    selected = listId == item.id,
                                    leading = { ListMark(item, size = 10.dp) },
                                    onClick = { listTouched = true; pickedList = item.id; listMenu = false },
                                )
                            }
                        }
                    }
                }
                Box {
                    PickChip(
                        icon = { PriorityFlag(priority, size = 18.dp, tint = if (priority > 0) null else LocalContentColor.current) },
                        label = if (priority > 0) Priority.label(priority) else null,
                        auto = !prioTouched && (parsed?.priority ?: 0) > 0,
                        onClick = { prioMenu = true },
                    )
                    PriorityMenu(prioMenu, priority, { prioMenu = false }) { prioTouched = true; pickedPrio = it }
                }
            }
            AnimatedVisibility(
                visible = text.isNotBlank() && (remind || title != text.trim()),
                enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut(),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    val at = formatMinute(minute ?: (9 * 60))
                    val day = date?.let { d -> if (d == today || d == today.plusDays(1)) formatDay(d, today).lowercase() else "on " + formatDay(d, today) }
                    Text(
                        if (remind && day != null) "Saves \"$title\", reminds you $day at $at"
                        else "Saves \"$title\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (pickDate) DateDialog(date ?: today, onDismiss = { pickDate = false }) { dateTouched = true; pickedDate = it; pickDate = false }
    if (pickTime) TimeDialog(minute ?: (9 * 60), onDismiss = { pickTime = false }) {
        timeTouched = true; pickedMinute = it; pickTime = false
        if (date == null) { dateTouched = true; pickedDate = today }
    }
}

/** An icon under the New task box. It grows a label once it has a value, and is tinted when the words set it. */
@Composable
private fun PickChip(icon: @Composable () -> Unit, label: String?, auto: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(
        when {
            auto -> MaterialTheme.colorScheme.primaryContainer
            label != null -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        tween(250),
        label = "pickBg",
    )
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = bg, modifier = Modifier.height(40.dp).animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))) {
        Row(Modifier.padding(horizontal = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            icon()
            if (label != null) Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun DateDialog(initial: LocalDate, onDismiss: () -> Unit, onRemove: (() -> Unit)? = null, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val ms = state.selectedDateMillis
                if (ms != null) onPick(Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()) else onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { DialogDismiss(onDismiss, onRemove) },
    ) { DatePicker(state) }
}

@Composable
fun TimeDialog(initialMinute: Int, onDismiss: () -> Unit, onRemove: (() -> Unit)? = null, onPick: (Int) -> Unit) {
    val context = LocalAppContext.current
    val state = rememberTimePickerState(
        initialHour = initialMinute / 60,
        initialMinute = initialMinute % 60,
        is24Hour = context.uses24Hours(),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(state.hour * 60 + state.minute) }) { Text("OK") } },
        dismissButton = { DialogDismiss(onDismiss, onRemove) },
        text = { TimePicker(state) },
    )
}

/** Cancel, with Remove before it when there is something to take away. */
@Composable
private fun DialogDismiss(onDismiss: () -> Unit, onRemove: (() -> Unit)?) {
    Row {
        if (onRemove != null) TextButton(onClick = onRemove) { Text("Remove", color = MaterialTheme.colorScheme.error) }
        TextButton(onClick = onDismiss) { Text("Cancel") }
    }
}

/** Pick the app colour. The whole app eases into the new colour. */
@Composable
fun ColourSheet(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onPick: (AppColor) -> Unit,
    onWallpaper: (Boolean) -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onConfirmDelete: (Boolean) -> Unit,
    onRingAfterQuit: (Boolean) -> Unit,
    dark: Boolean = false,
    photo: ImageBitmap? = null,
    onBackdrop: (Backdrop) -> Unit = {},
    onDim: (Float) -> Unit = {},
    onBlur: (Float) -> Unit = {},
    onFalling: (FallingEffect) -> Unit = {},
    onPileUp: (Boolean) -> Unit = {},
    onPickPhoto: () -> Unit = {},
    onAdjustPhoto: () -> Unit = {},
    onPhotos: () -> Unit = {},
    onPhotoTap: (PhotoTap) -> Unit = {},
    onMatchPhoto: (Boolean) -> Unit = {},
    onSaveBackup: () -> Unit = {},
    onRestore: () -> Unit = {},
    onWeekly: (Boolean) -> Unit = {},
    hasSafetyCopy: Boolean = false,
    onUndoRestore: () -> Unit = {},
    driveBusy: Boolean = false,
    onDriveConnect: () -> Unit = {},
    onDriveDisconnect: () -> Unit = {},
    onDriveWeekly: (Boolean) -> Unit = {},
    onDriveSync: (Boolean) -> Unit = {},
    onDriveSyncNow: () -> Unit = {},
    onDriveBackupNow: () -> Unit = {},
    onDriveRestore: () -> Unit = {},
) {
    val canMatch = Device.hasWallpaperColours
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("Settings", style = MaterialTheme.typography.headlineSmall)
            SheetTitle("Theme")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { i, mode ->
                    SegmentedButton(
                        selected = settings.themeMode == mode,
                        onClick = { onThemeMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = i, count = ThemeMode.entries.size),
                    ) { Text(mode.label) }
                }
            }
            SheetTitle("App colour")
            val photoOn = settings.backdrop == Backdrop.Photo && photo != null
            val matchingPhoto = photoOn && settings.matchPhoto && !settings.matchWallpaper
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                maxItemsInEachRow = 3,
            ) {
                AppColor.entries.forEach { c ->
                    val fromElsewhere = settings.matchWallpaper || matchingPhoto
                    Swatch(c, !fromElsewhere && settings.color == c, dimmed = fromElsewhere) {
                        onPick(c)
                        if (settings.matchWallpaper) onWallpaper(false)
                        if (matchingPhoto) onMatchPhoto(false)
                    }
                }
            }
            if (photoOn) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Match my photo", style = MaterialTheme.typography.titleMedium)
                        Text("Takes the app's colour from the photo at the top", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = matchingPhoto, onCheckedChange = onMatchPhoto)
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
            SheetTitle("Background")
            // All six fit across, so nothing hides off the edge.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BackdropTile("None", settings.backdrop == Backdrop.None, Modifier.weight(1f), onClick = { onBackdrop(Backdrop.None) }) {
                    val c = MaterialTheme.colorScheme.outline
                    Canvas(Modifier.size(20.dp)) {
                        val w = 2.dp.toPx()
                        drawCircle(c, radius = size.minDimension / 2 - w, style = Stroke(w))
                        drawLine(c, center.copy(x = size.width * 0.22f, y = size.height * 0.78f), center.copy(x = size.width * 0.78f, y = size.height * 0.22f), strokeWidth = w)
                    }
                }
                Backdrop.builtIn.forEach { b ->
                    BackdropTile(b.label, settings.backdrop == b, Modifier.weight(1f), onClick = { onBackdrop(b) }) {
                        Canvas(Modifier.fillMaxSize()) { drawBuiltIn(b, dark) }
                    }
                }
                BackdropTile(
                    "Photo",
                    photoOn,
                    Modifier.weight(1f),
                    onClick = { when { settings.photos.isEmpty() -> onPickPhoto(); photoOn -> onAdjustPhoto(); else -> onBackdrop(Backdrop.Photo) } },
                ) {
                    if (photo != null) {
                        Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            AnimatedVisibility(
                visible = photoOn,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onAdjustPhoto) { Text("Move or zoom") }
                        TextButton(onClick = onPhotos) { Text(if (settings.photos.size > 1) "Your ${settings.photos.size} photos" else "Add more photos") }
                    }
                    Text("Tapping the photo", style = MaterialTheme.typography.titleMedium)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        PhotoTap.entries.forEachIndexed { i, tap ->
                            SegmentedButton(
                                selected = settings.photoTap == tap,
                                onClick = { onPhotoTap(tap) },
                                shape = SegmentedButtonDefaults.itemShape(index = i, count = PhotoTap.entries.size),
                                icon = {},
                            ) { Text(tap.label, maxLines = 1, softWrap = false) }
                        }
                    }
                    if (settings.photoTap == PhotoTap.Next && settings.photos.size < 2) Text(
                        "With only one photo, a tap opens Your photos so you can add more.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            AnimatedVisibility(
                visible = settings.backdrop != Backdrop.None,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                var dim by remember(settings.dim) { mutableFloatStateOf(settings.dim) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DimControl(dim, onChange = { dim = it }, onDone = { onDim(dim) })
                    if (canBlur && settings.backdrop == Backdrop.Photo) {
                        var blur by remember(settings.blur) { mutableFloatStateOf(settings.blur) }
                        BlurControl(blur, onChange = { blur = it }, onDone = { onBlur(blur) })
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            SheetTitle("Falling effect")
            // Two rows: seven choices don't fit on one.
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FallingEffect.entries.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { e ->
                            val on = settings.falling == e
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(56.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                        .border(
                                            if (on) 2.dp else 1.dp,
                                            if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                            RoundedCornerShape(14.dp),
                                        )
                                        .clickable { onFalling(e) }
                                        .semantics { selected = on },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    FallingIcon(
                                        e,
                                        tint = if (e == FallingEffect.Off) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                Text(
                                    e.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Text(
                "Falls gently over the photo and behind your tasks. Uses a little more battery.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (settings.falling != FallingEffect.Off) {
                val (pileTitle, what) = when (settings.falling) {
                    FallingEffect.Leaves -> "Let leaves settle" to "Leaves settle"
                    FallingEffect.Blossoms -> "Let petals settle" to "Petals settle"
                    FallingEffect.Mai -> "Let mai blossoms settle" to "Mai blossoms settle"
                    FallingEffect.RedPackets -> "Let red packets settle" to "Red packets settle"
                    FallingEffect.LionDance -> "Let lions settle" to "Lions and drums settle"
                    else -> "Let it pile up" to "Snow settles"
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(pileTitle, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "$what on the title and the + button.${if (Device.canShake) " Shake your phone to knock ${if (settings.falling == FallingEffect.Snow) "it" else "them"} off." else ""} Uses more battery, so it stays off until you turn it on.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = settings.pileUp, onCheckedChange = onPileUp)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            SheetTitle("Tasks")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Ask before deleting a task", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (settings.confirmDelete) "Asks \"Delete this task?\" first" else "Off: tasks go straight away, with Undo",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = settings.confirmDelete, onCheckedChange = onConfirmDelete)
            }
            if (!Device.isPhone) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Ring reminders after you quit", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (settings.ringAfterQuit) "Purrdo opens again in the menu bar when one is due"
                            else "Off: they ring only while Purrdo is open or in the menu bar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = settings.ringAfterQuit, onCheckedChange = onRingAfterQuit)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            SheetTitle("Backup")
            DriveCard(settings, driveBusy, onDriveConnect, onDriveDisconnect, onDriveSync, onDriveSyncNow, onDriveWeekly, onDriveBackupNow, onDriveRestore)
            Text(
                "ON THIS ${Device.name.uppercase()}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BackupRow(TickIcons.Save, "Save a backup now",
                "One file with all your tasks, lists and settings. ${if (Device.isPhone) "Opens Android\u2019s Save screen. Pick Google Drive, or a folder on your phone." else "Save it in any folder you like."}",
                onSaveBackup)
            BackupRow(TickIcons.Restore, "Restore from a backup", "Pick a Purrdo backup file. You see what\u2019s in it before anything changes.", onRestore)
            if (hasSafetyCopy) {
                BackupRow(TickIcons.Restore, "Go back to before the restore", "Puts back the tasks you had before your last restore.", onUndoRestore)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Back up every week", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Into a folder on your ${Device.name}. Keeps the last 5.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = settings.weeklyFolder != null, onCheckedChange = onWeekly)
            }
            Text(
                if (settings.lastBackupAt > 0) "Last backup: " + backupWhen(settings.lastBackupAt) else "No backup yet",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Credit()
        }
    }
}

/** Who made Purrdo, with a link to their page. */
@Composable
private fun Credit() {
    val link = MaterialTheme.colorScheme.primary
    Text(
        buildAnnotatedString {
            append("Made with \u2764\uFE0F by ")
            withLink(LinkAnnotation.Url("https://me.purrspective.uk", TextLinkStyles(SpanStyle(color = link)))) { append("thangkieu in Singapore") }
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
}

/** The Google Drive part of Backup: Connect when it isn't connected, otherwise the account and what you can do. */
@Composable
private fun DriveCard(
    settings: AppSettings,
    busy: Boolean,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSync: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onWeekly: (Boolean) -> Unit,
    onBackupNow: () -> Unit,
    onRestore: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(TickIcons.Cloud, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (settings.driveConnected) "Google Drive" else "Sync with Google Drive",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (settings.driveConnected) {
                    Text(
                        "Connected" + (settings.driveEmail?.let { " \u00B7 $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            if (busy) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else if (settings.driveConnected) {
                TextButton(onClick = onDisconnect, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                    Text("Disconnect")
                }
            }
        }
        if (!settings.driveConnected) {
            Text(
                "Keeps your tasks the same on every ${if (Device.isPhone) "phone" else "device"} you connect to the same Google account, and saves a backup every week. It all stays in a Purrdo backups folder in your own Drive. Purrdo can only see the files it makes, nothing else in your Drive.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onConnect, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(if (busy) "Connecting\u2026" else "Connect Google Drive")
            }
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (Device.isPhone) "Sync your phones" else "Sync your devices", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (settings.driveSync) "On. Colours, photos and other settings stay separate on each ${if (Device.isPhone) "phone" else "device"}."
                    else "Joins the tasks on this ${Device.name} with your ${if (Device.isPhone) "other phones" else "phones"} that use this Google account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = settings.driveSync, enabled = !busy, onCheckedChange = onSync)
        }
        if (settings.driveSync) {
            BackupRow(
                TickIcons.Cloud, "Sync now",
                if (settings.driveSyncedAt > 0) "Last synced: " + backupWhen(settings.driveSyncedAt) else "Not synced yet",
                onClick = { if (!busy) onSyncNow() },
            )
            settings.driveSyncProblem?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Back up to Drive every week", style = MaterialTheme.typography.titleMedium)
                Text(
                    "When you open Purrdo and a week has passed. Keeps the last 5.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = settings.driveWeekly, onCheckedChange = onWeekly)
        }
        BackupRow(
            TickIcons.CloudUp, "Back up to Drive now",
            if (settings.driveLastAt > 0) "Last: " + backupWhen(settings.driveLastAt) + " \u00B7 " +
                (if (settings.driveCount == 1) "1 copy" else "${settings.driveCount} copies") + " in Drive"
            else "No Drive backup yet",
            onClick = { if (!busy) onBackupNow() },
        )
        BackupRow(
            TickIcons.CloudDown, "Restore from Drive",
            "Pick one of your Drive backups. You see what\u2019s in it before anything changes.",
            onClick = { if (!busy) onRestore() },
        )
        if (settings.driveFails >= 2) {
            Text(
                "Drive backup didn\u2019t go through. Purrdo tries again next time it opens, or tap Back up to Drive now.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** Your Purrdo backups in Drive, newest first. Tapping one shows what's in it before anything changes. */
@Composable
fun DrivePickSheet(files: List<com.thangkieu.tick.data.DriveFile>, loadingId: String?, onPick: (com.thangkieu.tick.data.DriveFile) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Restore from Drive", style = MaterialTheme.typography.headlineSmall)
            Text(
                if (files.isEmpty()) "There are no Purrdo backups in your Drive yet." else "Your backups in the Purrdo backups folder.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            files.forEachIndexed { i, f ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .clickable(enabled = loadingId == null) { onPick(f) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Icon(TickIcons.CloudDown, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f)) {
                        Text(backupWhen(f.createdAt), style = MaterialTheme.typography.titleMedium)
                        val counts = listOfNotNull(
                            f.tasks?.let { if (it == 1) "1 task" else "$it tasks" },
                            f.lists?.let { if (it == 1) "1 list" else "$it lists" },
                        ).joinToString(" \u00B7 ")
                        if (counts.isNotEmpty()) {
                            Text(counts, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    when {
                        loadingId == f.id -> androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        i == 0 -> Text("Newest", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

private fun backupWhen(at: Long): String =
    java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).let { z ->
        z.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM, h:mm a"))
    }

@Composable
private fun BackupRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BackdropTile(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.7f)
                .border(
                    if (selected) 2.5.dp else 1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(14.dp),
                )
                .padding(if (selected) 4.dp else 1.dp)
                .clip(RoundedCornerShape(if (selected) 10.dp else 13.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(onClick = onClick)
                .semantics { this.selected = selected },
            contentAlignment = Alignment.Center,
        ) { content() }
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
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

/** Make a list, or change [list]: its name, colour and icon. */
@Composable
fun ListSheet(list: ListEntity?, onDismiss: () -> Unit, onSave: (String, Int, String?) -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(list?.name.orEmpty()) }
    var color by rememberSaveable { mutableStateOf(list?.color ?: ListColors[2]) }
    var icon by rememberSaveable { mutableStateOf(list?.icon) }
    val focus = remember { FocusRequester() }
    // Someone changing a list may only want its colour or icon, so the keyboard waits for a tap on the name.
    if (list == null) LaunchedEffect(Unit) { focus.requestFocus() }
    fun save() {
        if (name.isBlank()) return
        onSave(name.trim(), color, icon)
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // The button stays in view; what's above it scrolls when the keyboard leaves little room.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SheetTitle(if (list == null) "New list" else "Edit list")
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    placeholder = { Text("List name, like Home repairs") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                )
                Text("Colour", style = MaterialTheme.typography.titleMedium)
                // A colour from a backup may not be one of ours; keep it on offer.
                val colors = remember { (ListColors + listOfNotNull(list?.color)).distinct() }
                colors.chunked(6).forEachIndexed { r, row ->
                    Row {
                        row.forEachIndexed { i, c ->
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { ColorDot(c, r * 6 + i + 1, c == color) { color = c } }
                        }
                        repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Text("Icon", style = MaterialTheme.typography.titleMedium)
                (listOf<ListIcon?>(null) + ListIcon.entries).chunked(7).forEach { row ->
                    Row {
                        row.forEach { i ->
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { IconChoice(i, color, i == ListIcon.from(icon)) { icon = i?.key } }
                        }
                    }
                }
            }
            Button(onClick = { save() }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp)) {
                Text(if (list == null) "Create list" else "Save", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun ColorDot(c: Int, number: Int, on: Boolean, onClick: () -> Unit) {
    val s by animateFloatAsState(if (on) 1.15f else 1f, spring(dampingRatio = 0.5f), label = "dot")
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { selected = on; contentDescription = "Colour $number" }
            .padding(4.dp)
            .scale(s)
            .border(if (on) 2.dp else 0.dp, if (on) listInk(c) else Color.Transparent, CircleShape)
            .padding(4.dp)
            .background(Color(c), CircleShape),
    )
}

/** One icon to pick; null is the plain dot. */
@Composable
private fun IconChoice(icon: ListIcon?, color: Int, on: Boolean, onClick: () -> Unit) {
    val ink = listInk(color)
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (on) ink.copy(alpha = 0.2f) else Color.Transparent)
            .clickable(onClick = onClick)
            .semantics { selected = on; contentDescription = icon?.label ?: "No icon" },
        contentAlignment = Alignment.Center,
    ) {
        if (icon == null) ListDot(color, size = 12.dp)
        else Icon(icon.image, contentDescription = null, tint = if (on) ink else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
    }
}

/** Sort: three orders and the date headings switch. A pick applies straight away. */
@Composable
fun SortSheet(
    mode: com.thangkieu.tick.data.SortMode,
    groupByDate: Boolean,
    onMode: (com.thangkieu.tick.data.SortMode) -> Unit,
    onGroup: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Sort tasks", style = MaterialTheme.typography.headlineSmall)
            com.thangkieu.tick.data.SortMode.entries.forEach { m ->
                val on = m == mode
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                        .clickable { onMode(m) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    androidx.compose.material3.RadioButton(selected = on, onClick = null)
                    Column(Modifier.weight(1f)) {
                        Text(m.label + if (m == com.thangkieu.tick.data.SortMode.DatePriority) " (default)" else "", style = MaterialTheme.typography.titleMedium)
                        Text(m.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onGroup(!groupByDate) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(if (mode == com.thangkieu.tick.data.SortMode.PriorityDate) "Group by priority" else "Group by date", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (mode == com.thangkieu.tick.data.SortMode.PriorityDate) "A heading for High, Medium, Low and No priority"
                        else "Headings for Overdue, Today, Tomorrow and each day",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = groupByDate, onCheckedChange = onGroup)
            }
        }
    }
}
