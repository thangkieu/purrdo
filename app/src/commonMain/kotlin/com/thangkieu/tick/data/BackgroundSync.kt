package com.thangkieu.tick.data

import com.thangkieu.tick.platform.AppContext

/** Syncs without you asking, also after a change. How far it goes while Purrdo is closed depends on the device. */
expect object BackgroundSync {
    /** A few seconds after the last change, so a burst of edits goes up once. */
    fun soon(context: AppContext)

    fun keepGoing(context: AppContext)

    fun stop(context: AppContext)
}
