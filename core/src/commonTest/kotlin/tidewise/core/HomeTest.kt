package tidewise.core

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HomeTest {
    private val today = LocalDate(2026, 12, 28)
    private val empty = PlannerState(lastDay = today)
    private var next = 0
    private fun PlannerState.buy(text: String) = addShopping(readShopping(text)) { "s${next++}" }
    private fun PlannerState.list() = shopping.map { it.title to it.amount }

    @Test
    fun readsThingsAndAmounts() {
        assertEquals(listOf("Milk" to "2 L", "Eggs" to "", "Bread" to ""), readShopping("milk 2 L, eggs, bread"))
        assertEquals(listOf("Rice" to "2 kg", "Lemons" to "6", "Oil" to "1.5 l"), readShopping("2 kg rice,6 lemons\noil 1.5 l"))
        assertEquals(listOf("Salt and pepper" to "", "Bulb 9w" to ""), readShopping(" salt and pepper ,, bulb 9w,"))
        assertEquals(emptyList(), readShopping(" , "))
    }

    @Test
    fun nothingIsOnTheListTwice() {
        val state = empty.buy("milk 2 L, eggs").buy("Milk 3 L, EGGS")
        assertEquals(listOf("Milk" to "3 L", "Eggs" to ""), state.list())
        val again = state.toggleShopping(state.shopping[0].id).buy("milk")
        assertEquals(listOf("Eggs" to "", "Milk" to ""), again.list())
        assertEquals(false, again.shopping.any { it.got })
    }

    @Test
    fun whatWasBoughtIsOfferedAgain() {
        var state = empty.buy("milk, eggs, bread")
        for (item in state.shopping.take(2)) state = state.toggleShopping(item.id)
        assertEquals(emptyList(), state.boughtBefore(), "Both are still on the list")
        state = state.clearGot()
        assertEquals(listOf("Bread" to ""), state.list())
        assertEquals(listOf("Eggs", "Milk"), state.boughtBefore())
        assertEquals(listOf("Eggs"), state.buy("milk").boughtBefore())
        assertEquals(listOf("Milk"), state.forgetBought("eggs").boughtBefore())
    }

    @Test
    fun readsMoney() {
        assertEquals("Chai" to 2000L, readSpend("chai 20"))
        assertEquals("Chai" to 2000L, readSpend("₹20 chai"))
        assertEquals("Rent" to 12_000_50L, readSpend("rent rs 12,000.5"))
        assertEquals("7 up" to 40_00L, readSpend("7 up 40"))
        for (text in listOf("chai", "20", "", "chai 0", "chai -5", "house 99999999999999999999")) assertNull(readSpend(text), text)
        assertEquals(listOf(1_00_000_00L, 5L, null, null), listOf("₹1,00,000", "0.05", "1.234", "ten").map(::readAmount))
    }

    @Test
    fun writesRupeesTheIndianWay() {
        assertEquals(listOf("₹0", "₹20", "₹999.05", "₹1,000", "₹12,345.50", "₹1,00,000", "₹99,99,99,999.99"), listOf(0L, 2000L, 99905L, 1_000_00L, 12_345_50L, 1_00_000_00L, MOST_PAISE).map(::rupees))
        for (paise in listOf(1L, 10L, 99_99L, 1_23_456_78L, MOST_PAISE)) assertEquals(paise, readAmount(rupees(paise)))
    }

    @Test
    fun aBillOnThe31stStaysThere() {
        var state = empty.saveBill(Bill("b", "Rent", 12_000_00, LocalDate(2027, 1, 31)))
        val dues = List(4) { n -> state = state.payBill("b", today, "p$n"); state.bills.single().due.toString() }
        assertEquals(listOf("2027-02-28", "2027-03-31", "2027-04-30", "2027-05-31"), dues)
        assertEquals(LocalDate(2027, 2, 15), Bill("q", "Water", 1, LocalDate(2026, 11, 15), 3).nextDue())
        assertEquals(LocalDate(2029, 2, 28), Bill("y", "Club", 1, LocalDate(2028, 2, 29), 12).nextDue())
    }

    @Test
    fun aPaidBillBecomesSpending() {
        val state = empty.saveBill(Bill("a", "Rent", 12_000_00, today.plusMonths(-2))).saveBill(Bill("b", "Fee", 500_00, today, every = 0))
        val paid = state.payBill("a", today, "1").payBill("b", today, "2")
        assertEquals(listOf(today.plusMonths(-1)), paid.bills.map { it.due }, "One is still open, and the one that came once is gone")
        assertEquals(listOf("Rent" to today, "Fee" to today), paid.spending.map { it.title to it.date })
        assertEquals(paid, paid.payBill("b", today, "3"))
    }

    @Test
    fun aMonthAddsUpExactly() {
        val prices = listOf(10L, 20L, 33_33L, 99_99L)
        val state = prices.foldIndexed(empty) { n, all, paise -> all.saveSpend(Spend("$n", "Thing", paise, today.plusDays(-n), if (n == 3) SpendKind.FUN else SpendKind.FOOD)) }
            .saveSpend(Spend("old", "Old", 5, LocalDate(2026, 11, 30))).saveSpend(Spend("next", "Next", 5, LocalDate(2027, 1, 1)))
        val month = state.spendingIn(today)
        assertEquals(133_62L, month.total)
        assertEquals(listOf(SpendKind.FUN to 99_99L, SpendKind.FOOD to 33_63L), month.byKind)
        assertEquals(listOf("0", "1", "2", "3"), month.entries.map { it.id })
        assertEquals(5, state.spendingIn(LocalDate(2027, 1, 20)).total)
    }

    @Test
    fun theKindIsRemembered() {
        assertEquals(listOf(SpendKind.FOOD, SpendKind.TRAVEL, SpendKind.OTHER), listOf("Masala chai", "Bus", "Thing").map(empty::kindFor))
        assertEquals(SpendKind.FUN, empty.saveSpend(Spend("a", "Chai", 1, today, SpendKind.FUN)).kindFor("chai"))
    }
}
