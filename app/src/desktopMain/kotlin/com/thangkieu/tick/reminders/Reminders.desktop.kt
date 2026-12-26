package com.thangkieu.tick.reminders

import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.data.TickRepository
import com.thangkieu.tick.platform.AppContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap

/** Rings while Purrdo runs, with its window open or closed. */
actual object Reminders {
    /** When each reminder rings, by task id. */
    private val times = ConcurrentHashMap<Long, Long>()

    private val rang = MutableStateFlow<List<TaskEntity>>(emptyList())

    /** Reminders that rang and are waiting for an answer, the newest last. */
    val ringing: StateFlow<List<TaskEntity>> = rang

    actual fun schedule(context: AppContext, task: TaskEntity) = schedule(task, System.currentTimeMillis())

    internal fun schedule(task: TaskEntity, now: Long) {
        val at = reminderAt(task)
        if (at != null && at > now) times[task.id] = at else times.remove(task.id)
    }

    actual fun cancel(context: AppContext, id: Long) {
        times.remove(id)
    }

    actual fun dismiss(context: AppContext, id: Long) = dismiss(id)

    fun dismiss(id: Long) = rang.update { waiting -> waiting.filter { it.id != id } }

    fun snooze(id: Long, now: Long = System.currentTimeMillis()) {
        dismiss(id)
        times[id] = now + SNOOZE_MINUTES * 60_000
    }

    /** Takes out the reminders whose time has come, the earliest first. */
    internal fun takeDue(now: Long): List<Long> =
        times.entries.filter { it.value <= now }.sortedBy { it.value }.filter { times.remove(it.key, it.value) }.map { it.key }

    /**
     * Rings every reminder at its time, until cancelled. It looks at the clock every second instead of sleeping
     * until the next one, so what came due while the Mac slept rings as soon as it wakes.
     */
    suspend fun run(context: AppContext, show: (TaskEntity) -> Unit) {
        val repo = TickRepository.get(context)
        repo.allTasks().forEach { schedule(context, it) }
        while (true) {
            takeDue(System.currentTimeMillis()).forEach { id ->
                val task = repo.task(id)
                if (task != null && !task.done) {
                    rang.update { waiting -> waiting.filter { it.id != id } + task }
                    show(task)
                }
            }
            delay(1_000)
        }
    }
}
