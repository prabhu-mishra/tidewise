package tidewise.core

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed interface Decoded {
    /** [version] is the version of the file. The state is always the current one. */
    data class Ok(val state: PlannerState, val version: Int = STATE_VERSION) : Decoded
    data object Newer : Decoded
    data object Damaged : Decoded
}

private val json = Json {
    prettyPrint = true
    encodeDefaults = true
    ignoreUnknownKeys = true
    coerceInputValues = true
}

fun encodeState(state: PlannerState): String = json.encodeToString(PlannerState.serializer(), state)

fun decodeState(text: String): Decoded = try {
    val root = json.parseToJsonElement(text).jsonObject
    val version = root.getValue("version").jsonPrimitive.int
    when {
        version > STATE_VERSION -> Decoded.Newer
        version < 1 -> Decoded.Damaged
        else -> json.decodeFromJsonElement(PlannerState.serializer(), root).let { state ->
            if (!state.isSound()) Decoded.Damaged
            else Decoded.Ok(state.broughtUpFrom(version, root), version)
        }
    }
} catch (_: SerializationException) {
    Decoded.Damaged
} catch (_: IllegalArgumentException) {
    Decoded.Damaged
} catch (_: NoSuchElementException) {
    Decoded.Damaged
}

/** Fills in what an older file could not say yet. */
private fun PlannerState.broughtUpFrom(version: Int, root: JsonObject): PlannerState {
    var state = copy(version = STATE_VERSION)
    if (version < 4) state = state.withEarlierVoyage()
    // Version 6 replaced the switch for glass with a design.
    val glass = ((root["settings"] as? JsonObject)?.get("glass") as? JsonPrimitive)?.booleanOrNull
    if (version < 6 && glass == false) state = state.copy(settings = state.settings.copy(design = Design.PAPER))
    // Version 8 added a screen that an older file cannot have turned off.
    if (version < 8) state = state.copy(settings = state.settings.copy(places = state.settings.places + Place.NOTES))
    // Version 9 added a part that is on. Medicine and Home stay off until the user turns them on.
    if (version < 9) state = state.copy(settings = state.settings.copy(parts = state.settings.parts + DayPart.TIME_LEFT))
    return state
}

private fun PlannerState.isSound(): Boolean =
    tasks.distinctBy { it.id }.size == tasks.size &&
        tasks.all { it.id.isNotBlank() && it.title.isNotBlank() && it.minutes in MINUTES_RANGE } &&
        energy.values.all { it in 0..100 } &&
        care.values.all { it.cups >= 0 && it.moved >= 0 && it.focused >= 0 } &&
        sailed >= 0 && tasks.all { it.sailed >= 0 } &&
        bottles.distinctBy { it.id }.size == bottles.size &&
        listOf(habits.map { it.id to it.title }, routine.map { it.id to it.title }, workouts.map { it.id to it.title }, trackers.map { it.id to it.title },
            shopping.map { it.id to it.title }, bills.map { it.id to it.title }, spending.map { it.id to it.title }, medicines.map { it.id to it.title }, birthdays.map { it.id to it.name })
            .all { list -> list.distinctBy { it.first }.size == list.size && list.all { (id, title) -> id.isNotBlank() && title.isNotBlank() } } &&
        memos.distinctBy { it.id }.size == memos.size && memos.all { it.id.isNotBlank() } &&
        workouts.all { it.minutes in MINUTES_RANGE } && habits.all { it.days.isNotEmpty() && it.days.all { day -> day in 1..7 } } &&
        trackers.all { it.values.values.all { value -> value in 1..1440 } } &&
        bills.all { it.paise in 1..MOST_PAISE && it.every in EVERY_CHOICES && it.day in 1..31 } && spending.all { it.paise in 1..MOST_PAISE } &&
        medicines.all { it.times.isNotEmpty() && it.days.isNotEmpty() && it.days.all { day -> day in 1..7 } } &&
        birthdays.all { isDayOfYear(it.month, it.day) && it.before in BIRTHDAY_CHOICES } &&
        settings.lowBudget >= 0 && settings.mediumBudget >= 0 && settings.remindBefore in 0..1440
