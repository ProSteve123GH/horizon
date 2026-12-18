package dev.horizon.android

/**
 * Manual dependency container, held by [HorizonApplication].
 *
 * The app is still small enough for constructor wiring, so it holds nothing yet; repositories
 * (Minecraft versions, installed game files) are added here as the launcher grows.
 */
class AppContainer
