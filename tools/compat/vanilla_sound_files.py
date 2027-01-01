#!/usr/bin/env python3
"""Vanilla sound files of the older versions that 1.21.1 has under no such name, checked against vanilla-sound-files.tsv.

  python tools/compat/vanilla_sound_files.py

Reads Mojang's version manifest and asset indexes (names and content hashes; no sound is downloaded). An old name whose content 1.21.1 still has must be
in the table with a file of that content; what has no identical successor is printed. Exit code 1 when the table lacks a row or a target is gone.
The sound EVENT names are compared by the tests SoundNames1710Test and VanillaSoundStage1122Test."""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import json, os, sys, urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
TABLE = os.path.join(ROOT, "loader/src/main/resources/legacyconnector/resource/vanilla-sound-files.tsv")
VERSIONS = "1.7.10 1.8.9 1.9.4 1.10.2 1.11.2 1.12.2 1.13.2 1.14.4 1.15.2 1.16.5 1.17.1 1.18.2 1.19.2 1.20.1".split()


def get(url):
    with urllib.request.urlopen(url) as r:
        return json.load(r)


def main():
    urls = {v["id"]: v["url"] for v in get("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")["versions"]}

    def sounds(version):
        a = "minecraft/sounds/"
        objects = get(get(urls[version])["assetIndex"]["url"])["objects"]
        return {n[len(a):-4]: o["hash"] for n, o in objects.items() if n.startswith(a) and n.endswith(".ogg")}

    new = sounds("1.21.1")
    by_hash = {}
    for n, h in new.items():
        by_hash.setdefault(h, []).append(n)
    with open(TABLE, encoding="utf-8") as f:
        table = dict(l.rstrip("\n").split("\t") for l in f if l.strip() and l[0] != "#")
    gone = {}
    for v in VERSIONS:
        for n, h in sounds(v).items():
            if n not in new and n == n.lower():  # 1.7.10's few names with capitals cannot be asked for today
                gone[n] = (v, h)
    problems = [f"{a} -> {b}, which 1.21.1 does not have" for a, b in table.items() if b not in new]
    for n, (v, h) in sorted(gone.items()):
        if h in by_hash and new.get(table.get(n)) != h:
            problems.append(f"{n} (to {v}) is {' or '.join(by_hash[h])} and has no such row")
        elif h not in by_hash:
            print(f"no identical file: {n} (to {v})" + (f", row: {table[n]}" if n in table else ""))
    print(f"{len(gone)} old names, {len(table)} rows, {len(problems)} problems")
    print("\n".join(problems))
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
