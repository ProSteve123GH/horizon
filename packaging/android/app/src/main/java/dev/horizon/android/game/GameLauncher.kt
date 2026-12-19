package dev.horizon.android.game

import android.app.Activity
import android.content.Context
import android.content.Intent
import dev.horizon.android.data.InstallPaths
import dev.horizon.android.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Starts the game's [GameActivity] from the launcher. */
object GameLauncher {

    /** Lives as long as the process: the folder and request work runs off the main thread. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Writes [request] where the game reads it, then starts the game. */
    fun start(context: Context, request: LaunchRequest? = null) {
        scope.launch {
            withContext(Dispatchers.IO) {
                val paths = InstallPaths(context)
                paths.ensure()
                (request ?: defaultRequest(context)).write(paths.launchRequest)
            }
            val intent = Intent(context, GameActivity::class.java)
            // A context that is not an activity (a service, the application) needs its own task.
            if (context !is Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    /** The request for a normal launch: the prepared bundle, the game folder and home, and the offline name. */
    fun defaultRequest(context: Context): LaunchRequest {
        val paths = InstallPaths(context)
        return LaunchRequest(
            resources = paths.bundle.path,
            gameDir = paths.game.path,
            home = paths.home.path,
            name = SettingsRepository(context).read().offlineName,
        )
    }
}
