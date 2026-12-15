package com.thangkieu.tick

import android.app.Application
import com.thangkieu.tick.reminders.Reminders

class TickApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Reminders.createChannel(this)
    }
}
