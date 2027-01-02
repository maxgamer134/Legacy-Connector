#!/usr/bin/env python3
"""
Mod classes of an older version that leave a member of a shim interface or abstract class without a body: each is an AbstractMethodError waiting
for its first call (the shim has the newest form of its version family, the jar was compiled against an older one).

Reads TRANSLATED jars (after the version's renames and bridges): the caches the layer writes under run*/.legacyconnector/cache, or any folder of such
jars. The source version comes from each jar's META-INF/legacyconnector/legacy-mods.json. The shim classes come from a compiled runtime (jar or class
folder). Translations made by an older build miss later bridges: check a finding against the current forward tables. A jar translated for a server has
its @SideOnly(CLIENT) methods stripped, so client-only members (getClientGuiElement, render handlers) of such a cache are not findings.

"of that version" is measured, not looked up: for each member, how many of the version's classes under that type implement it. 0 of many means the
version did not have it (answer it for them); when most do, the ones without it are more likely the mod's own error, and they are listed apart.

usage: python tools/compat/missing_interface_members.py [--shim <runtime.jar|classes dir>]... [<folder or jar>]...
  default shim: build/classes/java/main; default jars: every run*/.legacyconnector/cache of this checkout and its worktrees.
"""
import collections
import glob
import json
import os
import re
import struct
import sys
import zipfile

SHIM = "legacyconnector/"
ACC_STATIC, ACC_PRIVATE, ACC_INTERFACE, ACC_ABSTRACT = 0x8, 0x2, 0x200, 0x400


def parse(data):
    """(access, name, super, interfaces, {(name, desc): access}) of one class file."""
    if data[:4] != b"\xca\xfe\xba\xbe":
        return None
    count = struct.unpack_from(">H", data, 8)[0]
    pool = [None] * count
    i, k = 10, 1
    while k < count:
        tag = data[i]
        i += 1
        if tag == 1:
            n = struct.unpack_from(">H", data, i)[0]
            pool[k] = data[i + 2:i + 2 + n].decode("utf-8", "replace")
            i += 2 + n
        elif tag in (7, 8, 16, 19, 20):
            pool[k] = struct.unpack_from(">H", data, i)[0]
            i += 2
        elif tag == 15:
            i += 3
        elif tag in (5, 6):
            i += 8
            k += 1
        else:
            i += 4
        k += 1

    def u2():
        nonlocal i
        value = struct.unpack_from(">H", data, i)[0]
        i += 2
        return value

    access = u2()
    name = pool[pool[u2()]]
    sup = u2()
    sup = pool[pool[sup]] if sup else None
    interfaces = [pool[pool[u2()]] for _ in range(u2())]
    methods = {}
    for members in range(2):  # fields, then methods
        for _ in range(u2()):
            acc, n, d = u2(), pool[u2()], pool[u2()]
            for _ in range(u2()):
                u2()
                length = struct.unpack_from(">I", data, i)[0]
                i += 4 + length
            if members:
                methods[(n, d)] = acc
    return access, name, sup, interfaces, methods


def classes(path, prefix=""):
    """The parsed classes of a jar or class folder whose path starts with {@code prefix}."""
    if os.path.isdir(path):
        for root, _, files in os.walk(os.path.join(path, prefix)):
            for f in files:
                if f.endswith(".class"):
                    with open(os.path.join(root, f), "rb") as h:
                        c = parse(h.read())
                    if c:
                        yield c
        return
    with zipfile.ZipFile(path) as z:
        for e in z.namelist():
            if e.startswith(prefix) and e.endswith(".class"):
                c = parse(z.read(e))
                if c:
                    yield c


def source_version(jar):
    try:
        with zipfile.ZipFile(jar) as z:
            meta = json.loads(z.read("META-INF/legacyconnector/legacy-mods.json"))
    except (KeyError, OSError, ValueError, zipfile.BadZipFile):
        return None
    mods = meta.get("mods") or [{}]
    return mods[0].get("sourceVersion") or meta.get("version")


def newest_per_mod(paths):
    """{version: {mod jar name: path}}: a jar cached by several builds counts once, in its newest translation."""
    best = {}
    for p in paths:
        found = [p] if p.endswith(".jar") else glob.glob(os.path.join(p, "*.jar"))
        for jar in found:
            version = source_version(jar)
            if not version:
                continue
            base = re.sub(r"(-split)?-[0-9a-f]{16}.*", "", os.path.basename(jar))
            key = (version, base + ("+split" if "-split-" in jar else ""))
            if key not in best or os.path.getmtime(best[key]) < os.path.getmtime(jar):
                best[key] = jar
    out = collections.defaultdict(dict)
    for (version, base), jar in best.items():
        out[version][base] = jar
    return out


def default_jars():
    top = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
    m = re.match(r"(.*?)[\\/]\.claude[\\/]worktrees[\\/]", top)
    top = m.group(1) if m else top
    out = []
    for pattern in ("run*/.legacyconnector/cache", "run*/*/.legacyconnector/cache", ".claude/worktrees/*/run*/.legacyconnector/cache",
                    ".claude/worktrees/*/run*/*/.legacyconnector/cache"):
        out += glob.glob(os.path.join(top, pattern))
    return out


def scan(shim, mods):
    """
    {(type, member, desc): (missing {mod: [class]}, how many classes under the type have the member)} for one version's mod classes.
    {@code shim}, {@code mods}: {class name: parsed class}; mods carry their jar as a sixth entry.
    """
    every = dict(mods)
    every.update(shim)
    missing = collections.defaultdict(lambda: collections.defaultdict(list))
    have = collections.Counter()
    for access, name, sup, interfaces, methods, jar in mods.values():
        if access & (ACC_INTERFACE | ACC_ABSTRACT):
            continue
        chain, at = [], name
        while at in every:
            chain.append(every[at])
            at = every[at][2]
        if at not in (None, "java/lang/Object"):
            continue  # a class that cannot be seen here may have the body
        types, todo = set(), [i for c in chain for i in c[3]]
        while todo:
            i = todo.pop()
            if i in every and i not in types:
                types.add(i)
                todo += every[i][3]
        bodies = set()
        for c in chain:
            bodies |= {m for m, a in c[4].items() if not a & (ACC_ABSTRACT | ACC_STATIC | ACC_PRIVATE)}
        for i in types:
            bodies |= {m for m, a in every[i][4].items() if not a & (ACC_ABSTRACT | ACC_STATIC)}
        for t in types | {c[1] for c in chain[1:]}:
            if not t.startswith(SHIM) or t not in shim:
                continue
            for member, a in shim[t][4].items():
                if not a & ACC_ABSTRACT or a & ACC_STATIC:
                    continue
                if member in bodies:
                    have[(t, member[0], member[1])] += 1
                else:
                    missing[(t, member[0], member[1])][jar].append(name)
    return {k: (v, have[k]) for k, v in missing.items()}


def short(s):
    return re.sub(r"legacyconnector/(v[\w]+)/", r"\1:", s).replace("net/minecraft/", "mc/").replace("net/minecraftforge/", "forge/")


def main(argv):
    shims, jars = [], []
    while argv:
        a = argv.pop(0)
        if a == "--shim":
            shims.append(argv.pop(0))
        else:
            jars.append(a)
    if not shims:
        shims = [os.path.join(os.path.dirname(__file__), "..", "..", "build", "classes", "java", "main")]
    shim = {}
    for s in shims:
        for c in classes(s, SHIM):
            shim[c[1]] = c
    if not shim:
        sys.exit("no shim classes in " + ", ".join(shims))
    versions = newest_per_mod(jars or default_jars())
    for version in sorted(versions, key=lambda v: [int(x) if x.isdigit() else 0 for x in re.split(r"[._]", v)]):
        mods = {}
        for base, jar in sorted(versions[version].items()):
            for c in classes(jar):
                mods.setdefault(c[1], c + (base,))
        found = scan(shim, mods)
        print("\n== %s: %d jars, %d classes" % (version, len(versions[version]), len(mods)))
        for lower in (False, True):
            rows = [(k, v) for k, v in found.items() if (v[1] > sum(map(len, v[0].values()))) == lower]
            if lower and rows:
                print("  -- most classes of this version have these: more likely the mods' own errors")
            for (t, n, d), (by_mod, having) in sorted(rows, key=lambda r: (-len(r[1][0]), r[0])):
                count = sum(map(len, by_mod.values()))
                sample = ", ".join("%s (%s)" % (j[:30], c[0].rsplit("/", 1)[-1]) for j, c in sorted(by_mod.items())[:3])
                print("  %s.%s%s: %d mods, %d classes without, %d with: %s" % (short(t), n, short(d), len(by_mod), count, having, sample))


if __name__ == "__main__":
    main(sys.argv[1:])
