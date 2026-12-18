package dev.horizon.android

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import dev.horizon.android.data.GameFilesRepository
import dev.horizon.android.data.InstallPaths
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

    /** Downloads or imports the official game files; one instance per process. */
    val install: InstallRepository = InstallRepository(context, paths)

    /** The Install screen's view model, wired to [install]. */
    val installViewModelFactory: ViewModelProvider.Factory =
        InstallViewModel.factory(GameFilesRepository(paths), install)
}
