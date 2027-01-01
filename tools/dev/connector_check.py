#!/usr/bin/env python3
"""Runs Sinytra Connector's own transformer, its adapter with it, over translated Fabric jars without the game and without Gradle, then lets the JVM's
verifier read every class that came out (tools/dev/connector-check/). What Connector would fail on at a player's start shows here.

  python3 tools/dev/connector_check.py <translated jar or folder>... [--side CLIENT|SERVER] [--out findings.tsv] [--build DIR] [--heap 2g]
          [--connector JAR] [--mods "a.jar;b.jar"] [--clean JAR] [--game JAR] [--libs FILE]

The jars are the translator's output (checkLegacyMod -Dlegacyconnector.check.keep, gapFabric -Pgap.translated.dir, TranslateFabric). Defaults: the native mods
of fabric_probe.installed_mods() (Connector, Forgified Fabric API...), NeoForge's merged jar and Minecraft without patches from build/moddev/artifacts, the
libraries from build/gapFabric-runtime-classpath.txt and Gradle's cache. JAVA_HOME (21) is used. Exit 1: a finding. Findings: jar, stage (transform, read,
verify, verify-mixin (not counted), apply: a mixin of a config that must apply did not; apply-optional; apply-verify: a game class with the mixins applied is refused;
-input: the translation's own output already had it), class, what.
"""
import argparse, io, os, pathlib, re, shutil, subprocess, sys, zipfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
SOURCE = ROOT / "tools/dev/connector-check"
sys.path.insert(0, str(ROOT / "tools/compat"))

# what Connector's transformer itself runs on; the newest version Gradle's cache holds is taken
LIBRARIES = [("org.ow2.asm", "asm"), ("org.ow2.asm", "asm-tree"), ("org.ow2.asm", "asm-analysis"), ("org.ow2.asm", "asm-commons"), ("org.ow2.asm", "asm-util"),
             ("org.slf4j", "slf4j-api"), ("org.slf4j", "slf4j-simple"), ("com.google.code.gson", "gson"), ("com.google.guava", "guava"),
             ("com.google.guava", "failureaccess"), ("net.fabricmc", "sponge-mixin"), ("io.github.llamalad7", "mixinextras-neoforge"),
             ("cpw.mods", "modlauncher"), ("cpw.mods", "securejarhandler")]


# what mixins of a client's classes name; left out where Gradle's cache does not have it (a server's build)
CLIENT_LIBRARIES = [("org.lwjgl", n) for n in ("lwjgl", "lwjgl-glfw", "lwjgl-opengl", "lwjgl-openal", "lwjgl-stb")]


# findings that end a start or crash in play, and hooks that do not apply; the rest are mixin classes looked at by themselves
FATAL = ("transform", "read", "verify", "verify-input", "apply-verify")


def table(findings, shown=20):
    """The findings as a short text: jars per stage, then the jars with a fatal finding."""
    stages = {}
    for jar, stage, cls, what in findings:
        if not stage.startswith(("verify-mixin", "read-input")):
            stages.setdefault(stage, set()).add(jar)
    lines = ["stage\tjars"] + [f"{stage}\t{len(jars)}" for stage, jars in sorted(stages.items(), key=lambda s: (s[0] not in FATAL, -len(s[1]), s[0]))]
    fatal = [f for f in findings if f[1] in FATAL]
    firsts = {}
    for jar, stage, cls, what in fatal:
        firsts.setdefault(jar, (stage, cls, what))
    for jar, (stage, cls, what) in sorted(firsts.items())[:shown]:
        lines.append(f"  {jar}: {stage} {cls} {what[:200]}")
    if len(firsts) > shown:
        lines.append(f"  ... and {len(firsts) - shown} more jar(s)")
    return "\n".join(lines)


def version_key(text):
    return [(0, int(p)) if p.isdigit() else (1, p) for p in re.split(r"[.+-]", text)]


def library(group, name, needed=True):
    home = pathlib.Path(os.environ.get("GRADLE_USER_HOME") or pathlib.Path.home() / ".gradle")
    found = [p for p in (home / "caches/modules-2/files-2.1" / group / name).glob("*/*/*.jar")
             if not p.stem.endswith(("sources", "javadoc")) and "-natives-" not in p.stem]
    if not found and not needed:
        return None
    if not found:
        raise SystemExit(f"{group}:{name} is not in Gradle's cache (build the project once)")
    return max(found, key=lambda p: version_key(p.parent.parent.name))


def java(tool):
    home = os.environ.get("JAVA_HOME")
    if home:
        return str(pathlib.Path(home) / "bin" / tool)
    found = shutil.which(tool)
    if not found:
        raise SystemExit("set JAVA_HOME to a JDK 21")
    return found


def artifact(pattern, given):
    if given:
        return pathlib.Path(given)
    found = sorted((ROOT / "build/moddev/artifacts").glob(pattern))
    return found[-1] if found else None


def nested_jars(jar, into):
    """The jars inside a native mod (Forgified Fabric API carries its modules that way), at any depth."""
    out = []
    with zipfile.ZipFile(jar) as z:
        for name in z.namelist():
            if name.startswith("META-INF/jar") and name.endswith(".jar"):
                target = into / pathlib.PurePosixPath(name).name
                target.write_bytes(z.read(name))
                out += [target, *nested_jars(target, into)]
    return out


def compiled(build, classpath):
    classes = build / "classes"
    sources = sorted(SOURCE.glob("*.java"))
    stamp = classes / ".stamp"
    if not stamp.exists() or stamp.stat().st_mtime < max(p.stat().st_mtime for p in [*sources, pathlib.Path(__file__)]):
        shutil.rmtree(classes, ignore_errors=True)
        (classes / "META-INF/services").mkdir(parents=True)
        for f in (SOURCE / "services").iterdir():
            shutil.copyfile(f, classes / "META-INF/services" / f.name)
        r = subprocess.run([java("javac"), "-J-Xmx600m", "-proc:none", "-d", str(classes), "-cp", classpath, *map(str, sources)])
        if r.returncode:
            raise SystemExit("the check does not compile against this Connector")
        stamp.touch()
    return classes


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("jars", nargs="+")
    ap.add_argument("--side", choices=["CLIENT", "SERVER"], default="CLIENT")
    ap.add_argument("--out")
    ap.add_argument("--build", default=str(ROOT / "build/connector-check"))
    ap.add_argument("--heap", default="2g")
    ap.add_argument("--connector")
    ap.add_argument("--mods")
    ap.add_argument("--clean")
    ap.add_argument("--game")
    ap.add_argument("--libs")
    ap.add_argument("--layer", help="the layer's runtime classes (folders or jars, separated by ;), default: build/classes and build/resources")
    a = ap.parse_args()
    findings, summary, code = check(a.jars, side=a.side, build=a.build, heap=a.heap, connector=a.connector,
                                    mods=a.mods.split(";") if a.mods else None, clean=a.clean, game=a.game, libs=a.libs,
                                    layer=a.layer.split(";") if a.layer else None)
    if a.out:
        pathlib.Path(a.out).write_text("".join("\t".join(f) + "\n" for f in findings), encoding="utf-8")
    for f in findings:
        print("\t".join(f))
    print(summary)
    sys.exit(code)


def check(jars, side="CLIENT", build=None, heap="2g", connector=None, mods=None, clean=None, game=None, libs=None, layer=None, timeout=None):
    """([(jar, stage, class, what)], the summary line, exit code) for translated jars or folders of them."""
    build = pathlib.Path(build or ROOT / "build/connector-check").resolve()
    build.mkdir(parents=True, exist_ok=True)
    targets = []
    for given in map(pathlib.Path, jars):
        targets += sorted(given.glob("*.jar")) if given.is_dir() else [given]
    if not targets:
        raise SystemExit("no jars to check")
    if mods is None:
        import fabric_probe
        mods = fabric_probe.installed_mods()
    mods = [pathlib.Path(m).resolve() for m in mods]
    connector = pathlib.Path(connector).resolve() if connector else next((m for m in mods if m.name.startswith("connector-")), None)
    if connector is None:
        raise SystemExit("no connector-*.jar (--connector)")
    patched = artifact("neoforge-*-merged.jar", game)
    if patched is None:
        raise SystemExit("no NeoForge jar in build/moddev/artifacts (./gradlew createMinecraftArtifacts, or --game)")
    unpatched = artifact("minecraft-*-clean.jar", clean)
    if unpatched is None:
        print("no Minecraft jar without patches: the adapter compares NeoForge's with itself (./gradlew -PvanillaClean createMinecraftArtifacts, or --clean)",
              file=sys.stderr)
        unpatched = patched
    inner = build / "installed"
    shutil.rmtree(inner, ignore_errors=True)
    inner.mkdir(parents=True)
    runtime = [patched.resolve()]
    for m in mods:
        runtime += [m, *nested_jars(m, inner)] if m != connector else []
    listed = pathlib.Path(libs) if libs else ROOT / "build/gapFabric-runtime-classpath.txt"
    if listed.exists():
        runtime += [p for p in (pathlib.Path(l.strip()) for l in listed.read_text(encoding="utf-8").splitlines() if l.strip())
                    if p.exists() and p.resolve() != connector and not p.name.startswith("neoforge-21.1")]
    if layer is None:
        layer = [p for p in (ROOT / "build/classes/java/widened", ROOT / "build/resources/main") if p.exists()]
    runtime += [pathlib.Path(p).resolve() for p in layer]
    runtime += [p for p in (library(*row, needed=False) for row in CLIENT_LIBRARIES) if p]
    tool_libs = [str(p) for p in (library(*row, needed=row[1] != "slf4j-simple") for row in LIBRARIES) if p]
    classpath = os.pathsep.join([str(connector), *tool_libs])
    classes = compiled(build, classpath)
    for name, rows in (("runtime.txt", runtime), ("jars.txt", [t.resolve() for t in targets])):
        (build / name).write_text("\n".join(map(str, rows)) + "\n", encoding="utf-8")
    # the game's libraries too: Connector logs and reads through them (the tool's own come first)
    run_path = os.pathsep.join([str(classes), classpath, *map(str, runtime)])
    # an argument file: the Windows command line is limited
    (build / "java.args").write_text('-cp\n"' + run_path.replace("\\", "/") + '"\n', encoding="utf-8")
    work = build / "work"
    shutil.rmtree(work, ignore_errors=True)
    work.mkdir()
    cmd = [java("java"), f"-Xmx{heap}", "-Dorg.slf4j.simpleLogger.defaultLogLevel=error", "@" + str(build / "java.args"), "lccheck.ConnectorCheck",
           str(unpatched.resolve()), str(build / "runtime.txt"), side, str(work), str(build / "jars.txt")]
    with open(build / "connector-check.log", "wb") as log:
        r = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=log, cwd=work, timeout=timeout)
    out = r.stdout.decode("utf-8", "replace").splitlines()
    for line in out:
        if line.startswith("mixins applied:"):
            print(line)
    findings = [tuple(l.split("\t", 4)[1:]) for l in out if l.startswith("FAIL\t")]
    summary = next((l for l in reversed(out) if l.startswith("connector check:")), None)
    if summary is None:
        raise SystemExit(f"the check did not finish (exit {r.returncode}), see {build / 'connector-check.log'}")
    return findings, summary, r.returncode


if __name__ == "__main__":
    main()
