package tidewise.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import tidewise.core.Letters
import tidewise.core.Memo
import tidewise.core.Place
import tidewise.core.PlannerState
import tidewise.core.Settings
import tidewise.core.Sleep
import tidewise.core.Task
import tidewise.core.TextSize
import tidewise.core.careOn

/** What is different where a finger points. */
@OptIn(ExperimentalTestApi::class)
class PhoneTest : AppTesting() {
    private val backs = mutableListOf<Pair<Boolean, () -> Unit>>()
    private val phone = object : Computer by computer {
        override val touch = true

        @Composable
        override fun Back(on: Boolean, go: () -> Unit) { backs += on to go }
    }
    private val everything = Settings(reducedMotion = true, places = Place.entries.toSet())
    private val tab = SemanticsMatcher("is a tab") { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab }

    private fun show(settings: Settings = everything, width: Int = 411, height: Int = 914, screen: Screen = Screen.TODAY, check: ComposeUiTest.(AppModel) -> Unit) = runDesktopComposeUiTest(width, height) {
        val model = AppModel(PlannerState(lastDay = today, settings = settings, memos = listOf(Memo("n", "Trip", computer.time()))), today)
        setContent { App(model, phone, screen) }
        check(model)
    }

    /** Like Android: the latest one that is on. False when the app would be left. */
    private fun ComposeUiTest.back(): Boolean {
        // Only the last round of drawing counts.
        backs.clear()
        runOnIdle { redraw?.invoke() }
        waitForIdle()
        return backs.lastOrNull { it.first }?.also { runOnIdle(it.second); waitForIdle() } != null
    }
    private var redraw: (() -> Unit)? = null

    @Test
    fun tabsStandAtTheLowerEdgeOfANarrowScreen() {
        for (width in listOf(360, 411)) for (letters in Letters.entries) for (size in TextSize.entries) show(everything.copy(letters = letters, textSize = size), width) {
            val tabs = onAllNodes(tab).fetchSemanticsNodes()
            assertEquals(8, tabs.size)
            assertEquals(1, tabs.map { it.boundsInRoot.top }.toSet().size, "One row, $letters $size")
            assertTrue(tabs.all { it.boundsInRoot.top > 800 && it.boundsInRoot.width >= 44 && it.boundsInRoot.height >= 48 }, "$width $letters $size")
        }
        show(width = 820, height = 1300) { assertTrue(onAllNodes(tab).fetchSemanticsNodes().all { it.boundsInRoot.top < 60 }, "Beside the name on a tablet") }
    }

    @Test
    fun everyTabOpensAndTheLastLineIsAboveTheTabs() = show { _ ->
        for (screen in Screen.entries) {
            onAllNodes(tab)[screen.ordinal].performClick()
            waitForIdle()
            assertTrue(onAllNodes(tab).fetchSemanticsNodes()[screen.ordinal].config[SemanticsProperties.Selected], "$screen")
        }
        // Scrolled to the end, Settings still shows its last words.
        val page = onAllNodes(SemanticsMatcher("scrolls") { it.config.contains(SemanticsActions.ScrollBy) }).fetchSemanticsNodes().first()
        runOnIdle { page.config[SemanticsActions.ScrollBy].action!!(0f, 100_000f) }
        waitForIdle()
        val bar = onAllNodes(tab).fetchSemanticsNodes().first().boundsInRoot.top
        val last = onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { it.config.getOrNull(SemanticsProperties.Role) != Role.Tab }.maxOf { it.boundsInRoot.bottom }
        assertTrue(last <= bar, "$last $bar")
    }

    @Test
    fun aFingerFindsEveryButton() {
        for (screen in Screen.entries) show(screen = screen) {
            for (node in onAllNodes(hasClickAction()).fetchSemanticsNodes()) {
                val name = node.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                assertTrue(node.size.height >= 40, "$screen: $name is ${node.size.height} high")
            }
        }
    }

    @Test
    fun swipingOverTheSeaScrollsAndLeavesTheTide() = show { model ->
        val sea = onNodeWithContentDescription("Tide, your energy today")
        val before = model.state.energyOn(today)
        sea.performTouchInput { swipe(Offset(width * 0.8f, height * 0.7f), Offset(width * 0.8f, height * 0.2f)) }
        waitForIdle()
        assertEquals(before, model.state.energyOn(today))
        assertTrue(sea.fetchSemanticsNode().positionInRoot.y < 0f, "The page moved")
    }

    @Test
    fun theBuoyFollowsTheFinger() = show { model ->
        val sea = onNodeWithContentDescription("Tide, your energy today")
        val before = model.state.energyOn(today)
        val buoy = Offset(411 * 0.09f + 28f, 300 * (0.90f - (0.90f - 150f / 300f) * before / 100f) - 8f)
        sea.performTouchInput { swipe(buoy, buoy.copy(y = 268f)) }
        waitForIdle()
        assertTrue(model.state.energyOn(today) <= 5, "${model.state.energyOn(today)}")
        assertEquals(0f, sea.fetchSemanticsNode().positionInRoot.y)
    }

    @Test
    fun kelpIsPulledSidewaysOnly() = show { model ->
        fun slept() = model.state.careOn(today).sleep
        val kelp = onNodeWithContentDescription("How you slept")
        kelp.performTouchInput { swipe(Offset(80f, 30f), Offset(84f, -160f)) }
        waitForIdle()
        assertNull(slept())
        onNodeWithContentDescription("How you slept").performTouchInput { swipe(Offset(118f, 22f), Offset(30f, 24f)) }
        waitForIdle()
        assertEquals(Sleep.GOOD, slept())
    }

    @Test
    fun backGoesOneStepAtATime() = show(screen = Screen.NOTES) { model ->
        redraw = { model.settings { it.copy(dropSound = !it.dropSound) } }
        onNodeWithText("Trip").performClick()
        waitForIdle()
        assertNotNull(model.memo)
        assertTrue(back(), "Closes the note")
        assertNull(model.memo)
        assertTrue(back(), "Goes to Today")
        onNodeWithContentDescription("Tide, your energy today").assertExists()
        assertFalse(back(), "Leaves")
        runOnIdle { model.focusOpen = true }
        assertTrue(back())
        assertFalse(model.focusOpen)
        runOnIdle { model.startFocus(null, 25, 0) }
        assertFalse(back(), "Leaves while the time goes on")
        assertNotNull(model.focus)
    }

    @Test
    fun wordsFitTheDevice() = show(screen = Screen.SETTINGS) {
        onNodeWithText("Everything stays on this device", substring = true).assertExists()
        for (word in listOf("Ctrl", "tray", "computer")) onNodeWithText(word, substring = true).assertDoesNotExist()
    }

    @Test
    fun aDateIsNeverCutOffInTheSheet() {
        for (width in listOf(360, 411)) for (letters in Letters.entries) for (size in TextSize.entries) show(everything.copy(letters = letters, textSize = size), width) { model ->
            runOnIdle { model.add(Task("a", "Call mum", LocalDate(2026, 12, 28), LocalTime(12, 24))) }
            onNodeWithText("Call mum").performSemanticsAction(SemanticsActions.OnClick)
            waitForIdle()
            for (name in listOf("Day", "Time", "Minutes")) {
                val field = onNodeWithContentDescription(name)
                val lines = mutableListOf<TextLayoutResult>()
                runOnIdle { field.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(lines) }
                assertTrue(lines.single().size.width <= field.fetchSemanticsNode().size.width - 36, "$name $width $letters $size: ${lines.single().size.width} in ${field.fetchSemanticsNode().size.width}")
            }
        }
    }

    @Test
    fun openingATaskLeavesTheKeyboardAway() = show { model ->
        runOnIdle { model.add(Task("a", "Call mum", today)) }
        onNodeWithText("Call mum").performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        onNodeWithContentDescription("What").assertIsNotFocused()
    }

    @Test
    fun aNewTaskCanBeTypedAtOnce() = show(screen = Screen.CALENDAR) {
        onNodeWithText("Add a task").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        onNodeWithContentDescription("What").assertIsFocused()
    }

    @Test
    fun anEmptyDaySaysSoAgainAfterTheLastTaskIsGone() {
        for (still in listOf(true, false)) show(everything.copy(reducedMotion = still)) { model ->
            mainClock.autoAdvance = false
            fun nothing() = onNodeWithText("Nothing here yet.", substring = true)
            mainClock.advanceTimeBy(1000)
            nothing().assertExists()
            val high = nothing().fetchSemanticsNode().size.height
            runOnIdle { model.add(Task("a", "Call mum", today)) }
            mainClock.advanceTimeBy(3000)
            nothing().assertDoesNotExist()
            runOnIdle { model.delete(model.state.tasks.single()) }
            mainClock.advanceTimeBy(3000)
            assertEquals(high, nothing().fetchSemanticsNode().size.height, "still: $still")
        }
    }
}
