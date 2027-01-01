#!/usr/bin/env python3
"""A world that a released jar saves, opened again by that release and by a newer jar.

    MINECRAFT_EULA=true python3 tools/dev/verify/old_saves.py --suite old-saves-1710 --old <released jar> --new <newer jar> --work <folder>

A NeoForge server with the released jar places one of every block the old mods register, lays one of every item into chests and summons one of
every entity, by commands on its console only. Time stands still in the world, so nothing changes by itself. What the release finds again after
a second start is the measure; what the newer jar then lacks is listed: gone, or under another name. <work>/world.zip is the saved world.
"""
import argparse
import gzip
import hashlib
import json
import os
import re
import shutil
import struct
import subprocess
import sys
import time
import urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import suite_jars  # noqa: E402

NOT_OLD = {"minecraft", "neoforge", "forge", "c", "curios", "legacyconnector", "terrablender"}
KINDS = ("block", "item", "entity_type")
SIDE = 64  # places in a row: four in a chunk, three blocks apart, over the 256 blocks that one /forceload takes
NAME = re.compile(r"\b([a-z0-9_.-]+:[a-z0-9_./-]+)\b")


def place(n, y):
    """Two blocks or more from every chunk border: releases up to 0.6.3 wait forever at a start for the chunk beside a tile that changes in its load event."""
    row, col = n // SIDE % SIDE, n % SIDE
    return col // 4 * 16 + col % 4 * 3 + 2, y + n // (SIDE * SIDE) * 5, row // 4 * 16 + row % 4 * 3 + 2


class Server:
    def __init__(self, folder, java, args, log, seconds=900):
        self.folder, self.java, self.log, self.marks = folder, java, log, 0
        self.out = open(log, "wb")
        # a question about content that is gone is answered with yes, as a server's owner would after reading it
        self.p = subprocess.Popen([java, "-Xmx6G", "-Dfml.queryResult=confirm", "@" + args, "nogui"], cwd=folder, stdin=subprocess.PIPE,
                                  stdout=self.out, stderr=subprocess.STDOUT)
        try:
            self.until(r"Done \([0-9.,]+s\)! For help", seconds, "start")
        except RuntimeError:
            self.kill()
            raise

    def text(self, begin=0):
        with open(self.log, "rb") as f:
            f.seek(begin)
            return f.read().decode("utf-8", "replace")

    def until(self, pattern, seconds, what, begin=0):
        end = time.time() + seconds
        while time.time() < end:
            gone = self.p.poll() is not None
            text = self.text(begin)
            if re.search(pattern, text):
                return text
            if gone:
                raise RuntimeError("the server ended during: " + what)
            time.sleep(0.5)
        stack = subprocess.run([re.sub(r"java$", "jstack", self.java), "-l", str(self.p.pid)], capture_output=True, text=True).stdout
        with open(self.log + ".threads.txt", "w", encoding="utf-8") as f:
            f.write(stack)
        raise RuntimeError("no answer in %d s: %s" % (seconds, what))

    def run(self, commands, seconds=900, what="commands"):
        """Runs the commands and returns what the server printed meanwhile."""
        begin = os.path.getsize(self.log)
        for i in range(0, len(commands), 500):
            self.marks += 1
            part = commands[i:i + 500] + ["say LCS-END-%d-" % self.marks]
            self.p.stdin.write(("\n".join(part) + "\n").encode())
            self.p.stdin.flush()
            self.until(r"LCS-END-%d-" % self.marks, seconds, "%s, from: %s" % (what, part[0]), begin)
        return self.text(begin)

    def passed(self, tests, what):
        """The numbers of the tests (texts after /execute) that hold. Only what the server says counts: the error about a name it does not know repeats the command."""
        return {int(n) for n in re.findall(r"\[Server\] LCS-YES-(\d+)-", self.run(["execute %s run say LCS-YES-%d-" % (t, n) for n, t in tests], what=what))}

    def names(self):
        out = {}
        self.run(["neoforge dump registry minecraft:" + k for k in KINDS], what="registry lists")
        for k in KINDS:
            found = [os.path.join(d, f) for d, _, fs in os.walk(os.path.join(self.folder, "dumps")) for f in fs if f.startswith(k + ".")]
            if len(found) != 1:
                raise RuntimeError("list of %s: %s" % (k, found))
            with open(found[0], encoding="utf-8") as f:
                out[k] = [m.group(1) for m in map(NAME.search, f) if m]
        return out

    def ready(self):
        """Waits for the land and checks that time stands still."""
        corners = [(0, "if loaded 1 100 1"), (1, "if loaded 250 100 250"), (2, "if loaded 1 100 250"), (3, "if loaded 250 100 1")]
        for _ in range(120):
            if len(self.passed(corners, "land")) == 4:
                break
            time.sleep(1)
        else:
            raise RuntimeError("the land was not loaded")
        time.sleep(5)  # entities of a chunk are read after its blocks
        if not re.search(r"frozen", self.run(["tick query"], what="tick query")):
            raise RuntimeError("time does not stand still")

    def stop(self):
        self.run(["save-all flush"], what="save")
        self.p.stdin.write(b"stop\n")
        self.p.stdin.flush()
        if self.p.wait(timeout=300) != 0:
            raise RuntimeError("the server ended with %d" % self.p.returncode)
        self.out.close()

    def kill(self):
        if self.p.poll() is None:
            self.p.kill()
            self.p.wait()
        self.out.close()


def install(work, java, neo):
    server = os.path.join(work, "server")
    os.makedirs(server)
    url = "https://maven.neoforged.net/releases/net/neoforged/neoforge/%s/neoforge-%s-installer.jar" % (neo, neo)
    jar = os.path.join(work, "installer.jar")
    with urllib.request.urlopen(url, timeout=180) as r, open(jar, "wb") as f:
        shutil.copyfileobj(r, f)
    with urllib.request.urlopen(url + ".sha256", timeout=60) as r, open(jar, "rb") as f:
        if r.read().decode().strip() != hashlib.sha256(f.read()).hexdigest():
            raise RuntimeError("the installer does not match its published checksum")
    subprocess.run([java, "-jar", jar, "--installServer", server], check=True, stdout=subprocess.DEVNULL, cwd=work)
    with open(os.path.join(server, "eula.txt"), "w") as f:
        f.write("eula=true\n")
    with open(os.path.join(server, "server.properties"), "w") as f:
        f.write("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nlevel-type=minecraft:flat\ngenerate-structures=false\nview-distance=3\n"
                "simulation-distance=3\nmax-tick-time=-1\nfunction-permission-level=4\nspawn-protection=0\ndifficulty=easy\nspawn-monsters=false\n"
                "spawn-animals=false\nspawn-npcs=false\n")
    return server, "libraries/net/neoforged/neoforge/%s/unix_args.txt" % neo


def use_jar(server, jar):
    mods = os.path.join(server, "mods")
    for f in os.listdir(mods):
        if f.startswith("legacyconnector-"):
            os.remove(os.path.join(mods, f))
    shutil.copy(jar, mods)


def freeze_at_start(world):
    """A data pack whose load function stops the time before the first tick of a world that is opened again."""
    for path, text in (("pack.mcmeta", '{"pack":{"pack_format":48,"description":"time stands still"}}'),
                       ("data/minecraft/tags/function/load.json", '{"values":["lcs:still"]}'),
                       ("data/lcs/function/still.mcfunction", "tick freeze\n")):
        path = os.path.join(world, "datapacks", "still", path)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w") as f:
            f.write(text)


def tests(made):
    """{kind: [(number, test that the thing is there under its name)]}."""
    out = {"block": [], "item": [], "entity_type": []}
    for n, name in enumerate(made["block"]):
        out["block"].append((n, "if block %d %d %d %s" % (place(n, 100) + (name,))))
    for n, name in enumerate(made["item"]):
        out["item"].append((n, "if items block %d %d %d container.%d %s" % (place(n // 27, 80) + (n % 27, name))))
    for n, name in enumerate(made["entity_type"]):
        out["entity_type"].append((n, "if entity @e[tag=lcs%d,type=%s]" % (n, name)))
    return out


def something(kind, n):
    """Test that anything at all is in the place."""
    if kind == "block":
        return "unless block %d %d %d minecraft:air" % place(n, 100)
    if kind == "item":
        return "if items block %d %d %d container.%d *" % (place(n // 27, 80) + (n % 27,))
    return "if entity @e[tag=lcs%d]" % n


def make(s, made):
    s.run(["tick freeze", "gamerule doMobSpawning false", "gamerule randomTickSpeed 0", "gamerule doTileDrops false", "gamerule doDaylightCycle false",
           "gamerule doWeatherCycle false", "gamerule mobGriefing false", "forceload add 0 0 255 255"], what="rules")
    s.ready()
    s.run(["fill 0 %d %d 255 %d %d minecraft:stone" % (y, z, y, z + 127) for y in (99, 104) for z in (0, 128)]
          + ["setblock %d %d %d minecraft:chest" % place(n, 80) for n in range(len(made["item"]) // 27 + 1)], what="ground")
    s.run(["setblock %d %d %d %s" % (place(n, 100) + (name,)) for n, name in enumerate(made["block"])], what="blocks")
    s.run(["item replace block %d %d %d container.%d with %s" % (place(n // 27, 80) + (n % 27, name)) for n, name in enumerate(made["item"])], what="items")
    s.run(["save-all flush"], what="save")


def summon(s, made, restart, say):
    """One of every entity. One that ends the old release itself is named and left out: no world of that release can hold it."""
    skip = set()
    while True:
        try:
            s.run(["kill @e[type=!minecraft:player]"]
                  + [c for n, name in enumerate(made["entity_type"]) if n not in skip for c in (
                      "say LCS-SUM-%d-" % n,
                      "summon %s %d %d %d {Tags:[\"lcs%d\"],NoAI:1b,Invulnerable:1b,PersistenceRequired:1b,NoGravity:1b}" % ((name,) + place(n, 130) + (n,)))],
                  what="entities")
            return s
        except RuntimeError:
            last = re.findall(r"\[Server\] LCS-SUM-(\d+)-", s.text())
            if s.p.poll() is None or not last or len(skip) >= 20:
                raise
            skip.add(int(last[-1]))
            say("the release itself ends when this is summoned, left out: " + made["entity_type"][int(last[-1])])
            s = restart(len(skip))
            s.ready()


def look(s, made):
    s.ready()
    return {k: s.passed(t, k) for k, t in tests(made).items()}


def own_names(folder):
    """{id: (mod, number form)} and back, of the renamed subtypes a start wrote down in names.txt."""
    with open(os.path.join(folder, "names.txt"), encoding="utf-8") as f:
        lines = f.read().split("\n")
    rows = [re.split(r" {2,}", l.strip()) for l in lines[lines.index(next(l for l in lines if l.startswith("[block-item]"))) + 1:]]
    of = {c[2]: (c[0], c[1]) for c in rows if len(c) == 4 and ":" in c[2]}
    return of, {v: k for k, v in of.items()}


def expected(made, then, now):
    """What each name of the release is called in this start: the name of the same subtype of the same mod."""
    def today(name):
        form = re.match(r"(.*?)((?:_deepslate)?)$", name)
        kind = then[0].get(form.group(1))
        return now[1].get(kind, ":".join(kind)) + form.group(2) if kind else name
    return {k: [today(n) for n in v] if k != "entity_type" else v for k, v in made.items()}


def nbt(data):
    """A level.dat as dictionaries and lists."""
    at = 0

    def number(form):
        nonlocal at
        value = struct.unpack_from(">" + form, data, at)[0]
        at += struct.calcsize(">" + form)
        return value

    def text():
        nonlocal at
        n = number("H")
        at += n
        return data[at - n:at].decode("utf-8", "replace")

    def value(kind):
        nonlocal at
        if kind <= 6:
            return number("bhiqfd"[kind - 1])
        if kind == 7:
            n = number("i")
            at += n
            return None
        if kind == 8:
            return text()
        if kind == 9:
            of = number("b")
            return [value(of) for _ in range(number("i"))]
        if kind == 10:
            out = {}
            while True:
                of = number("b")
                if of == 0:
                    return out
                name = text()
                out[name] = value(of)
        return [number("i" if kind == 11 else "q") for _ in range(number("i"))]
    number("b")
    text()
    return value(10)


def meanings(level):
    """{kind: {name: {(the mod's own name, subtype)}}} as level.dat says it."""
    with gzip.open(level, "rb") as f:
        versions = nbt(f.read()).get("legacyconnector_names", {}).get("names", {})
    out = {"block": {}, "item": {}}
    for version, kinds in versions.items():
        for k in out:
            for r in kinds.get(k, []):
                out[k].setdefault(r["K"], set()).add((version, r.get("N") or r["K"], r.get("M", 0)))
    return out


def called(made, then, now):
    """What each name has to be called in this start: a name of the same subtype of the same mod, by the lists in level.dat before and after."""
    out = dict(made)
    for k in ("block", "item"):
        names = {}
        for name, things in now[k].items():
            for t in things:
                names.setdefault(t, []).append(name)

        def today(name):
            form = "_deepslate" if name.endswith("_deepslate") else ""
            stem = name[:len(name) - len(form)]
            things = then[k].get(stem, set())
            have = names.get(next(iter(things)), []) if len(things) == 1 else []
            return name if not have or stem in have else have[0] + form
        out[k] = [today(n) for n in made[k]]
    return out


def other_names(text):
    """The names of another game folder: in up to 40 pairs of subtypes of one mod each has the other's name."""
    lines = text.split("\n")
    rows = [i for i, l in enumerate(lines) if l and l[0] != "#" and len(l.split("\t")) == 3]
    step, pairs = max(2, len(rows) // 40), 0
    for at in range(0, len(rows) - 1, step):
        a, b = lines[rows[at]].split("\t"), lines[rows[at + 1]].split("\t")
        if a[0] == b[0] and a[2] != b[2]:
            lines[rows[at]], lines[rows[at + 1]] = "\t".join(a[:2] + b[2:]), "\t".join(b[:2] + a[2:])
            pairs += 1
    return "\n".join(lines), pairs


STATES = [("meta", [str(i) for i in range(16)]), ("axis", ["x", "z"])]


def near(old, name):
    """How much of its words a new name shares with an old one."""
    a, b = (set(re.split(r"[:._/-]+", x)) for x in (old, name))
    return len(a & b) / max(1, len(a | b))


def main():
    p = argparse.ArgumentParser()
    for o in ("suite", "old", "new", "work"):
        p.add_argument("--" + o, required=True)
    p.add_argument("--without", default="", help="a control: the new jar starts without the mod jars of this name, whose content must then be reported as lost")
    p.add_argument("--names", default="own", choices=["own", "none", "other", "folder"], help="config/legacyconnector of the newer jar's start: the release's own, none, or with names exchanged")
    p.add_argument("--folder", help="with --names folder: a config/legacyconnector of another build")
    p.add_argument("--between", help="a jar that opens the release's world before the newer one, reads three quarters of it and saves it")
    a = p.parse_args()
    if os.environ.get("MINECRAFT_EULA") != "true":
        sys.exit("Read https://aka.ms/MinecraftEULA and set MINECRAFT_EULA=true if you accept it.")
    work = os.path.abspath(a.work)
    shutil.rmtree(work, ignore_errors=True)
    os.makedirs(os.path.join(work, "report"))
    java = os.path.join(os.environ["JAVA_HOME"], "bin", "java") if "JAVA_HOME" in os.environ else "java"
    with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "..", "gradle.properties")) as f:
        neo = re.search(r"^neo_version=(\S+)", f.read(), re.M).group(1)
    server, args = install(work, java, neo)
    mods, world, saved = os.path.join(server, "mods"), os.path.join(server, "world"), os.path.join(work, "world")
    os.makedirs(mods)
    with open(os.path.join(suite_jars.JARS, "old-saves", a.suite + ".json"), encoding="utf-8") as f:
        doc = json.load(f)
    bad = suite_jars.bad_entries(a.suite, doc)
    if bad:
        raise SystemExit("; ".join(bad))
    for version, path in suite_jars.download(doc, os.path.join(work, "jars")):
        to = mods if version == "." else os.path.join(mods, version)
        os.makedirs(to, exist_ok=True)
        shutil.copy(path, to)
    report, lost = [], 0
    say = lambda line: (print(line, flush=True), report.append(line))  # noqa: E731
    log = lambda n: os.path.join(work, "report", n + ".log")  # noqa: E731
    s = None
    try:
        use_jar(server, a.old)
        s = Server(server, java, args, log("1-saved-by-the-release"))
        names = s.names()
        made = {k: [n for n in names[k] if n.split(":")[0] not in NOT_OLD] for k in KINDS}
        say("%s, %s: %s" % (a.suite, os.path.basename(a.old), ", ".join("%d %s" % (len(v), k) for k, v in made.items())))
        say("names of: " + " ".join(sorted({n.split(":")[0] for n in made["block"] + made["item"]})))
        if not made["block"] or not made["item"]:
            raise RuntimeError("no old mod registered anything")
        make(s, made)

        def restart(n):
            freeze_at_start(world)
            return Server(server, java, args, log("1-saved-by-the-release-%d" % n))
        s = summon(s, made, restart, say)
        first = look(s, made)
        s.stop()
        freeze_at_start(world)  # the game takes up a pack it finds in the folder by itself
        shutil.copytree(world, saved)
        with open(os.path.join(saved, "lcs-made.tsv"), "w", encoding="utf-8") as f:
            f.writelines("%s\t%d\t%s\n" % (k, n, name) for k in KINDS for n, name in enumerate(made[k]) if n in first[k])
        # the names this game has learned stand beside the configs, not in the world: a player who updates keeps them
        shutil.copytree(os.path.join(server, "config", "legacyconnector"), os.path.join(saved, "config-own"))
        shutil.make_archive(os.path.join(work, "world"), "zip", saved)

        try:
            s = Server(server, java, args, log("2-opened-by-the-release"), 420)
            again = look(s, made)
            s.stop()
        except RuntimeError as e:  # the newer jar must open it all the same; what was seen before the save is the measure then
            say("THE RELEASE DOES NOT OPEN ITS OWN WORLD AGAIN: %s; measured by what it saw before the save" % e)
            s.kill()
            again = first

        shutil.rmtree(world)
        shutil.copytree(saved, world)
        first_meant = meanings(os.path.join(saved, "level.dat"))
        if a.between:
            use_jar(server, a.between)
            os.remove(os.path.join(world, "data", "chunks.dat"))  # the land it keeps loaded: the last quarter is not read
            s = Server(server, java, args, log("2b-opened-by-the-build-between"))
            s.run(["forceload add 0 0 191 255"], what="land")
            for _ in range(120):
                if len(s.passed([(0, "if loaded 1 100 1"), (1, "if loaded 190 100 250")], "land")) == 2:
                    break
                time.sleep(1)
            time.sleep(5)
            out = s.passed([(0, "if loaded 250 100 1"), (1, "if loaded 250 100 250")], "the last quarter")
            say("between: " + os.path.basename(a.between) + (", reads three quarters" if not out else ", READ ALL"))
            s.run(["setblock %d 90 %d minecraft:stone" % (x + 1, z + 1) for x in range(0, 192, 16) for z in range(0, 256, 16)], what="every chunk it read is written")
            s.stop()
        meant = meanings(os.path.join(world, "level.dat"))
        for k in ("block", "item"):
            lost_before = [(n, sorted(first_meant[k][n]), sorted(meant[k].get(n, ()))) for n in made[k] if n in first_meant[k] and n in meant[k] and first_meant[k][n] != meant[k][n]]
            if a.between:
                say("%s: %d names mean another thing since the build between%s" % (k, len(lost_before), "".join("; %s was %s, is %s" % x for x in lost_before)))
        use_jar(server, a.new)
        if a.without:
            out = [os.path.join(d, x) for d, _, fs in os.walk(mods) for x in fs if a.without.lower() in x.lower()]
            if not out:
                raise RuntimeError("no jar is called " + a.without)
            for x in out:
                os.remove(x)
            say("CONTROL, opened without " + ", ".join(os.path.basename(x) for x in out))
        names_of, release_names = os.path.join(server, "config", "legacyconnector"), os.path.join(saved, "config-own")
        if not (a.between and a.names == "own"):  # the folder as the build between left it
            os.rename(names_of, names_of + "-of-the-release")
        if a.between and a.names == "own":
            pass
        elif a.names == "own":
            shutil.copytree(release_names, names_of)
        elif a.names == "other":
            with open(os.path.join(release_names, "learned-names.txt"), encoding="utf-8") as f:
                text, pairs = other_names(f.read())
            os.makedirs(names_of)
            with open(os.path.join(names_of, "learned-names.txt"), "w", encoding="utf-8") as f:
                f.write(text)
            say("%d pairs of names exchanged" % pairs)
        elif a.names == "folder":
            shutil.copytree(a.folder, names_of)
        say("names beside the configs: " + a.names)
        s = Server(server, java, args, log("3-opened-by-the-new-jar"))
        s.run(["forceload add 0 0 255 255"], what="land")
        s.ready()
        s.run(["save-all flush"], what="save")
        mean = meanings(os.path.join(world, "level.dat"))
        say("names that stood for two things, not judged: " + (", ".join(sorted(n for n, t in meant["item"].items() if len(t) > 1)) or "none"))
        called_now = called(made, meant, mean)
        for k in ("block", "item"):
            moved = [(n, c) for n, c in zip(made[k], called_now[k]) if n != c]
            say("%s: %d have another name in this start, %d of these names are something else's now%s" % (
                k, len(moved), len({n for n, _ in moved} & set(called_now[k])), "".join("; %s is %s" % m for m in moved[:12])))
        now = look(s, called_now)
        shutil.rmtree(os.path.join(server, "dumps"))
        new = s.names()
        for k in KINDS:
            gone = sorted((first[k] & again[k]) - now[k])
            there = s.passed([(n, something(k, n)) for n in gone], k + " that are something else")
            added = [n for n in new[k] if n not in set(names[k])]
            found = {}
            if k != "entity_type":
                ask, who = [], []
                for n in there:
                    for c in sorted(added, key=lambda c: -near(made[k][n], c))[:40]:
                        ask.append((len(who), tests({"block": [], "item": [], "entity_type": [], k: [""] * n + [c]})[k][n][1]))
                        who.append((n, c))
                found = {who[i][0]: who[i][1] for i in s.passed(ask, k + " under another name")}
            say("%s: %d made, %d found again by the release itself, of these %d by the new jar; %d under another name, %d as something else, %d LOST" % (
                k, len(first[k]), len(first[k] & again[k]), len(first[k] & again[k] & now[k]), len(found), len(there) - len(found), len(gone) - len(there)))
            lost += len(gone) - len(found)
            for n in gone:
                say("  %s %s %s" % ("renamed" if n in found else "OTHER" if n in there else "LOST", made[k][n],
                                    "-> " + found[n] if n in found else "(its name %s)" % ("is still registered" if made[k][n] in new[k] else "is gone")))
            # a name that is known only as the old one of something: what stands there, and in which state
            for n in sorted(now[k] - {i for i, name in enumerate(made[k]) if name in set(new[k])}) if k != "entity_type" else ():
                stem = re.sub(r"_deepslate(_\d+)?$", "", made[k][n])
                if k == "item" and "_deepslate" not in made[k][n]:
                    continue
                whole = [c for c in new[k] if c.split(":")[0] == stem.split(":")[0]]
                at = s.passed([(i, tests({"block": [], "item": [], "entity_type": [], k: [""] * n + [c]})[k][n][1]) for i, c in enumerate(whole)], "what stands there")
                like = [whole[i] for i in sorted(at)] + [c for c in new[k] if c.startswith("minecraft:") and near(stem, c) > 0]
                ask = [(c, c) for c in like] + [("%s[%s=%s]" % (c, p, v), c) for c in like if k == "block" for p, vs in STATES for v in vs]
                hits = s.passed([(i, tests({"block": [], "item": [], "entity_type": [], k: [""] * n + [q]})[k][n][1]) for i, (q, _) in enumerate(ask)], "what stands there")
                say("  NOW %s %s is %s" % (k, made[k][n], ", ".join(ask[i][0] for i in sorted(hits)) or "not among %d asked" % len(ask)))
            new_only = sorted((first[k] & now[k]) - again[k])
            if new_only:
                say("  only the new jar finds again: %d, such as %s" % (len(new_only), ", ".join(made[k][n] for n in new_only[:5])))
        s.stop()
        said = [l.split("]: ", 1)[-1][:400] for l in s.text().split("\n") if "something else's today" in l or "have another name now" in l]
        say("said about names: " + (" | ".join(said) or "nothing"))
        first_time = s
        s = Server(server, java, args, log("4-opened-again-by-the-new-jar"))
        s.ready()
        s.run(["save-all flush"], what="save")
        once_more = look(s, called(made, meant, meanings(os.path.join(world, "level.dat"))))
        for n in ("tconstruct:slime", "immersiveengineering:stone_device"):  # the two that changed hands between 0.6.3 and the nightly
            if n in made["item"]:
                i = made["item"].index(n)
                there = s.passed([(j, tests({"block": [], "entity_type": [], "item": [""] * i + [c]})["item"][i][1]) for j, c in enumerate(sorted(mean["item"]))], "what it is")
                say("%s, saved as %s, is %s" % (n, sorted(first_meant["item"].get(n, ())), ", ".join("%s %s" % (sorted(mean["item"])[j], sorted(mean["item"][sorted(mean["item"])[j]])) for j in sorted(there)) or "nothing known"))
        for k in KINDS:
            less = sorted(now[k] - once_more[k])
            say("%s: saved by the new jar and opened again: %d of %d%s" % (k, len(now[k] & once_more[k]), len(now[k]), "".join("; not " + made[k][n] for n in less[:20])))
            lost += len(less)
        s.stop()
        s = first_time
        question = re.findall(r"^(?!.*are known).*LegacyConnector/MissingMappings.*$", s.text(), re.M)
        say("question at the start: " + ("none" if not question else str(len(question)) + " lines, see the third log"))
    except Exception as e:  # the report and the logs are what the run is for
        say("FAILED: %s" % e)
        lost = -1
    finally:
        if s is not None:
            s.kill()
        with open(os.path.join(work, "report", "report.txt"), "w", encoding="utf-8") as f:
            f.write("\n".join(report) + "\n")
        for d, _, fs in os.walk(os.path.join(server, "crash-reports")):
            for x in fs:
                shutil.copy(os.path.join(d, x), os.path.join(work, "report"))
    return 0 if lost == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
