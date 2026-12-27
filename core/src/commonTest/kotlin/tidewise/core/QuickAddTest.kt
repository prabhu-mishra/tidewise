package tidewise.core

import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class QuickAddTest {
    private fun check(
        text: String, title: String, date: String = "2026-12-27", time: String? = null, minutes: Int = 30,
        important: Boolean = false, repeat: Repeat? = null, effort: Effort = effortFor(minutes),
    ) {
        val clock = time?.let(LocalTime::parse)
        assertEquals(
            Task("id", title, day(date), clock, minutes, effort, important, fixed = clock != null, repeat = repeat),
            readTask(text, SUNDAY, "id"), text,
        )
    }

    @Test
    fun plainText() {
        check("laundry", "Laundry")
        check("  buy   2 apples ", "Buy 2 apples")
        check("buy light bulbs", "Buy light bulbs")
    }

    @Test
    fun timesAreFixed() {
        check("doctor 3pm 1h", "Doctor", time = "15:00", minutes = 60)
        check("dentist tue 9am", "Dentist", "2026-12-29", "09:00")
        check("gym tomorrow 18:00", "Gym", "2026-12-28", "18:00")
        check("lunch at 12pm", "Lunch", time = "12:00")
        check("sleep 12am", "Sleep", time = "00:00")
        check("call 13pm", "Call 13pm")
    }

    @Test
    fun lengthAndMarks() {
        check("call mum 10 min !", "Call mum", minutes = 10, important = true)
        check("send report!", "Send report", important = true)
        check("finish deck 1.5h heavy", "Finish deck", minutes = 90, effort = Effort.HEAVY)
        check("walk 1h 15m", "Walk", minutes = 75)
        check("nap 1 min", "Nap", minutes = 5)
    }

    @Test
    fun dates() {
        for (text in listOf("pay rent jan 5", "pay rent 5 jan", "pay rent 2027-01-05", "pay rent on January 5th")) {
            check(text, "Pay rent", "2027-01-05")
        }
        check("party dec 31", "Party", "2026-12-31")
        check("read sun", "Read", "2027-01-03")
        check("leap feb 29", "Leap", "2028-02-29")
        check("call sam feb 30", "Call sam feb 30")
        check("log 2027-13-01", "Log 2027-13-01")
    }

    @Test
    fun repeats() {
        check("standup every monday 9am", "Standup", "2026-12-28", "09:00", repeat = Repeat.weekly(1))
        check("gym every mon wed fri 7am", "Gym", "2026-12-28", "07:00", repeat = Repeat.weekly(1, 3, 5))
        check("gym every mon, wed and fri", "Gym", "2026-12-28", repeat = Repeat.weekly(1, 3, 5))
        check("water plants every day", "Water plants", repeat = Repeat.Daily)
        check("pay rent every month jan 31", "Pay rent", "2027-01-31", repeat = Repeat.monthly(31))
        check("call home every sunday", "Call home", repeat = Repeat.weekly(7))
        check("inbox every weekday", "Inbox", "2026-12-28", repeat = Repeat.weekly(1, 2, 3, 4, 5))
        check("clean weekly", "Clean", repeat = Repeat.weekly(7))
    }

    @Test
    fun nothingLeftForATitle() {
        for (text in listOf("", "   ", "tomorrow 9am", "!")) assertNull(readTask(text, SUNDAY), text)
        assertEquals(listOf("A", "B"), readTasks("a\n\nb tomorrow", SUNDAY).map { it.title })
    }
}
