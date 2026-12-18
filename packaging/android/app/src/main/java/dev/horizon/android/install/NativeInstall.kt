package dev.horizon.android.install

/**
 * The installer library (`libhorizon_install.so`, crate `horizon-android-install`): it assembles
 * the resources bundle from the downloaded files and the engine data. Loaded lazily: the
 * launcher still works when the library is missing.
 *
 * Its externals are `@JvmStatic`, so the JVM declares them as static native methods and the
 * Rust exports receive a `jclass` as their second parameter
 * (`crates/horizon-android-install/src/jni.rs`).
 */
object NativeInstall {
    /** Whether the library loaded. */
    val available: Boolean = try {
        System.loadLibrary("horizon_install")
        true
    } catch (e: UnsatisfiedLinkError) {
        false
    }

    /** The ABI the library was built for ("arm64-v8a" ...), or null when unavailable. */
    @JvmStatic
    external fun abi(): String?

    /** Runs one install; progress goes to [listener]. Returns the JSON reply (`{"ok":...}`). */
    @JvmStatic
    external fun prepare(requestJson: String, listener: InstallListener): String

    /** Stops the install in progress, if any. */
    @JvmStatic
    external fun cancel()
}

/** Receives the installer's progress on the calling thread. */
fun interface InstallListener {
    /** One update: [fraction] is 0..1, and [message] is what is being done. */
    fun onProgress(fraction: Float, message: String)
}
