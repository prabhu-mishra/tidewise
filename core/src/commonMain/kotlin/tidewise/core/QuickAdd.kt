package tidewise.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlin.math.roundToInt

private const val WEEKDAY = "(?:mon|tue|tues|wed|thu|thur|thurs|fri|sat|sun|monday|tuesday|wednesday|thursday|friday|saturday|sunday)"
private const val MONTH = "(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec|january|february|march|april|june|july|august|september|october|november|december)"
private val WEEKDAYS = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")
private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

private fun pattern(text: String) = Regex("(?<=\\s)$text(?=\\s)", RegexOption.IGNORE_CASE)

private val EVERY_DAYS = pattern("every\\s+($WEEKDAY(?:(?:\\s*,\\s*|\\s+and\\s+|\\s+)$WEEKDAY)*)")
private val EVERY = pattern("(?:every\\s+(day|weekday|week|month)|(daily|weekly|monthly))")
private val ISO_DATE = pattern("(?:on\\s+)?(\\d{4})-(\\d{2})-(\\d{2})")
private val MONTH_DAY = pattern("(?:on\\s+)?$MONTH\\s+(\\d{1,2})(?:st|nd|rd|th)?")
private val DAY_MONTH = pattern("(?:on\\s+)?(\\d{1,2})(?:st|nd|rd|th)?\\s+$MONTH")
private val NEAR_DAY = pattern("(today|tonight|tomorrow)")
private val NEXT_WEEKDAY = pattern("(?:on\\s+|next\\s+)?($WEEKDAY)")
private val CLOCK_12 = pattern("(?:at\\s+)?(\\d{1,2})(?::([0-5]\\d))?\\s?(am|pm)")
private val CLOCK_24 = pattern("(?:at\\s+)?([01]?\\d|2[0-3]):([0-5]\\d)")
private val HOURS = pattern("(\\d{1,2}(?:\\.\\d{1,2})?)\\s?(?:h|hr|hrs|hour|hours)")
private val MINUTES = pattern("(?:(\\d{1,3})\\s?(?:min|mins|minutes)|(\\d{1,3})m)")
private val EFFORT_AT_END = Regex("\\s(light|heavy)\\s*$", RegexOption.IGNORE_CASE)
private val IMPORTANT = Regex("\\s!+(?=\\s)|!+(?=\\s*$)")
private val SPACES = Regex("\\s+")

/** Reads one line such as "dentist tue 9am". Returns null when no title is left. */
fun readTask(text: String, today: LocalDate, id: String = newId()): Task? {
    var rest = " " + text.trim().replace(SPACES, " ") + " "

    // Removes the first match that `use` accepts. A rejected match stays in the title.
    fun <T : Any> take(regex: Regex, use: (MatchResult) -> T?): T? {
        for (match in regex.findAll(rest)) {
            val value = use(match) ?: continue
            rest = rest.replaceRange(match.range, " ").replace(SPACES, " ")
            return value
        }
        return null
    }

    val important = take(IMPORTANT) { true } ?: false

    var everyDays: Set<Int>? = take(EVERY_DAYS) { match ->
        Regex(WEEKDAY, RegexOption.IGNORE_CASE).findAll(match.groupValues[1]).map { weekdayNumber(it.value) }.toSet()
    }
    val every = if (everyDays == null) {
        take(EVERY) { it.groupValues[1].ifEmpty { it.groupValues[2] }.lowercase() }
    } else null
    if (every == "weekday") everyDays = (1..5).toSet()

    val named: LocalDate? = take(ISO_DATE) { (y, m, d) -> dateOrNull(y.toInt(), m.toInt(), d.toInt()) }
        ?: take(MONTH_DAY) { (m, d) -> comingDate(monthNumber(m), d.toInt(), today) }
        ?: take(DAY_MONTH) { (d, m) -> comingDate(monthNumber(m), d.toInt(), today) }
        ?: take(NEAR_DAY) { if (it.value.equals("tomorrow", ignoreCase = true)) today.plusDays(1) else today }
        ?: take(NEXT_WEEKDAY) { (name) -> Repeat.weekly(weekdayNumber(name)).nextAfter(today) }

    val time: LocalTime? = take(CLOCK_12) { (h, m, half) ->
        val hour = h.toInt()
        if (hour !in 1..12) null
        else LocalTime(hour % 12 + if (half.equals("pm", ignoreCase = true)) 12 else 0, m.ifEmpty { "0" }.toInt())
    } ?: take(CLOCK_24) { (h, m) -> LocalTime(h.toInt(), m.toInt()) }

    val fromHours = take(HOURS) { (h) -> (h.toDouble() * 60).roundToInt() }
    val fromMinutes = take(MINUTES) { it.groupValues[1].ifEmpty { it.groupValues[2] }.toInt() }
    val minutes = if (fromHours == null && fromMinutes == null) 30
    else ((fromHours ?: 0) + (fromMinutes ?: 0)).coerceIn(MINUTES_RANGE)

    val effort = take(EFFORT_AT_END) { (word) ->
        if (word.equals("heavy", ignoreCase = true)) Effort.HEAVY else Effort.LIGHT
    }

    val title = rest.trim().trimEnd(',', ';').trim()
    if (title.isEmpty()) return null

    val start = named ?: today
    val repeat = when {
        everyDays != null -> Repeat(RepeatKind.WEEKLY, weekdays = everyDays)
        every == "day" || every == "daily" -> Repeat.Daily
        every == "week" || every == "weekly" -> Repeat.weekly(start.dayOfWeek.isoDayNumber)
        every == "month" || every == "monthly" -> Repeat.monthly(start.day)
        else -> null
    }
    return Task(
        id = id,
        title = title.replaceFirstChar(Char::uppercaseChar),
        date = repeat?.firstOnOrAfter(start) ?: start,
        time = time,
        minutes = minutes,
        effort = effort ?: effortFor(minutes),
        important = important,
        repeat = repeat,
    )
}

private val LIST_MARK = Regex("^\\s*(?:(?:[-*+•]|\\d{1,3}[.)])\\s+)?(?:\\[[ xX]?]\\s+)?")

/** Reads many lines, and leaves out list marks such as "-" and "1.". */
fun readTasks(text: String, today: LocalDate): List<Task> = text.lines().mapNotNull { readTask(it.replaceFirst(LIST_MARK, ""), today) }

private operator fun MatchResult.component1() = groupValues[1]
private operator fun MatchResult.component2() = groupValues[2]
private operator fun MatchResult.component3() = groupValues[3]

private fun weekdayNumber(name: String) = WEEKDAYS.indexOf(name.lowercase().take(3)) + 1
private fun monthNumber(name: String) = MONTHS.indexOf(name.lowercase().take(3)) + 1

private fun dateOrNull(year: Int, month: Int, day: Int): LocalDate? =
    try { LocalDate(year, month, day) } catch (_: IllegalArgumentException) { null }

/** The next time this day comes around. Eight years always include a 29 February. */
private fun comingDate(month: Int, day: Int, today: LocalDate): LocalDate? =
    (0..8).firstNotNullOfOrNull { years -> dateOrNull(today.year + years, month, day)?.takeIf { it >= today } }
