package dev.horizon.android.feature.home

/** Everything the Home screen draws. */
data class HomeUiState(
    /** The launcher's own version name, from the APK. */
    val versionName: String,
    /** Whether the Minecraft game files are installed on the device. */
    val gameInstalled: Boolean,
    /** Device name, Android release and API level. */
    val deviceInfo: String,
)
