package com.thangkieu.tick.ui

import androidx.compose.runtime.Composable
import com.thangkieu.tick.data.PhotoRef
import com.thangkieu.tick.platform.AppContext
import java.io.File

/**
 * Videos for the header. Each one has a still picture saved where a photo would be, so everything that works with
 * photos (placing, colours, sliding, the small tiles) works with it too, and the still shows whenever it can't play.
 * The copy kept is small, short and silent, which makes it light to play over and over.
 */
expect object CoverVideo {
    fun file(context: AppContext, id: String): File

    /** Every video file there is, by id. */
    fun all(context: AppContext): List<Pair<String, File>>

    fun pendingFile(context: AppContext): File

    fun isVideo(context: AppContext, place: String): Boolean

    /** What became of a picked video. */
    enum class Taken { Whole, Trimmed, Failed }

    /** Gets a picked video ready and leaves it waiting, like a picked photo. */
    suspend fun importPending(context: AppContext, place: String, onProgress: (Float) -> Unit): Taken

    /** Gets a picked video ready straight in, for when several are picked at once. */
    suspend fun import(context: AppContext, place: String, id: String, onProgress: (Float) -> Unit): Taken
}

/** The longest video Purrdo keeps. */
const val COVER_SECONDS = 30

/** Plays one header video, silent and over and over. */
expect class CoverPlayer(file: File) {
    /** True once the video's own picture is on screen; until then the still has to be. */
    var showing: Boolean
        private set
}

/** The moving part of a header video. Draw its still over this until [CoverPlayer.showing]. */
@Composable
expect fun CoverVideoLayer(player: CoverPlayer, ref: PhotoRef, width: Int, height: Int, play: Boolean)
