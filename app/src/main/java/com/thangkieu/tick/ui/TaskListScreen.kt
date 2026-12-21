@file:OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.thangkieu.tick.ui

import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.data.SortMode
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.YearMonth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.text.style.TextOverflow
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Which tasks a view shows. Done tasks in Today only count if they were finished today. */
fun visibleTasks(all: List<TaskEntity>, filter: Filter, today: LocalDate, sort: SortMode = SortMode.DatePriority): Pair<List<TaskEntity>, List<TaskEntity>> {
    val t = today.toEpochDay()
    val match: (TaskEntity) -> Boolean = when (filter) {
        Filter.Today -> { x -> x.dueDate != null && x.dueDate <= t && (!x.done || doneDay(x) == today) }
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
    /** Opens the new task sheet for a day, or with no day set. */
    onNewTask: (LocalDate?) -> Unit,
    onNewList: () -> Unit,
    onDeleteList: (Long) -> Unit,
    askBeforeDelete: Boolean,
    showCompleted: Boolean,
    onShowCompleted: (Boolean) -> Unit,
    onColours: () -> Unit,
    micListening: Boolean,
    micLevel: Float,
    onHoldStart: () -> Boolean,
    onHoldEnd: () -> Unit,
    onSort: () -> Unit = {},
    sortMode: SortMode = SortMode.DatePriority,
    groupByDate: Boolean = true,
    listState: LazyListState = rememberLazyListState(),
    /** The month on show in Upcoming, and the day picked in it, if any. */
    month: YearMonth = YearMonth.now(),
    onMonth: (YearMonth) -> Unit = {},
    pickedDay: LocalDate? = null,
    onPickDay: (LocalDate?) -> Unit = {},
    /** Words over your own photo are white. */
    overPhoto: Boolean = false,
    cover: @Composable () -> Unit,
) {
    val today = LocalDate.now()
    val nowMinute = rememberNowMinute()
    val scope = rememberCoroutineScope()
    val picked = pickedDay.takeIf { filter == Filter.Upcoming }
    val (open, done) = remember(tasks, filter, today, sortMode, picked) {
        if (picked != null) tasksOn(tasks, picked, sortMode) else visibleTasks(tasks, filter, today, sortMode)
    }
    val groups = remember(open, today, sortMode, groupByDate, picked) {
        // A picked day already has its own heading.
        if (!groupByDate || picked != null) emptyList() else groupOpen(open, today, sortMode)
    }
    val listsById = remember(lists) { lists.associateBy { it.id } }
    val doneOpen = showCompleted || picked != null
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

    Scaffold(
        containerColor = if (LocalSeeThrough.current) Color.Transparent else MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            HomeNav(
                filter = filter,
                onFilter = { f ->
                    onFilter(f)
                    if (f == Filter.Upcoming && filter == Filter.Upcoming) onPickDay(null)
                    scope.launch { listState.scrollToItem(0) }
                },
                listening = micListening,
                level = micLevel,
                onNewTask = { onNewTask(if (filter == Filter.Today) today else picked) },
                onHoldStart = onHoldStart,
                onHoldEnd = onHoldEnd,
            )
        },
    ) { padding ->
        val side = Modifier.padding(horizontal = 16.dp)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp + padding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val header: @Composable () -> Unit = {
                Header(
                    filter = filter,
                    lists = lists,
                    line = when (filter) {
                        Filter.Today -> today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
                        Filter.Upcoming -> upcomingLine(tasks, today)
                        else -> if (open.size == 1) "1 task open" else "${open.size} tasks open"
                    },
                    overPhoto = overPhoto && filter == Filter.Today,
                    onColours = onColours,
                    onSort = onSort,
                    onDeleteList = { id -> confirmDelete = lists.firstOrNull { it.id == id } },
                )
            }
            if (filter == Filter.Today) {
                item("top-today") {
                    Box {
                        cover()
                        Column(Modifier.statusBarsPadding()) {
                            header()
                            Spacer(Modifier.height(32.dp))
                            QuickAddCard(today, micListening, onNewTask, onHoldStart, onHoldEnd, side.pileAnchor("voice", corner = 28.dp, light = true))
                        }
                    }
                }
                if (open.isNotEmpty() || done.isNotEmpty()) {
                    item("strip") {
                        DayStrip((open + done).map { moodOf(it, today, nowMinute) }, side.padding(top = 14.dp, bottom = 6.dp))
                    }
                }
            } else {
                item("top") {
                    Column(Modifier.statusBarsPadding()) {
                        header()
                        if (filter != Filter.Upcoming) ListChips(filter, lists, tasks, onFilter, onNewList)
                    }
                }
                if (filter == Filter.Upcoming) {
                    item("month") {
                        val moods = remember(tasks, today, nowMinute) { dayMoods(tasks, today, nowMinute) }
                        MonthCard(month, moods, today, picked, onMonth, { onPickDay(if (it == picked) null else it) }, side)
                    }
                    if (picked != null) {
                        item("picked") {
                            Row(side.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(formatDay(picked, today), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                                TextButton(onClick = { onPickDay(null) }) { Text("Show all") }
                            }
                        }
                    }
                }
            }
            if (open.isEmpty() && (picked == null || done.isEmpty())) {
                item(key = "empty") {
                    EmptyState(doneCount = done.size, filter = filter, dayPicked = picked != null, modifier = Modifier.animateItem().then(side))
                }
            }
            val openRow: @Composable androidx.compose.foundation.lazy.LazyItemScope.(Int, TaskEntity) -> Unit = { index, t ->
                SwipeRow(
                    task = t,
                    list = t.listId?.let { listsById[it] },
                    showList = filter !is Filter.InList,
                    today = today,
                    index = index,
                    animateIn = firstOpen,
                    sharedScope = sharedScope,
                    visibilityScope = visibilityScope,
                    onToggle = onToggle,
                    onDelete = onDelete,
                    askBeforeDelete = askBeforeDelete,
                    onOpen = onOpen,
                )
            }
            if (groups.isEmpty()) {
                taskItems(open, content = openRow)
            } else {
                var start = 0
                groups.forEach { g ->
                    item(key = "group-${g.key}", contentType = "group") {
                        GroupHeading(g, modifier = Modifier.animateItem().peekOver(PawOverhang))
                    }
                    taskItems(g.tasks, offset = start, content = openRow)
                    start += g.tasks.size
                }
            }
            if (done.isNotEmpty()) {
                item(key = "done-header") {
                    CompletedHeader(done.size, doneOpen, { onShowCompleted(!showCompleted) }.takeIf { picked == null }, Modifier.animateItem().then(side))
                }
                if (doneOpen) {
                    taskItems(done) { index, t ->
                        SwipeRow(
                            task = t,
                            list = t.listId?.let { listsById[it] },
                            showList = filter !is Filter.InList,
                            today = today,
                            index = index,
                            animateIn = false,
                            sharedScope = sharedScope,
                            visibilityScope = visibilityScope,
                            onToggle = onToggle,
                            onDelete = onDelete,
                            askBeforeDelete = askBeforeDelete,
                            onOpen = onOpen,
                        )
                    }
                }
            }
        }
    }
}

/** Small helper so both sections share the same keyed rows, which lets a row glide between them. */
private fun androidx.compose.foundation.lazy.LazyListScope.taskItems(
    tasks: List<TaskEntity>,
    offset: Int = 0,
    content: @Composable androidx.compose.foundation.lazy.LazyItemScope.(Int, TaskEntity) -> Unit,
) {
    items(count = tasks.size, key = { tasks[it].id }, contentType = { "task" }) { i -> content(offset + i, tasks[i]) }
}

/** How far a heading's cat hangs its paws over the first card: the gap between rows, and a little more. */
private val PawOverhang = 15.dp

/** A day (or priority) heading: a cat in that group's mood, peeking over the first card. */
@Composable
private fun GroupHeading(group: TaskGroup, modifier: Modifier = Modifier) {
    val first = group.tasks.first()
    val today = LocalDate.now()
    val face = when (group.kind) {
        GroupKind.Overdue -> CatFace.Worried
        GroupKind.Today -> CatFace.Happy
        GroupKind.Day -> CatFace.Thinking
        GroupKind.NoDate -> CatFace.Calm
        // Sorted by priority, a group mixes days, so the cat goes by its first task.
        GroupKind.Priority -> moodOf(first, today, rememberNowMinute()).face
    }
    Row(modifier.fillMaxWidth().padding(start = 34.dp, end = 22.dp, top = 6.dp), verticalAlignment = Alignment.Bottom) {
        Cat(face, Modifier.size(width = 62.dp, height = 46.dp), peeking = true)
        Row(
            Modifier.padding(start = 14.dp, bottom = PawOverhang + 2.dp).weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (group.kind == GroupKind.Priority) PriorityFlag(first.priority, size = 16.dp)
            Text(
                group.label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (group.kind == GroupKind.Overdue) overdueInk() else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(group.tasks.size.toString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** "5 tasks coming up, the next one tomorrow." */
fun upcomingLine(tasks: List<TaskEntity>, today: LocalDate): String {
    val ahead = tasks.filter { !it.done && it.dueDate != null && it.dueDate > today.toEpochDay() }
    val next = ahead.minOfOrNull { it.dueDate!! } ?: return "Nothing planned ahead yet."
    val day = LocalDate.ofEpochDay(next).let { if (it == today.plusDays(1)) "tomorrow" else formatDay(it, today) }
    return if (ahead.size == 1) "1 task coming up, $day." else "${ahead.size} tasks coming up, the next one $day."
}

@Composable
private fun Header(
    filter: Filter,
    lists: List<ListEntity>,
    line: String,
    overPhoto: Boolean,
    onColours: () -> Unit,
    onSort: () -> Unit,
    onDeleteList: (Long) -> Unit,
) {
    val title = when (filter) {
        Filter.Today -> "Today"
        Filter.Upcoming -> "Upcoming"
        Filter.All -> "All tasks"
        is Filter.InList -> lists.firstOrNull { it.id == filter.id }?.name ?: "List"
    }
    val ink = if (overPhoto) Color.White else MaterialTheme.colorScheme.onSurface
    val softInk = if (overPhoto) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    val halo = if (overPhoto) Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 1f), 12f) else null
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 6.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
            Text(
                title,
                style = MaterialTheme.typography.displayLarge.copy(shadow = halo),
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layout = it },
                modifier = Modifier.pileAnchor("title", text = layout),
            )
            Text(line, style = MaterialTheme.typography.bodyMedium.copy(shadow = halo), color = softInk)
        }
        IconButton(onClick = onSort) { Icon(TickIcons.Sort, "Sort", tint = ink) }
        IconButton(onClick = onColours) { Icon(TickIcons.Tune, "Settings", tint = ink) }
        if (filter is Filter.InList) {
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "List options", tint = ink) }
                TickMenu(menu, { menu = false }) {
                    MenuRow(
                        "Delete list",
                        color = MaterialTheme.colorScheme.error,
                        leading = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp)) },
                        onClick = { menu = false; onDeleteList(filter.id) },
                    )
                }
            }
        }
    }
}

/** All tasks, each of your lists, and a way to make a new one. */
@Composable
private fun ListChips(
    filter: Filter,
    lists: List<ListEntity>,
    tasks: List<TaskEntity>,
    onFilter: (Filter) -> Unit,
    onNewList: () -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "all") { ListChip("All", filter == Filter.All, { onFilter(Filter.All) }) }
        items(lists, key = { "list-${it.id}" }) { l ->
            val count = tasks.count { !it.done && it.listId == l.id }
            ListChip(if (count > 0) "${l.name}  $count" else l.name, filter == Filter.InList(l.id), { onFilter(Filter.InList(l.id)) }, Modifier.animateItem()) {
                ListDot(l.color, size = 12.dp)
            }
        }
        item(key = "new-list") {
            ListChip("New list", false, onNewList) { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) }
        }
    }
}

@Composable
private fun ListChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, leading: (@Composable () -> Unit)? = null) {
    Surface(
        selected = selected,
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.inverseSurface else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    ) {
        Row(
            Modifier.heightIn(min = 48.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            leading?.invoke()
            Text(label, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun androidx.compose.foundation.lazy.LazyItemScope.SwipeRow(
    task: TaskEntity,
    list: ListEntity?,
    showList: Boolean,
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
            .padding(horizontal = 16.dp)
            .animateItem(
                fadeInSpec = tween(220),
                placementSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
                fadeOutSpec = tween(160),
            )
            .graphicsLayer {
                alpha = enter.value
                translationY = (1f - enter.value) * 24.dp.toPx()
            },
        backgroundContent = { SwipeBackground(state.dismissDirection, state.progress, task.done) },
    ) {
        with(sharedScope) {
            TaskRow(
                task = task,
                list = list,
                showList = showList,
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
private fun SwipeBackground(direction: SwipeToDismissBoxValue, progress: Float, done: Boolean) {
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
        Modifier.fillMaxSize().clip(MaterialTheme.shapes.large).background(bg).padding(horizontal = 24.dp),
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
fun TaskRow(
    task: TaskEntity,
    list: ListEntity?,
    showList: Boolean,
    today: LocalDate,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val due = dueLabel(task, today)
    val mood = moodOf(task, today, rememberNowMinute())
    val overdue = mood == Mood.Overdue
    val soft = onMoodSoft()
    val dueColor by animateColorAsState(
        if (overdue) overdueInk() else soft,
        tween(400), label = "dueColor",
    )
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.large,
        color = moodColor(mood),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.heightIn(min = 68.dp).padding(start = 8.dp, end = 18.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CheckCircle(
                checked = task.done,
                onToggle = onToggle,
                label = task.title,
                ring = if (task.priority > 0 && !task.done) Priority.color(task.priority) else null,
            )
            Column(Modifier.weight(1f).padding(start = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                StrikeText(
                    text = task.title,
                    struck = task.done,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    mutedColor = soft,
                )
                val showListHere = showList && list != null
                val rule = if (task.done) null else com.thangkieu.tick.data.Repeat.decode(task.repeatRule)
                if (due != null || showListHere || task.remind || rule != null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (showListHere) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                ListDot(list.color)
                                Text(list.name, style = MaterialTheme.typography.bodySmall, color = soft)
                            }
                        }
                        if (due != null) {
                            Text(
                                due,
                                style = MaterialTheme.typography.bodySmall,
                                color = dueColor,
                                fontWeight = if (overdue) FontWeight.SemiBold else null,
                                maxLines = 1,
                            )
                        }
                        if (rule != null) {
                            Icon(TickIcons.Repeat, contentDescription = "Repeats", modifier = Modifier.size(14.dp), tint = soft)
                            Text(rule.short(), style = MaterialTheme.typography.bodySmall, color = soft, maxLines = 1)
                        }
                        if (task.remind && !task.done) {
                            Icon(Icons.Filled.Notifications, contentDescription = "Reminder on", modifier = Modifier.size(14.dp), tint = soft)
                        }
                    }
                }
            }
            if (task.priority > 0 && !task.done) PriorityFlag(task.priority, Modifier.padding(start = 8.dp), size = 16.dp)
        }
    }
}

/** The green pill over finished tasks. With no [onToggle] (a day picked in the calendar) they always show. */
@Composable
private fun CompletedHeader(count: Int, open: Boolean, onToggle: (() -> Unit)?, modifier: Modifier = Modifier) {
    val rotation by animateFloatAsState(if (open) 180f else 0f, spring(dampingRatio = 0.7f), label = "chevron")
    Row(modifier.fillMaxWidth().padding(top = 10.dp)) {
        Surface(
            onClick = { onToggle?.invoke() },
            enabled = onToggle != null,
            color = moodColor(Mood.Done),
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = CircleShape,
        ) {
            Row(
                Modifier.heightIn(min = 48.dp).padding(start = 14.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Cat(Mood.Done.face, Modifier.size(width = 32.dp, height = 27.dp))
                Text("Completed", style = MaterialTheme.typography.titleSmall)
                AnimatedContent(count, label = "doneCount") { Text("$it", style = MaterialTheme.typography.titleSmall) }
                if (onToggle != null) {
                    Icon(
                        Icons.Filled.KeyboardArrowDown,
                        contentDescription = if (open) "Hide completed tasks" else "Show completed tasks",
                        modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = rotation },
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(doneCount: Int, filter: Filter, dayPicked: Boolean, modifier: Modifier = Modifier) {
    val allDone = doneCount > 0
    val title = when {
        dayPicked -> "Nothing on this day"
        allDone && filter == Filter.Today -> "All done for today"
        allDone -> "All done here"
        filter == Filter.Upcoming -> "Nothing coming up"
        filter is Filter.InList -> "This list is empty"
        else -> "All clear"
    }
    val add = "Tap + to add a task, or hold it and talk."
    val line = when {
        dayPicked -> add
        allDone && filter == Filter.Today -> if (doneCount == 1) "You finished 1 task. Enjoy the rest of your day." else "You finished $doneCount tasks. Enjoy the rest of your day."
        allDone -> "Everything here is ticked off."
        filter == Filter.Today -> "Nothing due today. $add"
        filter == Filter.Upcoming -> "Nothing planned ahead. $add"
        else -> add
    }
    val mood = if (allDone) Mood.Done else Mood.Someday
    Column(modifier.fillMaxWidth().padding(top = 8.dp)) {
        Cat(mood.face, Modifier.padding(start = 22.dp).peekOver(8.dp).size(width = 84.dp, height = 62.dp), peeking = true)
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = moodColor(mood)) {
            Column(Modifier.padding(horizontal = 22.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(line, style = MaterialTheme.typography.bodyMedium, color = onMoodSoft())
            }
        }
    }
}
