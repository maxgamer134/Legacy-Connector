#!/usr/bin/env python3
"""Tests of the report pipeline: name resolution, the label and closed rules of build_reports.py, compaction of mods.json.
usage: python3 -I -m unittest tools/compat/test_report_names.py   (no network)"""
import pathlib, sys, unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import build_reports as br, compact_mods as cm, report_names as rn

KNOWN = {
    "1.7.10": ["Thaumcraft", "IndustrialCraft 2", "Aether", "Morph", "Morphing Tools", "Ender IO", "Starminer Mod", "Erebus"],
    "1.12.2": ["Thaumcraft", "IndustrialCraft 2 Classic", "Galacticraft Core", "Scape and Run Parasites", "Advanced Lightsabers"],
}
known = {mc: {rn.norm(n): n for n in names} for mc, names in KNOWN.items()}
ALIASES = {rn.norm("IC2"): ["IndustrialCraft 2"], rn.norm("IC2 Classic"): ["IndustrialCraft 2 Classic"]}


def res(text, mc="1.7.10", extra=None):
    return rn.resolve([text] + (extra or []), mc, known, ALIASES)[0]


class Names(unittest.TestCase):
    def test_issue_examples(self):
        for t in ["Thaumcraft 4.2.3.5", "Thaumcraft-1.7.10-4.2.3.5", "Thaumcraft 4", "<Thaumcraft> <4.2.3.5> (<1.7.10>)", "Thaumcraft 4 1.7.10-4.2.3.5", "thaumcraft_1.7.10_4.2.3.5.jar"]:
            self.assertEqual(res(t), "Thaumcraft", t)
        self.assertEqual(res("<Advanced Lightsabers>", "1.12.2"), "Advanced Lightsabers")
        self.assertEqual(res("Thaumcraft_1.12.2_6.1.BETA26 legacyconnector-0.5.3", "1.12.2"), "Thaumcraft")

    def test_alias_and_versions_in_name(self):
        self.assertEqual(res("IC2 1.7.10 remaining issues"), "IndustrialCraft 2")
        self.assertEqual(res("IndustrialCraft 2 2.8.221-ex112", "1.7.10"), "IndustrialCraft 2")  # the "2" is part of the name
        self.assertEqual(res("IC2 Classic 1.5.15", "1.12.2"), "IndustrialCraft 2 Classic")

    def test_no_swallowing(self):
        self.assertEqual(res("Morph 0.9.3"), "Morph")
        self.assertEqual(res("Morphing Tools 1.0"), "Morphing Tools")
        self.assertEqual(res("Morph Extra Stuff Unrelated 1.0"), "Morph Extra Stuff Unrelated")  # a short known name does not swallow a longer text
        self.assertEqual(res("Aether II 1.6"), "Aether II")  # not the Aether (a different mod)

    def test_fuzzy(self):
        self.assertEqual(res("Thaumcraft Tweaks Mod 1.0"), "Thaumcraft Tweaks")  # 62 percent is below the 80 percent bar: its own mod
        self.assertEqual(res("The Erebus 0.4.7"), "Erebus")
        self.assertEqual(res("Starminer 1.7.10"), "Starminer Mod")
        self.assertEqual(res("EnderIO"), "Ender IO")
        self.assertEqual(res("Scape and Run: Parasites 1.10.9 (Minecraft 1.12.2)", "1.12.2"), "Scape and Run Parasites")

    def test_form_field_when_title_unknown(self):
        self.assertEqual(rn.resolve(["Surveillance 9", "Galacticraft Core-1.12.2-4.0.6"], "1.12.2", known)[0], "Galacticraft Core")

    def test_mc(self):
        self.assertEqual(rn.mc_in("1.8 - 1.12.2"), "1.12.2")
        self.assertEqual(rn.mc_in("1.20.1 (Forge)"), "1.20.1")
        self.assertEqual(rn.mc_in("1.4.7 (planned)"), "1.4.7")
        self.assertEqual(rn.mc_in("Beta 1.7.3 (alpha, ModLoader)"), "b1.7.3")
        self.assertEqual(rn.mc_in("Other (1.8 - 1.11.2 are not supported)"), "")
        for v in ("1.14.4", "1.13.2", "1.3.2", "1.1", "1.0"):
            self.assertEqual(rn.mc_in(v), v)
            self.assertEqual(rn.mc_in(f"Crayfish Mod 2.6 ({v})"), v)
        self.assertEqual(rn.mc_in("Foo 1.1 (1.7.10)"), "1.7.10")   # a mod's own version
        self.assertEqual(rn.mc_in("Foo 1.0"), "")

    def test_fabric_versions(self):
        import re
        form = (pathlib.Path(__file__).resolve().parents[2] / ".github" / "ISSUE_TEMPLATE" / "compatibility_report.yml").read_text(encoding="utf-8")
        options = re.findall(r'- "([^"]*Fabric[^"]*)"', form)
        fabric = [v for v in rn.MC_VERSIONS if v.endswith(" Fabric")]
        self.assertEqual([rn.mc_in(o) for o in options], fabric)
        self.assertEqual(rep(issue(12, mc=options[0]))["mc"], "1.20.1 Fabric")
        for v in fabric:
            self.assertEqual(rn.mc_in(v), v)
        self.assertEqual(rn.mc_in("1.20.1 Forge/Fabric"), "1.20.1")
        self.assertEqual(rn.mc_in("1.12.2 Fabric"), "1.12.2")   # no such lane
        sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / "dev"))
        import issue_version_label as lab
        body = "### Legacy Minecraft version of the mod\n\n%s\n"
        self.assertEqual([lab.version_of("", body % o) for o in options], fabric)
        self.assertEqual(lab.version_of("", body % "1.20.1 (Forge)"), "1.20.1")
        self.assertEqual(lab.version_of("[Compat] Foo 2 (1.19.2 Fabric)", ""), "1.19.2 Fabric")

    def test_versions_match_site(self):
        js = (pathlib.Path(__file__).resolve().parents[2] / "docs" / "assets" / "site.js").read_text(encoding="utf-8")
        import re
        lists = [re.findall(r'"([^"]+)"', re.search(r"var %s = \[([^\]]*)\]" % n, js).group(1)) for n in ("SUPPORTED", "PLANNED")]
        self.assertEqual(sorted(lists[0] + lists[1]), sorted(rn.MC_VERSIONS))


def issue(n, state="open", reason=None, labels=(), title="[Compat] Thaumcraft 4.2.3.5 (1.7.10)", result="Fails to load (game starts, mod is disabled)", mc="1.7.10"):
    body = f"### Mod\n\nThaumcraft 4.2.3.5\n\n### Legacy Minecraft version of the mod\n\n{mc}\n\n### Result\n\n{result}\n\n### What works and what doesn't\n\nnothing\n\n### Legacy Connector version / commit\n\n0.5.0"
    return {"number": n, "state": state, "state_reason": reason, "labels": [{"name": l} for l in labels], "title": title, "body": body,
            "created_at": "2026-11-01T10:00:00Z", "closed_at": "2026-12-01T10:00:00Z" if state == "closed" else None}


def rep(i):
    return br.build_report(i, known, ALIASES)


class Rules(unittest.TestCase):
    def test_form_status_for_open_issue(self):
        r = rep(issue(1))
        self.assertEqual((r["status"], r["basis"], r["mod"], r["mc"], r["lc"]), ("fails", "form", "Thaumcraft", "1.7.10", "0.5.0"))

    def test_label_beats_form(self):
        r = rep(issue(2, labels=["compatibility", "status: partial"]))
        self.assertEqual((r["status"], r["basis"], r["lc"]), ("partial", "label", ""))
        self.assertEqual(rep(issue(2, state="closed", reason="completed", labels=["status: loads"]))["status"], "loads")

    def test_closed_as_fixed_is_works(self):
        r = rep(issue(3, state="closed", reason="completed"))
        self.assertEqual((r["status"], r["note"], r["date"]), ("works", "closed as fixed", "2026-12-01"))

    def test_duplicate_and_not_planned_left_out(self):
        self.assertIsNone(rep(issue(4, state="closed", reason="duplicate")))
        self.assertIsNone(rep(issue(5, state="closed", reason="not_planned", labels=["status: works"])))

    def test_crash_on_startup_or_in_game(self):
        import re
        forms = pathlib.Path(__file__).resolve().parents[2] / ".github" / "ISSUE_TEMPLATE"
        for form in ("compatibility_report.yml", "bug_report.yml"):  # the option texts of the forms are what the rules read
            options = [o for o in re.findall(r'- "([^"]+)"', (forms / form).read_text(encoding="utf-8")) if re.match(r"(The game )?crashes", o, re.I)]
            head = "Result" if form.startswith("compat") else "When does it happen?"
            got = [br.form_label(br.sections(f"### {head}\n\n{o}")) for o in options]
            self.assertEqual(got, ["status: crashes on startup", "status: crashes in game"], form)
        r = rep(issue(8, result="Crashes or hangs while starting (before the main menu)"))
        self.assertEqual((r["status"], r["crash"]), ("crashes", "startup"))
        r = rep(issue(8, labels=["status: crashes in game"], result="Crashes or hangs while starting (before the main menu)"))
        self.assertEqual((r["status"], r["crash"], r["basis"]), ("crashes", "gameplay", "label"))  # the label is kept current, the form is not
        self.assertNotIn("crash", rep(issue(8, labels=["status: crashes"], result="Crashes or hangs the game")))  # a form from before the split
        self.assertNotIn("crash", rep(issue(8, labels=["status: works"], result="Crashes or hangs while starting (before the main menu)")))
        self.assertIsNone(br.form_label(br.sections("### When does it happen?\n\nNo crash: the game is slow or stutters")))

    def test_awaiting_retest(self):
        self.assertTrue(rep(issue(6, labels=["awaiting retest"]))["awaiting_retest"])
        self.assertNotIn("awaiting_retest", rep(issue(7)))

    def test_title_only_issue_and_placeholder(self):
        i = issue(8, state="closed", reason="completed", title="[Compat] <Advanced Lightsabers> <1.2.2> (<1.12.2>)")
        i["body"] = ""
        r = rep(i)
        self.assertEqual((r["mod"], r["mc"], r["status"]), ("Advanced Lightsabers", "1.12.2", "works"))
        self.assertIsNone(rep({**i, "title": "[Compat] <mod name> <mod version> (<legacy Minecraft version>)", "number": 9}))
        self.assertIsNone(rep({**i, "title": "1.12.2: FutureMC fails at construction", "number": 10}))  # a maintainer's bug issue

    def test_untrusted_text_capped(self):
        i = issue(11)
        i["body"] = i["body"].replace("nothing", "x" * 5000)
        self.assertLessEqual(len(rep(i)["details"]), 400)


class Compaction(unittest.TestCase):
    def test_newest_per_key_and_spelling(self):
        e = lambda n, d, st, v="1", src="corpus", mc="1.7.10": {"name": n, "date": d, "status": st, "version": v, "source": src, "mc": mc, "notes": ""}
        data = {"mods": [e("Ender IO", "2026-10-01", "fails"), e("EnderIO", "2026-11-01", "works"), e("Ender IO", "2026-10-01", "fails"),
                         e("Ender IO", "2026-11-01", "loads", v="2"), e("Ender IO", "2026-10-01", "fails", mc="1.12.2"), e("Ender IO", "2026-10-02", "works", src="client")]}
        removed, unified = cm.compact(data)
        self.assertEqual(removed, 2)
        self.assertEqual({x["name"] for x in data["mods"]}, {"Ender IO"})
        got = {(x["mc"], x["source"], x["version"]): x["status"] for x in data["mods"]}
        self.assertEqual(got[("1.7.10", "corpus", "1")], "works")
        self.assertEqual(len(data["mods"]), 4)

    def test_save_writes_one_spelling(self):
        import tempfile
        e = lambda n, mc: {"name": n, "date": "2026-12-01", "status": "works", "version": "1", "source": "client", "mc": mc, "notes": ""}
        data = {"mods": [e("MineChem", "1.6.4"), e("Minechem", "1.7.10")]}
        with tempfile.TemporaryDirectory() as d:
            path = pathlib.Path(d) / "mods.json"
            self.assertEqual(cm.save(data, path), (0, 1))
            self.assertEqual({x["name"] for x in cm.json.loads(path.read_text(encoding="utf-8"))["mods"]}, {"Minechem"})

    def test_compaction_resolves_the_committed_data(self):
        # master's copy may lag: bots write the compacted data to the site-data branch, and master takes it only through site_data.sh pull
        # (never committed by hand). What must hold is that compaction, which every writer runs (save()), leaves one entry and one spelling per mod.
        data = cm.json.loads(cm.DATA.read_text(encoding="utf-8"))
        cm.compact(data)
        keys = [cm.key(x) for x in data["mods"]]
        self.assertEqual(len(keys), len(set(keys)))
        spell = {}
        for x in data["mods"]:
            spell.setdefault(cm.norm(x["name"]), set()).add(x["name"])
        self.assertEqual({k: v for k, v in spell.items() if len(v) > 1}, {})

    def test_every_writer_of_mods_json_compacts(self):
        import pathlib, re
        here = pathlib.Path(__file__).resolve().parent
        for f in sorted(here.glob("*.py")):
            if f.name.startswith("test_") or f.name == "compact_mods.py":
                continue
            src = f.read_text(encoding="utf-8")
            writes = re.search(r"(DATA|MODS|data_path)\.write_text\(", src) and ("mods.json" in src)
            if writes:
                self.assertIn("compact(", src, f"{f.name} writes mods.json without compacting it: use compact_mods.save")


if __name__ == "__main__":
    unittest.main()
