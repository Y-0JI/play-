package io.github.y0ji.play.ui.library

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaSortTest {
    private data class FakeMedia(
        val id: String,
        val title: String,
        val addedAt: Long = 0L,
        val sizeBytes: Long = 0L,
        val durationMs: Long = 0L,
        val playedAt: Long = 0L,
        val statusRank: Int = 0,
        val width: Long = 0L,
        val height: Long = 0L,
        val frameRate: Double = 0.0,
        val mime: String = "",
        val path: String = ""
    )

    private val items = listOf(
        FakeMedia("b-title", "B", addedAt = 2, sizeBytes = 20, durationMs = 200),
        FakeMedia("a-title", "a", addedAt = 3, sizeBytes = 10, durationMs = 300),
        FakeMedia("c-title", "C", addedAt = 1, sizeBytes = 30, durationMs = 100)
    )

    private fun sortIds(
        source: List<FakeMedia>,
        mode: MediaSortMode,
        ascending: Boolean? = null
    ): List<String> = sortMediaItems(
        items = source,
        mode = mode,
        title = { it.title },
        addedAt = { it.addedAt },
        sizeBytes = { it.sizeBytes },
        durationMs = { it.durationMs },
        ascending = ascending,
        playedAt = { it.playedAt },
        statusRank = { it.statusRank },
        resolutionArea = {
            if (it.width > 0L && it.height > 0L) it.width * it.height else 0L
        },
        resolutionHeight = { it.height },
        resolutionWidth = { it.width },
        frameRate = { it.frameRate },
        mimeType = { it.mime },
        fileExtension = { it.path.substringAfterLast('.', "") },
        path = { it.path }
    ).map { it.id }

    private fun sort(mode: MediaSortMode): List<String> = sortIds(items, mode)

    @Test
    fun sortModesUseExpectedDescendingOrNameOrder() {
        assertEquals(
            listOf("b-title", "a-title", "c-title"),
            sort(MediaSortMode.DEFAULT)
        )
        assertEquals(
            listOf("a-title", "b-title", "c-title"),
            sort(MediaSortMode.NAME)
        )
        assertEquals(
            listOf("a-title", "b-title", "c-title"),
            sort(MediaSortMode.DATE_ADDED)
        )
        assertEquals(
            listOf("c-title", "b-title", "a-title"),
            sort(MediaSortMode.SIZE)
        )
        assertEquals(
            listOf("a-title", "b-title", "c-title"),
            sort(MediaSortMode.DURATION)
        )
    }

    @Test
    fun explicitDirectionReversesLegacySorts() {
        assertEquals(
            listOf("c-title", "b-title", "a-title"),
            sortIds(items, MediaSortMode.NAME, ascending = false)
        )
        assertEquals(
            listOf("c-title", "b-title", "a-title"),
            sortIds(items, MediaSortMode.DATE_ADDED, ascending = true)
        )
    }

    @Test
    fun playedTimeDefaultsToNewestFirstAndKeepsUnplayedLast() {
        val played = listOf(
            FakeMedia("never", "Never", playedAt = 0L),
            FakeMedia("old", "Old", playedAt = 100L),
            FakeMedia("new", "New", playedAt = 300L),
            FakeMedia("mid", "Mid", playedAt = 200L)
        )

        assertEquals(
            listOf("new", "mid", "old", "never"),
            sortIds(played, MediaSortMode.PLAYED_TIME)
        )
        assertEquals(
            listOf("old", "mid", "new", "never"),
            sortIds(played, MediaSortMode.PLAYED_TIME, ascending = true)
        )
    }

    @Test
    fun statusSortsByRankAndCanReverse() {
        val statuses = listOf(
            FakeMedia("done", "Done", statusRank = 2),
            FakeMedia("never", "Never", statusRank = 0),
            FakeMedia("watching", "Watching", statusRank = 1)
        )

        assertEquals(
            listOf("never", "watching", "done"),
            sortIds(statuses, MediaSortMode.STATUS)
        )
        assertEquals(
            listOf("done", "watching", "never"),
            sortIds(statuses, MediaSortMode.STATUS, ascending = false)
        )
    }

    @Test
    fun resolutionSortsByAreaAndKeepsUnknownLastInBothDirections() {
        val resolutions = listOf(
            FakeMedia("hd", "HD", width = 1280L, height = 720L),
            FakeMedia("unknown", "Unknown", width = 0L, height = 0L),
            FakeMedia("fhd", "FHD", width = 1920L, height = 1080L),
            FakeMedia("failed", "Failed", width = -1L, height = -1L)
        )

        assertEquals(
            listOf("fhd", "hd", "unknown", "failed"),
            sortIds(resolutions, MediaSortMode.RESOLUTION)
        )
        assertEquals(
            listOf("hd", "fhd", "unknown", "failed"),
            sortIds(resolutions, MediaSortMode.RESOLUTION, ascending = true)
        )
    }

    @Test
    fun resolutionEqualAreaUsesHeightThenWidth() {
        val resolutions = listOf(
            FakeMedia("landscape", "Landscape", width = 1920L, height = 1080L),
            FakeMedia("portrait", "Portrait", width = 1080L, height = 1920L)
        )

        assertEquals(
            listOf("portrait", "landscape"),
            sortIds(resolutions, MediaSortMode.RESOLUTION)
        )
        assertEquals(
            listOf("landscape", "portrait"),
            sortIds(resolutions, MediaSortMode.RESOLUTION, ascending = true)
        )
    }

    @Test
    fun frameRateSortsKnownValuesAndKeepsUnknownLast() {
        val frameRates = listOf(
            FakeMedia("30", "30", frameRate = 30.0),
            FakeMedia("unknown", "Unknown", frameRate = 0.0),
            FakeMedia("60", "60", frameRate = 60.0),
            FakeMedia("24", "24", frameRate = 24.0)
        )

        assertEquals(
            listOf("60", "30", "24", "unknown"),
            sortIds(frameRates, MediaSortMode.FRAME_RATE)
        )
        assertEquals(
            listOf("24", "30", "60", "unknown"),
            sortIds(frameRates, MediaSortMode.FRAME_RATE, ascending = true)
        )
    }

    @Test
    fun typeSortsByMimeThenExtensionAndKeepsEmptyLast() {
        val types = listOf(
            FakeMedia("mp4", "MP4", mime = "video/mp4", path = "a.mp4"),
            FakeMedia("mkv", "MKV", mime = "", path = "b.mkv"),
            FakeMedia("audio", "Audio", mime = "audio/mpeg", path = "c.mp3"),
            FakeMedia("unknown", "Unknown", mime = "", path = "")
        )

        assertEquals(
            listOf("audio", "mkv", "mp4", "unknown"),
            sortIds(types, MediaSortMode.TYPE)
        )
        assertEquals(
            listOf("mp4", "mkv", "audio", "unknown"),
            sortIds(types, MediaSortMode.TYPE, ascending = false)
        )
    }

    @Test
    fun pathSortsByFilePathAndCanReverse() {
        val paths = listOf(
            FakeMedia("c", "C", path = "/z/c.mp4"),
            FakeMedia("a", "A", path = "/a/a.mp4"),
            FakeMedia("b", "B", path = "/m/b.mp4")
        )

        assertEquals(
            listOf("a", "b", "c"),
            sortIds(paths, MediaSortMode.PATH)
        )
        assertEquals(
            listOf("c", "b", "a"),
            sortIds(paths, MediaSortMode.PATH, ascending = false)
        )
    }
}
