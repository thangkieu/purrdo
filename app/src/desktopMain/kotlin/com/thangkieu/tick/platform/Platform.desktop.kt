package com.thangkieu.tick.platform

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.flow.MutableSharedFlow
import java.io.File
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.concurrent.TimeUnit

actual abstract class AppContext {
    /** Everything Purrdo keeps on this computer. */
    abstract val folder: File

    /** Short messages waiting to be shown by the window. */
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** Two stores on one file would lose changes, so there is only this one. */
    internal val settings: DataStore<Preferences> by lazy { PreferenceDataStoreFactory.create { File(folder, "settings.preferences_pb") } }
}

class DesktopApp(override val folder: File) : AppContext() {
    init {
        folder.mkdirs()
    }

    companion object {
        fun standard() = DesktopApp(System.getProperty("purrdo.folder")?.let(::File) ?: usualFolder())

        private fun usualFolder(): File {
            val home = System.getProperty("user.home")
            return if (onMac) File(home, "Library/Application Support/Purrdo") else File(home, ".local/share/Purrdo")
        }
    }
}

internal val onMac = System.getProperty("os.name").startsWith("Mac")

private val localApp = staticCompositionLocalOf<AppContext> { error("No app") }
actual val LocalAppContext: ProvidableCompositionLocal<AppContext> get() = localApp

actual val AppContext.whole: AppContext get() = this

actual val AppContext.filesFolder: File get() = folder
actual val AppContext.cacheFolder: File get() = File(folder, "cache").apply { mkdirs() }
actual val AppContext.localFolder: File get() = folder

actual object Device {
    actual val name = "Mac"
    actual val isPhone = false
    actual val canTalk = false
    actual val canPlayVideo = false
    actual val canShake = false
    actual val hasWallpaperColours = false
}

actual fun AppContext.uses24Hours(): Boolean =
    (DateFormat.getTimeInstance(DateFormat.SHORT) as? SimpleDateFormat)?.toPattern()?.contains('H') ?: false

actual suspend fun refreshWidgets(context: AppContext) {}

actual fun toastNow(context: AppContext, text: String) {
    context.messages.tryEmit(text)
}

@Composable
actual fun screenSize(): DpSize {
    val size = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) { DpSize(size.width.toDp(), size.height.toDp()) }
}

/** How much of the window's top the photo shares with the window's three buttons. */
internal val LocalTitleBar = staticCompositionLocalOf { 0.dp }

@get:Composable
actual val topStrip: WindowInsets get() = WindowInsets(top = LocalTitleBar.current)

/** What Escape goes back to, the newest last. */
internal object BackStack {
    class Entry(val isOn: () -> Boolean, val onBack: () -> Unit)

    val entries = mutableListOf<Entry>()

    /** Goes back once. False when there is nothing to go back from. */
    fun back(): Boolean {
        val top = entries.lastOrNull { it.isOn() } ?: return false
        top.onBack()
        return true
    }
}

@Composable
actual fun BackHandler(enabled: Boolean, onBack: () -> Unit) {
    val on by rememberUpdatedState(enabled)
    val back by rememberUpdatedState(onBack)
    val entry = remember { BackStack.Entry({ on }, { back() }) }
    DisposableEffect(entry) {
        BackStack.entries += entry
        onDispose { BackStack.entries -= entry }
    }
}

@Composable
actual fun keyboardShown(): Boolean = false

/** The Mac's "Reduce motion", as it was when Purrdo opened. */
private val reduceMotion: Boolean by lazy {
    onMac && runCatching {
        val p = ProcessBuilder("/usr/bin/defaults", "read", "com.apple.Accessibility", "ReduceMotionEnabled").redirectErrorStream(true).start()
        p.waitFor(2, TimeUnit.SECONDS) && p.inputStream.readBytes().decodeToString().trim() == "1"
    }.getOrDefault(false)
}

@Composable
actual fun animationsRemoved(): Boolean = reduceMotion

private object NoHaptics : Haptics {
    override fun start() {}
    override fun release() {}
    override fun tooShort() {}
}

@Composable
actual fun rememberHaptics(): Haptics = NoHaptics

@Composable
actual fun OnShake(onShake: () -> Unit) {}
