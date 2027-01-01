#!/usr/bin/env python3
"""Ranking of the mixin hooks the in-place pipeline drops (1.13.2 to 1.20.1 Forge jars; offline, no game).

usage: mixin_census_1201.py [LANE=]<jar-dir-or-jar>[,<more>] ... [options]            runs ./gradlew mixinSurvey1201 once per lane, then ranks
       mixin_census_1201.py --from-report [LANE=]report.txt ... [options]             ranks reports that exist (several of one lane are joined)
options: --tsv FILE (every target of at least --min mods, for a comparison)   --report FILE.md   --top N   --min N

A report is what Mixin1201Survey writes: the real translator's own proof of every injection selector, @At target and @Shadow/@Accessor member against the
1.21.1 classes, after all tables and repairs. Its @DROP lines are the hooks that are lost. They are ranked by target METHOD (all overloads of one name
together) and by the number of MODS that lose one there: a jar name up to its version, so that one mod in three lanes or versions counts once. The jars of
each lane are counted beside it. Kinds: method = the method hooked is gone or reshaped, at = the call hooked inside a method is, silent = the
target class of 1.21.1 only inherits the method, so Mixin finds nothing to hook and says nothing (a loss like the others), class = a whole mixin class.
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import argparse, collections, pathlib, re, subprocess, sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
KINDS = ("method", "at", "silent", "class")


def run_survey(lane, inputs):
    report = ROOT / "build" / "reports" / f"mixinSurvey-{lane}.txt"
    report.parent.mkdir(parents=True, exist_ok=True)
    jars = ",".join(str(pathlib.Path(i).resolve()) for i in inputs)
    gradle = "gradlew.bat" if sys.platform == "win32" else "./gradlew"
    subprocess.run([str(ROOT / gradle), "mixinSurvey1201", "-q", f"-PsurveyJars={jars}", f"-PsurveyReport={report}"], cwd=ROOT, check=True)
    return report


def mod_of(jar):
    """The mod's name in a jar name: the part before its version, without loader and Minecraft words."""
    n = re.sub(r"\.jar$", "", jar.lower())
    n = re.sub(r"[\[(].*?[\])]", "", n)
    n = re.sub(r"^1\.\d+(\.\d+)?[-_ ]+", "", n)  # 1.20.1-somemod-2.0.jar
    n = re.sub(r"(neo)?forge|fabric|common|universal|(?<![a-z])mc(?=[\d.])|(?<![a-z])all(?![a-z])", "", n)
    m = re.search(r"(?<=[^a-z\d])v?\d", n)
    n = n[:m.start()] if m and m.start() > 1 else n
    return re.sub(r"[^a-z\d]+", "", re.sub(r"\d+(\.\d+)+.*", "", n)) or jar.lower()


def engine_mods():
    """Names (as mod_of gives them) of the engine mods the layer never loads: what their hooks lose is nobody's loss."""
    table = ROOT / "loader" / "src" / "main" / "resources" / "legacyconnector" / "engine-mods.tsv"
    names = set()
    for line in table.read_text(encoding="utf-8").splitlines():
        c = line.split("\t")
        if line.startswith("#") or len(c) < 3: continue
        names.update(re.sub(r"[^a-z\d]+", "", x.lower()) for x in [c[0]] + c[2].split("|"))
    return names - {""}


def method_of(target):
    """owner.name of owner.name+descriptor (or a class name as it is)."""
    return target.split("(", 1)[0].split(":", 1)[0].strip()


def parse(text, skip=frozenset()):
    """(jars with mixins, mixin classes, [(jar, kind, target, reason, injector)])"""
    jars, classes, drops = set(), 0, []
    for line in text.splitlines():
        if line.startswith("@DROP\t"):
            _, jar, kind, target, reason, inj = (line.split("\t") + ["", "", "", ""])[:6]
            if mod_of(jar) in skip: continue
            drops.append((jar, kind, target, reason, inj.strip().rstrip(";") or "?"))
        elif line.startswith("@CLASS\t"):
            _, jar, what = line.split("\t", 2)
            if mod_of(jar) in skip: continue
            t = re.search(r"\(target ([^),\s]+)", what)
            if t and re.search(r"/class_\d+", t.group(1)): continue  # a Fabric mixin inside a jar for both loaders: not the Forge lane's
            drops.append((jar, "class", t.group(1) if t else what, what, "class"))
        else:
            m = re.match(r"(\S.*\.jar): (\d+) mixins; ", line)
            if m and mod_of(m.group(1)) not in skip:
                jars.add(m.group(1))
                classes += int(m.group(2))
    return jars, classes, drops


def rank(lanes):
    """lanes: {lane: [drops]} -> rows sorted by mods, then jars"""
    by = {}
    for lane, drops in lanes.items():
        for jar, kind, target, reason, inj in drops:
            r = by.setdefault((kind, method_of(target)), {"mods": set(), "jars": collections.defaultdict(set), "injectors": collections.Counter(),
                                                          "targets": collections.Counter(), "reasons": collections.Counter()})
            r["mods"].add(mod_of(jar))
            r["jars"][lane].add(jar)
            r["injectors"][inj] += 1
            r["targets"][target] += 1
            r["reasons"][reason] += 1
    return sorted(by.items(), key=lambda kv: (-len(kv[1]["mods"]), -sum(map(len, kv[1]["jars"].values())), kv[0]))


def labelled(args):
    out = collections.OrderedDict()
    for a in args:
        m = re.match(r"(1\.\d+(?:\.\d+)?)=(.+)$", a)
        out.setdefault(m.group(1) if m else "1.20.1", []).append(m.group(2) if m else a)
    return out


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("inputs", nargs="+")
    ap.add_argument("--from-report", action="store_true")
    ap.add_argument("--report", default=str(ROOT / "docs" / "wiki" / "Mixin-Dropped-Hooks.md"))
    ap.add_argument("--tsv", default=str(ROOT / "docs" / "data" / "mixin-drops.tsv"))
    ap.add_argument("--top", type=int, default=60)
    ap.add_argument("--min", type=int, default=2)
    a = ap.parse_args()
    lanes, head, skip = collections.OrderedDict(), [], engine_mods()
    for lane, given in labelled(a.inputs).items():
        texts = [pathlib.Path(p).read_text(encoding="utf-8", errors="replace") for p in (given if a.from_report else [run_survey(lane, ",".join(given).split(","))])]
        jars, classes, drops = parse("\n".join(texts), skip)
        lanes[lane] = drops
        n = collections.Counter(d[1] for d in drops)
        head.append(f"| {lane} | {len(jars)} | {classes} | {len({d[0] for d in drops})} | " + " | ".join(str(n[k]) for k in KINDS) + " |")
    rows = rank(lanes)
    L = list(lanes)
    tsv = ["\t".join(["kind", "method", "mods"] + L + ["injectors", "most frequent target", "why", "mod names"])]
    for (kind, meth), r in rows:
        if len(r["mods"]) < a.min: continue
        tsv.append("\t".join([kind, meth, str(len(r["mods"]))] + [str(len(r["jars"].get(x, ()))) for x in L]
                             + [",".join(f"{k}:{v}" for k, v in r["injectors"].most_common()), r["targets"].most_common(1)[0][0], r["reasons"].most_common(1)[0][0][:200],
                                ",".join(sorted(r["mods"])[:12])]))
    pathlib.Path(a.tsv).write_text("\n".join(tsv) + "\n", encoding="utf-8", newline="\n")
    out = ["# Mixin hooks the in-place pipeline drops", "",
           "Part of [Development](Development.md). Generated by `tools/dev/mixin_census_1201.py` from the translator's own proof of every mixin hook against the 1.21.1",
           "classes (`Mixin1201Survey`, offline; no game was run). Ranked by the number of different mods that lose a hook in a method, all overloads of a name",
           f"together. All targets of at least {a.min} mods: `docs/data/mixin-drops.tsv`. Engine mods the layer never loads (`engine-mods.tsv`) are left out.", "",
           "A line is a lead: a hook may be aimed at another mod's version of the class (OptiFine's `ModelPart.render`), or at a member that mod adds itself. Hooks that",
           "still apply to a method 1.21.1 stopped calling are not lost by this proof; `tools/dev/mixin_lost_callers_1201.py` ranks those: `docs/data/mixin-lost-callers.tsv`.", "",
           "| lane | jars with mixins | mixin classes | jars that lose a hook | " + " | ".join(KINDS) + " |", "|---" * (4 + len(KINDS)) + "|"] + head + [""]
    titles = {"method": "Methods whose hooks are dropped", "at": "Calls inside a method whose hooks are dropped (`@At` targets)",
              "class": "Classes whose whole mixin is dropped", "silent": "Hooks on a method the 1.21.1 class only inherits (dropped without a word)"}
    for kind in KINDS:
        sel = [x for x in rows if x[0][0] == kind]
        out += [f"## {titles[kind]}", "", f"{len(sel)} targets.", "", "| mods | jars (" + ", ".join(L) + ") | target | injectors | why |", "|---|---|---|---|---|"]
        for (_, meth), r in sel[: a.top]:
            why = r["reasons"].most_common(1)[0][0].replace("|", "/")[:140]
            out.append(f"| {len(r['mods'])} | {', '.join(str(len(r['jars'].get(x, ()))) for x in L)} | `{meth}` | {', '.join(k for k, _ in r['injectors'].most_common(4))} | {why} |")
        out.append("")
    pathlib.Path(a.report).write_text("\n".join(out), encoding="utf-8", newline="\n")
    print("\n".join(head) + f"\nwritten {a.report}, {a.tsv}")


if __name__ == "__main__":
    main()
