package com.thangkieu.tick.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private class Tab(val filter: Filter, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Filter.Today, "Today", TickIcons.CalendarBlank),
    Tab(Filter.Upcoming, "Upcoming", TickIcons.CalendarDots),
    Tab(Filter.All, "Lists", TickIcons.ListIcon),
)

/** The floating pill at the bottom of the home screen, with the round + beside it. */
@Composable
fun HomeNav(
    filter: Filter,
    onFilter: (Filter) -> Unit,
    listening: Boolean,
    level: Float,
    onNewTask: () -> Unit,
    onHoldStart: () -> Boolean,
    onHoldEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 6.dp,
            modifier = Modifier.weight(1f).pileAnchor("bar", corner = 30.dp, light = true),
        ) {
            BoxWithConstraints {
                // On a narrow phone or with large text, only the picked tab keeps its icon.
                val roomy = maxWidth >= 296.dp * LocalDensity.current.fontScale
                Row(Modifier.height(60.dp).padding(5.dp).selectableGroup()) {
                    for (tab in tabs) {
                        val on = if (tab.filter == Filter.All) filter == Filter.All || filter is Filter.InList else filter == tab.filter
                        val bg by animateColorAsState(if (on) MaterialTheme.colorScheme.inverseSurface else Color.Transparent, tween(220), label = "tab")
                        val ink by animateColorAsState(
                            if (on) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onSurfaceVariant, tween(220), label = "tabInk",
                        )
                        Row(
                            Modifier
                                .weight(if (tab.filter == Filter.Upcoming) 1.3f else 1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(bg)
                                .selectable(selected = on, role = Role.Tab, onClick = { onFilter(tab.filter) }),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        ) {
                            if (roomy || on) Icon(tab.icon, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
                            Text(tab.label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        AddButton(listening, level, onNewTask, onHoldStart, onHoldEnd)
    }
}

/** Tap for a new task, or hold and talk. */
@Composable
private fun AddButton(listening: Boolean, level: Float, onNewTask: () -> Unit, onHoldStart: () -> Boolean, onHoldEnd: () -> Unit) {
    val held by animateFloatAsState(
        if (listening) 1.12f + level * 0.12f else 1f,
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "held",
    )
    val container by animateColorAsState(
        if (listening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, tween(200), label = "addColor",
    )
    val tint = if (listening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
    val tap by rememberUpdatedState(onNewTask)
    val start by rememberUpdatedState(onHoldStart)
    val end by rememberUpdatedState(onHoldEnd)
    val view = LocalView.current
    Box(
        Modifier
            .size(60.dp)
            .scale(held)
            .shadow(6.dp, CircleShape)
            .background(container, CircleShape)
            .semantics {
                role = Role.Button
                contentDescription = "New task. Hold to talk"
                onClick(label = "Add a task") { tap(); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    var decided = false
                    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        val up = waitForUpOrCancellation()
                        decided = true
                        if (up != null) { up.consume(); tap() }
                    }
                    // Still down after a moment: this is a hold, so listen until the finger lifts.
                    if (!decided && start()) {
                        Haptics.start(view)
                        try {
                            do {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            } while (event.changes.any { it.pressed })
                        } finally {
                            Haptics.release(view)
                            end()
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (listening) TickIcons.Mic else Icons.Filled.Add, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
    }
}

/** Calls [onStart] when a finger goes down and [onEnd] when it lifts, with a buzz at each end. */
fun Modifier.holdToTalk(onStart: () -> Boolean, onEnd: () -> Unit): Modifier = composed {
    val start by rememberUpdatedState(onStart)
    val end by rememberUpdatedState(onEnd)
    val view = LocalView.current
    pointerInput(Unit) {
        detectTapGestures(onPress = {
            if (start()) {
                Haptics.start(view)
                val pressed = System.currentTimeMillis()
                tryAwaitRelease()
                if (System.currentTimeMillis() - pressed < 400) Haptics.tooShort(view) else Haptics.release(view)
                end()
            }
        })
    }
}
