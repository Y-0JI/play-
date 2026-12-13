package io.github.y0ji.play.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.y0ji.play.R
import io.github.y0ji.play.core.PlaybackState
import io.github.y0ji.play.util.formatDuration

val PlayerSpeedValues = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f)

fun speedLabel(value: Float): String =
    if (value == value.toInt().toFloat()) value.toInt().toString() else value.toString()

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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Text(stringResource(R.string.back), color = Color.White)
            }
            Text(
                text = title,
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onShowLogs) {
                Text(stringResource(R.string.player_log), color = Color.White)
            }
            IconButton(onClick = onToggleLock) {
                Icon(
                    painter = painterResource(R.drawable.ic_lock),
                    contentDescription = stringResource(R.string.player_lock),
                    tint = Color.White
                )
            }
            IconButton(onClick = onRotate) {
                Icon(
                    painter = painterResource(R.drawable.ic_rotate),
                    contentDescription = stringResource(R.string.player_rotate),
                    tint = Color.White
                )
            }
            IconButton(onClick = onPictureInPicture) {
                Icon(
                    painter = painterResource(R.drawable.ic_pip),
                    contentDescription = stringResource(R.string.player_pip),
                    tint = Color.White
                )
            }
        }

        Column {
            error?.let { message ->
                Text(
                    text = stringResource(R.string.player_error, message),
                    color = Color(0xFFFF8A80),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            val max = durationMs.coerceAtLeast(1L)
            Slider(
                value = positionMs.coerceIn(0L, max).toFloat(),
                onValueChange = { onSliderChange(it.toLong()) },
                valueRange = 0f..max.toFloat(),
                onValueChangeFinished = onSliderFinished
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onTogglePlayPause,
                    enabled = state?.fileLoaded == true || durationMs > 0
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
                        tint = Color.White
                    )
                }
                Text(
                    text = "${formatDuration(positionMs)} / ${formatDuration(durationMs)}",
                    color = Color.White
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onOpenTracks) {
                    Text(stringResource(R.string.player_audio), color = Color.White)
                }
                TextButton(onClick = onOpenSubtitles) {
                    Text(stringResource(R.string.player_subtitle), color = Color.White)
                }
                TextButton(onClick = onOpenSpeed) {
                    Text(
                        text = stringResource(
                            R.string.player_speed_option,
                            speedLabel((state?.speed ?: 1.0).toFloat())
                        ),
                        color = Color.White
                    )
                }
            }
        }
    }
}
