package io.github.fate_grand_automata.scripts.locations

import io.github.lib_automata.Location
import io.github.lib_automata.Region
import javax.inject.Inject

class EmberClaimLocations @Inject constructor(scriptAreaTransforms: IScriptAreaTransforms) :
    IScriptAreaTransforms by scriptAreaTransforms {

    /** Holds the back button and, on the Servant enhancement screen, the Choose Servant button. */
    val topLeftRegion = Region(0, 0, 900, 180)

    val firstMaterialRegion = Region(-520, if (isWide) 280 else 320, 220, 260).xFromCenter()

    /** The artwork on the large Servant card, without the frame and the stats. */
    val servantCardRegion = Region(-1180, 300, 580, 780).xFromCenter()

    val servantListRegion = scriptArea.copy(y = 280, height = scriptArea.height - 280)

    val servantListLabelRegion = Region(0, 190, 900, 140)

    /** Only cards, so that it stays the same as long as the list doesn't scroll. */
    val servantListContentRegion = Region(-1130, 400, 1800, 850).xFromCenter()

    // Between two columns, so that no Servant is pressed. Shorter than the visible part of the list, so none is skipped.
    val servantListSwipeStart = Location(-882, if (canLongSwipe) 1200 else 1050).xFromCenter()
    val servantListSwipeEnd = Location(-882, if (canLongSwipe) 350 else 575).xFromCenter()

    /** The level and face of a Servant in the list, based on the center of its Remove button. */
    fun servantPortraitRegion(removeButton: Location) = Region(-102, -210, 206, 160) + removeButton

    val menuServantRegion = Region(-1280, 160, 1280, 360).xFromRight()

    val presentBoxIconRegion = Region(-900, 1160, 1000, 280).xFromCenter()

    val receiveAllRegion = Region(640, 320, 500, 240).xFromCenter()

    val filterButtonRegion = Region(900, 160, 280, 180).xFromCenter()

    /** The current number of presents, without the limit next to it. */
    val presentCountRegion = Region(if (isWide) -960 else -848, 196, 110, 64).xFromCenter()

    val presentBoxEmptyRegion = Region(-1240, 740, 700, 200).xFromCenter()

    val confirmReceiveRegion = Region(200, 1040, 420, 180).xFromCenter()

    val inventoryFullCloseRegion = Region(-160, 1070, 320, 110).xFromCenter()

    val filterOkRegion = Region(720, 1210, 230, 120).xFromCenter()

    /** The category buttons in the filter dialog, row by row. The last one is an empty space. */
    val filterCategories = listOf(498, 662, 824, 986).flatMap { y ->
        listOf(-634, -212, 212, 634).map { x -> Location(x, y).xFromCenter() }
    }

    val filterExpRegion = Region(-90, -54, 180, 110) + filterCategories[FILTER_EXP_INDEX]

    /** The left end of a category button, which no label reaches. */
    fun filterCategoryBackgroundRegion(category: Location) = Region(-176, -20, 8, 40) + category

    companion object {
        const val FILTER_EXP_INDEX = 1
    }
}
