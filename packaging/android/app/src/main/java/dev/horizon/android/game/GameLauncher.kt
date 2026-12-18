package dev.horizon.android.game

import android.app.Activity
import android.content.Context
import android.content.Intent
import dev.horizon.android.data.InstallPaths
import dev.horizon.android.data.SettingsRepository

/** Starts the game's [GameActivity] from the launcher. */
object GameLauncher {

    /** Writes [request] where the game reads it, then starts the game. */
    fun start(context: Context, request: LaunchRequest = defaultRequest(context)) {
        val paths = InstallPaths(context)
        paths.ensure()
        request.write(paths.launchRequest)
        val intent = Intent(context, GameActivity::class.java)
        // A context that is not an activity (a service, the application) needs its own task.
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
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
