package io.github.y0ji.play.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.support.v4.media.app.NotificationCompat.MediaStyle
import android.support.v4.media.session.MediaSessionCompat
import androidx.core.app.NotificationCompat
import io.github.y0ji.play.MainActivity
import io.github.y0ji.play.R

object PlaybackNotification {
    const val CHANNEL_ID = "playback"
    const val NOTIFICATION_ID = 1

    const val ACTION_REWIND = "io.github.y0ji.play.action.REWIND"
    const val ACTION_TOGGLE = "io.github.y0ji.play.action.TOGGLE"
    const val ACTION_FORWARD = "io.github.y0ji.play.action.FORWARD"
    const val ACTION_STOP = "io.github.y0ji.play.action.STOP"

    fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_playback),
            NotificationManager.IMPORTANCE_LOW
        )
        channel.setShowBadge(false)
        manager.createNotificationChannel(channel)
    }

    fun build(
        context: Context,
        session: MediaSessionCompat,
        now: PlaybackSession.Now
    ): Notification {
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val title = now.title.ifBlank { context.getString(R.string.notification_recent) }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_play)
            .setContentTitle(title)
            .setContentText(context.getString(R.string.notification_recent))
            .setContentIntent(open)
            .setDeleteIntent(action(context, ACTION_STOP))
            .setOnlyAlertOnce(true)
            .setOngoing(!now.paused)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                R.drawable.ic_rewind,
                context.getString(R.string.notification_rewind),
                action(context, ACTION_REWIND)
            )
            .addAction(
                if (now.paused) R.drawable.ic_play else R.drawable.ic_pause,
                context.getString(if (now.paused) R.string.player_play else R.string.player_pause),
                action(context, ACTION_TOGGLE)
            )
            .addAction(
                R.drawable.ic_forward,
                context.getString(R.string.notification_forward),
                action(context, ACTION_FORWARD)
            )
            .setStyle(
                MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .build()
    }

    private fun action(context: Context, action: String): PendingIntent =
        PendingIntent.getService(
            context,
            action.hashCode(),
            Intent(context, PlaybackService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
}
