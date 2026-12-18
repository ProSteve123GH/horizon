package dev.horizon.android.install

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import dev.horizon.android.core.install.ImportRules
import dev.horizon.android.data.InstallPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipFile

/**
 * Copies the official game files out of the player's own `.minecraft` folder, read through the
 * Storage Access Framework, or out of a ZIP of it, into [InstallPaths.source].
 *
 * Only [ImportRules.keep] files are copied. Every destination is checked to stay under
 * `source`, and no single file may exceed [MAX_ENTRY] bytes.
 */
class Importer(private val context: Context, private val paths: InstallPaths) {

    /** Imports from the SAF tree at [uri]; [progress] gets a fraction and the current path. */
    suspend fun folder(uri: Uri, progress: (Float, String) -> Unit): Unit = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(context, uri) ?: throw IOException("cannot read $uri")
        val files = mutableListOf<Pair<DocumentFile, String>>()
        collect(root, "", files)
        val total = files.size.coerceAtLeast(1)
        files.forEachIndexed { position, (document, path) ->
            currentCoroutineContext().ensureActive()
            progress(position.toFloat() / total, path)
            if (!ImportRules.keep(path)) return@forEachIndexed
            val target = target(path)
            val size = document.length()
            if (size > MAX_ENTRY) throw IOException("$path is larger than 512 MiB")
            if (target.isFile && size > 0 && target.length() == size) return@forEachIndexed
            val input = context.contentResolver.openInputStream(document.uri)
                ?: throw IOException("cannot open $path")
            input.use { copy(it, target, path, size) }
        }
        progress(1f, "Imported")
    }

    /** Imports the kept files of the ZIP at [uri], copied to the cache first. */
    suspend fun zip(uri: Uri, progress: (Float, String) -> Unit): Unit = withContext(Dispatchers.IO) {
        val cached = File(context.cacheDir, "import.zip")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("cannot open $uri")
            input.use { source -> FileOutputStream(cached).use { source.copyTo(it) } }
            ZipFile(cached).use { zip ->
                val entries = zip.entries().asSequence().filter { !it.isDirectory }.toList()
                val total = entries.size.coerceAtLeast(1)
                entries.forEachIndexed { position, entry ->
                    currentCoroutineContext().ensureActive()
                    val path = entry.name.replace('\\', '/')
                    progress(position.toFloat() / total, path)
                    if (!ImportRules.keep(path)) return@forEachIndexed
                    if (entry.size > MAX_ENTRY) throw IOException("$path is larger than 512 MiB")
                    val target = target(path)
                    if (target.isFile && entry.size >= 0 && target.length() == entry.size) {
                        return@forEachIndexed
                    }
                    zip.getInputStream(entry).use { copy(it, target, path, entry.size) }
                }
            }
        } finally {
            cached.delete()
        }
        progress(1f, "Imported")
    }

    /** Lists every file under [directory], with its path relative to the tree's root. */
    private suspend fun collect(
        directory: DocumentFile,
        prefix: String,
        out: MutableList<Pair<DocumentFile, String>>,
    ) {
        for (child in directory.listFiles()) {
            currentCoroutineContext().ensureActive()
            val name = child.name ?: continue
            val path = if (prefix.isEmpty()) name else "$prefix/$name"
            if (child.isDirectory) collect(child, path, out) else if (child.isFile) out += child to path
        }
    }

    /** The destination of [relativePath], refused when it would leave [InstallPaths.source]. */
    private fun target(relativePath: String): File {
        val root = paths.source.canonicalFile
        val target = File(root, relativePath).canonicalFile
        if (!target.path.startsWith(root.path + File.separator)) {
            throw IOException("$relativePath escapes the game folder")
        }
        return target
    }

    /** Copies [input] into [target] through a part file, failing past [MAX_ENTRY] bytes. */
    private suspend fun copy(input: InputStream, target: File, path: String, expected: Long) {
        target.parentFile?.mkdirs()
        val part = File(target.path + ".part")
        try {
            var copied = 0L
            FileOutputStream(part).use { output ->
                val buffer = ByteArray(BUFFER)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    copied += read
                    if (copied > MAX_ENTRY) throw IOException("$path is larger than 512 MiB")
                    output.write(buffer, 0, read)
                }
            }
            if (expected > 0 && copied != expected) throw IOException("$path: $copied of $expected bytes")
            if (!part.renameTo(target)) {
                target.delete()
                if (!part.renameTo(target)) throw IOException("cannot write $target")
            }
        } finally {
            part.delete()
        }
    }

    companion object {
        /** The largest file the launcher imports from a folder or ZIP. */
        const val MAX_ENTRY: Long = 512L * 1024 * 1024

        private const val BUFFER = 64 * 1024
    }
}
