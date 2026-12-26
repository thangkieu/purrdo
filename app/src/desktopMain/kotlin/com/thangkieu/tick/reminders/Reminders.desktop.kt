package com.thangkieu.tick.reminders

import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.platform.AppContext

/** Nothing rings on a computer yet. A reminder set here still syncs, so your phone rings. */
actual object Reminders {
    actual fun schedule(context: AppContext, task: TaskEntity) {}

    actual fun cancel(context: AppContext, id: Long) {}

    actual fun dismiss(context: AppContext, id: Long) {}
}
