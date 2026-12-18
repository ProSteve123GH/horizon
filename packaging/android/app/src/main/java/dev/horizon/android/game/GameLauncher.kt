package dev.horizon.android.game

import android.app.Activity
import android.content.Context
import android.content.Intent

/** Starts the game's [GameActivity] from the launcher. */
object GameLauncher {

    fun start(context: Context) {
        val intent = Intent(context, GameActivity::class.java)
        // A context that is not an activity (a service, the application) needs its own task.
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
