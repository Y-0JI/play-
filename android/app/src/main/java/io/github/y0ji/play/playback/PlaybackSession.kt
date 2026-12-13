package io.github.y0ji.play.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Bridge between the player screen and [PlaybackService].
 *
 * The Rust player lives in [io.github.y0ji.play.ui.player.PlayerViewModel].
 * The service only sends commands through [commands] and shows the state the
 * player publishes here, so no playback logic moves to the service.
 */
object PlaybackSession {
    enum class Command { PLAY, PAUSE, SEEK, STOP }

    interface Commands {
        fun play()
        fun pause()
        fun seekTo(positionMs: Long)
        fun stop()
    }

    data class Now(
        val title: String,
        val positionMs: Long,
        val durationMs: Long,
        val paused: Boolean,
        val loaded: Boolean
    )

    @Volatile
    var commands: Commands? = null

    private val _now = MutableStateFlow<Now?>(null)
    val now: StateFlow<Now?> = _now.asStateFlow()

    fun publish(state: Now?) {
        _now.value = state
    }

    /** Clears the state only when [owner] is still the active command target. */
    fun release(owner: Commands) {
        if (commands === owner) {
            commands = null
            _now.value = null
        }
    }
}
