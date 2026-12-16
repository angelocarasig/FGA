package io.github.fate_grand_automata.scripts.modules

import kotlin.time.Duration

/**
 * Allows another trip to the present box only after an enhancement used what the last one brought.
 * Otherwise, the script would go back and forth forever when something else, such as QP, is missing.
 */
internal class EmberClaimLimiter {
    private var hasEnhancedSinceClaim = true

    fun onEnhanced() {
        hasEnhancedSinceClaim = true
    }

    fun tryClaim(): Boolean = hasEnhancedSinceClaim.also { hasEnhancedSinceClaim = false }
}

/**
 * Decides when to tap a button again because the game ignored the last tap.
 *
 * @param ignoredAfter how long the button has to stay visible after a tap to be tapped again
 * @param lostAfter how long to wait before tapping a button that disappeared after a tap, but came back
 */
internal class RetapTracker(private val ignoredAfter: Duration, private val lostAfter: Duration) {
    private var tappedAt: Duration? = null
    private var hasDisappeared = false

    fun onTapped(now: Duration) {
        tappedAt = now
        hasDisappeared = false
    }

    fun shouldTap(isVisible: Boolean, now: Duration): Boolean {
        if (!isVisible) {
            hasDisappeared = true
            return false
        }

        val lastTap = tappedAt ?: return true

        return now - lastTap >= if (hasDisappeared) lostAfter else ignoredAfter
    }
}

private const val UNMOVED_SCROLLS_AT_END = 3

/**
 * Alternates between [find] and [scroll] until something is found or the end is reached.
 *
 * @param scroll returns false if nothing moved. The game can ignore swipes, so the end is only reached after several of those.
 * @param maxScrolls in case the end can't be recognized
 */
internal fun <T : Any> findByScrolling(find: () -> T?, scroll: () -> Boolean, maxScrolls: Int): T? {
    var unmovedCount = 0

    repeat(maxScrolls) {
        find()?.let { return it }

        unmovedCount = if (scroll()) 0 else unmovedCount + 1

        if (unmovedCount == UNMOVED_SCROLLS_AT_END) return null
    }

    return find()
}

/**
 * @param selected whether each filter category is selected
 * @return the indices to tap so that only [wanted] is selected
 */
internal fun categoriesToToggle(selected: List<Boolean>, wanted: Int): List<Int> =
    selected.indices.filter { selected[it] != (it == wanted) }
