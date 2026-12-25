package com.thangkieu.tick.ui

import androidx.compose.ui.platform.LocalView
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.widthIn
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.thangkieu.tick.ai.AiStatus
import com.thangkieu.tick.ai.Suggestion
import com.thangkieu.tick.data.ListEntity
import com.thangkieu.tick.data.TaskEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class Stage { Thinking, Review }

private class Kept(val s: Suggestion, keep: Boolean = true) {
    var keep by mutableStateOf(keep)
}

/**
 * Opens after you let go of the mic on the home screen: reads what you said, then shows the tasks it found.
 * Untick any you don't want and tap OK to add the rest.
 */
@Composable
fun RambleScreen(vm: MainViewModel, lists: List<ListEntity>, heard: String, onClose: () -> Unit, onAdded: (Int) -> Unit) {
    val aiStatus by vm.aiStatus.collectAsState()
    val aiBytes by vm.aiDownloadBytes.collectAsState()
    var stage by remember { mutableStateOf(Stage.Thinking) }
    var usedAi by remember { mutableStateOf(false) }
    val found = remember { mutableStateListOf<Kept>() }

    LaunchedEffect(heard) {
        stage = Stage.Thinking
        vm.checkAi()
        val started = System.currentTimeMillis()
        val (items, ai) = vm.findTasks(heard)
        // Give the shimmer a moment so the change doesn't flash.
        val wait = 700 - (System.currentTimeMillis() - started)
        if (wait > 0) delay(wait)
        usedAi = ai
        found.clear()
        found.addAll(items.map { Kept(it) })
        stage = Stage.Review
    }

    fun addKept() {
        val names = lists.associateBy { it.name.lowercase() }
        val keep = found.filter { it.keep }.map { k ->
            TaskEntity(
                title = k.s.title,
                dueDate = k.s.dueDate?.toEpochDay(),
                dueMinute = k.s.dueMinute,
                remind = k.s.dueDate != null || k.s.dueMinute != null,
                listId = k.s.listName?.let { names[it.lowercase()]?.id },
                repeatRule = k.s.repeat?.encode(),
                priority = k.s.priority,
            )
        }
        if (keep.isEmpty()) return
        vm.addAll(keep)
        onAdded(keep.size)
    }

    BackHandler { onClose() }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close") }
            }
            AnimatedContent(
                targetState = stage,
                transitionSpec = { (fadeIn(tween(220)) togetherWith fadeOut(tween(150))) },
                modifier = Modifier.weight(1f),
                label = "rambleStage",
            ) { st ->
                when (st) {
                    Stage.Thinking -> ThinkingStage(aiStatus == AiStatus.Ready)
                    Stage.Review -> ReviewStage(
                        found = found,
                        usedAi = usedAi,
                        heard = heard,
                        lists = lists,
                        aiStatus = aiStatus,
                        aiBytes = aiBytes,
                        onDownload = { vm.downloadAi() },
                        onCancel = onClose,
                        onAdd = ::addKept,
                    )
                }
            }
        }
    }
}

/** The mic on the home screen. Hold it to talk; let go to see your tasks. */
@Composable
fun HoldMicButton(listening: Boolean, level: Float, onHoldStart: () -> Boolean, onHoldEnd: () -> Unit) {
    val held by animateFloatAsState(
        if (listening) 1.15f + level * 0.12f else 1f,
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "held",
    )
    val container by animateColorAsState(
        if (listening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondaryContainer, tween(200), label = "micColor",
    )
    val tint by animateColorAsState(
        if (listening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSecondaryContainer, tween(200), label = "micTint",
    )
    val start by rememberUpdatedState(onHoldStart)
    val end by rememberUpdatedState(onHoldEnd)
    val view = LocalView.current
    Box(
        Modifier
            .size(52.dp)
            .scale(held)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(container)
            .semantics { contentDescription = "Hold to talk and turn it into tasks" }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    if (start()) {
                        Haptics.start(view)
                        val pressed = System.currentTimeMillis()
                        tryAwaitRelease()
                        if (System.currentTimeMillis() - pressed < 400) Haptics.tooShort(view) else Haptics.release(view)
                        end()
                    }
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(TickIcons.Mic, contentDescription = null, tint = tint)
    }
}

/** Shows over the home screen while you hold the mic: rings that move with your voice and the words so far. */
@Composable
fun ListeningOverlay(heard: String, level: Float, finishing: Boolean, onDevice: Boolean) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val p by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "pulseProgress")
    val voice by animateFloatAsState(level, spring(stiffness = Spring.StiffnessMedium), label = "voice")
    val primary = MaterialTheme.colorScheme.primary
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 104.dp),
        ) {
            Column(
                Modifier.padding(20.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                PrivacyPill(onDevice)
                Canvas(Modifier.size(96.dp)) {
                    for (i in 0..2) {
                        val t = (p + i / 3f) % 1f
                        drawCircle(primary.copy(alpha = (1f - t) * 0.3f), radius = size.minDimension / 2 * (0.35f + t * 0.65f))
                    }
                    drawCircle(primary, radius = size.minDimension / 2 * (0.3f + voice * 0.12f))
                }
                Text(
                    if (finishing) "Getting your last words..." else "Listening. Let go when you're done.",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    heard.ifBlank { "Say everything on your mind, like \u201ccall the bank tomorrow and buy eggs\u201d" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (heard.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 5,
                )
            }
        }
    }
}

@Composable
fun PrivacyPill(onPhone: Boolean) {
    Row(
        Modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(TickIcons.Lock, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(
            if (onPhone) "Stays on your phone" else "Speech uses Google's service",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun AiCard(status: AiStatus, bytes: Long, onDownload: () -> Unit) {
    val (line, action) = when (status) {
        AiStatus.Checking -> "Checking what this phone can do..." to false
        AiStatus.Ready -> "Gemini Nano on this phone will sort your words into tasks." to false
        AiStatus.Downloadable -> "This phone can download Gemini Nano once for smarter results. Until then I use simple rules." to true
        AiStatus.Downloading -> (if (bytes > 0) "Downloading Gemini Nano: ${bytes / 1_000_000} MB so far" else "Downloading Gemini Nano...") to false
        AiStatus.Unavailable -> "This phone can't run Gemini Nano, so I use simple rules on the phone instead." to false
    }
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(TickIcons.Sparkle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(line, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
            if (action) TextButton(onClick = onDownload) { Text("Download") }
        }
    }
}

@Composable
private fun ThinkingStage(ai: Boolean) {
    val shimmer = rememberInfiniteTransition(label = "shimmer")
    val x by shimmer.animateFloat(-1f, 2f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "shimmerX")
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val light = MaterialTheme.colorScheme.primaryContainer
    Column(Modifier.fillMaxSize().padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Finding your tasks...", style = MaterialTheme.typography.headlineMedium)
        Text(
            if (ai) "Gemini Nano is reading it on your phone." else "Sorting it with simple rules on your phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        repeat(4) { i ->
            Box(
                Modifier
                    .fillMaxWidth(if (i % 2 == 0) 1f else 0.8f)
                    .height(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(base, light, base),
                            start = androidx.compose.ui.geometry.Offset(x * 1000f - 400f, 0f),
                            end = androidx.compose.ui.geometry.Offset(x * 1000f + 400f, 0f),
                        ),
                    ),
            )
        }
    }
}

@Composable
private fun ReviewStage(
    found: List<Kept>,
    usedAi: Boolean,
    heard: String,
    lists: List<ListEntity>,
    aiStatus: AiStatus,
    aiBytes: Long,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onAdd: () -> Unit,
) {
    val today = LocalDate.now()
    val count = found.count { it.keep }
    Column(Modifier.fillMaxSize()) {
        Text(
            when (found.size) { 0 -> "I couldn't find any tasks"; 1 -> "I found 1 task"; else -> "I found ${found.size} tasks" },
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            if (found.isEmpty()) "Hold the mic again and say each thing you need to do, like \"call the dentist tomorrow\"."
            else "Untick anything you don't want. You can change times and lists after adding." +
                if (usedAi) "" else " Sorted with simple rules, so check the wording.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
        )
        Text(
            "You said: \u201c$heard\u201d",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        if (aiStatus == AiStatus.Downloadable || aiStatus == AiStatus.Downloading) {
            AiCard(aiStatus, aiBytes, onDownload)
            Spacer(Modifier.height(12.dp))
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(found, key = { i, _ -> i }) { i, k ->
                val rise = remember { Animatable(0f) }
                LaunchedEffect(Unit) { delay(70L * i); rise.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)) }
                SuggestionRow(
                    k = k,
                    meta = listOfNotNull(
                        k.s.dueDate?.let { formatDay(it, today) + (k.s.dueMinute?.let { m -> ", " + formatMinute(m) } ?: "") } ?: "No date",
                        k.s.listName,
                    ).joinToString(" · "),
                    list = lists.firstOrNull { it.name.equals(k.s.listName, true) },
                    modifier = Modifier.graphicsLayer { alpha = rise.value; translationY = (1f - rise.value) * 32.dp.toPx() },
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(56.dp), shape = RoundedCornerShape(18.dp)) { Text("Cancel") }
            Button(onClick = onAdd, enabled = count > 0, modifier = Modifier.weight(1.4f).height(56.dp), shape = RoundedCornerShape(18.dp)) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (count == 1) "OK, add 1 task" else "OK, add $count tasks")
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SuggestionRow(k: Kept, meta: String, list: ListEntity?, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        onClick = { k.keep = !k.keep },
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = modifier.fillMaxWidth().graphicsLayer { alpha = if (k.keep) 1f else 0.55f },
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = k.keep, onCheckedChange = { k.keep = it })
            Column(Modifier.weight(1f)) {
                Text(k.s.title, style = MaterialTheme.typography.bodyLarge)
                // Same marks as a task in the list: list dot, day and time, then the repeat.
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (list != null) ListMark(list, Modifier.align(Alignment.CenterVertically))
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = ink, modifier = Modifier.align(Alignment.CenterVertically))
                    k.s.repeat?.let { r ->
                        Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(TickIcons.Repeat, contentDescription = "Repeats", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(r.short(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            if (k.s.priority > 0) PriorityFlag(k.s.priority, Modifier.padding(horizontal = 8.dp), size = 16.dp)
        }
    }
}

