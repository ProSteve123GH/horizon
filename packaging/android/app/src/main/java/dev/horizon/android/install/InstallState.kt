package dev.horizon.android.install

/** What the install flow is doing, as the Install screen shows it. */
sealed interface InstallState {
    /** Nothing has run yet. */
    data object Idle : InstallState

    /** A download is running; [fraction] is 0..1. */
    data class Downloading(val fraction: Float, val message: String) : InstallState

    /** An import is running; [fraction] is 0..1. */
    data class Importing(val fraction: Float, val message: String) : InstallState

    /** The installer library is assembling the resources bundle; [fraction] is 0..1. */
    data class Preparing(val fraction: Float, val message: String) : InstallState

    /** The last run finished; [bytes] is the size of [what], the folder it changed. */
    data class Done(val bytes: Long, val what: String) : InstallState

    /** The last run failed; [message] says why. */
    data class Failed(val message: String) : InstallState
}
