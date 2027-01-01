#!/usr/bin/env python3
"""Generates forward stage A01 (1.16.1 to 1.16.5): loader/src/main/resources/legacyconnector/forward/1.16.1/.

1.16.2 is the release that turned biomes into data and changed the registries. Most of those changes are also 1.15.2 to 1.16.5 changes, which forward
stage A0 (forward/1.15.2/) describes already. This generator takes from A0's tables the rows whose key a 1.16.1 jar can reference and 1.16.5 does not
have: the member or class is in 1.16.1 (same descriptor) and not in 1.16.5. A row whose key both versions have is left out (its meaning in 1.16.1 is
1.16.5's), and a row whose key 1.16.1 lacks as well is 1.15's alone. It also writes the renames Mojang made between the two versions (same SRG id).

usage: gen_forward_1161.py --work <dir>     <dir> caches the downloads (Mojang client.jar + client.txt, MCPConfig, Forge universal); nothing there is committed.

Rows below the line "# --- hand" of a file are kept and win; everything above it is rewritten.
"""
import argparse, pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools" / "compat"))
import forward_delta_mojang as d  # noqa: E402

FWD = ROOT / "loader/src/main/resources/legacyconnector/forward"
OUT = FWD / "1.16.1"
FROM = FWD / "1.15.2"
LATER = ["1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1"]
HELPERS = "org/kylebeep/legacyconnector/v1_15_2/migrate/"
MARK = "# --- hand"
MC = ("net/minecraft/", "com/mojang/")
RULE_TEST = "net/minecraft/world/level/levelgen/structure/templatesystem/RuleTest"
ORE_PREDICATES = "net/minecraft/world/level/levelgen/feature/configurations/OreConfiguration$Predicates"


def rows(path):
    if not path.exists():
        return []
    out = []
    for line in path.read_text(encoding="utf-8").splitlines():
        if line.strip() and not line.startswith("#"):
            out.append(line.split("\t"))
    return out


def renames(stages, file):
    out = {}
    for stage in stages:
        m = {r[0]: r[1] for r in rows(FWD / stage / file) if len(r) > 1}
        for k, v in list(out.items()):
            if v in m:
                out[k] = m[v]
        for k, v in m.items():
            out.setdefault(k, v)
    return {k: v for k, v in out.items() if k != v}


class Versions:
    def __init__(self, work):
        self.old, self.new = d.load_api(work, "1.16.1"), d.load_api(work, "1.16.5")
        # the names a row's key is written in (after every class rename of the chain) back to the names each version has
        self.back_old = self.inverse(renames(["1.15.2"] + LATER, "mc-classes.tsv"), renames(LATER, "mc-classes.tsv"),
                                     renames(["1.15.2"] + LATER, "forge-classes.tsv"), renames(LATER, "forge-classes.tsv"))
        self.back_new = self.inverse(renames(LATER, "mc-classes.tsv"), renames(LATER, "forge-classes.tsv"))
        self.interfaces_old = d.interfaces(work, "1.16.1")

    @staticmethod
    def inverse(*maps):
        out = {}
        for m in maps:
            for k, v in m.items():
                out.setdefault(v, []).append(k)
        return out

    @staticmethod
    def candidates(api, back, name):
        out = [name] if name in api["classes"] else []
        out += [c for c in back.get(name, ()) if c in api["classes"]]
        if name.startswith("net/neoforged/neoforge/"):   # a Forge name of the time
            c = "net/minecraftforge/" + name[len("net/neoforged/neoforge/"):]
            if c in api["classes"]:
                out.append(c)
        return out

    def desc_in(self, api, back, desc):
        def one(m):
            c = self.candidates(api, back, m.group(1))
            return "L" + (c[0] if c else m.group(1)) + ";"
        return re.sub(r"L([^;]+);", one, desc)

    def has_method(self, api, back, owner, name, desc):
        full = self.desc_in(api, back, desc)
        for cand in self.candidates(api, back, owner):
            for c in d.hierarchy(api, cand):
                if (name, full) in api["methods"].get(c, ()):
                    return True
        return False

    def forced(self, owner, name):
        """Members of a type that changed its kind under one name: 1.16.1's ore filler enum is the rule tests a jar's rows of stage A0 name."""
        return owner == RULE_TEST and name in ("NATURAL_STONE", "NETHERRACK")

    def has_field(self, api, back, owner, name, desc):
        full = self.desc_in(api, back, desc) if desc and desc != "-" else None
        for cand in self.candidates(api, back, owner):
            for c in d.hierarchy(api, cand):
                if name in api["fields"].get(c, ()):
                    t = api["ftypes"].get((c, name))
                    return full is None or t is None or t == full
        return False

    def gone(self, owner, name, desc):
        """True: 1.16.1 has this member and 1.16.5 has not."""
        desc = desc.split("@")[0]
        for prefix in ("$get$", "$set$"):
            if name.startswith(prefix):
                return self.gone(owner, name[len(prefix):], desc[2:] if prefix == "$get$" else desc[1:-2])
        if desc.startswith("("):
            return self.has_method(self.old, self.back_old, owner, name, desc) and not self.has_method(self.new, self.back_new, owner, name, desc)
        desc = desc.lstrip(":")
        if self.forced(owner, name):
            return True
        return self.has_field(self.old, self.back_old, owner, name, desc) and not self.has_field(self.new, self.back_new, owner, name, desc)

    def class_gone(self, name):
        if name == ORE_PREDICATES:
            return True
        return bool(self.candidates(self.old, self.back_old, name)) and name not in self.new["classes"]


def qualify(cell):
    """A bare helper class of stage A0 (resolved in its package there) written with its package, for this stage's file."""
    return ",".join(HELPERS + p if re.match(r"^[A-Z][A-Za-z0-9]*1152(\$\w+)?(\.\w+)?(@[\d*-]*)?$", p) else p for p in cell.split(","))


def write(name, header, generated):
    path = OUT / name
    hand = ""
    if path.exists():
        text = path.read_text(encoding="utf-8")
        at = text.find("\n" + MARK + ":")   # a line of its own: the header names the mark as well
        if at >= 0:
            hand = text[at + 1:]
    hand_keys = {tuple(l.split("\t")[:3]) for l in hand.splitlines() if l and not l.startswith("#")}
    body = [r for r in generated if tuple(r[:3]) not in hand_keys]
    if not body and not hand:
        if path.exists():
            path.unlink()
        return
    text = "".join("# " + h + "\n" for h in header) + "".join("\t".join(r) + "\n" for r in body) + hand
    path.write_text(text, encoding="utf-8", newline="\n")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--work", required=True)
    a = ap.parse_args()
    v = Versions(pathlib.Path(a.work))
    OUT.mkdir(exist_ok=True)
    head = ["1.16.1 -> 1.16.5 (forward stage A01). Written by tools/gen_forward_1161.py from forward/1.15.2/ (the rows for what 1.16.2 and later changed);",
            "rows below the line \"# --- hand\" are kept."]
    counts = {}

    def member_rows(file, desc_col, key=None):
        kept = []
        for r in rows(FROM / file):
            if len(r) <= desc_col:
                continue
            owner, name, desc = key(r) if key else (r[0], r[1], r[2])
            if v.gone(owner, name, desc):
                kept.append(r[:3] + [qualify(c) for c in r[3:]])
        counts[file] = "%d of %d" % (len(kept), len(rows(FROM / file)))
        return kept

    for f in ("mc-calls.tsv", "mc-fields.tsv", "mc-bridges.tsv", "mc-defaults.tsv", "mc-overrides.tsv"):
        write(f, head, member_rows(f, 2))

    members = member_rows("mc-members.tsv", 2)

    def split(r):
        at = r[1].find("(")
        return (r[0], r[1][:at], r[1][at:]) if at >= 0 else (r[0], r[1], ":")

    forge_members = [r for r in rows(FROM / "forge-members.tsv") if v.gone(*split(r))]
    write("forge-members.tsv", head, [r[:2] + [qualify(c) for c in r[2:]] for r in forge_members])
    counts["forge-members.tsv"] = "%d of %d" % (len(forge_members), len(rows(FROM / "forge-members.tsv")))

    for file in ("mc-classes.tsv", "forge-classes.tsv"):
        kept = [r for r in rows(FROM / file) if v.class_gone(r[0])]
        if file == "mc-classes.tsv":
            # classes 1.16.1 has and 1.16.5 has under the same simple name elsewhere
            simple = {}
            for c in v.new["classes"]:
                simple.setdefault(c.rsplit("/", 1)[-1], []).append(c)
            known = {r[0] for r in kept} | {r[0] for r in rows(FWD / "1.16.5" / file)}
            for c in sorted(v.old["classes"]):
                if c.startswith(MC) and c not in v.new["classes"] and c not in known and "$" not in c:
                    cand = simple.get(c.rsplit("/", 1)[-1], [])
                    if len(cand) == 1:
                        kept.append([c, cand[0], "gen"])
        counts[file] = "%d" % len(kept)
        write(file, head, kept)

    # Mojang renames between the two versions: one SRG id, one signature, two names
    classmap = renames(["1.16.1"] + LATER, "mc-classes.tsv")
    have = {(r[0], r[1], r[2]) for r in members}
    old_by_id = v.old["srg_method"]
    new_by_id = v.new["srg_method"]
    owners = {}
    for c, ms in v.old["methods"].items():
        for m in ms:
            owners.setdefault(m, []).append(c)
    renamed = 0
    for sid, (name, desc) in sorted(old_by_id.items()):
        other = new_by_id.get(sid)
        if not other or other[0] == name or other[1] != desc or name.startswith("lambda$"):
            continue
        for c in owners.get((name, desc), ()):
            host = classmap.get(c, c)
            key = (host, name, d.map_desc(desc, classmap))
            if key not in have and v.gone(*key):
                members.append(list(key) + [other[0], "gen"])
                have.add(key)
                renamed += 1
    counts["mc-members.tsv"] = "%s, %d renames by id" % (counts.get("mc-members.tsv"), renamed)
    write("mc-members.tsv", head, members)

    # stand-ins and the class/interface lists: the stand-ins' own facts, whichever rows name them
    supers = rows(FROM / "stand-in-supers.tsv")
    write("stand-in-supers.tsv", head, supers)
    faces = []
    for r in rows(FROM / "mc-interfaces.txt"):
        if any(c in v.interfaces_old for c in v.candidates(v.old, v.back_old, r[0])):
            faces.append(r)
    write("mc-interfaces.txt", head, faces)
    unfaces = []
    for r in rows(FROM / "mc-uninterfaces.txt"):
        if any(c not in v.interfaces_old for c in v.candidates(v.old, v.back_old, r[0])):
            unfaces.append(r)
    write("mc-uninterfaces.txt", head, unfaces)
    for f in ("lib-calls.tsv", "lib-bridges.tsv", "lib-lambdas.tsv", "forge-call-rewrites.tsv"):
        write(f, head, [[qualify(c) for c in r] for r in rows(FROM / f)])
    for k, n in sorted(counts.items()):
        print(k, n)


if __name__ == "__main__":
    main()
