package tidewise.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import kotlinx.datetime.LocalTime
import tidewise.core.DayPart
import tidewise.core.Medicine
import tidewise.core.newId
import tidewise.core.removeMedicine
import tidewise.core.saveMedicine

/** The same at every tide. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicinePart(model: AppModel, day: LocalDate) {
    var editing by remember { mutableStateOf<Medicine?>(null) }
    val all = model.state.medicines
    DayPanel("Medicine", DayPart.MEDICINE.icon, { Action("Add a medicine", { editing = Medicine(newId(), "", times = emptyList()) }, small = true) }) {
        val here = all.filter { it.isOn(day) }
        if (all.isEmpty()) Text("Write down what you take and when. Tidewise reminds you, and gives no medical advice.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else if (here.isEmpty()) Text("Nothing on this day.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        here.forEach { medicine -> key(medicine.id) { MedicineRow(medicine, day, model) { editing = medicine } } }
        val others = all - here.toSet()
        if (others.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Small("On other days:")
            others.forEach { Action(it.title, { editing = it }, weight = Weight.QUIET, small = true) }
        }
    }
    editing?.let { medicine -> MedicineSheet(medicine, model, isNew = all.none { it.id == medicine.id }) { editing = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MedicineRow(medicine: Medicine, day: LocalDate, model: AppModel, onOpen: () -> Unit) =
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Column(Modifier.clickable(null, touch(MaterialTheme.shapes.small), role = Role.Button, onClickLabel = "Change this medicine", onClick = onOpen).padding(vertical = 4.dp, horizontal = 6.dp)) {
            Text(medicine.title)
            if (medicine.dose.isNotBlank()) Small(medicine.dose)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            medicine.times.forEach { time ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PoolMark(medicine.isTaken(day, time), day <= model.today, "${medicine.title}, ${time.label()}") { model.tickDose(medicine, day, time) }
                    Small(time.label())
                }
            }
        }
    }

/** Reads "8 am, 9 pm". Null when one of them is not a time. */
internal fun readTimes(text: String, today: LocalDate): List<LocalTime>? =
    text.split(',').map(String::trim).filter(String::isNotEmpty).map { readTime(it, today) ?: return null }.distinct().sorted()

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MedicineSheet(medicine: Medicine, model: AppModel, isNew: Boolean, onClose: () -> Unit) = Sheet(onClose) {
    var title by remember { mutableStateOf(medicine.title) }
    var dose by remember { mutableStateOf(medicine.dose) }
    var at by remember { mutableStateOf(medicine.times.joinToString(", ") { it.label() }) }
    var days by remember { mutableStateOf(medicine.days) }
    val times = readTimes(at, model.today)
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    Text(if (isNew) "New medicine" else "Change this medicine", style = MaterialTheme.typography.headlineMedium)
    Field(title, { title = it }, name = "What", hint = "Its name", inner = Modifier.focusRequester(first))
    Field(dose, { dose = it }, name = "How much", hint = "As it was told to you", help = "In your own words. You can leave it empty.")
    Field(at, { at = it }, name = "At", hint = "8 am, 9 pm", wrong = times == null, help = if (times == null) "Try 8 am, 9 pm" else "One or more times. A reminder comes at each.")
    Small("On")
    DayChoice(days) { days = it }
    SheetButtons(title.isNotBlank() && !times.isNullOrEmpty(), if (isNew) null else ({ model.changeWithUndo("\"${medicine.title}\" was deleted.") { it.removeMedicine(medicine.id) }; onClose() }), onClose) {
        model.change { it.saveMedicine(medicine.copy(title = title.trim(), dose = dose.trim(), times = times.orEmpty(), days = days)) }
        onClose()
    }
}
