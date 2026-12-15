package io.github.fate_grand_automata.scripts.modules

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import assertk.assertions.isSameInstanceAs
import io.github.fate_grand_automata.scripts.enums.CardAffinityEnum
import io.github.fate_grand_automata.scripts.enums.CardTypeEnum
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.ParsedCard
import io.github.fate_grand_automata.scripts.models.TeamSlot
import kotlin.test.Test

class ReadUntilSettledTest {
    private fun cards(
        type: CardTypeEnum = CardTypeEnum.Buster,
        affinity: CardAffinityEnum = CardAffinityEnum.Normal,
        servant: TeamSlot = TeamSlot.Unknown,
    ) = CommandCard.Face.list.map {
        ParsedCard(card = it, servant = servant, fieldSlot = null, type = type, affinity = affinity)
    }

    private var reads = 0

    private fun settle(vararg readings: List<ParsedCard>?): List<ParsedCard>? = readUntilSettled(
        read = { readings[reads++] },
        isSame = ::haveSameDetails,
        hasTimedOut = { reads == readings.size },
        pause = {},
    )

    @Test
    fun `two identical readings settle`() {
        val second = cards()

        assertThat(settle(cards(), second, cards())).isSameInstanceAs(second)
        assertThat(reads).isEqualTo(2)
    }

    @Test
    fun `unreadable cards are not a reading`() {
        assertThat(settle(null, null, cards())).isNull()
    }

    @Test
    fun `an unreadable frame in between starts over`() {
        assertThat(settle(cards(), null, cards())).isNull()
    }

    @Test
    fun `a changed type keeps waiting`() {
        assertThat(settle(cards(), cards(type = CardTypeEnum.Arts))).isNull()
    }

    @Test
    fun `an affinity label that appears late keeps waiting`() {
        val labelled = cards(affinity = CardAffinityEnum.Weak)

        assertThat(settle(cards(), cards(affinity = CardAffinityEnum.Weak), labelled)).isSameInstanceAs(labelled)
    }

    @Test
    fun `a servant that is recognized late keeps waiting`() {
        assertThat(settle(cards(), cards(servant = TeamSlot.A))).isNull()
    }
}
