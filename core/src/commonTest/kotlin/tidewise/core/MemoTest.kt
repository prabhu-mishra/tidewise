package tidewise.core

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class MemoTest {
    private val empty = PlannerState(lastDay = LocalDate(2026, 12, 28))
    private fun at(minute: Int) = LocalDateTime(2026, 12, 28, 10, minute)

    @Test
    fun theTitleIsTheFirstLineWithWords() {
        val memo = Memo("a", "\n  \n Trip to the hills \n\npack a torch\nmaps", at(0))
        assertEquals("Trip to the hills" to "pack a torch", memo.title to memo.preview)
        assertEquals("" to "", Memo("b", " \n", at(0)).run { title to preview })
    }

    @Test
    fun typingChangesOneNoteOnly() {
        val state = empty.writeMemo("a", "one", at(0)).writeMemo("b", "two", at(1)).writeMemo("a", "one more", at(2))
        assertEquals(listOf("one more", "two"), state.memosWith("").map { it.text })
        assertSame(state, state.writeMemo("a", "one more", at(9)), "Nothing was typed")
        assertEquals(listOf("b", "a"), state.pinMemo("b").memosWith("").map { it.id })
        assertEquals(listOf("b"), state.removeMemo("a").memos.map { it.id })
    }

    @Test
    fun onlyNotesWithoutWordsGoByThemselves() {
        val state = empty.writeMemo("a", " \n ", at(0)).writeMemo("b", "x", at(0)).writeMemo("c", "", at(0))
        assertEquals(listOf("b", "c"), state.clearEmptyMemos(open = "c").memos.map { it.id })
        assertEquals(listOf("b"), state.clearEmptyMemos().memos.map { it.id })
    }

    @Test
    fun searchNeedsEveryWord() {
        val state = empty.writeMemo("a", "Gifts\nAnna: a scarf", at(0)).writeMemo("b", "Anna called", at(1))
        assertEquals(listOf("a"), state.memosWith("anna  gift").map { it.id })
        assertEquals(2, state.memosWith("ANNA ").size)
        assertEquals(0, state.memosWith("bob").size)
    }

    @Test
    fun theLineOfTheCursorCanBecomeATask() {
        val text = "Plan\n- dentist tue 9am\n\n[ ] buy milk"
        assertEquals("Plan", lineAt(text, 0))
        assertEquals("Plan", lineAt(text, 4))
        assertEquals("dentist tue 9am", lineAt(text, 5))
        assertEquals("dentist tue 9am", lineAt(text, 12))
        assertEquals("", lineAt(text, 23))
        assertEquals("buy milk", lineAt(text, text.length))
        assertEquals("", lineAt("", 0))
        assertEquals("-5 degrees", lineAt("-5 degrees", 3))
    }
}
