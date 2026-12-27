package tidewise.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import tidewise.core.Bill
import tidewise.core.EVERY_CHOICES
import tidewise.core.HomePart
import tidewise.core.ShopItem
import tidewise.core.Spend
import tidewise.core.SpendKind
import tidewise.core.addShopping
import tidewise.core.boughtBefore
import tidewise.core.clearGot
import tidewise.core.firstOfMonth
import tidewise.core.kindFor
import tidewise.core.newId
import tidewise.core.payBill
import tidewise.core.plainAmount
import tidewise.core.plusMonths
import tidewise.core.readAmount
import tidewise.core.readShopping
import tidewise.core.readSpend
import tidewise.core.removeBill
import tidewise.core.removeShopping
import tidewise.core.removeSpend
import tidewise.core.rupees
import tidewise.core.saveBill
import tidewise.core.saveSpend
import tidewise.core.spendingIn
import tidewise.core.toggleShopping

/** The shopping list, bills and spending. */
@Composable
fun HomeScreen(model: AppModel) = Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    val parts = model.state.settings.home
    Text("Home", style = MaterialTheme.typography.headlineMedium)
    if (parts.isEmpty()) Text("Both parts are turned off. You can turn them on again in Settings.")
    val gap = Arrangement.spacedBy(16.dp)
    val shopping = HomePart.SHOPPING in parts
    val money = HomePart.MONEY in parts
    BoxWithConstraints {
        val columns = when { maxWidth >= 1160.dp -> 3; maxWidth >= 760.dp -> 2; else -> 1 }
        when {
            columns == 3 && shopping && money -> Row(horizontalArrangement = gap) {
                Column(Modifier.weight(1f)) { ShoppingPart(model) }
                Column(Modifier.weight(1f)) { BillsPart(model) }
                Column(Modifier.weight(1f)) { SpendingPart(model) }
            }
            columns > 1 && money -> Row(horizontalArrangement = gap) {
                Column(Modifier.weight(1f), gap) { if (shopping) ShoppingPart(model); BillsPart(model) }
                Column(Modifier.weight(1f)) { SpendingPart(model) }
            }
            else -> Column(verticalArrangement = gap) {
                if (shopping) ShoppingPart(model)
                if (money) { BillsPart(model); SpendingPart(model) }
            }
        }
    }
}

private const val OFFERED = 10

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShoppingPart(model: AppModel) = DayPanel("Shopping", Icon.CART) {
    val items = model.state.shopping
    AddLine("milk 2 L, eggs, bread") { text -> model.change { it.addShopping(readShopping(text), ::newId) } }
    if (items.isEmpty()) Text("The list is empty.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    Column { items.sortedBy { it.got }.forEach { key(it.id) { ShopRow(it, model) } } }
    if (items.any { it.got }) Action("Clear what I got", { model.changeWithUndo("The list is tidy again.") { it.clearGot() } }, small = true)
    val before = model.state.boughtBefore().take(OFFERED)
    if (before.isNotEmpty()) {
        Small("Bought before")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            before.forEach { name -> Action("+ $name", { model.change { it.addShopping(listOf(name to ""), ::newId) } }, small = true) }
        }
    }
}

@Composable
private fun ShopRow(item: ShopItem, model: AppModel) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    val colors = MaterialTheme.colorScheme
    Tick(item.got, item.title) { model.change { it.toggleShopping(item.id) } }
    Text(item.title, Modifier.weight(1f), color = if (item.got) colors.onSurfaceVariant else colors.onSurface, textDecoration = if (item.got) TextDecoration.LineThrough else null)
    if (item.amount.isNotEmpty()) Small(item.amount)
    Remove(item.title) { model.changeWithUndo("\"${item.title}\" was removed.") { it.removeShopping(item.id) } }
}

private fun every(months: Int) = when (months) { 0 -> "once"; 1 -> "every month"; 12 -> "every year"; else -> "every $months months" }

/** Never louder when the day has passed. */
fun Bill.dueLabel(today: LocalDate): String = if (due < today) "was due ${due.short()}" else due.label(today)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BillsPart(model: AppModel) {
    var editing by remember { mutableStateOf<Bill?>(null) }
    val bills = model.state.bills
    val today = model.today
    DayPanel("Bills", Icon.NOTES, { Action("Add a bill", { editing = Bill(newId(), "", 0, today) }, small = true) }) {
        if (bills.isEmpty()) Text("Rent, internet, a yearly fee. A reminder comes the day before and on the day.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        bills.sortedWith(compareBy({ it.due }, { it.title })).forEach { bill ->
            key(bill.id) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.weight(1f).clickable(null, touch(MaterialTheme.shapes.small), role = Role.Button, onClickLabel = "Change this bill") { editing = bill }.padding(4.dp),
                        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                    ) {
                        DayTile(bill.due.month(), bill.due.day)
                        Column(Modifier.weight(1f)) {
                            Text("${bill.title}, ${rupees(bill.paise)}")
                            Small("${bill.dueLabel(today)}, ${every(bill.every)}")
                        }
                    }
                    Action("Paid", { model.changeWithUndo("\"${bill.title}\" is paid.") { it.payBill(bill.id, today, newId()) } }, Modifier.semantics { contentDescription = "${bill.title} is paid" }, small = true)
                }
            }
        }
    }
    editing?.let { bill -> BillSheet(bill, model, isNew = bills.none { it.id == bill.id }) { editing = null } }
}

@Composable
private fun BillSheet(bill: Bill, model: AppModel, isNew: Boolean, onClose: () -> Unit) = Sheet(onClose) {
    var title by remember { mutableStateOf(bill.title) }
    var amount by remember { mutableStateOf(if (bill.paise > 0) plainAmount(bill.paise) else "") }
    var dueText by remember { mutableStateOf(bill.due.toString()) }
    var every by remember { mutableStateOf(bill.every) }
    val paise = readAmount(amount)
    val due = readDate(dueText, model.today)
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocus() }
    Text(if (isNew) "New bill" else "Change this bill", style = MaterialTheme.typography.headlineMedium)
    Field(title, { title = it }, name = "What", hint = "Rent", inner = Modifier.focusRequester(first))
    AmountAndDay(amount, { amount = it }, paise, "Due", dueText, { dueText = it }, due, model.today)
    Small("It comes")
    Segments(EVERY_CHOICES.map { it to every(it).replaceFirstChar(Char::uppercase) }, every, { every = it }, small = true)
    SheetButtons(title.isNotBlank() && paise != null && due != null, if (isNew) null else ({ model.changeWithUndo("\"${bill.title}\" was deleted.") { it.removeBill(bill.id) }; onClose() }), onClose) {
        // A bill for the 31st keeps that day while it waits in a shorter month.
        model.change { it.saveBill(bill.copy(title = title.trim(), paise = paise!!, due = due!!, every = every, day = if (due == bill.due) bill.day else due.day)) }
        onClose()
    }
}

@Composable
private fun AmountAndDay(amount: String, onAmount: (String) -> Unit, paise: Long?, dayName: String, day: String, onDay: (String) -> Unit, date: LocalDate?, today: LocalDate) =
    BoxWithConstraints {
        val wrong = amount.isNotBlank() && paise == null
        val first = @Composable { modifier: Modifier -> Field(amount, onAmount, modifier, name = "Amount", hint = "₹", wrong = wrong, help = if (wrong) "Try 1,200 or 99.50" else "In rupees") }
        val second = @Composable { modifier: Modifier -> Field(day, onDay, modifier, name = dayName, wrong = date == null, help = date?.label(today) ?: "Try fri or jan 5") }
        if (maxWidth >= 270.dp * LocalDensity.current.fontScale) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { first(Modifier.weight(1f)); second(Modifier.weight(1f)) }
        else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { first(Modifier); second(Modifier) }
    }

private fun SpendKind.label() = name.lowercase().replaceFirstChar(Char::uppercase)

private val SpendKind.icon: Icon get() = when (this) {
    SpendKind.FOOD -> Icon.POT
    SpendKind.TRAVEL -> Icon.BIKE
    SpendKind.HOME -> Icon.HOUSE
    SpendKind.HEALTH -> Icon.HEART
    SpendKind.FUN -> Icon.STAR
    SpendKind.BILLS -> Icon.NOTES
    SpendKind.OTHER -> Icon.BOX
}

private const val ENTRIES = 8

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpendingPart(model: AppModel) {
    var editing by remember { mutableStateOf<Spend?>(null) }
    var month by remember { mutableStateOf<LocalDate?>(null) }
    var text by remember { mutableStateOf("") }
    var asked by remember { mutableStateOf(false) }
    var all by rememberSaveable { mutableStateOf(false) }
    val now = model.today.firstOfMonth()
    val shown = month ?: now
    val spent = remember(model.state.spending, shown) { model.state.spendingIn(shown) }
    fun show(first: LocalDate) { month = first.takeIf { it != now }; all = false }
    fun add() {
        val (title, paise) = readSpend(text) ?: run { asked = true; return }
        model.change { it.saveSpend(Spend(newId(), title, paise, model.today, it.kindFor(title))) }
        text = ""; asked = false; month = null
    }
    DayPanel("Spending", Icon.COIN) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Field(text, { text = it; asked = false }, Modifier.weight(1f), hint = "chai 20", wrong = asked, help = if (asked) "Write a name and an amount, such as chai 20" else null, onDone = ::add)
            Action("Add", ::add, Modifier.height(FIELD).semantics { contentDescription = "Add to spending" }, enabled = text.isNotBlank())
        }
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Column {
                Small("${shown.monthName()} ${shown.year}")
                Text(rupees(spent.total), style = MaterialTheme.typography.headlineMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Action("Earlier", { show(shown.plusMonths(-1)) }, Modifier.semantics { contentDescription = "Month before" }, small = true)
                if (shown != now) Action("Later", { show(shown.plusMonths(1)) }, Modifier.semantics { contentDescription = "Month after" }, small = true)
            }
        }
        spent.byKind.forEach { (kind, paise) -> key(kind) { KindBar(kind, paise, spent.byKind.first().second) } }
        Column {
            (if (all) spent.entries else spent.entries.take(ENTRIES)).forEach { spend -> key(spend.id) { SpendRow(spend, model.today) { editing = spend } } }
        }
        if (spent.entries.size > ENTRIES) Action(if (all) "Show fewer" else "Show all ${spent.entries.size}", { all = !all }, weight = Weight.QUIET, small = true)
    }
    editing?.let { spend -> SpendSheet(spend, model) { editing = null } }
}

/** A channel that fills from the left. */
@Composable
private fun KindBar(kind: SpendKind, paise: Long, most: Long) = Column(Modifier.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(4.dp)) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Glyph(kind.icon, ink = colors.primary)
        Text(kind.label(), Modifier.weight(1f))
        Text(rupees(paise))
    }
    Canvas(Modifier.fillMaxWidth().height(12.dp)) {
        val corner = CornerRadius(size.height / 2)
        drawRoundRect(colors.outlineVariant, alpha = 0.45f, cornerRadius = corner)
        clipPath(Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, corner)) }) {
            val end = maxOf(size.width * paise / most, size.height)
            drawRoundRect(colors.primary, size = Size(end, size.height), cornerRadius = corner)
        }
    }
}

@Composable
private fun SpendRow(spend: Spend, today: LocalDate, onOpen: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(null, touch(MaterialTheme.shapes.small), role = Role.Button, onClickLabel = "Change this entry", onClick = onOpen).padding(vertical = 5.dp, horizontal = 4.dp),
    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(spend.title)
        Small("${spend.date.label(today).replaceFirstChar(Char::uppercase)}, ${spend.kind.label().lowercase()}")
    }
    Text(rupees(spend.paise))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpendSheet(spend: Spend, model: AppModel, onClose: () -> Unit) = Sheet(onClose) {
    var title by remember { mutableStateOf(spend.title) }
    var amount by remember { mutableStateOf(plainAmount(spend.paise)) }
    var dayText by remember { mutableStateOf(spend.date.toString()) }
    var kind by remember { mutableStateOf(spend.kind) }
    val paise = readAmount(amount)
    val date = readDate(dayText, model.today)
    Text("Change this entry", style = MaterialTheme.typography.headlineMedium)
    Field(title, { title = it }, name = "What")
    AmountAndDay(amount, { amount = it }, paise, "Day", dayText, { dayText = it }, date, model.today)
    Small("For")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SpendKind.entries.forEach { Pill(it.label(), kind == it, { kind = it }) } }
    SheetButtons(title.isNotBlank() && paise != null && date != null, { model.changeWithUndo("\"${spend.title}\" was deleted.") { it.removeSpend(spend.id) }; onClose() }, onClose) {
        model.change { it.saveSpend(spend.copy(title = title.trim(), paise = paise!!, date = date!!, kind = kind)) }
        onClose()
    }
}
