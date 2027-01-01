#!/usr/bin/env python3
"""Offline delta scan of Minecraft 1.20.2 to 1.20.6 jars (Forge and NeoForge) against the 1.21.1 host (no Gradle, no game).

usage: delta_120x.py <corpus> --work <dir> [--host <jar or classpath list file> ...] [--top 40] [--json out.json]

<corpus> holds <release>/<forge|neoforge>/*.jar (tools/compat/fetch_probe_mods.py <release> <dir> --loader <loader> --without 1.21.1 1.20.1).
--host: the 1.21.1 classes; default build/moddev of the repository (the merged NeoForge jar and the jars of its server class path).
<work> caches the MCPConfig and Mojang files that name the SRG ids of Forge 1.20.2 to 1.20.4; nothing there is committed.

Every reference of a jar to a class or member of Minecraft, Blaze3D, Forge or NeoForge is looked up in the host. A missing one is "covered" when a row of
the 1.20.1 tables (legacyconnector/forward/1.20.1) is keyed on it, so the existing stage would answer it, and "new" when none is.
"""
import argparse, collections, json, pathlib, re, sys, urllib.request, zipfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from forward_delta_mojang import parse_class, Mojang, fetch  # noqa: E402

ROOT = pathlib.Path(__file__).resolve().parents[2]
TABLES = ROOT / "loader/src/main/resources/legacyconnector/forward/1.20.1"
MCP = "https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_config"
MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
CHECKED = ("net/minecraft/", "com/mojang/blaze3d/", "net/minecraftforge/", "net/neoforged/")
# Forge 1.20.6 and NeoForge run on Mojang names; these Forge releases are compiled to SRG ids
SRG_RELEASES = ("1.20.2", "1.20.3", "1.20.4")


def srg_names(work, release):
    """{SRG id: Mojang name} of one release, joined through the obfuscated names (MCPConfig joined.tsrg and Mojang's client.txt)."""
    cache = work / release / "srg.json"
    if cache.exists():
        return json.loads(cache.read_text())
    meta = fetch(f"{MCP}/maven-metadata.xml", work / "mcp_config.xml").read_text()
    build = max(v for v in re.findall(r"<version>([^<]+)</version>", meta) if re.fullmatch(re.escape(release) + r"-\d{8}\.\d+", v))
    mcp = fetch(f"{MCP}/{build}/mcp_config-{build}.zip", work / release / "mcp.zip")
    manifest = json.loads(fetch(MANIFEST, work / "manifest.json").read_text())
    url = next(v["url"] for v in manifest["versions"] if v["id"] == release)
    version = json.loads(fetch(url, work / release / "meta.json").read_text())
    moj = Mojang(fetch(version["downloads"]["client_mappings"]["url"], work / release / "client.txt").read_text(encoding="utf-8"))

    def obf(desc):
        return re.sub(r"L([^;]+);", lambda m: "L" + moj.moj2obf.get(m.group(1), m.group(1)) + ";", desc)
    names = {}
    for owner, members in moj.members.items():
        for kind, name, desc, short in members:
            names[(moj.moj2obf[owner], short, obf(desc) if kind == "M" else None)] = name
    out, owner = {}, None
    for line in zipfile.ZipFile(mcp).read("config/joined.tsrg").decode().splitlines()[1:]:
        f = line.split()
        if not line.startswith("\t"):
            owner = f[0]
        elif not line.startswith("\t\t"):
            key = (owner, f[0], f[1]) if len(f) == 4 else (owner, f[0], None)
            srg = f[-2]
            if key in names and re.fullmatch(r"[mf]_\d+_", srg):
                out[srg] = names[key]
    cache.write_text(json.dumps(out))
    return out


def host_jars(given):
    if not given:
        moddev = ROOT / "build/moddev"
        if not moddev.exists():
            moddev = next((p / "build/moddev" for p in ROOT.parents if (p / "build/moddev/artifacts").exists()), moddev)
        given = sorted(moddev.glob("artifacts/neoforge-*-merged.jar"))[-1:] + sorted(moddev.glob("serverSubTestLegacyClasspath.txt"))
    for g in given:
        g = pathlib.Path(g)
        if g.suffix == ".txt":
            yield from (pathlib.Path(line) for line in g.read_text().splitlines() if line.endswith(".jar") and pathlib.Path(line).exists())
        else:
            yield g
    # NeoForge's own classes, which the server class path does not list
    yield from sorted(pathlib.Path.home().glob(".gradle/caches/modules-2/files-2.1/net.neoforged/neoforge/21.1.*/*/neoforge-*-universal.jar"))[-1:]


def load_host(given):
    """{class: (super, interfaces, methods {(name, desc)}, fields {name})}"""
    classes = {}
    for jar in host_jars(given):
        with zipfile.ZipFile(jar) as z:
            for n in z.namelist():
                if not n.endswith(".class") or not n.startswith(("net/", "com/mojang/")) or n[:-6] in classes:
                    continue
                name, sup, itf, methods, fields, _, _ = parse_class(z.read(n))
                classes[name] = (sup, itf, {(m, d) for m, d, _ in methods}, {f for f, _, _ in fields})
    return classes


def find(classes, owner, name, desc):
    """"ok", "sig" (the name with other parameters only) or "member"; "ok" when the walk leaves what is known."""
    seen, todo, sig, unknown = set(), [owner], False, False
    while todo:
        c = todo.pop()
        if c in seen:
            continue
        seen.add(c)
        if c not in classes:
            unknown |= c != "java/lang/Object" and (not c.startswith("java/") or name not in ("<init>",))
            continue
        sup, itf, methods, fields = classes[c]
        if desc.startswith("("):
            if (name, desc) in methods:
                return "ok"
            sig |= any(m == name for m, _ in methods)
            if name == "<init>":
                break
        elif name in fields:
            return "ok"
        todo += [s for s in [sup] + itf if s]
    if unknown:
        return "ok"
    return "sig" if sig else "member"


class Rows:
    """The keys of the 1.20.1 tables: what the existing stage answers."""

    def __init__(self, host):
        self.host = host
        self.classes, self.members = set(), set()
        # Forge classes the layer itself carries for 1.20.1
        for layer in ("v1_20_1", "v1_20_4"):
            facades = ROOT / "src/main/java/legacyconnector" / layer
            for f in facades.rglob("*.java"):
                name = f.relative_to(facades).as_posix()[:-5]
                nested = re.findall(r"(?:class|interface|enum|record|@interface)\s+(\w+)", f.read_text(encoding="utf-8"))[1:]
                self.classes.update([name] + [f"{name}${n}" for n in nested])

        def rows(name):
            p = TABLES / name
            return [l.split("\t") for l in p.read_text(encoding="utf-8").splitlines() if l and not l.startswith("#")] if p.exists() else []
        for name in ("mc-classes.tsv", "lib-classes.tsv", "forge-curated-renames.tsv", "forge-event-renames.tsv", "forge-fml-renames.tsv"):
            self.classes.update(r[0] for r in rows(name) if len(r) > 1)
        for name in ("mc-members.tsv", "mc-calls.tsv", "mc-fields.tsv", "mc-bridges.tsv", "lib-members.tsv", "lib-calls.tsv", "forge-members.tsv"):
            self.members.update((r[0], r[1].split("(")[0]) for r in rows(name) if len(r) > 1)
        for r in rows("forge-call-rewrites.tsv"):
            m = re.match(r"([\w/$]+)\.([\w<>$]+)\(", r[0])
            if m:
                self.members.add((m.group(1), m.group(2)))

    def covers(self, kind, owner, name):
        if kind == "class":
            return owner in self.classes
        todo, seen = [owner], set()
        while todo:
            c = todo.pop()
            if c in seen:
                continue
            seen.add(c)
            if c in self.classes or (c, name) in self.members:
                return True
            if c in self.host:
                todo += [x for x in [self.host[c][0]] + self.host[c][1] if x]
        return False


def scan(jar, classes, srg):
    """The missing references of one jar as (kind, owner, name, descriptor)."""
    own, refs, missing = {}, set(), set()
    with zipfile.ZipFile(jar) as z:
        for n in z.namelist():
            if not n.endswith(".class") or n.startswith("META-INF/"):
                continue
            try:
                name, sup, itf, methods, fields, r, _ = parse_class(z.read(n))
            except Exception:
                continue
            own[name] = (sup, itf, {(m, d) for m, d, _ in methods}, {f for f, _, _ in fields})
            refs.update(r)
    known = collections.ChainMap(own, classes)
    for kind, owner, name, desc in refs:
        if owner is None:
            continue
        types = [owner.lstrip("[")[1:-1] if owner.startswith("[L") else owner]
        if desc:
            types += re.findall(r"L([^;<]+);", desc)
        for t in types:
            if t.startswith(CHECKED) and t not in known and not t.startswith("net/minecraft/class_"):
                missing.add(("class", t, "", ""))
        if kind == "C" or not types[0] in known and not types[0].startswith(CHECKED):
            continue
        if owner not in known or owner.startswith("[") or owner.startswith("net/minecraft/class_"):
            continue
        name = srg.get(name, name)
        # a member of the mod's own class counts only when the mod does not declare it: then it is inherited, maybe from the game
        state = find(known, owner, name, desc)
        if state != "ok" and (owner.startswith(CHECKED) or re.fullmatch(r"[mf]_\d+_", name)):
            missing.add((state, owner, name, desc))
    return missing


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("corpus", type=pathlib.Path)
    ap.add_argument("--work", type=pathlib.Path, required=True)
    ap.add_argument("--host", nargs="*")
    ap.add_argument("--top", type=int, default=40)
    ap.add_argument("--json", type=pathlib.Path)
    a = ap.parse_args()
    classes = load_host(a.host)
    rows = Rows(classes)
    result, hits = {}, collections.defaultdict(set)
    for release in sorted(p for p in a.corpus.iterdir() if p.is_dir()):
        srg = srg_names(a.work, release.name) if release.name in SRG_RELEASES else {}
        for loader in sorted(p for p in release.iterdir() if p.is_dir()):
            jars = sorted(loader.glob("*.jar"))
            new_by_jar, covered = [], set()
            for jar in jars:
                missing = scan(jar, classes, srg if loader.name == "forge" else {})
                # an inherited member of a mod's own class is looked up from its game parents
                new = {m for m in missing if not rows.covers(m[0], m[1], m[2])}
                covered |= missing - new
                new_by_jar.append(len(new))
                for m in new:
                    hits[(loader.name,) + m].add((release.name, jar.name))
            new_all = {k[1:] for k, v in hits.items() if k[0] == loader.name and any(r == release.name for r, _ in v)}
            result[f"{release.name} {loader.name}"] = dict(jars=len(jars), clean=new_by_jar.count(0), covered=len(covered),
                                                           classes=sum(k[0] == "class" for k in new_all), members=sum(k[0] != "class" for k in new_all))
    print("release loader    jars  nothing-new  covered-by-1.20.1-rows  new-classes  new-members")
    for k, v in result.items():
        print(f"{k:16} {v['jars']:4} {v['clean']:12} {v['covered']:23} {v['classes']:12} {v['members']:12}")
    ranked = sorted(hits.items(), key=lambda kv: (-len(kv[1]), kv[0]))
    for loader in ("neoforge", "forge"):
        for label, test in (("classes", lambda k: k[1] == "class"), ("members", lambda k: k[1] != "class")):
            print(f"\n== {loader}: new missing {label}, by jars ==")
            for k, v in [x for x in ranked if x[0][0] == loader and test(x[0])][:a.top]:
                print(f"{len(v):3} {sorted({r for r, _ in v})[0]}+ {k[2]}" + (f".{k[3]}{k[4]}" if k[3] else ""))
    if a.json:
        a.json.write_text(json.dumps(dict(counts=result, missing=[dict(loader=k[0], kind=k[1], owner=k[2], name=k[3], desc=k[4], jars=sorted(v)) for k, v in ranked]), indent=1))


if __name__ == "__main__":
    main()
