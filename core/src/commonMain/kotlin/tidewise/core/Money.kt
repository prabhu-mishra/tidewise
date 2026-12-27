package tidewise.core

import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Serializable
enum class SpendKind { FOOD, TRAVEL, HOME, HEALTH, FUN, BILLS, OTHER }

/** Money is counted in [paise], so sums are exact. */
@Serializable
data class Spend(val id: String, val title: String, val paise: Long, val date: LocalDate, val kind: SpendKind = SpendKind.OTHER)

/** Months between two bills. 0 is for one that comes once. */
val EVERY_CHOICES = listOf(0, 1, 3, 12)

/** [day] is the day of the month it was made for, which shorter months do not have. [reminded] is the day of the last reminder. */
@Serializable
data class Bill(val id: String, val title: String, val paise: Long, val due: LocalDate, val every: Int = 1, val day: Int = due.day, val reminded: LocalDate? = null) {
    fun nextDue(): LocalDate {
        val month = due.firstOfMonth().plusMonths(every)
        return month.plusDays(minOf(day, month.plusMonths(1).plusDays(-1).day) - 1)
    }
}

/** Just under a hundred crore rupees. */
const val MOST_PAISE = 99_99_99_999_99L
private const val NUMBER = "\\d[\\d,]*(?:\\.\\d{1,2})?"
private val AMOUNT = Regex("(?:₹|rs\\.?|inr)?\\s?($NUMBER)", RegexOption.IGNORE_CASE)
private val WORDS_AMOUNT = Regex("(.*?\\S)\\s+(?:₹|rs\\.?|inr)?\\s?($NUMBER)", RegexOption.IGNORE_CASE)
private val AMOUNT_WORDS = Regex("(?:₹|rs\\.?|inr)?\\s?($NUMBER)\\s+(\\S.*)", RegexOption.IGNORE_CASE)

private fun paise(number: String): Long? {
    val (whole, part) = number.replace(",", "").split('.').let { it[0] to it.getOrElse(1) { "" }.padEnd(2, '0') }
    if (whole.length > 9) return null
    return (whole.toLong() * 100 + part.toLong()).takeIf { it in 1..MOST_PAISE }
}

/** Reads "1,200.50" or "₹20". */
fun readAmount(text: String): Long? = AMOUNT.matchEntire(text.trim())?.let { paise(it.groupValues[1]) }

/** Reads "chai 20" or "20 chai" as a name and an amount. */
fun readSpend(text: String): Pair<String, Long>? {
    val line = text.trim()
    val (title, number) = WORDS_AMOUNT.matchEntire(line)?.let { it.groupValues[1] to it.groupValues[2] }
        ?: AMOUNT_WORDS.matchEntire(line)?.let { it.groupValues[2] to it.groupValues[1] } ?: return null
    return paise(number)?.let { title.replaceFirstChar(Char::uppercaseChar) to it }
}

/** The number with commas the Indian way: 1,00,000. Paise are left out when there are none. */
fun plainAmount(paise: Long): String {
    val whole = (paise / 100).toString()
    val grouped = if (whole.length <= 3) whole
    else whole.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + whole.takeLast(3)
    return if (paise % 100 == 0L) grouped else grouped + "." + (paise % 100).toString().padStart(2, '0')
}

fun rupees(paise: Long): String = "₹" + plainAmount(paise)

private val COMMON = mapOf(
    SpendKind.FOOD to "chai tea coffee breakfast lunch dinner snack snacks food milk bread groceries vegetables fruit pizza samosa",
    SpendKind.TRAVEL to "bus auto metro train taxi cab petrol diesel fuel ticket parking rickshaw flight",
    SpendKind.HEALTH to "medicine doctor pharmacy gym dentist",
    SpendKind.HOME to "soap detergent cleaning repair bulb furniture",
    SpendKind.FUN to "movie cinema game book books party gift",
    SpendKind.BILLS to "rent electricity water internet wifi recharge gas",
).flatMap { (kind, words) -> words.split(' ').map { it to kind } }.toMap()

/** What it was for: the same as last time, or a guess from a few common words. */
fun PlannerState.kindFor(title: String): SpendKind =
    spending.lastOrNull { it.title.equals(title, ignoreCase = true) }?.kind
        ?: title.lowercase().split(' ').firstNotNullOfOrNull(COMMON::get) ?: SpendKind.OTHER

fun PlannerState.saveSpend(spend: Spend) = copy(spending = spending.with(spend) { it.id })
fun PlannerState.removeSpend(id: String) = copy(spending = spending.filter { it.id != id })
fun PlannerState.saveBill(bill: Bill) = copy(bills = bills.with(bill) { it.id })
fun PlannerState.removeBill(id: String) = copy(bills = bills.filter { it.id != id })

/** Writes the bill down as spent. One that comes again moves on by one step. */
fun PlannerState.payBill(id: String, today: LocalDate, spendId: String): PlannerState {
    val bill = bills.firstOrNull { it.id == id } ?: return this
    val paid = saveSpend(Spend(spendId, bill.title, bill.paise, today, SpendKind.BILLS))
    return if (bill.every == 0) paid.removeBill(id) else paid.saveBill(bill.copy(due = bill.nextDue()))
}

data class MonthSpending(val entries: List<Spend>, val total: Long, val byKind: List<Pair<SpendKind, Long>>)

/** The month of [date], the latest first and the largest kind first. */
fun PlannerState.spendingIn(date: LocalDate): MonthSpending {
    val first = date.firstOfMonth()
    val entries = spending.filter { it.date.firstOfMonth() == first }.reversed().sortedByDescending { it.date }
    val kinds = entries.groupBy { it.kind }.map { (kind, all) -> kind to all.sumOf { it.paise } }.sortedWith(compareBy({ -it.second }, { it.first }))
    return MonthSpending(entries, entries.sumOf { it.paise }, kinds)
}
