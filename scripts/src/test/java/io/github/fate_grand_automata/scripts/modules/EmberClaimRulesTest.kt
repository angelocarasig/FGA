package io.github.fate_grand_automata.scripts.modules

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import kotlin.test.Test
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class EmberClaimRulesTest {
    private val retap = RetapTracker(ignoredAfter = 500.milliseconds, lostAfter = 5.seconds)

    @Test
    fun `waits for the button before the first tap`() {
        assertThat(retap.shouldTap(isVisible = false, now = 0.seconds)).isFalse()
        assertThat(retap.shouldTap(isVisible = true, now = 1.seconds)).isTrue()
    }

    @Test
    fun `taps again soon if the button never disappeared`() {
        retap.onTapped(1.seconds)

        assertThat(retap.shouldTap(isVisible = true, now = 1400.milliseconds)).isFalse()
        assertThat(retap.shouldTap(isVisible = true, now = 1500.milliseconds)).isTrue()
    }

    @Test
    fun `doesn't tap a similar button on the next screen`() {
        retap.onTapped(1.seconds)
        retap.shouldTap(isVisible = false, now = 1200.milliseconds)

        assertThat(retap.shouldTap(isVisible = true, now = 2.seconds)).isFalse()
        assertThat(retap.shouldTap(isVisible = true, now = 6.seconds)).isTrue()
    }

    /** A list that ignores the swipes in [ignoredSwipes] and ends at [lastPage]. */
    private class FakeList(private val lastPage: Int, private val ignoredSwipes: Set<Int> = emptySet()) {
        var page = 0
        var swipes = 0

        fun scroll(): Boolean {
            val isIgnored = swipes++ in ignoredSwipes
            if (isIgnored || page == lastPage) return false
            page++

            return true
        }

        fun search(target: Int, maxScrolls: Int = 60) =
            findByScrolling(find = { page.takeIf { it == target } }, scroll = ::scroll, maxScrolls = maxScrolls)
    }

    @Test
    fun `doesn't scroll if the servant is already visible`() {
        val list = FakeList(lastPage = 5)

        assertThat(list.search(target = 0)).isEqualTo(0)
        assertThat(list.swipes).isEqualTo(0)
    }

    @Test
    fun `finds a servant on the last page despite ignored swipes`() {
        assertThat(FakeList(lastPage = 5, ignoredSwipes = setOf(0, 1, 4)).search(target = 5)).isEqualTo(5)
    }

    @Test
    fun `stops at the end of the list`() {
        val list = FakeList(lastPage = 5)

        assertThat(list.search(target = 9)).isNull()
        assertThat(list.swipes).isEqualTo(8)
    }

    @Test
    fun `stops if the end is never recognized`() {
        assertThat(FakeList(lastPage = 100).search(target = 99, maxScrolls = 10)).isNull()
    }

    @Test
    fun `claims again only after an enhancement`() {
        val limiter = EmberClaimLimiter()

        assertThat(limiter.canClaim).isTrue()

        limiter.onClaimed()

        assertThat(limiter.canClaim).isFalse()

        limiter.onEnhanced()

        assertThat(limiter.canClaim).isTrue()
    }

    @Test
    fun `nothing to toggle when only the wanted category is selected`() {
        assertThat(categoriesToToggle(listOf(false, true, false), wanted = 1)).isEmpty()
    }

    @Test
    fun `selects the wanted category`() {
        assertThat(categoriesToToggle(listOf(false, false, false), wanted = 1)).containsExactly(1)
    }

    @Test
    fun `deselects every other category`() {
        assertThat(categoriesToToggle(listOf(true, true, true), wanted = 1)).containsExactly(0, 2)
    }

    @Test
    fun `replaces another category`() {
        assertThat(categoriesToToggle(listOf(true, false, false), wanted = 1)).containsExactly(0, 1)
    }
}
