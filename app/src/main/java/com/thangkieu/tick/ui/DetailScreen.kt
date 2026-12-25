@file:OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.thangkieu.tick.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.Repeat
import com.thangkieu.tick.data.SubtaskEntity
import com.thangkieu.tick.data.TaskEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.luminance
import java.time.LocalDate

private val offsets = listOf(0 to "On time", 10 to "10 min", 60 to "1 hour", 1440 to "1 day")

private fun offsetText(min: Int): String = when (min) {
    0 -> "on time"
    10 -> "10 minutes before"
    60 -> "1 hour before"
    else -> "1 day before"
}

/** The task page. It grows out of the task's card in the list and shrinks back into it. */
@Composable
fun DetailScreen(
    task: TaskEntity,
    subtasks: List<SubtaskEntity>,
    lists: List<ListEntity>,
    sharedScope: SharedTransitionScope,
    visibilityScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    onSave: (TaskEntity) -> Unit,
    onToggle: (TaskEntity) -> Unit,
    /** Ticks a repeating task: it moves to its next date, and the result says from where to where. */
    onAdvance: (TaskEntity) -> kotlinx.coroutines.Deferred<com.thangkieu.tick.data.Advanced?>,
    onDelete: (TaskEntity) -> Unit,
    onAddSubtasks: (List<String>) -> Unit,
    onRenameSubtask: (SubtaskEntity, String) -> Unit,
    onTickSubtasks: (ids: List<Long>, done: Boolean) -> Unit,
    onDeleteSubtask: (SubtaskEntity) -> Unit,
) {
    var draft by remember(task.id) { mutableStateOf(task) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    // A subtask being typed that isn't in the list yet.
    val newSubtask = remember(task.id) { mutableStateOf("") }
    var listMenu by remember { mutableStateOf(false) }
    var pickRepeat by remember { mutableStateOf(false) }
    val today = LocalDate.now()

    // Keep done state in step with the list, but keep the user's edits.
    LaunchedEffect(task.done) { draft = draft.copy(done = task.done, doneAt = task.doneAt) }
    // Ticking a repeating task moves its date; take the new date so the move isn't saved over.
    LaunchedEffect(task.dueDate, task.repeatRule) { draft = draft.copy(dueDate = task.dueDate, repeatRule = task.repeatRule) }
    // Save edits shortly after typing stops.
    var savedCount by remember { mutableStateOf(0) }
    var showSaved by remember { mutableStateOf(false) }
    LaunchedEffect(draft) {
        delay(350)
        if (draft != task && draft.title.isNotBlank()) { onSave(draft); savedCount++ }
    }
    LaunchedEffect(savedCount) {
        if (savedCount == 0) return@LaunchedEffect
        showSaved = true
        delay(1600)
        showSaved = false
    }
    fun leave() {
        if (newSubtask.value.isNotBlank()) onAddSubtasks(listOf(newSubtask.value.trim()))
        if (draft != task && draft.title.isNotBlank()) onSave(draft)
        onBack()
    }

    // A repeating task ticked on this page: the circle stays filled while the page is open, a line
    // says when it comes back, and a second tap puts it back instead of moving it on again.
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    var advanced by remember(task.id) { mutableStateOf<com.thangkieu.tick.data.Advanced?>(null) }
    var busy by remember(task.id) { mutableStateOf(false) }
    var backNote by remember(task.id) { mutableStateOf<String?>(null) }
    val dateFlash = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(backNote) {
        if (backNote != null) { delay(1800); backNote = null }
    }
    fun flashDate() = scope.launch {
        dateFlash.snapTo(1f)
        delay(250)
        dateFlash.animateTo(0f, tween(1300))
    }
    fun tick() {
        if (busy) return
        val a = advanced
        if (a != null) {
            advanced = null
            if (a.cleared.isNotEmpty()) onTickSubtasks(a.cleared, true)
            draft = draft.copy(dueDate = a.before.dueDate, repeatRule = a.before.repeatRule)
            backNote = "Back to " + (a.before.dueDate?.let { dayWords(LocalDate.ofEpochDay(it), today) } ?: "no date")
            flashDate()
            return
        }
        if (!draft.done && Repeat.decode(task.repeatRule) != null) {
            busy = true
            scope.launch {
                val r = onAdvance(task).await()
                if (r != null) {
                    advanced = r
                    backNote = null
                    Haptics.release(view)
                    flashDate()
                }
                busy = false
            }
        } else onToggle(task)
    }
    BackHandler { leave() }

    with(sharedScope) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .sharedBounds(
                    rememberSharedContentState(key = "task-${task.id}"),
                    animatedVisibilityScope = visibilityScope,
                    resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
                ),
        ) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { leave() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        androidx.compose.animation.AnimatedVisibility(visible = showSaved, enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.9f), exit = fadeOut(tween(400))) {
                            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                Row(Modifier.height(28.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Saved", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    IconButton(onClick = { onDelete(task) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete task", tint = MaterialTheme.colorScheme.error)
                    }
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Card {
                        val titleStyle = MaterialTheme.typography.headlineMedium.copy(color = MaterialTheme.colorScheme.onSurface)
                        val lineHeight = with(LocalDensity.current) { titleStyle.lineHeight.toDp() }
                        val cursor = SolidColor(MaterialTheme.colorScheme.primary)
                        // The circle sits in a box one title line tall, so it lines up with the first line.
                        Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
                            Box(Modifier.size(width = 26.dp, height = lineHeight), contentAlignment = Alignment.Center) {
                                CheckCircle(checked = draft.done || advanced != null, onToggle = { tick() }, label = draft.title, modifier = Modifier.requiredSize(44.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            BasicTextField(
                                value = draft.title,
                                onValueChange = { draft = draft.copy(title = it) },
                                textStyle = titleStyle,
                                cursorBrush = cursor,
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                modifier = Modifier.weight(1f),
                                decorationBox = { inner ->
                                    Box {
                                        if (draft.title.isEmpty()) Text("Task name", style = titleStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        inner()
                                    }
                                },
                            )
                        }
                        val notesStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                        BasicTextField(
                            value = draft.notes,
                            onValueChange = { draft = draft.copy(notes = it) },
                            textStyle = notesStyle,
                            cursorBrush = cursor,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier.fillMaxWidth().padding(start = 58.dp, end = 20.dp, top = 10.dp, bottom = 18.dp),
                            decorationBox = { inner ->
                                Box {
                                    if (draft.notes.isEmpty()) Text("Add notes", style = notesStyle.copy(color = MaterialTheme.colorScheme.outline))
                                    inner()
                                }
                            },
                        )
                        val nextText = advanced?.after?.dueDate?.let { dayWords(LocalDate.ofEpochDay(it), today) }
                        AnimatedVisibility(
                            visible = advanced != null || backNote != null,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            DoneLine(
                                text = if (advanced != null) "Done for today. Next: ${nextText ?: "no date"}" else backNote.orEmpty(),
                                done = advanced != null,
                                onUndo = { tick() },
                            )
                        }
                    }
                    Card {
                        SubtasksPart(
                            subtasks = subtasks,
                            typing = newSubtask,
                            onAdd = onAddSubtasks,
                            onRename = onRenameSubtask,
                            onTick = { s -> onTickSubtasks(listOf(s.id), !s.done) },
                            onDelete = onDeleteSubtask,
                        )
                    }
                    Card {
                        val day = draft.dueDate?.let { LocalDate.ofEpochDay(it) }
                        DetailRow(Icons.Filled.DateRange, "Date", day?.let { formatDay(it, today) } ?: "No date", onClick = { pickDate = true }, highlight = dateFlash.value) {
                            if (day != null) {
                                IconButton(onClick = { draft = draft.copy(dueDate = null, dueMinute = null, remind = false, repeatRule = null) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove date", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Divider()
                        DetailRow(TickIcons.Clock, "Time", draft.dueMinute?.let { formatMinute(it) } ?: "No time", onClick = { pickTime = true }) {
                            if (draft.dueMinute != null) {
                                IconButton(onClick = { draft = draft.copy(dueMinute = null) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove time", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Divider()
                        val rule = Repeat.decode(draft.repeatRule)
                        DetailRow(TickIcons.Repeat, "Repeat", rule?.describe(draft.dueDate?.let { LocalDate.ofEpochDay(it) }) ?: "Never", onClick = { pickRepeat = true }) {
                            if (rule != null) {
                                IconButton(onClick = { draft = draft.copy(repeatRule = null) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Stop repeating", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Divider()
                        Box {
                            val current = lists.firstOrNull { it.id == draft.listId }
                            DetailRow(TickIcons.ListIcon, "List", current?.name ?: "None", onClick = { listMenu = true }) {
                                if (current != null) ListMark(current, Modifier.padding(end = 12.dp), size = 10.dp)
                            }
                            TickMenu(listMenu, { listMenu = false }) {
                                MenuRow("None", selected = draft.listId == null, leading = { EmptyDot() }, onClick = { draft = draft.copy(listId = null); listMenu = false })
                                MenuDivider()
                                lists.forEach { l ->
                                    MenuRow(
                                        l.name,
                                        selected = draft.listId == l.id,
                                        leading = { ListMark(l, size = 10.dp) },
                                        onClick = { draft = draft.copy(listId = l.id); listMenu = false },
                                    )
                                }
                            }
                        }
                        Divider()
                        Box {
                            var prioMenu by remember { mutableStateOf(false) }
                            DetailRow(TickIcons.FlagOutline, "Priority", Priority.label(draft.priority), onClick = { prioMenu = true }) {
                                if (draft.priority > 0) PriorityFlag(draft.priority, Modifier.padding(end = 12.dp), size = 18.dp)
                            }
                            PriorityMenu(prioMenu, draft.priority, { prioMenu = false }) { draft = draft.copy(priority = it) }
                        }
                        Divider()
                        DetailRow(
                            Icons.Filled.Notifications,
                            "Reminder",
                            when {
                                draft.dueDate == null -> "Pick a date first"
                                !draft.remind -> "Off"
                                else -> "Notifies you " + offsetText(draft.remindOffset)
                            },
                            onClick = { if (draft.dueDate != null) draft = draft.copy(remind = !draft.remind) },
                        ) {
                            Switch(
                                checked = draft.remind && draft.dueDate != null,
                                onCheckedChange = { draft = draft.copy(remind = it) },
                                enabled = draft.dueDate != null,
                                modifier = Modifier.padding(end = 12.dp),
                            )
                        }
                        AnimatedVisibility(
                            visible = draft.remind && draft.dueDate != null,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            // Short labels and no extra touch padding keep the four choices on one tight row.
                            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                                FlowRow(
                                    Modifier.padding(start = 56.dp, end = 16.dp, bottom = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    offsets.forEach { (min, label) ->
                                        FilterChip(
                                            draft.remindOffset == min,
                                            { draft = draft.copy(remindOffset = min) },
                                            { Text(label) },
                                            colors = chipColors(),
                                            modifier = Modifier.height(34.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                // Makes room for what you're typing while the keyboard is up.
                if (!WindowInsets.isImeVisible) Box(Modifier.padding(16.dp)) {
                    // A light button with the list's circle, so it reads as finishing the task, not saving.
                    val ticked = draft.done || advanced != null
                    FilledTonalButton(onClick = { tick() }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(18.dp)) {
                        Icon(if (ticked) Icons.Outlined.Refresh else Icons.Outlined.CheckCircle, contentDescription = null)
                        Spacer(Modifier.size(10.dp))
                        Text(
                            when {
                                advanced != null -> "Not done yet"
                                draft.done -> "Mark as not done"
                                else -> "Mark task as done"
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }

    if (pickDate) {
        DateDialog(draft.dueDate?.let { LocalDate.ofEpochDay(it) } ?: today, onDismiss = { pickDate = false }) {
            // Picking a day turns the reminder on (9 AM when there's no time); removing the day turns it off.
            draft = draft.copy(dueDate = it.toEpochDay(), remind = true); pickDate = false
        }
    }
    if (pickRepeat) {
        val anchor = draft.dueDate?.let { LocalDate.ofEpochDay(it) } ?: today
        RepeatSheet(anchor, Repeat.decode(draft.repeatRule), onDismiss = { pickRepeat = false }) { r ->
            pickRepeat = false
            draft = if (r == null) draft.copy(repeatRule = null) else {
                // With no date it starts today (or its first day); a date off the pattern moves to the next day on it.
                val first = r.firstOnOrAfter(anchor)
                draft.copy(repeatRule = r.encode(), dueDate = first.toEpochDay(), remind = if (draft.dueDate == null) true else draft.remind)
            }
        }
    }
    if (pickTime) {
        TimeDialog(draft.dueMinute ?: (9 * 60), onDismiss = { pickTime = false }) {
            draft = draft.copy(dueMinute = it, dueDate = draft.dueDate ?: today.toEpochDay(), remind = true); pickTime = false
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 4.dp)) { content() }
    }
}

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

@Composable
private fun DetailRow(icon: ImageVector, label: String, value: String, onClick: () -> Unit, highlight: Float = 0f, trailing: @Composable () -> Unit = {}) {
    val glow = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f * highlight)
    Surface(onClick = onClick, color = glow, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.heightIn(min = 60.dp).padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text(label, style = MaterialTheme.typography.titleMedium)
                Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trailing()
        }
    }
}

@Composable
private fun clearFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    disabledContainerColor = Color.Transparent,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
)

/** "today", "tomorrow", or "Fri 18 Dec": a date as it reads in the middle of a sentence. */
private fun dayWords(day: LocalDate, today: LocalDate): String = when (day) {
    today, today.plusDays(1), today.minusDays(1) -> formatDay(day, today).lowercase()
    else -> formatDay(day, today)
}

/** The line under a ticked repeating task: green with Undo while it's done for today, plain after an undo. */
@Composable
private fun DoneLine(text: String, done: Boolean, onUndo: () -> Unit) {
    val darkUi = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val bg = when {
        !done -> MaterialTheme.colorScheme.surfaceContainerHigh
        darkUi -> Color(0xFF1E3A2A)
        else -> Color(0xFFE3F1E8)
    }
    val ink = when {
        !done -> MaterialTheme.colorScheme.onSurfaceVariant
        darkUi -> Color(0xFFCDEBD7)
        else -> Color(0xFF1B4D30)
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bg,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
    ) {
        Row(Modifier.heightIn(min = 48.dp).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (done) Icons.Filled.Check else Icons.Outlined.Refresh, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = ink, modifier = Modifier.weight(1f))
            if (done) androidx.compose.material3.TextButton(onClick = onUndo) { Text("Undo", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) }
        }
    }
}
