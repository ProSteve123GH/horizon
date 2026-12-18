# The game runtime

What starts when a Horizon executable runs: the crates under it, the loop a window joins, the
server thread that owns the world, and how mods and resources arrive. Code locations:
[architecture](../architecture.md); a server's dimensions: [server-levels](../server-levels.md).

## The crate stack, bottom up

The game workspace (root `Cargo.toml`) is a set of libraries plus a few thin executables; a layer
may use the ones below it, never the ones above.

### Core and data

- **`horizon-core`** - the simulation primitives everything shares: Java-compatible `Random`s,
  `jmath` (HotSpot-exact `Math`), positions, noise, density, paletted storage, and `version.rs`
  (26.3, protocol 777, data version 5023).
- **`horizon-simd`**, **`horizon-guest-stack`** - portable SIMD (dispatched per CPU), kept in one
  crate so engine crates stay `#![forbid(unsafe_code)]`; guest thread-stack reservations and startup.
- **`horizon-world`** - vanilla world data with no gameplay loop: NBT, regions and chunks,
  `datafix/`, `worldgen/`, `level/` (server-side block behaviour, ticks, redstone), entity
  physics, items, effects, food and damage. Its root says: "This crate does not run gameplay."
- **`horizon-client-core`** - the client library's bottom layer: text, lang, SNBT, NBT paths,
  components, scoreboard, boss bars, game rules, block-entity NBT, registry tables.
- **`horizon-items`**, **`horizon-command`**, **`horizon-protocol`**, **`horizon-client-input`**,
  **`horizon-assets`** - block and item facts, components and enchantments; command parsing, selectors
  and the tree's network form; the 26.3 protocol (codecs, framing, encryption, packets); input
  and window options; resource decoding (models, baking, atlases) over a prepared `ResourceRoot`.

### The client library

- **`horizon-client-render`** - the client's world data, rendering and screens: chunks, meshing,
  light, streaming, `gfx`, HUD, menus and settings; nothing here reaches gameplay.
- **`horizon-client-lib`** - reusable client systems, `horizon-ctl`, probes and their tests; its
  sources are under `crates/horizon-client/` (root `src/client_lib.rs`) and it never depends on gameplay.

### The server side

- **`horizon-gameplay`** - vanilla's logical side, what the server jar holds (common code
  included), moving out of `horizon-client` module by module: dedicated server, LAN host,
  commands, mobs, boats, TNT, villagers and the rest.
- **`horizon-client-gameplay`** - the client-only half: what the client jar adds to that logical
  side (boat models, entity occlusion, particle culling, transient blocks...).
- **`horizon-server`** - the `horizon-server` command: settings in `server.toml`, the game run
  headless as the engine, and the files around it (init, backups, panel, MCP, updates).
  `horizon-server-launch` holds the shared configuration; `horizon-server-files` reads and
  writes `server.properties`, the EULA, ops/whitelist/bans and usercache.

### Gameplay and the game

- **`horizon-client`** - the gameplay library: `src/lib.rs` re-exports `horizon-client-lib` and
  adds `game` (`game.rs` + `game/`) and `entry`; `game.rs` is the playable loop (streaming world,
  20 ticks/s, interaction, inventory, HUD) and also the dedicated server (`--dedicated`).
- **`horizon-game`** - the game an executable starts: `GAME_IDENTITY`, the icon and launcher-page
  setters, `main()` and `main_with(args)`. It prepares startup through
  `horizon_client::entry::prepare_with_args` and hands it to `horizon_mod_host::main_with`.
- **`horizon-official`** - the official executable, shipped as `horizon-client`: registers
  Horizon's in-game parts through `horizon_platform::hooks`, then calls `horizon_game::main()`.

## The loop

A window is one `Game` (`game.rs`) driven by winit's event loop: `Game` implements
`ApplicationHandler`; `window_event` handles input, `about_to_wait` runs `idle`
(`game/runtime/window_handler.rs`). `fn tick` is the fixed simulation step, `fn render` a frame.

`fn tick` lets a client's window lead run first (`tick_client_lead`); a `remote` client then runs
`tick_remote` and returns. Only a logical server runs the authoritative level tick
(`tick_first_level`, then `tick_world` per level); a client with no connection ticks nothing.
`tick_world` is one level's authoritative tick: effects, entities, blocks, packets, regions.

Each `Game` has an `ExecutionRole` fixed at construction (`Client`, `IntegratedServer` or
`DedicatedServer`, `horizon-gameplay/src/execution_role.rs`); connecting changes `remote`, not
the role. Only a client owns presentation work, and a client never simulates a world itself.

`game.rs` keeps the core (`Game`, tick, render, input, world open/close); each `game/` file or
area folder adds an `impl Game<'_>` block for one feature. The module list is generated at build
time from `game/` by `horizon-game-discovery` (every area folder has a `.game-area` marker), so
adding a feature is adding a file, not editing a list.

## The server thread

Single player does not tick a world in the window. `game/world/integrated.rs` runs a second
`Game` (`serving`) on its own "Server thread", and the window joins it through memory as a
player, so a world tick never holds up a frame: "Every single-player world runs this way; LAN
guests and dedicated servers use the same server code."

The server keeps one level per dimension. `game/world/levels.rs` parks the dimensions not in
place and `mem::swap`s one into the `Game`'s fields (`enter_level`), so the tick code runs
unchanged, one level at a time. `tick_server` ticks each level with a player in it, in
Overworld, Nether, End order, and a guest's packets are read in its own level's pass
([server-levels.md](../server-levels.md)).

With `[regions]` on, a level's chunks, entities and players tick in regions on their own
threads, and the **global tick** (`game/runtime/global_tick.rs`) owns what belongs to the whole
level: time and clocks, weather, the border, game rules, the scoreboard, boss bars and command
storage. Regions read a snapshot each tick and send it messages; nothing waits on anything.

## Modding

Installed mods live beside the game: the game folder's `horizon-mods/` (`--game-dir` in the
[launch reference](../api/launch-reference.md)) and native package files from the executable's
adjacent `horizon-native-mods/` (`horizon-mod-package/src/packages.rs`). `horizon-mod-package` reads
them: content mods (`.hmod`: blocks, items, data and assets, no code), modpacks (`.hpack`), and
with `index` the mod registry's index.

Code mods are Rust crates written against `horizon-mod-api` (library `mod_api`), the one crate a
code mod depends on: hooks, hosts, handles and parts. The same API builds natively (the launcher
builds those) or to `mod.wasm` for the game's sandbox.

- `horizon-mod-runtime` is the engine-independent storage and registration machinery shared by
  the game and the API: attachments, registry slots, subscribers.
- `horizon-mod-wasm` is the runtime for wasm mods: it groups packages by their `[dependencies]`
  and refuses what cannot load, naming the reason for the Mods page.
- `horizon-mod-host` loads installed native mods above the engine; `horizon_game::main_with` hands startup to it.

## Resources

`--resources DIR` names the prepared 26.3 resources: `horizon-prepare`'s output. The default is
`resources` beside the executable when that folder holds `horizon-resources.json`, else
`.local/horizon-client/26.3` (`game/runtime/launch_options.rs`).

`horizon-resources.json` is the prepared folder's manifest. `Assets::load` reads it and refuses
resources whose `data_version` is not the pinned one (5023)
(`horizon-client-render/src/assets.rs`); its presence also decides whether the game writes
`horizon-data.bin` for faster later starts (`game/runtime/resource_load.rs`).

`horizon-prepare` builds the folder from the player's own Minecraft install: it imports the
pinned client jar, libraries and version JSON from the official launcher install, copies assets
and data, and runs the vanilla exporters (Java, calling Mojang's own code). The result is
`.local/horizon-client/<version>` with its manifest, "what the game's `--resources` and the
launcher read" (`crates/horizon-prepare/src/lib.rs`).

## Entry points

| Build | Entry | What it does |
| --- | --- | --- |
| `horizon-game` | `src/main.rs` -> `main()` / `main_with(args)` (`src/lib.rs`) | runs the game; `main_with` takes an argument list instead of the process's |
| the official game (`horizon-official`, shipped as `horizon-client`) | `main()` (`src/main.rs`) | registers Horizon's in-game parts, then calls `horizon_game::main()` |
| Android (`horizon-android`) | `android_main(app)` (`src/lib.rs`) | no command line: passes `--game-dir`, `--home` and `--resources` from the app's private folder to `horizon_game::main_with` |

All three reach the same startup: `horizon_client::entry::prepare_with_args` validates the launch, then `horizon_mod_host::main_with` loads mods and starts the engine.
