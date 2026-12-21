@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.thangkieu.tick.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.thangkieu.tick.data.Repeat
import com.thangkieu.tick.data.RepeatUnit
import com.thangkieu.tick.data.full
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The quick choices, worded for the task's date. */
private fun presets(anchor: LocalDate): List<Pair<String, Repeat>> = listOf(
    "Every day" to Repeat.Daily,
    "Every weekday (Mon to Fri)" to Repeat.Weekdays,
    "Every week on ${anchor.dayOfWeek.full()}" to Repeat(RepeatUnit.Week, days = setOf(anchor.dayOfWeek)),
    "Every month on the ${Repeat.ordinal(anchor.dayOfMonth)}" to Repeat(RepeatUnit.Month),
    "Every year on ${anchor.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))}" to Repeat(RepeatUnit.Year),
)

/** Pick how a task repeats. Custom opens the fuller choice. */
@Composable
fun RepeatSheet(anchor: LocalDate, current: Repeat?, onDismiss: () -> Unit, onPick: (Repeat?) -> Unit) {
    var custom by remember { mutableStateOf(false) }
    val options = presets(anchor)
    val isPreset = current == null || options.any { it.second == current }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp).navigationBarsPadding()) {
            Text("Repeat", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            ChoiceRow("Never", current == null) { onPick(null) }
            options.forEach { (label, r) -> ChoiceRow(label, current == r) { onPick(r) } }
            ChoiceRow(
                if (isPreset) "Custom…" else "Custom: " + current!!.describe(anchor),
                !isPreset,
            ) { custom = true }
        }
    }
    if (custom) {
        CustomRepeatDialog(anchor, current, onDismiss = { custom = false }) { custom = false; onPick(it) }
    }
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
            .heightIn(min = 52.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(horizontal = 12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

private enum class Ends { Never, OnDate, After }

/** Every N days, weeks, months or years; on which weekdays; and when it stops. */
@Composable
fun CustomRepeatDialog(anchor: LocalDate, initial: Repeat?, onDismiss: () -> Unit, onDone: (Repeat) -> Unit) {
    var everyText by remember { mutableStateOf((initial?.every ?: 1).toString()) }
    var unit by remember { mutableStateOf(initial?.unit ?: RepeatUnit.Week) }
    var days by remember { mutableStateOf(initial?.days?.ifEmpty { null } ?: setOf(anchor.dayOfWeek)) }
    var ends by remember {
        mutableStateOf(
            when {
                initial?.timesLeft != null -> Ends.After
                initial?.until != null -> Ends.OnDate
                else -> Ends.Never
            },
        )
    }
    var until by remember { mutableStateOf(initial?.until?.let { LocalDate.ofEpochDay(it) } ?: anchor.plusMonths(3)) }
    var timesText by remember { mutableStateOf((initial?.timesLeft ?: 10).toString()) }
    var unitMenu by remember { mutableStateOf(false) }
    var pickUntil by remember { mutableStateOf(false) }

    val every = everyText.toIntOrNull()?.coerceIn(1, 999) ?: 1
    val built = Repeat(
        unit = unit,
        every = every,
        days = if (unit == RepeatUnit.Week) days else emptySet(),
        until = if (ends == Ends.OnDate) until.toEpochDay() else null,
        timesLeft = if (ends == Ends.After) timesText.toIntOrNull()?.coerceIn(1, 999) ?: 1 else null,
    )
    val first = built.firstOnOrAfter(anchor)
    val next = built.advance(first, first)?.first

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom repeat") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Every", style = MaterialTheme.typography.bodyLarge)
                    OutlinedTextField(
                        value = everyText,
                        onValueChange = { v -> everyText = v.filter { it.isDigit() }.take(3) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.width(72.dp),
                    )
                    Box {
                        Surface(onClick = { unitMenu = true }, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Row(Modifier.heightIn(min = 52.dp).padding(start = 14.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (every == 1) unit.one else unit.many, style = MaterialTheme.typography.bodyLarge)
                                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                            }
                        }
                        TickMenu(unitMenu, { unitMenu = false }) {
                            RepeatUnit.entries.forEach { u ->
                                MenuRow(if (every == 1) u.one else u.many, selected = u == unit, onClick = { unit = u; unitMenu = false })
                            }
                        }
                    }
                }
                AnimatedVisibility(unit == RepeatUnit.Week, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        DayOfWeek.entries.forEach { d ->
                            val on = d in days
                            Surface(
                                onClick = { days = if (on && days.size > 1) days - d else days + d },
                                shape = CircleShape,
                                color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(d.full().take(1), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
                Text("ENDS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column {
                    EndRow(ends == Ends.Never, { ends = Ends.Never }) { Text("Never") }
                    EndRow(ends == Ends.OnDate, { ends = Ends.OnDate }) {
                        Text("On")
                        Spacer(Modifier.width(10.dp))
                        TextButton(onClick = { ends = Ends.OnDate; pickUntil = true }) {
                            Text(until.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())))
                        }
                    }
                    EndRow(ends == Ends.After, { ends = Ends.After }) {
                        Text("After")
                        Spacer(Modifier.width(10.dp))
                        OutlinedTextField(
                            value = timesText,
                            onValueChange = { v -> timesText = v.filter { it.isDigit() }.take(3); ends = Ends.After },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.width(72.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("times")
                    }
                }
                Text(
                    built.describe(first) + ". " +
                        "First: " + formatDay(first, LocalDate.now()) +
                        (next?.let { ", then " + formatDay(it, LocalDate.now()) } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onDone(built) }) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (pickUntil) DateDialog(until, onDismiss = { pickUntil = false }) { until = it; pickUntil = false }
}

@Composable
private fun EndRow(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(end = 12.dp))
        content()
    }
}
