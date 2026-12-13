package io.github.y0ji.play.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FolderSearchTest {
    private val folders = listOf(
        "/storage/emulated/0/Movies/Film",
        "/storage/emulated/0/Movies/Serial",
        "/storage/emulated/0/Download"
    )

    @Test
    fun filtersFoldersByNameIgnoringCase() {
        assertEquals(
            listOf("/storage/emulated/0/Movies/Film"),
            folderSearchResults(folders, "film")
        )
    }

    @Test
    fun filtersFoldersByParentPath() {
        assertEquals(
            listOf(
                "/storage/emulated/0/Movies/Film",
                "/storage/emulated/0/Movies/Serial"
            ),
            folderSearchResults(folders, "movies")
        )
    }

    @Test
    fun blankQueryReturnsAllFolders() {
        assertEquals(folders, folderSearchResults(folders, "  "))
    }

    @Test
    fun noMatchReturnsEmptyList() {
        assertEquals(emptyList<String>(), folderSearchResults(folders, "musik"))
    }
}
