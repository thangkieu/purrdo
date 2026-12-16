package com.thangkieu.tick.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Task priority: 0 none, 1 low, 2 medium, 3 high. */
object Priority {
    val levels = listOf(3, 2, 1, 0)

    fun label(p: Int): String = when (p) {
        3 -> "High"
        2 -> "Medium"
        1 -> "Low"
        else -> "None"
    }

    /** The flag colour. A little lighter on a dark theme so it still reads. */
    @Composable
    fun color(p: Int): Color {
        val dark = MaterialTheme.colorScheme.surface.luminance() < 0.4f
        return when (p) {
            3 -> if (dark) Color(0xFFF2766B) else Color(0xFFD93025)
            2 -> if (dark) Color(0xFFF0B547) else Color(0xFFD08A00)
            1 -> if (dark) Color(0xFF7FA8EE) else Color(0xFF3D7BD9)
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    }
}

/** A small priority flag, filled for a set priority and outlined for none. */
@Composable
fun PriorityFlag(priority: Int, modifier: Modifier = Modifier, size: Dp = 16.dp, tint: Color? = null) {
    Icon(
        if (priority > 0) TickIcons.Flag else TickIcons.FlagOutline,
        contentDescription = if (priority > 0) "${Priority.label(priority)} priority" else null,
        tint = tint ?: Priority.color(priority),
        modifier = modifier.size(size),
    )
}

/** Purrdo's pop-up menu: round corners like a task row, a little air at the top and bottom. */
@Composable
fun TickMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = MenuShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.widthIn(min = 200.dp),
        content = content,
    )
}

/**
 * One row of a menu. Rows with a [leading] mark keep the same 20dp slot, so names line up whether
 * a row has a dot, a flag or an empty ring; the chosen row is bold and has a tick on the right.
 */
@Composable
fun MenuRow(
    text: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    color: Color = Color.Unspecified,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .widthIn(min = 200.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        if (leading != null) {
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { leading() }
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (color != Color.Unspecified) color else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(16.dp))
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (selected) Icon(TickIcons.Check, contentDescription = "Chosen", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
    }
}

/** The empty ring that stands for "no list" or "none", the same size as a list dot. */
@Composable
fun EmptyDot(size: Dp = 10.dp) {
    Box(Modifier.size(size).border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape))
}

@Composable
fun MenuDivider() {
    HorizontalDivider(Modifier.padding(vertical = 4.dp, horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

/** The High / Medium / Low / None menu used by the new task sheet and the task page. */
@Composable
fun PriorityMenu(expanded: Boolean, current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    TickMenu(expanded, onDismiss) {
        Priority.levels.forEach { p ->
            MenuRow(
                text = Priority.label(p),
                selected = p == current,
                leading = { PriorityFlag(p, size = 18.dp) },
                onClick = { onPick(p); onDismiss() },
            )
        }
    }
}
