package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.Images
import io.github.fate_grand_automata.scripts.ScriptNotify
import io.github.fate_grand_automata.scripts.entrypoints.AutoBattle
import io.github.fate_grand_automata.scripts.entrypoints.isInSupport
import io.github.fate_grand_automata.scripts.enums.RefillResourceEnum
import io.github.lib_automata.Pattern
import io.github.lib_automata.dagger.ScriptScope
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

@ScriptScope
class Refill @Inject constructor(api: IFgoAutomataApi) : IFgoAutomataApi by api {
    /**
     * Counts apples, so a refill with several at once adds more than one.
     */
    var timesRefilled = 0
        private set

    /**
     * Refills the AP with apples depending on preferences.
     * If needed, loops and wait for AP regeneration
     */
    private fun refillOnce() {
        val perServerConfigPref = prefs.selectedServerConfigPref

        if (timesRefilled < perServerConfigPref.currentAppleCount &&
            perServerConfigPref.resources.any { openConfirmation(it) }
        ) {
            val amount = selectAmount(
                useMax = perServerConfigPref.useMaxPerRefill,
                remaining = perServerConfigPref.currentAppleCount - timesRefilled,
            )

            locations.staminaOkClick.click()
            timesRefilled += amount

            waitUntil(timeout = 3.seconds) { isInSupport() }
        } else if (perServerConfigPref.waitForAPRegen) {
            locations.staminaCloseClick.click()

            messages.notify(ScriptNotify.WaitForAPRegen())

            60.seconds.wait()
        } else {
            throw AutoBattle.BattleExitException(AutoBattle.ExitReason.APRanOut)
        }
    }

    /**
     * @return false if the item can't be used, e.g. because there are none left
     */
    private fun openConfirmation(resource: RefillResourceEnum): Boolean {
        val (scrollBar, item) = locations.locate(resource)
        val isAtBottom = resource == RefillResourceEnum.Copper

        waitUntilStill()

        return openConfirmation(
            // Only the top of the list shows the Saint Quartz
            isScrolled = { isNeeded() != isAtBottom },
            scroll = {
                scrollBar.click()
                waitUntilStill()
            },
            tapItem = {
                staminaDialog().use { list ->
                    item.click()
                    waitUntil(timeout = 3.seconds) { !isShowing(list) }
                        .also { waitUntilStill() }
                }
            },
        )
    }

    private fun staminaDialog() = locations.staminaDialogRegion.getPattern("STAMINA")

    private fun isShowing(dialog: Pattern) = locations.staminaDialogRegion.exists(dialog, similarity = SAME_DIALOG)

    /**
     * The game ignores taps while a dialog is still opening.
     */
    private fun waitUntilStill() {
        val start = TimeSource.Monotonic.markNow()
        val frames = mutableListOf<Pattern>()

        try {
            readUntilSettled(
                read = { staminaDialog().also { frames += it } },
                isSame = { current, previous -> current.findBestMatch(previous, STILL_DIALOG) != null },
                hasTimedOut = { start.elapsedNow() >= 1.seconds },
                pause = { SETTLE_INTERVAL.wait(applyMultiplier = false) },
            )
        } finally {
            frames.forEach { it.close() }
        }
    }

    private fun waitUntil(timeout: Duration, condition: () -> Boolean): Boolean {
        val start = TimeSource.Monotonic.markNow()

        while (!condition()) {
            if (start.elapsedNow() >= timeout) return false

            SETTLE_INTERVAL.wait(applyMultiplier = false)
        }

        return true
    }

    /**
     * The confirmation dialog starts at the amount needed for the quest, e.g. 4 Bronze Fruits for 40 AP.
     *
     * @return the amount that will be used
     */
    private fun selectAmount(useMax: Boolean, remaining: Int): Int {
        val initial = readSelectedAmount() ?: return 1
        if (!useMax) return initial

        return raiseToMax(
            initial = initial,
            limit = remaining,
            increase = { times -> locations.staminaIncreaseClick.click(times = times) },
            read = ::readSelectedAmount,
        )
    }

    private fun readSelectedAmount(): Int? {
        val start = TimeSource.Monotonic.markNow()

        return readUntilSettled(
            read = {
                parseSelectedAmount(
                    locations.staminaSelectedAmountRegion.detectText(outlinedText = true, upscale = true),
                )
            },
            isSame = { current, previous -> current == previous },
            hasTimedOut = { start.elapsedNow() >= 0.5.seconds },
            pause = { SETTLE_INTERVAL.wait(applyMultiplier = false) },
        )
    }

    fun isNeeded() = images[Images.Stamina] in locations.staminaScreenRegion

    fun refill() {
        if (isNeeded()) {
            refillOnce()
        }
    }

    fun autoDecrement() {
        val perServerConfigPref = prefs.selectedServerConfigPref
        // Auto-decrement apples
        perServerConfigPref.currentAppleCount =
            (perServerConfigPref.currentAppleCount - timesRefilled).coerceAtLeast(0)
    }

    private companion object {
        const val STILL_DIALOG = 0.998
        const val SAME_DIALOG = 0.9
    }
}
