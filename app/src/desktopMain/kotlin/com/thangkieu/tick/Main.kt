package com.thangkieu.tick

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.MenuBar
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberTrayState
import androidx.compose.ui.window.rememberWindowState
import com.thangkieu.tick.platform.AppContext
import com.thangkieu.tick.platform.BackStack
import com.thangkieu.tick.platform.DesktopApp
import com.thangkieu.tick.platform.Hanken
import com.thangkieu.tick.platform.LocalAppContext
import com.thangkieu.tick.platform.LocalTitleBar
import com.thangkieu.tick.platform.trueWeight
import com.thangkieu.tick.platform.onMac
import com.thangkieu.tick.data.SettingsStore
import com.thangkieu.tick.reminders.Reminders
import com.thangkieu.tick.reminders.SNOOZE_MINUTES
import com.thangkieu.tick.reminders.WakeUps
import com.thangkieu.tick.reminders.reminderText
import com.thangkieu.tick.ui.Launch
import com.thangkieu.tick.ui.MainViewModel
import com.thangkieu.tick.ui.TickRoot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.runBlocking
import java.awt.Desktop
import java.awt.Dimension
import java.awt.desktop.AppForegroundEvent
import java.awt.desktop.AppForegroundListener
import java.awt.desktop.AppReopenedListener

fun main(args: Array<String>) {
    val forReminder = WakeUps.FOR_REMINDER in args
    // Lets macOS draw the menu bar icon black or white to suit the menu bar.
    System.setProperty("apple.awt.enableTemplateImages", "true")
    val app = DesktopApp.standard()
    application {
        val vm = remember { MainViewModel(app) }
        var launch by remember { mutableStateOf<Launch?>(null) }
        var open by remember { mutableStateOf(!(forReminder && isTraySupported)) }
        // Counts the times Purrdo was asked to come to the front.
        var asked by remember { mutableIntStateOf(0) }
        val windowState = rememberWindowState(width = 440.dp, height = 860.dp)
        val tray = rememberTrayState()
        fun show() {
            open = true
            windowState.isMinimized = false
            asked++
        }
        fun newTask() {
            show()
            launch = Launch.NewTask
        }

        fun quit() {
            // The last second's changes may not be written down yet.
            runBlocking { WakeUps.keep(app, Reminders.waiting(), SettingsStore(app).current().ringAfterQuit) }
            exitApplication()
        }

        LaunchedEffect(Unit) {
            Reminders.run(app, forReminder) { tray.sendNotification(Notification(it.title, reminderText(it), Notification.Type.None)) }
        }
        if (onMac) DisposableEffect(Unit) {
            val desktop = Desktop.getDesktop()
            val reopened = AppReopenedListener { show() }
            // Clicking a notification only brings Purrdo forward, so its window has to follow.
            val forward = object : AppForegroundListener {
                override fun appRaisedToForeground(e: AppForegroundEvent) {
                    if (!open && Reminders.ringing.value.isNotEmpty()) show()
                }

                override fun appMovedToBackground(e: AppForegroundEvent) {}
            }
            desktop.addAppEventListener(reopened)
            desktop.addAppEventListener(forward)
            desktop.setQuitHandler { _, answer ->
                answer.cancelQuit()
                quit()
            }
            onDispose {
                desktop.removeAppEventListener(reopened)
                desktop.removeAppEventListener(forward)
                desktop.setQuitHandler(null)
            }
        }
        if (isTraySupported) {
            Tray(icon = rememberVectorPainter(MenuBarIcon), state = tray, tooltip = "Purrdo", onAction = ::show) {
                Item("Open Purrdo", onClick = ::show)
                Item("New task", onClick = ::newTask)
                Separator()
                Item("Quit Purrdo", onClick = ::quit)
            }
        }
        Window(
            // Reminders ring only while Purrdo runs, so closing the window leaves it in the menu bar.
            onCloseRequest = { if (isTraySupported) open = false else exitApplication() },
            visible = open,
            title = "Purrdo",
            state = windowState,
            onKeyEvent = { it.type == KeyEventType.KeyDown && it.key == Key.Escape && BackStack.back() },
        ) {
            // On a Mac the photo runs up behind the window's three buttons, except in full screen, where they hide.
            val titleBar = if (onMac && windowState.placement != WindowPlacement.Fullscreen) TITLE_BAR else 0.dp
            LaunchedEffect(Unit) {
                window.minimumSize = Dimension(380, 560)
                if (onMac) window.rootPane.run {
                    putClientProperty("apple.awt.fullWindowContent", true)
                    putClientProperty("apple.awt.transparentTitleBar", true)
                    putClientProperty("apple.awt.windowTitleVisible", false)
                }
            }
            LaunchedEffect(asked) {
                if (asked == 0) return@LaunchedEffect
                if (onMac) Desktop.getDesktop().requestForeground(true)
                window.toFront()
            }
            MenuBar {
                Menu("Task") {
                    Item("New task", shortcut = KeyShortcut(Key.N, meta = onMac, ctrl = !onMac), onClick = ::newTask)
                }
                Menu("Window") {
                    Item("Close window", shortcut = KeyShortcut(Key.W, meta = onMac, ctrl = !onMac)) {
                        if (isTraySupported) open = false else exitApplication()
                    }
                }
            }
            App(app, vm, launch, titleBar, onOpenTask = { launch = Launch.OpenTask(it) }) { launch = null }
        }
    }
}

/** The height macOS gives a title bar. */
private val TITLE_BAR = 28.dp

/** The tick the phone app shows in its status bar. */
private val MenuBarIcon: ImageVector by lazy {
    ImageVector.Builder(defaultWidth = 22.dp, defaultHeight = 22.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            addPathNodes("M12,2A10,10 0,1 0,22 12A10,10 0,0 0,12 2ZM10.6,16.6 L6.4,12.4 7.8,11 10.6,13.8 16.2,8.2 17.6,9.6Z"),
            pathFillType = PathFillType.EvenOdd,
            fill = SolidColor(Color.Black),
        )
        .build()
}

@Composable
internal fun App(app: AppContext, vm: MainViewModel, launch: Launch? = null, titleBar: Dp = 0.dp, onOpenTask: (Long) -> Unit = {}, onLaunchHandled: () -> Unit = {}) {
    CompositionLocalProvider(LocalAppContext provides app, LocalTitleBar provides titleBar, LocalTextStyle provides TextStyle.Default.trueWeight()) {
        Box(Modifier.fillMaxSize()) {
            TickRoot(vm = vm, launch = launch, onLaunchHandled = onLaunchHandled)
            RangCard(vm, onOpenTask, Modifier.align(Alignment.TopCenter).padding(16.dp).padding(top = titleBar))
            Messages(app, Modifier.align(Alignment.BottomCenter).padding(24.dp))
            // This strip moves the window. Without this, holding it would also count as holding the photo.
            Box(Modifier.fillMaxWidth().height(titleBar).pointerInput(Unit) { detectTapGestures {} })
        }
    }
}

/** The newest reminder that rang, with the same answers the phone's notification has. */
@Composable
private fun RangCard(vm: MainViewModel, onOpenTask: (Long) -> Unit, modifier: Modifier) {
    val ringing by Reminders.ringing.collectAsState()
    val task = ringing.lastOrNull() ?: return
    Surface(modifier.widthIn(max = 420.dp), color = Color(0xFF202B30), contentColor = Color.White, shape = RoundedCornerShape(20.dp), shadowElevation = 8.dp) {
        Column(Modifier.padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)) {
            Text(task.title, fontFamily = Hanken, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(reminderText(task), fontFamily = Hanken, fontSize = 13.sp, color = Color.White.copy(alpha = 0.8f))
            // Lines the first answer up with the text above it.
            Row(Modifier.offset(x = (-10).dp)) {
                RangAnswer("Mark done") { vm.setDone(task.id, true) }
                RangAnswer("Snooze $SNOOZE_MINUTES min") { Reminders.snooze(task.id) }
                RangAnswer("Open") { Reminders.dismiss(task.id); onOpenTask(task.id) }
                RangAnswer("Close") { Reminders.dismiss(task.id) }
            }
        }
    }
}

@Composable
private fun RangAnswer(text: String, onClick: () -> Unit) {
    TextButton(onClick, contentPadding = PaddingValues(horizontal = 10.dp), colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) {
        Text(text, fontFamily = Hanken, fontSize = 13.sp, maxLines = 1)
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
