package tidewise.app

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import tidewise.core.CareSummary
import tidewise.core.DayReminder
import tidewise.core.Design
import tidewise.core.Effort
import tidewise.core.Gift
import tidewise.core.Half
import tidewise.core.Island
import tidewise.core.Letters
import tidewise.core.Level
import tidewise.core.LookBack
import tidewise.core.Mood
import tidewise.core.Repeat
import tidewise.core.RepeatKind
import tidewise.core.StillOpen
import tidewise.core.Task
import tidewise.core.Voyage
import tidewise.core.Water
import tidewise.core.minutesUntilStart
import tidewise.core.plusDays
import tidewise.core.rupees

val DAY_NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val MONTH_NAMES = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

fun LocalDate.weekday(): String = DAY_NAMES[dayOfWeek.isoDayNumber - 1]
private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
fun LocalDate.monthName(): String = MONTHS[month.number - 1]
fun LocalDate.month(): String = MONTH_NAMES[month.number - 1]
fun LocalDate.short(): String = "$day ${MONTH_NAMES[month.number - 1]}"

fun LocalDate.label(today: LocalDate): String = when (this) {
    today -> "today"
    today.plusDays(1) -> "tomorrow"
    else -> "${weekday().take(3)} ${short()}" + if (year != today.year) " $year" else ""
}

fun LocalTime.label(): String {
    val hours = if (hour % 12 == 0) 12 else hour % 12
    val minutes = if (minute == 0) "" else ":" + minute.toString().padStart(2, '0')
    return "$hours$minutes ${if (hour < 12) "am" else "pm"}"
}

fun minutesLabel(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

fun Repeat.label(): String = when (kind) {
    RepeatKind.DAILY -> "every day"
    RepeatKind.WEEKLY -> if (weekdays == (1..5).toSet()) "every weekday"
    else "every " + weekdays.sorted().joinToString(", ") { DAY_NAMES[it - 1].take(3) }
    RepeatKind.MONTHLY -> "monthly on the $dayOfMonth${ordinal(dayOfMonth)}"
}

private fun ordinal(n: Int) = when {
    n in 11..13 -> "th"
    n % 10 == 1 -> "st"
    n % 10 == 2 -> "nd"
    n % 10 == 3 -> "rd"
    else -> "th"
}

fun Effort.label(): String = name.lowercase()

/** The small line under a title. */
fun Task.details(): String = listOfNotNull(
    "important".takeIf { important },
    time?.label(),
    minutesLabel(minutes),
    repeat?.label(),
    "stays put".takeIf { fixed && time == null },
    "can move".takeIf { !fixed && time != null },
).joinToString(", ")

/** How quick add understood a line. */
fun Task.reading(today: LocalDate): String = listOfNotNull(
    date.label(today), time?.let { "${it.label()}, stays put" }, minutesLabel(minutes),
    "${effort.label()} effort", "important".takeIf { important }, repeat?.label(),
).joinToString(", ")

fun Level.line(): String = when (this) {
    Level.HIGH -> "High tide. Plenty of water under the boat."
    Level.MEDIUM -> "Mid tide. The heavy things can sink for now."
    Level.LOW -> "Low tide. One small thing is enough."
}

/** What is usual, as sentences. Only says what there is enough of. */
fun CareSummary.sentences(): List<String> = buildList {
    cups?.let { add(if (it == 1) "You usually drink 1 cup." else "You usually drink $it cups.") }
    moved?.let { add("On days you move, it is about ${minutesLabel(it)}.") }
    focused?.let { add("On days you focus, it is about ${minutesLabel(it)}.") }
    energyByMood[Mood.BRIGHT]?.let { add("On bright days your tide is around $it%.") }
    energyByMood[Mood.EVEN]?.let { add("On even days your tide is around $it%.") }
    energyByMood[Mood.DOWN]?.let { add("On down days your tide is around $it%.") }
}

private fun times(count: Int): String = when (count) { 1 -> "once"; 2 -> "twice"; else -> "$count times" }

/** What a week held besides its tasks. */
fun LookBack.sentences(): List<String> = buildList {
    habits.forEach { (title, count) -> add("$title: ${times(count)}.") }
    if (moved > 0) add("You moved for ${minutesLabel(moved)}.")
    if (focused > 0) add("You focused for ${minutesLabel(focused)}.")
    if (goodNights > 0) add(if (goodNights == 1) "You slept well on 1 night." else "You slept well on $goodNights nights.")
    if (brightDays > 0) add(if (brightDays == 1) "1 day was bright." else "$brightDays days were bright.")
}

fun Design.label(): String = when (this) { Design.GLASS -> "Full glass"; Design.CLAY -> "Clay"; Design.PAPER -> "Paper" }

fun Letters.label(): String = when (this) { Letters.ROUND -> "Round"; Letters.SIMPLE -> "Simple"; Letters.HAND -> "Handwriting"; Letters.CLEAR -> "Easy to read" }

fun Water.label(): String = when (this) {
    Water.LAGOON -> "Lagoon"
    Water.KELP -> "Kelp forest"
    Water.SALT -> "Salt lake"
    Water.GLOW -> "Night glow"
    Water.FOG -> "Fog"
}

fun StillOpen.sentence(): String = listOfNotNull(
    when (habits) { 0 -> null; 1 -> "1 habit"; else -> "$habits habits" },
    when (routine) { null -> null; Half.MORNING -> "your morning routine"; Half.EVENING -> "your evening routine" },
    when (doses) { 0 -> null; 1 -> "1 medicine"; else -> "$doses medicines" },
).let { parts -> if (parts.size < 3) parts.joinToString(" and ") else parts.dropLast(1).joinToString(", ") + " and " + parts.last() }

/** For a reminder: "3 pm, in 10 minutes". */
fun Task.startLabel(now: LocalDateTime): String {
    val left = minutesUntilStart(now) ?: return ""
    val soon = when {
        left > 1 -> "in $left minutes"
        left == 1 -> "in 1 minute"
        left == 0 -> "now"
        left > -60 -> "started ${-left} min ago"
        else -> "earlier today"
    }
    return "${time!!.label()}, $soon"
}

fun Island.label(): String = when (this) {
    Island.PEBBLE_COVE -> "Pebble Cove"
    Island.GULL_ROCK -> "Gull Rock"
    Island.CLOVER_ISLE -> "Clover Isle"
    Island.LAMPLIGHT_POINT -> "Lamplight Point"
    Island.DRIFTWOOD_BAY -> "Driftwood Bay"
    Island.SHELL_SANDS -> "Shell Sands"
    Island.STRIPE_HARBOUR -> "Stripe Harbour"
    Island.PINE_HOLM -> "Pine Holm"
    Island.SINGING_ARCH -> "Singing Arch"
    Island.FIREFLY_KEY -> "Firefly Key"
    Island.CAPTAINS_REST -> "Captain's Rest"
    Island.STAR_ATOLL -> "Star Atoll"
}

fun Gift.label(): String = when (this) {
    Gift.SCARF -> "a scarf"
    Gift.FLAG -> "a flag"
    Gift.FLOWER -> "a flower"
    Gift.LANTERN -> "a lantern"
    Gift.STRAW_HAT -> "a straw hat"
    Gift.SHELLS -> "a shell necklace"
    Gift.STRIPES -> "a striped sail"
    Gift.WOOL_HAT -> "a woolly hat"
    Gift.BOW_TIE -> "a bow tie"
    Gift.LIGHTS -> "a string of lights"
    Gift.CAPTAIN -> "a captain's hat"
    Gift.STARS -> "a sail full of stars"
}

/** How far the next island is, without a number. */
fun Voyage.line(): String = when {
    next == null -> "You have seen every island. The sea is still yours."
    part == 0f && found.isEmpty() -> "Finish a task and the boat sets off."
    part < 0.34f -> "You have just set off."
    part < 0.75f -> "You are well on your way."
    else -> "Land is in sight."
}

/** A title and a line for the reminder about a bill or a birthday. */
fun DayReminder.words(today: LocalDate): Pair<String, String> =
    bill?.let { "${it.title}, ${rupees(it.paise)}" to (if (it.due < today) "It ${it.dueLabel(today)}" else "Due ${it.due.label(today)}") }
        ?: birthday!!.let { it.sentence(date) to date.label(today).replaceFirstChar(Char::uppercase) }
