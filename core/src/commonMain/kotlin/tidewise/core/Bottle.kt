package tidewise.core

import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/** A message to yourself, for a later day. */
@Serializable
data class Bottle(val id: String, val text: String, val written: LocalDate, val opens: LocalDate, val opened: Boolean = false)

/** Ready to be opened, the oldest first. */
fun PlannerState.washedUp(today: LocalDate): List<Bottle> = bottles.filter { !it.opened && it.opens <= today }.sortedBy { it.opens }

fun PlannerState.throwBottle(text: String, today: LocalDate, opens: LocalDate, id: String = newId()): PlannerState =
    if (text.isBlank()) this else copy(bottles = bottles + Bottle(id, text.trim(), today, maxOf(opens, today.plusDays(1))))

fun PlannerState.openBottle(id: String): PlannerState = copy(bottles = bottles.map { if (it.id == id) it.copy(opened = true) else it })
fun PlannerState.removeBottle(id: String): PlannerState = copy(bottles = bottles.filter { it.id != id })
