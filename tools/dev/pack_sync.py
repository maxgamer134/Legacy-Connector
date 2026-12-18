#!/usr/bin/env python3
"""Mirrors a modpack's jars into a test game's mods folder (tools/dev/pack-shots.sh).

usage: pack_sync.py <pack> <game-dir> [--mc 1.20.1] [--copy <dir>]...

<pack> is a mods folder or a game/instance folder that has one (mods/ or minecraft/mods/). Its jars are mirrored into <game-dir>/mods with
their sub folders (mods/1.20.1/... stays mods/1.20.1/...); with --mc, a jar lying at the top of the pack that is not a NeoForge mod
(no META-INF/neoforge.mods.toml) goes to mods/<mc>/, so a plain Forge pack folder is hosted as that version. Only changed jars are copied
(size and modification time), hard-linked when the pack is on the same volume; jars the previous sync brought and the pack no longer has
are removed (the list is <game-dir>/.pack-mods.txt), anything else in mods/ is left alone (the performance mods, a mod added by hand).
--copy <dir> (repeatable: the pack's config/, defaultconfigs/, kubejs/...) copies the files of <dir> the game folder's folder of the same
name does not have yet (never overwrites: a test run's own settings win).

Prints one line: "pack <n> jars, <copied> copied, <removed> removed, set <hash>"; the hash names the mod set (paths and sizes), so a kept
test world can be tied to it.
"""
import argparse, hashlib, io, os, shutil, sys, zipfile
from pathlib import Path


def pack_mods_dir(pack):
    for cand in (pack / "mods", pack / "minecraft" / "mods", pack / ".minecraft" / "mods"):
        if cand.is_dir():
            return cand
    return pack if pack.is_dir() and any(pack.rglob("*.jar")) else None


def is_neoforge(jar):
    try:
        with zipfile.ZipFile(jar) as z:
            names = set(z.namelist())
            if "META-INF/neoforge.mods.toml" in names:
                return True
            if "META-INF/mods.toml" in names:
                return False
            # a pure Jar-in-Jar container (e.g. a language provider's "-all" jar): NeoForge when a nested jar is
            for n in names:
                if n.startswith("META-INF/jarjar/") and n.endswith(".jar"):
                    with z.open(n) as f, zipfile.ZipFile(io.BytesIO(f.read())) as inner:
                        if "META-INF/neoforge.mods.toml" in inner.namelist():
                            return True
            return False
    except (zipfile.BadZipFile, OSError):
        return False


def same(src, dst):
    try:
        a, b = src.stat(), dst.stat()
    except OSError:
        return False
    return a.st_size == b.st_size and int(a.st_mtime) == int(b.st_mtime)


def place(src, dst):
    dst.parent.mkdir(parents=True, exist_ok=True)
    if dst.exists():
        dst.unlink()
    try:
        os.link(src, dst)
    except OSError:
        shutil.copy2(src, dst)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("pack")
    ap.add_argument("game")
    ap.add_argument("--mc", default="")
    ap.add_argument("--copy", action="append", default=[])
    a = ap.parse_args()
    pack = Path(a.pack).resolve()
    game = Path(a.game).resolve()
    src_root = pack_mods_dir(pack)
    if src_root is None:
        print("no mods folder in %s" % pack, file=sys.stderr)
        return 2
    mods = game / "mods"
    mods.mkdir(parents=True, exist_ok=True)
    wanted = {}
    for jar in sorted(src_root.rglob("*.jar")):
        rel = jar.relative_to(src_root)
        if jar.name.lower().startswith("legacyconnector-"):
            continue  # a pack set up for the layer has its own copy of it: the run brings the build under test
        if len(rel.parts) == 1 and a.mc and not is_neoforge(jar):
            rel = Path(a.mc) / rel
        wanted[rel.as_posix()] = jar
    manifest = game / ".pack-mods.txt"
    before = set(manifest.read_text(encoding="utf-8").split("\n")) - {""} if manifest.exists() else set()
    removed = 0
    for rel in sorted(before - set(wanted)):
        p = mods / rel
        if p.exists():
            p.unlink()
            removed += 1
    copied = 0
    digest = hashlib.sha256()
    for rel, src in wanted.items():
        dst = mods / rel
        if not same(src, dst):
            place(src, dst)
            copied += 1
        digest.update(("%s\t%d\n" % (rel, src.stat().st_size)).encode())
    manifest.write_text("\n".join(sorted(wanted)) + "\n", encoding="utf-8")
    for d in a.copy:
        cfg = Path(d)
        if cfg.is_dir():
            for f in cfg.rglob("*"):
                if f.is_file():
                    out = game / cfg.name / f.relative_to(cfg)
                    if not out.exists():
                        out.parent.mkdir(parents=True, exist_ok=True)
                        shutil.copy2(f, out)
    print("pack %d jars, %d copied, %d removed, set %s" % (len(wanted), copied, removed, digest.hexdigest()[:12]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
