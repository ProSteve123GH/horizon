# Agent orchestration

How the AI agents on Horizon organise a unit of work: who does what, how a change reaches CI,
and what must be true before it is pushed. Only the checks named here
(`tools/check_public_tree.py`, `tools/check_layers.py`, `tools/pr_ready.py`) exist as code;
[AGENTS.md](../../AGENTS.md) remains the rules.

## Roles

| Role | Owns | Edits files | Reports |
|---|---|---|---|
| Orchestrator | Planning, decomposition, commits and pushes; the branch | No, never code | The batch and its CI result |
| Architect | A read-only plan: where the change goes, which files, what can break | No | The brief |
| Code-worker | One unit's implementation | Code | The diff and the commands it ran |
| Debugger | The root cause of one failure | Code (minimal fix) | Cause, evidence, fix |
| Tester | Tests for a unit | Tests | Commands run and their output |
| Code-reviewer | A read-only review of a diff against its brief | No | Findings with file:line |
| Docs-writer | Documentation | Markdown/MDX, `docs/` | Files changed and claims verified |

The orchestrator alone commits and pushes; workers leave their changes in the tree and report,
so one place decides what enters a commit.

## One unit, end to end

```
brief ─► implement ─► local verify ─► logic review ─► fixes ─► push ─► CI ─► triage
  │          │             │              │             │        │       │       │
architect  worker      tester/worker  reviewer       worker  orchestr. android  orchestr.
(brief)    (edits)     (runs checks)  (read-only)    (fixes) (commit)  workflow (decides)
```

1. **Brief.** The architect writes the scope (what changes and what must not), the files or
   crates it may touch, and acceptance criteria a command can check. No checkable criteria, no unit.
2. **Implement.** The code-worker reads the brief, the code and the existing docs first, keeps
   the diff inside the brief's files, and reports the commands it ran, not just their conclusion.
3. **Local verification.** What this container can check:
   - **Rust:** `cargo check -p <crate>` while editing, then `cargo test -p <crate>` for the small
     crates touched; the full workspace and game binaries are not built here
     ([AGENTS.md](../../AGENTS.md), "Compile cheaply").
   - **Python:** the tool's unittest suite (`python3 -m unittest ...`) for a change under `tools/`.
   - **Parses:** syntax-only checks when a full build is out of reach: `rustc -Zunpretty=ast-tree
     <file>` (`.cargo/config.toml` sets `RUSTC_BOOTSTRAP = "1"`) and YAML, TOML or XML parses for data.

   Only CI checks the full game build (`horizon-game`, `horizon-client`), the Kotlin/Compose
   Android launcher (`:app`, `:designsystem`) and the Android cross-compilation.
   [Android](../android.md) puts it plainly: "The `android` workflow on the fork is the only check."
4. **Logic review.** The code-reviewer reads the diff against the brief, not the worker's summary,
   and reports findings with file:line and a reason. It is read-only: it does not fix them.
5. **Fixes.** The worker, or the debugger when the cause is unknown, applies accepted findings,
   reruns the verification that covers them, and reports what changed.
6. **Push, CI and triage.** The orchestrator commits a finished batch once and pushes it, spending
   one CI round. A failure the batch caused goes back to the debugger; an unrelated one is noted
   in the pull request and the batch moves on ([AGENTS.md](../../AGENTS.md), "Unrelated CI failures").

## Decomposition and parallelism

- Split by file first: units on **independent files** may run side by side.
- Units on the **same file** run in sequence, even when they edit different functions: two
  writers in one file overwrite each other.
- A unit that needs another's decision (an API shape, a shared type) is a dependency, not a
  parallel task.
- Finish a **batch**, then push it: one CI round covers several units. Never push a mix of
  unrelated units, and never push a unit whose tests have not run.

## What a report is worth

A subagent's report is a claim to verify, never a result: read the diff, rerun the command, or
open the file at the cited line before accepting it.

- A test counts only if it actually ran; "tests pass", "should work" and an unrun command are not
  results. The report names the command and quotes its output.
- A claim about behaviour needs file:line evidence; without it, mark it **UNVERIFIED**.
- A failed tool call is reported with its error, not replaced by a guess.

## The no-mistake checklist before a push

- [ ] Only this batch's files are staged; no uncommitted mix of units in the tree.
- [ ] `python3 tools/check_public_tree.py` passes: no Mojang files and no `.local/`.
- [ ] `python3 tools/check_layers.py` passes when a crate or dependency changed.
- [ ] Every test in the report was run, and its output is quoted.
- [ ] Agent posts follow AGENTS.md: `🤖 Agent:` at the start, a PR body ending with
      `🤖 Agent: <Model> via <Tool>: <what it did>.`, no agent `Co-Authored-By:` or `Generated with` line.

## Adding a role or a gate

A role is a boundary, not a title: write down what it may edit, what it must report and what it
never touches, then add it to the roles table and to the pipeline where it acts. A gate is a
check with a command and a pass condition; add it here and, if it can fail for the right reason,
to `tools/pr_ready.py` or CI. A gate nobody runs is documentation.

## Limits

- **One branch.** Every unit lands on `android`; parallel work is parallel in the tree, serialized
  at the push.
- **CI is the only full compile check.** Local work is per-crate; the whole game, the launcher and
  the Android target compile only in the `android` workflow.
- **No device.** The APK is assembled, never run on hardware: nothing has run on a device yet
  ([Android](../android.md)).

Sources: `AGENTS.md`, `docs/project/workspace.md`, `docs/android.md`, `packaging/android/settings.gradle`.
