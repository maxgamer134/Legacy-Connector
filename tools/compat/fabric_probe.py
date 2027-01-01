#!/usr/bin/env python3
"""What the link probe (probe.py) and its helpers know about Fabric jars. The versions are written "1.20.1 Fabric", the keys of the site, the report form
and docs/data/*.json. A Fabric jar goes through the lane's translator and is loaded by Sinytra Connector (docs/wiki/Fabric-1.20.1.md).

installed_mods() fetches the native mods the check needs beside the set, the ones the regression sets of tools/dev/verify/jars/ pin: Sinytra Connector,
Forgified Fabric API, Cardinal Components and Fabric Language Kotlin for 1.21.1 (SHA-512 checked, kept in a cache folder, never committed).
"""
import hashlib, io, json, os, pathlib, re, urllib.request, zipfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
SUFFIX = " Fabric"
CONNECTOR, FABRIC_API = "u58R1TMW", "Aqlf1Shp"
# Modrinth projects: installed for 1.21.1, never downloaded for the old version (the last three: Fabric API and Quilt's two copies of it)
INSTALLED = {CONNECTOR: "Sinytra Connector", FABRIC_API: "Forgified Fabric API", "K01OU20C": "Cardinal Components API", "Ha28R6CL": "Fabric Language Kotlin"}
REPLACED_PROJECTS = set(INSTALLED) | {"P7dR8mSH", "qvIfYCYJ"}
# ids of fabric.mod.json that no download answers: the game, Connector, Fabric API and its modules, and the mods above
ANSWERED_ID = re.compile(r"(minecraft|java|fabricloader|quilt_loader|mixinextras|fabric|fabric[-_]api|fabric[-_](?!permissions[-_])[a-z_-]+[-_]v\d+|fabric[-_](api[-_]base|renderer[-_]indigo)|"
                         r"quilted_fabric_api|qsl|fabric[-_]language[-_]kotlin|cardinal[-_]components.*|org_jetbrains_kotlin.*)")
# entry points the game calls; every other key (rei, jei, modmenu, emi, jade, fabric-datagen, fabric-gametest ...) is another mod's to call
STARTS = re.compile(r"main|client|server|preLaunch|cardinal-components.*")
MAX_NESTED = 4


def is_fabric(mc):
    return mc.endswith(SUFFIX)


def game(mc):
    """The Minecraft version of a version key ("1.20.1 Fabric" -> "1.20.1")."""
    return mc[:-len(SUFFIX)] if is_fabric(mc) else mc


def lane(mc):
    """Whether the loader of this checkout translates Fabric mods of the version (FabricSource has it)."""
    source = ROOT / "loader/src/main/java/org/kylebeep/legacyconnector/loader/fabric/FabricSource.java"
    return is_fabric(mc) and source.exists() and "MC_" + game(mc).replace(".", "_") + "(" in source.read_text(encoding="utf-8")


def metadata(z):
    """fabric.mod.json of an open jar as a dict (mods write raw line breaks into it, which Fabric's parser takes); {} without one that can be read."""
    try:
        data = json.loads(z.read("fabric.mod.json").decode("utf-8-sig", "replace"), strict=False)
        return data if isinstance(data, dict) else {}
    except (KeyError, ValueError, OSError, RuntimeError, zipfile.BadZipFile):
        return {}


def nested(z, depth=0):
    """The jars fabric.mod.json lists in an open jar, at any depth, opened."""
    if depth == MAX_NESTED:
        return
    for row in metadata(z).get("jars") or []:
        try:
            inner = zipfile.ZipFile(io.BytesIO(z.read(row["file"])))
        except (KeyError, TypeError, OSError, RuntimeError, zipfile.BadZipFile):
            continue
        yield inner
        yield from nested(inner, depth + 1)


def info(jar):
    """[{id, name, version}] of a Fabric jar, as probe.py's mod_info gives it for a Forge jar."""
    try:
        with zipfile.ZipFile(jar) as z:
            meta = metadata(z)
    except (OSError, zipfile.BadZipFile):
        return []
    if not meta.get("id"):
        return []
    return [{"id": str(meta["id"]), "name": str(meta.get("name") or meta["id"]).strip(), "version": str(meta.get("version") or "")}]


def ids(data):
    """(ids the jar answers to, those of the jars in it too; ids it needs) of a jar (bytes)."""
    try:
        with zipfile.ZipFile(io.BytesIO(data)) as z:
            top = metadata(z)
            answers = _names(top)
            for inner in nested(z):
                answers |= _names(metadata(inner))
    except (OSError, zipfile.BadZipFile):
        return set(), set()
    depends = top.get("depends")
    return answers, {d for d in depends if not ANSWERED_ID.fullmatch(d)} if isinstance(depends, dict) else set()


def own_ids(data):
    """The ids of the mod itself, without the jars in it."""
    try:
        with zipfile.ZipFile(io.BytesIO(data)) as z:
            return _names(metadata(z))
    except (OSError, zipfile.BadZipFile):
        return set()


def _names(meta):
    provides = meta.get("provides")
    return {str(i) for i in [meta.get("id"), *(provides if isinstance(provides, list) else [])] if i}


def dependencies(z):
    """{mod id, "_" for "-": whether the mod needs it} of an open jar, for soft_links.py: false for a mod it only recommends or suggests."""
    meta, out = metadata(z), {}
    for key, needed in (("suggests", False), ("recommends", False), ("depends", True)):
        rows = meta.get(key)
        for i in rows if isinstance(rows, dict) else ():
            out[i.lower().replace("-", "_")] = needed
    return out


def entries(z):
    """({class: {method} or {None} for its on... methods}, {mixin classes}) of an open jar and the jars in it: what the game runs (internal names)."""
    starts, mixins = {}, set()
    for j in [z, *nested(z)]:
        meta = metadata(j)
        points = meta.get("entrypoints")
        for key, rows in (points.items() if isinstance(points, dict) else ()):
            if not STARTS.fullmatch(key):
                continue
            for row in rows if isinstance(rows, list) else [rows]:
                value = row.get("value") if isinstance(row, dict) else row
                if isinstance(value, str) and value:
                    cls, _, member = value.partition("::")
                    starts.setdefault(cls.replace(".", "/"), set()).add(member or None)
        configs = meta.get("mixins")
        for row in configs if isinstance(configs, list) else [configs]:
            name = row.get("config") if isinstance(row, dict) else row
            try:
                config = json.loads(j.read(name).decode("utf-8-sig", "replace"), strict=False)
                package = (config.get("package") or "").replace(".", "/")
            except (KeyError, TypeError, ValueError, AttributeError):
                continue
            for side in ("mixins", "client", "server"):
                mixins |= {(package + "/" if package else "") + m.replace(".", "/") for m in config.get(side) or [] if isinstance(m, str)}
            if isinstance(config.get("plugin"), str):
                starts.setdefault(config["plugin"].replace(".", "/"), set()).add("onLoad")
    return starts, mixins


def class_files(z):
    """(entry name, bytes) of every class of an open jar and of the jars in it that the translation rewrote or that the mod brought along."""
    for j in [z, *nested(z)]:
        for n in j.namelist():
            if n.endswith(".class") and not n.startswith("META-INF/"):
                yield n, j.read(n)


def pins():
    """{Modrinth project: its row of the newest regression set that pins it}: file name, url and SHA-512 of the installed mods."""
    out = {}
    for f in sorted((ROOT / "tools/dev/verify/jars").glob("fabric*.json")):
        for row in json.loads(f.read_text(encoding="utf-8"))["jars"]:
            if row.get("project") in INSTALLED and row["line"][0] == "lib":
                out[row["project"]] = row
    return out


def installed_mods(folder=None):
    """The jars of the native mods, downloaded once into the folder. FABRIC_PROBE_INSTALLED (paths separated by ";") replaces them."""
    given = os.environ.get("FABRIC_PROBE_INSTALLED")
    if given:
        return [pathlib.Path(p) for p in given.split(";") if p.strip()]
    folder = pathlib.Path(folder or ROOT / "build" / "fabric-probe")
    folder.mkdir(parents=True, exist_ok=True)
    rows, out = pins(), []
    for project, name in INSTALLED.items():
        if project not in rows:
            if project in (CONNECTOR, FABRIC_API):
                raise SystemExit(f"no set in tools/dev/verify/jars pins {name}")
            print(f"{name} is in no set of tools/dev/verify/jars: mods that use it count it as missing", flush=True)
            continue
        row = rows[project]
        target = folder / row["file"]
        if not target.exists() or hashlib.sha512(target.read_bytes()).hexdigest() != row["sha512"]:
            request = urllib.request.Request(row["url"], headers={"User-Agent": "mod-link-check"})
            with urllib.request.urlopen(request, timeout=120) as r:
                data = r.read()
            if hashlib.sha512(data).hexdigest() != row["sha512"]:
                raise SystemExit(f"{row['file']}: the download is not the pinned file (SHA-512)")
            target.write_bytes(data)
        out.append(target)
    return out
