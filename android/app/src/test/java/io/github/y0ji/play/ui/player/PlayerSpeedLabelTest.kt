package io.github.y0ji.play.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerSpeedLabelTest {
    @Test
    fun integerSpeedValuesHaveNoDecimalSuffix() {
        assertEquals("1", speedLabel(1.0f))
        assertEquals("4", speedLabel(4.0f))
    }

    @Test
    fun fractionalSpeedValuesKeepShortDecimalForm() {
        assertEquals("1.5", speedLabel(1.5f))
        assertEquals("0.25", speedLabel(0.25f))
    }
}
