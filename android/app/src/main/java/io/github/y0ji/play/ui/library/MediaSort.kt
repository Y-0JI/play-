package io.github.y0ji.play.ui.library

import java.util.Locale

enum class MediaSortMode {
    DEFAULT,
    NAME,
    DATE_ADDED,
    SIZE,
    DURATION
}

fun <T> sortMediaItems(
    items: List<T>,
    mode: MediaSortMode,
    title: (T) -> String,
    addedAt: (T) -> Long,
    sizeBytes: (T) -> Long,
    durationMs: (T) -> Long
): List<T> = when (mode) {
    MediaSortMode.DEFAULT -> items
    MediaSortMode.NAME -> items.sortedBy { title(it).lowercase(Locale.ROOT) }
    MediaSortMode.DATE_ADDED -> items.sortedByDescending { addedAt(it) }
    MediaSortMode.SIZE -> items.sortedByDescending { sizeBytes(it) }
    MediaSortMode.DURATION -> items.sortedByDescending { durationMs(it) }
}
