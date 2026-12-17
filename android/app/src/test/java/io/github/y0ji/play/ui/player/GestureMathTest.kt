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

    @Test
    fun pinchScaleUsesFingerDistanceRatio() {
        assertEquals(2f, GestureMath.pinchScale(100f, 200f), 0.0001f)
        assertEquals(0.5f, GestureMath.pinchScale(200f, 100f), 0.0001f)
        assertEquals(1f, GestureMath.pinchScale(0f, 200f), 0.0001f)
        assertEquals(1f, GestureMath.pinchScale(100f, 0f), 0.0001f)
    }

    @Test
    fun zoomIsClampedAndScaled() {
        assertEquals(2f, GestureMath.applyZoom(1f, 2f), 0.0001f)
        assertEquals(0.5f, GestureMath.applyZoom(1f, 0.1f), 0.0001f)
        assertEquals(5f, GestureMath.applyZoom(1f, 10f), 0.0001f)
        assertEquals(1f, GestureMath.applyZoom(2f, 0.5f), 0.0001f)
        assertEquals(1f, GestureMath.applyZoom(Float.NaN, 2f), 0.0001f)
    }
}
