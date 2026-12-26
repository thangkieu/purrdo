package com.thangkieu.tick.ai

import com.thangkieu.tick.data.Repeat
import com.thangkieu.tick.data.RepeatUnit
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** A task found in a ramble, before the user keeps or drops it. */
data class Suggestion(
    val title: String,
    val dueDate: LocalDate? = null,
    val dueMinute: Int? = null,
    val listName: String? = null,
    val repeat: Repeat? = null,
    /** 0 none, 1 low, 2 medium, 3 high. */
    val priority: Int = 0,
)

/**
 * Turns a ramble into tasks with simple rules, all on the phone.
 * Used when Gemini Nano isn't on the phone, or as a backup if it fails.
 */
object RambleParser {
    private val verbs = setOf(
        "call", "ring", "phone", "text", "message", "email", "send", "buy", "get", "pick", "grab", "order",
        "book", "pay", "plan", "finish", "write", "clean", "fix", "check", "submit", "review", "return",
        "renew", "cancel", "schedule", "make", "take", "bring", "prepare", "read", "update", "reply",
        "ask", "tell", "remind", "visit", "meet", "water", "wash", "cook", "drop", "collect", "print",
        "sign", "file", "post", "go", "start", "sort", "organise", "organize", "move", "change",
    )

    private val fillers = listOf(
        "okay", "ok", "so", "um", "uhm", "uh", "erm", "oh", "and", "also", "then", "well", "like", "right",
        "yeah", "anyway", "plus",
        "i need to", "i have to", "i've got to", "i've gotta", "i gotta", "i got to", "i must", "i should",
        "i want to", "i'd like to", "i'll need to", "need to", "have to", "got to", "gotta", "must", "should",
        "remember to", "don't forget to", "dont forget to", "remind me to", "please", "we need to",
        "someone has to", "someone needs to", "i also need to", "i also have to", "let me", "i will", "i'll",
        "i think", "maybe",
    ).sortedByDescending { it.length }

    private val weekdays = mapOf(
        "monday" to DayOfWeek.MONDAY, "tuesday" to DayOfWeek.TUESDAY, "wednesday" to DayOfWeek.WEDNESDAY,
        "thursday" to DayOfWeek.THURSDAY, "friday" to DayOfWeek.FRIDAY, "saturday" to DayOfWeek.SATURDAY,
        "sunday" to DayOfWeek.SUNDAY,
        "mon" to DayOfWeek.MONDAY, "tue" to DayOfWeek.TUESDAY, "tues" to DayOfWeek.TUESDAY, "wed" to DayOfWeek.WEDNESDAY,
        "thu" to DayOfWeek.THURSDAY, "thurs" to DayOfWeek.THURSDAY, "fri" to DayOfWeek.FRIDAY,
        "sat" to DayOfWeek.SATURDAY, "sun" to DayOfWeek.SUNDAY,
    )

    private val groceryWords = setOf(
        "eggs", "milk", "rice", "bread", "fruit", "vegetables", "veggies", "groceries", "coffee", "tea", "butter",
        "cheese", "chicken", "fish", "meat", "noodles", "oil", "sugar", "salt", "snacks", "water", "juice", "beans",
    )
    private val workWords = setOf(
        "team", "meeting", "client", "report", "deck", "sprint", "boss", "manager", "standup", "slides",
        "presentation", "deadline", "invoice", "colleague", "pr", "deploy", "review", "office", "work",
    )

    fun parse(text: String, today: LocalDate, listNames: List<String>): List<Suggestion> {
        // A piece that only says when ("tomorrow", "on Friday morning") belongs to the task before it.
        val pieces = mutableListOf<String>()
        for (p in splitClauses(text)) {
            if (pieces.isNotEmpty() && (whenOnly.matches(p.trim()) || repeatOnly.matches(p.trim()))) pieces[pieces.size - 1] = pieces.last() + " " + p
            else pieces += p
        }
        return pieces.mapNotNull { clause(it, today, listNames) }.take(12)
    }

    private val whenOnly: Regex by lazy {
        val days = weekdays.keys.sortedByDescending { it.length }.joinToString("|")
        Regex(
            "(?:and\\s+|also\\s+)?(?:(?:on|by|this|next|at|before|around)\\s+)?" +
                "(?:today|tonight|tomorrow|tmrw|tmr|next week|noon|midday|morning|afternoon|evening|night|$days)" +
                "(?:\\s+(?:morning|afternoon|evening|night))?[.,!]?",
            RegexOption.IGNORE_CASE,
        )
    }

    private val repeatOnly: Regex by lazy {
        val days = weekdays.keys.sortedByDescending { it.length }.joinToString("|")
        Regex(
            "(?:and\\s+)?(?:(?:every|each)\\s+(?:weekday|day|week|month|year|other\\s+\\w+|\\d{1,2}\\s+\\w+|(?:$days)s?(?:(?:\\s*(?:,|and|&)\\s*|\\s+)(?:$days)s?)*)" +
                "|weekdays|daily|everyday|every\\s+single\\s+day|weekly|monthly|yearly|annually)(?:\\s+(?:at\\s+)?\\d{1,2}(?:[:.]\\d{2})?\\s*(?:am|pm))?[.,!]?",
            RegexOption.IGNORE_CASE,
        )
    }

    /** Reads one task typed in the New task box: its title, and any day, time or list in the words. */
    fun parseOne(text: String, today: LocalDate, listNames: List<String>): Suggestion? =
        if (text.isBlank()) null else clause(text, today, listNames)

    fun splitClauses(text: String): List<String> {
        val verbAlt = verbs.joinToString("|")
        // Speech often has no commas: "meet friend at 7pm bible party at 5pm".
        // A clock time followed by more words ends one task, so cut there too.
        val parts = text
            .replace('\n', '.')
            .replace(
                Regex("(\\b\\d{1,2}(?:[:.]\\d{2})?\\s*(?:am|pm)\\b|\\bnoon\\b|\\bmidday\\b)(?=\\s+[A-Za-z])", RegexOption.IGNORE_CASE),
                "$1;",
            )
            .split(Regex("[.;!?]+|,|\\s+(?:and then|then|and also|also|oh and|plus)\\s+", RegexOption.IGNORE_CASE))
            .flatMap { it.split(Regex("\\s+and\\s+(?=(?:i\\s+(?:need|have|must|should)\\s+to\\s+)?(?:$verbAlt)\\b)", RegexOption.IGNORE_CASE)) }
        return parts.map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun clause(raw: String, today: LocalDate, listNames: List<String>): Suggestion? {
        var s = " " + raw.trim().trimEnd('.', ',') + " "
        var date: LocalDate? = null
        var minute: Int? = null

        fun cut(regex: Regex, onMatch: (MatchResult) -> Unit) {
            val m = regex.find(s) ?: return
            onMatch(m)
            s = s.removeRange(m.range).let { " " + it.trim() + " " }
        }

        var repeat: Repeat? = null
        // Repeat words go first, so "every monday" isn't read as a one-off Monday.
        val dayAltR = weekdays.keys.sortedByDescending { it.length }.joinToString("|")
        cut(Regex("\\s(?:every\\s+weekday|on\\s+weekdays|weekdays)\\b", RegexOption.IGNORE_CASE)) { repeat = Repeat.Weekdays }
        if (repeat == null) cut(Regex("\\s(?:every|each)\\s+(?:($dayAltR)s?)((?:(?:\\s*(?:,|and|&)\\s*|\\s+)(?:$dayAltR)s?)*)\\b", RegexOption.IGNORE_CASE)) { m ->
            val names = (m.groupValues[1] + " " + m.groupValues[2]).lowercase().split(Regex("[^a-z]+"))
            val days = names.mapNotNull { n -> weekdays[n] ?: weekdays[n.removeSuffix("s")] }.toSet()
            if (days.isNotEmpty()) repeat = Repeat(RepeatUnit.Week, days = days)
        }
        if (repeat == null) cut(Regex("\\s(?:every|each)\\s+(\\d{1,2}|other)\\s+(day|week|month|year)s?\\b", RegexOption.IGNORE_CASE)) { m ->
            val n = m.groupValues[1].let { if (it.equals("other", true)) 2 else it.toInt() }.coerceIn(1, 99)
            repeat = Repeat(unitOf(m.groupValues[2]), every = n)
        }
        if (repeat == null) cut(Regex("\\s(?:(?:every|each)\\s+(?:single\\s+)?(day|week|month|year)|(daily|everyday|weekly|monthly|yearly|annually)(?=\\s*$))\\b", RegexOption.IGNORE_CASE)) { m ->
            repeat = Repeat(unitOf(m.groupValues[1].ifEmpty { m.groupValues[2] }))
        }
        // "everyday" and "daily" can't be part of a title in practice, so they count anywhere
        // ("take vitamins everyday at 8am"). "weekly" and "monthly" still only count at the end,
        // so "write weekly report" stays a title.
        if (repeat == null) cut(Regex("\\s(?:everyday|every-day|daily)\\b(?!\\s+(?:essentials|life|routine|use|wear|items?|stuff|things?)\\b)", RegexOption.IGNORE_CASE)) { repeat = Repeat(RepeatUnit.Day) }
        var dailyAt: Int? = null
        if (repeat == null) cut(Regex("\\s(?:every|each)\\s+(morning|afternoon|evening|night)\\b", RegexOption.IGNORE_CASE)) { m ->
            repeat = Repeat(RepeatUnit.Day)
            dailyAt = when (m.groupValues[1].lowercase()) { "morning" -> 9 * 60; "afternoon" -> 14 * 60; else -> 20 * 60 }
        }

        var priority = 0
        // "high priority" anywhere; "urgent" or "important" only at the end, or at the start before a colon,
        // so "important email to Sam" stays a title.
        cut(Regex("\\s(?:(?:is|as|at|with)\\s+)?(?:(high|top|medium|med|normal|low)[\\s-]+priority|priority\\s*[:=]?\\s*(high|medium|low))\\b", RegexOption.IGNORE_CASE)) { m ->
            priority = when ((m.groupValues[1].ifEmpty { m.groupValues[2] }).lowercase()) {
                "high", "top" -> 3
                "medium", "med", "normal" -> 2
                else -> 1
            }
        }
        if (priority == 0) cut(Regex("\\s(?:it'?s\\s+)?(urgent|important|asap)[!]*(?=\\s*$)", RegexOption.IGNORE_CASE)) { priority = 3 }
        if (priority == 0) cut(Regex("^\\s(urgent|important|asap)\\s*:", RegexOption.IGNORE_CASE)) { priority = 3 }

        cut(Regex("\\s(?:by|on|for)?\\s*(today|tonight|this (?:morning|afternoon|evening))\\b", RegexOption.IGNORE_CASE)) {
            date = today
            when (it.groupValues[1].lowercase()) {
                "tonight", "this evening" -> minute = minute ?: (20 * 60)
                "this morning" -> minute = minute ?: (9 * 60)
                "this afternoon" -> minute = minute ?: (14 * 60)
            }
        }
        cut(Regex("\\s(?:by|on|for)?\\s*(tomorrow|tmr|tmrw)(?:\\s+(morning|afternoon|evening|night))?\\b", RegexOption.IGNORE_CASE)) {
            date = today.plusDays(1)
            when (it.groupValues[2].lowercase()) {
                "morning" -> minute = 9 * 60
                "afternoon" -> minute = 14 * 60
                "evening", "night" -> minute = 20 * 60
            }
        }
        cut(Regex("\\s(?:by|on|for)?\\s*next week\\b", RegexOption.IGNORE_CASE)) {
            date = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
        }
        // A weekday counts as a due date, unless it points back ("from Sunday", "last Friday").
        val dayAlt = weekdays.keys.sortedByDescending { it.length }.joinToString("|")
        val dayRegex = Regex("\\s(by|on|this|next|before|from|last|since)?\\s*($dayAlt)\\b", RegexOption.IGNORE_CASE)
        dayRegex.find(s)?.let { m ->
            val lead = m.groupValues[1].lowercase()
            if (lead !in setOf("from", "last", "since") && date == null) {
                val dow = weekdays.getValue(m.groupValues[2].lowercase())
                var d = today.with(TemporalAdjusters.nextOrSame(dow))
                if (d == today && lead != "this") d = d.plusDays(7)
                if (lead == "next" && d.isBefore(today.plusDays(7))) d = d.plusDays(7)
                date = d
                s = s.removeRange(m.range).let { " " + it.trim() + " " }
            }
        }
        cut(Regex("\\s(?:at|by|around|before)?\\s*(\\d{1,2})(?:[:.](\\d{2}))?\\s*(am|pm|a\\.m\\.|p\\.m\\.)(?=\\s)", RegexOption.IGNORE_CASE)) {
            var h = it.groupValues[1].toInt() % 12
            val min = it.groupValues[2].toIntOrNull() ?: 0
            if (it.groupValues[3].lowercase().startsWith("p")) h += 12
            if (min < 60) minute = h * 60 + min
        }
        if (minute == null) {
            cut(Regex("\\s(?:at|by|around)\\s+([01]?\\d|2[0-3])[:.](\\d{2})(?=\\s)", RegexOption.IGNORE_CASE)) {
                minute = it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt()
            }
        }
        cut(Regex("\\s(?:at|by|around)?\\s*(noon|midday)\\b", RegexOption.IGNORE_CASE)) { minute = 12 * 60 }

        // "weekly" or "monthly" can end the clause once the time words are gone: "pay rent monthly on the 1st".
        if (repeat == null) cut(Regex("\\s(weekly|monthly|yearly|annually)(?=\\s*$)", RegexOption.IGNORE_CASE)) { m -> repeat = Repeat(unitOf(m.groupValues[1])) }
        if (minute == null && dailyAt != null) minute = dailyAt
        // "urgent" can end the clause once the day and time words are gone: "call bank urgent tomorrow".
        if (priority == 0) cut(Regex("\\s(?:it'?s\\s+)?(urgent|important|asap)[!]*(?=\\s*$)", RegexOption.IGNORE_CASE)) { priority = 3 }

        var title = s.trim()
        repeat(6) {
            val lower = title.lowercase()
            val f = fillers.firstOrNull { lower == it || lower.startsWith("$it ") || lower.startsWith("$it,") }
            if (f != null) title = title.substring(f.length).trimStart(' ', ',')
        }
        title = title.trim().trimEnd(',', '-', ' ')
        title = title.replace(Regex("\\s+(?:by|on|at|before|for)$", RegexOption.IGNORE_CASE), "").trim()
        // "… in personal", "… to the Work list": take the list and drop those words from the title.
        var namedList: String? = null
        for (name in listNames.sortedByDescending { it.length }) {
            val n = Regex.escape(name)
            val r = Regex(
                "\\s*\\b(?:(?:in|to|on|for|into|under|add to)\\s+(?:the\\s+|my\\s+)?$n(?:\\s+list)?|$n\\s+list)\\b",
                RegexOption.IGNORE_CASE,
            )
            val m = r.find(title) ?: continue
            val rest = title.removeRange(m.range).replace(Regex("\\s{2,}"), " ").trim().trimEnd(',', '-', ' ')
            if (rest.length >= 3) {
                title = rest
                namedList = name
                break
            }
        }
        if (title.length < 3 || fillers.contains(title.lowercase())) return null
        title = title.replaceFirstChar { it.uppercase() }
        if (date == null && minute != null) date = today
        repeat?.let { r -> date = r.firstOnOrAfter(date ?: today) }

        val words = title.lowercase().split(Regex("[^a-z']+")).toSet()
        val list = namedList
            ?: listNames.firstOrNull { name -> Regex("\\b${Regex.escape(name.lowercase())}\\b").containsMatchIn(title.lowercase()) }
            ?: listNames.firstOrNull { it.equals("Groceries", true) || it.equals("Shopping", true) }?.takeIf { words.any { w -> w in groceryWords } }
            ?: listNames.firstOrNull { it.equals("Work", true) }?.takeIf { words.any { w -> w in workWords } }

        return Suggestion(title = title, dueDate = date, dueMinute = minute, listName = list, repeat = repeat, priority = priority)
    }

    private fun unitOf(w: String): RepeatUnit = when (w.lowercase()) {
        "day", "daily", "everyday" -> RepeatUnit.Day
        "week", "weekly" -> RepeatUnit.Week
        "month", "monthly" -> RepeatUnit.Month
        else -> RepeatUnit.Year
    }

    /** Reads Gemini Nano's answer: one task per line, as "title | date | time | list". */
    fun parseModelLines(output: String, listNames: List<String>): List<Suggestion> =
        output.lines().mapNotNull { line ->
            val clean = line.trim().removePrefix("-").removePrefix("*").replace(Regex("^\\d+[.)]\\s*"), "").trim()
            val cols = clean.split('|').map { it.trim() }
            if (cols.size < 2) return@mapNotNull null
            val title = cols[0].trim('"', ' ')
            if (title.isBlank() || title.equals("title", true)) return@mapNotNull null
            val date = cols.getOrNull(1)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val minute = cols.getOrNull(2)?.let { t ->
                Regex("^(\\d{1,2}):(\\d{2})$").find(t)?.let { m ->
                    val h = m.groupValues[1].toInt(); val mm = m.groupValues[2].toInt()
                    if (h in 0..23 && mm in 0..59) h * 60 + mm else null
                }
            }
            val list = cols.getOrNull(3)?.let { l -> listNames.firstOrNull { it.equals(l, ignoreCase = true) } }
            Suggestion(title.replaceFirstChar { it.uppercase() }, date, minute, list)
        }.take(12)
}
