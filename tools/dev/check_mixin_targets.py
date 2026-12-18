"""Checks every @CoremodHook mixin against the 1.21.1 bytecode: the target class exists, every `method =` exists in it, and every @At
target (INVOKE/FIELD/NEW) is referenced in at least one of the injector's methods, at least ordinal+1 times when an ordinal is given.

Coremod hook mixins use require = 0, so a target that does not exist is skipped silently at boot and the hook never fires; javac and
check_mixin_wrap_types.py cannot see that. With --any (what `./gradlew check` runs) every mixin is checked, feature mixins too: one whose target
is missing only logs a warning at boot (MixinSelfCheck), and a wrong target of a guard (the model containment) went unnoticed until a client run. Needs the dev jar (`./gradlew compileJava` makes it) and a JDK 21 javap.
Run: py -3 tools/dev/check_mixin_targets.py [--jar <neoforge-<version>.jar or -merged.jar>] [--any] [name-fragment ...]   (exit 1 on a problem)
"""
import glob, os, re, shutil, subprocess, sys, collections

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..")
args = sys.argv[1:]
jar = None
if args[:1] == ["--jar"]:
    jar, args = args[1], args[2:]
# --any: also feature mixins (no @CoremodHook), for checking named ones (a feature mixin that does not apply is otherwise only a warning at boot)
any_mixin = "--any" in args
args = [x for x in args if x != "--any"]
if jar is None:
    # the merged jar exists only after a run task; compileJava always makes neoforge-<version>.jar, which has the same classes
    # (a clean checkout, CI: the merged one is missing)
    art = os.path.join(ROOT, "build/moddev/artifacts")
    found = sorted(glob.glob(os.path.join(art, "neoforge-*-merged.jar"))) or sorted(
        f for f in glob.glob(os.path.join(art, "neoforge-*.jar")) if re.fullmatch(r"neoforge-[0-9.]+(-beta)?\.jar", os.path.basename(f)))
    if not found:
        sys.exit("no build/moddev/artifacts/neoforge-<version>.jar or -merged.jar: run ./gradlew compileJava first, or pass --jar")
    jar = found[-1]
subs = args or ["Mixin"]
JAVA_HOME = os.environ.get("JAVA_HOME")
JAVAP = os.path.join(JAVA_HOME, "bin", "javap") if JAVA_HOME else (shutil.which("javap") or "javap")
MDIR = os.path.join(ROOT, "src/main/java/org/kylepitcock/legacyconnector/mixin")
INJ = ("Inject", "WrapOperation", "ModifyConstant", "ModifyArg", "ModifyArgs", "ModifyReturnValue", "WrapMethod", "Redirect",
       "ModifyVariable", "ModifyExpressionValue", "WrapWithCondition")


def balanced(text, start):
    depth, i, q = 0, start, False
    while i < len(text):
        c = text[i]
        if c == '"' and text[i - 1] != "\\":
            q = not q
        elif not q:
            if c == "(":
                depth += 1
            elif c == ")":
                depth -= 1
                if depth == 0:
                    return text[start:i + 1]
        i += 1
    return text[start:]


JAR_CLASSES = None


def jar_classes():
    global JAR_CLASSES
    if JAR_CLASSES is None:
        import zipfile
        with zipfile.ZipFile(jar) as z:
            JAR_CLASSES = {n[:-6].replace("/", ".") for n in z.namelist() if n.endswith(".class")}
    return JAR_CLASSES


def resolve(name, imports, pkg_text):
    parts = name.split(".")
    head = parts[0]
    for imp in imports:
        if imp.endswith("." + head):
            return imp + ("$" + "$".join(parts[1:]) if len(parts) > 1 else "")
    # a wildcard import (import net.minecraft.world.inventory.*;): the package whose class exists in the game jar
    for pkg in re.findall(r"^import\s+([\w.]+)\.\*;", pkg_text, re.M):
        cand = pkg + "." + head + ("$" + "$".join(parts[1:]) if len(parts) > 1 else "")
        if cand in jar_classes():
            return cand
    if name.startswith("net.") or name.startswith("com."):
        return name
    return None


mixins = []
for fn in sorted(os.listdir(MDIR)):
    if not fn.endswith("Mixin.java") or not any(s in fn for s in subs):
        continue
    src = open(os.path.join(MDIR, fn), encoding="utf-8").read()
    if "@CoremodHook" not in src and not any_mixin:
        continue
    src = re.sub(r'"\s*\+\s*"', "", src)
    imports = re.findall(r"^import\s+([\w.]+);", src, re.M)
    targets = []
    m = re.search(r"@Mixin\s*\(", src)
    ann = balanced(src, m.end() - 1)
    for t in re.findall(r'"([\w.$/]+)"', ann):
        targets.append(t.replace("/", "."))
    for t in re.findall(r"([\w.]+)\.class", ann):
        r = resolve(t, imports, src)
        targets.append(r or "?" + t)
    injs = []
    for im in re.finditer(r"@(" + "|".join(INJ) + r")\s*\(", src):
        a = balanced(src, im.end() - 1)
        methods = []
        mm = re.search(r"method\s*=\s*(\{[^}]*\}|\"[^\"]*\")", a)
        if mm:
            methods = re.findall(r'"([^"]*)"', mm.group(1))
        tg = []
        for at in re.finditer(r"@At\s*\(", a):
            ab = balanced(a, at.end() - 1)
            t1 = re.search(r'target\s*=\s*"([^"]+)"', ab)
            o1 = re.search(r"ordinal\s*=\s*(\d+)", ab)
            if t1:
                tg.append((t1.group(1), int(o1.group(1)) if o1 else -1))
        line = src[:im.start()].count("\n") + 1
        injs.append((im.group(1), methods, tg, line))
    mixins.append((fn, targets, injs))

classes = sorted({t for _, ts, _ in mixins for t in ts if not t.startswith("?")})
out = subprocess.run([JAVAP, "-c", "-p", "-s", "-cp", jar] + classes, capture_output=True, text=True, errors="replace").stdout
code = {}   # class -> {method name: [(desc, body)]}
cur = None
meth = None
for line in out.splitlines():
    m = re.match(r"^(?:[\w$]+ )*(?:class|interface|enum|record) ([\w.$]+)", line)
    if m and not line.startswith(" "):
        cur = m.group(1)
        code[cur] = collections.defaultdict(list)
        continue
    if cur is None:
        continue
    ms = re.match(r"^  (?!  )(.*)\(.*\).*;$|^  (?!  )static \{\};$", line)
    if ms and "(" in line:
        nm = re.search(r"([\w$<>]+)\(", line).group(1)
        if nm == cur.split(".")[-1]:
            nm = "<init>"
        meth = [nm, "", []]
        code[cur][nm].append(meth)
        continue
    if line.startswith("  static {};"):
        meth = ["<clinit>", "", []]
        code[cur]["<clinit>"].append(meth)
        continue
    d = re.match(r"^    descriptor: (.*)$", line)
    if d and meth is not None:
        meth[1] = d.group(1)
        continue
    if meth is not None:
        meth[2].append(line)

problems = 0


def report(msg):
    global problems
    print(msg)
    problems += 1


for fn, targets, injs in mixins:
    for t in targets:
        if t.startswith("?") or t not in code:
            report(f"{fn}: target class not found: {t}")
    known = [t for t in targets if t in code]
    for kind, methods, tg, line in injs:
        # Mixin applies a selector list per target class: each class needs at least one matching selector, and a selector that matches
        # in no target class at all is a mistake; a selector missing from some of the classes is normal for multi-target mixins.
        bodies = {}
        matched = set()
        for t in known:
            for ms in methods or []:
                sel = re.sub(r"^L[\w/$]+;", "", ms)   # an owner before the name: the selector is about this class anyway
                if sel == "*":
                    cands = [m for ms_ in code[t].values() for m in ms_]
                else:
                    nm_ = re.match(r"[\w$<>]+", sel)
                    if nm_ is None:
                        report(f"{fn}:{line} @{kind}: method selector {ms!r} not understood by this check")
                        matched.add(ms)
                        continue
                    name = nm_.group(0)
                    desc = sel[len(name):]
                    if desc == "*":
                        desc = ""   # any descriptor
                    cands = [m for m in code[t].get(name, []) if not desc or m[1] == desc]
                if cands:
                    matched.add(ms)
                    bodies.setdefault(t, []).extend("\n".join(m[2]) for m in cands)
        for ms in methods or []:
            if ms not in matched and known:
                report(f"{fn}:{line} @{kind}: method {ms} not in {', '.join(known)}")
        for t in known:
            if methods and t not in bodies and matched:
                report(f"{fn}:{line} @{kind}: none of {methods} in {t}")
        for t, bs in bodies.items():
            for tgt, ordinal in tg:
                mt = re.match(r"L([\w/$]+);([\w$<>]+)(:?)(.*)$", tgt)
                if not mt:
                    continue
                owner, nm, colon, rest = mt.groups()
                needle = f"{owner}.\"<init>\":{rest}" if nm == "<init>" else f"{owner}.{nm}:{rest}"
                own = t.replace(".", "/") == owner
                short = needle[len(owner) + 1:]
                pat = re.escape(needle) + ("|(?:Method|Field) " + re.escape(short) + r"(?=\s|$)" if own else "")
                n = max(len(re.findall(pat, b)) for b in bs)
                if n == 0:
                    report(f"{fn}:{line} @{kind} in {methods} of {t}: target {tgt} not referenced")
                elif ordinal >= 0 and n <= ordinal:
                    report(f"{fn}:{line} @{kind} in {methods} of {t}: ordinal {ordinal} of {tgt}, only {n} found")
print(f"{len(mixins)} {'mixins' if any_mixin else 'coremod hook mixins'}, {sum(len(i) for _, _, i in mixins)} injectors, {problems} problems")
sys.exit(1 if problems else 0)
