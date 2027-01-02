#!/usr/bin/env python3
"""Tests of the second pass for mods that need another version of another mod (other_builds.py): no network, no Gradle.

run: python tools/compat/test_other_builds.py
"""
import hashlib
import json
import pathlib
import shutil
import sys
import tempfile
import unittest

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import gap_origin  # noqa: E402
import other_builds  # noqa: E402
import probe  # noqa: E402
import resolve_probe_deps  # noqa: E402
from test_gap_origin import classes, zipped  # noqa: E402

MISSING = "com.dep.Base.call ()V"


def record(jar, mod, missing=(), result="unresolved", **more):
    rec = {"mc": "1.7.10", "jar": jar, "mods": [{"id": mod, "name": mod.title()}], "result": result, "missing": list(missing), "unresolved": len(missing)}
    if missing:
        rec["gapOrigin"] = {"mismatch": list(missing)}
    rec.update(more)
    return rec


class OtherBuilds(unittest.TestCase):
    def setUp(self):
        self.tmp = pathlib.Path(tempfile.mkdtemp(prefix="builds-test-"))
        self.addCleanup(shutil.rmtree, self.tmp, ignore_errors=True)
        self.store = self.tmp / "store"
        self.store.mkdir()
        self.old = zipped(classes(("com/dep/Base", "java/lang/Object", ("call",))))
        jars = {"a.jar": classes(("com/me/a/Use", "com/dep/Base")),
                "dep-2.jar": classes(("com/dep/Base", "java/lang/Object", ("other",))),
                "w.jar": classes(("com/me/w/Map", "com/x/Hud")),
                "mini.jar": classes(("com/x/Hud", "java/lang/Object", ("get",))),
                "fair.jar": classes(("com/x/Hud", "java/lang/Object", ("else_",))),
                "extra.jar": classes(("com/extra/Thing",))}
        self.paths = []
        for name, entries in jars.items():
            self.paths.append(self.tmp / name)
            self.paths[-1].write_bytes(zipped(entries) if isinstance(entries, dict) else entries)
        self.index = gap_origin.Index(self.paths)
        self.records = [record("a.jar", "a", [MISSING]), record("w.jar", "w", ["com.x.Hud.get ()V"]),
                        record("dep-2.jar", "dep", result="links"), record("mini.jar", "mini", result="links"),
                        record("fair.jar", "fair", result="links"), record("extra.jar", "extra", result="links")]
        self.table = self.tmp / "builds.tsv"
        self.table.write_text(f"1.7.10\tcom.dep\thttps://example.invalid/dep-1.jar\t{hashlib.sha256(self.old).hexdigest()}\n")
        real = resolve_probe_deps.get
        self.addCleanup(setattr, resolve_probe_deps, "get", real)
        resolve_probe_deps.get = self.fake_get

    def fake_get(self, url):
        if url == "https://example.invalid/dep-1.jar":
            return self.old
        raise OSError("no network in tests")

    def run_group(self, paths, rated):
        self.groups.append(sorted(p.name for p in paths))
        names = {p.name for p in paths}
        out = []
        for jar in rated:
            good = "dep-1.jar" in names if jar == "a.jar" else "fair.jar" not in names
            out.append(record(jar, jar[:-4], [] if good else [MISSING], "links" if good else "unresolved"))
        return out

    def probe_again(self, **more):
        self.groups = []
        return other_builds.probe_again(self.records, "1.7.10", self.paths, self.index, probe.kind, self.run_group, self.store, ["forge"],
                                        table=self.table, **more)

    def test_provider_and_other_copy(self):
        self.assertEqual(other_builds.provider_of(self.index, "a.jar", [MISSING])[:2], ("dep-2.jar", set()))
        self.assertEqual(other_builds.provider_of(self.index, "w.jar", ["com.x.Hud.get ()V"])[:2], ("mini.jar", {"fair.jar"}))

    def test_groups_hold_one_copy_of_a_package(self):
        records = self.probe_again()
        for g in self.groups:
            self.assertFalse({"dep-1.jar", "dep-2.jar"} <= set(g), g)
            self.assertFalse({"mini.jar", "fair.jar"} <= set(g), g)
            self.assertNotIn("extra.jar", g)   # nothing names it
        self.assertEqual([r["result"] for r in records[:2]], ["links", "links"])
        a, w = records[0], records[1]
        self.assertEqual((a["otherBuild"]["needs"], a["otherBuild"]["file"]), ("Dep", "dep-1.jar"))
        self.assertEqual(a["otherBuild"]["sha256"], hashlib.sha256(self.old).hexdigest())
        self.assertEqual(w["otherBuild"]["without"], ["fair.jar"])
        self.assertIn("Checked with dep-1.jar (SHA-256 ", probe.note(a, ""))
        self.assertIn("another copy", probe.note(w, ""))

    def test_none_found(self):
        self.table.write_text("")
        resolve_probe_deps.get = lambda url: json.dumps({"project_id": "P"}).encode() if "version_file" in url else b"[]"
        rec = self.probe_again()[0]
        self.assertEqual(rec["reason"], "needs Dep in another version; none found")
        self.assertIn("It needs Dep in another version; none found.", probe.note(rec, ""))
        self.assertEqual(probe.kind(rec), "gap_mod")

    def test_unknown_project_and_deadline_claim_nothing(self):
        self.table.write_text("")
        self.assertNotIn("otherBuild", self.probe_again()[0])   # the lookup failed: nothing was looked into
        self.records = [record("a.jar", "a", [MISSING]), record("w.jar", "w", ["com.x.Hud.get ()V"])] + self.records[2:]
        records = self.probe_again(deadline=1)
        self.assertEqual(self.groups, [])
        self.assertNotIn("otherBuild", records[1])

    def test_modrinth_build_with_the_members(self):
        new = self.paths[1].read_bytes()
        version = lambda name, data: {"files": [{"primary": True, "filename": name, "url": name, "hashes": {"sha1": hashlib.sha1(data).hexdigest()}}]}
        answers = {"old.jar": self.old, "bare.jar": zipped(classes(("com/dep/Base",)))}
        listed = [version("dep-2.jar", new), version("bare.jar", answers["bare.jar"]), version("old.jar", self.old)]

        def get(url):
            if "version_file" in url:
                return b'{"project_id": "P"}'
            return json.dumps(listed).encode() if "/project/" in url else answers[url]
        found = other_builds.modrinth_builds("1.7.10", ["forge"], self.paths[1], [MISSING], self.store, get)
        self.assertEqual([p.name for p in found], ["old.jar"])

    def test_better(self):
        old = record("a.jar", "a", [MISSING, "com.dep.Base.more ()V"])
        self.assertTrue(other_builds.better(record("a.jar", "a", result="links"), old, probe.kind))
        self.assertTrue(other_builds.better(record("a.jar", "a", [MISSING]), old, probe.kind))
        self.assertFalse(other_builds.better(old, old, probe.kind))
        self.assertFalse(other_builds.better(record("a.jar", "a", [MISSING], gapOrigin={"absent": ["x.y"]}), old, probe.kind))

    def test_pins_are_urls_with_hashes(self):
        for line in other_builds.BUILDS.read_text(encoding="utf-8").splitlines():
            if line and not line.startswith("#"):
                mc, package, url, sha256 = line.split("\t")
                self.assertTrue(url.startswith("https://"), line)
                self.assertEqual(len(sha256), 64, line)


if __name__ == "__main__":
    unittest.main()
