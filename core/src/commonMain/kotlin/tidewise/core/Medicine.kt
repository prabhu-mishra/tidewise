package tidewise.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlinx.serialization.Serializable

/** [dose] is in the words of the user. [days] uses 1 for Monday to 7 for Sunday. */
@Serializable
data class Medicine(
    val id: String,
    val title: String,
    val dose: String = "",
    val times: List<LocalTime>,
    val days: Set<Int> = (1..7).toSet(),
    val taken: Map<LocalDate, Set<LocalTime>> = emptyMap(),
) {
    fun isOn(date: LocalDate): Boolean = date.dayOfWeek.isoDayNumber in days
    fun isTaken(date: LocalDate, time: LocalTime): Boolean = time in taken[date].orEmpty()
}

/** One time of one medicine on one day. */
data class Dose(val medicine: Medicine, val date: LocalDate, val time: LocalTime)

fun PlannerState.saveMedicine(medicine: Medicine) = copy(medicines = medicines.with(medicine.copy(times = medicine.times.distinct().sorted())) { it.id })
fun PlannerState.removeMedicine(id: String) = copy(medicines = medicines.filter { it.id != id })

/** Only for days that have come. */
fun PlannerState.toggleDose(id: String, date: LocalDate, time: LocalTime, today: LocalDate): PlannerState = copy(
    medicines = medicines.map { medicine ->
        if (medicine.id != id || date > today || !medicine.isOn(date)) return@map medicine
        val now = medicine.taken[date].orEmpty().toggle(time)
        medicine.copy(taken = if (now.isEmpty()) medicine.taken - date else medicine.taken + (date to now))
    },
)

val PlannerState.showsMedicine: Boolean get() = Place.MY_DAY in settings.places && DayPart.MEDICINE in settings.parts

/** What is not taken yet on a day, whatever the tide. */
fun PlannerState.openDoses(date: LocalDate): List<Dose> =
    if (!showsMedicine) emptyList()
    else medicines.filter { it.isOn(date) }.flatMap { medicine -> medicine.times.filterNot { medicine.isTaken(date, it) }.map { Dose(medicine, date, it) } }

private const val DOSE = "medicine "
private fun Dose.key() = "$DOSE$date $time ${medicine.id}"

/** They look like tasks to the reminders. Those of yesterday can still be waiting after midnight. */
internal fun PlannerState.dosesToRemind(today: LocalDate): List<Task> = (openDoses(today.plusDays(-1)) + openDoses(today)).map { dose ->
    val title = if (settings.hideMedicine) "Time for your medicine" else listOf(dose.medicine.title, dose.medicine.dose).filter(String::isNotBlank).joinToString(", ")
    Task(dose.key(), title, dose.date, dose.time, fixed = true)
}

/** The dose behind a reminder that is still open, or null when it was for something else. */
fun PlannerState.doseOf(taskId: String, today: LocalDate): Dose? =
    if (!taskId.startsWith(DOSE)) null else (openDoses(today.plusDays(-1)) + openDoses(today)).firstOrNull { it.key() == taskId }
