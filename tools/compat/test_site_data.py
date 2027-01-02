#!/usr/bin/env python3
"""Consistency test of the compatibility site: every Minecraft version the data files carry is known to the site (docs/assets/site.js), every
supported version has data, and the places that enumerate versions (issue template, probe workflow) list the versions that have results.

usage: py -3 -I tools/compat/test_site_data.py   (exit 1 on a failure; no network, no game)
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import json, pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
DOCS = ROOT / "docs"
errors = []


def check(ok, msg):
    if not ok:
        errors.append(msg)


mods = json.loads((DOCS / "data" / "mods.json").read_text(encoding="utf-8"))
probe = json.loads((DOCS / "data" / "probe.json").read_text(encoding="utf-8"))
js = (DOCS / "assets" / "site.js").read_text(encoding="utf-8")


def js_list(name):
    m = re.search(r"var %s = \[([^\]]*)\]" % name, js)
    assert m, f"site.js has no {name} list"
    return re.findall(r'"([^"]+)"', m.group(1))


supported, planned = js_list("SUPPORTED"), js_list("PLANNED")
known = set(supported) | set(planned)
check(len(set(supported) & set(planned)) == 0, "a version is both SUPPORTED and PLANNED in site.js")

mods_mc = {e.get("mc", "1.7.10") for e in mods["mods"]}
probe_mc = {r["mc"] for r in probe["runs"]}

# hosted on the shim of another version: the site shows and files it there (site.js mcOf)
SHOWN_AS = {"1.7.2": "1.7.10"}

for v in sorted(mods_mc | probe_mc):
    check(SHOWN_AS.get(v, v) in known, f"version {v} has data but is not in SUPPORTED/PLANNED of site.js (a report could not be filed under it)")
for v, home in SHOWN_AS.items():
    check(f'indexOf("{v}") >= 0) return "{home}"' in js, f"site.js no longer files {v} under {home}")
for v in supported:
    check(v in mods_mc, f"supported version {v} has no entry in mods.json")
    check(v in probe_mc, f"supported version {v} has no run in probe.json")
for v in sorted(probe_mc):
    check(any(e.get("mc", "1.7.10") == v for e in mods["mods"]), f"probe.json has runs of {v} but mods.json has no entry for it")

# shape the site reads
for e in mods["mods"]:
    check(all(k in e for k in ("name", "status")), f"mods.json entry without name/status: {e.get('name')}")
for r in probe["runs"]:
    check(all(k in r for k in ("mc", "date", "version", "counts", "mods")), f"probe.json run without the required fields: {r.get('mc')} {r.get('date')}")
    for row in r["mods"]:
        check(len(row) >= 4 and row[2] in ("links", "stubs", "gap_shim", "gap_mod", "gap_lib", "gap_version", "gap_dep", "obsolete", "unresolved", "soft", "native", "engine"), f"{r['mc']} {r['date']}: odd row {row[:4]}")
    if "stubCounts" in r:
        check(isinstance(r["stubCounts"], dict) and all(isinstance(n, int) for n in r["stubCounts"].values()), f"{r['mc']} {r['date']}: stubCounts is not {{name: int}}")

# the wanted list, when there is one: what the next probe downloads first
wanted = DOCS / "data" / "probe-wanted.json"
for v, entries in (json.loads(wanted.read_text(encoding="utf-8"))["versions"] if wanted.exists() else {}).items():
    check(v in known, f"probe-wanted.json: {v} is not a version the site knows")
    for e in entries:
        check(("id" in e) != ("package" in e) and e.get("neededBy") is not None and e.get("firstSeen") and isinstance(e.get("tried"), int),
              f"probe-wanted.json {v}: odd entry {e}")

# the version note of the experimental versions must exist in site.js (1.2.5 says "experimental, opt-in" and warns about placeholders)
for v in ("1.2.5",):
    if v in mods_mc | probe_mc:
        check(f'mc === "{v}"' in js, f"site.js has no version note for {v}")
        check("opt-in" in js and "placeholder" in js, "site.js lost the experimental/placeholder wording")

# the issue template lists every version that has data
tpl = (ROOT / ".github" / "ISSUE_TEMPLATE" / "compatibility_report.yml").read_text(encoding="utf-8")
options = re.findall(r'^\s*- "([^"]+)"', tpl, re.M)
for v in sorted(mods_mc | probe_mc):
    bare = v[1:] if v.startswith("b") else SHOWN_AS.get(v, v).replace(" Fabric", " (Fabric")   # the form says "1.20.1 (Fabric, via Sinytra Connector)"
    check(any(bare in o for o in options), f"issue template dropdown has no option for {v}")

# the weekly probe workflow probes every version of the probe history that is fetched from Modrinth or MCArchive
wf = (ROOT / ".github" / "workflows" / "probe.yml").read_text(encoding="utf-8")
for v in ("1.7.10", "1.12.2", "1.6.4", "1.5.2", "1.4.7", "b1.7.3", "1.20.1", "1.2.5", "1.13.2", "1.20.1 Fabric", "1.19.2 Fabric"):
    check(v in wf, f"probe.yml does not mention {v}")

# player reports: resolved names, normalised versions, only text fields (the site renders them as text)
reports = json.loads((DOCS / "data" / "reports.json").read_text(encoding="utf-8"))["reports"]
for r in reports:
    check(r.get("mod") and not re.search(r"[<>]", r["mod"]), f"report #{r.get('issue')}: bad mod name {r.get('mod')!r}")
    check(r.get("mc") in known or r.get("mc") == "?", f"report #{r.get('issue')}: mc {r.get('mc')!r} is not a version the site knows")
    check(r.get("status") in ("works", "partial", "loads", "fails", "crashes"), f"report #{r.get('issue')}: status {r.get('status')!r}")
    check(r.get("crash") in (None, "startup", "gameplay") and (r.get("status") == "crashes" or "crash" not in r), f"report #{r.get('issue')}: crash {r.get('crash')!r}")
    check(r.get("basis") in ("label", "closed", "form"), f"report #{r.get('issue')}: basis {r.get('basis')!r}")
check(len({r["issue"] for r in reports}) == len(reports), "reports.json lists an issue twice")
check("innerHTML" not in js, "site.js uses innerHTML: issue text must be rendered as text")

# mods.json compacts to one entry per (mod, Minecraft version, source, mod version) and one spelling per mod (tools/compat/compact_mods.py, which every
# writer runs). Checked on a compacted copy: master's file may lag the bots' compacted copy on site-data until a maintainer runs site_data.sh pull.
sys.path.insert(0, str(ROOT / "tools" / "compat"))
import compact_mods  # noqa: E402
compacted = json.loads(json.dumps(mods))
compact_mods.compact(compacted)
seen, spell = set(), {}
for e in compacted["mods"]:
    k = (re.sub(r"[^a-z0-9]+", "", e["name"].lower()), e.get("mc", "1.7.10"), e.get("source") or "", str(e.get("version") or "").strip())
    check(k not in seen, f"mods.json has repeated entries for {k}: run tools/compat/compact_mods.py")
    seen.add(k)
    spell.setdefault(k[0], set()).add(e["name"])
for k, v in spell.items():
    check(len(v) == 1, f"mods.json spells {k} several ways: {sorted(v)}")

if errors:
    print("\n".join("FAIL " + e for e in errors))
    sys.exit(1)
print(f"site data ok: mods.json {sorted(mods_mc)}, probe.json {sorted(probe_mc)}, site knows {len(known)} versions")
