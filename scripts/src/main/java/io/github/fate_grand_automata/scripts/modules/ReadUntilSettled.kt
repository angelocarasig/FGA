package io.github.fate_grand_automata.scripts.modules

import kotlin.time.Duration.Companion.milliseconds

/** Longer than a frame. Otherwise, two readings could be of the same frame. */
internal val SETTLE_INTERVAL = 50.milliseconds

/**
 * Repeats [read] until two readings in a row are the same, so a screen that is still being drawn isn't used.
 *
 * @param read returns null while there is nothing to read yet
 * @return null if [hasTimedOut] before the readings settled
 */
internal fun <T : Any> readUntilSettled(
    read: () -> T?,
    isSame: (current: T, previous: T) -> Boolean,
    hasTimedOut: () -> Boolean,
    pause: () -> Unit,
): T? {
    var previous: T? = null

    while (!hasTimedOut()) {
        val current = read()
        val last = previous

        if (current != null && last != null && isSame(current, last)) {
            return current
        }

        previous = current
        pause()
    }

    return null
}
