package io.github.youtubeaudioextractor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextTest {
    @Test
    fun findsLinkInSharedText() {
        assertEquals("https://youtu.be/abc?si=x", findUrl("Great song\nhttps://youtu.be/abc?si=x"))
        assertEquals("https://www.youtube.com/watch?v=abc", findUrl("https://www.youtube.com/watch?v=abc"))
        assertNull(findUrl("no link here"))
    }

    @Test
    fun showsLastYtDlpError() {
        assertEquals(
            "[youtube] abc: Video unavailable",
            errorLine("WARNING: slow\nERROR: [youtube] abc: Video unavailable\n"),
        )
        assertEquals("boom", errorLine("boom"))
        assertEquals("Download failed.", errorLine(null))
    }
}
