package dev.horizon.android.feature.play

/** Everything the Play screen draws. */
data class PlayUiState(
    /** The launcher's own version name, from the APK. */
    val versionName: String,
    /** Whether the Minecraft game files are installed on the device. */
    val gameInstalled: Boolean,
    /** The downloaded game files' size, in MiB. */
    val sourceSize: String,
    /** The prepared resources' size, in MiB. */
    val bundleSize: String,
    /** Device name, Android release and API level. */
    val deviceInfo: String,
)
