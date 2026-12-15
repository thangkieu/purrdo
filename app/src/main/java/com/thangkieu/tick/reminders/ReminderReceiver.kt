package com.thangkieu.tick.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.thangkieu.tick.data.TickDatabase
import com.thangkieu.tick.data.TickRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(Reminders.EXTRA_TASK_ID, -1L)
        if (id < 0) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    Reminders.ACTION_FIRE -> {
                        val task = TickDatabase.get(context).dao().task(id)
                        if (task != null && !task.done) Reminders.show(context, task)
                    }
                    Reminders.ACTION_DONE -> TickRepository.get(context).setDone(id, true)
                    Reminders.ACTION_SNOOZE -> {
                        Reminders.dismiss(context, id)
                        Reminders.snooze(context, id)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}

/** Alarms are wiped when the phone restarts or the clock changes, so set them again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                Reminders.rescheduleAll(context)
                com.thangkieu.tick.widgets.WidgetUpdater.refresh(context)
            } finally {
                pending.finish()
            }
        }
    }
}
