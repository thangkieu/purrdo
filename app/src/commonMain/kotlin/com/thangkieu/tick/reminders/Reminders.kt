package com.thangkieu.tick.reminders

import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.platform.AppContext

/** Sets and takes away the reminders of tasks. */
expect object Reminders {
    fun schedule(context: AppContext, task: TaskEntity)

    fun cancel(context: AppContext, id: Long)

    /** Takes a reminder that has already shown off the screen. */
    fun dismiss(context: AppContext, id: Long)
}
