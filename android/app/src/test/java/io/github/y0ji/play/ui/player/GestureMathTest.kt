package io.github.y0ji.play.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class GestureMathTest {
    @Test
    fun horizontalDragMapsToNinetySeconds() {
        assertEquals(45_000L, GestureMath.seekDelta(500f, 1000f, 90_000L))
    }

    @Test
    fun clampsToDuration() {
        assertEquals(90_000L, GestureMath.seekDelta(10_000f, 1000f, 90_000L))
    }

    @Test
    fun clampsNegativeSide() {
        assertEquals(-90_000L, GestureMath.seekDelta(-10_000f, 1000f, 90_000L))
    }

    @Test
    fun zeroWidthOrDurationIsSafe() {
        assertEquals(0L, GestureMath.seekDelta(100f, 0f, 90_000L))
        assertEquals(0L, GestureMath.seekDelta(100f, 1000f, 0L))
        assertEquals(0f, GestureMath.volumeDelta(100f, 0f), 0.0001f)
    }

    @Test
    fun verticalDragUpRaisesLevel() {
        assertEquals(0.1f, GestureMath.volumeDelta(-100f, 1000f), 0.0001f)
        assertEquals(-0.1f, GestureMath.brightnessDelta(100f, 1000f), 0.0001f)
    }

    @Test
    fun levelStaysInRange() {
        assertEquals(1f, GestureMath.applyDelta(0.95f, 0.2f), 0.0001f)
        assertEquals(0f, GestureMath.applyDelta(0.05f, -0.2f), 0.0001f)
    }
}
