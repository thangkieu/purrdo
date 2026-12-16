package com.thangkieu.tick.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.thangkieu.tick.data.TaskEntity
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The round tick box: it pops, fills, draws its check and sends out a ring. */
@Composable
fun CheckCircle(
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
    label: String = "",
    /** The ring colour when not done, e.g. the task's priority colour. */
    ring: Color? = null,
) {
    val primary = MaterialTheme.colorScheme.primary
    val outline = ring ?: MaterialTheme.colorScheme.onSurfaceVariant
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val fill by animateFloatAsState(
        if (checked) 1f else 0f,
        spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow),
        label = "fill",
    )
    val scale = remember { Animatable(1f) }
    val burst = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(checked) {
        if (first) { first = false; return@LaunchedEffect }
        if (checked) {
            burst.snapTo(0f)
            scale.animateTo(1.22f, spring(stiffness = Spring.StiffnessHigh))
            scale.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium))
        } else {
            scale.animateTo(0.86f, spring(stiffness = Spring.StiffnessHigh))
            scale.animateTo(1f, spring(dampingRatio = 0.5f))
        }
    }
    LaunchedEffect(burst.targetValue) {
        if (burst.value < 1f) burst.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
    }
    Box(
        modifier = modifier
            .size(44.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, radius = 22.dp),
                role = Role.Checkbox,
                onClick = onToggle,
            )
            .semantics { contentDescription = (if (checked) "Done: " else "Not done: ") + label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .size(size)
                .graphicsLayer { scaleX = scale.value; scaleY = scale.value },
        ) {
            val r = this.size.minDimension / 2
            val b = burst.value
            if (b < 1f) {
                drawCircle(primary.copy(alpha = (1f - b) * 0.6f), radius = r * (1f + b * 0.9f), style = Stroke(2.dp.toPx()))
            }
            val f = fill.coerceIn(0f, 1f)
            if (f > 0f) drawCircle(primary.copy(alpha = f), radius = r)
            drawCircle(lerp(outline, primary, f), radius = r - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
            if (fill > 0.02f) {
                val w = this.size.width
                val h = this.size.height
                val path = Path().apply {
                    moveTo(w * 0.27f, h * 0.53f)
                    lineTo(w * 0.44f, h * 0.69f)
                    lineTo(w * 0.74f, h * 0.36f)
                }
                val measure = PathMeasure()
                measure.setPath(path, false)
                val seg = Path()
                measure.getSegment(0f, measure.length * fill.coerceIn(0f, 1f), seg, true)
                drawPath(seg, onPrimary, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** Text that gets a line drawn through it from left to right. */
@Composable
fun StrikeText(
    text: String,
    struck: Boolean,
    style: TextStyle,
    color: Color,
    mutedColor: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 2,
) {
    val progress by animateFloatAsState(if (struck) 1f else 0f, tween(260, delayMillis = if (struck) 120 else 0), label = "strike")
    val textColor by animateColorAsState(if (struck) mutedColor else color, tween(260), label = "strikeColor")
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = text,
        style = style,
        color = textColor,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layout = it },
        modifier = modifier.drawWithContent {
            drawContent()
            val l = layout ?: return@drawWithContent
            if (progress <= 0f) return@drawWithContent
            var remaining = progress * (0 until l.lineCount).sumOf { (l.getLineRight(it) - l.getLineLeft(it)).toDouble() }.toFloat()
            for (i in 0 until l.lineCount) {
                val left = l.getLineLeft(i)
                val width = l.getLineRight(i) - left
                val drawn = remaining.coerceAtMost(width)
                if (drawn <= 0f) break
                val y = (l.getLineTop(i) + l.getLineBottom(i)) / 2
                drawLine(textColor, Offset(left, y), Offset(left + drawn, y), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
                remaining -= drawn
            }
        },
    )
}

/** Today's progress ring. */
@Composable
fun ProgressRing(done: Int, total: Int, modifier: Modifier = Modifier, size: Dp = 52.dp, textColor: Color = MaterialTheme.colorScheme.onSurface) {
    val target = if (total == 0) 0f else done.toFloat() / total
    val sweep by animateFloatAsState(target, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow), label = "ring")
    val track = MaterialTheme.colorScheme.primaryContainer
    val color = MaterialTheme.colorScheme.primary
    Box(modifier.size(size).semantics { contentDescription = "$done of $total done" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = 6.dp.toPx()
            drawArc(track, 0f, 360f, false, topLeft = Offset(stroke / 2, stroke / 2), size = this.size.copy(this.size.width - stroke, this.size.height - stroke), style = Stroke(stroke))
            if (sweep > 0f) {
                drawArc(color, -90f, 360f * sweep, false, topLeft = Offset(stroke / 2, stroke / 2), size = this.size.copy(this.size.width - stroke, this.size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        Text("$done/$total", style = MaterialTheme.typography.labelLarge, color = textColor)
    }
}

@Composable
fun ListDot(color: Int, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    Box(modifier.size(size).background(Color(color), CircleShape))
}

val ListColors: List<Int> = listOf(
    0xFF3B7D4F.toInt(), 0xFF6B4C9A.toInt(), 0xFFB5562D.toInt(),
    0xFF1D6B86.toInt(), 0xFFA3385E.toInt(), 0xFF8A7A2E.toInt(),
)

private val timeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

fun formatMinute(m: Int): String = LocalTime.of(m / 60, m % 60).format(timeFormat)

fun formatDay(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Today"
    today.plusDays(1) -> "Tomorrow"
    today.minusDays(1) -> "Yesterday"
    else -> if (day.year == today.year) {
        day.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))
    } else {
        day.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
    }
}

/** "Today, 6:00 PM", "Fri 19 Dec", "Overdue · Mon 14 Dec" and so on. */
/** True when an open task's day has passed, or it is due today at a time that has passed. */
fun isOverdue(t: TaskEntity, today: LocalDate, nowMinute: Int): Boolean {
    if (t.done) return false
    val day = t.dueDate ?: return false
    val todayNum = today.toEpochDay()
    if (day < todayNum) return true
    val m = t.dueMinute
    return day == todayNum && m != null && m < nowMinute
}

/** Minutes after midnight, refreshed every 20 seconds so overdue times turn red on their own. */
@Composable
fun rememberNowMinute(): Int {
    val now by produceState(java.time.LocalTime.now().let { it.hour * 60 + it.minute }) {
        while (true) {
            kotlinx.coroutines.delay(20_000)
            value = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
        }
    }
    return now
}

fun dueLabel(t: TaskEntity, today: LocalDate): String? {
    val dayNum = t.dueDate
    val day = dayNum?.let { LocalDate.ofEpochDay(it) }
    val time = t.dueMinute?.let { formatMinute(it) }
    if (day == null) return time
    val dayText = formatDay(day, today)
    val base = if (time != null) "$dayText, $time" else dayText
    return if (!t.done && day.isBefore(today)) "Overdue · $base" else base
}


/** Pop-up menus use the same corners as a task row. */
val MenuShape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)

/** A calendar with today's day number on it, for the Today filter. */
@Composable
fun TodayIcon(modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 18.dp) {
    val day = java.time.LocalDate.now().dayOfMonth.toString()
    val color = androidx.compose.material3.LocalContentColor.current
    val fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { (size * 0.40f).toSp() }
    Box(modifier.size(size)) {
        androidx.compose.material3.Icon(TickIcons.CalendarBlank, contentDescription = null, tint = color, modifier = Modifier.size(size))
        Text(
            day,
            color = color,
            fontSize = fontSize,
            lineHeight = fontSize,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = size * 0.10f),
        )
    }
}
