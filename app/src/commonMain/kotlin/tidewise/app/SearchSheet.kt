package tidewise.app

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import tidewise.core.Found
import tidewise.core.FoundKind
import tidewise.core.PlannerState
import tidewise.core.find
import tidewise.core.rupees
import tidewise.core.search

private const val OF_EACH = 5

/** Looks through everything. The words are forgotten when it closes. */
@Composable
fun SearchSheet(model: AppModel, onClose: () -> Unit, onOpen: (Found) -> Unit) = Sheet(onClose) {
    var words by remember { mutableStateOf("") }
    val found = remember(words, model.state) { model.state.search(words, model.today) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    val focus = LocalFocusManager.current
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    Text("Search", style = MaterialTheme.typography.headlineMedium)
    Field(
        words, { words = it }, hint = "Any words", onDone = { found.values.firstOrNull()?.firstOrNull()?.let(onOpen) },
        inner = Modifier.focusRequester(first).semantics { contentDescription = "Search everything" }.onPreviewKeyEvent { event ->
            (event.key == Key.DirectionDown && found.isNotEmpty()).also { if (it && event.type == KeyEventType.KeyDown) focus.moveFocus(FocusDirection.Next) }
        },
    )
    // Always as high, so the box stays where it is while typing.
    val room = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    Column(Modifier.fillMaxWidth().height((room - 260.dp).coerceIn(160.dp, 440.dp)).verticalScroll(remember(words) { ScrollState(0) }), Arrangement.spacedBy(2.dp)) {
        if (words.isBlank()) Text("Tasks, notes, bills, birthdays and more.", color = soft)
        else if (found.isEmpty()) Text("Nothing has these words.", color = soft)
        found.forEach { (kind, all) ->
            Text(kind.label(), Modifier.padding(start = 8.dp, top = 10.dp), style = MaterialTheme.typography.bodySmall, color = soft)
            all.take(OF_EACH).forEach { one -> Row(one, model) { onOpen(one) } }
            if (all.size > OF_EACH) Text("${all.size - OF_EACH} more. Another word finds them.", Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = soft)
        }
    }
}

@Composable
private fun Row(found: Found, model: AppModel, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(null, touch(MaterialTheme.shapes.small), role = Role.Button, onClickLabel = "Open", onClick = onClick).padding(horizontal = 8.dp, vertical = 7.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Glyph(found.kind.icon(), found.kind == FoundKind.FINISHED, ink = MaterialTheme.colorScheme.primary)
    Column(Modifier.weight(1f)) {
        Text(found.title.ifEmpty { "Empty note" }, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val line = found.line.ifEmpty { model.state.about(found, model.today) }
        if (line.isNotEmpty()) Text(line, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun FoundKind.label(): String = when (this) {
    FoundKind.TASK -> "Tasks"
    FoundKind.NOTE -> "Notes"
    FoundKind.BIRTHDAY -> "Birthdays"
    FoundKind.BILL -> "Bills"
    FoundKind.HABIT -> "Habits"
    FoundKind.MEDICINE -> "Medicine"
    FoundKind.SHOPPING -> "Shopping list"
    FoundKind.SPENDING -> "Spending"
    FoundKind.FINISHED -> "Finished tasks"
}

private fun FoundKind.icon(): Icon = when (this) {
    FoundKind.TASK -> Icon.LIST
    FoundKind.NOTE, FoundKind.BILL -> Icon.NOTES
    FoundKind.BIRTHDAY -> Icon.CAKE
    FoundKind.HABIT -> Icon.POOLS
    FoundKind.MEDICINE -> Icon.PILL
    FoundKind.SHOPPING -> Icon.CART
    FoundKind.SPENDING -> Icon.COIN
    FoundKind.FINISHED -> Icon.MY_DAY
}

/** The small line under something that was found. */
private fun PlannerState.about(found: Found, today: LocalDate): String = when (found.kind) {
    FoundKind.TASK -> find(found.id)?.let { "${it.date.label(today)}, ${it.details()}" }
    FoundKind.FINISHED -> find(found.id)?.let { "done ${(it.doneOn ?: it.date).label(today)}" }
    FoundKind.NOTE -> memos.firstOrNull { it.id == found.id }?.let { it.preview.ifEmpty { it.changed.date.label(today) } }
    FoundKind.BIRTHDAY -> birthdays.firstOrNull { it.id == found.id }?.nextFrom(today)?.label(today)
    FoundKind.BILL -> bills.firstOrNull { it.id == found.id }?.let { "${rupees(it.paise)}, ${it.dueLabel(today)}" }
    FoundKind.MEDICINE -> medicines.firstOrNull { it.id == found.id }?.dose
    FoundKind.SHOPPING -> shopping.firstOrNull { it.id == found.id }?.let { listOf(it.amount, if (it.got) "got it" else "").filter(String::isNotEmpty).joinToString(", ") }
    FoundKind.SPENDING -> spending.firstOrNull { it.id == found.id }?.let { "${rupees(it.paise)}, ${it.date.label(today)}" }
    FoundKind.HABIT -> null
}.orEmpty()
