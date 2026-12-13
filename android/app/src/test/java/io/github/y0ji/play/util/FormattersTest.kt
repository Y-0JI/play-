package io.github.y0ji.play.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {
    @Test
    fun formatsDuration() {
        assertEquals("00:00", formatDuration(0))
        assertEquals("02:03", formatDuration(123_000))
        assertEquals("01:02:03", formatDuration(3_723_000))
    }

    @Test
    fun formatsSize() {
        assertEquals("1,5 GB", formatSize(1_610_612_736))
    }

    @Test
    fun formatsFolderLabel() {
        assertEquals("Film", folderLabel("/storage/emulated/0/Film"))
        assertEquals("/", folderLabel("/"))
    }
}
