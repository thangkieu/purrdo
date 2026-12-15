package com.thangkieu.tick.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.thangkieu.tick.data.TaskEntity
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Something the app was opened for: a widget's + button or a tapped reminder. */
sealed interface Launch {
    data object NewTask : Launch
    data class OpenTask(val id: Long) : Launch
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun TickRoot(vm: MainViewModel, launch: Launch?, onLaunchHandled: () -> Unit) {
    val tasks by vm.tasks.collectAsState()
    val lists by vm.lists.collectAsState()
    val settings by vm.settings.collectAsState()
    val filter by vm.filter.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var newTask by rememberSaveable { mutableStateOf(false) }
    var newList by rememberSaveable { mutableStateOf(false) }
    var colours by rememberSaveable { mutableStateOf(false) }
    var ramble by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(launch) {
        when (launch) {
            Launch.NewTask -> { openId = null; ramble = false; newTask = true }
            is Launch.OpenTask -> { ramble = false; newTask = false; openId = launch.id }
            null -> {}
        }
        if (launch != null) onLaunchHandled()
    }

    val s = settings ?: return
    val all = tasks ?: return

    fun toggle(t: TaskEntity) {
        val nowDone = !t.done
        vm.setDone(t.id, nowDone)
        if (nowDone) scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar("Done: ${t.title}", actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) vm.setDone(t.id, false)
        }
    }

    fun delete(t: TaskEntity) {
        vm.delete(t)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar("Deleted: ${t.title}", actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) vm.restore(t)
        }
    }

    TickTheme(s) {
        Box(Modifier.fillMaxSize()) {
            SharedTransitionLayout {
                val open = openId?.let { id -> all.firstOrNull { it.id == id } }
                AnimatedContent(
                    targetState = open,
                    contentKey = { it?.id },
                    transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) },
                    label = "listDetail",
                ) { task ->
                    if (task == null) {
                        TaskListScreen(
                            tasks = all,
                            lists = lists,
                            filter = filter,
                            snackbar = snackbar,
                            sharedScope = this@SharedTransitionLayout,
                            visibilityScope = this@AnimatedContent,
                            onFilter = vm::setFilter,
                            onToggle = ::toggle,
                            onDelete = ::delete,
                            onOpen = { openId = it.id },
                            onNewTask = { newTask = true },
                            onNewList = { newList = true },
                            onColours = { colours = true },
                            onRamble = { ramble = true },
                        )
                    } else {
                        DetailScreen(
                            task = task,
                            lists = lists,
                            sharedScope = this@SharedTransitionLayout,
                            visibilityScope = this@AnimatedContent,
                            onBack = { openId = null },
                            onSave = { vm.update(it) },
                            onToggle = { toggle(it) },
                            onDelete = { openId = null; delete(it) },
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = ramble,
                enter = slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(200)),
                exit = slideOutVertically(tween(300, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(200)),
            ) {
                RambleScreen(
                    vm = vm,
                    lists = lists,
                    onClose = { ramble = false },
                    onAdded = { n ->
                        ramble = false
                        vm.setFilter(Filter.All)
                        scope.launch { snackbar.showSnackbar(if (n == 1) "1 task added" else "$n tasks added") }
                    },
                )
            }
        }

        if (newTask) {
            val f = filter
            NewTaskSheet(
                lists = lists,
                initialDate = if (f == Filter.Today) LocalDate.now() else null,
                initialListId = (f as? Filter.InList)?.id,
                onDismiss = { newTask = false },
                onAdd = { vm.add(it) },
            )
        }
        if (newList) {
            NewListSheet(
                onDismiss = { newList = false },
                onCreate = { name, color -> vm.addList(name, color) { id -> vm.setFilter(Filter.InList(id)) } },
            )
        }
        if (colours) {
            ColourSheet(
                settings = s,
                onDismiss = { colours = false },
                onPick = vm::setColor,
                onWallpaper = vm::setMatchWallpaper,
                onThemeMode = vm::setThemeMode,
            )
        }
    }
}
