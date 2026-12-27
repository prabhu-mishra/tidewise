package tidewise.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FormatTest {
    private val state = stateOf(
        task("a").copy(time = LocalTime(9, 30), fixed = false, repeat = Repeat.weekly(1, 5)),
        task("b", important = true).copy(done = true, doneOn = SUNDAY),
        energy = 40,
    )

    @Test
    fun savingAndLoadingChangesNothing() = assertEquals(Decoded.Ok(state), decodeState(encodeState(state)))

    @Test
    fun badFilesAreNoticed() {
        val good = encodeState(state)
        val bad = listOf("", "{}", "[]", "null", "{\"version\":{}}", good.dropLast(20), good.replace("2026-12-27", "2026-13-40"),
            good.replace("\"id\": \"b\"", "\"id\": \"a\""), good.replace("\"minutes\": 30", "\"minutes\": -4"))
        for (text in bad) assertEquals(Decoded.Damaged, decodeState(text), text.take(60))
    }

    @Test
    fun newerFilesAreLeftAlone() =
        assertEquals(Decoded.Newer, decodeState("{\"version\": 99, \"somethingElse\": true}"))

    @Test
    fun olderAndUnknownThemesBecomeLagoon() {
        val text = encodeState(state)
        val older = text.replace(Regex(",\\s*\"water\": \"LAGOON\",\\s*\"design\": \"GLASS\",\\s*\"corners\": \"MATCH\""), "")
        assertTrue("water" !in older)
        assertEquals(Decoded.Ok(state), decodeState(older))
        assertEquals(Decoded.Ok(state), decodeState(text.replace("LAGOON", "LAVA")))
    }

    @Test
    fun theOldSwitchForGlassBecomesADesign() {
        fun before(glass: Boolean) = encodeState(state).replace("\"version\": $STATE_VERSION", "\"version\": 5")
            .replace("\"design\": \"GLASS\"", "\"glass\": $glass").replace(Regex(",\\s*\"corners\": \"MATCH\""), "")
        assertTrue("design" !in before(true) && "corners" !in before(true))
        assertEquals(Decoded.Ok(state, 5), decodeState(before(true)))
        assertEquals(Decoded.Ok(state.copy(settings = state.settings.copy(design = Design.PAPER)), 5), decodeState(before(false)))
    }

    @Test
    fun aFileFromBeforeMyDayOpensWithEveryPartOn() {
        val text = encodeState(state).replace("\"version\": $STATE_VERSION", "\"version\": 6")
        val older = listOf("parts", "places", "habits", "routine", "workouts", "trackers").fold(text) { all, name -> all.replace(Regex(",\\s*\"$name\": \\[[^\\]]*]"), "") }
        assertTrue("habits" !in older && "parts" !in older)
        assertEquals(Decoded.Ok(state, 6), decodeState(older))
    }

    @Test
    fun everythingInMyDayIsKept() {
        val day = LocalDate(2026, 12, 28)
        val full = state.saveHabit(Habit("h", "Read", setOf(1, 3), "One page", LocalTime(20, 0), setOf(day)))
            .saveStep(RoutineStep("r", "Wash", Half.EVENING, true, setOf(day))).saveWorkout(Workout("w", "Walk", day, 20, Effort.LIGHT, true))
            .saveTracker(Tracker("t", "Coffee", TrackerKind.COUNT, mapOf(day to 2)))
            .let { it.copy(settings = it.settings.copy(parts = setOf(DayPart.HABITS), places = emptySet())) }
        assertEquals(Decoded.Ok(full), decodeState(encodeState(full)))
        assertEquals(Decoded.Damaged, decodeState(encodeState(full.copy(habits = full.habits + full.habits))))
    }

    @Test
    fun aFileFromBeforeNotesKeepsItsSwitchesAndGetsNotes() {
        fun with(vararg places: Place) = state.copy(settings = state.settings.copy(places = places.toSet()))
        var older = encodeState(with(Place.WEEK)).replace("\"version\": $STATE_VERSION", "\"version\": 7")
        for (name in listOf("letters", "textSize", "span")) older = older.replace(Regex(",\\s*\"$name\": \"[A-Z]*\""), "")
        older = older.replace(Regex(",\\s*\"memos\": \\[\\s*]"), "")
        assertTrue("memos" !in older && "letters" !in older && "span" !in older)
        assertEquals(Decoded.Ok(with(Place.WEEK, Place.NOTES), 7), decodeState(older))
        assertEquals(Decoded.Ok(with(Place.WEEK)), decodeState(encodeState(with(Place.WEEK))), "Turned off since")
    }

    @Test
    fun notesAndIconsAreKept() {
        val full = state.writeMemo("m", "Anna\n\"gift\" ₹200", kotlinx.datetime.LocalDateTime(2026, 12, 28, 9, 30)).pinMemo("m")
            .saveHabit(Habit("h", "Read", sign = Sign.BOOK)).saveTracker(Tracker("t", "Coffee", TrackerKind.COUNT, sign = Sign.CUP))
            .let { it.copy(settings = it.settings.copy(letters = Letters.HAND, textSize = TextSize.HUGE, span = Span.WEEK)) }
        assertEquals(Decoded.Ok(full), decodeState(encodeState(full)))
        assertEquals(Decoded.Damaged, decodeState(encodeState(full.copy(memos = full.memos + full.memos))))
        val strange = encodeState(full).replace("\"BOOK\"", "\"ROCKET\"")
        assertEquals(Decoded.Ok(full.saveHabit(Habit("h", "Read"))), decodeState(strange))
    }

    @Test
    fun aFileFromBeforeHomeGetsTimeLeftAndNothingElse() {
        val chosen = state.copy(settings = state.settings.copy(parts = setOf(DayPart.HABITS), places = setOf(Place.NOTES)))
        var older = encodeState(chosen).replace("\"version\": $STATE_VERSION", "\"version\": 8")
        for (name in listOf("home", "shopping", "bought", "bills", "spending", "medicines", "birthdays")) older = older.replace(Regex(",\\s*\"$name\": \\[[^\\]]*]"), "")
        older = older.replace(Regex(",\\s*\"hideMedicine\": false"), "")
        assertTrue(listOf("home", "bills", "hideMedicine").none { it in older })
        assertEquals(Decoded.Ok(chosen.copy(settings = chosen.settings.copy(parts = setOf(DayPart.HABITS, DayPart.TIME_LEFT))), 8), decodeState(older))
        assertEquals(Decoded.Ok(chosen), decodeState(encodeState(chosen)), "Turned off since")
        assertTrue(DayPart.MEDICINE !in Settings().parts && Place.HOME !in Settings().places)
    }

    @Test
    fun everythingAtHomeIsKept() {
        val day = LocalDate(2026, 12, 28)
        val full = state.addShopping(listOf("Milk" to "2 L", "Eggs" to "")) { "s" + newId() }.let { it.toggleShopping(it.shopping.last().id) }
            .saveBill(Bill("b", "Rent", 12_000_50, day, 3, reminded = day)).payBill("b", day, "p").saveSpend(Spend("c", "Chai", 2000, day, SpendKind.FOOD))
            .saveMedicine(Medicine("m", "Vitamin D", "1 tablet", listOf(LocalTime(8, 0), LocalTime(20, 30)), setOf(1, 2))).toggleDose("m", day, LocalTime(8, 0), day)
            .saveBirthday(Birthday("a", "Anna", 2, 29, 2004, 7, LocalDate(2027, 2, 28)))
        assertEquals(1, full.medicines.single().taken.size)
        assertEquals(Decoded.Ok(full), decodeState(encodeState(full)))
        val bad = listOf(full.copy(bills = full.bills + full.bills), full.copy(spending = full.spending.map { it.copy(paise = 0) }), full.copy(medicines = full.medicines.map { it.copy(times = emptyList()) }), full.copy(birthdays = full.birthdays.map { it.copy(day = 30) }))
        for (one in bad) assertEquals(Decoded.Damaged, decodeState(encodeState(one)))
    }

    @Test
    fun wordsAboutAWeekAreKeptAndAnOlderFileHasNone() {
        val full = state.writeWeek(LocalDate(2026, 12, 30), "Rain\nand soup")
        assertEquals(Decoded.Ok(full), decodeState(encodeState(full)))
        val older = encodeState(state).replace("\"version\": $STATE_VERSION", "\"version\": 9").replace(Regex(",\\s*\"weeks\": \\{\\s*}"), "")
        assertTrue("weeks" !in older)
        assertEquals(Decoded.Ok(state, 9), decodeState(older))
    }

    @Test
    fun anUnknownDesignBecomesGlass() =
        assertEquals(Decoded.Ok(state), decodeState(encodeState(state).replace("\"GLASS\"", "\"WOOD\"").replace("\"MATCH\"", "\"SPIKY\"")))
}
