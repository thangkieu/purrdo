package com.thangkieu.tick.data

import java.time.Instant
import java.time.ZoneId

/**
 * One of your header photos. [x] and [y] say which point of the picture sits in the middle of the
 * header (0 to 1 from its left and top edge), so the same choice works for a tall and a slim header.
 */
data class PhotoRef(val id: String, val zoom: Float = 1f, val x: Float = 0.5f, val y: Float = 0.4f)

/** A photo you just removed, where it was, and whether it was the one showing, so Undo can put it back. */
data class RemovedPhoto(val ref: PhotoRef, val index: Int, val shown: Boolean)

/** When the header moves on to your next photo. Only matters with two or more photos. */
enum class PhotoChange(val label: String) {
    Off("Off"),
    Open("On open"),
    Hour("Hourly"),
    Day("Daily");

    companion object {
        fun from(name: String?): PhotoChange = entries.firstOrNull { it.name == name } ?: Day
    }
}

/** What a tap on the header photo does. */
enum class PhotoTap(val label: String) {
    Next("Next photo"),
    Photos("Your photos"),
    Nothing("Nothing");

    companion object {
        fun from(name: String?): PhotoTap = entries.firstOrNull { it.name == name } ?: Next
    }
}

object Photos {
    const val MAX = 12

    /** The id of the one photo kept by versions before you could have several. */
    const val FIRST_ID = "0"

    fun encode(list: List<PhotoRef>): String = list.joinToString(";") { "${it.id},${it.zoom},${it.x},${it.y}" }

    fun decode(text: String): List<PhotoRef> = text.split(";").mapNotNull { part ->
        val f = part.split(",")
        if (f.size != 4 || f[0].isEmpty()) return@mapNotNull null
        PhotoRef(
            f[0],
            zoom = f[1].toFloatOrNull() ?: return@mapNotNull null,
            x = f[2].toFloatOrNull() ?: return@mapNotNull null,
            y = f[3].toFloatOrNull() ?: return@mapNotNull null,
        )
    }

    /** The photo after [currentId], going back to the first after the last. */
    fun next(list: List<PhotoRef>, currentId: String?): PhotoRef? {
        if (list.isEmpty()) return null
        return list[(list.indexOfFirst { it.id == currentId } + 1) % list.size]
    }

    /** The photos in the order of [ids]. Any that [ids] doesn't name go last. */
    fun reorder(list: List<PhotoRef>, ids: List<String>): List<PhotoRef> =
        list.sortedBy { ref -> ids.indexOf(ref.id).let { if (it < 0) Int.MAX_VALUE else it } }

    /** Puts a removed photo back where it was. */
    fun putBack(list: List<PhotoRef>, removed: RemovedPhoto): List<PhotoRef> =
        if (list.any { it.id == removed.ref.id }) list
        else list.toMutableList().apply { add(removed.index.coerceIn(0, size), removed.ref) }

    /** Whether it's time for the next photo. [opened] is true when you have just opened Purrdo. */
    fun isDue(mode: PhotoChange, changedAt: Long, now: Long, opened: Boolean, zone: ZoneId = ZoneId.systemDefault()): Boolean = when (mode) {
        PhotoChange.Off -> false
        PhotoChange.Open -> opened
        PhotoChange.Hour -> now - changedAt >= 60 * 60 * 1000L || now < changedAt
        PhotoChange.Day -> day(changedAt, zone) != day(now, zone)
    }

    private fun day(at: Long, zone: ZoneId) = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
}
