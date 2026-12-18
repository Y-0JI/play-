package io.github.y0ji.play.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.video.preferVideoFrameEmbeddedThumbnailKey
import coil3.video.videoFramePercent
import io.github.y0ji.play.PlayApp
import io.github.y0ji.play.R
import io.github.y0ji.play.core.MediaItem
import io.github.y0ji.play.core.PlaybackSnapshot
import io.github.y0ji.play.util.formatDuration
import io.github.y0ji.play.util.formatSize
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

enum class MediaLayout { GRID, LIST }

data class MediaFieldConfig(
    val thumbnail: Boolean = true,
    val length: Boolean = true,
    val fileExtension: Boolean = false,
    val playedTime: Boolean = false,
    val resolution: Boolean = false,
    val frameRate: Boolean = false,
    val path: Boolean = false,
    val size: Boolean = true,
    val date: Boolean = false,
    val lengthOverThumbnail: Boolean = true
)

@Composable
fun MediaCollection(
    items: List<MediaItem>,
    layout: MediaLayout,
    modifier: Modifier = Modifier,
    fields: MediaFieldConfig = MediaFieldConfig(),
    playback: Map<String, PlaybackSnapshot> = emptyMap(),
    onClick: (MediaItem) -> Unit
) {
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    when (layout) {
        MediaLayout.GRID -> MediaGrid(items, modifier, gridState, fields, playback, onClick)
        MediaLayout.LIST -> MediaList(items, modifier, listState, fields, playback, onClick)
    }
}

@Composable
fun MediaList(
    items: List<MediaItem>,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    fields: MediaFieldConfig = MediaFieldConfig(),
    playback: Map<String, PlaybackSnapshot> = emptyMap(),
    onClick: (MediaItem) -> Unit
) {
    LazyColumn(
        state = state,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items, key = { it.id }) { item ->
            MediaListItem(
                item = item,
                fields = fields,
                playback = playback[item.id],
                onClick = { onClick(item) }
            )
        }
    }
}

@Composable
fun MediaListItem(
    item: MediaItem,
    fields: MediaFieldConfig = MediaFieldConfig(),
    playback: PlaybackSnapshot? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (fields.thumbnail) {
            MediaThumbnail(
                item = item,
                modifier = Modifier
                    .width(112.dp)
                    .height(63.dp),
                fields = fields
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val segments = mediaMetadataSegments(item, fields, playback)
            if (segments.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = segments.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun MediaGrid(
    items: List<MediaItem>,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    fields: MediaFieldConfig = MediaFieldConfig(),
    playback: Map<String, PlaybackSnapshot> = emptyMap(),
    onClick: (MediaItem) -> Unit
) {
    LazyVerticalGrid(
        state = state,
        columns = GridCells.Adaptive(minSize = 160.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        gridItems(items, key = { it.id }) { item ->
            MediaCard(
                item = item,
                fields = fields,
                playback = playback
            ) {
                onClick(item)
            }
        }
    }
}

@Composable
fun MediaCard(
    item: MediaItem,
    fields: MediaFieldConfig = MediaFieldConfig(),
    playback: Map<String, PlaybackSnapshot> = emptyMap(),
    onClick: () -> Unit
) {
    Column(modifier = Modifier.clickable(onClick = onClick)) {
        if (fields.thumbnail) {
            MediaThumbnail(
                item = item,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
                fields = fields
            )
            Spacer(Modifier.height(6.dp))
        }
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val segments = mediaMetadataSegments(item, fields, playback[item.id])
        if (segments.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = segments.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun mediaMetadataSegments(
    item: MediaItem,
    fields: MediaFieldConfig,
    playback: PlaybackSnapshot?
): List<String> = buildList {
    val durationOnThumbnail = fields.thumbnail && fields.length && fields.lengthOverThumbnail
    if (fields.length && !durationOnThumbnail && item.durationMs > 0L) {
        add(formatDuration(item.durationMs))
    }

    if (fields.fileExtension) {
        val extension = item.path
            .substringAfterLast('.', "")
            .uppercase(Locale.ROOT)
        if (extension.isNotBlank()) {
            add(extension)
        }
    }

    if (fields.playedTime) {
        val playedAt = playback?.lastPlayedAt ?: 0L
        if (playedAt > 0L) {
            add(formatEpochSeconds(playedAt))
        }
    }

    if (fields.resolution && item.width > 0L && item.height > 0L) {
        add("${item.width}×${item.height}")
    }

    if (fields.frameRate && item.frameRate > 0.0) {
        add("${formatFrameRate(item.frameRate)} fps")
    }

    if (fields.path && item.path.isNotBlank()) {
        add(item.path)
    }

    if (fields.size) {
        add(formatSize(item.sizeBytes))
    }

    if (fields.date && item.addedAt > 0L) {
        add(formatEpochSeconds(item.addedAt))
    }
}

private fun formatEpochSeconds(seconds: Long): String =
    DateFormat.getDateTimeInstance().format(Date(seconds * 1000L))

private fun formatFrameRate(frameRate: Double): String {
    val rounded = Math.round(frameRate * 100.0) / 100.0
    return if (rounded % 1.0 == 0.0) {
        rounded.toInt().toString()
    } else {
        rounded.toString()
    }
}

@Composable
private fun MediaThumbnail(
    item: MediaItem,
    modifier: Modifier = Modifier,
    fields: MediaFieldConfig = MediaFieldConfig()
) {
    val context = LocalContext.current
    val isAudio = item.mime.startsWith("audio/")
    val repository = remember(context) { (context.applicationContext as PlayApp).repository }
    // Audio keeps its artwork as an embedded picture, not as a video
    // frame, so decode a frame only for video items.
    val coverArt by produceState<String?>(null, item.path, isAudio) {
        value = if (isAudio) {
            runCatching { repository.coverArt(item.path) }.getOrNull()
        } else {
            null
        }
    }
    val request = remember(item.path, item.mime, coverArt) {
        when {
            isAudio && coverArt == null -> null
            isAudio -> ImageRequest.Builder(context)
                .data(File(coverArt.orEmpty()))
                .crossfade(true)
                .build()

            else -> ImageRequest.Builder(context)
                .data(File(item.path))
                // Frame 0 is often a black intro; 10% gives a representative
                // thumbnail. Embedded thumbnails are used when available.
                .videoFramePercent(0.1)
                .preferVideoFrameEmbeddedThumbnailKey(true)
                .crossfade(true)
                .build()
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(
                if (isAudio) R.drawable.ic_audio else R.drawable.ic_play
            ),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        AsyncImage(
            model = request,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        if (fields.thumbnail && fields.length && fields.lengthOverThumbnail && item.durationMs > 0L) {
            Text(
                text = formatDuration(item.durationMs),
                color = Color.White,
                fontSize = 10.sp,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .background(Color(0x99000000), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}
