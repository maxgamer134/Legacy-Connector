#!/usr/bin/env python3
"""A world that a released jar saves, opened again by that release and by a newer jar.

    MINECRAFT_EULA=true python3 tools/dev/verify/old_saves.py --suite old-saves-1710 --old <released jar> --new <newer jar> --work <folder>

A NeoForge server with the released jar places one of every block the old mods register, lays one of every item into chests and summons one of
every entity, by commands on its console only. Time stands still in the world, so nothing changes by itself. What the release finds again after
a second start is the measure; what the newer jar then lacks is listed: gone, or under another name. <work>/world.zip is the saved world.
"""
import argparse
import hashlib
import json
import os
import re
import shutil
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
        use_jar(server, a.new)
        if a.without:
            out = [os.path.join(d, x) for d, _, fs in os.walk(mods) for x in fs if a.without.lower() in x.lower()]
            if not out:
                raise RuntimeError("no jar is called " + a.without)
            for x in out:
                os.remove(x)
            say("CONTROL, opened without " + ", ".join(os.path.basename(x) for x in out))
        s = Server(server, java, args, log("3-opened-by-the-new-jar"))
        now = look(s, made)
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
