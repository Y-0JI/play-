package io.github.y0ji.play.data

import android.media.MediaMetadataRetriever
import android.os.Build
import io.github.y0ji.play.core.MediaItem
import io.github.y0ji.play.core.MediaMetadataUpdate

object VideoMetadataProbe {
    private const val KEY_VIDEO_WIDTH = 18
    private const val KEY_VIDEO_HEIGHT = 19
    private const val KEY_CAPTURE_FRAMERATE = 25
    private const val KEY_VIDEO_FRAME_COUNT = 32
    private const val KEY_DURATION_MS = 9
    private const val FAILED_DIMENSION = -1L

    fun probe(item: MediaItem): MediaMetadataUpdate? {
        if (!item.mime.startsWith("video/", ignoreCase = true)) {
            return null
        }

        return try {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(item.path)
                val width = retriever.extractMetadata(KEY_VIDEO_WIDTH)?.toLongOrNull() ?: 0L
                val height = retriever.extractMetadata(KEY_VIDEO_HEIGHT)?.toLongOrNull() ?: 0L

                if (width <= 0L || height <= 0L) {
                    MediaMetadataUpdate(item.id, FAILED_DIMENSION, FAILED_DIMENSION, 0.0)
                } else {
                    MediaMetadataUpdate(item.id, width, height, readFrameRate(retriever))
                }
            } finally {
                runCatching { retriever.release() }
            }
        } catch (_: Exception) {
            MediaMetadataUpdate(item.id, FAILED_DIMENSION, FAILED_DIMENSION, 0.0)
        }
    }

    private fun readFrameRate(retriever: MediaMetadataRetriever): Double {
        val captureFrameRate = retriever
            .extractMetadata(KEY_CAPTURE_FRAMERATE)
            ?.toDoubleOrNull()
            ?.takeIf { it > 0.0 && it.isFinite() }
        if (captureFrameRate != null) {
            return captureFrameRate
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val frameCount = retriever.extractMetadata(KEY_VIDEO_FRAME_COUNT)?.toLongOrNull()
            val durationMs = retriever.extractMetadata(KEY_DURATION_MS)?.toLongOrNull() ?: 0L
            if (frameCount != null && frameCount > 0L && durationMs > 0L) {
                val durationSeconds = durationMs / 1000.0
                val estimatedFps = frameCount / durationSeconds
                if (estimatedFps.isFinite() && estimatedFps > 0.0) {
                    return estimatedFps
                }
            }
        }

        return 0.0
    }
}
