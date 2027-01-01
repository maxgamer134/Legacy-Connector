"""Compares two translation caches of the same mod set (translation-changes.sh).

usage: translation_compare.py <cache> <fresh cache> <report> [<file of names that vary>]

Every file has to be the same in both, byte for byte, but for what says when or in which order it was made:
 - "translatedAt" in a jar's provenance.json, and the times of the zip entries;
 - the hash in the names of the generated API jar and of the jars split packages go into (made from file times and the runtime classes read);
 - the order of the hooks a coremod puts at one place of a Minecraft class in coremod-hooks-*.txt (one of them
   inserts two independent hooks now in one order, now in the other): the same hooks have to be there;
 - the "set" line of a .deps.txt, and runtime-reads.txt, which may name more classes than a fresh start read.
With the fourth argument absent every difference counts. A name in that file is one two fresh translations of the same set differ in as well (a coremod
that lists methods in the order the JVM gives them); it is counted apart, never silently.
"""
import os, re, sys, zipfile

HASHED = re.compile(r"^(legacyconnector-synth-.*|shared-apis|.*-split)-[0-9a-f]{16}(\..*)$")
OLD = re.compile(r"^coremod-(api|hooks|structure|swaps)-.*\.(jar|txt)$")  # stay when the last coremod is gone; only the lists of versions with a coremod are read


def anyhash(name):
    """The name without the hash of a jar's contents: a jar the step changed has another one."""
    return re.sub(r"-[0-9a-f]{16}(?=\.jar)", "", name)


def files(root):
    out = {}
    for d, _, names in os.walk(root):
        for n in names:
            f = os.path.relpath(os.path.join(d, n), root).replace("\\", "/")
            m = HASHED.match(f)
            out.setdefault(m[1] + "-*" + m[2] if m else f, []).append(os.path.join(d, n))
    return out


def parts(f, name):
    """{part: bytes}, a jar by its entries (and their order), any other file as one part."""
    if f.endswith(".jar"):
        with zipfile.ZipFile(f) as z:
            out = {"!" + e: z.read(e) for e in z.namelist()}
            out["(order)"] = "\n".join(z.namelist()).encode()
        p = "!META-INF/legacyconnector/provenance.json"
        if p in out: out[p] = re.sub(rb'"translatedAt": "[^"]*"', b"", out[p])
        return out
    data = open(f, "rb").read()
    if name.endswith(".deps.txt"): data = b"\n".join(l for l in data.split(b"\n") if not l.startswith(b"set\t"))
    if name.startswith("coremod-hooks-"): data = b"\n".join(sorted(re.sub(rb"@\d+(?=\t)", b"", l) for l in data.split(b"\n")))
    return {"": data}


def main(kept, anew, report, varying=None):
    varies = {anyhash(l) for l in open(varying, encoding="utf-8").read().splitlines()} if varying else set()
    a, b = files(kept), files(anew)
    same, other, known = 0, [], []
    for name in sorted(set(a) | set(b)):
        if name not in a: other.append(name + " (missing)"); continue
        if name not in b:
            if not OLD.match(name): other.append(name + " (left behind)")
            continue
        if name == "runtime-reads.txt":
            more = set(open(b[name][0], encoding="utf-8").read().split()) - set(open(a[name][0], encoding="utf-8").read().split())
            if more: other.append(name + " lacks " + str(sorted(more)[:3]))
            else: same += 1
            continue
        fresh = [parts(f, name) for f in b[name]]
        for f in a[name]:
            mine = parts(f, name)
            diff = min(([k for k in sorted(set(mine) | set(o)) if mine.get(k) != o.get(k)] for o in fresh), key=len)
            if not diff: same += 1
            for k in diff: (known if anyhash(name + k) in varies else other).append(name + k)
    with open(report, "w", encoding="utf-8", newline="\n") as r: r.write("".join(o + "\n" for o in other))
    print("CHANGES compared: %d file(s) the same, %d difference(s), %d that differ between two fresh translations too" % (same, len(other), len(known)))
    for o in other[:15]: print("   ", o[:300])
    return 1 if other else 0


if __name__ == "__main__":
    sys.exit(main(*sys.argv[1:]))
