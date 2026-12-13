package io.github.y0ji.play.permissions

import org.junit.Assert.assertEquals
import org.junit.Test

class RootsTest {
    @Test
    fun dedupesAndNormalizes() {
        assertEquals(
            listOf("/storage/emulated/0", "/storage/1234-ABCD"),
            Roots.dedupe(
                listOf(
                    "/storage/emulated/0/",
                    "/storage/emulated/0",
                    "/storage/1234-ABCD"
                )
            )
        )
    }
}
