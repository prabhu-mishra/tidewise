package tidewise.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import tidewise.core.BIRTHDAY_CHOICES
import tidewise.core.Birthday
import tidewise.core.removeBirthday
import tidewise.core.saveBirthday

fun Birthday.sentence(on: LocalDate): String = ageOn(on)?.let { "$name turns $it" } ?: "$name's birthday"

/** One birthday on one day. Pressing it opens it. */
@Composable
fun BirthdayRow(birthday: Birthday, on: LocalDate, tight: Boolean = false, onOpen: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(null, touch(MaterialTheme.shapes.small), role = Role.Button, onClickLabel = "Change this birthday", onClick = onOpen).padding(if (tight) 3.dp else 6.dp),
    Arrangement.spacedBy(if (tight) 5.dp else 9.dp), Alignment.CenterVertically,
) {
    Glyph(Icon.CAKE, true, ink = MaterialTheme.colorScheme.primary)
    Text(birthday.sentence(on), Modifier.weight(1f), style = if (tight) MaterialTheme.typography.bodySmall else LocalTextStyle.current)
}

@Composable
fun BirthdaySheet(birthday: Birthday, model: AppModel, isNew: Boolean, onClose: () -> Unit) = Sheet(onClose) {
    var name by remember { mutableStateOf(birthday.name) }
    // A year with a 29 February.
    var dayText by remember { mutableStateOf(birthday.inYear(2028).short()) }
    var yearText by remember { mutableStateOf(birthday.year?.toString().orEmpty()) }
    var before by remember { mutableStateOf(birthday.before) }
    val date = readDate(dayText, model.today)
    val year = yearText.toIntOrNull()
    val yearIsFine = yearText.isBlank() || year in 1900..model.today.year
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    Text(if (isNew) "New birthday" else "Change this birthday", style = MaterialTheme.typography.headlineMedium)
    Field(name, { name = it }, name = "Who", hint = "A name", inner = Modifier.focusRequester(first))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Field(dayText, { dayText = it }, Modifier.weight(1f), name = "Day", wrong = date == null, help = if (date == null) "Try 5 jan" else "Day and month")
        Field(yearText, { yearText = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), name = "Born in", hint = "2007", wrong = !yearIsFine, help = if (yearIsFine) "Optional" else "Try 2007")
    }
    Small("Remind me")
    Segments(BIRTHDAY_CHOICES.map { it to when (it) { 0 -> "On the day"; 1 -> "A day before"; else -> "A week before" } }, before, { before = it }, small = true)
    SheetButtons(name.isNotBlank() && date != null && yearIsFine, if (isNew) null else ({ model.changeWithUndo("${birthday.name}'s birthday was deleted.") { it.removeBirthday(birthday.id) }; onClose() }), onClose) {
        model.change { it.saveBirthday(birthday.copy(name = name.trim(), month = date!!.month.ordinal + 1, day = date.day, year = year, before = before)) }
        onClose()
    }
}
