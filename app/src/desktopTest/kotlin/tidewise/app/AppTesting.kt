package tidewise.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import tidewise.core.PlannerState
import tidewise.core.Settings
import tidewise.core.add
import tidewise.core.readTask

@OptIn(ExperimentalTestApi::class)
open class AppTesting {
    protected val today = LocalDate(2026, 12, 27)
    protected var clockMillis = 0L
    protected val told = mutableListOf<String>()
    protected val computer = object : Computer {
        override val place = "a folder"
        override fun export() = Unit
        override fun import() = Unit
        override fun time() = LocalDateTime(2026, 12, 27, 22, 30)
        override fun millis() = clockMillis
        override fun tell(title: String, text: String) { told += text }
    }

    protected fun start(vararg lines: String, still: Boolean = true, check: ComposeUiTest.(AppModel) -> Unit) = runComposeUiTest {
        val empty = PlannerState(lastDay = today, settings = Settings(reducedMotion = still))
        val model = AppModel(lines.foldIndexed(empty) { i, state, line -> state.add(readTask(line, today, "t$i")!!) }, today)
        setContent { App(model, computer) }
        check(model)
    }
}
