package com.thangkieu.tick.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** The days in the strip: the next seven, then every later day that has something on it. */
fun stripDays(dueDays: Collection<Long>, today: Long): List<Long> =
    ((today + 1..today + 7) + dueDays.filter { it > today + 7 }).distinct().sorted()

/**
 * How far down the list to look for the day being read. Normally that's right under the pinned dates, but the
 * last days can never scroll up that far, so near the end the line moves down to meet them.
 * [above] is how much has scrolled past and [below] how much is left, both null when more than is laid out.
 */
fun readingLine(height: Float, above: Float?, below: Float?, start: Float): Float {
    if (below == null) return start
    val reach = if (above == null) height else minOf(height, above + below)
    if (reach < 1f) return start
    return start + (height - start) * (1f - below / reach).coerceIn(0f, 1f)
}

/** Sizes of the strip with the space around it, at full height and shrunk to dates only. */
@Composable
fun dayStripHeights(): Pair<Dp, Dp> = with(LocalDensity.current) { (12.dp + 72.dp + 18.sp.toDp() + 26.sp.toDp()) to (8.dp + 20.dp + 26.sp.toDp()) }

/** The pinned dates on Upcoming. A light for each day, taller when the day is fuller; shrunk, only the dates stay. */
@Composable
fun DayStrip(
    folded: () -> Float,
    days: List<Long>,
    counts: Map<Long, Int>,
    current: Long?,
    onDay: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val (tall, small) = dayStripHeights()
    val row = rememberLazyListState()
    val at = days.indexOf(current)
    LaunchedEffect(at, days.size) { if (at >= 0) row.animateScrollToItem((at - 3).coerceAtLeast(0)) }
    // Seven to a screen, so the week fits exactly and more days clearly scroll.
    val cell = ((LocalConfiguration.current.screenWidthDp.dp - 44.dp) / 7).coerceIn(42.dp, 72.dp)
    val panel = MaterialTheme.colorScheme.panel()
    Box(
        modifier
            .fillMaxWidth()
            .layout { measurable, c ->
                val full = tall.roundToPx()
                val p = measurable.measure(Constraints.fixed(c.maxWidth, full))
                layout(p.width, (full - (full - small.roundToPx()) * folded()).roundToInt()) { p.place(0, 0) }
            }
            .padding(horizontal = 16.dp)
            .graphicsLayer { translationY = (12 - 4 * folded()).dp.toPx() }
            .drawBehind {
                val h = size.height - 12.dp.toPx() - folded() * ((tall - 12.dp) - (small - 8.dp)).toPx()
                drawRoundRect(panel, size = Size(size.width, h), cornerRadius = CornerRadius(24.dp.toPx()))
            }
            // A tap between dates must not reach a task behind the strip.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        LazyRow(state = row, contentPadding = PaddingValues(horizontal = 6.dp), modifier = Modifier.fillMaxWidth().height(tall - 12.dp).clip(RoundedCornerShape(24.dp))) {
            items(days, key = { it }) { day ->
                DayCell(folded, day, counts[day] ?: 0, day == current, tall - 12.dp, small - 8.dp, Modifier.width(cell)) { onDay(day) }
            }
        }
    }
}

@Composable
private fun DayCell(folded: () -> Float, day: Long, count: Int, on: Boolean, tall: Dp, small: Dp, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val date = LocalDate.ofEpochDay(day)
    val pick by animateFloatAsState(if (on) 1f else 0f, tween(200), label = "day")
    val number by animateColorAsState(if (on) scheme.onPrimary else if (count > 0) scheme.onSurface else scheme.onSurfaceVariant, tween(200), label = "dayNumber")
    val numberH = with(LocalDensity.current) { 26.sp.toDp() }
    // Past the coming week a weekday alone would be unclear, so the month stands there instead.
    val far = day > LocalDate.now().toEpochDay() + 7
    Box(
        modifier
            .fillMaxHeight()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .semantics {
                selected = on
                contentDescription = date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())) + ", $count to do"
            }
            .drawBehind {
                val f = folded()
                // The day's light.
                val floor = 56.dp.toPx()
                val h = if (count == 0) 6.dp.toPx() else (10 + 12 * count).coerceAtMost(44).dp.toPx()
                val w = 7.dp.toPx()
                val at = Offset((size.width - w) / 2f, floor - h)
                val fade = (1f - 2.5f * f).coerceIn(0f, 1f)
                if (count > 0) drawRoundRect(Brush.verticalGradient(listOf(scheme.primary, scheme.primary.deeper()), at.y, floor), at, Size(w, h), CornerRadius(w / 2), alpha = fade)
                else drawRoundRect(scheme.onSurface.copy(alpha = 0.2f), at, Size(w, h), CornerRadius(w / 2), alpha = fade)
                // The day being read.
                if (pick > 0f) {
                    val nh = (numberH + 6.dp).toPx()
                    val nw = minOf(size.width - 4.dp.toPx(), 40.dp.toPx())
                    val y = size.height - 9.dp.toPx() - nh + 2.dp.toPx() - f * (tall - small).toPx()
                    drawRoundRect(scheme.primary.copy(alpha = pick), Offset((size.width - nw) / 2f, y), Size(nw, nh), CornerRadius(nh / 2f))
                }
            },
    ) {
        Text(
            date.format(DateTimeFormatter.ofPattern(if (far) "MMM" else "EEE", Locale.getDefault())),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 60.dp).graphicsLayer { alpha = (1f - 2.5f * folded()).coerceIn(0f, 1f) },
        )
        Text(
            date.dayOfMonth.toString(),
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
            color = number,
            maxLines = 1,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).height(numberH).graphicsLayer { translationY = -folded() * (tall - small).toPx() },
        )
    }
}
