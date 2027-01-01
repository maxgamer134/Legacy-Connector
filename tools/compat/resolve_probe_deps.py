#!/usr/bin/env python3
"""Downloads the mods a probe run found MISSING, so that a mod is not rated by what another mod's absence does to it.

usage: resolve_probe_deps.py <mc-version> <jar-dir> <probe-records.json> [--max-tries 120]
       resolve_probe_deps.py <mc-version> <jar-dir> --wanted docs/data/probe-wanted.json     (before the first probe pass)

tools/compat/probe-deps.tsv (kept by hand) is asked first, for the dependencies the search does not find by name: Minecraft version (or "*"),
mod id or package root, a Modrinth project (slug) or an https file URL, and for a URL the file's SHA-256. With --wanted, what an earlier probe
noted as missing (gap_origin.py) is downloaded.

fetch_probe_mods.py already downloads what a Modrinth project DECLARES as required. Old mods often declare nothing there: the
dependency is only in the jar (`@Mod(dependencies = "required-after:...")`, mcmod.info), or not declared at all and the mod just
calls another mod's API. The link probe shows both after the fact:
  result "missing-dependency"  -> the mod ids FML would have asked for           (records' missingDependencies)
  result "unresolved"          -> classes of another mod's packages that are absent (records' missing, minus Minecraft/Forge/Java names)
This script looks each of them up on Modrinth (Forge files of the same Minecraft version), downloads candidates and KEEPS a jar only
when it really is the answer: it declares the wanted mod id, or it contains the wanted package. Everything else is discarded, so a
wrong search hit never enters the corpus. The required dependencies Modrinth lists for a kept jar are fetched too.
When the missing symbols are members of another mod's classes (a method a library dropped in a later build), the build kept is the newest
one whose classes declare them (pick_build), the newest when none does; a kept build replaces the folder's other build of that mod
(renamed *.superseded, out of the probe set).

For a Fabric version ("1.20.1 Fabric") the candidates are Fabric files, and a jar answers to the ids of its fabric.mod.json and of the jars in it. What the
native mods beside the set answer (Fabric API, Kotlin, Cardinal Components: fabric_probe.py) is never looked for.

Prints `resolved <n>` as the last line (n = jars added to the folder); probe.py --resolve-deps re-runs the probe when n > 0.
The jars are only for the offline link probe: never commit or redistribute them.
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import argparse, hashlib, io, json, pathlib, re, sys, time, urllib.parse, urllib.request, zipfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import fabric_probe  # noqa: E402

API = "https://api.modrinth.com/v2"
UA = {"User-Agent": "KyleBeep/legacy-connector-linkprobe"}
# names that are never "another mod": Java, libraries, Minecraft/Forge and the APIs the layer bridges itself (same lists as probe.py's cause())
LANGUAGES = ("kotlin", "kotlinx", "scala")   # no mod's package, but a language provider mod supplies them
NOT_A_MOD = ("java.", "javax.", "sun.", "jdk.", "com.sun.", "com.google.", "org.apache.", "org.objectweb.", "org.lwjgl.", "io.netty.",
             "joptsimple.", "org.spongepowered.", "com.mojang.", "org.slf4j.", "gnu.", "paulscode.", "org.w3c.", "org.xml.", "kotlin.", "kotlinx.", "scala.",
             "legacyconnector.", "org.kylebeep.legacyconnector.", "net.minecraft.", "net.minecraftforge.", "net.neoforged.", "cpw.mods.",
             "codechicken.nei.", "codechicken.lib.", "baubles.", "mcp.mobius.waila.")
# ids FML or the layer answers itself: never a download
NOT_AN_ID = {"forge", "fml", "minecraft", "mcp", "minecraftforge", "neoforge", "java", "*"}
TLD = {"com", "net", "org", "io", "me", "de", "uk", "co", "ru", "fr", "pl", "cn", "jp", "eu", "dev", "info", "tv", "cc", "us", "ca", "nl", "se",
       "github", "gitlab",   # code hosts: com.github.<author>.<mod>, the author is the telling segment
       "it", "es", "br", "xyz", "gg", "team", "mod", "mods", "api", "common", "core", "lib", "util"}
TABLE = pathlib.Path(__file__).resolve().parent / "probe-deps.tsv"
MOD_ANNOTATIONS = (b"Lcpw/mods/fml/common/Mod;", b"Lnet/minecraftforge/fml/common/Mod;")


def get(url):
    for attempt in range(4):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60) as r:
                return r.read()
        except Exception:
            if attempt == 3:
                raise
            time.sleep(2 * (attempt + 1))


def norm(s):
    return re.sub(r"[^a-z0-9]", "", (s or "").lower())


def wanted_ids(records, fabric=False):
    """Mod ids of 'missing-dependency' records: 'Name requires <id> (range), ...' (the text LegacyDependencies writes)."""
    ids = {}
    for r in records:
        for m in r.get("missingDependencies") or []:
            if " requires " not in m:
                continue
            dep = m.split(" requires ", 1)[1].split(",", 1)[0].split(" (", 1)[0].strip()
            if dep and dep.lower() not in NOT_AN_ID and not (fabric and fabric_probe.ANSWERED_ID.fullmatch(dep)):
                ids.setdefault(dep, set()).add(r.get("jar", ""))
    return ids


TOML_ID = re.compile(r'^\s*modId\s*=\s*"([^"]+)"', re.M)


def toml_ids(data):
    """(declared mod ids, mandatory dependency ids) of a jar's META-INF/mods.toml (bytes of the jar); empty sets without one."""
    try:
        with zipfile.ZipFile(io.BytesIO(data)) as z:
            text = z.read("META-INF/mods.toml").decode("utf-8", "replace")
    except (KeyError, zipfile.BadZipFile, OSError):
        return set(), set()
    declared, required = set(), set()
    for block in re.split(r"^\s*\[\[", text, flags=re.M)[1:]:
        head = block.split("]]", 1)[0].strip()
        m = TOML_ID.search(block)
        if not m:
            continue
        if head == "mods":
            declared.add(m.group(1))
        elif head.startswith("dependencies") and re.search(r"^\s*mandatory\s*=\s*true", block, re.M) \
                and not re.search(r'^\s*side\s*=\s*"CLIENT"', block, re.M) and m.group(1).lower() not in NOT_AN_ID:
            required.add(m.group(1))
    return declared, required


def declared_dependencies(records, jar_bytes):
    """Mandatory mods.toml dependencies of unresolved records that no jar of the folder declares (the 1.16-1.20 probe path writes no
    missingDependencies). jar_bytes(name) -> bytes or None; called for every jar of the records."""
    provided, needs = set(), {}
    for r in records:
        data = jar_bytes(r.get("jar", ""))
        if data is None:
            continue
        declared, required = toml_ids(data)
        provided |= declared
        if r.get("result") == "unresolved" and not r.get("missingDependencies"):
            needs[r.get("jar", "")] = required
    out = {}
    for jar, required in needs.items():
        for dep in required - provided:
            out.setdefault(dep, set()).add(jar)
    return out


def package_of(symbol):
    """The package of a missing symbol ('a.b.Type', 'a/b/Type.member', 'a.b.Type#x (..)'): the leading lower-case segments."""
    s = re.split(r"[\s(#:;]", symbol.strip(), maxsplit=1)[0].replace("/", ".")
    parts = []
    for seg in s.split("."):
        if not seg or not (seg[0].islower() or seg[0] == "_"):
            break
        parts.append(seg)
    return ".".join(parts)


def load_table(mc, path=TABLE):
    """{mod id or package root (lower case): (project slug or URL, sha256)} of probe-deps.tsv for one version."""
    out = {}
    if not pathlib.Path(path).exists():
        return out
    for line in pathlib.Path(path).read_text(encoding="utf-8").splitlines():
        f = line.split("\t")
        if line.startswith("#") or len(f) < 3 or f[0] not in (mc, "*"):
            continue
        if f[0] == mc or f[1].lower() not in out:   # a row of the version beats a "*" row
            out[f[1].lower()] = (f[2].strip(), f[3].strip().lower() if len(f) > 3 else "")
    return out


def table_row(table, names):
    """The row for the first of the names (a mod id, or packages), or one whose key is a package root of one of them."""
    for n in names:
        low = n.lower()
        parts = low.split(".")
        for k in range(len(parts), 0, -1):
            row = table.get(".".join(parts[:k]))
            if row:
                return row
    return None


def roots_of_wanted(entries):
    """(ids, package roots) of the entries of probe-wanted.json, in the shapes wanted_ids and wanted_packages give."""
    ids, roots = {}, {}
    for e in entries:
        needs = set(e.get("neededBy", []))
        if "id" in e:
            ids.setdefault(e["id"], set()).update(needs)
            continue
        root = e["package"]
        segs = root.split(".")
        roots[root] = {"packages": {root}, "jars": needs, "symbols": set(e.get("members", [])),
                       "terms": [t for t in segs if t not in TLD and len(t) > 2][:2] or [segs[-1]]}
    return ids, roots


def jar_packages(path):
    """The packages of a jar's classes (dotted), nested jars left out; empty when the jar cannot be read."""
    out = set()
    try:
        with zipfile.ZipFile(path) as z:
            for n in z.namelist():
                if n.endswith(".class") and "/" in n and not n.startswith("META-INF/"):
                    out.add(n[:n.rfind("/")].replace("/", "."))
    except (OSError, zipfile.BadZipFile):
        pass
    return out


def wanted_packages(records, own=None, fabric=False):
    """Packages of other mods that unresolved records name, grouped under a root (the first segments up to the distinctive one + one more).
    own(jar name) gives the packages of that jar: a symbol in one of them is the jar's own (an accessor whose target the game dropped, a
    class it shades), which no other mod's download supplies."""
    roots = {}
    for r in records:
        if r.get("result") != "unresolved":
            continue
        origin = r.get("gapOrigin")   # gap_origin.py has judged with every jar of the set at hand: only what another mod or library can answer
        mine = own(r.get("jar", "")) if own and origin is None else set()
        for sym in (r.get("missing") or []) if origin is None else origin.get("absent", []) + origin.get("mismatch", []):
            if "<final" in sym:   # the class is there; no other jar supplies anything
                continue
            pkg = package_of(sym)
            language = origin is not None and pkg.split(".")[0] in LANGUAGES and sym in origin.get("absent", [])
            if not language and (not pkg or "." not in pkg or (pkg + ".").startswith(NOT_A_MOD + (("net.fabricmc.",) if fabric else ()))):
                continue
            if pkg in mine:
                continue
            segs = pkg.split(".")
            i = next((k for k, s in enumerate(segs) if s not in TLD), None)   # first telling segment: cofh, ic2, buildcraft, (com.)brandon3055 ...
            if i is None:
                continue
            root = ".".join(segs[:i + 1])
            roots.setdefault(root, {"packages": set(), "jars": set(), "terms": [], "symbols": set()})
            roots[root]["packages"].add(pkg)
            roots[root]["symbols"].add(sym)
            roots[root]["jars"].add(r.get("jar", ""))
            for t in segs[i:i + 2]:
                if t not in TLD and len(t) > 2 and t not in roots[root]["terms"]:
                    roots[root]["terms"].append(t)
    return roots


MCMOD_ID = re.compile(r"""["']?modid["']?\s*[:=]\s*["']([^"']+)["']""", re.I)


def id_match(data, mod_id):
    """How surely this jar (bytes) is the mod with that id: 2 = its mcmod.info or mods.toml declares it, 1 = a jar without such
    metadata has a class carrying FML's @Mod annotation with that text, 0 = not it. A jar whose metadata names other ids is not it, even
    when a class mentions the id (a mod that names another one, as treasuresmod's main class names 'artifacts')."""
    want = mod_id.lower()
    try:
        with zipfile.ZipFile(io.BytesIO(data)) as z:
            names = z.namelist()
            declared = {i.lower() for i in toml_ids(data)[0]}   # [[mods]] only: a dependency's modId is not the jar's
            for n in names:
                if n.lower().endswith("mcmod.info"):
                    declared.update(i.lower() for i in MCMOD_ID.findall(z.read(n).decode("utf-8", "replace")))
            if declared:
                return 2 if want in declared else 0
            needle = mod_id.encode("utf-8")
            for n in names:
                if n.endswith(".class") and n.count("/") <= 6:
                    b = z.read(n)
                    if any(a in b for a in MOD_ANNOTATIONS) and needle in b:
                        return 1
    except Exception:
        return 0
    return 0


def fabric_id_match(data, mod_id):
    """id_match for a Fabric jar: 2 = it is that mod or provides it, 1 = a jar in it is, 0 = not it ("-" and "_" are the same, as for Connector)."""
    same = lambda ids: mod_id.lower().replace("-", "_") in {i.lower().replace("-", "_") for i in ids}
    return 2 if same(fabric_probe.own_ids(data)) else 1 if same(fabric_probe.ids(data)[0]) else 0


def declares_id(data, mod_id):
    """Is this jar (bytes) the mod with that id at all (see id_match)?"""
    return id_match(data, mod_id) > 0


def has_package(data, packages, depth=0):
    """Does this jar (bytes), or a jar in it (a language provider, a bundled library), hold classes of one of the packages?"""
    try:
        with zipfile.ZipFile(io.BytesIO(data)) as z:
            names = z.namelist()
            prefixes = tuple(p.replace(".", "/") + "/" for p in packages)
            if any(n.startswith(prefixes) and n.endswith(".class") for n in names):
                return True
            return depth < 3 and any(has_package(z.read(n), packages, depth + 1) for n in names if n.endswith(".jar"))
    except Exception:
        return False


def member_of(symbol):
    """(class path, member name or None) of a missing symbol: 'a/b/C.m(..)V', 'a/b/C.f:Ld;', 'a.b.C.m', 'a/b/C' (a class). The class is
    the segments up to the first capitalised one; the descriptor is left out (the probe writes it after the layer's renames, the
    candidate jar has the mod's original one)."""
    head = re.split(r"[\s(:]", symbol.strip(), maxsplit=1)[0]
    segs = re.split(r"[./]", head)
    k = next((n for n, seg in enumerate(segs) if seg[:1].isupper()), None)
    if k is None:
        return "/".join(segs), None
    return "/".join(segs[:k + 1]), (segs[k + 1] if k + 1 < len(segs) and segs[k + 1] else None)


def class_members(data):
    """Names of the fields and methods a class file (bytes) declares; None when it cannot be read."""
    info = class_info(data)
    return info[2] if info else None


def class_info(data):
    """(super class or None, interfaces, names of the fields and methods it declares) of a class file (bytes); None when it cannot be read."""
    try:
        import struct
        if data[:4] != b"\xca\xfe\xba\xbe":
            return None
        count = struct.unpack(">H", data[8:10])[0]
        utf8, classes, i, k = {}, {}, 10, 1
        while k < count:
            tag = data[i]
            if tag == 1:
                n = struct.unpack(">H", data[i + 1:i + 3])[0]
                utf8[k] = data[i + 3:i + 3 + n].decode("utf-8", "replace")
                i += 3 + n
            elif tag in (7, 8, 16, 19, 20):
                if tag == 7:
                    classes[k] = struct.unpack(">H", data[i + 1:i + 3])[0]
                i += 3
            elif tag == 15:
                i += 4
            elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
                i += 5
            elif tag in (5, 6):
                i += 9
                k += 1   # long and double take two entries
            else:
                return None
            k += 1
        name_of = lambda n: utf8.get(classes.get(n, 0))
        parent = name_of(struct.unpack(">H", data[i + 4:i + 6])[0])
        i += 6   # access, this, super
        n = struct.unpack(">H", data[i:i + 2])[0]
        interfaces = [name_of(struct.unpack(">H", data[i + 2 + 2 * x:i + 4 + 2 * x])[0]) for x in range(n)]
        i += 2 + 2 * n
        names = set()
        for _ in range(2):   # fields, then methods
            n = struct.unpack(">H", data[i:i + 2])[0]
            i += 2
            for _ in range(n):
                names.add(utf8.get(struct.unpack(">H", data[i + 2:i + 4])[0], ""))
                attrs = struct.unpack(">H", data[i + 6:i + 8])[0]
                i += 8
                for _ in range(attrs):
                    i += 6 + struct.unpack(">I", data[i + 2:i + 6])[0]
        return parent, [x for x in interfaces if x], names
    except Exception:
        return None


def holds_members(data, symbols):
    """How many of the missing symbols this jar (bytes) supplies: the class is there and declares the member by name."""
    try:
        with zipfile.ZipFile(io.BytesIO(data)) as z:
            names = set(z.namelist())
            found, cache = 0, {}
            for sym in symbols:
                cls, member = member_of(sym)
                entry = cls + ".class"
                if entry not in names:
                    continue
                if member is None:
                    found += 1
                    continue
                if entry not in cache:
                    cache[entry] = class_members(z.read(entry)) or set()
                if member in cache[entry]:
                    found += 1
            return found
    except Exception:
        return 0


def class_references(data):
    """What a class file (bytes) uses of other classes: {(class path, member name or None)}; empty when it cannot be read."""
    import struct
    try:
        if data[:4] != b"\xca\xfe\xba\xbe":
            return set()
        count, pool, i, k = struct.unpack(">H", data[8:10])[0], {}, 10, 1
        while k < count:
            tag = data[i]
            if tag == 1:
                n = struct.unpack(">H", data[i + 1:i + 3])[0]
                pool[k] = (1, data[i + 3:i + 3 + n].decode("utf-8", "replace"))
                i += 3 + n
            elif tag in (7, 8, 16, 19, 20):
                pool[k] = (tag, struct.unpack(">H", data[i + 1:i + 3])[0])
                i += 3
            elif tag == 15:
                i += 4
            elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
                pool[k] = (tag, *struct.unpack(">HH", data[i + 1:i + 5]))
                i += 5
            elif tag in (5, 6):
                i += 9
                k += 1   # long and double take two entries
            else:
                return set()
            k += 1
        text = lambda n: pool[n][1]
        out = {(text(e[1]), None) for e in pool.values() if e[0] == 7}
        out |= {(text(pool[e[1]][1]), text(pool[e[2]][1])) for e in pool.values() if e[0] in (9, 10, 11)}
        return out
    except Exception:
        return set()


def jar_supplies(data):
    """{class path: names it declares} of a jar (bytes)."""
    out = {}
    try:
        with zipfile.ZipFile(io.BytesIO(data)) as z:
            for n in z.namelist():
                if n.endswith(".class"):
                    out[n[:-6]] = class_members(z.read(n)) or set()
    except Exception:
        pass
    return out


def swap_effect(current, candidate, jars):
    """(jars that lose, jars that gain) something they use when the folder's build of a library (bytes) gives way to another build. One add-on made
    for an old Create once replaced Create 6 for the whole probe set, and eleven add-ons that need Create 6 were rated as broken (2026-12-22)."""
    a, b = jar_supplies(current), jar_supplies(candidate)
    def has(build, cls, member):
        return cls in build and (member is None or member in build[cls])
    lose = gain = 0
    for data in jars:
        refs = set()
        try:
            with zipfile.ZipFile(io.BytesIO(data)) as z:
                for n in z.namelist():
                    if n.endswith(".class"):
                        refs |= {r for r in class_references(z.read(n)) if r[0] in a or r[0] in b}
        except Exception:
            continue
        # a member neither build declares in that class is inherited or missing from both: no difference
        lose += any(has(a, *r) and not has(b, *r) for r in refs)
        gain += any(has(b, *r) and not has(a, *r) for r in refs)
    return lose, gain


def pick_build(builds, symbols):
    """Index of the build to keep among a project's builds (bytes, newest first) that all are the wanted mod: the newest that supplies
    every missing symbol, else the one that supplies most of them (newest on a tie), else the newest. A mod built against an older
    library build (one that later dropped a member) is then probed with that build, not misrated by the newer one."""
    if not symbols or not builds:
        return 0
    scores = [holds_members(b, symbols) for b in builds]
    for i, n in enumerate(scores):
        if n >= len(symbols):
            return i
    best = max(scores)
    return scores.index(best) if best > 0 else 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("mc")
    ap.add_argument("dest")
    ap.add_argument("records", nargs="?")
    ap.add_argument("--wanted", help="download what this probe-wanted.json lists for the version, instead of what records miss")
    ap.add_argument("--max-tries", type=int, default=120, help="candidate downloads per run (a wrong candidate is discarded)")
    ap.add_argument("--dry-run", action="store_true", help="list what would be looked up, download nothing")
    a = ap.parse_args()
    if not a.records and not a.wanted:
        ap.error("probe records or --wanted required")
    dest = pathlib.Path(a.dest)
    dest.mkdir(parents=True, exist_ok=True)
    records = [] if a.wanted else json.loads(pathlib.Path(a.records).read_text(encoding="utf-8"))
    fabric, mc = fabric_probe.is_fabric(a.mc), fabric_probe.game(a.mc)
    loaders = ["fabric", "quilt"] if fabric else ["forge"]
    match = fabric_id_match if fabric else id_match
    declared = fabric_probe.own_ids if fabric else lambda data: toml_ids(data)[0]
    cache = {}
    def own(jar):
        if jar not in cache:
            cache[jar] = jar_packages(dest / jar) if jar else set()
        return cache[jar]
    def jar_bytes(jar):
        f = dest / jar
        return f.read_bytes() if jar and f.is_file() else None
    if a.wanted:
        listed = json.loads(pathlib.Path(a.wanted).read_text(encoding="utf-8")).get("versions", {}) if pathlib.Path(a.wanted).exists() else {}
        ids, roots = roots_of_wanted(listed.get(a.mc, []))
    else:
        ids, roots = wanted_ids(records, fabric), wanted_packages(records, own, fabric)
        for dep, jars in ({} if fabric else declared_dependencies(records, jar_bytes)).items():   # the Fabric check writes missingDependencies itself
            ids.setdefault(dep, set()).update(jars)
    table = load_table(a.mc)
    print(f"missing: {len(ids)} mod id(s), {len(roots)} package root(s) of other mods")
    if a.dry_run:
        for i, jars in sorted(ids.items()):
            print(f"  id {i}  <- {', '.join(sorted(jars)[:3])}")
        for root, w in sorted(roots.items()):
            print(f"  package {root} ({', '.join(sorted(w['packages'])[:3])})  <- {', '.join(sorted(w['jars'])[:3])}")
        print("resolved 0")
        return
    seen_file = dest / ".resolve-tried.json"   # project ids that were not the answer: not downloaded again in a later round
    tried = set(json.loads(seen_file.read_text(encoding="utf-8"))) if seen_file.exists() else set()
    state = {"tries": 0, "added": 0}
    facets = json.dumps([[f"versions:{mc}"], [f"categories:{loader}" for loader in loaders], ["project_type:mod"]])

    def search(term, limit=6):
        q = urllib.parse.urlencode({"query": term, "facets": facets, "limit": limit})
        try:
            return json.loads(get(f"{API}/search?{q}"))["hits"]
        except Exception as e:
            print(f"  search {term}: {e}", file=sys.stderr)
            return []

    def builds(project_id):
        q = urllib.parse.urlencode({"game_versions": json.dumps([mc]), "loaders": json.dumps(loaders)})
        try:
            return json.loads(get(f"{API}/project/{project_id}/version?{q}"))   # newest first
        except Exception:
            return []

    def newest(project_id):
        versions = builds(project_id)
        return versions[0] if versions else None

    def file_of(version):
        files = version["files"]
        return next((x for x in files if x.get("primary")), files[0])

    def build_bytes(version):
        """The build's jar: the folder's copy when it is already there, else downloaded (one try)."""
        f = file_of(version)
        if (dest / f["filename"]).exists():
            return (dest / f["filename"]).read_bytes()
        state["tries"] += 1
        data = get(f["url"])
        if hashlib.sha1(data).hexdigest() != f["hashes"]["sha1"]:
            return None
        time.sleep(0.2)
        return data

    def supersede(name, data):
        """A kept build of a mod the folder already has in another build: the other build leaves the probe set (renamed, not deleted)."""
        ids = declared(data)
        if not ids:
            return
        for other in dest.glob("*.jar"):
            if other.name != name and declared(other.read_bytes()) & ids:
                other.rename(other.with_name(other.name + ".superseded"))
                print(f"  - {other.name}  (superseded by {name})")

    def download(version):
        files = version["files"]
        f = next((x for x in files if x.get("primary")), files[0])
        if (dest / f["filename"]).exists():
            return f["filename"], None   # already in the folder: not the missing piece
        data = get(f["url"])
        if hashlib.sha1(data).hexdigest() != f["hashes"]["sha1"]:
            return f["filename"], None
        time.sleep(0.2)
        return f["filename"], data

    def keep(name, data, why, version, depth=0):
        (dest / name).write_bytes(data)
        state["added"] += 1
        print(f"  + {name}  ({why})")
        if depth >= 2:
            return
        for dep in version.get("dependencies", []):   # what Modrinth lists as required for the kept jar
            if dep.get("dependency_type") != "required" or not dep.get("project_id") or fabric and dep["project_id"] in fabric_probe.REPLACED_PROJECTS:
                continue
            try:
                v = json.loads(get(f"{API}/version/{dep['version_id']}")) if dep.get("version_id") else newest(dep["project_id"])
                if v:
                    n, d = download(v)
                    if d:
                        keep(n, d, f"required by {name}", v, depth + 1)
            except Exception as e:
                print(f"  dependency {dep['project_id']}: {e}", file=sys.stderr)

    def older_build(project_id, symbols, newest_data):
        """When the newest build of the confirmed project lacks members the probe found missing: the newest older build that has them
        (pick_build over at most 12 builds), or None to stay with the newest."""
        if not symbols or holds_members(newest_data, symbols) >= len(symbols):
            return None
        versions = builds(project_id)[:12]
        datas = [newest_data]
        for v in versions[1:]:
            if state["tries"] >= a.max_tries:
                break
            try:
                datas.append(build_bytes(v))
            except Exception as e:
                print(f"  {v.get('version_number')}: {e}", file=sys.stderr)
                datas.append(None)
        i = pick_build([d or b"" for d in datas], symbols)
        return (versions[i], datas[i]) if i > 0 and datas[i] else None

    def resolve(terms, accept, why, exact=None, symbols=None):
        """Tries the search hits of the terms; keeps the first candidate `accept(bytes)` confirms. exact: a name that puts a hit first.
        accept may answer a strength (0 = no, 2 = sure): a weaker match is kept only when no later candidate is a sure one. symbols: the
        missing members; a confirmed project whose newest build lacks them gives the build that has them (older_build)."""
        hits, seen = [], set()
        for t in terms:
            for h in search(t):
                if h["project_id"] not in seen:
                    seen.add(h["project_id"])
                    hits.append(h)
        if exact:
            hits.sort(key=lambda h: 0 if norm(h.get("slug")) == norm(exact) or norm(h.get("title")) == norm(exact) else 1)
        weak = None
        for h in hits:
            if fabric and h["project_id"] in fabric_probe.REPLACED_PROJECTS:
                continue
            if h["project_id"] in tried or state["tries"] >= a.max_tries:
                continue
            v = newest(h["project_id"])
            if not v:
                continue
            state["tries"] += 1
            try:
                name, data = download(v)
            except Exception as e:
                print(f"  {h.get('slug')}: {e}", file=sys.stderr)
                continue
            if data is None and symbols and (dest / name).exists():
                data = (dest / name).read_bytes()   # the folder has the newest build: maybe an older one is the missing piece
                if not accept(data):
                    tried.add(h["project_id"])
                    continue
                older = older_build(h["project_id"], symbols, data)
                if older:
                    o = file_of(older[0])["filename"]
                    lose, gain = swap_effect(data, older[1], (f.read_bytes() for f in dest.glob("*.jar") if f.name not in (name, o)))
                    if lose >= gain:
                        print(f"  {h.get('slug')}: {older[0].get('version_number')} has the missing members, but {lose} mod(s) use what only {name} has"
                              f" ({gain} need the older one): the folder keeps {name}")
                        tried.add(h["project_id"])
                        lacking.add(h["project_id"])
                        continue
                    keep(o, older[1], why + f" (build {older[0].get('version_number')}: the members the newest build lacks)", older[0])
                    supersede(o, older[1])
                    return True
                print(f"  {h.get('slug')}: no build for {a.mc} holds the missing members (the folder keeps its newest build); the mod was built against one Modrinth does not have")
                tried.add(h["project_id"])
                lacking.add(h["project_id"])
                continue
            strength = accept(data) if data else 0
            if strength is True or (strength and strength >= 2):
                older = older_build(h["project_id"], symbols, data)
                if older:
                    v, data, name = older[0], older[1], file_of(older[0])["filename"]
                    why += f" (build {v.get('version_number')}: the members the newest build lacks)"
                keep(name, data, why, v)
                supersede(name, data)
                return True
            if strength and weak is None:
                weak = (name, data, v)
                continue
            tried.add(h["project_id"])
        if weak:
            keep(weak[0], weak[1], why, weak[2])
            return True
        return False

    def from_table(row, accept, why, symbols=None):
        """The file a row of probe-deps.tsv names, kept when `accept` confirms it; False when it cannot be had."""
        source, sha256 = row
        try:
            if source.startswith("https://"):
                name = urllib.parse.unquote(source.split("?")[0].rsplit("/", 1)[-1])
                if (dest / name).exists():
                    return False
                state["tries"] += 1
                data = get(source)
                if hashlib.sha256(data).hexdigest() != sha256:
                    print(f"  {name}: not the file probe-deps.tsv names (SHA-256)")
                    return False
                if not accept(data):
                    return False
                keep(name, data, why + " (probe-deps.tsv)", {})
            else:
                versions = builds(source)
                if not versions or versions[0].get("project_id") in (fabric_probe.REPLACED_PROJECTS if fabric else ()):
                    return False
                state["tries"] += 1
                name, data = download(versions[0])
                if data is None or not accept(data):
                    return False
                older = older_build(source, symbols, data)
                v = versions[0]
                if older:
                    v, data, name = older[0], older[1], file_of(older[0])["filename"]
                keep(name, data, why + " (probe-deps.tsv)", v)
            supersede(name, data)
            return True
        except Exception as e:
            print(f"  {source}: {e}", file=sys.stderr)
            return False

    unresolved, lacking = [], set()
    for mod_id, jars in sorted(ids.items()):
        why = f"mod id {mod_id}, required by {sorted(jars)[0] if jars else '?'}"
        row = table_row(table, [mod_id])
        if row and from_table(row, lambda d, i=mod_id: match(d, i), why):
            continue
        if not resolve([mod_id], lambda d, i=mod_id: match(d, i), why, exact=mod_id):
            unresolved.append(f"id {mod_id}")
    for root, w in sorted(roots.items()):
        pk = w["packages"]
        before = len(lacking)
        why = f"package {root}, used by {sorted(w['jars'])[0] if w['jars'] else '?'}"
        row = table_row(table, [root, *sorted(pk)])
        if row and from_table(row, lambda d, p=pk: has_package(d, p), why, w.get("symbols")):
            continue
        if not resolve(w["terms"][:2], lambda d, p=pk: has_package(d, p), why, symbols=w.get("symbols")) \
                and len(lacking) == before:
            unresolved.append(f"package {root}")
    seen_file.write_text(json.dumps(sorted(tried)), encoding="utf-8")
    if unresolved:   # not on Modrinth for this version (or under another name): those mods keep their "missing" rating, which names the dependency
        print(f"not found on Modrinth for {a.mc} ({len(unresolved)}): " + ", ".join(unresolved[:40]) + (" ..." if len(unresolved) > 40 else ""))
    print(f"candidates tried: {state['tries']}")
    print(f"resolved {state['added']}")


if __name__ == "__main__":
    main()
