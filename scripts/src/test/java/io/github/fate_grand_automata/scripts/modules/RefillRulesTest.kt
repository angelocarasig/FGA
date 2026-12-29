package io.github.fate_grand_automata.scripts.modules

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import kotlin.test.Test

class RefillRulesTest {
    private var selected = 0

    private fun raise(initial: Int, max: Int, limit: Int, read: () -> Int? = { selected }): Int {
        selected = initial

        return raiseToMax(
            initial = initial,
            limit = limit,
            increase = { selected = (selected + it).coerceAtMost(max) },
            read = read,
        )
    }

    @Test
    fun `reads the selected amount after the item name`() {
        val readings = mapOf(
            "Number of Bronzed @obalt Fruit to be used: 4" to 4,
            "Number of Bronze Fruit to be used: 15\n" to 15,
            "Number of Bronzed Cobalt Fruit to be used: l" to 1,
            "Number of Bronze Fruit to be used: 1O" to 10,
        )

        readings.forEach { (text, expected) -> assertThat(parseSelectedAmount(text), text).isEqualTo(expected) }
    }

    @Test
    fun `does not guess when the selected amount is unreadable`() {
        val readings = listOf(
            "",
            "Number of Bronze Fruit to be used:",
            "Number of Bronze Fruit to be used 4",
            "Number of Bronze Fruit to be used: 449",
            "Number of Bronze Fruit to be used: 4 4",
        )

        readings.forEach { assertThat(parseSelectedAmount(it), it).isNull() }
    }

    @Test
    fun `raises the amount to the maximum`() {
        assertThat(raise(initial = 1, max = 4, limit = 449)).isEqualTo(4)
        assertThat(raise(initial = 1, max = 5, limit = 449)).isEqualTo(5)
        assertThat(raise(initial = 4, max = 15, limit = 449)).isEqualTo(15)
    }

    @Test
    fun `stays when the dialog starts at the maximum`() {
        assertThat(raise(initial = 1, max = 1, limit = 449)).isEqualTo(1)
    }

    @Test
    fun `never raises the amount above the limit`() {
        assertThat(raise(initial = 4, max = 15, limit = 6)).isEqualTo(6)
        assertThat(selected).isEqualTo(6)
    }

    @Test
    fun `keeps the amount needed for the quest when the limit is lower`() {
        assertThat(raise(initial = 4, max = 15, limit = 2)).isEqualTo(4)
        assertThat(selected).isEqualTo(4)
    }

    @Test
    fun `counts too many rather than too few when the amount becomes unreadable`() {
        assertThat(raise(initial = 1, max = 4, limit = 449, read = { null })).isEqualTo(5)
        assertThat(selected).isEqualTo(4)
    }

    private class ItemList(var scrolled: Boolean, var ignoredScrolls: Int = 0, var ignoredTaps: Int = 0) {
        var scrolls = 0
        val tapsWhileScrolled = mutableListOf<Boolean>()

        fun open() = openConfirmation(
            isScrolled = { scrolled },
            scroll = {
                scrolls++
                if (ignoredScrolls-- <= 0) scrolled = true
            },
            tapItem = {
                tapsWhileScrolled += scrolled
                ignoredTaps-- <= 0
            },
        )
    }

    @Test
    fun `does not scroll when the item is already in place`() {
        val list = ItemList(scrolled = true)

        assertThat(list.open()).isEqualTo(true)
        assertThat(list.scrolls).isEqualTo(0)
        assertThat(list.tapsWhileScrolled).isEqualTo(listOf(true))
    }

    @Test
    fun `scrolls again instead of tapping a different item`() {
        val list = ItemList(scrolled = false, ignoredScrolls = 1)

        assertThat(list.open()).isEqualTo(true)
        assertThat(list.scrolls).isEqualTo(2)
        assertThat(list.tapsWhileScrolled).isEqualTo(listOf(true))
    }

    @Test
    fun `never taps an item when the list does not scroll`() {
        val list = ItemList(scrolled = false, ignoredScrolls = 99)

        assertThat(list.open()).isEqualTo(false)
        assertThat(list.tapsWhileScrolled).isEqualTo(emptyList())
    }

    @Test
    fun `taps the item again when the first tap was ignored`() {
        assertThat(ItemList(scrolled = true, ignoredTaps = 1).open()).isEqualTo(true)
    }

    @Test
    fun `gives up when the item can not be used`() {
        assertThat(ItemList(scrolled = true, ignoredTaps = 99).open()).isEqualTo(false)
    }
}
