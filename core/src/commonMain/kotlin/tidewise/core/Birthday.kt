package tidewise.core

import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/** Days before a birthday on which a reminder can come. */
val BIRTHDAY_CHOICES = listOf(0, 1, 7)

/** [year] is the year of birth, if known. [reminded] is the birthday the last reminder was about. */
@Serializable
data class Birthday(val id: String, val name: String, val month: Int, val day: Int, val year: Int? = null, val before: Int = 0, val reminded: LocalDate? = null) {
    /** A birthday on 29 February comes on the 28th in other years. */
    fun inYear(year: Int): LocalDate {
        val first = LocalDate(year, month, 1)
        return first.plusDays(minOf(day, first.plusMonths(1).plusDays(-1).day) - 1)
    }

    fun nextFrom(date: LocalDate): LocalDate = inYear(date.year).let { if (it >= date) it else inYear(date.year + 1) }

    /** How old someone gets on [date], or null when that is not known. */
    fun ageOn(date: LocalDate): Int? = year?.let { date.year - it }?.takeIf { it > 0 }
}

private val LONGEST = listOf(31, 29, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)

fun isDayOfYear(month: Int, day: Int): Boolean = month in 1..12 && day in 1..LONGEST[month - 1]

fun PlannerState.saveBirthday(birthday: Birthday) = copy(birthdays = birthdays.with(birthday) { it.id })
fun PlannerState.removeBirthday(id: String) = copy(birthdays = birthdays.filter { it.id != id })

fun PlannerState.birthdaysOn(date: LocalDate): List<Birthday> = birthdays.filter { it.nextFrom(date) == date }.sortedBy { it.name }

/** Today and the next [COMING_DAYS] days. */
fun PlannerState.birthdaysComing(today: LocalDate): List<Pair<LocalDate, Birthday>> =
    birthdays.map { it.nextFrom(today) to it }.filter { it.first <= today.plusDays(COMING_DAYS) }.sortedWith(compareBy({ it.first }, { it.second.name }))
