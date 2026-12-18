#!/usr/bin/env python3
"""Builds a server-test batch: copies seed jars (name fragments) of a mods folder plus the jars providing their required dependencies
(closure) into a target folder (run-subtest/mods/1.20.1, run-subtest/mods/1.12.2, ...).

usage: make_batch_1201.py [--legacy] <source mods dir> <target dir> <name-fragment>...
The source mods are read only. Target is emptied first.

Dependencies come from META-INF/mods.toml (1.13+ jars) or, for pre-1.13 FML jars (1.12.2, 1.7.10; also with --legacy), from
@Mod(modid, dependencies) of the jar's classes and the mcmod.info lists (requiredMods, dependencies), with the rules of the loader's
LegacyDependencies: "required-after:a@[1,);required-before:b" (required-* kinds count; required-client is skipped, as on a server),
@API(provides) counts as a provided id.
"""
import json, os, re, shutil, struct, sys, zipfile

SKIP_DEPS = {"minecraft", "forge", "neoforge", "java", "fml", "minecraftforge", "mcp", "*"}
MOD_ANNOTATIONS = {"Lnet/minecraftforge/fml/common/Mod;", "Lcpw/mods/fml/common/Mod;"}
API_ANNOTATIONS = {"Lnet/minecraftforge/fml/common/API;", "Lcpw/mods/fml/common/API;"}
NEXT_INSTRUCTION = re.compile(r"\s*(?:client-|server-)?(?:required-)?(?:after|before|required)\s*:")


def toml_info(text):
    provided, deps = set(), set()
    for b in re.split(r"(?m)^\s*\[\[", text):
        if b.startswith("mods]]"):
            m = re.search(r'modId\s*=\s*["\']([^"\']+)', b)
            if m:
                provided.add(m.group(1))
        elif b.startswith("dependencies."):
            m = re.search(r'modId\s*=\s*["\']([^"\']+)', b)
            mand = re.search(r'mandatory\s*=\s*(true|false)', b)
            typ = re.search(r'type\s*=\s*["\'](\w+)', b)
            required = (mand is None or mand.group(1) == "true") if typ is None else typ.group(1).lower() == "required"
            if m and required:
                deps.add(m.group(1))
    return provided, deps


# ---- pre-1.13 FML: @Mod in class files, mcmod.info ----

def split_top(s):
    """LegacyDependencies.splitTop: ';' outside brackets, or a comma that starts another instruction."""
    out, depth, start = [], 0, 0
    for i, c in enumerate(s):
        if c in "[(":
            depth += 1
        elif c in "])" and depth > 0:
            depth -= 1
        elif depth == 0 and (c == ";" or c == "," and NEXT_INSTRUCTION.match(s, i + 1)):
            out.append(s[start:i])
            start = i + 1
    out.append(s[start:])
    return out


def legacy_required(dependencies):
    """Required ids of a legacy dependency string (required-client entries skipped: the batch is for a server)."""
    out = set()
    for part in split_top(dependencies or ""):
        part = part.strip()
        colon = part.find(":")
        if colon <= 0:
            continue
        kind, target = part[:colon].strip().lower(), part[colon + 1:].strip()
        target = target.split("@", 1)[0].strip()
        if target and kind.startswith("required") and not kind.endswith("client"):
            out.add(target)
    return out


class _Reader:
    def __init__(self, data):
        self.d, self.p = data, 0

    def u1(self):
        self.p += 1
        return self.d[self.p - 1]

    def u2(self):
        self.p += 2
        return struct.unpack_from(">H", self.d, self.p - 2)[0]

    def u4(self):
        self.p += 4
        return struct.unpack_from(">I", self.d, self.p - 4)[0]


def class_annotations(data):
    """[(type descriptor, {name: value})] of the class's runtime-visible annotations (string, array of strings and nested values kept as is)."""
    r = _Reader(data)
    if r.u4() != 0xCAFEBABE:
        return []
    r.u2(), r.u2()
    count = r.u2()
    utf = {}
    i = 1
    while i < count:
        tag = r.u1()
        if tag == 1:
            n = r.u2()
            utf[i] = r.d[r.p:r.p + n].decode("utf-8", "replace")
            r.p += n
        elif tag in (3, 4):
            r.p += 4
        elif tag in (5, 6):
            r.p += 8
            i += 1
        elif tag in (7, 8, 16, 19, 20):
            r.p += 2
        elif tag in (9, 10, 11, 12, 17, 18):
            r.p += 4
        elif tag == 15:
            r.p += 3
        else:
            return []
        i += 1
    r.p += 6
    interfaces = r.u2()
    r.p += 2 * interfaces
    for _ in range(2):  # fields, methods
        for _ in range(r.u2()):
            r.p += 6
            for _ in range(r.u2()):
                r.p += 2
                length = r.u4()
                r.p += length
    out = []
    for _ in range(r.u2()):
        name = utf.get(r.u2())
        length = r.u4()
        end = r.p + length
        if name == "RuntimeVisibleAnnotations":
            for _ in range(r.u2()):
                out.append(_annotation(r, utf))
        r.p = end
    return out


def _annotation(r, utf):
    typ = utf.get(r.u2())
    values = {}
    for _ in range(r.u2()):
        key = utf.get(r.u2())
        values[key] = _element(r, utf)
    return typ, values


def _element(r, utf):
    tag = chr(r.u1())
    if tag == "s":
        return utf.get(r.u2())
    if tag in "BCDFIJSZc":
        r.u2()
        return None
    if tag == "e":
        r.u2(), r.u2()
        return None
    if tag == "@":
        return _annotation(r, utf)
    if tag == "[":
        return [_element(r, utf) for _ in range(r.u2())]
    return None


def legacy_info(z):
    provided, deps = set(), set()
    for name in z.namelist():
        if not name.endswith(".class"):
            continue
        data = z.read(name)
        if not any(a.encode()[1:-1] in data for a in MOD_ANNOTATIONS | API_ANNOTATIONS):
            continue
        try:
            annotations = class_annotations(data)
        except (struct.error, IndexError):
            continue
        for typ, values in annotations:
            if typ in MOD_ANNOTATIONS and isinstance(values.get("modid"), str):
                provided.add(values["modid"])
                deps |= legacy_required(values.get("dependencies"))
            elif typ in API_ANNOTATIONS and isinstance(values.get("provides"), str):
                provided.add(values["provides"])
    if "mcmod.info" in z.namelist():
        try:
            info = json.loads(z.read("mcmod.info").decode("utf-8", "replace"), strict=False)
        except ValueError:
            info = None
        entries = info.get("modList", []) if isinstance(info, dict) else info if isinstance(info, list) else []
        for e in entries:
            if not isinstance(e, dict):
                continue
            # mcmod.info's modid only counts for a mod the classes declare too (it is often a stale copy), but its required lists do
            if isinstance(e.get("modid"), str) and not provided:
                provided.add(e["modid"])
            if e.get("useDependencyInformation") in (True, "true"):
                for d in e.get("requiredMods") or []:
                    if isinstance(d, str):
                        deps.add(d.split("@", 1)[0].strip())
    if not provided:
        # a core mod whose container is built in code (a DummyModContainer, no @Mod): the jar's name up to its version stands for its id
        m = re.match(r"([A-Za-z][A-Za-z_]*?)[-_ ]?(?:v?\d|mc|1\.|$)", os.path.basename(z.filename or ""))
        if m:
            provided.add(m.group(1).lower())
    return provided, deps


def mod_info(path, legacy=False):
    """Returns (set of provided mod ids, set of required dep ids)."""
    try:
        with zipfile.ZipFile(path) as z:
            names = set(z.namelist())
            if not legacy and "META-INF/mods.toml" in names and "mcmod.info" not in names:
                return toml_info(z.read("META-INF/mods.toml").decode("utf-8", "replace"))
            if legacy or "mcmod.info" in names or "META-INF/mods.toml" not in names:
                return legacy_info(z)
            return toml_info(z.read("META-INF/mods.toml").decode("utf-8", "replace"))
    except (zipfile.BadZipFile, OSError):
        return set(), set()


def main():
    args = sys.argv[1:]
    legacy = "--legacy" in args
    args = [a for a in args if a != "--legacy"]
    src, dst, frags = args[0], args[1], [f.lower() for f in args[2:]]
    jars = sorted(f for f in os.listdir(src) if f.endswith(".jar"))
    info = {j: mod_info(os.path.join(src, j), legacy) for j in jars}
    by_id = {}
    for j, (prov, _) in info.items():
        for p in prov:
            by_id.setdefault(p.lower(), j)
    chosen = [j for j in jars if any(f in j.lower() for f in frags)]
    seen = set(chosen)
    queue = list(chosen)
    missing = set()
    while queue:
        j = queue.pop()
        for d in info[j][1]:
            if d.lower() in SKIP_DEPS:
                continue
            owner = by_id.get(d.lower())
            if owner is None:
                missing.add(d)
            elif owner not in seen:
                seen.add(owner)
                queue.append(owner)
    if os.path.isdir(dst):
        shutil.rmtree(dst)
    os.makedirs(dst)
    for j in sorted(seen):
        shutil.copy2(os.path.join(src, j), os.path.join(dst, j))
    print(f"{len(chosen)} seeds, {len(seen)} jars copied to {dst}; dependencies not in the source: {sorted(missing)}")
    for j in sorted(seen):
        print("  ", j, "(dep)" if j not in chosen else "")


if __name__ == "__main__":
    main()
