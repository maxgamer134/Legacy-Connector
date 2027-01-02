#!/usr/bin/env python3
"""Compaction of docs/data/mods.json: one entry per (mod, Minecraft version, source, mod version), the newest, and one spelling per mod.

Every probe / corpus / client run appends entries, so the file kept exact repeats and old results beside new ones (the site then showed the
old result when it was the more common one). Scripts that write mods.json call compact(data) before writing, or save(data) to compact
and write in one step:
  * entries with the same normalised name, Minecraft version, source ("" = the maintainer's hand-written entries) and mod version collapse into the
    newest one (by date; on the same date the one later in the file);
  * names that differ only in spelling ("Ender IO" / "EnderIO", "Modular UI" / "ModularUI", "TreeCapitator" / "Treecapitator") get the most
    frequent spelling (a spelling with a space wins a tie), so the site shows one name.
usage: compact_mods.py [mods.json] [--dry-run]     (compacts the file in place)
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import collections, json, pathlib, re, sys
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import leave_out  # noqa: E402

DATA = pathlib.Path(__file__).resolve().parents[2] / "docs" / "data" / "mods.json"


def norm(s):
    return re.sub(r"[^a-z0-9]+", "", str(s or "").lower())


def key(e):
    return (norm(e.get("name")), e.get("mc", "1.7.10"), e.get("source") or "", str(e.get("version") or "").strip())


def compact(data):
    """Compacts data["mods"] in place; returns (entries removed, names unified)."""
    data.update(leave_out.clean(data))  # every writer of mods.json passes here
    mods = data["mods"]
    spellings = collections.defaultdict(collections.Counter)
    for e in mods:
        spellings[norm(e.get("name"))][e.get("name")] += 1
    canon = {n: max(c.items(), key=lambda kv: (kv[1], " " in kv[0], kv[0]))[0] for n, c in spellings.items()}
    unified = 0
    for e in mods:
        c = canon[norm(e.get("name"))]
        if e.get("name") != c:
            e["name"] = c
            unified += 1
    newest = {}
    for i, e in enumerate(mods):
        k = key(e)
        if k not in newest or (e.get("date") or "", i) >= (mods[newest[k]].get("date") or "", newest[k]):
            newest[k] = i
    keep = set(newest.values())
    removed = len(mods) - len(keep)
    data["mods"] = [e for i, e in enumerate(mods) if i in keep]
    return removed, unified


def save(data, path=DATA):
    """Compacts data and writes it to path (mods.json by default); returns compact()'s (entries removed, names unified).
    A script that adds rows saves through this, so a row under a new spelling of a known mod never reaches the file."""
    result = compact(data)
    pathlib.Path(path).write_text(json.dumps(data, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
    return result


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    path = pathlib.Path(args[0]) if args else DATA
    data = json.loads(path.read_text(encoding="utf-8"))
    before = len(data["mods"])
    if "--dry-run" in sys.argv:
        removed, unified = compact(data)
    else:
        removed, unified = save(data, path)
    print(f"{before} -> {len(data['mods'])} entries ({removed} repeated/older removed, {unified} names unified)")


if __name__ == "__main__":
    main()
