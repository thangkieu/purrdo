package com.thangkieu.tick.widgets

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.glance.color.ColorProvider
import androidx.glance.unit.ColorProvider as GlanceColor
import com.thangkieu.tick.data.AppSettings
import com.thangkieu.tick.data.ThemeMode
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.ui.CatFace
import com.thangkieu.tick.ui.Mood
import com.thangkieu.tick.ui.moodOf
import com.thangkieu.tick.ui.tickColorScheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What a widget can show: today's tasks, all tasks, or one list. */
sealed interface WidgetFilter {
    data object Today : WidgetFilter
    data object All : WidgetFilter
    data class InList(val id: Long) : WidgetFilter

    fun key(): String = when (this) {
        Today -> "today"
        All -> "all"
        is InList -> "list:$id"
    }

    companion object {
        fun parse(value: String?): WidgetFilter = when {
            value == "all" -> All
            value != null && value.startsWith("list:") -> value.removePrefix("list:").toLongOrNull()?.let { InList(it) } ?: Today
            else -> Today
        }
    }
}

object WidgetData {
    /** Light and dark colours for a widget. A fixed light or dark theme uses the same colours for both. */
    fun schemes(context: Context, settings: AppSettings): Pair<ColorScheme, ColorScheme> {
        val (light, dark) = if (settings.matchWallpaper && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicLightColorScheme(context) to dynamicDarkColorScheme(context)
        } else {
            tickColorScheme(settings.color.seed, dark = false) to tickColorScheme(settings.color.seed, dark = true)
        }
        return when (settings.themeMode) {
            ThemeMode.System -> light to dark
            ThemeMode.Light -> light to light
            ThemeMode.Dark -> dark to dark
        }
    }

    fun isToday(t: TaskEntity, today: LocalDate) = t.dueDate != null && t.dueDate <= today.toEpochDay()

    fun matches(t: TaskEntity, filter: WidgetFilter, today: LocalDate): Boolean = when (filter) {
        WidgetFilter.Today -> isToday(t, today)
        WidgetFilter.All -> true
        is WidgetFilter.InList -> t.listId == filter.id
    }

    fun title(filter: WidgetFilter, lists: List<ListEntity>): String = when (filter) {
        WidgetFilter.Today -> "Today"
        WidgetFilter.All -> "All tasks"
        is WidgetFilter.InList -> lists.firstOrNull { it.id == filter.id }?.name ?: "Today"
    }

    fun overdue(t: TaskEntity, today: LocalDate): Boolean {
        val day = t.dueDate ?: return false
        if (t.done) return false
        if (day < today.toEpochDay()) return true
        val now = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
        val m = t.dueMinute
        return day == today.toEpochDay() && m != null && m < now
    }

    fun timeText(t: TaskEntity, today: LocalDate): String {
        val day = t.dueDate
        val m = t.dueMinute
        if (day != null && day < today.toEpochDay()) return "Overdue"
        if (m != null && (day == null || day == today.toEpochDay())) return formatMinute(m)
        if (day != null && day != today.toEpochDay()) {
            val d = LocalDate.ofEpochDay(day)
            return if (d == today.plusDays(1)) "Tomorrow" else d.format(DateTimeFormatter.ofPattern("EEE d", Locale.getDefault()))
        }
        return ""
    }

    fun formatMinute(m: Int): String =
        LocalTime.of(m / 60, m % 60).format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))

    /** A mood's pastel for the light and dark phone theme. A fixed app theme uses one for both. */
    fun pastel(mood: Mood, mode: ThemeMode): GlanceColor = when (mode) {
        ThemeMode.System -> ColorProvider(day = mood.light, night = mood.dark)
        ThemeMode.Light -> ColorProvider(day = mood.light, night = mood.light)
        ThemeMode.Dark -> ColorProvider(day = mood.dark, night = mood.dark)
    }

    fun mood(t: TaskEntity, today: LocalDate): Mood =
        moodOf(t, today, LocalTime.now().let { it.hour * 60 + it.minute })

    /** How the widget's cat feels: worried about anything late, happy with work to do, grateful when it's all done. */
    fun face(open: List<TaskEntity>, today: LocalDate): CatFace =
        open.minOfOrNull { mood(it, today) }?.face ?: Mood.Done.face
}
