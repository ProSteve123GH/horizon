# Horizon project guide

Horizon is Minecraft: Java Edition 26.3 rewritten in Rust on wgpu, and vanilla is the specification: it plays
exactly like vanilla first, then improves where players gain (speed, memory, loading). The game and its crates live
in the root Cargo workspace; the launcher, the mod registry and the telemetry server are separate workspaces. This
guide gathers the pages that describe the project's own shape, so a reader new to the repository has one place to
start: the workspace, the game, the tooling around it, and the platforms it builds for. It sits beside
[Architecture](docs/architecture.md), which maps features to files and checks.

## The series

- [Workspace](docs/project/workspace.md): the root `Cargo.toml`, members and exclusions, the three layers, crate
  groups, naming, the Rust version, lints, and how a crate joins the workspace.
- [Game](docs/project/game.md): the game itself.
- [Tooling](docs/project/tooling.md): the tools and scripts around the game.
- [Platforms](docs/project/platforms.md): the platforms Horizon builds for.

The other three pages are written by other agents in parallel with this file; they belong to the same series and
may not exist yet.

## Existing docs worth reading first

- [Architecture](docs/architecture.md): where each subsystem lives and which harness checks it.
- [Layers](docs/layers.md): the engine, platform and Horizon dependency boundary.
- [Horizon on Android](docs/android.md): the state of the Android port on this branch.
