package com.thangkieu.tick.platform

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.ui.unit.DpSize
import java.io.File

/** The app itself, for reaching its files and the device: Android's Context on a phone. */
expect abstract class AppContext

expect val LocalAppContext: ProvidableCompositionLocal<AppContext>

/** The one that lasts as long as the app does. */
expect val AppContext.whole: AppContext

/** Where the app keeps its files, and where it keeps the ones that must not end up on another device. */
expect val AppContext.filesFolder: File

/** For files that are only needed for a moment. */
expect val AppContext.cacheFolder: File
expect val AppContext.localFolder: File

/** What Purrdo runs on, for the places where it says or does something else there. */
expect object Device {
    /** "phone" or "Mac". */
    val name: String
    val isPhone: Boolean

    /** Whether you can hold the add button and talk. */
    val canTalk: Boolean

    /** Whether the cover can be a video. */
    val canPlayVideo: Boolean

    /** Whether a shake can be felt. */
    val canShake: Boolean

    /** Whether the app's colours can come from the wallpaper. */
    val hasWallpaperColours: Boolean
}

expect fun AppContext.uses24Hours(): Boolean

/** Redraws the home screen widgets, where there are any. */
expect suspend fun refreshWidgets(context: AppContext)

/** A short message that goes away by itself. */
expect fun toastNow(context: AppContext, text: String)

/** The size of the screen, or of the window on a computer. */
@Composable
expect fun screenSize(): DpSize

/** The strip along the top that the system draws on: the status bar on a phone, the window's three buttons on a Mac. */
@get:Composable
expect val topStrip: WindowInsets

/** Runs [onBack] when you go back: the back gesture on a phone, Escape on a computer. The newest one that is on wins. */
@Composable
expect fun BackHandler(enabled: Boolean = true, onBack: () -> Unit)

/** Whether an on-screen keyboard covers part of the app. */
@Composable
expect fun keyboardShown(): Boolean

/** True when the device is set to show as little motion as possible. */
@Composable
expect fun animationsRemoved(): Boolean

/** Small vibrations for hold to talk, where the device has them. */
interface Haptics {
    /** A firm double pulse when the mic starts listening. */
    fun start()

    /** A soft tick when you let go and Purrdo starts reading what you said. */
    fun release()

    /** A short buzz when the press was too quick to count. */
    fun tooShort()
}

@Composable
expect fun rememberHaptics(): Haptics

/** Calls [onShake] when you shake the device while Purrdo is on screen. */
@Composable
expect fun OnShake(onShake: () -> Unit)

/** Milliseconds that only ever go up, for measuring how long ago something was. */
fun uptimeMillis(): Long = System.nanoTime() / 1_000_000
