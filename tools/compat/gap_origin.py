#!/usr/bin/env python3
"""Where an unresolved reference of a probed jar comes from, judged with the jars of the probe set at hand (probe.py calls annotate() on its records and
stores the verdict as rec["gapOrigin"] = {origin: [symbols]}, so that --from-json needs no jars):

  shim      ours: Minecraft, Forge, NeoForge or the layer itself, a final member, or code the jar ships itself that did not survive the translation
  mismatch  another mod of the set has that class or package, in a build without what is used
  absent    another mod or library that no jar of the set holds: the mod is left out of the results (gap_dep) and the dependency goes on the wanted list
  lib       removed Java or library code
  defect    the mod's own: a class of its own packages that it never shipped, or a proven row of mod-defects.tsv

probe-wanted.json (docs/data) is the note of what to download next time, per Minecraft version: wanted() and update_wanted().
"""
import io, json, pathlib, re, zipfile

import fabric_probe, leave_out, resolve_probe_deps as deps

# what is ours to provide whatever the jar folder says (probe.cause uses the same list)
SHIM_PREFIXES = ("legacyconnector.", "org.kylebeep.legacyconnector.", "net.minecraft.", "net.minecraftforge.", "net.neoforged.", "cpw.mods.",
                 "codechicken.nei.", "codechicken.lib.", "baubles.", "mcp.mobius.waila.")
LIB_PREFIXES = ("java.", "javax.", "sun.", "jdk.", "com.sun.", "com.google.", "org.apache.", "org.objectweb.", "org.lwjgl.", "io.netty.",
                "joptsimple.", "org.spongepowered.", "com.mojang.", "org.slf4j.", "gnu.", "paulscode.", "org.w3c.", "org.xml.")
LAYER_PREFIX = re.compile(r"^legacyconnector(_synth)?\.v[0-9b_]+\.")
INTERMEDIARY = re.compile(r"net\.minecraft\.(.*\.)?class_\d+")
WEAK_SEGMENTS = {"api", "common", "core", "lib", "util", "mod", "mods"}
# dependency ids the game, the layer or the native mods a pack installs beside it answer (Forge1201Holdbacks' builtins and aliases; Fabric API for
# Connector; a Scorge mod runs on the Java loader); the libraries of libraries.tsv with a 1.21.1 build come on top (library_ids)
ANSWERED_IDS = frozenset({"forge", "neoforge", "minecraft", "minecraftforge", "fml", "mcp", "java", "javafml", "lowcodefml", "mixinextras", "mixin",
                          "connector", "connectormod", "fabric", "fabric_api", "fabricloader", "scorge"})
LIBRARIES = pathlib.Path(__file__).resolve().parents[2] / "loader/src/main/resources/legacyconnector/forward/1.20.1/libraries.tsv"
TOMLS = ("META-INF/mods.toml", "META-INF/neoforge.mods.toml")
MAX_DEPTH = 4   # jars in jars
MAX_SYMBOLS = 40   # per origin in a record
MAX_MEMBERS = 10   # per wanted entry


def mod_key(package):
    """The packages that stand for one mod: up to the first telling segment and one more ("vazkii.botania", "com.supermartijn642.core"), one more
    again when that says little ("buildcraft.api.tools")."""
    segs = package.split(".")
    i = next((k for k, s in enumerate(segs) if s not in deps.TLD), len(segs) - 1)
    end = i + 2
    while end < len(segs) and segs[end - 1] in WEAK_SEGMENTS:
        end += 1
    return ".".join(segs[:end])


def library_ids():
    """Mod ids of the libraries the pack installs as their native 1.21.1 builds (libraries.tsv); not those whose build has other classes (otherApi)."""
    out = set()
    for line in LIBRARIES.read_text(encoding="utf-8").splitlines():
        f = line.split("\t")
        if len(f) >= 3 and not line.startswith("#") and "otherapi" not in (f[3].lower() if len(f) > 3 else ""):
            out.add(f[0].lower())
    return out


def toml_tables(text):
    """(ids a mods.toml declares or provides, ids it makes mandatory off the client alone), lower case; also for a file no TOML parser takes."""
    declared, required = set(), set()
    head, block = "", {}

    def close():
        mod_id = str(block.get("modid", "")).lower()
        if head == "mods":
            declared.update(x for x in [mod_id, *re.findall(r"[a-z0-9_.-]+", str(block.get("provides", "")).lower())] if x)
        elif head.startswith("dependencies") and mod_id and "$" not in mod_id:
            mandatory = str(block.get("mandatory", "")).lower() == "true" or str(block.get("type", "")).lower() == "required"
            if mandatory and str(block.get("side", "BOTH")).upper() != "CLIENT":
                required.add(mod_id)
    for line in text.splitlines():
        line = line.strip()
        if line.startswith("[["):
            close()
            head, block = line[2:].split("]]", 1)[0].strip(), {}
            continue
        m = re.match(r"""(modId|mandatory|type|side|provides)\s*=\s*(\[[^\]]*\]|"[^"]*"|'[^']*'|[^#\s]+)""", line)
        if m:
            block[m.group(1).lower()] = m.group(2).strip("\"'")
    close()
    return declared, required


def _mandatory(z, depth=0):
    """(declared, mandatory) ids of an open jar and the mods in it (NeoForge loads a nested mod as its own, so its needs count too)."""
    declared, required = set(), set()
    names = z.namelist()
    toml = next((n for n in TOMLS if n in names), None)
    if toml:
        declared, required = toml_tables(z.read(toml).decode("utf-8", "replace"))
    for n in names:
        if n.startswith("META-INF/jarjar/") and n.endswith(".jar") and depth < MAX_DEPTH:
            try:
                with zipfile.ZipFile(io.BytesIO(z.read(n))) as inner:
                    d, r = _mandatory(inner, depth + 1)
            except (KeyError, OSError, RuntimeError, zipfile.BadZipFile):
                continue
            declared |= d
            required |= r
    return declared, required


def unmet_dependencies(jar, index, answered=None):
    """The mandatory mods.toml dependencies of a jar that no jar of the set (index), the layer or a native mod beside it answers."""
    try:
        with zipfile.ZipFile(jar) as z:
            declared, required = _mandatory(z)
    except (OSError, zipfile.BadZipFile):
        return []
    answered = ANSWERED_IDS | library_ids() if answered is None else answered
    return sorted(required - declared - index.ids - answered)


def scala_is_forges(mc):
    """Forge up to 1.12.2 shipped the Scala library: a missing Scala class there is ours, later it is a language provider mod."""
    if fabric_probe.is_fabric(mc):
        return False
    if mc.startswith("b"):
        return True
    parts = mc.split(".")
    return len(parts) > 1 and parts[1].isdigit() and int(parts[1]) <= 12


class Index:
    """The classes of the jars of a probe set, jars inside jars included. jars: the set; beside: the native mods that answer next to it."""

    def __init__(self, jars, beside=()):
        self.own = {}        # jar name -> its class names ("a/b/C")
        self.owners = {}     # class name -> {jar name}
        self.where = {}      # (jar name, class name) -> (path, [nested entry ...])
        self.ids = set()
        self._headers = {}
        for path in [*jars, *beside]:
            path = pathlib.Path(path)
            self.own.setdefault(path.name, set())
            try:
                with zipfile.ZipFile(path) as z:
                    self._add(path.name, path, z, [])
            except (OSError, zipfile.BadZipFile):
                pass
        self.packages = {c[:c.rfind("/")].replace("/", ".") for c in self.owners if "/" in c}

    def _add(self, jar, path, z, chain):
        for n in z.namelist():
            if n.endswith(".class") and not n.startswith("META-INF/"):
                cls = n[:-6]
                self.own[jar].add(cls)
                self.owners.setdefault(cls, set()).add(jar)
                self.where.setdefault((jar, cls), (path, chain))
            elif n.endswith(".jar") and len(chain) < MAX_DEPTH:
                try:
                    with zipfile.ZipFile(io.BytesIO(z.read(n))) as inner:
                        self._add(jar, path, inner, chain + [n])
                except (KeyError, OSError, RuntimeError, zipfile.BadZipFile):
                    continue
            elif n == "mcmod.info" or n.endswith("/mcmod.info"):
                self.ids.update(i.lower() for i in deps.MCMOD_ID.findall(z.read(n).decode("utf-8", "replace")))
            elif n in TOMLS:
                self.ids |= toml_tables(z.read(n).decode("utf-8", "replace"))[0]
            elif n == "fabric.mod.json":
                self.ids.update(i.lower() for i in fabric_probe._names(fabric_probe.metadata(z)))

    def header(self, jar, cls):
        """(super class, interfaces, declared names) of a class of a jar, or None."""
        key = (jar, cls)
        if key not in self._headers:
            info = None
            path, chain = self.where[key]
            try:
                z = zipfile.ZipFile(path)
                for entry in chain:
                    z = zipfile.ZipFile(io.BytesIO(z.read(entry)))
                info = deps.class_info(z.read(cls + ".class"))
            except (KeyError, OSError, RuntimeError, zipfile.BadZipFile):
                pass
            self._headers[key] = info
        return self._headers[key]

    def jar_of(self, name):
        """The jar of a record (checkLegacyMod probes a name with a comma through a link "<n>-<name>")."""
        if name in self.own:
            return name
        plain = re.sub(r"^\d+-", "", name)
        return next((j for j in self.own if j.replace(",", "_") == plain), name)

    def has(self, want):
        """Is the wanted mod id or package root in the set?"""
        if want.get("id"):
            return want["id"].lower() in self.ids
        p = want.get("package", "")
        return any(q == p or q.startswith(p + ".") for q in self.packages)

    def class_of(self, symbol):
        """(class name, member or None) of a dotted symbol."""
        head = re.split(r"[\s(:#]", symbol, maxsplit=1)[0].rstrip(".")
        segs = head.split(".")
        for n in range(len(segs), 0, -1):
            cls = "/".join(segs[:n])
            if cls in self.owners:
                return cls, (segs[n] if n < len(segs) else None)
        return deps.member_of(head)

    def own_packages(self, jar):
        return {c[:c.rfind("/")].replace("/", ".") for c in self.own.get(jar, ()) if "/" in c}


def _inherited(index, jar, cls, member):
    """For a member its own class does not declare: "shim" when the game is among the ancestors (the member is the game's, or the jar's own), else
    the foreign ancestor classes that no jar holds, else "mismatch" when another jar's class is among them, else "shim"."""
    game, other, foreign, todo, seen = False, False, set(), [cls], set()
    while todo:
        current = todo.pop()
        if current in seen:
            continue
        seen.add(current)
        owner = jar if jar in index.owners.get(current, ()) else next(iter(sorted(index.owners.get(current, ()))), None)
        if owner is None:
            continue
        other = other or owner != jar
        info = index.header(owner, current)
        if info is None:
            game = True   # unreadable: not known to be another mod's
            continue
        for parent in [info[0], *info[1]]:
            if not parent or parent.startswith("java/"):
                continue
            dotted = parent.replace("/", ".")
            if parent in index.owners:
                todo.append(parent)
            elif "/" not in parent or dotted.startswith(SHIM_PREFIXES + LIB_PREFIXES):
                game = True
            else:
                foreign.add(parent)
    if game:
        return "shim"
    if foreign:
        return foreign
    return "mismatch" if other else "shim"


def classify(index, jar, symbol, mc, defects=()):
    """The origin of one dotted unresolved symbol of a jar of the set."""
    if "<final" in symbol:
        return "shim"
    if symbol in defects:
        return "defect"
    fabric = fabric_probe.is_fabric(mc)
    if not fabric and INTERMEDIARY.match(symbol):
        return "mismatch"   # a Forge jar naming Fabric's intermediary classes: no Forge had them either
    if symbol.startswith(SHIM_PREFIXES + (("net.fabricmc.",) if fabric else ())):
        return "shim"
    cls, member = index.class_of(symbol)
    holders = index.owners.get(cls, set())
    if jar in holders:
        if member is None or member.startswith("<"):
            return "shim"
        info = index.header(jar, cls)
        declared = bool(info) and member in info[2]
        if declared:   # another jar's copy of the same library without the member is the one the game takes
            for other in holders - {jar}:
                copy = index.header(other, cls)
                if copy and member not in copy[2]:
                    return "mismatch"
            return "shim"
        found = _inherited(index, jar, cls, member)
        if isinstance(found, str):
            return found
        origins = {_external(index, jar, f.replace("/", "."), mc) for f in found}
        return next(o for o in ("shim", "absent", "mismatch", "lib", "defect") if o in origins)
    if symbol.startswith(LIB_PREFIXES + SHIM_PREFIXES):   # the game takes its own library: a copy some jar of the set bundles says nothing
        return _external(index, jar, symbol, mc)
    if holders:
        return "mismatch"
    return _external(index, jar, symbol, mc)


def _external(index, jar, symbol, mc):
    """A class no jar of the set holds (or a foreign ancestor of one of the jar's classes)."""
    if symbol.startswith(SHIM_PREFIXES):
        return "shim"
    if symbol.startswith(LIB_PREFIXES):
        return "lib"
    if symbol.startswith("scala."):
        return "shim" if scala_is_forges(mc) else "absent"
    if symbol.startswith(("kotlin.", "kotlinx.")):
        return "absent"
    package = deps.package_of(symbol)
    if "." not in package:
        return "mismatch"   # the default package or one bare segment: nothing says whose it is, it stays listed
    key = mod_key(package)
    within = lambda packages: any(p == package or p == key or p.startswith(key + ".") for p in packages)
    if within(index.own_packages(jar)):
        return "defect"
    return "mismatch" if within(index.packages) else "absent"


def verdict(index, jar, symbols, mc, defects=()):
    """{origin: [symbols]} of a record's unresolved symbols (dotted)."""
    out = {}
    jar = index.jar_of(jar)
    for s in symbols:
        out.setdefault(classify(index, jar, s, mc, defects), []).append(s)
    return {k: v[:MAX_SYMBOLS] for k, v in sorted(out.items())}


def absent_stubs(index, rec):
    """The placeholders of a record that stand for classes of a mod no jar of the set holds, when they are most of them: such a jar links only
    because a class of the absent mod is made up for it, so it is that mod which is missing and not features of the game."""
    stubs = rec.get("stubbed") or []
    foreign = []
    for s in stubs:
        plain = LAYER_PREFIX.sub("", s)
        cls = index.class_of(plain)[0]
        if plain.startswith(SHIM_PREFIXES + LIB_PREFIXES + ("scala.", "kotlin.")) or cls in index.owners or "." not in deps.package_of(plain):
            continue
        foreign.append(plain)
    return foreign[:MAX_SYMBOLS] if len(foreign) * 2 >= len(stubs) and len(foreign) >= MAX_MEMBERS else []


def annotate(records, index, defects=None, symbols=None):
    """Sets rec["gapOrigin"] on the unresolved records that have none. symbols: {jar: all its symbols} where rec["missing"] is cut short.
    defects: probe.mod_defects()."""
    for rec in records:
        if not rec.get("gapOrigin") and rec.get("result") == "links":
            foreign = absent_stubs(index, rec)
            if foreign:
                rec["gapOrigin"] = {"absent": foreign}
            continue
        syms = (symbols or {}).get(rec.get("jar")) or rec.get("missing") or []
        if rec.get("gapOrigin") or not syms or rec.get("result") not in ("unresolved", "missing-dependency"):
            continue
        proven = set()
        for m in rec.get("mods") or []:
            proven |= set((defects or {}).get((rec.get("mc", ""), m["id"].lower()), {}))
        rec["gapOrigin"] = verdict(index, rec["jar"], syms, rec.get("mc", ""), proven)
    return records


# ---- the note of what to download next time ----------------------------------------------------------------------------------------------------

def wanted(records, mc):
    """{("id", id) or ("package", root): {"neededBy": {mod names}, "members": {symbols}}} of the records of one Minecraft version."""
    out = {}

    def add(kind, value, rec, member=None):
        entry = out.setdefault((kind, value), {"neededBy": set(), "members": set()})
        entry["neededBy"].add(mod_name(rec))
        if member:
            entry["members"].add(member)
    fabric = fabric_probe.is_fabric(mc)
    for rec in records:
        if rec.get("mc") != mc or rec.get("engine"):
            continue
        for dep in deps.wanted_ids([rec], fabric):
            add("id", dep, rec)
        for symbol in [] if rec.get("soft") else (rec.get("gapOrigin") or {}).get("absent", []):   # soft: nothing reaches what is missing
            package = deps.package_of(symbol)
            if package.split(".")[0] in deps.LANGUAGES:
                add("package", package.split(".")[0], rec, symbol)
            elif package:
                add("package", mod_key(package), rec, symbol)
    return out


def mod_name(rec):
    mods = rec.get("mods") or []
    return (mods[0].get("name") or mods[0]["id"]).strip() if mods else rec.get("jar", "")


def load_wanted(path):
    try:
        return json.loads(pathlib.Path(path).read_text(encoding="utf-8")).get("versions", {})
    except (OSError, ValueError):
        return {}


def update_wanted(path, mc, records, date, index=None, tried=True):
    """Writes the version's list again: new entries from the records; an older entry goes when the set holds the dependency or a mod that
    needed it was probed without missing it, and stays when this run did not see those mods. tried: this run downloaded, so count it."""
    versions = load_wanted(path)
    old = {("id", e["id"]) if "id" in e else ("package", e["package"]): e for e in versions.get(mc, [])}
    found = wanted(records, mc)
    seen = {mod_name(r) for r in records if r.get("mc") == mc}
    entries = []
    for key in sorted(set(old) | set(found)):
        before, now = old.get(key), found.get(key)
        if index is not None and index.has({key[0]: key[1]}):
            continue
        if now is None:
            if seen & set(before.get("neededBy", [])):
                continue
            entries.append(before)
            continue
        entry = {key[0]: key[1], "neededBy": sorted(now["neededBy"]), "firstSeen": (before or {}).get("firstSeen", date),
                 "tried": (before or {}).get("tried", 0) + (1 if tried else 0)}
        if now["members"]:
            entry["members"] = sorted(now["members"])[:MAX_MEMBERS]
        entries.append(entry)
    if entries:
        versions[mc] = entries
    else:
        versions.pop(mc, None)
    data = {"_comment": "Mods and libraries the automated check found missing: the next probe downloads them first (tools/compat/gap_origin.py).",
            "versions": dict(sorted(versions.items()))}
    data = leave_out.clean(data)
    pathlib.Path(path).write_text(json.dumps(data, indent=1, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")
    return entries
