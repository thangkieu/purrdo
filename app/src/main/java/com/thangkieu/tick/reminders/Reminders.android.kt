package com.thangkieu.tick.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.thangkieu.tick.MainActivity
import com.thangkieu.tick.R
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.data.tickDatabase

actual object Reminders {
    const val CHANNEL_ID = "reminders"
    const val ACTION_FIRE = "com.thangkieu.tick.REMINDER_FIRE"
    const val ACTION_DONE = "com.thangkieu.tick.REMINDER_DONE"
    const val ACTION_SNOOZE = "com.thangkieu.tick.REMINDER_SNOOZE"
    const val EXTRA_TASK_ID = "task_id"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "Task reminders", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Reminders for tasks at the time you set"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun alarmIntent(context: Context, id: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            id.toInt(),
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_TASK_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    actual fun schedule(context: Context, task: TaskEntity) {
        cancel(context, task.id)
        val at = reminderAt(task) ?: return
        if (at <= System.currentTimeMillis()) return
        setAlarm(context, task.id, at)
    }

    fun snooze(context: Context, id: Long) {
        setAlarm(context, id, System.currentTimeMillis() + SNOOZE_MINUTES * 60_000)
    }

    private fun setAlarm(context: Context, id: Long, at: Long) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(context, id)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            // Without the exact alarm permission Android may run it a few minutes late.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    actual fun cancel(context: Context, id: Long) {
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context, id))
    }

    actual fun dismiss(context: Context, id: Long) {
        NotificationManagerCompat.from(context).cancel(id.toInt())
    }

    suspend fun rescheduleAll(context: Context) {
        tickDatabase(context).dao().allTasks().forEach { schedule(context, it) }
    }

    fun show(context: Context, task: TaskEntity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val id = task.id
        val open = PendingIntent.getActivity(
            context,
            id.toInt(),
            Intent(context, MainActivity::class.java)
                .setAction(MainActivity.ACTION_OPEN_TASK)
                .putExtra(EXTRA_TASK_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun action(name: String) = PendingIntent.getBroadcast(
            context,
            id.toInt(),
            Intent(context, ReminderReceiver::class.java).setAction(name).putExtra(EXTRA_TASK_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(task.title)
            .setContentText(reminderText(task))
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOf(reminderText(task), task.notes).filter { it.isNotBlank() }.joinToString("\n")))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, "Mark done", action(ACTION_DONE))
            .addAction(0, "Snooze $SNOOZE_MINUTES min", action(ACTION_SNOOZE))
            .build()
        NotificationManagerCompat.from(context).notify(id.toInt(), notification)
    }
}
