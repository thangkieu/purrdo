package com.thangkieu.tick.ui

import androidx.compose.runtime.Composable
import com.thangkieu.tick.data.PhotoRef
import com.thangkieu.tick.platform.AppContext
import java.io.File

/* Talking and video covers aren't on the computer yet. Device says so, and the screens leave them out. */

actual class Speech actual constructor(context: AppContext) {
    actual var listening = false
        private set
    actual var level = 0f
        private set
    actual var onDevice = false
        private set
    actual var onText: (String) -> Unit = {}
    actual var onProblem: (String) -> Unit = {}
    actual var onFinal: () -> Unit = {}

    actual fun start(current: String) {}

    actual fun stop() {}

    actual fun release() {}
}

actual object CoverVideo {
    actual fun file(context: AppContext, id: String) = File(context.folder, "videos/$id.mp4")

    actual fun all(context: AppContext) =
        File(context.folder, "videos").listFiles().orEmpty().map { it.nameWithoutExtension to it }

    actual fun pendingFile(context: AppContext) = File(context.folder, "backdrop_new.mp4")

    actual fun isVideo(context: AppContext, place: String) = false

    actual enum class Taken { Whole, Trimmed, Failed }

    actual suspend fun importPending(context: AppContext, place: String, onProgress: (Float) -> Unit) = Taken.Failed

    actual suspend fun import(context: AppContext, place: String, id: String, onProgress: (Float) -> Unit) = Taken.Failed
}

actual class CoverPlayer actual constructor(file: File) {
    actual var showing = false
        private set
}

@Composable
actual fun CoverVideoLayer(player: CoverPlayer, ref: PhotoRef, width: Int, height: Int, play: Boolean) {}
