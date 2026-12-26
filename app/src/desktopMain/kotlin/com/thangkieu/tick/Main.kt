package com.thangkieu.tick

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.thangkieu.tick.platform.AppContext
import com.thangkieu.tick.platform.BackStack
import com.thangkieu.tick.platform.DesktopApp
import com.thangkieu.tick.platform.Hanken
import com.thangkieu.tick.platform.LocalAppContext
import com.thangkieu.tick.platform.onMac
import com.thangkieu.tick.ui.Launch
import com.thangkieu.tick.ui.MainViewModel
import com.thangkieu.tick.ui.TickRoot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.awt.Dimension

fun main() {
    val app = DesktopApp.standard()
    application {
        val vm = remember { MainViewModel(app) }
        var launch by remember { mutableStateOf<Launch?>(null) }
        Window(
            onCloseRequest = ::exitApplication,
            title = "Purrdo",
            state = rememberWindowState(width = 440.dp, height = 860.dp),
            onKeyEvent = { it.type == KeyEventType.KeyDown && it.key == Key.Escape && BackStack.back() },
        ) {
            LaunchedEffect(Unit) { window.minimumSize = Dimension(380, 560) }
            MenuBar {
                Menu("Task") {
                    Item("New task", shortcut = KeyShortcut(Key.N, meta = onMac, ctrl = !onMac)) { launch = Launch.NewTask }
                }
            }
            App(app, vm, launch) { launch = null }
        }
    }
}

@Composable
internal fun App(app: AppContext, vm: MainViewModel, launch: Launch? = null, onLaunchHandled: () -> Unit = {}) {
    CompositionLocalProvider(LocalAppContext provides app) {
        Box(Modifier.fillMaxSize()) {
            TickRoot(vm = vm, launch = launch, onLaunchHandled = onLaunchHandled)
            Messages(app, Modifier.align(Alignment.BottomCenter).padding(24.dp))
        }
    }
}

/** Shows the short messages a phone shows as toasts. */
@Composable
private fun Messages(app: AppContext, modifier: Modifier) {
    var text by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(app) {
        app.messages.collectLatest {
            text = it
            shown = true
            delay(3_500)
            shown = false
        }
    }
    AnimatedVisibility(shown, modifier, enter = fadeIn(), exit = fadeOut()) {
        Surface(color = Color(0xF0202B30), contentColor = Color.White, shape = RoundedCornerShape(20.dp), shadowElevation = 6.dp) {
            Text(text, fontFamily = Hanken, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
        }
    }
}
