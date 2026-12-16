package com.thangkieu.tick.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class RepeatUnit(val code: Char, val one: String, val many: String) {
    Day('D', "day", "days"),
    Week('W', "week", "weeks"),
    Month('M', "month", "months"),
    Year('Y', "year", "years");

    companion object {
        fun from(c: Char): RepeatUnit? = entries.firstOrNull { it.code == c }
    }
}

/**
 * How a task repeats. Saved on the task as a short text like "W1:12345;C5"
 * (every 1 week on Mon to Fri, 5 more times).
 */
data class Repeat(
    val unit: RepeatUnit,
    val every: Int = 1,
    /** For weekly repeats: the days it falls on. Empty means the same weekday as the task's date. */
    val days: Set<DayOfWeek> = emptySet(),
    /** Last day it may fall on, as an epoch day. */
    val until: Long? = null,
    /** How many times are left, counting the one that is due now. */
    val timesLeft: Int? = null,
    /** For monthly and yearly repeats: the day of the month it was first set on, so the 31st comes back after February. */
    val monthDay: Int? = null,
) {
    fun encode(): String = buildString {
        append(unit.code)
        append(every.coerceAtLeast(1))
        if (unit == RepeatUnit.Week && days.isNotEmpty()) {
            append(':')
            append(days.sorted().joinToString("") { it.value.toString() })
        }
        until?.let { append(";U").append(it) }
        timesLeft?.let { append(";C").append(it) }
        monthDay?.let { append(";A").append(it) }
    }

    val isWeekdays: Boolean get() = unit == RepeatUnit.Week && every == 1 && days == WEEKDAYS

    /** True when [d] is one of this repeat's days, counting from [anchor]. */
    fun fallsOn(d: LocalDate, anchor: LocalDate): Boolean {
        if (d.isBefore(anchor)) return false
        return when (unit) {
            RepeatUnit.Day -> ChronoUnit.DAYS.between(anchor, d) % every == 0L
            RepeatUnit.Week -> {
                val set = days.ifEmpty { setOf(anchor.dayOfWeek) }
                val weeks = ChronoUnit.WEEKS.between(monday(anchor), monday(d))
                d.dayOfWeek in set && weeks % every == 0L
            }
            RepeatUnit.Month -> {
                val months = ChronoUnit.MONTHS.between(anchor.withDayOfMonth(1), d.withDayOfMonth(1))
                months % every == 0L && d.dayOfMonth == minOf(anchor.dayOfMonth, d.lengthOfMonth())
            }
            RepeatUnit.Year -> {
                val years = d.year - anchor.year
                years % every == 0 && d.month == anchor.month &&
                    d.dayOfMonth == minOf(anchor.dayOfMonth, d.month.length(d.isLeapYear))
            }
        }
    }

    /** The first day this repeat falls on after [after], counting from [anchor]. */
    fun nextAfter(anchor: LocalDate, after: LocalDate): LocalDate {
        if (unit == RepeatUnit.Week) {
            var d = maxOf(after, anchor.minusDays(1)).plusDays(1)
            repeat(7 * every + 7) {
                if (fallsOn(d, anchor)) return d
                d = d.plusDays(1)
            }
            return d
        }
        // Count whole steps from the anchor, so the 31st stays the 31st (or the month's last day).
        var n = 1L
        var d = nth(anchor, n)
        while (!d.isAfter(after) && n < 20_000) {
            n++
            d = nth(anchor, n)
        }
        return d
    }

    private fun nth(anchor: LocalDate, n: Long): LocalDate = when (unit) {
        RepeatUnit.Day -> anchor.plusDays(every * n)
        RepeatUnit.Week -> anchor.plusWeeks(every * n)
        RepeatUnit.Month -> anchor.plusMonths(every * n)
        RepeatUnit.Year -> anchor.plusYears(every * n)
    }

    /**
     * Where a task due on [due] moves when it is ticked on [today]: the next day after both,
     * so ticking an old one doesn't leave it overdue. Null when the repeat has run out.
     */
    fun advance(due: LocalDate, today: LocalDate): Pair<LocalDate, Repeat>? {
        if (timesLeft != null && timesLeft <= 1) return null
        val day = if (unit == RepeatUnit.Month || unit == RepeatUnit.Year) (monthDay?.takeIf { minOf(it, due.lengthOfMonth()) == due.dayOfMonth } ?: due.dayOfMonth) else null
        val anchor = if (day != null) due.withDayOfMonth(minOf(day, due.lengthOfMonth())) else due
        var next = nextAfter(anchor, maxOf(due, today))
        if (day != null) next = next.withDayOfMonth(minOf(day, next.lengthOfMonth()))
        if (until != null && next.toEpochDay() > until) return null
        return next to copy(timesLeft = timesLeft?.minus(1), monthDay = day)
    }

    /** The first day on or after [from] that this repeat falls on, used when a repeat is set on a task with no date. */
    fun firstOnOrAfter(from: LocalDate): LocalDate {
        if (unit != RepeatUnit.Week || days.isEmpty()) return from
        var d = from
        while (d.dayOfWeek !in days) d = d.plusDays(1)
        return d
    }

    /** "Every weekday", "Every 2 weeks on Mon, Thu", "Every month on the 16th". */
    fun describe(anchor: LocalDate?): String {
        val base = when (unit) {
            RepeatUnit.Day -> if (every == 1) "Every day" else "Every $every days"
            RepeatUnit.Week -> when {
                isWeekdays -> "Every weekday"
                days.isEmpty() -> {
                    val on = anchor?.let { " on " + it.dayOfWeek.full() } ?: ""
                    (if (every == 1) "Every week" else "Every $every weeks") + on
                }
                every == 1 && days.size == 1 -> "Every " + days.first().full()
                every == 1 -> "Every " + dayList()
                else -> "Every $every weeks on " + dayList()
            }
            RepeatUnit.Month -> (if (every == 1) "Every month" else "Every $every months") +
                (anchor?.let { " on the " + ordinal(monthDay?.takeIf { d -> minOf(d, it.lengthOfMonth()) == it.dayOfMonth } ?: it.dayOfMonth) } ?: "")
            RepeatUnit.Year -> (if (every == 1) "Every year" else "Every $every years") +
                (anchor?.let { " on " + it.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())) } ?: "")
        }
        val end = when {
            timesLeft != null -> if (timesLeft == 1) ", this is the last time" else ", $timesLeft more times"
            until != null -> ", until " + LocalDate.ofEpochDay(until).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
            else -> ""
        }
        return base + end
    }

    /** A few words for the task list: "Weekdays", "Daily", "Every 2 wks". */
    fun short(): String = when (unit) {
        RepeatUnit.Day -> if (every == 1) "Daily" else "Every $every days"
        RepeatUnit.Week -> when {
            isWeekdays -> "Weekdays"
            every == 1 && days.size > 1 -> dayList()
            every == 1 -> "Weekly"
            else -> "Every $every wks"
        }
        RepeatUnit.Month -> if (every == 1) "Monthly" else "Every $every mos"
        RepeatUnit.Year -> if (every == 1) "Yearly" else "Every $every yrs"
    }

    private fun dayList() = days.sorted().joinToString(", ") { it.short() }

    companion object {
        val WEEKDAYS = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        val Daily = Repeat(RepeatUnit.Day)
        val Weekdays = Repeat(RepeatUnit.Week, days = WEEKDAYS)

        fun decode(s: String?): Repeat? {
            if (s.isNullOrBlank()) return null
            return runCatching {
                val parts = s.split(';')
                val head = parts[0]
                val unit = RepeatUnit.from(head[0]) ?: return null
                val colon = head.indexOf(':')
                val every = (if (colon > 0) head.substring(1, colon) else head.substring(1)).toInt().coerceIn(1, 999)
                val days = if (colon > 0) head.substring(colon + 1).map { DayOfWeek.of(it.digitToInt()) }.toSet() else emptySet()
                var until: Long? = null
                var times: Int? = null
                var md: Int? = null
                parts.drop(1).forEach { p ->
                    when (p.firstOrNull()) {
                        'U' -> until = p.substring(1).toLong()
                        'C' -> times = p.substring(1).toInt().coerceAtLeast(1)
                        'A' -> md = p.substring(1).toInt().takeIf { it in 1..31 }
                    }
                }
                Repeat(unit, every, days, until, times, md)
            }.getOrNull()
        }

        private fun monday(d: LocalDate) = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        fun ordinal(n: Int): String {
            val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
            return "$n$suffix"
        }
    }
}

fun DayOfWeek.full(): String = name.lowercase().replaceFirstChar { it.uppercase() }
fun DayOfWeek.short(): String = full().take(3)
