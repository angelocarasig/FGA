package io.github.fate_grand_automata.ui

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test

class StepperTest {
    @Test
    fun `typed number is kept when in range`() {
        assertThat(typedNumber("42", 0..999)).isEqualTo(42)
        assertThat(typedNumber("007", 0..999)).isEqualTo(7)
    }

    @Test
    fun `typed number is limited to the range`() {
        assertThat(typedNumber("1000", 0..999)).isEqualTo(999)
        assertThat(typedNumber("0", 1..999)).isEqualTo(1)
    }

    @Test
    fun `empty text is the lowest value`() {
        assertThat(typedNumber("", 0..999)).isEqualTo(0)
    }
}
