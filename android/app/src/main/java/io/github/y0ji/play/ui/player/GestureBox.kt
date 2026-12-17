package io.github.y0ji.play.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.y0ji.play.R
import io.github.y0ji.play.util.formatDuration
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class DragMode { None, Seek, Brightness, Volume, Pinch }

private class TwoFingerState {
    var active: Boolean = false
}

private const val DRAG_THRESHOLD_PX = 24f
private const val PINCH_THRESHOLD_PX = 12f

private fun fingerDistance(first: Offset, second: Offset): Float =
    hypot((first.x - second.x).toDouble(), (first.y - second.y).toDouble()).toFloat()

/**
 * Transparent layer that turns touches into player gestures: horizontal drag
 * seeks, vertical drag on the left half changes brightness, vertical drag on
 * the right half changes volume, double tap seeks +-10 s, a held touch boosts
 * the speed to 2x and a two-finger pinch zooms the video. While two fingers
 * are down, one-finger drag and long-press gestures stay suppressed so the
 * side brightness/volume gestures cannot steal a pinch.
 */
@Composable
fun GestureBox(
    enabled: Boolean,
    durationMs: Long,
    positionMs: Long,
    brightness: Float,
    volume: Float,
    onTap: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onDoubleTap: (Long) -> Unit,
    onBoostStart: () -> Unit,
    onBoostEnd: () -> Unit,
    zoom: Float = 1f,
    onZoom: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val latestDuration = rememberUpdatedState(durationMs)
    val latestPosition = rememberUpdatedState(positionMs)
    val latestBrightness = rememberUpdatedState(brightness)
    val latestVolume = rememberUpdatedState(volume)
    val latestZoom = rememberUpdatedState(zoom)
    val latestOnTap = rememberUpdatedState(onTap)
    val latestOnSeekPreview = rememberUpdatedState(onSeekPreview)
    val latestOnSeekCommit = rememberUpdatedState(onSeekCommit)
    val latestOnBrightnessChange = rememberUpdatedState(onBrightnessChange)
    val latestOnVolumeChange = rememberUpdatedState(onVolumeChange)
    val latestOnZoom = rememberUpdatedState(onZoom)
    val latestOnDoubleTap = rememberUpdatedState(onDoubleTap)
    val latestOnBoostStart = rememberUpdatedState(onBoostStart)
    val latestOnBoostEnd = rememberUpdatedState(onBoostEnd)
    val twoFinger = remember { TwoFingerState() }

    var seekIndicator by remember { mutableLongStateOf(-1L) }
    var levelIndicator by remember { mutableIntStateOf(-1) }
    var zoomIndicator by remember { mutableIntStateOf(-1) }

    Box(
        modifier = modifier
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val touchSlop = viewConfiguration.touchSlop
                try {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        twoFinger.active = false
                        var mode = DragMode.None
                        var totalX = 0f
                        var totalY = 0f
                        var basePosition = 0L
                        var baseBrightness = 0.5f
                        var baseVolume = 0.5f
                        var seekTarget = 0L
                        var pinchStartDistance = 0f
                        var pinchBaseZoom = 1f
                        var pinchStarted = false
                        var multiTouchGesture = false
                        var pastSlop = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }

                            if (pressed.isEmpty()) {
                                if (mode == DragMode.Seek) {
                                    latestOnSeekCommit.value.invoke(seekTarget)
                                }
                                if (multiTouchGesture || mode != DragMode.None) {
                                    event.changes.forEach { it.consume() }
                                }
                                mode = DragMode.None
                                seekIndicator = -1L
                                levelIndicator = -1
                                zoomIndicator = -1
                                twoFinger.active = false
                                break
                            }

                            if (pressed.size >= 2) {
                                if (!multiTouchGesture) {
                                    // A second finger turns the gesture into a
                                    // pinch. Cancel a half-started one-finger drag
                                    // without committing it and restore the level
                                    // it may have changed.
                                    multiTouchGesture = true
                                    twoFinger.active = true
                                    when (mode) {
                                        DragMode.Seek ->
                                            latestOnSeekPreview.value.invoke(basePosition)

                                        DragMode.Brightness ->
                                            latestOnBrightnessChange.value.invoke(baseBrightness)

                                        DragMode.Volume ->
                                            latestOnVolumeChange.value.invoke(baseVolume)

                                        else -> {}
                                    }
                                    mode = DragMode.Pinch
                                    seekIndicator = -1L
                                    levelIndicator = -1
                                    pinchStarted = false
                                    pinchBaseZoom = latestZoom.value
                                    pinchStartDistance = fingerDistance(
                                        pressed[0].position,
                                        pressed[1].position
                                    )
                                }
                                val distance = fingerDistance(
                                    pressed[0].position,
                                    pressed[1].position
                                )
                                if (!pinchStarted &&
                                    abs(distance - pinchStartDistance) >= PINCH_THRESHOLD_PX
                                ) {
                                    pinchStarted = true
                                }
                                if (pinchStarted && pinchStartDistance > 0f) {
                                    val scale = GestureMath.pinchScale(
                                        pinchStartDistance,
                                        distance
                                    )
                                    val nextZoom = GestureMath.applyZoom(pinchBaseZoom, scale)
                                    zoomIndicator = (nextZoom * 100f).roundToInt()
                                    latestOnZoom.value.invoke(nextZoom)
                                }
                                event.changes.forEach { it.consume() }
                                continue
                            }

                            val change = pressed[0]
                            if (multiTouchGesture) {
                                // Keep ignoring the remaining finger until every
                                // finger has lifted so it cannot start a side drag.
                                event.changes.forEach { it.consume() }
                                continue
                            }

                            totalX = change.position.x - down.position.x
                            totalY = change.position.y - down.position.y
                            if (!pastSlop &&
                                hypot(totalX.toDouble(), totalY.toDouble()) >
                                touchSlop.toDouble()
                            ) {
                                pastSlop = true
                            }
                            if (mode == DragMode.None) {
                                mode = when {
                                    abs(totalX) > DRAG_THRESHOLD_PX &&
                                        abs(totalX) >= abs(totalY) -> {
                                        basePosition = latestPosition.value
                                        DragMode.Seek
                                    }

                                    abs(totalY) > DRAG_THRESHOLD_PX -> {
                                        baseBrightness = latestBrightness.value
                                        baseVolume = latestVolume.value
                                        if (change.position.x < size.width / 2f) {
                                            DragMode.Brightness
                                        } else {
                                            DragMode.Volume
                                        }
                                    }

                                    else -> DragMode.None
                                }
                            }
                            when (mode) {
                                DragMode.Seek -> {
                                    val duration = latestDuration.value.coerceAtLeast(0L)
                                    val target = (basePosition + GestureMath.seekDelta(
                                        totalX,
                                        size.width.toFloat(),
                                        duration
                                    )).coerceIn(0L, duration)
                                    seekTarget = target
                                    seekIndicator = target
                                    latestOnSeekPreview.value.invoke(target)
                                }

                                DragMode.Brightness -> {
                                    val level = GestureMath.applyDelta(
                                        baseBrightness,
                                        GestureMath.brightnessDelta(
                                            totalY,
                                            size.height.toFloat()
                                        )
                                    )
                                    levelIndicator = (level * 100).roundToInt()
                                    latestOnBrightnessChange.value.invoke(level)
                                }

                                DragMode.Volume -> {
                                    val level = GestureMath.applyDelta(
                                        baseVolume,
                                        GestureMath.volumeDelta(
                                            totalY,
                                            size.height.toFloat()
                                        )
                                    )
                                    levelIndicator = (level * 100).roundToInt()
                                    latestOnVolumeChange.value.invoke(level)
                                }

                                DragMode.None, DragMode.Pinch -> {}
                            }
                            if (pastSlop || mode != DragMode.None) {
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                } finally {
                    twoFinger.active = false
                    seekIndicator = -1L
                    levelIndicator = -1
                    zoomIndicator = -1
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onTap = { latestOnTap.value.invoke() },
                    onDoubleTap = { offset ->
                        val half = size.width / 2f
                        latestOnDoubleTap.value.invoke(
                            if (offset.x < half) {
                                -GestureMath.DOUBLE_TAP_MS
                            } else {
                                GestureMath.DOUBLE_TAP_MS
                            }
                        )
                    }
                )
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val longPress = awaitLongPressOrCancellation(down.id)
                        ?: return@awaitEachGesture
                    if (twoFinger.active) return@awaitEachGesture
                    longPress.consume()
                    latestOnBoostStart.value.invoke()
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty() ||
                                pressed.size >= 2 ||
                                twoFinger.active
                            ) {
                                break
                            }
                        }
                    } finally {
                        latestOnBoostEnd.value.invoke()
                    }
                }
            }
    ) {
        val indicator = when {
            zoomIndicator >= 0 -> stringResource(R.string.player_percent, zoomIndicator)
            seekIndicator >= 0L -> formatDuration(seekIndicator)
            levelIndicator >= 0 -> stringResource(R.string.player_percent, levelIndicator)
            else -> null
        }
        indicator?.let { text ->
            Text(
                text = text,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}
