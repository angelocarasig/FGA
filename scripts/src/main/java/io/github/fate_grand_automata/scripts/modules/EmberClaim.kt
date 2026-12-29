package io.github.fate_grand_automata.scripts.modules

import io.github.fate_grand_automata.scripts.EmberClaimStep
import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.Images
import io.github.fate_grand_automata.scripts.ScriptNotify
import io.github.fate_grand_automata.scripts.enums.GameServer
import io.github.fate_grand_automata.scripts.locations.EmberClaimLocations.Companion.FILTER_EXP_INDEX
import io.github.lib_automata.Location
import io.github.lib_automata.Match
import io.github.lib_automata.Pattern
import io.github.lib_automata.Region
import io.github.lib_automata.Swiper
import io.github.lib_automata.dagger.ScriptScope
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val MAX_FILTER_ATTEMPTS = 3
private val SCAN_INTERVAL = 100.milliseconds
private val SCREEN_TIMEOUT = 5.seconds
private val NAVIGATION_TIMEOUT = 15.seconds

/** The game shows a reaction to a tap sooner than this, unless it ignored the tap. */
private val IGNORED_TAP_TIMEOUT = 500.milliseconds

/** Longer than a screen transition. Tap effects can hide a button too, so this shouldn't be much longer. */
private val TRANSITION_TIMEOUT = 2.seconds
private val RECEIVE_TIMEOUT = 20.seconds

/** The same Servant at another level still scores around 0.83. */
private const val SAME_SERVANT_SIMILARITY = 0.9

private const val SAME_LIST_POSITION_SIMILARITY = 0.95

/** Enough for a full Servant storage. */
private const val MAX_SCROLLS = 60

/** An unchanged number scores above 0.92, a changed one can score up to 0.8. */
private const val SAME_COUNT_SIMILARITY = 0.9

/** Unselected categories have a brightness of at most 0.4, selected ones of at least 0.65. */
private const val SELECTED_CATEGORY_BRIGHTNESS = 0.55

/**
 * Leaves the Servant enhancement screen to receive all EXP cards from the present box, then
 * returns to the same Servant.
 */
@ScriptScope
class EmberClaim @Inject constructor(
    api: IFgoAutomataApi,
    private val connectionRetry: ConnectionRetry,
    private val enhancementScreen: EnhancementScreen,
    private val swipe: Swiper,
) : IFgoAutomataApi by api {
    enum class Result {
        Claimed,
        NoEmbersInPresentBox,
        ServantNotFound,
        Failed,
    }

    // Only the English server has the images for this
    val isSupported get() = prefs.gameServer is GameServer.En

    private val region get() = locations.emberClaim

    val emptyMaterial get() = images[Images.EnhancementEmptyMaterial] to region.firstMaterialRegion

    fun claim(): Result = region.servantCardRegion.getPattern("servant card").use { card ->
        val portrait = readServantPortrait() ?: return Result.ServantNotFound

        portrait.use {
            notify(EmberClaimStep.OpenPresentBox)

            val isInPresentBox = tapUntil(Images.Back, region.topLeftRegion) { isServantSelected() } &&
                tapUntil(Images.BackToEnhancement, region.topLeftRegion) { isEnhancementMenu() } &&
                tapUntil(Images.PresentBoxIcon, region.presentBoxIconRegion) { isPresentBox() }

            if (!isInPresentBox || !filterByExp()) {
                return Result.Failed
            }

            val received = receiveAll()

            if (received != Result.Claimed) {
                return received
            }

            returnToServant(it, card)
        }
    }

    /**
     * The Servant being enhanced is the only one in the list with a Remove button.
     *
     * @return null if it can't be found or looks the same as another Servant next to it
     */
    private fun readServantPortrait(): Pattern? {
        notify(EmberClaimStep.FindServant)

        val isListOpen = tapUntil(Images.ChooseServant, region.topLeftRegion) {
            images[Images.ServantListRemove] in region.servantListRegion
        }

        if (!isListOpen) return null

        return useSameSnapIn {
            region.servantListRegion.find(images[Images.ServantListRemove])
                ?.let { region.servantPortraitRegion(it.region.center).getPattern("servant portrait") }
                ?.takeIf { findServants(it).size == 1 }
        }
    }

    private fun filterByExp(): Boolean {
        notify(EmberClaimStep.Filter)

        val isDialogOpen = tapUntil(
            listOf(Images.PresentBoxFilter, Images.PresentBoxFilterOff),
            region.filterButtonRegion,
        ) { isFilterDialog() }

        if (!isDialogOpen) {
            return false
        }

        repeat(MAX_FILTER_ATTEMPTS) {
            val selected = readSettledCategories() ?: return false

            categoriesToToggle(selected, FILTER_EXP_INDEX)
                .forEach { region.filterCategories[it].click() }

            if (waitUntil(SCREEN_TIMEOUT) { isOnlyExpSelected() }) {
                return tapUntil(Images.Ok, region.filterOkRegion) { !isFilterDialog() && isPresentBox() }
            }
        }

        return false
    }

    private fun isOnlyExpSelected() =
        readCategories()?.let { categoriesToToggle(it, FILTER_EXP_INDEX).isEmpty() } ?: false

    private fun readSettledCategories(): List<Boolean>? {
        val timeoutMark = TimeSource.Monotonic.markNow() + SCREEN_TIMEOUT

        return readUntilSettled(
            read = { useSameSnapIn { readCategories() } },
            isSame = { current, previous -> current == previous },
            hasTimedOut = { timeoutMark.hasPassedNow() },
            pause = { SETTLE_INTERVAL.wait() },
        )
    }

    private fun readCategories(): List<Boolean>? {
        if (!isFilterDialog()) return null

        return region.filterCategories.map(::isCategorySelected)
    }

    private fun isCategorySelected(category: Location) =
        region.filterCategoryBackgroundRegion(category).getPattern().use { background ->
            background.threshold(SELECTED_CATEGORY_BRIGHTNESS).use { it.isWhite() }
        }

    private fun receiveAll(): Result = region.presentCountRegion.getPattern("present count").use { count ->
        notify(EmberClaimStep.Receive)

        if (isPresentBoxEmpty()) {
            return Result.NoEmbersInPresentBox
        }

        val isConfirming = tapUntil(Images.PresentBoxReceiveAll, region.receiveAllRegion) {
            images[Images.PresentBoxReceive] in region.confirmReceiveRegion
        }

        if (!isConfirming) {
            return if (isPresentBoxEmpty()) Result.NoEmbersInPresentBox else Result.Failed
        }

        val isConfirmed = tapUntil(Images.PresentBoxReceive, region.confirmReceiveRegion) {
            images[Images.PresentBoxReceive] !in region.confirmReceiveRegion
        }

        var wasInventoryFull = false

        val isReceived = isConfirmed &&
            waitUntil(RECEIVE_TIMEOUT) {
                if (images[Images.Close] in region.inventoryFullCloseRegion) {
                    // The game receives as many cards as fit before it shows this dialog, so it isn't a failure
                    wasInventoryFull = true
                    region.inventoryFullCloseRegion.click()

                    return@waitUntil false
                }

                val hasCountChanged = !region.presentCountRegion.exists(count, similarity = SAME_COUNT_SIMILARITY)

                isPresentBoxEmpty() || (isPresentBox() && (wasInventoryFull || hasCountChanged))
            }

        return if (isReceived) Result.Claimed else Result.Failed
    }

    private fun returnToServant(portrait: Pattern, card: Pattern): Result {
        notify(EmberClaimStep.Return)

        val isServantSlotEmpty = tapUntil(Images.Back, region.topLeftRegion) { isEnhancementMenu() } &&
            tapUntil(Images.EnhancementMenuServant, region.menuServantRegion) { enhancementScreen.isNothingSelected() }

        if (!isServantSlotEmpty) {
            return Result.Failed
        }

        val isListOpen = tapUntil(Images.EmptyEnhance, locations.emptyEnhanceRegion) {
            images[Images.ServantList] in region.servantListLabelRegion
        }

        if (!isListOpen) {
            return Result.Failed
        }

        val servant = findByScrolling(
            find = { findSettledServant(portrait) },
            scroll = ::scrollServantList,
            maxScrolls = MAX_SCROLLS,
        ) ?: return Result.ServantNotFound

        servant.region.click()

        val isSameServant = waitUntil(SCREEN_TIMEOUT) {
            isServantSelected() &&
                region.servantCardRegion.exists(card, similarity = SAME_SERVANT_SIMILARITY)
        }

        return if (isSameServant) Result.Claimed else Result.ServantNotFound
    }

    private fun findServants(portrait: Pattern): List<Match> =
        region.servantListRegion.findAll(portrait, SAME_SERVANT_SIMILARITY)

    /**
     * Waits for the list to stop moving, so that the tap doesn't land on another Servant.
     */
    private fun findSettledServant(portrait: Pattern): Match? {
        if (findServants(portrait).isEmpty()) return null

        val timeoutMark = TimeSource.Monotonic.markNow() + SCREEN_TIMEOUT

        return readUntilSettled(
            read = { findServants(portrait).singleOrNull() },
            isSame = { current, previous -> current.region == previous.region },
            hasTimedOut = { timeoutMark.hasPassedNow() },
            pause = { SETTLE_INTERVAL.wait() },
        )
    }

    /**
     * @return whether the list moved
     */
    private fun scrollServantList(): Boolean =
        region.servantListContentRegion.getPattern("servant list").use { previous ->
            swipe(region.servantListSwipeStart, region.servantListSwipeEnd)

            !region.servantListContentRegion.exists(previous, similarity = SAME_LIST_POSITION_SIMILARITY)
        }

    private fun isServantSelected() = images[Images.ChooseServant] in region.topLeftRegion

    /**
     * The menu also shows through the present box while that has nothing to list.
     */
    private fun isEnhancementMenu() = images[Images.EnhancementMenuServant] in region.menuServantRegion &&
        !isPresentBox()

    private fun isPresentBox() = images[Images.PresentBoxReceiveAll] in region.receiveAllRegion

    private fun isPresentBoxEmpty() = images[Images.PresentBoxEmpty] in region.presentBoxEmptyRegion

    private fun isFilterDialog() = images[Images.Ok] in region.filterOkRegion &&
        images[Images.PresentBoxFilterExp] in region.filterExpRegion

    private fun notify(step: EmberClaimStep) = messages.notify(ScriptNotify.ClaimingEmbers(step))

    private fun tapUntil(button: Images, buttonRegion: Region, isDone: () -> Boolean) =
        tapUntil(listOf(button), buttonRegion, isDone)

    /**
     * The game ignores taps for a moment after screen transitions, so one tap isn't always enough.
     * A button that never disappeared since the last tap is still the same one, so it is safe to tap it again.
     * Otherwise, the next screen can have a similar button in the same place, so it gets time to load first.
     */
    private fun tapUntil(buttons: List<Images>, buttonRegion: Region, isDone: () -> Boolean): Boolean {
        val retap = RetapTracker(IGNORED_TAP_TIMEOUT, TRANSITION_TIMEOUT)
        val start = TimeSource.Monotonic.markNow()

        return waitUntil(NAVIGATION_TIMEOUT) {
            if (isDone()) return@waitUntil true

            val button = buttonRegion.find(buttons.map { images[it] })

            if (retap.shouldTap(isVisible = button != null, now = start.elapsedNow())) {
                button?.region?.click()
                retap.onTapped(start.elapsedNow())
            }

            false
        }
    }

    private fun waitUntil(timeout: Duration, condition: () -> Boolean): Boolean {
        val timeoutMark = TimeSource.Monotonic.markNow() + timeout

        while (true) {
            if (connectionRetry.needsToRetry()) {
                connectionRetry.retry()
            }

            if (useSameSnapIn(condition)) {
                return true
            }

            if (timeoutMark.hasPassedNow()) {
                return false
            }

            SCAN_INTERVAL.wait()
        }
    }
}
