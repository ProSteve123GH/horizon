# Tooling, tests and CI

The machinery that checks a change: the Python tools in `tools/`, their tests in `tests/`, the saved benchmark
reports in `benchmarks/`, and the GitHub workflows in `.github/workflows/`. The code's own layout is in
[architecture.md](../architecture.md); what a harness proves and how parity work is merged is in
[parity-workflow.md](../parity-workflow.md).

Everything players run is Rust ([AGENTS.md](../../AGENTS.md)): the Python and Java under `tools/`, `tests/` and
`mods/` is developer machinery, run from a checkout beside the developer's own copy of the game, never shipped.

## The Python tools

`tools/` is one flat directory of scripts, grouped here by what they serve.

**The lab and the vanilla reference.** `lab.py` is the shared foundation: it imports the pinned Java Edition jars
from the user's own copy and decompiles them with Vineflower into `.local/`, and it holds the helpers the harnesses
share (free ports, offline UUIDs, VarInts, float bits, the scratch environment `game_env`). Around it,
`rea_vanilla.py` queries the shipped bytecode through REA, a headless JADX, for what text search misses (every
caller through lambdas and bridges, every overload); `vanilla_map.py` maps vanilla classes to the Horizon files and
harnesses that port them; `port_ledger.py` goes one level down, every vanilla method to the Rust functions that
port it and back, with the gaps ([port-ledger.md](../port-ledger.md)); `class_index.py` hashes a jar's classes for
version diffs and `version_port.py` drives a new release's port ([version-ports.md](../version-ports.md)), with the
`datafix_*` scripts owning the datafixer's mutable work root.

**The parity runner.** `parity.py` runs the harnesses in parallel and reruns only what a change can affect;
`parity_main.py` is main's batch run, verdict and bisect; `parity_plan.py` splits a selection over runners and
`parity_shard.py` gives a sharded harness its share; `parity_shim.py` reuses a vanilla oracle's results and
`parity_reach.py` narrows a change to the harnesses whose probes can reach it; `parity_differences.py` scores the
excuses registry in `tools/differences/`, and `tools/parity_hosts.json` lists the machines and what each cannot run.
`vanilla_coverage.py` measures how much of vanilla the harnesses execute and `generated_checklist.py` turns a
coverage report into a worklist. Around the runner, `gate.py` is the integration check and `supervise.py` manages
parallel parity worktrees and merges them.

**The harnesses.** Each `test_<name>_parity.py` is a standalone script, runnable by hand and by `parity.py`, that
compares one area with vanilla; `oracle_harness.py` and `harness_args.py` are shared scaffolding, and the
`*_corpus.py`, `*_fixture.py` and JSON files beside them are inputs a harness feeds both engines.

**End-to-end and interactive drivers.** The `server_*_e2e.py`, `mod_*_e2e.py`, `splitscreen*_e2e.py`, `lan_e2e.py`,
`anticheat_e2e.py` and `agent_control_e2e.py` scripts start real games on scratch homes and drive them through
`horizon-ctl`, a control socket or a LAN connection ([horizon-ctl-commands.md](../horizon-ctl-commands.md)).
`remote.sh` runs one command on playhorizon at the worktree's pushed commit and streams its output back.

**Checking tools.** `check_*.py` are the repository's own lints, each failing a change that breaks its rule:
`check_public_tree.py` (no Mojang files, even after `git add -f`), `check_layers.py` (the engine/platform/Horizon
boundary, [layers.md](../layers.md)), `check_imports.py` (a release binary's loader and libraries),
`check_mod_api_unchanged.py` and `check_mod_api_wire.py` (the mod API surface), `check_security_review.py`,
`check_cpu_baseline.py`, `check_glibc.py`, `check_pe_arch.py`, `check_rename_prose.py` and their siblings.

**Release, packaging and translations.** `release_train.py` decides when a Nightly or launcher release goes out and
writes its notes; `port_report.py` turns a version diff into ranked work items and `port_publish.py` files them as
GitHub issues; `prebuilt_game.py` builds the mod SDK and `package_native_client.py` packages a client for one of your
own machines; `crowdin_import.py` writes Crowdin's export into the lang files and the review record, while
`l10n_merge_guard.py` and `lang_coverage.py` check what the sync would merge and how much is translated.

**Generators and one-shot refactors.** `generate_*.py`, `gen_version_consts.py`, `regenerate_registry_id_adapters.py`
and `capture_wire_enum_layouts.py` write checked-in Rust or data from vanilla's reports and generated tables;
`split_*.py`, `rename_crate.py` and `move_game_modules.py` are one-shot moves and renames that leave a verifiable
diff.

**CI helpers.** `tools/ci/` holds what the workflows call: change selection (`rust_changes.py`), build folders and
caches (`build_folder.sh`, `source_mtimes.py`, `sealed-cache.sh`), runner setup (`runner-env.sh`, `linux-runner.sh`,
`checks-runners.sh`), the vanilla data (`vanilla-data.sh`, `fetch-vanilla-data.sh`), test running (`ignored_tests.py`,
`rust_tests.py`, `unittest_parallel.py`), the Nightly and release scripts (`nightly.py`, `sign_release.sh`,
`new_release_key.sh`) and the bots' commands (`claim_command.py`, `merge_command.py`, `triage_command.py`).

## The parity harness system

A harness is a trio: a `tools/test_<name>_parity.py` script, a Java oracle under
`mods/horizon/src/test/java/dev/horizonlab/parity/` compiled against the pinned client jar, and a Rust probe or
fixture, either a crate example (`crates/<crate>/examples/<name>_{probe,fixture}.rs`, run through the per-crate
`world_probe`/`client_probe`) or a game binary started with a fixture environment variable. The vanilla data it
compares against lives in the gitignored `.local/` (`.local/minecraft/<version>/` for the jars and decompiled sources,
`.local/horizon-client/<version>/` for the prepared resources), built from the developer's own copy of the game and
never committed or downloaded by the tools. `tools/parity.py` runs each harness unmodified under a tracer that
records every file it depended on (its Python modules, its oracle and the Java sources javac pulled in, the Rust
sources of the probes it executed from Cargo's dep-info), so a pass stands until one of those, the pinned vanilla
artifacts or the toolchains change; `--changed <base>` keeps only the harnesses whose recorded inputs changed since
the merge base, `tools/parity_reach.py` narrowing each probe's Rust sources to what its items can reach, and a shared
pass cache lets a harness whose inputs match a pass from any worktree count it without running.

## xtask

`xtask` is the workspace's own task crate (`cargo run -p xtask -- TASK`): packaging a playable folder or a server folder,
theme tokens and icons, the mixins tool, the mod API and the perf Wasm bundle, as ordinary Rust in the main workspace.

## Tests and benchmarks

`tests/` holds the Python unit tests of the tools themselves (what `verify`'s Python step runs as `unittest discover
-s tests`), with the Java fixtures and fixture support they need. `benchmarks/` holds saved benchmark reports rather
than code: `benchmarks/perf/*.json` are the versioned JSON the game, the launcher and `tools/perf_bench.py` write
([benchmark-report.md](../benchmark-report.md)), beside dated Markdown and JSON comparisons of server and client runs.

## Continuous integration

`.github/workflows/` holds the workflows, grouped by purpose:

| Purpose | Workflows | What runs |
|---|---|---|
| Pull request checks and parity | `ci.yml`, `parity.yml`, `run-parity.yml`, `parity-main.yml`, `parity-hosted.yml`, `parity-fuzz.yml`, `nightly.yml`, `testbox.yml` | `checks` (the `verify` parts, and the pull request's parity job through `parity.yml`), main's batch parity, the advisory hosted parity, the scenario fuzzer, the nightly audit, a maintainer's Testbox session |
| Game build, Nightly and releases | `release.yml`, `nightly-build.yml`, `game-build.yml`, `nightly-command.yml`, `prebuilt-game.yml`, `prebuilt-game-build.yml`, `sdk-publish.yml`, `wasm-std-hosts.yml` | the release train's decision, the Nightly's build, sign and publish, the SDK's hosted builders and publication, every platform's game build, the `/nightly` command, the wasm std library's host comparison |
| Launcher | `launcher.yml` | the launcher's builds on four platforms and its own releases |
| Component workspaces and mods | `mod-registry.yml`, `telemetry-server.yml`, `perf-wasm.yml`, `pack-bench.yml`, `cargo-horizon-mod.yml` | the mod registry's and telemetry server's tests (each its own workspace), the perf Wasm reader, the pack-load benchmark, the mod tooling |
| Bots and housekeeping | `pr-labels.yml`, `claim-command.yml`, `triage-command.yml`, `merge-command.yml`, `nightly-command.yml`, `cancel-on-close.yml`, `needs-info.yml`, `stale-prs.yml`, `overlap-note.yml`, `runner-watch.yml`, `mojang-republish.yml`, `crowdin.yml`, `l10n-paths.yml` | labels, `/claim`, triage, merge and `/nightly` commands, cancelling a closed pull request's runs, closing stale and `needs-info` issues, overlap notes, the offline-runner issue, Mojang republish alerts, the translation sync and its path check |
| Android | `android.yml` | the Android cross-check and host build (below) |

Runners come in three kinds ([ci-runners.md](../ci-runners.md)): GitHub's own hosted runners, kept for
everything that holds a secret or a writing token, for release builds and for the platform-specific lint and Windows
jobs; Blacksmith's faster hosted runners (blacksmith.sh sponsors the minutes), which run most pull request work
outside GitHub's 20-job pool; and the project's own self-hosted runners, the CI VPS's `horizon-checks`, playhorizon's
`horizon-light` for the bots, z2-mini's `horizon-parity-main` for main's parity, and the `horizon-game` label for
parity, which no current runner advertises. The repository variable `SELF_HOSTED_CI` decides which pool the bots and
checks take (`all`, `light`, `off` or unset). Secrets reach only specific jobs, by name: the release signing key lives
in the protected `release` environment and only a signing job sees it, and the vanilla data's deploy key and
passphrase reach only the fetch step (and the sealing steps) of the jobs that need the data, on runners that keep a
fork's code away from it. `tests/test_ci_runners.py` pins these rules.

## The Android workflow

`.github/workflows/android.yml` is this branch's own workflow, separate from `checks` because the Android
cross-check needs the NDK and the Android SDK: it runs on pushes and pull requests to `android`, and by hand. It has
three jobs, all on GitHub's `ubuntu-24.04`:

- **`check (aarch64-linux-android)`** configures the NDK toolchain (API level 28, the level the port targets), runs
  `cargo check` of `horizon-game` for `aarch64-linux-android` with audio on and controllers off
  (`--no-default-features --features audio`), and builds the Android entry library `horizon-android`
  (`libhorizon_android.so`). It copies the library into `packaging/android/jniLibs/arm64-v8a/`, installs JDK 17,
  Gradle 8.14, the `android-36` platform and build-tools 35.0.0, and assembles the debug APK with
  `gradle --project-dir packaging/android assembleDebug`, uploaded as the `horizon-android-debug-apk` artifact
  (kept 3 days).
- **`host check`** builds the same tree for the host: `cargo check -p horizon-game --all-targets`, after installing
  the ALSA and udev headers the client links against.
- **`host tests (horizon-client)`** runs `cargo test -p horizon-client --lib` on the host, with a 16 MiB stack and
  4 build jobs.

The Android pieces are cfg-gated, so the cross-check alone would never compile the desktop side: the two host jobs
are what catch a change that breaks it. Nothing here runs the APK on a device yet.

## Running the checks locally

From a checkout with the toolchain installed:

```sh
python3 tools/pr_ready.py                      # the pre-review self-check, one block for the pull request
python3 tools/check_public_tree.py             # no Mojang files tracked
python3 tools/check_layers.py                  # the layer boundary (--base origin/main: no new exceptions)
python3 tools/parity.py --changed origin/main  # the vanilla harnesses a branch can affect (needs the vanilla data)
```

`tools/pr_ready.py` decides from the branch's changed files what to run: rustfmt, clippy with warnings denied as
`verify` runs it, the touched crates' tests, the launcher when CI's launcher job would run, the Python tests, the
public-tree check and the affected harnesses (`--harnesses` runs them even where CI would leave them to
`parity-main`). `tools/gate.py` runs the same checks plus the changed harnesses for an integration branch, and
`tools/parity.py --list` shows what would run before running it.

## Where this page comes from

The docstrings of `tools/lab.py`, `tools/parity.py`, `tools/pr_ready.py`, `tools/port_ledger.py`,
`tools/rea_vanilla.py`, `tools/gate.py` and `tools/parity_main.py`; [parity-workflow.md](../parity-workflow.md),
[ci-runners.md](../ci-runners.md), [release-flow.md](../release-flow.md) and [port-ledger.md](../port-ledger.md);
and the workflow files themselves, `.github/workflows/ci.yml` and `.github/workflows/android.yml`.
