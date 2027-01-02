#!/usr/bin/env python3
"""Link probe: translates a directory of legacy mod jars offline (no game) and adds the result to docs/data/mods.json,
like the Sinytra Connector compatibility checker does for Fabric.

usage: probe.py <jar-dir> [--mc b1.7.3|1.0|1.1|1.2.1|1.2.2|1.2.3|1.2.4|1.2.5|1.3.1|1.3.2|1.4|1.4.1|1.4.2|1.4.3|1.4.4|1.4.5|1.4.6|1.4.7|1.5|1.5.1|1.5.2|1.6.1|1.6.2|1.6.3|1.6.4|1.7.2|1.7.10|1.8.9|1.9.4|1.10.2|1.11.2|1.12.2|1.13.2|1.14.4|1.15.2|1.16.5|1.17.1|1.18.2|1.19.2|1.20.1|1.20.2|1.20.3|1.20.4|1.20.5|1.20.6|"1.16.5 Fabric"|"1.18.2 Fabric"|"1.19.2 Fabric"|"1.20.1 Fabric"] [--date YYYY-MM-DD] [--version <layer version>] [--json out.json] [--dry-run] [--no-history] [--fail-on-regression]
       probe.py --from-json probe.json [...]     (convert an earlier run without translating again)

The jars are only read (test-mods/ stays gitignored, never commit or redistribute them); only results are written.
All jars are translated as ONE mod set so mods that extend each other link. Per jar, ./gradlew checkLegacyMod yields:
  links       every reference resolves, few placeholder stubs        -> status "loads" (site: "Ready to test")
  stubs       links, but STUB_LIMIT+ synthesized empty members       -> status "loads" (site: "Partly placeholder")
  gap_shim    missing old Minecraft/Forge functionality (our shim)   -> status "fails"
  gap_mod     missing another mod's API (NEI, Thaumcraft, AE2, ...)  -> status "fails"
  gap_lib     missing removed Java/library code                      -> status "fails"
  gap_version built for another Minecraft version (obfuscation fits none of 1.4.7/1.5.2/1.6.4) -> status "fails"
  gap_dep     a mod or library it requires is not in the set         -> not listed; the dependency goes on docs/data/probe-wanted.json
              (1.13.2-1.20.x: also a mandatory mods.toml dependency nobody answers, whether or not the jar links)
  obsolete    engine patch with nothing to do on 1.21.1 -> not listed
  engine      an engine/performance mod the layer never hosts (loader/.../engine-mods.tsv, any version), or a back-port of what 1.21.1 has
              (backport-mods.tsv, left out by default) -> status "engine", in no percentage
  native      no longer a category (since 2026-12-21): a mod with a NeoForge 1.21.1 version (Modrinth, cached in tools/compat/native-modrinth.tsv) is rated by
              its own link result like the rest and gets the nativeUrl hint. A jar the layer itself skips for a native build (nativeLibrary, bridge) counts
              as "native": in mods.json, not in probe.json
  soft        1.20.1 only: unresolved references that all sit where nothing runs (classes no @Mod/mixin class reaches, or optional integrations that are
              off; tools/compat/soft_links.py, the layer's SoftLink1201 stand-ins throw only when executed) -> status "loads" with a note
--mc 1.20.1 (Forge 1.20.1 jars, remapped in place onto NeoForge 1.21.1) has no shim to link against: it runs ./gradlew gap1201 (loader tools Gap1201: SRG to
Mojang and Forge to NeoForge renames, then every reference is resolved against Minecraft 1.21.1 + NeoForge + the other jars) and turns the unresolved symbols into the
same records, so a jar is "loads" when nothing is left unresolved (a link check of the renamed jar, like the others). It needs build/moddev/artifacts/neoforge-*-merged.jar
(any ./gradlew build) and the gradle cache libraries; GAP1201_TARGETS (comma separated jars) replaces that target list.
With the jars at hand every unresolved reference is judged (gap_origin.py: ours, another mod's other build, a mod that is absent, a library, the
mod's own defect), and any reference of ours makes the mod gap_shim whatever else is missing.
With --resolve-deps, what docs/data/probe-wanted.json notes as missing is downloaded before the first pass.
A jar whose translation failed counts as gap_shim, never as "links", also when nothing else is known about it.
--mc "1.20.1 Fabric" (and the other Fabric versions) runs ./gradlew gapFabric: the Fabric mods go through the lane's translator as one set and are checked
against 1.21.1, NeoForge, Forgified Fabric API and Sinytra Connector (fabric_probe.py downloads the two). A mod whose fabric.mod.json needs a mod that
is not there is gap_dep, because Connector stops the game at it.
A probe proves "translates and links", never "works in game": entries get source "probe", which the site ranks below
maintainer, client and corpus entries (a real run of the same mod always wins) and which never overwrites them.
Every run is also appended to docs/data/probe.json (counts + per-mod list), which the pie chart page docs/probe.html shows.
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import argparse, datetime, glob, io, json, os, pathlib, re, subprocess, sys, tempfile, zipfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import compact_mods, engine_mods, fabric_probe, gap_origin, leave_out, load_path, other_builds, native_lookup, soft_links  # noqa: E402

ROOT = pathlib.Path(__file__).resolve().parents[2]
NATIVE = {"lookup": None}   # set by main(): the native_lookup.Lookup used for the mc versions in native_lookup.NATIVE_MC
DATA = ROOT / "docs" / "data" / "mods.json"
RESOURCES = ROOT / "docs" / "data" / "resources.json"   # the missing-resources tab: every unresolved model/texture reference of the latest run per Minecraft version
HISTORY = ROOT / "docs" / "data" / "probe.json"   # one entry per run: the pie chart page (docs/probe.html) reads it
WANTED = ROOT / "docs" / "data" / "probe-wanted.json"   # what was missing, per Minecraft version: downloaded first by the next run
STUB_LIMIT = 10   # a mod that links but uses this many synthesized (empty) legacy API members is "stubs", not "links"
KEEP_MODS = 10   # runs per Minecraft version that keep their per-mod list; older ones keep only the counts


def norm(s):
    return re.sub(r"[^a-z0-9]+", "", s.lower())


def old_zip_era(mc):
    """Forge 1.6.4 and older (and Beta) mods were mostly distributed as .zip files (ComputerCraft, BuildCraft, RedPower, ...): they are part of the set."""
    return mc.startswith("b") or mc.split(".")[:2] in (["1", "0"], ["1", "1"], ["1", "2"], ["1", "3"], ["1", "4"], ["1", "5"], ["1", "6"])


def scratch_dir(prefix):
    """A scratch folder for one run (translated jars: gigabytes for a large set) under LEGACYCONNECTOR_TMP when set (the root the Gradle tools use,
    e.g. H:/legacyconnector-temp), else the system temp folder; deleted when the script ends, also after sys.exit, unless LEGACYCONNECTOR_TMP_KEEP=1."""
    import atexit, shutil
    root = os.environ.get("LEGACYCONNECTOR_TMP") or None
    if root:
        os.makedirs(root, exist_ok=True)
    d = pathlib.Path(tempfile.mkdtemp(prefix=prefix, dir=root))
    if not os.environ.get("LEGACYCONNECTOR_TMP_KEEP"):
        atexit.register(shutil.rmtree, d, True)
    return d


def class_names(jar):
    """The class files of an archive and, from its mcmod.info, "modid:<id>" and "modname:<name>" of its first mod (empty for an unreadable one)."""
    try:
        with zipfile.ZipFile(jar) as z:
            names = z.namelist()
            info = z.read("mcmod.info").decode("utf-8", "replace") if "mcmod.info" in names else ""
    except (OSError, zipfile.BadZipFile, KeyError, RuntimeError):
        return frozenset()
    ids = re.findall(r'"modid"\s*:\s*"([^"]+)"', info)
    titles = re.findall(r'"name"\s*:\s*"([^"]+)"', info)
    return frozenset([n for n in names if n.endswith(".class")] + ["modid:" + i.lower() for i in ids[:1]] + ["modname:" + norm(t) for t in titles[:1] if norm(t)])


SERVER_BUILD = re.compile(r"(?:(?<![a-z])server|Server|(?<![a-z])bukkit|Bukkit|(?<![a-z])mcpc|MCPC)(?![a-z])")


def server_build(name):
    """A build for the server alone (1.2.5 mods came as two archives), by its file name."""
    return SERVER_BUILD.search(name) is not None


def file_letters(name):
    """The letters a file name starts with, without client/server and the loader's name."""
    stem = re.match(r"[^0-9]*", re.sub(r"^\[[^\]]*\]", "", SERVER_BUILD.sub("", pathlib.PurePath(name).stem))).group()
    return re.sub(r"client|(mc|forge|v|universal)$", "", norm(stem))


def project(name, tags):
    """What an archive is called: its mod's name and the letters its file name starts with. Two builds of one project share one of them; a fork that
    kept the mod id (Had Enough Items and JEI) shares neither."""
    letters = file_letters(name)
    return {t for t in tags if t.startswith("modname:")} | ({"file:" + letters} if letters else set())


def build_key(name, mc=""):
    """Orders builds of one mod by the numbers in their file names, without the Minecraft version (1.12, 1.12.1 for 1.12.2)."""
    stem = pathlib.PurePath(name).stem
    if mc:
        stem = re.sub(r"(?<![0-9.])" + re.escape(".".join(mc.split(".")[:2])) + r"(\.[0-9]+)?(?![0-9.])", "", stem)
    return [int(x) for x in re.findall(r"[0-9]+", stem)]


def split_builds(classes, mc=""):
    """{archive: its class names} -> (the archives to probe together, {left out archive: the newer build that stands for it}, further passes).
    A further pass is (its archives, those of them to rate): the newest build of a project that is left out because of another project's archive (a fork
    under the same mod id) is a mod of its own, so it is rated in the same set with the archives it clashes with taken out.
    Two archives are builds of one mod when they declare the same mod id and share classes, or when most classes of the larger one are in the
    other under the same names and they are one project (two mods that bundle one big library share most classes too). The newest of a project's
    archives stands; between projects (a fork counts its versions its own way) the one with the most classes, because the other mods of the set link
    against it; a server build only when there is no other. Classes that three or more different mods carry are a bundled library and do not count. In one mod set only one
    of them can answer for a class, so the others would be rated by foreign code (fields and lambdas "missing" in a mod's own classes)."""
    def family(a):   # the mod id, else the letters the file name starts with
        return next((c for c in classes[a] if c.startswith("modid:")), None) or re.match(r"[^0-9]*", pathlib.PurePath(a).name.lower()).group()
    carriers = {}
    for a, names in classes.items():
        for c in names:
            carriers.setdefault(c, set()).add(family(a))
    projects = {a: project(a, names) for a, names in classes.items()}
    classes = {a: {c for c in names if len(carriers[c]) < 3 and not c.startswith("modname:")} for a, names in classes.items()}

    def twins(a, b, n):   # n: how many names the two share
        ids = {c for c in classes[a] if c.startswith("modid:")}
        return n >= 5 and bool(ids & classes[b] or n * 2 > max(len(classes[a]), len(classes[b])) and projects[a] & projects[b])
    order = {a: (not server_build(pathlib.PurePath(a).name), build_key(a, mc), str(a)) for a in classes}
    size = {}   # file letters -> the classes of the newest archive with them
    for a in sorted(classes, key=order.get):
        size[file_letters(a)] = len(classes[a])
    kept, older, holders, clashes, forks = [], {}, {}, {}, []
    for a in sorted(classes, key=lambda a: (order[a][0], size[file_letters(a)], order[a]), reverse=True):
        own, shared = classes[a], {}
        for c in own:
            for other in holders.get(c, ()):
                shared[other] = shared.get(other, 0) + 1
        found = [o for o, n in sorted(shared.items(), key=lambda x: (-x[1], str(x[0]))) if twins(a, o, n)]
        if found:
            older[a] = found[0]
            if not any(projects[a] & projects[o] for o in found + forks):   # newest first: a later one of a fork's project is an older build of it
                forks.append(a)
                clashes[a] = set(found)
            continue
        kept.append(a)
        for c in own:
            holders.setdefault(c, []).append(a)
    groups = []
    for f in forks:   # forks of different mods share a pass
        group = next((g for g in groups if not any(twins(f, o, len(classes[f] & classes[o])) for o in g)), None)
        if group is None:
            groups.append([f])
        else:
            group.append(f)
    passes = [(sorted((set(kept) - set().union(*(clashes[f] for f in g))) | set(g)), sorted(g)) for g in groups]
    return sorted(kept), older, passes


def run_probe(jar_dir, out, zips=False, mc="", only="", all_builds=False):
    jars = sorted(pathlib.Path(jar_dir).rglob("*.jar"))
    if zips:   # Beta and 1.2.5-1.6.4 mods came as .zip files (ModLoader and early Forge mods)
        jars = sorted(jars + list(pathlib.Path(jar_dir).rglob("*.zip")))
    if only:   # --only REGEX: probe just these archives (a mod family alone, next to the run of the whole set)
        jars = [j for j in jars if re.search(only, j.name, re.I)]
    if not jars:
        sys.exit(f"no jars in {jar_dir}")
    passes = []
    if not all_builds:
        jars, older, passes = split_builds({j: class_names(j) for j in jars}, mc)
        later = {f for _, rated in passes for f in rated}
        for a, b in sorted(older.items()):
            if a in later:
                print(f"in a further pass: {a.name} (another project with the classes of {b.name})", flush=True)
            else:
                print(f"left out: {a.name} (another build of the mod in {b.name}; --all-builds probes both)", flush=True)
    link_check(jars, out, mc)
    for i, (jar_set, rated) in enumerate(passes, 2):   # only the forks are translated and rated again, the rest of the set answers for its classes
        extra = scratch_dir("probe-pass-") / "records.json"
        print(f"pass {i}: " + ", ".join(j.name for j in rated), flush=True)
        link_check(jar_set, extra, mc, rated)
        records = json.loads(pathlib.Path(out).read_text(encoding="utf-8")) + json.loads(extra.read_text(encoding="utf-8"))
        pathlib.Path(out).write_text(json.dumps(records, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"{1 + len(passes)} pass(es) ran, {len(jars) + sum(len(r) for _, r in passes)} jar(s) rated", flush=True)


def link_check(jars, out, mc="", rate=()):
    """Runs checkLegacyMod on the jars as one mod set and writes its records to out; with rate, only those of the jars are translated and rated."""
    jars, rate = list(jars), set(rate)
    # -PlegacyJar is a comma-separated list: a jar whose name contains a comma is probed through a symlink with a safe name
    safe = scratch_dir("probe-links-")
    for i, j in enumerate(jars):
        if "," in str(j):
            link = safe / f"{i}-{j.name.replace(',', '_')}"
            link.symlink_to(j.resolve())
            jars[i] = link
            if j in rate:
                rate = rate - {j} | {link}
    jar_arg = ','.join(map(str, jars))
    if len(jar_arg) > 6000:   # the Windows command line is limited: hand over a list file ("@file", one path per line)
        listing = safe / "jars.txt"
        listing.write_text(chr(10).join(map(str, jars)), encoding="utf-8")
        jar_arg = "@" + str(listing)
    cmd = [str(ROOT / ("gradlew.bat" if sys.platform == "win32" else "gradlew")), "-q", "checkLegacyMod", f"-PlegacyJar={jar_arg}", f"-PcheckJson={out}"]
    if rate:
        listing = safe / "rate.txt"
        listing.write_text(chr(10).join(sorted(map(str, rate))), encoding="utf-8")
        cmd.append(f"-PcheckRate={listing}")
    # a shipped build reads the jars of the releases next to 1.4.7, 1.5.2 and 1.6.4 by their own names (loader NeighbourNames)
    if mc in PLACEHOLDER_HEAVY or re.match(r"1\.[456](\.\d)?$", mc or ""):   # 1.2.5, 1.3.2, 1.1 and 1.0 jars are hosted through the 1.4.7 chain after the Calamus/Feather join (docs/wiki/Legacy-1.2.5.md)
        cmd.append("-Pmappings125")
    print(f"probing {len(jars)} jar(s) as one mod set" + (f", rating {len(rate)}" if rate else "") + " ...", flush=True)
    r = subprocess.run(cmd, cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    if r.returncode != 0 or not pathlib.Path(out).exists():
        sys.exit(r.stdout[-3000:] + "\nprobe failed")
    for line in r.stdout.splitlines():   # the resource check says here whether it ran (it is skipped without the vanilla client jar)
        if line.startswith("Asset check"):
            print(line, flush=True)


def gap1201_targets():
    """Minecraft 1.21.1 + NeoForge jars and the libraries of the game class path, the target of the 1.20.1 gap report."""
    env = os.environ.get("GAP1201_TARGETS")
    if env:
        return env
    arts = []
    for base in (ROOT / "build" / "moddev" / "artifacts", ROOT.parents[2] / "build" / "moddev" / "artifacts"):   # a worktree reuses the main checkout's build
        arts = sorted(base.glob("neoforge-*-merged.jar")) + [j for j in sorted(base.glob("neoforge-*.jar"))
                                                              if "-merged" not in j.name and "-sources" not in j.name and "client-extra" not in j.name]
        if arts:
            break
    if not arts:
        sys.exit("no build/moddev/artifacts/neoforge-*-merged.jar: run ./gradlew build once, or set GAP1201_TARGETS")
    gradle_home = pathlib.Path(os.environ["GRADLE_USER_HOME"]) if os.environ.get("GRADLE_USER_HOME") else pathlib.Path.home() / ".gradle"   # Gradle's own cache location
    cache = gradle_home / "caches" / "modules-2" / "files-2.1"
    groups = ["io.netty", "it.unimi.dsi", "org.lwjgl", "com.ibm.icu", "org.apache.commons", "commons-io", "commons-codec", "commons-logging", "com.google.guava",
              "com.google.code.gson", "com.google.code.findbugs", "org.jetbrains", "com.github.oshi", "net.java.dev.jna", "com.mojang", "org.slf4j",
              "org.apache.logging.log4j", "com.electronwill.night-config", "net.neoforged", "net.neoforged.fancymodloader", "cpw.mods", "io.github.llamalad7",
              "org.joml", "net.sf.jopt-simple", "org.apache.httpcomponents", "org.ow2.asm", "net.fabricmc", "org.jspecify", "org.lz4", "org.checkerframework",
              "com.google.errorprone", "org.jline", "net.minecrell"]
    skip = ("sources", "javadoc", "installertools", "jst", "moddev", "srgutils", "neoform", "AutoRenaming", "DevLaunch", "JarJar", "minecraft-dependencies",
            "binarypatcher", "cli-utils", "gradle", "fatjar", "at-parser", "natives", "javadoctor", "mergetool-2.0.0")

    def vkey(v):
        return [int(x) if x.isdigit() else 0 for x in re.split(r"[.\-+]", v)]
    best = {}
    for g in groups:
        for j in glob.glob(str(cache / g / "**" / "*.jar"), recursive=True):
            rel = pathlib.Path(j).relative_to(cache).as_posix()
            if any(x in rel for x in skip) and "mergetool-2.0.3-api" not in rel:
                continue
            parts = rel.split("/")
            art = (parts[0], parts[1])
            if art not in best or vkey(parts[2]) > vkey(best[art][0]):
                best[art] = (parts[2], j)
    jars = [a.as_posix() for a in arts] + [pathlib.Path(j).as_posix() for _, j in best.values()]
    libs = os.environ.get("GAP1201_LIBS")   # a folder of NeoForge 1.21.1 mods (libraries the pack would install natively): references into them are checked against the real classes
    if libs:
        for folder in libs.split(";"):   # several folders: ';'-separated (a ':' would clash with drive letters)
            jars += [j.as_posix() for j in sorted(pathlib.Path(folder).glob("*.jar"))]
    return ",".join(jars)


def mod_info(jar):
    """[{id, name, version}] from META-INF/mods.toml of a 1.20.1 Forge jar (or neoforge.mods.toml)."""
    import tomllib
    try:
        with zipfile.ZipFile(jar) as z:
            for n in ("META-INF/mods.toml", "META-INF/neoforge.mods.toml"):
                if n in z.namelist():
                    t = tomllib.loads(z.read(n).decode("utf-8", "replace"))
                    out = []
                    for m in t.get("mods", []):
                        v = str(m.get("version", ""))
                        if v.startswith("${") or not v:
                            try:
                                mm = re.search(r"Implementation-Version:\s*(\S+)", z.read("META-INF/MANIFEST.MF").decode("utf-8", "replace"))
                                v = mm.group(1) if mm else ""
                            except KeyError:
                                v = ""
                        out.append({"id": m.get("modId", ""), "name": m.get("displayName") or m.get("modId", ""), "version": v})
                    return out
    except Exception:
        pass
    return []


def native_libraries():
    """Mod ids of forward/1.20.1/libraries.tsv: 1.20.1 libraries replaced by their native NeoForge 1.21.1 build when the pack has it."""
    f = ROOT / "loader" / "src" / "main" / "resources" / "legacyconnector" / "forward" / "1.20.1" / "libraries.tsv"
    return {l.split("	")[0] for l in f.read_text(encoding="utf-8").splitlines() if l.strip() and not l.startswith("#")}


def not_translated(jar):
    """Why the layer never translates this jar, or "": a Fabric/Quilt jar without a Forge mods.toml is Sinytra Connector's (LegacyJarInspector.inspect only takes
    mods.toml / neoforge.mods.toml jars; a multi-loader jar WITH a mods.toml is translated and its fabric.mod.json dropped, so it is not listed here)."""
    try:
        with zipfile.ZipFile(jar) as z:
            names = set(z.namelist())
            # a mods.toml that only asks for Sinytra Connector is no Forge part (loader ConnectorPlaceholder)
            placeholder = "fabric.mod.json" in names and any(
                re.search(r"""(?m)^[^#\r\n]*["']connector:placeholder["']\s*=\s*true\b""", z.read(n).decode("utf-8", "replace"))
                for n in ("META-INF/mods.toml", "META-INF/neoforge.mods.toml") if n in names)
    except Exception:
        return ""
    if placeholder or ("fabric.mod.json" in names or "quilt.mod.json" in names) and "META-INF/mods.toml" not in names and "META-INF/neoforge.mods.toml" not in names:
        return "Fabric/Quilt jar: loaded by Sinytra Connector, never translated by the layer"
    return ""


def _lang_provider_manifest(data):
    """FMLModType: LANGPROVIDER in a jar manifest (LegacyModLocator.langProviderManifest)."""
    for line in data.decode("utf-8", "replace").splitlines():
        k, _, v = line.partition(":")
        if k.strip() == "FMLModType" and v.strip() == "LANGPROVIDER":
            return True
    return False


def _nested_lang_provider(z, depth):
    for n in z.namelist():
        if n == "META-INF/MANIFEST.MF" and _lang_provider_manifest(z.read(n)):
            return True
        if depth < 3 and n.startswith("META-INF/jarjar/") and n.endswith(".jar"):
            try:
                with zipfile.ZipFile(io.BytesIO(z.read(n))) as inner:
                    if _nested_lang_provider(inner, depth + 1):
                        return True
            except Exception:
                continue
    return False


def language_provider(jar):
    """A Forge-era FML language provider (FMLModType LANGPROVIDER, in the jar or nested under META-INF/jarjar/: Kotlin for Forge 4.x, Scalable Cats Force).
    NeoForge 1.21.1 has no such mod type: the game claims the jar without loading it (LegacyModLocator.forgeLanguageProvider) and the mods written for that
    language run on the provider's NeoForge 1.21.1 build (Forge1201Holdbacks), so the jar's own link result says nothing. A neoforge.mods.toml jar is not one."""
    try:
        with zipfile.ZipFile(jar) as z:
            if "META-INF/neoforge.mods.toml" in z.namelist():
                return False
            return _nested_lang_provider(z, 0)
    except Exception:
        return False


MOD_DEFECTS = ROOT / "tools" / "compat" / "mod-defects.tsv"


def mod_defects():
    """{(mc, mod id): {symbol: proof}} of tools/compat/mod-defects.tsv: unresolved references proven to fail on real Forge too (the mod's own defect)."""
    out = {}
    if not MOD_DEFECTS.exists():
        return out
    for line in MOD_DEFECTS.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        f = line.split("\t")
        if len(f) >= 4:
            out.setdefault((f[0], f[1].lower()), {})[f[2]] = f[3]
    return out


def annotate_mod_defects(rec, table=None):
    """The proven mod-own defects among a record's unresolved references, as rec["modDefects"] (symbol: proof). The rating is not changed."""
    table = mod_defects() if table is None else table
    found = {}
    for m in rec.get("mods") or []:
        rows = table.get((rec.get("mc", ""), m["id"].lower()), {})
        found.update({s: p for s, p in rows.items() if s in (rec.get("missing") or [])})
    if found:
        rec["modDefects"] = found
    return rec


def dotted(kind, sym):
    """A gap report symbol (internal names, descriptors) as the dotted name probe.py classifies by prefix."""
    if kind != "class":
        name, mark, final = sym.partition("<final")   # a final method the jar overrides, a final class it extends: the reason stays readable
        sym = re.split(r"[(:]", name, maxsplit=1)[0] + mark + final
    return sym.replace("/", ".")


# Forward-remapped Forge versions that run through the 1.20.1 pipeline (build.gradle registerGap tasks)
FORWARD_GAP_TASKS = {
    "1.13.2": "gap1132",   # forward stage Y0 in front of the 1.14.4 stage (docs/wiki/Legacy-1.13.2.md)
    "1.14.4": "gap1144",   # forward stage Z0 in front of the 1.15.2 stage (docs/wiki/Legacy-1.14.4.md)
    "1.20.1": "gap1201",
    # 1.20.2 to 1.20.6 (Forge and NeoForge) are 1.20.1 jars with a release of their own (Mc120xJars), which the gap tool reads from each jar
    "1.20.2": "gap1201", "1.20.3": "gap1201", "1.20.4": "gap1201", "1.20.5": "gap1201", "1.20.6": "gap1201",
    "1.19.2": "gap1192",
    "1.18.2": "gap1182",
    "1.17.1": "gap1171",
    "1.16.5": "gap1165",
    "1.15.2": "gap1152",
}


def run_gap1201(jar_dir, out, keep_detail=None, mc="1.20.1"):
    """The forward-pipeline (1.16.5-1.20.1) equivalent of run_probe: ./gradlew gap<ver> over the directory, converted to the records checkLegacyMod writes."""
    task = FORWARD_GAP_TASKS[mc]
    jars = sorted(pathlib.Path(jar_dir).glob("*.jar"))   # as the gradle task does: top level only (a pack's .connector/ holds Sinytra's remapped Fabric jars)
    if not jars:
        sys.exit(f"no jars in {jar_dir}")
    tmp = scratch_dir(f"{task}-")
    report = tmp / f"{task}.txt"
    listing = tmp / "targets.txt"   # "@file": the target list is longer than the Windows command line
    listing.write_text(gap1201_targets(), encoding="utf-8")
    cmd = [str(ROOT / ("gradlew.bat" if sys.platform == "win32" else "gradlew")), "-q", task, f"-PtargetJars=@{listing.as_posix()}",
           f"-PgapJars={pathlib.Path(jar_dir).resolve()}", f"-PgapReport={report}", "-Pgap.translate=true"]
    if os.environ.get("GAP_HEAP"):   # e.g. 8g: 480 jars did not fit the task's 3g default on the CI runner (OutOfMemoryError, 2026-12-14: no 1.20.1 result)
        cmd.append("-Pgap.heap=" + os.environ["GAP_HEAP"])
    if os.environ.get("GAP1201_ASSUME_NATIVE"):   # e.g. mcjty/theoneprobe/api/,dev/emi/emi/api/,me/shedaniel/rei/ : API packages of libraries the pack gets as native 1.21.1 builds
        cmd.append("-Pgap.assumeNative=" + os.environ["GAP1201_ASSUME_NATIVE"])   # the report is of the jars AFTER the layer (facades, library bridges, renames)
    translated = os.environ.get("GAP1201_TRANSLATED_DIR") or str(tmp / "translated")   # the translated jars (what the layer leaves): the soft/hard scan reads them,
    cmd.append("-Pgap.translated.dir=" + translated)                                    # because the report names are the renamed ones (Mojang, NeoForge)
    print(f"gap report for {len(jars)} Forge {mc} jar(s) ...", flush=True)
    r = subprocess.run(cmd, cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    detail = pathlib.Path(str(report) + ".detail.tsv")
    if r.returncode != 0 or not detail.exists():
        sys.exit(r.stdout[-3000:] + "\nprobe failed")
    if keep_detail:   # the full per-jar symbol list (records keep only 20): tools/compat/atm9_run.py ranks the blockers from it
        import shutil
        shutil.copyfile(detail, keep_detail)
        shutil.copyfile(status_file(detail), status_file(keep_detail))
    records_1201(jars, detail, out, keep_detail, translated, mc=mc)


def run_gap_fabric(jar_dir, out, keep_detail=None, mc="1.20.1 Fabric"):
    """run_gap1201 for Fabric jars: ./gradlew gapFabric, with the native mods Connector needs beside the set."""
    if not fabric_probe.lane(mc):
        sys.exit(f"the loader of this checkout translates no Fabric mods for {fabric_probe.game(mc)}")
    jars = sorted(pathlib.Path(jar_dir).glob("*.jar"))
    if not jars:
        sys.exit(f"no jars in {jar_dir}")
    tmp = scratch_dir("gapfabric-")
    report, listing = tmp / "gapfabric.txt", tmp / "targets.txt"
    listing.write_text(gap1201_targets(), encoding="utf-8")
    translated = os.environ.get("GAP1201_TRANSLATED_DIR") or str(tmp / "translated")
    installed = ";".join(p.resolve().as_posix() for p in fabric_probe.installed_mods())
    gradlew = [str(ROOT / ("gradlew.bat" if sys.platform == "win32" else "gradlew")), "-q"]
    clean = ["-PvanillaClean"] if os.environ.get("FABRIC_PROBE_CLEAN", "1") != "0" else []   # Minecraft without NeoForge's patches: Connector's mixins are held against it
    if clean and subprocess.run([*gradlew, *clean, "createMinecraftArtifacts"], cwd=ROOT).returncode != 0:
        print("no Minecraft jar without patches: injections that have no place in 1.21.1 are not looked for", flush=True)
        clean = []
    cmd = [*gradlew, *clean, "gapFabric", f"-PfabricMc={fabric_probe.game(mc)}", f"-PtargetJars=@{listing.as_posix()}", f"-PgapJars={pathlib.Path(jar_dir).resolve()}",
           f"-PgapReport={report}", f"-PfabricInstalled={installed}", "-Pgap.translated.dir=" + translated]
    if os.environ.get("GAP_HEAP"):
        cmd.append("-Pgap.heap=" + os.environ["GAP_HEAP"])
    print(f"gap report for {len(jars)} jar(s) of {mc} ...", flush=True)
    r = subprocess.run(cmd, cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")
    detail = pathlib.Path(str(report) + ".detail.tsv")
    if r.returncode != 0 or not detail.exists():
        sys.exit(r.stdout[-3000:] + "\nprobe failed")
    for line in r.stdout.splitlines():
        if line.startswith(("without game=", "not translated")) or line.endswith("translated and checked"):
            print(line, flush=True)
    if keep_detail:
        import shutil
        shutil.copyfile(detail, keep_detail)
        shutil.copyfile(status_file(detail), status_file(keep_detail))
    records_1201(jars, detail, out, keep_detail, translated, mc=mc)
    if os.environ.get("FABRIC_PROBE_CONNECTOR_CHECK", "0") != "0":
        connector_summary(translated, mc)


def connector_summary(translated, mc):
    """Connector's own transformer and Mixin over the translated jars (tools/dev/connector_check.py): printed only, no rating depends on it yet."""
    sys.path.insert(0, str(ROOT / "tools/dev"))
    import connector_check
    try:
        findings, summary, _ = connector_check.check([translated], heap=os.environ.get("FABRIC_CHECK_HEAP", "4g"), timeout=1800)
    except (SystemExit, Exception) as e:   # an optional step: the probe's results stand without it
        print(f"Connector check of {mc} did not run: {e}", flush=True)
        return
    print(f"Connector check of {mc} (does not change the ratings)\n{summary}\n{connector_check.table(findings)}", flush=True)


def status_file(detail):
    """The list the gap tools write beside <report>.detail.tsv: jar, kind (refused, version, failed, needs, lost), text."""
    detail = pathlib.Path(detail)
    return detail.with_name(re.sub(r"(\.detail)?\.tsv$", "", detail.name) + ".status.tsv")


def read_status(detail):
    """{jar: {kind: [text]}} of status_file(detail); empty when an older report has none."""
    out, f = {}, status_file(detail)
    for line in f.read_text(encoding="utf-8").splitlines() if f.exists() else ():
        c = line.split("\t", 2)
        if len(c) == 3:
            out.setdefault(c[0], {}).setdefault(c[1], []).append(c[2])
    return out


def records_1201(jars, detail, out, keep_detail=None, translated=None, mc="1.20.1"):
    """The records of a forward-pipeline gap report (detail.tsv: <jar, kind, symbol>) over `jars`: link result, native 1.21.1 version (Modrinth, cached), engine/library
    replacement and, for jars with unresolved references, the soft/hard verdict (tools/compat/soft_links.py). Needs the jars again (class files are scanned)."""
    detail = pathlib.Path(detail)
    fabric, status = fabric_probe.is_fabric(mc), read_status(detail)
    missing, refs, symbols = {}, {}, {}
    for line in detail.read_text(encoding="utf-8").splitlines():
        jar, k, sym = line.split("\t", 2)
        if k == "refs":
            refs[jar] = int(sym)
        else:
            missing.setdefault(jar, []).append(dotted(k, sym))
            symbols.setdefault(jar, []).append((k, sym.replace(".", "/") if k == "class" else sym))
    soft_rows = []
    records = []
    # jars the loader's EngineSignature flags as likely engine/performance mods (written by the gap tool beside the detail file): a flag for the
    # maintainer, the jar keeps its result; annotate_engine drops it for jars the engine list already names
    suspects = {}
    engine_file = detail.with_name(detail.name.replace(".detail.tsv", ".engine.tsv"))
    if engine_file != detail and engine_file.exists():
        for line in engine_file.read_text(encoding="utf-8").splitlines():
            if "\t" in line:
                jar, why = line.split("\t", 1)
                suspects[jar] = why
    conflicts = {}   # what a pack with two of the jars would break in the packages both ship (written by the gap tool beside the detail file)
    conflict_file = detail.with_name(detail.name.replace(".detail.tsv", ".conflicts.tsv"))
    if conflict_file != detail and conflict_file.exists():
        for line in conflict_file.read_text(encoding="utf-8").splitlines():
            jar, other, member = line.split("\t", 2)
            conflicts.setdefault(jar, {}).setdefault(other, []).append(member)
    defects = mod_defects()
    beside = []
    if fabric and missing:
        try:
            beside = fabric_probe.installed_mods()
        except (Exception, SystemExit) as e:
            print(f"  the native mods beside the set are not at hand: {e}", flush=True)
    natives = [j for folder in os.environ.get("GAP1201_LIBS", "").split(";") if folder for j in pathlib.Path(folder).glob("*.jar")]
    index = gap_origin.Index(jars, beside if fabric else natives)
    answered = gap_origin.ANSWERED_IDS | gap_origin.library_ids()
    for j in jars:
        with zipfile.ZipFile(j) as z:
            classes = sum(1 for n in z.namelist() if n.endswith(".class"))
        miss = sorted(set(missing.get(j.name, [])))
        if not fabric:   # a jar that carries its Fabric build too: Forge loads none of it, and never had Fabric's names
            found = len(miss)
            miss = [m for m in miss if not fabric_side(m)]
            if found > len(miss):
                symbols[j.name] = [(k, s) for k, s in symbols.get(j.name, []) if not fabric_side(s)]
        # the telling ones first: Forge and Minecraft symbols before the other mods' (cause() looks at all of them)
        miss.sort(key=lambda m: (not m.startswith(("net.minecraftforge.", "net.neoforged.", "net.minecraft.", "com.mojang.")), m))
        info = fabric_probe.info(j) if fabric else mod_info(j)
        state = status.get(j.name, {})
        rec = {"jar": j.name, "mc": mc, "mods": info, "classes": classes, "synthesizedMembers": 0, "references": refs.get(j.name, 0)}
        if j.name in suspects:
            rec["engineSuspect"] = suspects[j.name]
        if j.name in conflicts:
            rec["sharedConflicts"] = [{"with": o, "count": len(m), "members": m[:5]} for o, m in sorted(conflicts[j.name].items())]
        lookup = NATIVE["lookup"]
        if lookup and mc in native_lookup.NATIVE_MC:   # is there a native NeoForge 1.21.1 version of this mod? (cached answers, one request at a time otherwise)
            row = lookup(j, info[0]["id"] if info else "")
            if row and row["native"]:
                rec["hasNative"] = True
                rec["nativeUrl"] = native_lookup.url_of(row)
        if not fabric and ((info and all(m["id"].lower() in native_libraries() for m in info)) or language_provider(j)):
            rec["result"] = "obsolete"   # a library with a native 1.21.1 build of the same mod id: the layer skips this jar (NativeLibraries1201), the native build is what runs
            rec["hasNative"] = True
            rec["nativeLibrary"] = True
        elif "failed" in state or fabric and not state.get("refused") and not state.get("version") and j.name not in refs:
            why = (state.get("failed") or ["the link check has no answer for it"])[0]
            rec.update({"result": "unresolved", "failed": True, "reason": why, "unresolved": 0, "missing": []})   # never "links": nothing of it was checked
        elif "refused" in state:
            rec.update({"result": "obsolete", "notTranslated": state["refused"][0]})
        elif "version" in state:
            rec.update({"result": "other-version", "reason": state["version"][0]})
        elif not fabric and not_translated(j):
            rec.update({"result": "obsolete", "notTranslated": not_translated(j)})   # the layer never touches it: its unresolved names (Fabric intermediary...) are not gaps
        elif miss:
            rec.update({"result": "unresolved", "unresolved": len(miss), "missing": miss[:20]})
            try:   # soft or hard: does anything that runs hold an unresolved reference?
                target = pathlib.Path(translated) / j.name if translated and (pathlib.Path(translated) / j.name).exists() else j   # report names are post-layer names
                entry = soft_links.scan_entry(target, sorted(symbols.get(j.name, [])), fabric)
                soft, hard, off = soft_links.soft_verdict(entry)
                rec.update({"soft": soft, "hardSymbols": hard, "softOff": off})
                try:   # which hard references sit on the LOAD path (clinit/constructors/registration/setup events): they kill loading, the rest only fails when played
                    hard_syms = [(sym["k"], sym["s"]) for sym in entry["syms"] if soft_links.sym_is_hard(sym, entry["deps"])]
                    verdicts, holders = load_path.analyse_load_path(target, hard_syms, fabric) if hard_syms else ({}, {})
                    onload = sorted(s for (k, s), v in verdicts.items() if v == "load")
                    rec["loadPath"] = len(onload)
                    rec["loadPathSymbols"] = [f"{x.replace('/', '.')} (in {holders[next(kk for kk in holders if kk[1] == x)][0][0].replace('/', '.').rsplit('.', 1)[-1]})" for x in onload[:5]]
                except Exception as e:
                    print(f"  load-path scan of {j.name} failed: {e}", flush=True)
                dead_code = sorted(dotted(sym["k"], sym["s"]) for sym in entry["syms"] if sym.get("deadPrivate"))
                if dead_code:
                    rec["deadCode"] = dead_code   # held only by private methods nothing in the jar reaches: a note, the rating stays
                for sym in entry["syms"]:
                    soft_rows.append((j.name, sym["k"], sym["s"], sym["area"], sym["dep"], sym["holderClass"], "hard" if soft_links.sym_is_hard(sym, entry["deps"]) else "soft"))
            except Exception as e:   # unreadable jar: no verdict, it keeps the plain "unresolved" rating
                print(f"  soft scan of {j.name} failed: {e}", flush=True)
        else:
            rec["result"] = "links"
        needs = []
        if rec["result"] in ("links", "unresolved") and not rec.get("failed"):   # ids nothing in the set, the layer or a mod beside it answers to
            needs = sorted(set(state.get("needs") or []) | set([] if fabric else gap_origin.unmet_dependencies(j, index, answered)))
        if needs:
            name = info[0]["name"] if info else j.name
            rec["missingDependencies"] = [f"{name} requires {i} (not installed)" for i in needs]
            if rec["result"] == "links" or rec.get("soft"):   # the game stops at it, so the rest of the result does not matter yet
                rec["result"] = "missing-dependency"
        if state.get("lost"):
            rec["lost"] = [x for x in state["lost"] if not x.endswith(" is used")]   # a library of the jar whose installed 1.21.1 build answers is no loss
        if rec.get("result") == "unresolved":
            annotate_mod_defects(rec, defects)
        if miss and rec.get("result") in ("unresolved", "missing-dependency"):
            gap_origin.annotate([rec], index, defects, {j.name: miss})   # all of them: the record's own list is cut short
        audit_file = pathlib.Path(translated) / (j.name + ".audit.json") if translated else None
        if audit_file and audit_file.exists() and rec.get("result") != "obsolete":   # the translation audit gap1201 wrote beside the translated jar (not for jars the layer skips)
            try:
                rec["audit"] = json.loads(audit_file.read_text(encoding="utf-8"))
            except ValueError:
                pass
        records.append(rec)
    if keep_detail:   # per unresolved reference: the class that holds it and whether that is soft (nothing that runs) or hard
        pathlib.Path(str(keep_detail) + ".soft.tsv").write_text("jar\tkind\tsymbol\tarea\tdependency\tholder class\tverdict\n" + "".join("\t".join(r) + "\n" for r in soft_rows), encoding="utf-8")
    pathlib.Path(out).write_text(json.dumps(records), encoding="utf-8")


# what a missing symbol belongs to: our shim (old Minecraft/Forge not built yet), old Java/library code, or another mod's API (gap_origin.py)
# SHIM_PREFIXES holds the APIs the layer provides itself (LibraryBridges: NEI -> JEI, Baubles -> Curios, Waila -> Jade, CodeChickenLib) too
LIB_PREFIXES, SHIM_PREFIXES, INTERMEDIARY = gap_origin.LIB_PREFIXES, gap_origin.SHIM_PREFIXES, gap_origin.INTERMEDIARY


def fabric_side(symbol):
    """A reference only Fabric code can hold: an intermediary class name or Fabric's own API (dotted or internal form)."""
    dotted_name = symbol.replace("/", ".")
    return bool(INTERMEDIARY.match(dotted_name)) or dotted_name.startswith("net.fabricmc.")


def cause(missing, fabric=False):
    """gap_shim (needs old Minecraft/Forge functionality), gap_mod (another mod's API) or gap_lib (removed Java/library code).
    A class the game cannot define (it overrides a final method or extends a final class, whoever owns that) is the layer's to look at, not missing code."""
    if any("<final" in m for m in missing):
        return "gap_shim"
    ours = missing if fabric else [m for m in missing if not INTERMEDIARY.match(m)]   # a Forge jar naming Fabric's intermediary classes: no Forge had them either
    if any(m.startswith(SHIM_PREFIXES + (("net.fabricmc.",) if fabric else ())) for m in ours):   # an old Fabric API member is the lane's to translate
        return "gap_shim"
    if any(not m.startswith(LIB_PREFIXES) for m in missing):
        return "gap_mod"
    return "gap_lib"


def annotate_engine(records):
    """Marks the records of engine/performance mods the layer never hosts and of back-ports it leaves out by default (tables loader/.../engine-mods.tsv and
    backport-mods.tsv, the ones the loader skips jars by)."""
    rows = engine_mods.load_all()
    for rec in records:
        if rec.get("mods") and not rec.get("engine"):
            row = engine_mods.find(rec.get("mc", ""), [m["id"] for m in rec["mods"]], rows=rows,
                                   mod_versions=[str(m.get("version") or "") for m in rec["mods"]])
            if row:
                if "checked" in row:
                    rec["backport"] = True
                rec["engine"] = row["id"]
                rec["engineReplacement"] = row["replacement"]
                rec["engineReason"] = row["reason"]
        if rec.get("engine"):
            rec.pop("engineSuspect", None)
    suspects = [r for r in records if r.get("engineSuspect")]
    if suspects:   # the maintainer's worklist: add the real engine mods to loader/.../engine-mods.tsv (client conveniences stay off it)
        print(f"engine suspects (not on engine-mods.tsv; still loaded): {len(suspects)}")
        for r in suspects:
            print(f"  {r['jar']}: {r['engineSuspect']}")


def result_counts(records):
    """Jars per result for the run's summary line; an engine mod counts as "engine" whatever its link result (it is never hosted, as on the site)."""
    counts = {}
    for r in records:
        k = "engine" if r.get("engine") else r["result"]
        counts[k] = counts.get(k, 0) + 1
    return counts


def kind(rec):
    """The category a record counts as: links, stubs (links but largely placeholders), soft (1.20.1: unresolved only in code that never runs),
    gap_shim / gap_mod / gap_lib, obsolete, and engine (never hosted by design, in no percentage). A mod that also has a native NeoForge 1.21.1 build is
    rated by its own link result like every other mod (maintainer, 2026-12-21; it used to be left out as "native") and only carries the nativeUrl hint; the
    1.20.1 libraries the layer itself skips for their native build (nativeLibrary) and the old libraries it replaces by a modern mod (bridge: JEI 4, Waila,
    Baubles) are the only records still counted as "native"."""
    if rec.get("engine"):
        return "engine"
    if rec.get("nativeLibrary") or rec.get("bridge"):
        return "native"   # the layer itself skips this library jar for its native 1.21.1 build: there is no link result to rate
    if rec["result"] == "unresolved" and rec.get("soft"):
        return "soft"
    if rec["result"] == "links":
        if rec.get("synthesizedMembers", 0) < STUB_LIMIT:
            return "links"
        return "gap_dep" if (rec.get("gapOrigin") or {}).get("absent") else "stubs"   # placeholders for a mod that is not there
    origin = rec.get("gapOrigin")
    if rec["result"] == "missing-dependency":   # a layer gap beside the absent mod is not hidden by it
        return "gap_shim" if origin and origin.get("shim") and not rec.get("soft") and not rec.get("linksWithoutDependency") else "gap_dep"
    if rec["result"] == "other-version":
        return "gap_version"
    if rec["result"] == "unresolved":
        if rec.get("failed"):
            return "gap_shim"
        if not origin:   # no jars at hand when the record was made
            return cause(rec.get("missing") or [], fabric_probe.is_fabric(rec.get("mc") or ""))
        if origin.get("shim"):
            return "gap_shim"
        if origin.get("absent") or rec.get("missingDependencies"):
            return "gap_dep"
        if origin.get("mismatch"):
            return "gap_mod"
        return "gap_lib" if origin.get("lib") else "gap_shim"   # only the mod's own defects are left: not another mod's, the note says so
    return rec["result"]


def left_out(rec):
    """Why the results do not list this record at all, or "" (maintainer, 2027-01-01): a mod that needs one the set lacks is not rated, and what
    the layer leaves alone is no result of the check. Engine mods stay listed."""
    if rec.get("engine") or not rec.get("result"):
        return ""
    k = kind(rec)
    return {"gap_dep": "a mod or library it needs is not installed", "native": "its native 1.21.1 build runs instead",
            "obsolete": "not translated by the layer"}.get(k, "")


GAP_TEXT = {
    "gap_shim": "needs Minecraft or Forge features the layer does not have yet",
    "gap_mod": "needs code from another mod or API that is not available or does not match",
    "gap_lib": "uses old Java or library code that no longer exists",
    "gap_dep": "needs another mod that was not installed",
    "gap_version": "was built for another Minecraft version than the layer supports",
}


def asset_note(rec):
    """One sentence about references that point at nothing after translation (rendering smoke test), or ''."""
    a = rec.get("assets") or {}
    if not a.get("layer"):
        return ""
    ex = [e[len("[layer] "):] for e in a.get("examples", []) if e.startswith("[layer] ")][:2]
    return f" Resource check: {a['layer']} model/texture reference(s) are missing after translation (rendering may show missing textures or models), e.g. " + "; ".join(ex) + "."


PLACEHOLDER_HEAVY = ("1.2.5", "1.2.4", "1.2.3", "1.2.2", "1.2.1", "1.3.2", "1.3.1", "1.1", "1.0")   # versions whose "links" is only a weak signal: the join to 1.4.7 leaves many game members as empty synthesized stubs


def stub_note(rec):
    """1.2.5 only: how many empty placeholders a jar uses, also when it is not a "links" row (the table of a failed jar would otherwise hide it)."""
    n = rec.get("synthesizedMembers", 0)
    if rec.get("mc") not in PLACEHOLDER_HEAVY or not n or kind(rec) in ("links", "stubs"):
        return ""
    return f" It also uses {n} empty placeholder feature(s) of the {rec.get('mc')} layer."


def conflict_note(rec):
    """What breaks only when another mod of the set is installed too: both ship one library unrelocated and the game serves one copy. The rating stays."""
    found = sorted(rec.get("sharedConflicts") or [], key=lambda c: (-c["count"], c["with"]))
    if not found:
        return ""
    one = found[0]
    return (f" Conflict: together with {one['with']} the game loads that jar's copy of a library both ship, which lacks {one['count']} feature(s) this mod uses, e.g. "
            f"{one['members'][0]}." + (f" The same kind of conflict exists with {len(found) - 1} other mod(s)." if len(found) > 1 else ""))


def lost_note(rec):
    """What the translation of a Fabric jar took out (mixins without a place in 1.21.1, nested jars), or ''."""
    lost = rec.get("lost") or []
    if not lost:
        return ""
    one = lost[0] if len(lost[0]) <= 200 else lost[0][:200] + "..."
    return f" The translation left out or made optional {len(lost)} part(s) of the jar, e.g. {one.rstrip('.')}."


def note(rec, layer):
    return note_links(rec, layer) + other_builds.note(rec) + stub_note(rec) + lost_note(rec) + conflict_note(rec) + asset_note(rec)


def note_links(rec, layer):
    base = f"Automated check {layer}: " if layer else "Automated check: "
    k = kind(rec)
    if k == "engine" and rec.get("backport"):
        return "Not needed: " + rec.get("engineReason", "") + ". Not loaded by default; mods.loadBackports loads it."
    if k == "engine":
        text = "Engine mod: not needed. " + rec.get("engineReason", "").rstrip(".") + "."
        if rec.get("engineReplacement"):
            text += " Modern replacement: " + rec["engineReplacement"] + "."
        return text
    if k == "native" and rec.get("bridge"):
        return (f"Not loaded: install the 1.21.1 version of {rec['bridge']} instead. The layer runs what old mods register with this mod on it.")
    if k == "native":
        link = f" ({rec['nativeUrl']})" if rec.get("nativeUrl") else ""
        mc = rec.get("mc") or "1.20.1"
        return (f"Use the native 1.21.1 version{link}: a NeoForge 1.21.1 build of this mod exists, so the {mc} jar should not be loaded. "
                + (f"The layer skips the {mc} library jar when the native build is installed." if rec.get("nativeLibrary") else
                   f"For reference, the {mc} jar itself: {rec.get('unresolved', 0)} unresolved reference(s)." if rec["result"] == "unresolved" else f"The {mc} jar itself links."))
    if k == "soft":
        off = ", ".join(rec.get("softOff") or []) or "optional integrations"
        return (f"{base}starts: its {rec.get('unresolved', 0)} unresolved reference(s) sit only in code that nothing runs at startup "
                f"(optional integrations that are off: {off}; the layer's stand-ins throw only if that code is used). The game was not started: this is a structural verdict, not a play test."
                + unresolved_notes(rec))
    if k in ("links", "stubs"):
        stubs = rec.get("synthesizedMembers", 0)
        text = f"{base}translates offline and everything it uses exists ({rec.get('classes', 0)} classes)."
        if k == "stubs":
            text += f" But {stubs} features it uses are empty placeholders, so large parts probably do nothing."
        elif stubs:
            text += f" {stubs} minor feature(s) it uses are empty placeholders."
        if rec.get("mc") in PLACEHOLDER_HEAVY:
            text += f" For {rec.get('mc')} this is weak evidence: the layer for it still fills many game members with empty placeholders, so a jar can link and do nothing."
        return text + " The game was not started: this only shows the jar translates, not that it works."
    if k == "gap_dep":
        absent = (rec.get("gapOrigin") or {}).get("absent")
        if absent and not rec.get("missingDependencies"):
            return f"{base}{GAP_TEXT[k]}: {', '.join(absent[:5])}."
        if rec.get("linksWithoutDependency"):
            ids = ", ".join(sorted({m.split(" requires ", 1)[-1].split(",", 1)[0].split(" (", 1)[0] for m in rec.get("missingDependencies", [])}))
            return f"{base}declares a mod that was not installed: {ids}. Everything else it uses links; the mod may still work without it."
        return f"{base}{'; '.join(rec.get('missingDependencies', [])[:3])}."
    if k == "gap_version":
        return f"{base}{rec.get('reason') or GAP_TEXT['gap_version']}."
    if rec.get("failed"):
        return f"{base}the layer could not translate the jar: {rec.get('reason', '')[:300]}."
    miss = ", ".join(rec.get("missing", [])[:5])
    more = f" (+{rec['unresolved'] - 5} more)" if rec.get("unresolved", 0) > 5 else ""
    reason = GAP_TEXT.get(k, "has missing pieces")
    origin = rec.get("gapOrigin") or {}
    if k == "gap_shim" and origin.get("defect") and not origin.get("shim"):
        reason = "names classes of its own that it does not ship, which is the mod's own defect"
    if rec.get("missing") and all("<final" in m for m in rec["missing"]):
        reason = "has a class the game refuses to load, because it changes something declared final"
    text = f"{base}{reason}: {miss}{more}."
    if rec.get("loadPath"):   # 1.20.1: unresolved references that run while the game loads (static initializers, constructors, registration, setup events)
        text += f" {rec['loadPath']} of them sit on the load path and stop the mod from loading: {', '.join(rec.get('loadPathSymbols', []))}."
    return text + unresolved_notes(rec)


def unresolved_notes(rec):
    """The notes on single unresolved references, for any rating: proven mod defects (tools/compat/mod-defects.tsv) and dead code."""
    text = ""
    for sym, proof in (rec.get("modDefects") or {}).items():
        text += f" Not a layer gap ({sym.rsplit('.', 1)[-1]}, the mod's own defect): {proof}."
    dead = rec.get("deadCode") or []
    if dead:
        text += (f" Dead code ({', '.join(x.rsplit('.', 1)[-1] for x in dead[:5])}{' ...' if len(dead) > 5 else ''}): held only by private methods that nothing"
                 " in the jar calls (no call, method handle, lambda or name in a string); the rating does not count on it.")
    return text


def merge(records, mc, date, layer):
    data = json.loads(DATA.read_text(encoding="utf-8"))
    listed = {}
    for e in data["mods"]:
        if e.get("mc", "1.7.10") == mc:
            listed.setdefault(norm(e["name"]), []).append(e)
    hidden = {norm(h) for h in data.get("hidden", [])} | {norm(h) for h in data.get("hidden_by_mc", {}).get(mc, [])}
    added = refreshed = skipped = 0
    rated, unrated = set(), set()
    for rec in records:
        if rec.get("mc") != mc or not (rec["result"] in ("links", "unresolved", "missing-dependency", "obsolete") or rec.get("engine")):
            continue
        native = bool(rec.get("nativeLibrary") or rec.get("bridge"))   # kept: the mod search answers "use the native 1.21.1 version" with it
        if left_out(rec) and not native:
            unrated |= {norm((m.get("name") or m["id"]).strip()) for m in rec.get("mods") or []}
            continue
        if rec["result"] == "obsolete" and not rec.get("engine") and not native:
            continue
        rated |= {norm((m.get("name") or m["id"]).strip()) for m in rec["mods"]}
        k = kind(rec)
        status = {"engine": "engine", "native": "native", "soft": "loads"}.get(k) or ("loads" if rec["result"] == "links" else "fails")
        for m in rec["mods"]:
            name = (m.get("name") or m["id"]).strip()
            key = norm(name)
            if key in hidden and k != "engine":   # engine mods are listed (status engine) even where the site hides other uninteresting mods
                continue
            existing = listed.get(key, [])
            if any(e.get("source") != "probe" for e in existing) and k != "engine":
                if rec.get("nativeUrl"):   # a better rating stays; the mod only gets the hint that a native version exists
                    existing[0]["nativeUrl"] = rec["nativeUrl"]
                skipped += 1   # a maintainer, client or corpus result is better than a link probe
                continue
            entry = {"name": name, "version": (m.get("version") or "").strip(), "mc": mc, "source": "probe", "date": date,
                     "status": status, "notes": note(rec, layer)}
            if m.get("source") == "coremod container":   # a coremod jar without @Mod: FML listed its plugin's mod container as the mod
                entry["notes"] = ((entry["notes"] or "") + " Listed by its coremod's mod container (no @Mod).").strip()
            if rec.get("nativeUrl"):   # a hint beside the rating: a native 1.21.1 build also exists
                entry["nativeUrl"] = rec["nativeUrl"]
            if k == "engine":   # wins over a probe/corpus result on the site, not over a rating that says it works when hosted (docs/assets/site.js)
                existing = [e for e in existing if e.get("source") == "probe"]
            if existing:
                existing[0].update(entry)
                refreshed += 1
            else:
                data["mods"].append(entry)
                listed[key] = [entry]
                added += 1
    gone = unrated - rated   # another jar of the same mod that is rated keeps it
    before = len(data["mods"])
    data["mods"] = [e for e in data["mods"] if not (e.get("source") == "probe" and e.get("mc", "1.7.10") == mc and norm(e["name"]) in gone)]
    removed = before - len(data["mods"])
    if added:
        data["mods"].sort(key=lambda e: e["name"].lower())
    return data, added, refreshed, skipped, removed


RANK = {"links": 0, "soft": 0, "stubs": 1, "gap_shim": 2, "gap_mod": 2, "gap_lib": 2, "gap_dep": 2, "gap_version": 2, "unresolved": 2}   # worse is higher; "obsolete" is not compared
MAX_CHANGES = 100


def environment(layer, jars):
    """What the result was produced with, so a change of status can be told apart from a change of tooling."""
    import hashlib
    env = {"layer": layer, "jars": jars}
    props = ROOT / "gradle.properties"
    if props.exists():
        for line in props.read_text(encoding="utf-8").splitlines():
            for key, name in (("neo_version=", "neoforge"), ("minecraft_version=", "minecraft")):
                if line.startswith(key):
                    env[name] = line[len(key):].strip()
    index = ROOT / "build" / "generated" / "shimIndex" / "legacyconnector" / "shim-index.txt"
    if index.exists():
        env["shim"] = hashlib.sha1(index.read_bytes()).hexdigest()[:12]   # changes whenever the hand-written shim does
    return env


def compare(previous, rows):
    """Per-mod status changes against the previous run of the same Minecraft version: {"regressed": [[name, from, to]], "fixed": [...]}.

    A mod can appear twice with different jar versions (a corpus plus Modrinth), so each name is compared by its BEST result in each run:
    only when the best one got worse (or better) does it count, which keeps a second, older jar from looking like a regression."""
    def best(entries):
        out = {}
        for name, k in entries:
            if k in RANK and (name.lower() not in out or RANK[k] < RANK[out[name.lower()][1]]):
                out[name.lower()] = (name, k)
        return out
    old = best((r[0], r[2]) for r in previous["mods"])
    new = best((r[0], r[2]) for r in rows)
    out = {"date": previous["date"], "version": previous.get("version", ""), "regressed": [], "fixed": []}
    for key, (name, k) in new.items():
        was = old.get(key)
        if was is None or was[1] == k:
            continue
        if RANK[k] > RANK[was[1]]:
            out["regressed"].append([name, was[1], k])
        else:
            out["fixed"].append([name, was[1], k])
    out["regressedCount"], out["fixedCount"] = len(out["regressed"]), len(out["fixed"])
    out["regressed"], out["fixed"] = out["regressed"][:MAX_CHANGES], out["fixed"][:MAX_CHANGES]
    return out


def resources(records, mc, date, layer):
    """The latest resource-check findings of one Minecraft version: per mod, the references that point at nothing (layer = the translation lost
    them, mod = the mod's own jar lacks them too), ready for docs/index.html's "Missing resources" tab. None when no record has a check."""
    best = {}
    for r in records:
        a = r.get("assets")
        if not a or r.get("mc") != mc or not r.get("mods") or not (a.get("layer") or a.get("mod")):
            continue
        m = r["mods"][0]
        name = (m.get("name") or m["id"]).strip()
        entry = {"name": name, "version": (m.get("version") or "").strip(), "layer": a.get("layer", 0), "mod": a.get("mod", 0),
                 "layerItems": a.get("layerItems", []), "modItems": a.get("modItems", [])}
        old = best.get(name.lower())
        if old is None or (entry["layer"], entry["mod"]) > (old["layer"], old["mod"]):   # the same mod from two jars: the worse one
            best[name.lower()] = entry
    checked = sum(1 for r in records if r.get("assets") and r.get("mc") == mc and r.get("mods"))
    if not checked:
        return None
    mods = sorted(best.values(), key=lambda e: (-e["layer"], -e["mod"], e["name"].lower()))
    return {"version": layer, "date": date, "checked": checked, "mods": mods}


def newest_builds(records, mc):
    """Keeps only the newest build of each mod of this Minecraft version (a corpus often holds two builds of one mod: the run list must show it once)."""
    def vkey(v):
        return [int(x) if x.isdigit() else 0 for x in re.split(r"[^0-9]+", str(v)) if x != ""]
    best = {}
    for r in records:
        if r.get("mc") != mc or not r.get("mods"):
            continue
        m = r["mods"][0]
        k = re.sub(r"[^a-z0-9]+", "", (m.get("name") or m["id"]).lower())
        if k not in best or vkey(m.get("version") or "") > vkey(best[k]["mods"][0].get("version") or ""):
            best[k] = r
    keep = {id(r) for r in best.values()}
    return [r for r in records if r.get("mc") != mc or not r.get("mods") or id(r) in keep]


def source_of(run):
    """The jar population of a run; runs without a source (the maintainer's local corpus) are their own source "local"."""
    return run.get("source") or "local"


def previous_runs(runs, mc, source):
    """Earlier runs with a per-mod list that are comparable with a new run: same Minecraft version AND same source, oldest first.
    Runs of other sources have other mod sets, so a "vs" against them (or --fail-on-regression) would be meaningless."""
    want = source_of({"source": source})
    out = [x for x in runs if x["mc"] == mc and x.get("mods") and source_of(x) == want]
    out.sort(key=lambda x: (x["date"], x["version"]))
    return out


def self_test():
    runs = [{"mc": "b1.7.3", "date": "2026-11-13", "version": "1", "source": "mcarchive", "mods": [["A", "1", "links", ""]]},
            {"mc": "b1.7.3", "date": "2026-11-14", "version": "1", "mods": [["A", "1", "links", ""]]},
            {"mc": "b1.7.3", "date": "2026-11-15", "version": "1", "source": "modrinth", "mods": [["B", "1", "links", ""]]},
            {"mc": "1.7.10", "date": "2026-11-16", "version": "1", "source": "modrinth", "mods": [["C", "1", "links", ""]]}]
    pick = lambda mc, src: [(x.get("source") or "local") for x in previous_runs(runs, mc, src)]
    assert pick("b1.7.3", "modrinth") == ["modrinth"]
    assert pick("b1.7.3", "") == ["local"] and pick("b1.7.3", "local") == ["local"]
    assert pick("b1.7.3", "mcarchive") == ["mcarchive"]
    assert pick("1.12.2", "modrinth") == []
    clash = {"mods": [{"id": "a"}], "result": "links", "sharedConflicts": [{"with": "b.jar", "count": 2, "members": ["lib.X.y()V"]}]}
    assert kind(clash) == "links" and "together with b.jar" in note(clash, "1")
    bridged = {"mods": [{"id": "jei"}], "result": "obsolete", "bridge": "jei"}
    assert kind(bridged) == "native" and "1.21.1 version of jei" in note(bridged, "1")
    cls = lambda pkg, n: frozenset(f"{pkg}/C{i}.class" for i in range(n))
    kept, older, passes = split_builds({"map-1.9.jar": cls("map", 20), "map-1.10.jar": cls("map", 22), "addon-2.0.jar": cls("addon", 30) | cls("map/api", 6),
                                "tiny-1.jar": cls("tiny", 3), "tiny-2.jar": cls("tiny", 3),
                                "big-3.0.jar": cls("big", 90) | {"modid:big"}, "big-1.0.jar": cls("big", 9) | cls("old", 40) | {"modid:big"}, "lib-9.jar": cls("map/api", 6),
                                **{f"{m}-1.jar": cls("shaded", 40) | cls(m, 7) for m in ("one", "two", "three")}})
    assert older == {"map-1.9.jar": "map-1.10.jar", "big-1.0.jar": "big-3.0.jar"} and kept == ["addon-2.0.jar", "big-3.0.jar", "lib-9.jar", "map-1.10.jar", "one-1.jar", "three-1.jar", "tiny-1.jar", "tiny-2.jar", "two-1.jar"]
    assert passes == []
    # a fork under the same mod id is another project: its newest build gets a pass without the original, older builds of either stay left out
    items = cls("items", 40) | {"modid:items"}
    kept, older, passes = split_builds({"items_1.12.2-4.16.jar": items | {"modname:justitems"}, "items_1.12.2-4.15.jar": items | {"modname:justitems"},
                                        "HadItems_1.12.2-4.29.jar": items | {"modname:haditems"}, "HadItems_1.12.2-4.28.jar": items | {"modname:haditems"},
                                        "tools-7.0.jar": cls("tools", 30) | {"modid:tools"}, "newtools-8.0.jar": cls("tools", 30) | {"modid:tools"},
                                        "user-1.jar": cls("user", 9)}, "1.12.2")
    assert kept == ["HadItems_1.12.2-4.29.jar", "newtools-8.0.jar", "user-1.jar"]
    assert passes == [(["items_1.12.2-4.16.jar", "tools-7.0.jar", "user-1.jar"], ["items_1.12.2-4.16.jar", "tools-7.0.jar"])]
    assert set(older) == {"items_1.12.2-4.16.jar", "items_1.12.2-4.15.jar", "HadItems_1.12.2-4.28.jar", "tools-7.0.jar"}
    assert build_key("map-forge-1.12.2-26.6.0.jar", "1.12.2") == [26, 6, 0] > build_key("Map_21.8.0_Forge_1.12.jar", "1.12.2") == [21, 8, 0]
    assert compare(runs[0], [["A", "1", "stubs", ""]])["regressedCount"] == 1
    recs = [{"mc": "1.6.4", "mods": [{}], "stubbed": ["x.b", "x.a", "x.a"]}, {"mc": "1.6.4", "mods": [{}], "stubbed": ["x.b"]},
            {"mc": "1.5.2", "mods": [{}], "stubbed": ["x.a"]}, {"mc": "1.6.4", "mods": [], "stubbed": ["x.a"]}]
    assert stub_ranking(recs, "1.6.4") == [["x.b", 2], ["x.a", 1]]
    print("self-test ok")


STUB_TOP = 60   # names of empty placeholder members published per run: what to write next, ranked


def stub_ranking(records, mc):
    """[[member, number of mods that use it]] of the synthesized (empty) members of one version, most used first."""
    n = {}
    for r in records:
        if r.get("mc") == mc and r.get("mods"):
            for m in set(r.get("stubbed") or []):
                n[m] = n.get(m, 0) + 1
    return [[m, c] for m, c in sorted(n.items(), key=lambda kv: (-kv[1], kv[0]))[:STUB_TOP]]


def history(records, mc, date, layer, source=""):
    """Appends this run to docs/data/probe.json: counts per result and the per-jar list (mod, result, first unresolved reference)."""
    records = newest_builds(records, mc)
    rows, counts, seen = [], {"links": 0, "soft": 0, "stubs": 0, "gap_shim": 0, "gap_mod": 0, "gap_lib": 0, "gap_version": 0, "engine": 0}, set()
    assets = {"checked": 0, "modsWithLayerProblems": 0, "layerRefs": 0, "modsWithOwnProblems": 0, "ownRefs": 0}
    for r in records:
        k = kind(r) if r.get("result") else ""
        if r.get("mc") != mc or k not in counts or not r.get("mods"):   # what left_out() names has no count and no row
            continue   # other versions, non-mod jars and libraries without a mod are not part of the statistics
        m = r["mods"][0]
        key = ((m.get("name") or m["id"]).strip().lower(), (m.get("version") or "").strip())
        if key in seen:
            continue   # the same mod from two sources (a corpus and Modrinth) counts once
        seen.add(key)
        counts[k] += 1
        stubs = r.get("synthesizedMembers", 0)
        detail = r.get("reason") or (r.get("missing") or [""])[0] if r["result"] != "links" else (f"{stubs} synthesized stub(s)" if stubs else "")
        if k == "engine":
            detail = r.get("engineReplacement") or r.get("engineReason", "")
        elif k == "soft":
            detail = "soft: only optional integrations off" + ((" (" + ", ".join(r.get("softOff") or []) + ")") if r.get("softOff") else "")
        row = [(m.get("name") or m["id"]).strip(), (m.get("version") or "").strip(), k, detail]
        a = r.get("assets")
        if a:
            assets["checked"] += 1
            if a.get("layer"):
                assets["modsWithLayerProblems"] += 1
                assets["layerRefs"] += a["layer"]
            if a.get("mod"):
                assets["modsWithOwnProblems"] += 1
                assets["ownRefs"] += a["mod"]
            if a.get("layer") or a.get("mod"):
                row += [a.get("layer", 0), a.get("mod", 0), [e for e in a.get("examples", []) if e.startswith("[layer]")][:2]]
        rows.append(row)
    rows.sort(key=lambda x: x[0].lower())
    stub_counts = {}
    if mc in PLACEHOLDER_HEAVY:   # per-mod count of synthesized (empty) members: the site shows it next to the result so "links" is not read as "works"
        for r in records:
            n = r.get("synthesizedMembers", 0)
            if r.get("mc") == mc and r.get("mods") and n:
                stub_counts[(r["mods"][0].get("name") or r["mods"][0]["id"]).strip()] = n
    h = json.loads(HISTORY.read_text(encoding="utf-8")) if HISTORY.exists() else {"runs": []}
    # a run is identified by version, date and source: results of different populations (the local corpus plus Modrinth, or Modrinth only in CI)
    # never replace or get compared with each other
    h["runs"] = [x for x in h["runs"] if not (x["mc"] == mc and x["date"] == date and x["version"] == layer and source_of(x) == source_of({"source": source}))]
    prior = previous_runs(h["runs"], mc, source)
    vs = compare(prior[-1], rows) if prior else None
    run = {"mc": mc, "date": date, "version": layer, "counts": counts, "env": environment(layer, len(records)), "mods": rows}
    if stub_counts:
        run["stubCounts"] = stub_counts
        run["stubMembers"] = sum(stub_counts.values())
        run["stubDistinct"] = len({m for r in records if r.get("mc") == mc and r.get("mods") for m in r.get("stubbed", [])})
    stubbed = stub_ranking(records, mc)
    if stubbed:
        run["stubTop"] = stubbed
    if assets["checked"]:
        run["assets"] = assets
    if source:
        run["source"] = source
    if vs:
        run["vs"] = vs
    for x in h["runs"]:
        if x["mc"] == mc:
            x.pop("stubTop", None)   # the list of names is kept for the newest run of a version only (size)
    h["runs"].append(run)
    h["runs"].sort(key=lambda x: (x["mc"], x["date"], x["version"], x.get("source", "")))
    seen = {}
    for x in reversed(h["runs"]):
        seen[x["mc"]] = seen.get(x["mc"], 0) + 1
        if seen[x["mc"]] > KEEP_MODS:
            x["mods"] = []
    return leave_out.clean(h), counts, vs


def probe_other_builds(records, mc, jar_files, index, detail=None):
    """The second pass of other_builds.py: small groups, through the same check as the whole set."""
    fabric = fabric_probe.is_fabric(mc)

    def run_group(paths, rated):
        tmp = scratch_dir("probe-other-")
        out = tmp / "records.json"
        try:
            if fabric or mc in FORWARD_GAP_TASKS:
                folder = tmp / "jars"
                folder.mkdir()
                (run_gap_fabric if fabric else run_gap1201)(other_builds.group_dir(paths, folder), out, mc=mc)
            else:
                link_check(paths, out, mc, [p for p in paths if p.name in rated])
        except SystemExit as e:
            print(f"other builds: the group did not probe: {str(e)[-500:]}", flush=True)
            return []
        found = [r for r in json.loads(out.read_text(encoding="utf-8")) if r.get("jar") in rated]
        relabel(found, mc)
        annotate_engine(found)
        gap_origin.annotate(found, gap_origin.Index(paths), mod_defects())
        return found

    until = os.environ.get("PROBE_OTHER_BUILDS_UNTIL")   # CI: no new group after this time (epoch seconds), so the job keeps its time limit
    other_builds.probe_again(records, mc, jar_files, index, kind, run_group, scratch_dir("probe-builds-"),
                             ["fabric", "quilt"] if fabric else ["forge"], deadline=float(until) if until else None)


def relabel(records, mc):
    """Labels the records with the probed version where checkLegacyMod says which version hosts the jar."""
    if mc in PLACEHOLDER_HEAVY:   # 1.2.5, 1.3.2, 1.1 and 1.0 jars are hosted through the 1.4.7 chain, so checkLegacyMod labels them 1.4.7: they are results of the probed version
        for r in records:
            if r.get("mc") == "1.4.7":
                r["mc"] = mc
    line = {"1.4": "1.4.7", "1.5": "1.5.2", "1.6": "1.6.4"}.get((mc or "")[:3])
    if line and mc != line:   # a jar of 1.6.2 is read as 1.6.4 after a name rewrite: it is a result of the probed release
        for r in records:
            if r.get("mc") == line:
                r["mc"] = mc
    if mc in ("1.11.2", "1.10.2", "1.9.4"):   # 1.9.4, 1.10.2 and 1.11.2 jars are hosted as 1.12.2 (docs/wiki/Legacy-1.11.2.md): the link check labels them 1.12.2, they are 1.11.2 results
        for r in records:
            if r.get("mc") == "1.12.2":
                r["mc"] = mc
    if mc == "1.8.9":   # 1.8.9 jars are hosted as 1.12.2 through the forward chain (docs/wiki/Legacy-1.8.9.md): the link check labels them 1.12.2, they are 1.8.9 results
        for r in records:
            if r.get("mc") == "1.12.2":
                r["mc"] = "1.8.9"
    if mc == "1.7.2":   # 1.7.2 jars are hosted on the 1.7.10 shim, so checkLegacyMod labels them 1.7.10: they are 1.7.2 results (docs/wiki/Legacy-1.7.2.md)
        for r in records:
            if r.get("mc") == "1.7.10":
                r["mc"] = "1.7.2"


def main():
    if "--self-test" in sys.argv:
        self_test()
        return
    ap = argparse.ArgumentParser()
    ap.add_argument("jar_dir", nargs="?")
    ap.add_argument("--mc", default="1.7.10", help='Minecraft version; "1.20.1 Fabric", with the space, for Fabric mods')
    ap.add_argument("--date", default=datetime.date.today().isoformat())
    ap.add_argument("--version", default="", help="layer version shown in the notes")
    ap.add_argument("--json", help="keep the raw probe records here")
    ap.add_argument("--from-json", help="skip translation, convert this probe file")
    ap.add_argument("--source", default="", help="label of the jar population (e.g. modrinth for CI); runs of different sources are kept and compared separately")
    ap.add_argument("--detail", help="1.20.1: keep the full <jar, kind, symbol> report (gap1201 detail.tsv) here")
    ap.add_argument("--no-history", action="store_true", help="do not add the run to docs/data/probe.json")
    ap.add_argument("--fail-on-regression", action="store_true", help="exit 2 when a mod got worse than in the previous run (after writing the results)")
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--detail-in", help="1.20.1: build the records from an existing gap report (detail.tsv) and the jars in <jar-dir> instead of running gap1201 (soft/native annotation of an earlier run)")
    ap.add_argument("--translated-dir", help="with --detail-in: the directory of translated jars the report was made from (gap1201 -Pgap.translated.dir); the soft/hard scan reads them")
    ap.add_argument("--no-native", action="store_true", help="native 1.21.1 versions: use only the cached answers of tools/compat/native-modrinth.tsv, no Modrinth request")
    ap.add_argument("--refresh-native", action="store_true", help="ask Modrinth again for every jar and rewrite tools/compat/native-modrinth.tsv")
    ap.add_argument("--only", default="", help="regex on the archive file name: probe only those (a mod family alone, e.g. --only buildcraft)")
    ap.add_argument("--all-builds", action="store_true", help="probe every archive, also several builds of one mod (their classes then answer for each other)")
    ap.add_argument("--resolve-deps", type=int, default=0, metavar="ROUNDS", help="after the probe, download the mods it found missing (declared mod ids, other mods' API packages; "
                    "tools/compat/resolve_probe_deps.py, Modrinth) and probe again, up to ROUNDS times, so no mod is rated by another mod's absence")
    ap.add_argument("--audit-worklist", action="store_true", help="write docs/data/audit-worklist-<mc>.tsv also for a run with --source (CI)")
    a = ap.parse_args()
    NATIVE["lookup"] = native_lookup.Lookup(online=not a.no_native, refresh=a.refresh_native) if a.mc in native_lookup.NATIVE_MC else None
    if a.from_json:
        path = a.from_json
    elif a.jar_dir:
        path = a.json or tempfile.mktemp(suffix=".json")
        if (a.mc in FORWARD_GAP_TASKS or fabric_probe.is_fabric(a.mc)) and a.detail_in:
            records_1201(sorted(pathlib.Path(a.jar_dir).glob("*.jar")), a.detail_in, path, a.detail, a.translated_dir, mc=a.mc)
        else:
            def probe_once():
                if fabric_probe.is_fabric(a.mc):
                    run_gap_fabric(a.jar_dir, path, a.detail, mc=a.mc)
                elif a.mc in FORWARD_GAP_TASKS:
                    run_gap1201(a.jar_dir, path, a.detail, mc=a.mc)
                else:
                    run_probe(a.jar_dir, path, zips=old_zip_era(a.mc), mc=a.mc, only=a.only, all_builds=a.all_builds)
            if a.resolve_deps and WANTED.exists() and a.mc in gap_origin.load_wanted(WANTED):   # what an earlier run noted as missing comes first
                r = subprocess.run([sys.executable, str(pathlib.Path(__file__).with_name("resolve_probe_deps.py")), a.mc, str(a.jar_dir), "--wanted", str(WANTED)],
                                   stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")
                print(r.stdout.rstrip(), flush=True)
            probe_once()
            for round_no in range(a.resolve_deps):   # missing mods: fetch them and probe again; stops as soon as a round finds nothing new
                r = subprocess.run([sys.executable, str(pathlib.Path(__file__).with_name("resolve_probe_deps.py")), a.mc, str(a.jar_dir), path],
                                   stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")
                print(r.stdout.rstrip(), flush=True)
                last = (r.stdout.strip().splitlines() or [""])[-1]
                added = int(last.split()[1]) if r.returncode == 0 and last.startswith("resolved ") else 0
                if not added:
                    break
                print(f"dependency round {round_no + 1}: {added} jar(s) added, probing again", flush=True)
                probe_once()
    else:
        ap.error("jar directory or --from-json required")
    records = json.loads(pathlib.Path(path).read_text(encoding="utf-8"))
    relabel(records, a.mc)
    annotate_engine(records)
    index = None
    if a.jar_dir:   # where each unresolved reference comes from, judged with the jars at hand and kept in the records
        jar_files = [j for pattern in ("*.jar", "*.zip") for j in pathlib.Path(a.jar_dir).rglob(pattern)]
        index = gap_origin.Index(jar_files) if jar_files else None
        if index:
            gap_origin.annotate(records, index, mod_defects())
            index.ids |= {m["id"].lower() for r in records for m in r.get("mods") or []}
            if a.resolve_deps and not a.from_json:   # mods that need another version of another mod: probed again beside that version
                probe_other_builds(records, a.mc, jar_files, index, a.detail)
    # the translation-time audit's ranked worklist (docs/wiki/Diagnostics.md): from the maintainer's corpus, or a labelled run that asks for it
    if not a.dry_run and (not a.source or a.audit_worklist):
        import audit_report
        written = audit_report.write_worklist(records, a.mc, ROOT / "docs" / "data")   # the records as relabelled above, not the file
        if written:
            print(f"audit worklist: {written[1]} mods -> docs/data/{written[0].name}")
    if NATIVE["lookup"]:
        NATIVE["lookup"].save()
    counts = result_counts(records)
    print("jars:", ", ".join(f"{v} {k}" for k, v in sorted(counts.items())))
    if a.json and a.jar_dir and not a.from_json:   # the --json file is read again (--from-json, reports): it holds the engine verdict the site uses
        pathlib.Path(path).write_text(json.dumps(records, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
    clashing = [r for r in records if r.get("sharedConflicts")]
    if clashing:
        print(f"shared library conflicts (rating unchanged, both mods installed only): {len(clashing)} jar(s)")
        for r in clashing:
            for c in r["sharedConflicts"]:
                print(f"  {r['jar']} with {c['with']}: {c['count']} member(s), e.g. {c['members'][0]}")
    why = {}
    for r in records:
        if r.get("mc") == a.mc and r.get("mods") and left_out(r):
            why.setdefault(left_out(r), []).append(gap_origin.mod_name(r))
    print(f"left out of the results: {sum(map(len, why.values()))}")
    for reason, names in sorted(why.items()):
        print(f"  {len(names)}: {reason}: {', '.join(sorted(names)[:15])}{' ...' if len(names) > 15 else ''}")
    data, added, refreshed, skipped, removed = merge(records, a.mc, a.date, a.version)
    print(f"{added} added, {refreshed} refreshed, {skipped} kept (better source), {removed} removed (left out), {len(data['mods'])} total")
    if not a.dry_run and not a.no_history:
        missing_deps = gap_origin.update_wanted(WANTED, a.mc, records, a.date, index, tried=a.resolve_deps > 0)
        print(f"wanted next time for {a.mc}: {len(missing_deps)} (docs/data/{WANTED.name})")
    if not a.dry_run and (added or refreshed or removed):
        compact_mods.compact(data)  # one entry per (mod, version, source, mod version): the newest
        DATA.write_text(json.dumps(data, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
    if not a.no_history:
        h, c, vs = history(records, a.mc, a.date, a.version, a.source)
        print(f"run {a.mc} {a.version or '-'} {a.date}: " + ", ".join(f"{v} {k}" for k, v in c.items()))
        if not a.dry_run:
            HISTORY.write_text(json.dumps(h, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
        res = resources(records, a.mc, a.date, a.version)
        if res and not a.dry_run and not a.source:   # the site's Missing resources tab shows the main corpus; labelled sources (CI) keep to the history
            data = json.loads(RESOURCES.read_text(encoding="utf-8")) if RESOURCES.exists() else {"runs": {}}
            data["runs"][a.mc] = res
            data = leave_out.clean(data)
            RESOURCES.write_text(json.dumps(data, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
            print(f"missing resources: {len(res['mods'])} mods, {sum(m['layer'] for m in res['mods'])} lost in translation, {sum(m['mod'] for m in res['mods'])} the mods' own")
        if vs:
            print(f"since {vs['date']} {vs['version'] or ''}: {vs['fixedCount']} fixed, {vs['regressedCount']} regressed")
            for name, was, now in vs["regressed"]:
                print(f"  REGRESSED {name}: {was} -> {now}")
            if a.fail_on_regression and vs["regressedCount"]:
                sys.exit(2)


if __name__ == "__main__":
    main()
