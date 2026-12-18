"""tools/android_engine_data.py: the pieces that need no network (library rules, packing, checking)."""

import contextlib
import io
from pathlib import Path
import tempfile
import unittest
import zipfile

from tools import android_engine_data


def library(path, rules=None):
    entry = {"name": path, "downloads": {"artifact": {"path": path, "url": f"https://example/{path}", "sha1": "0" * 40}}}
    if rules is not None:
        entry["rules"] = rules
    return entry


class LibraryRuleTests(unittest.TestCase):
    def test_linux_rules_select_the_linux_libraries(self):
        libraries = [
            # No rules: applies everywhere.
            library("com/example/always/1/always-1.jar"),
            # These three OS-only rules: only Linux's is selected.
            library("com/example/linux/1/linux-1.jar", [{"action": "allow", "os": {"name": "linux"}}]),
            library("com/example/windows/1/windows-1.jar", [{"action": "allow", "os": {"name": "windows"}}]),
            library("com/example/macos/1/macos-1.jar", [{"action": "allow", "os": {"name": "osx"}}]),
            # The last matching rule decides.
            library("com/example/denied/1/denied-1.jar",
                    [{"action": "allow", "os": {"name": "linux"}}, {"action": "disallow"}]),
            library("com/example/allowed/1/allowed-1.jar",
                    [{"action": "disallow"}, {"action": "allow", "os": {"name": "linux"}}]),
            # A rule for another OS does not decide Linux.
            library("com/example/kept/1/kept-1.jar",
                    [{"action": "allow"}, {"action": "disallow", "os": {"name": "windows"}}]),
            # No artifact to download.
            {"name": "com/example/native/1/native-1.jar", "rules": [{"action": "allow", "os": {"name": "linux"}}]},
        ]
        paths = [path for path, _, _ in android_engine_data.linux_libraries(libraries)]
        self.assertEqual(paths, [
            "com/example/always/1/always-1.jar",
            "com/example/linux/1/linux-1.jar",
            "com/example/allowed/1/allowed-1.jar",
            "com/example/kept/1/kept-1.jar",
        ])


class PackTests(unittest.TestCase):
    def test_pack_keeps_the_engine_files_and_folders(self):
        with tempfile.TemporaryDirectory() as temporary:
            prepared = Path(temporary) / "26.3"
            files = {
                "horizon-resources.json": b"{}",
                "horizon-prepare.json": b'{"output_version": 5}',
                "facts.json": b"facts",
                "asset-index.json": b"index",
                "assets/minecraft/texture.png": b"png",
                "worldgen/noise/a.json": b"a",
                "worldgen/blocks/b.nbt": b"b",
                "biome-parameters/parameters.json": b"p",
            }
            for name, data in files.items():
                path = prepared / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(data)
            engine_data = Path(temporary) / "engine-data.zip"

            android_engine_data.pack(prepared, engine_data)

            with zipfile.ZipFile(engine_data) as archive:
                self.assertEqual(archive.namelist(), [
                    "biome-parameters/parameters.json",
                    "facts.json",
                    "horizon-prepare.json",
                    "horizon-resources.json",
                    "research-lock.json",
                    "worldgen/blocks/b.nbt",
                    "worldgen/noise/a.json",
                ])
                self.assertEqual(archive.getinfo("facts.json").date_time, (1980, 1, 1, 0, 0, 0))
            first = engine_data.read_bytes()
            android_engine_data.pack(prepared, engine_data)
            self.assertEqual(engine_data.read_bytes(), first)


class CheckTests(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.addCleanup(self.temporary.cleanup)

    def zip(self, members):
        path = Path(self.temporary.name) / "engine-data.zip"
        with zipfile.ZipFile(path, "w") as archive:
            for name, data in members:
                archive.writestr(name, data)
        return path

    def test_a_good_engine_data_zip(self):
        path = self.zip([
            ("horizon-resources.json", b"{}"),
            ("horizon-prepare.json", b'{"output_version": 5}'),
            ("worldgen/noise/a.json", b"a"),
        ])
        output = io.StringIO()
        with contextlib.redirect_stdout(output):
            self.assertTrue(android_engine_data.check(path))
        self.assertIn("3 entries", output.getvalue())

    def test_a_bad_engine_data_zip(self):
        for members in (
            # No preparer stamp.
            [("horizon-resources.json", b"{}")],
            # The phone downloads the assets itself.
            [("horizon-resources.json", b"{}"), ("horizon-prepare.json", b"{}"), ("assets/minecraft/x", b"x")],
            [("horizon-resources.json", b"{}"), ("horizon-prepare.json", b"{}"), ("assets/", b"")],
            # The manifest must be at the root, not in a folder.
            [("horizon-prepare.json", b"{}"), ("root/horizon-resources.json", b"{}")],
        ):
            path = self.zip(members)
            with contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()):
                self.assertFalse(android_engine_data.check(path))


if __name__ == "__main__":
    unittest.main()
