package com.thangkieu.tick.ui

import com.thangkieu.tick.platform.AppContext

/** Turns what you say into text, adding each finished sentence to what was already there. */
expect class Speech(context: AppContext) {
    var listening: Boolean
        private set
    var level: Float
        private set
    var onDevice: Boolean
        private set
    var onText: (String) -> Unit
    var onProblem: (String) -> Unit

    /** Called once the last words are in after [stop]. */
    var onFinal: () -> Unit

    fun start(current: String)

    fun stop()

    fun release()
}
