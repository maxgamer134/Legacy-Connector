#!/usr/bin/env python3
"""Does the layer still fit the older NeoForge builds players have? Without starting the game.

  python tools/dev/check_older_host.py [<NeoForge version> ...] [--platform <version>=<class path list>] [--out <folder>] [--no-build]

  The versions default to neo_versions_checked of gradle.properties. For each one Gradle makes that build's game classes and class path (task hostPlatform, in a
  build folder of its own; it downloads the build once), and the layer as it is compiled now is held against them. Reported is what does not happen with neo_version:
    FAIL    a class the layer's mixins no longer apply to (the game stops there)
    LOST    a handler of the layer that is called less often: an injection that quietly found nothing
    LINK    a member or class the layer's code uses and the older build does not have
    UNCALLED  a method of the layer that overrides one the older build does not have: nothing calls it there
    NAMED   a class or member the older build does not have, named in a table, a mixin or a string
  Differences the code provides for are listed with their reason in tools/dev/older-host-known.tsv. Exit code 1 when something else is reported.
  --platform names a ready class path list for a version (one jar per line) instead of Gradle's; --no-build takes build/link-audit-platform.txt as it is.

What it cannot see: a member that is there and does something else, and everything that needs a started game. Details: docs/wiki/Development.md, "Older NeoForge builds".
"""
import argparse, collections, os, re, struct, subprocess, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mixin_apply as ma

ROOT = ma.ROOT
KNOWN = os.path.join(ROOT, "tools", "dev", "older-host-known.tsv")
SOURCES = ("loader/src/main/resources", "loader/src/main/java", "src/main/resources", "src/main/java")
AUDITS = ("A-abstract", "B-members", "C-lambdas", "F-shape")
HOST = "net/neoforged/neoforge/"


# --- what the code provides for

class Known:
    """Rows of older-host-known.tsv: <check> <what> <where> <why>. The check is the word of the report, or EITHER: of the handlers a|b exactly one is called."""

    def __init__(self, lines):
        self.rows, self.used = {}, set()
        for number, line in enumerate(lines, 1):
            line = line.rstrip("\r\n")
            if not line or line.startswith("#"): continue
            cells = line.split("\t")
            if len(cells) != 4 or cells[0] not in ("EITHER", "LOST", "LINK", "UNCALLED", "NAMED") or not cells[3].strip():
                raise ValueError("older-host-known.tsv:%d: expected EITHER|LOST|LINK|UNCALLED|NAMED, what, where, why, separated by tabs" % number)
            self.rows[tuple(cells[:3])] = cells[3]

    def has(self, check, what, where):
        key = (check, what, where)
        if key in self.rows: self.used.add(key)
        return key in self.rows

    def either(self):
        return [(what.split("|"), where) for check, what, where in self.rows if check == "EITHER"]

    def unused(self):
        return sorted(key for key in self.rows if key not in self.used and key[0] != "EITHER")


# --- the mixins

def compare_mixins(now, old, known):
    """Report lines for the older build's result of mixin_apply.parse against today's."""
    out, (applied, failed), (old_applied, old_failed) = [], now, old
    for c, causes in sorted(old_failed.items()): out.append("FAIL\t%s\t%s" % (c, " | ".join(causes)))
    for c in sorted(applied):
        if c not in old_applied and c not in old_failed: out.append("LOST\t%s\tthe class is not there" % c)
    groups = known.either()
    grouped = {(c, h) for handlers, c in groups for h in handlers}
    for c, handlers in sorted(applied.items()):
        if c not in old_applied: continue
        for h, calls in sorted(handlers.items()):
            has = old_applied[c].get(h, 0)
            if has < calls and (c, h) not in grouped and not known.has("LOST", h, c): out.append("LOST\t%s\t%s: called %d time(s), with neo_version %d" % (c, h, has, calls))
    return out + check_either(old, groups)


def check_either(result, groups):
    out = []
    for handlers, c in groups:
        if c in result[1]: continue  # reported as FAIL
        called = [h for h in handlers if result[0].get(c, {}).get(h, 0)]
        if len(called) != 1: out.append("LOST\t%s\tof %s exactly one has to be called, called: %s" % (c, " and ".join(handlers), ", ".join(called) or "none"))
    return out


# --- the links

def compare_links(now, old, known, using=None):
    """now and old: {audit file: lines} of LinkAudit. The last column of a row is the jar, always the layer's. using(class): the layer's classes that use it."""
    out = []
    for name in AUDITS:
        for line in sorted(set(old.get(name, ())) - set(now.get(name, ()))):
            cells = line.split("\t")
            what, where = (cells[1], cells[2]) if name == "B-members" and len(cells) > 3 else (name + " " + cells[0], " ".join(cells[1:-1]))
            if not known.has("LINK", what, where): out.append("LINK\t%s\t%s" % (what, where))
    users = lambda lines: {cells[0]: cells[2].split(",") for cells in (line.split("\t") for line in lines)}
    before = users(now.get("E-missing-classes", ()))
    for missing, by in sorted(users(old.get("E-missing-classes", ())).items()):
        if missing in before: continue
        for user in (using(missing) if using else None) or by:
            if not known.has("LINK", missing, user): out.append("LINK\t%s\t%s" % (missing, user))
    return out


# --- the names in tables and strings

def pool(b):
    """(constants, [(index, tag)], end) of a class file."""
    u = lambda o: struct.unpack_from(">H", b, o)[0]
    n = u(8); cp = [None] * n; tags = []; p = 10; i = 1
    while i < n:
        t = b[p]; tags.append((i, t))
        if t == 1: length = u(p + 1); cp[i] = b[p + 3:p + 3 + length].decode("utf-8", "replace"); p += 3 + length
        elif t in (5, 6): p += 9; i += 1
        elif t == 15: p += 4
        elif t in (7, 8, 16, 19, 20): cp[i] = u(p + 1); p += 3
        else: p += 5
        i += 1
    return cp, tags, p


def parse_class(b):
    """(name, superclass, interfaces, {(member, descriptor)}) of a class file."""
    u = lambda o: struct.unpack_from(">H", b, o)[0]
    cp, _, p = pool(b)
    count = u(p + 6)
    name, parent, interfaces = cp[cp[u(p + 2)]], cp[cp[u(p + 4)]] if u(p + 4) else None, [cp[cp[u(p + 8 + 2 * j)]] for j in range(count)]
    p += 8 + 2 * count
    members = set()
    for _ in range(2):
        amount = u(p); p += 2
        for _ in range(amount):
            members.add((cp[u(p + 2)], cp[u(p + 4)])); attributes = u(p + 6); p += 8
            for _ in range(attributes): p += 6 + struct.unpack_from(">I", b, p + 2)[0]
    return name, parent, interfaces, members


def users(jar):
    """{class: [the jar's classes that name it as a class]}."""
    out = {}
    with zipfile.ZipFile(jar) as z:
        for e in sorted(z.namelist()):
            if not e.endswith(".class"): continue
            cp, own = pool(z.read(e)), e[:-len(".class")]
            for i, tag in cp[1]:
                if tag == 7 and cp[0][cp[0][i]].startswith(HOST): out.setdefault(cp[0][cp[0][i]], set()).add(own)
    return {c: sorted(by) for c, by in out.items()}


def classes(jar, start="net/"):
    out = {}
    with zipfile.ZipFile(jar) as z:
        for e in z.namelist():
            if e.endswith(".class") and not e.endswith("-info.class") and e.startswith(start): name, *rest = parse_class(z.read(e)); out[name] = rest
    return out


def gone(now, old):
    """(classes, {(class, member): [descriptors]}) that the older game does not have, inherited members counted as there."""
    def has(c, member):
        if c not in old: return not c.startswith(HOST)  # a library's class: not looked into
        parent, interfaces, members = old[c]
        return member in members or any(has(x, member) for x in [parent, *interfaces] if x in old)
    lost_classes, lost = {c for c in now if c not in old}, {}
    for c, (_, _, members) in now.items():
        if c in lost_classes: continue
        for name, desc in members:
            if "$" not in name and name != "<clinit>" and not has(c, (name, desc)): lost.setdefault((c, name), []).append(desc)
    return lost_classes, lost


def compare_overrides(layer, now, old, known):
    """layer, now, old: {class: [superclass, interfaces, members]}. A call to such a method from the layer itself is the link check's."""
    _, lost = gone(now, old)
    out = set()
    for c, (parent, interfaces, members) in layer.items():
        todo, seen = [parent, *interfaces], set()
        while todo:
            above = todo.pop()
            if above in seen: continue
            seen.add(above)
            for name, desc in members:
                if desc in lost.get((above, name), ()):
                    what, where = "%s.%s%s" % (above, name, desc), "%s.%s" % (c, name)
                    if not known.has("UNCALLED", what, where): out.add("UNCALLED\t%s\t%s" % (what, where))
            up = layer.get(above) or now.get(above)
            if up: todo += [up[0], *up[1]]
    return sorted(out)


def named(text, path, lost_classes, lost, old):
    """[(line number, what)] of a table, or of the strings of a source: lines that name something the older game does not have."""
    out = []
    for number, line in enumerate(text.split("\n"), 1):
        if "net/" not in line and "net.neoforged" not in line and "net.minecraft" not in line: continue
        if path.endswith(".java"): line = " ".join(re.findall(r'"((?:[^"\\]|\\.)*)"', line.split("// ")[0]))  # what the code itself uses is the link check's
        words, found = set(re.findall(r"[\w<>]+", line)), set()
        for c in set(re.findall(r"net/(?:neoforged|minecraft)/[\w/$]+", line.replace(".", "/"))):
            if c in lost_classes: found.add(c)
            for word in words:
                for desc in lost.get((c, word), ()):
                    # one of several of that name: only when the line gives the descriptor
                    if desc in line or word not in {m for m, _ in old[c][2]}: found.add("%s.%s%s" % (c, word, desc))
        out += [(number, what) for what in sorted(found)]
    return out


def compare_names(now, old, known, root=ROOT):
    lost_classes, lost = gone(now, old)
    out = []
    for base in SOURCES:
        for folder, _, files in os.walk(os.path.join(root, base)):
            for f in sorted(files):
                if not f.endswith((".tsv", ".java", ".json", ".cfg", ".txt")): continue
                path = os.path.join(folder, f)
                with open(path, encoding="utf-8", errors="replace") as source: hits = named(source.read(), f, lost_classes, lost, old)
                relative = os.path.relpath(path, root).replace("\\", "/")
                out += ["NAMED\t%s\t%s:%d" % (what, relative, number) for number, what in hits if not known.has("NAMED", what, relative)]
    print("  game classes %d, today %d; not in the older one: %d classes, %d members" % (len(old), len(now), len(lost_classes), sum(map(len, lost.values()))))
    return out


# --- running it

def properties():
    with open(os.path.join(ROOT, "gradle.properties"), encoding="utf-8") as f: return dict(line.strip().split("=", 1) for line in f if "=" in line and not line.startswith("#"))


# on Windows a plain "bash" can be the one of WSL, which knows neither the folders nor the JDK
GRADLEW = [os.path.join(ROOT, "gradlew.bat")] if os.name == "nt" else ["bash", "./gradlew"]


def gradle(*args):  # GRADLE_ARGS: more of them, e.g. --offline
    code = subprocess.run([*GRADLEW, "--console=plain", *os.environ.get("GRADLE_ARGS", "").split(), *args], cwd=ROOT).returncode
    if code: sys.exit("gradlew %s ended with %d" % (" ".join(args), code))


def lines(path):
    if not os.path.isfile(path): sys.exit("no %s" % path)
    with open(path, encoding="utf-8") as f: return [line.strip() for line in f if line.strip()]


def game_jar(platform):
    jar = next((e for e in platform if re.search(r"neoforge-[^/\\]*-merged\.jar$", e)), None)
    if not jar: sys.exit("the class path list names no neoforge-<version>-merged.jar")
    return jar


def audit(platform, layer, out):
    """{audit file: lines} of LinkAudit over the layer's jar."""
    os.makedirs(out, exist_ok=True)
    listing = os.path.join(out, "class-path.txt")
    with open(listing, "w", encoding="utf-8") as f: f.write("\n".join(e for e in platform if not os.path.isdir(e)) + "\n")
    asm = [e for e in platform if re.search(r"[\\/]asm(-tree|-analysis|-commons|-util)?-\d[^/\\]*\.jar$", e)]
    java = os.path.join(os.environ["JAVA_HOME"], "bin", "java") if os.environ.get("JAVA_HOME") else "java"
    subprocess.run([java, "-Xmx4g", "-Daudit.engineMods=none", "-cp", os.pathsep.join(asm), os.path.join(ROOT, "tools", "dev", "LinkAudit.java"), listing, layer, out], check=True)
    return {name: lines(os.path.join(out, name + ".tsv")) for name in AUDITS + ("E-missing-classes",)}


def mixins(platform, out):
    os.makedirs(out, exist_ok=True)
    listing, report = os.path.join(out, "platform.txt"), os.path.join(out, "layer.txt")
    with open(listing, "w", encoding="utf-8") as f: f.write("\n".join(platform) + "\n")
    if os.path.exists(report): os.remove(report)
    subprocess.run([sys.executable, os.path.join(ROOT, "tools", "dev", "mixin_apply.py"), "--layer", "--platform", listing, "--out", out])  # its exit code only says that a class failed
    if not os.path.isfile(report): sys.exit("mixin_apply wrote no report")
    result = ma.parse(report)
    if not result[0]: sys.exit("mixin_apply applied nothing, see %s" % out)
    return result


def layer_jar(folders, out):
    os.makedirs(out, exist_ok=True)
    count = 0
    with zipfile.ZipFile(os.path.join(out, "layer.jar"), "w") as z:
        for root in folders:
            for folder, _, files in os.walk(root):
                for f in files: z.write(os.path.join(folder, f), os.path.relpath(os.path.join(folder, f), root).replace("\\", "/")); count += f.endswith(".class")
    if not count: sys.exit("the layer has no classes in %s" % ", ".join(folders))
    return out


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("versions", nargs="*"); p.add_argument("--platform", action="append", default=[], metavar="VERSION=LIST"); p.add_argument("--no-build", action="store_true")
    p.add_argument("--out", default=os.path.join(ROOT, "build", "older-host"))
    a = p.parse_args()
    settings = properties()
    ready = dict(x.split("=", 1) for x in a.platform)
    versions = a.versions or list(ready) or settings["neo_versions_checked"].split(",")
    with open(KNOWN, encoding="utf-8") as f: known = Known(f)
    out = os.path.abspath(a.out)

    if not a.no_build: gradle("linkAuditPlatform")
    current = lines(os.path.join(ROOT, "build", "link-audit-platform.txt"))
    folders = [e for e in current if os.path.isdir(e)]
    layer = layer_jar(folders + [os.path.join(ROOT, "build", "resources", "main")], os.path.join(out, "layer"))
    print("== %s (neo_version)" % settings["neo_version"], flush=True)
    now_mixins, now_links, now_classes = mixins(current, os.path.join(out, "now", "mixins")), audit(current, layer, os.path.join(out, "now", "links")), classes(game_jar(current))
    using, layer_classes = users(os.path.join(layer, "layer.jar")), classes(os.path.join(layer, "layer.jar"), "")
    failed = {settings["neo_version"]: ["FAIL\t%s\t%s" % (c, " | ".join(causes)) for c, causes in sorted(now_mixins[1].items())] + check_either(now_mixins, known.either())}

    for version in versions:
        print("== %s" % version, flush=True)
        work = os.path.join(out, version)
        if version not in ready: gradle("-Pneo_version=" + version, "-PhostBuildDir=" + os.path.join(work, "gradle"), "hostPlatform")
        # the layer's own folders first, then only what an installation of that version has
        platform = folders + [e for e in lines(ready.get(version, os.path.join(work, "gradle", "host-platform.txt"))) if not os.path.isdir(e)]
        found = compare_mixins(now_mixins, mixins(platform, os.path.join(work, "mixins")), known)
        found += compare_links(now_links, audit(platform, layer, os.path.join(work, "links")), known, using.get)
        old_classes = classes(game_jar(platform))
        failed[version] = found + compare_overrides(layer_classes, now_classes, old_classes, known) + compare_names(now_classes, old_classes, known)

    print()
    for version, found in failed.items():
        for line in found: print("%s\t%s" % (version, line))
    for check, what, where in known.unused(): print("note: a row of older-host-known.tsv fitted no version checked now: %s %s %s" % (check, what, where))
    for version, found in failed.items():
        counts = collections.Counter(line.split("\t")[0] for line in found)
        print("check_older_host %s: %s" % (version, ", ".join("%d %s" % (n, check) for check, n in sorted(counts.items())) or "fits"))
    return 1 if any(failed.values()) else 0


if __name__ == "__main__": sys.exit(main())
