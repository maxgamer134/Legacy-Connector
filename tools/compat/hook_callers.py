#!/usr/bin/env python3
"""Which hooks of the old game do mods override, and from which classes of the layer is each called? For hooks that are called on one of several paths only.

usage: hook_callers.py <version> <jar-dir>... --names <folder with methods.csv> --index <dir with shim-index.txt and shim-liveness.txt> --runtime <runtime.jar or classes folder>
                       [--prefix legacyconnector/v1_7_10/] [--min 5] [--tsv out.tsv]

One line per overridden shim method: jars that override it, the classes that name it in a call, those of the shim last and marked with a dash. 'uncalled' in
forward_gaps.py finds the hooks nothing calls; this list is for reading: compare the callers with the places the old game called the hook from.
Jars are read as data only.
"""
import argparse, collections, pathlib, re, sys, zipfile
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from forward_delta import load_names, parse_class
from forward_gaps import load_index

OURS = ("net/minecraft/", "net/minecraftforge/", "cpw/mods/fml/")


def class_files(path):
    p = pathlib.Path(path)
    if p.is_dir():
        for f in p.rglob("*.class"):
            yield f.read_bytes()
    else:
        with zipfile.ZipFile(p) as z:
            for n in z.namelist():
                if n.endswith(".class") and not n.startswith("META-INF/"):
                    yield z.read(n)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("version")
    ap.add_argument("jar_dirs", nargs="+")
    ap.add_argument("--names", required=True)
    ap.add_argument("--index", required=True)
    ap.add_argument("--runtime", required=True)
    ap.add_argument("--prefix", default="legacyconnector/v1_7_10/")
    ap.add_argument("--min", type=int, default=5)
    ap.add_argument("--tsv")
    a = ap.parse_args()
    names = {}
    for line in (pathlib.Path(a.names) / "methods.csv").read_text(encoding="utf-8").splitlines()[1:]:
        p = line.split(",")
        names[p[0]] = p[1]
    supers, methods, _, _, _ = load_index(pathlib.Path(a.index)) if a.version == "1.12.2" else index(pathlib.Path(a.index), a.prefix)

    def chain(c):
        out, todo = [], [c]
        while todo:
            x = todo.pop(0)
            if x not in out:
                out.append(x)
                todo += supers.get(x, [])
        return out

    def top(c, key):
        """The highest class that declares the hook: calls name any class on the way."""
        found = [h for h in chain(c) if key in methods.get(h, ())]
        return found[-1] if found else None

    callers = collections.defaultdict(set)
    for data in class_files(a.runtime):
        p = parse_class(data)
        if not p:
            continue
        this = p[0].split("$")[0]
        for kind, owner, name, dsc in p[3]:
            if kind == "R9" or not owner.startswith(a.prefix):
                continue
            key = (name, dsc.replace(a.prefix, ""))
            t = top(owner[len(a.prefix):], key)
            if t:
                callers[(t,) + key].add(this)
    uses = collections.defaultdict(set)
    for d in a.jar_dirs:
        for jar in sorted(pathlib.Path(d).glob("*.jar")) + sorted(pathlib.Path(d).glob("*.zip")):
            try:
                own = {p[0]: p for p in map(parse_class, class_files(jar)) if p}
            except Exception:
                continue
            for this, sup, ifs, _, declared in own.values():
                bases, x, guard = [], this, set()
                while x in own and x not in guard:
                    guard.add(x)
                    bases += [i for i in own[x][2] if i.startswith(OURS)]
                    x = own[x][1]
                if x and x.startswith(OURS):
                    bases.insert(0, x)
                for name, dsc, acc in declared:
                    if name.startswith("<") or acc & 0xA:
                        continue
                    key = (names.get(name, name), dsc)
                    for b in bases:
                        t = top(b, key)
                        if t:
                            uses[(t,) + key].add(jar.name)
                            break
    lines = []
    for k, jars in sorted(uses.items(), key=lambda e: -len(e[1])):
        if len(jars) < a.min:
            continue
        who = callers.get(k, set())
        layer = sorted(w.split("/")[-1] for w in who if not w.startswith("legacyconnector/"))
        shim = sorted("-" + w.split("/")[-1] for w in who if w.startswith("legacyconnector/"))
        lines.append("\t".join((str(len(jars)), k[0].split("/")[-1] + "." + k[1] + k[2], " ".join(layer + shim) or "NONE")))
    out = "\n".join(lines) + "\n"
    if a.tsv:
        pathlib.Path(a.tsv).write_text(out, encoding="utf-8")
    else:
        print(out)


def index(folder, prefix):
    """load_index for another shim than 1.12.2's."""
    import forward_gaps
    forward_gaps.SHIM = prefix
    return load_index(folder)


if __name__ == "__main__":
    main()
