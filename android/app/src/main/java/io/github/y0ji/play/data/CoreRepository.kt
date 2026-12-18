package io.github.y0ji.play.data

import android.content.Context
import io.github.y0ji.play.core.MediaItem
import io.github.y0ji.play.core.MediaMetadataUpdate
import io.github.y0ji.play.core.PlayCore
import io.github.y0ji.play.core.PlaybackSnapshot
import io.github.y0ji.play.core.Player
import io.github.y0ji.play.core.ScanSummary
import io.github.y0ji.play.core.Settings
import io.github.y0ji.play.core.SubtitleFile
import io.github.y0ji.play.core.findSubtitles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class CoreRepository(context: Context) {
    private val core = PlayCore(File(context.filesDir, "play.db").absolutePath)
    private val artworkDir = File(context.cacheDir, "artwork").absolutePath

    suspend fun scan(roots: List<String>): ScanSummary = withContext(Dispatchers.IO) {
        core.scanRoots(roots)
    }

    suspend fun listRecent(limit: Int): List<MediaItem> = withContext(Dispatchers.IO) {
        core.listRecent(limit.toUInt())
    }

    suspend fun listHistory(limit: Int): List<PlaybackSnapshot> = withContext(Dispatchers.IO) {
        core.listHistory(limit.toUInt())
    }

    suspend fun updateMediaMetadata(updates: List<MediaMetadataUpdate>) =
        withContext(Dispatchers.IO) {
            core.updateMediaMetadata(updates)
        }

    suspend fun listFolder(folder: String): List<MediaItem> = withContext(Dispatchers.IO) {
        core.listFolder(folder)
    }

    suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        core.search(query)
    }

    suspend fun getItem(id: String): MediaItem? = withContext(Dispatchers.IO) {
        core.getItem(id)
    }

    suspend fun coverArt(path: String): String? = withContext(Dispatchers.IO) {
        core.coverArt(path, artworkDir)
    }

    suspend fun externalSubtitles(videoPath: String): List<SubtitleFile> =
        withContext(Dispatchers.IO) {
            findSubtitles(videoPath)
        }

    suspend fun savePosition(itemId: String, positionMs: Long, durationMs: Long) =
        withContext(Dispatchers.IO) {
            core.savePosition(itemId, positionMs, durationMs)
        }

    suspend fun resumePosition(itemId: String): Long = withContext(Dispatchers.IO) {
        core.resumePosition(itemId)
    }

    fun player(itemId: String): Player = core.player(itemId)

    suspend fun settings(): Settings = withContext(Dispatchers.IO) {
        core.settings()
    }

    suspend fun saveSettings(settings: Settings) = withContext(Dispatchers.IO) {
        core.saveSettings(settings)
    }
}
