package com.thangkieu.tick.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val DeleteWidth = 92.dp

/** Where the row sits after being dragged to [raw]: free to the right, but it pulls back past the Delete button. */
fun swipeOffset(raw: Float, button: Float, width: Float, fromOpen: Boolean): Float = when {
    raw < -button -> -button + (raw + button) * 0.2f
    fromOpen -> raw.coerceAtMost(0f)
    else -> raw.coerceAtMost(width)
}

enum class SwipeEnd { Close, ShowDelete, Finish }

/** What letting go does. However far or fast the row is swiped left, it only ever shows the button. */
fun swipeEnd(offset: Float, velocity: Float, button: Float, width: Float, flick: Float): SwipeEnd = when {
    offset > width * 0.35f || (offset > width * 0.15f && velocity > flick) -> SwipeEnd.Finish
    offset < 0f && (velocity < -flick || (offset < -button / 2 && velocity < flick)) -> SwipeEnd.ShowDelete
    else -> SwipeEnd.Close
}

/**
 * A row you can swipe: right to finish it, left to uncover a Delete button. Only a tap on that button deletes.
 * [open] is whether the button shows; the list keeps it, so that one row at a time has it.
 */
@Composable
fun SwipeActions(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onDragStart: () -> Unit,
    onFinish: () -> Unit,
    onDelete: () -> Unit,
    /** Whether the row leaves at once, or stays because Purrdo asks first. */
    leavesOnDelete: Boolean,
    shape: Shape,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val button = with(density) { DeleteWidth.toPx() }
    val flick = with(density) { 500.dp.toPx() }
    var width by remember { mutableIntStateOf(0) }
    val offset = remember { Animatable(0f) }
    var raw by remember { mutableFloatStateOf(0f) }
    var fromOpen by remember { mutableStateOf(false) }
    val willFinish by remember { derivedStateOf { width > 0 && offset.value > width * 0.35f } }
    val settle = spring<Float>(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)

    LaunchedEffect(open) { if (!open && offset.value < 0f) offset.animateTo(0f, settle) }

    val drag = rememberDraggableState { delta ->
        raw += delta
        val was = willFinish
        scope.launch(start = CoroutineStart.UNDISPATCHED) { offset.snapTo(swipeOffset(raw, button, width.toFloat(), fromOpen)) }
        if (willFinish && !was) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    Box(modifier.onSizeChanged { width = it.width }) {
        // Only the part the row has uncovered is painted, because the row itself is see-through.
        Box(
            Modifier.matchParentSize().clip(shape).drawWithContent {
                val x = offset.value
                if (x > 0f) clipRect(right = x) { drawRect(scheme.primary); this@drawWithContent.drawContent() }
                else if (x < 0f) clipRect(left = size.width + x) { drawRect(scheme.error); this@drawWithContent.drawContent() }
            },
        ) {
            val tick by animateFloatAsState(if (willFinish) 1.2f else 0.85f, spring(dampingRatio = 0.45f), label = "swipeTick")
            Icon(
                Icons.Filled.Check, contentDescription = null, tint = scheme.onPrimary,
                modifier = Modifier.align(AbsoluteAlignment.CenterLeft).absolutePadding(left = 24.dp).graphicsLayer { scaleX = tick; scaleY = tick },
            )
            Column(
                Modifier
                    .align(AbsoluteAlignment.CenterRight)
                    .width(DeleteWidth)
                    .fillMaxHeight()
                    .then(
                        if (open) Modifier.clickable(role = Role.Button, onClickLabel = "Delete") {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (leavesOnDelete) scope.launch {
                                // The tap counts even if the row scrolls away before it has slid out.
                                try { offset.animateTo(-width.toFloat(), tween(200)) } finally { onDelete() }
                            } else {
                                onOpenChange(false)
                                onDelete()
                            }
                        } else Modifier.clearAndSetSemantics { },
                    )
                    .graphicsLayer {
                        // Grows into the uncovered space and stays in its middle.
                        val p = (-offset.value / button).coerceIn(0f, 1f)
                        val s = 0.6f + 0.4f * p
                        scaleX = s
                        scaleY = s
                        alpha = p
                        translationX = (1f - p) * button / 2
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null, tint = scheme.onError, modifier = Modifier.size(22.dp))
                Text("Delete", style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp), color = scheme.onError, maxLines = 1)
            }
        }
        Box(
            Modifier
                .absoluteOffset { IntOffset(offset.value.roundToInt(), 0) }
                .draggable(
                    drag,
                    Orientation.Horizontal,
                    onDragStarted = { onDragStart(); offset.stop(); raw = offset.value; fromOpen = offset.value < 0f },
                    onDragStopped = { velocity ->
                        val end = swipeEnd(offset.value, velocity, button, width.toFloat(), flick)
                        if (end == SwipeEnd.ShowDelete && !open) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (end == SwipeEnd.Finish) onFinish()
                        onOpenChange(end == SwipeEnd.ShowDelete)
                        scope.launch { offset.animateTo(if (end == SwipeEnd.ShowDelete) -button else 0f, settle) }
                    },
                ),
        ) { content() }
    }
}
