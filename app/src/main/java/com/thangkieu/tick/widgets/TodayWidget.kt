package com.thangkieu.tick.widgets

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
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
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.TaskEntity
import com.thangkieu.tick.data.ThemeMode
import com.thangkieu.tick.data.TickRepository
import com.thangkieu.tick.reminders.Reminders
import java.time.LocalDate

val WIDGET_FILTER = stringPreferencesKey("filter")

fun newTaskIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java)
        .setAction(MainActivity.ACTION_NEW_TASK)
        .setData(Uri.parse("tick://new"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

fun openAppIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java)
        .setAction(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

fun openTaskIntent(context: Context, id: Long): Intent =
    Intent(context, MainActivity::class.java)
        .setAction(MainActivity.ACTION_OPEN_TASK)
        .setData(Uri.parse("tick://task/$id"))
        .putExtra(Reminders.EXTRA_TASK_ID, id)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

/** The wide 4 x 2 widget: open tasks you can tick off right there. */
class TodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = TickRepository.get(context)
        val firstTasks = repo.allTasks()
        val firstLists = repo.allLists()
        val settings = repo.settingsStore.current()
        val (light, dark) = WidgetData.schemes(context, settings)
        provideContent {
            val tasks by repo.tasks.collectAsState(initial = firstTasks)
            val lists by repo.lists.collectAsState(initial = firstLists)
            val prefs = currentState<Preferences>()
            val filter = WidgetFilter.parse(prefs[WIDGET_FILTER])
            GlanceTheme(colors = ColorProviders(light = light, dark = dark)) {
                WideContent(context, tasks, lists, filter, settings.themeMode)
            }
        }
    }
}

@Composable
private fun WideContent(context: Context, tasks: List<TaskEntity>, lists: List<ListEntity>, filter: WidgetFilter, mode: ThemeMode) {
    val today = LocalDate.now()
    val open = tasks.filter { !it.done && WidgetData.matches(it, filter, today) }
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(28.dp)
            .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(
                provider = ImageProvider(WidgetData.face(open, today).full),
                contentDescription = null,
                modifier = GlanceModifier.size(width = 40.dp, height = 34.dp).clickable(actionStartActivity(openAppIntent(context))),
            )
            Spacer(GlanceModifier.width(8.dp))
            Text(
                text = WidgetData.title(filter, lists),
                style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = GlanceTheme.colors.onSurface),
                maxLines = 1,
                modifier = GlanceModifier.clickable(actionStartActivity(openAppIntent(context))),
            )
            Spacer(GlanceModifier.width(8.dp))
            Text(
                text = if (open.isEmpty()) "all done" else "${open.size} left",
                style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onSurfaceVariant),
                modifier = GlanceModifier.defaultWeight(),
            )
            Box(
                modifier = GlanceModifier
                    .size(44.dp)
                    .cornerRadius(22.dp)
                    .background(GlanceTheme.colors.primary)
                    .clickable(actionStartActivity(newTaskIntent(context))),
                contentAlignment = Alignment.Center,
            ) {
                Text("+", style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Medium, color = GlanceTheme.colors.onPrimary))
            }
        }
        Spacer(GlanceModifier.height(8.dp))
        if (open.isEmpty()) {
            Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Nothing left here. Nice work.",
                    style = TextStyle(fontSize = 14.sp, color = GlanceTheme.colors.onSurfaceVariant),
                )
            }
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                items(open, itemId = { it.id }) { t ->
                    // The gap between rows sits inside each one, since a widget list has no spacing of its own.
                    Column(GlanceModifier.fillMaxWidth().padding(bottom = 6.dp)) {
                        Row(
                            modifier = GlanceModifier.fillMaxWidth().height(46.dp).cornerRadius(18.dp).background(WidgetData.pastel(WidgetData.mood(t, today), mode)).padding(start = 8.dp, end = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CheckBox(
                                checked = false,
                                onCheckedChange = actionRunCallback<CompleteTaskAction>(
                                    actionParametersOf(CompleteTaskAction.TaskId to t.id),
                                ),
                            )
                            Text(
                                text = t.title,
                                maxLines = 1,
                                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = GlanceTheme.colors.onSurface),
                                modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(openTaskIntent(context, t.id))),
                            )
                            Text(
                                text = WidgetData.timeText(t, today),
                                style = TextStyle(
                                    fontSize = 13.sp,
                                    fontWeight = if (WidgetData.overdue(t, today)) FontWeight.Bold else FontWeight.Normal,
                                    color = GlanceTheme.colors.onSurface,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Ticks a task off straight from the widget. */
class CompleteTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[TaskId] ?: return
        TickRepository.get(context).setDone(id, true)
    }

    companion object {
        val TaskId = ActionParameters.Key<Long>("task_id")
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}

@Suppress("unused")
private val keepStampKey = longPreferencesKey("stamp")
