package com.thangkieu.tick.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collectLatest

/** The floating bar: where you are, the voice button and the New task button. */
@Composable
fun Dock(
    filter: Filter,
    onFilter: (Filter) -> Unit,
    onNewTask: () -> Unit,
    modifier: Modifier = Modifier,
    /** How far a swipe over the page has pulled towards the next tab (1 is all the way) or the one before (-1). */
    pulled: () -> Float = { 0f },
    mic: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // One light patch that slides to the tab you're on.
    val tab = when (filter) { Filter.Today -> 0f; Filter.Upcoming -> 1f; else -> 2f }
    val at = remember { Animatable(tab) }
    val pull by rememberUpdatedState(pulled)
    LaunchedEffect(tab) {
        snapshotFlow { pull() }.collectLatest { p ->
            if (p != 0f) at.snapTo((tab + p).coerceIn(0f, 2f)) else at.animateTo(tab, spring(dampingRatio = 0.75f, stiffness = 380f))
        }
    }
    val pill = scheme.primary.copy(alpha = 0.24f)
    val press = remember { MutableInteractionSource() }
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.weight(1f).height(62.dp).background(scheme.surfaceContainerHigh, RoundedCornerShape(31.dp)).border(1.dp, scheme.panelEdge(), RoundedCornerShape(31.dp)).padding(4.dp).drawBehind {
                val w = size.width / 3
                drawRoundRect(pill, Offset(at.value * w, 0f), Size(w, size.height), CornerRadius(size.height / 2))
            },
        ) {
            Tab("Today", filter == Filter.Today, { onFilter(Filter.Today) }) { TodayIcon(size = 22.dp) }
            Tab("Upcoming", filter == Filter.Upcoming, { onFilter(Filter.Upcoming) }) { Icon(TickIcons.CalendarDots, null, Modifier.size(22.dp)) }
            Tab("Lists", filter == Filter.All || filter is Filter.InList, { onFilter(Filter.All) }) { Icon(TickIcons.Tiles, null, Modifier.size(22.dp)) }
        }
        Box(Modifier.pileAnchor("voice", corner = 26.dp, light = true)) { mic() }
        Box(
            Modifier
                .pileAnchor("bar", corner = 31.dp)
                .size(62.dp)
                .pressScale(press, 0.9f)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(scheme.primary, scheme.primary.deeper()), Offset.Zero, Offset.Infinite))
                .clickable(interactionSource = press, indication = ripple(), role = Role.Button, onClick = onNewTask)
                .semantics { contentDescription = "New task" },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Add, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(28.dp)) }
    }
}

@Composable
private fun RowScope.Tab(label: String, on: Boolean, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ink by animateColorAsState(if (on) scheme.primary else scheme.onSurfaceVariant, tween(200), label = "tabInk")
    val bounce = remember { Animatable(1f) }
    LaunchedEffect(on) {
        if (!on) return@LaunchedEffect
        bounce.snapTo(0.8f)
        bounce.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMediumLow))
    }
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(27.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = on; contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        CompositionLocalProvider(LocalContentColor provides ink) {
            Box(Modifier.graphicsLayer { scaleX = bounce.value; scaleY = bounce.value }) { icon() }
        }
        // With very large text the words no longer fit side by side; the icons carry on alone.
        if (LocalDensity.current.fontScale <= 1.2f) {
            Text(
                label,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp),
                fontWeight = FontWeight.Medium,
                color = if (on) scheme.onSurface else scheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
