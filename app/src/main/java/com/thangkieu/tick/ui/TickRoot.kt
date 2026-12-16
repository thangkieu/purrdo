package com.thangkieu.tick.ui

import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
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
import androidx.compose.foundation.background
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.data.Backdrop
import com.thangkieu.tick.data.FallingEffect
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Something the app was opened for: a widget's + button or a tapped reminder. */
sealed interface Launch {
    data object NewTask : Launch
    data class OpenTask(val id: Long) : Launch
}

/** Tells the activity which status bar icons to use: true for white, false for dark, null to follow the theme. */
@Composable
private fun TickRootStatusIcons(whiteIcons: Boolean?, onStatusIcons: (Boolean?) -> Unit) {
    LaunchedEffect(whiteIcons) { onStatusIcons(whiteIcons) }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun TickRoot(vm: MainViewModel, launch: Launch?, onLaunchHandled: () -> Unit, onStatusIcons: (Boolean?) -> Unit = {}) {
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
    // Fitting a photo: a newly picked one waits in a side file until you tap Use this background.
    var adjusting by rememberSaveable { mutableStateOf(false) }
    var adjustingNew by rememberSaveable { mutableStateOf(false) }
    var pendingStamp by rememberSaveable { mutableStateOf(0L) }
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
        note(if (granted) "Ready. Hold the mic while you talk." else "Allow the microphone in Settings to talk to Purrdo.")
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

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            if (BackdropPhoto.importPending(context, uri)) {
                pendingStamp = System.currentTimeMillis()
                colours = false
                adjustingNew = true
                adjusting = true
            } else {
                note("Purrdo couldn't open that photo. Try another one.")
            }
        }
    }
    fun choosePhoto() = pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    val savedPhoto by rememberBackdropPhoto(settings?.photoStamp ?: 0L)
    val frost by rememberFrost(savedPhoto)
    var bandBottom by remember { mutableIntStateOf(0) }
    val pendingPhoto by produceState<ImageBitmap?>(null, pendingStamp, adjustingNew) {
        value = if (adjustingNew && pendingStamp != 0L) BackdropPhoto.load(BackdropPhoto.pendingFile(context)) else null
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

    var pendingDelete by remember { mutableStateOf<TaskEntity?>(null) }
    var pendingFromDetail by remember { mutableStateOf(false) }

    fun delete(t: TaskEntity) {
        vm.delete(t)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar("Deleted: ${t.title}", actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) vm.restore(t)
        }
    }

    /** Deletes now, or asks first when that setting is on. */
    fun requestDelete(t: TaskEntity, fromDetail: Boolean) {
        if (s.confirmDelete) {
            pendingDelete = t
            pendingFromDetail = fromDetail
        } else {
            if (fromDetail) openId = null
            delete(t)
        }
    }

    val dark = s.isDark(isSystemInDarkTheme())
    val hasBackdrop = when (s.backdrop) {
        Backdrop.None -> false
        Backdrop.Photo -> savedPhoto != null
        else -> true
    }

    val falling = s.falling != FallingEffect.Off
    TickTheme(s) {
      val headerInk = rememberHeaderInk(s, dark, savedPhoto)
      // Over your photo the status bar icons match the band at the top; the photo screen is dark, so white there.
      TickRootStatusIcons(
          whiteIcons = when {
              adjusting -> true
              openId == null && headerInk != null -> headerInk.darkTop
              else -> null
          },
          onStatusIcons = onStatusIcons,
      )
      val photoBehind = if (s.backdrop == Backdrop.Photo) savedPhoto?.let { PhotoBehind(it, s.photoScale, s.photoX, s.photoY, s.dim, dark, frost) } else null
      CompositionLocalProvider(LocalHasBackdrop provides hasBackdrop, LocalSeeThrough provides (hasBackdrop || falling), LocalHeaderInk provides headerInk, LocalPhotoBehind provides photoBehind) {
        Box(Modifier.fillMaxSize()) {
            if (hasBackdrop || falling) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    if (hasBackdrop) BackdropLayer(s, dark, savedPhoto)
                    // The blurred band behind the header sits under the falling petals and snow, on the list screen only.
                    if (photoBehind != null && bandBottom > 0) {
                        val bandAlpha by animateFloatAsState(if (openId == null) 1f else 0f, tween(300), label = "bandAlpha")
                        TopBand(
                            photoBehind,
                            darkTop = headerInk?.darkTop == true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(with(LocalDensity.current) { bandBottom.toDp() + 6.dp })
                                .graphicsLayer { alpha = bandAlpha },
                        )
                    }
                    FallingLayer(s.falling, dark)
                }
            }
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
                            onDelete = { requestDelete(it, fromDetail = false) },
                            onOpen = { openId = it.id },
                            onNewTask = { newTask = true },
                            onNewList = { newList = true },
                            onDeleteList = { id -> vm.deleteList(id) },
                            askBeforeDelete = s.confirmDelete,
                            showCompleted = s.showCompleted,
                            onShowCompleted = vm::setShowCompleted,
                            onColours = { colours = true },
                            micListening = speech.listening,
                            micLevel = speech.level,
                            onHoldStart = ::holdStart,
                            onHoldEnd = ::holdEnd,
                            onBandBottom = { bandBottom = it },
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
                            onDelete = { requestDelete(it, fromDetail = true) },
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

            AnimatedVisibility(
                visible = adjusting,
                enter = slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(200)),
                exit = slideOutVertically(tween(300, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(200)),
            ) {
                val isNew = adjustingNew
                AdjustPhotoScreen(
                    photo = if (isNew) pendingPhoto else savedPhoto,
                    dark = dark,
                    initialScale = if (isNew) 1f else s.photoScale,
                    initialX = if (isNew) 0f else s.photoX,
                    initialY = if (isNew) 0f else s.photoY,
                    initialDim = s.dim,
                    initialBlur = s.blur,
                    onChooseAnother = ::choosePhoto,
                    onCancel = {
                        adjusting = false
                        if (isNew) { BackdropPhoto.dropPending(context); adjustingNew = false }
                    },
                    onUse = { sc, x, y, dim, blur ->
                        val stamp = if (isNew) {
                            if (BackdropPhoto.commitPending(context)) System.currentTimeMillis() else null
                        } else null
                        if (isNew && stamp == null) {
                            note("Purrdo couldn't save that photo. Try again.")
                        } else {
                            vm.setPhoto(sc, x, y, dim, blur, stamp)
                        }
                        adjusting = false
                        adjustingNew = false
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
                onConfirmDelete = vm::setConfirmDelete,
                dark = dark,
                photo = savedPhoto,
                onBackdrop = vm::setBackdrop,
                onDim = vm::setDim,
                onBlur = vm::setBlur,
                onFalling = vm::setFalling,
                onPickPhoto = ::choosePhoto,
                onAdjustPhoto = { colours = false; adjustingNew = false; adjusting = true },
            )
        }
        pendingDelete?.let { t ->
            var dontAsk by remember(t.id) { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text("Delete this task?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(if (t.remind) "\u201C${t.title}\u201D and its reminder will be removed." else "\u201C${t.title}\u201D will be removed.")
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { dontAsk = !dontAsk },
                        ) {
                            Checkbox(checked = dontAsk, onCheckedChange = { dontAsk = it })
                            Text("Don't ask me again")
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (dontAsk) vm.setConfirmDelete(false)
                            if (pendingFromDetail) openId = null
                            pendingDelete = null
                            delete(t)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) { Text("Delete") }
                },
                dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
            )
        }
      }
    }
}
