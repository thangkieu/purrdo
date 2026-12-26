package com.thangkieu.tick.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.thangkieu.tick.data.SubtaskEntity
import kotlinx.coroutines.delay

/** The subtasks on the task page: each one can be ticked, reworded or removed, and new ones are typed at the end. */
@Composable
fun SubtasksPart(
    subtasks: List<SubtaskEntity>,
    /** The new subtask being typed. State, so Next reads the last letter even when both arrive at once. */
    typing: MutableState<String>,
    onAdd: (List<String>) -> Unit,
    onRename: (SubtaskEntity, String) -> Unit,
    onTick: (SubtaskEntity) -> Unit,
    onDelete: (SubtaskEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().animateContentSize()) {
        if (subtasks.isNotEmpty()) {
            Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Subtasks", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${subtasks.count { it.done }} of ${subtasks.size} done", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
        subtasks.forEach { s -> key(s.id) { SubtaskRow(s, { onRename(s, it) }, { onTick(s) }, { onDelete(s) }) } }

        val style = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface)
        Row(Modifier.heightIn(min = 52.dp).padding(start = 20.dp, end = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            BasicTextField(
                value = typing.value,
                // Enter adds the subtask and leaves the cursor here for the next one. Pasted lines become one subtask each.
                onValueChange = { text ->
                    if ('\n' !in text) typing.value = text
                    else {
                        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
                        if (lines.isNotEmpty()) onAdd(lines)
                        typing.value = ""
                    }
                },
                textStyle = style,
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = {
                    if (typing.value.isNotBlank()) onAdd(listOf(typing.value.trim()))
                    typing.value = ""
                }),
                modifier = Modifier.weight(1f).padding(vertical = 14.dp).semantics { contentDescription = "Add a subtask" },
                decorationBox = { inner ->
                    Box {
                        if (typing.value.isEmpty()) Text("Add a subtask", style = style.copy(color = scheme.onSurfaceVariant))
                        inner()
                    }
                },
            )
        }
    }
}

@Composable
private fun SubtaskRow(subtask: SubtaskEntity, onRename: (String) -> Unit, onTick: () -> Unit, onDelete: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    var text by remember { mutableStateOf(subtask.title) }
    var focused by remember { mutableStateOf(false) }
    // The words as last read or saved. Only when the field differs from them did you change something.
    var saved by remember { mutableStateOf(subtask.title) }
    val rename by rememberUpdatedState(onRename)
    fun save() {
        val title = text.trim()
        if (title.isNotEmpty() && title != saved) {
            saved = title
            rename(title)
        }
    }
    // Another phone may have reworded it. Show that, unless you're changing the words yourself.
    LaunchedEffect(subtask.title) {
        if (text == saved) text = subtask.title
        saved = subtask.title
    }
    LaunchedEffect(text) { delay(350); save() }
    DisposableEffect(Unit) { onDispose { save() } }

    Row(Modifier.heightIn(min = 48.dp).padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) {
            CheckCircle(checked = subtask.done, onToggle = onTick, label = subtask.title, size = 22.dp, modifier = Modifier.requiredSize(44.dp))
        }
        Spacer(Modifier.width(12.dp))
        BasicTextField(
            value = text,
            onValueChange = { text = it.replace('\n', ' ') },
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = if (subtask.done) scheme.onSurfaceVariant else scheme.onSurface,
                textDecoration = if (subtask.done) TextDecoration.LineThrough else null,
            ),
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 11.dp)
                .semantics { customActions = listOf(CustomAccessibilityAction("Remove subtask") { onDelete(); true }) }
                .onFocusChanged {
                    // Leaving it empty keeps the old words; the cross is what removes it.
                    if (focused && !it.isFocused) { if (text.isBlank()) text = saved else save() }
                    focused = it.isFocused
                },
        )
        // The cross shows only on the subtask you're in, so the list stays quiet.
        if (focused) IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Close, contentDescription = "Remove subtask ${subtask.title}", modifier = Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
        }
    }
}
