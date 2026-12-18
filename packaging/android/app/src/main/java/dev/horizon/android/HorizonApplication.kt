package dev.horizon.android

import android.app.Application

/** Application entry point: owns the launcher's dependency container. */
class HorizonApplication : Application() {

    /** App-wide dependencies, one instance per process. */
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
