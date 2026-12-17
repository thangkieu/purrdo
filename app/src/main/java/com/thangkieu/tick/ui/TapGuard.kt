package com.thangkieu.tick.ui

/** Lets one tap per task through within [windowMs], so a quick double tap counts once. */
class TapGuard(private val windowMs: Long = 1000L) {
    private val last = HashMap<Long, Long>()

    fun allow(id: Long, nowMs: Long): Boolean {
        val prev = last[id]
        if (prev != null && nowMs - prev in 0 until windowMs) return false
        last[id] = nowMs
        return true
    }
}
