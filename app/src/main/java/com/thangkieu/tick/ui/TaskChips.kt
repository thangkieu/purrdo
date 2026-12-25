package com.thangkieu.tick.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.Repeat
import com.thangkieu.tick.data.TaskEntity
import java.time.LocalDate

private val offsets = listOf(0 to "On time", 10 to "10 min before", 60 to "1 hour before", 1440 to "1 day before")

/**
 * A task's date, time, reminder, repeat, list and priority as small buttons under its title.
 * The first row says when, the second the rest, with priority in front.
 * One that is set is filled and says what it's set to; the others are outlined and say what they're for.
 */
@Composable
fun TaskChips(
    task: TaskEntity,
    lists: List<ListEntity>,
    today: LocalDate,
    /** 1 to 0: lights up the date after it moved by itself. */
    dateFlash: Float,
    onChange: (TaskEntity) -> Unit,
    onDate: () -> Unit,
    onTime: () -> Unit,
    onRepeat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val day = task.dueDate?.let { LocalDate.ofEpochDay(it) }
    val rule = Repeat.decode(task.repeatRule)
    val list = lists.firstOrNull { it.id == task.listId }
    Column(modifier.fillMaxWidth()) {
        ChipRow {
            TaskChip("Date", day?.let { formatDay(it, today) }, Icons.Filled.DateRange, onDate, flash = dateFlash)
            TaskChip("Time", task.dueMinute?.let { formatMinute(it) }, TickIcons.Clock, onTime)
            Box {
                var menu by remember { mutableStateOf(false) }
                val on = task.remind && day != null
                val text = offsets.firstOrNull { it.first == task.remindOffset }?.second ?: "On time"
                // A reminder needs a date, and picking one turns the reminder on.
                TaskChip("Reminder", if (on) text else null, Icons.Filled.Notifications, { if (day == null) onDate() else menu = true })
                TickMenu(menu, { menu = false }) {
                    MenuRow("No reminder", selected = !on, onClick = { onChange(task.copy(remind = false)); menu = false })
                    MenuDivider()
                    offsets.forEach { (min, label) ->
                        MenuRow(label, selected = on && task.remindOffset == min, onClick = { onChange(task.copy(remind = true, remindOffset = min)); menu = false })
                    }
                }
            }
        }
        ChipRow {
            Box {
                var menu by remember { mutableStateOf(false) }
                TaskChip("Priority", if (task.priority > 0) Priority.label(task.priority) else null, TickIcons.FlagOutline, { menu = true }) { PriorityFlag(task.priority, size = 18.dp) }
                PriorityMenu(menu, task.priority, { menu = false }) { onChange(task.copy(priority = it)) }
            }
            TaskChip("Repeat", rule?.short(), TickIcons.Repeat, onRepeat, spoken = rule?.describe(day))
            Box {
                var menu by remember { mutableStateOf(false) }
                TaskChip("List", list?.name, TickIcons.ListIcon, { menu = true }) { if (list != null) ListMark(list, size = 10.dp) }
                TickMenu(menu, { menu = false }) {
                    MenuRow("None", selected = task.listId == null, leading = { EmptyDot() }, onClick = { onChange(task.copy(listId = null)); menu = false })
                    MenuDivider()
                    lists.forEach { l ->
                        MenuRow(l.name, selected = task.listId == l.id, leading = { ListMark(l, size = 10.dp) }, onClick = { onChange(task.copy(listId = l.id)); menu = false })
                    }
                }
            }
        }
    }
}

/** One row of buttons. When they don't fit they run off the edge of the screen, which shows there is more, and the row scrolls sideways. */
@Composable
private fun ChipRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
private fun TaskChip(
    label: String,
    /** What it's set to, or null when it isn't. */
    value: String?,
    icon: ImageVector,
    onClick: () -> Unit,
    flash: Float = 0f,
    spoken: String? = value,
    /** Takes the icon's place once set, such as the list's own mark. */
    mark: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val fill = if (value != null) scheme.surfaceContainerLowest else Color.Transparent
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(19.dp),
        color = if (flash > 0f) lerp(fill, scheme.primaryContainer, flash) else fill,
        border = if (value == null) BorderStroke(1.dp, scheme.outlineVariant) else null,
    ) {
        Row(
            Modifier
                .heightIn(min = 38.dp)
                .padding(start = 12.dp, end = 14.dp)
                .clearAndSetSemantics { contentDescription = if (spoken == null) "$label, not set" else "$label, $spoken" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (value != null && mark != null) mark()
            else Icon(icon, contentDescription = null, tint = if (value != null) scheme.primary else scheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
            Text(
                value ?: label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (value != null) scheme.onSurface else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
