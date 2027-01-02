#!/usr/bin/env python3
"""Lint of the forward tables (loader/src/main/resources/legacyconnector/forward/<version>/*.tsv).

usage: check_forward_tables.py [--update] [--list]

Reports two kinds of problems:
  dup      two rows of one stage with the same key. The loader keeps the LAST row of a key (mc-classes, mc-members, mc-calls, mc-fields,
           lib-lambdas, forge-classes, forge-members, forge-call-rewrites; lib-X rows count after mc-X rows), so the earlier row silently
           loses. A generated mc-classes row below a hand row of the same class is skipped by design and not reported. In the other tables
           (and in the 1.4.7-1.6.4 and 1.11.2 tables) only rows repeated word for word are reported.
  missing  a helper of this repository (org/kylebeep/..., legacyconnector/...) a row names whose class has no source file under
           src/main/java, or whose method name occurs nowhere in that file:
           the stand-in classes of mc-classes, lib-classes and forge-classes, the result helpers and marker interfaces of mc-bridges,
           mc-calls helpers (column 4 + 5; a bare class name is in the stage's helper package), the Class.method tokens of "=args"/"=post:"
           rows, mc-fields post helpers, mc-bridges argument helpers, mc-defaults helpers and forge-call-rewrites helpers (bare names are in
           the 1.20.1 helper package, as the loader resolves them).
  standin  a class of this repository that mc-classes, lib-classes or forge-classes names, without its row (class, super class) in a stand-in-supers.tsv
           or with another super class than its source declares: what Mc1201TablesAuditTest.standInSupersMatchTheSources fails on, and any other such
           class (a later stage's file, compat/) whose super class is not Object.
  unproven a covered row of mixin-targets.tsv (a dropped hook whose work 1.21.1 does itself) without its proof: columns owner, name,
           descriptor (or *), the 1.21.1 member, and one line why (at least 20 characters). Such a row is never baselined.
  unproven also a name-only 'virtual' or 'special' row of call-redirects.tsv (no "=owner") without its line in tools/dev/forward-rule-owners.tsv: such a row
           holds for every class of the game with a method of that name and descriptor. Name the class ("=net/minecraft/item/ItemStack", one row per
           class javac may write as the owner), or run tools/dev/forward_rule_owners.py, which lists the classes. Never baselined.
  receiver a 'virtual' or 'special' row of call-redirects.tsv whose helper does not take the receiver as Object: every call of it is a NoSuchMethodError.
  hook     the helper after a constructor (";Class.method@1+2" of an "=args" row) without the signature the loader calls: void, the made object as Object, then
           each old argument as Object when it is a reference and as it is when it is a primitive. Any other signature is a NoSuchMethodError.
  halfway  an "=", "=args" or "=args:name" row of a method whose answer is itself the key of a row, in this or a later stage, that changes it. The loader
           rewrites a method call once (only constructors and bridges go on from row to row), so the call stays in the form of that version: name the
           final form or the final helper.
Also listed, never a failure: rows that rename a method a mod can override without a bridge that carries the override over, when they are not in the
reviewed list of tools/compat/renamed_overrides.py (see there).
Existing problems are frozen in tools/dev/forward-tables-baseline.txt: the check fails only on a problem that is not listed there, and
reports listed problems that are gone (run with --update to drop them from the baseline; the list is meant to shrink, not grow).
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import os, pathlib, re, sys
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from forward_rule_owners import read_proof, unproven

ROOT = pathlib.Path(__file__).resolve().parents[2]
FWD = ROOT / "loader/src/main/resources/legacyconnector/forward"
SRC = ROOT / "src/main/java"
BASELINE = ROOT / "tools/dev/forward-tables-baseline.txt"
STAGE_PACKAGES = {"1.13.2": "v1_13_2", "1.14.4": "v1_14_4", "1.15.2": "v1_15_2", "1.16.5": "v1_16_5", "1.17.1": "v1_17_1", "1.18.2": "v1_18_2", "1.19.2": "v1_19_2", "1.20.1": "v1_20_1"}
# stages whose helpers are not in <package>/migrate/ (ForwardStage.helperPackage)
OWN_PACKAGES = {"fabric-1.16.5": "org/kylebeep/legacyconnector/fabric/v1_16_5/", "fabric-1.18.2": "org/kylebeep/legacyconnector/fabric/v1_18_2/", "fabric-1.19.2": "org/kylebeep/legacyconnector/fabric/v1_19_2/", "fabric-1.20.1": "org/kylebeep/legacyconnector/fabric/v1_20_1/"}
D_PACKAGE = "org/kylebeep/legacyconnector/v1_20_1/migrate/"
HIERARCHY = "loader/src/main/java/org/kylebeep/legacyconnector/loader/transform/Mc1201Hierarchy.java"
FORGE_API = "legacyconnector/v1_20_1/"
FORGE_PREFIXES = {"Tail.": "ForgeApiTail1201", "TailClient.": "ForgeApiTailClient1201", "Early.": "Early1201"}


def rows(path):
    """(line number, columns) of the data rows of a table, as the loader splits them (stripped line, tab separated)."""
    if not path.exists():
        return []
    out = []
    for i, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        if line.strip() and not line.startswith("#"):
            out.append((i, line.strip().split("\t")))
    return out


_sources = {}


def source(cls):
    top = cls.split("$")[0]
    if top not in _sources:
        p = SRC / (top + ".java")
        _sources[top] = p.read_text(encoding="utf-8") if p.exists() else None
    return _sources[top]


DECLARATION = re.compile(r"^public\s+(?:abstract\s+|final\s+|sealed\s+)*(class|enum|interface|record)\s+(\w+)(?:<[^>{]*>)?(?:\([^)]*\))?\s*(?:extends\s+([\w.$]+)(?:<[^{]*?>)?)?", re.M)
CLASS_TABLES = ("mc-classes.tsv", "lib-classes.tsv", "forge-classes.tsv")


def super_class(cls):
    """The super class a class of the layer declares, read as Mc1201TablesAuditTest.standInRowsWrong reads it; None without a declaration."""
    text = source(cls)
    m = DECLARATION.search(text)
    if not m:
        return None
    if m.group(1) != "class":
        return {"enum": "java/lang/Enum", "record": "java/lang/Record", "interface": "java/lang/Object"}[m.group(1)]
    name, package = m.group(3), cls.rsplit("/", 1)[0] + "/"
    if name is None:
        return "java/lang/Object"
    first, _, nested = name.partition(".")
    if not nested or first[0].isupper():
        imported = re.search(r"^import\s+([\w.]+\." + re.escape(first) + r");", text, re.M)
        if imported:
            return imported.group(1).replace(".", "/") + ("$" + nested.replace(".", "$") if nested else "")
    if nested:
        return name.replace(".", "/")
    return package + name if (SRC / (package + name + ".java")).exists() else "java/lang/" + name


def stand_in_rows(report):
    """Every class of the layer a class table names has its row in stand-in-supers.tsv (the loader reads the files of all stages as one table)."""
    known, stages = {}, sorted(d for d in list(STAGE_PACKAGES) + list(OWN_PACKAGES) if (FWD / d).is_dir())
    for d in stages:
        for line, f in rows(FWD / d / "stand-in-supers.tsv"):
            if len(f) >= 2:
                known[f[0]] = f[1]
    hierarchy = ROOT / HIERARCHY
    text = hierarchy.read_text(encoding="utf-8") if hierarchy.exists() else ""
    in_code = {D_PACKAGE + n for n in re.findall(r'Map\.entry\(\s*MIG \+ "([^"]+)"', text)} | set(re.findall(r'Map\.entry\(\s*"([^"]+)"', text))
    for d in stages:
        for name in CLASS_TABLES:
            for line, f in rows(FWD / d / name):
                cls = f[1] if len(f) >= 2 else ""
                if not cls.startswith("org/kylebeep/") or "$" in cls or source(cls) is None:
                    continue
                expected = super_class(cls)
                if known.get(cls) == expected:
                    continue
                # the Java test wants the row of every class of the stage's own package, java/lang/Object too; of the others only one with a super class
                # to know matters (stack map frames, call rules)
                tested = (cls.startswith(D_PACKAGE) and name == "mc-classes.tsv" if d == "1.20.1"
                          else d in STAGE_PACKAGES and d != "1.17.1" and cls.startswith(f"org/kylebeep/legacyconnector/{STAGE_PACKAGES[d]}/")
                          and name != ("forge-classes.tsv" if d == "1.19.2" else "lib-classes.tsv"))
                if tested or cls in known or cls not in in_code and expected not in ("java/lang/Object", "java/lang/Enum"):
                    report(f"standin\t{cls}", f"{d}/{name}:{line}, add to {d if d in STAGE_PACKAGES else '1.20.1'}/stand-in-supers.tsv: "
                                              f"{cls}<tab>{expected or 'its super class (no public declaration found)'}")
    # a stand-in a loader pass names itself (a super class swapped in) and that extends a game class: without its row the hierarchy ends at it, so the
    # inherited rows (render -> renderWidget) and the opening of final methods miss the mod's subclass
    for java in sorted((ROOT / "loader/src/main/java").rglob("*.java")):
        for n, text_line in enumerate(java.read_text(encoding="utf-8").splitlines(), 1):
            for cls in re.findall(r'"(org/kylebeep/legacyconnector/[\w/]+)"', text_line):
                if cls in known or cls in in_code or source(cls) is None:
                    continue
                expected = super_class(cls)
                if expected and expected.startswith("net/minecraft/"):
                    report(f"standin\t{cls}", f"{java.name}:{n}, add to a stand-in-supers.tsv: {cls}<tab>{expected}")


PRIMITIVES = {"I": "int", "F": "float", "D": "double", "Z": "boolean", "J": "long", "B": "byte", "S": "short", "C": "char"}


def hook_wrong(f):
    """The hook of a constructor row whose helper has not the signature the loader calls, or None."""
    if len(f) < 5 or f[1] != "<init>" or not f[3].startswith("=args") or ";" not in f[4]:
        return None
    helper, _, args = f[4].split(";", 1)[1].partition("@")
    cls, method = helper.rsplit(".", 1)
    text = source(cls if "/" in cls else D_PACKAGE + cls)
    if text is None or not re.search(r"\b" + re.escape(method) + r"\s*\(", text):
        return None   # reported as missing
    old = re.findall(r"\[*(?:L[^;]+;|[BCDFIJSZ])", f[2][1:f[2].index(")")])
    wanted = ["Object"] + [PRIMITIVES.get(old[int(a)], "Object") for a in re.findall(r"\d+", args)]
    for params in re.findall(r"static\s+(?:<[^>]+>\s+)?void\s+" + re.escape(method) + r"\s*\(([^)]*)\)", text):
        if [re.sub(r"<.*?>", "", p).split()[-2].split(".")[-1] for p in params.split(",") if p.strip()] == wanted:
            return None
    return f"{helper}({', '.join(wanted)})"


def in_place(f):
    """(name, descriptor) a call has after an in-place row, or None for a row that calls a helper."""
    if len(f) < 6 or not (f[3] in ("=", "=args") or f[3].startswith("=args:")):
        return None
    name = f[3][len("=args:"):] if f[3].startswith("=args:") else f[1] if f[3] == "=args" else f[4]
    return name, f[2].split("@")[0] if f[5] == "-" else f[5]


def halfway(tables):
    """(version, line, row, later version, later row) of the method rows that end in a form another row changes; tables: [(version, [(line, row)])], oldest first."""
    found = []
    for i, (version, table) in enumerate(tables):
        for line, f in table:
            to = in_place(f)
            if to is None or f[1] == "<init>" or to == (f[1], f[2].split("@")[0]):
                continue
            for later, others in tables[i:]:
                for _, x in others:
                    if len(x) > 4 and x[0] == f[0] and (x[1], x[2]) == to and in_place(x) != to:
                        found.append((version, line, f, later, x))
    return found


def scan():
    problems = {}   # stable id -> where (file:line), for the message

    def report(pid, where):
        problems.setdefault(pid, where)

    def check_helper(table, line, cls, method):
        if not cls or not method or not cls.startswith(("org/kylebeep/", "legacyconnector/")):
            return   # a Minecraft, library or JDK class (a row that calls a vanilla static instead): not a helper of this repository
        method = method.split("@")[0]
        if not re.fullmatch(r"[\w$]+", method) or method in ("<init>",):
            return
        text = source(cls)
        if text is None:
            report(f"missing\t{table}\t{cls}", f"{table}:{line}")
        elif not re.search(r"\b" + re.escape(method) + r"\s*\(", text):
            report(f"missing\t{table}\t{cls}.{method}", f"{table}:{line}")

    def check_producer(table, line, cls, method):
        """The helper of a mc-fields row of kind "none" is called without arguments: a static field of that name is not enough."""
        text = source(cls) if cls and cls.startswith(("org/kylebeep/", "legacyconnector/")) else None
        if text is not None and not re.search(r"\bstatic\b[^;={]*?\b" + re.escape(method) + r"\s*\(\s*\)", text):
            report(f"missing\t{table}\t{cls}.{method}()", f"{table}:{line}")

    def check_class(table, line, cls):
        """A class of this repository a row names (a stand-in, a marker interface) has a source file."""
        if cls.startswith(("org/kylebeep/", "legacyconnector/")) and source(cls) is None:
            report(f"missing\t{table}\t{cls}", f"{table}:{line}")

    def split_token(token, package):
        """'Class.method@x' / 'org/x/Class.method@x' -> (internal class, method), or (None, None) for an index or keyword token."""
        token = token.split("@")[0]
        if "." not in token or not re.match(r"[A-Za-z]", token):
            return None, None
        cls, method = token.rsplit(".", 1)
        return (cls if "/" in cls else package + cls), method

    for version_dir in sorted(p for p in FWD.iterdir() if p.is_dir()):
        version = version_dir.name
        modern = version in STAGE_PACKAGES or version in OWN_PACKAGES

        def keyed(files, key, skip=lambda earlier, later: False):
            seen = {}
            for name in files:
                for line, f in rows(version_dir / name):
                    try:
                        k = key(f)
                    except IndexError:
                        continue
                    if k is None:
                        continue
                    if k in seen and not skip(seen[k][1], f):
                        report(f"dup\t{version}/{name}\t{k}", f"{version}/{seen[k][0]} and {version}/{name}:{line}")
                    if k not in seen or not skip(seen[k][1], f):
                        seen[k] = (f"{name}:{line}", f)

        listed = set()
        if modern:
            gen = lambda f: len(f) > 2 and f[2] == "gen"
            keyed(["mc-classes.tsv", "lib-classes.tsv"], lambda f: f[0], skip=lambda a, b: gen(b) and not gen(a))
            keyed(["mc-members.tsv", "lib-members.tsv"],
                  lambda f: None if "<init>" in (f[1], f[3]) or "<clinit>" in (f[1], f[3]) else f[0] + "." + f[1] + f[2])
            keyed(["mc-calls.tsv", "lib-calls.tsv"], lambda f: f[0] + "." + f[1] + f[2])
            keyed(["mc-fields.tsv", "lib-fields.tsv"], lambda f: f[0] + "." + f[1] + ":" + f[2])
            keyed(["lib-lambdas.tsv"], lambda f: f[0] + "." + f[1] + f[2])
            keyed(["forge-classes.tsv"], lambda f: f[0])
            keyed(["forge-members.tsv"], lambda f: f[0] + "." + f[1] if len(f) in (3, 4) else None)
            keyed(["forge-call-rewrites.tsv"], lambda f: f[0] if len(f) == 2 else None)
            listed = {"mc-classes.tsv", "lib-classes.tsv", "mc-members.tsv", "lib-members.tsv", "mc-calls.tsv", "lib-calls.tsv", "mc-fields.tsv",
                      "lib-fields.tsv", "lib-lambdas.tsv", "forge-classes.tsv", "forge-members.tsv", "forge-call-rewrites.tsv"}
        for table in sorted(version_dir.glob("*.tsv")):
            if table.name not in listed:
                keyed([table.name], lambda f: "\t".join(f))
        if not modern:
            continue

        stage_package = OWN_PACKAGES.get(version) or f"org/kylebeep/legacyconnector/{STAGE_PACKAGES[version]}/migrate/"
        for name in ("mc-calls.tsv", "lib-calls.tsv"):
            table = f"{version}/{name}"
            for line, f in rows(version_dir / name):
                if len(f) < 5:
                    continue
                if f[3].startswith("=post:"):
                    check_helper(table, line, *split_token(f[3][len("=post:"):], D_PACKAGE))
                if f[3].startswith("="):
                    for token in f[4].split(","):
                        check_helper(table, line, *split_token(token, D_PACKAGE))
                else:
                    check_helper(table, line, f[3] if "/" in f[3] else stage_package + f[3], f[4])
        for name in ("mc-fields.tsv", "lib-fields.tsv"):
            for line, f in rows(version_dir / name):
                if len(f) >= 6 and f[5] not in ("-", "value", "location"):
                    check_helper(f"{version}/{name}", line, *split_token(f[5], D_PACKAGE))
                    if f[4] == "none":
                        check_producer(f"{version}/{name}", line, *split_token(f[5], D_PACKAGE))
        for name in ("mc-bridges.tsv", "lib-bridges.tsv"):
            for line, f in rows(version_dir / name):
                if len(f) >= 6 and f[5] != "-":
                    for token in f[5].split(","):
                        check_helper(f"{version}/{name}", line, *split_token(token, D_PACKAGE))
                if len(f) >= 7:   # the result: Class.method, own:Class.method, mark:Interface, self:Class.method:Interface
                    kind, _, rest = f[6].rpartition(":") if f[6].startswith("mark:") else f[6].partition(":") if ":" in f[6] else ("", "", f[6])
                    helper, _, marker = rest.partition(":") if kind == "self" else ("", "", rest) if kind == "mark" else (rest, "", "")
                    check_helper(f"{version}/{name}", line, *split_token(helper, D_PACKAGE))
                    check_class(f"{version}/{name}", line, marker)
        for name in ("mc-classes.tsv", "lib-classes.tsv", "forge-classes.tsv"):
            for line, f in rows(version_dir / name):
                if len(f) >= 2:
                    check_class(f"{version}/{name}", line, f[1])
        for line, f in rows(version_dir / "lib-lambdas.tsv"):
            for token in ",".join(f[4:6]).split(","):   # converters, then sources ("0:Class.method")
                check_helper(f"{version}/lib-lambdas.tsv", line, *split_token(re.sub(r"^\d+:", "", token.strip()), D_PACKAGE))
        for line, f in rows(version_dir / "mc-defaults.tsv"):
            if len(f) >= 4 and f[3] != "-":
                check_helper(f"{version}/mc-defaults.tsv", line, *split_token(f[3], D_PACKAGE))
            if len(f) >= 7 and f[6] != "-":
                check_helper(f"{version}/mc-defaults.tsv", line, *split_token(f[6], D_PACKAGE))
        for line, f in rows(version_dir / "forge-call-rewrites.tsv"):
            if len(f) != 2 or f[1].startswith("@"):
                continue
            helper = f[1]
            if "/" in helper:
                check_helper(f"{version}/forge-call-rewrites.tsv", line, *split_token(helper, D_PACKAGE))
                continue
            cls = "Caps1201" if "getcapability" in helper.lower() else "ForgeApi1201"
            for prefix, owner in FORGE_PREFIXES.items():
                if helper.startswith(prefix):
                    cls, helper = owner, helper[len(prefix):]
            check_helper(f"{version}/forge-call-rewrites.tsv", line, FORGE_API + cls, helper)
    tables = [(v, rows(FWD / v / "mc-calls.tsv")) for v in STAGE_PACKAGES]
    for version, table in tables:
        for line, f in table:
            wrong = hook_wrong(f)
            if wrong:
                report(f"hook\t{version}/mc-calls.tsv\t{wrong}", f"{version}/mc-calls.tsv:{line}")
    for version, line, f, later, x in halfway(tables):
        report(f"halfway\t{version}/mc-calls.tsv\t{f[0]}.{f[1]}{f[2]}", f"{version}/mc-calls.tsv:{line}; {later} changes {x[1]}{x[2]} again")
    proof = read_proof()
    for table in sorted(FWD.glob("*/call-redirects.tsv")):
        for line, f in rows(table):   # ForwardRedirects hands the receiver on as Object, whatever class the row names
            text = source(f[4]) if len(f) >= 6 and f[0] in ("virtual", "special") else None
            if text is not None and re.search(r"static [^;={]*\b" + re.escape(f[5]) + r"\s*\(", text) \
                    and not re.search(r"static [^;={]*\b" + re.escape(f[5]) + r"\s*\(\s*(?:java\.lang\.)?Object\b", text):
                report(f"receiver\t{table.parent.name}/call-redirects.tsv\t{f[4]}.{f[5]}", f"{table.parent.name}/call-redirects.tsv:{line}; its first parameter must be Object")
        lines = rows(table)
        for (name, desc), why in unproven([f for _, f in lines], proof).items():
            where = next(f"{table.parent.name}/call-redirects.tsv:{line}" for line, f in lines if f[2] == name and f[0] != "static")
            report(f"unproven\t{table.parent.name}/call-redirects.tsv\t{name}{desc}", f"{where}; {why}")
    stand_in_rows(report)
    # covered rows of mixin-targets.tsv: a dropped hook counts as no loss only with its proof (the 1.21.1 member and why), so a row without one fails
    for table in sorted(FWD.glob("*/mixin-targets.tsv")):
        for line, f in rows(table):
            if f[0] != "covered":
                continue
            where = f"{table.parent.name}/mixin-targets.tsv:{line}"
            target = ".".join(f[1:3]) if len(f) >= 3 else f[0]
            if len(f) < 6 or not f[3].strip() or "." not in f[4] and "(" not in f[4] or len(f[5].strip()) < 20:
                report(f"unproven\t{table.parent.name}/mixin-targets.tsv\tcovered {target}", where)
    return problems


def renamed_without_bridge():
    """Prints the renames of the tables that lose a mod's override and are not reviewed yet (a listing, not a problem of this check)."""
    sys.path.insert(0, str(ROOT / "tools/compat"))
    import renamed_overrides as ro
    game = ro.Game.load()
    if not game.methods:
        return
    seen = ro.known()
    for c in ro.candidates(*ro.tables(), game):
        if ro.key(c) not in seen:
            print(f"note: {c[4]}: {c[0]}.{c[1]}{c[2]} is renamed to {c[3]} without an mc-bridges.tsv row, so a mod's override is never called "
                  "(add the bridge, or tools/compat/renamed_overrides.py --update when the game does not call it)")


def main(argv):
    renamed_without_bridge()
    problems = scan()
    if "--list" in argv:
        for pid, where in sorted(problems.items()):
            print(f"{pid}\t{where}")
        return 0
    if "--update" in argv:
        BASELINE.write_text("# Forward-table problems that existed when tools/dev/check_forward_tables.py was added; may only shrink.\n"
                            + "".join(p + "\n" for p in sorted(problems) if not p.startswith("unproven")), encoding="utf-8", newline="\n")
        print(f"baseline: {len(problems)} problem(s)")
        return 0
    base = {l for l in BASELINE.read_text(encoding="utf-8").splitlines() if l and not l.startswith("#")} if BASELINE.exists() else set()
    new = sorted(p for p in problems if p not in base or p.startswith("unproven"))
    gone = sorted(base - set(problems))
    for p in new:
        print(f"NEW {p.replace(chr(9), ' ')}  ({problems[p]})")
    if gone:
        print(f"{len(gone)} baseline problem(s) are fixed; run tools/dev/check_forward_tables.py --update to drop them:")
        for p in gone:
            print(f"  fixed {p.replace(chr(9), ' ')}")
    if new:
        print(f"{len(new)} new forward-table problem(s). A duplicate key: keep one row (the loader uses the last). A name-only call rule: name its class or run forward_rule_owners.py. A missing helper: point the row at "
              "an existing helper or add it. standin: add the row named. See the docstring of tools/dev/check_forward_tables.py.")
        return 1
    print(f"ok: {len(problems)} known forward-table problem(s) in the baseline, none new")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
