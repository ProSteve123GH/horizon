package dev.horizon.android.core.logs

import java.io.File
import java.io.RandomAccessFile

/**
 * Reads the end of a log file: the last complete lines within a byte budget.
 *
 * A log grows without bound, so only its tail is read. The first line of a tail read is
 * usually cut in the middle (even inside a multi-byte character), so it is dropped instead
 * of shown half.
 */
object LogTail {

    /** How much of a log the launcher reads by default: the last 64 KiB. */
    const val DEFAULT_BYTES: Int = 64 * 1024

    /**
     * The last [maxBytes] of [file] as complete lines, oldest first.
     *
     * Returns an empty string when the file is missing or empty.
     */
    fun tail(file: File, maxBytes: Int = DEFAULT_BYTES): String {
        require(maxBytes > 0) { "maxBytes must be positive" }
        if (!file.isFile || file.length() == 0L) return ""
        RandomAccessFile(file, "r").use { log ->
            val length = log.length()
            // One byte before the budget: it tells whether the cut is on a line boundary.
            val from = if (length > maxBytes) length - maxBytes - 1 else 0L
            log.seek(from)
            val bytes = ByteArray((length - from).toInt())
            log.readFully(bytes)
            val text = String(bytes, Charsets.UTF_8)
            return if (from == 0L) text else text.substringAfter('\n', missingDelimiterValue = "")
        }
    }

    /** The last [maxLines] lines of [text], for a short preview; a trailing newline is not a line. */
    fun lastLines(text: String, maxLines: Int): String {
        require(maxLines > 0) { "maxLines must be positive" }
        val lines = text.split('\n')
        val withoutTrailingBlank = if (lines.lastOrNull() == "") lines.dropLast(1) else lines
        return withoutTrailingBlank.takeLast(maxLines).joinToString("\n")
    }
}
