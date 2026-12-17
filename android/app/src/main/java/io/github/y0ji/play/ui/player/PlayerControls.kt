package io.github.y0ji.play.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.y0ji.play.R
import io.github.y0ji.play.core.PlaybackState
import io.github.y0ji.play.util.formatDuration

val PlayerSpeedValues = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f)

private val PlayerBlue = Color(0xFF3C8CF0)

fun speedLabel(value: Float): String =
    if (value == value.toInt().toFloat()) value.toInt().toString() else value.toString()

@Composable
private fun PlayerAction(
    icon: Int,
    label: String,
    onClick: () -> Unit,
    iconContentDescription: String? = null
) {
    Row(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = iconContentDescription,
            tint = Color.White,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            maxLines = 1
        )
    }
}

@Composable
fun PlayerControls(
    title: String,
    state: PlaybackState?,
    positionMs: Long,
    durationMs: Long,
    error: String?,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSliderChange: (Long) -> Unit,
    onSliderFinished: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenTracks: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onToggleLock: () -> Unit,
    onRotate: () -> Unit,
    onPictureInPicture: () -> Unit,
    onShowLogs: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x1A000000))
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xCC000000),
                            Color(0x66000000),
                            Color.Transparent
                        )
                    )
                )
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = stringResource(R.string.back),
                        tint = Color.White
                    )
                }
                Text(
                    text = title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onShowLogs) {
                    Icon(
                        painter = painterResource(R.drawable.ic_log),
                        contentDescription = stringResource(R.string.player_log),
                        tint = Color.White
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxSize()
        ) {
            IconButton(
                onClick = onTogglePlayPause,
                enabled = state?.fileLoaded == true || durationMs > 0,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Icon(
                    painter = painterResource(
                        if (state?.paused == true) {
                            R.drawable.ic_play
                        } else {
                            R.drawable.ic_pause
                        }
                    ),
                    contentDescription = stringResource(
                        if (state?.paused == true) R.string.player_play else R.string.player_pause
                    ),
                    tint = Color.White,
                    modifier = Modifier.size(56.dp)
                )
            }
            IconButton(
                onClick = onToggleLock,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp)
                    .size(44.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_lock),
                    contentDescription = stringResource(R.string.player_lock),
                    tint = Color.White
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color(0x99000000),
                            Color(0xCC000000)
                        )
                    )
                )
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            error?.let { message ->
                Text(
                    text = stringResource(R.string.player_error, message),
                    color = Color(0xFFFF8A80),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(4.dp))
            }

            val max = durationMs.coerceAtLeast(1L)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatDuration(positionMs),
                    color = Color(0xCCFFFFFF),
                    fontSize = 10.sp,
                    maxLines = 1
                )
                Slider(
                    value = positionMs.coerceIn(0L, max).toFloat(),
                    onValueChange = { onSliderChange(it.toLong()) },
                    valueRange = 0f..max.toFloat(),
                    onValueChangeFinished = onSliderFinished,
                    colors = SliderDefaults.colors(
                        thumbColor = PlayerBlue,
                        activeTrackColor = PlayerBlue,
                        inactiveTrackColor = Color(0x4CFFFFFF)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                )
                Text(
                    text = formatDuration(durationMs),
                    color = Color(0xCCFFFFFF),
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                PlayerAction(
                    icon = R.drawable.ic_speed,
                    label = stringResource(
                        R.string.player_speed_option,
                        speedLabel((state?.speed ?: 1.0).toFloat())
                    ),
                    onClick = onOpenSpeed,
                    iconContentDescription = stringResource(R.string.player_speed)
                )
                PlayerAction(
                    icon = R.drawable.ic_audio,
                    label = stringResource(R.string.player_audio),
                    onClick = onOpenTracks
                )
                PlayerAction(
                    icon = R.drawable.ic_subtitle,
                    label = stringResource(R.string.player_subtitle),
                    onClick = onOpenSubtitles
                )
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = onRotate,
                    modifier = Modifier.offset(x = 4.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_rotate),
                        contentDescription = stringResource(R.string.player_rotate),
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = onPictureInPicture,
                    modifier = Modifier.offset(x = 4.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_pip),
                        contentDescription = stringResource(R.string.player_pip),
                        tint = Color.White
                    )
                }
            }
        }
    }
}
