#!/usr/bin/env python3
"""Takes out of the published data what the automated results no longer hold (dry run by default):

  probe.json  runs of the source atm9; local runs (no source) of a Minecraft version that has Modrinth or MCArchive runs; the "obsolete" and
              "native" rows and counts of every run
  mods.json   probe entries of 1.20.1 dated before 2026-12-09 (the local pack's); "native" entries stay, the mod search answers
              "use the native 1.21.1 version" with them

The same rules as withoutLocalRuns, withoutPackResults and withoutSkipped of docs/assets/site.js (there a local run only yields to Modrinth runs).

  python tools/compat/clean_site_data.py [--data DIR]            # shows what would go
  python tools/compat/clean_site_data.py [--data DIR] --write

Work on the copies of the site-data branch (bash tools/compat/site_data.sh pull first, push after), and not while a probe runs: its push would put
the old entries back.
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import argparse, collections, json, pathlib

DATA = pathlib.Path(__file__).resolve().parents[2] / "docs" / "data"
SKIPPED = ("obsolete", "native")
PACK_UNTIL = "2026-12-09"


def clean_runs(history):
    """Cleans history["runs"] in place; returns the counts of what went."""
    gone = collections.Counter()
    downloaded = {r["mc"] for r in history["runs"] if r.get("source") in ("modrinth", "mcarchive")}
    kept = []
    for r in history["runs"]:
        if r.get("source") == "atm9":
            gone["atm9 runs"] += 1
            continue
        if (r.get("source") or "local") == "local" and r["mc"] in downloaded:
            gone["local runs"] += 1
            continue
        for k in SKIPPED:
            if k in (r.get("counts") or {}):
                gone[f"{k} counted"] += r["counts"].pop(k)
        rows = r.get("mods") or []
        left = [m for m in rows if m[2] not in SKIPPED]
        if len(left) < len(rows):
            gone["rows"] += len(rows) - len(left)
            r["mods"] = left
        kept.append(r)
    history["runs"] = kept
    return gone


def clean_mods(data):
    """Cleans data["mods"] in place; returns the counts of what went."""
    gone = collections.Counter()
    kept = []
    for e in data["mods"]:
        if e.get("source") == "probe" and e.get("mc") == "1.20.1" and (e.get("date") or "") < PACK_UNTIL and e.get("status") != "native":
            gone["1.20.1 pack entries"] += 1
        else:
            kept.append(e)
    data["mods"] = kept
    return gone


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--data", default=str(DATA), help="folder of probe.json and mods.json")
    ap.add_argument("--write", action="store_true", help="write the files (default: dry run)")
    a = ap.parse_args()
    for name, clean, key in (("probe.json", clean_runs, "runs"), ("mods.json", clean_mods, "mods")):
        path = pathlib.Path(a.data) / name
        data = json.loads(path.read_text(encoding="utf-8"))
        before = len(data[key])
        gone = clean(data)
        print(f"{name}: {before} -> {len(data[key])} {key}; " + (", ".join(f"{v} {k}" for k, v in sorted(gone.items())) or "nothing to take out"))
        if a.write and gone:
            path.write_text(json.dumps(data, indent=1, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")
    if not a.write:
        print("dry run, --write to do it")


if __name__ == "__main__":
    main()
