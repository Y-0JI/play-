package io.github.y0ji.play.ui.library

import java.util.Locale

enum class MediaSortMode {
    DEFAULT,
    NAME,
    DATE_ADDED,
    SIZE,
    DURATION,
    PLAYED_TIME,
    STATUS,
    RESOLUTION,
    PATH,
    FRAME_RATE,
    TYPE
}

fun <T> sortMediaItems(
    items: List<T>,
    mode: MediaSortMode,
    title: (T) -> String,
    addedAt: (T) -> Long,
    sizeBytes: (T) -> Long,
    durationMs: (T) -> Long,
    ascending: Boolean? = null,
    playedAt: (T) -> Long = { 0L },
    statusRank: (T) -> Int = { 0 },
    resolutionArea: (T) -> Long = { 0L },
    resolutionHeight: (T) -> Long = { 0L },
    resolutionWidth: (T) -> Long = { 0L },
    frameRate: (T) -> Double = { 0.0 },
    mimeType: (T) -> String = { "" },
    fileExtension: (T) -> String = { "" },
    path: (T) -> String = { "" }
): List<T> {
    val isAscending = ascending ?: when (mode) {
        MediaSortMode.NAME,
        MediaSortMode.PATH,
        MediaSortMode.TYPE,
        MediaSortMode.STATUS -> true

        MediaSortMode.DEFAULT,
        MediaSortMode.DATE_ADDED,
        MediaSortMode.SIZE,
        MediaSortMode.DURATION,
        MediaSortMode.PLAYED_TIME,
        MediaSortMode.RESOLUTION,
        MediaSortMode.FRAME_RATE -> false
    }

    return when (mode) {
        MediaSortMode.DEFAULT -> items

        MediaSortMode.NAME -> sortComparable(
            items = items,
            ascending = isAscending,
            missingLast = false,
            isMissing = { false },
            selector = { title(it).lowercase(Locale.ROOT) }
        )

        MediaSortMode.PATH -> sortComparable(
            items = items,
            ascending = isAscending,
            missingLast = true,
            isMissing = { path(it).isBlank() },
            selector = { path(it).lowercase(Locale.ROOT) }
        )

        MediaSortMode.TYPE -> {
            val typeKey: (T) -> String = { item ->
                val mime = mimeType(item).lowercase(Locale.ROOT)
                if (mime.isNotBlank()) {
                    mime
                } else {
                    fileExtension(item).lowercase(Locale.ROOT)
                }
            }
            sortComparable(
                items = items,
                ascending = isAscending,
                missingLast = true,
                isMissing = { typeKey(it).isBlank() },
                selector = typeKey
            )
        }

        MediaSortMode.DATE_ADDED -> sortComparable(
            items = items,
            ascending = isAscending,
            missingLast = false,
            isMissing = { false },
            selector = addedAt
        )

        MediaSortMode.SIZE -> sortComparable(
            items = items,
            ascending = isAscending,
            missingLast = false,
            isMissing = { false },
            selector = sizeBytes
        )

        MediaSortMode.DURATION -> sortComparable(
            items = items,
            ascending = isAscending,
            missingLast = false,
            isMissing = { false },
            selector = durationMs
        )

        MediaSortMode.PLAYED_TIME -> sortComparable(
            items = items,
            ascending = isAscending,
            missingLast = true,
            isMissing = { playedAt(it) <= 0L },
            selector = playedAt
        )

        MediaSortMode.STATUS -> sortComparable(
            items = items,
            ascending = isAscending,
            missingLast = false,
            isMissing = { false },
            selector = statusRank
        )

        MediaSortMode.RESOLUTION -> sortComparable(
            items = items,
            ascending = isAscending,
            missingLast = true,
            isMissing = { resolutionArea(it) <= 0L },
            selector = { item ->
                val area = resolutionArea(item)
                if (area <= 0L) {
                    ResolutionSortKey(area = 0L, height = 0L, width = 0L)
                } else {
                    ResolutionSortKey(
                        area = area,
                        height = resolutionHeight(item),
                        width = resolutionWidth(item)
                    )
                }
            }
        )

        MediaSortMode.FRAME_RATE -> sortComparable(
            items = items,
            ascending = isAscending,
            missingLast = true,
            isMissing = { frameRate(it) <= 0.0 },
            selector = frameRate
        )
    }
}

private fun <T, R : Comparable<R>> sortComparable(
    items: List<T>,
    ascending: Boolean,
    missingLast: Boolean,
    isMissing: (T) -> Boolean,
    selector: (T) -> R
): List<T> {
    val comparator: Comparator<T> = if (missingLast) {
        val knownFirst = compareBy<T> { if (isMissing(it)) 1 else 0 }
        if (ascending) {
            knownFirst.thenBy { selector(it) }
        } else {
            knownFirst.thenByDescending { selector(it) }
        }
    } else {
        if (ascending) {
            compareBy { selector(it) }
        } else {
            compareByDescending { selector(it) }
        }
    }
    return items.sortedWith(comparator)
}

private data class ResolutionSortKey(
    val area: Long,
    val height: Long,
    val width: Long
) : Comparable<ResolutionSortKey> {
    override fun compareTo(other: ResolutionSortKey): Int {
        var comparison = area.compareTo(other.area)
        if (comparison == 0) {
            comparison = height.compareTo(other.height)
        }
        if (comparison == 0) {
            comparison = width.compareTo(other.width)
        }
        return comparison
    }
}
