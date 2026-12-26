package com.thangkieu.tick.reminders

import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.data.TickRepository
import com.thangkieu.tick.platform.AppContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Rings while Purrdo runs, with its window open or closed. */
actual object Reminders {
    /** When each reminder rings, by task id. */
    private val times = ConcurrentHashMap<Long, Long>()

    /** After a day, a reminder that was missed isn't worth ringing. */
    private const val LATE_AT_MOST = 24 * 60 * 60_000L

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

    /** Puts back what was waiting when Purrdo quit: snoozed reminders, and what came due since if it's here to ring them. */
    internal fun bringBack(saved: Map<Long, Long>, forReminder: Boolean, now: Long) {
        saved.forEach { (id, at) ->
            if (at > now || (forReminder && at > now - LATE_AT_MOST)) times.putIfAbsent(id, at)
        }
    }

    /** Takes out the reminders whose time has come, the earliest first. */
    internal fun takeDue(now: Long): List<Long> =
        times.entries.filter { it.value <= now }.sortedBy { it.value }.filter { times.remove(it.key, it.value) }.map { it.key }

    /** What is still to ring, by task id. */
    internal fun waiting(): Map<Long, Long> = times.toMap()

    /**
     * Rings every reminder at its time, until cancelled. It looks at the clock every second instead of sleeping
     * until the next one, so what came due while the Mac slept rings as soon as it wakes.
     *
     * [forReminder] is true when the Mac opened Purrdo because a reminder came due after you quit.
     */
    suspend fun run(context: AppContext, forReminder: Boolean, show: (TaskEntity) -> Unit) {
        val repo = TickRepository.get(context)
        val saved = withContext(Dispatchers.IO) { WakeUps.read(context) }
        repo.allTasks().forEach { schedule(context, it) }
        bringBack(saved, forReminder, System.currentTimeMillis())
        while (true) {
            val on = repo.settingsStore.current().ringAfterQuit
            withContext(Dispatchers.IO) { WakeUps.keep(context, waiting(), on) }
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
