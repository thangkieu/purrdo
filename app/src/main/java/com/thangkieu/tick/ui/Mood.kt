package com.thangkieu.tick.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import com.thangkieu.tick.R
import com.thangkieu.tick.data.TaskEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** The faces the cat can pull. [peek] is the same face with its paws over an edge. */
enum class CatFace(@DrawableRes val full: Int, @DrawableRes val peek: Int) {
    Happy(R.drawable.ic_cat_happy, R.drawable.ic_cat_happy_peek),
    Calm(R.drawable.ic_cat_calm, R.drawable.ic_cat_calm_peek),
    Grateful(R.drawable.ic_cat_grateful, R.drawable.ic_cat_grateful_peek),
    Thinking(R.drawable.ic_cat_thinking, R.drawable.ic_cat_thinking_peek),
    Wink(R.drawable.ic_cat_wink, R.drawable.ic_cat_wink_peek),
    Worried(R.drawable.ic_cat_worried, R.drawable.ic_cat_worried_peek),
}

/**
 * Where a task stands. Each one has a single pastel and a single cat face, used everywhere:
 * task cards, the calendar, the task page and the widgets.
 */
enum class Mood(val face: CatFace, val light: Color, val dark: Color) {
    Overdue(CatFace.Worried, Color(0xFFF8D3C0), Color(0xFF50372D)),
    Today(CatFace.Happy, Color(0xFFF7E1A0), Color(0xFF494026)),
    Soon(CatFace.Thinking, Color(0xFFDDD7F0), Color(0xFF3B3653)),
    Someday(CatFace.Calm, Color(0xFFCDDEEE), Color(0xFF2B3D4D)),
    Done(CatFace.Grateful, Color(0xFFD8E6D6), Color(0xFF2E4034)),
}

/** The day a finished task was ticked off, or null when it isn't done. */
fun doneDay(t: TaskEntity): LocalDate? =
    if (!t.done) null else t.doneAt?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }

fun moodOf(t: TaskEntity, today: LocalDate, nowMinute: Int): Mood {
    val day = t.dueDate
    return when {
        t.done -> Mood.Done
        isOverdue(t, today, nowMinute) -> Mood.Overdue
        day == null -> Mood.Someday
        day == today.toEpochDay() -> Mood.Today
        else -> Mood.Soon
    }
}

/**
 * The mood of each day that has something on it. Open tasks sit on the day they are due and finished
 * ones on the day they were ticked off. The most pressing one wins, so a day is Done only when nothing is left.
 */
fun dayMoods(tasks: List<TaskEntity>, today: LocalDate, nowMinute: Int): Map<Long, Mood> {
    val out = HashMap<Long, Mood>()
    for (t in tasks) {
        val day = (if (t.done) doneDay(t)?.toEpochDay() else t.dueDate) ?: continue
        val mood = moodOf(t, today, nowMinute)
        val had = out[day]
        if (had == null || mood.ordinal < had.ordinal) out[day] = mood
    }
    return out
}

/** Open tasks due on [day] and tasks finished on it, for a day picked in the calendar. */
fun tasksOn(all: List<TaskEntity>, day: LocalDate, sort: com.thangkieu.tick.data.SortMode): Pair<List<TaskEntity>, List<TaskEntity>> =
    sortOpen(all.filter { !it.done && it.dueDate == day.toEpochDay() }, sort) to
        all.filter { doneDay(it) == day }.sortedByDescending { it.doneAt ?: 0 }

/** The coming Saturday. On a weekend that means the next one. */
fun nextWeekend(today: LocalDate): LocalDate =
    if (today.dayOfWeek == DayOfWeek.SUNDAY) today.plusDays(6)
    else today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))

@Composable
fun isDarkUi(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.4f

/** The mood's pastel, easing over when a task changes state. */
@Composable
fun moodColor(mood: Mood): Color =
    animateColorAsState(if (isDarkUi()) mood.dark else mood.light, tween(400), label = "mood").value

/** Small print on a pastel: dark enough to read on every one of them. */
@Composable
fun onMoodSoft(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)

/** Overdue words on a pastel. The theme's own error colour is too pale there. */
@Composable
fun overdueInk(): Color = if (isDarkUi()) MaterialTheme.colorScheme.error else Color(0xFF8F2F0C)

@Composable
fun Cat(face: CatFace, modifier: Modifier = Modifier, peeking: Boolean = false) {
    Image(
        painterResource(if (peeking) face.peek else face.full),
        contentDescription = null,
        modifier = modifier,
        alignment = Alignment.BottomCenter,
    )
}

/** Lets a peeking cat's paws hang [by] over whatever comes next, and draws it on top. */
fun Modifier.peekOver(by: Dp): Modifier = zIndex(1f).layout { measurable, constraints ->
    val p = measurable.measure(constraints)
    layout(p.width, (p.height - by.roundToPx()).coerceAtLeast(0)) { p.place(0, 0) }
}
