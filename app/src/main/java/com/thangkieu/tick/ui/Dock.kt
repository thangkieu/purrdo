package com.thangkieu.tick.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The floating bar: where you are, the voice button and the glowing New task button. */
@Composable
fun Dock(filter: Filter, onFilter: (Filter) -> Unit, onNewTask: () -> Unit, modifier: Modifier = Modifier, mic: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.weight(1f).height(62.dp).background(scheme.surfaceContainerHigh, RoundedCornerShape(31.dp)).border(1.dp, scheme.panelEdge(), RoundedCornerShape(31.dp)).padding(horizontal = 4.dp),
        ) {
            Tab("Today", filter == Filter.Today, { onFilter(Filter.Today) }) { TodayIcon(size = 22.dp) }
            Tab("Upcoming", filter == Filter.Upcoming, { onFilter(Filter.Upcoming) }) { Icon(TickIcons.CalendarDots, null, Modifier.size(22.dp)) }
            Tab("Lists", filter == Filter.All || filter is Filter.InList, { onFilter(Filter.All) }) { Icon(TickIcons.Tiles, null, Modifier.size(22.dp)) }
        }
        Box(Modifier.pileAnchor("voice", corner = 26.dp, light = true)) { mic() }
        val glow = scheme.primary
        Box(
            Modifier
                .pileAnchor("bar", corner = 31.dp)
                .size(62.dp)
                .drawBehind {
                    val r = size.minDimension * 0.85f
                    drawCircle(Brush.radialGradient(0.5f to glow.copy(alpha = 0.4f), 1f to glow.copy(alpha = 0f), radius = r), r)
                }
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(glow, glow.deeper()), Offset.Zero, Offset.Infinite))
                .clickable(role = Role.Button, onClick = onNewTask)
                .semantics { contentDescription = "New task" },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Add, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(28.dp)) }
    }
}

@Composable
private fun RowScope.Tab(label: String, on: Boolean, onClick: () -> Unit, icon: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val halo by animateFloatAsState(if (on) 1f else 0f, tween(300), label = "tabHalo")
    val ink by animateColorAsState(if (on) scheme.primary else scheme.onSurfaceVariant, tween(200), label = "tabInk")
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(27.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = on; contentDescription = label }
            .drawBehind {
                val r = size.maxDimension * 0.55f
                drawCircle(Brush.radialGradient(listOf(scheme.primary.copy(alpha = 0.3f * halo), Color.Transparent), radius = r), r)
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        CompositionLocalProvider(LocalContentColor provides ink) { icon() }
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
