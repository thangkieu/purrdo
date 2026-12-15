package com.thangkieu.tick.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.scaleIn
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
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
    // What you said while holding the mic; the review screen shows while this is set.
    var rambleText by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val speech = remember { Speech(context) }
    DisposableEffect(Unit) { onDispose { speech.release() } }
    var heard by remember { mutableStateOf("") }
    var finishing by remember { mutableStateOf(false) }
    var pressedAt by remember { mutableStateOf(0L) }
    var lastRamble by remember { mutableStateOf("") }

    fun note(text: String) = scope.launch {
        snackbar.currentSnackbarData?.dismiss()
        snackbar.showSnackbar(text, duration = SnackbarDuration.Short)
    }

    fun finishHold() {
        if (!finishing) return
        finishing = false
        if (heard.isNotBlank()) { lastRamble = heard.trim(); rambleText = lastRamble }
        else note("I didn't catch anything. Hold the mic while you talk.")
    }
    speech.onText = { heard = it }
    speech.onFinal = { finishHold() }
    speech.onProblem = { finishing = false; note(it) }

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        note(if (granted) "Ready. Hold the mic while you talk." else "Allow the microphone in Settings to talk to Tick.")
    }

    fun holdStart(): Boolean {
        if (finishing) return false
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            askMic.launch(Manifest.permission.RECORD_AUDIO)
            return false
        }
        heard = ""
        pressedAt = System.currentTimeMillis()
        speech.start("")
        return true
    }

    fun holdEnd() {
        if (!speech.listening) return
        if (System.currentTimeMillis() - pressedAt < 400) {
            speech.release()
            note("Hold the mic while you talk, then let go.")
            return
        }
        finishing = true
        speech.stop()
        scope.launch { delay(2000); finishHold() }
    }

    LaunchedEffect(launch) {
        when (launch) {
            Launch.NewTask -> { openId = null; rambleText = null; newTask = true }
            is Launch.OpenTask -> { rambleText = null; newTask = false; openId = launch.id }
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
                            onDeleteList = { id -> vm.deleteList(id) },
                            onColours = { colours = true },
                            micListening = speech.listening,
                            micLevel = speech.level,
                            onHoldStart = ::holdStart,
                            onHoldEnd = ::holdEnd,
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
                visible = speech.listening || finishing,
                enter = fadeIn(tween(180)) + scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = 0.96f),
                exit = fadeOut(tween(200)),
            ) {
                ListeningOverlay(heard = heard, level = speech.level, finishing = finishing, onDevice = speech.onDevice)
            }

            AnimatedVisibility(
                visible = rambleText != null,
                enter = slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(200)),
                exit = slideOutVertically(tween(300, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(200)),
            ) {
                // Keep the last words on screen while the review slides away.
                val text = rambleText ?: lastRamble
                RambleScreen(
                    vm = vm,
                    lists = lists,
                    heard = text,
                    onClose = { rambleText = null },
                    onAdded = { n ->
                        rambleText = null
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
