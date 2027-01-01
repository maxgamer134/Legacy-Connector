#!/usr/bin/env python3
"""Tests of the probe's Fabric versions ("1.20.1 Fabric"): what the metadata says, how a jar of the gap report is rated, which mods and libraries are fetched.

run: python tools/compat/test_fabric_probe.py     (the reachability tests compile a tiny jar with the javac of JAVA_HOME or PATH and are skipped without one)
"""
import io
import json
import pathlib
import subprocess
import sys
import tempfile
import unittest
import zipfile

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import fabric_probe  # noqa: E402
import fetch_probe_mods  # noqa: E402
import load_path  # noqa: E402
import probe  # noqa: E402
import resolve_probe_deps  # noqa: E402
import soft_links  # noqa: E402
from test_rating import javac  # noqa: E402

MC = "1.20.1 Fabric"


def jar(meta, files=None):
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as z:
        z.writestr("fabric.mod.json", meta if isinstance(meta, str) else json.dumps(meta))
        for name, data in (files or {}).items():
            z.writestr(name, data)
    return buf.getvalue()


def meta(mod_id, **more):
    return {"schemaVersion": 1, "id": mod_id, "version": "1.0", "name": mod_id.title(), **more}


class Metadata(unittest.TestCase):
    def test_versions(self):
        self.assertTrue(fabric_probe.is_fabric(MC))
        self.assertFalse(fabric_probe.is_fabric("1.20.1"))
        self.assertEqual(("1.20.1", "1.20.1"), (fabric_probe.game(MC), fabric_probe.game("1.20.1")))
        self.assertTrue(fabric_probe.lane(MC) and fabric_probe.lane("1.19.2 Fabric"))
        self.assertFalse(fabric_probe.lane("1.20.1") or fabric_probe.lane("1.12.2 Fabric"))

    def test_ids_of_a_jar_and_of_the_jars_in_it(self):
        inner = jar(meta("inner", provides=["inner-old"]))
        data = jar(meta("outer", jars=[{"file": "META-INF/jars/i.jar"}, {"file": "gone.jar"}], depends={
            "minecraft": "~1.20", "java": ">=17", "fabricloader": "*", "fabric-api": "*", "fabric-networking-api-v1": "*", "fabric-language-kotlin": "*",
            "cardinal-components-base": "*", "fabric-permissions-api-v0": "*", "otherlib": "*"}), {"META-INF/jars/i.jar": inner})
        answers, needs = fabric_probe.ids(data)
        self.assertEqual({"outer", "inner", "inner-old"}, answers)
        self.assertEqual({"otherlib", "fabric-permissions-api-v0"}, needs)
        self.assertEqual({"outer"}, fabric_probe.own_ids(data))

    def test_raw_line_breaks_in_the_metadata_are_read(self):
        self.assertEqual({"a"}, fabric_probe.own_ids(jar('{"id": "a", "description": "two\nlines"}')))
        self.assertEqual(set(), fabric_probe.own_ids(b"no jar"))

    def test_the_sets_pin_connector_and_fabric_api(self):
        pins = fabric_probe.pins()
        for project in (fabric_probe.CONNECTOR, fabric_probe.FABRIC_API):
            self.assertEqual(128, len(pins[project]["sha512"]))


class Rating(unittest.TestCase):
    def rate(self, rows, status, names=("a.jar",), mc=MC):
        with tempfile.TemporaryDirectory() as tmp:
            tmp = pathlib.Path(tmp)
            jars = []
            for n in names:
                (tmp / n).write_bytes(jar(meta(n[:-4])))
                jars.append(tmp / n)
            (tmp / "r.txt.detail.tsv").write_text("".join("\t".join(r) + "\n" for r in rows), encoding="utf-8")
            (tmp / "r.txt.status.tsv").write_text("".join("\t".join(r) + "\n" for r in status), encoding="utf-8")
            probe.records_1201(jars, tmp / "r.txt.detail.tsv", tmp / "out.json", mc=mc)
            return json.loads((tmp / "out.json").read_text(encoding="utf-8"))

    def test_a_checked_jar_without_gaps_links(self):
        rec = self.rate([("a.jar", "refs", "7")], [])[0]
        self.assertEqual(("links", MC, 7, "A"), (probe.kind(rec), rec["mc"], rec["references"], rec["mods"][0]["name"]))

    def test_a_jar_without_an_answer_never_links(self):
        for status in ([], [("a.jar", "failed", "java.io.IOException: broken")]):
            rec = self.rate([], status)[0]
            self.assertEqual("gap_shim", probe.kind(rec))
            self.assertIn("could not translate", probe.note(rec, "1"))

    def test_a_failed_translation_of_a_forge_jar_never_links(self):
        self.assertEqual("gap_shim", probe.kind(self.rate([], [("a.jar", "failed", "x")], mc="1.19.2")[0]))

    def test_a_refused_jar_is_not_rated(self):
        self.assertEqual("obsolete", probe.kind(self.rate([], [("a.jar", "refused", "it has a Forge part")])[0]))
        rec = self.rate([], [("a.jar", "version", "it is for 1.16")])[0]
        self.assertEqual("gap_version", probe.kind(rec))
        self.assertIn("it is for 1.16", probe.note(rec, "1"))

    def test_a_needed_mod_that_is_not_there_is_no_link(self):
        rec = self.rate([("a.jar", "refs", "7")], [("a.jar", "needs", "otherlib")])[0]
        self.assertEqual("gap_dep", probe.kind(rec))
        self.assertEqual({"otherlib"}, set(resolve_probe_deps.wanted_ids([rec], True)))
        self.assertIn("A requires otherlib", probe.note(rec, "1"))

    def test_what_the_translation_took_out_is_told(self):
        rec = self.rate([("a.jar", "refs", "7")], [("a.jar", "lost", "Mixin a.B.c: not required"), ("a.jar", "lost", "the nested kotlin is left out: k.jar is used")])[0]
        self.assertEqual("links", probe.kind(rec))
        self.assertIn("1 part(s) of the jar, e.g. Mixin a.B.c: not required.", probe.note(rec, "1"))

    def test_a_missing_fabric_api_member_is_the_lanes(self):
        rec = {"mc": MC, "result": "unresolved", "missing": ["net.fabricmc.fabric.api.Old.call"]}
        self.assertEqual("gap_shim", probe.kind(rec))
        self.assertEqual("gap_mod", probe.kind({**rec, "mc": "1.20.1"}))


SOURCES = {
    "net/fabricmc/api/ModInitializer.java": "package net.fabricmc.api; public interface ModInitializer { void onInitialize(); }",
    "net/fabricmc/fabric/api/Old.java": "package net.fabricmc.fabric.api; public class Old { public static void hard() {} public static void later() {} public static void view() {} public static void inner() {} public static void entry() {} }",
    "a/Main.java": "package a; public class Main implements net.fabricmc.api.ModInitializer { public void onInitialize() { net.fabricmc.fabric.api.Old.hard(); Runnable r = () -> net.fabricmc.fabric.api.Old.later(); use(r); in.Lib.run(); } static void use(Runnable r) {} public static void start() { net.fabricmc.fabric.api.Old.entry(); } }",
    "a/ModMenu.java": "package a; public class ModMenu { public void run() { net.fabricmc.fabric.api.Old.view(); } }",
    "in/Lib.java": "package in; public class Lib { public static void run() { net.fabricmc.fabric.api.Old.inner(); } }",
}


@unittest.skipUnless(javac(), "no javac")
class Reachability(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tmp = tempfile.TemporaryDirectory(prefix="fabric-rating-")
        tmp = pathlib.Path(cls.tmp.name)
        files = []
        for name, text in SOURCES.items():
            f = tmp / "src" / name
            f.parent.mkdir(parents=True, exist_ok=True)
            f.write_text(text, encoding="utf-8")
            files.append(str(f))
        subprocess.run([javac(), "-d", str(tmp / "classes"), "-proc:none", *files], check=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        compiled = lambda n: (tmp / "classes" / n).read_bytes()
        inner = jar(meta("lib"), {"in/Lib.class": compiled("in/Lib.class")})
        cls.jar = tmp / "mod.jar"
        cls.jar.write_bytes(jar(meta("a", entrypoints={"main": ["a.Main", {"adapter": "java", "value": "a.Main::start"}], "modmenu": ["a.ModMenu"]}, jars=[{"file": "META-INF/jars/lib.jar"}],
                                     suggests={"some-lib": "*"}), {"a/Main.class": compiled("a/Main.class"), "a/ModMenu.class": compiled("a/ModMenu.class"), "META-INF/jars/lib.jar": inner}))

    @classmethod
    def tearDownClass(cls):
        cls.tmp.cleanup()

    def test_only_what_the_entry_points_reach_is_hard(self):
        syms = [("method", f"net/fabricmc/fabric/api/Old.{n}()V") for n in ("hard", "later", "view", "inner", "entry")]
        entry = soft_links.scan_entry(self.jar, syms, True)
        hard = {s["s"].split(".")[1][:-3] for s in entry["syms"] if soft_links.sym_is_hard(s, entry["deps"])}
        self.assertEqual({"hard", "later", "inner", "entry"}, hard)
        self.assertEqual({"some_lib": False}, entry["deps"])

    def test_the_load_path_ends_at_a_listener(self):
        syms = [("method", f"net/fabricmc/fabric/api/Old.{n}()V") for n in ("hard", "later", "inner", "entry")]
        verdicts = load_path.analyse_load_path(self.jar, syms, True)[0]
        self.assertEqual(["load", "runtime", "load", "load"], [verdicts[s] for s in syms])


class Fetching(unittest.TestCase):
    def test_which_mods_the_lane_is_for(self):
        row = lambda slug, kind="content", here=1, sister=False, project="x": {"slug": slug, "id": project, "kind": kind, "here": here, "sister": sister}
        rows = [row("small", here=5), row("big", here=50), row("lib", "library", 20), row("hud", "client", 99), row("ported", here=99, sister=True),
                row("no", here=99), row("kotlin", "library", 99, project="Ha28R6CL")]
        self.assertEqual(["big", "lib"], [r["slug"] for r in fetch_probe_mods.lane_mods(rows, 2, {"no"})])
        self.assertEqual(["lib", "small"], [r["slug"] for r in fetch_probe_mods.lane_mods(rows, 2, {"no"}, lambda r: "original" if r["slug"] == "big" else "")])

    def test_an_id_is_answered_by_the_jar_or_a_jar_in_it(self):
        data = jar(meta("outer", provides=["old_id"], jars=[{"file": "i.jar"}]), {"i.jar": jar(meta("inner"))})
        self.assertEqual([2, 2, 1, 0], [resolve_probe_deps.fabric_id_match(data, i) for i in ("outer", "old-id", "inner", "else")])

    def test_what_is_installed_is_not_looked_for(self):
        records = [{"jar": "a.jar", "result": "missing-dependency", "missingDependencies": ["A requires fabric-api (x)", "A requires lib (x)"]},
                   {"jar": "b.jar", "result": "unresolved", "missing": ["net.fabricmc.fabric.api.Old.call", "some.mod.Thing.call"]}]
        self.assertEqual({"lib"}, set(resolve_probe_deps.wanted_ids(records, True)))
        self.assertEqual({"some"}, {r.split(".")[0] for r in resolve_probe_deps.wanted_packages(records, fabric=True)})


if __name__ == "__main__":
    unittest.main()
