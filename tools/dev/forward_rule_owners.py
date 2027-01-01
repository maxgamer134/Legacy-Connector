#!/usr/bin/env python3
"""Which classes of the source versions have the method a name-only call redirect names: writes tools/dev/forward-rule-owners.tsv, the proof
check_forward_tables.py asks for.

usage: forward_rule_owners.py --srg <dir with mcp-<version>-srg.zip> [--jars <version>=<dir> ...] [--write]

A 'virtual' or 'special' row of forward/<version>/call-redirects.tsv without "=owner" holds for every Minecraft and Forge class with a method of that name and
descriptor (ForwardRedirects). 'getMapColor()' was meant for a block state and also caught a wood type's (TechReborn 1.9.4 failed in preInit). This script lists,
under the names and tables the loader uses, every such method of 1.8.9, 1.9.4, 1.10.2 and 1.11.2 by its SRG id: one id is one method and its overrides, two ids are
unrelated methods. 1.6.4, 1.5.2 and 1.4.7 come from the committed lists (legacy/<version>/methods.txt, hierarchy.txt). Methods Forge added have no SRG id: with
--jars the classes mods call them on are listed ("forge:").

<version>-srg.zip is de.oceanlabs.mcp:mcp:<version>:srg from maven.minecraftforge.net (never committed); MCP names come from the zips Gradle downloaded.
Columns: name, descriptor, methods ("id Class,Class; id Class"), and for a row with more than one method the hand-written note how its helper tells them apart.
Notes survive a new --write. A row that needs one and has none is better given "=owner" rows, one per class javac may name (subclasses and subinterfaces too).
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import argparse, collections, pathlib, re, sys, zipfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools/compat"))
from forward_delta import load_names, parse_class
from forward_gaps import CHAINS, FORWARD, MCP, rows

PROOF = ROOT / "tools/dev/forward-rule-owners.tsv"
LEGACY = ROOT / "loader/src/main/resources/legacyconnector/legacy"
OLD = {"1.6.4": ["1.6.4"], "1.5.2": ["1.6.4", "1.5.2"], "1.4.7": ["1.6.4", "1.5.2", "1.4.7"]}


def plain(desc):
    return desc.replace("{S}", "").replace("{O}", "")


def wanted(lines):
    """(name, descriptor) of the name-only rows among the split lines of call-redirects.tsv."""
    return {(f[2], plain(f[3])) for f in lines if len(f) >= 6 and f[0] in ("virtual", "special") and not f[1].startswith("=")}


def table(version, name):
    f = FORWARD / version / name
    return [l.split("\t") for l in f.read_text(encoding="utf-8").splitlines() if l.strip() and not l.startswith("#")] if f.exists() else []


def renamer(renames):
    def cls(c):
        seen = set()
        while c in renames and c not in seen:
            seen.add(c)
            c = renames[c]
        return c
    return cls, lambda d: re.sub(r"L([^;]+);", lambda m: "L" + cls(m.group(1)) + ";", d)


def collect(srg_dir, jars, mcp_dir):
    out = collections.defaultdict(lambda: collections.defaultdict(set))   # (name, desc) -> method id -> classes
    for v in CHAINS:
        names = {}
        for z in MCP[v] + ["39-1.12"]:
            names.update(load_names(next(mcp_dir.rglob(f"mcp_stable-{z}.zip"))))
        cls, desc = renamer({p[0]: p[1].strip() for p in rows(v, "class-renames.tsv")})
        want = wanted(rows(v, "call-redirects.tsv"))
        with zipfile.ZipFile(srg_dir / f"mcp-{v}-srg.zip") as z:
            for line in z.read("joined.srg").decode("utf-8").splitlines():
                if line.startswith("MD:"):
                    _, _, _, method, d = line.split(" ")
                    owner, n = method.rsplit("/", 1)
                    if (names.get(n, n), desc(d)) in want:
                        out[names.get(n, n), desc(d)][n].add(cls(owner))
        for folder in jars.get(v, []):
            for jar in sorted(folder.glob("*.jar")):
                try:
                    with zipfile.ZipFile(jar) as z:
                        parsed = [p for p in (parse_class(z.read(n)) for n in z.namelist() if n.endswith(".class") and not n.startswith("META-INF/")) if p]
                except Exception:
                    continue
                for p in parsed:
                    for kind, owner, n, d in p[3]:
                        if kind != "R9" and not n.startswith("func_") and owner.startswith(("net/minecraft/", "net/minecraftforge/")) and (n, desc(d)) in want:
                            out[n, desc(d)]["forge:"].add(cls(owner))
    for v, chain in OLD.items():
        cls, desc = renamer({p[0]: p[1].strip() for s in chain for p in table(s, "class-renames.tsv") if len(p) > 1})
        want = wanted(p for s in chain for p in table(s, "call-redirects.tsv"))
        supers = {}
        for line in (LEGACY / v / "hierarchy.txt").read_text(encoding="utf-8").splitlines():
            p = line.split(" ")
            supers[p[0]] = [p[1]] + ([] if p[2] == "-" else p[2].split(","))
        owners = collections.defaultdict(set)
        for line in (LEGACY / v / "methods.txt").read_text(encoding="utf-8").splitlines():
            p = line.split(" ")
            if (p[1], desc(p[2])) in want:
                owners[p[1], desc(p[2])].add(p[0])
        for k, cs in owners.items():
            for c in cs:
                up, todo = [], [c]
                while todo:
                    x = todo.pop(0)
                    if x in cs:
                        up.append(x)
                    todo += supers.get(x, [])
                out[k]["root:" + cls(up[-1]).rsplit("/", 1)[-1]].add(cls(c))
    return out


def read_proof(path=PROOF):
    """(name, descriptor) -> (methods column, note)."""
    out = {}
    for line in path.read_text(encoding="utf-8").splitlines() if path.exists() else []:
        if line.strip() and not line.startswith("#"):
            f = line.split("\t")
            out[f[0], f[1]] = (f[2] if len(f) > 2 else "", f[3].strip() if len(f) > 3 else "")
    return out


def unproven(lines, proof):
    """{(name, descriptor): why} of the name-only rows among the split lines that have no proof, or more than one method and no note."""
    out = {}
    for k in sorted(wanted(lines)):
        methods, note = proof.get(k, ("", ""))
        if not methods:
            out[k] = "no proof that only one class family has it"
        elif "; " in methods and not note:
            out[k] = "unrelated methods: " + methods
    return out


def short(classes):
    names = sorted((c.rsplit("/", 1)[-1] for c in classes))
    return ",".join(names[:6]) + (f",+{len(names) - 6}" if len(names) > 6 else "")


def merge(methods):
    """The methods column: classes a Forge row names beside an SRG id that has them are not a method of their own."""
    known = set().union(*[c for i, c in methods.items() if i != "forge:"]) if len(methods) > 1 else set()
    if "forge:" in methods and known and methods["forge:"] <= known:
        methods = {i: c for i, c in methods.items() if i != "forge:"}
    return "; ".join(f"{i} {short(c)}" for i, c in sorted(methods.items()))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--srg", type=pathlib.Path, required=True)
    ap.add_argument("--jars", action="append", default=[], metavar="VERSION=DIR")
    ap.add_argument("--mcp-dir", type=pathlib.Path, default=pathlib.Path.home() / ".gradle/caches/modules-2/files-2.1/de.oceanlabs.mcp/mcp_stable")
    ap.add_argument("--write", action="store_true")
    a = ap.parse_args()
    jars = collections.defaultdict(list)
    for j in a.jars:
        v, d = j.split("=", 1)
        jars[v].append(pathlib.Path(d))
    found, old = collect(a.srg, jars, a.mcp_dir), read_proof()
    every = sorted(set().union(*[wanted(table(p.name, "call-redirects.tsv")) for p in FORWARD.iterdir() if p.is_dir()]))
    lines, bad = [], 0
    for k in every:
        methods, note = merge(found[k]) if k in found else old.get(k, ("", ""))[0], old.get(k, ("", ""))[1]
        if not methods or "; " in methods and not note:
            bad += 1
            print(f"{'NOT FOUND' if not methods else 'AMBIGUOUS'} {k[0]} {k[1]}: {methods or 'no class of a source version has it (a method of Forge: give --jars)'}")
            continue
        lines.append("\t".join((*k, methods, note)).rstrip("\t"))
    if a.write:
        PROOF.write_text("# Proof for the name-only rows of forward/*/call-redirects.tsv, written by tools/dev/forward_rule_owners.py (see there): name, descriptor, the methods\n"
                         "# of the source versions with that name and descriptor, and for more than one method how the helper tells them apart (by hand).\n"
                         + "".join(l + "\n" for l in lines), encoding="utf-8", newline="\n")
    print(f"{len(every)} name-only rules, {bad} without proof")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
