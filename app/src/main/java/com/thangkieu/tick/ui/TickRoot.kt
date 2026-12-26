package com.thangkieu.tick.ui

import androidx.compose.ui.unit.dp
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.scaleIn
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.thangkieu.tick.data.Backdrop
import com.thangkieu.tick.data.PhotoTap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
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
import com.thangkieu.tick.data.FallingEffect
import com.thangkieu.tick.data.PhotoRef
import com.thangkieu.tick.data.Photos
import androidx.compose.foundation.lazy.LazyListState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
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
    val subtasks by vm.subtasks.collectAsState()
    val lists by vm.lists.collectAsState()
    val settings by vm.settings.collectAsState()
    val filter by vm.filter.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var newTask by rememberSaveable { mutableStateOf(false) }
    var editList by rememberSaveable { mutableStateOf<Long?>(null) }
    var newList by rememberSaveable { mutableStateOf(false) }
    var colours by rememberSaveable { mutableStateOf(false) }
    var sorting by rememberSaveable { mutableStateOf(false) }
    // Fitting a photo: a newly picked one waits in a side file until you tap Use this background.
    var adjusting by rememberSaveable { mutableStateOf(false) }
    var adjustingNew by rememberSaveable { mutableStateOf(false) }
    var photos by rememberSaveable { mutableStateOf(false) }
    var newTaskDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingStamp by rememberSaveable { mutableStateOf(0L) }
    // What you said while holding the add button; the review screen shows while this is set.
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
        else note("I didn't catch anything. Hold + while you talk.")
    }
    speech.onText = { heard = it }
    speech.onFinal = { finishHold() }
    speech.onProblem = { finishing = false; note(it) }

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        note(if (granted) "Ready. Hold + while you talk." else "Allow the microphone in Settings to talk to Purrdo.")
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
            note("Hold + while you talk, then let go.")
            return
        }
        finishing = true
        speech.stop()
        scope.launch { delay(2000); finishHold() }
    }

    LaunchedEffect(launch) {
        when (launch) {
            Launch.NewTask -> { openId = null; rambleText = null; newTaskDay = null; newTask = true }
            is Launch.OpenTask -> { rambleText = null; newTask = false; openId = launch.id }
            null -> {}
        }
        if (launch != null) onLaunchHandled()
    }

    // What you just picked, as addresses. Kept while a video is made ready, so turning the phone starts that again instead of losing it.
    var picked by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    // How far the video being made ready is, or null when there is none.
    var preparing by remember { mutableStateOf<Float?>(null) }
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(Photos.MAX)) { uris ->
        if (uris.isNotEmpty()) picked = ArrayList(uris.map { it.toString() })
    }
    // One photo or video goes to the placing screen first; several are added at once and can be placed later.
    LaunchedEffect(picked) {
        val uris = picked.map { Uri.parse(it) }
        if (uris.isEmpty()) return@LaunchedEffect
        try {
            if (uris.size == 1) {
                val video = CoverVideo.isVideo(context, uris[0])
                if (video) preparing = 0f
                val taken = when {
                    video -> CoverVideo.importPending(context, uris[0]) { preparing = it }
                    BackdropPhoto.importPending(context, uris[0]) -> CoverVideo.Taken.Whole
                    else -> CoverVideo.Taken.Failed
                }
                if (taken != CoverVideo.Taken.Failed) {
                    pendingStamp = System.currentTimeMillis()
                    colours = false
                    photos = false
                    adjustingNew = true
                    adjusting = true
                    if (taken == CoverVideo.Taken.Trimmed) toastNow(context, "Purrdo kept the first ${CoverVideo.MAX_SECONDS} seconds")
                } else {
                    toastNow(context, "Purrdo couldn't open that ${if (video) "video" else "photo"}. Try another one.")
                }
            } else {
                val room = Photos.MAX - vm.settings.filterNotNull().first().photos.size
                val stamp = System.currentTimeMillis()
                val tried = mutableListOf<String>()
                val added = mutableListOf<PhotoRef>()
                var trimmed = false
                try {
                    uris.take(room).forEachIndexed { i, uri ->
                        val id = (stamp + i).toString()
                        tried += id
                        val ok = if (CoverVideo.isVideo(context, uri)) {
                            preparing = 0f
                            val taken = CoverVideo.import(context, uri, id) { preparing = it }
                            if (taken == CoverVideo.Taken.Trimmed) trimmed = true
                            taken != CoverVideo.Taken.Failed
                        } else {
                            preparing = null
                            BackdropPhoto.import(context, uri, id)
                        }
                        if (ok) added += PhotoRef(id)
                    }
                } catch (e: CancellationException) {
                    tried.forEach { BackdropPhoto.delete(context, it) }
                    throw e
                }
                vm.addPhotos(added)
                colours = false
                photos = added.isNotEmpty()
                when {
                    uris.size > room -> toastNow(context, "Purrdo keeps up to ${Photos.MAX} photos and videos, so some were left out")
                    added.size < uris.size -> toastNow(context, "Purrdo couldn't open some of those")
                    trimmed -> toastNow(context, "Purrdo kept the first ${CoverVideo.MAX_SECONDS} seconds of longer videos")
                }
            }
        } finally {
            preparing = null
        }
        picked = arrayListOf()
    }
    fun choosePhoto() {
        if ((settings?.photos?.size ?: 0) >= Photos.MAX) { toastNow(context, "Purrdo keeps up to ${Photos.MAX} photos and videos. Remove one first."); return }
        pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    }

    // Backups: a file you save anywhere, a file you open to restore, a folder for the weekly copy.
    var pendingRestore by remember { mutableStateOf<com.thangkieu.tick.data.BackupData?>(null) }
    var pendingFromSafety by remember { mutableStateOf(false) }
    var hasSafetyCopy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        vm.weeklyBackupIfDue()
        hasSafetyCopy = com.thangkieu.tick.data.BackupFiles.safetyFile(context).exists()
        if (vm.driveWeeklyIfDue()) note("Drive backup didn\u2019t go through")
    }
    fun toast(text: String) = toastNow(context, text)

    // Google Drive: each step gets a token first, showing Google's permission screen when it has to.
    var driveBusy by remember { mutableStateOf(false) }
    var driveAfter by remember { mutableStateOf<DriveStep?>(null) }
    var driveFiles by remember { mutableStateOf<List<com.thangkieu.tick.data.DriveFile>?>(null) }
    var driveToken by remember { mutableStateOf<String?>(null) }
    var driveLoading by remember { mutableStateOf<String?>(null) }
    fun runDrive(step: DriveStep, token: String) = scope.launch {
        when (step) {
            DriveStep.Connect -> toast(vm.driveConnect(token) ?: "Google Drive connected. Your tasks are backed up and in sync.")
            DriveStep.BackupNow -> toast(vm.driveBackupNow(token, videos = true) ?: "Backed up to Drive")
            DriveStep.SyncOn -> toast(vm.driveSyncOn(token) ?: "Sync is on. Turn it on on your other phones too.")
            DriveStep.SyncNow -> toast(vm.driveSyncNow(token) ?: "Synced")
            DriveStep.Restore -> vm.driveList(token).fold(
                onSuccess = { colours = false; driveToken = token; driveFiles = it },
                onFailure = { toast(it.message ?: "Purrdo couldn't read your Drive backups") },
            )
        }
        driveBusy = false
    }
    val driveConsent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val step = driveAfter
        driveAfter = null
        when (val a = com.thangkieu.tick.data.DriveBackup.afterConsent(context, r.data)) {
            is com.thangkieu.tick.data.DriveAuth.Token -> { if (step != null) runDrive(step, a.token) else driveBusy = false }
            is com.thangkieu.tick.data.DriveAuth.Failed -> { driveBusy = false; toast(a.message) }
            else -> { driveBusy = false }
        }
        Unit
    }
    fun startDrive(step: DriveStep) {
        if (driveBusy) return
        driveBusy = true
        scope.launch {
            when (val a = vm.driveAuth(pick = step == DriveStep.Connect)) {
                is com.thangkieu.tick.data.DriveAuth.Token -> { runDrive(step, a.token) }
                is com.thangkieu.tick.data.DriveAuth.NeedsYou -> {
                    driveAfter = step
                    runCatching { driveConsent.launch(androidx.activity.result.IntentSenderRequest.Builder(a.intent.intentSender).build()) }
                        .onFailure { driveAfter = null; driveBusy = false; toast("Purrdo couldn't open Google's sign-in screen") }
                }
                is com.thangkieu.tick.data.DriveAuth.Failed -> { driveBusy = false; toast(a.message) }
            }
            Unit
        }
    }
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(com.thangkieu.tick.data.BackupPack.TYPE)) { uri ->
        if (uri != null) scope.launch { toast(if (vm.saveBackupTo(uri)) "Backup saved" else "Purrdo couldn't save the backup there. Try another place.") }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val data = vm.readBackup(uri)
            if (data == null) toast("That file isn't a Purrdo backup")
            else { colours = false; pendingFromSafety = false; pendingRestore = data }
        }
    }
    val weeklyFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch { toast(if (vm.startWeekly(uri)) "Weekly backup on. First copy saved." else "Purrdo couldn't use that folder. Try a folder on your phone.") }
    }

    val photo by rememberPhotoLook(settings?.photo, known = settings != null)
    val look = photo.look
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.watchPhotos() } }
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.watchSync() } }
    // Each list keeps its own place, also while a task is open.
    val header = remember { HeaderState() }
    header.list = rememberSaveable(filter, saver = LazyListState.Saver) { LazyListState() }
    val pendingPhoto by produceState<ImageBitmap?>(null, pendingStamp, adjustingNew) {
        value = if (adjustingNew && pendingStamp != 0L) BackdropPhoto.load(BackdropPhoto.pendingFile(context)) else null
    }

    val pendingIsVideo = remember(pendingStamp) { CoverVideo.pendingFile(context).exists() }

    val s = settings ?: return
    val all = tasks ?: return
    if (!photo.ready) return

    val tapGuard = remember { TapGuard() }
    fun toggle(t: TaskEntity): Boolean {
        // A second tap on the same task straight after the first is ignored, so it can't count twice.
        if (!tapGuard.allow(t.id, android.os.SystemClock.uptimeMillis())) return false
        val nowDone = !t.done
        val result = vm.setDone(t.id, nowDone)
        if (nowDone) scope.launch {
            // A repeating task moves to its next date; Undo puts it back where it was.
            val moved = result.await()
            snackbar.currentSnackbarData?.dismiss()
            val text = if (moved != null) {
                val next = moved.after.dueDate?.let { formatDay(LocalDate.ofEpochDay(it), LocalDate.now()) }
                "Done. Next: $next"
            } else "Done: ${t.title}"
            val r = snackbar.showSnackbar(text, actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) {
                if (moved != null) {
                    vm.edit(was = moved.after, now = moved.before)
                    vm.setSubtasksDone(moved.cleared, true)
                } else vm.setDone(t.id, false)
            }
        }
        return true
    }

    var pendingDelete by remember { mutableStateOf<TaskEntity?>(null) }
    var pendingFromDetail by remember { mutableStateOf(false) }

    fun delete(t: TaskEntity) {
        val subtasksGone = vm.delete(t)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val r = snackbar.showSnackbar("Deleted: ${t.title}", actionLabel = "Undo", duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) vm.restore(t, subtasksGone.await())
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
    val falling = s.falling != FallingEffect.Off
    val pileAnchors = remember { PileAnchors() }
    // When you last tapped for the next photo. It slides in once it's read, while the hourly or daily change fades.
    val photoTappedAt = remember { longArrayOf(Long.MIN_VALUE / 2) }
    val nextPhoto: (() -> Unit)? =
        if (s.backdrop == Backdrop.Photo && s.photos.size > 1) ({ photoTappedAt[0] = android.os.SystemClock.uptimeMillis(); vm.showNextPhoto() }) else null
    // Undo for a removed photo lasts until Your photos closes.
    val removedPhoto by vm.removedPhoto.collectAsState()
    LaunchedEffect(photos) { if (!photos) vm.forgetRemovedPhoto() }
    val piling = falling && s.pileUp
    TickTheme(s, photoSeed = look?.seed) {
      // White status bar icons over the picture at the top; the pages without it follow the theme.
      TickRootStatusIcons(
          whiteIcons = if (adjusting || (openId == null && rambleText == null)) true else null,
          onStatusIcons = onStatusIcons,
      )
      CompositionLocalProvider(LocalPileAnchors provides (if (piling) pileAnchors else null)) {
        Box(Modifier.fillMaxSize()) {
            Ground(s.backdrop, look, dark)
            HeaderPhotoLayer(
                header, s.backdrop, look, s.dim, s.blur,
                covered = adjusting || rambleText != null || all.any { it.id == openId },
                slide = { android.os.SystemClock.uptimeMillis() - photoTappedAt[0] < 3000 },
            )
            FallingLayer(s.falling)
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
                            subtasks = subtasks,
                            lists = lists,
                            filter = filter,
                            snackbar = snackbar,
                            sharedScope = this@SharedTransitionLayout,
                            visibilityScope = this@AnimatedContent,
                            onFilter = vm::setFilter,
                            onToggle = ::toggle,
                            onDelete = { requestDelete(it, fromDetail = false) },
                            onOpen = { openId = it.id },
                            onNewTask = { newTaskDay = null; newTask = true },
                            onNewTaskOn = { newTaskDay = it.toEpochDay(); newTask = true },
                            onPhotos = { if (s.photos.isEmpty()) choosePhoto() else photos = true },
                            onPhotoTap = when {
                                s.photoTap == PhotoTap.Nothing && s.backdrop == Backdrop.Photo -> null
                                s.photoTap == PhotoTap.Next && nextPhoto != null -> nextPhoto
                                s.photos.isEmpty() -> ::choosePhoto
                                else -> ({ photos = true })
                            },
                            onPhotoHold = { photos = true },
                            onNextPhoto = nextPhoto,
                            header = header,
                            onNewList = { newList = true },
                            onEditList = { editList = it.id },
                            onDeleteList = { id -> vm.deleteList(id) },
                            askBeforeDelete = s.confirmDelete,
                            showCompleted = s.showCompleted,
                            onShowCompleted = vm::setShowCompleted,
                            onColours = { colours = true },
                            mic = MicState(speech.listening, speech.level, ::holdStart, ::holdEnd),
                            sortMode = s.sortMode,
                            groupByDate = s.groupByDate,
                            onSort = { sorting = true },
                        )
                    } else {
                        DetailScreen(
                            task = task,
                            subtasks = subtasks[task.id].orEmpty(),
                            lists = lists,
                            sharedScope = this@SharedTransitionLayout,
                            visibilityScope = this@AnimatedContent,
                            onBack = { openId = null },
                            onSave = { was, now -> vm.edit(was, now) },
                            onToggle = { toggle(it) },
                            onAdvance = { vm.setDone(it.id, true) },
                            onDelete = { requestDelete(it, fromDetail = true) },
                            onAddSubtasks = { vm.addSubtasks(task.id, it) },
                            onRenameSubtask = { s, title -> vm.renameSubtask(s.id, title) },
                            onTickSubtasks = { ids, done -> vm.setSubtasksDone(ids, done) },
                            onDeleteSubtask = { vm.deleteSubtask(it.id) },
                        )
                    }
                }
            }

            // Piles sit on top of the title and the buttons, on the list screen only.
            if (piling && openId == null && !speech.listening && !finishing && rambleText == null && !adjusting) {
                PileLayer(s.falling, pileAnchors, dark)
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
                    photo = if (isNew) pendingPhoto else look?.image,
                    initial = if (isNew) PhotoRef(pendingStamp.toString()) else look?.ref ?: PhotoRef(Photos.FIRST_ID),
                    initialDim = s.dim,
                    initialBlur = s.blur,
                    video = if (isNew) pendingIsVideo else look?.video != null,
                    onChooseAnother = ::choosePhoto,
                    onCancel = {
                        adjusting = false
                        if (isNew) { BackdropPhoto.dropPending(context); adjustingNew = false }
                    },
                    onUse = { ref, dim, blur ->
                        if (!isNew) vm.placePhoto(ref)
                        else if (BackdropPhoto.commitPending(context, ref.id)) vm.addPhotos(listOf(ref))
                        else note("Purrdo couldn't save that ${if (pendingIsVideo) "video" else "photo"}. Try again.")
                        vm.setDim(dim)
                        vm.setBlur(blur)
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
                initialDate = newTaskDay?.let { LocalDate.ofEpochDay(it) } ?: if (f == Filter.Today) LocalDate.now() else null,
                initialListId = (f as? Filter.InList)?.id,
                onDismiss = { newTask = false },
                onAdd = { vm.add(it) },
            )
        }
        if (newList) {
            ListSheet(
                list = null,
                onDismiss = { newList = false },
                onSave = { name, color, icon -> vm.addList(name, color, icon) { id -> vm.setFilter(Filter.InList(id)) } },
            )
        }
        editList?.let { id -> lists.firstOrNull { it.id == id } }?.let { l ->
            ListSheet(
                list = l,
                onDismiss = { editList = null },
                onSave = { name, color, icon -> vm.updateList(l.copy(name = name, color = color, icon = icon)) },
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
                photo = look?.image,
                onMatchPhoto = vm::setMatchPhoto,
                onPhotos = { colours = false; photos = true },
                onBackdrop = vm::setBackdrop,
                onDim = vm::setDim,
                onFalling = vm::setFalling,
                onPileUp = vm::setPileUp,
                onPickPhoto = ::choosePhoto,
                onSaveBackup = { saveBackup.launch(com.thangkieu.tick.data.BackupFormat.fileName(System.currentTimeMillis())) },
                onRestore = { openBackup.launch(arrayOf(com.thangkieu.tick.data.BackupPack.TYPE, "application/json", "application/octet-stream", "text/plain", "*/*")) },
                onWeekly = { on -> if (on) weeklyFolder.launch(null) else scope.launch { vm.stopWeekly() } },
                driveBusy = driveBusy,
                onDriveConnect = { startDrive(DriveStep.Connect) },
                onDriveDisconnect = {
                    if (!driveBusy) {
                        driveBusy = true
                        scope.launch { vm.driveDisconnect(); driveBusy = false; toast("Google Drive disconnected on this phone. Your backups stay in Drive.") }
                    }
                },
                onDriveWeekly = vm::setDriveWeekly,
                onDriveSync = { on -> if (on) startDrive(DriveStep.SyncOn) else vm.driveSyncOff() },
                onDriveSyncNow = { startDrive(DriveStep.SyncNow) },
                onDriveBackupNow = { startDrive(DriveStep.BackupNow) },
                onDriveRestore = { startDrive(DriveStep.Restore) },
                hasSafetyCopy = hasSafetyCopy,
                onUndoRestore = {
                    scope.launch {
                        val data = vm.readSafetyCopy()
                        if (data == null) { hasSafetyCopy = false; toast("The copy from before the restore is gone") }
                        else { colours = false; pendingFromSafety = true; pendingRestore = data }
                    }
                },
            )
        }
        if (photos) {
            PhotoSheet(
                settings = s,
                onDismiss = { photos = false },
                onAdd = ::choosePhoto,
                onShow = { vm.showPhoto(it) },
                onPlace = { photos = false; adjustingNew = false; adjusting = true },
                onReorder = { vm.setPhotoOrder(it) },
                onRemove = { vm.removePhoto(it) },
                removed = removedPhoto,
                onUndoRemove = { vm.undoRemovePhoto() },
                onTap = { vm.setPhotoTap(it) },
                onChange = { vm.setPhotoChange(it) },
                onMatchPhoto = { vm.setMatchPhoto(it) },
                onDim = { vm.setDim(it) },
                onBlur = { vm.setBlur(it) },
            )
        }
        preparing?.let { progress ->
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Getting your video ready") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("Purrdo is making a small copy without sound, so it plays without using much battery.")
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { picked = arrayListOf() }) { Text("Cancel") } },
            )
        }
        if (sorting) {
            SortSheet(
                mode = s.sortMode,
                groupByDate = s.groupByDate,
                onMode = vm::setSortMode,
                onGroup = vm::setGroupByDate,
                onDismiss = { sorting = false },
            )
        }
        driveFiles?.let { files ->
            DrivePickSheet(
                files = files,
                loadingId = driveLoading,
                onPick = { f ->
                    val token = driveToken
                    if (token != null && driveLoading == null) {
                        driveLoading = f.id
                        scope.launch {
                            val data = vm.driveRead(token, f.id)
                            driveLoading = null
                            if (data == null) toast("Purrdo couldn't open that backup. Try another one.")
                            else { driveFiles = null; driveToken = null; pendingFromSafety = false; pendingRestore = data }
                        }
                    }
                },
                onDismiss = { driveFiles = null; driveToken = null },
            )
        }
        pendingRestore?.let { data ->
            val when_ = java.time.Instant.ofEpochMilli(data.savedAt).atZone(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM yyyy, h:mm a"))
            fun n(c: Int, w: String) = if (c == 1) "1 $w" else "$c ${w}s"
            val covers = data.covers
            val holds = listOfNotNull(
                n(data.tasks.size, "task"), n(data.lists.size, "list"),
                covers?.let { c -> (c.list.size - c.videos.size).takeIf { it > 0 }?.let { n(it, "photo") } },
                covers?.videos?.size?.takeIf { it > 0 }?.let { n(it, "video") },
            )
            fun cancel() { pendingRestore = null; vm.dropPickedBackup() }
            AlertDialog(
                onDismissRequest = ::cancel,
                title = { Text(if (pendingFromSafety) "Go back to before the restore?" else "Restore this backup?") },
                text = {
                    Text(
                        "From $when_. It has ${holds.dropLast(1).joinToString(", ")} and ${holds.last()}. " +
                            "It replaces the ${n(tasks?.size ?: 0, "task")} and ${n(lists.size, "list")} on your phone now" +
                            (if (covers != null) ", and your photos and videos." else ". Your photos stay as they are.") +
                            (covers?.stills?.takeIf { it > 0 }?.let { " This copy was saved without videos, so ${if (it == 1) "1 comes" else "$it come"} back as a still picture." } ?: "") +
                            (if (s.syncOn) " Your other synced phones change too." else "") +
                            if (pendingFromSafety) "" else " Purrdo keeps what you have now, so you can go back.",
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val fromSafety = pendingFromSafety
                            pendingRestore = null
                            scope.launch {
                                val ok = vm.restore(data, fromSafety)
                                hasSafetyCopy = com.thangkieu.tick.data.BackupFiles.safetyFile(context).exists()
                                note(if (ok) (if (fromSafety) "Your earlier tasks are back" else "Backup restored") else "Purrdo couldn't restore that backup. Nothing changed.")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) { Text("Replace") }
                },
                dismissButton = { TextButton(onClick = ::cancel) { Text("Cancel") } },
            )
        }
        pendingDelete?.let { t ->
            var dontAsk by remember(t.id) { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text("Delete this task?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val also = listOfNotNull(
                            subtasks[t.id]?.size?.let { if (it == 1) "its subtask" else "its $it subtasks" },
                            if (t.remind) "its reminder" else null,
                        )
                        Text("\u201C${t.title}\u201D " + (if (also.isEmpty()) "" else "and ${also.joinToString(" and ")} ") + "will be removed.")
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

/** What to do with Drive once Google has given Purrdo a token. */
private enum class DriveStep { Connect, SyncOn, SyncNow, BackupNow, Restore }

private fun toastNow(context: android.content.Context, text: String) =
    android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
