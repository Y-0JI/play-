package io.github.y0ji.play.ui.library

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaSortTest {
    private data class FakeMedia(
        val id: String,
        val title: String,
        val addedAt: Long,
        val sizeBytes: Long,
        val durationMs: Long
    )

    private val items = listOf(
        FakeMedia("b-title", "B", addedAt = 2, sizeBytes = 20, durationMs = 200),
        FakeMedia("a-title", "a", addedAt = 3, sizeBytes = 10, durationMs = 300),
        FakeMedia("c-title", "C", addedAt = 1, sizeBytes = 30, durationMs = 100)
    )

    private fun sort(mode: MediaSortMode): List<String> =
        sortMediaItems(
            items = items,
            mode = mode,
            title = { it.title },
            addedAt = { it.addedAt },
            sizeBytes = { it.sizeBytes },
            durationMs = { it.durationMs }
        ).map { it.id }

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
}
