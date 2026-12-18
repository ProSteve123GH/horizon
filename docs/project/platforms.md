# Platforms, packaging, mods and Android

The layers say what belongs to the platform and to Horizon; this page says how that reaches a
machine and an ecosystem: the platform API other code builds on, the desktop launcher, the
`packaging/` folders, the `mods/` tree, and the Android port on this branch. The workspace itself is
[workspace.md](workspace.md), the runtime [game.md](game.md); the full Android account is
[android.md](../android.md).

## The platform layer

`horizon-platform` is the public face of the platform layer: the surface the Horizon layer, mods,
ports and the launcher use so that none of them depends on an engine crate
([layers.md](../layers.md#platform)). Today it re-exports engine modules whole, each to get its own
stable types as the split goes on, and the parts that pull in large engine crates sit behind Cargo
features (`world`, `protocol`, `prepare`, `server-files`, `mod-build`, `mod-package`, `mod-index`,
`mod-prebuilt`, `mod-runtime-process`), so a consumer builds only the engine it uses
(`crates/horizon-platform/src/lib.rs`). The `hooks` module is the main one: `Hooks`, `register`,
`Started`, `Play`, `seat` and `tunnel` from `horizon-hooks`, plus the player views a crate draws
with (`Frame`, `PlayerDraw`, `CameraView`, `SpriteStore`). Beside it sit the registries
(`settings`, `pages`, `hud`, `title`, `look`, `lang`, `actions`, `sound`, `mod_links`), the shared
data and formats (`system`, `bench`, `perf_format`, `version`, `no_ai`, `prepared_files`, and
`world`, `protocol`, `servers`, `prepare`, `server_files`, `java_properties`, `mod_build`,
`mod_package` behind their features), and the startup pair `prepare_main_stack` and `run_main`
from `horizon-guest-stack`. A few examples of who reads it: the launcher takes `prepare`,
`protocol`, `world`, `mod-build`, `mod-index`, `mod-prebuilt` and `mod-runtime-process`
(`launcher/Cargo.toml`); `horizon-official` registers its in-game parts through it;
`horizon-server` takes `server-files`, `world`, `mod-runtime-process` and `protocol`; the
telemetry crate takes `protocol`; and the mod registry takes `mod-index`.

## The desktop launcher

`launcher/` is Horizon's desktop launcher, a Rust application built on GPUI Fast (`gpui-fast`, a
fork of Zed's GPUI) that installs Horizon builds, prepares them from the player's own copy of
Minecraft, and starts the client or a dedicated server ([launcher/README.md](../../launcher/README.md)).
It is its own Cargo workspace (`[workspace]` in `launcher/Cargo.toml`, edition 2021, version 0.2.0)
and the root workspace excludes it. Its role is the whole path from a fresh machine to play:
Microsoft sign-in for an account that owns Minecraft: Java Edition, installing or importing a game
build, preparing resources and sounds through `horizon-prepare`, browsing and installing mods,
packs and modpacks, managing instances and hosted servers, and updating itself and the game. It
reads the engine through `horizon-platform`, never directly, and draws with the design tokens in
`crates/horizon-theme` (the same tokens the website and the game read,
[design-system.md](../design-system.md)).

## Packaging

`packaging/` holds what turns the builds into something a player or an owner installs:

| Folder | Holds |
|---|---|
| `packaging/windows/` | The Windows signing notes ([README.md](../../packaging/windows/README.md)), the executable resource helper `exe.rs` and `DXC-NOTICE.txt`. |
| `packaging/macos/` | `Info.plist`, the `.app`/`.dmg` script `package.sh`, notarization and keychain scripts, and the disk-image background ([README.md](../../packaging/macos/README.md)). |
| `packaging/linux/` | The `.desktop` entries (game and launcher) and `appimage.sh`, which builds the launcher's AppImage. |
| `packaging/server/` | `install.sh` and `install.ps1`, the `Dockerfile`, `panel-start.sh`, the AMP and Pterodactyl templates, and `releases-list-keys.txt` ([server.md](../server.md#3-packaging)). |
| `packaging/icons/` | The application icons: hicolor PNG sizes and SVG, `horizon.ico` and `horizon.icns`. |
| `packaging/android/` | The Android Gradle project, below. |

`packaging/executable_link.rs` is the executable link policy shared by source executables and
prebuilt SDK metadata (it reads `horizon-guest-stack`'s stack constants), and `packaging/PLAY.txt`
is the note `xtask` copies into a packaged playable folder. The Android project is a three-module
Gradle build (`rootProject.name = 'HorizonAndroid'`, `packaging/android/settings.gradle`): `:app`
is the Jetpack Compose launcher (`MainActivity`) around the game's `GameActivity`, a
`NativeActivity` in the `:game` process that loads `horizon_android`; `:core` is plain Kotlin/JVM
code and `:designsystem` the Compose theme. CI copies `libhorizon_android.so` into `jniLibs`
before assembling the debug APK ([android.md](../android.md)).

## Mods

On this branch `mods/` holds one tree, `mods/horizon/src/`, and it is developer machinery, not
shipped mods: `test/java/dev/horizonlab/parity/` is the Java half of the parity harnesses (the
`Vanilla*Oracle` classes compiled against the pinned client jar, the exporters and the transcript
and protocol tools), `bench/` is the dev-only Fabric client mod that drives vanilla for
[benchmarks](../benchmark.md), and `neoforge-oracle/` and `neoforge-bench/` hold the NeoForge
side (`FactsExporter`, `NeoForgeBench`). Horizon's own optional mods live elsewhere, in the
separate [horizon-rust/horizon-mods](https://github.com/horizon-rust/horizon-mods) repository under
`native/<name>/` ([extras.md](../extras.md#moved-to-native-mods)). Mods reach the game through the
modding stack: every mod is one `.hmod` package (a `horizon-mod.toml` manifest plus `assets/` and
`data/`, and for a code mod a Rust crate), installed in the game folder's `horizon-mods/` and
switched in `horizon-mods.txt`; code mods are written against `horizon-mod-api` (library
`mod_api`), built natively by the launcher or to `mod.wasm` for the sandbox, and loaded at startup
by `horizon-mod-host` (which `horizon_game::main_with` hands the startup to) and `horizon-mod-wasm`
([game.md](game.md#modding), [the modding book](../modding/src/introduction.md)).

## The Android port

Android is a long-term goal and nothing official ships for it; this branch starts an unofficial
port. The full account is [android.md](../android.md), and the workspace side is in
[workspace.md](workspace.md) and the workflow in [tooling.md](tooling.md).

- `crates/horizon-android`: the entry crate, a NativeActivity `cdylib` whose `android_main(app)`
  passes `--game-dir`, `--home` and `--resources` from the app's private folder to
  `horizon_game::main_with` on the guest stack.
- `third_party/android-activity`: android-activity 0.6.1 vendored whole with one change (the
  `android_main` thread is spawned with a 136 MiB stack instead of Android's 2 MiB default), wired
  in through the root manifest's `[patch.crates-io]`.
- `crates/horizon-client-render`: the touch controls (`touch.rs` and `touch/`, with `layout`,
  `draw`, `aim` and `custom`), the keypad profile (`keypad.rs`) and the Android controller and
  input runtime (`android_gamepad.rs`, `android_runtime.rs`).
- `.github/workflows/android.yml`: this branch's own workflow (pushes and pull requests to
  `android`, and by hand): cross-checks `horizon-game` for aarch64 with the NDK at API 28, builds
  `libhorizon_android.so`, assembles the debug APK as `horizon-android-debug-apk`, and runs the
  host check and `horizon-client` tests.

The earlier fork [ProSteve123GH/horizon-android-old](https://github.com/ProSteve123GH/horizon-android-old)
is kept as the reference for what a full port needs. Nothing has run on a device yet.

## Where to go next

- [Android](../android.md): what is in place, the build commands and what remains.
- [The game runtime](game.md) and [Workspace](workspace.md): the crates and how they join.
- [Tooling](tooling.md): the Android workflow beside CI's other jobs.
- [Layers](../layers.md): the platform's boundary and what belongs there.

Sources: `docs/layers.md`, `docs/design-system.md`, `docs/android.md`, `docs/server.md`,
`docs/extras.md`, `docs/modding/src/introduction.md`, `launcher/README.md`, `launcher/Cargo.toml`,
`crates/horizon-platform/src/lib.rs`, `crates/horizon-theme/src/lib.rs`,
`crates/horizon-android/src/lib.rs`, `third_party/android-activity/PATCHES.md`,
`packaging/android/*`, `.github/workflows/android.yml`, and the `mods/` tree.
