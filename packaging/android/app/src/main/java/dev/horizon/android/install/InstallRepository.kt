package dev.horizon.android.install

import android.content.Context
import android.net.Uri
import dev.horizon.android.core.install.GameLayout
import dev.horizon.android.data.InstallPaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/**
 * Downloads or imports the official 26.3 game files into [InstallPaths.source].
 *
 * It is app-scoped: a download keeps running when the Install screen goes away. One download
 * or import runs at a time; [cancel] stops it and keeps the part files for a resume.
 */
class InstallRepository(
    context: Context,
    private val paths: InstallPaths,
    private val api: MojangApi = MojangApi(),
    private val downloader: Downloader = Downloader(),
    private val importer: Importer = Importer(context.applicationContext, paths),
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<InstallState>(InstallState.Idle)

    /** The running download or import, or the last result. */
    val state: StateFlow<InstallState> = _state.asStateFlow()

    private var job: Job? = null

    /** Bumped when a run starts, so an older run's ending cannot overwrite a newer state. */
    @Volatile
    private var generation = 0

    /** Whether a download or import is running. */
    val busy: Boolean get() = job?.isActive == true

    /** Re-reads what `source` holds; does nothing while a run is in flight. */
    fun refresh() {
        if (busy) return
        val current = generation
        scope.launch {
            val bytes = paths.sourceBytes()
            if (current == generation && !busy) {
                _state.value = if (bytes > 0L) InstallState.Done(bytes) else InstallState.Idle
            }
        }
    }

    /** Downloads 26.3 from Mojang: the version JSON, client jar, asset index and asset objects. */
    fun download() {
        start {
            _state.value = InstallState.Downloading(0f, "Reading Mojang's version list")
            val version = api.version()
            paths.ensure()
            writeVersionJson(version)
            val done = AtomicLong(0L)
            val total = version.totalSize.coerceAtLeast(1L)

            val jar = version.clientJar
            downloader.download(jar.url, paths.clientJar, jar.sha1, jar.sizeOrNull(),
                tracker(done, total, "Downloading ${version.id}.jar", jar.size))

            val index = version.assetIndex
            val indexFile = paths.assetIndex
            downloader.download(index.url, indexFile, index.sha1, index.sizeOrNull(),
                tracker(done, total, "Downloading the asset index", index.size))

            val assets = objects(indexFile.readText()).values.associateBy { it.hash }
            val permits = Semaphore(MAX_PARALLEL_DOWNLOADS)
            coroutineScope {
                for ((hash, asset) in assets) {
                    launch {
                        permits.withPermit {
                            val file = File(paths.source, GameLayout.objectPath(hash))
                            val progress = tracker(done, total, "Downloading assets", asset.size)
                            downloader.download(objectUrl(hash), file, hash, asset.size, progress)
                        }
                    }
                }
            }
            _state.value = InstallState.Done(paths.sourceBytes())
        }
    }

    /** Imports the kept files of the SAF tree at [uri] (a `.minecraft` folder). */
    fun importFolder(uri: Uri) {
        start {
            _state.value = InstallState.Importing(0f, "Reading the folder")
            importer.folder(uri) { fraction, message -> _state.value = InstallState.Importing(fraction, message) }
            _state.value = InstallState.Done(paths.sourceBytes())
        }
    }

    /** Imports the kept files of the ZIP at [uri]. */
    fun importZip(uri: Uri) {
        start {
            _state.value = InstallState.Importing(0f, "Reading the ZIP")
            importer.zip(uri) { fraction, message -> _state.value = InstallState.Importing(fraction, message) }
            _state.value = InstallState.Done(paths.sourceBytes())
        }
    }

    /** Stops the running download or import; downloaded part files stay for a resume. */
    fun cancel() {
        job?.cancel()
    }

    /** Runs [block] as the single install job, mapping its outcome to [state]. */
    private fun start(block: suspend CoroutineScope.() -> Unit) {
        if (busy) return
        val current = ++generation
        job = scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                if (current == generation) _state.value = InstallState.Idle
                throw e
            } catch (e: Exception) {
                if (current == generation) {
                    _state.value = InstallState.Failed(e.message ?: e.javaClass.simpleName)
                }
            }
        }
    }

    /** A progress callback for one file: adds its bytes to the combined fraction and publishes it. */
    private fun tracker(done: AtomicLong, total: Long, message: String, size: Long): (Float) -> Unit {
        var last = 0L
        return { fraction ->
            val bytes = if (size > 0) (fraction * size).toLong() else 0L
            val now = done.addAndGet(bytes - last)
            last = bytes
            _state.value = InstallState.Downloading((now.toDouble() / total).toFloat().coerceIn(0f, 1f), message)
        }
    }

    /** Writes the raw version JSON where the game layout expects it. */
    private fun writeVersionJson(version: MojangVersion) {
        val file = paths.versionJson
        file.parentFile?.mkdirs()
        val part = File(file.path + ".part")
        part.writeText(version.json)
        if (!part.renameTo(file)) {
            file.delete()
            check(part.renameTo(file)) { "cannot write $file" }
        }
    }

    private fun objectUrl(hash: String): String = "$OBJECTS_URL/${hash.take(2)}/$hash"

    private fun Download.sizeOrNull(): Long? = size.takeIf { it > 0 }

    companion object {
        /** How many asset objects download at once during [download]. */
        const val MAX_PARALLEL_DOWNLOADS = 4

        private const val OBJECTS_URL = "https://resources.download.minecraft.net"
    }
}
