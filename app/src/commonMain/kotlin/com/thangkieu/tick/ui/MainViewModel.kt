package com.thangkieu.tick.ui

import com.thangkieu.tick.platform.AppContext
import com.thangkieu.tick.platform.cacheFolder
import com.thangkieu.tick.platform.Device
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thangkieu.tick.ai.AiStatus
import com.thangkieu.tick.ai.RambleAi
import com.thangkieu.tick.ai.RambleParser
import com.thangkieu.tick.ai.Suggestion
import com.thangkieu.tick.data.AppColor
import com.thangkieu.tick.data.AppSettings
import com.thangkieu.tick.data.Backdrop
import com.thangkieu.tick.data.FallingEffect
import com.thangkieu.tick.data.PhotoChange
import com.thangkieu.tick.data.PhotoRef
import com.thangkieu.tick.data.PhotoTap
import com.thangkieu.tick.data.ThemeMode
import com.thangkieu.tick.data.SortMode
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.SubtaskEntity
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.data.TickRepository
import com.thangkieu.tick.data.Advanced
import com.thangkieu.tick.data.BackupData
import com.thangkieu.tick.data.BackupFiles
import com.thangkieu.tick.data.BackupFormat
import com.thangkieu.tick.data.BackupPack
import com.thangkieu.tick.data.DriveAccess
import com.thangkieu.tick.data.RemovedPhoto
import com.thangkieu.tick.data.DriveAuth
import com.thangkieu.tick.data.DriveBackup
import com.thangkieu.tick.data.DriveFile
import com.thangkieu.tick.data.DriveSync
import com.thangkieu.tick.data.SafetyCopies
import com.thangkieu.tick.platform.deviceLabel
import com.thangkieu.tick.platform.filesFolder
import com.thangkieu.tick.data.BackgroundSync
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

sealed interface Filter {
    data object Today : Filter
    data object Upcoming : Filter
    data object All : Filter
    data class InList(val id: Long) : Filter
}

class MainViewModel(private val app: AppContext) : ViewModel() {
    private val repo = TickRepository.get(app)

    val tasks: StateFlow<List<TaskEntity>?> = repo.tasks.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val lists: StateFlow<List<ListEntity>> = repo.lists.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    /** Every task's subtasks, in order, by the task's id. */
    val subtasks: StateFlow<Map<Long, List<SubtaskEntity>>> =
        repo.subtasks.map { all -> all.groupBy { it.taskId } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val settings: StateFlow<AppSettings?> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _filter = MutableStateFlow<Filter>(Filter.Today)
    val filter: StateFlow<Filter> = _filter.asStateFlow()

    private val _aiStatus = MutableStateFlow(AiStatus.Checking)
    val aiStatus: StateFlow<AiStatus> = _aiStatus.asStateFlow()

    private val _aiDownloadBytes = MutableStateFlow(0L)
    val aiDownloadBytes: StateFlow<Long> = _aiDownloadBytes.asStateFlow()

    fun setFilter(f: Filter) { _filter.value = f }

    fun add(task: TaskEntity) = viewModelScope.launch { repo.add(task) }

    fun addAll(items: List<TaskEntity>) = viewModelScope.launch { repo.addAll(items) }

    fun edit(was: TaskEntity, now: TaskEntity) = viewModelScope.launch { repo.edit(was, now) }

    /** Ticks a task. The answer says where a repeating task moved, for the Undo note. */
    fun setDone(id: Long, done: Boolean): Deferred<Advanced?> = viewModelScope.async { repo.setDone(id, done) }

    /** Deletes a task. The answer is the subtasks that went with it, for Undo. */
    fun delete(task: TaskEntity): Deferred<List<SubtaskEntity>> = viewModelScope.async { repo.delete(task.id) }

    fun restore(task: TaskEntity, subtasks: List<SubtaskEntity>) = viewModelScope.launch { repo.restore(task, subtasks) }

    fun addSubtasks(taskId: Long, titles: List<String>) = viewModelScope.launch { repo.addSubtasks(taskId, titles) }

    fun renameSubtask(id: Long, title: String) = viewModelScope.launch { repo.renameSubtask(id, title) }

    fun setSubtasksDone(ids: List<Long>, done: Boolean) = viewModelScope.launch { repo.setSubtasksDone(ids, done) }

    fun deleteSubtask(id: Long) = viewModelScope.launch { repo.deleteSubtask(id) }

    fun addList(name: String, color: Int, icon: String?, then: (Long) -> Unit = {}) = viewModelScope.launch {
        val id = repo.addList(name.trim(), color, icon)
        then(id)
    }

    fun updateList(list: ListEntity) = viewModelScope.launch { repo.updateList(list) }

    fun deleteList(id: Long) = viewModelScope.launch {
        if (_filter.value == Filter.InList(id)) _filter.value = Filter.All
        repo.deleteList(id)
    }

    fun setColor(c: AppColor) = viewModelScope.launch { repo.setColor(c) }

    fun setMatchWallpaper(on: Boolean) = viewModelScope.launch { repo.setMatchWallpaper(on) }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { repo.setThemeMode(mode) }

    fun setConfirmDelete(on: Boolean) = viewModelScope.launch { repo.setConfirmDelete(on) }

    fun setRingAfterQuit(on: Boolean) = viewModelScope.launch { repo.setRingAfterQuit(on) }

    fun setBackdrop(b: Backdrop) = viewModelScope.launch { repo.settingsStore.setBackdrop(b) }

    fun setDim(dim: Float) = viewModelScope.launch { repo.settingsStore.setDim(dim) }

    fun setFalling(effect: FallingEffect) = viewModelScope.launch { repo.settingsStore.setFalling(effect) }
    fun setPileUp(on: Boolean) = viewModelScope.launch { repo.settingsStore.setPileUp(on) }

    fun setShowCompleted(on: Boolean) = viewModelScope.launch { repo.settingsStore.setShowCompleted(on) }

    fun setSortMode(mode: SortMode) = viewModelScope.launch { repo.settingsStore.setSortMode(mode) }

    fun setGroupByDate(on: Boolean) = viewModelScope.launch { repo.settingsStore.setGroupByDate(on) }

    fun setBlur(level: Float) = viewModelScope.launch { repo.settingsStore.setBlur(level) }

    fun setMatchPhoto(on: Boolean) = viewModelScope.launch { repo.settingsStore.setMatchPhoto(on) }

    fun setPhotoChange(mode: PhotoChange) = viewModelScope.launch { repo.settingsStore.setPhotoChange(mode, System.currentTimeMillis()) }

    fun setPhotoTap(tap: PhotoTap) = viewModelScope.launch { repo.settingsStore.setPhotoTap(tap) }

    fun showNextPhoto() = viewModelScope.launch { repo.settingsStore.showNextPhoto(System.currentTimeMillis()) }

    fun addPhotos(added: List<PhotoRef>) = viewModelScope.launch {
        // Its place may be taken now.
        forgetRemovedPhoto()
        repo.settingsStore.addPhotos(added, System.currentTimeMillis())
    }

    fun placePhoto(ref: PhotoRef) = viewModelScope.launch { repo.settingsStore.placePhoto(ref) }

    fun showPhoto(id: String) = viewModelScope.launch { repo.settingsStore.showPhoto(id, System.currentTimeMillis()) }

    fun setPhotoOrder(ids: List<String>) = viewModelScope.launch { repo.settingsStore.setPhotoOrder(ids) }

    private val _removedPhoto = MutableStateFlow<RemovedPhoto?>(null)
    /** The photo you just removed, for as long as Undo can bring it back. */
    val removedPhoto: StateFlow<RemovedPhoto?> = _removedPhoto.asStateFlow()

    fun removePhoto(id: String) = viewModelScope.launch {
        val removed = repo.settingsStore.removePhoto(id) ?: return@launch
        forgetRemovedPhoto()
        _removedPhoto.value = removed
    }

    fun undoRemovePhoto() = viewModelScope.launch {
        val removed = _removedPhoto.value ?: return@launch
        _removedPhoto.value = null
        repo.settingsStore.putBackPhoto(removed, System.currentTimeMillis())
    }

    /** The time for Undo is over: deletes the removed photo's files. */
    fun forgetRemovedPhoto() {
        val id = _removedPhoto.value?.ref?.id ?: return
        _removedPhoto.value = null
        viewModelScope.launch(Dispatchers.IO) {
            // Going back to before a restore may still need it.
            if (id !in safetyPhotos()) BackdropPhoto.delete(app, id)
        }
    }

    private val coverFiles = BackupPack.CoverFiles({ BackdropPhoto.file(app, it) }, { CoverVideo.file(app, it) })

    private val safety = SafetyCopies(app.filesFolder)

    private fun safetyPhotos(): Set<String> = safety.all().flatMap { f ->
        runCatching { BackupFormat.fromJson(f.readText())?.covers?.list?.map { it.id } }.getOrNull().orEmpty()
    }.toSet()

    /**
     * Puts the list of photos and their files in step. A phone set up from Android's own backup knows about photos it
     * doesn't have, and a file can be left over when Purrdo was closed before Undo ran out.
     */
    private suspend fun tidyPhotos() {
        val files = BackdropPhoto.all(app) + CoverVideo.all(app)
        val (here, missing) = repo.settingsStore.current().photos.map { it.id }.partition { coverFiles.photo(it).exists() }
        missing.forEach { repo.settingsStore.removePhoto(it) }
        val keep = here + safetyPhotos()
        // New files are left alone: a photo being added has its file before it is on the list.
        val old = System.currentTimeMillis() - 60 * 60 * 1000
        files.filter { (id, f) -> id !in keep && f.lastModified() < old }.forEach { (_, f) -> f.delete() }
    }

    init {
        viewModelScope.launch(Dispatchers.IO) { runCatching { tidyPhotos() } }
    }

    private var leftAt: Long? = null

    /** Runs while Purrdo is on screen: moves on to your next photo when it's time. */
    suspend fun watchPhotos() {
        // A short trip away, such as to the photo picker or turning the phone, doesn't count as opening Purrdo again.
        val opened = leftAt.let { it == null || System.currentTimeMillis() - it > 30_000 }
        try {
            repo.settingsStore.changePhotoIfDue(System.currentTimeMillis(), opened)
            while (true) {
                delay(60_000)
                repo.settingsStore.changePhotoIfDue(System.currentTimeMillis(), opened = false)
            }
        } finally {
            leftAt = System.currentTimeMillis()
        }
    }

    // Backups. The file never leaves the phone except where you send it with Android's Save screen.

    /** Writes a backup into the file you made with Android's Save screen. */
    suspend fun saveBackupTo(place: String): Boolean = withContext(Dispatchers.IO) {
        val data = repo.backupData(coverFiles)
        val ok = BackupFiles.write(app, place) { BackupPack.write(it, data, coverFiles, videos = true) }
        if (ok) repo.settingsStore.setLastBackup(data.savedAt)
        ok
    }

    /** Reads a backup file you picked, without changing anything yet. */
    suspend fun readBackup(place: String): BackupData? = withContext(Dispatchers.IO) {
        BackupFiles.fetch(app, place)?.let { BackupPack.read(it, coverFiles) }.also { if (it == null) dropPickedBackup() }
    }

    /** Lets go of the copy of a backup you were looking at. */
    fun dropPickedBackup() { BackupFiles.pickedFile(app).delete() }

    /** The copy saved just before the last restore, if there is one. */
    suspend fun readSafetyCopy(): BackupData? = withContext(Dispatchers.IO) {
        safety.newest()?.let { BackupFormat.fromJson(it.readText()) }
    }

    fun hasSafetyCopy() = safety.newest() != null

    /** Saves your current tasks as a safety copy, then replaces them with the backup's. */
    suspend fun restore(data: BackupData, fromSafetyCopy: Boolean): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            // The photos come first: if they don't fit on the phone, nothing has changed yet.
            val ready = data.copy(covers = BackupPack.unpack(data, coverFiles, System.currentTimeMillis()))
            if (fromSafetyCopy) {
                val used = safety.newest()
                repo.replaceWith(ready)
                used?.delete()
            } else {
                // Only the list of photos: their files stay where they are for as long as this copy names them.
                safety.add(BackupFormat.toJson(repo.backupData(coverFiles)))
                repo.replaceWith(ready)
            }
            true
        }.getOrDefault(false).also { dropPickedBackup() }
    }

    /** Turns the weekly backup on with a folder you picked, and saves the first one now. */
    suspend fun startWeekly(folder: String): Boolean = withContext(Dispatchers.IO) {
        BackupFiles.keepFolder(app, folder)
        repo.settingsStore.setWeeklyFolder(folder)
        backupToFolder(folder)
    }

    suspend fun stopWeekly() = withContext(Dispatchers.IO) {
        val old = repo.settingsStore.current().weeklyFolder
        repo.settingsStore.setWeeklyFolder(null)
        if (old != null) BackupFiles.releaseFolder(app, old)
    }

    private suspend fun backupToFolder(folder: String): Boolean {
        val data = repo.backupData(coverFiles)
        val ok = BackupFiles.writeToFolder(app, folder, BackupFormat.fileName(data.savedAt)) { BackupPack.write(it, data, coverFiles, videos = false) }
        if (ok) repo.settingsStore.setLastBackup(data.savedAt)
        return ok
    }

    /** Runs when the app opens: saves the weekly backup if the last one is a week old. */
    fun weeklyBackupIfDue() = viewModelScope.launch(Dispatchers.IO) {
        val s = repo.settingsStore.current()
        val folder = s.weeklyFolder ?: return@launch
        if (System.currentTimeMillis() - s.lastBackupAt < WEEK_MS) return@launch
        backupToFolder(folder)
    }

    // Google Drive. Each step takes a token from Google first; the screen shows Google's permission page when needed.

    suspend fun driveAuth(pick: Boolean): DriveAuth = DriveAccess.authorize(app, pick)

    /** Finishes connecting: remembers the account, saves the first copy, then turns sync on. Null when all went well. */
    suspend fun driveConnect(token: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            DriveBackup.folder(token)
            repo.settingsStore.setDriveConnected(DriveBackup.email(token))
        }.exceptionOrNull()?.let { return@withContext DriveBackup.problem(it) }
        driveSyncOn(token)
    }

    /** Turns sync on. It saves a backup first, so there's a way back if two phones' tasks shouldn't have been joined. */
    suspend fun driveSyncOn(token: String): String? = withContext(Dispatchers.IO) {
        if (!repo.isEmpty()) driveBackupNow(token, videos = false)?.let { return@withContext it }
        DriveSync.turnOn(app)
        BackgroundSync.keepGoing(app)
        driveSyncNow(token)
    }

    fun driveSyncOff() = viewModelScope.launch {
        BackgroundSync.stop(app)
        repo.settingsStore.setDriveSync(false)
    }

    /** Syncs now. Null when it went through, otherwise what to tell you. */
    suspend fun driveSyncNow(token: String? = null): String? {
        val problem = DriveSync.run(app, token)
        // Another phone may have deleted the list you're looking at.
        val open = _filter.value
        if (open is Filter.InList && repo.allLists().none { it.id == open.id }) _filter.value = Filter.All
        return problem
    }

    /** Runs while Purrdo is on screen: syncs when it opens, then every minute. */
    suspend fun watchSync() {
        if (repo.settingsStore.current().syncOn) BackgroundSync.keepGoing(app)
        while (true) {
            driveSyncNow()
            delay(60_000)
        }
    }

    /** Saves a backup to Drive now. Null when it went through, otherwise what to tell you. */
    suspend fun driveBackupNow(token: String, videos: Boolean): String? = withContext(Dispatchers.IO) {
        val file = java.io.File.createTempFile("backup", ".zip", app.cacheFolder)
        try {
            val data = repo.backupData(coverFiles)
            runCatching { BackupPack.write(file.outputStream(), data, coverFiles, videos) }
                .onFailure { return@withContext "Purrdo couldn't make the backup. Check that your ${Device.name} has some free space." }
            runCatching {
                val count = DriveBackup.upload(token, data, file, DriveSync.device(app), app.deviceLabel())
                repo.settingsStore.setDriveSaved(data.savedAt, count)
            }.exceptionOrNull()?.let { DriveBackup.problem(it) }
        } finally {
            file.delete()
        }
    }

    /** The backups in your Drive folder, newest first, or the problem. */
    suspend fun driveList(token: String): Result<List<DriveFile>> = withContext(Dispatchers.IO) {
        runCatching { DriveBackup.list(token, DriveSync.device(app)) }.recoverCatching { throw Exception(DriveBackup.problem(it)) }
    }

    suspend fun driveRead(token: String, id: String): BackupData? = withContext(Dispatchers.IO) {
        val file = BackupFiles.pickedFile(app)
        runCatching {
            DriveBackup.download(token, id, file)
            BackupPack.read(file, coverFiles)
        }.getOrNull().also { if (it == null) dropPickedBackup() }
    }

    fun setDriveWeekly(on: Boolean) = viewModelScope.launch { repo.settingsStore.setDriveWeekly(on) }

    /**
     * Lets go of Drive on this phone. What's in Drive stays there. Google's permission stays too, because taking it
     * back would also stop your other phones.
     */
    suspend fun driveDisconnect() = withContext(Dispatchers.IO) {
        BackgroundSync.stop(app)
        DriveAccess.disconnect(app)
        repo.settingsStore.clearDrive()
    }

    /**
     * Runs when the app opens: saves the weekly Drive backup if a week has passed. It never shows Google's screen; if
     * Google wants to ask again, that counts as a miss. True when this is the second miss in a row, so the screen can say so.
     */
    suspend fun driveWeeklyIfDue(): Boolean = withContext(Dispatchers.IO) {
        val s = repo.settingsStore.current()
        if (!s.driveConnected || !s.driveWeekly) return@withContext false
        if (System.currentTimeMillis() - s.driveLastAt < WEEK_MS || repo.isEmpty()) return@withContext false
        val ok = when (val a = DriveAccess.authorize(app)) {
            is DriveAuth.Token -> driveBackupNow(a.token, videos = false) == null
            else -> false
        }
        if (ok) false else repo.settingsStore.addDriveFail() == 2
    }

    fun checkAi() = viewModelScope.launch {
        if (_aiStatus.value == AiStatus.Checking || _aiStatus.value == AiStatus.Downloading) {
            _aiStatus.value = RambleAi.status()
        }
    }

    fun downloadAi() = viewModelScope.launch {
        _aiStatus.value = AiStatus.Downloading
        val ok = RambleAi.download { _aiDownloadBytes.value = it }
        _aiStatus.value = if (ok) AiStatus.Ready else RambleAi.status()
    }

    /** Uses Gemini Nano when the phone has it, otherwise the simple rules. Both stay on the phone. */
    suspend fun findTasks(text: String): Pair<List<Suggestion>, Boolean> {
        val today = LocalDate.now()
        val names = lists.value.map { it.name }
        if (_aiStatus.value == AiStatus.Checking) _aiStatus.value = RambleAi.status()
        val rules = RambleParser.parse(text, today, names)
        if (_aiStatus.value == AiStatus.Ready) {
            val ai = RambleAi.extract(text, today, names)
            // If the simple rules find more tasks that each have their own day or time, the model has
            // run two things together, so go with the rules.
            val timed = rules.count { it.dueDate != null || it.dueMinute != null }
            if (ai != null && !(rules.size > ai.size && timed > ai.size)) {
                // The model doesn't read repeats, so take them from the rules when the tasks line up.
                // Same for priority words.
                val merged = if (ai.size == rules.size) ai.mapIndexed { i, a0 ->
                    val a = if (rules[i].priority > 0) a0.copy(priority = rules[i].priority, title = rules[i].title.takeIf { a0.title.contains(Regex("(?i)priority|urgent|important|asap")) } ?: a0.title) else a0
                    val r = rules[i].repeat ?: return@mapIndexed a
                    a.copy(repeat = r, dueDate = r.firstOnOrAfter(a.dueDate ?: rules[i].dueDate ?: today))
                } else ai
                return merged to true
            }
        }
        return rules to false
    }
}
