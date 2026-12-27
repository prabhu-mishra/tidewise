package tidewise.core

import kotlinx.serialization.Serializable

@Serializable
data class ShopItem(val id: String, val title: String, val amount: String = "", val got: Boolean = false)

private const val UNIT = "(?:l|ml|g|kg|gm|gms|litres?|liters?|packs?|packets?|pcs|pieces?|dozen|bottles?|boxes|box|bags?|cans?)"
private const val AMOUNT = "\\d+(?:\\.\\d+)?\\s?$UNIT?"
private val AMOUNT_LAST = Regex("(.*\\S)\\s+($AMOUNT)", RegexOption.IGNORE_CASE)
private val AMOUNT_FIRST = Regex("($AMOUNT)\\s+(\\S.*)", RegexOption.IGNORE_CASE)

/** A comma between two digits belongs to a number. */
private val BETWEEN = Regex("(?<!\\d),|,(?!\\d)|[;\\n]")
private const val REMEMBERED = 60

/** Reads "milk 2 L, eggs" as things with their amounts. */
fun readShopping(text: String): List<Pair<String, String>> = text.split(BETWEEN).map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
    val (title, amount) = AMOUNT_LAST.matchEntire(line)?.let { it.groupValues[1] to it.groupValues[2] }
        ?: AMOUNT_FIRST.matchEntire(line)?.let { it.groupValues[2] to it.groupValues[1] } ?: (line to "")
    title.replaceFirstChar(Char::uppercaseChar) to amount.trim()
}

private fun String.same(other: String) = equals(other, ignoreCase = true)

/** Something that is on the list already is not added twice. */
fun PlannerState.addShopping(things: List<Pair<String, String>>, newId: () -> String): PlannerState = copy(
    shopping = things.fold(shopping) { list, (title, amount) ->
        val old = list.firstOrNull { it.title.same(title) }
        when {
            old == null -> list + ShopItem(newId(), title, amount)
            // Back to the end of the list, like something new.
            old.got -> list - old + old.copy(got = false, amount = amount)
            else -> list.map { if (it.id == old.id && amount.isNotEmpty()) it.copy(amount = amount) else it }
        }
    },
)

fun PlannerState.toggleShopping(id: String): PlannerState {
    val item = shopping.firstOrNull { it.id == id } ?: return this
    val changed = copy(shopping = shopping.map { if (it.id == id) it.copy(got = !it.got) else it })
    return if (item.got) changed else changed.copy(bought = (listOf(item.title) + bought.filterNot { it.same(item.title) }).take(REMEMBERED))
}

fun PlannerState.removeShopping(id: String): PlannerState = copy(shopping = shopping.filter { it.id != id })
fun PlannerState.clearGot(): PlannerState = copy(shopping = shopping.filterNot { it.got })
fun PlannerState.forgetBought(title: String): PlannerState = copy(bought = bought.filterNot { it.same(title) })

/** Bought before and not on the list now, the latest first. */
fun PlannerState.boughtBefore(): List<String> = bought.filter { name -> shopping.none { it.title.same(name) } }
