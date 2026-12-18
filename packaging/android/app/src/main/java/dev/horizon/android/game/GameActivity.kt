package dev.horizon.android.game

import android.app.NativeActivity

/**
 * The game itself: a NativeActivity that loads libhorizon_android.so, whose
 * ANativeActivity_onCreate starts winit's android_main. It runs in the ":game" process,
 * started by the launcher through [GameLauncher].
 */
class GameActivity : NativeActivity()
