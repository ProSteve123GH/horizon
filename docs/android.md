# Horizon on Android

Android is a long-term goal on the roadmap ([ROADMAP.md](../ROADMAP.md#android-ios-and-the-browser),
"Android, iOS and the browser"). Nothing official ships for it: this branch starts an unofficial port
inside the [ProSteve123GH/horizon](https://github.com/ProSteve123GH/horizon) fork. The earlier Android
fork, [ProSteve123GH/horizon-android-old](https://github.com/ProSteve123GH/horizon-android-old), is the
reference for what a full port needs.

## What is in place

Already in the tree:

- `horizon-client-render`: the touch-control state machine (`touch.rs`, `touch/`), the keypad
  profile (`keypad.rs`) and the Android controller and input runtime (`android_gamepad.rs`,
  `android_runtime.rs`). The touch controls now take Android's window touches while they are
  drawn in gameplay (`game/runtime/window_handler.rs`), and their pad state is polled beside
  the controller's (`game/interface/pad/mod.rs`); the keypad profile and the controller
  runtime are still pure logic with tests.
- `horizon-client-input`: Android branches in `clipboard.rs` (no system clipboard: the text the
  game copied stays available in memory) and `keybinds.rs` (winit's unmodified-key and scancode
  extensions are not available on Android).
- `horizon-threads`: Android is a Unix target for thread priorities, stack dumps and process memory.

This branch adds:

- `.github/workflows/android.yml`: cross-checks the game, the resource preparer and the installer
  library for aarch64, bakes the engine data, builds the entry and installer libraries, runs
  `:core`'s JVM tests and assembles a debug APK (artifact `horizon-android-debug-apk`); it also
  runs the host check and `horizon-client`'s tests.
- `crates/horizon-android`: the NativeActivity `cdylib`. `android_main` reads the launcher's launch
  request (below), falls back to the app's private folder when it is missing or invalid, and runs
  `horizon_game::main_with` on the guest stack (`horizon_game::run_main`).
- `horizon_client::entry::event_loop` (`entry.rs`): on Android the winit event loop is built from the
  `AndroidApp` handle `android_main` passed (`set_android_app`).
- `horizon-guest-stack`: startup inspects the running thread's stack on Android as it does on
  Windows and macOS; Android has no link setting or re-exec to reserve it, and the guest gets
  128 MiB with 8 MiB of host headroom.
- `third_party/android-activity`: android-activity 0.6.1 kept whole, with one change
  (`PATCHES.md`): the thread that runs `android_main` is spawned with a 136 MiB stack instead of
  Android's 2 MiB default.
- The Android `suspended` handlers (save and leave): `game/runtime/window_handler.rs` shuts the game
  down and exits, `game/runtime/loading_screen.rs` saves a started game and exits (a load in progress
  has no world), and `game/runtime/split/mod.rs` passes the event to every splitscreen player. The
  engine starts once per process, so it cannot resume: `android_main` exits when the game ends.
- `packaging/android`: the Android launcher, a Jetpack Compose (Material 3) app in three Gradle
  modules: `:app` (the launcher UI and the game's `GameActivity`), `:core` (plain Kotlin/JVM code
  with JVM tests) and `:designsystem` (the Compose theme). `MainActivity` hosts the launcher;
  `GameActivity`, a `NativeActivity` in the `:game` process, loads `libhorizon_android.so`.
- The launcher's shell (`HorizonApp.kt`): five destinations in a `NavigationBar` in portrait and a
  `NavigationRail` in landscape (a rail when the window is wider than tall), with Install under
  Play and the full log under Library:
  - Play: the game files' state and Play/Install, the offline account chip (the name the game
    shows, edited in a sheet) and a "Set up game files" row while they are missing.
  - Worlds: the `saves/` folders, most recently played first; playing one starts the game with
    that world (`world` in the launch request), "New world" starts it without, and deleting
    asks first.
  - Content: Mods, Resource packs and Shaders tabs, an empty state each until its catalog.
  - Library: the end of the latest log, the crash reports (opened in a dialog) and the full log
    in a viewer.
  - Settings: Appearance (theme), Storage (storage access, folder sizes, game files), About, and
    Graphics, Performance and Controls marked "In the game".
- The launcher's folders (`app/src/main/java/dev/horizon/android/data/InstallPaths.kt`, the
  contract the game reads): `filesDir/horizon/26.3` (the prepared bundle, `--resources`),
  `filesDir/minecraft` (the official game files it downloads or imports), `filesDir/engine` (the
  engine data), `filesDir/home` (logs and crash reports) and
  `filesDir/launch/launch-request.json`; the game folder (saves, options, packs) is on external
  app storage when the device has it. These are the fallbacks for the shared folder below.
- Play and Worlds write `launch/launch-request.json` (`game/LaunchRequest.kt`) and start
  `GameActivity` (a world's launch adds `world`). `crates/horizon-android/src/request.rs` reads it
  (schema 1), checks every path is under the app's folders and deletes it; a missing or invalid
  request falls back to the default folders.
- The Install screen downloads the official 26.3 client jar, asset index and asset objects from
  Mojang's public endpoints (resumable with HTTP ranges, every file checked against its SHA-1) or
  imports a `.minecraft` folder or ZIP through the Storage Access Framework.
  `horizon_prepare::install` (`crates/horizon-prepare/src/install.rs`) assembles the prepared
  bundle from those files plus engine data without a JVM; the Install screen calls it through
  `libhorizon_install.so` (`NativeInstall`).

The launcher's player-facing folders move to shared storage when the player grants "All files
access" (`MANAGE_EXTERNAL_STORAGE`, declared in the manifest): worlds, packs, game files, logs and
the prepared bundle then live in `/storage/emulated/0/Horizon`, where a file manager or a desktop
can reach them and an uninstall does not delete them. The launcher never asks for the grant
silently: Play, Install and Settings show a "Storage access" card whose Grant button opens the
system settings page, and the card reads "Using /storage/emulated/0/Horizon" once it is granted
(re-checked when the screen resumes). Below Android 11, where the grant does not exist, or
without it, everything falls back to the app-specific folders above. The launch request always
stays in the app's private folder, and the folders are chosen when the launcher starts, so a new
grant applies from the next start; `crates/horizon-android/src/storage.rs` accepts paths in the
shared root by cutting the app's external path before its `Android` component.

## Build

The NDK's clang is the target's linker, at API 28; CI exports
`CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER` and the `CC`/`CXX`/`AR`/`RANLIB` variables for it.

```sh
cargo check --locked --target aarch64-linux-android -p horizon-game --no-default-features --features audio
cargo build --locked --target aarch64-linux-android -p horizon-android -p horizon-android-install
cargo check --locked --target aarch64-linux-android -p horizon-prepare
```

Then put the libraries where the Gradle project reads them, run `:core`'s tests and assemble the APK:

```sh
mkdir -p packaging/android/jniLibs/arm64-v8a
cp target/aarch64-linux-android/debug/libhorizon_android.so packaging/android/jniLibs/arm64-v8a/
cp target/aarch64-linux-android/debug/libhorizon_install.so packaging/android/jniLibs/arm64-v8a/
gradle --project-dir packaging/android --no-daemon :core:test assembleDebug
```

The Gradle side is AGP 9.5.3 on Gradle 9.9.4, with compileSdk 37.2 (`platforms;android-37.2`),
minSdk 28 and only arm64-v8a. Kotlin comes through AGP's built-in support in the Android modules;
`:core` applies the Kotlin/JVM plugin (2.5.0), the Compose modules the Compose compiler plugin.
`versionName` is `1.0.0` (`versionCode` 1). CI decodes the debug and release signing keystores from
the repository secrets (`ANDROID_DEBUG_KEYSTORE_BASE64`, `ANDROID_RELEASE_KEYSTORE_BASE64` and the
password, alias and key-password variables beside them); without them the debug build keeps
AGP's debug signing.

The APK is written under `.local/android/gradle-build/outputs/apk/debug/`.
`.github/workflows/android.yml` does all of this on push and pull request to `android` (and by
hand), with JDK 17 for the Gradle build, and uploads `horizon-android-debug-apk`.

The desktop commands in [AGENTS.md](../AGENTS.md) are unchanged and still need only the host
toolchain: the entry point is behind `cfg(target_os = "android")`, and the launch request format
is the only part that builds elsewhere.

## What remains

- Controllers: the `controllers` feature is off in the Android build. It reads pads through gilrs,
  whose backends are Linux (evdev + libudev), macOS (IOKit) and Windows (Windows.Gaming.Input)
  (`horizon-client/Cargo.toml`), and `horizon-dualsense` reaches hidapi, which needs libudev that
  Android does not have (`.github/workflows/android.yml`). The Starling-derived `android_gamepad`
  decodes Android's own controller events and is the path for pads.
- Touch input wiring into the game runtime: touches are taken only while the controls are drawn
  over gameplay, a drag turns the view, a button presses its bound key or mouse button, and the
  pad state merges even with the Controller option off. The chat, settings, debug and
  perspective buttons are still inert, inventory mode is not wired, and tap-to-aim details
  remain; the controls' settings are not refreshed after a rebind, and they do not yet read the
  player's state (flying, swimming, sneaking) (`game/native_hooks/touch_buttons.rs`, part 11a).
- Touch layout presets: the layout (modes, schemes, custom buttons) is saved in
  `horizon-touch.json` and loaded at start, but the game has no screen to pick a preset or edit it.
- Content catalogs: the Mods, Resource packs and Shaders tabs are empty states; listing,
  downloading and installing content comes next.
- Lifecycle resume without restarting the process: today a resume starts a fresh game, because the
  engine starts once per process (`crates/horizon-android/src/lib.rs`).
- On-device testing: nothing has run on a device yet.

`horizon-android-old` is the reference for the game-side items.

## Verifying

The `android` workflow on the fork is the only check. It cross-compiles, runs the JVM and host
tests and assembles the APK; nothing runs on a device yet.
