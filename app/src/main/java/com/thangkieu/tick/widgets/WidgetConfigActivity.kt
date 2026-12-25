package com.thangkieu.tick.widgets

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.lifecycleScope
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.AppSettings
import com.thangkieu.tick.data.TickRepository
import com.thangkieu.tick.ui.ListMark
import com.thangkieu.tick.ui.TickTheme
import kotlinx.coroutines.launch

/** Opens when the wide widget is added or long-pressed: choose what it shows. */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        // Backing out still keeps the widget, showing Today.
        setResult(RESULT_OK, result)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }

        val repo = TickRepository.get(this)
        val glanceId = GlanceAppWidgetManager(this).getGlanceIdBy(appWidgetId)

        lifecycleScope.launch {
            val current = WidgetFilter.parse(
                getAppWidgetState(this@WidgetConfigActivity, PreferencesGlanceStateDefinition, glanceId)[WIDGET_FILTER],
            )
            setContent {
                val settings by repo.settings.collectAsState(initial = AppSettings())
                val lists by repo.lists.collectAsState(initial = emptyList())
                TickTheme(settings) {
                    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                        Column(Modifier.systemBarsPadding().padding(20.dp)) {
                            Text("What should this widget show?", style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.padding(6.dp))
                            val options = listOf<Pair<WidgetFilter, String>>(
                                WidgetFilter.Today to "Today",
                                WidgetFilter.All to "All tasks",
                            ) + lists.map { WidgetFilter.InList(it.id) to it.name }
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(options, key = { it.first.key() }) { (f, label) ->
                                    Option(
                                        label = label,
                                        list = (f as? WidgetFilter.InList)?.let { l -> lists.firstOrNull { it.id == l.id } },
                                        selected = f == current,
                                    ) {
                                        lifecycleScope.launch {
                                            updateAppWidgetState(this@WidgetConfigActivity, glanceId) {
                                                it[WIDGET_FILTER] = f.key()
                                                it[WidgetUpdater.STAMP] = System.nanoTime()
                                            }
                                            TodayWidget().update(this@WidgetConfigActivity, glanceId)
                                            finish()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Option(label: String, list: ListEntity?, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = onClick)
            Spacer(Modifier.width(6.dp))
            if (list != null) { ListMark(list); Spacer(Modifier.width(8.dp)) }
            Text(label, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
