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

- `.github/workflows/android.yml`: cross-checks the game for aarch64, builds the entry library and
  assembles a debug APK (artifact `horizon-android-debug-apk`).
- `crates/horizon-android`: the NativeActivity `cdylib`. `android_main` takes winit's `AndroidApp`,
  points `--game-dir` and `--home` at the app's private folder and `--resources` at
  `.local/horizon-client/26.3` under it, and runs `horizon_game::main_with` on the guest stack
  (`horizon_game::run_main`).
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
- `packaging/android`: the Android launcher, a multi-module Kotlin Gradle project. `:app` is the
  Jetpack Compose launcher UI (Material 3, a Home screen with the game-file status and a Play
  button) around the game's `GameActivity`, a NativeActivity in the `:game` process that loads
  `libhorizon_android.so`; `:core` is plain Kotlin/JVM code shared with the launcher, and
  `:designsystem` is its Compose theme.

## Build

The NDK's clang is the target's linker, at API 28; CI exports
`CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER` and the `CC`/`CXX`/`AR`/`RANLIB` variables for it.

```sh
cargo check --locked --target aarch64-linux-android -p horizon-game --no-default-features --features audio
cargo build --locked --target aarch64-linux-android -p horizon-android
```

Then put the library where the Gradle project reads it and assemble the APK:

```sh
mkdir -p packaging/android/jniLibs/arm64-v8a
cp target/aarch64-linux-android/debug/libhorizon_android.so packaging/android/jniLibs/arm64-v8a/
gradle --project-dir packaging/android assembleDebug
```

The APK is written under `.local/android/gradle-build/outputs/apk/debug/`.
`.github/workflows/android.yml` does all of this on push and pull request to `android` (and by
hand), with JDK 17 and Gradle 9.9.4, and uploads `horizon-android-debug-apk`.

`assembleDebug` builds all three modules: the Compose launcher in `:app`, the theme in
`:designsystem` and the shared Kotlin/JVM code in `:core`. `:core`'s JUnit tests run with
`gradle --project-dir packaging/android :core:test`, which the workflow runs alongside
`assembleDebug`. The launcher is a Compose app; the game is still the `:game` NativeActivity that
loads `libhorizon_android.so`.

The desktop commands in [AGENTS.md](../AGENTS.md) are unchanged and still need only the host
toolchain: the Android pieces are behind `cfg(target_os = "android")`, and the `horizon-android`
crate is empty elsewhere.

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
- Prepared Minecraft resources on the device: the game expects a prepared 26.3 bundle
  (`horizon-prepare`'s output), and `android_main` only looks for it. The old fork downloaded or
  imported it in its Compose launcher.
- The launcher's install flow: the Home screen shows the game-file status and a Play button, but
  nothing downloads or verifies the 26.3 resources yet, so Play starts the game with whatever
  `android_main` finds. "Open logs" is disabled and the bottom bar has only Home.
- Lifecycle resume without restarting the process: today a resume starts a fresh game, because the
  engine starts once per process (`crates/horizon-android/src/lib.rs`).
- On-device testing: nothing has run on a device yet.

`horizon-android-old` solved these, and is the reference for how.

## Verifying

The `android` workflow on the fork is the only check. It cross-compiles and assembles the APK;
nothing runs on a device yet.
