package io.github.y0ji.play.ui.player

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Rect
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Rational
import android.view.PixelCopy
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.y0ji.play.R
import io.github.y0ji.play.core.TrackInfo
import io.github.y0ji.play.playback.PipState
import io.github.y0ji.play.playback.PlaybackService
import io.github.y0ji.play.util.formatDuration
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun PlayerScreen(
    onBack: () -> Unit,
    viewModel: PlayerViewModel = viewModel()
) {
    val item by viewModel.item.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val subtitles by viewModel.subtitles.collectAsStateWithLifecycle()
    val view = LocalView.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) {
        runCatching { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }.getOrNull()
    }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    val inPip = PipState.inPictureInPicture

    var surfaceView by remember { mutableStateOf<SurfaceView?>(null) }
    var pipSnapshot by remember { mutableStateOf<Bitmap?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableLongStateOf(0L) }
    var pendingSeek by remember { mutableStateOf<Long?>(null) }
    var pendingOrigin by remember { mutableLongStateOf(0L) }
    var showLogs by remember { mutableStateOf(false) }
    var showSpeed by remember { mutableStateOf(false) }
    var showAudio by remember { mutableStateOf(false) }
    var showSubtitles by remember { mutableStateOf(false) }
    var logs by remember { mutableStateOf<List<String>>(emptyList()) }

    var brightness by remember {
        mutableFloatStateOf(
            (activity?.window?.attributes?.screenBrightness ?: -1f).takeIf { it >= 0f } ?: 0.5f
        )
    }
    var volume by remember { mutableFloatStateOf(readVolume(audioManager)) }


    fun applyBrightness(level: Float) {
        val clamped = level.coerceIn(0.02f, 1f)
        brightness = clamped
        val window = activity?.window ?: return
        val attributes = window.attributes
        attributes.screenBrightness = clamped
        window.attributes = attributes
    }

    fun applyVolume(level: Float) {
        val clamped = level.coerceIn(0f, 1f)
        volume = clamped
        val manager = audioManager ?: return
        runCatching {
            val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (max <= 0) return@runCatching
            val index = (clamped * max).roundToInt().coerceIn(0, max)
            manager.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0)
        }
    }

    fun markPendingSeek(target: Long) {
        if (pendingSeek == null) {
            pendingOrigin = state?.positionMs ?: 0L
        }
        pendingSeek = target
    }

    fun seekBy(deltaMs: Long) {
        val duration = (state?.durationMs ?: 0L).coerceAtLeast(0L)
        val current = pendingSeek ?: state?.positionMs ?: 0L
        val target = (current + deltaMs).coerceIn(0L, duration)
        markPendingSeek(target)
        viewModel.seekTo(target)
    }

    fun enterPipNow() {
        val target = activity ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            // Without the source rect the system fades in a generic black
            // rectangle during the PiP animation instead of the video.
            val bounds = surfaceView?.let { view ->
                val location = IntArray(2)
                view.getLocationInWindow(location)
                Rect(
                    location[0],
                    location[1],
                    location[0] + view.width,
                    location[1] + view.height
                )
            }?.takeIf { !it.isEmpty && it.width() > 0 && it.height() > 0 }
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
            if (bounds != null) params.setSourceRectHint(bounds)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                params.setSeamlessResizeEnabled(true)
            }
            val entered = target.enterPictureInPictureMode(params.build())
            if (!entered) pipSnapshot = null
        }.onFailure { pipSnapshot = null }
    }

    fun enterPipMode() {
        val surface = surfaceView
        if (surface == null || surface.width <= 0 || surface.height <= 0) {
            enterPipNow()
            return
        }
        // SurfaceView lives in its own layer, which the system PiP animation
        // does not include. Show a still frame in the window layer first so the
        // PiP window shows the video instead of black with the app icon.
        controlsVisible = false
        val snapshot = Bitmap.createBitmap(surface.width, surface.height, Bitmap.Config.ARGB_8888)
        val handler = Handler(Looper.getMainLooper())
        runCatching {
            PixelCopy.request(surface, snapshot, { result ->
                if (result == PixelCopy.SUCCESS) {
                    pipSnapshot = snapshot
                    surface.postDelayed({ enterPipNow() }, 60L)
                } else {
                    snapshot.recycle()
                    enterPipNow()
                }
            }, handler)
        }.onFailure {
            snapshot.recycle()
            enterPipNow()
        }
    }

    fun rotateScreen() {
        val target = activity ?: return
        target.requestedOrientation =
            if (target.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }
    }

    LaunchedEffect(state?.positionMs, pendingSeek) {
        val target = pendingSeek ?: return@LaunchedEffect
        val current = state?.positionMs ?: return@LaunchedEffect
        val nearTarget = abs(current - target) < 1500L
        // Keyframe seeks may land before the exact target.
        val movedTowardTarget = abs(current - pendingOrigin) > 1000L &&
            abs(current - target) < abs(pendingOrigin - target)
        if (nearTarget || movedTowardTarget) {
            pendingSeek = null
        }
    }

    LaunchedEffect(controlsVisible, locked, showSpeed, state?.paused) {
        if (controlsVisible && !locked && !showSpeed && state?.paused != true) {
            delay(4_000L)
            controlsVisible = false
        }
    }

    // The notification needs a runtime permission on Android 13 and newer.
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Keep playback in the background through the foreground service.
    LaunchedEffect(state?.fileLoaded) {
        if (state?.fileLoaded == true) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, PlaybackService::class.java)
                )
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onActivityStopped() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onActivityStarted() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onActivityResumed() }
    LaunchedEffect(inPip) { viewModel.onPipChanged(inPip) }
    LaunchedEffect(pipSnapshot, inPip) {
        if (pipSnapshot != null) {
            delay(if (inPip) 500L else 1_500L)
            pipSnapshot = null
        }
    }

    BackHandler(onBack = onBack)
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            viewModel.onScreenDisposed()
            runCatching { context.stopService(Intent(context, PlaybackService::class.java)) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                SurfaceView(context).also { created ->
                    surfaceView = created
                }.apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            val frame = holder.surfaceFrame
                            viewModel.onSurfaceAvailable(
                                holder.surface,
                                frame.width(),
                                frame.height()
                            )
                        }

                        override fun surfaceChanged(
                            holder: SurfaceHolder,
                            format: Int,
                            width: Int,
                            height: Int
                        ) {
                            viewModel.onSurfaceChanged(width, height)
                        }

                        override fun surfaceDestroyed(holder: SurfaceHolder) {
                            viewModel.onSurfaceDestroyed()
                        }
                    })
                }
            }
        )

        pipSnapshot?.let { snapshot ->
            Image(
                bitmap = snapshot.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        }

        GestureBox(
            enabled = !locked && !inPip,
            durationMs = state?.durationMs ?: 0L,
            positionMs = pendingSeek ?: state?.positionMs ?: 0L,
            brightness = brightness,
            volume = volume,
            onTap = { controlsVisible = !controlsVisible },
            onSeekPreview = { target -> markPendingSeek(target) },
            onSeekCommit = { target ->
                markPendingSeek(target)
                viewModel.seekTo(target)
            },
            onBrightnessChange = { level -> applyBrightness(level) },
            onVolumeChange = { level -> applyVolume(level) },
            onDoubleTap = { delta ->
                controlsVisible = true
                seekBy(delta)
            },
            onBoostStart = viewModel::beginSpeedBoost,
            onBoostEnd = viewModel::endSpeedBoost,
            modifier = Modifier.fillMaxSize()
        )

        if (state?.fileLoaded != true && error == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = Color.White)
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.player_loading),
                    color = Color.White
                )
            }
        }

        if (state?.buffering == true) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(8.dp),
                color = Color.White
            )
        }

        val duration = state?.durationMs ?: 0L
        val seekTarget = pendingSeek
        val position = when {
            dragging -> dragPosition
            seekTarget != null -> seekTarget
            else -> state?.positionMs ?: 0L
        }

        if (controlsVisible && !locked && !inPip) {
            PlayerControls(
                title = item?.title.orEmpty(),
                state = state,
                positionMs = position,
                durationMs = duration,
                error = error,
                onBack = onBack,
                onTogglePlayPause = viewModel::togglePlayPause,
                onSliderChange = { target ->
                    dragging = true
                    dragPosition = target
                },
                onSliderFinished = {
                    dragging = false
                    markPendingSeek(dragPosition)
                    viewModel.seekTo(dragPosition)
                },
                onOpenSpeed = { showSpeed = true },
                onOpenTracks = {
                    viewModel.refreshTracks()
                    showAudio = true
                },
                onOpenSubtitles = {
                    viewModel.refreshTracks()
                    viewModel.loadSubtitles()
                    showSubtitles = true
                },
                onToggleLock = {
                    locked = true
                    controlsVisible = false
                },
                onRotate = { rotateScreen() },
                onPictureInPicture = { enterPipMode() },
                onShowLogs = {
                    logs = viewModel.debugLogs()
                    showLogs = true
                }
            )
        }

        if (locked && !inPip) {
            IconButton(
                onClick = {
                    locked = false
                    controlsVisible = true
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(24.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_unlock),
                    contentDescription = stringResource(R.string.player_unlock),
                    tint = Color.White
                )
            }
        }
    }

    if (showSpeed) {
        AlertDialog(
            onDismissRequest = { showSpeed = false },
            title = { Text(stringResource(R.string.player_speed)) },
            text = {
                Column {
                    val current = (state?.speed ?: 1.0).toFloat()
                    PlayerSpeedValues.forEach { value ->
                        val selected = abs(current - value) < 0.01f
                        TextButton(
                            onClick = {
                                viewModel.setSpeed(value)
                                showSpeed = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.player_speed_option, speedLabel(value)),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeed = false }) {
                    Text(stringResource(R.string.player_close))
                }
            }
        )
    }

    if (showAudio) {
        val audioTracks = tracks.filter { it.kind == "audio" }
        AlertDialog(
            onDismissRequest = { showAudio = false },
            title = { Text(stringResource(R.string.player_audio_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (audioTracks.isEmpty()) {
                        Text(stringResource(R.string.player_track_empty))
                    } else {
                        audioTracks.forEach { track ->
                            TextButton(
                                onClick = {
                                    viewModel.selectAudioTrack(track.id)
                                    showAudio = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = trackLabel(track),
                                    color = if (track.selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAudio = false }) {
                    Text(stringResource(R.string.player_close))
                }
            }
        )
    }

    if (showSubtitles) {
        val subtitleTracks = tracks.filter { it.kind == "sub" }
        AlertDialog(
            onDismissRequest = { showSubtitles = false },
            title = { Text(stringResource(R.string.player_subtitle_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    TextButton(
                        onClick = {
                            viewModel.selectSubtitleTrack(-1)
                            showSubtitles = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.player_subtitle_off),
                            color = if (subtitleTracks.none { it.selected }) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                    subtitleTracks.forEach { track ->
                        TextButton(
                            onClick = {
                                viewModel.selectSubtitleTrack(track.id)
                                showSubtitles = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = trackLabel(track),
                                color = if (track.selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                    subtitles.forEach { file ->
                        TextButton(
                            onClick = {
                                viewModel.addSubtitle(file.path)
                                showSubtitles = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.player_subtitle_external,
                                    if (file.lang.isBlank()) file.title else "${file.title} (${file.lang})"
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    if (subtitleTracks.isEmpty() && subtitles.isEmpty()) {
                        Text(stringResource(R.string.player_track_empty))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSubtitles = false }) {
                    Text(stringResource(R.string.player_close))
                }
            }
        )
    }

    if (showLogs) {
        AlertDialog(
            onDismissRequest = { showLogs = false },
            title = { Text(stringResource(R.string.player_log_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (logs.isEmpty()) {
                        Text(stringResource(R.string.player_log_empty))
                    } else {
                        logs.forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(logs.joinToString("\n")))
                    showLogs = false
                }) {
                    Text(stringResource(R.string.player_log_copy))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogs = false }) {
                    Text(stringResource(R.string.player_log_close))
                }
            }
        )
    }
}

private fun trackLabel(track: TrackInfo): String {
    val name = track.title.ifBlank { track.lang }
    return when {
        name.isBlank() -> "#${track.id}"
        track.lang.isNotBlank() && name != track.lang -> "$name (${track.lang})"
        else -> name
    }
}

private fun readVolume(audioManager: AudioManager?): Float {
    val manager = audioManager ?: return 0.5f
    return runCatching {
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (max <= 0) 0.5f else {
            manager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
        }
    }.getOrDefault(0.5f)
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
