package com.thangkieu.tick.ui

import com.thangkieu.tick.platform.animationsRemoved
import com.thangkieu.tick.platform.Device
import com.thangkieu.tick.platform.rememberHaptics
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/** How long the button rests on the plus and on the mic, and how long a turn between them takes, in milliseconds. */
private const val PLUS_REST = 4500L
private const val MIC_REST = 3000L
private const val TURN = 900

/** What the add button needs to know about talking. */
class MicState(
    val listening: Boolean,
    val level: Float,
    /** Answers whether it is now listening. */
    val onHoldStart: () -> Boolean,
    val onHoldEnd: () -> Unit,
)

/**
 * One button for both ways to add: tap it to type a task, hold it to talk. The plus turns into a mic
 * and back, slowly and for as long as Purrdo is on screen, so you know both are there. Where you can't talk, it stays a plus.
 */
@Composable
fun AddButton(mic: MicState, onNewTask: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val still = animationsRemoved()
    val haptics = rememberHaptics()
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val tap by rememberUpdatedState(onNewTask)
    val state by rememberUpdatedState(mic)

    var hint by remember { mutableStateOf(false) }
    // The picture stays as it is under a finger.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(mic.listening, pressed, still, lifecycle) {
        if (mic.listening || pressed) return@LaunchedEffect
        if (still || !Device.canTalk) { hint = false; return@LaunchedEffect }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(if (hint) MIC_REST else PLUS_REST)
                hint = !hint
            }
        }
    }

    // 0 = the plus on a circle, 1 = the mic on a wavy one. Picture, shape and colour all follow it.
    val turn by animateFloatAsState(
        if (mic.listening || hint) 1f else 0f,
        if (mic.listening) snap() else tween(TURN, easing = FastOutSlowInEasing),
        label = "addTurn",
    )
    val held by animateFloatAsState(
        if (mic.listening) 1.1f + mic.level * 0.12f else 1f,
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "held",
    )
    val micFill by animateColorAsState(if (mic.listening) scheme.error else scheme.primary, tween(200), label = "micColor")
    val micInk by animateColorAsState(if (mic.listening) scheme.onError else scheme.onPrimary, tween(200), label = "micTint")
    val addFill = Brush.linearGradient(listOf(scheme.primary, scheme.primary.deeper()), Offset.Zero, Offset.Infinite)

    Box(
        modifier
            .size(62.dp)
            .pressScale(press, 0.9f)
            .graphicsLayer { scaleX = held; scaleY = held }
            .drawBehind {
                val shape = wavyCircle(center, size.minDimension / 2, turn)
                if (turn < 1f) drawPath(shape, addFill)
                if (turn > 0f) drawPath(shape, micFill, alpha = turn)
            }
            .clip(CircleShape)
            .indication(press, ripple())
            .semantics {
                role = Role.Button
                contentDescription = if (Device.canTalk) "New task. Hold to talk" else "New task"
                onClick(label = "Add a task") { tap(); true }
            }
            .onKeyEvent {
                val enter = it.key == Key.Enter || it.key == Key.NumPadEnter || it.key == Key.DirectionCenter
                if (enter && it.type == KeyEventType.KeyUp) tap()
                enter
            }
            .focusable(interactionSource = press)
            .pointerInput(Unit) {
                var talkingSince = 0L
                detectTapGestures(
                    onPress = { at ->
                        talkingSince = 0L
                        val down = PressInteraction.Press(at)
                        press.emit(down)
                        try {
                            tryAwaitRelease()
                        } finally {
                            press.tryEmit(PressInteraction.Release(down))
                            if (talkingSince != 0L) {
                                if (System.currentTimeMillis() - talkingSince < 400) haptics.tooShort() else haptics.release()
                                state.onHoldEnd()
                            }
                        }
                    },
                    onLongPress = {
                        if (state.onHoldStart()) {
                            talkingSince = System.currentTimeMillis()
                            haptics.start()
                        }
                    },
                    onTap = { tap() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        // The plus spins out in the first half of the turn, the mic spins in during the second.
        Icon(
            Icons.Filled.Add,
            contentDescription = null,
            tint = scheme.onPrimary,
            modifier = Modifier.size(28.dp).graphicsLayer { alpha = ((0.5f - turn) / 0.2f).coerceIn(0f, 1f); rotationZ = turn * 180f },
        )
        Icon(
            TickIcons.Mic,
            contentDescription = null,
            tint = micInk,
            modifier = Modifier.size(26.dp).graphicsLayer { alpha = ((turn - 0.5f) / 0.2f).coerceIn(0f, 1f); rotationZ = (turn - 1f) * 180f },
        )
    }
}

/** A circle at [wave] 0 that grows eight soft lobes at 1, turning by one lobe on the way. Never wider than [radius]. */
private fun wavyCircle(center: Offset, radius: Float, wave: Float): Path {
    val lobes = 8
    val steps = 144
    return Path().apply {
        for (i in 0 until steps) {
            val a = 2f * PI.toFloat() * i / steps
            val r = radius * (1f - wave * 0.04f * (1f - cos(lobes * a - wave * 2f * PI.toFloat())))
            val x = center.x + r * cos(a)
            val y = center.y + r * sin(a)
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}
