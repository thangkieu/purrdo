package com.thangkieu.tick.reminders

import com.thangkieu.tick.platform.AppContext
import com.thangkieu.tick.platform.onMac
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Has the Mac open Purrdo when a reminder comes due after you quit. macOS starts what is listed in the
 * LaunchAgents folder at the times it asks for, also after a restart, and right after waking if it was asleep.
 */
internal object WakeUps {
    /** Tells Purrdo it was opened for a reminder, so it stays in the menu bar. */
    const val FOR_REMINDER = "--for-reminder"

    private const val LABEL = "com.thangkieu.tick.reminders"
    private const val MOST = 60

    /** The Mac's times carry no year, so one further off than this would come a year early. */
    private const val FURTHEST = 300L * 24 * 60 * 60_000

    private var kept: Pair<Map<Long, Long>, Boolean>? = null

    /** Writes down what is still to ring and asks the Mac for those times, if anything changed. */
    @Synchronized
    fun keep(context: AppContext, waiting: Map<Long, Long>, on: Boolean) {
        if (kept == waiting to on) return
        file(context).writeText(waiting.entries.joinToString("\n") { "${it.key} ${it.value}" })
        if (onMac) ask(if (on) waiting.values else emptyList())
        kept = waiting to on
    }

    fun read(context: AppContext): Map<Long, Long> =
        file(context).takeIf { it.exists() }?.readLines().orEmpty().mapNotNull { line ->
            val (id, at) = line.split(' ').takeIf { it.size == 2 } ?: return@mapNotNull null
            (id.toLongOrNull() ?: return@mapNotNull null) to (at.toLongOrNull() ?: return@mapNotNull null)
        }.toMap()

    private fun file(context: AppContext) = File(context.folder, "reminders-waiting")

    private fun ask(times: Collection<Long>) {
        val app = installedApp() ?: return
        val home = System.getProperty("user.home")
        val agent = File(home, "Library/LaunchAgents/$LABEL.plist")
        val at = minutes(times, System.currentTimeMillis())
        val text = if (at.isEmpty()) null else agentText(app.path, at)
        if (text == agent.takeIf { it.exists() }?.readText()) return
        val user = "gui/" + run("/usr/bin/id", "-u")
        run("/bin/launchctl", "bootout", "$user/$LABEL")
        if (text == null) {
            agent.delete()
        } else {
            agent.parentFile.mkdirs()
            agent.writeText(text)
            run("/bin/launchctl", "bootstrap", user, agent.path)
        }
    }

    /** Purrdo.app, when it is somewhere it will still be later. */
    private fun installedApp(): File? = System.getProperty("jpackage.app-path")?.let { appIn(it) }

    internal fun appIn(program: String): File? {
        // Not from the DMG, nor from the throwaway copy macOS runs a freshly downloaded app from.
        if (program.startsWith("/Volumes/") || "/AppTranslocation/" in program) return null
        return File(program).parentFile?.parentFile?.parentFile?.takeIf { it.name.endsWith(".app") }
    }

    /** The next minutes to open at. A snoozed reminder can fall within a minute; then it is the one after. */
    internal fun minutes(times: Collection<Long>, now: Long, zone: ZoneId = ZoneId.systemDefault()): List<LocalDateTime> =
        times.filter { it > now && it < now + FURTHEST }
            .map { (it + 59_999) / 60_000 * 60_000 }.distinct().sorted().take(MOST)
            .map { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone) }

    /** Leaves a running Purrdo alone, as it rings by itself. */
    internal fun agentText(app: String, at: List<LocalDateTime>): String {
        val times = at.joinToString("") {
            "<dict><key>Month</key><integer>${it.monthValue}</integer><key>Day</key><integer>${it.dayOfMonth}</integer>" +
                "<key>Hour</key><integer>${it.hour}</integer><key>Minute</key><integer>${it.minute}</integer></dict>\n"
        }
        val safe = app.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        return """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>Label</key><string>$LABEL</string>
<key>ProgramArguments</key><array>
<string>/bin/sh</string><string>-c</string>
<string>/usr/bin/pgrep -xq Purrdo || /usr/bin/open -g "${'$'}0" --args $FOR_REMINDER</string>
<string>$safe</string>
</array>
<key>StartCalendarInterval</key><array>
$times</array>
</dict></plist>
"""
    }

    private fun run(vararg command: String): String {
        val p = ProcessBuilder(*command).redirectErrorStream(true).start()
        val said = p.inputStream.readBytes().decodeToString().trim()
        p.waitFor(5, TimeUnit.SECONDS)
        return said
    }
}
