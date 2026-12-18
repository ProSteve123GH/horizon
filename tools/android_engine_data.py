#!/usr/bin/env python3
"""Bake the Android installer's engine data (engine-data.zip) from public Mojang downloads.

The phone downloads the client jar and the assets itself; this bakes once, in CI, what needs a
JVM: the exporters' output and the manifest, into the APK asset the launcher unpacks.

    android_engine_data.py --java-home /path/to/jdk-25
    android_engine_data.py --bundle-only      # repack an already prepared folder
    android_engine_data.py --check           # verify the existing zip

A run downloads the pinned version's client jar, server jar, asset index, asset objects and
Linux libraries from Mojang's public servers into the official launcher layout under
--minecraft-dir (only files that are missing or fail their checksum are downloaded again),
prepares the resources with the workspace preparer into --prepared, and packs the engine data
and research-lock.json into the --engine-data zip. Preparation is skipped when the prepared
folder's horizon-prepare.json names this checkout's OUTPUT_VERSION and a stamp beside it
records the same research lock.
"""
import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
from pathlib import Path, PurePosixPath
import re
import subprocess
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
LOCK = ROOT / "research-lock.json"

_saved_path = sys.path[:]
sys.path.insert(0, str(Path(__file__).resolve().parent))
import lab  # noqa: E402
sys.path[:] = _saved_path

MANIFEST_URL = "https://piston-meta.mojang.com/v1/packages/{sha1}/{version}.json"
OBJECTS_URL = "https://resources.download.minecraft.net"

# The same timestamp for every member (the earliest a ZIP holds): the same inputs give the same
# bytes, so the CI cache sees an unchanged artifact.
FIXED_TIME = (1980, 1, 1, 0, 0, 0)

# What the prepared folder's engine data leaves out: the asset index and the asset store, which
# the phone downloads itself. Every other top-level file goes in, and so do these folders.
SKIPPED = {"asset-index.json", "assets"}
FOLDERS = ("worldgen", "biome-parameters")

# The manifest and the preparer's stamp the installer needs at the zip's root.
REQUIRED = ("horizon-resources.json", "horizon-prepare.json")

# The one-line declaration in crates/horizon-prepare/src/lib.rs, which says tools read it.
OUTPUT_VERSION = re.compile(r"pub const OUTPUT_VERSION: u32 = (\d+);")

# The asset store is thousands of small files: download a few at a time.
DOWNLOAD_WORKERS = 8


def library_allowed(library):
    """The launcher's rules on Linux: the last matching rule decides, and no rules means allowed.

    Only os.name is read: the exporters run on the CI runner, and the classpath needs what
    Linux allows (arch-specific natives are chosen by name, not by rules)."""
    allowed = not library.get("rules")
    for rule in library.get("rules", []):
        name = rule.get("os", {}).get("name")
        if name is not None and name != "linux":
            continue
        allowed = rule.get("action") == "allow"
    return allowed


def linux_libraries(libraries):
    """(path, url, sha1) for every library Linux runs with, in the manifest's order."""
    selected = []
    for library in libraries:
        artifact = library.get("downloads", {}).get("artifact")
        if artifact is None or not library_allowed(library):
            continue
        path = PurePosixPath(artifact["path"])
        if path.is_absolute() or ".." in path.parts or "\\" in artifact["path"]:
            raise ValueError(f"Unsafe library path: {artifact['path']}")
        url = artifact.get("url")
        if not url:
            base = library.get("url", "https://libraries.minecraft.net").rstrip("/")
            url = f"{base}/{path}"
        selected.append((str(path), url, artifact["sha1"]))
    return selected


def download_files(files):
    """Downloads (url, path, sha1) files, a few at a time; lab.download keeps a verified copy."""
    def one(item):
        url, path, checksum = item
        lab.download(url, path, checksum)

    # One task per destination: an asset hash can be listed under several names.
    unique = {str(path): (url, path, checksum) for url, path, checksum in files}
    with ThreadPoolExecutor(max_workers=DOWNLOAD_WORKERS) as pool:
        list(pool.map(one, unique.values()))


def download_game(version, minecraft, lock):
    """Downloads the pinned game files into the official layout under `minecraft`."""
    game = lock["minecraft"]
    if version != game["version"]:
        raise ValueError(f"research-lock.json pins {game['version']}, not {version}")
    versions = minecraft / "versions" / version
    manifest_path = versions / f"{version}.json"
    lab.download(MANIFEST_URL.format(sha1=game["manifest_sha1"], version=version),
                 manifest_path, game["manifest_sha1"])
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    files = []
    for side, name in (("client", f"{version}.jar"), ("server", "server.jar")):
        artifact = manifest["downloads"][side]
        if artifact["sha1"] != game[f"{side}_sha1"]:
            raise ValueError(f"The {side} jar in {version}.json is not the pinned one: "
                             "Mojang may have republished it")
        files.append((artifact["url"], versions / name, artifact["sha1"]))
    index = manifest["assetIndex"]
    index_path = minecraft / "assets" / "indexes" / f"{index['id']}.json"
    lab.download(index["url"], index_path, index["sha1"])
    if index["sha1"] not in game.get("accepted_asset_index_sha1", []):
        print(f"{index['id']}.json (sha1 {index['sha1']}) is an asset index Horizon does not know yet; "
              "every asset object is still checked against its own SHA-1", file=sys.stderr)
    for path, url, checksum in linux_libraries(manifest.get("libraries", [])):
        files.append((url, minecraft / "libraries" / path, checksum))
    objects = json.loads(index_path.read_text(encoding="utf-8"))["objects"]
    for value in objects.values():
        checksum = value["hash"]
        relative = f"{checksum[:2]}/{checksum}"
        files.append((f"{OBJECTS_URL}/{relative}", minecraft / "assets" / "objects" / relative, checksum))
    print(f"Downloading Minecraft {version}: {len(files)} files", flush=True)
    download_files(files)


def output_version():
    """The preparer's OUTPUT_VERSION, from its one-line declaration in lib.rs."""
    text = (ROOT / "crates/horizon-prepare/src/lib.rs").read_text(encoding="utf-8")
    match = OUTPUT_VERSION.search(text)
    if not match:
        raise ValueError("crates/horizon-prepare/src/lib.rs has no OUTPUT_VERSION declaration")
    return int(match.group(1))


def lock_sha256():
    """The research lock's digest: a stamp records it, so a changed pin prepares again."""
    return hashlib.sha256(LOCK.read_bytes()).hexdigest()


def stamp_path(prepared):
    """Our stamp beside the prepared folder (not inside: every top-level file of it is packed)."""
    return prepared.with_name(prepared.name + ".engine-data.json")


def prepared_current(prepared):
    """Whether `prepared` needs no new preparation: the preparer's own stamp names this
    checkout's OUTPUT_VERSION, the manifest is there, and our stamp has the same lock."""
    try:
        made_by = json.loads((prepared / "horizon-prepare.json").read_text(encoding="utf-8"))["output_version"]
        recorded = json.loads(stamp_path(prepared).read_text(encoding="utf-8"))
    except (OSError, ValueError, KeyError):
        return False
    return (made_by == output_version()
            and recorded.get("research_lock_sha256") == lock_sha256()
            and (prepared / "horizon-resources.json").is_file())


def prepare(version, minecraft, prepared, java_home):
    """Runs the workspace preparer on the downloaded files; it keeps what is unchanged."""
    server = minecraft / "versions" / version / "server.jar"
    command = ["cargo", "run", "--locked", "-p", "horizon-prepare", "--",
               "--prepare", "--minecraft-dir", str(minecraft), "--server-jar", str(server),
               "--java-home", str(java_home), "--output", str(prepared)]
    print("Preparing: " + " ".join(command), flush=True)
    subprocess.run(command, cwd=ROOT, check=True)
    lab.write_json(stamp_path(prepared), {
        "output_version": output_version(),
        "research_lock_sha256": lock_sha256(),
    })


def pack(prepared, engine_data):
    """Writes engine-data.zip: the prepared folder's top-level files but asset-index.json, the
    worldgen/ and biome-parameters/ folders, and research-lock.json at the root (the installer
    library reads it from the engine root), sorted, with fixed timestamps."""
    if not (prepared / "horizon-resources.json").is_file():
        raise FileNotFoundError(f"{prepared} is not prepared: run without --bundle-only first")
    members = []
    for path in sorted(prepared.iterdir()):
        if path.name in SKIPPED:
            continue
        if path.is_file():
            members.append(path)
        elif path.name in FOLDERS:
            members.extend(sorted(p for p in path.rglob("*") if p.is_file()))
        else:
            print(f"Leaving out {path.name}/: not engine data", file=sys.stderr)
    engine_data.parent.mkdir(parents=True, exist_ok=True)
    temporary = engine_data.with_name(engine_data.name + ".partial")
    with zipfile.ZipFile(temporary, "w", zipfile.ZIP_DEFLATED, compresslevel=1) as archive:
        entries = [(path.relative_to(prepared).as_posix(), path) for path in members]
        # The installer library reads research-lock.json from the engine root: it is Horizon's
        # own file, not Mojang data, so it comes from the repository, not the prepared folder.
        entries.append((LOCK.name, LOCK))
        for name, path in sorted(entries):
            info = zipfile.ZipInfo(name, FIXED_TIME)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.create_system = 3  # Unix, on every host: the same bytes
            info.external_attr = 0o644 << 16
            archive.writestr(info, path.read_bytes(), compresslevel=1)
    temporary.replace(engine_data)


def check(engine_data):
    """Verifies an engine-data.zip: the manifest and the preparer's stamp at its root, no
    assets/. Prints its entries grouped by top-level name with counts and sizes; True if good."""
    with zipfile.ZipFile(engine_data) as archive:
        infos = archive.infolist()
    names = [entry.filename for entry in infos]
    entries = [entry for entry in infos if not entry.is_dir()]
    problems = []
    for required in REQUIRED:
        if required not in names:
            problems.append(f"{required} is not at the root")
    if any(name == "assets" or name.startswith("assets/") for name in names):
        problems.append("assets/ is inside: the phone downloads the assets itself")
    groups = {}
    for entry in entries:
        top = entry.filename.split("/", 1)[0]
        if "/" in entry.filename:
            top += "/"
        count, size = groups.get(top, (0, 0))
        groups[top] = (count + 1, size + entry.file_size)
    for name in sorted(groups):
        count, size = groups[name]
        print(f"  {name}: {count} entries, {size} bytes")
    total = sum(entry.file_size for entry in entries)
    compressed = sum(entry.compress_size for entry in entries)
    print(f"{engine_data}: {len(entries)} entries, {total} bytes ({compressed} compressed)")
    for problem in problems:
        print(f"{engine_data}: {problem}", file=sys.stderr)
    return not problems


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--minecraft-dir", type=Path, default=ROOT / ".local/android/minecraft",
                        help="the game files in the official layout (default: .local/android/minecraft)")
    parser.add_argument("--prepared", type=Path, default=ROOT / ".local/android/prepared/26.3",
                        help="the prepared resources (default: .local/android/prepared/26.3)")
    parser.add_argument("--engine-data", type=Path,
                        default=ROOT / "packaging/android/app/src/main/assets/engine-data.zip",
                        help="the engine-data.zip to write or check")
    parser.add_argument("--java-home", type=Path,
                        help="a JDK of the pinned version's Java (not needed with --bundle-only or --check)")
    parser.add_argument("--version", help="the Minecraft version (default: research-lock.json's)")
    parser.add_argument("--bundle-only", action="store_true",
                        help="pack an already prepared folder, without downloading or exporting")
    parser.add_argument("--check", action="store_true", help="verify an existing engine-data.zip and exit")
    args = parser.parse_args()
    try:
        if args.check:
            return 0 if check(args.engine_data) else 1
        if not args.bundle_only and args.java_home is None:
            parser.error("--java-home is required unless --bundle-only or --check")
        if args.bundle_only:
            pack(args.prepared, args.engine_data)
            return 0 if check(args.engine_data) else 1
        lock = json.loads(LOCK.read_text(encoding="utf-8"))
        version = args.version or lock["minecraft"]["version"]
        if prepared_current(args.prepared):
            print(f"{args.prepared} is current (output version {output_version()}, same research lock): "
                  "skipping the preparation", flush=True)
        else:
            download_game(version, args.minecraft_dir, lock)
            prepare(version, args.minecraft_dir, args.prepared, args.java_home)
        pack(args.prepared, args.engine_data)
        return 0 if check(args.engine_data) else 1
    except (OSError, ValueError, KeyError, subprocess.CalledProcessError, zipfile.BadZipFile) as error:
        print(f"error: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
