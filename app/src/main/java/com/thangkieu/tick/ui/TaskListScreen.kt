@file:OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class)

package com.thangkieu.tick.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import kotlin.math.roundToInt
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.data.SortMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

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
    onDeleteList: (Long) -> Unit,
    askBeforeDelete: Boolean,
    showCompleted: Boolean,
    onShowCompleted: (Boolean) -> Unit,
    onColours: () -> Unit,
    micListening: Boolean,
    micLevel: Float,
    onHoldStart: () -> Boolean,
    onHoldEnd: () -> Unit,
    onBandBottom: (Int) -> Unit = {},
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

    Scaffold(
        containerColor = if (LocalSeeThrough.current) Color.Transparent else MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.pileAnchor("voice", corner = 18.dp, light = true)) { HoldMicButton(micListening, micLevel, onHoldStart, onHoldEnd) }
                ExtendedFloatingActionButton(
                    onClick = onNewTask,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("New task") },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.pileAnchor("bar", corner = 18.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
    ) { padding ->
        // Where the header ends on screen, so the blurred band behind it (drawn under the petals) fades out just above the buttons.
        Box(Modifier.fillMaxSize()) {
        // The header adds the status bar space itself, so the screen doesn't add it a second time.
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.onGloballyPositioned { onBandBottom(it.boundsInRoot().bottom.roundToInt()) }) {
                Header(filter, lists, open.size, done.size, onColours, onSort, onDeleteList = { id -> confirmDelete = lists.firstOrNull { it.id == id } })
            }
            FilterRow(filter, lists, tasks, today, onFilter, onNewList)
            Spacer(Modifier.height(4.dp))
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp + padding.calculateBottomPadding()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (open.isEmpty()) {
                    item(key = "empty") {
                        EmptyState(doneCount = done.size, filter = filter, modifier = Modifier.animateItem())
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
                    groups.forEachIndexed { gi, g ->
                        item(key = "group-${g.key}", contentType = "group") {
                            GroupHeading(g, first = gi == 0, modifier = Modifier.animateItem())
                        }
                        taskItems(g.tasks, offset = start, content = openRow)
                        start += g.tasks.size
                    }
                }
                if (done.isNotEmpty()) {
                    item(key = "done-header") {
                        CompletedHeader(done.size, doneOpen, { onShowCompleted(!doneOpen) }, Modifier.animateItem())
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

/** A day (or priority) heading in the list, with how many tasks sit under it. */
@Composable
private fun GroupHeading(group: TaskGroup, first: Boolean, modifier: Modifier = Modifier) {
    val ink = LocalHeaderInk.current
    val halo = ink?.let { Shadow(it.halo, Offset.Zero, 12f) }
    val soft = ink?.soft ?: MaterialTheme.colorScheme.onSurfaceVariant
    val main = when (group.kind) {
        GroupKind.Overdue -> MaterialTheme.colorScheme.error
        GroupKind.Today -> ink?.main ?: MaterialTheme.colorScheme.primary
        else -> ink?.main ?: MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = if (first) 0.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (group.kind == GroupKind.Priority) PriorityFlag(group.tasks.first().priority, size = 14.dp)
        Text(
            group.label,
            style = MaterialTheme.typography.titleSmall.copy(shadow = halo),
            fontWeight = FontWeight.SemiBold,
            color = main,
        )
        Text(
            group.tasks.size.toString(),
            style = MaterialTheme.typography.labelMedium.copy(shadow = halo),
            color = soft,
        )
    }
}

@Composable
private fun Header(filter: Filter, lists: List<ListEntity>, openCount: Int, doneCount: Int, onColours: () -> Unit, onSort: () -> Unit, onDeleteList: (Long) -> Unit) {
    val title = when (filter) {
        Filter.Today -> "Today"
        Filter.Upcoming -> "Upcoming"
        Filter.All -> "All tasks"
        is Filter.InList -> lists.firstOrNull { it.id == filter.id }?.name ?: "List"
    }
    val ink = LocalHeaderInk.current
    val mainInk = ink?.main ?: MaterialTheme.colorScheme.onSurface
    val softInk = ink?.soft ?: MaterialTheme.colorScheme.onSurfaceVariant
    val iconInk = ink?.main ?: MaterialTheme.colorScheme.primary
    val halo = ink?.let { Shadow(it.halo, Offset.Zero, 14f) }
    val overPhoto = LocalPhotoBehind.current != null
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 8.dp, top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())),
                style = if (overPhoto) MaterialTheme.typography.titleSmall.copy(shadow = halo, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                else MaterialTheme.typography.titleSmall.copy(shadow = halo),
                color = if (overPhoto) mainInk else softInk,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onSort) {
                Icon(TickIcons.Sort, contentDescription = "Sort", tint = iconInk)
            }
            IconButton(onClick = onColours) {
                Icon(TickIcons.Tune, contentDescription = "Settings", tint = iconInk)
            }
        }
        // Same height on every tab, so switching from Today (with its ring) doesn't make the page jump.
        Row(Modifier.padding(end = 12.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            AnimatedContent(
                targetState = title,
                transitionSpec = {
                    (slideInVertically(spring(stiffness = Spring.StiffnessMediumLow)) { it / 2 } + fadeIn(tween(180))) togetherWith
                        (slideOutVertically(tween(160)) { -it / 2 } + fadeOut(tween(120)))
                },
                modifier = Modifier.weight(1f),
                label = "title",
            ) { t ->
                var titleLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
                Text(
                    t,
                    style = MaterialTheme.typography.displaySmall.copy(shadow = halo),
                    color = mainInk,
                    maxLines = 1,
                    onTextLayout = { titleLayout = it },
                    modifier = Modifier.pileAnchor("title", text = titleLayout),
                )
            }
            if (filter == Filter.Today) {
                ProgressRing(done = doneCount, total = openCount + doneCount, textColor = mainInk)
            } else {
                Text(
                    if (openCount == 1) "1 open" else "$openCount open",
                    style = MaterialTheme.typography.titleSmall.copy(shadow = halo),
                    color = softInk,
                )
            }
            if (filter is Filter.InList) {
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menu = true }, modifier = Modifier.padding(start = 4.dp)) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "List options", tint = softInk)
                    }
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
}

@Composable
private fun FilterRow(
    filter: Filter,
    lists: List<ListEntity>,
    tasks: List<TaskEntity>,
    today: LocalDate,
    onFilter: (Filter) -> Unit,
    onNewList: () -> Unit,
) {
    val overBackdrop = LocalHasBackdrop.current
    val behind = LocalPhotoBehind.current
    val chipBg = when {
        behind != null -> Color.Transparent
        overBackdrop -> MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.75f)
        else -> Color.Transparent
    }
    // Over your photo, buttons not picked are see-through frosted glass like the empty-list card, so their words and
    // icons take the header's colour (white over a dark photo, near-black over a light one).
    val headerInk = LocalHeaderInk.current
    val chipInk = when {
        behind == null -> Color.Unspecified
        headerInk != null -> headerInk.main
        !behind.dark -> Color(0xFF2B2930)
        else -> Color.Unspecified
    }
    val colors = FilterChipDefaults.filterChipColors(
        containerColor = chipBg,
        labelColor = if (chipInk != Color.Unspecified) chipInk else MaterialTheme.colorScheme.onSurfaceVariant,
        iconColor = if (chipInk != Color.Unspecified) chipInk else MaterialTheme.colorScheme.primary,
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
    )
    val chipShape = RoundedCornerShape(16.dp)
    val chipMod = Modifier.height(44.dp)
    // Over your photo, chips that aren't picked are frosted glass with no outline of their own.
    val glassMod: (Boolean) -> Modifier = { selected -> if (behind != null && !selected) Modifier.glass(behind, chipShape, GlassTint.Airy) else Modifier }
    val border: @Composable (Boolean) -> androidx.compose.foundation.BorderStroke? = { selected ->
        if (behind != null) null else FilterChipDefaults.filterChipBorder(enabled = true, selected = selected)
    }
    val label: @Composable (String) -> Unit = {
        Text(it, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(start = 2.dp, end = 6.dp))
    }
    val lead: @Composable (@Composable () -> Unit) -> Unit = { icon -> Box(Modifier.padding(start = 4.dp)) { icon() } }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "today") { FilterChip(filter == Filter.Today, { onFilter(Filter.Today) }, { label("Today") }, leadingIcon = { lead { TodayIcon(size = 20.dp) } }, colors = colors, shape = chipShape, border = border(filter == Filter.Today), modifier = chipMod.then(glassMod(filter == Filter.Today))) }
        item(key = "upcoming") { FilterChip(filter == Filter.Upcoming, { onFilter(Filter.Upcoming) }, { label("Upcoming") }, leadingIcon = { lead { Icon(TickIcons.CalendarDots, contentDescription = null, Modifier.size(20.dp)) } }, colors = colors, shape = chipShape, border = border(filter == Filter.Upcoming), modifier = chipMod.then(glassMod(filter == Filter.Upcoming))) }
        item(key = "all") { FilterChip(filter == Filter.All, { onFilter(Filter.All) }, { label("All") }, leadingIcon = { lead { Icon(TickIcons.TickBox, contentDescription = null, Modifier.size(20.dp)) } }, colors = colors, shape = chipShape, border = border(filter == Filter.All), modifier = chipMod.then(glassMod(filter == Filter.All))) }
        item(key = "divider") { VerticalDivider(Modifier.height(28.dp).padding(horizontal = 2.dp)) }
        items(lists, key = { "list-${it.id}" }) { l ->
            val count = tasks.count { !it.done && it.listId == l.id }
            FilterChip(
                selected = filter == Filter.InList(l.id),
                onClick = { onFilter(Filter.InList(l.id)) },
                label = { label(if (count > 0) "${l.name}  $count" else l.name) },
                leadingIcon = { lead { ListDot(l.color, size = 12.dp) } },
                colors = colors,
                shape = chipShape,
                border = border(filter == Filter.InList(l.id)),
                modifier = chipMod.animateItem().then(glassMod(filter == Filter.InList(l.id))),
            )
        }
        item(key = "new-list") {
            AssistChip(
                onClick = onNewList,
                label = { label("New list") },
                leadingIcon = { lead { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp)) } },
                shape = chipShape,
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = chipBg,
                    labelColor = if (chipInk != Color.Unspecified) chipInk else MaterialTheme.colorScheme.onSurface,
                    leadingIconContentColor = if (chipInk != Color.Unspecified) chipInk else MaterialTheme.colorScheme.primary,
                ),
                border = if (behind != null) null else AssistChipDefaults.assistChipBorder(enabled = true),
                modifier = chipMod.then(glassMod(false)),
            )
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
        Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)).background(bg).padding(horizontal = 24.dp),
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
    val overdue = isOverdue(task, today, rememberNowMinute())
    val dueColor by animateColorAsState(
        if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        tween(400), label = "dueColor",
    )
    val behind = LocalPhotoBehind.current
    val rowShape = RoundedCornerShape(20.dp)
    Surface(
        onClick = onOpen,
        shape = rowShape,
        color = if (behind != null) Color.Transparent
        else MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (LocalHasBackdrop.current) 0.88f else 1f),
        modifier = modifier.fillMaxWidth().then(if (behind != null) Modifier.glass(behind, rowShape) else Modifier),
    ) {
        Row(
            Modifier.heightIn(min = 64.dp).padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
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
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    mutedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val showListHere = showList && list != null
                val rule = if (task.done) null else com.thangkieu.tick.data.Repeat.decode(task.repeatRule)
                if (due != null || showListHere || task.remind || rule != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (showListHere && list != null) {
                            ListDot(list.color)
                            Text(list.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (due != null) Text("·", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (due != null) {
                            Text(
                                due,
                                style = MaterialTheme.typography.bodySmall,
                                color = dueColor,
                                fontWeight = if (overdue) FontWeight.Medium else null,
                                maxLines = 1,
                            )
                        }
                        if (rule != null) {
                            Icon(TickIcons.Repeat, contentDescription = "Repeats", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(rule.short(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        if (task.remind && !task.done) {
                            Icon(Icons.Filled.Notifications, contentDescription = "Reminder on", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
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
    val over = LocalSeeThrough.current
    val behind = LocalPhotoBehind.current
    val pill = RoundedCornerShape(12.dp)
    // A small, quiet button: lighter glass or wash than the task cards, smaller muted text.
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier.fillMaxWidth().padding(top = 4.dp)) {
        Surface(
            onClick = onToggle,
            color = when {
                behind != null -> Color.Transparent
                over -> MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.5f)
                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.05f)
            },
            contentColor = ink,
            shape = pill,
            modifier = if (behind != null) Modifier.glass(behind, pill, GlassTint.Dim) else Modifier,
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
    val over = LocalSeeThrough.current
    val behind = LocalPhotoBehind.current
    val card = if (over && behind == null) {
        Modifier
            .shadow(8.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.12f))
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.86f))
    } else Modifier
    val inner = if (over) Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 24.dp) else Modifier.padding(horizontal = 24.dp)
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
        filter == Filter.Today -> "Nothing due today. Tap New task, or hold the mic and talk."
        filter == Filter.Upcoming -> "Nothing planned ahead. Tap New task, or hold the mic and talk."
        else -> "Tap New task, or hold the mic and talk."
    }
    // On your photo the words take the same colour as the date and title up top (white on dark), with no glow.
    val ink = if (behind != null) LocalHeaderInk.current else null
    val titleInk = ink?.main ?: MaterialTheme.colorScheme.onSurface
    val lineInk = ink?.soft ?: MaterialTheme.colorScheme.onSurfaceVariant
    val words: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().then(inner), horizontalAlignment = Alignment.CenterHorizontally) {
            PlayCat(Modifier.width(190.dp).aspectRatio(840f / 649f))
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, color = titleInk, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(line, style = MaterialTheme.typography.bodyMedium, color = lineInk, textAlign = TextAlign.Center)
        }
    }
    Box(modifier.fillMaxWidth().padding(top = 40.dp, bottom = 16.dp), contentAlignment = Alignment.Center) {
        if (behind != null) {
            GlassCard(behind, Modifier.fillMaxWidth()) { words() }
        } else {
            Box(Modifier.fillMaxWidth().then(card)) { words() }
        }
    }
}
