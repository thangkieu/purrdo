package com.thangkieu.tick.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

/** The card at the top of Today: pick a cat to add a task for that day, or hold to talk. */
@Composable
fun QuickAddCard(
    today: LocalDate,
    listening: Boolean,
    onAddFor: (LocalDate?) -> Unit,
    onHoldStart: () -> Boolean,
    onHoldEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("What needs doing?", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                QuickCat(CatFace.Happy, "Today", Modifier.weight(1f)) { onAddFor(today) }
                QuickCat(CatFace.Thinking, "Tomorrow", Modifier.weight(1f)) { onAddFor(today.plusDays(1)) }
                QuickCat(CatFace.Wink, "Weekend", Modifier.weight(1f)) { onAddFor(nextWeekend(today)) }
                QuickCat(CatFace.Calm, "Someday", Modifier.weight(1f)) { onAddFor(null) }
            }
            val ink by animateColorAsState(if (listening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, tween(200), label = "talk")
            Row(
                Modifier
                    .padding(top = 6.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = "Hold to talk and turn it into tasks" }
                    .holdToTalk(onHoldStart, onHoldEnd)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(TickIcons.Mic, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
                Text("Hold to talk", style = MaterialTheme.typography.titleMedium, color = ink)
            }
        }
    }
}

@Composable
private fun QuickCat(face: CatFace, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(MaterialTheme.shapes.medium).clickable(onClickLabel = "Add a task", onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Cat(face, Modifier.height(40.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
    }
}

/** One little pill for each of today's tasks, in its colour, so the day fills with green as you go. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayStrip(moods: List<Mood>, modifier: Modifier = Modifier) {
    val done = moods.count { it == Mood.Done }
    Row(
        modifier.fillMaxWidth().padding(horizontal = 6.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(if (done == moods.size) "All done" else "$done of ${moods.size} done", style = MaterialTheme.typography.headlineMedium)
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            // Finished ones first, like a bar filling up.
            moods.sortedByDescending { it.ordinal }.take(24).forEach { m ->
                Box(Modifier.size(width = 11.dp, height = 22.dp).background(moodColor(m), CircleShape))
            }
        }
    }
}

private val monthTitle = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
private val spokenDay = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())

/** The month on Upcoming. A day with tasks wears its mood; tap one to see just that day. */
@Composable
fun MonthCard(
    month: YearMonth,
    moods: Map<Long, Mood>,
    today: LocalDate,
    picked: LocalDate?,
    onMonth: (YearMonth) -> Unit,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(month.format(monthTitle), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f).padding(start = 10.dp))
                if (month != YearMonth.from(today)) {
                    IconButton(onClick = { onMonth(YearMonth.from(today)) }) { TodayIcon(size = 22.dp, description = "Back to this month") }
                }
                IconButton(onClick = { onMonth(month.minusMonths(1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month") }
                IconButton(onClick = { onMonth(month.plusMonths(1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month") }
            }
            val firstDay = WeekFields.of(Locale.getDefault()).firstDayOfWeek
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                for (i in 0L..6L) {
                    Text(
                        firstDay.plus(i).getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            for (week in monthWeeks(month, firstDay)) {
                Row(Modifier.fillMaxWidth()) {
                    for (day in week) {
                        if (day == null) Box(Modifier.weight(1f))
                        else DayCell(day, moods[day.toEpochDay()], today = day == today, picked = day == picked, Modifier.weight(1f)) { onPick(day) }
                    }
                }
            }
        }
    }
}

/** The month as rows of seven, with nulls before the 1st and after the last day. */
fun monthWeeks(month: YearMonth, firstDay: java.time.DayOfWeek): List<List<LocalDate?>> {
    val lead = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
    val cells = List<LocalDate?>(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    return cells.chunked(7).map { it + List(7 - it.size) { null } }
}

@Composable
private fun DayCell(day: LocalDate, mood: Mood?, today: Boolean, picked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val ring = when {
        picked -> Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, shape)
        today -> Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, shape)
        else -> Modifier
    }
    val what = when (mood) {
        null -> "nothing"
        Mood.Done -> "all done"
        Mood.Overdue -> "overdue tasks"
        else -> "tasks to do"
    }
    Column(
        modifier
            .padding(2.dp)
            .height(50.dp)
            .clip(shape)
            .then(if (mood != null) Modifier.background(moodColor(mood)) else Modifier)
            .then(ring)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "${day.format(spokenDay)}, $what" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (mood != null) Cat(mood.face, Modifier.width(26.dp).height(21.dp))
        Text(
            day.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (mood != null || today) FontWeight.Bold else FontWeight.Medium,
            color = if (mood != null || today) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
