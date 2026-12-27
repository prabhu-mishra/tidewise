package tidewise.app

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDateTime
import tidewise.core.Memo
import tidewise.core.lineAt
import tidewise.core.memosWith
import tidewise.core.newId
import tidewise.core.pinMemo
import tidewise.core.readTask
import tidewise.core.removeMemo
import kotlin.math.roundToInt

/** The list of notes and the open one, side by side when there is room. The open one reaches down to [bottom]. */
@Composable
fun NotesScreen(model: AppModel, now: () -> LocalDateTime, bottom: Dp, scroll: ScrollState) {
    var top by remember { mutableStateOf(0) }
    val high = with(LocalDensity.current) { (bottom - top.toDp()).coerceAtLeast(420.dp) }
    var search by rememberSaveable { mutableStateOf("") }
    val found = remember(model.state.memos, search) { model.state.memosWith(search) }
    val open = model.state.memos.firstOrNull { it.id == model.memo }
    DisposableEffect(Unit) { onDispose { model.openMemo(null) } }
    BoxWithConstraints {
        val both = maxWidth >= 800.dp
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (both || open == null) Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                PageTitle("Notes")
                Action("New note", { search = ""; model.startMemo(newId(), now()) }, weight = Weight.STRONG)
            }
            val list = @Composable { modifier: Modifier -> Memos(model, found, search, { search = it }, modifier) }
            val page = @Composable { modifier: Modifier -> if (open != null) key(open.id) { Page(model, open, now, if (both) null else ({ model.openMemo(null) }), high, { top = it + scroll.value }, modifier) } }
            if (!both) { if (open == null) list(Modifier) else page(Modifier) } else Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                list(Modifier.weight(1f))
                if (open != null) page(Modifier.weight(2f))
                else Column(Modifier.weight(2f).material(Part.PANEL).padding(20.dp)) { Text(if (model.state.memos.isEmpty()) "Write down anything that is not a task." else "Choose a note, or start a new one.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

@Composable
private fun Memos(model: AppModel, found: List<Memo>, search: String, onSearch: (String) -> Unit, modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (model.state.memos.isEmpty()) return@Column
    Field(search, onSearch, hint = "Search", inner = Modifier.semantics { contentDescription = "Search notes" })
    if (found.isEmpty()) Text("No note has these words.", Modifier.padding(8.dp))
    found.forEach { memo -> key(memo.id) { MemoRow(model, memo, memo.id == model.memo) } }
}

/** On its own, so that typing draws one row again and not all of them. */
@Composable
private fun MemoRow(model: AppModel, memo: Memo, on: Boolean) {
    val colors = MaterialTheme.colorScheme
    val soft = if (on) colors.onPrimary else colors.onSurfaceVariant
    val shape = MaterialTheme.shapes.medium
    Row(
        // A layer keeps its drawing, so a blinking cursor beside the list does not draw every row again.
        Modifier.graphicsLayer().fillMaxWidth().selectable(on, null, touch(shape, if (on) colors.onPrimary else colors.primary), role = Role.RadioButton) { model.openMemo(memo.id) }
            .material(if (on) Part.STRONG else Part.CARD, shape).padding(horizontal = 16.dp, vertical = 11.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(memo.title.ifEmpty { "Empty note" }, color = if (on) colors.onPrimary else colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(memo.changed.date.label(model.today), memo.preview).filter(String::isNotEmpty).joinToString(", "), color = soft, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (memo.pinned) Glyph(Icon.PIN, true, Modifier.semantics { contentDescription = "Pinned" }, ink = soft)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Page(model: AppModel, memo: Memo, now: () -> LocalDateTime, onBack: (() -> Unit)?, high: Dp, onPlace: (top: Int) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    var value by remember { mutableStateOf(TextFieldValue(memo.text, TextRange(memo.text.length))) }
    // Undo can change the words from outside.
    if (value.text != memo.text) value = TextFieldValue(memo.text, TextRange(memo.text.length))
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val line = lineAt(value.text, value.selection.start)
    Column(modifier.graphicsLayer(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onBack != null) Action("All notes", onBack)
            Action(if (memo.pinned) "Unpin" else "Pin", { model.change { it.pinMemo(memo.id) } })
            Action("Make this line a task", { readTask(line, model.today)?.let { model.addAll(listOf(it)) } }, enabled = readTask(line, model.today) != null)
            Action("Delete", { model.changeWithUndo("The note was deleted.") { it.removeMemo(memo.id) } }, weight = Weight.QUIET)
        }
        val shape = MaterialTheme.shapes.medium
        BasicTextField(
            value, { new -> value = new; model.writeMemo(memo.id, new.text, now()) }, interactionSource = interactions, cursorBrush = SolidColor(LocalSea.current.link),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Note" },
            decorationBox = { typing ->
                Box(
                    Modifier.fillMaxWidth().onGloballyPositioned { onPlace(it.positionInRoot().y.roundToInt()) }.heightIn(min = high).material(Part.FIELD, shape)
                        .then(if (focused) Modifier.border(2.dp, colors.primary, shape) else Modifier).padding(20.dp),
                ) {
                    if (value.text.isEmpty()) Text("The first line is the title.", color = colors.onSurfaceVariant)
                    typing()
                }
            },
        )
    }
}
