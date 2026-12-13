package io.github.y0ji.play.data

import android.content.Context
import android.os.Environment
import io.github.y0ji.play.core.MediaItem
import io.github.y0ji.play.core.PlayCore
import io.github.y0ji.play.core.ScanSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class CoreRepository(context: Context) {
    private val core = PlayCore(File(context.filesDir, "play.db").absolutePath)

    val storageRoots: List<String> = listOf(
        Environment.getExternalStorageDirectory().absolutePath
    )

    suspend fun scan(roots: List<String>): ScanSummary = withContext(Dispatchers.IO) {
        core.scanRoots(roots)
    }

    suspend fun listRecent(limit: Int): List<MediaItem> = withContext(Dispatchers.IO) {
        core.listRecent(limit.toUInt())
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
}
