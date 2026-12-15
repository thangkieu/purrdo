package com.thangkieu.tick.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import com.thangkieu.tick.reminders.RescheduleReceiver
import java.time.LocalDate
import java.time.ZoneId

object WidgetUpdater {
    /** Changing this value in each widget's state makes Glance redraw it with fresh data. */
    val STAMP = longPreferencesKey("stamp")

    suspend fun refresh(context: Context) {
        try {
            val manager = GlanceAppWidgetManager(context)
            val widgets: List<GlanceAppWidget> = listOf(TodayWidget(), SmallWidget())
            for (widget in widgets) {
                for (id in manager.getGlanceIds(widget.javaClass)) {
                    updateAppWidgetState(context, id) { it[STAMP] = System.nanoTime() }
                    widget.update(context, id)
                }
            }
        } catch (e: Exception) {
            // A widget that can't redraw right now isn't worth failing the user's action over.
        }
        scheduleMidnight(context)
    }

    /** Redraw just after midnight so "Today" moves on to the new day. */
    private fun scheduleMidnight(context: Context) {
        val at = LocalDate.now().plusDays(1).atTime(0, 1).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pi = PendingIntent.getBroadcast(
            context,
            9_001,
            Intent(context, RescheduleReceiver::class.java).setAction("com.thangkieu.tick.MIDNIGHT"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        context.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, at, pi)
    }
}
