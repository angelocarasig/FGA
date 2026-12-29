package io.github.fate_grand_automata.scripts.modules

private val number = Regex("""\d+""")

/**
 * The smallest fruit restores 10 AP and maximum AP is below 200, so anything higher is a misreading.
 */
private const val HIGHEST_AMOUNT = 20

/**
 * More taps than that at once are wasted for most fruits.
 */
private const val INCREASES_AT_ONCE = 4

/**
 * Extracts N from OCR text of "Number of Bronze Fruit to be used: N".
 *
 * @return null if the text is unreadable
 */
internal fun parseSelectedAmount(text: String): Int? {
    if (':' !in text) return null

    // OCR confuses these letters with digits
    val cleaned = text.substringAfterLast(':')
        .replace('O', '0')
        .replace('o', '0')
        .replace('l', '1')
        .replace('I', '1')
        .replace('|', '1')

    return number.findAll(cleaned)
        .singleOrNull()
        ?.value
        ?.toIntOrNull()
        ?.takeIf { it in 1..HIGHEST_AMOUNT }
}

private const val OPEN_ATTEMPTS = 3

/**
 * Opens the confirmation dialog of an item. The item is only tapped once the list is known to be scrolled, because a
 * different item is in its place otherwise.
 *
 * @param tapItem returns whether the dialog changed
 * @return whether the confirmation dialog is open
 */
internal fun openConfirmation(isScrolled: () -> Boolean, scroll: () -> Unit, tapItem: () -> Boolean): Boolean {
    repeat(OPEN_ATTEMPTS) {
        if (!isScrolled()) scroll()

        if (isScrolled() && tapItem()) return true
    }

    return false
}

/**
 * Raises the amount until the game refuses to go higher or [limit] is reached.
 *
 * @param increase raises the amount by 1 as often as specified
 * @param read returns the selected amount, or null if it is unreadable
 * @return the selected amount. Rather too high than too low if it became unreadable, so [limit] still holds.
 */
internal fun raiseToMax(initial: Int, limit: Int, increase: (times: Int) -> Unit, read: () -> Int?): Int {
    var amount = initial

    while (amount < limit) {
        val times = (limit - amount).coerceAtMost(INCREASES_AT_ONCE)
        increase(times)

        val expected = amount + times
        amount = read() ?: return expected

        if (amount < expected) break
    }

    return amount
}
