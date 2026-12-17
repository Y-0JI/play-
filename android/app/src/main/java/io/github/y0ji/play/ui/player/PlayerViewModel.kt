package io.github.y0ji.play.ui.player

import android.app.Application
import android.view.Surface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import io.github.y0ji.play.PlayApp
import io.github.y0ji.play.R
import io.github.y0ji.play.core.MediaItem
import io.github.y0ji.play.core.PlaybackState
import io.github.y0ji.play.core.Player
import io.github.y0ji.play.core.PlayerListener
import io.github.y0ji.play.core.SubtitleFile
import io.github.y0ji.play.core.TrackInfo
import io.github.y0ji.play.playback.NativeSurfaceBridge
import io.github.y0ji.play.playback.PipState
import io.github.y0ji.play.playback.PlaybackSession
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlayerViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {
    private val repository = (application as PlayApp).repository
    private val settingsStore = (application as PlayApp).settingsStore
    private val itemId: String = savedStateHandle.get<String>("itemId").orEmpty()

    // Saves must survive `onCleared`, so they use their own short-lived scope.
    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _item = MutableStateFlow<MediaItem?>(null)
    val item: StateFlow<MediaItem?> = _item.asStateFlow()

    private val _state = MutableStateFlow<PlaybackState?>(null)
    val state: StateFlow<PlaybackState?> = _state.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _tracks = MutableStateFlow<List<TrackInfo>>(emptyList())
    val tracks: StateFlow<List<TrackInfo>> = _tracks.asStateFlow()

    private val _subtitles = MutableStateFlow<List<SubtitleFile>>(emptyList())
    val subtitles: StateFlow<List<SubtitleFile>> = _subtitles.asStateFlow()

    private val itemReady = CompletableDeferred<MediaItem?>()

    private var reportedLoaded = false
    private var reportedError: String? = null
    private var lastPaused = false
    private var audioOnly = false

    private val commands = object : PlaybackSession.Commands {
        override fun play() {
            if (_state.value?.paused == true) togglePlayPause()
        }

        override fun pause() {
            if (_state.value?.paused == false) togglePlayPause()
        }

        override fun seekTo(positionMs: Long) {
            this@PlayerViewModel.seekTo(positionMs)
        }

        override fun stop() {
            saveProgress()
            if (_state.value?.paused == false) togglePlayPause()
        }
    }

    private val listener = object : PlayerListener {
        override fun onState(state: PlaybackState) {
            _state.value = state
            _error.value = state.error
            if (state.paused && !lastPaused) saveProgress()
            lastPaused = state.paused
            publishNow()
            if (state.fileLoaded && !reportedLoaded) {
                reportedLoaded = true
                breadcrumb("file loaded, duration=${state.durationMs}")
                refreshTracks()
            }
            if (state.error != null && state.error != reportedError) {
                reportedError = state.error
                breadcrumb("player error: ${state.error}")
            }
        }
    }

    private var player: Player? = null
    private var speedBeforeBoost: Float? = null
    @Volatile
    private var zoomFactor = 1f
    private val zoomLock = Any()
    @Volatile
    private var surfaceGeneration = 0
    private var attachedGeneration = -1

    init {
        PlaybackSession.commands = commands
        viewModelScope.launch {
            val item = runCatching { repository.getItem(itemId) }.getOrNull()
            _item.value = item
            if (item == null) {
                _error.value = getApplication<Application>().getString(R.string.player_missing)
            }
            itemReady.complete(item)
            publishNow()
        }
        viewModelScope.launch {
            while (isActive) {
                delay(SAVE_INTERVAL_MS)
                saveProgress()
            }
        }
    }

    fun onSurfaceAvailable(surface: Surface, width: Int, height: Int) {
        val generation = ++surfaceGeneration
        breadcrumb("surface available ${width}x$height")
        viewModelScope.launch {
            val item = itemReady.await() ?: return@launch
            if (generation != surfaceGeneration) return@launch

            val activePlayer = player ?: repository.player(item.id).also {
                player = it
                it.setListener(listener)
            }
            if (generation != surfaceGeneration) return@launch

            runCatching { NativeSurfaceBridge.attach(surface, width, height) }
                .onFailure {
                    breadcrumb("attach failed: ${it.message}")
                    report(it)
                    return@launch
                }
            attachedGeneration = generation
            audioOnly = false
            breadcrumb("surface attached")

            breadcrumb("loading ${item.path}")
            withContext(Dispatchers.IO) {
                if (generation != surfaceGeneration) return@withContext
                synchronized(zoomLock) {
                    val zoom = zoomFactor
                    if (zoom != 1f) {
                        runCatching { activePlayer.setZoom(zoom.toDouble()) }
                            .onFailure { report(it) }
                    }
                }
                val resumeMs = startPosition(item)
                reportedLoaded = false
                breadcrumb("start position $resumeMs")
                runCatching { activePlayer.load(item.path, resumeMs) }
                    .onFailure { report(it) }
            }
        }
    }

    fun onSurfaceChanged(width: Int, height: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                player?.setSurfaceSize(width.toLong(), height.toLong())
            }.onFailure { report(it) }
        }
    }

    fun onSurfaceDestroyed() {
        surfaceGeneration++
        if (attachedGeneration < 0) return
        attachedGeneration = -1
        // Audio-only keeps playing until a new surface arrives (screen off,
        // app in background); otherwise the player is torn down.
        if (audioOnly) return
        runCatching { NativeSurfaceBridge.detach() }
        player?.stop()
    }

    /** Screen off or app in background: keep audio, drop the video output. */
    fun onActivityPaused() {
        if (PipState.inPictureInPicture) return
        val snapshot = _state.value ?: return
        if (!snapshot.fileLoaded || snapshot.paused) return
        if (player == null || audioOnly) return
        audioOnly = true
        breadcrumb("audio only: ya")
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { player?.setAudioOnly(true) }
                .onFailure {
                    audioOnly = false
                    breadcrumb("audio only gagal: ${it.message}")
                }
        }
    }

    fun onActivityResumed() {
        if (!audioOnly) return
        restoreVideo()
    }

    /** Picture-in-picture is visible, so the video output must stay on. */
    fun onPipChanged(inPip: Boolean) {
        if (inPip && audioOnly) restoreVideo()
    }

    private fun restoreVideo() {
        audioOnly = false
        if (attachedGeneration < 0) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { player?.setAudioOnly(false) }
                .onFailure { breadcrumb("video kembali gagal: ${it.message}") }
        }
    }

    fun onScreenDisposed() {
        saveProgress()
        onSurfaceDestroyed()
    }

    fun refreshTracks() {
        viewModelScope.launch(Dispatchers.IO) {
            val active = player ?: return@launch
            runCatching { active.refreshTracks() }.onSuccess { _tracks.value = it }
        }
    }

    fun loadSubtitles() {
        val item = _item.value ?: return
        viewModelScope.launch {
            _subtitles.value = runCatching { repository.externalSubtitles(item.path) }
                .getOrDefault(emptyList())
        }
    }

    fun selectAudioTrack(trackId: Long) {
        changeTrack { it.setAudioTrack(trackId) }
    }

    /// A negative id turns subtitles off.
    fun selectSubtitleTrack(trackId: Long) {
        changeTrack { it.setSubtitleTrack(trackId) }
    }

    fun addSubtitle(path: String) {
        changeTrack { it.addSubtitle(path) }
    }

    fun togglePlayPause() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { player?.playPause() }.onFailure { report(it) }
        }
    }

    fun seekTo(positionMs: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { player?.seek(positionMs) }.onFailure { report(it) }
        }
    }

    fun setSpeed(speed: Float) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { player?.setSpeed(speed.toDouble()) }.onFailure { report(it) }
        }
    }

    fun setZoom(zoom: Float) {
        zoomFactor = zoom
        viewModelScope.launch(Dispatchers.IO) {
            synchronized(zoomLock) {
                val target = zoomFactor
                runCatching { player?.setZoom(target.toDouble()) }.onFailure { report(it) }
            }
        }
    }

    fun beginSpeedBoost() {
        if (speedBeforeBoost != null) return
        speedBeforeBoost = (_state.value?.speed ?: 1.0).toFloat()
        setSpeed(BOOST_SPEED)
    }

    fun endSpeedBoost() {
        val restore = speedBeforeBoost ?: return
        speedBeforeBoost = null
        setSpeed(restore)
    }

    fun debugLogs(): List<String> =
        runCatching { player?.debugLogs() }.getOrNull() ?: emptyList()

    override fun onCleared() {
        speedBeforeBoost = null
        PlaybackSession.release(commands)
        saveProgress()
        surfaceGeneration++
        runCatching { NativeSurfaceBridge.detach() }
        player?.stop()
        player?.setListener(null)
        super.onCleared()
    }

    private suspend fun startPosition(item: MediaItem): Long {
        val live = _state.value?.positionMs ?: 0L
        if (live > 0) return live
        if (!settingsStore.settings.value.resumeEnabled) return 0L
        return runCatching { repository.resumePosition(item.id) }.getOrDefault(0L)
    }

    private fun saveProgress() {
        val item = _item.value ?: return
        val snapshot = _state.value ?: return
        if (!snapshot.fileLoaded || snapshot.positionMs <= 0) return
        val position = snapshot.positionMs
        val duration = snapshot.durationMs
        saveScope.launch {
            runCatching { repository.savePosition(item.id, position, duration) }
        }
    }

    private fun publishNow() {
        val snapshot = _state.value ?: return
        PlaybackSession.publish(
            PlaybackSession.Now(
                title = _item.value?.title.orEmpty(),
                positionMs = snapshot.positionMs,
                durationMs = snapshot.durationMs,
                paused = snapshot.paused,
                loaded = snapshot.fileLoaded
            )
        )
    }

    private fun changeTrack(action: (Player) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val active = player ?: return@launch
            runCatching { action(active) }.onFailure { report(it) }
            delay(TRACK_REFRESH_DELAY_MS)
            runCatching { active.refreshTracks() }.onSuccess { _tracks.value = it }
        }
    }

    private fun report(error: Throwable) {
        breadcrumb("report: ${error.javaClass.simpleName}: ${error.message}")
        _error.value = error.message ?: error.javaClass.simpleName
    }

    private fun breadcrumb(message: String) {
        (getApplication<Application>() as? PlayApp)?.breadcrumb(message)
    }

    private companion object {
        const val BOOST_SPEED = 2f
        const val SAVE_INTERVAL_MS = 5_000L
        const val TRACK_REFRESH_DELAY_MS = 300L
    }
}
