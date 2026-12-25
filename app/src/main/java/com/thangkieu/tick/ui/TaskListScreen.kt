@file:OptIn(ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class)

package com.thangkieu.tick.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.SortMode
import com.thangkieu.tick.data.TaskEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun doneOn(t: TaskEntity, day: LocalDate): Boolean {
    val at = t.doneAt ?: return false
    return Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate() == day
}

/** Which tasks a view shows. Done tasks in Today only count if they were finished today. */
fun visibleTasks(all: List<TaskEntity>, filter: Filter, today: LocalDate, sort: SortMode = SortMode.DatePriority): Pair<List<TaskEntity>, List<TaskEntity>> {
    val t = today.toEpochDay()
    val match: (TaskEntity) -> Boolean = when (filter) {
        Filter.Today -> { x -> x.dueDate != null && x.dueDate <= t && (!x.done || doneOn(x, today)) }
        Filter.Upcoming -> { x -> x.dueDate != null && x.dueDate > t }
        Filter.All -> { _ -> true }
        is Filter.InList -> { x -> x.listId == filter.id }
    }
    val shown = all.filter(match)
    return sortOpen(shown.filter { !it.done }, sort) to shown.filter { it.done }.sortedByDescending { it.doneAt ?: 0 }
}

@Composable
fun TaskListScreen(
    tasks: List<TaskEntity>,
    lists: List<ListEntity>,
    filter: Filter,
    snackbar: SnackbarHostState,
    sharedScope: SharedTransitionScope,
    visibilityScope: AnimatedVisibilityScope,
    onFilter: (Filter) -> Unit,
    onToggle: (TaskEntity) -> Unit,
    onDelete: (TaskEntity) -> Unit,
    onOpen: (TaskEntity) -> Unit,
    onNewTask: () -> Unit,
    onNewList: () -> Unit,
    onEditList: (ListEntity) -> Unit,
    onDeleteList: (Long) -> Unit,
    askBeforeDelete: Boolean,
    showCompleted: Boolean,
    onShowCompleted: (Boolean) -> Unit,
    onColours: () -> Unit,
    onPhotos: () -> Unit,
    /** A tap on a date with nothing on it yet. */
    onNewTaskOn: (LocalDate) -> Unit,
    header: HeaderState,
    micListening: Boolean,
    micLevel: Float,
    onHoldStart: () -> Boolean,
    onHoldEnd: () -> Unit,
    sortMode: SortMode = SortMode.DatePriority,
    groupByDate: Boolean = true,
    onSort: () -> Unit = {},
) {
    val today = LocalDate.now()
    val (open, done) = remember(tasks, filter, today, sortMode) { visibleTasks(tasks, filter, today, sortMode) }
    val groups = remember(open, today, sortMode, groupByDate, filter) {
        if (!groupByDate) emptyList()
        else groupOpen(open, today, sortMode).let { g ->
            // On Today, a single heading would only repeat the title, so leave it off.
            if (filter == Filter.Today && g.size == 1 && g[0].kind == GroupKind.Today) emptyList() else g
        }
    }
    val scope = rememberCoroutineScope()
    val listsById = remember(lists) { lists.associateBy { it.id } }
    val doneOpen = showCompleted
    var confirmDelete by remember { mutableStateOf<ListEntity?>(null) }
    confirmDelete?.let { l ->
        val count = tasks.count { it.listId == l.id }
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete the ${l.name} list?") },
            text = {
                Text(
                    when (count) {
                        0 -> "The list is empty."
                        1 -> "Its 1 task stays, with no list."
                        else -> "Its $count tasks stay, with no list."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = null; onDeleteList(l.id) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
    // Rows rise in one after another on first open only.
    var firstOpen by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(700); firstOpen = false }

    val nowMinute = rememberNowMinute()
    val (todayOpen, todayDone) = remember(tasks, today) { visibleTasks(tasks, Filter.Today, today, SortMode.DateTime) }
    val next = if (filter == Filter.Today) nextUp(todayOpen, today, nowMinute) else null

    // Sizes of the pinned part. The photo is taller on Today, where it also holds the next task.
    val density = LocalDensity.current
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val screen = LocalConfiguration.current.screenHeightDp.coerceIn(500, 900).dp
    val bar = statusBar + slimBarHeight()
    val tall by animateDpAsState(maxOf(screen * (if (next != null) 0.44f else 0.29f), bar + if (next != null) 150.dp else 64.dp), tween(360), label = "photoHeight")
    val strip = dayStripHeights()
    val upcoming = filter == Filter.Upcoming
    with(density) {
        header.tall = tall.toPx()
        header.bar = bar.toPx()
        header.underTall = if (upcoming) strip.first.toPx() else 0f
        header.underBar = if (upcoming) strip.second.toPx() else 0f
    }
    val list = header.list
    LaunchedEffect(filter) { header.release() }
    val go: (Filter) -> Unit = { f ->
        if (f == filter) scope.launch { list.animateScrollToItem(0) } else { header.hold(); onFilter(f) }
    }
    BackHandler(enabled = filter is Filter.InList) { go(Filter.All) }
    val slide = remember { Animatable(0f) }
    var shownFilter by remember { mutableStateOf(filter) }
    LaunchedEffect(filter) {
        if (filter == shownFilter) return@LaunchedEffect
        shownFilter = filter
        slide.snapTo(1f)
        slide.animateTo(0f, tween(300))
    }

    // Upcoming: which date each row belongs to, so the strip can follow the list and the list the strip.
    val days = remember(open, today, upcoming) { if (upcoming) stripDays(open.mapNotNull { it.dueDate }, today.toEpochDay()) else emptyList() }
    val dayOfRow = remember(open, groups, upcoming) {
        if (!upcoming) emptyMap<Any, Long>()
        else buildMap {
            open.forEach { t -> t.dueDate?.let { put(t.id, it) } }
            groups.forEach { g -> if (g.kind == GroupKind.Day) g.tasks.first().dueDate?.let { put("group-${g.key}", it) } }
        }
    }
    // Rows in order, after the empty item that folds the header.
    val rowDays = remember(open, groups) { if (groups.isEmpty()) open.map { it.dueDate } else groups.flatMap { g -> listOf(g.tasks.first().dueDate) + g.tasks.map { it.dueDate } } }
    var tapped by remember(filter) { mutableStateOf<Long?>(null) }
    LaunchedEffect(list) { list.interactionSource.interactions.collect { if (it is DragInteraction.Start) tapped = null } }
    val reading by remember(list, dayOfRow) {
        derivedStateOf {
            val info = list.layoutInfo
            val rows = info.visibleItemsInfo
            val first = rows.firstOrNull() ?: return@derivedStateOf null
            val last = rows.last()
            val end = info.viewportEndOffset - info.afterContentPadding
            val line = readingLine(
                height = end.toFloat(),
                above = if (first.index == 0) -first.offset.toFloat() else null,
                below = if (last.index == info.totalItemsCount - 1) (last.offset + last.size - end).toFloat().coerceAtLeast(0f) else null,
                start = with(density) { 16.dp.toPx() },
            )
            val dated = rows.filter { it.key in dayOfRow }
            (dated.lastOrNull { it.offset <= line } ?: dated.firstOrNull())?.let { dayOfRow[it.key] }
        }
    }

    val title = when (filter) {
        Filter.Today -> "Today"
        Filter.Upcoming -> "Upcoming"
        Filter.All -> "All tasks"
        is Filter.InList -> lists.firstOrNull { it.id == filter.id }?.name ?: "List"
    }
    Box(Modifier.fillMaxSize()) {
        val changePhoto by rememberUpdatedState(onPhotos)
        val pinnedAtRest = with(density) { (header.bar + header.underBar).toDp() }
        LazyColumn(
            state = list,
            modifier = Modifier
                .fillMaxSize()
                // A tap on the open photo changes it. It is caught here, not on the header, so dragging the photo still scrolls.
                .pointerInput(header) { detectTapGestures { if (header.folded <= 0.4f && it.y < header.photoBottom) changePhoto() } }
                .graphicsLayer { translationX = slide.value * 24.dp.toPx() }
                // Rows disappear under the edge of the photo, so the picture never shows through them.
                .drawWithContent { clipRect(top = header.pinnedBottom) { this@drawWithContent.drawContent() } },
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pinnedAtRest, bottom = 104.dp + navBar),
        ) {
            item(key = "fold", contentType = "fold") { Spacer(Modifier.height(with(density) { header.range.toDp() })) }
            if (filter == Filter.All) {
                item(key = "lists", contentType = "lists") { ListTiles(lists, tasks, { go(Filter.InList(it)) }, onEditList, onNewList, Modifier.animateItem()) }
            }
            if (open.isEmpty()) {
                item(key = "empty") {
                    EmptyState(doneCount = done.size, filter = filter, modifier = Modifier.animateItem())
                }
            }
            val row: @Composable androidx.compose.foundation.lazy.LazyItemScope.(Int, TaskEntity, PanelPart, Boolean) -> Unit = { index, t, part, showDay ->
                SwipeRow(
                    task = t,
                    list = t.listId?.let { listsById[it] },
                    showList = filter !is Filter.InList,
                    showDay = showDay,
                    part = part,
                    today = today,
                    index = index,
                    animateIn = firstOpen && !t.done,
                    sharedScope = sharedScope,
                    visibilityScope = visibilityScope,
                    onToggle = onToggle,
                    onDelete = onDelete,
                    askBeforeDelete = askBeforeDelete,
                    onOpen = onOpen,
                )
            }
            if (groups.isEmpty()) {
                if (open.isNotEmpty()) item(key = "top-gap") { Spacer(Modifier.height(18.dp)) }
                taskItems(open) { i, t, part -> row(i, t, part, filter != Filter.Today) }
            } else {
                var start = 0
                groups.forEach { g ->
                    item(key = "group-${g.key}", contentType = "group") {
                        GroupHeading(g, modifier = Modifier.animateItem())
                    }
                    // Under a day's own heading only the time is left to say.
                    val showDay = g.kind != GroupKind.Day && g.kind != GroupKind.Today
                    taskItems(g.tasks, offset = start) { i, t, part -> row(i, t, part, showDay) }
                    start += g.tasks.size
                }
            }
            if (done.isNotEmpty()) {
                item(key = "done-header") {
                    CompletedHeader(done.size, doneOpen, { onShowCompleted(!doneOpen) }, Modifier.animateItem())
                }
                if (doneOpen) taskItems(done) { i, t, part -> row(i, t, part, filter != Filter.Today) }
            }
        }

        if (upcoming) {
            DayStrip(
                folded = { header.folded },
                days = days,
                counts = remember(open) { open.mapNotNull { it.dueDate }.groupingBy { it }.eachCount() },
                current = tapped ?: reading,
                onDay = { day ->
                    val at = rowDays.indexOf(day)
                    if (at < 0) onNewTaskOn(LocalDate.ofEpochDay(day))
                    else {
                        tapped = day
                        // One empty item folds the header; without headings there is also a small gap.
                        scope.launch { list.animateScrollToItem(at + if (groups.isEmpty()) 2 else 1) }
                    }
                },
                modifier = Modifier.graphicsLayer { translationY = header.photoBottom },
            )
        }
        PhotoHeader(
            state = header,
            statusBar = statusBar,
            title = title,
            line = today.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())) + " \u00B7 " +
                if (open.isEmpty() && done.isNotEmpty()) "all done" else "${open.size} to do",
            next = next,
            onNext = onOpen,
            done = todayDone.size,
            total = todayOpen.size + todayDone.size,
        ) {
            if (filter is Filter.InList) {
                var menu by remember { mutableStateOf(false) }
                Box {
                    PhotoButton(Icons.Filled.MoreVert, "List options") { menu = true }
                    TickMenu(menu, { menu = false }) {
                        MenuRow(
                            "Edit list",
                            leading = { Icon(Icons.Filled.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) },
                            onClick = { menu = false; listsById[filter.id]?.let(onEditList) },
                        )
                        MenuRow(
                            "Delete list",
                            color = MaterialTheme.colorScheme.error,
                            leading = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp)) },
                            onClick = { menu = false; confirmDelete = lists.firstOrNull { it.id == filter.id } },
                        )
                    }
                }
            } else {
                PhotoButton(TickIcons.Picture, "Photos", onPhotos)
            }
            PhotoButton(TickIcons.Sort, "Sort", onSort)
            PhotoButton(TickIcons.Tune, "Settings", onColours)
        }

        // The page darkens towards the floating bar, so rows fade out behind it.
        val ground = MaterialTheme.colorScheme.background
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(96.dp + navBar).background(Brush.verticalGradient(0f to ground.copy(alpha = 0f), 0.8f to ground.copy(alpha = 0.9f))))
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = navBar + 14.dp)) {
            SnackbarHost(snackbar, Modifier.padding(horizontal = 4.dp)) { data ->
                Snackbar(
                    data,
                    shape = RoundedCornerShape(26.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    actionColor = MaterialTheme.colorScheme.primary,
                )
            }
            Dock(filter, go, onNewTask) { HoldMicButton(micListening, micLevel, onHoldStart, onHoldEnd) }
        }
    }
}

/** Your lists, two to a row, with how many tasks each has and the first one waiting. Hold one to edit it. */
@Composable
private fun ListTiles(lists: List<ListEntity>, tasks: List<TaskEntity>, onList: (Long) -> Unit, onEdit: (ListEntity) -> Unit, onNewList: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    val haptics = LocalHapticFeedback.current
    Column(modifier.fillMaxWidth().padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        (lists + null).chunked(2).forEach { pair ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { l ->
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(shape)
                            .background(scheme.panel().let { if (l == null) it.copy(alpha = it.alpha * 0.5f) else it })
                            .border(1.dp, scheme.panelEdge(), shape)
                            .combinedClickable(
                                onLongClickLabel = if (l == null) null else "Edit list",
                                onLongClick = if (l == null) null else ({ haptics.performHapticFeedback(HapticFeedbackType.LongPress); onEdit(l) }),
                            ) { if (l == null) onNewList() else onList(l.id) }
                            .heightIn(min = 78.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    ) {
                        if (l == null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                                Text("New list", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                            }
                        } else {
                            val waiting = sortOpen(tasks.filter { !it.done && it.listId == l.id }, SortMode.DateTime)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ListMark(l, size = 12.dp)
                                Text(l.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text(waiting.size.toString(), style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
                            }
                            Text(waiting.firstOrNull()?.title ?: "Empty", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Which part of a panel a row is: tasks in a group share one panel, with round corners only at its ends. */
class PanelPart(val first: Boolean, val last: Boolean) {
    val shape = RoundedCornerShape(
        topStart = if (first) 24.dp else 0.dp, topEnd = if (first) 24.dp else 0.dp,
        bottomStart = if (last) 24.dp else 0.dp, bottomEnd = if (last) 24.dp else 0.dp,
    )
}

/** Draws this row's part of the panel's bright edge, and a line above every row but the first. */
private fun Modifier.panelEdge(part: PanelPart, edge: Color, line: Color): Modifier = drawWithContent {
    drawContent()
    val r = 24.dp.toPx()
    val w = 1.dp.toPx()
    val top = if (part.first) w / 2 else -2 * r
    val bottom = if (part.last) size.height - w / 2 else size.height + 2 * r
    clipRect {
        drawRoundRect(edge, Offset(w / 2, top), Size(size.width - w, bottom - top), CornerRadius(r), Stroke(w))
        if (!part.first) drawLine(line, Offset(56.dp.toPx(), 0f), Offset(size.width, 0f), w)
    }
}

/** Small helper so both sections share the same keyed rows, which lets a row glide between them. */
private fun androidx.compose.foundation.lazy.LazyListScope.taskItems(
    tasks: List<TaskEntity>,
    offset: Int = 0,
    content: @Composable androidx.compose.foundation.lazy.LazyItemScope.(Int, TaskEntity, PanelPart) -> Unit,
) {
    items(count = tasks.size, key = { tasks[it].id }, contentType = { "task" }) { i ->
        content(offset + i, tasks[i], PanelPart(i == 0, i == tasks.lastIndex))
    }
}

/** A day (or priority) heading in the list, with how many tasks sit under it. */
@Composable
private fun GroupHeading(group: TaskGroup, modifier: Modifier = Modifier) {
    val main = if (group.kind == GroupKind.Overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    // "Tomorrow · Fri 25 Dec": the name stands out and the date follows quietly.
    val name = group.label.substringBefore(" \u00B7 ")
    val date = group.label.substringAfter(" \u00B7 ", "")
    Row(
        modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (group.kind == GroupKind.Priority) PriorityFlag(group.tasks.first().priority, size = 16.dp)
        Text(name, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold), color = main, modifier = Modifier.semantics { heading() })
        if (date.isNotEmpty()) Text(date, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Text(group.tasks.size.toString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun androidx.compose.foundation.lazy.LazyItemScope.SwipeRow(
    task: TaskEntity,
    list: ListEntity?,
    showList: Boolean,
    showDay: Boolean,
    part: PanelPart,
    today: LocalDate,
    index: Int,
    animateIn: Boolean,
    sharedScope: SharedTransitionScope,
    visibilityScope: AnimatedVisibilityScope,
    onToggle: (TaskEntity) -> Unit,
    onDelete: (TaskEntity) -> Unit,
    askBeforeDelete: Boolean,
    onOpen: (TaskEntity) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val askFirst by rememberUpdatedState(askBeforeDelete)
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggle(task)
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDelete(task)
                    // When Tick asks first, the row slides back and the dialog decides.
                    !askFirst
                }
                SwipeToDismissBoxValue.Settled -> true
            }
        },
        positionalThreshold = { it * 0.35f },
    )
    // First open: each row rises a little after the one above it.
    val enter = remember { Animatable(if (animateIn) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (enter.value < 1f) {
            delay(40L * index.coerceAtMost(8))
            enter.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    SwipeToDismissBox(
        state = state,
        modifier = Modifier
            .animateItem(
                fadeInSpec = tween(220),
                placementSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                fadeOutSpec = tween(160),
            )
            .graphicsLayer {
                alpha = enter.value
                translationY = (1f - enter.value) * 24.dp.toPx()
            },
        backgroundContent = { SwipeBackground(state.dismissDirection, state.progress, part) { runCatching { state.requireOffset() }.getOrDefault(0f) } },
    ) {
        with(sharedScope) {
            TaskRow(
                task = task,
                list = list,
                showList = showList,
                showDay = showDay,
                part = part,
                today = today,
                onToggle = {
                    if (!task.done) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggle(task)
                },
                onOpen = { onOpen(task) },
                modifier = Modifier.sharedBounds(
                    rememberSharedContentState(key = "task-${task.id}"),
                    animatedVisibilityScope = visibilityScope,
                    resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
                ),
            )
        }
    }
}

@Composable
private fun SwipeBackground(direction: SwipeToDismissBoxValue, progress: Float, part: PanelPart, offset: () -> Float) {
    val finishing = direction == SwipeToDismissBoxValue.StartToEnd
    val bg by animateColorAsState(
        when (direction) {
            SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primary
            SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.error
            SwipeToDismissBoxValue.Settled -> Color.Transparent
        },
        tween(150),
        label = "swipeBg",
    )
    val iconScale by animateFloatAsState(if (progress > 0.35f) 1.15f else 0.8f, spring(dampingRatio = 0.45f), label = "swipeIcon")
    Box(
        // Only the part the row has uncovered is painted, because the row itself is see-through.
        Modifier.fillMaxSize().clip(part.shape).drawBehind {
            val x = offset()
            if (x > 0f) drawRect(bg, size = Size(x, size.height)) else if (x < 0f) drawRect(bg, Offset(size.width + x, 0f), Size(-x, size.height))
        }.padding(horizontal = 24.dp),
        contentAlignment = if (finishing) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        if (direction != SwipeToDismissBoxValue.Settled) {
            Icon(
                if (finishing) Icons.Filled.Check else Icons.Filled.Delete,
                contentDescription = null,
                tint = if (finishing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onError,
                modifier = Modifier.scale(iconScale),
            )
        }
    }
}

@Composable
private fun TaskRow(
    task: TaskEntity,
    list: ListEntity?,
    showList: Boolean,
    /** Off under a day's own heading, where only the time is left to say. */
    showDay: Boolean,
    part: PanelPart,
    today: LocalDate,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val overdue = isOverdue(task, today, rememberNowMinute())
    val dueColor by animateColorAsState(if (overdue) scheme.error else scheme.onSurfaceVariant, tween(400), label = "dueColor")
    val day = task.dueDate?.let { LocalDate.ofEpochDay(it) }
    val late = !task.done && day != null && day.isBefore(today)
    val dayText = if (day != null && (showDay || late)) formatDay(day, today) else null
    val timeText = task.dueMinute?.let { formatMinute(it) }
    Surface(
        onClick = onOpen,
        shape = part.shape,
        color = scheme.panel(),
        contentColor = scheme.onSurface,
        modifier = modifier.fillMaxWidth().panelEdge(part, scheme.panelEdge(), scheme.onSurface.copy(alpha = 0.1f)),
    ) {
        Row(
            Modifier.heightIn(min = 62.dp).padding(start = 7.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CheckCircle(
                checked = task.done,
                onToggle = onToggle,
                label = task.title,
                ring = if (task.priority > 0 && !task.done) Priority.color(task.priority) else null,
            )
            Column(Modifier.weight(1f).padding(start = 5.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                StrikeText(
                    text = task.title,
                    struck = task.done,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium),
                    color = scheme.onSurface,
                    mutedColor = scheme.onSurfaceVariant,
                )
                val shownList = if (showList) list else null
                val rule = if (task.done) null else com.thangkieu.tick.data.Repeat.decode(task.repeatRule)
                if (shownList != null || task.remind || rule != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (shownList != null) {
                            ListMark(shownList)
                            Text(shownList.name, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        }
                        if (rule != null) {
                            Icon(TickIcons.Repeat, contentDescription = "Repeats", modifier = Modifier.size(14.dp), tint = scheme.onSurfaceVariant)
                            Text(rule.short(), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1)
                        }
                        if (task.remind && !task.done) {
                            Icon(Icons.Filled.Notifications, contentDescription = "Reminder on", modifier = Modifier.size(14.dp), tint = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (dayText != null || timeText != null) {
                Column(Modifier.padding(start = 10.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (dayText != null) {
                        Text(
                            dayText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = dueColor,
                            maxLines = 1,
                            modifier = (if (late) Modifier.background(scheme.error.copy(alpha = 0.14f), RoundedCornerShape(12.dp)).padding(horizontal = 9.dp, vertical = 2.dp) else Modifier)
                                .semantics { if (late) contentDescription = "Overdue, $dayText" },
                        )
                    }
                    if (timeText != null) {
                        Text(
                            timeText,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = if (dayText == null) 15.sp else 14.sp, fontFeatureSettings = "tnum"),
                            color = dueColor,
                            fontWeight = if (overdue) FontWeight.Medium else null,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (task.priority > 0 && !task.done) PriorityFlag(task.priority, Modifier.padding(start = 8.dp), size = 16.dp)
        }
    }
}

@Composable
private fun CompletedHeader(count: Int, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val rotation by animateFloatAsState(if (open) 180f else 0f, spring(dampingRatio = 0.7f), label = "chevron")
    // A small, quiet button.
    Row(modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp)) {
        Surface(
            onClick = onToggle,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            shape = RoundedCornerShape(17.dp),
        ) {
            Row(
                Modifier.heightIn(min = 34.dp).padding(start = 8.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (open) "Hide completed tasks" else "Show completed tasks",
                    modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = rotation },
                )
                Spacer(Modifier.width(4.dp))
                Text("Completed · ", style = MaterialTheme.typography.labelLarge)
                AnimatedContent(count, label = "doneCount") { Text("$it", style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@Composable
private fun EmptyState(doneCount: Int, filter: Filter, modifier: Modifier = Modifier) {
    val allDone = doneCount > 0
    val title = when {
        allDone && filter == Filter.Today -> "All done for today"
        allDone -> "All done here"
        filter == Filter.Upcoming -> "Nothing coming up"
        filter is Filter.InList -> "This list is empty"
        else -> "All clear"
    }
    val line = when {
        allDone && filter == Filter.Today -> if (doneCount == 1) "You finished 1 task. Enjoy the rest of your day." else "You finished $doneCount tasks. Enjoy the rest of your day."
        allDone -> "Everything here is ticked off."
        filter == Filter.Today -> "Nothing due today. Tap +, or hold the mic and talk."
        filter == Filter.Upcoming -> "Nothing planned ahead. Tap +, or hold the mic and talk."
        else -> "Tap +, or hold the mic and talk."
    }
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 38.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PlayCat(Modifier.width(190.dp).aspectRatio(840f / 649f))
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = scheme.onSurface, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(line, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
