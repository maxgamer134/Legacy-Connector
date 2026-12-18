#!/usr/bin/env python3
"""Chooses which jars of run-perfmods/ may be copied into a game's mods folder: a jar whose mandatory dependency (neoforge.mods.toml,
type="required" / mandatory=true) names a mod id that no jar of the set (or the game's mods folder) provides is skipped, with a printed line.

usage: perfmods_filter.py [--skip-present] <perfmods-dir> [<game-mods-dir>]     prints the jars to copy (one path per line); skipped ones go to stderr.

--skip-present (whole-pack runs, tools/dev/pack-shots.sh): the game's mods folder is read with its sub folders, and a performance jar is also
skipped when the pack already has one of its mods or a mod it cannot run beside (CONFLICTS: a pack on Embeddium keeps it, Sodium stays out).

Some mods crash without a mod their toml only lists as optional because their mixin configs or hooks need it (Iris Veil Compat without Veil,
Colorwheel without Flywheel once a shaderpack loads):
EXTRA_REQUIRES names those pairs.

Test runs must not touch the desktop. NEEDS_SHADERPACK names mods that only act on one shaderpack and otherwise reach outside the game
(EuphoriaPatcher copies a download link to the system clipboard when the Complementary pack is missing, with no setting to stop it): such a
jar is copied only when the game folder (the parent of <game-mods-dir>) has a matching entry in shaderpacks/.
"""
import json
import os
import re
import sys
import zipfile

try:
    import tomllib
except ImportError:  # Python < 3.11
    tomllib = None

# Always provided by the platform.
BUILTIN = {"minecraft", "neoforge", "forge", "javafml", "lowcodefml", "mixinextras", "mixin"}
# mod id -> ids that must be present although the toml marks them optional (mixin-only hard dependencies)
# Colorwheel (Iris + Flywheel) marks Flywheel optional, but its pipeline hooks load Flywheel classes as soon as Iris loads any shaderpack
# (NoClassDefFoundError dev/engine_room/flywheel/... from Iris.reload); its patcher only serves it.
EXTRA_REQUIRES = {"irisveil": {"veil"}, "colorwheel": {"flywheel"}, "colorwheel_patcher": {"colorwheel"}}
# performance mod id -> ids of mods doing the same job that a pack may bring instead (both in one game crash or fight over the same mixins)
# mod id -> regular expression a file or folder name in the game's shaderpacks/ must match for the mod to be copied
NEEDS_SHADERPACK = {"euphoria_patcher": re.compile(r"complementary", re.I)}
CONFLICTS = {"sodium": {"embeddium", "rubidium"}, "iris": {"oculus"}, "entityculling": set(), "modernfix": set()}


def _parse(text):
    """-> (provided ids, required ids) of one neoforge.mods.toml text."""
    if tomllib is None:
        return _parse_fallback(text)
    data = tomllib.loads(text)
    provided = {m["modId"] for m in data.get("mods", []) if "modId" in m}
    required = {}
    for owner, deps in data.get("dependencies", {}).items():
        for d in deps if isinstance(deps, list) else []:
            mandatory = str(d.get("type", "required" if d.get("mandatory", False) else "optional")).lower() == "required"
            if mandatory and "modId" in d:
                required.setdefault(owner, set()).add(d["modId"])
    return provided, required


def _parse_fallback(text):
    provided = set(re.findall(r'^\s*modId\s*=\s*"([^"]+)"', text.split("[[dependencies", 1)[0], re.M))
    required = {}
    for block in re.split(r"^\[\[dependencies\.", text, flags=re.M)[1:]:
        owner = block.split("]]", 1)[0]
        mod = re.search(r'modId\s*=\s*"([^"]+)"', block)
        typ = re.search(r'type\s*=\s*"([^"]+)"', block)
        mand = re.search(r"mandatory\s*=\s*true", block)
        if mod and ((typ and typ.group(1).lower() == "required") or (not typ and mand)):
            required.setdefault(owner, set()).add(mod.group(1))
    return provided, required


def read_jar(path):
    """-> (provided ids incl. jar-in-jar mods, {owner mod id: required ids}); unreadable jars provide and require nothing."""
    provided, required = set(), {}
    try:
        with zipfile.ZipFile(path) as z:
            names = z.namelist()
            if "META-INF/neoforge.mods.toml" in names:
                p, r = _parse(z.read("META-INF/neoforge.mods.toml").decode("utf-8", "replace"))
                provided |= p
                required.update(r)
            for n in names:  # jar-in-jar libraries that are mods themselves provide their ids
                if n.startswith("META-INF/jarjar/") and n.endswith(".jar"):
                    import io
                    try:
                        with zipfile.ZipFile(io.BytesIO(z.read(n))) as inner:
                            if "META-INF/neoforge.mods.toml" in inner.namelist():
                                provided |= _parse(inner.read("META-INF/neoforge.mods.toml").decode("utf-8", "replace"))[0]
                    except Exception:
                        pass
    except Exception:
        pass
    return provided, required


def select(jar_info, extra_provided=()):
    """jar_info: {jar: (provided, required)} -> (kept jars, {skipped jar: missing ids}); iterates until stable (a skipped jar stops providing)."""
    kept = dict(jar_info)
    skipped = {}
    while True:
        have = set(BUILTIN) | set(extra_provided)
        for p, _ in kept.values():
            have |= p
        changed = False
        for jar, (prov, req) in list(kept.items()):
            need = set()
            for owner in prov:
                need |= req.get(owner, set()) | EXTRA_REQUIRES.get(owner, set())
            if not prov:
                for r in req.values():
                    need |= r
            missing = sorted(need - have)
            if missing:
                skipped[jar] = missing
                del kept[jar]
                changed = True
        if not changed:
            return list(kept), skipped


def shaderpack_ok(provided, game_mods_dir):
    """-> None when the jar may be copied, else the reason (a mod of NEEDS_SHADERPACK without its shaderpack)."""
    for mod in sorted(provided):
        pattern = NEEDS_SHADERPACK.get(mod)
        if pattern is None:
            continue
        packs = os.path.join(os.path.dirname(os.path.abspath(game_mods_dir)), "shaderpacks") if game_mods_dir else None
        names = os.listdir(packs) if packs and os.path.isdir(packs) else []
        if not any(pattern.search(n) for n in names):
            return "%s acts only on a shaderpack matching /%s/, none in shaderpacks/" % (mod, pattern.pattern)
    return None


def main(argv):
    skip_present = "--skip-present" in argv
    argv = [a for a in argv if a != "--skip-present"]
    if len(argv) < 2:
        print(__doc__, file=sys.stderr)
        return 2
    jars = sorted(os.path.join(argv[1], f) for f in os.listdir(argv[1]) if f.endswith(".jar")) if os.path.isdir(argv[1]) else []
    extra = set()
    if len(argv) > 2 and os.path.isdir(argv[2]):
        if skip_present:
            for d, _, files in os.walk(argv[2]):
                for f in files:
                    if f.endswith(".jar") and os.path.join(d, f) not in jars:
                        extra |= read_jar(os.path.join(d, f))[0]
        else:
            for f in os.listdir(argv[2]):
                if f.endswith(".jar"):
                    extra |= read_jar(os.path.join(argv[2], f))[0]
    info = {j: read_jar(j) for j in jars}
    if skip_present:
        for j in list(info):
            prov = info[j][0]
            clash = sorted((prov & extra) | {c for p in prov for c in CONFLICTS.get(p, set()) if c in extra})
            if clash:
                print("perfmods: skipping %s (the pack has %s)" % (os.path.basename(j), ", ".join(clash)), file=sys.stderr)
                del info[j]
    for j in list(info):
        why = shaderpack_ok(info[j][0], argv[2] if len(argv) > 2 else None)
        if why:
            print("perfmods: skipping %s (%s)" % (os.path.basename(j), why), file=sys.stderr)
            del info[j]
    kept, skipped = select(info, extra)
    for j, missing in skipped.items():
        print("perfmods: skipping %s (needs %s, not present)" % (os.path.basename(j), ", ".join(missing)), file=sys.stderr)
    for j in kept:
        print(j)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
