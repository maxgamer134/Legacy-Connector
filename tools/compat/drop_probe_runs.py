#!/usr/bin/env python3
"""Removes the rows of a wrong probe run from docs/data/probe.json, and afterwards lists what is left of that run in docs/data/mods.json.

  python tools/compat/drop_probe_runs.py --version 0.6.2-nightly.50.8e72a72 --mc 1.7.10,1.12.2            # dry run: shows the rows, writes nothing
  python tools/compat/drop_probe_runs.py --version 0.6.2-nightly.50.8e72a72 --mc 1.7.10,1.12.2 --write
  python tools/compat/drop_probe_runs.py --version 0.6.2-nightly.50.8e72a72 --mc 1.7.10,1.12.2 --leftovers # after the new probe: exit 1 if entries remain

Only the per-run history changes. The mods' entries stay until the next probe replaces them (probe.py merge), so the site never loses a mod in between.
Work on the copies of the site-data branch: bash tools/compat/site_data.sh pull first, push after.
"""
import argparse
import json
import pathlib
import sys

DATA = pathlib.Path(__file__).resolve().parents[2] / "docs" / "data"


def split_runs(history, version, mcs):
    """(kept, dropped) runs: dropped are those of exactly this layer version and one of these Minecraft versions."""
    drop = [r for r in history["runs"] if r.get("version") == version and r["mc"] in mcs]
    return [r for r in history["runs"] if not any(r is d for d in drop)], drop


def compared_with(kept, run):
    """The run the next probe of this version is compared with once `run` is gone (probe.previous_runs)."""
    same = [r for r in kept if r["mc"] == run["mc"] and r.get("mods") and (r.get("source") or "local") == (run.get("source") or "local")]
    return max(same, key=lambda r: (r["date"], r["version"]), default=None)


def leftovers(mods, version, mcs):
    """Entries of mods.json still written by that run."""
    return [e for e in mods["mods"] if e.get("source") == "probe" and e.get("mc", "1.7.10") in mcs and f" {version}:" in (e.get("notes") or "")]


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--version", required=True, help="layer version of the run, exactly as in probe.json")
    ap.add_argument("--mc", required=True, help="Minecraft versions, comma separated")
    ap.add_argument("--data", default=str(DATA), help="folder of probe.json and mods.json")
    ap.add_argument("--write", action="store_true", help="write probe.json (default: dry run)")
    ap.add_argument("--leftovers", action="store_true", help="only list the entries of mods.json that still come from that run")
    a = ap.parse_args()
    sys.stdout.reconfigure(errors="replace")   # mod names a Windows console code page lacks
    mcs = {m.strip() for m in a.mc.split(",") if m.strip()}
    data = pathlib.Path(a.data)
    if a.leftovers:
        left = leftovers(json.loads((data / "mods.json").read_text(encoding="utf-8")), a.version, mcs)
        for e in left:
            print(f"  {e.get('mc', '1.7.10')} {e['name']} {e.get('version', '')}: {e['status']}")
        print(f"{len(left)} entr(ies) of mods.json still from {a.version}")
        sys.exit(1 if left else 0)
    path = data / "probe.json"
    history = json.loads(path.read_text(encoding="utf-8"))
    kept, drop = split_runs(history, a.version, mcs)
    for r in drop:
        before = compared_with(kept, r)
        print(f"  drop {r['mc']} {r['date']} {r['version']} ({r.get('source') or 'local'}, {len(r.get('mods') or [])} mods); the next run is compared with "
              + (f"{before['date']} {before['version']}" if before else "nothing"))
    for mc in sorted(mcs - {r["mc"] for r in drop}):
        print(f"  no run of {a.version} for {mc}")
    if a.write and drop:
        history["runs"] = kept
        path.write_text(json.dumps(history, indent=1, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")
    print(f"{len(drop)} run(s) " + ("dropped" if a.write else "would be dropped (dry run, --write to do it)") + f", {len(kept)} kept")


if __name__ == "__main__":
    main()
