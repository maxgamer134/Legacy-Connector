#!/usr/bin/env python3
"""Tests of the dependency verdicts (gap_origin.py), of what the results leave out (probe.py) and of the wanted list.

run: python tools/compat/test_gap_origin.py
"""
import io
import json
import pathlib
import shutil
import struct
import sys
import tempfile
import unittest
import zipfile

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import gap_origin  # noqa: E402
import probe  # noqa: E402
import resolve_probe_deps  # noqa: E402


def klass(name, parent="java/lang/Object", methods=(), interfaces=()):
    """A class file with that name, super class, interfaces and method names."""
    pool = []

    def utf(s):
        pool.append(b"\x01" + struct.pack(">H", len(s)) + s.encode())
        return len(pool)

    def ref(s):
        pool.append(b"\x07" + struct.pack(">H", utf(s)))
        return len(pool)
    this, sup, impl = ref(name), ref(parent), [ref(i) for i in interfaces]
    desc = utf("()V")
    named = [utf(m) for m in methods]
    body = struct.pack(">HHHH", 0x21, this, sup, len(impl)) + b"".join(struct.pack(">H", i) for i in impl) + struct.pack(">HH", 0, len(named))
    body += b"".join(struct.pack(">HHHH", 1, n, desc, 0) for n in named) + struct.pack(">H", 0)
    return b"\xca\xfe\xba\xbe" + struct.pack(">HHH", 0, 52, len(pool) + 1) + b"".join(pool) + body


def zipped(entries):
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as z:
        for n, data in entries.items():
            z.writestr(n, data)
    return buf.getvalue()


def classes(*specs):
    return {s[0] + ".class": klass(*s) for s in specs}


class Origins(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tmp = pathlib.Path(tempfile.mkdtemp(prefix="origin-test-"))
        nested = zipped(classes(("net/vazkii/inner/lib/Bundled",)))
        jars = {
            "mod.jar": {"META-INF/jarjar/inner.jar": nested, "mcmod.info": b'[{"modid": "mod"}]', **classes(
                ("com/me/mod/data/Loot", "net/minecraft/data/LootTableProvider"),
                ("com/me/mod/Goal", "com/other/dep/BaseGoal"),
                ("com/me/mod/Seen", "com/other/present/Base"),
                ("com/me/mod/Own", "java/lang/Object", ("here",)))},
            "present.jar": classes(("com/other/present/Base", "java/lang/Object", ("call",)))}
        paths = []
        for name, entries in jars.items():
            paths.append(cls.tmp / name)
            paths[-1].write_bytes(zipped(entries))
        cls.index = gap_origin.Index(paths)

    @classmethod
    def tearDownClass(cls):
        shutil.rmtree(cls.tmp, ignore_errors=True)

    def origin(self, symbol, mc="1.20.1"):
        return gap_origin.classify(self.index, "mod.jar", symbol, mc)

    def test_placeholders_for_an_absent_mod_are_that_mod_missing(self):
        gone = [f"legacyconnector_synth.v1_12_2.morph.avaritia.item.Tool{n}.<init>()V" for n in range(12)]
        rec = {"mc": "1.12.2", "jar": "mod.jar", "mods": [{"id": "mod", "name": "Mod"}], "result": "links", "synthesizedMembers": 12, "stubbed": gone}
        gap_origin.annotate([rec], self.index)
        self.assertEqual(probe.kind(rec), "gap_dep")
        game = dict(rec, stubbed=[f"legacyconnector.v1_12_2.net.minecraft.block.Block.m{n}()V" for n in range(12)])
        del game["gapOrigin"]
        gap_origin.annotate([game], self.index)
        self.assertEqual(probe.kind(game), "stubs")


    def test_a_bundled_library_is_not_another_mods(self):
        tmp = pathlib.Path(tempfile.mkdtemp(prefix="origin-lib-"))
        self.addCleanup(shutil.rmtree, tmp, ignore_errors=True)
        jars = {"mod.jar": classes(("com/me/mod/A",)), "bundler.jar": classes(("org/lwjgl/Sys",), ("org/objectweb/asm/AnnotationWriter",))}
        for name, entries in jars.items():
            (tmp / name).write_bytes(zipped(entries))
        index = gap_origin.Index([tmp / n for n in jars])
        for symbol in ("org.objectweb.asm.AnnotationWriter.next:Lorg.objectweb.asm.AnnotationWriter;", "org.lwjgl.sdl.SDLError"):
            self.assertEqual(gap_origin.classify(index, "mod.jar", symbol, "1.7.10"), "lib", symbol)

    def test_ours(self):
        for symbol in ("net.neoforged.fml.loading.FMLLoader.getCurrent", "org.kylebeep.legacyconnector.v1_20_1.migrate.FrameTimer1201.<init>",
                       "x.y.Z.m<final, overridden by a.B>",
                       "com.me.mod.data.Loot.run",      # the jar's own class, the member is the game's it extends
                       "com.me.mod.Own.here",           # shipped and declared, yet unresolved: dropped by the translation
                       "com.me.mod.Own"):
            self.assertEqual("shim", self.origin(symbol), symbol)

    def test_another_mod(self):
        self.assertEqual("absent", self.origin("xonin.backhand.api.core.BackhandUtils.isUsingOffhand(Lx.Y;)Z"))
        self.assertEqual("absent", self.origin("com.me.mod.Goal.lookForWater"))   # inherited from a class of a mod that is not there
        self.assertEqual("mismatch", self.origin("com.me.mod.Seen.gone"))         # inherited from a mod that is there
        self.assertEqual("mismatch", self.origin("com.other.present.Base.gone"))  # its class is there
        self.assertEqual("mismatch", self.origin("com.other.present.Removed.call"))   # its package is there

    def test_the_mods_own_and_libraries(self):
        self.assertEqual("defect", self.origin("com.me.mod.NeverShipped.call"))
        self.assertEqual("shim", self.origin("net.vazkii.inner.lib.Bundled.nothing"))   # the jar ships it, in a jar of its own
        self.assertEqual("lib", self.origin("com.google.common.base.Gone.x"))
        self.assertEqual("absent", self.origin("scala.Function1.$init$", "1.16.5"))
        self.assertEqual("shim", self.origin("scala.Function1.$init$", "1.7.10"))
        self.assertEqual("absent", self.origin("kotlin.internal.Thing", "1.12.2"))

    def rec(self, jar="mod.jar", **kw):
        r = {"jar": jar, "mc": "1.20.1", "mods": [{"id": "mod", "name": "Mod", "version": "1"}], "result": "unresolved", "unresolved": 1}
        r.update(kw)
        return r

    def kind_of(self, *missing, **kw):
        rec = self.rec(missing=list(missing), **kw)
        gap_origin.annotate([rec], self.index)
        return probe.kind(rec)

    def test_a_layer_gap_is_never_hidden_by_an_absent_mod(self):
        absent, ours = "xonin.backhand.Api.x", "net.minecraft.world.Level.gone"
        self.assertEqual("gap_dep", self.kind_of(absent))
        self.assertEqual("gap_shim", self.kind_of(absent, ours))
        self.assertEqual("gap_shim", self.kind_of(absent, ours, result="missing-dependency"))
        self.assertEqual("gap_dep", self.kind_of(ours, result="missing-dependency", linksWithoutDependency=True))
        self.assertEqual("gap_mod", self.kind_of("com.other.present.Base.gone"))
        self.assertEqual("gap_dep", self.kind_of("com.other.present.Base.gone", absent))
        self.assertEqual("soft", self.kind_of(absent, soft=True))
        self.assertEqual("gap_shim", self.kind_of("com.me.mod.NeverShipped.call"))
        self.assertIn("the mod's own defect", probe.note_links(self.rec(missing=["com.me.mod.X.y"], gapOrigin={"defect": ["com.me.mod.X.y"]}), ""))

    def test_the_downloader_looks_only_for_what_another_can_answer(self):
        rec = self.rec(missing=["com.me.mod.data.Loot.run", "xonin.backhand.Api.x", "kotlin.internal.T"])
        gap_origin.annotate([rec], self.index)
        self.assertEqual({"xonin", "kotlin"}, set(resolve_probe_deps.wanted_packages([rec])))

    def test_left_out_of_the_results(self):
        data = self.tmp / "mods.json"
        entry = lambda name, source, mc="1.20.1": {"name": name, "version": "0", "mc": mc, "source": source, "date": "d", "status": "fails", "notes": "n"}
        data.write_text(json.dumps({"mods": [entry("Dep", "probe"), entry("Dep", "client"), entry("Dep", "probe", "1.7.10"), entry("Lib", "probe"),
                                             entry("Kept", "probe")]}), encoding="utf-8")
        old, probe.DATA = probe.DATA, data
        named = lambda name, **kw: self.rec(mods=[{"id": name.lower(), "name": name, "version": "1"}], **kw)
        records = [named("Dep", result="missing-dependency", linksWithoutDependency=True), named("Lib", result="obsolete", nativeLibrary=True),
                   named("Skipped", result="obsolete", notTranslated="x"), named("Kept", result="links", nativeUrl="u", hasNative=True),
                   named("Engine", result="obsolete", engine="e", engineReason="r")]
        try:
            out, added, refreshed, _, removed = probe.merge(records, "1.20.1", "2027-01-01", "t")
        finally:
            probe.DATA = old
        self.assertEqual([("Dep", "client", "1.20.1"), ("Dep", "probe", "1.7.10"), ("Engine", "probe", "1.20.1"), ("Kept", "probe", "1.20.1"),
                          ("Lib", "probe", "1.20.1")], sorted((e["name"], e["source"], e["mc"]) for e in out["mods"]))
        self.assertEqual("native", next(e for e in out["mods"] if e["name"] == "Lib")["status"])
        self.assertEqual((1, 2, 1), (added, refreshed, removed))
        self.assertEqual("u", next(e for e in out["mods"] if e["name"] == "Kept")["nativeUrl"])
        h, counts, _ = probe.history(records, "1.20.1", "2027-01-01", "t")
        run = next(r for r in h["runs"] if r["version"] == "t")
        self.assertEqual(["Engine", "Kept"], [row[0] for row in run["mods"]])
        self.assertFalse({"native", "obsolete", "gap_dep"} & set(counts))
        before = {"date": "d", "mods": [["Dep", "1", "gap_mod", ""], ["Kept", "1", "gap_shim", ""]]}
        vs = probe.compare(before, run["mods"])
        self.assertEqual(([], [["Kept", "gap_shim", "links"]]), (vs["regressed"], vs["fixed"]))

    def test_mandatory_dependencies_nobody_answers(self):
        toml = lambda mod, *deps: (f'modLoader="javafml"\n[[mods]]\nmodId="{mod}"\n' + "".join(
            f'[[dependencies.{mod}]]\n  modId = "{d}" # x\n  {how}\n' for d, how in deps)).encode()
        inner = zipped({"META-INF/mods.toml": toml("inner", ("deeplib", 'type="required"'))})
        user = self.tmp / "user.jar"
        user.write_bytes(zipped({"META-INF/mods.toml": toml("user", ("forge", "mandatory=true"), ("geckolib", "mandatory=true"), ("inner", "mandatory=true"),
                                 ("inset", "mandatory=true"), ("absent", "mandatory = true"), ("maybe", "mandatory=false"),
                                 ("shaderlib", 'mandatory=true\n  side="CLIENT"'), ("aeroblender", "mandatory=true"), ("${mod_id}", "mandatory=true")),
                                 "META-INF/jarjar/inner.jar": inner}))
        other = self.tmp / "other.jar"
        other.write_bytes(zipped({"META-INF/neoforge.mods.toml": b'[[mods]]\nmodId="renamed"\nprovides=["inset"]\n'}))
        index = gap_origin.Index([user, other])
        self.assertEqual(["absent", "aeroblender", "deeplib"], gap_origin.unmet_dependencies(user, index))

    def test_a_forward_jar_that_links_and_misses_a_mandatory_mod_is_left_out(self):
        jar = self.tmp / "needs.jar"
        jar.write_bytes(zipped({"META-INF/mods.toml": b'[[mods]]\nmodId="needs"\n[[dependencies.needs]]\nmodId="absentlib"\nmandatory=true\n'}))
        detail = self.tmp / "gap.txt.detail.tsv"
        detail.write_text("needs.jar\trefs\t3\n", encoding="utf-8")
        probe.records_1201([jar], detail, self.tmp / "out.json")
        rec = json.loads((self.tmp / "out.json").read_text(encoding="utf-8"))[0]
        self.assertEqual("gap_dep", probe.kind(rec))
        self.assertEqual({("id", "absentlib")}, set(gap_origin.wanted([rec], "1.20.1")))

    def test_the_wanted_list(self):
        path = self.tmp / "probe-wanted.json"
        rec = self.rec(missing=["xonin.backhand.api.Utils.x"])
        gap_origin.annotate([rec], self.index)
        declared = self.rec(mods=[{"id": "b", "name": "B", "version": "1"}], result="missing-dependency", missingDependencies=["B requires libx (not installed)"])
        first = gap_origin.update_wanted(path, "1.20.1", [rec, declared], "2027-01-01", self.index)
        self.assertEqual([{"id": "libx", "neededBy": ["B"], "firstSeen": "2027-01-01", "tried": 1},
                          {"package": "xonin.backhand", "neededBy": ["Mod"], "firstSeen": "2027-01-01", "tried": 1,
                           "members": ["xonin.backhand.api.Utils.x"]}], first)
        # still missing: counted again; B was not in this run: kept as it is
        again = gap_origin.update_wanted(path, "1.20.1", [rec], "2027-01-08", self.index)
        self.assertEqual([("libx", 1), ("xonin.backhand", 2)], [(e.get("id") or e["package"], e["tried"]) for e in again])
        self.assertEqual("2027-01-01", again[1]["firstSeen"])
        ids, roots = resolve_probe_deps.roots_of_wanted(gap_origin.load_wanted(path)["1.20.1"])
        self.assertEqual(({"libx"}, {"xonin.backhand"}), (set(ids), set(roots)))
        # found: the mods are probed without missing anything
        done = [self.rec(result="links"), self.rec(mods=[{"id": "b", "name": "B", "version": "1"}], result="links")]
        self.assertEqual([], gap_origin.update_wanted(path, "1.20.1", done, "2027-01-15", self.index))
        self.assertEqual({}, gap_origin.load_wanted(path))

    def test_the_hand_kept_table(self):
        path = self.tmp / "deps.tsv"
        path.write_text("# c\n*\tcom.x\tanywhere\n1.7.10\tcom.x\tbackhand\n1.7.10\tMyId\thttps://h/a.jar\tAB\n1.12.2\tcom.y\tother\n", encoding="utf-8")
        table = resolve_probe_deps.load_table("1.7.10", path)
        self.assertEqual(("backhand", ""), resolve_probe_deps.table_row(table, ["com.x.api.deep"]))
        self.assertEqual(("https://h/a.jar", "ab"), resolve_probe_deps.table_row(table, ["myid"]))
        self.assertIsNone(resolve_probe_deps.table_row(table, ["com.y", "com"]))
        for line in resolve_probe_deps.TABLE.read_text(encoding="utf-8").splitlines():   # the shipped table
            f = line.split("\t")
            if line.startswith("#") or not line.strip():
                continue
            self.assertGreaterEqual(len(f), 3, line)
            self.assertTrue(not f[2].startswith("http") or f[2].startswith("https://") and len(f) > 3 and len(f[3]) == 64, line)

    def test_a_jar_in_the_jar_answers_a_package(self):
        data = zipped({"META-INF/jarjar/lang.jar": zipped(classes(("kotlin/Unit",)))})
        self.assertTrue(resolve_probe_deps.has_package(data, {"kotlin"}))


if __name__ == "__main__":
    unittest.main()
