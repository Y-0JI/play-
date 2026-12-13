package io.github.y0ji.play.playback

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * Keeps playback alive in the background: foreground notification, media
 * session, audio focus and a wake lock. All playback commands are forwarded to
 * the active player screen through [PlaybackSession].
 */
class PlaybackService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var session: MediaSessionCompat
    private lateinit var notifications: NotificationManagerCompat
    private var wakeLock: PowerManager.WakeLock? = null
    private var focusRequest: AudioFocusRequest? = null
    private var focusGranted = false
    private var lastKey: String? = null
    private var lastState: PlaybackSession.Now? = null

    override fun onCreate() {
        super.onCreate()
        notifications = NotificationManagerCompat.from(this)
        PlaybackNotification.createChannel(this)
        session = MediaSessionCompat(this, "Play").apply {
            setFlags(
                MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS
            )
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    PlaybackSession.commands?.play()
                }

                override fun onPause() {
                    PlaybackSession.commands?.pause()
                }

                override fun onStop() {
                    PlaybackSession.commands?.stop()
                    stopSelf()
                }

                override fun onSeekTo(pos: Long) {
                    PlaybackSession.commands?.seekTo(pos)
                }

                override fun onRewind() {
                    seekBy(-SEEK_STEP_MS)
                }

                override fun onFastForward() {
                    seekBy(SEEK_STEP_MS)
                }
            })
            isActive = true
        }
        scope.launch {
            PlaybackSession.now.collect { now ->
                if (now == null) {
                    stopSelf()
                } else {
                    publish(now)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            PlaybackNotification.ACTION_REWIND -> seekBy(-SEEK_STEP_MS)
            PlaybackNotification.ACTION_FORWARD -> seekBy(SEEK_STEP_MS)
            PlaybackNotification.ACTION_TOGGLE -> togglePlayback()
            PlaybackNotification.ACTION_STOP -> {
                PlaybackSession.commands?.stop()
                stopSelf()
            }
        }
        val now = PlaybackSession.now.value
            ?: PlaybackSession.Now("", 0, 0, true, false)
        ServiceCompat.startForeground(
            this,
            PlaybackNotification.NOTIFICATION_ID,
            PlaybackNotification.build(this, session, now),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
        )
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        updateWakeLock(false)
        updateFocus(false)
        if (this::session.isInitialized) {
            session.isActive = false
            session.release()
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun publish(now: PlaybackSession.Now) {
        val key = "${now.title}|${now.paused}|${now.loaded}|${now.positionMs / 1_000}"
        lastState = now
        if (key == lastKey) return
        lastKey = key

        session.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, now.title)
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, now.durationMs)
                .build()
        )
        session.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(ACTIONS)
                .setState(
                    if (now.paused) PlaybackStateCompat.STATE_PAUSED
                    else PlaybackStateCompat.STATE_PLAYING,
                    now.positionMs,
                    1f
                )
                .build()
        )
        updateWakeLock(!now.paused)
        updateFocus(!now.paused)
        runCatching {
            notifications.notify(
                PlaybackNotification.NOTIFICATION_ID,
                PlaybackNotification.build(this, session, now)
            )
        }
    }

    private fun togglePlayback() {
        if (lastState?.paused == true) {
            PlaybackSession.commands?.play()
        } else {
            PlaybackSession.commands?.pause()
        }
    }

    private fun seekBy(deltaMs: Long) {
        val now = lastState ?: return
        val target = (now.positionMs + deltaMs).coerceIn(0L, now.durationMs.coerceAtLeast(0L))
        PlaybackSession.commands?.seekTo(target)
    }

    private fun updateFocus(playing: Boolean) {
        val manager = getSystemService(AudioManager::class.java) ?: return
        if (playing && !focusGranted) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                        .build()
                )
                .setOnAudioFocusChangeListener { change ->
                    if (change == AudioManager.AUDIOFOCUS_LOSS) {
                        PlaybackSession.commands?.pause()
                    }
                }
                .build()
            focusRequest = request
            focusGranted =
                manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else if (!playing && focusGranted) {
            focusRequest?.let { manager.abandonAudioFocusRequest(it) }
            focusGranted = false
            focusRequest = null
        }
    }

    private fun updateWakeLock(playing: Boolean) {
        if (playing) {
            if (wakeLock == null) {
                val manager = getSystemService(PowerManager::class.java) ?: return
                wakeLock = manager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Play:playback")
                    .apply {
                        setReferenceCounted(false)
                        acquire()
                    }
            }
        } else {
            wakeLock?.let { if (it.isHeld) it.release() }
            wakeLock = null
        }
    }

    private companion object {
        const val SEEK_STEP_MS = 10_000L
        val ACTIONS = PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_SEEK_TO or
            PlaybackStateCompat.ACTION_STOP or
            PlaybackStateCompat.ACTION_REWIND or
            PlaybackStateCompat.ACTION_FAST_FORWARD
    }
}
