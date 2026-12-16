package com.thangkieu.tick.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.thangkieu.tick.ai.AiStatus
import com.thangkieu.tick.ai.RambleAi
import com.thangkieu.tick.ai.RambleParser
import com.thangkieu.tick.ai.Suggestion
import com.thangkieu.tick.data.AppColor
import com.thangkieu.tick.data.AppSettings
import com.thangkieu.tick.data.Backdrop
import com.thangkieu.tick.data.FallingEffect
import com.thangkieu.tick.data.ThemeMode
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.data.TickRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

sealed interface Filter {
    data object Today : Filter
    data object Upcoming : Filter
    data object All : Filter
    data class InList(val id: Long) : Filter
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = TickRepository.get(app)

    val tasks: StateFlow<List<TaskEntity>?> = repo.tasks.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val lists: StateFlow<List<ListEntity>> = repo.lists.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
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

    fun update(task: TaskEntity) = viewModelScope.launch { repo.update(task) }

    fun setDone(id: Long, done: Boolean) = viewModelScope.launch { repo.setDone(id, done) }

    fun delete(task: TaskEntity) = viewModelScope.launch { repo.delete(task.id) }

    fun restore(task: TaskEntity) = viewModelScope.launch { repo.restore(task) }

    fun addList(name: String, color: Int, then: (Long) -> Unit = {}) = viewModelScope.launch {
        val id = repo.addList(name.trim(), color)
        then(id)
    }

    fun deleteList(id: Long) = viewModelScope.launch {
        if (_filter.value == Filter.InList(id)) _filter.value = Filter.All
        repo.deleteList(id)
    }

    fun setColor(c: AppColor) = viewModelScope.launch { repo.setColor(c) }

    fun setMatchWallpaper(on: Boolean) = viewModelScope.launch { repo.setMatchWallpaper(on) }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { repo.setThemeMode(mode) }

    fun setConfirmDelete(on: Boolean) = viewModelScope.launch { repo.setConfirmDelete(on) }

    fun setBackdrop(b: Backdrop) = viewModelScope.launch { repo.settingsStore.setBackdrop(b) }

    fun setDim(dim: Float) = viewModelScope.launch { repo.settingsStore.setDim(dim) }

    fun setFalling(effect: FallingEffect) = viewModelScope.launch { repo.settingsStore.setFalling(effect) }

    fun setShowCompleted(on: Boolean) = viewModelScope.launch { repo.settingsStore.setShowCompleted(on) }

    fun setBlur(level: Float) = viewModelScope.launch { repo.settingsStore.setBlur(level) }

    fun setPhoto(scale: Float, x: Float, y: Float, dim: Float, blur: Float, stamp: Long?) =
        viewModelScope.launch { repo.settingsStore.setPhoto(scale, x, y, dim, blur, stamp) }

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
            if (ai != null && !(rules.size > ai.size && timed > ai.size)) return ai to true
        }
        return rules to false
    }
}
