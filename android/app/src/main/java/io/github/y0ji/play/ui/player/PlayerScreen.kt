package io.github.y0ji.play.ui.player

import android.graphics.Color
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.y0ji.play.R
import io.github.y0ji.play.util.formatDuration

@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    viewModel: PlayerViewModel = viewModel()
) {
    val item by viewModel.item.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val view = LocalView.current

    var dragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableLongStateOf(0L) }

    BackHandler(onBack = onBack)
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            viewModel.onScreenDisposed()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.BLACK)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                SurfaceView(context).apply {
                    setBackgroundColor(Color.BLACK)
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            viewModel.onSurfaceAvailable(holder.surface)
                        }

                        override fun surfaceChanged(
                            holder: SurfaceHolder,
                            format: Int,
                            width: Int,
                            height: Int
                        ) = Unit

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            viewModel.onSurfaceDestroyed()
                        }
                    })
                }
            }
        )

        if (state?.fileLoaded != true && error == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = Color.WHITE)
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.player_loading),
                    color = Color.WHITE
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack) {
                    Text(stringResource(R.string.back), color = Color.WHITE)
                }
                Text(
                    text = item?.title.orEmpty(),
                    color = Color.WHITE,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Column {
                error?.let { message ->
                    Text(
                        text = stringResource(R.string.player_error, message),
                        color = ComposeColor(0xFFFF8A80),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (state?.buffering == true) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(8.dp),
                        color = Color.WHITE
                    )
                }

                val duration = state?.durationMs ?: 0L
                val max = duration.coerceAtLeast(1L)
                val position = if (dragging) dragPosition else state?.positionMs ?: 0L
                Slider(
                    value = position.coerceIn(0L, max).toFloat(),
                    onValueChange = {
                        dragging = true
                        dragPosition = it.toLong()
                    },
                    valueRange = 0f..max.toFloat(),
                    onValueChangeFinished = {
                        dragging = false
                        viewModel.seekTo(dragPosition)
                    }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = viewModel::togglePlayPause,
                        enabled = state?.fileLoaded == true || duration > 0
                    ) {
                        Icon(
                            painter = painterResource(
                                if (state?.paused == true) {
                                    android.R.drawable.ic_media_play
                                } else {
                                    android.R.drawable.ic_media_pause
                                }
                            ),
                            contentDescription = stringResource(
                                if (state?.paused == true) R.string.player_play else R.string.player_pause
                            ),
                            tint = Color.WHITE
                        )
                    }
                    Text(
                        text = "${formatDuration(position)} / ${formatDuration(duration)}",
                        color = Color.WHITE
                    )
                    Spacer(Modifier.weight(1f))
                    if (dragging) {
                        Text(
                            text = formatDuration(dragPosition),
                            color = Color.WHITE
                        )
                    }
                }
            }
        }
    }
}
