package tidewise.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.serialization.Serializable

const val STATE_VERSION = 10
val MINUTES_RANGE = 5..600

@Serializable
enum class Effort { LIGHT, MEDIUM, HEAVY }

fun effortFor(minutes: Int): Effort = when {
    minutes <= 15 -> Effort.LIGHT
    minutes <= 45 -> Effort.MEDIUM
    else -> Effort.HEAVY
}

/** A small part of a task. */
@Serializable
data class Step(val text: String, val done: Boolean = false)

@Serializable
data class Task(
    val id: String,
    val title: String,
    val date: LocalDate,
    val time: LocalTime? = null,
    val minutes: Int = 30,
    val effort: Effort = effortFor(minutes),
    val important: Boolean = false,
    /** Never moved by a suggestion. On by default for anything with a time. */
    val fixed: Boolean = time != null,
    val done: Boolean = false,
    val doneOn: LocalDate? = null,
    /** The day the user chose "Float it back". */
    val pinnedOn: LocalDate? = null,
    val repeat: Repeat? = null,
    /** The date the repeat rule gave this occurrence, even if it was moved since. */
    val scheduled: LocalDate = date,
    /** The occurrence created when this one was finished. */
    val nextId: String? = null,
    val steps: List<Step> = emptyList(),
    /** How far finishing this one sailed. */
    val sailed: Int = 0,
)

@Serializable
enum class ThemeChoice { SYSTEM, LIGHT, DARK }

@Serializable
enum class Water { LAGOON, KELP, SALT, GLOW, FOG }

/** What cards, panels and buttons are made of. */
@Serializable
enum class Design { GLASS, CLAY, PAPER }

/** How round everything is. */
@Serializable
enum class Corners { MATCH, SLIGHT, ROUND, FULL }

/** The letters everything is written in. */
@Serializable
enum class Letters { ROUND, SIMPLE, HAND, CLEAR }

@Serializable
enum class TextSize(val percent: Int) { SMALL(90), NORMAL(100), LARGE(115), HUGE(130) }

/** What the Calendar shows. */
@Serializable
enum class Span { WEEK, MONTH }

/** Icons to choose from for a habit or a tracker. */
@Serializable
enum class Sign { DROP, CUP, POT, APPLE, PILL, HEART, SMILE, SUN, MOON, BED, HOUSE, LEAF, FLOWER, PAW, FISH, SHOE, BIKE, DUMBBELL, BOOK, PEN, MUSIC, PHONE, STAR, BOX }

/** What to hear while focusing. */
@Serializable
enum class Ambience { NONE, RAIN, SEA, NIGHT }

@Serializable
data class Settings(
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val mediumBudget: Int = 180,
    val lowBudget: Int = 45,
    val reducedMotion: Boolean = false,
    val water: Water = Water.LAGOON,
    val design: Design = Design.GLASS,
    val corners: Corners = Corners.MATCH,
    val reminders: Boolean = true,
    /** Minutes before the start. */
    val remindBefore: Int = 10,
    /** True once the user knows that closing the window keeps Tidewise in the tray. */
    val knowsTray: Boolean = false,
    val care: Set<Care> = Care.entries.toSet(),
    val ambience: Ambience = Ambience.NONE,
    /** A drop when a task is finished. */
    val dropSound: Boolean = false,
    /** False keeps the sky at midday. */
    val skyFollowsClock: Boolean = true,
    val parts: Set<DayPart> = DayPart.entries.toSet() - DayPart.MEDICINE,
    val places: Set<Place> = Place.entries.toSet() - Place.HOME,
    val home: Set<HomePart> = HomePart.entries.toSet(),
    /** Keeps the names of medicines out of reminders. */
    val hideMedicine: Boolean = false,
    val letters: Letters = Letters.ROUND,
    val textSize: TextSize = TextSize.NORMAL,
    val span: Span = Span.MONTH,
)

@Serializable
data class PlannerState(
    val version: Int = STATE_VERSION,
    val tasks: List<Task> = emptyList(),
    val energy: Map<LocalDate, Int> = emptyMap(),
    val lastDay: LocalDate,
    val settings: Settings = Settings(),
    val care: Map<LocalDate, DayCare> = emptyMap(),
    /** The whole voyage. It never gets smaller, except when a finished task is taken back. */
    val sailed: Int = 0,
    val wearing: Set<Gift> = emptySet(),
    val bottles: List<Bottle> = emptyList(),
    val habits: List<Habit> = emptyList(),
    val routine: List<RoutineStep> = emptyList(),
    val workouts: List<Workout> = emptyList(),
    val trackers: List<Tracker> = emptyList(),
    val memos: List<Memo> = emptyList(),
    val shopping: List<ShopItem> = emptyList(),
    /** Names of things bought before, the latest first. */
    val bought: List<String> = emptyList(),
    val bills: List<Bill> = emptyList(),
    val spending: List<Spend> = emptyList(),
    val medicines: List<Medicine> = emptyList(),
    val birthdays: List<Birthday> = emptyList(),
    /** The user's own words about a week, by its Monday. */
    val weeks: Map<LocalDate, String> = emptyMap(),
) {
    fun energyOn(date: LocalDate): Int = energy[date] ?: 100
}
