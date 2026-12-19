package dev.horizon.android

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import dev.horizon.android.data.GameFilesRepository
import dev.horizon.android.data.InstallPaths
import dev.horizon.android.data.SettingsRepository
import dev.horizon.android.feature.install.InstallViewModel
import dev.horizon.android.install.InstallRepository

/**
 * Manual dependency container, held by [HorizonApplication].
 *
 * It owns the app-scoped repositories and the factories that hand them to view models; screens
 * reach it through the application context.
 */
class AppContainer(context: Context) {

    /** The launcher's folders. */
    val paths: InstallPaths = InstallPaths(context)

    /**
     * The launcher's settings (offline name, theme, ...). One instance for the process: the
     * MainActivity theme and the Settings screen write the same file.
     */
    val settings: SettingsRepository = SettingsRepository(context)

    /**
     * The APK's version code. The launcher reads it here because `BuildConfig` is not
     * generated for this module; the installer repository re-extracts the engine data when it
     * changes, so an app update never keeps an older APK's engine data.
     */
    private val versionCode: Long = appVersionCode(context)

    /** Downloads or imports the official game files; one instance per process. */
    val install: InstallRepository = InstallRepository(context, paths, versionCode)

    /** The Install screen's view model, wired to [install]. */
    val installViewModelFactory: ViewModelProvider.Factory =
        InstallViewModel.factory(GameFilesRepository(paths), install)
}

/** The APK's version code; the integer-flag overload is the one still available here. */
@Suppress("DEPRECATION")
private fun appVersionCode(context: Context): Long =
    context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
