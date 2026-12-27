package tidewise.app

import androidx.compose.foundation.layout.height
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runDesktopComposeUiTest
import tidewise.core.Design
import tidewise.core.Letters
import tidewise.core.Memo
import tidewise.core.Place
import tidewise.core.PlannerState
import tidewise.core.Settings
import tidewise.core.Span
import tidewise.core.TextSize
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class InLineTest : AppTesting() {
    private val everything = Settings(reducedMotion = true, places = Place.entries.toSet())

    private fun show(settings: Settings, screen: Screen, width: Int = 1240, height: Int = 900, memos: List<Memo> = emptyList(), check: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width, height) {
        val model = AppModel(PlannerState(lastDay = today, settings = settings, memos = memos), today)
        model.openMemo(memos.firstOrNull()?.id)
        setContent { App(model, computer, screen) }
        check()
    }

    private fun title(settings: Settings, screen: Screen, width: Int): Rect {
        var found = Rect.Zero
        show(settings, screen, width) { found = onAllNodes(isHeading()).fetchSemanticsNodes().first().boundsInRoot }
        return found
    }

    /** Settings has a short title at every width, so the others have to match it. */
    private fun titlesAreInLine(settings: Settings, width: Int) {
        val wanted = title(settings, Screen.SETTINGS, width)
        for (screen in Screen.entries) if (screen != Screen.TODAY) for (span in if (screen == Screen.CALENDAR) Span.entries else listOf(Span.WEEK)) {
            val at = title(settings.copy(span = span), screen, width)
            assertEquals(wanted.top, at.top, 0.6f, "$screen $span is higher or lower, ${settings.letters} ${settings.textSize} $width")
            assertEquals(wanted.left, at.left, 0.6f, "$screen $span is further to one side, ${settings.letters} ${settings.textSize} $width")
        }
    }

    @Test
    fun titlesStandInOnePlaceOnEveryScreen() {
        for (width in listOf(420, 1240, 1920)) titlesAreInLine(everything, width)
    }

    @Test
    fun alsoWithOtherLetters() {
        for (size in TextSize.entries) titlesAreInLine(everything.copy(textSize = size), 1240)
        for (letters in Letters.entries) titlesAreInLine(everything.copy(letters = letters), 1240)
    }

    @Test
    fun panelsBesideEachOtherHaveTheirTitlesInLine() {
        for (size in TextSize.entries) show(everything.copy(textSize = size), Screen.HOME, 1480) {
            val tops = listOf("Shopping", "Bills", "Spending").map { onNodeWithText(it).fetchSemanticsNode().boundsInRoot.top }
            assertEquals(List(3) { tops[0] }, tops, "$size")
        }
    }

    @Test
    fun aNoteFillsAHighWindow() {
        val memo = Memo("a", "Trip\ntorch", computer.time())
        for ((width, height) in listOf(1240 to 900, 1920 to 1400, 420 to 1000)) show(everything, Screen.NOTES, width, height, listOf(memo)) {
            waitForIdle()
            assertEquals(height - 20f, onNode(hasContentDescription("Note") and hasSetTextAction()).fetchSemanticsNode().boundsInRoot.bottom, 1f, "$width $height")
        }
        show(everything, Screen.NOTES, 1240, 400, listOf(memo)) { assertEquals(420, onNode(hasContentDescription("Note") and hasSetTextAction()).fetchSemanticsNode().size.height) }
    }

    @Test
    fun designsStandBesideEachOther() {
        for (size in TextSize.entries) show(everything.copy(textSize = size), Screen.SETTINGS, 420) {
            val tops = Design.entries.map { onNodeWithText(it.label()).fetchSemanticsNode().boundsInRoot.top }
            assertEquals(List(3) { tops[0] }, tops, "$size")
        }
    }
}
