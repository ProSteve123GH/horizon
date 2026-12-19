package dev.horizon.android.install

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * Downloads files from Mojang's hosts, resuming interrupted ones.
 *
 * A file is written to `<destination>.part` and only renamed into place once its SHA-1 and size
 * check out. Cancelling the coroutine keeps the part file, so the next run resumes it.
 */
class Downloader {

    /**
     * Downloads [url] to [destination], resuming an existing part file with an HTTP `Range`.
     *
     * [sha1] and [expectedSize] are verified when given ([expectedSize] may be null or negative
     * when unknown). [progress] gets a 0..1 fraction. Returns [destination].
     */
    suspend fun download(
        url: String,
        destination: File,
        sha1: String? = null,
        expectedSize: Long? = null,
        progress: (Float) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        destination.parentFile?.mkdirs()
        val part = File(destination.path + PART_SUFFIX)
        if (verified(destination, sha1, expectedSize)) {
            progress(1f)
            return@withContext destination
        }
        var last: IOException? = null
        // The first try, then up to RETRIES more after a failure.
        for (attempt in 0..RETRIES) {
            currentCoroutineContext().ensureActive()
            if (attempt > 0) delay(BACKOFF_MS shl (attempt - 1))
            try {
                fetch(url, part, sha1, expectedSize, progress)
                move(part, destination)
                progress(1f)
                return@withContext destination
            } catch (e: CancellationException) {
                // Leave the part file: the next download resumes it.
                throw e
            } catch (e: IOException) {
                // A network failure keeps the part for a resume; a bad file is deleted by fetch.
                last = e
            }
        }
        throw last ?: IOException("download failed: $url")
    }

    /** One GET of [url] into [part], appending when the server honours the range. */
    private suspend fun fetch(
        url: String,
        part: File,
        sha1: String?,
        expectedSize: Long?,
        progress: (Float) -> Unit,
    ) {
        val existing = if (part.isFile) part.length() else 0L
        val connection = MojangHttp.open(url, rangeFrom = existing)
        try {
            val code = connection.responseCode
            if (code == HTTP_RANGE_NOT_SATISFIABLE && existing > 0L) {
                // Nothing is past the part: it is complete when its size and SHA-1 check out,
                // and download() then moves it into place; otherwise start over on the retry.
                if (verified(part, sha1, expectedSize)) return
                part.delete()
                throw IOException("HTTP $code for $url")
            }
            if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                throw IOException("HTTP $code for $url")
            }
            val append = code == HttpURLConnection.HTTP_PARTIAL && existing > 0L
            if (!append) part.delete()
            val start = if (append) existing else 0L
            val length = connection.contentLengthLong
            if (expectedSize != null && expectedSize >= 0 && length > 0 && start + length != expectedSize) {
                part.delete()
                throw IOException("wrong size for $url: ${start + length} != $expectedSize")
            }
            val total = expectedSize?.takeIf { it >= 0 } ?: (start + length).takeIf { it > 0 }
            connection.inputStream.use { input ->
                FileOutputStream(part, append).use { output ->
                    val buffer = ByteArray(BUFFER)
                    var written = start
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        written += read
                        if (total != null && total > 0) {
                            progress((written.toDouble() / total).toFloat().coerceIn(0f, 1f))
                        }
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
        if (expectedSize != null && expectedSize >= 0 && part.length() != expectedSize) {
            val actual = part.length()
            part.delete()
            throw IOException("size mismatch for $url: $actual != $expectedSize")
        }
        if (sha1 != null && !digest(part).equals(sha1, ignoreCase = true)) {
            part.delete()
            throw IOException("SHA-1 mismatch for $url")
        }
    }

    /** Whether [file] is already the wanted file; needs at least one known check. */
    private fun verified(file: File, sha1: String?, expectedSize: Long?): Boolean {
        if (!file.isFile) return false
        val size = expectedSize?.takeIf { it >= 0 }
        if (size != null && file.length() != size) return false
        if (sha1 != null && !digest(file).equals(sha1, ignoreCase = true)) return false
        return size != null || sha1 != null
    }

    /** Moves [part] over [destination], replacing it atomically when the filesystem can. */
    private fun move(part: File, destination: File) {
        try {
            Files.move(
                part.toPath(),
                destination.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(part.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    /** [file]'s SHA-1 as 40 lowercase hex digits. */
    private fun digest(file: File): String {
        val sha1 = MessageDigest.getInstance("SHA-1")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                sha1.update(buffer, 0, read)
            }
        }
        return sha1.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    companion object {
        private const val PART_SUFFIX = ".part"
        private const val RETRIES = 3
        private const val BACKOFF_MS = 500L
        private const val BUFFER = 64 * 1024
        private const val HTTP_RANGE_NOT_SATISFIABLE = 416
    }
}
