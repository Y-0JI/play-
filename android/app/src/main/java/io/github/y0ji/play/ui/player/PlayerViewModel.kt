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
import io.github.y0ji.play.playback.NativeSurfaceBridge
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PlayerViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {
    private val repository = (application as PlayApp).repository
    private val itemId: String = savedStateHandle.get<String>("itemId").orEmpty()

    private val _item = MutableStateFlow<MediaItem?>(null)
    val item: StateFlow<MediaItem?> = _item.asStateFlow()

    private val _state = MutableStateFlow<PlaybackState?>(null)
    val state: StateFlow<PlaybackState?> = _state.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val itemReady = CompletableDeferred<MediaItem?>()

    private var reportedLoaded = false
    private var reportedError: String? = null

    private val listener = object : PlayerListener {
        override fun onState(state: PlaybackState) {
            _state.value = state
            _error.value = state.error
            if (state.fileLoaded && !reportedLoaded) {
                reportedLoaded = true
                breadcrumb("file loaded, duration=${state.durationMs}")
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
    private var surfaceGeneration = 0
    private var attachedGeneration = -1

    init {
        viewModelScope.launch {
            val item = runCatching { repository.getItem(itemId) }.getOrNull()
            _item.value = item
            if (item == null) {
                _error.value = getApplication<Application>().getString(R.string.player_missing)
            }
            itemReady.complete(item)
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
            breadcrumb("surface attached")

            breadcrumb("loading ${item.path}")
            val resumeMs = _state.value?.positionMs ?: 0L
            withContext(Dispatchers.IO) {
                if (generation != surfaceGeneration) return@withContext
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
        if (attachedGeneration >= 0) {
            attachedGeneration = -1
            runCatching { NativeSurfaceBridge.detach() }
            player?.stop()
        }
    }

    fun onScreenDisposed() {
        onSurfaceDestroyed()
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
        surfaceGeneration++
        runCatching { NativeSurfaceBridge.detach() }
        player?.stop()
        player?.setListener(null)
        super.onCleared()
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
    }
}
