package com.thangkieu.tick.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.thangkieu.tick.MainActivity
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.data.ThemeMode
import com.thangkieu.tick.data.TickRepository
import java.time.LocalDate
import java.time.LocalTime

/** The small 2 x 2 widget: a cat that shows how today is going, and when the next task is due. */
class SmallWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = TickRepository.get(context)
        val first = repo.allTasks()
        val settings = repo.settingsStore.current()
        val (light, dark) = WidgetData.schemes(context, settings)
        provideContent {
            val tasks by repo.tasks.collectAsState(initial = first)
            GlanceTheme(colors = ColorProviders(light = light, dark = dark)) {
                SmallContent(tasks, settings.themeMode)
            }
        }
    }
}

@Composable
private fun SmallContent(tasks: List<TaskEntity>, mode: ThemeMode) {
    val context = LocalContext.current
    val today = LocalDate.now()
    val todays = tasks.filter { WidgetData.isToday(it, today) && (!it.done || doneToday(it, today)) }
    val done = todays.count { it.done }
    val total = todays.size
    val left = total - done
    val nowMinute = LocalTime.now().let { it.hour * 60 + it.minute }
    val next = todays
        .filter { !it.done && it.dueMinute != null && it.dueDate == today.toEpochDay() && it.dueMinute >= nowMinute }
        .minByOrNull { it.dueMinute ?: 0 }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(28.dp)
            .padding(14.dp)
            .clickable(actionStartActivity(openAppIntent(context))),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Image(
                provider = ImageProvider(WidgetData.face(todays.filter { !it.done }, today).full),
                contentDescription = "$done of $total done today",
                modifier = GlanceModifier.size(width = 60.dp, height = 51.dp),
            )
            Spacer(GlanceModifier.defaultWeight())
            Box(
                modifier = GlanceModifier
                    .size(44.dp)
                    .cornerRadius(22.dp)
                    .background(GlanceTheme.colors.primary)
                    .clickable(actionStartActivity(newTaskIntent(context))),
                contentAlignment = Alignment.Center,
            ) {
                Text("+", style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Medium, color = GlanceTheme.colors.onPrimary))
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        Text(
            text = when {
                total == 0 -> "Nothing due today"
                left == 0 -> "All done today"
                else -> "$left left today"
            },
            style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = GlanceTheme.colors.onSurface),
            maxLines = 1,
        )
        if (total > 0) {
            // One pill per task, finished ones first. A widget row holds ten things at most, gaps included.
            Row(modifier = GlanceModifier.padding(top = 6.dp, bottom = 4.dp)) {
                todays.map { WidgetData.mood(it, today) }.sortedByDescending { it.ordinal }.take(5).forEachIndexed { i, m ->
                    if (i > 0) Spacer(GlanceModifier.width(4.dp))
                    Box(GlanceModifier.size(width = 16.dp, height = 10.dp).cornerRadius(5.dp).background(WidgetData.pastel(m, mode))) {}
                }
            }
        }
        Spacer(GlanceModifier.height(2.dp))
        Text(
            text = next?.dueMinute?.let { "Next: " + WidgetData.formatMinute(it) } ?: if (total > 0) "$done of $total done" else " ",
            style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onSurfaceVariant),
            maxLines = 1,
        )
    }
}

private fun doneToday(t: TaskEntity, today: LocalDate): Boolean {
    val at = t.doneAt ?: return false
    return java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDate() == today
}

class SmallWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SmallWidget()
}
