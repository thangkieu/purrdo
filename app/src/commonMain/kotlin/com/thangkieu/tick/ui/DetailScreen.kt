@file:OptIn(ExperimentalSharedTransitionApi::class, ExperimentalLayoutApi::class)

package com.thangkieu.tick.ui

import com.thangkieu.tick.platform.BackHandler
import com.thangkieu.tick.platform.keyboardShown
import com.thangkieu.tick.platform.rememberHaptics
import com.thangkieu.tick.platform.topStrip
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.Repeat
import com.thangkieu.tick.data.SubtaskEntity
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.data.withEdits
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.luminance
import java.time.LocalDate

/** The task page. It grows out of the task's card in the list and shrinks back into it. */
@Composable
fun DetailScreen(
    task: TaskEntity,
    subtasks: List<SubtaskEntity>,
    lists: List<ListEntity>,
    sharedScope: SharedTransitionScope,
    visibilityScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    /** Saves what differs between the two. */
    onSave: (was: TaskEntity, now: TaskEntity) -> Unit,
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
    // What the draft started from: the task as last read or saved. Only what differs from it is your edit.
    var base by remember(task.id) { mutableStateOf(task) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    // A subtask being typed that isn't in the list yet.
    val newSubtask = remember(task.id) { mutableStateOf("") }
    var pickRepeat by remember { mutableStateOf(false) }
    val today = LocalDate.now()

    // The task can change while it's open: ticked, moved to its next date, or edited on another phone.
    // Take that over, and keep only your own unsaved edits.
    LaunchedEffect(task) {
        draft = task.withEdits(base, draft)
        base = task
    }
    // Save edits shortly after typing stops.
    var savedCount by remember { mutableStateOf(0) }
    var showSaved by remember { mutableStateOf(false) }
    fun save(): Boolean {
        if (draft == base || draft.title.isBlank()) return false
        onSave(base, draft)
        base = draft
        return true
    }
    LaunchedEffect(draft) {
        delay(350)
        if (save()) savedCount++
    }
    LaunchedEffect(savedCount) {
        if (savedCount == 0) return@LaunchedEffect
        showSaved = true
        delay(1600)
        showSaved = false
    }
    fun leave() {
        if (newSubtask.value.isNotBlank()) onAddSubtasks(listOf(newSubtask.value.trim()))
        save()
        onBack()
    }

    // A repeating task ticked on this page: the circle stays filled while the page is open, a line
    // says when it comes back, and a second tap puts it back instead of moving it on again.
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val haptics = rememberHaptics()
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
                    haptics.release()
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
            Column(Modifier.fillMaxSize().windowInsetsPadding(topStrip).navigationBarsPadding().imePadding()) {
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
                        Icon(Icons.Filled.Delete, contentDescription = "Delete task", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    val titleStyle = MaterialTheme.typography.headlineMedium.copy(color = MaterialTheme.colorScheme.onSurface)
                    val lineHeight = with(LocalDensity.current) { titleStyle.lineHeight.toDp() }
                    val cursor = SolidColor(MaterialTheme.colorScheme.primary)
                    // The circle sits in a box one title line tall, so it lines up with the first line.
                    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp)) {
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
                        modifier = Modifier.fillMaxWidth().padding(start = 62.dp, end = 24.dp, top = 10.dp, bottom = 18.dp),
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
                    TaskChips(
                        task = draft,
                        lists = lists,
                        today = today,
                        dateFlash = dateFlash.value,
                        onChange = { draft = it },
                        onDate = { pickDate = true },
                        onTime = { pickTime = true },
                        onRepeat = { pickRepeat = true },
                    )
                    HorizontalDivider(Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SubtasksPart(
                        subtasks = subtasks,
                        typing = newSubtask,
                        onAdd = onAddSubtasks,
                        onRename = onRenameSubtask,
                        onTick = { s -> onTickSubtasks(listOf(s.id), !s.done) },
                        onDelete = onDeleteSubtask,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                }
                // Makes room for what you're typing while the keyboard is up.
                if (!keyboardShown()) Box(Modifier.padding(16.dp)) {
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
        DateDialog(draft.dueDate?.let { LocalDate.ofEpochDay(it) } ?: today, onDismiss = { pickDate = false }, onRemove = if (draft.dueDate == null) null else ({
            draft = draft.copy(dueDate = null, dueMinute = null, remind = false, repeatRule = null); pickDate = false
        })) {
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
        TimeDialog(draft.dueMinute ?: (9 * 60), onDismiss = { pickTime = false }, onRemove = if (draft.dueMinute == null) null else ({ draft = draft.copy(dueMinute = null); pickTime = false })) {
            draft = draft.copy(dueMinute = it, dueDate = draft.dueDate ?: today.toEpochDay(), remind = true); pickTime = false
        }
    }
}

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
