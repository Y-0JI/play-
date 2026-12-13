package io.github.y0ji.play.ui.player

/**
 * Pure math behind the player gestures. No Compose or Android types here so it
 * can be unit tested on the host.
 */
object GestureMath {
    /** A full-width horizontal drag moves the position by 90 seconds. */
    const val SEEK_WINDOW_MS = 90_000L

    /** Double tap seeks by 10 seconds. */
    const val DOUBLE_TAP_MS = 10_000L

    fun seekDelta(dxPx: Float, widthPx: Float, durationMs: Long): Long {
        if (widthPx <= 0f || durationMs <= 0L || dxPx == 0f) return 0L
        val delta = (dxPx / widthPx) * SEEK_WINDOW_MS
        return delta.toLong().coerceIn(-durationMs, durationMs)
    }

    /** Drag up raises the level, drag down lowers it. */
    fun volumeDelta(dyPx: Float, heightPx: Float): Float {
        if (heightPx <= 0f) return 0f
        return (-dyPx / heightPx).coerceIn(-1f, 1f)
    }

    fun brightnessDelta(dyPx: Float, heightPx: Float): Float = volumeDelta(dyPx, heightPx)

    fun applyDelta(current: Float, delta: Float): Float = (current + delta).coerceIn(0f, 1f)
}
