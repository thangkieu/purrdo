package com.thangkieu.tick.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thangkieu.tick.data.Backdrop
import com.thangkieu.tick.data.TaskEntity
import java.time.LocalDate

/**
 * How far the photo at the top has shrunk. It follows the list: the list starts with an empty item as tall as
 * the header can shrink, so scrolling through that item folds the header to its slim bar, where it stays.
 * All sizes are in pixels.
 */
@Stable
class HeaderState {
    var list by mutableStateOf(LazyListState())
    /** The photo at full height and as a slim bar. */
    var tall by mutableFloatStateOf(0f)
    var bar by mutableFloatStateOf(0f)
    /** What is pinned under the photo (the dates on Upcoming), at full height and shrunk. */
    var underTall by mutableFloatStateOf(0f)
    var underBar by mutableFloatStateOf(0f)
    private var held by mutableFloatStateOf(0f)

    val range: Float get() = (tall - bar + underTall - underBar).coerceAtLeast(1f)

    /** How far it has folded, from 0 (full photo) to 1 (slim bar). */
    val folded: Float by derivedStateOf {
        val scrolled = if (list.firstVisibleItemIndex > 0) range else list.firstVisibleItemScrollOffset.toFloat()
        maxOf((scrolled / range).coerceIn(0f, 1f), held)
    }

    /** Where the photo ends now, and where everything pinned ends. */
    val photoBottom: Float get() = tall - folded * (tall - bar)
    val pinnedBottom: Float get() = photoBottom + underTall - folded * (underTall - underBar)

    /** Call just before switching lists, so a folded header opens smoothly instead of jumping. */
    fun hold() { held = folded }

    suspend fun release() = animate(held, 0f, animationSpec = tween(360)) { v, _ -> held = v }
}

/** The picture itself, on its own layer under everything else so falling snow or petals pass in front of it. */
@Composable
fun HeaderPhotoLayer(state: HeaderState, backdrop: Backdrop, look: PhotoLook?, dim: Float, blur: Float, covered: Boolean = false, slide: () -> Boolean = { false }) {
    if (state.tall <= 0f) return
    // A video rests while another page is over it, and while only the slim bar is left of it.
    val slim by remember(state) { derivedStateOf { state.folded > 0.95f } }
    val shade = shadeOf(MaterialTheme.colorScheme.primary)
    val need = look?.shade ?: 0.45f
    PictureWithShade(state.tall, { state.tall - state.photoBottom }, { state.folded }, need, dim, shade) {
        HeaderPicture(backdrop, look, blur, play = !covered && !slim, slide = slide)
    }
}

/** A header picture, [cut] pixels of it folded away, with the shade its words need. Also used to preview a photo. */
@Composable
fun PictureWithShade(tall: Float, cut: () -> Float, folded: () -> Float, need: Float, dim: Float, shade: Color, picture: @Composable () -> Unit) {
    val height = with(LocalDensity.current) { tall.toDp() }
    Box(Modifier.fillMaxWidth().height(height).graphicsLayer { translationY = -cut(); clip = true }) {
        // The picture moves at half the speed, so the slim bar shows its middle.
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = cut() / 2f }) { picture() }
        Canvas(Modifier.fillMaxSize()) {
            if (dim > 0f) drawRect(shade.copy(alpha = dim.coerceIn(0f, 0.85f)))
            // Under the status bar icons.
            val top = cut()
            drawRect(
                Brush.verticalGradient(listOf(shade.copy(alpha = 0.5f), shade.copy(alpha = 0f)), startY = top, endY = top + 96.dp.toPx()),
                topLeft = Offset(0f, top), size = Size(size.width, 96.dp.toPx()),
            )
            val f = folded()
            // Behind the title while tall, then over the whole bar.
            val from = size.height - (size.height * 0.72f).coerceAtMost(290.dp.toPx())
            drawRect(
                Brush.verticalGradient(
                    listOf(shade.copy(alpha = 0f), shade.copy(alpha = need)),
                    startY = from, endY = from + (size.height - from) * 0.45f,
                ),
                topLeft = Offset(0f, from), alpha = 1f - f,
            )
            drawRect(Brush.horizontalGradient(0.6f to shade.copy(alpha = need), 1f to shade.copy(alpha = need * 0.5f)), alpha = f)
        }
    }
}

/** The task shown on the photo on Today. */
data class NextUp(val task: TaskEntity, val top: String, val under: String?)

/** Your next timed task today, or the first one waiting. */
fun nextUp(open: List<TaskEntity>, today: LocalDate, nowMinute: Int): NextUp? {
    val day = today.toEpochDay()
    val t = open.filter { it.dueDate == day && (it.dueMinute ?: -1) >= nowMinute }.minByOrNull { it.dueMinute!! }
        ?: open.firstOrNull() ?: return null
    val due = t.dueDate ?: day
    val m = t.dueMinute
    return when {
        due < day -> NextUp(t, "From", formatDay(LocalDate.ofEpochDay(due), today).lowercaseIf(due == day - 1))
        m == null -> NextUp(t, "Any time", null)
        else -> NextUp(t, formatMinute(m), waitText(m - nowMinute))
    }
}

private fun String.lowercaseIf(yes: Boolean) = if (yes) lowercase() else this

/** "in 1 h 20 min", "now" or "late". */
fun waitText(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        minutes < 0 -> "late"
        minutes == 0 -> "now"
        h == 0 -> "in $m min"
        m == 0 -> "in $h h"
        else -> "in $h h $m min"
    }
}

/** The slim bar's height without the status bar. Grows with the phone's text size. */
@Composable
fun slimBarHeight(): Dp = with(LocalDensity.current) { TITLE.sp.toDp() * SLIM * 1.1f + 20.sp.toDp() } + 18.dp

private const val TITLE = 52
private const val SLIM = 0.56f

/** Everything on the photo: title, date, next task, buttons and today's lights along its lower edge. */
@Composable
fun PhotoHeader(
    state: HeaderState,
    statusBar: Dp,
    title: String,
    line: String,
    next: NextUp?,
    onNext: (TaskEntity) -> Unit,
    done: Int,
    total: Int,
    modifier: Modifier = Modifier,
    /** Shows a back button on the left when there is somewhere to go back to. */
    onBack: (() -> Unit)? = null,
    /** What touching the photo does, for TalkBack. The touches themselves are caught by the list, so a drag still scrolls. */
    onPhotoTap: (() -> Unit)? = null,
    onPhotoHold: () -> Unit = {},
    onNextPhoto: (() -> Unit)? = null,
    buttons: @Composable RowScope.() -> Unit,
) {
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val folded by remember(state) { derivedStateOf { state.folded > 0.4f } }
    val moved by remember(state) { derivedStateOf { state.folded > 0.01f } }
    var cardHeight by remember { mutableFloatStateOf(0f) }
    val accent = glowOf(MaterialTheme.colorScheme.primary)
    // The words fade in when the view changes. They don't move, so snow on the title stays in place.
    val seen = remember { arrayOf(title) }
    val words = remember(title) { Animatable(if (seen[0] == title) 1f else 0f).also { seen[0] = title } }
    LaunchedEffect(words) { words.animateTo(1f, tween(360)) }
    Box(
        modifier
            .fillMaxWidth()
            .height(with(density) { state.tall.toDp() })
            .graphicsLayer { translationY = -(state.tall - state.photoBottom) }
            // The list runs on behind the slim bar; a tap on the bar must not reach a task there.
            .then(if (folded) Modifier.pointerInput(Unit) { detectTapGestures { } } else Modifier),
    ) {
        if (!folded) Box(
            Modifier.fillMaxSize().semantics {
                contentDescription = "Cover"
                if (onPhotoTap != null) onClick(if (onPhotoTap === onNextPhoto) "Next cover" else "Your photos") { onPhotoTap(); true }
                onLongClick("Your photos") { onPhotoHold(); true }
                if (onNextPhoto != null) customActions = listOf(CustomAccessibilityAction("Next cover") { onNextPhoto(); true })
            },
        )
        AnimatedVisibility(
            visible = onBack != null,
            enter = fadeIn(tween(360)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = statusBar + 8.dp, start = 12.dp)
                .graphicsLayer { translationY = state.tall - state.photoBottom + state.folded * 4.dp.toPx() },
        ) { PhotoButton(Icons.AutoMirrored.Filled.ArrowBack, "Back to lists") { onBack?.invoke() } }
        Row(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = statusBar + 8.dp, end = 12.dp)
                .graphicsLayer { translationY = state.tall - state.photoBottom + state.folded * 4.dp.toPx() },
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) { buttons() }
        // In the slim bar the words also make way for the back button.
        val aside = if (onBack != null) 46.dp else 0.dp
        val gap = if (next != null) with(density) { 14.dp.toPx() } + cardHeight else 0f
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 22.dp, end = 20.dp, bottom = 18.dp)
                .graphicsLayer { translationY = -gap * (1f - state.folded) + state.folded * 6.dp.toPx(); translationX = aside.toPx() * state.folded * (if (rtl) -1f else 1f); alpha = words.value },
        ) {
            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
            // In the slim bar the words share their line with the buttons, so they shrink enough to clear them.
            val room = with(density) { (LocalConfiguration.current.screenWidthDp.dp - 22.dp - 162.dp - aside).toPx() }
            val size = when { title.length <= 10 -> TITLE; title.length <= 14 -> 42; else -> 34 }
            Text(
                title,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = size.sp, lineHeight = (TITLE * 1.1f).sp, letterSpacing = (-0.04f * size).sp, fontWeight = FontWeight.SemiBold,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layout = it },
                modifier = Modifier
                    .semantics { heading() }
                    .graphicsLayer {
                        // Long names start smaller, so they shrink less.
                        val end = minOf(SLIM * TITLE / size, 0.7f, room / this.size.width.coerceAtLeast(1f))
                        val s = 1f - (1f - end) * state.folded
                        scaleX = s
                        scaleY = s
                        transformOrigin = TransformOrigin(0f, 1f)
                    }
                    // Snow settles on the title only while it is at rest at full size.
                    .then(if (moved) Modifier else Modifier.pileAnchor("title", text = layout)),
            )
            Text(
                line, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 20.sp), color = Color.White.copy(alpha = 0.86f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer {
                    val s = 1f - (1f - (room / this.size.width.coerceAtLeast(1f)).coerceAtMost(1f)) * state.folded
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0f, 0.5f)
                },
            )
        }
        if (next != null) NextCard(
            next, accent,
            Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 18.dp)
                .onSizeChanged { cardHeight = it.height.toFloat() }
                .graphicsLayer { alpha = (1f - 2.4f * state.folded).coerceIn(0f, 1f) }
                .clip(RoundedCornerShape(24.dp))
                .background(shadeOf(accent).copy(alpha = 0.66f))
                .then(if (folded) Modifier else Modifier.clickable { onNext(next.task) }),
        )
        EdgeLights(done, total, accent)
    }
}

@Composable
private fun NextCard(next: NextUp, accent: Color, modifier: Modifier) {
    // The next task slides up into the place of the one before it.
    AnimatedContent(
        next,
        modifier = modifier,
        contentKey = { it.task.id },
        transitionSpec = {
            (slideInVertically(tween(340)) { it / 2 } + fadeIn(tween(340))) togetherWith (slideOutVertically(tween(260)) { -it / 2 } + fadeOut(tween(180)))
        },
        label = "nextUp",
    ) { NextCardRow(it, accent) }
}

@Composable
private fun NextCardRow(next: NextUp, accent: Color) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Up next", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = accent)
            Text(next.task.title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(next.top, style = MaterialTheme.typography.titleMedium, color = Color.White, textAlign = TextAlign.End)
            next.under?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.End) }
        }
    }
}

/** The photo's lower edge: one length of light for each of today's tasks, lit when it is done. */
@Composable
private fun BoxScope.EdgeLights(done: Int, total: Int, accent: Color) {
    val lit by animateFloatAsState(done.toFloat(), spring(dampingRatio = 0.9f, stiffness = 120f), label = "lights")
    Canvas(
        Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .height(4.dp)
            .semantics { contentDescription = "$done of $total done today" },
    ) {
        val n = total.coerceAtLeast(1)
        val gap = minOf(4.dp.toPx(), size.width / n * 0.3f)
        val w = (size.width - gap * (n - 1)) / n
        val reach = if (total == 0) 0f else lit * (w + gap)
        if (reach > 1f) {
            // The light spills a little onto the page below, fading out past the last lit piece.
            val end = (reach + 40.dp.toPx())
            val spill = 26.dp.toPx()
            val steps = 13
            for (j in 0 until steps) {
                val fade = (1f - j / steps.toFloat()).let { it * it }
                drawRect(
                    Brush.horizontalGradient(0f to accent, (reach / end * 0.7f) to accent, 1f to accent.copy(alpha = 0f), startX = 0f, endX = end),
                    topLeft = Offset(0f, size.height + spill * j / steps), size = Size(end, spill / steps), alpha = 0.3f * fade,
                )
            }
        }
        for (i in 0 until n) {
            val on = if (total == 0) 0f else (lit - i).coerceIn(0f, 1f)
            val x = i * (w + gap)
            // A light that is just coming on flashes white first.
            val c = lerp(lerp(Color.White.copy(alpha = 0.28f), Color.White, (on * 3f).coerceAtMost(1f)), accent, on)
            drawRoundRect(c, Offset(x, 0f), Size(w, size.height), CornerRadius(size.height / 2f))
        }
    }
}

/** A round, see-through button on the photo. */
@Composable
fun PhotoButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = label, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(42.dp).background(shadeOf(MaterialTheme.colorScheme.primary).copy(alpha = 0.5f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}
