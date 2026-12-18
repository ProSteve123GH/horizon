# Workspace

Horizon is Minecraft: Java Edition 26.3 rewritten in Rust on wgpu, and vanilla is the specification it is measured
against. This repository holds the game, the launcher, and the tools, tests and docs that build, check and release
them ([README.md](../../README.md), [CONTRIBUTING.md](../../CONTRIBUTING.md)). This page describes the workspace
itself: what the root `Cargo.toml` includes and excludes, the three layers, the crate groups, naming, the Rust
version, lints, and how a new crate joins.

## The root workspace

The game workspace is the `Cargo.toml` at the repository root, with `resolver = "2"`. Its `members` list is
explicit: each crate is named by path, mostly under `crates/`, plus `docs/modding/examples`, the nested packages
`crates/horizon-mod-api-gen/dispatch-tests` and `crates/horizon-mod-wasm/wire-loopback`, and `xtask`.

`exclude` keeps out of it:

| Path | Why it is outside |
|---|---|
| `launcher` | The GPUI launcher is its own workspace (`[workspace]` in `launcher/Cargo.toml`), edition 2021, version 0.2.0. |
| `crates/horizon-mod-registry` | Separate workspace and a Horizon-layer service (the mod registry). |
| `crates/horizon-telemetry-server` | Separate workspace and a Horizon-layer service (the telemetry ingest server). |
| `third_party/wgpu-hal`, `third_party/naga`, `third_party/libmimalloc-sys`, `third_party/android-activity` | Vendored third-party crates wired in through `[patch.crates-io]`, each with its own manifest and fixes listed in that section of the root manifest. |

The exact list is one line of the root manifest:

```toml
exclude = ["crates/horizon-telemetry-server", "launcher", "crates/horizon-mod-registry", "third_party/wgpu-hal", "third_party/naga", "third_party/libmimalloc-sys", "third_party/android-activity", "tools/fixtures/paper-trace-mod"]
```

`tools/fixtures/paper-trace-mod` is a test fixture, not a shipped crate. Test fixtures also declare an empty
`[workspace]` in their manifest (for example `tests/view-center-mod/Cargo.toml` and the fixtures under
`crates/horizon-mod-wasm/tests/`), which keeps cargo from attaching them to the root workspace.

`tools/layers.json` lists four workspaces for the layer check: the game (`Cargo.toml`), `launcher/Cargo.toml`,
`crates/horizon-mod-registry/Cargo.toml` and `crates/horizon-telemetry-server/Cargo.toml`
([layers.md](../layers.md)).

`[workspace.package]` shares the settings every member can inherit: `edition = "2024"`,
`license = "LGPL-3.0-or-later"` and `rust-version = "1.95"`. It does not share the version: each crate sets its own
(`0.1.0` for most, for example `horizon-core` and `horizon-game`; `0.2.0` for the launcher). Members inherit with
lines such as `edition.workspace = true`, `license.workspace = true` and `rust-version.workspace = true`, though a
crate may state a value itself instead (`crates/horizon-addresses/Cargo.toml` sets `edition = "2024"` directly).

## The three layers

Horizon is three layers ([layers.md](../layers.md)):

| Layer | May depend on | Holds |
|---|---|---|
| engine | engine | Vanilla's game and data: gameplay, world generation, block behaviour, mobs, items, commands, the protocol, rendering, sound, vanilla's screens, saves, the integrated and dedicated servers, and the extension points the platform plugs into. |
| platform | engine, platform | What makes vanilla easier to change, port and run: the mod API and mod formats, the native mod host, shader and pack formats beyond vanilla, HDR, controllers, splitscreen, replays, the HUD and page APIs, agent control, the dedicated server's anticheat and chat filter, native chunk encoding, modpack porting, design tokens. |
| Horizon | platform, Horizon | Horizon's own product and extras: cosmetics, Friends and its relay, telemetry, sponsors, official servers, the launcher, the server supervisor, and every built-in address of an outside service vanilla doesn't contact. |
| tool | anything; no shipped crate depends on a tool | Developer tools: harnesses, repo tasks, benchmark and fixture packages. |

The rules CI enforces are the dependency direction: the engine never depends on the platform or on Horizon, the
platform never depends on Horizon, and **the Horizon layer never depends on the engine** so it can build from its
own repository. `python3 tools/check_layers.py` reads `cargo metadata` for the four workspaces and
`tools/layers.json`, which gives every crate its layer; it runs in CI's `verify` job and in
`python3 tools/pr_ready.py`. A new crate needs its layer in `tools/layers.json` in the same pull request.

## Crate groups

The workspace has well over eighty members. These groups are a reading aid, not the layer rule: a group can span
layers (modding and server crates sit in engine, platform, Horizon and tool), and `tools/layers.json` remains the
source for any single crate's layer.

| Group | Representative crates | What it covers |
|---|---|---|
| engine | `horizon-client`, `horizon-client-lib`, `horizon-client-render`, `horizon-world`, `horizon-core`, `horizon-protocol`, `horizon-items`, `horizon-command`, `horizon-assets`, `horizon-simd` | Vanilla's game, data and rules: gameplay, world generation, block behaviour, mobs, items, commands, the protocol, rendering, sound, saves, servers, and the simulation primitives (Java Randoms, `jmath`, portable SIMD). |
| platform | `horizon-platform`, `horizon-hooks`, `horizon-game`, `horizon-shader-api`, `horizon-shaders`, `horizon-optifine`, `horizon-polytone`, `horizon-hdr`, `horizon-dualsense`, `horizon-anticheat`, `horizon-chat-filter`, `horizon-mcp`, `horizon-theme`, `horizon-chunk-codec`, `horizon-chunk-store`, `horizon-chunk-native`, `horizon-port-pack` | The public API that mods, ports and the Horizon layer build on: hooks and registries, pack and shader formats, HDR metadata, controllers, server-side anticheat and chat filter, chunk encodings, agent control, design tokens, modpack porting. |
| Horizon | `horizon-official`, `horizon-addresses`, `horizon-cosmetics`, `horizon-friends`, `horizon-relay`, `horizon-telemetry`, `horizon-heartbeat`, `horizon-name-tag`, `horizon-pregen`, `horizon-perf-share`, `horizon-release-sign`, `horizon-server` | Horizon's own in-game parts and product: the official executable that registers them, the built-in address list, cosmetics, Play with Friends and its relay, telemetry and the "I'm playing" ping, extras plugins, Open and Share for captures, signed releases, and the dedicated-server supervisor. |
| modding | `horizon-mod-api`, `horizon-mod-host`, `horizon-mod-vocab`, `horizon-mod-runtime`, `horizon-mod-api-gen`, `horizon-mod-package`, `horizon-mod-wasm`, `cargo-horizon-mod` | The mod system: the API a code mod depends on (`horizon-mod-api`, library `mod_api`), the host that loads native mods, the engine-owned vocabulary and dispatch, the content-mod package formats (`.hmod`, `.hpack`), the wasm runtime, and the `cargo horizon-mod` author tool. |
| server | `horizon-server`, `horizon-server-launch`, `horizon-server-files`, `horizon-anticheat`, `horizon-antidupe`, `horizon-chat-filter`, `horizon-mcp` | The dedicated server: the game runs `horizon-client --dedicated` ([architecture.md](../architecture.md)), `horizon-server` supervises it headless from `server.toml`, `horizon-server-launch` shares install and launch configuration, `horizon-server-files` reads `server.properties`, the eula, ops, whitelist, bans and usercache, and the anticheat, anti-dupe ledger, chat filter and MCP serve the same deployments. |
| tooling | `xtask`, `horizon-bots`, `horizon-perf`, `horizon-port-pack-cli`, `horizon-mod-api-gen-tests`, `horizon-mod-wasm-wire-loopback`, `horizon-modding-examples` | Developer tools no player runs: repository tasks (`cargo xtask`), load-test bots, the `.hzperf` capture reader, the modpack-porting command, generated mod API dispatch contract tests, wasm wire loopback tests, and the snippets the modding book includes. |

Two more packages live outside the root workspace but belong to the project: `crates/horizon-mod-registry` (the
registry service) and `crates/horizon-telemetry-server` (telemetry ingest), both Horizon-layer. On this branch,
`crates/horizon-android` is the Android NativeActivity `cdylib` member ([android.md](../android.md)).

## Naming

- Crate folders are `crates/<package name>`, and package names are kebab-case: `horizon-world`,
  `horizon-client-render`, `horizon-mod-package`. `xtask` is the one member without the prefix; it holds
  repository tasks. `cargo-horizon-mod` follows cargo's subcommand convention and is invoked as
  `cargo horizon-mod` ([architecture.md](../architecture.md)).
- A package's Rust library is named after it with `_` (`horizon-world` → `horizon_world`) unless the manifest
  overrides it. Where an older name is part of an API, it is kept: `horizon-mod-api` builds the library `mod_api`
  (`[lib] name = "mod_api"`), and engine crates import `horizon-mod-vocab` under the same `mod_api` name
  ([layers.md](../layers.md)).
- Binaries name what they run: `horizon-client` (the game), `horizon-official` (the official executable, shipped as
  `horizon-client`), `horizon-engine` (the dedicated server build, the game without sound or controllers),
  `horizon-server` (the supervisor), `horizon-ctl` (agent control), `horizon-launcher`, `horizon-prepare`.
- Third-party code Horizon patches lives in `third_party/<crate>` and is referenced from `[patch.crates-io]`.
- Test-only packages say so: `horizon-mod-api-gen/dispatch-tests`, `horizon-mod-wasm/wire-loopback`,
  `horizon-mod-dimension-game`, `horizon-hot-paths-game`.

## Rust version and toolchain

- **Edition:** 2024 for the game workspace (`[workspace.package] edition = "2024"`); the launcher is its own
  workspace and stays on edition 2021.
- **Minimum Rust version:** 1.95 (`rust-version = "1.95"` in `[workspace.package]`, inherited as
  `rust-version.workspace = true`). The modding docs tell authors "Rust 1.95 or newer"
  (`docs/modding/src/start/first-content-mod.md`).
- **Toolchain:** stable Rust ([CONTRIBUTING.md](../../CONTRIBUTING.md), "Prerequisites: Rust (stable)"). The
  repository pins no toolchain: there is no `rust-toolchain.toml` or `rust-toolchain` file, so the installed
  stable toolchain is used.
- **`.cargo/config.toml`** sets `RUSTC_BOOTSTRAP = "1"` and `rustflags = ["-Zthreads=8"]`, which turns on rustc's
  parallel front end for the large crates; the flag is unstable, hence the bootstrap variable. It also defines two
  aliases: `cargo xtask` (runs the `xtask` package) and `cargo dev`
  (`build --locked --profile fast -p horizon-game -p horizon-prepare`).
- **Profiles:** `dev` keeps line tables only (`debug = "line-tables-only"`), `test` drops debuginfo (`debug = 0`,
  except `horizon-client-render`, which keeps line tables for its crash-report tests), `release` uses thin LTO with
  `codegen-units = 1`, and `fast` inherits release with LTO off, 16 codegen units and incremental builds for quick
  links.

## Lints

- The workspace allows four Clippy lints for ports that mirror vanilla one to one
  (`[workspace.lints.clippy]`): `too_many_arguments`, `type_complexity`, `needless_range_loop` and
  `large_enum_variant`. Members opt in with `[lints] workspace = true`.
- `clippy.toml` bans methods that bypass a named path: `HeldKeys::contains` (ask by `Action` instead) and the
  `SceneCollisions`/`EntityCollisions` resolve methods (go through `horizon_client::move_gate`).
- CI and `tools/pr_ready.py` run Clippy with warnings denied (AGENTS.md: "clippy -D warnings").

## How a crate joins the workspace

1. Create the package under `crates/horizon-<name>/` (or wherever the groups above put it) with its own
   `Cargo.toml`.
2. Inherit the shared settings: `edition.workspace = true`, `license.workspace = true`,
   `rust-version.workspace = true`, and add `[lints] workspace = true`.
3. Add its path to `members` in the root `Cargo.toml`. If it must be a separate workspace, add it to `exclude`
   instead and give its manifest a `[workspace]` table.
4. Give it a layer in `tools/layers.json` in the same pull request ([layers.md](../layers.md), "Where a new
   feature goes"). If it is a new separate workspace, add it to that file's `workspaces` list too.
5. If it is Horizon-layer code that runs in the game, keep it behind the `horizon-extras` feature
   ([forking.md](../forking.md)), and put any built-in service address in `horizon-addresses`.
6. Run `python3 tools/check_layers.py` (and `tools/pr_ready.py` before the pull request).

## Where to go next

- [Architecture](../architecture.md): where each subsystem lives and which harness checks it.
- [Layers](../layers.md): the full dependency rule, registries, addresses and the split plan.
- The rest of this series: [game](game.md), [tooling](tooling.md), [platforms](platforms.md).
- [AGENTS.md](../../AGENTS.md) and [CONTRIBUTING.md](../../CONTRIBUTING.md): the rules and the workflow.

Sources: `Cargo.toml`, `docs/architecture.md`, `docs/layers.md`, `docs/android.md`, `AGENTS.md`,
`CONTRIBUTING.md`, `README.md`, `clippy.toml`, `.cargo/config.toml`, `tools/layers.json`, and the manifests of
`horizon-core`, `horizon-game`, `horizon-official`, `horizon-mod-api`, `horizon-client-lib`, `horizon-server`,
`horizon-addresses`, `xtask` and the launcher.
