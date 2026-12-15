package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.Images
import io.github.fate_grand_automata.scripts.ScriptLog
import io.github.fate_grand_automata.scripts.models.battle.BattleState
import io.github.lib_automata.Pattern
import io.github.lib_automata.dagger.ScriptScope
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.TimeSource

@ScriptScope
class StageTracker @Inject constructor(api: IFgoAutomataApi, private val state: BattleState) : IFgoAutomataApi by api {
    /**
     * Waits until the stage counter is fully drawn. A counter that is still fading in looks like a different stage.
     */
    fun waitUntilSteady(timeout: Duration) {
        val start = TimeSource.Monotonic.markNow()
        val counters = mutableListOf<Pattern>()

        try {
            val steadyCounter = readUntilSettled(
                read = { readStageCounter()?.also { counters += it } },
                isSame = { current, previous -> current.findBestMatch(previous, STEADY_SIMILARITY) != null },
                hasTimedOut = { start.elapsedNow() >= timeout },
                pause = { SETTLE_INTERVAL.wait(applyMultiplier = false) },
            )

            messages.log(ScriptLog.BattleScreenReady(start.elapsedNow(), isSteady = steadyCounter != null))
        } finally {
            counters.forEach { it.close() }
        }
    }

    private fun readStageCounter(): Pattern? = useSameSnapIn {
        // The position of the stage counter is found with the menu button and then kept for the whole run
        if (images[Images.BattleMenu] !in locations.battle.master.battleMenuRegion) {
            return@useSameSnapIn null
        }

        val counter = locations.battle.master.stageCountRegion
            .getPattern("STAGE-COUNTER")
            .use { it.threshold(stageCounterThreshold) }

        // Two blank images would count as the same
        if (counter.isBlack()) {
            counter.close()
            null
        } else {
            counter
        }
    }

    fun checkCurrentStage() {
        if (didStageChange()) {
            state.nextStage()

            takeStageSnapshot()
        }
    }

    private fun didStageChange(): Boolean {
        // Font of stage count number is different per region
        val snapshot = state.stageCountSnapshot
            ?: return true

        val matched = if (prefs.stageCounterNew) {
            // Take a screenshot of stage counter region on current screen and extract white pixels
            val current = locations.battle.master.stageCountRegion
                .getPattern("STAGE-COUNTER")

            current
                .use { it.threshold(stageCounterThreshold) }
                .use { currentWithThreshold ->
                    // Matching the images which have background filtered out
                    snapshot.findBestMatch(currentWithThreshold, prefs.platformPrefs.minSimilarity) != null
                }
        } else {
            // Compare last screenshot with current screen to determine if stage changed or not.
            locations.battle.master.stageCountRegion.exists(
                snapshot,
                similarity = prefs.stageCounterSimilarity,
            )
        }

        return !matched
    }

    private val stageCounterThreshold = 0.67

    private fun takeStageSnapshot() {
        val snapshot = locations.battle.master.stageCountRegion.getPattern("WAVE:${state.stage}")

        state.stageCountSnapshot = if (prefs.stageCounterNew) {
            // Extract white pixels from the image which gets rid of the background.
            snapshot.use { it.threshold(stageCounterThreshold) }
        } else {
            snapshot
        }
    }

    private companion object {
        const val STEADY_SIMILARITY = 0.95
    }
}
