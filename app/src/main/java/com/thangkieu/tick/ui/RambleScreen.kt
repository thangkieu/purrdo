package com.thangkieu.tick.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

private enum class Stage { Input, Thinking, Review }

private class Kept(val s: Suggestion, keep: Boolean = true) {
    var keep by mutableStateOf(keep)
}

/** Talk or type everything on your mind, then turn it into tasks. */
@Composable
fun RambleScreen(vm: MainViewModel, lists: List<ListEntity>, onClose: () -> Unit, onAdded: (Int) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val aiStatus by vm.aiStatus.collectAsState()
    val aiBytes by vm.aiDownloadBytes.collectAsState()
    var stage by remember { mutableStateOf(Stage.Input) }
    var text by remember { mutableStateOf("") }
    var usedAi by remember { mutableStateOf(false) }
    val found = remember { mutableStateListOf<Kept>() }
    var speechNote by remember { mutableStateOf<String?>(null) }
    var waitingFinal by remember { mutableStateOf(false) }
    var pressedAt by remember { mutableStateOf(0L) }

    LaunchedEffect(Unit) { vm.checkAi() }

    val speech = remember { Speech(context) }
    DisposableEffect(Unit) { onDispose { speech.release() } }
    speech.onText = { text = it }
    speech.onProblem = { speechNote = it }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        speechNote = if (granted) "Ready. Hold the button while you talk." else "Allow the microphone in settings to talk. You can still type."
    }

    fun makeTasks() {
        speech.stop()
        stage = Stage.Thinking
        scope.launch {
            val started = System.currentTimeMillis()
            val (items, ai) = vm.findTasks(text)
            // Give the shimmer a moment so the change doesn't flash.
            val wait = 700 - (System.currentTimeMillis() - started)
            if (wait > 0) delay(wait)
            usedAi = ai
            found.clear()
            found.addAll(items.map { Kept(it) })
            stage = Stage.Review
        }
    }

    fun finishHold() {
        if (!waitingFinal) return
        waitingFinal = false
        if (text.isNotBlank()) makeTasks() else speechNote = "I didn't catch anything. Hold the button while you talk."
    }
    speech.onFinal = { finishHold() }

    /** Press and hold to talk. Returns false if the microphone isn't allowed yet. */
    fun holdStart(): Boolean {
        speechNote = null
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permission.launch(Manifest.permission.RECORD_AUDIO)
            return false
        }
        pressedAt = System.currentTimeMillis()
        speech.start(text)
        return true
    }

    /** Let go: wait a moment for the last words, then turn them into tasks. */
    fun holdEnd() {
        if (!speech.listening) return
        if (System.currentTimeMillis() - pressedAt < 400) {
            speech.release()
            speechNote = "Hold the button while you talk, then let go."
            return
        }
        waitingFinal = true
        speech.stop()
        scope.launch { delay(2000); finishHold() }
    }

    fun addKept() {
        val names = lists.associateBy { it.name.lowercase() }
        val keep = found.filter { it.keep }.map { k ->
            TaskEntity(
                title = k.s.title,
                dueDate = k.s.dueDate?.toEpochDay(),
                dueMinute = k.s.dueMinute,
                remind = k.s.dueMinute != null,
                listId = k.s.listName?.let { names[it.lowercase()]?.id },
            )
        }
        if (keep.isEmpty()) return
        vm.addAll(keep)
        onAdded(keep.size)
    }

    BackHandler {
        when (stage) {
            Stage.Review -> stage = Stage.Input
            else -> onClose()
        }
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { speech.stop(); onClose() }) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                Spacer(Modifier.weight(1f))
                PrivacyPill(speech.onDevice || !speech.listeningEverStarted)
            }
            AnimatedContent(
                targetState = stage,
                transitionSpec = { (fadeIn(tween(220)) togetherWith fadeOut(tween(150))) },
                modifier = Modifier.weight(1f),
                label = "rambleStage",
            ) { st ->
                when (st) {
                    Stage.Input -> InputStage(
                        text = text,
                        onText = { text = it },
                        listening = speech.listening,
                        level = speech.level,
                        aiStatus = aiStatus,
                        aiBytes = aiBytes,
                        note = speechNote,
                        waiting = waitingFinal,
                        onHoldStart = ::holdStart,
                        onHoldEnd = ::holdEnd,
                        onDownload = { vm.downloadAi() },
                        onMake = ::makeTasks,
                    )
                    Stage.Thinking -> ThinkingStage(aiStatus == AiStatus.Ready)
                    Stage.Review -> ReviewStage(
                        found = found,
                        usedAi = usedAi,
                        lists = lists,
                        onStartOver = { found.clear(); stage = Stage.Input },
                        onAdd = ::addKept,
                    )
                }
            }
        }
    }
}

@Composable
private fun PrivacyPill(onPhone: Boolean) {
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
private fun InputStage(
    text: String,
    onText: (String) -> Unit,
    listening: Boolean,
    level: Float,
    aiStatus: AiStatus,
    aiBytes: Long,
    note: String?,
    waiting: Boolean,
    onHoldStart: () -> Boolean,
    onHoldEnd: () -> Unit,
    onDownload: () -> Unit,
    onMake: () -> Unit,
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Ramble", style = MaterialTheme.typography.displaySmall)
        Text(
            "Hold the button and say everything on your mind. Let go and I'll pull out the tasks.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AiCard(aiStatus, aiBytes, onDownload)
        OutlinedTextField(
            value = text,
            onValueChange = onText,
            placeholder = { Text("Tomorrow I need to call the bank, pick up eggs and rice, and send Mum the photos...") },
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(20.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            MicButton(listening, level, onHoldStart, onHoldEnd)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        waiting -> "Getting your last words..."
                        listening -> "Listening..."
                        else -> "Hold to talk"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    if (listening) "Let go when you're done" else "Or type, then Make tasks",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!listening && !waiting) {
                TextButton(onClick = onMake, enabled = text.isNotBlank()) {
                    Icon(TickIcons.Sparkle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Make tasks")
                }
            }
        }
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
private fun MicButton(listening: Boolean, level: Float, onHoldStart: () -> Boolean, onHoldEnd: () -> Unit) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val p by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "pulseProgress")
    // Grows while held, and breathes with your voice.
    val held by animateFloatAsState(if (listening) 1.12f + level * 0.15f else 1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium), label = "held")
    val primary = MaterialTheme.colorScheme.primary
    val container by animateColorAsState(
        if (listening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, tween(200), label = "micColor",
    )
    val onContainer = if (listening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
    val start by rememberUpdatedState(onHoldStart)
    val end by rememberUpdatedState(onHoldEnd)
    Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
        if (listening) {
            Canvas(Modifier.size(84.dp)) {
                for (i in 0..1) {
                    val t = (p + i * 0.5f) % 1f
                    drawCircle(primary.copy(alpha = (1f - t) * 0.35f), radius = size.minDimension / 2 * (0.7f + t * 0.3f))
                }
            }
        }
        Box(
            Modifier
                .size(64.dp)
                .scale(held)
                .clip(CircleShape)
                .background(container)
                .semantics { contentDescription = "Hold to talk" }
                .pointerInput(Unit) {
                    detectTapGestures(onPress = {
                        if (start()) {
                            tryAwaitRelease()
                            end()
                        }
                    })
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(TickIcons.Mic, contentDescription = null, tint = onContainer)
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
private fun ReviewStage(found: List<Kept>, usedAi: Boolean, lists: List<ListEntity>, onStartOver: () -> Unit, onAdd: () -> Unit) {
    val today = LocalDate.now()
    val count = found.count { it.keep }
    Column(Modifier.fillMaxSize()) {
        Text(
            when (found.size) { 0 -> "I couldn't find any tasks"; 1 -> "I found 1 task"; else -> "I found ${found.size} tasks" },
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            if (found.isEmpty()) "Try saying each thing you need to do, like \"call the dentist tomorrow\"."
            else "Untick anything you don't want. You can change times and lists after adding." +
                if (usedAi) "" else " Sorted with simple rules, so check the wording.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )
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
                    dot = lists.firstOrNull { it.name.equals(k.s.listName, true) }?.color,
                    modifier = Modifier.graphicsLayer { alpha = rise.value; translationY = (1f - rise.value) * 32.dp.toPx() },
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onStartOver, modifier = Modifier.weight(1f).height(56.dp), shape = RoundedCornerShape(18.dp)) { Text("Start over") }
            Button(onClick = onAdd, enabled = count > 0, modifier = Modifier.weight(1.4f).height(56.dp), shape = RoundedCornerShape(18.dp)) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (count == 1) "OK, add 1 task" else "OK, add $count tasks")
            }
        }
    }
}

@Composable
private fun SuggestionRow(k: Kept, meta: String, dot: Int?, modifier: Modifier = Modifier) {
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (dot != null) ListDot(dot)
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * Wraps Android's speech recogniser. It prefers the on-phone recogniser, keeps listening across pauses,
 * and adds each finished sentence to what was already in the box.
 */
private class Speech(private val context: Context) {
    var listening by mutableStateOf(false)
        private set
    var level by mutableStateOf(0f)
        private set
    var onDevice by mutableStateOf(false)
        private set
    var listeningEverStarted by mutableStateOf(false)
        private set
    var onText: (String) -> Unit = {}
    var onProblem: (String) -> Unit = {}
    /** Called once the last words are in after [stop]. */
    var onFinal: () -> Unit = {}

    private var recognizer: SpeechRecognizer? = null
    private var base = ""

    private fun create(): SpeechRecognizer? {
        recognizer?.let { return it }
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            onDevice = true
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else if (SpeechRecognizer.isRecognitionAvailable(context)) {
            onDevice = false
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
        r?.setRecognitionListener(listener)
        recognizer = r
        return r
    }

    private fun join(a: String, b: String) = listOf(a.trim(), b.trim()).filter { it.isNotEmpty() }.joinToString(" ")

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) { level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() { level = 0f }
        override fun onError(error: Int) {
            if (!listening) { onFinal(); return }
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> listenAgain()
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> { stop(); onProblem("Allow the microphone in settings to talk.") }
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    { stop(); onProblem("Speech needs a connection on this phone right now. You can still type.") }
                else -> { stop(); onProblem("The microphone stopped. Tap to try again, or type.") }
            }
        }
        override fun onResults(results: Bundle?) {
            val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            base = join(base, best)
            onText(base)
            if (listening) listenAgain() else onFinal()
        }
        override fun onPartialResults(partialResults: Bundle?) {
            val part = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (part.isNotBlank()) onText(join(base, part))
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun intent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)

    fun start(current: String) {
        val r = create()
        if (r == null) {
            onProblem("This phone has no speech recogniser. You can still type.")
            return
        }
        base = current
        listening = true
        listeningEverStarted = true
        r.startListening(intent())
    }

    private fun listenAgain() {
        recognizer?.cancel()
        recognizer?.startListening(intent())
    }

    fun stop() {
        if (!listening) return
        listening = false
        level = 0f
        recognizer?.stopListening()
    }

    fun release() {
        listening = false
        recognizer?.destroy()
        recognizer = null
    }
}
