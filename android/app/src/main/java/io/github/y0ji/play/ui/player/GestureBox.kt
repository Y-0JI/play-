package io.github.y0ji.play.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.y0ji.play.R
import io.github.y0ji.play.util.formatDuration
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class DragMode { None, Seek, Brightness, Volume }

private const val DRAG_THRESHOLD_PX = 24f

/**
 * Transparent layer that turns touches into player gestures: horizontal drag
 * seeks, vertical drag on the left half changes brightness, vertical drag on
 * the right half changes volume, double tap seeks +-10 s and a held touch
 * boosts the speed to 2x.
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
    modifier: Modifier = Modifier
) {
    val latestPosition = rememberUpdatedState(positionMs)
    val latestBrightness = rememberUpdatedState(brightness)
    val latestVolume = rememberUpdatedState(volume)

    var seekIndicator by remember { mutableLongStateOf(-1L) }
    var levelIndicator by remember { mutableIntStateOf(-1) }
    var seekTarget by remember { mutableLongStateOf(0L) }

    Box(
        modifier = modifier
            .pointerInput(enabled, durationMs) {
                if (!enabled) return@pointerInput
                var mode = DragMode.None
                var totalX = 0f
                var totalY = 0f
                var basePosition = 0L
                var baseBrightness = 0.5f
                var baseVolume = 0.5f
                detectDragGestures(
                    onDragStart = {
                        mode = DragMode.None
                        totalX = 0f
                        totalY = 0f
                        basePosition = latestPosition.value
                        baseBrightness = latestBrightness.value
                        baseVolume = latestVolume.value
                    },
                    onDrag = { change, dragAmount ->
                        totalX += dragAmount.x
                        totalY += dragAmount.y
                        if (mode == DragMode.None) {
                            mode = when {
                                abs(totalX) > DRAG_THRESHOLD_PX && abs(totalX) >= abs(totalY) ->
                                    DragMode.Seek

                                abs(totalY) > DRAG_THRESHOLD_PX ->
                                    if (change.position.x < size.width / 2f) {
                                        DragMode.Brightness
                                    } else {
                                        DragMode.Volume
                                    }

                                else -> DragMode.None
                            }
                        }
                        when (mode) {
                            DragMode.Seek -> {
                                val duration = durationMs.coerceAtLeast(0L)
                                val target = (basePosition + GestureMath.seekDelta(
                                    totalX,
                                    size.width.toFloat(),
                                    duration
                                )).coerceIn(0L, duration)
                                seekTarget = target
                                seekIndicator = target
                                onSeekPreview(target)
                            }

                            DragMode.Brightness -> {
                                val level = GestureMath.applyDelta(
                                    baseBrightness,
                                    GestureMath.brightnessDelta(totalY, size.height.toFloat())
                                )
                                levelIndicator = (level * 100).roundToInt()
                                onBrightnessChange(level)
                            }

                            DragMode.Volume -> {
                                val level = GestureMath.applyDelta(
                                    baseVolume,
                                    GestureMath.volumeDelta(totalY, size.height.toFloat())
                                )
                                levelIndicator = (level * 100).roundToInt()
                                onVolumeChange(level)
                            }

                            DragMode.None -> {}
                        }
                        change.consume()
                    },
                    onDragEnd = {
                        if (mode == DragMode.Seek) {
                            onSeekCommit(seekTarget)
                        }
                        mode = DragMode.None
                        seekIndicator = -1L
                        levelIndicator = -1
                    },
                    onDragCancel = {
                        mode = DragMode.None
                        seekIndicator = -1L
                        levelIndicator = -1
                    }
                )
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { offset ->
                        val half = size.width / 2f
                        onDoubleTap(
                            if (offset.x < half) -GestureMath.DOUBLE_TAP_MS else GestureMath.DOUBLE_TAP_MS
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
                    longPress.consume()
                    onBoostStart()
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed }) break
                        }
                    } finally {
                        onBoostEnd()
                    }
                }
            }
    ) {
        val indicator = when {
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
