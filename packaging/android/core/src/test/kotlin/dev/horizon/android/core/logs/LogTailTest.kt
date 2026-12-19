package dev.horizon.android.core.logs

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LogTailTest {

    /** A log file with [content]; deleted when the JVM exits. */
    private fun log(content: String): File =
        File.createTempFile("latest", ".log").apply {
            deleteOnExit()
            writeText(content)
        }

    @Test
    fun aMissingFileHasNoTail() {
        assertEquals("", LogTail.tail(File("does-not-exist.log")))
    }

    @Test
    fun aSmallFileIsReadWhole() {
        val content = "[12:00:00] first\n[12:00:01] second\n"
        assertEquals(content, LogTail.tail(log(content), maxBytes = 1024))
    }

    @Test
    fun aTailKeepsOnlyCompleteLines() {
        val file = log("old line\n[12:00:00] kept\n[12:00:01] last\n")

        // The budget cuts inside "kept": that line is dropped, the next complete one stays.
        val tail = LogTail.tail(file, maxBytes = 24)

        assertFalse(tail.contains("old line"))
        assertFalse(tail.startsWith("ept"))
        assertEquals("[12:00:01] last\n", tail)
    }

    @Test
    fun aCutOnALineBoundaryKeepsTheWholeNextLine() {
        // from = length - maxBytes - 1 lands on the newline after "aaaa".
        assertEquals("bbbb\n", LogTail.tail(log("aaaa\nbbbb\n"), maxBytes = 5))
    }

    @Test
    fun lastLinesKeepsTheEnd() {
        assertEquals("b\nc", LogTail.lastLines("a\nb\nc\n", maxLines = 2))
        assertEquals("a\nb", LogTail.lastLines("a\nb", maxLines = 5))
    }
}
