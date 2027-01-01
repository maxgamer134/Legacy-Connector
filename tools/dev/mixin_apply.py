#!/usr/bin/env python3
"""Applies the mixins of a mod set to the classes they target, without the game, and lists what goes wrong only together.

  python tools/dev/mixin_apply.py --native <jar|folder|@list> ... [--translated <jar|folder|@list> ...] [--out <folder>] [--heap 3g]

  --native      native 1.21.1 mods; run alone, without the layer
  --translated  mods the layer has translated (the folder of -Pgap.translated.dir, or a game's .legacyconnector/cache); run alone with the layer
  --layer       only the layer's own mixins, no mods (report <out>/layer.txt); tools/dev/check_older_host.py uses it
  Then all of them with the layer (with --native alone: the native mods with the layer). Reported is
    FAIL  a class whose mixins fail in the last run and in none before, or in any run over a mixin of the layer (the game would stop there)
    LOST  a mixin handler that is called in a run before and no longer in the last one (an injection that quietly found nothing)
  Mods that fail alone too are only counted: mostly the tool's own limit, since config plugins do not run (a mixin meant for a pack without some mod is
  applied as well). Exit code 1 when something is reported.

Needs `./gradlew linkAuditPlatform` once (the class path and the layer's classes). Details: docs/wiki/Development.md, "Applying mixins without the game".
"""
import argparse, collections, os, re, shutil, subprocess, sys, tempfile, zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
LAYER_MIXIN = re.compile(r"\blegacyconnector[\w.]*\.mixins\.json:")  # as Mixin names a mixin: <config>:<class>
SOURCE = os.path.join(ROOT, "tools", "dev", "mixin-apply")


def jars(args):
    out = []
    for a in args:
        if a.startswith("@"):
            with open(a[1:], encoding="utf-8") as f: out += jars([line.strip() for line in f if line.strip()])
        elif os.path.isdir(a): out += [os.path.join(a, n) for n in sorted(os.listdir(a)) if n.endswith(".jar")]
        else: out.append(a)
    return [os.path.abspath(j) for j in out]


def parse(path):
    """({class: {handler: calls}}, {class: [causes]}) of a report of MixinApply."""
    applied, failed, current = {}, {}, None
    with open(path, encoding="utf-8") as f:
        for line in f.read().split("\n"):
            if line.startswith("APPLIED "): current = applied.setdefault(line[8:], {})
            elif line.startswith("FAIL "): current = failed.setdefault(line[5:], [])
            elif line.startswith("  ") and isinstance(current, dict): name, calls = line[2:].rsplit(" ", 1); current[name] = int(calls)
            elif line.startswith("  "): current.append(line[2:])
    return applied, failed


def originals(paths):
    """The jars that are mods of an older game (Forge's mods.toml or mcmod.info, no neoforge.mods.toml): --native would apply them untranslated."""
    out = []
    for path in paths:
        with zipfile.ZipFile(path) as z: names = set(z.namelist())
        if "META-INF/neoforge.mods.toml" not in names and names & {"META-INF/mods.toml", "mcmod.info"}: out.append(path)
    return out


def unprepared(result):
    """The cause when a required config failed in Mixin's prepare step (Mixin then applies none of the configs to any class), or None."""
    return next((cause for causes in result[1].values() for cause in causes if "FAILED during PREPARE" in cause), None)


def with_extras(platform, game, out):
    """The class path with MixinExtras: NeoForge carries it inside its own jar, where Java does not look."""
    for path in platform:
        if path.endswith(".jar") and os.path.isfile(path):
            with zipfile.ZipFile(path) as z:
                if "com/llamalad7/mixinextras/MixinExtrasBootstrap.class" in z.namelist(): return platform
    with zipfile.ZipFile(game) as z:
        name = next((n for n in z.namelist() if re.fullmatch(r"META-INF/jarjar/mixinextras-neoforge-[^/]*\.jar", n)), None)
        if not name: return platform
        path = os.path.join(out, name.rsplit("/", 1)[1])
        with open(path, "wb") as f: f.write(z.read(name))
    return platform + [path]


def compare(before, last):
    """(failures, lost handlers) of the last run that no run before has: [(class, causes)], [(class, handler, calls before, calls now)]."""
    applied, failed = last
    fails, known = {}, set()
    for b in before:
        known |= set(b[1])
        fails.update((c, causes) for c, causes in b[1].items() if any(LAYER_MIXIN.search(cause) for cause in causes))
    fails.update((c, causes) for c, causes in failed.items() if c not in known)
    lost = []
    for c, handlers in sorted(applied.items()):
        most = collections.Counter()
        for b in before:
            for h, n in b[0].get(c, {}).items(): most[h] = max(most[h], n)
        lost += [(c, h, n, handlers.get(h, 0)) for h, n in sorted(most.items()) if handlers.get(h, 0) < n]
    return sorted(fails.items()), lost


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--native", nargs="+", default=[]); p.add_argument("--translated", nargs="+", default=[])
    p.add_argument("--layer", action="store_true")
    p.add_argument("--platform", default=os.path.join(ROOT, "build", "link-audit-platform.txt"))
    p.add_argument("--out", default=os.path.join(ROOT, "build", "mixin-apply")); p.add_argument("--heap", default="3g")
    a = p.parse_args()
    native, translated = jars(a.native), jars(a.translated)
    if a.layer and (native or translated): p.error("--layer runs without mods")
    if not native and not a.layer: p.error("--native needs at least one jar")
    old = originals(native)
    if old: p.error("--native got %d mod(s) of an older game, which only run translated (--translated): %s" % (len(old), ", ".join(os.path.basename(j) for j in old)))
    if not os.path.isfile(a.platform): p.error("no %s: run ./gradlew linkAuditPlatform first, or pass --platform" % a.platform)
    with open(a.platform, encoding="utf-8") as f: platform = [line.strip() for line in f if line.strip()]
    game = next(e for e in platform if re.search(r"neoforge-[^/\\]*-merged\.jar$", e))
    layer = os.pathsep.join([e for e in platform if os.path.isdir(e)] + [os.path.join(ROOT, "build", "resources", "main")])
    java = os.path.join(os.environ["JAVA_HOME"], "bin", "") if os.environ.get("JAVA_HOME") else ""
    os.makedirs(a.out, exist_ok=True)
    platform = with_extras(platform, game, a.out)
    classes = os.path.join(a.out, "classes"); shutil.rmtree(classes, ignore_errors=True)
    path = os.pathsep.join([classes, os.path.join(SOURCE, "services")] + platform)

    def args_file(name, *lines):
        file = os.path.join(a.out, name)
        with open(file, "w", encoding="utf-8") as f: f.write("\n".join('"%s"' % l.replace("\\", "/") for l in lines) + "\n")
        return "@" + file
    subprocess.run([java + "javac", args_file("javac.args", "-proc:none", "-processorpath", SOURCE, "-nowarn", "-XDsuppressNotes", "-d", classes, "-cp", path, os.path.join(SOURCE, "MixinApply.java"))], check=True)

    def run(name, mods, with_layer):
        listing, report = os.path.join(a.out, name + ".jars"), os.path.join(a.out, name + ".txt")
        with open(listing, "w", encoding="utf-8") as f: f.write("\n".join(mods) + "\n")
        with tempfile.TemporaryDirectory(dir=a.out, prefix="nested-", ignore_cleanup_errors=True) as work, open(os.path.join(a.out, name + ".log"), "w", encoding="utf-8") as log:
            code = subprocess.run([java + "java", args_file("java.args", "-Xmx" + a.heap, "-XX:+UseSerialGC", "-Dfile.encoding=UTF-8", "-cp", path, "MixinApply"),
                                   report, game, layer if with_layer else "-", work, listing], stdout=log, stderr=subprocess.STDOUT).returncode
        if code: sys.exit("%s: java ended with %d, see %s" % (name, code, log.name))
        result = parse(report)
        cause = unprepared(result)
        if cause: sys.exit("%s: no result, Mixin applied nothing: %s" % (name, cause))
        print("%-20s %4d jars, %5d classes, %d fail" % (name, len(mods), len(result[0]) + len(result[1]), len(result[1])), flush=True)
        return result

    if a.layer:
        failed = run("layer", [], True)[1]
        for c, causes in sorted(failed.items()): print("FAIL %s\n    %s" % (c, "\n    ".join(causes)))
        return 1 if failed else 0
    before = [run("native", native, False)]
    if translated: before.append(run("translated", translated, True))
    fails, lost = compare(before, run("together", native + translated, True))
    for c, causes in fails: print("FAIL %s\n    %s" % (c, "\n    ".join(causes)))
    for c, handler, had, has in lost: print("LOST %s %s: called %d time(s), before %d" % (c, handler, has, had))
    print("mixin_apply: %d class(es) to look at, %d handler(s) with fewer calls together" % (len(fails), len(lost)))
    return 1 if fails or lost else 0


if __name__ == "__main__": sys.exit(main())
